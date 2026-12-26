package com.example.dx.infra

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DxConfigShareCodecTest {

    @Test
    fun roundTripFullDiyAndRgbConfig() {
        val src = DxConfig(InMemoryConfigStore()).apply {
            setFeatureEnabled("global_bg", true)
            setFeatureEnabled("anti_revoke", true)
            setFeatureEnabled("sns_no_ad", true)
            setGlobalBgMonetMode(DxConfig.MONET_MODE_DARK)
            setDotLineAccent(DxConfig.ACCENT_CUSTOM_RGB)
            setDotLineCustomAccentRgb(0xFFFF5A36.toInt())
            setDotLineStrokeLevel(2)
            setMomentsCardOpacityPct(72)
            setGlobalCardRadiusDp(22)
            setChatCardMarginXPct(8)
            setChatCardGapYPct(7)
            setChatCardRadiusMode(2)
            setPinnedStarEnabled(true)
            setBannerStyle(DxConfig.BANNER_STYLE_CAPSULE)
            setBannerOffsetYDp(10)
            setBannerHeightPct(112)
            setBannerScalePct(95)
            setDockPlusButtonEnabled(false)
            setGlobalBgLeftHanded(true)
            setDockOffsetYDp(14)
            setDockHeightDp(54)
            setDockScalePct(90)
            setDockWidthPct(84)
            setCanvasPatternStyle(DxConfig.PATTERN_SQUARE_GRID)
            setCanvasPatternTintPreset(DxConfig.PATTERN_TINT_ACCENT)
            setCanvasPatternScalePct(130)
            setCanvasPatternWeightPct(115)
            setCanvasPatternOpacityPct(65)
            setCanvasPatternSaturationPct(55)
            setWallpaperBlurLevel(40)
            setGlobalBgVeilPercent(50)
            setSendAnimStyle(DxConfig.SEND_ANIM_FLY_UP)
            setHiddenDiscoverItems(setOf(DxConfig.PURIFY_DISCOVER_LIVE, DxConfig.PURIFY_DISCOVER_GAMES))
            setHiddenMeItems(setOf(DxConfig.PURIFY_ME_STATUS))
            setMeHubEnabled(true)
            setMeHubCardRadiusDp(20)

            setCustomWallpaperPath("/data/user/0/secret/wp.jpg")
            setDisclaimerAccepted(true)
        }

        val code = DxConfigShareCodec.exportCode(src)
        assertTrue("Expected DX1- prefix, got: $code", code.startsWith("DX1-"))
        assertTrue("Expected pure uppercase alphanumeric+dash", code.all { it in 'A'..'Z' || it in '2'..'7' || it == '-' || it == '1' })

        val formatted = "  $code \n "
        val dst = DxConfig(InMemoryConfigStore())
        val res = DxConfigShareCodec.importCode(formatted, dst).getOrThrow()
        assertTrue(res.appliedCount > 20)

        assertTrue(dst.isFeatureEnabled("global_bg"))
        assertTrue(dst.isFeatureEnabled("anti_revoke"))
        assertTrue(dst.isFeatureEnabled("sns_no_ad"))
        assertFalse(dst.isFeatureEnabled("ringtone_mute"))
        assertEquals(DxConfig.MONET_MODE_DARK, dst.getGlobalBgMonetMode())
        assertEquals(DxConfig.ACCENT_CUSTOM_RGB, dst.getDotLineAccent())
        assertEquals(0xFFFF5A36.toInt(), dst.getDotLineCustomAccentRgb())
        assertEquals(2, dst.getDotLineStrokeLevel())
        assertEquals(72, dst.getMomentsCardOpacityPct())
        assertEquals(22, dst.getGlobalCardRadiusDp())
        assertEquals(8, dst.getChatCardMarginXPct())
        assertEquals(7, dst.getChatCardGapYPct())
        assertEquals(2, dst.getChatCardRadiusMode())
        assertEquals(DxConfig.BANNER_STYLE_CAPSULE, dst.getBannerStyle())
        assertEquals(10, dst.getBannerOffsetYDp())
        assertEquals(112, dst.getBannerHeightPct())
        assertEquals(95, dst.getBannerScalePct())
        assertFalse(dst.isDockPlusButtonEnabled())
        assertTrue(dst.isGlobalBgLeftHanded())
        assertEquals(14, dst.getDockOffsetYDp())
        assertEquals(54, dst.getDockHeightDp())
        assertEquals(90, dst.getDockScalePct())
        assertEquals(84, dst.getDockWidthPct())
        assertEquals(DxConfig.PATTERN_SQUARE_GRID, dst.getCanvasPatternStyle())
        assertEquals(DxConfig.PATTERN_TINT_ACCENT, dst.getCanvasPatternTintPreset())
        assertEquals(130, dst.getCanvasPatternScalePct())
        assertEquals(115, dst.getCanvasPatternWeightPct())
        assertEquals(65, dst.getCanvasPatternOpacityPct())
        assertEquals(55, dst.getCanvasPatternSaturationPct())
        assertEquals(40, dst.getWallpaperBlurLevel())
        assertEquals(50, dst.getGlobalBgVeilPercent())
        assertEquals(DxConfig.SEND_ANIM_FLY_UP, dst.getSendAnimStyle())
        assertEquals(setOf(DxConfig.PURIFY_DISCOVER_LIVE, DxConfig.PURIFY_DISCOVER_GAMES), dst.getHiddenDiscoverItems())
        assertEquals(setOf(DxConfig.PURIFY_ME_STATUS), dst.getHiddenMeItems())
        assertTrue(dst.isMeHubEnabled())
        assertEquals(20, dst.getMeHubCardRadiusDp())

        assertEquals("", dst.getCustomWallpaperPath())
        assertFalse(dst.isDisclaimerAccepted())
    }

    @Test
    fun rejectsCorruptedChecksum() {
        val src = DxConfig(InMemoryConfigStore()).apply {
            setDotLineAccent(DxConfig.ACCENT_TEAL)
            setDockOffsetYDp(12)
        }
        val code = DxConfigShareCodec.exportCode(src)
        val flippedLast = if (code.last() == 'A') 'B' else 'A'
        val bad = code.dropLast(1) + flippedLast
        assertTrue(DxConfigShareCodec.importCode(bad, DxConfig(InMemoryConfigStore())).isFailure)
    }
}
