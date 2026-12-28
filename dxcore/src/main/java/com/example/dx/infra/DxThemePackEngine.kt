package com.example.dx.infra

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Collections
import java.util.WeakHashMap
import java.util.zip.ZipInputStream

object DxThemePackEngine {
    const val CURRENT_ENGINE_SCHEMA = 1
    const val MAX_SUPPORTED_SCHEMA = 1
    const val MAX_MANIFEST_BYTES = 256 * 1024
    const val MAX_ZIP_ENTRY_BYTES = 8 * 1024 * 1024
    const val MAX_ZIP_TOTAL_BYTES = 24 * 1024 * 1024
    const val MAX_ZIP_ENTRIES = 128
    const val EXTERNAL_THEMES_DIR = "/storage/emulated/0/Android/media/com.tencent.mm/dx/themes"

    const val BUILTIN_DEFAULT_ID = "dotline_default"
    const val BUILTIN_MINIMAL_INK_ID = "minimal_ink_compact"
    const val BUILTIN_SOFT_AURORA_ID = "soft_aurora_glass"

    private const val PREFS_STATE_NAME = "dx_theme_pack_state"
    private const val PREF_KEY_BACKUP_CODE = "pre_theme_backup_dx2"

    private val ID_REGEX = Regex("^[a-z0-9][a-z0-9_\\-]{1,47}$")
    private val HEX_RGB_REGEX = Regex("^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")

    private val FORBIDDEN_EXTENSIONS = setOf(
        "dex", "so", "apk", "jar", "class", "sh", "odex", "oat", "vdex",
        "elf", "exe", "dll", "bat", "cmd", "ps1", "py", "js", "wasm"
    )
    private val ALLOWED_ASSET_EXTENSIONS = setOf(
        "png", "webp", "jpg", "jpeg", "svg", "ttf", "otf", "json", "txt", "md"
    )

    private val VALID_MODES = setOf(DxConfig.MONET_MODE_LIGHT, DxConfig.MONET_MODE_DARK, DxConfig.MONET_MODE_AUTO)
    private val VALID_ACCENTS = setOf(
        DxConfig.ACCENT_INK, DxConfig.ACCENT_BLUE, DxConfig.ACCENT_GREEN, DxConfig.ACCENT_AMBER,
        DxConfig.ACCENT_ROSE, DxConfig.ACCENT_VIOLET, DxConfig.ACCENT_TEAL, DxConfig.ACCENT_INDIGO,
        DxConfig.ACCENT_SLATE, DxConfig.ACCENT_CUSTOM_RGB
    )
    private val VALID_RED_PACKET_STYLES = setOf(DxConfig.RED_PACKET_STYLE_SOLID, DxConfig.RED_PACKET_STYLE_TRANSPARENT)
    private val VALID_PATTERNS = setOf(
        DxConfig.PATTERN_DOT_GRID, DxConfig.PATTERN_SQUARE_GRID, DxConfig.PATTERN_DIAGONAL,
        DxConfig.PATTERN_CROSS_GRID, DxConfig.PATTERN_DOT_LINE, DxConfig.PATTERN_ISOMETRIC, DxConfig.PATTERN_NONE
    )
    private val VALID_PATTERN_TINTS = setOf(
        DxConfig.PATTERN_TINT_NEUTRAL, DxConfig.PATTERN_TINT_ACCENT, DxConfig.PATTERN_TINT_WARM,
        DxConfig.PATTERN_TINT_COOL, DxConfig.PATTERN_TINT_MINT, DxConfig.PATTERN_TINT_ROSE
    )
    private val VALID_BANNER_STYLES = setOf(DxConfig.BANNER_STYLE_BAR, DxConfig.BANNER_STYLE_CAPSULE)
    private val VALID_BANNER_MODES = setOf(DxConfig.BANNER_MODE_WEATHER, DxConfig.BANNER_MODE_COURSE, DxConfig.BANNER_MODE_PICKUP)
    private val VALID_MOMENTS_LAYOUTS = setOf(
        DxConfig.MOMENTS_PHOTO_HORIZONTAL, DxConfig.MOMENTS_PHOTO_GRID, DxConfig.MOMENTS_PHOTO_SIDE_BY_SIDE
    )
    private val VALID_COMMENT_SYMBOLS = setOf(
        DxConfig.COMMENT_SYMBOL_CURVE, DxConfig.COMMENT_SYMBOL_NODE,
        DxConfig.COMMENT_SYMBOL_BRACKET, DxConfig.COMMENT_SYMBOL_NONE
    )
    private val VALID_COMMENT_CONTAINERS = setOf(
        DxConfig.COMMENT_STYLE_RAIL, DxConfig.COMMENT_STYLE_CARD, DxConfig.COMMENT_STYLE_MINIMAL
    )
    private val VALID_CHAT_TRANSITIONS = setOf(
        DxConfig.CHAT_ANIM_DEFAULT, DxConfig.CHAT_ANIM_WIPE_RTL, DxConfig.CHAT_ANIM_CARD_EXPAND
    )
    private val VALID_SEND_ANIMS = setOf(
        DxConfig.SEND_ANIM_OFF, DxConfig.SEND_ANIM_POP_BOUNCE, DxConfig.SEND_ANIM_FLY_UP
    )
    private val VALID_OPENING_ANIMS = setOf(
        DxConfig.OPENING_ANIM_CONSTELLATION, DxConfig.OPENING_ANIM_DOT_FUSION,
        DxConfig.OPENING_ANIM_AURORA_PRISM, DxConfig.OPENING_ANIM_SPARK_BLOOM, DxConfig.OPENING_ANIM_OFF
    )
    private val VALID_DOUBLE_TAP_MODES = setOf(
        DxConfig.DOUBLE_TAP_PILL, DxConfig.DOUBLE_TAP_COPY, DxConfig.DOUBLE_TAP_QUOTE, DxConfig.DOUBLE_TAP_OFF
    )

    data class CubicBezier(
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float
    )

    data class ThemeManifest(
        val id: String,
        val name: String,
        val author: String = "DX Studio",
        val version: String = "1.0.0",
        val description: String = "",
        val minDxCoreVersion: String = "1.0.0",
        val engineSchema: Int = CURRENT_ENGINE_SCHEMA,
        val tags: List<String> = emptyList(),
        val previewAccentHex: String? = null
    )

    data class ThemeTokens(
        val appearanceMode: String? = null,
        val accentPreset: String? = null,
        val customAccentRgbHex: String? = null,
        val strokeLevel: Int? = null,
        val cardRadiusDp: Int? = null,
        val cardOpacityPct: Int? = null,
        val avatarRadiusPct: Int? = null,
        val uiScalePct: Int? = null,
        val fontScalePct: Int? = null,
        val redPacketCardStyle: String? = null,
        val patternStyle: String? = null,
        val patternTint: String? = null,
        val patternScalePct: Int? = null,
        val patternWeightPct: Int? = null,
        val patternOpacityPct: Int? = null,
        val patternSaturationPct: Int? = null,
        val wallpaperBlurLevel: Int? = null,
        val veilPercent: Int? = null,
        val darkOverrides: Map<String, String> = emptyMap(),
        val lightOverrides: Map<String, String> = emptyMap()
    )

    data class ThemeLayout(
        val bannerStyle: String? = null,
        val bannerDisplayMode: String? = null,
        val bannerHeightPct: Int? = null,
        val bannerScalePct: Int? = null,
        val bannerCapsuleHeightDp: Int? = null,
        val bannerCapsuleRadiusPct: Int? = null,
        val bannerCapsuleOpacityPct: Int? = null,
        val bannerCapsuleGapDp: Int? = null,
        val bannerCapsuleStrokeLevel: Int? = null,
        val dockHeightDp: Int? = null,
        val dockWidthPct: Int? = null,
        val dockScalePct: Int? = null,
        val dockPlusButton: Boolean? = null,
        val leftHandedDock: Boolean? = null,
        val chatCardMarginXPct: Int? = null,
        val chatCardGapYPct: Int? = null,
        val chatCardRadiusMode: Int? = null,
        val pinnedStar: Boolean? = null,
        val chatCapsuleChrome: Boolean? = null,
        val chatCapsuleOpacityPct: Int? = null,
        val chatChromePeek: Boolean? = null,
        val momentsPhotoLayout: String? = null,
        val momentsMaxTextLines: Int? = null,
        val momentsCommentSymbol: String? = null,
        val momentsCommentContainer: String? = null,
        val momentsCommentRadiusDp: Int? = null
    )

