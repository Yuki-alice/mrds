package com.app.mrds.feature.profile.presentation.model

/** 「我的」宽屏目录里的三个内容分区，也是手机逐级进入的三个二级页。 */
internal enum class ProfileShelf(val label: String) {
    FAVORITES("我的收藏"),
    WATCH_LATER("稍后看"),
    HISTORY("浏览历史"),
}
