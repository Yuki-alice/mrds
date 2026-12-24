package com.app.mrds.design

import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Color
import java.awt.GradientPaint
import java.awt.LinearGradientPaint
import java.awt.RadialGradientPaint
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.geom.Path2D
import java.awt.geom.Point2D
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.Random
import javax.imageio.IIOImage
import javax.imageio.ImageIO

/**
 * 100% 合成、零版权与水印的多层风景封面（1200×800，3:2）。
 * 每张由天空多段渐变、日/月柔光与薄云（夜景星点）、远/中/近三层山脊或海岸剪影、
 * 水面倒影与波光、层间雾气、暗角与确定性细颗粒组成，色温与构图各不相同。
 */
internal object LandscapeFixtureImages {
    const val WIDTH: Int = 1200
    const val HEIGHT: Int = 800

    private val cachedJpegs: List<ByteArray> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        (0 until 10).map { index -> encodeJpeg(renderLandscape(index)) }
    }

    fun jpegBytes(index: Int): ByteArray = cachedJpegs[index % cachedJpegs.size]

    fun allJpegBytes(): List<ByteArray> = cachedJpegs

    /** 将默认生成的 10 张样片落一份到 build 目录方便人工审阅（不入 git）。 */
    fun writeGeneratedSamples(dir: Path) {
        Files.createDirectories(dir)
        cachedJpegs.forEachIndexed { index, bytes ->
            Files.write(dir.resolve("$index.jpg"), bytes)
        }
    }

    private data class Ridge(
        val baseY: Float,
        val amp1: Float,
        val freq1: Double,
        val amp2: Float,
        val freq2: Double,
        val phase1: Double,
        val phase2: Double,
        val jagged: Float = 0f,
        val trees: Boolean = false,
    )

    private data class LandscapeSpec(
        val name: String,
        val skyStops: List<Color>,
        val sunPos: Point2D.Float,
        val sunRadius: Float,
        val sunColor: Color,
        val haloColor: Color,
        val glowStrength: Float,
        val waterY: Float?, // null = 纯陆景（沙丘）
        val waterBottom: Color,
        val farRidge: Color,
        val midRidge: Color,
        val nearRidge: Color,
        val ridges: Triple<Ridge, Ridge, Ridge>,
        val mistColor: Color,
        val mistAlpha: Float,
        val clouds: Boolean = true,
        val stars: Int = 0,
        val reflectionAlpha: Float = 0.22f,
        val seed: Long,
    )

    private fun c(hex: Long, alpha: Int = 255): Color =
        Color(((hex shr 16) and 0xFF).toInt(), ((hex shr 8) and 0xFF).toInt(), (hex and 0xFF).toInt(), alpha)

    private val presets = listOf(
        // 0 海岸黄昏：暖橙落日 + 蓝青远山 + 海面波光
        LandscapeSpec(
            name = "coastal-dusk",
            skyStops = listOf(c(0x1D3B63), c(0x4E7D9C), c(0xD9A077), c(0xF6D7A8)),
            sunPos = Point2D.Float(0.68f, 0.54f), sunRadius = 44f, sunColor = c(0xFFF4D8), haloColor = c(0xFFC97D),
            glowStrength = 0.85f, waterY = 0.70f, waterBottom = c(0x17394A),
            farRidge = c(0x6E7D99), midRidge = c(0x3E5C72), nearRidge = c(0x1B333F),
            ridges = Triple(
                Ridge(0.60f, 0.055f, 2.1, 0.022f, 5.3, 0.4, 1.7, jagged = 0.012f),
                Ridge(0.66f, 0.045f, 1.6, 0.02f, 4.4, 2.1, 0.3),
                Ridge(0.69f, 0.028f, 1.3, 0.012f, 3.8, 4.0, 2.2),
            ),
            mistColor = c(0xF5D5B5), mistAlpha = 0.28f, seed = 101,
        ),
        // 1 晨雾松林：青绿雾色 + 林线剪影 + 镜面湖
        LandscapeSpec(
            name = "misty-pine-dawn",
            skyStops = listOf(c(0x6E8F88), c(0xAFC6B8), c(0xE3ECD9), c(0xF4F3DF)),
            sunPos = Point2D.Float(0.32f, 0.34f), sunRadius = 36f, sunColor = c(0xFFFBE6), haloColor = c(0xF4EBC4),
            glowStrength = 0.65f, waterY = 0.74f, waterBottom = c(0x1E463C),
            farRidge = c(0x9AB5A6), midRidge = c(0x588472), nearRidge = c(0x1F4B3B),
            ridges = Triple(
                Ridge(0.55f, 0.065f, 1.8, 0.02f, 4.1, 1.2, 3.1, jagged = 0.01f),
                Ridge(0.64f, 0.05f, 1.4, 0.018f, 3.7, 3.5, 1.1, jagged = 0.008f),
                Ridge(0.71f, 0.022f, 1.2, 0.01f, 5.2, 0.7, 4.4, trees = true),
            ),
            mistColor = c(0xEEF4E6), mistAlpha = 0.34f, seed = 202, reflectionAlpha = 0.26f,
        ),
        // 2 雪山粉霞：冷蓝高山 + 粉金晨光 + 冰川湖
        LandscapeSpec(
            name = "alpenglow-peaks",
            skyStops = listOf(c(0x243F70), c(0x658EC2), c(0xEEB8B0), c(0xFFE6D4)),
            sunPos = Point2D.Float(0.76f, 0.25f), sunRadius = 32f, sunColor = c(0xFFF8EE), haloColor = c(0xF9C8B8),
            glowStrength = 0.7f, waterY = 0.80f, waterBottom = c(0x274E73),
            farRidge = c(0xA8B7D3), midRidge = c(0x5B739B), nearRidge = c(0x263A5B),
            ridges = Triple(
                Ridge(0.56f, 0.12f, 2.4, 0.045f, 7.1, 0.9, 2.4, jagged = 0.05f),
                Ridge(0.67f, 0.09f, 1.9, 0.035f, 6.3, 2.8, 0.6, jagged = 0.035f),
                Ridge(0.78f, 0.04f, 1.3, 0.02f, 5.0, 1.9, 3.3, jagged = 0.02f),
            ),
            mistColor = c(0xFBE2DA), mistAlpha = 0.24f, seed = 303, reflectionAlpha = 0.28f,
        ),
        // 3 金色沙丘：紫橙天空 + 曲线沙丘（无水面，靠层叠曲线做层次）
        LandscapeSpec(
            name = "amber-dunes",
            skyStops = listOf(c(0x342B56), c(0x8D505C), c(0xE38E58), c(0xF9C673)),
            sunPos = Point2D.Float(0.46f, 0.56f), sunRadius = 52f, sunColor = c(0xFFF0C2), haloColor = c(0xF5A15C),
            glowStrength = 0.9f, waterY = null, waterBottom = c(0x6B3524),
            farRidge = c(0xD18B58), midRidge = c(0xAC613C), nearRidge = c(0x69321F),
            ridges = Triple(
                Ridge(0.64f, 0.05f, 1.3, 0.025f, 2.6, 0.2, 1.4),
                Ridge(0.72f, 0.055f, 1.1, 0.018f, 2.9, 2.4, 0.8),
                Ridge(0.82f, 0.06f, 0.9, 0.016f, 2.2, 4.1, 1.9),
            ),
            mistColor = c(0xF8BE82), mistAlpha = 0.22f, seed = 404, reflectionAlpha = 0f,
        ),
        // 4 云海日出：金色晨光 + 山尖浮出云层
        LandscapeSpec(
            name = "sea-of-clouds",
            skyStops = listOf(c(0x2B4766), c(0x7C97B2), c(0xEAB66B), c(0xFCE7B4)),
            sunPos = Point2D.Float(0.52f, 0.42f), sunRadius = 38f, sunColor = c(0xFFF9E2), haloColor = c(0xFFD98E),
            glowStrength = 0.85f, waterY = 0.73f, waterBottom = c(0x6F7E8C),
            farRidge = c(0x8B9CAD), midRidge = c(0x4F697E), nearRidge = c(0x22394A),
            ridges = Triple(
                Ridge(0.58f, 0.08f, 1.7, 0.03f, 4.8, 1.5, 2.2, jagged = 0.015f),
                Ridge(0.65f, 0.05f, 2.3, 0.022f, 5.5, 3.7, 0.9, jagged = 0.012f),
                Ridge(0.71f, 0.03f, 1.5, 0.015f, 4.2, 0.3, 5.0),
            ),
            mistColor = c(0xFFF0D4), mistAlpha = 0.48f, seed = 505, reflectionAlpha = 0.14f,
        ),
        // 5 月夜海湾：深蓝夜空 + 星点 + 冷月与月光水路
        LandscapeSpec(
            name = "moonlit-fjord",
            skyStops = listOf(c(0x040A18), c(0x0D1F3C), c(0x1B385D), c(0x2D5278)),
            sunPos = Point2D.Float(0.67f, 0.23f), sunRadius = 30f, sunColor = c(0xEEF5FF), haloColor = c(0x8FC0FF),
            glowStrength = 0.8f, waterY = 0.67f, waterBottom = c(0x061324),
            farRidge = c(0x1A304F), midRidge = c(0x10223C), nearRidge = c(0x071224),
            ridges = Triple(
                Ridge(0.55f, 0.075f, 1.8, 0.03f, 4.9, 0.6, 1.8, jagged = 0.03f),
                Ridge(0.63f, 0.055f, 1.4, 0.024f, 5.6, 2.5, 3.3, jagged = 0.025f),
                Ridge(0.67f, 0.035f, 1.2, 0.015f, 4.4, 4.2, 0.5),
            ),
            mistColor = c(0x5A82A8), mistAlpha = 0.16f, clouds = false, stars = 170, seed = 606, reflectionAlpha = 0.25f,
        ),
        // 6 碧蓝海岛：正午青蓝天 + 绿松石泻湖 + 翠色礁岛
        LandscapeSpec(
            name = "turquoise-lagoon",
            skyStops = listOf(c(0x1B64A8), c(0x5AA8DC), c(0xBDE6F6), c(0xE8F8FC)),
            sunPos = Point2D.Float(0.82f, 0.17f), sunRadius = 26f, sunColor = c(0xFFFFFF), haloColor = c(0xDFF6FF),
            glowStrength = 0.5f, waterY = 0.63f, waterBottom = c(0x11586B),
            farRidge = c(0x78A4B2), midRidge = c(0x3B7B78), nearRidge = c(0x1B4C47),
            ridges = Triple(
                Ridge(0.56f, 0.05f, 2.0, 0.022f, 5.0, 1.1, 4.2),
                Ridge(0.61f, 0.03f, 2.6, 0.014f, 6.4, 3.2, 1.5),
                Ridge(0.63f, 0.015f, 1.8, 0.01f, 4.5, 5.1, 2.0),
            ),
            mistColor = c(0xD8F3FA), mistAlpha = 0.22f, seed = 707, reflectionAlpha = 0.24f,
        ),
        // 7 陶土峡谷：赭石层岩 + 低角度暖阳 + 峡谷河道反光
        LandscapeSpec(
            name = "terracotta-canyon",
            skyStops = listOf(c(0x3D2B3A), c(0x945349), c(0xDE926E), c(0xF7CCA0)),
            sunPos = Point2D.Float(0.28f, 0.45f), sunRadius = 42f, sunColor = c(0xFFF0CF), haloColor = c(0xF29F73),
            glowStrength = 0.85f, waterY = 0.85f, waterBottom = c(0x3A2320),
            farRidge = c(0xB77B68), midRidge = c(0x8B4C3A), nearRidge = c(0x4A2319),
            ridges = Triple(
                Ridge(0.57f, 0.06f, 1.5, 0.018f, 6.2, 0.8, 2.7, jagged = 0.018f),
                Ridge(0.69f, 0.05f, 1.9, 0.016f, 7.1, 2.2, 1.1, jagged = 0.014f),
                Ridge(0.83f, 0.03f, 1.4, 0.012f, 5.0, 4.6, 3.8),
            ),
            mistColor = c(0xF4C09B), mistAlpha = 0.24f, seed = 808, reflectionAlpha = 0.2f,
        ),
        // 8 雨霁翠谷：湿润灰绿天空 + 三叠林山 + 深潭倒影
        LandscapeSpec(
            name = "emerald-valley",
            skyStops = listOf(c(0x3D5E59), c(0x88AA9E), c(0xCFE2D5), c(0xEBF2E8)),
            sunPos = Point2D.Float(0.61f, 0.3f), sunRadius = 28f, sunColor = c(0xFBFFF4), haloColor = c(0xDCEBD8),
            glowStrength = 0.55f, waterY = 0.76f, waterBottom = c(0x122E27),
            farRidge = c(0x85A698), midRidge = c(0x467766), nearRidge = c(0x183E31),
            ridges = Triple(
                Ridge(0.57f, 0.07f, 1.6, 0.025f, 3.9, 2.3, 1.2, jagged = 0.012f),
                Ridge(0.66f, 0.05f, 2.1, 0.02f, 4.8, 4.1, 0.4, trees = true),
                Ridge(0.74f, 0.025f, 1.4, 0.012f, 4.0, 1.7, 3.6, trees = true),
            ),
            mistColor = c(0xE4EFE6), mistAlpha = 0.36f, seed = 909, reflectionAlpha = 0.28f,
        ),
        // 9 蓝调港湾：暮蓝紫天 + 粉橘残霞 + 深海微光
        LandscapeSpec(
            name = "blue-hour-harbor",
            skyStops = listOf(c(0x101B37), c(0x294978), c(0x6D7FA8), c(0xDBA095)),
            sunPos = Point2D.Float(0.54f, 0.5f), sunRadius = 30f, sunColor = c(0xFFE9D6), haloColor = c(0xF0A89B),
            glowStrength = 0.65f, waterY = 0.66f, waterBottom = c(0x0E1A30),
            farRidge = c(0x3B4E70), midRidge = c(0x243556), nearRidge = c(0x111C33),
            ridges = Triple(
                Ridge(0.57f, 0.05f, 1.6, 0.02f, 4.2, 1.8, 0.7),
                Ridge(0.63f, 0.035f, 1.3, 0.016f, 4.9, 3.9, 2.1),
                Ridge(0.66f, 0.018f, 1.1, 0.01f, 3.5, 0.5, 4.7),
            ),
            mistColor = c(0xB9B4CC), mistAlpha = 0.22f, stars = 45, seed = 1010, reflectionAlpha = 0.26f,
        ),
    )

    private fun renderLandscape(index: Int): BufferedImage {
        val spec = presets[index % presets.size]
        val w = WIDTH
        val h = HEIGHT
        val image = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)

        val horizonY = spec.waterY?.let { it * h } ?: (0.70f * h)
        // 1. 天空多段渐变
        val stops = spec.skyStops
        val fractions = FloatArray(stops.size) { i -> i.toFloat() / (stops.size - 1) }
        g.paint = LinearGradientPaint(0f, 0f, 0f, horizonY, fractions, stops.toTypedArray())
        g.fillRect(0, 0, w, h)

        // 2. 夜空星点
        if (spec.stars > 0) {
            val starRng = Random(spec.seed * 31L + 7L)
            repeat(spec.stars) {
                val sx = starRng.nextFloat() * w
                val sy = starRng.nextFloat() * h * 0.42f
                val alpha = (45 + starRng.nextInt(150)).coerceAtMost(210)
                val size = if (starRng.nextInt(5) == 0) 2 else 1
                g.color = Color(235, 244, 255, alpha)
                g.fillRect(sx.toInt(), sy.toInt(), size, size)
            }
        }

        // 3. 柔云（横向拉伸的径向渐变）
        if (spec.clouds) {
            val cloudRng = Random(spec.seed + 19L)
            repeat(6) { ci ->
                val cx = (0.08f + 0.84f * cloudRng.nextFloat()) * w
                val cy = (0.10f + 0.34f * cloudRng.nextFloat()) * h
                val rx = (110 + cloudRng.nextInt(170)).toFloat()
                val ry = (16 + cloudRng.nextInt(20)).toFloat()
                val alpha = (0.10f + 0.12f * cloudRng.nextFloat()).coerceAtMost(0.25f)
                val oldTransform = g.transform
                g.translate(cx.toDouble(), cy.toDouble())
                g.scale(1.0, (ry / rx).toDouble())
                g.paint = RadialGradientPaint(
                    0f, 0f, rx,
                    floatArrayOf(0f, 0.45f, 1f),
                    arrayOf(
                        Color(stops.last().red, stops.last().green, stops.last().blue, (alpha * 255).toInt()),
                        Color(stops.last().red, stops.last().green, stops.last().blue, (alpha * 140).toInt()),
                        Color(stops.last().red, stops.last().green, stops.last().blue, 0),
                    ),
                )
                g.fillOval(-rx.toInt(), -rx.toInt(), (rx * 2).toInt(), (rx * 2).toInt())
                g.transform = oldTransform
            }
        }

        // 4. 日/月柔光光晕 + 本体
        val sunX = spec.sunPos.x * w
        val sunY = spec.sunPos.y * h
        val glowRadius = spec.sunRadius * 6.2f
        g.paint = RadialGradientPaint(
            sunX, sunY, glowRadius,
            floatArrayOf(0f, 0.18f, 0.45f, 1f),
            arrayOf(
                spec.haloColor.let { Color(it.red, it.green, it.blue, (spec.glowStrength * 165).toInt()) },
                spec.haloColor.let { Color(it.red, it.green, it.blue, (spec.glowStrength * 95).toInt()) },
                spec.haloColor.let { Color(it.red, it.green, it.blue, (spec.glowStrength * 38).toInt()) },
                Color(spec.haloColor.red, spec.haloColor.green, spec.haloColor.blue, 0),
            ),
        )
        g.fillRect(0, 0, w, h.coerceAtMost((sunY + glowRadius).toInt() + 1))
        g.color = spec.sunColor
        g.fillOval((sunX - spec.sunRadius).toInt(), (sunY - spec.sunRadius).toInt(), (spec.sunRadius * 2).toInt(), (spec.sunRadius * 2).toInt())

        val layers = listOf(
            Triple(spec.ridges.first, spec.farRidge, 0),
            Triple(spec.ridges.second, spec.midRidge, 1),
            Triple(spec.ridges.third, spec.nearRidge, 2),
        )

        // 5. 远山 + 层间薄雾 → 中山 + 薄雾 → 近山/林线
        layers.forEach { (ridge, color, layerIdx) ->
            val path = ridgePath(ridge, w, h, spec.seed + layerIdx * 97L)
            g.paint = GradientPaint(
                0f, ridge.baseY * h - ridge.amp1 * h, color.brighterSoft(0.08f),
                0f, (ridge.baseY + 0.16f) * h, color,
            )
            g.fill(path)
            if (ridge.trees) drawTreeLine(g, ridge, w, h, spec.seed + layerIdx * 131L, color)

            if (layerIdx < 2) {
                val mistCenter = (ridge.baseY + 0.05f) * h
                val bandH = h * 0.09f
                val top = (mistCenter - bandH / 2).coerceAtLeast(0f)
                g.paint = LinearGradientPaint(
                    0f, top, 0f, top + bandH,
                    floatArrayOf(0f, 0.5f, 1f),
                    arrayOf(
                        Color(spec.mistColor.red, spec.mistColor.green, spec.mistColor.blue, 0),
                        Color(spec.mistColor.red, spec.mistColor.green, spec.mistColor.blue, (spec.mistAlpha * 255).toInt()),
                        Color(spec.mistColor.red, spec.mistColor.green, spec.mistColor.blue, 0),
                    ),
                )
                g.fillRect(0, top.toInt(), w, bandH.toInt() + 1)
            }
        }

        // 6. 水面倒影与波光
        spec.waterY?.let { wyFrac ->
            val wy = wyFrac * h
            g.paint = LinearGradientPaint(
                0f, wy.toFloat(), 0f, h.toFloat(),
                floatArrayOf(0f, 0.35f, 1f),
                arrayOf(stops.last(), mix(stops.last(), spec.waterBottom, 0.55f), spec.waterBottom),
            )
            g.fillRect(0, wy.toInt(), w, h - wy.toInt())

            // 倒影（水平镜像山体并压缩纵向高度）
            val oldClip = g.clip
            g.clip(Rectangle(0, wy.toInt(), w, h - wy.toInt() + 1))
            layers.asReversed().forEachIndexed { _, (ridge, _, layerIdx) ->
                val reflectScale = 0.42f - layerIdx * 0.04f
                val path = Path2D.Float()
                path.moveTo(0f, wy.toFloat())
                var x = 0f
                while (x <= w) {
                    val ry = ridgeY(ridge, x, w, h, spec.seed + layerIdx * 97L)
                    val mirroredY = wy + (wy - ry) * reflectScale
                    path.lineTo(x, mirroredY)
                    x += 4f
                }
                path.lineTo(w.toFloat(), wy.toFloat())
                path.closePath()
                g.composite = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, spec.reflectionAlpha)
                g.color = layers[layerIdx].second
                g.fill(path)
                g.composite = AlphaComposite.SrcOver
            }
            // 顶部水雾柔化交界
            g.paint = LinearGradientPaint(
                0f, wy.toFloat(), 0f, (wy + h * 0.05f).toFloat(),
                floatArrayOf(0f, 1f),
                arrayOf(
                    Color(stops.last().red, stops.last().green, stops.last().blue, 90),
                    Color(stops.last().red, stops.last().green, stops.last().blue, 0),
                ),
            )
            g.fillRect(0, wy.toInt(), w, (h * 0.05f).toInt() + 1)

            // 日/月倒影波光
            val rng = Random(spec.seed + 777L)
            repeat(120) { i ->
                val depth = rng.nextFloat()
                val y = wy + 3f + depth * (h - wy - 6f)
                val spread = w * (0.04f + 0.11f * depth)
                val dx = (rng.nextGaussian() * spread).toFloat()
                val len = (10 + rng.nextInt(46) * (0.5f + depth)).toFloat()
                val alpha = ((1f - depth * 0.65f) * (38 + rng.nextInt(95))).toInt().coerceIn(12, 130)
                g.color = Color(spec.sunColor.red, spec.sunColor.green, spec.sunColor.blue, alpha)
                g.fillRoundRect((sunX + dx - len / 2).toInt(), y.toInt(), len.toInt(), if (depth > 0.6f) 2 else 1, 1, 1)
            }
            // 细暗波纹
            g.stroke = BasicStroke(1f)
            var ry = wy + 4f
            while (ry < h) {
                g.color = Color(8, 18, 28, 18)
                val startX = rng.nextInt(w - 80)
                val len = 50 + rng.nextInt(160)
                g.drawLine(startX, ry.toInt(), (startX + len).coerceAtMost(w), ry.toInt())
                ry += 4.5f + rng.nextFloat() * 3f
            }
            g.clip = oldClip
        }

        // 7. 前景岸滩暗带（近景框景，强化景深）
        val fgPath = Path2D.Float()
        val fgBase = (if (spec.waterY != null) 0.955f else 0.90f) * h
        fgPath.moveTo(0f, h.toFloat())
        var fx = 0f
        val fgRng = Random(spec.seed + 555L)
        while (fx <= w) {
            val curve = Math.sin(fx / w * 5.2 + spec.seed % 7).toFloat() * 12f
            fgPath.lineTo(fx, fgBase + curve + fx / w * 18f)
            fx += 12f
        }
        fgPath.lineTo(w.toFloat(), h.toFloat())
        fgPath.closePath()
        g.color = mix(spec.nearRidge, Color.BLACK, 0.35f)
        g.fill(fgPath)
        g.dispose()

        // 8. 暗角 + 确定性细颗粒（单次像素遍历）
        applyGrainAndVignette(image, spec.seed)
        return image
    }

    private fun ridgePath(ridge: Ridge, w: Int, h: Int, seed: Long): Path2D.Float {
        val path = Path2D.Float()
        path.moveTo(0f, h.toFloat())
        var x = 0f
        while (x <= w) {
            path.lineTo(x, ridgeY(ridge, x, w, h, seed))
            x += 3f
        }
        path.lineTo(w.toFloat(), h.toFloat())
        path.closePath()
        return path
    }

    private fun ridgeY(ridge: Ridge, x: Float, w: Int, h: Int, seed: Long): Float {
        val u = x / w
        val s1 = Math.sin(u * Math.PI * 2 * ridge.freq1 + ridge.phase1).toFloat() * ridge.amp1
        val s2 = Math.sin(u * Math.PI * 2 * ridge.freq2 + ridge.phase2).toFloat() * ridge.amp2
        val jag = if (ridge.jagged > 0f) {
            val tri = Math.abs(Math.sin(u * 97.0 + seed % 13)).toFloat()
            (tri - 0.5f) * ridge.jagged * 2.2f
        } else {
            0f
        }
        return (ridge.baseY + s1 + s2 - jag) * h
    }

    private fun drawTreeLine(g: java.awt.Graphics2D, ridge: Ridge, w: Int, h: Int, seed: Long, color: Color) {
        val rng = Random(seed + 4000L)
        g.color = color
        var x = 0
        while (x < w) {
            val y = ridgeY(ridge, x.toFloat(), w, h, seed)
            val treeH = 6 + rng.nextInt(13)
            val halfW = 2 + rng.nextInt(3)
            val poly = java.awt.Polygon(
                intArrayOf(x - halfW, x, x + halfW),
                intArrayOf(y.toInt() + 3, (y - treeH).toInt(), y.toInt() + 3),
                3,
            )
            g.fillPolygon(poly)
            x += 3 + rng.nextInt(4)
        }
    }

    private fun applyGrainAndVignette(image: BufferedImage, seed: Long) {
        val w = image.width
        val h = image.height
        val pixels = IntArray(w * h)
        image.getRGB(0, 0, w, h, pixels, 0, w)
        val rng = Random(seed * 7919L + 13L)
        for (y in 0 until h) {
            val dy = (y - h * 0.48f) / (h * 0.5f)
            for (x in 0 until w) {
                val dx = (x - w * 0.5f) / (w * 0.5f)
                val r2 = (dx * dx + dy * dy).coerceIn(0f, 2f)
                val factor = 1f - 0.13f * r2
                val noise = rng.nextInt(11) - 5
                val idx = y * w + x
                val argb = pixels[idx]
                val r = ((((argb shr 16) and 0xFF) * factor).toInt() + noise).coerceIn(0, 255)
                val gch = ((((argb shr 8) and 0xFF) * factor).toInt() + noise).coerceIn(0, 255)
                val b = (((argb and 0xFF) * factor).toInt() + noise).coerceIn(0, 255)
                pixels[idx] = (0xFF shl 24) or (r shl 16) or (gch shl 8) or b
            }
        }
        image.setRGB(0, 0, w, h, pixels, 0, w)
    }

    private fun mix(a: Color, b: Color, t: Float): Color = Color(
        (a.red + (b.red - a.red) * t).toInt().coerceIn(0, 255),
        (a.green + (b.green - a.green) * t).toInt().coerceIn(0, 255),
        (a.blue + (b.blue - a.blue) * t).toInt().coerceIn(0, 255),
    )

    private fun Color.brighterSoft(amount: Float): Color = Color(
        (red + (255 - red) * amount).toInt().coerceIn(0, 255),
        (green + (255 - green) * amount).toInt().coerceIn(0, 255),
        (blue + (255 - blue) * amount).toInt().coerceIn(0, 255),
    )

    private fun encodeJpeg(image: BufferedImage): ByteArray {
        val out = ByteArrayOutputStream()
        val writer = ImageIO.getImageWritersByFormatName("jpg").next()
        try {
            val param = writer.defaultWriteParam.apply {
                if (canWriteCompressed()) {
                    compressionMode = javax.imageio.ImageWriteParam.MODE_EXPLICIT
                    compressionQuality = 0.88f
                }
            }
            ImageIO.createImageOutputStream(out).use { stream ->
                writer.output = stream
                writer.write(null, IIOImage(image, null, null), param)
            }
        } finally {
            writer.dispose()
        }
        return out.toByteArray()
    }
}
