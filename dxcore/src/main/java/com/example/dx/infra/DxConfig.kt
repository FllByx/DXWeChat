package com.example.dx.infra

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

interface ConfigStore {
    fun contains(key: String): Boolean = false
    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
    fun getInt(key: String, defaultValue: Int): Int
    fun putInt(key: String, value: Int)
    fun getString(key: String, defaultValue: String): String
    fun putString(key: String, value: String)
}

class SharedPrefsConfigStore(private val prefs: SharedPreferences) : ConfigStore {
    override fun contains(key: String): Boolean = prefs.contains(key)

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        prefs.getBoolean(key, defaultValue)

    override fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    override fun getInt(key: String, defaultValue: Int): Int =
        prefs.getInt(key, defaultValue)

    override fun putInt(key: String, value: Int) {
        prefs.edit().putInt(key, value).apply()
    }

    override fun getString(key: String, defaultValue: String): String =
        prefs.getString(key, defaultValue) ?: defaultValue

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }
}

class InMemoryConfigStore : ConfigStore {
    private val map = LinkedHashMap<String, Any>()
    override fun contains(key: String): Boolean = map.containsKey(key)

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        (map[key] as? Boolean) ?: defaultValue

    override fun putBoolean(key: String, value: Boolean) {
        map[key] = value
    }

    override fun getInt(key: String, defaultValue: Int): Int =
        (map[key] as? Int) ?: defaultValue

    override fun putInt(key: String, value: Int) {
        map[key] = value
    }

    override fun getString(key: String, defaultValue: String): String =
        (map[key] as? String) ?: defaultValue

    override fun putString(key: String, value: String) {
        map[key] = value
    }
}

class DxConfig(private val store: ConfigStore) {

    companion object {
        const val SCHEMA_VERSION = 1
        const val CURRENT_ONBOARDING_VERSION = 1
        const val CURRENT_OPENING_ANIM_VERSION = 3
        const val CURRENT_RELEASE_MIGRATION_CODE = 1032
        const val PREFS_NAME = "dx_config"
        const val THEME_GLASS = "glass"
        const val THEME_DARK_CARD = "dark_card"

        const val MONET_SYSTEM = "monet_system"
        const val MONET_GRAPHITE = "graphite_blue"
        const val MONET_OCEAN = "monet_ocean"
        const val MONET_SAGE = "monet_sage"
        const val MONET_LAVENDER = "monet_lavender"
        const val MONET_TERRACOTTA = "monet_terracotta"
        const val MONET_CUSTOM = "monet_custom"

        const val ACCENT_INK = "dotline_ink"
        const val ACCENT_BLUE = "dotline_blue"
        const val ACCENT_GREEN = "dotline_green"
        const val ACCENT_AMBER = "dotline_amber"
        const val ACCENT_ROSE = "dotline_rose"
        const val ACCENT_VIOLET = "dotline_violet"
        const val ACCENT_TEAL = "dotline_teal"
        const val ACCENT_INDIGO = "dotline_indigo"
        const val ACCENT_SLATE = "dotline_slate"
        const val ACCENT_CUSTOM_RGB = "dotline_custom_rgb"

        const val MOMENTS_PHOTO_HORIZONTAL = "horizontal"
        const val MOMENTS_PHOTO_GRID = "grid"
        const val MOMENTS_PHOTO_SIDE_BY_SIDE = "side_by_side"

        const val RED_PACKET_STYLE_SOLID = "solid"
        const val RED_PACKET_STYLE_TRANSPARENT = "transparent"

        const val OPENING_ANIM_CONSTELLATION = "constellation"
        const val OPENING_ANIM_DOT_FUSION = "dot_fusion"
        const val OPENING_ANIM_AURORA_PRISM = "aurora_prism"
        const val OPENING_ANIM_SPARK_BLOOM = "spark_bloom"
        const val OPENING_ANIM_OFF = "off"

        const val MONET_MODE_DARK = "dark"
        const val MONET_MODE_LIGHT = "light"
        const val MONET_MODE_AUTO = "auto"

        const val CHAT_ANIM_DEFAULT = "default"
        const val CHAT_ANIM_WIPE_RTL = "wipe_rtl"
        const val CHAT_ANIM_CARD_EXPAND = "card_expand"

        const val FONT_DEFAULT = "default"
        const val FONT_CUSTOM_PREFIX = "custom:"

        const val PATTERN_DOT_GRID = "dot_grid"
        const val PATTERN_SQUARE_GRID = "square_grid"
        const val PATTERN_DIAGONAL = "diagonal"

        const val MINUS_ONE_CARD_WEATHER = "weather"
        const val MINUS_ONE_CARD_CASHFLOW = "cashflow"

        const val M1_CARD_FLIP = "flip_card"
        const val M1_CARD_WALLET = "wallet"
        const val M1_CARD_QUICK_RAIL = "quick_rail"
        const val M1_CARD_MOMENTS_DX = "moments_dx"
        const val M1_CARD_UTILITY_GRID = "utility_grid"
        val MINUS_ONE_DEFAULT_ORDER = listOf(
            M1_CARD_FLIP,
            M1_CARD_WALLET,
            M1_CARD_QUICK_RAIL,
            M1_CARD_MOMENTS_DX,
            M1_CARD_UTILITY_GRID
        )

        const val PURIFY_DISCOVER_MOMENTS = "discover_moments"
        const val PURIFY_DISCOVER_CHANNELS = "discover_channels"
        const val PURIFY_DISCOVER_LIVE = "discover_live"
        const val PURIFY_DISCOVER_SCAN = "discover_scan"
        const val PURIFY_DISCOVER_LISTEN = "discover_listen"
        const val PURIFY_DISCOVER_TOP_STORIES = "discover_top_stories"
        const val PURIFY_DISCOVER_SEARCH = "discover_search"
        const val PURIFY_DISCOVER_NEARBY = "discover_nearby"
        const val PURIFY_DISCOVER_SHOP = "discover_shop"
        const val PURIFY_DISCOVER_GAMES = "discover_games"
        const val PURIFY_DISCOVER_MINI_PROGRAMS = "discover_mini_programs"
        const val PURIFY_DISCOVER_WECHAT_OUT = "discover_wechat_out"

        val DISCOVER_PURIFY_ITEMS: List<Pair<String, String>> = listOf(
            PURIFY_DISCOVER_MOMENTS to "朋友圈",
            PURIFY_DISCOVER_CHANNELS to "视频号",
            PURIFY_DISCOVER_LIVE to "直播",
            PURIFY_DISCOVER_SCAN to "扫一扫",
            PURIFY_DISCOVER_LISTEN to "听一听",
            PURIFY_DISCOVER_TOP_STORIES to "看一看",
            PURIFY_DISCOVER_SEARCH to "搜一搜",
            PURIFY_DISCOVER_NEARBY to "附近",
            PURIFY_DISCOVER_SHOP to "购物",
            PURIFY_DISCOVER_GAMES to "游戏",
            PURIFY_DISCOVER_MINI_PROGRAMS to "小程序",
            PURIFY_DISCOVER_WECHAT_OUT to "WeChat Out"
        )

        val DISCOVER_PURIFY_RECOMMENDED_HIDE: Set<String> = setOf(
            PURIFY_DISCOVER_CHANNELS,
            PURIFY_DISCOVER_LIVE,
            PURIFY_DISCOVER_LISTEN,
            PURIFY_DISCOVER_TOP_STORIES,
            PURIFY_DISCOVER_SEARCH,
            PURIFY_DISCOVER_NEARBY,
            PURIFY_DISCOVER_SHOP,
            PURIFY_DISCOVER_GAMES,
            PURIFY_DISCOVER_WECHAT_OUT
        )

        const val PURIFY_ME_SERVICES = "me_services"
        const val PURIFY_ME_FAVORITES = "me_favorites"
        const val PURIFY_ME_MOMENTS = "me_moments"
        const val PURIFY_ME_CHANNELS = "me_channels"
        const val PURIFY_ME_CARDS = "me_cards"
        const val PURIFY_ME_STICKERS = "me_stickers"
        const val PURIFY_ME_SETTINGS = "me_settings"
        const val PURIFY_ME_STATUS = "me_status"

        val ME_PURIFY_ITEMS: List<Pair<String, String>> = listOf(
            PURIFY_ME_SERVICES to "服务",
            PURIFY_ME_FAVORITES to "收藏",
            PURIFY_ME_MOMENTS to "朋友圈/作品",
            PURIFY_ME_CHANNELS to "视频号",
            PURIFY_ME_CARDS to "小店与卡包",
            PURIFY_ME_STICKERS to "表情",
            PURIFY_ME_SETTINGS to "设置",
            PURIFY_ME_STATUS to "个人状态"
        )

        const val ME_HUB_CARD_SCHEDULE = "schedule"
        const val ME_HUB_CARD_PICKUP = "pickup"
        const val ME_HUB_CARD_ANNIVERSARY = "anniversary"
        const val ME_HUB_CARD_NOTES = "notes"
        val ME_HUB_DEFAULT_ORDER = listOf(
            ME_HUB_CARD_SCHEDULE,
            ME_HUB_CARD_PICKUP,
            ME_HUB_CARD_ANNIVERSARY,
            ME_HUB_CARD_NOTES
        )

        val UNIFIED_ALL_CARDS: List<Pair<String, String>> = listOf(
            M1_CARD_FLIP to "天气与收支翻折卡",
            M1_CARD_WALLET to "微信资产卡片",
            M1_CARD_QUICK_RAIL to "高频快捷栏",
            M1_CARD_MOMENTS_DX to "朋友圈与 DX 入口",
            M1_CARD_UTILITY_GRID to "实用工具矩阵",
            ME_HUB_CARD_SCHEDULE to "今日课程表",
            ME_HUB_CARD_PICKUP to "快递取件码",
            ME_HUB_CARD_ANNIVERSARY to "纪念日倒数",
            ME_HUB_CARD_NOTES to "极简随记"
        )
        val UNIFIED_ALL_CARD_IDS: List<String> = UNIFIED_ALL_CARDS.map { it.first }
        fun cardDisplayName(id: String): String =
            UNIFIED_ALL_CARDS.firstOrNull { it.first == id }?.second ?: id

        const val BANNER_STYLE_BAR = "bar"
        const val BANNER_STYLE_CAPSULE = "capsule"

        const val BANNER_MODE_WEATHER = "weather"
        const val BANNER_MODE_COURSE = "course"
        const val BANNER_MODE_PICKUP = "pickup"
        const val PATTERN_CROSS_GRID = "cross_grid"
        const val PATTERN_DOT_LINE = "dot_line"
        const val PATTERN_ISOMETRIC = "isometric"
        const val PATTERN_NONE = "none"

        const val PATTERN_TINT_NEUTRAL = "neutral"
        const val PATTERN_TINT_ACCENT = "accent"
        const val PATTERN_TINT_WARM = "warm"
        const val PATTERN_TINT_COOL = "cool"
        const val PATTERN_TINT_MINT = "mint"
        const val PATTERN_TINT_ROSE = "rose"

        const val COMMENT_SYMBOL_CURVE = "dl_curve"
        const val COMMENT_SYMBOL_NODE = "dl_node"
        const val COMMENT_SYMBOL_BRACKET = "dl_bracket"
        const val COMMENT_SYMBOL_NONE = "dl_none"

        const val COMMENT_STYLE_RAIL = "dl_rail"
        const val COMMENT_STYLE_CARD = "dl_card"
        const val COMMENT_STYLE_MINIMAL = "dl_minimal"

        const val DOUBLE_TAP_PILL = "pill"
        const val DOUBLE_TAP_COPY = "copy"
        const val DOUBLE_TAP_QUOTE = "quote"
        const val DOUBLE_TAP_OFF = "off"

        const val SEND_ANIM_OFF = "off"
        const val SEND_ANIM_POP_BOUNCE = "pop_bounce"
        const val SEND_ANIM_FLY_UP = "fly_up"

        const val DEFAULT_WALLPAPER_BLUR_LEVEL = 25

        fun wallpaperBlurRadiusDp(level: Int): Float {
            val clamped = level.coerceIn(0, 100)
            if (clamped <= 0) return 0f
            return 0.6f + (clamped / 100f) * 23.4f
        }

        val ALL_FEATURE_KEYS: List<String> = listOf(
            "anti_revoke",
            "avatar_time",
            "bubble_theme",
            "global_bg",
            "forward_limit",
            "chatroom_id",
            "profile_id",
            "open_info",
            "auto_view_original",
            "sns_no_autoplay",
            "sns_no_delete",
            "sns_no_ad",
            "biz_no_ad",
            "ringtone_mute",
            "screenshot_tip",
            "no_hotpatch"
        )

        fun fromContext(context: Context): DxConfig {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val cfg = DxConfig(SharedPrefsConfigStore(prefs))
            cfg.ensureSchemaInitialized()
            return cfg
        }
    }

