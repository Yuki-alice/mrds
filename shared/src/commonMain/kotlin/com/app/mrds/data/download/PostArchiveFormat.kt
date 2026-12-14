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
        require(schemaVersion == SCHEMA_VERSION) { "Unsupported post archive schemaVersion: $schemaVersion" }
        val cleanPostId = ArchiveRelativePaths.validateSingleSegment(postId)
        require(archivedAtEpochMillis >= 0L) { "Invalid archivedAtEpochMillis" }
        val seenAssets = HashSet<String>(assets.size)
        for (asset in assets) {
            require(asset.mediaId.isNotBlank()) { "mediaId must not be blank" }
            require(seenAssets.add(asset.mediaId)) { "Duplicate asset mediaId: ${asset.mediaId}" }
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
        const val SCHEMA_VERSION: Int = 1
        private val SHA256_REGEX = Regex("""[0-9a-f]{64}""")
        private val json = Json {
            encodeDefaults = true
            ignoreUnknownKeys = false
            prettyPrint = false
        }

        fun decodeFromJson(text: String): PostArchiveManifestDto =
            json.decodeFromString(serializer(), text).validateStructure()
    }
}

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
