package com.example.potholemapper.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

class ServerSyncClient {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()

    fun uploadReport(
        baseUrl: String,
        report: PotholeRecord,
        deviceInstallId: String
    ): ServerUploadResponse {
        val photoFile = File(report.imagePath)
        require(photoFile.exists()) {
            "Photo file could not be found for report ${report.id.take(8)}."
        }

        val baseHttpUrl = baseUrl.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("The website URL is not valid.")
        val uploadUrl = baseHttpUrl.newBuilder()
            .addPathSegments("api/reports/upload")
            .build()

        val metadata = ServerUploadMetadata(
            localReportId = report.id,
            deviceInstallId = if (report.deviceInstallId.isBlank()) deviceInstallId else report.deviceInstallId,
            capturedAt = report.capturedAt,
            latitude = report.latitude,
            longitude = report.longitude,
            accuracyMeters = report.accuracyMeters,
            notes = report.notes,
            createdAtEpoch = report.createdAtEpoch,
            status = report.status,
            clientAnalysis = ClientAnalysisSummary(
                roadName = report.roadName,
                roadType = report.roadType,
                severityScore = report.severityScore,
                severityLabel = report.severityLabel,
                priorityLabel = report.priorityLabel,
                duplicateCount = report.duplicateCount,
                hotspotCount = report.hotspotCount,
                confidenceScore = report.confidenceScore,
                smartTags = report.smartTags
            )
        )

        val metadataJson = json.encodeToString(metadata)
        val mediaType = guessMediaType(photoFile)
        val multipartBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("metadata", metadataJson)
            .addFormDataPart(
                "photo",
                photoFile.name,
                photoFile.asRequestBody(mediaType)
            )
            .build()

        val request = Request.Builder()
            .url(uploadUrl)
            .post(multipartBody)
            .addHeader("Accept", "application/json")
            .build()

        httpClient.newCall(request).execute().use { response ->
            val payload = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = payload.ifBlank { "Unexpected sync error (${response.code})." }
                throw IllegalStateException(message.take(300))
            }
            return json.decodeFromString(ServerUploadResponse.serializer(), payload)
        }
    }

    private fun guessMediaType(file: File) = when (file.extension.lowercase()) {
        "jpg", "jpeg" -> "image/jpeg".toMediaType()
        "png" -> "image/png".toMediaType()
        "webp" -> "image/webp".toMediaType()
        else -> "application/octet-stream".toMediaTypeOrNull()
    }
}
