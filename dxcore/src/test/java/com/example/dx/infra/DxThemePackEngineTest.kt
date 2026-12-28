package com.example.dx.infra

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DxThemePackEngineTest {

    private fun buildZipBytes(entries: Map<String, ByteArray>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((name, bytes) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    @Test
    fun builtInPacksAreValidDistinctAndLookupWorks() {
        val packs = DxThemePackEngine.listBuiltInPacks()
        assertEquals(3, packs.size)
        assertNotNull(DxThemePackEngine.findBuiltInPack(DxThemePackEngine.BUILTIN_DEFAULT_ID))
        assertNotNull(DxThemePackEngine.findBuiltInPack(DxThemePackEngine.BUILTIN_MINIMAL_INK_ID))
        assertNotNull(DxThemePackEngine.findBuiltInPack(DxThemePackEngine.BUILTIN_SOFT_AURORA_ID))
        assertNull(DxThemePackEngine.findBuiltInPack("non_existent_pack"))

        val minimal = DxThemePackEngine.findBuiltInPack(DxThemePackEngine.BUILTIN_MINIMAL_INK_ID)!!
        assertEquals(DxConfig.MOMENTS_PHOTO_SIDE_BY_SIDE, minimal.layout.momentsPhotoLayout)

        val aurora = DxThemePackEngine.findBuiltInPack(DxThemePackEngine.BUILTIN_SOFT_AURORA_ID)!!
        assertEquals(DxConfig.RED_PACKET_STYLE_TRANSPARENT, aurora.tokens.redPacketCardStyle)
        assertEquals(DxConfig.BANNER_STYLE_CAPSULE, aurora.layout.bannerStyle)
    }

    @Test
    fun parsesUnifiedJsonManifestAndAppliesToConfig() {
        val json = """
            {
              "manifest": {
                "id": "nordic_paper_v1",
                "name": "北欧纸感 · Nordic Paper",
                "author": "Alice",
                "version": "1.2.0",
                "description": "柔和暖灰极简主题",
                "minDxCoreVersion": "1.0.0",
                "engineSchema": 1,
                "tags": ["极简", "暖灰"],
                "previewAccentHex": "#0EA5E9"
              },
              "tokens": {
                "appearanceMode": "light",
                "accentPreset": "dotline_custom_rgb",
                "customAccentRgbHex": "#0EA5E9",
                "strokeLevel": 2,
                "cardRadiusDp": 20,
                "cardOpacityPct": 85,
                "avatarRadiusPct": 35,
                "uiScalePct": 96,
                "fontScalePct": 108,
                "redPacketCardStyle": "transparent",
                "patternStyle": "cross_grid",
                "patternTint": "cool",
                "darkOverrides": { "cardBg": "#CC121620" },
                "lightOverrides": { "cardBg": "#E6FFFFFF" }
              },
              "layout": {
                "bannerStyle": "capsule",
                "dockHeightDp": 56,
                "chatChromePeek": true,
                "momentsPhotoLayout": "side_by_side",
                "momentsMaxTextLines": 5
              },
              "motion": {
                "chatTransitionStyle": "wipe_rtl",
                "chatTransitionSpeedPct": 135,
                "sendAnimStyle": "fly_up",
                "bubbleAnimSpeedPct": 150,
                "bubbleCurve": [0.22, 1.0, 0.36, 1.0],
                "transitionCurve": [0.18, 0.95, 0.30, 1.0]
              },
              "interactions": {
                "doubleTapBubbleMode": "copy",
                "swipeQuoteEnabled": true
              }
            }
        """.trimIndent()

        val pack = DxThemePackEngine.parseFromJson(json).getOrThrow()
        assertEquals("nordic_paper_v1", pack.manifest.id)
        assertEquals("Alice", pack.manifest.author)
        assertEquals(2, pack.manifest.tags.size)
        assertEquals(0.22f, pack.motion.bubbleCurve!!.x1, 0.001f)
        assertEquals("#CC121620", pack.tokens.darkOverrides["cardBg"])

        val cfg = DxConfig(InMemoryConfigStore())
        val applied = DxThemePackEngine.applyThemePack(pack, cfg)
        assertTrue(applied.appliedFields >= 20)
        assertEquals("nordic_paper_v1", cfg.getActiveThemePackId())
        assertEquals(DxConfig.ACCENT_CUSTOM_RGB, cfg.getDotLineAccent())
        assertEquals(0xFF0EA5E9.toInt(), cfg.getDotLineCustomAccentRgb())
        assertEquals(20, cfg.getGlobalCardRadiusDp())
        assertEquals(96, cfg.getUiScalePct())
        assertEquals(108, cfg.getFontScalePct())
        assertEquals(DxConfig.RED_PACKET_STYLE_TRANSPARENT, cfg.getRedPacketCardStyle())
        assertEquals(DxConfig.BANNER_STYLE_CAPSULE, cfg.getBannerStyle())
        assertTrue(cfg.isChatChromePeekEnabled())
        assertEquals(DxConfig.MOMENTS_PHOTO_SIDE_BY_SIDE, cfg.getMomentsPhotoLayout())
        assertEquals(135, cfg.getChatTransitionSpeedPct())
        assertEquals(150, cfg.getBubbleAnimSpeedPct())
        assertEquals(DxConfig.DOUBLE_TAP_COPY, cfg.getDoubleTapBubbleMode())
        assertEquals(pack.motion.bubbleCurve, DxThemePackEngine.getActiveBubbleCurve())
    }

    @Test
    fun parsesZipDxthemeArchiveWithSplitFilesAndVerifiedAssets() {
        val manifestJson = """
            {
              "id": "forest_breeze",
              "name": "林间微风",
              "author": "DX Community",
              "version": "1.0.0",
              "engineSchema": 1,
              "tokens": { "accentPreset": "dotline_blue" }
            }
        """.trimIndent()
        val tokensJson = """
            {
              "accentPreset": "dotline_green",
              "cardRadiusDp": 16,
              "fontScalePct": 105
            }
        """.trimIndent()
        val assetsJson = """
            {
              "wallpaper": "assets/bg.webp",
              "outgoingBubble9Patch": "assets/bubble_out.9.png",
              "iconOverrides": {
                "tab_chat": "assets/icons/chat.svg"
              }
            }
        """.trimIndent()

        val zip = buildZipBytes(
            mapOf(
                "manifest.json" to manifestJson.toByteArray(Charsets.UTF_8),
                "tokens.json" to tokensJson.toByteArray(Charsets.UTF_8),
                "assets.json" to assetsJson.toByteArray(Charsets.UTF_8),
                "assets/bg.webp" to byteArrayOf(0x52, 0x49, 0x46, 0x46),
                "assets/bubble_out.9.png" to byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47),
                "assets/icons/chat.svg" to "<svg></svg>".toByteArray(Charsets.UTF_8)
            )
        )

        val pack = DxThemePackEngine.parseFromZipBytes(zip, "/themes/forest.dxtheme").getOrThrow()
        assertEquals("forest_breeze", pack.manifest.id)

        assertEquals(DxConfig.ACCENT_GREEN, pack.tokens.accentPreset)
        assertEquals(16, pack.tokens.cardRadiusDp)
        assertEquals(105, pack.tokens.fontScalePct)
        assertEquals("assets/bg.webp", pack.assets.wallpaperEntry)
        assertEquals("assets/bubble_out.9.png", pack.assets.outgoingBubble9Patch)
        assertEquals("assets/icons/chat.svg", pack.assets.iconOverrides["tab_chat"])
        assertEquals("/themes/forest.dxtheme", pack.sourcePath)
    }

    @Test
    fun rejectsPathTraversalExecutableSmugglingAndInvalidSchemas() {
        val validManifest = """{"id":"safe_id","name":"Safe","version":"1.0.0","engineSchema":1}"""
            .toByteArray(Charsets.UTF_8)

        val traversalZip = buildZipBytes(
            mapOf(
                "manifest.json" to validManifest,
                "../evil.json" to "{}".toByteArray()
            )
        )
        assertTrue(DxThemePackEngine.parseFromZipBytes(traversalZip).isFailure)

        val encodedTraversalZip = buildZipBytes(
            mapOf(
                "manifest.json" to validManifest,
                "assets/%2e%2e/escape.png" to byteArrayOf(1, 2, 3)
            )
        )
        assertTrue(DxThemePackEngine.parseFromZipBytes(encodedTraversalZip).isFailure)

        val dexZip = buildZipBytes(
            mapOf(
                "manifest.json" to validManifest,
                "assets/payload.dex" to byteArrayOf(0x64, 0x65, 0x78, 0x0A)
            )
        )
        assertTrue(DxThemePackEngine.parseFromZipBytes(dexZip).isFailure)

        val soZip = buildZipBytes(
            mapOf(
                "manifest.json" to validManifest,
                "lib/libhook.so" to byteArrayOf(0x7F, 0x45, 0x4C, 0x46)
            )
        )
        assertTrue(DxThemePackEngine.parseFromZipBytes(soZip).isFailure)

        val missingAssetZip = buildZipBytes(
            mapOf(
                "manifest.json" to validManifest,
                "assets.json" to """{"wallpaper":"assets/missing.png"}""".toByteArray()
            )
        )
        assertTrue(DxThemePackEngine.parseFromZipBytes(missingAssetZip).isFailure)

        assertTrue(
            DxThemePackEngine.parseFromJson("""{"id":"future","name":"Future","engineSchema":99}""").isFailure
        )
        assertTrue(
            DxThemePackEngine.parseFromJson("""{"id":"zero","name":"Zero","engineSchema":0}""").isFailure
        )

        assertTrue(
            DxThemePackEngine.parseFromJson(
                """{"id":"bad_color","name":"Bad","tokens":{"customAccentRgbHex":"#GGGGGG"}}"""
            ).isFailure
        )
        assertTrue(
            DxThemePackEngine.parseFromJson(
                """{"id":"bad_curve","name":"Bad","motion":{"bubbleCurve":[1.5,0.0,0.5,1.0]}}"""
            ).isFailure
        )
        assertTrue(
            DxThemePackEngine.parseFromJson(
                """{"id":"bad_scale","name":"Bad","tokens":{"fontScalePct":300}}"""
            ).isFailure
        )
        assertTrue(
            DxThemePackEngine.parseFromJson(
                """{"id":"bad_enum","name":"Bad","tokens":{"redPacketCardStyle":"neon_rainbow"}}"""
            ).isFailure
        )

        val huge = """{"id":"huge","name":"Huge","description":"${"a".repeat(300 * 1024)}"}"""
        assertTrue(DxThemePackEngine.parseFromJson(huge).isFailure)
    }

    @Test
    fun rollbackRestoresOriginalUserSettingsAcrossMultipleThemeSwitches() {
        val cfg = DxConfig(InMemoryConfigStore()).apply {
            setFeatureEnabled("anti_revoke", true)
            setFeatureEnabled("global_bg", true)
            setDotLineAccent(DxConfig.ACCENT_ROSE)
            setGlobalCardRadiusDp(15)
            setFontScalePct(112)
            setBubbleAnimSpeedPct(125)
            setRedPacketCardStyle(DxConfig.RED_PACKET_STYLE_SOLID)
            setMomentsPhotoLayout(DxConfig.MOMENTS_PHOTO_GRID)
        }

        val packA = DxThemePackEngine.findBuiltInPack(DxThemePackEngine.BUILTIN_MINIMAL_INK_ID)!!
        val resA = DxThemePackEngine.applyThemePack(packA, cfg)
        assertNotNull(resA.backupSnapshotCode)
        assertTrue(DxThemePackEngine.hasRollbackSnapshot(cfg))
        assertEquals(DxConfig.ACCENT_SLATE, cfg.getDotLineAccent())
        assertEquals(DxConfig.MOMENTS_PHOTO_SIDE_BY_SIDE, cfg.getMomentsPhotoLayout())
        assertEquals(95, cfg.getFontScalePct())

        val packB = DxThemePackEngine.findBuiltInPack(DxThemePackEngine.BUILTIN_SOFT_AURORA_ID)!!
        val resB = DxThemePackEngine.applyThemePack(packB, cfg)
        assertEquals(resA.backupSnapshotCode, resB.backupSnapshotCode)
        assertEquals(DxConfig.MONET_MODE_DARK, cfg.getGlobalBgMonetMode())
        assertEquals(DxConfig.RED_PACKET_STYLE_TRANSPARENT, cfg.getRedPacketCardStyle())

        val restored = DxThemePackEngine.restoreDefaultDotLineTheme(cfg)
        assertTrue(restored.restoredFromSnapshot)
        assertFalse(DxThemePackEngine.hasRollbackSnapshot(cfg))
        assertEquals("", cfg.getActiveThemePackId())
        assertEquals("", cfg.getActiveThemePackPath())
        assertTrue(cfg.isFeatureEnabled("anti_revoke"))
        assertEquals(DxConfig.ACCENT_ROSE, cfg.getDotLineAccent())
        assertEquals(15, cfg.getGlobalCardRadiusDp())
        assertEquals(112, cfg.getFontScalePct())
        assertEquals(125, cfg.getBubbleAnimSpeedPct())
        assertEquals(DxConfig.RED_PACKET_STYLE_SOLID, cfg.getRedPacketCardStyle())
        assertEquals(DxConfig.MOMENTS_PHOTO_GRID, cfg.getMomentsPhotoLayout())
    }

    @Test
    fun exportCurrentConfigAsThemeJsonAndScanLocalDirectoryWorkSafely() {
        val src = DxConfig(InMemoryConfigStore()).apply {
            setGlobalBgMonetMode(DxConfig.MONET_MODE_DARK)
            setDotLineAccent(DxConfig.ACCENT_VIOLET)
            setGlobalCardRadiusDp(24)
            setFontScalePct(110)
            setBubbleAnimSpeedPct(145)
            setRedPacketCardStyle(DxConfig.RED_PACKET_STYLE_TRANSPARENT)
            setMomentsPhotoLayout(DxConfig.MOMENTS_PHOTO_SIDE_BY_SIDE)
        }

        val exportedJson = DxThemePackEngine.exportCurrentConfigAsThemeJson(
            config = src,
            id = "my_custom_export",
            name = "我的导出主题",
            author = "Tester"
        )
        val parsed = DxThemePackEngine.parseFromJson(exportedJson).getOrThrow()
        assertEquals("my_custom_export", parsed.manifest.id)
        assertEquals(DxConfig.ACCENT_VIOLET, parsed.tokens.accentPreset)
        assertEquals(110, parsed.tokens.fontScalePct)
        assertEquals(145, parsed.motion.bubbleAnimSpeedPct)
        assertEquals(DxConfig.RED_PACKET_STYLE_TRANSPARENT, parsed.tokens.redPacketCardStyle)
        assertEquals(DxConfig.MOMENTS_PHOTO_SIDE_BY_SIDE, parsed.layout.momentsPhotoLayout)

        val tmpDir = File(System.getProperty("java.io.tmpdir"), "dx_themes_test_${System.nanoTime()}").apply {
            mkdirs()
        }
        try {
            File(tmpDir, "a_custom.json").writeText(exportedJson, Charsets.UTF_8)
            File(tmpDir, "b_zip.dxtheme").writeBytes(
                buildZipBytes(
                    mapOf("manifest.json" to """{"id":"zip_ok","name":"Zip OK","engineSchema":1}""".toByteArray())
                )
            )
            File(tmpDir, "c_poisoned.dxtheme").writeBytes(
                buildZipBytes(
                    mapOf(
                        "manifest.json" to """{"id":"evil","name":"Evil","engineSchema":1}""".toByteArray(),
                        "classes.dex" to byteArrayOf(0x64, 0x65, 0x78)
                    )
                )
            )

            val scanned = DxThemePackEngine.scanLocalThemePacks(tmpDir)
            assertEquals(2, scanned.size)
            assertEquals(listOf("my_custom_export", "zip_ok"), scanned.map { it.manifest.id })
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun fontScaleAndBubbleAnimSpeedMathAreBoundedAndIdempotent() {

        assertEquals(42f, DxFontManager.computeScaledTextSizePx(42f, 100), 0.001f)
        assertEquals(50.4f, DxFontManager.computeScaledTextSizePx(42f, 120), 0.01f)
        assertEquals(33.6f, DxFontManager.computeScaledTextSizePx(42f, 80), 0.01f)

        assertEquals(54.6f, DxFontManager.computeScaledTextSizePx(42f, 200), 0.01f)
        assertEquals(33.6f, DxFontManager.computeScaledTextSizePx(42f, 20), 0.01f)

        val cfg = DxConfig(InMemoryConfigStore())
        assertEquals(360L, cfg.scaleBubbleAnimDuration(360L))
        cfg.setBubbleAnimSpeedPct(200)
        assertEquals(180L, cfg.scaleBubbleAnimDuration(360L))
        cfg.setBubbleAnimSpeedPct(50)
        assertEquals(720L, cfg.scaleBubbleAnimDuration(360L))

        val fastList = ArrayList<ChatInputEffectsEngine.ShatterParticle>()
        val slowList = ArrayList<ChatInputEffectsEngine.ShatterParticle>()
        ChatInputEffectsEngine.spawnDeleteParticles(fastList, 100f, 50f, 30f, 40f, 3f, 0xFF000000.toInt(), 0xFF07C160.toInt(), 42)
        ChatInputEffectsEngine.spawnDeleteParticles(slowList, 100f, 50f, 30f, 40f, 3f, 0xFF000000.toInt(), 0xFF07C160.toInt(), 42)
        repeat(12) {
            ChatInputEffectsEngine.stepParticles(fastList, 16f, 3f, speedScale = 2.0f)
            ChatInputEffectsEngine.stepParticles(slowList, 16f, 3f, speedScale = 0.5f)
        }
        assertTrue("2x speed particles should expire faster", fastList.size < slowList.size)

        val (off1, alpha1) = ChatVisualEffectsEngine.evalTypingDotWave(100L, 0, speedScale = 2.0f)
        val (off2, alpha2) = ChatVisualEffectsEngine.evalTypingDotWave(200L, 0, speedScale = 1.0f)
        assertEquals(off2, off1, 0.001f)
        assertEquals(alpha2, alpha1, 0.001f)

        val barsFast = ChatVisualEffectsEngine.evalVoiceEqualizerBars(500L, 7, speedScale = 2.0f)
        val barsNorm = ChatVisualEffectsEngine.evalVoiceEqualizerBars(1000L, 7, speedScale = 1.0f)
        for (i in 0 until 7) {
            assertEquals(barsNorm[i], barsFast[i], 0.001f)
        }
    }
}