    data class ThemeMotion(
        val chatTransitionStyle: String? = null,
        val chatTransitionSpeedPct: Int? = null,
        val sendAnimStyle: String? = null,
        val bubbleAnimSpeedPct: Int? = null,
        val inputPopAnim: Boolean? = null,
        val inputDeleteParticles: Boolean? = null,
        val typingWave: Boolean? = null,
        val voiceWave: Boolean? = null,
        val headerMorph: Boolean? = null,
        val openingAnimPreset: String? = null,
        val bubbleCurve: CubicBezier? = null,
        val transitionCurve: CubicBezier? = null,
        val switchCurve: CubicBezier? = null
    )

    data class ThemeInteractions(
        val doubleTapBubbleMode: String? = null,
        val swipeQuoteEnabled: Boolean? = null,
        val momentsTapDetailEnabled: Boolean? = null,
        val momentsCollapseSnapBack: Boolean? = null,
        val bannerWeatherAlert: Boolean? = null,
        val bannerCourseAlert: Boolean? = null
    )

    data class ThemeAssets(
        val wallpaperEntry: String? = null,
        val fontEntry: String? = null,
        val outgoingBubble9Patch: String? = null,
        val incomingBubble9Patch: String? = null,
        val iconOverrides: Map<String, String> = emptyMap()
    )

    data class DxThemePack(
        val manifest: ThemeManifest,
        val tokens: ThemeTokens = ThemeTokens(),
        val layout: ThemeLayout = ThemeLayout(),
        val motion: ThemeMotion = ThemeMotion(),
        val interactions: ThemeInteractions = ThemeInteractions(),
        val assets: ThemeAssets = ThemeAssets(),
        val sourcePath: String = "",
        val isBuiltIn: Boolean = false
    )

    data class ApplyThemeResult(
        val packId: String,
        val packName: String,
        val appliedFields: Int,
        val backupSnapshotCode: String?,
        val summary: String
    )

    data class RestoreThemeResult(
        val restoredFromSnapshot: Boolean,
        val summary: String
    )

    @Volatile private var activeThemePack: DxThemePack? = null

    private val memorySnapshots: MutableMap<DxConfig, String> =
        Collections.synchronizedMap(WeakHashMap())

    fun getActiveThemePack(): DxThemePack? = activeThemePack
    fun getActiveBubbleCurve(): CubicBezier? = activeThemePack?.motion?.bubbleCurve
    fun getActiveTransitionCurve(): CubicBezier? = activeThemePack?.motion?.transitionCurve
    fun getActiveSwitchCurve(): CubicBezier? = activeThemePack?.motion?.switchCurve

