package com.example.dx.infra

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.Inflater

object DxConfigShareCodec {
    private const val PREFIX = "DX1-"
    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    data class ImportResult(
        val appliedCount: Int,
        val summary: String
    )

    fun exportCode(config: DxConfig): String {
        val payload = buildDeltaJson(config)
        val rawBytes = payload.toString().toByteArray(Charsets.UTF_8)
        val compressed = deflate(rawBytes)
        val bodyB32 = encodeBase32(compressed)
        val crc = crc16Ccitt(compressed)
        val crcB32 = encodeBase32(byteArrayOf(((crc ushr 8) and 0xFF).toByte(), (crc and 0xFF).toByte()))
        return "$PREFIX$bodyB32-$crcB32"
    }

    fun inspectCode(rawCode: String): Result<Int> = runCatching {
        val obj = decodeToJson(rawCode)
        countEntries(obj)
    }

    fun importCode(rawCode: String, config: DxConfig): Result<ImportResult> = runCatching {
        val obj = decodeToJson(rawCode)
        val applied = applyDeltaJson(obj, config)
        ImportResult(
            appliedCount = applied,
            summary = if (applied > 0) "已成功导入并应用 $applied 项配置" else "配置与默认一致（已同步）"
        )
    }

    internal fun decodeToJson(rawCode: String): JSONObject {
        val cleaned = rawCode
            .trim()
            .replace("\r", "")
            .replace("\n", "")
            .replace(" ", "")
            .replace("\t", "")
            .uppercase()
        require(cleaned.startsWith(PREFIX)) { "配置码格式错误：必须以 DX1- 开头" }
        val rest = cleaned.substring(PREFIX.length)
        val dashIdx = rest.lastIndexOf('-')
        require(dashIdx > 0 && dashIdx < rest.length - 1) { "配置码不完整：缺少校验段" }
        val bodyB32 = rest.substring(0, dashIdx)
        val crcB32 = rest.substring(dashIdx + 1)

        val compressed = decodeBase32(bodyB32)
        val crcBytes = decodeBase32(crcB32)
        require(crcBytes.size == 2) { "配置码校验段长度错误" }
        val expectedCrc = ((crcBytes[0].toInt() and 0xFF) shl 8) or (crcBytes[1].toInt() and 0xFF)
        val actualCrc = crc16Ccitt(compressed)
        require(expectedCrc == actualCrc) { "配置码校验失败，请检查是否复制完整" }

        val rawBytes = inflate(compressed)
        val jsonStr = String(rawBytes, Charsets.UTF_8)
        return JSONObject(jsonStr)
    }

