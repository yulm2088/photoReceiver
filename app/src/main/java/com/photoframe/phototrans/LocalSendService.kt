package com.photoframe.phototrans

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.utils.io.jvm.javaio.copyTo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.util.Collections
import java.util.UUID
import javax.jmdns.JmDNS
import javax.jmdns.ServiceInfo

class LocalSendService : Service() {

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private var serverJob: Job? = null
    private var udpJob: Job? = null
    private var mdnsJob: Job? = null
    private var jmdns: JmDNS? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    private val sessionIdMap = mutableMapOf<String, String>() // sessionId -> folderPath
    private val fileTokenMap = mutableMapOf<String, String>() // token -> fileId
    private val fileMetadataMap = mutableMapOf<String, FileDto>() // fileId -> metadata

    private val alias = "photoReceiver-STB"
    private val fingerprint = UUID.randomUUID().toString()

    companion object {
        fun getIPAddress(): String {
            try {
                val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
                for (intf in interfaces) {
                    val addrs = Collections.list(intf.inetAddresses)
                    for (addr in addrs) {
                        if (!addr.isLoopbackAddress && addr is Inet4Address) {
                            return addr.hostAddress ?: ""
                        }
                    }
                }
            } catch (ex: Exception) {
                Log.e("LocalSendService", "Error getting IP", ex)
            }
            return "Unknown"
        }
    }

    override fun onCreate() {
        super.onCreate()
        acquireMulticastLock()
        startForegroundService()
        startServer()
        startDiscovery()
        startMdns()
    }

    private fun acquireMulticastLock() {
        val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        multicastLock = wifi.createMulticastLock("localsend_lock")
        multicastLock?.setReferenceCounted(true)
        multicastLock?.acquire()
    }

    private fun startForegroundService() {
        val channelId = "localsend_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "LocalSend Receiver",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("LocalSend Receiver Running")
            .setContentText("IP: ${getIPAddress()} - Waiting for photos...")
            .setSmallIcon(R.mipmap.ic_launcher)
            .build()

        startForeground(1, notification)
    }

    private fun startServer() {
        serverJob = scope.launch {
            embeddedServer(CIO, port = 53317) {
                install(ContentNegotiation) {
                    json(Json {
                        ignoreUnknownKeys = true
                        encodeDefaults = true
                    })
                }
                routing {
                    // Legacy v1 support
                    get("/api/localsend/v1/info") {
                        Log.d("LocalSendService", "Received /v1/info request")
                        call.respond(InfoResponseDto(
                            alias = alias,
                            deviceModel = Build.MODEL,
                            deviceType = "television",
                            fingerprint = fingerprint,
                            version = "1.0"
                        ))
                    }

                    get("/api/localsend/v2/info") {
                        Log.d("LocalSendService", "Received /info request")
                        call.respond(InfoResponseDto(
                            alias = alias,
                            deviceModel = Build.MODEL,
                            deviceType = "television",
                            fingerprint = fingerprint
                        ))
                    }

                    post("/api/localsend/v2/register") {
                        val request = call.receive<DeviceDto>()
                        Log.d("LocalSendService", "Received /register request from ${request.alias}")
                        call.respond(InfoResponseDto(
                            alias = alias,
                            deviceModel = Build.MODEL,
                            deviceType = "television",
                            fingerprint = fingerprint
                        ))
                    }

                    post("/api/localsend/v1/send-request") {
                        Log.d("LocalSendService", "Received /v1/send-request")
                        val request = try {
                            call.receive<SendRequestV1Dto>()
                        } catch (e: Exception) {
                            Log.e("LocalSendService", "Failed to parse v1 request", e)
                            call.respond(HttpStatusCode.BadRequest)
                            return@post
                        }

                        val responseFiles = mutableMapOf<String, String>()
                        val usbDir = getUsbDirectory()
                        val destinationDir = File(usbDir, "LocalSendReceived")
                        if (!destinationDir.exists()) destinationDir.mkdirs()

                        request.files?.forEach { (id, fileDto) ->
                            val token = UUID.randomUUID().toString()
                            responseFiles[id] = token
                            fileTokenMap[token] = id
                            fileMetadataMap[id] = fileDto
                            // For v1, use token as key since there's no sessionId
                            sessionIdMap[token] = destinationDir.absolutePath
                        }

                        // LocalSend v1 expects a flat map of { "fileId": "token" }
                        call.respond(responseFiles)
                    }

                    post("/api/localsend/v1/upload") {
                        handleV1Upload(call)
                    }

                    post("/api/localsend/v1/send") {
                        handleV1Upload(call)
                    }

                    post("/api/localsend/v2/prepare-upload") {
                        Log.d("LocalSendService", "Received /prepare-upload request")
                        val request = call.receive<PrepareUploadRequestDto>()
                        val sessionId = UUID.randomUUID().toString()
                        val responseFiles = mutableMapOf<String, String>()
                        
                        request.files.forEach { (id, fileDto) ->
                            val token = UUID.randomUUID().toString()
                            responseFiles[id] = token
                            fileTokenMap[token] = id
                            fileMetadataMap[id] = fileDto
                        }
                        
                        val usbDir = getUsbDirectory()
                        val destinationDir = File(usbDir, "LocalSendReceived")
                        if (!destinationDir.exists()) destinationDir.mkdirs()
                        
                        sessionIdMap[sessionId] = destinationDir.absolutePath
                        
                        call.respond(PrepareUploadResponseDto(sessionId, responseFiles))
                    }

                    post("/api/localsend/v2/upload") {
                        val sessionId = call.request.queryParameters["sessionId"]
                        val fileId = call.request.queryParameters["fileId"]
                        val token = call.request.queryParameters["token"]
                        
                        Log.d("LocalSendService", "Received /upload request for file $fileId")

                        if (sessionId == null || fileId == null || token == null) {
                            call.respond(HttpStatusCode.BadRequest)
                            return@post
                        }
                        
                        val metadata = fileMetadataMap[fileId]
                        val sessionPath = sessionIdMap[sessionId]
                        
                        if (metadata != null && sessionPath != null) {
                            val destFile = File(sessionPath, metadata.fileName)
                            Log.d("LocalSendService", "Saving to ${destFile.absolutePath}")
                            val channel = call.receive<io.ktor.utils.io.ByteReadChannel>()
                            val fos = FileOutputStream(destFile)
                            channel.copyTo(fos)
                            fos.close()
                            call.respond(HttpStatusCode.OK)
                        } else {
                            call.respond(HttpStatusCode.NotFound)
                        }
                    }
                }
            }.start(wait = true)
        }
    }

