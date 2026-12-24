package com.app.mrds.core.time

/** Returns the local UTC offset in milliseconds for grouping timestamps by local calendar day. */
internal expect fun localZoneOffsetMillis(epochMillis: Long): Int