    private val BUILT_IN_PACKS: List<DxThemePack> = listOf(
        DxThemePack(
            manifest = ThemeManifest(
                id = BUILTIN_DEFAULT_ID,
                name = "点线默认 · Dot-Line Classic",
                author = "DX Studio",
                version = "1.0.0",
                description = "原汁原味的极简点线 UI：轻盈微点阵底纹、平衡圆角与弹性气泡动效。",
                minDxCoreVersion = "1.0.0",
                engineSchema = CURRENT_ENGINE_SCHEMA,
                tags = listOf("官方默认", "浅色", "点线"),
                previewAccentHex = "#18181B"
            ),
            tokens = ThemeTokens(
                appearanceMode = DxConfig.MONET_MODE_LIGHT,
                accentPreset = DxConfig.ACCENT_INK,
                strokeLevel = 1,
                cardRadiusDp = 18,
                cardOpacityPct = 88,
                avatarRadiusPct = 50,
                uiScalePct = 100,
                fontScalePct = 100,
                redPacketCardStyle = DxConfig.RED_PACKET_STYLE_SOLID,
                patternStyle = DxConfig.PATTERN_DOT_GRID,
                patternTint = DxConfig.PATTERN_TINT_NEUTRAL,
                patternScalePct = 100,
                patternWeightPct = 100,
                patternOpacityPct = 55,
                patternSaturationPct = 0,
                wallpaperBlurLevel = DxConfig.DEFAULT_WALLPAPER_BLUR_LEVEL,
                veilPercent = 35
            ),
            layout = ThemeLayout(
                bannerStyle = DxConfig.BANNER_STYLE_BAR,
                bannerDisplayMode = DxConfig.BANNER_MODE_WEATHER,
                bannerHeightPct = 100,
                bannerScalePct = 100,
                dockHeightDp = 60,
                dockWidthPct = 92,
                dockScalePct = 100,
                dockPlusButton = true,
                chatCardMarginXPct = 6,
                chatCardGapYPct = 5,
                chatCardRadiusMode = 1,
                pinnedStar = true,
                chatCapsuleChrome = true,
                chatCapsuleOpacityPct = 82,
                chatChromePeek = false,
                momentsPhotoLayout = DxConfig.MOMENTS_PHOTO_HORIZONTAL,
                momentsMaxTextLines = 4,
                momentsCommentSymbol = DxConfig.COMMENT_SYMBOL_CURVE,
                momentsCommentContainer = DxConfig.COMMENT_STYLE_RAIL,
                momentsCommentRadiusDp = 12
            ),
            motion = ThemeMotion(
                chatTransitionStyle = DxConfig.CHAT_ANIM_CARD_EXPAND,
                chatTransitionSpeedPct = 100,
                sendAnimStyle = DxConfig.SEND_ANIM_POP_BOUNCE,
                bubbleAnimSpeedPct = 100,
                inputPopAnim = true,
                inputDeleteParticles = true,
                typingWave = true,
                voiceWave = true,
                headerMorph = true,
                bubbleCurve = CubicBezier(0.22f, 1.0f, 0.36f, 1.0f),
                transitionCurve = CubicBezier(0.20f, 0.90f, 0.30f, 1.0f),
                switchCurve = CubicBezier(0.34f, 1.45f, 0.64f, 1.0f)
            ),
            interactions = ThemeInteractions(
                doubleTapBubbleMode = DxConfig.DOUBLE_TAP_PILL,
                swipeQuoteEnabled = true,
                momentsTapDetailEnabled = true,
                momentsCollapseSnapBack = true
            ),
            isBuiltIn = true
        ),
        DxThemePack(
            manifest = ThemeManifest(
                id = BUILTIN_MINIMAL_INK_ID,
                name = "极简墨韵 · Minimal Ink Compact",
                author = "DX Studio",
                version = "1.0.0",
                description = "高信息密度报刊排版风：紧凑卡片间距、左文右图朋友圈与干脆迅捷的直推转场。",
                minDxCoreVersion = "1.0.0",
                engineSchema = CURRENT_ENGINE_SCHEMA,
                tags = listOf("紧凑高效", "极简", "左文右图"),
                previewAccentHex = "#334155"
            ),
            tokens = ThemeTokens(
                appearanceMode = DxConfig.MONET_MODE_LIGHT,
                accentPreset = DxConfig.ACCENT_SLATE,
                strokeLevel = 1,
                cardRadiusDp = 12,
                cardOpacityPct = 94,
                avatarRadiusPct = 28,
                uiScalePct = 92,
                fontScalePct = 95,
                redPacketCardStyle = DxConfig.RED_PACKET_STYLE_SOLID,
                patternStyle = DxConfig.PATTERN_DOT_LINE,
                patternTint = DxConfig.PATTERN_TINT_NEUTRAL,
                patternScalePct = 90,
                patternWeightPct = 85,
                patternOpacityPct = 40,
                patternSaturationPct = 0,
                wallpaperBlurLevel = 12,
                veilPercent = 28
            ),
            layout = ThemeLayout(
                bannerStyle = DxConfig.BANNER_STYLE_BAR,
                bannerHeightPct = 90,
                bannerScalePct = 94,
                dockHeightDp = 52,
                dockWidthPct = 86,
                dockScalePct = 92,
                chatCardMarginXPct = 4,
                chatCardGapYPct = 3,
                chatCardRadiusMode = 0,
                pinnedStar = true,
                chatCapsuleChrome = true,
                chatCapsuleOpacityPct = 92,
                chatChromePeek = false,
                momentsPhotoLayout = DxConfig.MOMENTS_PHOTO_SIDE_BY_SIDE,
                momentsMaxTextLines = 3,
                momentsCommentSymbol = DxConfig.COMMENT_SYMBOL_NODE,
                momentsCommentContainer = DxConfig.COMMENT_STYLE_MINIMAL,
                momentsCommentRadiusDp = 8
            ),
            motion = ThemeMotion(
                chatTransitionStyle = DxConfig.CHAT_ANIM_WIPE_RTL,
                chatTransitionSpeedPct = 140,
                sendAnimStyle = DxConfig.SEND_ANIM_FLY_UP,
                bubbleAnimSpeedPct = 140,
                inputPopAnim = true,
                inputDeleteParticles = false,
                typingWave = true,
                voiceWave = true,
                headerMorph = true,
                bubbleCurve = CubicBezier(0.16f, 1.0f, 0.30f, 1.0f),
                transitionCurve = CubicBezier(0.18f, 1.0f, 0.32f, 1.0f),
                switchCurve = CubicBezier(0.25f, 1.0f, 0.50f, 1.0f)
            ),
            interactions = ThemeInteractions(
                doubleTapBubbleMode = DxConfig.DOUBLE_TAP_QUOTE,
                swipeQuoteEnabled = true,
                momentsTapDetailEnabled = true,
                momentsCollapseSnapBack = true
            ),
            isBuiltIn = true
        ),
        DxThemePack(
            manifest = ThemeManifest(
                id = BUILTIN_SOFT_AURORA_ID,
                name = "柔光极光 · Soft Aurora Capsule",
                author = "DX Studio",
                version = "1.0.0",
                description = "深邃极光通透胶囊风格：独立三胶囊顶栏、聊天底栏透视、半透明红包与柔和大圆角。",
                minDxCoreVersion = "1.0.0",
                engineSchema = CURRENT_ENGINE_SCHEMA,
                tags = listOf("三胶囊", "半透明", "极光"),
                previewAccentHex = "#6366F1"
            ),
            tokens = ThemeTokens(
                appearanceMode = DxConfig.MONET_MODE_DARK,
                accentPreset = DxConfig.ACCENT_CUSTOM_RGB,
                customAccentRgbHex = "#6366F1",
                strokeLevel = 2,
                cardRadiusDp = 24,
                cardOpacityPct = 78,
                avatarRadiusPct = 50,
                uiScalePct = 100,
                fontScalePct = 102,
                redPacketCardStyle = DxConfig.RED_PACKET_STYLE_TRANSPARENT,
                patternStyle = DxConfig.PATTERN_ISOMETRIC,
                patternTint = DxConfig.PATTERN_TINT_ACCENT,
                patternScalePct = 115,
                patternWeightPct = 95,
                patternOpacityPct = 48,
                patternSaturationPct = 38,
                wallpaperBlurLevel = 38,
                veilPercent = 42
            ),
            layout = ThemeLayout(
                bannerStyle = DxConfig.BANNER_STYLE_CAPSULE,
                bannerCapsuleHeightDp = 44,
                bannerCapsuleRadiusPct = 50,
                bannerCapsuleOpacityPct = 86,
                bannerCapsuleGapDp = 12,
                bannerCapsuleStrokeLevel = 2,
                dockHeightDp = 62,
                dockWidthPct = 90,
                dockScalePct = 100,
                chatCardMarginXPct = 7,
                chatCardGapYPct = 7,
                chatCardRadiusMode = 2,
                pinnedStar = true,
                chatCapsuleChrome = true,
                chatCapsuleOpacityPct = 76,
                chatChromePeek = true,
                momentsPhotoLayout = DxConfig.MOMENTS_PHOTO_HORIZONTAL,
                momentsMaxTextLines = 4,
                momentsCommentSymbol = DxConfig.COMMENT_SYMBOL_CURVE,
                momentsCommentContainer = DxConfig.COMMENT_STYLE_CARD,
                momentsCommentRadiusDp = 16
            ),
            motion = ThemeMotion(
                chatTransitionStyle = DxConfig.CHAT_ANIM_CARD_EXPAND,
                chatTransitionSpeedPct = 95,
                sendAnimStyle = DxConfig.SEND_ANIM_POP_BOUNCE,
                bubbleAnimSpeedPct = 95,
                inputPopAnim = true,
                inputDeleteParticles = true,
                typingWave = true,
                voiceWave = true,
                headerMorph = true,
                openingAnimPreset = DxConfig.OPENING_ANIM_AURORA_PRISM,
                bubbleCurve = CubicBezier(0.24f, 1.12f, 0.36f, 1.0f),
                transitionCurve = CubicBezier(0.22f, 0.94f, 0.32f, 1.0f),
                switchCurve = CubicBezier(0.32f, 1.50f, 0.62f, 1.0f)
            ),
            interactions = ThemeInteractions(
                doubleTapBubbleMode = DxConfig.DOUBLE_TAP_PILL,
                swipeQuoteEnabled = true,
                momentsTapDetailEnabled = true,
                momentsCollapseSnapBack = true
            ),
            isBuiltIn = true
        )
    )

    fun listBuiltInPacks(): List<DxThemePack> = BUILT_IN_PACKS

    fun findBuiltInPack(id: String): DxThemePack? =
        BUILT_IN_PACKS.firstOrNull { it.manifest.id == id }

    fun listAvailablePacks(externalDir: File = File(EXTERNAL_THEMES_DIR)): List<DxThemePack> {
        val result = ArrayList<DxThemePack>(BUILT_IN_PACKS)
        val seenIds = result.mapTo(HashSet()) { it.manifest.id }
        for (local in scanLocalThemePacks(externalDir)) {
            if (seenIds.add(local.manifest.id)) {
                result.add(local)
            }
        }
        return result
    }

    fun scanLocalThemePacks(dir: File = File(EXTERNAL_THEMES_DIR)): List<DxThemePack> {
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        val files = dir.listFiles()?.filter {
            it.isFile && (it.name.endsWith(".dxtheme", true) || it.name.endsWith(".json", true))
        }?.sortedBy { it.name.lowercase() } ?: return emptyList()

        val packs = ArrayList<DxThemePack>(files.size)
        for (f in files) {
            parseFromFile(f).onSuccess { packs.add(it) }
        }
        return packs
    }

    fun parseFromFile(file: File): Result<DxThemePack> = runCatching {
        require(file.isFile && file.canRead()) { "主题包文件不存在或不可读：${file.name}" }
        val len = file.length()
        require(len in 2L..MAX_ZIP_TOTAL_BYTES.toLong()) { "主题包体积异常（$len 字节）" }

        val magic = ByteArray(4)
        val read = file.inputStream().use { it.read(magic) }
        val isZip = read >= 2 && magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte()
        if (isZip) {
            parseFromZipBytes(file.readBytes(), sourcePath = file.absolutePath).getOrThrow()
        } else {
            require(len <= MAX_MANIFEST_BYTES) { "JSON 主题清单超过 ${MAX_MANIFEST_BYTES / 1024}KB 限制" }
            val text = file.readText(Charsets.UTF_8)
            parseFromJson(text, sourcePath = file.absolutePath, isBuiltIn = false).getOrThrow()
        }
    }

