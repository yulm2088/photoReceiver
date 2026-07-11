package com.photoframe.phototrans

import kotlinx.serialization.Serializable

@Serializable
data class InfoResponseDto(
    val alias: String,
    val deviceModel: String?,
    val deviceType: String?,
    val fingerprint: String,
    val version: String = "2.0",
    val protocol: String = "http",
    val download: Boolean = false,
    val port: Int = 53317
)

@Serializable
data class PrepareUploadRequestDto(
    val info: DeviceDto,
    val files: Map<String, FileDto>
)

@Serializable
data class DeviceDto(
    val alias: String? = null,
    val deviceModel: String? = null,
    val deviceType: String? = null,
    val fingerprint: String? = null,
    val version: String? = null,
    val protocol: String? = null,
    val download: Boolean? = null
)

@Serializable
data class FileDto(
    val id: String? = null,
    val fileName: String? = null,
    val size: Long? = null,
    val fileType: String? = null,
    val hash: String? = null
)

@Serializable
data class PrepareUploadResponseDto(
    val sessionId: String,
    val files: Map<String, String> // fileId -> token
)

@Serializable
data class SendRequestV1Dto(
    val alias: String? = null,
    val deviceModel: String? = null,
    val deviceType: String? = null,
    val fingerprint: String? = null,
    val files: Map<String, FileDto>? = null,
    val version: String? = null
)