    fun ensureSchemaInitialized() {
        val current = store.getInt("schema", 0)
        if (current < SCHEMA_VERSION) {
            store.putInt("schema", SCHEMA_VERSION)
        }

        if (store.getBoolean("feature.biz_no_ad.enabled", false) &&
            !store.contains("feature.sns_no_ad.enabled")
        ) {
            store.putBoolean("feature.sns_no_ad.enabled", true)
        }
    }

    fun isFeatureEnabled(featureKey: String): Boolean =
        store.getBoolean("feature.$featureKey.enabled", false)

    fun setFeatureEnabled(featureKey: String, enabled: Boolean) {
        store.putBoolean("feature.$featureKey.enabled", enabled)
    }

    fun isAntiRevokeGrayTipEnabled(): Boolean =
        store.getBoolean("feature.anti_revoke.grayTip", true)

    fun setAntiRevokeGrayTipEnabled(enabled: Boolean) {
        store.putBoolean("feature.anti_revoke.grayTip", enabled)
    }

    fun isAntiRevokeBlockSelfEnabled(): Boolean =
        store.getBoolean("feature.anti_revoke.blockSelf", false)

    fun setAntiRevokeBlockSelfEnabled(enabled: Boolean) {
        store.putBoolean("feature.anti_revoke.blockSelf", enabled)
    }

    fun getAntiRevokeTipPrefix(): String =
        store.getString("feature.anti_revoke.tipPrefix", "「DX已拦截」")

    fun setAntiRevokeTipPrefix(prefix: String) {
        store.putString("feature.anti_revoke.tipPrefix", prefix.trim().ifBlank { "「DX已拦截」" })
    }

    fun getAvatarTimeSizeTenthsDp(): Int =
        store.getInt("feature.avatar_time.sizeTenthsDp", 85).coerceIn(70, 110)

    fun setAvatarTimeSizeTenthsDp(tenthsDp: Int) {
        store.putInt("feature.avatar_time.sizeTenthsDp", tenthsDp.coerceIn(70, 110))
    }

    fun isAvatarTimeShowSeconds(): Boolean =
        store.getBoolean("feature.avatar_time.showSeconds", true)

    fun setAvatarTimeShowSeconds(showSeconds: Boolean) {
        store.putBoolean("feature.avatar_time.showSeconds", showSeconds)
    }

    fun getAvatarTimeExtraTopDp(): Int {
        val v = store.getInt("feature.avatar_time.extraTopDp", -1)
        return if (v < 0) -1 else v.coerceIn(0, 16)
    }

    fun setAvatarTimeExtraTopDp(extraDp: Int) {
        store.putInt("feature.avatar_time.extraTopDp", if (extraDp < 0) -1 else extraDp.coerceIn(0, 16))
    }

    fun getForwardLimitMax(): Int =
        store.getInt("feature.forward_limit.max", 999).coerceIn(10, 9999)

    fun setForwardLimitMax(max: Int) {
        store.putInt("feature.forward_limit.max", max.coerceIn(10, 9999))
    }

    fun isProfileShowCopy(): Boolean =
        store.getBoolean("feature.profile_id.showCopy", true)

    fun setProfileShowCopy(showCopy: Boolean) {
        store.putBoolean("feature.profile_id.showCopy", showCopy)
    }

    fun getSnsNoDeleteTipText(): String =
        store.getString("feature.sns_no_delete.tipText", "[已拦截]")

    fun setSnsNoDeleteTipText(tip: String) {
        store.putString("feature.sns_no_delete.tipText", tip.ifBlank { "[已拦截]" })
    }

    fun isSnsCacheRecoverEnabled(): Boolean =
        store.getBoolean("feature.sns_no_delete.cacheRecover", true)

    fun setSnsCacheRecoverEnabled(enabled: Boolean) {
        store.putBoolean("feature.sns_no_delete.cacheRecover", enabled)
    }

    fun getGlobalBgVeilPercent(): Int =
        store.getInt("feature.global_bg.veilPercent", 35).coerceIn(0, 95)

    fun setGlobalBgVeilPercent(pct: Int) {
        store.putInt("feature.global_bg.veilPercent", pct.coerceIn(0, 95))
    }

    fun getGlobalBgTheme(): String = THEME_DARK_CARD

