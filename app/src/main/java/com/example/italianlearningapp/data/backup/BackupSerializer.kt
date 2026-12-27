package com.example.italianlearningapp.data.backup

import com.example.italianlearningapp.data.local.AppDatabase
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.InputStream

object BackupSerializer {

    const val MAX_BACKUP_BYTES = BackupConstants.MAX_BACKUP_BYTES
    private const val READ_BUFFER_BYTES = 8 * 1024

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = false
        coerceInputValues = true
        explicitNulls = false
        encodeDefaults = true
    }

    fun encode(payload: BackupPayload): String {
        return json.encodeToString(BackupPayload.serializer(), payload)
    }

    fun readBoundedUtf8(
        inputStream: InputStream,
        maxBytes: Int = MAX_BACKUP_BYTES
    ): Result<String> {
        return try {
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(READ_BUFFER_BYTES)
            var totalBytes = 0
            while (true) {
                val read = inputStream.read(buffer)
                if (read == -1) break
                totalBytes += read
                if (totalBytes > maxBytes) {
                    val maxMb = (maxBytes / (1024 * 1024)).coerceAtLeast(1)
                    return Result.failure(
                        IllegalArgumentException(
                            "Tệp sao lưu vượt quá giới hạn dung lượng cho phép (${maxMb} MB)."
                        )
                    )
                }
                output.write(buffer, 0, read)
            }
            Result.success(output.toString(Charsets.UTF_8.name()))
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("Không thể đọc tệp sao lưu: ${e.message ?: "Lỗi đọc dữ liệu"}")
            )
        }
    }

    fun parseAndValidate(
        inputStream: InputStream,
        maxSupportedSchemaVersion: Int = AppDatabase.CURRENT_VERSION,
        maxBytes: Int = MAX_BACKUP_BYTES
    ): Result<BackupPayload> {
        return readBoundedUtf8(inputStream, maxBytes).fold(
            onSuccess = { raw ->
                parseAndValidate(
                    rawJson = raw,
                    maxSupportedSchemaVersion = maxSupportedSchemaVersion,
                    maxBytes = maxBytes
                )
            },
            onFailure = { error -> Result.failure(error) }
        )
    }

    fun parseAndValidate(
        rawJson: String,
        maxSupportedSchemaVersion: Int = AppDatabase.CURRENT_VERSION,
        maxBytes: Int = MAX_BACKUP_BYTES
    ): Result<BackupPayload> {
        val byteSize = rawJson.toByteArray(Charsets.UTF_8).size
        if (byteSize > maxBytes) {
            val maxMb = (maxBytes / (1024 * 1024)).coerceAtLeast(1)
            return Result.failure(
                IllegalArgumentException(
                    "Tệp sao lưu vượt quá giới hạn dung lượng cho phép (${maxMb} MB)."
                )
            )
        }
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("Tệp sao lưu trống.")
            )
        }

        val payload = try {
            json.decodeFromString(BackupPayload.serializer(), trimmed)
        } catch (_: SerializationException) {
            return Result.failure(
                IllegalArgumentException("Tệp JSON không hợp lệ hoặc bị hỏng.")
            )
        } catch (_: IllegalArgumentException) {
            return Result.failure(
                IllegalArgumentException("Cấu trúc tệp sao lưu không hợp lệ.")
            )
        }

        return validatePayload(payload, maxSupportedSchemaVersion)
    }

    fun validatePayload(
        payload: BackupPayload,
        maxSupportedSchemaVersion: Int = AppDatabase.CURRENT_VERSION
    ): Result<BackupPayload> {
        if (payload.format !in BackupConstants.SUPPORTED_FORMATS) {
            return Result.failure(
                IllegalArgumentException(
                    "Định dạng tệp sao lưu không được hỗ trợ (không phải bản sao lưu Italian SRS)."
                )
            )
        }
        if (payload.backupVersion < 1) {
            return Result.failure(
                IllegalArgumentException("Phiên bản tệp sao lưu không hợp lệ.")
            )
        }
        if (payload.dbSchemaVersion < 1) {
            return Result.failure(
                IllegalArgumentException("Phiên bản cấu trúc dữ liệu (schema) không hợp lệ.")
            )
        }
        if (payload.dbSchemaVersion > maxSupportedSchemaVersion) {
            return Result.failure(
                IllegalArgumentException(
                    "Tệp sao lưu được tạo từ phiên bản mới hơn (schema v${payload.dbSchemaVersion}, " +
                        "ứng dụng hiện hỗ trợ tối đa v$maxSupportedSchemaVersion). Vui lòng cập nhật ứng dụng để khôi phục."
                )
            )
        }
        payload.words.forEachIndexed { index, word ->
            if (word.italianWord.isBlank() || word.meaningVi.isBlank()) {
                return Result.failure(
                    IllegalArgumentException(
                        "Bản ghi từ vựng #${index + 1} thiếu từ tiếng Ý hoặc nghĩa tiếng Việt."
                    )
                )
            }
        }
        payload.wordFacets.forEachIndexed { index, facet ->
            if (facet.facetKey.isBlank()) {
                return Result.failure(
                    IllegalArgumentException(
                        "Bản ghi kỹ năng #${index + 1} thiếu khóa facetKey."
                    )
                )
            }
        }
        return Result.success(payload)
    }
}
