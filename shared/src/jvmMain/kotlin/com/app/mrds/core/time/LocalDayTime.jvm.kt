package com.app.mrds.core.time

internal actual fun localZoneOffsetMillis(epochMillis: Long): Int =
    java.util.TimeZone.getDefault().getOffset(epochMillis)