    fun setGlobalBgTheme(theme: String) {
        store.putString("feature.global_bg.theme", THEME_DARK_CARD)
    }

    fun getDotLineAccent(): String {
        val raw = store.getString("ui.dotLineAccent", "")
        if (raw.isNotEmpty()) {
            return when (raw) {
                ACCENT_INK, ACCENT_BLUE, ACCENT_GREEN, ACCENT_AMBER,
                ACCENT_ROSE, ACCENT_VIOLET, ACCENT_TEAL, ACCENT_INDIGO,
                ACCENT_SLATE, ACCENT_CUSTOM_RGB -> raw
                else -> ACCENT_INK
            }
        }
        return ACCENT_INK
    }

    fun setDotLineAccent(accentId: String) {
        val normalized = when (accentId) {
            ACCENT_INK, ACCENT_BLUE, ACCENT_GREEN, ACCENT_AMBER,
            ACCENT_ROSE, ACCENT_VIOLET, ACCENT_TEAL, ACCENT_INDIGO,
            ACCENT_SLATE, ACCENT_CUSTOM_RGB -> accentId
            else -> ACCENT_INK
        }
        store.putString("ui.dotLineAccent", normalized)
        store.putString("feature.global_bg.monetPalette", normalized)
    }

    fun getDotLineCustomAccentRgb(): Int {
        val raw = store.getInt("ui.dotLineCustomRgb", 0xFF2563EB.toInt())
        return (raw and 0x00FFFFFF) or (0xFF shl 24)
    }

    fun setDotLineCustomAccentRgb(argb: Int) {
        store.putInt("ui.dotLineCustomRgb", (argb and 0x00FFFFFF) or (0xFF shl 24))
    }

    fun getGlobalBgMonetPalette(): String = getDotLineAccent()

    fun setGlobalBgMonetPalette(paletteId: String) {
        setDotLineAccent(paletteId)
    }

    fun getDotLineStrokeLevel(): Int =
        store.getInt("ui.dotLineStroke", 1).coerceIn(0, 2)

    fun setDotLineStrokeLevel(level: Int) {
        store.putInt("ui.dotLineStroke", level.coerceIn(0, 2))
    }

    fun isDotLineCanvasGridEnabled(): Boolean =
        store.getBoolean("ui.dotLineCanvasGrid", true)

    fun setDotLineCanvasGridEnabled(enabled: Boolean) {
        store.putBoolean("ui.dotLineCanvasGrid", enabled)
    }

    fun getCustomWallpaperPath(): String =
        store.getString("feature.global_bg.customWallpaperPath", "")

    fun setCustomWallpaperPath(path: String) {
        store.putString("feature.global_bg.customWallpaperPath", path.trim())
    }

    fun getCustomMonetSeed(): Int =
        store.getInt("feature.global_bg.customMonetSeed", 0)

    fun setCustomMonetSeed(argb: Int) {
        store.putInt("feature.global_bg.customMonetSeed", argb)
    }

    fun getGlobalBgMonetMode(): String {
        val raw = store.getString("feature.global_bg.monetMode", MONET_MODE_LIGHT)
        return when (raw) {
            MONET_MODE_DARK, MONET_MODE_LIGHT, MONET_MODE_AUTO -> raw
            else -> MONET_MODE_LIGHT
        }
    }

    fun setGlobalBgMonetMode(mode: String) {
        val normalized = when (mode) {
            MONET_MODE_DARK, MONET_MODE_LIGHT, MONET_MODE_AUTO -> mode
            else -> MONET_MODE_LIGHT
        }
        store.putString("feature.global_bg.monetMode", normalized)
    }

    fun isGlobalBgLeftHanded(): Boolean =
        store.getBoolean("feature.global_bg.leftHanded", false)

    fun setGlobalBgLeftHanded(enabled: Boolean) {
        store.putBoolean("feature.global_bg.leftHanded", enabled)
    }

    fun getChatCardMarginXPct(): Int =
        store.getInt("feature.global_bg.chatCardMarginXPct", 6).coerceIn(0, 18)

    fun setChatCardMarginXPct(pct: Int) {
        store.putInt("feature.global_bg.chatCardMarginXPct", pct.coerceIn(0, 18))
    }

    fun getChatCardGapYPct(): Int =
        store.getInt("feature.global_bg.chatCardGapYPct", 5).coerceIn(0, 16)

    fun setChatCardGapYPct(level: Int) {
        store.putInt("feature.global_bg.chatCardGapYPct", level.coerceIn(0, 16))
    }

    fun getChatCardRadiusMode(): Int =
        store.getInt("feature.global_bg.chatCardRadiusMode", 1).coerceIn(0, 2)

    fun setChatCardRadiusMode(mode: Int) {
        store.putInt("feature.global_bg.chatCardRadiusMode", mode.coerceIn(0, 2))
    }

    fun isPinnedStarEnabled(): Boolean =
        store.getBoolean("feature.global_bg.pinnedStar", true)

    fun setPinnedStarEnabled(enabled: Boolean) {
        store.putBoolean("feature.global_bg.pinnedStar", enabled)
    }

    fun getChatTransitionStyle(): String {
        val raw = store.getString("feature.global_bg.chatTransition", CHAT_ANIM_CARD_EXPAND)
        return when (raw) {
            CHAT_ANIM_DEFAULT, CHAT_ANIM_WIPE_RTL, CHAT_ANIM_CARD_EXPAND -> raw
            else -> CHAT_ANIM_CARD_EXPAND
        }
    }

    fun setChatTransitionStyle(style: String) {
        val normalized = when (style) {
            CHAT_ANIM_DEFAULT, CHAT_ANIM_WIPE_RTL, CHAT_ANIM_CARD_EXPAND -> style
            else -> CHAT_ANIM_CARD_EXPAND
        }
        store.putString("feature.global_bg.chatTransition", normalized)
    }

    fun getAppFontStyle(): String {
        val raw = store.getString("ui.appFontStyle", FONT_DEFAULT)
        if (raw.startsWith(FONT_CUSTOM_PREFIX) && raw.length > FONT_CUSTOM_PREFIX.length) return raw
        return FONT_DEFAULT
    }

    fun setAppFontStyle(style: String) {
        val normalized = if (style.startsWith(FONT_CUSTOM_PREFIX) && style.length > FONT_CUSTOM_PREFIX.length) {
            style
        } else {
            FONT_DEFAULT
        }
        store.putString("ui.appFontStyle", normalized)
    }

    fun isSwipeQuoteEnabled(): Boolean =
        store.getBoolean("ui.chatSwipeQuote", true)

    fun setSwipeQuoteEnabled(enabled: Boolean) {
        store.putBoolean("ui.chatSwipeQuote", enabled)
    }

    fun isInputPopAnimEnabled(): Boolean =
        store.getBoolean("ui.chatInputPopAnim", true)

    fun setInputPopAnimEnabled(enabled: Boolean) {
        store.putBoolean("ui.chatInputPopAnim", enabled)
    }

    fun isInputDeleteParticlesEnabled(): Boolean =
        store.getBoolean("ui.chatInputDeleteParticles", true)

    fun setInputDeleteParticlesEnabled(enabled: Boolean) {
        store.putBoolean("ui.chatInputDeleteParticles", enabled)
    }

    fun isSendFlyUpEnabled(): Boolean =
        getSendAnimStyle() != SEND_ANIM_OFF

    fun setSendFlyUpEnabled(enabled: Boolean) {
        store.putBoolean("ui.chatSendFlyUp", enabled)
        store.putString("ui.chatSendAnimStyle", if (enabled) SEND_ANIM_POP_BOUNCE else SEND_ANIM_OFF)
    }

    fun getSendAnimStyle(): String {
        val raw = store.getString("ui.chatSendAnimStyle", "")
        if (raw.isEmpty()) {
            return if (store.getBoolean("ui.chatSendFlyUp", true)) SEND_ANIM_POP_BOUNCE else SEND_ANIM_OFF
        }
        return when (raw) {
            SEND_ANIM_OFF, SEND_ANIM_POP_BOUNCE, SEND_ANIM_FLY_UP -> raw
            else -> SEND_ANIM_POP_BOUNCE
        }
    }

    fun setSendAnimStyle(style: String) {
        val normalized = when (style) {
            SEND_ANIM_OFF, SEND_ANIM_POP_BOUNCE, SEND_ANIM_FLY_UP -> style
            else -> SEND_ANIM_POP_BOUNCE
        }
        store.putString("ui.chatSendAnimStyle", normalized)
        store.putBoolean("ui.chatSendFlyUp", normalized != SEND_ANIM_OFF)
    }

    fun isHeaderMorphEnabled(): Boolean =
        store.getBoolean("ui.headerMorph", true)

