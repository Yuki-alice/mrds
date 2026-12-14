package com.app.mrds.core.ui.component

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.app.mrds.core.error.AppError
import com.app.mrds.core.error.AppErrorType
import kotlinx.coroutines.flow.Flow

internal fun AppError.toUserMessage(): String = when (type) {
    AppErrorType.OFFLINE -> "当前处于离线状态，请检查网络或前往「已下载」查看本地归档"
    AppErrorType.NETWORK_UNAVAILABLE -> "网络连接失败，正在等待站点线路恢复"
    AppErrorType.TIMEOUT -> "请求超时，请稍后重试"
    AppErrorType.NOT_FOUND -> "未找到相关内容或页面已失效"
    AppErrorType.SERVER_UNAVAILABLE -> httpStatus?.let { "站点服务暂不可用（HTTP $it）" } ?: "站点服务暂不可用"
    AppErrorType.INVALID_CONTENT -> detailHint ?: "内容解析异常"
    AppErrorType.STORAGE_INSUFFICIENT -> "设备可用存储空间不足"
    AppErrorType.STORAGE_FAILURE -> "本地存储读写失败"
    AppErrorType.UNKNOWN -> detailHint ?: "操作未完成，请稍后重试"
}

@Composable
internal fun CollectAppErrors(
    errors: Flow<AppError>,
    snackbarHostState: SnackbarHostState,
    actionLabel: String? = "重试",
    onRetry: (() -> Unit)? = null,
) {
    LaunchedEffect(errors, snackbarHostState) {
        errors.collect { error ->
            val showAction = onRetry != null && error.type != AppErrorType.NOT_FOUND
            val result = snackbarHostState.showSnackbar(
                message = error.toUserMessage(),
                actionLabel = if (showAction) actionLabel else null,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                onRetry?.invoke()
            }
        }
    }
}
