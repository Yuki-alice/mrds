package com.app.mrds.data.download

import com.app.mrds.core.model.ArchiveAsset
import com.app.mrds.core.model.ArchiveAssetKind
import com.app.mrds.core.model.Category
import com.app.mrds.core.model.OfflinePostContent
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.PostLink
import com.app.mrds.core.model.VideoFormat
import com.app.mrds.core.model.VideoQuality
import com.app.mrds.core.model.VideoSource
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.ByteString.Companion.encodeUtf8
import kotlin.time.Instant

@Serializable
internal data class ArchiveCategoryDto(
    val slug: String,
    val name: String,
)

@Serializable
internal data class ArchiveLinkDto(
    val text: String,
    val url: String,
)

@Serializable
internal data class ArchiveVideoSourceDto(
    val quality: String,
    val format: String,
    val url: String,
)

@Serializable
internal data class ArchiveBlockDto(
    val type: String,
    val blockId: String,
    val legacyBlockId: String? = null,
    val text: String? = null,
    val kind: String? = null,
    val label: String? = null,
    val url: String? = null,
    val mediaId: String? = null,
    val alt: String? = null,
    val sources: List<ArchiveVideoSourceDto> = emptyList(),
)

@Serializable
internal data class ArchiveAssetDto(
    val mediaId: String,
    val legacyMediaId: String? = null,
    val legacyBlockId: String? = null,
    val kind: String,
    val sourceUrl: String,
    val relativePath: String,
    val manifestPath: String? = null,
    val bytes: Long,
    val sha256: String,
)

@Serializable
internal data class PostArchiveManifestDto(
    val schemaVersion: Int = SCHEMA_VERSION,
    val contentVersion: Int = CONTENT_VERSION,
    val postId: String,
    val title: String,
    val author: String? = null,
    val authorId: String? = null,
    val publishedAtEpochMillis: Long? = null,
    val publishedLabel: String? = null,
    val categories: List<ArchiveCategoryDto> = emptyList(),
    val tags: List<ArchiveLinkDto> = emptyList(),
    val blocks: List<ArchiveBlockDto> = emptyList(),
    val assets: List<ArchiveAssetDto> = emptyList(),
    val archivedAtEpochMillis: Long,
) {
    fun validateStructure(): PostArchiveManifestDto {
        require(schemaVersion in MIN_SUPPORTED_SCHEMA..SCHEMA_VERSION) {
            "Unsupported post archive schemaVersion: $schemaVersion"
        }
        require(contentVersion >= CONTENT_VERSION) {
            "Archive contentVersion $contentVersion must be upgraded before validation"
        }
        val cleanPostId = ArchiveRelativePaths.validateSingleSegment(postId)
        require(archivedAtEpochMillis >= 0L) { "Invalid archivedAtEpochMillis" }
    val seenAssets = HashSet<String>(assets.size)
        for (asset in assets) {
            require(asset.mediaId.isNotBlank()) { "mediaId must not be blank" }
            require(seenAssets.add(asset.mediaId)) { "Duplicate asset mediaId: ${asset.mediaId}" }
            asset.legacyMediaId?.let { legacy ->
                require(legacy.isNotBlank() && legacy != asset.mediaId) { "Invalid legacyMediaId for asset ${asset.mediaId}" }
            }
            asset.legacyBlockId?.let { legacy ->
                require(legacy.isNotBlank()) { "Invalid legacyBlockId for asset ${asset.mediaId}" }
            }
            ArchiveAssetKind.valueOf(asset.kind)
            require(asset.sourceUrl.isNotBlank()) { "sourceUrl must not be blank" }
            val cleanPath = ArchiveRelativePaths.validate(asset.relativePath)
            require(cleanPath.startsWith("$cleanPostId/")) { "Asset path escapes post directory: $cleanPath" }
            asset.manifestPath?.let { manifest ->
                val cleanManifest = ArchiveRelativePaths.validate(manifest)
                require(cleanManifest.startsWith("$cleanPostId/")) { "Manifest path escapes post directory: $cleanManifest" }
            }
            require(asset.bytes > 0L) { "Asset ${asset.mediaId} size must be positive" }
            require(SHA256_REGEX.matches(asset.sha256)) { "Invalid sha256 for asset ${asset.mediaId}" }
        }
        return this
    }

    fun encodeToJson(): String = json.encodeToString(serializer(), this)

    companion object {
        const val SCHEMA_VERSION: Int = 2
        const val MIN_SUPPORTED_SCHEMA: Int = 1
        const val CONTENT_VERSION: Int = 2
        private val SHA256_REGEX = Regex("""[0-9a-f]{64}""")
        private val json = Json {
            encodeDefaults = true
            ignoreUnknownKeys = false
            prettyPrint = false
        }

        fun decodeFromJson(text: String): PostArchiveManifestDto {
            val decoded = json.decodeFromString(serializer(), text)
            val upgraded = if (decoded.schemaVersion == 1) decoded.upgradeFromV1() else decoded
            return upgraded.validateStructure()
        }
    }
}