    fun setHeaderMorphEnabled(enabled: Boolean) {
        store.putBoolean("ui.headerMorph", enabled)
    }

    fun getDoubleTapBubbleMode(): String {
        val raw = store.getString("ui.doubleTapBubbleMode", DOUBLE_TAP_PILL)
        return when (raw) {
            DOUBLE_TAP_PILL, DOUBLE_TAP_COPY, DOUBLE_TAP_QUOTE, DOUBLE_TAP_OFF -> raw
            else -> DOUBLE_TAP_PILL
        }
    }

    fun setDoubleTapBubbleMode(mode: String) {
        val norm = when (mode) {
            DOUBLE_TAP_PILL, DOUBLE_TAP_COPY, DOUBLE_TAP_QUOTE, DOUBLE_TAP_OFF -> mode
            else -> DOUBLE_TAP_PILL
        }
        store.putString("ui.doubleTapBubbleMode", norm)
    }

    fun isTypingWaveEnabled(): Boolean =
        store.getBoolean("ui.typingWave", true)

    fun setTypingWaveEnabled(enabled: Boolean) {
        store.putBoolean("ui.typingWave", enabled)
    }

    fun isMomentsCardEnabled(): Boolean =
        store.getBoolean("ui.momentsCard", true)

    fun setMomentsCardEnabled(enabled: Boolean) {
        store.putBoolean("ui.momentsCard", enabled)
    }

    fun isMomentsHideCoverEnabled(): Boolean =
        store.getBoolean("ui.momentsHideCover", true)

    fun setMomentsHideCoverEnabled(enabled: Boolean) {
        store.putBoolean("ui.momentsHideCover", enabled)
    }

    fun isMomentsBannerBellEnabled(): Boolean =
        store.getBoolean("ui.momentsBannerBell", true)

    fun setMomentsBannerBellEnabled(enabled: Boolean) {
        store.putBoolean("ui.momentsBannerBell", enabled)
    }

    fun getMomentsMaxTextLines(): Int {
        val v = store.getInt("ui.momentsMaxTextLines", 4)
        return if (v <= 0) 0 else v.coerceIn(1, 20)
    }

    fun setMomentsMaxTextLines(lines: Int) {
        store.putInt("ui.momentsMaxTextLines", if (lines <= 0) 0 else lines.coerceIn(1, 20))
    }

    fun isMomentsShowExpandHintEnabled(): Boolean =
        store.getBoolean("ui.momentsShowExpandHint", true)

    fun setMomentsShowExpandHintEnabled(enabled: Boolean) {
        store.putBoolean("ui.momentsShowExpandHint", enabled)
    }

    fun isMomentsCollapseSnapBackEnabled(): Boolean =
        store.getBoolean("ui.momentsCollapseSnapBack", true)

    fun setMomentsCollapseSnapBackEnabled(enabled: Boolean) {
        store.putBoolean("ui.momentsCollapseSnapBack", enabled)
    }

    fun isMomentsTapDetailEnabled(): Boolean =
        store.getBoolean("ui.momentsTapDetail", true)

    fun setMomentsTapDetailEnabled(enabled: Boolean) {
        store.putBoolean("ui.momentsTapDetail", enabled)
    }

    fun getMomentsPhotoLayout(): String {
        val raw = store.getString("ui.momentsPhotoLayout", MOMENTS_PHOTO_HORIZONTAL)
        return when (raw) {
            MOMENTS_PHOTO_GRID, MOMENTS_PHOTO_SIDE_BY_SIDE -> raw
            else -> MOMENTS_PHOTO_HORIZONTAL
        }
    }

    fun setMomentsPhotoLayout(mode: String) {
        val norm = when (mode) {
            MOMENTS_PHOTO_GRID, MOMENTS_PHOTO_SIDE_BY_SIDE -> mode
            else -> MOMENTS_PHOTO_HORIZONTAL
        }
        store.putString("ui.momentsPhotoLayout", norm)
    }

    fun getRedPacketCardStyle(): String {
        val raw = store.getString("ui.redPacketCardStyle", RED_PACKET_STYLE_SOLID)
        return if (raw == RED_PACKET_STYLE_TRANSPARENT) RED_PACKET_STYLE_TRANSPARENT else RED_PACKET_STYLE_SOLID
    }

    fun setRedPacketCardStyle(style: String) {
        store.putString(
            "ui.redPacketCardStyle",
            if (style == RED_PACKET_STYLE_TRANSPARENT) RED_PACKET_STYLE_TRANSPARENT else RED_PACKET_STYLE_SOLID
        )
    }

    fun isRedPacketTransparentEnabled(): Boolean =
        getRedPacketCardStyle() == RED_PACKET_STYLE_TRANSPARENT

    fun getUiScalePct(): Int = store.getInt("ui.scalePct", 100).coerceIn(80, 125)
    fun setUiScalePct(pct: Int) = store.putInt("ui.scalePct", pct.coerceIn(80, 125))
    fun uiScaleFactor(): Float = getUiScalePct() / 100f

    fun getFontScalePct(): Int = store.getInt("ui.fontScalePct", 100).coerceIn(80, 130)
    fun setFontScalePct(pct: Int) = store.putInt("ui.fontScalePct", pct.coerceIn(80, 130))
    fun fontScaleFactor(): Float = getFontScalePct() / 100f

    fun getBubbleAnimSpeedPct(): Int = store.getInt("ui.anim.bubbleSpeedPct", 100).coerceIn(40, 250)
    fun setBubbleAnimSpeedPct(pct: Int) = store.putInt("ui.anim.bubbleSpeedPct", pct.coerceIn(40, 250))
    fun scaleBubbleAnimDuration(baseMs: Long): Long =
        ((baseMs * 100f) / getBubbleAnimSpeedPct().coerceIn(40, 250)).toLong().coerceIn(40L, 2400L)

    fun getChatTransitionSpeedPct(): Int = store.getInt("ui.anim.chatTransitionSpeedPct", 100).coerceIn(40, 250)
    fun setChatTransitionSpeedPct(pct: Int) = store.putInt("ui.anim.chatTransitionSpeedPct", pct.coerceIn(40, 250))
    fun scaleChatTransitionDuration(baseMs: Long): Long =
        ((baseMs * 100f) / getChatTransitionSpeedPct().coerceIn(40, 250)).toLong().coerceIn(50L, 2400L)

    fun getActiveThemePackId(): String = store.getString("theme_pack.activeId", "")
    fun setActiveThemePackId(id: String) = store.putString("theme_pack.activeId", id.trim())
    fun getActiveThemePackPath(): String = store.getString("theme_pack.activePath", "")
    fun setActiveThemePackPath(path: String) = store.putString("theme_pack.activePath", path.trim())

    fun getOpeningAnimPreset(): String {
        val raw = store.getString("ui.openingAnimPreset", OPENING_ANIM_CONSTELLATION)
        return when (raw) {
            OPENING_ANIM_CONSTELLATION, OPENING_ANIM_DOT_FUSION,
            OPENING_ANIM_AURORA_PRISM, OPENING_ANIM_SPARK_BLOOM, OPENING_ANIM_OFF -> raw
            else -> OPENING_ANIM_CONSTELLATION
        }
    }
    fun setOpeningAnimPreset(preset: String) = store.putString("ui.openingAnimPreset", preset)

    fun isOpeningAnimEnabled(): Boolean = getOpeningAnimPreset() != OPENING_ANIM_OFF
    fun setOpeningAnimEnabled(enabled: Boolean) {
        setOpeningAnimPreset(if (enabled) OPENING_ANIM_CONSTELLATION else OPENING_ANIM_OFF)
    }

    fun isOpeningAnimSoundEnabled(): Boolean = store.getBoolean("ui.openingAnim.sound", true)
    fun setOpeningAnimSoundEnabled(enabled: Boolean) = store.putBoolean("ui.openingAnim.sound", enabled)

    fun isOpeningAnimHapticsEnabled(): Boolean = store.getBoolean("ui.openingAnim.haptics", true)
    fun setOpeningAnimHapticsEnabled(enabled: Boolean) = store.putBoolean("ui.openingAnim.haptics", enabled)

    fun getOpeningAnimShownVersion(): Int = store.getInt("onboarding.openingAnimShownVersion", 0)
    fun isOpeningAnimShown(): Boolean = getOpeningAnimShownVersion() >= CURRENT_OPENING_ANIM_VERSION
    fun setOpeningAnimShown(shown: Boolean) {
        store.putInt(
            "onboarding.openingAnimShownVersion",
            if (shown) CURRENT_OPENING_ANIM_VERSION else 0
        )
    }