    fun parseFromJson(
        rawJson: String,
        sourcePath: String = "",
        isBuiltIn: Boolean = false
    ): Result<DxThemePack> = runCatching {
        val rawBytes = rawJson.toByteArray(Charsets.UTF_8)
        require(rawBytes.size in 2..MAX_MANIFEST_BYTES) { "主题清单体积超出安全上限" }
        val root = JSONObject(rawJson)
        val manifestObj = root.optJSONObject("manifest") ?: root
        val manifest = parseManifest(manifestObj)
        val tokens = root.optJSONObject("tokens")?.let { parseTokens(it) } ?: ThemeTokens()
        val layout = root.optJSONObject("layout")?.let { parseLayout(it) } ?: ThemeLayout()
        val motion = root.optJSONObject("motion")?.let { parseMotion(it) } ?: ThemeMotion()
        val interactions = root.optJSONObject("interactions")?.let { parseInteractions(it) } ?: ThemeInteractions()
        val assets = (root.optJSONObject("assets") ?: root.optJSONObject("patterns"))
            ?.let { parseAssets(it, archiveEntries = null) } ?: ThemeAssets()

        DxThemePack(
            manifest = manifest,
            tokens = tokens,
            layout = layout,
            motion = motion,
            interactions = interactions,
            assets = assets,
            sourcePath = sourcePath,
            isBuiltIn = isBuiltIn
        )
    }