private fun PostArchiveManifestDto.upgradeFromV1(): PostArchiveManifestDto {
    require(contentVersion == PostArchiveManifestDto.CONTENT_VERSION) {
        "Legacy archive must not declare a new contentVersion"
    }
    val blockMaterials = blocks.map { legacyBlockMaterial(it) }
    val blockOccurrences = legacyOccurrences(blockMaterials)
    val mediaOccurrences = legacyOccurrences(
        blockMaterials.filter { it.startsWith("image|") || it.startsWith("video|") },
    )
    var mediaCursor = 0
    val newBlocks: List<ArchiveBlockDto> = blocks.mapIndexed { index, block ->
        val material = blockMaterials[index]
        val occurrence = blockOccurrences[index]
        return@mapIndexed when (block.type) {
            "image" -> block.copy(
                blockId = legacyIdentity("blk", material, occurrence),
                legacyBlockId = block.blockId,
                mediaId = legacyIdentity("img", material, mediaOccurrences[mediaCursor++]),
            )
            "video" -> {
                val id = block.mediaId ?: error("Video block missing mediaId")
                val occurrenceForMedia = mediaOccurrences[mediaCursor++]
                block.copy(
                    blockId = legacyIdentity("blk", material, occurrence),
                    legacyBlockId = block.blockId,
                    mediaId = if (SAFE_LEGACY_VIDEO_ID.matches(id) && !LEGACY_POSITIONAL_VIDEO_ID.matches(id)) {
                        id
                    } else {
                        legacyIdentity("vid", material, occurrenceForMedia)
                    },
                )
            }
            else -> block.copy(
                blockId = legacyIdentity("blk", material, occurrence),
                legacyBlockId = block.blockId,
            )
        }
    }
    val idByLegacy: Map<String, String> = buildMap<String, String> {
        for (block in newBlocks) {
            val mediaId = block.mediaId ?: continue
            put(mediaId, block.legacyBlockId ?: block.blockId)
        }
    }
    val nextAssets = assets.map { asset ->
        val stableId = idByLegacy[asset.mediaId] ?: legacyIdentity("legacy-asset", asset.mediaId, 0)
        asset.copy(
            legacyMediaId = asset.mediaId,
            legacyBlockId = asset.legacyBlockId ?: asset.mediaId,
            mediaId = stableId,
        )
    }
    return copy(schemaVersion = PostArchiveManifestDto.SCHEMA_VERSION, blocks = newBlocks, assets = nextAssets)
}

private fun legacyOccurrences(materials: List<String>): List<Int> {
    val counts = HashMap<String, Int>()
    return materials.map { material ->
        val next = (counts[material] ?: 0) + 1
        counts[material] = next
        next
    }
}

private fun legacyBlockMaterial(block: ArchiveBlockDto): String = when (block.type) {
    "text" -> "text|${block.kind ?: "p"}|${normalizeLegacyIdentityText(block.text.orEmpty())}"
    "hyperlink" -> "link|${normalizeLegacyIdentityText(block.label.orEmpty())}|${normalizeLegacyIdentityUrl(block.url.orEmpty())}"
    "image" -> "image|${normalizeLegacyIdentityUrl(block.url.orEmpty())}|${normalizeLegacyIdentityText(block.alt.orEmpty())}"
    "video" -> "video|${block.sources.joinToString("|") { "${it.quality}|${it.format}|${normalizeLegacyIdentityUrl(it.url)}" }}"
    else -> error("Unsupported legacy block type: ${block.type}")
}

private fun legacyIdentity(prefix: String, material: String, occurrence: Int): String =
    "$prefix-" + "$material#$occurrence".encodeUtf8().sha256().hex().take(20)

private fun normalizeLegacyIdentityText(value: String): String =
    value.replace(Regex("""\s+"""), " ").trim()

private fun normalizeLegacyIdentityUrl(value: String): String {
    val trimmed = value.trim()
    val withoutFragment = trimmed.substringBefore('#')
    val queryStart = withoutFragment.indexOf('?')
    if (queryStart < 0) return withoutFragment
    val kept = withoutFragment.substring(queryStart + 1)
        .split('&')
        .filter { it.isNotBlank() && !it.startsWith("utm_", ignoreCase = true) && it.substringBefore('=') !in VOLATILE_QUERY_KEYS }
        .sorted()
    return withoutFragment.substring(0, queryStart) + if (kept.isEmpty()) "" else "?" + kept.joinToString("&")
}