    fun getMomentsMaxHorizontalPhotos(): Int =
        store.getInt("ui.momentsMaxHorizontalPhotos", 5).coerceIn(2, 9)

    fun setMomentsMaxHorizontalPhotos(count: Int) {
        store.putInt("ui.momentsMaxHorizontalPhotos", count.coerceIn(2, 9))
    }

    fun isMomentsCompactSingleMediaEnabled(): Boolean =
        store.getBoolean("ui.momentsCompactSingleMedia", true)

    fun setMomentsCompactSingleMediaEnabled(enabled: Boolean) {
        store.putBoolean("ui.momentsCompactSingleMedia", enabled)
    }

    fun getMomentsCardOpacityPct(): Int =
        store.getInt("ui.momentsCardOpacity", 88).coerceIn(0, 100)

    fun setMomentsCardOpacityPct(pct: Int) {
        store.putInt("ui.momentsCardOpacity", pct.coerceIn(0, 100))
    }

    fun isFriendProfileCardEnabled(): Boolean =
        store.getBoolean("ui.friendProfileCard", true)

    fun setFriendProfileCardEnabled(enabled: Boolean) {
        store.putBoolean("ui.friendProfileCard", enabled)
    }

    fun isChatroomInfoCardEnabled(): Boolean =
        store.getBoolean("ui.chatroomInfoCard", true)

    fun setChatroomInfoCardEnabled(enabled: Boolean) {
        store.putBoolean("ui.chatroomInfoCard", enabled)
    }

    fun isVoiceWaveEnabled(): Boolean =
        store.getBoolean("ui.voiceWave", true)

    fun setVoiceWaveEnabled(enabled: Boolean) {
        store.putBoolean("ui.voiceWave", enabled)
    }

    fun isWallpaperEdgeScrimEnabled(): Boolean =
        store.getBoolean("feature.global_bg.edgeScrim", true)

    fun setWallpaperEdgeScrimEnabled(enabled: Boolean) {
        store.putBoolean("feature.global_bg.edgeScrim", enabled)
    }

    fun isWallpaperDepthBlurEnabled(): Boolean =
        store.getBoolean("feature.global_bg.depthBlur", true)

    fun setWallpaperDepthBlurEnabled(enabled: Boolean) {
        store.putBoolean("feature.global_bg.depthBlur", enabled)
    }

    fun getWallpaperBlurLevel(): Int {
        val raw = store.getInt("feature.global_bg.blurLevel", -1)
        if (raw < 0) {
            return if (isWallpaperDepthBlurEnabled()) DEFAULT_WALLPAPER_BLUR_LEVEL else 0
        }
        return raw.coerceIn(0, 100)
    }

    fun setWallpaperBlurLevel(level: Int) {
        val clamped = level.coerceIn(0, 100)
        store.putInt("feature.global_bg.blurLevel", clamped)
        store.putBoolean("feature.global_bg.depthBlur", clamped > 0)
    }

    fun isPrivacyBlurEnabled(): Boolean =
        store.getBoolean("ui.privacyBlur", false)

    fun setPrivacyBlurEnabled(enabled: Boolean) {
        store.putBoolean("ui.privacyBlur", enabled)
    }

    fun getCanvasPatternStyle(): String {
        val v = store.getString("ui.dotLine.patternStyle", PATTERN_DOT_GRID)
        return when (v) {
            PATTERN_DOT_GRID, PATTERN_SQUARE_GRID, PATTERN_DIAGONAL,
            PATTERN_CROSS_GRID, PATTERN_DOT_LINE, PATTERN_ISOMETRIC, PATTERN_NONE -> v
            else -> PATTERN_DOT_GRID
        }
    }

    fun setCanvasPatternStyle(style: String) {
        store.putString("ui.dotLine.patternStyle", style)
        store.putBoolean("ui.dotLine.canvasGrid", style != PATTERN_NONE)
    }

    fun getCanvasPatternScalePct(): Int =
        store.getInt("ui.dotLine.patternScale", 100).coerceIn(35, 250)

    fun setCanvasPatternScalePct(pct: Int) {
        store.putInt("ui.dotLine.patternScale", pct.coerceIn(35, 250))
    }

    fun getCanvasPatternWeightPct(): Int =
        store.getInt("ui.dotLine.patternWeight", 100).coerceIn(35, 250)

    fun setCanvasPatternWeightPct(pct: Int) {
        store.putInt("ui.dotLine.patternWeight", pct.coerceIn(35, 250))
    }

    fun getCanvasPatternOpacityPct(): Int =
        store.getInt("ui.dotLine.patternOpacity", 55).coerceIn(0, 100)

    fun setCanvasPatternOpacityPct(pct: Int) {
        store.putInt("ui.dotLine.patternOpacity", pct.coerceIn(0, 100))
    }

    fun getCanvasPatternSaturationPct(): Int =
        store.getInt("ui.dotLine.patternSat", 0).coerceIn(0, 100)

    fun setCanvasPatternSaturationPct(pct: Int) {
        store.putInt("ui.dotLine.patternSat", pct.coerceIn(0, 100))
    }

    fun getCanvasPatternTintPreset(): String =
        store.getString("ui.dotLine.patternTint", PATTERN_TINT_NEUTRAL)

    fun setCanvasPatternTintPreset(preset: String) {
        store.putString("ui.dotLine.patternTint", preset)
    }

    fun getMomentsCommentSymbolStyle(): String {
        val v = store.getString("ui.moments.commentSymbol", COMMENT_SYMBOL_CURVE)
        return when (v) {
            COMMENT_SYMBOL_CURVE, COMMENT_SYMBOL_NODE, COMMENT_SYMBOL_BRACKET, COMMENT_SYMBOL_NONE -> v
            else -> COMMENT_SYMBOL_CURVE
        }
    }

    fun setMomentsCommentSymbolStyle(style: String) {
        store.putString("ui.moments.commentSymbol", style)
    }

    fun getMomentsCommentContainerStyle(): String {
        val v = store.getString("ui.moments.commentContainer", COMMENT_STYLE_RAIL)
        return when (v) {
            COMMENT_STYLE_RAIL, COMMENT_STYLE_CARD, COMMENT_STYLE_MINIMAL -> v
            else -> COMMENT_STYLE_RAIL
        }
    }

    fun setMomentsCommentContainerStyle(style: String) {
        store.putString("ui.moments.commentContainer", style)
    }

    fun getMomentsCommentSaturationPct(): Int =
        store.getInt("ui.moments.commentSat", 35).coerceIn(0, 100)

    fun setMomentsCommentSaturationPct(pct: Int) {
        store.putInt("ui.moments.commentSat", pct.coerceIn(0, 100))
    }

    fun getMomentsCommentLineGapPct(): Int =
        store.getInt("ui.moments.commentLineGap", 100).coerceIn(40, 200)

    fun setMomentsCommentLineGapPct(pct: Int) {
        store.putInt("ui.moments.commentLineGap", pct.coerceIn(40, 200))
    }

    fun getMomentsCommentDashDensityPct(): Int =
        store.getInt("ui.moments.commentDashDensity", 100).coerceIn(40, 220)

    fun setMomentsCommentDashDensityPct(pct: Int) {
        store.putInt("ui.moments.commentDashDensity", pct.coerceIn(40, 220))
    }

    fun getMomentsCommentRadiusDp(): Int =
        store.getInt("ui.moments.commentRadius", 12).coerceIn(0, 28)

    fun setMomentsCommentRadiusDp(dpVal: Int) {
        store.putInt("ui.moments.commentRadius", dpVal.coerceIn(0, 28))
    }

    fun getActiveBubblePreset(): String =
        store.getString("feature.bubble_theme.activePreset", "")

    fun setActiveBubblePreset(name: String) {
        store.putString("feature.bubble_theme.activePreset", name)
    }

    fun isDisclaimerAccepted(): Boolean =
        store.getBoolean("legal.disclaimerAccepted.v1", false)

    fun setDisclaimerAccepted(accepted: Boolean) {
        store.putBoolean("legal.disclaimerAccepted.v1", accepted)
    }

    fun getOnboardingCompletedVersion(): Int =
        store.getInt("onboarding.completedVersion", 0)

    fun isOnboardingCompleted(): Boolean =
        getOnboardingCompletedVersion() >= CURRENT_ONBOARDING_VERSION

    fun setOnboardingCompleted(completed: Boolean) {
        store.putInt(
            "onboarding.completedVersion",
            if (completed) CURRENT_ONBOARDING_VERSION else 0
        )
    }

    fun getLastMigratedVersionCode(): Int =
        store.getInt("meta.lastMigratedVersionCode", 0)

