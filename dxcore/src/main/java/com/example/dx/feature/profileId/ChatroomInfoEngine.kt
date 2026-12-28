package com.example.dx.feature.profileId

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.OvershootInterpolator
import android.widget.Adapter
import android.widget.FrameLayout
import android.widget.HeaderViewListAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.content.Intent
import com.example.dx.feature.globalBg.MaterialMonetScheme
import com.example.dx.infra.DxConfig
import com.example.dx.infra.DxFontManager
import com.example.dx.infra.DxHooker
import com.example.dx.infra.DxLog
import com.example.dx.ui.DotLineGlyph
import com.example.dx.ui.DotLineIcons
import com.example.dx.ui.panel.MiuiPalette
import com.example.dx.ui.panel.MiuiSwitchView
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal object ChatroomInfoEngine {

    private const val TAG = "ChatroomInfo"
    private const val CHATROOM_INFO_UI = "com.tencent.mm.chatroom.ui.ChatroomInfoUI"
    internal const val TAG_OVERLAY = "dx_chatroom_info_overlay"

    @Volatile
    private var configRef: DxConfig? = null

    @Volatile
    private var hostClassLoaderRef: ClassLoader? = null

    private val stateByActivity: MutableMap<Activity, ChatroomOverlayState> =
        Collections.synchronizedMap(WeakHashMap())

    private enum class MemberTileKind { MEMBER, INVITE, REMOVE }

    private data class MemberTile(
        val kind: MemberTileKind,
        val name: String,
        val avatarKey: Int,
        val bitmap: Bitmap?,
        val clickTargetRef: WeakReference<View>
    )

    private data class PrefEntry(
        val position: Int,
        val key: String,
        val title: String,
        val valueText: String,
        val subtitleText: String,
        val isCheckbox: Boolean,
        val isChecked: Boolean,
        val isDanger: Boolean,
        val isMoreMembers: Boolean,
        val prefObj: Any,
        val rowViewRef: WeakReference<View>?
    )

    private data class ScrapedRoomData(
        val title: String,
        val roomId: String,
        val members: List<MemberTile>,
        val moreMembersPref: PrefEntry?,
        val searchPref: PrefEntry?,
        val prefs: List<PrefEntry>
    )

    private class ChatroomOverlayState(
        val overlayRoot: FrameLayout,
        val scrollView: ScrollView,
        val topBarHost: LinearLayout,
        val backPill: LinearLayout,
        val backIcon: DotLineIconView,
        val titleTv: TextView,
        val searchPill: LinearLayout,
        val searchIcon: DotLineIconView,
        val searchTv: TextView,
        val cardsHost: LinearLayout,
        var nativeListRef: WeakReference<ListView>? = null,
        var nativeActionBarRef: WeakReference<View>? = null,
        var lastData: ScrapedRoomData? = null,
        var lastRenderSig: String = "",
        var activeThemeHash: Int = 0,
        var lastSyncMs: Long = 0L,
        var createdAtMs: Long = SystemClock.uptimeMillis(),
        var activeOverlayShown: Boolean = false,
        var appliedTopInsetPx: Int = -1,
        var loggedScrapeOnce: Boolean = false,
        var initialScrollDone: Boolean = false,
        var switchAnimLockUntilMs: Long = 0L,
        var lastStructuralSig: String = "",
        val switchViewsById: HashMap<String, MiuiSwitchView> = HashMap()
    )

    fun install(config: DxConfig, hooker: DxHooker, classLoader: ClassLoader) {
        configRef = config
        hostClassLoaderRef = classLoader
        try {
            val cls = classLoader.loadClass(CHATROOM_INFO_UI)
            val onResume = findMethodInHierarchy(cls, "onResume")
            if (onResume != null) {
                hooker.hook("global_bg", "dx.chatroom-info.on-resume", onResume) { chain ->
                    val res = chain.proceed()
                    val act = chain.thisObject as? Activity
                    if (act != null && isEnabled()) {
                        val decor = act.window?.decorView
                        decor?.post {
                            try {
                                val st = stateByActivity[act]
                                if (st != null) {
                                    st.lastSyncMs = 0L
                                    syncFromNative(act, force = true)
                                }
                            } catch (_: Throwable) {
                            }
                        }
                        decor?.postDelayed({
                            try {
                                if (!act.isFinishing && !act.isDestroyed && isEnabled()) {
                                    syncFromNative(act, force = true)
                                }
                            } catch (_: Throwable) {
                            }
                        }, 320L)
                    }
                    res
                }
            }
            DxLog.i(TAG, "ChatroomInfoEngine hooks installed on ChatroomInfoUI")
        } catch (t: Throwable) {
            DxLog.w(TAG, "ChatroomInfoEngine hook install skipped: ${t.message}")
        }
    }

    fun isEnabled(cfg: DxConfig? = configRef): Boolean {
        val c = cfg ?: return false
        return c.isFeatureEnabled("global_bg") && c.isChatroomInfoCardEnabled()
    }

    fun isChatroomInfoActivity(activity: Activity?): Boolean =
        activity?.javaClass?.name == CHATROOM_INFO_UI

    fun isChatroomInfoActivityName(className: String?): Boolean =
        className == CHATROOM_INFO_UI

    fun applyIfEligible(
        activity: Activity,
        config: DxConfig,
        scheme: MaterialMonetScheme?,
        isDark: Boolean
    ) {
        if (!isChatroomInfoActivity(activity)) return
        configRef = config
        if (!isEnabled(config)) {
            detach(activity)
            return
        }
        val state = ensureOverlay(activity, config, scheme, isDark) ?: return
        applyTopBarTheme(activity, state, config, scheme, isDark)
        syncFromNative(activity, force = true)
        val decor = activity.window?.decorView ?: return
        for (delay in longArrayOf(120L, 380L, 850L, 1600L)) {
            decor.postDelayed({
                if (!activity.isFinishing && !activity.isDestroyed && isEnabled(config)) {
                    syncFromNative(activity, force = false)
                }
            }, delay)
        }
    }

    fun onPreDrawRefresh(
        activity: Activity,
        config: DxConfig,
        scheme: MaterialMonetScheme?,
        isDark: Boolean
    ) {
        if (!isChatroomInfoActivity(activity)) return
        configRef = config
        if (!isEnabled(config)) {
            if (stateByActivity.containsKey(activity)) detach(activity)
            return
        }
        val state = stateByActivity[activity] ?: ensureOverlay(activity, config, scheme, isDark) ?: return
        val themeChanged = applyTopBarTheme(activity, state, config, scheme, isDark)
        syncTopInset(activity, state)

        if (state.activeOverlayShown) {
            suppressNativeChrome(state)
        }

        val now = SystemClock.uptimeMillis()

        if (now < state.switchAnimLockUntilMs) return
        val ageMs = now - state.createdAtMs
        val intervalMs = when {
            ageMs < 2500L -> 220L
            ageMs < 6000L -> 650L
            else -> 1800L
        }
        if (themeChanged || now - state.lastSyncMs >= intervalMs) {
            syncFromNative(activity, force = themeChanged)
        }
    }

    fun detach(activity: Activity) {
        val state = stateByActivity.remove(activity) ?: return
        try {
            state.nativeListRef?.get()?.let { it.alpha = 1f }
            state.nativeActionBarRef?.get()?.let { ab ->
                ab.alpha = 1f
                if (ab.visibility == View.INVISIBLE) ab.visibility = View.VISIBLE
            }
            (state.overlayRoot.parent as? ViewGroup)?.removeView(state.overlayRoot)
        } catch (_: Throwable) {
        }
    }

    private fun ensureOverlay(
        activity: Activity,
        config: DxConfig,
        scheme: MaterialMonetScheme?,
        isDark: Boolean
    ): ChatroomOverlayState? {
        stateByActivity[activity]?.let { return it }
        val decor = activity.window?.decorView as? ViewGroup ?: return null
        val mountParent = findMountParent(decor) ?: decor
        val dp = activity.resources.displayMetrics.density
        fun dpPx(v: Float): Int = (v * dp).roundToInt()

        val root = FrameLayout(activity).apply {
            tag = TAG_OVERLAY
            setBackgroundColor(Color.TRANSPARENT)
            isClickable = true
            isFocusable = true
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val scrollView = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_ALWAYS
            clipToPadding = false
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val cardsHost = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dpPx(12f), dpPx(6f), dpPx(12f), dpPx(38f))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        scrollView.addView(cardsHost)
        root.addView(scrollView)

        val topBarHost = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpPx(14f), dpPx(8f), dpPx(14f), dpPx(8f))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
        }

        val backPill = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpPx(12f), dpPx(8f), dpPx(16f), dpPx(8f))
            minimumHeight = dpPx(40f)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dpPx(40f)
            )
        }
        val backIcon = DotLineIconView(activity, GlyphKind.BACK, Color.BLACK).apply {
            layoutParams = LinearLayout.LayoutParams(dpPx(18f), dpPx(18f)).apply {
                marginEnd = dpPx(5f)
            }
        }
        val titleTv = TextView(activity).apply {
            text = "聊天信息"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            setTypeface(Typeface.DEFAULT_BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        backPill.addView(backIcon)
        backPill.addView(titleTv)

        val topSpacer = View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }

        val searchPill = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpPx(14f), dpPx(8f), dpPx(15f), dpPx(8f))
            minimumHeight = dpPx(40f)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dpPx(40f)
            )
        }
        val searchIcon = DotLineIconView(activity, GlyphKind.SEARCH, Color.BLACK).apply {
            layoutParams = LinearLayout.LayoutParams(dpPx(17f), dpPx(17f)).apply {
                marginEnd = dpPx(5f)
            }
        }
        val searchTv = TextView(activity).apply {
            text = "查找"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            setTypeface(Typeface.DEFAULT_BOLD)
            maxLines = 1
        }
        searchPill.addView(searchIcon)
        searchPill.addView(searchTv)

        topBarHost.addView(backPill)
        topBarHost.addView(topSpacer)
        topBarHost.addView(searchPill)
        root.addView(topBarHost)

        val state = ChatroomOverlayState(
            overlayRoot = root,
            scrollView = scrollView,
            topBarHost = topBarHost,
            backPill = backPill,
            backIcon = backIcon,
            titleTv = titleTv,
            searchPill = searchPill,
            searchIcon = searchIcon,
            searchTv = searchTv,
            cardsHost = cardsHost
        )

        backPill.setOnClickListener {
            try {
                activity.onBackPressed()
            } catch (_: Throwable) {
                activity.finish()
            }
        }
        searchPill.setOnClickListener {
            triggerSearchAction(activity, state)
        }

        mountParent.addView(root)
        DxFontManager.applyToViewTree(root)
        syncTopInset(activity, state)
        stateByActivity[activity] = state
        return state
    }

    private fun findMountParent(decor: ViewGroup): ViewGroup? {

        val abOverlay = findFirstByClassName(decor, "ActionBarOverlayLayout")
        val abParent = abOverlay?.parent as? FrameLayout
        if (abParent != null && !abParent.javaClass.simpleName.contains("SwipeBack")) {
            return abParent
        }
        return decor.findViewById<ViewGroup>(android.R.id.content) ?: decor
    }

    private fun syncTopInset(activity: Activity, state: ChatroomOverlayState) {
        val statusH = resolveStatusBarHeight(activity)
        val dp = activity.resources.displayMetrics.density
        val loc = IntArray(2)
        state.overlayRoot.getLocationOnScreen(loc)
        val topInset = max(0, statusH - loc[1])
        val padTop = topInset + (6f * dp).roundToInt()
        if (state.appliedTopInsetPx == padTop) return
        state.appliedTopInsetPx = padTop
        val hp = (14f * dp).roundToInt()
        val vp = (8f * dp).roundToInt()
        state.topBarHost.setPadding(hp, padTop, hp, vp)

        val svLp = state.scrollView.layoutParams as? FrameLayout.LayoutParams
        val topBarBottom = padTop + (50f * dp).roundToInt()
        if (svLp != null && svLp.topMargin != topBarBottom) {
            svLp.topMargin = topBarBottom
            state.scrollView.layoutParams = svLp
        }
        val cardSide = (12f * dp).roundToInt()
        val cardTop = (4f * dp).roundToInt()
        val cardBot = (44f * dp).roundToInt()
        state.cardsHost.setPadding(cardSide, cardTop, cardSide, cardBot)
    }

    private fun resolveStatusBarHeight(activity: Activity): Int {
        val resId = activity.resources.getIdentifier("status_bar_height", "dimen", "android")
        val h = if (resId > 0) activity.resources.getDimensionPixelSize(resId) else 0
        return if (h > 0) h else (32f * activity.resources.displayMetrics.density).roundToInt()
    }

    private fun suppressNativeChrome(state: ChatroomOverlayState) {
        state.nativeListRef?.get()?.let { lv ->
            if (lv.alpha != 0f) lv.alpha = 0f
        }
        state.nativeActionBarRef?.get()?.let { ab ->
            if (ab.alpha != 0f) ab.alpha = 0f
            if (ab.visibility == View.VISIBLE) ab.visibility = View.INVISIBLE
        }
    }

    private data class DotLinePalette(
        val isDark: Boolean,
        val primary: Int,
        val onPrimary: Int,
        val onSurface: Int,
        val onSurfaceVar: Int,
        val cardBg: Int,
        val pillBg: Int,
        val pillSurface: Int,
        val borderColor: Int,
        val dividerColor: Int,
        val strokePx: Int,
        val dangerColor: Int
    )

    private fun resolvePalette(
        activity: Activity,
        config: DxConfig,
        scheme: MaterialMonetScheme?,
        isDark: Boolean
    ): DotLinePalette {
        val dp = activity.resources.displayMetrics.density
        val opPct = config.getMomentsCardOpacityPct().coerceIn(15, 100)
        val strokeLvl = config.getDotLineStrokeLevel()
        val primary = scheme?.primary ?: if (isDark) 0xFFF2F4F8.toInt() else 0xFF14161B.toInt()
        val onPrimary = scheme?.onPrimary ?: if (isDark) 0xFF111318.toInt() else Color.WHITE
        val onSurface = scheme?.onSurface ?: if (isDark) 0xFFF3F5F8.toInt() else 0xFF111318.toInt()
        val onSurfaceVar = scheme?.onSurfaceVariant ?: if (isDark) 0xFF96A0B0.toInt() else 0xFF666E7C.toInt()
        val cardBase = scheme?.cardSurface ?: if (isDark) 0xFF181B22.toInt() else 0xFFFFFFFF.toInt()
        val pillSurface = scheme?.searchPillSurface ?: if (isDark) 0xFF222631.toInt() else 0xFFEDF0F5.toInt()
        val outlineBase = scheme?.outlineVariant ?: if (isDark) 0xFF2E3442.toInt() else 0xFFD5DCE6.toInt()

        val cardAlpha = (opPct * 255 / 100).coerceIn(45, 255)
        val pillAlpha = (min(100, opPct + 8) * 255 / 100).coerceIn(65, 250)
        val borderAlpha = when (strokeLvl) {
            0 -> if (isDark) 0x3A else 0x45
            2 -> if (isDark) 0xC8 else 0xE0
            else -> if (isDark) 0x82 else 0xA2
        }
        val strokePx = max(1, (dp * when (strokeLvl) {
            0 -> 0.65f
            2 -> 1.35f
            else -> 1.0f
        }).roundToInt())

        return DotLinePalette(
            isDark = isDark,
            primary = primary,
            onPrimary = onPrimary,
            onSurface = onSurface,
            onSurfaceVar = onSurfaceVar,
            cardBg = withAlpha(cardBase, cardAlpha),
            pillBg = withAlpha(cardBase, pillAlpha),
            pillSurface = pillSurface,
            borderColor = withAlpha(outlineBase, borderAlpha),
            dividerColor = withAlpha(outlineBase, if (isDark) 0x55 else 0x62),
            strokePx = strokePx,
            dangerColor = if (isDark) 0xFFFF7B72.toInt() else 0xFFD93829.toInt()
        )
    }

    private fun applyTopBarTheme(
        activity: Activity,
        state: ChatroomOverlayState,
        config: DxConfig,
        scheme: MaterialMonetScheme?,
        isDark: Boolean
    ): Boolean {
        val opPct = config.getMomentsCardOpacityPct()
        val strokeLvl = config.getDotLineStrokeLevel()
        val avPct = config.getGlobalAvatarRadiusPct().coerceIn(0, 50)
        val primary = scheme?.primary ?: if (isDark) 0xFFF2F4F8.toInt() else 0xFF14161B.toInt()
        val onSurface = scheme?.onSurface ?: if (isDark) 0xFFF3F5F8.toInt() else 0xFF111318.toInt()
        val cardBase = scheme?.cardSurface ?: if (isDark) 0xFF181B22.toInt() else 0xFFFFFFFF.toInt()
        val hash = (opPct * 31) xor (strokeLvl * 97) xor (avPct * 131) xor primary xor onSurface xor cardBase xor (if (isDark) 1 else 0)
        if (state.activeThemeHash == hash) return false
        state.activeThemeHash = hash

        val dp = activity.resources.displayMetrics.density
        val p = resolvePalette(activity, config, scheme, isDark)
        state.backPill.background = roundedBg(p.pillBg, 20f * dp, p.borderColor, p.strokePx)
        state.backIcon.setIconColor(p.onSurface)
        state.titleTv.setTextColor(p.onSurface)
        state.searchPill.background = roundedBg(p.pillBg, 20f * dp, p.borderColor, p.strokePx)
        state.searchIcon.setIconColor(p.onSurface)
        state.searchTv.setTextColor(p.onSurface)
        return true
    }

    private fun syncFromNative(activity: Activity, force: Boolean) {
        val state = stateByActivity[activity] ?: return
        val cfg = configRef ?: return
        state.lastSyncMs = SystemClock.uptimeMillis()

        val decor = activity.window?.decorView as? ViewGroup ?: return
        val listView = state.nativeListRef?.get() ?: findNativeListView(decor)?.also {
            state.nativeListRef = WeakReference(it)
        }
        val actionBar = state.nativeActionBarRef?.get() ?: findNativeActionBar(decor)?.also {
            state.nativeActionBarRef = WeakReference(it)
        }
        if (listView == null) return

        val data = scrapeRoomData(activity, state, listView, actionBar)

        if (data.members.isEmpty() && data.prefs.isEmpty()) return

        state.lastData = data
        state.activeOverlayShown = true
        suppressNativeChrome(state)

        if (state.titleTv.text?.toString() != data.title) {
            state.titleTv.text = data.title
        }
        state.searchPill.visibility = if (data.searchPref != null || findNativeSearchActionView(actionBar) != null) {
            View.VISIBLE
        } else {
            View.GONE
        }

        val sig = buildRenderSignature(data, state.activeThemeHash, cfg.isFeatureEnabled("chatroom_id"))
        if (!force && sig == state.lastRenderSig) return
        state.lastRenderSig = sig

        val structSig = buildStructuralSignature(data, state.activeThemeHash, cfg.isFeatureEnabled("chatroom_id"))
        if (structSig == state.lastStructuralSig && state.switchViewsById.isNotEmpty()) {
            var allUpdatedInPlace = true
            for (p in data.prefs) {
                if (p.isCheckbox) {
                    val idKey = if (p.key.isNotBlank()) p.key else p.title
                    val existingSw = state.switchViewsById[idKey]
                    if (existingSw != null) {
                        if (existingSw.isChecked != p.isChecked) {
                            existingSw.setChecked(p.isChecked, animate = true)
                        }
                    } else {
                        allUpdatedInPlace = false
                        break
                    }
                }
            }
            if (allUpdatedInPlace) return
        }
        state.lastStructuralSig = structSig

        val isDark = (activity.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val scheme = com.example.dx.feature.globalBg.GlobalBgFeature.resolveMonetScheme(activity, cfg)
        val palette = resolvePalette(activity, cfg, scheme, isDark)
        rebuildCards(activity, state, data, palette, cfg)
    }

    private fun buildStructuralSignature(data: ScrapedRoomData, themeHash: Int, showRoomId: Boolean): String {
        val sb = StringBuilder(256)
        sb.append(themeHash).append('|').append(showRoomId).append('|')
        sb.append(data.title).append('|').append(data.roomId).append('|')
        sb.append(data.members.size).append(':')
        for (m in data.members) {
            sb.append(m.kind.ordinal).append(',').append(m.name).append(',').append(m.avatarKey).append(';')
        }
        sb.append('|').append(data.moreMembersPref != null).append('|')
        for (p in data.prefs) {
            sb.append(p.key).append('=').append(p.title).append('/')
                .append(p.valueText).append('/').append(p.subtitleText)
                .append('/').append(p.isCheckbox).append(';')
        }
        return sb.toString()
    }

    private fun buildRenderSignature(data: ScrapedRoomData, themeHash: Int, showRoomId: Boolean): String {
        val sb = StringBuilder(256)
        sb.append(themeHash).append('|').append(showRoomId).append('|')
        sb.append(data.title).append('|').append(data.roomId).append('|')
        sb.append(data.members.size).append(':')
        for (m in data.members) {
            sb.append(m.kind.ordinal).append(',').append(m.name).append(',').append(m.avatarKey).append(';')
        }
        sb.append('|').append(data.moreMembersPref != null).append('|')
        for (p in data.prefs) {
            sb.append(p.key).append('=').append(p.title).append('/')
                .append(p.valueText).append('/').append(p.subtitleText)
                .append('/').append(p.isCheckbox).append('/').append(p.isChecked).append(';')
        }
        return sb.toString()
    }

    private fun scrapeRoomData(
        activity: Activity,
        state: ChatroomOverlayState,
        listView: ListView,
        actionBar: View?
    ): ScrapedRoomData {
        val dp = activity.resources.displayMetrics.density
        val title = scrapeTitle(activity, actionBar)
        val roomId = activity.intent?.getStringExtra("RoomInfo_Id")
            ?: activity.intent?.getStringExtra("Chat_User")
            ?: ""

        val members = ArrayList<MemberTile>()
        val seenCells = HashSet<Int>()
        for (i in 0 until listView.childCount) {
            val row = listView.getChildAt(i) as? ViewGroup ?: continue
            extractMemberRowTiles(row, dp, members, seenCells)
        }

        val prefs = ArrayList<PrefEntry>()
        var moreMembersPref: PrefEntry? = null
        var searchPref: PrefEntry? = null

        val rawAdapter = listView.adapter
        val count = rawAdapter?.count ?: 0
        val firstVis = listView.firstVisiblePosition
        val lastVis = listView.lastVisiblePosition

        val knownTitles = setOf(
            "群聊名称", "群二维码", "群公告", "群管理", "备注", "群备注",
            "查找聊天记录", "查找聊天内容", "消息免打扰", "折叠该聊天", "以下消息仍通知",
            "置顶聊天", "保存到通讯录", "我在群里的昵称", "显示群成员昵称",
            "设置当前聊天背景", "清空聊天记录", "投诉", "退出群聊", "删除并退出"
        )

        for (pos in 0 until count) {
            val item = try { rawAdapter.getItem(pos) } catch (_: Throwable) { null } ?: continue
            val clsName = item.javaClass.name
            if (clsName.contains("Category") ||
                clsName.contains("ContactListExpandPreference") ||
                clsName.contains("ContactListCustomPreference")
            ) {
                continue
            }
            val key = readPrefKey(item)
            if (key.startsWith("roominfo_contact_anchor") ||
                key == "room_header_divider" ||
                key == "chatroom_bottom_pc" ||
                key.contains("small_category")
            ) {
                continue
            }

            val mountedRow = if (pos in firstVis..lastVis) {
                listView.getChildAt(pos - firstVis)
            } else {
                null
            }

            val boundRow = mountedRow ?: try {
                rawAdapter.getView(pos, null, listView)
            } catch (_: Throwable) {
                null
            }

            var titleStr = boundRow?.findViewById<TextView>(android.R.id.title)?.text?.toString()?.trim().orEmpty()
            if (titleStr.isBlank()) titleStr = readPrefTitle(item).trim()
            var summaryStr = boundRow?.findViewById<TextView>(android.R.id.summary)?.text?.toString()?.trim().orEmpty()
            if (summaryStr.isBlank()) summaryStr = readPrefSummary(item).trim()
            var valueStr = ""

            if (boundRow != null) {
                val texts = collectVisibleTexts(boundRow)
                if (titleStr.isBlank() && texts.isNotEmpty()) {

                    titleStr = texts.firstOrNull { it in knownTitles } ?: texts[0]
                }
                val extras = texts.filter { it.isNotBlank() && it != titleStr && it != summaryStr }
                if (extras.isNotEmpty()) {
                    val extraJoined = extras.joinToString("\n")
                    if (titleStr.contains("群公告") || titleStr.contains("以下消息仍通知") || extraJoined.length > 22) {
                        if (summaryStr.isBlank()) summaryStr = extraJoined
                    } else {
                        valueStr = extras.last()
                    }
                }
            }

            if (valueStr in knownTitles && titleStr !in knownTitles) {
                val tmp = titleStr
                titleStr = valueStr
                valueStr = tmp
            }

            if (summaryStr.isBlank() && (key == "room_card" || titleStr.contains("群公告"))) {
                summaryStr = scrapeLongCharSequenceField(item, exclude = titleStr)
            }

            if (valueStr.isBlank() && summaryStr.isNotBlank() &&
                !titleStr.contains("群公告") && !titleStr.contains("以下消息仍通知") &&
                summaryStr.length <= 26 && !summaryStr.contains('\n')
            ) {
                valueStr = summaryStr
                summaryStr = ""
            }
            if (titleStr.isBlank()) continue

            val isMoreMembers = key == "see_room_member" ||
                titleStr.contains("更多群成员") ||
                titleStr.contains("查看全部群成员") ||
                titleStr.contains("View All Group Members", ignoreCase = true)

            val isSearch = key == "room_search_chatting_content" ||
                titleStr == "查找聊天记录" ||
                titleStr == "查找聊天内容" ||
                titleStr.equals("Search Chat History", ignoreCase = true)

            val isCheckbox = isCheckBoxPreference(item, boundRow)
            val isChecked = if (isCheckbox) readPrefChecked(item, boundRow) else false
            val isDanger = key == "del_selector_btn" ||
                key.contains("del_quit") ||
                titleStr.contains("退出群聊") ||
                titleStr.contains("删除并退出") ||
                titleStr.contains("解散该群") ||
                titleStr.contains("Leave Group", ignoreCase = true)

            val entry = PrefEntry(
                position = pos,
                key = key,
                title = titleStr,
                valueText = valueStr,
                subtitleText = summaryStr,
                isCheckbox = isCheckbox,
                isChecked = isChecked,
                isDanger = isDanger,
                isMoreMembers = isMoreMembers,
                prefObj = item,
                rowViewRef = (mountedRow ?: boundRow)?.let { WeakReference(it) }
            )

            when {
                isMoreMembers -> moreMembersPref = entry
                isSearch -> searchPref = entry
                else -> prefs.add(entry)
            }
        }

        if (!state.loggedScrapeOnce && prefs.isNotEmpty()) {
            state.loggedScrapeOnce = true
            val summary = prefs.joinToString(", ") {
                if (it.isCheckbox) "${it.title}[sw=${it.isChecked}]" else "${it.title}(${it.valueText.take(10)})"
            }
            DxLog.i(TAG, "Scraped title='$title' members=${members.size} prefs(${prefs.size}): $summary")
        }

        return ScrapedRoomData(
            title = title,
            roomId = roomId,
            members = members,
            moreMembersPref = moreMembersPref,
            searchPref = searchPref,
            prefs = prefs
        )
    }

    private fun scrapeTitle(activity: Activity, actionBar: View?): String {
        if (actionBar is ViewGroup) {
            val texts = collectVisibleTexts(actionBar)
            val best = texts.firstOrNull { t ->
                (t.contains("聊天信息") || t.contains("群聊信息") || t.contains("Chat Info", ignoreCase = true)) &&
                    !t.contains("群ID")
            }
            if (!best.isNullOrBlank()) return best
        }
        val actTitle = activity.title?.toString()?.trim().orEmpty()
        if (actTitle.isNotBlank() && !actTitle.contains("群ID")) return actTitle
        return "聊天信息"
    }

    private fun extractMemberRowTiles(
        row: ViewGroup,
        dp: Float,
        out: MutableList<MemberTile>,
        seenCells: MutableSet<Int>
    ) {
        if (row.childCount == 0 || row.visibility != View.VISIBLE) return

        var foundAvatarCells = 0
        val candidateCells = ArrayList<ViewGroup>()
        for (i in 0 until row.childCount) {
            val cell = row.getChildAt(i) as? ViewGroup ?: continue
            if (cell.visibility != View.VISIBLE) continue
            val img = findAvatarImageViewInCell(cell, dp)
            if (img != null) {
                foundAvatarCells++
                candidateCells.add(cell)
            }
        }
        if (foundAvatarCells == 0) return

        var seenBlankActionTiles = out.count { it.kind != MemberTileKind.MEMBER }
        for (cell in candidateCells) {
            val idHash = System.identityHashCode(cell)
            if (!seenCells.add(idHash)) continue
            val img = findAvatarImageViewInCell(cell, dp) ?: continue
            val texts = collectVisibleTexts(cell)
            val nick = texts.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
            val desc = buildString {
                cell.contentDescription?.let { append(it).append(' ') }
                img.contentDescription?.let { append(it) }
            }

            val kind = when {
                desc.contains("删除") || desc.contains("移除") || desc.contains("Remove", ignoreCase = true) ->
                    MemberTileKind.REMOVE
                desc.contains("添加") || desc.contains("邀请") || desc.contains("Add", ignoreCase = true) ->
                    MemberTileKind.INVITE
                nick.isBlank() -> {
                    seenBlankActionTiles++
                    if (seenBlankActionTiles == 1) MemberTileKind.INVITE else MemberTileKind.REMOVE
                }
                else -> MemberTileKind.MEMBER
            }

            val bmp = if (kind == MemberTileKind.MEMBER) extractDrawableBitmap(img.drawable) else null
            val avatarKey = if (kind == MemberTileKind.MEMBER) {
                System.identityHashCode(img.drawable) xor (bmp?.let { it.width * 31 + it.height } ?: 0)
            } else {
                kind.ordinal
            }
            val clickTarget = if (img.isClickable) img else cell
            out.add(
                MemberTile(
                    kind = kind,
                    name = when (kind) {
                        MemberTileKind.INVITE -> "邀请"
                        MemberTileKind.REMOVE -> "移除"
                        MemberTileKind.MEMBER -> nick
                    },
                    avatarKey = avatarKey,
                    bitmap = bmp,
                    clickTargetRef = WeakReference(clickTarget)
                )
            )
        }
    }

    private fun findAvatarImageViewInCell(cell: ViewGroup, dp: Float): ImageView? {
        val stack = ArrayDeque<View>()
        stack.addLast(cell)
        var fallback: ImageView? = null
        while (stack.isNotEmpty()) {
            val v = stack.removeFirst()
            if (v.visibility != View.VISIBLE) continue
            if (v is ImageView) {
                val cls = v.javaClass.name
                val w = v.width
                val h = v.height
                val minPx = (34f * dp).toInt()
                val maxPx = (92f * dp).toInt()
                if (cls.contains("Avatar", ignoreCase = true) && w >= minPx) {
                    return v
                }
                if (w in minPx..maxPx && h in minPx..maxPx && kotlin.math.abs(w - h) <= (10f * dp).toInt()) {
                    if (fallback == null) fallback = v
                }
            } else if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    stack.addLast(v.getChildAt(i))
                }
            }
        }
        return fallback
    }

    private fun extractDrawableBitmap(drawable: Drawable?): Bitmap? {
        if (drawable == null) return null
        if (drawable is BitmapDrawable) {
            val b = drawable.bitmap
            if (b != null && !b.isRecycled && b.width > 8 && b.height > 8) return b
        }
        return try {
            val w = drawable.intrinsicWidth.coerceIn(72, 160)
            val h = drawable.intrinsicHeight.coerceIn(72, 160)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val oldBounds = drawable.copyBounds()
            drawable.setBounds(0, 0, w, h)
            drawable.draw(canvas)
            drawable.bounds = oldBounds
            bmp
        } catch (_: Throwable) {
            null
        }
    }

    private fun rebuildCards(
        activity: Activity,
        state: ChatroomOverlayState,
        data: ScrapedRoomData,
        p: DotLinePalette,
        cfg: DxConfig
    ) {
        val dp = activity.resources.displayMetrics.density
        fun dpPx(v: Float): Int = (v * dp).roundToInt()

        state.cardsHost.removeAllViews()
        state.switchViewsById.clear()

        fun makeCard(topMarginDp: Float = 11f): LinearLayout = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(p.cardBg, 16f * dp, p.borderColor, p.strokePx)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dpPx(topMarginDp)
            }
        }

        fun addInsetDivider(parent: LinearLayout, indentDp: Float = 16f) {
            parent.addView(View(activity).apply {
                setBackgroundColor(p.dividerColor)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    max(1, (dp * 0.7f).roundToInt())
                ).apply {
                    marginStart = dpPx(indentDp)
                    marginEnd = dpPx(16f)
                }
            })
        }

        if (data.members.isNotEmpty()) {
            val avPct = cfg.getGlobalAvatarRadiusPct().coerceIn(0, 50)
            val hasMoreFooter = data.moreMembersPref != null
            val memberCard = makeCard(topMarginDp = 2f).apply {
                clipChildren = false
                clipToPadding = false
                setPadding(dpPx(10f), dpPx(14f), dpPx(10f), dpPx(if (hasMoreFooter) 12f else 16f))
            }
            val cols = 5
            val rowsCount = (data.members.size + cols - 1) / cols
            for (r in 0 until rowsCount) {
                val rowLayout = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.TOP
                    clipChildren = false
                    clipToPadding = false
                    setPadding(0, 0, 0, dpPx(2f))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (r > 0) topMargin = dpPx(10f)
                    }
                }
                for (c in 0 until cols) {
                    val idx = r * cols + c
                    if (idx < data.members.size) {
                        rowLayout.addView(buildMemberCell(activity, data.members[idx], p, dp, avPct))
                    } else {
                        rowLayout.addView(View(activity).apply {
                            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                        })
                    }
                }
                memberCard.addView(rowLayout)
            }

            val morePref = data.moreMembersPref
            if (morePref != null) {
                memberCard.addView(View(activity).apply {
                    setBackgroundColor(p.dividerColor)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        max(1, (dp * 0.7f).roundToInt())
                    ).apply {
                        topMargin = dpPx(14f)
                        marginStart = dpPx(8f)
                        marginEnd = dpPx(8f)
                    }
                })
                val moreRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                    setPadding(0, dpPx(11f), 0, dpPx(4f))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                    setOnClickListener { dispatchPreferenceClick(activity, state, morePref) }
                }
                moreRow.addView(TextView(activity).apply {
                    text = "查看全部群成员"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setTextColor(p.onSurfaceVar)
                })
                moreRow.addView(DotLineIconView(activity, GlyphKind.CHEVRON, p.onSurfaceVar).apply {
                    layoutParams = LinearLayout.LayoutParams(dpPx(14f), dpPx(14f)).apply {
                        marginStart = dpPx(3f)
                    }
                })
                memberCard.addView(moreRow)
            }
            state.cardsHost.addView(memberCard)
        }

        val groupInfoPrefs = ArrayList<PrefEntry>()
        val notifyPinPrefs = ArrayList<PrefEntry>()
        val displayPrefs = ArrayList<PrefEntry>()
        val utilityPrefs = ArrayList<PrefEntry>()
        val dangerPrefs = ArrayList<PrefEntry>()

        for (entry in data.prefs) {
            when {
                entry.isDanger -> dangerPrefs.add(entry)
                isGroupMetaPref(entry) -> groupInfoPrefs.add(entry)
                isNotifyPinPref(entry) -> notifyPinPrefs.add(entry)
                isUtilityPref(entry) -> utilityPrefs.add(entry)
                else -> displayPrefs.add(entry)
            }
        }

        val showRoomIdRow = cfg.isFeatureEnabled("chatroom_id") && data.roomId.isNotBlank()

        if (groupInfoPrefs.isNotEmpty() || showRoomIdRow) {
            val card2 = makeCard()
            groupInfoPrefs.forEachIndexed { idx, entry ->
                if (idx > 0) addInsetDivider(card2)
                card2.addView(buildPrefRow(activity, state, entry, p, dp, indentedDot = false))
            }
            if (showRoomIdRow) {
                if (groupInfoPrefs.isNotEmpty()) addInsetDivider(card2)
                card2.addView(buildRoomIdCopyRow(activity, data.roomId, p, dp))
            }
            state.cardsHost.addView(card2)
        }

        if (notifyPinPrefs.isNotEmpty()) {
            val card3 = makeCard()
            notifyPinPrefs.forEachIndexed { idx, entry ->
                val isSubBullet = isIndentedNotifySubPref(entry)
                if (idx > 0) addInsetDivider(card3, indentDp = if (isSubBullet) 30f else 16f)
                card3.addView(buildPrefRow(activity, state, entry, p, dp, indentedDot = isSubBullet))
            }
            state.cardsHost.addView(card3)
        }

        if (displayPrefs.isNotEmpty()) {
            val card4 = makeCard()
            displayPrefs.forEachIndexed { idx, entry ->
                if (idx > 0) addInsetDivider(card4)
                card4.addView(buildPrefRow(activity, state, entry, p, dp, indentedDot = false))
            }
            state.cardsHost.addView(card4)
        }

        if (utilityPrefs.isNotEmpty()) {
            val card5 = makeCard()
            utilityPrefs.forEachIndexed { idx, entry ->
                if (idx > 0) addInsetDivider(card5)
                card5.addView(buildPrefRow(activity, state, entry, p, dp, indentedDot = false))
            }
            state.cardsHost.addView(card5)
        }

        for (danger in dangerPrefs) {
            val dangerCard = makeCard(topMarginDp = 12f).apply {
                gravity = Gravity.CENTER
                setPadding(dpPx(16f), dpPx(15f), dpPx(16f), dpPx(15f))
                setOnClickListener { dispatchPreferenceClick(activity, state, danger) }
            }
            dangerCard.addView(TextView(activity).apply {
                text = danger.title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(p.dangerColor)
                gravity = Gravity.CENTER
            })
            state.cardsHost.addView(dangerCard)
        }

        DxFontManager.applyToViewTree(state.cardsHost)
        if (!state.initialScrollDone && data.members.isNotEmpty()) {
            state.initialScrollDone = true
            state.scrollView.post { state.scrollView.scrollTo(0, 0) }
        }
    }

    private fun buildMemberCell(
        activity: Activity,
        tile: MemberTile,
        p: DotLinePalette,
        dp: Float,
        avPct: Int
    ): LinearLayout {
        fun dpPx(v: Float): Int = (v * dp).roundToInt()
        val avatarSize = dpPx(48f)
        val clampedPct = avPct.coerceIn(0, 50)
        val cell = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            clipToPadding = false
            setPadding(dpPx(2f), dpPx(3f), dpPx(2f), dpPx(6f))
            minimumHeight = avatarSize + dpPx(30f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                try {
                    val target = tile.clickTargetRef.get()
                    if (target != null) {
                        if (!target.performClick()) {
                            (target.parent as? View)?.performClick()
                        }
                    }
                } catch (t: Throwable) {
                    DxLog.w(TAG, "Member tile click failed: ${t.message}")
                }
            }
        }

        fun makeAvatarShapeBg(strokeW: Int, strokeColor: Int): GradientDrawable = GradientDrawable().apply {
            if (clampedPct >= 49) {
                shape = GradientDrawable.OVAL
            } else {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = avatarSize * (clampedPct / 100f)
            }
            setColor(p.pillSurface)
            setStroke(strokeW, strokeColor)
        }

        if (tile.kind == MemberTileKind.MEMBER) {
            val ring = FrameLayout(activity).apply {
                background = makeAvatarShapeBg(max(1, (dp * 0.75f).roundToInt()), p.borderColor)
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        val w = view.width
                        val h = view.height
                        if (w <= 0 || h <= 0) return
                        val s = min(w, h)
                        val l = (w - s) / 2
                        val t = (h - s) / 2
                        outline.setRoundRect(l, t, l + s, t + s, s * (clampedPct / 100f))
                    }
                }
                clipToOutline = true
                layoutParams = LinearLayout.LayoutParams(avatarSize, avatarSize)
            }
            val iv = MemberAvatarImageView(activity, clampedPct).apply {
                if (tile.bitmap != null && !tile.bitmap.isRecycled) {
                    setImageBitmap(tile.bitmap)
                }
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                ).apply {
                    val inset = max(1, (dp * 0.8f).roundToInt())
                    setMargins(inset, inset, inset, inset)
                }
            }
            ring.addView(iv)
            cell.addView(ring)
        } else {

            val circleBtn = FrameLayout(activity).apply {
                background = makeAvatarShapeBg(p.strokePx, p.borderColor)
                layoutParams = LinearLayout.LayoutParams(avatarSize, avatarSize)
            }
            val glyph = if (tile.kind == MemberTileKind.INVITE) GlyphKind.PLUS else GlyphKind.MINUS
            circleBtn.addView(DotLineIconView(activity, glyph, p.onSurface).apply {
                layoutParams = FrameLayout.LayoutParams(dpPx(20f), dpPx(20f), Gravity.CENTER)
            })
            cell.addView(circleBtn)
        }

        cell.addView(TextView(activity).apply {
            text = tile.name
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(p.onSurfaceVar)
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP
            includeFontPadding = true
            setSingleLine(true)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            minHeight = dpPx(20f)
            setPadding(dpPx(1f), dpPx(1f), dpPx(1f), dpPx(4f))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dpPx(6f)
            }
        })
        return cell
    }

    private fun buildPrefRow(
        activity: Activity,
        state: ChatroomOverlayState,
        entry: PrefEntry,
        p: DotLinePalette,
        dp: Float,
        indentedDot: Boolean
    ): LinearLayout {
        fun dpPx(v: Float): Int = (v * dp).roundToInt()
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                dpPx(if (indentedDot) 18f else 16f),
                dpPx(14.5f),
                dpPx(16f),
                dpPx(14.5f)
            )
            minimumHeight = dpPx(52f)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        if (indentedDot) {
            val dotSize = dpPx(5f)
            row.addView(View(activity).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(withAlpha(p.onSurfaceVar, 0x99))
                }
                layoutParams = LinearLayout.LayoutParams(dotSize, dotSize).apply {
                    marginEnd = dpPx(9f)
                }
            })
        }

        val textCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        textCol.addView(TextView(activity).apply {
            text = entry.title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            setTextColor(p.onSurface)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        if (entry.subtitleText.isNotBlank()) {
            textCol.addView(TextView(activity).apply {
                text = entry.subtitleText
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f)
                setTextColor(p.onSurfaceVar)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setLineSpacing(dp * 2f, 1.0f)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dpPx(3f)
                }
            })
        }
        row.addView(textCol)

        if (entry.isCheckbox) {
            val switchPalette = toMiuiSwitchPalette(p)
            val idKey = if (entry.key.isNotBlank()) entry.key else entry.title
            val sw = MiuiSwitchView(activity, switchPalette).apply {
                setChecked(entry.isChecked, animate = false)
                layoutParams = LinearLayout.LayoutParams(dpPx(48f), dpPx(26f)).apply {
                    marginStart = dpPx(10f)
                }
            }
            state.switchViewsById[idKey] = sw
            sw.onCheckedChangeListener = { targetChecked ->

                state.switchAnimLockUntilMs = SystemClock.uptimeMillis() + 340L
                toggleNativeCheckBoxPreference(activity, state, entry, targetChecked)
            }
            row.setOnClickListener {
                sw.performClick()
            }
            row.addView(sw)
        } else {
            val isQrRow = entry.key == "room_qr_code" || entry.title.contains("群二维码")
            if (isQrRow) {
                row.addView(DotLineIconView(activity, GlyphKind.QR_GRID, p.onSurfaceVar).apply {
                    layoutParams = LinearLayout.LayoutParams(dpPx(18f), dpPx(18f)).apply {
                        marginStart = dpPx(8f)
                        marginEnd = dpPx(6f)
                    }
                })
            } else if (entry.valueText.isNotBlank()) {
                row.addView(TextView(activity).apply {
                    text = entry.valueText
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    setTextColor(p.onSurfaceVar)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    maxWidth = dpPx(165f)
                    gravity = Gravity.END
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        marginStart = dpPx(10f)
                        marginEnd = dpPx(5f)
                    }
                })
            }
            row.addView(DotLineIconView(activity, GlyphKind.CHEVRON, p.onSurfaceVar).apply {
                layoutParams = LinearLayout.LayoutParams(dpPx(15f), dpPx(15f))
            })
            row.setOnClickListener { dispatchPreferenceClick(activity, state, entry) }
        }
        return row
    }

    private fun buildRoomIdCopyRow(
        activity: Activity,
        roomId: String,
        p: DotLinePalette,
        dp: Float
    ): LinearLayout {
        fun dpPx(v: Float): Int = (v * dp).roundToInt()
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpPx(16f), dpPx(14f), dpPx(16f), dpPx(14f))
            minimumHeight = dpPx(50f)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                try {
                    val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("DX 群ID", roomId))
                    Toast.makeText(activity, "已复制 群ID: $roomId", Toast.LENGTH_SHORT).show()
                } catch (_: Throwable) {
                }
            }
        }
        row.addView(TextView(activity).apply {
            text = "群聊 ID"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            setTextColor(p.onSurface)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(TextView(activity).apply {
            text = roomId
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(p.onSurfaceVar)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.MIDDLE
            maxWidth = dpPx(175f)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dpPx(7f)
            }
        })
        row.addView(DotLineIconView(activity, GlyphKind.COPY, p.onSurfaceVar).apply {
            layoutParams = LinearLayout.LayoutParams(dpPx(16f), dpPx(16f))
        })
        return row
    }

    private fun isGroupMetaPref(e: PrefEntry): Boolean {
        val k = e.key
        val t = e.title
        return k == "room_name" || k == "room_qr_code" || k == "room_card" ||
            k == "room_remark" || k == "manage_room" || k == "room_manager" ||
            t.contains("群聊名称") || t.contains("群二维码") || t.contains("群公告") ||
            t.contains("群管理") || t == "备注" || t.contains("群备注")
    }

    private fun isNotifyPinPref(e: PrefEntry): Boolean {
        val k = e.key
        val t = e.title
        return k == "room_notify_new_msg" || k == "room_fold" || k == "room_placed_to_the_top" ||
            k == "room_save_to_contact" || k.contains("special_follow") || k.contains("box_notify") ||
            t.contains("消息免打扰") || t.contains("折叠该聊天") || t.contains("以下消息仍通知") ||
            t.contains("置顶聊天") || t.contains("保存到通讯录")
    }

    private fun isIndentedNotifySubPref(e: PrefEntry): Boolean {
        val k = e.key
        val t = e.title
        return k == "room_fold" || k.contains("special_follow") ||
            t.contains("折叠该聊天") || t.contains("以下消息仍通知")
    }

    private fun isUtilityPref(e: PrefEntry): Boolean {
        val k = e.key
        val t = e.title
        return k == "room_clear_chatting_history" || k == "room_expose" ||
            t.contains("清空聊天记录") || t == "投诉"
    }

    private fun triggerSearchAction(activity: Activity, state: ChatroomOverlayState) {
        val searchPref = state.lastData?.searchPref
        if (searchPref != null) {
            dispatchPreferenceClick(activity, state, searchPref)
            return
        }
        val ab = state.nativeActionBarRef?.get() as? ViewGroup
        val searchBtn = findNativeSearchActionView(ab)
        if (searchBtn != null) {
            try {
                if (searchBtn.performClick()) return
            } catch (_: Throwable) {
            }
        }
        Toast.makeText(activity, "未找到查找聊天记录入口", Toast.LENGTH_SHORT).show()
    }

    private fun findNativeSearchActionView(actionBar: View?): View? {
        if (actionBar !is ViewGroup) return null
        val stack = ArrayDeque<View>()
        stack.addLast(actionBar)
        var rightmostClickable: View? = null
        var maxX = -1
        while (stack.isNotEmpty()) {
            val v = stack.removeFirst()
            val desc = v.contentDescription?.toString().orEmpty()
            if (desc.contains("搜索") || desc.contains("查找") || desc.contains("Search", ignoreCase = true)) {
                return v
            }
            if (v.isClickable && v.width > 0 && v.left > maxX) {
                maxX = v.left
                rightmostClickable = v
            }
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) stack.addLast(v.getChildAt(i))
            }
        }
        return rightmostClickable
    }

    private fun dispatchPreferenceClick(
        activity: Activity,
        state: ChatroomOverlayState,
        entry: PrefEntry
    ) {

        if (entry.isMoreMembers) {
            val roomId = state.lastData?.roomId
                ?: activity.intent?.getStringExtra("RoomInfo_Id")
                ?: activity.intent?.getStringExtra("Chat_User")
                ?: ""
            if (roomId.isNotBlank() && launchSeeRoomMemberUi(activity, roomId, state.lastData?.title.orEmpty())) {
                return
            }
        }

        val prefScreen = resolvePreferenceScreen(activity)
        val treeClick = findOnPreferenceTreeClickMethod(activity.javaClass, entry.prefObj.javaClass)
        if (treeClick != null && prefScreen != null) {
            try {
                treeClick.isAccessible = true
                val handled = treeClick.invoke(activity, prefScreen, entry.prefObj) as? Boolean ?: false
                if (handled) {
                    DxLog.i(TAG, "Dispatched '${entry.title}' via onPreferenceTreeClick(key=${entry.key})")
                    return
                }
            } catch (t: Throwable) {
                DxLog.w(TAG, "onPreferenceTreeClick('${entry.title}') failed: ${t.message}")
            }
        }

        val listView = state.nativeListRef?.get()
        if (listView != null && entry.position >= 0) {
            try {
                val id = listView.adapter?.getItemId(entry.position) ?: entry.position.toLong()
                val v = entry.rowViewRef?.get()
                    ?: listView.getChildAt(entry.position - listView.firstVisiblePosition)
                    ?: View(activity)
                val itemListener = listView.onItemClickListener
                if (itemListener != null) {
                    itemListener.onItemClick(listView, v, entry.position, id)
                    DxLog.i(TAG, "Dispatched '${entry.title}' via listView.onItemClickListener(pos=${entry.position})")
                    return
                }
                if (listView.performItemClick(v, entry.position, id)) {
                    DxLog.i(TAG, "Dispatched '${entry.title}' via listView.performItemClick")
                    return
                }
            } catch (t: Throwable) {
                DxLog.w(TAG, "performItemClick('${entry.title}') failed: ${t.message}")
            }
        }

        try {
            val rv = entry.rowViewRef?.get()
            if (rv != null) {
                if (rv.performClick()) return
                if (rv is ViewGroup) clickFirstClickableChild(rv)
            }
        } catch (_: Throwable) {
        }
    }

    private fun launchSeeRoomMemberUi(activity: Activity, roomId: String, title: String): Boolean {
        val candidates = listOf(
            "com.tencent.mm.chatroom.ui.SeeRoomMemberUI",
            "com.tencent.mm.chatroom.ui.ChatroomMemberSearchUI"
        )
        for (clsName in candidates) {
            try {
                val intent = Intent().setClassName(activity.packageName, clsName).apply {
                    putExtra("RoomInfo_Id", roomId)
                    putExtra("Chat_User", roomId)
                    putExtra("mRoomId", roomId)
                    putExtra("Is_Chatroom", true)
                    putExtra("fromChatting", true)
                    val countMatch = Regex("\\((\\d+)\\)").find(title)
                    val memberCount = countMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
                    if (memberCount != null) {
                        putExtra("RoomInfo_Count", memberCount)
                    }
                    activity.intent?.extras?.let { src ->
                        if (src.containsKey("Is_RoomOwner")) putExtra("Is_RoomOwner", src.getBoolean("Is_RoomOwner"))
                        if (src.containsKey("is_chatroom_owner")) putExtra("is_chatroom_owner", src.getBoolean("is_chatroom_owner"))
                    }
                }
                activity.startActivity(intent)
                DxLog.i(TAG, "Launched $clsName directly for roomId=$roomId")
                return true
            } catch (t: Throwable) {
                DxLog.w(TAG, "Direct $clsName launch failed: ${t.message}")
            }
        }
        return false
    }

    private fun clickFirstClickableChild(vg: ViewGroup): Boolean {
        for (i in 0 until vg.childCount) {
            val ch = vg.getChildAt(i)
            if (ch.hasOnClickListeners() && ch.performClick()) return true
            if (ch is ViewGroup && clickFirstClickableChild(ch)) return true
        }
        return false
    }

    private fun toggleNativeCheckBoxPreference(
        activity: Activity,
        state: ChatroomOverlayState,
        entry: PrefEntry,
        targetChecked: Boolean
    ) {
        val pref = entry.prefObj
        var dispatchedBy = ""

        val sp = try {
            activity.getSharedPreferences("${activity.packageName}_preferences", Context.MODE_PRIVATE)
        } catch (_: Throwable) {
            null
        }
        val spBefore = if (sp != null && entry.key.isNotBlank()) sp.getBoolean(entry.key, false) else false
        val prefSwBefore = findPrefBoundSwitchBtn(pref)
        val chkBefore = readPrefDirectIsChecked(pref)

        setPrefChecked(pref, targetChecked, entry.rowViewRef?.get())
        val chkAfterSet = readPrefDirectIsChecked(pref)

        if (invokePreferenceOnChangeListener(pref, targetChecked)) {
            dispatchedBy = "onPreferenceChangeListener"
        }

        if (dispatchedBy.isEmpty()) {
            val prefScreen = resolvePreferenceScreen(activity)
            val treeClick = findOnPreferenceTreeClickMethod(activity.javaClass, pref.javaClass)
            if (treeClick != null && prefScreen != null) {
                try {
                    treeClick.isAccessible = true
                    val handled = treeClick.invoke(activity, prefScreen, pref) as? Boolean ?: false
                    if (handled) dispatchedBy = "onPreferenceTreeClick"
                } catch (t: Throwable) {
                    DxLog.w(TAG, "onPreferenceTreeClick('${entry.title}') failed: ${t.message}")
                }
            }
        }

        if (dispatchedBy.isEmpty()) {
            val listView = state.nativeListRef?.get()
            val rowView = entry.rowViewRef?.get()
                ?: if (listView != null && entry.position in 0 until (listView.adapter?.count ?: 0)) {
                    try { listView.adapter.getView(entry.position, null, listView) } catch (_: Throwable) { null }
                } else {
                    null
                }
            val switchBtn = rowView?.let { findMmSwitchBtn(it) }
            if (switchBtn != null && invokeMmSwitchToggle(switchBtn, targetChecked)) {
                dispatchedBy = "MMSwitchBtn.onStatusChange"
            }
        }

        if (dispatchedBy.isEmpty()) {
            dispatchPreferenceClick(activity, state, entry)
            dispatchedBy = "dispatchPreferenceClick"
        }

        val spAfter = if (sp != null && entry.key.isNotBlank()) sp.getBoolean(entry.key, false) else false
        val chkAfterDispatch = readPrefDirectIsChecked(pref)
        DxLog.i(
            TAG,
            "Toggled '${entry.title}' (key=${entry.key}) -> $targetChecked via $dispatchedBy " +
                "[cls=${pref.javaClass.simpleName} hasSw=${prefSwBefore != null} " +
                "chk=$chkBefore->$chkAfterSet->$chkAfterDispatch sp=$spBefore->$spAfter]"
        )

        val decor = activity.window?.decorView
        decor?.postDelayed({
            if (!activity.isFinishing && !activity.isDestroyed) {
                state.switchAnimLockUntilMs = 0L
                syncFromNative(activity, force = true)
            }
        }, 360L)
        decor?.postDelayed({
            if (!activity.isFinishing && !activity.isDestroyed) {
                syncFromNative(activity, force = true)
            }
        }, 760L)
    }

    private fun invokePreferenceOnChangeListener(pref: Any, newValue: Boolean): Boolean {

        var c: Class<*>? = pref.javaClass
        while (c != null && c != Any::class.java) {
            for (f in c.declaredFields) {
                if (Modifier.isStatic(f.modifiers)) continue
                try {
                    f.isAccessible = true
                    val listener = f.get(pref) ?: continue
                    if (listener === pref || listener is Context || listener is View || listener is CharSequence) continue
                    val cb = listener.javaClass.methods.firstOrNull { m ->
                        m.declaringClass != Any::class.java &&
                            m.parameterTypes.size == 2 &&
                            m.parameterTypes[0].isAssignableFrom(pref.javaClass) &&
                            m.parameterTypes[1] == Any::class.java &&
                            m.returnType == Boolean::class.javaPrimitiveType
                    }
                    if (cb != null) {
                        cb.isAccessible = true
                        val ok = cb.invoke(listener, pref, java.lang.Boolean.valueOf(newValue)) as? Boolean ?: false
                        if (ok) return true
                    }
                } catch (_: Throwable) {
                }
            }

            val callM = c.declaredMethods.firstOrNull { m ->
                !Modifier.isStatic(m.modifiers) &&
                    m.name == "callChangeListener" &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0] == Any::class.java &&
                    m.returnType == Boolean::class.javaPrimitiveType
            }
            if (callM != null) {
                try {
                    callM.isAccessible = true
                    val ok = callM.invoke(pref, java.lang.Boolean.valueOf(newValue)) as? Boolean ?: false
                    if (ok) return true
                } catch (_: Throwable) {
                }
            }
            c = c.superclass
        }
        return false
    }

    private fun findMmSwitchBtn(root: View): View? {
        if (root.javaClass.simpleName.contains("SwitchBtn") || root is android.widget.Checkable) {
            return root
        }
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val found = findMmSwitchBtn(root.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }

    private fun invokeMmSwitchToggle(switchBtn: View, targetChecked: Boolean): Boolean {
        val setCheck = findBooleanSetter(switchBtn.javaClass, listOf("setCheck", "setChecked"))
        if (setCheck != null) {
            try {
                setCheck.isAccessible = true
                setCheck.invoke(switchBtn, targetChecked)
            } catch (_: Throwable) {
            }
        }

        var c: Class<*>? = switchBtn.javaClass
        while (c != null && c != View::class.java && c != Any::class.java) {
            for (f in c.declaredFields) {
                if (Modifier.isStatic(f.modifiers)) continue
                try {
                    f.isAccessible = true
                    val listener = f.get(switchBtn) ?: continue
                    val cb = listener.javaClass.methods.firstOrNull { m ->
                        m.declaringClass != Any::class.java &&
                            m.name == "onStatusChange" &&
                            m.parameterTypes.size == 1 &&
                            m.parameterTypes[0] == Boolean::class.javaPrimitiveType &&
                            m.returnType == Void.TYPE
                    }
                    if (cb != null) {
                        cb.isAccessible = true
                        cb.invoke(listener, targetChecked)
                        return true
                    }
                } catch (_: Throwable) {
                }
            }
            c = c.superclass
        }
        return false
    }

    private fun resolvePreferenceScreen(activity: Activity): Any? {
        var c: Class<*>? = activity.javaClass
        while (c != null && c != Activity::class.java && c != Any::class.java) {
            for (m in c.declaredMethods) {
                if (m.parameterTypes.isEmpty() &&
                    (m.name == "getPreferenceScreen" || m.returnType.name.endsWith("IPreferenceScreen") || m.returnType.simpleName == "q")
                ) {
                    try {
                        m.isAccessible = true
                        val v = m.invoke(activity)
                        if (v != null && (v is Adapter || v.javaClass.name.contains("preference", ignoreCase = true))) {
                            return v
                        }
                    } catch (_: Throwable) {
                    }
                }
            }
            c = c.superclass
        }
        return null
    }

    private fun findOnPreferenceTreeClickMethod(actCls: Class<*>, prefCls: Class<*>): Method? {
        var c: Class<*>? = actCls
        while (c != null && c != Activity::class.java && c != Any::class.java) {
            for (m in c.declaredMethods) {
                if (m.name == "onPreferenceTreeClick" && m.parameterTypes.size == 2 &&
                    m.parameterTypes[1].isAssignableFrom(prefCls)
                ) {
                    return m
                }
            }
            c = c.superclass
        }
        return null
    }

    private fun readPrefKey(pref: Any): String {
        val m = findZeroArgStringMethod(pref.javaClass, listOf("getKey", "r"))
        if (m != null) {
            try {
                m.isAccessible = true
                val s = m.invoke(pref) as? String
                if (!s.isNullOrBlank()) return s
            } catch (_: Throwable) {
            }
        }

        var c: Class<*>? = pref.javaClass
        while (c != null && c != Any::class.java) {
            for (f in c.declaredFields) {
                if (f.type == String::class.java && !Modifier.isStatic(f.modifiers)) {
                    try {
                        f.isAccessible = true
                        val s = f.get(pref) as? String ?: continue
                        if (s.length in 3..48 && s.all { it.isLowerCase() || it.isDigit() || it == '_' }) {
                            return s
                        }
                    } catch (_: Throwable) {
                    }
                }
            }
            c = c.superclass
        }
        return ""
    }

    private fun readPrefTitle(pref: Any): String {
        val m = findZeroArgCharSeqMethod(pref.javaClass, listOf("getTitle", "s"))
        if (m != null) {
            try {
                m.isAccessible = true
                val cs = m.invoke(pref) as? CharSequence
                if (!cs.isNullOrBlank()) return cs.toString()
            } catch (_: Throwable) {
            }
        }
        return ""
    }

    private fun readPrefSummary(pref: Any): String {
        val m = findZeroArgCharSeqMethod(pref.javaClass, listOf("getSummary", "y"))
        if (m != null) {
            try {
                m.isAccessible = true
                val cs = m.invoke(pref) as? CharSequence
                if (!cs.isNullOrBlank()) return cs.toString()
            } catch (_: Throwable) {
            }
        }
        return ""
    }

    private fun scrapeLongCharSequenceField(pref: Any, exclude: String): String {
        var best = ""
        var c: Class<*>? = pref.javaClass
        while (c != null && c != Any::class.java) {
            for (f in c.declaredFields) {
                if (Modifier.isStatic(f.modifiers)) continue
                if (CharSequence::class.java.isAssignableFrom(f.type)) {
                    try {
                        f.isAccessible = true
                        val s = (f.get(pref) as? CharSequence)?.toString()?.trim().orEmpty()
                        if (s.isNotBlank() && s != exclude && !s.startsWith("room_") && s.length > best.length) {
                            best = s
                        }
                    } catch (_: Throwable) {
                    }
                }
            }
            c = c.superclass
        }
        return best
    }

    private fun isCheckBoxPreference(pref: Any, mountedRow: View?): Boolean {
        var c: Class<*>? = pref.javaClass
        while (c != null && c != Any::class.java) {
            if (c.simpleName.contains("CheckBoxPreference") || c.simpleName.contains("SwitchPreference")) {
                return true
            }
            c = c.superclass
        }
        if (mountedRow != null && findMmSwitchBtn(mountedRow) != null) return true
        return false
    }

    private fun readPrefChecked(pref: Any, rowView: View?): Boolean {

        val sw = rowView?.let { findMmSwitchBtn(it) }
        if (sw != null) {
            val swM = findZeroArgBooleanMethod(sw.javaClass, listOf("isCheck", "isChecked"))
            if (swM != null) {
                try {
                    swM.isAccessible = true
                    return (swM.invoke(sw) as? Boolean) == true
                } catch (_: Throwable) {
                }
            }
            val desc = sw.contentDescription?.toString().orEmpty()
            if (desc.contains("已开启") || desc.contains("已打开") || desc.equals("ON", ignoreCase = true)) return true
            if (desc.contains("已关闭") || desc.equals("OFF", ignoreCase = true)) return false

            try {
                val f = sw.javaClass.declaredFields.firstOrNull {
                    !Modifier.isStatic(it.modifiers) &&
                        it.type == Boolean::class.javaPrimitiveType &&
                        (it.name == "x" || it.name.contains("check", ignoreCase = true))
                }
                if (f != null) {
                    f.isAccessible = true
                    return f.getBoolean(sw)
                }
            } catch (_: Throwable) {
            }
        }

        val prefSw = findPrefBoundSwitchBtn(pref)
        if (prefSw != null && prefSw !== sw) {
            readMmSwitchChecked(prefSw)?.let { return it }
        }

        readPrefDirectIsChecked(pref)?.let { return it }

        try {
            val cbCls = findCheckBoxPreferenceClass(pref.javaClass) ?: pref.javaClass
            val f = cbCls.declaredFields.firstOrNull {
                !Modifier.isStatic(it.modifiers) && it.type == Boolean::class.javaPrimitiveType
            }
            if (f != null) {
                f.isAccessible = true
                return f.getBoolean(pref)
            }
        } catch (_: Throwable) {
        }
        return false
    }

    private fun findCheckBoxPreferenceClass(cls: Class<*>): Class<*>? {
        var c: Class<*>? = cls
        while (c != null && c != Any::class.java) {
            if (c.simpleName.contains("CheckBoxPreference") || c.simpleName.contains("SwitchPreference")) {
                return c
            }
            c = c.superclass
        }
        return null
    }

    private fun readPrefDirectIsChecked(pref: Any): Boolean? {

        val cbCls = findCheckBoxPreferenceClass(pref.javaClass)
        if (cbCls != null) {
            val declaredGetter = cbCls.declaredMethods.firstOrNull { m ->
                !Modifier.isStatic(m.modifiers) &&
                    Modifier.isPublic(m.modifiers) &&
                    m.parameterTypes.isEmpty() &&
                    m.returnType == Boolean::class.javaPrimitiveType
            }
            if (declaredGetter != null) {
                try {
                    declaredGetter.isAccessible = true
                    return (declaredGetter.invoke(pref) as? Boolean) == true
                } catch (_: Throwable) {
                }
            }
        }
        val named = findZeroArgBooleanMethod(pref.javaClass, listOf("isChecked", "R", "V", "K", "S", "W"))
        if (named != null) {
            try {
                named.isAccessible = true
                return (named.invoke(pref) as? Boolean) == true
            } catch (_: Throwable) {
            }
        }
        return null
    }

    private fun findPrefBoundSwitchBtn(pref: Any): View? {
        var c: Class<*>? = pref.javaClass
        while (c != null && c != Any::class.java) {
            for (f in c.declaredFields) {
                if (Modifier.isStatic(f.modifiers)) continue
                try {
                    f.isAccessible = true
                    val v = f.get(pref) as? View ?: continue
                    if (v.javaClass.simpleName.contains("SwitchBtn") || v is android.widget.Checkable) {
                        return v
                    }
                } catch (_: Throwable) {
                }
            }
            c = c.superclass
        }
        return null
    }

    private fun readMmSwitchChecked(sw: View): Boolean? {
        val swM = findZeroArgBooleanMethod(sw.javaClass, listOf("isCheck", "isChecked"))
        if (swM != null) {
            try {
                swM.isAccessible = true
                return (swM.invoke(sw) as? Boolean) == true
            } catch (_: Throwable) {
            }
        }
        try {
            val f = sw.javaClass.declaredFields.firstOrNull {
                !Modifier.isStatic(it.modifiers) &&
                    it.type == Boolean::class.javaPrimitiveType &&
                    (it.name == "x" || it.name.contains("check", ignoreCase = true))
            }
            if (f != null) {
                f.isAccessible = true
                return f.getBoolean(sw)
            }
        } catch (_: Throwable) {
        }
        return null
    }

    private fun syncMmSwitchChecked(sw: View, checked: Boolean) {
        val setCheck = findBooleanSetter(sw.javaClass, listOf("setCheck", "setChecked"))
        if (setCheck != null) {
            try {
                setCheck.isAccessible = true
                setCheck.invoke(sw, checked)
            } catch (_: Throwable) {
            }
        }

        try {
            val f = sw.javaClass.declaredFields.firstOrNull {
                !Modifier.isStatic(it.modifiers) &&
                    it.type == Boolean::class.javaPrimitiveType &&
                    (it.name == "x" || it.name.contains("check", ignoreCase = true))
            }
            if (f != null) {
                f.isAccessible = true
                f.setBoolean(sw, checked)
            }
        } catch (_: Throwable) {
        }
    }

    private fun setPrefChecked(pref: Any, checked: Boolean, rowView: View? = null) {

        findPrefBoundSwitchBtn(pref)?.let { syncMmSwitchChecked(it, checked) }
        rowView?.let { findMmSwitchBtn(it) }?.let { syncMmSwitchChecked(it, checked) }

        val cbCls = findCheckBoxPreferenceClass(pref.javaClass)
        var invokedSetter = false
        if (cbCls != null) {
            for (m in cbCls.declaredMethods) {
                if (!Modifier.isStatic(m.modifiers) &&
                    Modifier.isPublic(m.modifiers) &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0] == Boolean::class.javaPrimitiveType &&
                    m.returnType == Void.TYPE
                ) {
                    try {
                        m.isAccessible = true
                        m.invoke(pref, checked)
                        invokedSetter = true
                    } catch (_: Throwable) {
                    }
                }
            }
        }

        if (!invokedSetter || readPrefDirectIsChecked(pref) != checked) {
            try {
                val targetCls = cbCls ?: pref.javaClass
                val f = targetCls.declaredFields.firstOrNull {
                    !Modifier.isStatic(it.modifiers) && it.type == Boolean::class.javaPrimitiveType
                }
                if (f != null) {
                    f.isAccessible = true
                    f.setBoolean(pref, checked)
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun findZeroArgStringMethod(cls: Class<*>, names: List<String>): Method? {
        for (n in names) {
            var c: Class<*>? = cls
            while (c != null && c != Any::class.java) {
                c.declaredMethods.firstOrNull {
                    it.name == n && it.parameterTypes.isEmpty() && it.returnType == String::class.java
                }?.let { return it }
                c = c.superclass
            }
        }
        return null
    }

    private fun findZeroArgCharSeqMethod(cls: Class<*>, names: List<String>): Method? {
        for (n in names) {
            var c: Class<*>? = cls
            while (c != null && c != Any::class.java) {
                c.declaredMethods.firstOrNull {
                    it.name == n && it.parameterTypes.isEmpty() &&
                        CharSequence::class.java.isAssignableFrom(it.returnType)
                }?.let { return it }
                c = c.superclass
            }
        }
        return null
    }

    private fun findZeroArgBooleanMethod(cls: Class<*>, names: List<String>): Method? {
        for (n in names) {
            var c: Class<*>? = cls
            while (c != null && c != Any::class.java) {
                c.declaredMethods.firstOrNull {
                    it.name == n && it.parameterTypes.isEmpty() &&
                        it.returnType == Boolean::class.javaPrimitiveType
                }?.let { return it }
                c = c.superclass
            }
        }
        return null
    }

    private fun findBooleanSetter(cls: Class<*>, names: List<String>): Method? {
        for (n in names) {
            var c: Class<*>? = cls
            while (c != null && c != Any::class.java) {
                c.declaredMethods.firstOrNull {
                    it.name == n && it.parameterTypes.size == 1 &&
                        it.parameterTypes[0] == Boolean::class.javaPrimitiveType
                }?.let { return it }
                c = c.superclass
            }
        }
        return null
    }

    private fun findMethodInHierarchy(cls: Class<*>, name: String): Method? {
        var c: Class<*>? = cls
        while (c != null && c != Any::class.java) {
            c.declaredMethods.firstOrNull { it.name == name && it.parameterTypes.isEmpty() }?.let { return it }
            c = c.superclass
        }
        return null
    }

    private fun findNativeListView(root: ViewGroup): ListView? {
        val byId = root.findViewById<View>(android.R.id.list)
        if (byId is ListView) return byId
        val stack = ArrayDeque<View>()
        stack.addLast(root)
        while (stack.isNotEmpty()) {
            val v = stack.removeFirst()
            if (v.tag == TAG_OVERLAY) continue
            if (v is ListView) return v
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) stack.addLast(v.getChildAt(i))
            }
        }
        return null
    }

    private fun findNativeActionBar(root: ViewGroup): View? =
        findFirstByClassName(root, "ActionBarContainer")

    private fun findFirstByClassName(root: ViewGroup, simpleName: String): View? {
        val stack = ArrayDeque<View>()
        stack.addLast(root)
        while (stack.isNotEmpty()) {
            val v = stack.removeFirst()
            if (v.tag == TAG_OVERLAY) continue
            if (v.javaClass.simpleName == simpleName) return v
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) stack.addLast(v.getChildAt(i))
            }
        }
        return null
    }

    private fun collectVisibleTexts(root: View): List<String> {
        val out = ArrayList<String>()
        val stack = ArrayDeque<View>()
        stack.addLast(root)
        while (stack.isNotEmpty()) {
            val v = stack.removeFirst()
            if (v.visibility != View.VISIBLE) continue
            if (v is TextView) {
                val s = v.text?.toString()?.trim().orEmpty()
                if (s.isNotBlank()) out.add(s)
            } else if (v is ViewGroup) {
                for (i in 0 until v.childCount) stack.addLast(v.getChildAt(i))
            }
        }
        return out
    }

    private fun roundedBg(fill: Int, radiusPx: Float, strokeColor: Int, strokePx: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fill)
            if (strokePx > 0 && strokeColor != Color.TRANSPARENT) {
                setStroke(strokePx, strokeColor)
            }
        }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)

    private fun toMiuiSwitchPalette(p: DotLinePalette): MiuiPalette = MiuiPalette(
        isDark = p.isDark,
        primary = p.primary,
        onPrimary = p.onPrimary,
        primarySoftBg = p.pillSurface,
        primarySoftText = p.primary,
        surface = p.cardBg,
        cardBg = p.cardBg,
        segmentTrackBg = p.pillSurface,
        segmentActiveBg = p.primary,
        secondaryBtnBg = p.pillSurface,
        secondaryBtnText = p.onSurface,
        textPrimary = p.onSurface,
        textSecondary = p.onSurfaceVar,
        sectionHeader = p.onSurfaceVar,
        divider = p.borderColor,
        switchTrackOff = p.pillSurface,
        switchThumb = if (p.isDark) 0xFFE6EBF2.toInt() else Color.WHITE,
        switchDisabledOn = withAlpha(p.primary, 115),
        switchDisabledOff = withAlpha(p.pillSurface, 120),
        successBg = p.pillSurface,
        successText = p.onSurface,
        warnBg = p.pillSurface,
        warnStroke = p.borderColor,
        warnText = p.onSurface,
        errorBg = p.pillSurface,
        errorText = p.dangerColor,
        ripple = if (p.isDark) 0x26FFFFFF else 0x1A000000
    )

    private class MemberAvatarImageView(
        context: Context,
        initialPct: Int
    ) : ImageView(context) {
        private val radiusPct: Int = initialPct.coerceIn(0, 50)
        private val clipPath = Path()
        private val clipRect = RectF()
        private var pathW = 0
        private var pathH = 0

        init {
            scaleType = ScaleType.CENTER_CROP
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    val w = view.width
                    val h = view.height
                    if (w <= 0 || h <= 0) return
                    val s = min(w, h)
                    val l = (w - s) / 2
                    val t = (h - s) / 2
                    outline.setRoundRect(l, t, l + s, t + s, s * (radiusPct / 100f))
                }
            }
            clipToOutline = true
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            rebuildClipPath(w, h)
            invalidateOutline()
        }

        private fun rebuildClipPath(w: Int, h: Int) {
            if (w <= 0 || h <= 0 || (pathW == w && pathH == h)) return
            pathW = w
            pathH = h
            val s = min(w, h).toFloat()
            val l = (w - s) * 0.5f
            val t = (h - s) * 0.5f
            val r = s * (radiusPct / 100f)
            clipPath.reset()
            clipRect.set(l, t, l + s, t + s)
            if (radiusPct >= 50) {
                clipPath.addOval(clipRect, Path.Direction.CW)
            } else if (radiusPct > 0) {
                clipPath.addRoundRect(clipRect, r, r, Path.Direction.CW)
            } else {
                clipPath.addRect(clipRect, Path.Direction.CW)
            }
        }

        override fun onDraw(canvas: Canvas) {
            val w = width
            val h = height
            if (w > 0 && h > 0 && radiusPct > 0) {
                rebuildClipPath(w, h)
                val save = canvas.save()
                canvas.clipPath(clipPath)
                super.onDraw(canvas)
                canvas.restoreToCount(save)
            } else {
                super.onDraw(canvas)
            }
        }
    }

    private enum class GlyphKind { BACK, SEARCH, PLUS, MINUS, CHEVRON, QR_GRID, COPY }

    private class DotLineIconView(
        context: Context,
        private val kind: GlyphKind,
        initialColor: Int
    ) : View(context) {

        private var iconColor = initialColor
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val path = Path()
        private val rect = RectF()

        fun setIconColor(color: Int) {
            if (iconColor == color) return
            iconColor = color
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val s = min(width, height).toFloat()
            if (s <= 0f) return
            val glyph = when (kind) {
                GlyphKind.BACK -> DotLineGlyph.BACK
                GlyphKind.CHEVRON -> DotLineGlyph.CHEVRON
                GlyphKind.SEARCH -> DotLineGlyph.SEARCH
                GlyphKind.PLUS -> DotLineGlyph.PLUS
                GlyphKind.MINUS -> DotLineGlyph.MINUS
                GlyphKind.QR_GRID -> DotLineGlyph.QR_GRID
                GlyphKind.COPY -> DotLineGlyph.COPY
            }
            DotLineIcons.draw(
                canvas, glyph, width * 0.5f, height * 0.5f, s,
                iconColor, strokePaint, fillPaint, path, rect
            )
        }
    }
}