    fun parseFromZipBytes(
        zipBytes: ByteArray,
        sourcePath: String = ""
    ): Result<DxThemePack> = runCatching {
        require(zipBytes.size in 22..MAX_ZIP_TOTAL_BYTES) { "ZIP 主题包体积不合法" }

        val jsonEntries = LinkedHashMap<String, String>()
        val allEntryPaths = LinkedHashSet<String>()
        var entryCount = 0
        var totalBytes = 0L

        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                require(entryCount <= MAX_ZIP_ENTRIES) { "主题包内文件数量超过上限 ($MAX_ZIP_ENTRIES)" }

                val normalizedName = entry.name.trimEnd('/')
                if (entry.isDirectory) {
                    if (normalizedName.isNotEmpty()) {
                        validateSafeDirectoryPath(normalizedName)
                    }
                    zis.closeEntry()
                    continue
                }

                validateSafeRelativePath(normalizedName)
                require(allEntryPaths.add(normalizedName)) { "主题包存在重复路径：$normalizedName" }

                val limit = if (normalizedName.endsWith(".json", true)) MAX_MANIFEST_BYTES else MAX_ZIP_ENTRY_BYTES
                val buf = ByteArray(4096)
                val out = ByteArrayOutputStream()
                var entrySize = 0L
                while (true) {
                    val n = zis.read(buf)
                    if (n <= 0) break
                    entrySize += n
                    totalBytes += n
                    require(entrySize <= limit) { "主题包单文件超限：$normalizedName" }
                    require(totalBytes <= MAX_ZIP_TOTAL_BYTES) { "主题包解压总大小超限（防压缩炸弹）" }
                    if (normalizedName.endsWith(".json", true)) {
                        out.write(buf, 0, n)
                    }
                }
                if (normalizedName.endsWith(".json", true)) {
                    jsonEntries[normalizedName] = out.toString(Charsets.UTF_8.name())
                }
                zis.closeEntry()
            }
        }

        val manifestRaw = jsonEntries["manifest.json"]
            ?: throw IllegalArgumentException("主题包缺少必需的 manifest.json")
        val manifestRoot = JSONObject(manifestRaw)
        val manifestObj = manifestRoot.optJSONObject("manifest") ?: manifestRoot
        val manifest = parseManifest(manifestObj)

        val tokensObj = mergeJsonObjects(manifestRoot.optJSONObject("tokens"), jsonEntries["tokens.json"]?.let(::JSONObject))
        val layoutObj = mergeJsonObjects(manifestRoot.optJSONObject("layout"), jsonEntries["layout.json"]?.let(::JSONObject))
        val motionObj = mergeJsonObjects(manifestRoot.optJSONObject("motion"), jsonEntries["motion.json"]?.let(::JSONObject))
        val interactionsObj = mergeJsonObjects(
            manifestRoot.optJSONObject("interactions"),
            jsonEntries["interactions.json"]?.let(::JSONObject)
        )
        val assetsObj = mergeJsonObjects(
            manifestRoot.optJSONObject("assets") ?: manifestRoot.optJSONObject("patterns"),
            (jsonEntries["assets.json"] ?: jsonEntries["patterns.json"])?.let(::JSONObject)
        )

        DxThemePack(
            manifest = manifest,
            tokens = tokensObj?.let { parseTokens(it) } ?: ThemeTokens(),
            layout = layoutObj?.let { parseLayout(it) } ?: ThemeLayout(),
            motion = motionObj?.let { parseMotion(it) } ?: ThemeMotion(),
            interactions = interactionsObj?.let { parseInteractions(it) } ?: ThemeInteractions(),
            assets = assetsObj?.let { parseAssets(it, archiveEntries = allEntryPaths) } ?: ThemeAssets(),
            sourcePath = sourcePath,
            isBuiltIn = false
        )
    }

    internal fun validateSafeRelativePath(path: String) {
        require(path.isNotBlank() && path.length <= 160) { "非法资源路径：$path" }
        require(!path.startsWith("/") && !path.startsWith("\\")) { "禁止绝对路径：$path" }
        require(!path.contains('\\') && !path.contains('\u0000') && !path.contains(':')) {
            "路径包含非法字符：$path"
        }
        val lower = path.lowercase()
        require(!lower.contains("%2e") && !lower.contains("%2f") && !lower.contains("%5c")) {
            "禁止 URL 编码路径穿越：$path"
        }
        val segments = path.split('/')
        require(segments.size in 1..6) { "路径层级过深：$path" }
        for (seg in segments) {
            require(seg.isNotEmpty() && seg != "." && seg != "..") { "禁止路径穿越（..）：$path" }
            require(seg.none { it.code < 0x20 }) { "路径包含控制字符：$path" }
        }
        val fileName = segments.last()
        val ext = fileName.substringAfterLast('.', "").lowercase()
        require(ext.isNotEmpty()) { "文件缺少扩展名：$path" }
        require(ext !in FORBIDDEN_EXTENSIONS) { "安全拦截：禁止主题包携带可执行/二进制代码文件（.$ext）" }
        require(ext in ALLOWED_ASSET_EXTENSIONS) { "不支持的主题资源格式（.$ext）：$path" }
    }

    private fun validateSafeDirectoryPath(path: String) {
        require(path.length <= 160 && !path.startsWith("/") && !path.contains('\\') && !path.contains(':')) {
            "非法目录路径：$path"
        }
        val lower = path.lowercase()
        require(!lower.contains("%2e")) { "禁止目录穿越：$path" }
        val segments = path.split('/')
        require(segments.size <= 5) { "目录层级过深：$path" }
        for (seg in segments) {
            require(seg.isNotEmpty() && seg != "." && seg != "..") { "禁止目录穿越（..）：$path" }
        }
    }

    fun parseAndValidateColorHex(raw: String): Int {
        val trimmed = raw.trim()
        require(HEX_RGB_REGEX.matches(trimmed)) { "颜色格式无效（需 #RRGGBB 或 #AARRGGBB）：$raw" }
        val hex = trimmed.substring(1)
        val parsed = hex.toLong(16)
        return if (hex.length == 6) {
            (0xFF000000L or parsed).toInt()
        } else {
            parsed.toInt()
        }
    }

    fun parseAndValidateBezier(arr: JSONArray): CubicBezier {
        require(arr.length() == 4) { "贝塞尔曲线必须包含 4 个控制点 [x1, y1, x2, y2]" }
        val x1 = arr.getDouble(0).toFloat()
        val y1 = arr.getDouble(1).toFloat()
        val x2 = arr.getDouble(2).toFloat()
        val y2 = arr.getDouble(3).toFloat()
        require(x1.isFinite() && y1.isFinite() && x2.isFinite() && y2.isFinite()) { "贝塞尔曲线数值无效" }
        require(x1 in 0f..1f && x2 in 0f..1f) { "贝塞尔曲线 x1/x2 必须在 [0, 1] 范围内" }
        require(y1 in -2f..3f && y2 in -2f..3f) { "贝塞尔曲线 y1/y2 超出安全范围 [-2, 3]" }
        return CubicBezier(x1, y1, x2, y2)
    }

    private fun parseManifest(o: JSONObject): ThemeManifest {
        val id = o.optString("id", "").trim()
        require(ID_REGEX.matches(id)) { "主题 ID 不合法（仅允许 2-48 位小写字母、数字、下划线或连字符）：$id" }
        val name = o.optString("name", "").trim()
        require(name.isNotEmpty() && name.length <= 64) { "主题名称不能为空且不超过 64 字符" }
        val author = o.optString("author", "Unknown").trim().take(48).ifBlank { "Unknown" }
        val version = o.optString("version", "1.0.0").trim()
        require(version.isNotEmpty() && version.length <= 32) { "主题版本号无效" }
        val schema = o.optInt("engineSchema", CURRENT_ENGINE_SCHEMA)
        require(schema in 1..MAX_SUPPORTED_SCHEMA) {
            "不支持的主题包引擎协议版本 engineSchema=$schema（当前支持 1..$MAX_SUPPORTED_SCHEMA）"
        }
        val minCore = o.optString("minDxCoreVersion", "1.0.0").trim().take(32)
        val desc = o.optString("description", "").trim().take(240)
        val previewHex = o.optString("previewAccentHex", "").trim().takeIf { it.isNotEmpty() }?.also {
            parseAndValidateColorHex(it)
        }
        val tagsArr = o.optJSONArray("tags")
        val tags = if (tagsArr != null) {
            (0 until minOf(tagsArr.length(), 8)).mapNotNull {
                tagsArr.optString(it).trim().take(16).takeIf(String::isNotEmpty)
            }
        } else {
            emptyList()
        }
        return ThemeManifest(
            id = id,
            name = name,
            author = author,
            version = version,
            description = desc,
            minDxCoreVersion = minCore,
            engineSchema = schema,
            tags = tags,
            previewAccentHex = previewHex
        )
    }

    private fun parseTokens(o: JSONObject): ThemeTokens {
        val mode = optEnum(o, "appearanceMode", VALID_MODES)
        val accent = optEnum(o, "accentPreset", VALID_ACCENTS)
        val customRgb = o.optString("customAccentRgbHex", "").trim().takeIf { it.isNotEmpty() }?.also {
            parseAndValidateColorHex(it)
        }
        val redPacket = optEnum(o, "redPacketCardStyle", VALID_RED_PACKET_STYLES)
        val pattern = optEnum(o, "patternStyle", VALID_PATTERNS)
        val patternTint = optEnum(o, "patternTint", VALID_PATTERN_TINTS)

        return ThemeTokens(
            appearanceMode = mode,
            accentPreset = accent,
            customAccentRgbHex = customRgb,
            strokeLevel = optIntInRange(o, "strokeLevel", 0..2),
            cardRadiusDp = optIntInRange(o, "cardRadiusDp", 0..36),
            cardOpacityPct = optIntInRange(o, "cardOpacityPct", 0..100),
            avatarRadiusPct = optIntInRange(o, "avatarRadiusPct", 0..50),
            uiScalePct = optIntInRange(o, "uiScalePct", 80..125),
            fontScalePct = optIntInRange(o, "fontScalePct", 80..130),
            redPacketCardStyle = redPacket,
            patternStyle = pattern,
            patternTint = patternTint,
            patternScalePct = optIntInRange(o, "patternScalePct", 35..250),
            patternWeightPct = optIntInRange(o, "patternWeightPct", 35..250),
            patternOpacityPct = optIntInRange(o, "patternOpacityPct", 0..100),
            patternSaturationPct = optIntInRange(o, "patternSaturationPct", 0..100),
            wallpaperBlurLevel = optIntInRange(o, "wallpaperBlurLevel", 0..100),
            veilPercent = optIntInRange(o, "veilPercent", 0..95),
            darkOverrides = parseColorTokenMap(o.optJSONObject("darkOverrides")),
            lightOverrides = parseColorTokenMap(o.optJSONObject("lightOverrides"))
        )
    }

    private fun parseLayout(o: JSONObject): ThemeLayout = ThemeLayout(
        bannerStyle = optEnum(o, "bannerStyle", VALID_BANNER_STYLES),
        bannerDisplayMode = optEnum(o, "bannerDisplayMode", VALID_BANNER_MODES),
        bannerHeightPct = optIntInRange(o, "bannerHeightPct", 60..160),
        bannerScalePct = optIntInRange(o, "bannerScalePct", 60..140),
        bannerCapsuleHeightDp = optIntInRange(o, "bannerCapsuleHeightDp", 24..72),
        bannerCapsuleRadiusPct = optIntInRange(o, "bannerCapsuleRadiusPct", 0..50),
        bannerCapsuleOpacityPct = optIntInRange(o, "bannerCapsuleOpacityPct", 0..100),
        bannerCapsuleGapDp = optIntInRange(o, "bannerCapsuleGapDp", 0..32),
        bannerCapsuleStrokeLevel = optIntInRange(o, "bannerCapsuleStrokeLevel", 0..3),
        dockHeightDp = optIntInRange(o, "dockHeightDp", 38..88),
        dockWidthPct = optIntInRange(o, "dockWidthPct", 55..100),
        dockScalePct = optIntInRange(o, "dockScalePct", 65..135),
        dockPlusButton = optNullableBool(o, "dockPlusButton"),
        leftHandedDock = optNullableBool(o, "leftHandedDock"),
        chatCardMarginXPct = optIntInRange(o, "chatCardMarginXPct", 0..18),
        chatCardGapYPct = optIntInRange(o, "chatCardGapYPct", 0..16),
        chatCardRadiusMode = optIntInRange(o, "chatCardRadiusMode", 0..2),
        pinnedStar = optNullableBool(o, "pinnedStar"),
        chatCapsuleChrome = optNullableBool(o, "chatCapsuleChrome"),
        chatCapsuleOpacityPct = optIntInRange(o, "chatCapsuleOpacityPct", 0..100),
        chatChromePeek = optNullableBool(o, "chatChromePeek"),
        momentsPhotoLayout = optEnum(o, "momentsPhotoLayout", VALID_MOMENTS_LAYOUTS),
        momentsMaxTextLines = optIntInRange(o, "momentsMaxTextLines", 0..20),
        momentsCommentSymbol = optEnum(o, "momentsCommentSymbol", VALID_COMMENT_SYMBOLS),
        momentsCommentContainer = optEnum(o, "momentsCommentContainer", VALID_COMMENT_CONTAINERS),
        momentsCommentRadiusDp = optIntInRange(o, "momentsCommentRadiusDp", 0..28)
    )

    private fun parseMotion(o: JSONObject): ThemeMotion = ThemeMotion(
        chatTransitionStyle = optEnum(o, "chatTransitionStyle", VALID_CHAT_TRANSITIONS),
        chatTransitionSpeedPct = optIntInRange(o, "chatTransitionSpeedPct", 40..250),
        sendAnimStyle = optEnum(o, "sendAnimStyle", VALID_SEND_ANIMS),
        bubbleAnimSpeedPct = optIntInRange(o, "bubbleAnimSpeedPct", 40..250),
        inputPopAnim = optNullableBool(o, "inputPopAnim"),
        inputDeleteParticles = optNullableBool(o, "inputDeleteParticles"),
        typingWave = optNullableBool(o, "typingWave"),
        voiceWave = optNullableBool(o, "voiceWave"),
        headerMorph = optNullableBool(o, "headerMorph"),
        openingAnimPreset = optEnum(o, "openingAnimPreset", VALID_OPENING_ANIMS),
        bubbleCurve = o.optJSONArray("bubbleCurve")?.let(::parseAndValidateBezier),
        transitionCurve = o.optJSONArray("transitionCurve")?.let(::parseAndValidateBezier),
        switchCurve = o.optJSONArray("switchCurve")?.let(::parseAndValidateBezier)
    )

    private fun parseInteractions(o: JSONObject): ThemeInteractions = ThemeInteractions(
        doubleTapBubbleMode = optEnum(o, "doubleTapBubbleMode", VALID_DOUBLE_TAP_MODES),
        swipeQuoteEnabled = optNullableBool(o, "swipeQuoteEnabled"),
        momentsTapDetailEnabled = optNullableBool(o, "momentsTapDetailEnabled"),
        momentsCollapseSnapBack = optNullableBool(o, "momentsCollapseSnapBack"),
        bannerWeatherAlert = optNullableBool(o, "bannerWeatherAlert"),
        bannerCourseAlert = optNullableBool(o, "bannerCourseAlert")
    )

    private fun parseAssets(o: JSONObject, archiveEntries: Set<String>?): ThemeAssets {
        fun readAssetPath(key: String): String? {
            if (!o.has(key) || o.isNull(key)) return null
            val p = o.optString(key, "").trim()
            if (p.isEmpty()) return null
            validateSafeRelativePath(p)
            if (archiveEntries != null) {
                require(p in archiveEntries) { "主题包引用的资源不存在：$p" }
            }
            return p
        }
        val icons = LinkedHashMap<String, String>()
        val iconsObj = o.optJSONObject("iconOverrides")
        if (iconsObj != null) {
            val keys = iconsObj.keys()
            var count = 0
            while (keys.hasNext()) {
                val slot = keys.next().trim()
                require(++count <= 64) { "自定义图标覆写数量超出限制 (64)" }
                require(slot.matches(Regex("^[a-zA-Z0-9_\\-]{1,40}$"))) { "非法图标槽位名：$slot" }
                val v = iconsObj.optString(slot, "").trim()
                require(v.isNotEmpty() && v.length <= 2048) { "图标槽位内容异常：$slot" }
                if (v.contains("/") || v.endsWith(".svg", true)) {
                    validateSafeRelativePath(v)
                    if (archiveEntries != null) {
                        require(v in archiveEntries) { "图标资源缺失：$v" }
                    }
                }
                icons[slot] = v
            }
        }
        return ThemeAssets(
            wallpaperEntry = readAssetPath("wallpaper"),
            fontEntry = readAssetPath("font"),
            outgoingBubble9Patch = readAssetPath("outgoingBubble9Patch"),
            incomingBubble9Patch = readAssetPath("incomingBubble9Patch"),
            iconOverrides = icons
        )
    }

    private fun parseColorTokenMap(o: JSONObject?): Map<String, String> {
        if (o == null) return emptyMap()
        val out = LinkedHashMap<String, String>()
        val keys = o.keys()
        var count = 0
        while (keys.hasNext()) {
            val k = keys.next().trim()
            require(++count <= 48) { "色板覆盖项超出上限 (48)" }
            val v = o.optString(k, "").trim()
            parseAndValidateColorHex(v)
            out[k] = v
        }
        return out
    }

    private fun optEnum(o: JSONObject, key: String, allowed: Set<String>): String? {
        if (!o.has(key) || o.isNull(key)) return null
        val v = o.optString(key, "").trim()
        require(v in allowed) { "字段 $key 的值 '$v' 不在允许列表 $allowed 内" }
        return v
    }

    private fun optIntInRange(o: JSONObject, key: String, range: IntRange): Int? {
        if (!o.has(key) || o.isNull(key)) return null
        val raw = o.opt(key)
        require(raw is Number) { "字段 $key 必须为整数" }
        val v = raw.toInt()
        require(v in range) { "字段 $key=$v 超出安全范围 $range" }
        return v
    }

    private fun optNullableBool(o: JSONObject, key: String): Boolean? {
        if (!o.has(key) || o.isNull(key)) return null
        val raw = o.opt(key)
        require(raw is Boolean) { "字段 $key 必须为布尔值" }
        return raw
    }

    private fun mergeJsonObjects(base: JSONObject?, override: JSONObject?): JSONObject? {
        if (base == null && override == null) return null
        val merged = JSONObject()
        if (base != null) {
            val it = base.keys()
            while (it.hasNext()) {
                val k = it.next()
                merged.put(k, base.get(k))
            }
        }
        if (override != null) {
            val it = override.keys()
            while (it.hasNext()) {
                val k = it.next()
                merged.put(k, override.get(k))
            }
        }
        return merged
    }

    fun applyThemePack(
        pack: DxThemePack,
        config: DxConfig,
        context: Context? = null
    ): ApplyThemeResult {
        val existingBackup = loadBackupSnapshot(config, context)
        val backupCode = if (existingBackup == null && config.getActiveThemePackId().isEmpty()) {
            DxConfigShareCodec.exportCode(config).also {
                saveBackupSnapshot(config, context, it)
            }
        } else {
            existingBackup
        }

        var count = 0
        val t = pack.tokens
        t.appearanceMode?.let { config.setGlobalBgMonetMode(it); count++ }
        t.accentPreset?.let { config.setDotLineAccent(it); count++ }
        t.customAccentRgbHex?.let { hex ->
            config.setDotLineCustomAccentRgb(parseAndValidateColorHex(hex))
            if (t.accentPreset == null) config.setDotLineAccent(DxConfig.ACCENT_CUSTOM_RGB)
            count++
        }
        t.strokeLevel?.let { config.setDotLineStrokeLevel(it); count++ }
        t.cardRadiusDp?.let { config.setGlobalCardRadiusDp(it); count++ }
        t.cardOpacityPct?.let { config.setMomentsCardOpacityPct(it); count++ }
        t.avatarRadiusPct?.let { config.setGlobalAvatarRadiusPct(it); count++ }
        t.uiScalePct?.let { config.setUiScalePct(it); count++ }
        t.fontScalePct?.let { config.setFontScalePct(it); count++ }
        t.redPacketCardStyle?.let { config.setRedPacketCardStyle(it); count++ }
        t.patternStyle?.let { config.setCanvasPatternStyle(it); count++ }
        t.patternTint?.let { config.setCanvasPatternTintPreset(it); count++ }
        t.patternScalePct?.let { config.setCanvasPatternScalePct(it); count++ }
        t.patternWeightPct?.let { config.setCanvasPatternWeightPct(it); count++ }
        t.patternOpacityPct?.let { config.setCanvasPatternOpacityPct(it); count++ }
        t.patternSaturationPct?.let { config.setCanvasPatternSaturationPct(it); count++ }
        t.wallpaperBlurLevel?.let { config.setWallpaperBlurLevel(it); count++ }
        t.veilPercent?.let { config.setGlobalBgVeilPercent(it); count++ }

        val l = pack.layout
        l.bannerStyle?.let { config.setBannerStyle(it); count++ }
        l.bannerDisplayMode?.let { config.setBannerDisplayMode(it); count++ }
        l.bannerHeightPct?.let { config.setBannerHeightPct(it); count++ }
        l.bannerScalePct?.let { config.setBannerScalePct(it); count++ }
        l.bannerCapsuleHeightDp?.let { config.setBannerCapsuleHeightDp(it); count++ }
        l.bannerCapsuleRadiusPct?.let { config.setBannerCapsuleRadiusPct(it); count++ }
        l.bannerCapsuleOpacityPct?.let { config.setBannerCapsuleOpacityPct(it); count++ }
        l.bannerCapsuleGapDp?.let { config.setBannerCapsuleGapDp(it); count++ }
        l.bannerCapsuleStrokeLevel?.let { config.setBannerCapsuleStrokeLevel(it); count++ }
        l.dockHeightDp?.let { config.setDockHeightDp(it); count++ }
        l.dockWidthPct?.let { config.setDockWidthPct(it); count++ }
        l.dockScalePct?.let { config.setDockScalePct(it); count++ }
        l.dockPlusButton?.let { config.setDockPlusButtonEnabled(it); count++ }
        l.leftHandedDock?.let { config.setGlobalBgLeftHanded(it); count++ }
        l.chatCardMarginXPct?.let { config.setChatCardMarginXPct(it); count++ }
        l.chatCardGapYPct?.let { config.setChatCardGapYPct(it); count++ }
        l.chatCardRadiusMode?.let { config.setChatCardRadiusMode(it); count++ }
        l.pinnedStar?.let { config.setPinnedStarEnabled(it); count++ }
        l.chatCapsuleChrome?.let { config.setChatCapsuleChromeEnabled(it); count++ }
        l.chatCapsuleOpacityPct?.let { config.setChatCapsuleOpacityPct(it); count++ }
        l.chatChromePeek?.let { config.setChatChromePeekEnabled(it); count++ }
        l.momentsPhotoLayout?.let { config.setMomentsPhotoLayout(it); count++ }
        l.momentsMaxTextLines?.let { config.setMomentsMaxTextLines(it); count++ }
        l.momentsCommentSymbol?.let { config.setMomentsCommentSymbolStyle(it); count++ }
        l.momentsCommentContainer?.let { config.setMomentsCommentContainerStyle(it); count++ }
        l.momentsCommentRadiusDp?.let { config.setMomentsCommentRadiusDp(it); count++ }

        val m = pack.motion
        m.chatTransitionStyle?.let { config.setChatTransitionStyle(it); count++ }
        m.chatTransitionSpeedPct?.let { config.setChatTransitionSpeedPct(it); count++ }
        m.sendAnimStyle?.let { config.setSendAnimStyle(it); count++ }
        m.bubbleAnimSpeedPct?.let { config.setBubbleAnimSpeedPct(it); count++ }
        m.inputPopAnim?.let { config.setInputPopAnimEnabled(it); count++ }
        m.inputDeleteParticles?.let { config.setInputDeleteParticlesEnabled(it); count++ }
        m.typingWave?.let { config.setTypingWaveEnabled(it); count++ }
        m.voiceWave?.let { config.setVoiceWaveEnabled(it); count++ }
        m.headerMorph?.let { config.setHeaderMorphEnabled(it); count++ }
        m.openingAnimPreset?.let { config.setOpeningAnimPreset(it); count++ }

        val inter = pack.interactions
        inter.doubleTapBubbleMode?.let { config.setDoubleTapBubbleMode(it); count++ }
        inter.swipeQuoteEnabled?.let { config.setSwipeQuoteEnabled(it); count++ }
        inter.momentsTapDetailEnabled?.let { config.setMomentsTapDetailEnabled(it); count++ }
        inter.momentsCollapseSnapBack?.let { config.setMomentsCollapseSnapBackEnabled(it); count++ }
        inter.bannerWeatherAlert?.let { config.setBannerWeatherAlertEnabled(it); count++ }
        inter.bannerCourseAlert?.let { config.setBannerCourseAlertEnabled(it); count++ }

        config.setActiveThemePackId(pack.manifest.id)
        config.setActiveThemePackPath(pack.sourcePath)
        activeThemePack = pack

        return ApplyThemeResult(
            packId = pack.manifest.id,
            packName = pack.manifest.name,
            appliedFields = count,
            backupSnapshotCode = backupCode,
            summary = "已应用主题「${pack.manifest.name}」（生效 $count 项视觉与交互配置）"
        )
    }

    fun restoreDefaultDotLineTheme(
        config: DxConfig,
        context: Context? = null
    ): RestoreThemeResult {
        val backup = loadBackupSnapshot(config, context)
        clearBackupSnapshot(config, context)
        activeThemePack = null

        if (!backup.isNullOrBlank()) {
            val res = DxConfigShareCodec.importCode(backup, config)
            config.setActiveThemePackId("")
            config.setActiveThemePackPath("")
            if (res.isSuccess) {
                return RestoreThemeResult(
                    restoredFromSnapshot = true,
                    summary = "已恢复至切换主题前的默认 Dot-Line 配置"
                )
            }
        }

        val defaultPack = findBuiltInPack(BUILTIN_DEFAULT_ID)!!
        applyBuiltInBaselineWithoutSnapshot(defaultPack, config)
        config.setActiveThemePackId("")
        config.setActiveThemePackPath("")
        return RestoreThemeResult(
            restoredFromSnapshot = false,
            summary = "已恢复内置默认 Dot-Line 主题"
        )
    }

    fun hasRollbackSnapshot(config: DxConfig, context: Context? = null): Boolean =
        !loadBackupSnapshot(config, context).isNullOrBlank()

    fun exportCurrentConfigAsThemeJson(
        config: DxConfig,
        id: String,
        name: String,
        author: String = "DX User",
        version: String = "1.0.0",
        description: String = ""
    ): String {
        require(ID_REGEX.matches(id.trim())) { "主题 ID 格式不合法：$id" }
        val accentHex = String.format("#%06X", config.getDotLineCustomAccentRgb() and 0x00FFFFFF)
        val root = JSONObject()
        root.put(
            "manifest",
            JSONObject()
                .put("id", id.trim())
                .put("name", name.trim().ifBlank { id.trim() })
                .put("author", author.trim().ifBlank { "DX User" })
                .put("version", version.trim().ifBlank { "1.0.0" })
                .put("description", description.trim())
                .put("minDxCoreVersion", "1.0.0")
                .put("engineSchema", CURRENT_ENGINE_SCHEMA)
                .put("previewAccentHex", accentHex)
        )
        root.put(
            "tokens",
            JSONObject()
                .put("appearanceMode", config.getGlobalBgMonetMode())
                .put("accentPreset", config.getDotLineAccent())
                .put("customAccentRgbHex", accentHex)
                .put("strokeLevel", config.getDotLineStrokeLevel())
                .put("cardRadiusDp", config.getGlobalCardRadiusDp())
                .put("cardOpacityPct", config.getMomentsCardOpacityPct())
                .put("avatarRadiusPct", config.getGlobalAvatarRadiusPct())
                .put("uiScalePct", config.getUiScalePct())
                .put("fontScalePct", config.getFontScalePct())
                .put("redPacketCardStyle", config.getRedPacketCardStyle())
                .put("patternStyle", config.getCanvasPatternStyle())
                .put("patternTint", config.getCanvasPatternTintPreset())
                .put("patternScalePct", config.getCanvasPatternScalePct())
                .put("patternWeightPct", config.getCanvasPatternWeightPct())
                .put("patternOpacityPct", config.getCanvasPatternOpacityPct())
                .put("patternSaturationPct", config.getCanvasPatternSaturationPct())
                .put("wallpaperBlurLevel", config.getWallpaperBlurLevel())
                .put("veilPercent", config.getGlobalBgVeilPercent())
        )
        root.put(
            "layout",
            JSONObject()
                .put("bannerStyle", config.getBannerStyle())
                .put("bannerDisplayMode", config.getBannerDisplayMode())
                .put("bannerHeightPct", config.getBannerHeightPct())
                .put("bannerScalePct", config.getBannerScalePct())
                .put("bannerCapsuleHeightDp", config.getBannerCapsuleHeightDp())
                .put("bannerCapsuleRadiusPct", config.getBannerCapsuleRadiusPct())
                .put("bannerCapsuleOpacityPct", config.getBannerCapsuleOpacityPct())
                .put("bannerCapsuleGapDp", config.getBannerCapsuleGapDp())
                .put("bannerCapsuleStrokeLevel", config.getBannerCapsuleStrokeLevel())
                .put("dockHeightDp", config.getDockHeightDp())
                .put("dockWidthPct", config.getDockWidthPct())
                .put("dockScalePct", config.getDockScalePct())
                .put("dockPlusButton", config.isDockPlusButtonEnabled())
                .put("leftHandedDock", config.isGlobalBgLeftHanded())
                .put("chatCardMarginXPct", config.getChatCardMarginXPct())
                .put("chatCardGapYPct", config.getChatCardGapYPct())
                .put("chatCardRadiusMode", config.getChatCardRadiusMode())
                .put("pinnedStar", config.isPinnedStarEnabled())
                .put("chatCapsuleChrome", config.isChatCapsuleChromeEnabled())
                .put("chatCapsuleOpacityPct", config.getChatCapsuleOpacityPct())
                .put("chatChromePeek", config.isChatChromePeekEnabled())
                .put("momentsPhotoLayout", config.getMomentsPhotoLayout())
                .put("momentsMaxTextLines", config.getMomentsMaxTextLines())
                .put("momentsCommentSymbol", config.getMomentsCommentSymbolStyle())
                .put("momentsCommentContainer", config.getMomentsCommentContainerStyle())
                .put("momentsCommentRadiusDp", config.getMomentsCommentRadiusDp())
        )
        root.put(
            "motion",
            JSONObject()
                .put("chatTransitionStyle", config.getChatTransitionStyle())
                .put("chatTransitionSpeedPct", config.getChatTransitionSpeedPct())
                .put("sendAnimStyle", config.getSendAnimStyle())
                .put("bubbleAnimSpeedPct", config.getBubbleAnimSpeedPct())
                .put("inputPopAnim", config.isInputPopAnimEnabled())
                .put("inputDeleteParticles", config.isInputDeleteParticlesEnabled())
                .put("typingWave", config.isTypingWaveEnabled())
                .put("voiceWave", config.isVoiceWaveEnabled())
                .put("headerMorph", config.isHeaderMorphEnabled())
                .put("openingAnimPreset", config.getOpeningAnimPreset())
        )
        root.put(
            "interactions",
            JSONObject()
                .put("doubleTapBubbleMode", config.getDoubleTapBubbleMode())
                .put("swipeQuoteEnabled", config.isSwipeQuoteEnabled())
                .put("momentsTapDetailEnabled", config.isMomentsTapDetailEnabled())
                .put("momentsCollapseSnapBack", config.isMomentsCollapseSnapBackEnabled())
                .put("bannerWeatherAlert", config.isBannerWeatherAlertEnabled())
                .put("bannerCourseAlert", config.isBannerCourseAlertEnabled())
        )
        return root.toString(2)
    }

    private fun applyBuiltInBaselineWithoutSnapshot(pack: DxThemePack, config: DxConfig) {
        val t = pack.tokens
        t.appearanceMode?.let(config::setGlobalBgMonetMode)
        t.accentPreset?.let(config::setDotLineAccent)
        t.strokeLevel?.let(config::setDotLineStrokeLevel)
        t.cardRadiusDp?.let(config::setGlobalCardRadiusDp)
        t.cardOpacityPct?.let(config::setMomentsCardOpacityPct)
        t.avatarRadiusPct?.let(config::setGlobalAvatarRadiusPct)
        t.uiScalePct?.let(config::setUiScalePct)
        t.fontScalePct?.let(config::setFontScalePct)
        t.redPacketCardStyle?.let(config::setRedPacketCardStyle)
        t.patternStyle?.let(config::setCanvasPatternStyle)
        t.patternTint?.let(config::setCanvasPatternTintPreset)
        t.patternScalePct?.let(config::setCanvasPatternScalePct)
        t.patternWeightPct?.let(config::setCanvasPatternWeightPct)
        t.patternOpacityPct?.let(config::setCanvasPatternOpacityPct)
        t.patternSaturationPct?.let(config::setCanvasPatternSaturationPct)
        t.wallpaperBlurLevel?.let(config::setWallpaperBlurLevel)
        t.veilPercent?.let(config::setGlobalBgVeilPercent)

        val l = pack.layout
        l.bannerStyle?.let(config::setBannerStyle)
        l.bannerDisplayMode?.let(config::setBannerDisplayMode)
        l.bannerHeightPct?.let(config::setBannerHeightPct)
        l.bannerScalePct?.let(config::setBannerScalePct)
        l.dockHeightDp?.let(config::setDockHeightDp)
        l.dockWidthPct?.let(config::setDockWidthPct)
        l.dockScalePct?.let(config::setDockScalePct)
        l.dockPlusButton?.let(config::setDockPlusButtonEnabled)
        l.chatCardMarginXPct?.let(config::setChatCardMarginXPct)
        l.chatCardGapYPct?.let(config::setChatCardGapYPct)
        l.chatCardRadiusMode?.let(config::setChatCardRadiusMode)
        l.pinnedStar?.let(config::setPinnedStarEnabled)
        l.chatCapsuleChrome?.let(config::setChatCapsuleChromeEnabled)
        l.chatCapsuleOpacityPct?.let(config::setChatCapsuleOpacityPct)
        l.chatChromePeek?.let(config::setChatChromePeekEnabled)
        l.momentsPhotoLayout?.let(config::setMomentsPhotoLayout)
        l.momentsMaxTextLines?.let(config::setMomentsMaxTextLines)
        l.momentsCommentSymbol?.let(config::setMomentsCommentSymbolStyle)
        l.momentsCommentContainer?.let(config::setMomentsCommentContainerStyle)
        l.momentsCommentRadiusDp?.let(config::setMomentsCommentRadiusDp)

        val m = pack.motion
        m.chatTransitionStyle?.let(config::setChatTransitionStyle)
        m.chatTransitionSpeedPct?.let(config::setChatTransitionSpeedPct)
        m.sendAnimStyle?.let(config::setSendAnimStyle)
        m.bubbleAnimSpeedPct?.let(config::setBubbleAnimSpeedPct)
        m.inputPopAnim?.let(config::setInputPopAnimEnabled)
        m.inputDeleteParticles?.let(config::setInputDeleteParticlesEnabled)
        m.typingWave?.let(config::setTypingWaveEnabled)
        m.voiceWave?.let(config::setVoiceWaveEnabled)
        m.headerMorph?.let(config::setHeaderMorphEnabled)

        val inter = pack.interactions
        inter.doubleTapBubbleMode?.let(config::setDoubleTapBubbleMode)
        inter.swipeQuoteEnabled?.let(config::setSwipeQuoteEnabled)
        inter.momentsTapDetailEnabled?.let(config::setMomentsTapDetailEnabled)
        inter.momentsCollapseSnapBack?.let(config::setMomentsCollapseSnapBackEnabled)
    }

    private fun saveBackupSnapshot(config: DxConfig, context: Context?, code: String) {
        memorySnapshots[config] = code
        if (context != null) {
            try {
                context.getSharedPreferences(PREFS_STATE_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(PREF_KEY_BACKUP_CODE, code)
                    .apply()
            } catch (_: Throwable) {
            }
        }
    }

    private fun loadBackupSnapshot(config: DxConfig, context: Context?): String? {
        memorySnapshots[config]?.let { return it }
        if (context != null) {
            try {
                val persisted = context.getSharedPreferences(PREFS_STATE_NAME, Context.MODE_PRIVATE)
                    .getString(PREF_KEY_BACKUP_CODE, null)
                if (!persisted.isNullOrBlank()) return persisted
            } catch (_: Throwable) {
            }
        }
        return null
    }

    private fun clearBackupSnapshot(config: DxConfig, context: Context?) {
        memorySnapshots.remove(config)
        if (context != null) {
            try {
                context.getSharedPreferences(PREFS_STATE_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .remove(PREF_KEY_BACKUP_CODE)
                    .apply()
            } catch (_: Throwable) {
            }
        }
    }
}