private val VOLATILE_QUERY_KEYS = setOf("sign", "signature", "expires", "expire", "token", "auth_key")
private val SAFE_LEGACY_VIDEO_ID = Regex("""[A-Za-z0-9._-]+""")
private val LEGACY_POSITIONAL_VIDEO_ID = Regex("""vid-\d+""")

internal fun PostArchiveManifestDto.toDomain(): OfflinePostContent {
    val clean = validateStructure()
    val domainPost = PostDetail(
        id = clean.postId,
        title = clean.title,
        author = clean.author,
        authorId = clean.authorId,
        publishedAt = clean.publishedAtEpochMillis?.let(Instant::fromEpochMilliseconds),
        publishedLabel = clean.publishedLabel,
        categories = clean.categories.map { Category(slug = it.slug, name = it.name) },
        tags = clean.tags.map { PostLink(text = it.text, url = it.url) },
        blocks = clean.blocks.map { it.toDomain() },
        filteredNodes = 0,
    )
    val domainAssets = clean.assets.associate { dto ->
        dto.mediaId to dto.toDomain()
    }
    return OfflinePostContent(
        post = domainPost,
        assets = domainAssets,
        archivedAt = Instant.fromEpochMilliseconds(clean.archivedAtEpochMillis),
    )
}

internal fun ArchiveAssetDto.toDomain(): ArchiveAsset = ArchiveAsset(
    mediaId = mediaId,
    legacyMediaId = legacyMediaId,
    legacyBlockId = legacyBlockId,
    kind = ArchiveAssetKind.valueOf(kind),
    sourceUrl = sourceUrl,
    relativePath = relativePath,
    manifestPath = manifestPath,
    bytes = bytes,
    sha256 = sha256,
)

internal fun ArchiveAsset.toDto(): ArchiveAssetDto = ArchiveAssetDto(
    mediaId = mediaId,
    kind = kind.name,
    sourceUrl = sourceUrl,
    relativePath = relativePath,
    manifestPath = manifestPath,
    bytes = bytes,
    sha256 = sha256,
    legacyMediaId = legacyMediaId,
    legacyBlockId = legacyBlockId,
)

internal fun ArchiveBlockDto.toDomain(): PostBlock = when (type) {
    "text" -> PostBlock.Text(blockId = blockId, value = text.orEmpty(), kind = kind ?: "p")
    "hyperlink" -> PostBlock.Hyperlink(blockId = blockId, label = label.orEmpty(), url = url.orEmpty())
    "image" -> PostBlock.Image(
        blockId = blockId,
        mediaId = requireNotNull(mediaId) { "Image block missing mediaId" },
        url = url.orEmpty(),
        alt = alt.orEmpty(),
    )
    "video" -> PostBlock.Video(
        blockId = blockId,
        mediaId = requireNotNull(mediaId) { "Video block missing mediaId" },
        sources = sources.map {
            VideoSource(
                quality = runCatching { VideoQuality.valueOf(it.quality) }.getOrDefault(VideoQuality.UNKNOWN),
                format = runCatching { VideoFormat.valueOf(it.format) }.getOrDefault(VideoFormat.UNKNOWN),
                url = it.url,
            )
        },
    )
    else -> PostBlock.Missing(blockId = blockId, kind = kind ?: "unknown")
}

internal fun PostBlock.toDto(): ArchiveBlockDto = when (this) {
    is PostBlock.Text -> ArchiveBlockDto(type = "text", blockId = blockId, text = value, kind = kind)
    is PostBlock.Hyperlink -> ArchiveBlockDto(type = "hyperlink", blockId = blockId, label = label, url = url)
    is PostBlock.Image -> ArchiveBlockDto(type = "image", blockId = blockId, mediaId = mediaId, url = url, alt = alt)
    is PostBlock.Video -> ArchiveBlockDto(
        type = "video",
        blockId = blockId,
        mediaId = mediaId,
        sources = sources.map {
            ArchiveVideoSourceDto(quality = it.quality.name, format = it.format.name, url = it.url)
        },
    )
    is PostBlock.Missing -> ArchiveBlockDto(type = "missing", blockId = blockId, kind = kind)
}

internal fun PostDetail.toManifestDto(
    assets: List<ArchiveAssetDto>,
    archivedAtEpochMillis: Long,
): PostArchiveManifestDto = PostArchiveManifestDto(
    schemaVersion = PostArchiveManifestDto.SCHEMA_VERSION,
    postId = id,
    title = title,
    author = author,
    authorId = authorId,
    publishedAtEpochMillis = publishedAt?.toEpochMilliseconds(),
    publishedLabel = publishedLabel,
    categories = categories.map { ArchiveCategoryDto(slug = it.slug, name = it.name) },
    tags = tags.map { ArchiveLinkDto(text = it.text, url = it.url) },
    blocks = blocks.map { it.toDto() },
    assets = assets,
    archivedAtEpochMillis = archivedAtEpochMillis,
).validateStructure()