    private fun countEntries(obj: JSONObject): Int {
        var total = 0
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k == "v") continue
            if (k == "f") {
                total += obj.optJSONObject("f")?.length() ?: 0
            } else {
                total++
            }
        }
        return total
    }

    private fun buildDeltaJson(c: DxConfig): JSONObject {
        val def = DxConfig(InMemoryConfigStore())
        val o = JSONObject().put("v", 1)

        val featObj = JSONObject()
        for (k in DxConfig.ALL_FEATURE_KEYS) {
            if (c.isFeatureEnabled(k)) {
                featObj.put(k, 1)
            }
        }
        if (featObj.length() > 0) o.put("f", featObj)

        fun putBool(key: String, cur: Boolean, d: Boolean) {
            if (cur != d) o.put(key, if (cur) 1 else 0)
        }
        fun putInt(key: String, cur: Int, d: Int) {
            if (cur != d) o.put(key, cur)
        }
        fun putStr(key: String, cur: String, d: String) {
            if (cur != d) o.put(key, cur)
        }

        putStr("am", c.getGlobalBgMonetMode(), def.getGlobalBgMonetMode())
        putStr("ac", c.getDotLineAccent(), def.getDotLineAccent())
        if (c.getDotLineAccent() == DxConfig.ACCENT_CUSTOM_RGB || c.getDotLineCustomAccentRgb() != def.getDotLineCustomAccentRgb()) {
            o.put("rgb", String.format("%06X", c.getDotLineCustomAccentRgb() and 0x00FFFFFF))
        }
        putInt("sl", c.getDotLineStrokeLevel(), def.getDotLineStrokeLevel())
        putInt("co", c.getMomentsCardOpacityPct(), def.getMomentsCardOpacityPct())
        putInt("cr", c.getGlobalCardRadiusDp(), def.getGlobalCardRadiusDp())
        putInt("av", c.getGlobalAvatarRadiusPct(), def.getGlobalAvatarRadiusPct())
        putBool("ccc", c.isChatCapsuleChromeEnabled(), def.isChatCapsuleChromeEnabled())
        putInt("cco", c.getChatCapsuleOpacityPct(), def.getChatCapsuleOpacityPct())
        putBool("ccp", c.isChatChromePeekEnabled(), def.isChatChromePeekEnabled())
        putInt("mx", c.getChatCardMarginXPct(), def.getChatCardMarginXPct())
        putInt("gy", c.getChatCardGapYPct(), def.getChatCardGapYPct())
        putInt("rm", c.getChatCardRadiusMode(), def.getChatCardRadiusMode())
        putBool("ps", c.isPinnedStarEnabled(), def.isPinnedStarEnabled())
        putStr("ct", c.getChatTransitionStyle(), def.getChatTransitionStyle())

        putStr("bs", c.getBannerStyle(), def.getBannerStyle())
        putStr("bm", c.getBannerDisplayMode(), def.getBannerDisplayMode())
        putInt("by", c.getBannerOffsetYDp(), def.getBannerOffsetYDp())
        putInt("bh", c.getBannerHeightPct(), def.getBannerHeightPct())
        putInt("bk", c.getBannerScalePct(), def.getBannerScalePct())
        putInt("bch", c.getBannerCapsuleHeightDp(), def.getBannerCapsuleHeightDp())
        putInt("bcr", c.getBannerCapsuleRadiusPct(), def.getBannerCapsuleRadiusPct())
        putInt("bco", c.getBannerCapsuleOpacityPct(), def.getBannerCapsuleOpacityPct())
        putInt("bcg", c.getBannerCapsuleGapDp(), def.getBannerCapsuleGapDp())
        putInt("bcs", c.getBannerCapsuleSideSizeDp(), def.getBannerCapsuleSideSizeDp())
        putInt("bck", c.getBannerCapsuleStrokeLevel(), def.getBannerCapsuleStrokeLevel())
        putBool("ba", c.isBannerWeatherAlertEnabled(), def.isBannerWeatherAlertEnabled())
        putBool("bc", c.isBannerCourseAlertEnabled(), def.isBannerCourseAlertEnabled())
        putBool("dp", c.isDockPlusButtonEnabled(), def.isDockPlusButtonEnabled())
        putBool("lh", c.isGlobalBgLeftHanded(), def.isGlobalBgLeftHanded())
        putInt("dy", c.getDockOffsetYDp(), def.getDockOffsetYDp())
        putInt("dh", c.getDockHeightDp(), def.getDockHeightDp())
        putInt("dk", c.getDockScalePct(), def.getDockScalePct())
        putInt("dw", c.getDockWidthPct(), def.getDockWidthPct())

        putStr("wp", c.getCanvasPatternStyle(), def.getCanvasPatternStyle())
        putStr("wt", c.getCanvasPatternTintPreset(), def.getCanvasPatternTintPreset())
        putInt("ws", c.getCanvasPatternScalePct(), def.getCanvasPatternScalePct())
        putInt("ww", c.getCanvasPatternWeightPct(), def.getCanvasPatternWeightPct())
        putInt("wo", c.getCanvasPatternOpacityPct(), def.getCanvasPatternOpacityPct())
        putInt("wa", c.getCanvasPatternSaturationPct(), def.getCanvasPatternSaturationPct())
        putInt("wb", c.getWallpaperBlurLevel(), def.getWallpaperBlurLevel())
        putInt("wv", c.getGlobalBgVeilPercent(), def.getGlobalBgVeilPercent())
        putBool("we", c.isWallpaperEdgeScrimEnabled(), def.isWallpaperEdgeScrimEnabled())

        putBool("sq", c.isSwipeQuoteEnabled(), def.isSwipeQuoteEnabled())
        putBool("ip", c.isInputPopAnimEnabled(), def.isInputPopAnimEnabled())
        putBool("id", c.isInputDeleteParticlesEnabled(), def.isInputDeleteParticlesEnabled())
        putStr("sa", c.getSendAnimStyle(), def.getSendAnimStyle())
        putStr("dt", c.getDoubleTapBubbleMode(), def.getDoubleTapBubbleMode())
        putBool("tw", c.isTypingWaveEnabled(), def.isTypingWaveEnabled())
        putBool("vw", c.isVoiceWaveEnabled(), def.isVoiceWaveEnabled())
        putBool("hm", c.isHeaderMorphEnabled(), def.isHeaderMorphEnabled())
        putBool("ag", c.isAntiRevokeGrayTipEnabled(), def.isAntiRevokeGrayTipEnabled())
        putBool("ab", c.isAntiRevokeBlockSelfEnabled(), def.isAntiRevokeBlockSelfEnabled())
        putStr("ap", c.getAntiRevokeTipPrefix(), def.getAntiRevokeTipPrefix())
        putInt("ts", c.getAvatarTimeSizeTenthsDp(), def.getAvatarTimeSizeTenthsDp())
        putBool("tc", c.isAvatarTimeShowSeconds(), def.isAvatarTimeShowSeconds())
        putInt("te", c.getAvatarTimeExtraTopDp(), def.getAvatarTimeExtraTopDp())
        putInt("fl", c.getForwardLimitMax(), def.getForwardLimitMax())
        putBool("pc", c.isProfileShowCopy(), def.isProfileShowCopy())
        putStr("st", c.getSnsNoDeleteTipText(), def.getSnsNoDeleteTipText())
        putBool("sr", c.isSnsCacheRecoverEnabled(), def.isSnsCacheRecoverEnabled())

        putBool("mc", c.isMomentsCardEnabled(), def.isMomentsCardEnabled())
        putBool("mh", c.isMomentsHideCoverEnabled(), def.isMomentsHideCoverEnabled())
        putBool("mb", c.isMomentsBannerBellEnabled(), def.isMomentsBannerBellEnabled())
        putInt("ml", c.getMomentsMaxTextLines(), def.getMomentsMaxTextLines())
        putBool("me", c.isMomentsShowExpandHintEnabled(), def.isMomentsShowExpandHintEnabled())
        putBool("ms", c.isMomentsCollapseSnapBackEnabled(), def.isMomentsCollapseSnapBackEnabled())
        putBool("md", c.isMomentsTapDetailEnabled(), def.isMomentsTapDetailEnabled())
        putStr("mp", c.getMomentsPhotoLayout(), def.getMomentsPhotoLayout())
        putInt("mn", c.getMomentsMaxHorizontalPhotos(), def.getMomentsMaxHorizontalPhotos())
        putBool("m1", c.isMomentsCompactSingleMediaEnabled(), def.isMomentsCompactSingleMediaEnabled())
        putStr("cs", c.getMomentsCommentSymbolStyle(), def.getMomentsCommentSymbolStyle())
        putStr("cc", c.getMomentsCommentContainerStyle(), def.getMomentsCommentContainerStyle())
        putInt("ca", c.getMomentsCommentSaturationPct(), def.getMomentsCommentSaturationPct())
        putInt("cg", c.getMomentsCommentLineGapPct(), def.getMomentsCommentLineGapPct())
        putInt("cd", c.getMomentsCommentDashDensityPct(), def.getMomentsCommentDashDensityPct())
        putInt("cu", c.getMomentsCommentRadiusDp(), def.getMomentsCommentRadiusDp())
        putBool("fp", c.isFriendProfileCardEnabled(), def.isFriendProfileCardEnabled())

        putBool("pb", c.isPrivacyBlurEnabled(), def.isPrivacyBlurEnabled())
        val hidDisc = c.getHiddenDiscoverItems()
        if (hidDisc.isNotEmpty()) o.put("pd", JSONArray(hidDisc.sorted()))
        val hidMe = c.getHiddenMeItems()
        if (hidMe.isNotEmpty()) o.put("pm", JSONArray(hidMe.sorted()))
        putStr("m1m", c.getMinusOneCardMode(), def.getMinusOneCardMode())
        if (c.getMinusOneCardOrder() != DxConfig.MINUS_ONE_DEFAULT_ORDER) {
            o.put("m1o", JSONArray(c.getMinusOneCardOrder()))
        }
        val m1Hid = c.getMinusOneHiddenCards()
        if (m1Hid.isNotEmpty()) o.put("m1h", JSONArray(m1Hid.sorted()))
        putBool("he", c.isMeHubEnabled(), def.isMeHubEnabled())
        putBool("hn", c.isMeHubNotesEnabled(), def.isMeHubNotesEnabled())
        putBool("ha", c.isMeHubAnniversaryEnabled(), def.isMeHubAnniversaryEnabled())
        putBool("hs", c.isMeHubScheduleEnabled(), def.isMeHubScheduleEnabled())
        putBool("hp", c.isMeHubPickupEnabled(), def.isMeHubPickupEnabled())
        putInt("hr", c.getMeHubCardRadiusDp(), def.getMeHubCardRadiusDp())
        if (c.getMeHubCardOrder() != DxConfig.ME_HUB_DEFAULT_ORDER) {
            o.put("ho", JSONArray(c.getMeHubCardOrder()))
        }

        return o
    }

    private fun applyDeltaJson(o: JSONObject, c: DxConfig): Int {
        val def = DxConfig(InMemoryConfigStore())
        var count = 0

        fun optBool(key: String, fallback: Boolean): Boolean {
            if (!o.has(key)) return fallback
            count++
            val v = o.opt(key)
            return when (v) {
                is Boolean -> v
                is Number -> v.toInt() != 0
                else -> fallback
            }
        }
        fun optIntVal(key: String, fallback: Int): Int {
            if (!o.has(key)) return fallback
            count++
            return o.optInt(key, fallback)
        }
        fun optStrVal(key: String, fallback: String): String {
            if (!o.has(key)) return fallback
            count++
            return o.optString(key, fallback)
        }

        val featObj = o.optJSONObject("f")
        for (k in DxConfig.ALL_FEATURE_KEYS) {
            val want = featObj?.optInt(k, 0) == 1
            if (want) count++
            c.setFeatureEnabled(k, want)
        }

        c.setGlobalBgMonetMode(optStrVal("am", def.getGlobalBgMonetMode()))
        c.setDotLineAccent(optStrVal("ac", def.getDotLineAccent()))
        if (o.has("rgb")) {
            val hex = o.optString("rgb", "")
            hex.toLongOrNull(16)?.let {
                c.setDotLineCustomAccentRgb(((it and 0x00FFFFFFL).toInt()) or (0xFF shl 24))
                count++
            }
        } else {
            c.setDotLineCustomAccentRgb(def.getDotLineCustomAccentRgb())
        }
        c.setDotLineStrokeLevel(optIntVal("sl", def.getDotLineStrokeLevel()))
        c.setMomentsCardOpacityPct(optIntVal("co", def.getMomentsCardOpacityPct()))
        c.setGlobalCardRadiusDp(optIntVal("cr", def.getGlobalCardRadiusDp()))
        c.setGlobalAvatarRadiusPct(optIntVal("av", def.getGlobalAvatarRadiusPct()))
        c.setChatCapsuleChromeEnabled(optBool("ccc", def.isChatCapsuleChromeEnabled()))
        c.setChatCapsuleOpacityPct(optIntVal("cco", def.getChatCapsuleOpacityPct()))
        c.setChatChromePeekEnabled(optBool("ccp", def.isChatChromePeekEnabled()))
        c.setChatCardMarginXPct(optIntVal("mx", def.getChatCardMarginXPct()))
        c.setChatCardGapYPct(optIntVal("gy", def.getChatCardGapYPct()))
        c.setChatCardRadiusMode(optIntVal("rm", def.getChatCardRadiusMode()))
        c.setPinnedStarEnabled(optBool("ps", def.isPinnedStarEnabled()))
        c.setChatTransitionStyle(optStrVal("ct", def.getChatTransitionStyle()))

        c.setBannerStyle(optStrVal("bs", def.getBannerStyle()))
        c.setBannerDisplayMode(optStrVal("bm", def.getBannerDisplayMode()))
        c.setBannerOffsetYDp(optIntVal("by", def.getBannerOffsetYDp()))
        c.setBannerHeightPct(optIntVal("bh", def.getBannerHeightPct()))
        c.setBannerScalePct(optIntVal("bk", def.getBannerScalePct()))
        c.setBannerCapsuleHeightDp(optIntVal("bch", def.getBannerCapsuleHeightDp()))
        c.setBannerCapsuleRadiusPct(optIntVal("bcr", def.getBannerCapsuleRadiusPct()))
        c.setBannerCapsuleOpacityPct(optIntVal("bco", def.getBannerCapsuleOpacityPct()))
        c.setBannerCapsuleGapDp(optIntVal("bcg", def.getBannerCapsuleGapDp()))
        c.setBannerCapsuleSideSizeDp(optIntVal("bcs", def.getBannerCapsuleSideSizeDp()))
        c.setBannerCapsuleStrokeLevel(optIntVal("bck", def.getBannerCapsuleStrokeLevel()))
        c.setBannerWeatherAlertEnabled(optBool("ba", def.isBannerWeatherAlertEnabled()))
        c.setBannerCourseAlertEnabled(optBool("bc", def.isBannerCourseAlertEnabled()))
        c.setDockPlusButtonEnabled(optBool("dp", def.isDockPlusButtonEnabled()))
        c.setGlobalBgLeftHanded(optBool("lh", def.isGlobalBgLeftHanded()))
        c.setDockOffsetYDp(optIntVal("dy", def.getDockOffsetYDp()))
        c.setDockHeightDp(optIntVal("dh", def.getDockHeightDp()))
        c.setDockScalePct(optIntVal("dk", def.getDockScalePct()))
        c.setDockWidthPct(optIntVal("dw", def.getDockWidthPct()))

        c.setCanvasPatternStyle(optStrVal("wp", def.getCanvasPatternStyle()))
        c.setCanvasPatternTintPreset(optStrVal("wt", def.getCanvasPatternTintPreset()))
        c.setCanvasPatternScalePct(optIntVal("ws", def.getCanvasPatternScalePct()))
        c.setCanvasPatternWeightPct(optIntVal("ww", def.getCanvasPatternWeightPct()))
        c.setCanvasPatternOpacityPct(optIntVal("wo", def.getCanvasPatternOpacityPct()))
        c.setCanvasPatternSaturationPct(optIntVal("wa", def.getCanvasPatternSaturationPct()))
        c.setWallpaperBlurLevel(optIntVal("wb", def.getWallpaperBlurLevel()))
        c.setGlobalBgVeilPercent(optIntVal("wv", def.getGlobalBgVeilPercent()))
        c.setWallpaperEdgeScrimEnabled(optBool("we", def.isWallpaperEdgeScrimEnabled()))

        c.setSwipeQuoteEnabled(optBool("sq", def.isSwipeQuoteEnabled()))
        c.setInputPopAnimEnabled(optBool("ip", def.isInputPopAnimEnabled()))
        c.setInputDeleteParticlesEnabled(optBool("id", def.isInputDeleteParticlesEnabled()))
        c.setSendAnimStyle(optStrVal("sa", def.getSendAnimStyle()))
        c.setDoubleTapBubbleMode(optStrVal("dt", def.getDoubleTapBubbleMode()))
        c.setTypingWaveEnabled(optBool("tw", def.isTypingWaveEnabled()))
        c.setVoiceWaveEnabled(optBool("vw", def.isVoiceWaveEnabled()))
        c.setHeaderMorphEnabled(optBool("hm", def.isHeaderMorphEnabled()))
        c.setAntiRevokeGrayTipEnabled(optBool("ag", def.isAntiRevokeGrayTipEnabled()))
        c.setAntiRevokeBlockSelfEnabled(optBool("ab", def.isAntiRevokeBlockSelfEnabled()))
        c.setAntiRevokeTipPrefix(optStrVal("ap", def.getAntiRevokeTipPrefix()))
        c.setAvatarTimeSizeTenthsDp(optIntVal("ts", def.getAvatarTimeSizeTenthsDp()))
        c.setAvatarTimeShowSeconds(optBool("tc", def.isAvatarTimeShowSeconds()))
        c.setAvatarTimeExtraTopDp(optIntVal("te", def.getAvatarTimeExtraTopDp()))
        c.setForwardLimitMax(optIntVal("fl", def.getForwardLimitMax()))
        c.setProfileShowCopy(optBool("pc", def.isProfileShowCopy()))
        c.setSnsNoDeleteTipText(optStrVal("st", def.getSnsNoDeleteTipText()))
        c.setSnsCacheRecoverEnabled(optBool("sr", def.isSnsCacheRecoverEnabled()))

        c.setMomentsCardEnabled(optBool("mc", def.isMomentsCardEnabled()))
        c.setMomentsHideCoverEnabled(optBool("mh", def.isMomentsHideCoverEnabled()))
        c.setMomentsBannerBellEnabled(optBool("mb", def.isMomentsBannerBellEnabled()))
        c.setMomentsMaxTextLines(optIntVal("ml", def.getMomentsMaxTextLines()))
        c.setMomentsShowExpandHintEnabled(optBool("me", def.isMomentsShowExpandHintEnabled()))
        c.setMomentsCollapseSnapBackEnabled(optBool("ms", def.isMomentsCollapseSnapBackEnabled()))
        c.setMomentsTapDetailEnabled(optBool("md", def.isMomentsTapDetailEnabled()))
        c.setMomentsPhotoLayout(optStrVal("mp", def.getMomentsPhotoLayout()))
        c.setMomentsMaxHorizontalPhotos(optIntVal("mn", def.getMomentsMaxHorizontalPhotos()))
        c.setMomentsCompactSingleMediaEnabled(optBool("m1", def.isMomentsCompactSingleMediaEnabled()))
        c.setMomentsCommentSymbolStyle(optStrVal("cs", def.getMomentsCommentSymbolStyle()))
        c.setMomentsCommentContainerStyle(optStrVal("cc", def.getMomentsCommentContainerStyle()))
        c.setMomentsCommentSaturationPct(optIntVal("ca", def.getMomentsCommentSaturationPct()))
        c.setMomentsCommentLineGapPct(optIntVal("cg", def.getMomentsCommentLineGapPct()))
        c.setMomentsCommentDashDensityPct(optIntVal("cd", def.getMomentsCommentDashDensityPct()))
        c.setMomentsCommentRadiusDp(optIntVal("cu", def.getMomentsCommentRadiusDp()))
        c.setFriendProfileCardEnabled(optBool("fp", def.isFriendProfileCardEnabled()))

        c.setPrivacyBlurEnabled(optBool("pb", def.isPrivacyBlurEnabled()))
        if (o.has("pd")) {
            c.setHiddenDiscoverItems(readStringSet(o.optJSONArray("pd")))
            count++
        } else {
            c.setHiddenDiscoverItems(emptySet())
        }
        if (o.has("pm")) {
            c.setHiddenMeItems(readStringSet(o.optJSONArray("pm")))
            count++
        } else {
            c.setHiddenMeItems(emptySet())
        }
        c.setMinusOneCardMode(optStrVal("m1m", def.getMinusOneCardMode()))
        if (o.has("m1o")) {
            c.setMinusOneCardOrder(readStringList(o.optJSONArray("m1o")))
            count++
        } else {
            c.setMinusOneCardOrder(DxConfig.MINUS_ONE_DEFAULT_ORDER)
        }
        if (o.has("m1h")) {
            c.setMinusOneHiddenCards(readStringSet(o.optJSONArray("m1h")))
            count++
        } else {
            c.setMinusOneHiddenCards(emptySet())
        }
        c.setMeHubEnabled(optBool("he", def.isMeHubEnabled()))
        c.setMeHubNotesEnabled(optBool("hn", def.isMeHubNotesEnabled()))
        c.setMeHubAnniversaryEnabled(optBool("ha", def.isMeHubAnniversaryEnabled()))
        c.setMeHubScheduleEnabled(optBool("hs", def.isMeHubScheduleEnabled()))
        c.setMeHubPickupEnabled(optBool("hp", def.isMeHubPickupEnabled()))
        c.setMeHubCardRadiusDp(optIntVal("hr", def.getMeHubCardRadiusDp()))
        if (o.has("ho")) {
            c.setMeHubCardOrder(readStringList(o.optJSONArray("ho")))
            count++
        } else {
            c.setMeHubCardOrder(DxConfig.ME_HUB_DEFAULT_ORDER)
        }

        return count
    }

    private fun readStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
    }

    private fun readStringSet(arr: JSONArray?): Set<String> = readStringList(arr).toSet()

    private fun deflate(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        return try {
            deflater.setInput(input)
            deflater.finish()
            val out = ByteArrayOutputStream(input.size)
            val buf = ByteArray(256)
            while (!deflater.finished()) {
                val n = deflater.deflate(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
            }
            out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    private fun inflate(input: ByteArray): ByteArray {
        val inflater = Inflater(true)
        return try {
            inflater.setInput(input)
            val out = ByteArrayOutputStream(input.size * 2)
            val buf = ByteArray(512)
            var total = 0
            while (!inflater.finished()) {
                val n = inflater.inflate(buf)
                if (n > 0) {
                    total += n
                    require(total <= 65536) { "配置内容异常过大" }
                    out.write(buf, 0, n)
                } else if (inflater.needsInput() || inflater.needsDictionary()) {
                    break
                }
            }
            out.toByteArray()
        } finally {
            inflater.end()
        }
    }

    internal fun encodeBase32(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val sb = StringBuilder((bytes.size * 8 + 4) / 5)
        var buffer = 0
        var bitsLeft = 0
        for (b in bytes) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                val idx = (buffer ushr (bitsLeft - 5)) and 0x1F
                sb.append(BASE32_ALPHABET[idx])
                bitsLeft -= 5
            }
        }
        if (bitsLeft > 0) {
            val idx = (buffer shl (5 - bitsLeft)) and 0x1F
            sb.append(BASE32_ALPHABET[idx])
        }
        return sb.toString()
    }

    internal fun decodeBase32(text: String): ByteArray {
        val out = ByteArrayOutputStream((text.length * 5) / 8 + 1)
        var buffer = 0
        var bitsLeft = 0
        for (ch in text) {
            if (ch == '=') break
            val idx = BASE32_ALPHABET.indexOf(ch)
            require(idx >= 0) { "配置码包含非法字符：$ch" }
            buffer = (buffer shl 5) or idx
            bitsLeft += 5
            if (bitsLeft >= 8) {
                out.write((buffer ushr (bitsLeft - 8)) and 0xFF)
                bitsLeft -= 8
            }
        }
        return out.toByteArray()
    }

    internal fun crc16Ccitt(data: ByteArray): Int {
        var crc = 0xFFFF
        for (b in data) {
            crc = crc xor ((b.toInt() and 0xFF) shl 8)
            for (bit in 0 until 8) {
                crc = if ((crc and 0x8000) != 0) {
                    ((crc shl 1) xor 0x1021) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return crc
    }
}
