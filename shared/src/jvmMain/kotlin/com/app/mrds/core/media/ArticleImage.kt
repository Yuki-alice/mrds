package com.app.mrds.core.media

import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.IOException
import java.nio.file.Path
import javax.imageio.ImageIO

/** Offscreen JVM verification. Decode at a reduced resolution before scaling long images. */
internal object ArticleImage {
    fun render(file: Path, width: Int): BufferedImage {
        require(width in 1..4096)
        val stream = ImageIO.createImageInputStream(file.toFile()) ?: throw IOException("Cannot read image")
        return stream.use {
            val readers = ImageIO.getImageReaders(stream)
            if (!readers.hasNext()) throw IOException("Unsupported image format")
            val reader = readers.next()
            try {
                reader.input = stream
                val sourceWidth = reader.getWidth(0)
                val sourceHeight = reader.getHeight(0)
                val height = (sourceHeight.toLong() * width / sourceWidth).coerceAtLeast(1)
                require(height * width <= 16_000_000 && height <= 65535) { "Render exceeds pixel budget" }
                val params = reader.defaultReadParam
                val sample = (sourceWidth / width).coerceAtLeast(1)
                params.setSourceSubsampling(sample, sample, 0, 0)
                val decoded = reader.read(0, params)
                val canvas = BufferedImage(width, height.toInt(), BufferedImage.TYPE_INT_ARGB)
                val graphics = canvas.createGraphics()
                try {
                    graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
                    graphics.drawImage(decoded, 0, 0, width, height.toInt(), null)
                } finally {
                    graphics.dispose()
                    decoded.flush()
                }
                canvas
            } finally {
                reader.dispose()
            }
        }
    }
}
