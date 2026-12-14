package com.app.mrds.core.error

internal enum class AppErrorType {
    OFFLINE,
    NETWORK_UNAVAILABLE,
    TIMEOUT,
    NOT_FOUND,
    SERVER_UNAVAILABLE,
    INVALID_CONTENT,
    STORAGE_INSUFFICIENT,
    STORAGE_FAILURE,
    UNKNOWN,
}

internal data class AppError(
    val type: AppErrorType,
    val httpStatus: Int? = null,
    val detailHint: String? = null,
)
