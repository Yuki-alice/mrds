package com.app.mrds.core.media

import org.openani.mediamp.MediampPlayer

internal actual fun prewarmMediaPlayerRuntimeBlocking() = Unit

internal actual fun configureMediaPlayerNetworkTimeout(player: MediampPlayer) = Unit