    fun runUpgradeMigrationsIfNeeded(): Boolean {
        val lastMigrated = getLastMigratedVersionCode()
        if (lastMigrated >= CURRENT_RELEASE_MIGRATION_CODE) return false
        val isReturningConfiguredUser =
            getOnboardingCompletedVersion() >= CURRENT_ONBOARDING_VERSION ||
                (isDisclaimerAccepted() && ALL_FEATURE_KEYS.any { isFeatureEnabled(it) })

        store.putInt("onboarding.openingAnimShownVersion", 0)
        if (getOpeningAnimPreset() == OPENING_ANIM_OFF) {
            setOpeningAnimPreset(OPENING_ANIM_CONSTELLATION)
        }
        setOpeningAnimSoundEnabled(true)
        setOpeningAnimHapticsEnabled(true)
        if (isReturningConfiguredUser) {
            setOnboardingCompleted(true)
        }
        store.putInt("meta.lastMigratedVersionCode", CURRENT_RELEASE_MIGRATION_CODE)
        return true
    }

    fun getRingtoneWhiteList(): List<String> {
        val raw = store.getString("feature.ringtone_mute.whiteList", "[]")
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun setRingtoneWhiteList(list: List<String>) {
        val arr = JSONArray()
        list.filter(String::isNotBlank).forEach { arr.put(it.trim()) }
        store.putString("feature.ringtone_mute.whiteList", arr.toString())
    }

    fun getLogLevel(): DxLog.Level =
        DxLog.Level.fromConfig(store.getString("debug.logLevel", "info"))

    fun setLogLevel(level: DxLog.Level) {
        store.putString("debug.logLevel", level.name.lowercase())
    }

    fun getKeepLogs(): Int =
        store.getInt("debug.keepLogs", 500).coerceIn(50, 5000)

    fun setKeepLogs(keep: Int) {
        store.putInt("debug.keepLogs", keep.coerceIn(50, 5000))
    }

    fun getMinusOneCardMode(): String =
        store.getString("minus_one_card_mode", MINUS_ONE_CARD_WEATHER)
            .takeIf { it == MINUS_ONE_CARD_WEATHER || it == MINUS_ONE_CARD_CASHFLOW }
            ?: MINUS_ONE_CARD_WEATHER

    fun setMinusOneCardMode(mode: String) {
        val safe = if (mode == MINUS_ONE_CARD_CASHFLOW) MINUS_ONE_CARD_CASHFLOW else MINUS_ONE_CARD_WEATHER
        store.putString("minus_one_card_mode", safe)
    }

    fun isBannerWeatherAlertEnabled(): Boolean =
        store.getBoolean("banner_weather_alert_enabled", true)

    fun setBannerWeatherAlertEnabled(enabled: Boolean) {
        store.putBoolean("banner_weather_alert_enabled", enabled)
    }

    fun getMinusOneCardOrder(): List<String> {
        val raw = store.getString("minus_one_card_order", "")
        val allowed = UNIFIED_ALL_CARD_IDS.toSet()
        if (raw.isBlank()) return MINUS_ONE_DEFAULT_ORDER
        return raw.split(",").map { it.trim() }.filter { it in allowed }.distinct()
            .ifEmpty { MINUS_ONE_DEFAULT_ORDER }
    }

    fun setMinusOneCardOrder(order: List<String>) {
        val allowed = UNIFIED_ALL_CARD_IDS.toSet()
        val clean = order.filter { it in allowed }.distinct()
        store.putString("minus_one_card_order", clean.joinToString(","))
    }

    fun getMinusOneHiddenCards(): Set<String> {
        val raw = store.getString("minus_one_hidden_cards", "")
        if (raw.isBlank()) return emptySet()
        val allowed = UNIFIED_ALL_CARD_IDS.toSet()
        return raw.split(",").map { it.trim() }.filter { it in allowed }.toSet()
    }

    fun setMinusOneHiddenCards(hidden: Set<String>) {
        val allowed = UNIFIED_ALL_CARD_IDS.toSet()
        store.putString("minus_one_hidden_cards", hidden.filter { it in allowed }.sorted().joinToString(","))
    }

    fun getMinusOneVisibleCards(): List<String> {
        val hidden = getMinusOneHiddenCards()
        return getMinusOneCardOrder().filter { it !in hidden }
    }

    fun addCardToMinusOne(cardId: String) {
        if (cardId !in UNIFIED_ALL_CARD_IDS) return
        val order = getMinusOneCardOrder().toMutableList()
        if (cardId !in order) order.add(cardId)
        setMinusOneCardOrder(order)
        val hidden = getMinusOneHiddenCards().toMutableSet()
        hidden.remove(cardId)
        setMinusOneHiddenCards(hidden)
    }

    fun removeCardFromMinusOne(cardId: String) {
        val order = getMinusOneCardOrder().toMutableList()
        if (cardId in MINUS_ONE_DEFAULT_ORDER) {
            val hidden = getMinusOneHiddenCards().toMutableSet()
            hidden.add(cardId)
            setMinusOneHiddenCards(hidden)
        } else {
            order.remove(cardId)
            setMinusOneCardOrder(order)
        }
    }

    fun resetMinusOneLayout() {
        store.putString("minus_one_card_order", MINUS_ONE_DEFAULT_ORDER.joinToString(","))
        store.putString("minus_one_hidden_cards", "")
    }

    fun getHiddenDiscoverItems(): Set<String> {
        val raw = store.getString("purify_hidden_discover", "")
        if (raw.isBlank()) return emptySet()
        val allowed = DISCOVER_PURIFY_ITEMS.map { it.first }.toSet()
        return raw.split(",").map { it.trim() }.filter { it in allowed }.toSet()
    }

    fun setHiddenDiscoverItems(hidden: Set<String>) {
        val allowed = DISCOVER_PURIFY_ITEMS.map { it.first }.toSet()
        store.putString("purify_hidden_discover", hidden.filter { it in allowed }.sorted().joinToString(","))
    }

    fun isDiscoverItemHidden(id: String): Boolean = id in getHiddenDiscoverItems()

    fun setDiscoverItemHidden(id: String, hide: Boolean) {
        val cur = getHiddenDiscoverItems().toMutableSet()
        if (hide) cur.add(id) else cur.remove(id)
        setHiddenDiscoverItems(cur)
    }

    fun getHiddenMeItems(): Set<String> {
        val raw = store.getString("purify_hidden_me", "")
        if (raw.isBlank()) return emptySet()
        val allowed = ME_PURIFY_ITEMS.map { it.first }.toSet()
        return raw.split(",").map { it.trim() }.filter { it in allowed }.toSet()
    }

    fun setHiddenMeItems(hidden: Set<String>) {
        val allowed = ME_PURIFY_ITEMS.map { it.first }.toSet()
        store.putString("purify_hidden_me", hidden.filter { it in allowed }.sorted().joinToString(","))
    }

    fun isMeItemHidden(id: String): Boolean = id in getHiddenMeItems()

    fun setMeItemHidden(id: String, hide: Boolean) {
        val cur = getHiddenMeItems().toMutableSet()
        if (hide) cur.add(id) else cur.remove(id)
        setHiddenMeItems(cur)
    }

    fun hasAnyTabPurifyHidden(): Boolean =
        getHiddenDiscoverItems().isNotEmpty() || getHiddenMeItems().isNotEmpty()

    fun getTabPurifyHiddenCount(): Int =
        getHiddenDiscoverItems().size + getHiddenMeItems().size

    fun isMeHubEnabled(): Boolean = store.getBoolean("me_hub_enabled", false)
    fun setMeHubEnabled(enabled: Boolean) = store.putBoolean("me_hub_enabled", enabled)

    fun isMeHubNotesEnabled(): Boolean = store.getBoolean("me_hub_notes", true)
    fun setMeHubNotesEnabled(enabled: Boolean) = store.putBoolean("me_hub_notes", enabled)

    fun isMeHubAnniversaryEnabled(): Boolean = store.getBoolean("me_hub_anniversary", true)
    fun setMeHubAnniversaryEnabled(enabled: Boolean) = store.putBoolean("me_hub_anniversary", enabled)

    fun isMeHubScheduleEnabled(): Boolean = store.getBoolean("me_hub_schedule", true)
    fun setMeHubScheduleEnabled(enabled: Boolean) = store.putBoolean("me_hub_schedule", enabled)

    fun isMeHubPickupEnabled(): Boolean = store.getBoolean("me_hub_pickup", true)
    fun setMeHubPickupEnabled(enabled: Boolean) = store.putBoolean("me_hub_pickup", enabled)

    fun isPickupAutoWeChatScanEnabled(): Boolean = store.getBoolean("me_hub_pickup_auto_wechat", true)
    fun setPickupAutoWeChatScanEnabled(enabled: Boolean) = store.putBoolean("me_hub_pickup_auto_wechat", enabled)

    fun getMeHubCardRadiusDp(): Int = store.getInt("me_hub_card_radius_dp", 18).coerceIn(0, 36)
    fun setMeHubCardRadiusDp(dpVal: Int) = store.putInt("me_hub_card_radius_dp", dpVal.coerceIn(0, 36))

    fun getBannerStyle(): String {
        val v = store.getString("ui.bannerStyle", BANNER_STYLE_BAR)
        return if (v == BANNER_STYLE_CAPSULE) BANNER_STYLE_CAPSULE else BANNER_STYLE_BAR
    }

    fun setBannerStyle(style: String) {
        store.putString("ui.bannerStyle", if (style == BANNER_STYLE_CAPSULE) BANNER_STYLE_CAPSULE else BANNER_STYLE_BAR)
    }

    fun getBannerDisplayMode(): String {
        return when (store.getString("ui.bannerDisplayMode", BANNER_MODE_WEATHER)) {
            BANNER_MODE_COURSE -> BANNER_MODE_COURSE
            BANNER_MODE_PICKUP -> BANNER_MODE_PICKUP
            else -> BANNER_MODE_WEATHER
        }
    }

    fun setBannerDisplayMode(mode: String) {
        val norm = when (mode) {
            BANNER_MODE_COURSE -> BANNER_MODE_COURSE
            BANNER_MODE_PICKUP -> BANNER_MODE_PICKUP
            else -> BANNER_MODE_WEATHER
        }
        store.putString("ui.bannerDisplayMode", norm)
    }

    fun isBannerCourseAlertEnabled(): Boolean = store.getBoolean("ui.bannerCourseAlert", true)
    fun setBannerCourseAlertEnabled(enabled: Boolean) = store.putBoolean("ui.bannerCourseAlert", enabled)

    fun isDockPlusButtonEnabled(): Boolean = store.getBoolean("ui.dockPlusButton", true)
    fun setDockPlusButtonEnabled(enabled: Boolean) = store.putBoolean("ui.dockPlusButton", enabled)

    fun getBannerOffsetYDp(): Int = store.getInt("ui.diy.bannerOffsetYDp", 0).coerceIn(-48, 64)
    fun setBannerOffsetYDp(dpVal: Int) = store.putInt("ui.diy.bannerOffsetYDp", dpVal.coerceIn(-48, 64))

    fun getBannerHeightPct(): Int = store.getInt("ui.diy.bannerHeightPct", 100).coerceIn(60, 160)
    fun setBannerHeightPct(pct: Int) = store.putInt("ui.diy.bannerHeightPct", pct.coerceIn(60, 160))

    fun getBannerScalePct(): Int = store.getInt("ui.diy.bannerScalePct", 100).coerceIn(60, 140)
    fun setBannerScalePct(pct: Int) = store.putInt("ui.diy.bannerScalePct", pct.coerceIn(60, 140))

    fun getDockOffsetYDp(): Int = store.getInt("ui.diy.dockOffsetYDp", 0).coerceIn(-24, 64)
    fun setDockOffsetYDp(dpVal: Int) = store.putInt("ui.diy.dockOffsetYDp", dpVal.coerceIn(-24, 64))

    fun getDockHeightDp(): Int = store.getInt("ui.diy.dockHeightDp", 60).coerceIn(38, 88)
    fun setDockHeightDp(dpVal: Int) = store.putInt("ui.diy.dockHeightDp", dpVal.coerceIn(38, 88))

    fun getDockScalePct(): Int = store.getInt("ui.diy.dockScalePct", 100).coerceIn(65, 135)
    fun setDockScalePct(pct: Int) = store.putInt("ui.diy.dockScalePct", pct.coerceIn(65, 135))

    fun getDockWidthPct(): Int = store.getInt("ui.diy.dockWidthPct", 92).coerceIn(55, 100)
    fun setDockWidthPct(pct: Int) = store.putInt("ui.diy.dockWidthPct", pct.coerceIn(55, 100))

    fun getGlobalCardRadiusDp(): Int = store.getInt("ui.diy.globalCardRadiusDp", 18).coerceIn(0, 36)
    fun setGlobalCardRadiusDp(dpVal: Int) {
        val v = dpVal.coerceIn(0, 36)
        store.putInt("ui.diy.globalCardRadiusDp", v)
        store.putInt("me_hub_card_radius_dp", v)
    }

    fun getGlobalAvatarRadiusPct(): Int = store.getInt("ui.diy.globalAvatarRadiusPct", 50).coerceIn(0, 50)
    fun setGlobalAvatarRadiusPct(pct: Int) = store.putInt("ui.diy.globalAvatarRadiusPct", pct.coerceIn(0, 50))

    fun isChatCapsuleChromeEnabled(): Boolean = store.getBoolean("ui.diy.chatCapsuleChrome", true)
    fun setChatCapsuleChromeEnabled(enabled: Boolean) = store.putBoolean("ui.diy.chatCapsuleChrome", enabled)

    fun getChatCapsuleOpacityPct(): Int = store.getInt("ui.diy.chatCapsuleOpacityPct", 82).coerceIn(0, 100)
    fun setChatCapsuleOpacityPct(pct: Int) = store.putInt("ui.diy.chatCapsuleOpacityPct", pct.coerceIn(0, 100))

    fun isChatChromePeekEnabled(): Boolean = store.getBoolean("ui.diy.chatChromePeek", false)
    fun setChatChromePeekEnabled(enabled: Boolean) = store.putBoolean("ui.diy.chatChromePeek", enabled)

    fun getBannerCapsuleHeightDp(): Int = store.getInt("ui.diy.bannerCapHeightDp", 44).coerceIn(24, 72)
    fun setBannerCapsuleHeightDp(dpVal: Int) = store.putInt("ui.diy.bannerCapHeightDp", dpVal.coerceIn(24, 72))

    fun getBannerCapsuleRadiusPct(): Int = store.getInt("ui.diy.bannerCapRadiusPct", 50).coerceIn(0, 50)
    fun setBannerCapsuleRadiusPct(pct: Int) = store.putInt("ui.diy.bannerCapRadiusPct", pct.coerceIn(0, 50))

    fun getBannerCapsuleOpacityPct(): Int = store.getInt("ui.diy.bannerCapOpacityPct", 90).coerceIn(0, 100)
    fun setBannerCapsuleOpacityPct(pct: Int) = store.putInt("ui.diy.bannerCapOpacityPct", pct.coerceIn(0, 100))

    fun getBannerCapsuleGapDp(): Int = store.getInt("ui.diy.bannerCapGapDp", 10).coerceIn(0, 32)
    fun setBannerCapsuleGapDp(dpVal: Int) = store.putInt("ui.diy.bannerCapGapDp", dpVal.coerceIn(0, 32))

    fun getBannerCapsuleSideSizeDp(): Int = store.getInt("ui.diy.bannerCapSideSizeDp", 44).coerceIn(24, 68)
    fun setBannerCapsuleSideSizeDp(dpVal: Int) = store.putInt("ui.diy.bannerCapSideSizeDp", dpVal.coerceIn(24, 68))

    fun getBannerCapsuleStrokeLevel(): Int = store.getInt("ui.diy.bannerCapStroke", 2).coerceIn(0, 3)
    fun setBannerCapsuleStrokeLevel(level: Int) = store.putInt("ui.diy.bannerCapStroke", level.coerceIn(0, 3))

    fun isAutoCleanupTracesEnabled(): Boolean = store.getBoolean("security.autoCleanupTraces", true)
    fun setAutoCleanupTracesEnabled(enabled: Boolean) = store.putBoolean("security.autoCleanupTraces", enabled)

    fun resetBannerDockDiyDefaults() {
        setBannerOffsetYDp(0)
        setBannerHeightPct(100)
        setBannerScalePct(100)
        setBannerCapsuleHeightDp(44)
        setBannerCapsuleRadiusPct(50)
        setBannerCapsuleOpacityPct(90)
        setBannerCapsuleGapDp(10)
        setBannerCapsuleSideSizeDp(44)
        setBannerCapsuleStrokeLevel(2)
        setChatCapsuleChromeEnabled(true)
        setChatCapsuleOpacityPct(82)
        setChatChromePeekEnabled(false)
        setGlobalAvatarRadiusPct(50)
        setDockOffsetYDp(0)
        setDockHeightDp(60)
        setDockScalePct(100)
        setDockWidthPct(92)
    }

    fun getLastWeatherAlertShownMs(): Long =
        store.getString("weather.lastAlertShownMs", "0").toLongOrNull() ?: 0L

    fun setLastWeatherAlertShownMs(ms: Long) =
        store.putString("weather.lastAlertShownMs", ms.toString())

    fun getLastWeatherAlertKey(): String =
        store.getString("weather.lastAlertKey", "")

    fun setLastWeatherAlertKey(key: String) =
        store.putString("weather.lastAlertKey", key)

    fun getMeHubCardOrder(): List<String> {
        val raw = store.getString("me_hub_card_order", "")
        val allowed = UNIFIED_ALL_CARD_IDS.toSet()
        if (raw.isBlank()) return ME_HUB_DEFAULT_ORDER
        return raw.split(",").map { it.trim() }.filter { it in allowed }.distinct()
            .ifEmpty { ME_HUB_DEFAULT_ORDER }
    }

    fun setMeHubCardOrder(order: List<String>) {
        val allowed = UNIFIED_ALL_CARD_IDS.toSet()
        val clean = order.filter { it in allowed }.distinct()
        store.putString("me_hub_card_order", clean.joinToString(","))
    }

    fun getMeHubHiddenCards(): Set<String> {
        val raw = store.getString("me_hub_hidden_cards", "")
        if (raw.isBlank()) return emptySet()
        val allowed = UNIFIED_ALL_CARD_IDS.toSet()
        return raw.split(",").map { it.trim() }.filter { it in allowed }.toSet()
    }

    fun setMeHubHiddenCards(hidden: Set<String>) {
        val allowed = UNIFIED_ALL_CARD_IDS.toSet()
        store.putString("me_hub_hidden_cards", hidden.filter { it in allowed }.sorted().joinToString(","))
    }

    fun isMeHubCardActive(cardId: String): Boolean {
        if (cardId !in getMeHubCardOrder()) return false
        if (cardId in getMeHubHiddenCards()) return false
        return when (cardId) {
            ME_HUB_CARD_SCHEDULE -> isMeHubScheduleEnabled()
            ME_HUB_CARD_PICKUP -> isMeHubPickupEnabled()
            ME_HUB_CARD_ANNIVERSARY -> isMeHubAnniversaryEnabled()
            ME_HUB_CARD_NOTES -> isMeHubNotesEnabled()
            else -> true
        }
    }

    fun addCardToMeHub(cardId: String) {
        if (cardId !in UNIFIED_ALL_CARD_IDS) return
        val order = getMeHubCardOrder().toMutableList()
        if (cardId !in order) order.add(cardId)
        setMeHubCardOrder(order)
        val hidden = getMeHubHiddenCards().toMutableSet()
        hidden.remove(cardId)
        setMeHubHiddenCards(hidden)
        when (cardId) {
            ME_HUB_CARD_SCHEDULE -> setMeHubScheduleEnabled(true)
            ME_HUB_CARD_PICKUP -> setMeHubPickupEnabled(true)
            ME_HUB_CARD_ANNIVERSARY -> setMeHubAnniversaryEnabled(true)
            ME_HUB_CARD_NOTES -> setMeHubNotesEnabled(true)
        }
    }

    fun removeCardFromMeHub(cardId: String) {
        when (cardId) {
            ME_HUB_CARD_SCHEDULE -> setMeHubScheduleEnabled(false)
            ME_HUB_CARD_PICKUP -> setMeHubPickupEnabled(false)
            ME_HUB_CARD_ANNIVERSARY -> setMeHubAnniversaryEnabled(false)
            ME_HUB_CARD_NOTES -> setMeHubNotesEnabled(false)
            else -> {
                val order = getMeHubCardOrder().toMutableList()
                order.remove(cardId)
                setMeHubCardOrder(order)
            }
        }
    }

    fun resetMeHubLayout() {
        store.putString("me_hub_card_order", ME_HUB_DEFAULT_ORDER.joinToString(","))
        store.putString("me_hub_hidden_cards", "")
        setMeHubScheduleEnabled(true)
        setMeHubPickupEnabled(true)
        setMeHubAnniversaryEnabled(true)
        setMeHubNotesEnabled(true)
    }

    fun toJson(): JSONObject {
        val featuresObj = JSONObject()
        for (key in ALL_FEATURE_KEYS) {
            val item = JSONObject().put("enabled", isFeatureEnabled(key))
            when (key) {
                "anti_revoke" -> {
                    item.put("grayTip", isAntiRevokeGrayTipEnabled())
                    item.put("blockSelf", isAntiRevokeBlockSelfEnabled())
                    item.put("tipPrefix", getAntiRevokeTipPrefix())
                }
                "avatar_time" -> {
                    item.put("sizeTenthsDp", getAvatarTimeSizeTenthsDp())
                    item.put("extraTopDp", getAvatarTimeExtraTopDp())
                    item.put("showSeconds", isAvatarTimeShowSeconds())
                }
                "global_bg" -> {
                    item.put("theme", getGlobalBgTheme())
                    item.put("monetPalette", getGlobalBgMonetPalette())
                    item.put("monetMode", getGlobalBgMonetMode())
                    item.put("leftHanded", isGlobalBgLeftHanded())
                    item.put("chatCardMarginXPct", getChatCardMarginXPct())
                    item.put("chatCardGapYPct", getChatCardGapYPct())
                    item.put("chatCardRadiusMode", getChatCardRadiusMode())
                    item.put("pinnedStar", isPinnedStarEnabled())
                    item.put("chatTransition", getChatTransitionStyle())
                }
                "forward_limit" -> item.put("max", getForwardLimitMax())
                "profile_id" -> item.put("showCopy", isProfileShowCopy())
                "sns_no_delete" -> {
                    item.put("tipText", getSnsNoDeleteTipText())
                    item.put("cacheRecover", isSnsCacheRecoverEnabled())
                }
                "ringtone_mute" -> item.put("whiteList", JSONArray(getRingtoneWhiteList()))
            }
            featuresObj.put(key, item)
        }
        return JSONObject()
            .put("schema", SCHEMA_VERSION)
            .put("appFontStyle", getAppFontStyle())
            .put("chatSwipeQuote", isSwipeQuoteEnabled())
            .put("chatInputPopAnim", isInputPopAnimEnabled())
            .put("chatInputDeleteParticles", isInputDeleteParticlesEnabled())
            .put("chatSendFlyUp", isSendFlyUpEnabled())
            .put("chatSendAnimStyle", getSendAnimStyle())
            .put("headerMorph", isHeaderMorphEnabled())
            .put("doubleTapBubbleMode", getDoubleTapBubbleMode())
            .put("typingWave", isTypingWaveEnabled())
            .put("voiceWave", isVoiceWaveEnabled())
            .put("wallpaperEdgeScrim", isWallpaperEdgeScrimEnabled())
            .put("wallpaperDepthBlur", isWallpaperDepthBlurEnabled())
            .put("wallpaperBlurLevel", getWallpaperBlurLevel())
            .put("momentsCard", isMomentsCardEnabled())
            .put("momentsHideCover", isMomentsHideCoverEnabled())
            .put("momentsBannerBell", isMomentsBannerBellEnabled())
            .put("momentsMaxTextLines", getMomentsMaxTextLines())
            .put("momentsShowExpandHint", isMomentsShowExpandHintEnabled())
            .put("momentsCollapseSnapBack", isMomentsCollapseSnapBackEnabled())
            .put("momentsTapDetail", isMomentsTapDetailEnabled())
            .put("momentsPhotoLayout", getMomentsPhotoLayout())
            .put("momentsMaxHorizontalPhotos", getMomentsMaxHorizontalPhotos())
            .put("momentsCompactSingleMedia", isMomentsCompactSingleMediaEnabled())
            .put("momentsCardOpacity", getMomentsCardOpacityPct())
            .put("friendProfileCard", isFriendProfileCardEnabled())
            .put("dotLineAccent", getDotLineAccent())
            .put("dotLineStroke", getDotLineStrokeLevel())
            .put("dotLineCanvasGrid", isDotLineCanvasGridEnabled())
            .put("privacyBlur", isPrivacyBlurEnabled())
            .put("hiddenDiscoverItems", JSONArray(getHiddenDiscoverItems().sorted()))
            .put("hiddenMeItems", JSONArray(getHiddenMeItems().sorted()))
            .put("meHubEnabled", isMeHubEnabled())
            .put("features", featuresObj)
            .put(
                "debug",
                JSONObject()
                    .put("logLevel", getLogLevel().name.lowercase())
                    .put("keepLogs", getKeepLogs())
            )
    }
}
