package com.app.mrds.core.time

import platform.Foundation.NSTimeZone
import platform.Foundation.localTimeZone
import platform.Foundation.secondsFromGMT

internal actual fun localZoneOffsetMillis(epochMillis: Long): Int =
    (NSTimeZone.localTimeZone.secondsFromGMT * 1000L).toInt()
