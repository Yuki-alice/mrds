package com.app.mrds.core.error

import com.app.mrds.core.network.NoHealthyOrigin
import com.app.mrds.core.network.NonRetryableHttpException
import com.app.mrds.core.network.PageAttemptsFailed
import com.app.mrds.core.network.PageTooLargeException
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ServerResponseException
import io.ktor.client.network.sockets.SocketTimeoutException
import kotlinx.io.IOException

internal fun Throwable.toAppError(isDeviceOffline: Boolean = false): AppError {
    if (isDeviceOffline) {
        return AppError(type = AppErrorType.OFFLINE)
    }
    return when (this) {
        is PageAttemptsFailed -> (cause ?: this).toAppError(isDeviceOffline = false)
        is NoHealthyOrigin -> AppError(type = AppErrorType.NETWORK_UNAVAILABLE)
        is NonRetryableHttpException -> AppError(
            type = when {
                statusCode == 404 || statusCode == 410 -> AppErrorType.NOT_FOUND
                statusCode >= 500 -> AppErrorType.SERVER_UNAVAILABLE
                else -> AppErrorType.NETWORK_UNAVAILABLE
            },
            httpStatus = statusCode,
        )
        is ClientRequestException -> AppError(
            type = if (response.status.value == 404 || response.status.value == 410) {
                AppErrorType.NOT_FOUND
            } else {
                AppErrorType.NETWORK_UNAVAILABLE
            },
            httpStatus = response.status.value,
        )
        is ServerResponseException -> AppError(
            type = AppErrorType.SERVER_UNAVAILABLE,
            httpStatus = response.status.value,
        )
        is HttpRequestTimeoutException, is SocketTimeoutException -> AppError(type = AppErrorType.TIMEOUT)
        is PageTooLargeException -> AppError(type = AppErrorType.INVALID_CONTENT)
        is IllegalArgumentException, is IllegalStateException -> {
            val msg = message.orEmpty()
            if ("Insufficient storage" in msg || "Disk full" in msg) {
                AppError(type = AppErrorType.STORAGE_INSUFFICIENT)
            } else {
                AppError(type = AppErrorType.INVALID_CONTENT, detailHint = msg.takeIf { it.isNotBlank() })
            }
        }
        is IOException -> {
            val msg = message.orEmpty()
            if ("Insufficient storage" in msg) {
                AppError(type = AppErrorType.STORAGE_INSUFFICIENT)
            } else {
                AppError(type = AppErrorType.NETWORK_UNAVAILABLE)
            }
        }
        else -> AppError(type = AppErrorType.UNKNOWN, detailHint = message?.takeIf { it.isNotBlank() })
    }
}