    private fun startDiscovery() {
        udpJob = scope.launch {
            var socket: MulticastSocket? = null
            try {
                val group = InetAddress.getByName("224.0.0.167")
                socket = MulticastSocket(53317)
                socket.joinGroup(group)
                
                val buffer = ByteArray(1024)
                
                // Periodic announcement
                launch {
                    while (true) {
                        val announcement = """
                            {
                                "alias": "$alias",
                                "deviceModel": "${Build.MODEL}",
                                "deviceType": "television",
                                "fingerprint": "$fingerprint",
                                "version": "2.0",
                                "protocol": "http",
                                "download": false,
                                "port": 53317,
                                "announce": true
                            }
                        """.trimIndent()
                        val bytes = announcement.toByteArray()
                        val packet = DatagramPacket(bytes, bytes.size, group, 53317)
                        socket.send(packet)
                        kotlinx.coroutines.delay(10000)
                    }
                }

                while (true) {
                    val packet = DatagramPacket(buffer, buffer.size)
                    socket.receive(packet)
                    val message = String(packet.data, 0, packet.length)
                    if (message.contains("\"announce\":true") && !message.contains(fingerprint)) {
                        Log.d("LocalSendService", "Received UDP discovery from ${packet.address}")
                        val response = """
                            {
                                "alias": "$alias",
                                "deviceModel": "${Build.MODEL}",
                                "deviceType": "television",
                                "fingerprint": "$fingerprint",
                                "version": "2.0",
                                "protocol": "http",
                                "download": false,
                                "port": 53317
                            }
                        """.trimIndent()
                        val responseBytes = response.toByteArray()
                        val responsePacket = DatagramPacket(
                            responseBytes,
                            responseBytes.size,
                            packet.address,
                            packet.port
                        )
                        socket.send(responsePacket)
                    }
                }
            } catch (e: Exception) {
                Log.e("LocalSendService", "UDP Discovery error", e)
            } finally {
                socket?.close()
            }
        }
    }

    private fun startMdns() {
        mdnsJob = scope.launch {
            try {
                val ip = getIPAddress()
                if (ip == "Unknown") return@launch
                
                jmdns = JmDNS.create(InetAddress.getByName(ip))
                val serviceInfo = ServiceInfo.create(
                    "_localsend._tcp.local.",
                    alias,
                    53317,
                    0, 0,
                    mapOf(
                        "alias" to alias,
                        "deviceModel" to Build.MODEL,
                        "deviceType" to "television",
                        "fingerprint" to fingerprint,
                        "version" to "2.0",
                        "protocol" to "http"
                    )
                )
                jmdns?.registerService(serviceInfo)
                Log.d("LocalSendService", "mDNS service registered")
            } catch (e: Exception) {
                Log.e("LocalSendService", "mDNS error", e)
            }
        }
    }

    private suspend fun handleV1Upload(call: io.ktor.server.application.ApplicationCall) {
        val fileId = call.request.queryParameters["fileId"]
        val token = call.request.queryParameters["token"]

        Log.d("LocalSendService", "Received v1 upload request for file $fileId with token $token")

        if (fileId == null || token == null) {
            call.respond(HttpStatusCode.BadRequest)
            return
        }

        val metadata = fileMetadataMap[fileId]
        val sessionPath = sessionIdMap[token] // We used token as key for v1

        if (metadata != null && sessionPath != null && metadata.fileName != null) {
            val destFile = File(sessionPath, metadata.fileName)
            Log.d("LocalSendService", "Saving to ${destFile.absolutePath}")
            val channel = call.receive<io.ktor.utils.io.ByteReadChannel>()
            val fos = FileOutputStream(destFile)
            channel.copyTo(fos)
            fos.close()
            call.respond(HttpStatusCode.OK)
        } else {
            call.respond(HttpStatusCode.NotFound)
        }
    }

    private fun getUsbDirectory(): File {
        val externalFilesDirs = getExternalFilesDirs(null)
        for (i in 1 until externalFilesDirs.size) {
            val dir = externalFilesDirs[i]
            if (dir != null) {
                val path = dir.absolutePath
                val storageIdx = path.indexOf("/Android/data/")
                if (storageIdx != -1) {
                    val rootPath = path.substring(0, storageIdx)
                    val root = File(rootPath)
                    if (root.exists() && root.canWrite()) {
                        return root
                    }
                }
                return dir
            }
        }
        val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        if (!picturesDir.exists()) picturesDir.mkdirs()
        return picturesDir
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serverJob?.cancel()
        udpJob?.cancel()
        mdnsJob?.cancel()
        jmdns?.unregisterAllServices()
        jmdns?.close()
        multicastLock?.release()
        super.onDestroy()
    }
}
