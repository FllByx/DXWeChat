package com.example.dx.feature.sns

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import com.example.dx.feature.globalBg.MaterialMonetScheme
import com.example.dx.feature.globalBg.WeChatRealDataProvider
import com.example.dx.infra.DxConfig
import com.example.dx.infra.DxHooker
import com.example.dx.infra.DxLog
import com.example.dx.ui.DotLineGlyph
import com.example.dx.ui.DotLineIcons
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

internal object MomentsCardEngine {
    private const val TAG = "MomentsCard"

    private const val TAG_KEY_CARD_STATE = 0x5A584D01
    private const val TAG_KEY_MULTI_HOOKED = 0x5A584D02
    private const val TAG_KEY_PHOTO_OUTLINE = 0x5A584D03
    private const val TAG_KEY_EXPAND_WIRED = 0x5A584D05
    private const val TAG_KEY_OP_TV = 0x5A584D06
    private const val TAG_KEY_PHOTO_CFG_SIG = 0x5A584D07
    private const val TAG_KEY_SIDE_BY_SIDE_WIDTH = 0x5A584D08
    private const val TAG_KEY_AVATAR_CLIP_SIG = 0x5A584D09
    private const val TAG_KEY_FOOTER_WATCHED = 0x5A584D0A

    private const val MAX_TEXT_LINES = 4
    private const val MAX_HORIZONTAL_PHOTOS = 5
    private const val TAG_NOTIFY_BELL = "dx_moments_notify_btn"
    private const val IMPROVE_HEADER_UIC = "com.tencent.mm.plugin.sns.ui.improve.component.header.ImproveHeaderUIC"
    private const val SNS_COMMENT_FOOTER_CLASS = "com.tencent.mm.plugin.sns.ui.SnsCommentFooter"

    @Volatile private var activeConfig: DxConfig? = null
    @Volatile private var activeHooker: DxHooker? = null
    @Volatile private var cachedEnabled: Boolean = true
    @Volatile private var lastEnabledCheckMs: Long = 0L
    @Volatile private var cachedCfgSig: Int = 0
    @Volatile private var cachedCfgSigSchemeId: Int = 0
    @Volatile private var cachedCfgSigNight: Boolean = false
    @Volatile private var lastCfgSigCheckMs: Long = 0L
    private val coreHooksInstalled = AtomicBoolean(false)
    private val hookedMultiPhotoClasses = Collections.newSetFromMap(ConcurrentHashMap<Class<*>, Boolean>())
    private val hookedSingleMediaClasses = Collections.newSetFromMap(ConcurrentHashMap<Class<*>, Boolean>())
    private val reflectorCache = ConcurrentHashMap<Class<*>, ItemReflector>()
    private val expandedPostKeys = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private val expandedCardAnchorOffset = ConcurrentHashMap<String, Int>()
    private val optimisticLikeOverride = ConcurrentHashMap<String, Pair<Boolean, Int>>()
    private val headerUicByActivity = Collections.synchronizedMap(java.util.WeakHashMap<Activity, WeakReference<Any>>())
    private val unreadCountByActivity = Collections.synchronizedMap(java.util.WeakHashMap<Activity, Int>())
    private val notifyBtnByActivity = Collections.synchronizedMap(java.util.WeakHashMap<Activity, WeakReference<MomentsNotifyBellView>>())
    private val commentFooterByActivity = Collections.synchronizedMap(java.util.WeakHashMap<Activity, WeakReference<ViewGroup>>())
    private val lastFooterScanMsByActivity = Collections.synchronizedMap(java.util.WeakHashMap<Activity, Long>())
    private val timelineCtxCache = Collections.synchronizedMap(java.util.WeakHashMap<Context, Boolean>())
    private val actionBarThrottleMap = Collections.synchronizedMap(java.util.WeakHashMap<View, LongArray>())
    private val transparentColorDrawable = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
    @Volatile private var actionBarSetPrimaryBgMethod: Method? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var interactionUtilInstance: Any? = null
    @Volatile private var interactionClipWrapperField: Field? = null
    @Volatile private var interactionPopupWindowField: Field? = null
    @Volatile private var interactionDismiss1Method: Method? = null
    @Volatile private var interactionDismiss2Method: Method? = null
    @Volatile private var lastInteractionContentViewRef: WeakReference<View>? = null

    private enum class AutoAction { NONE, LIKE, COMMENT }

    @Volatile private var pendingAction: AutoAction = AutoAction.NONE
    @Volatile private var pendingActionAtMs: Long = 0L
    @Volatile private var lastActionConsumedAtMs: Long = 0L

    private data class ItemReflector(
        val isTimelineItem: Boolean,
        val getAvatarImage: Method? = null,
        val getNickNameText: Method? = null,
        val getPublishTimeText: Method? = null,
        val getContentText: Method? = null,
        val getContentContainer: Method? = null,
        val getRightPanelLayout: Method? = null,
        val getSubLayout: Method? = null,
        val getCommentImage: Method? = null,
        val getCommentContainer: Method? = null,
        val getDivider: Method? = null,
        val getWeComTagImage: Method? = null,
        val getCompanyNameText: Method? = null,
        val getData: Method? = null
    )

    private class CardHolderState(
        val headerRow: LinearLayout,
        val dxAvatarView: ClippedAvatarImageView,
        val dxNickTv: TextView,
        val dxTimeTv: TextView,
        val footerBar: LinearLayout,
        val likeBtn: LinearLayout,
        val heartDrawable: HeartIconDrawable,
        val likeCountTv: TextView,
        val commentBtn: LinearLayout,
        val commentIconDrawable: CommentIconDrawable,
        val commentCountTv: TextView
    ) {
        var currentPostKey: String = ""
        var currentTalker: String = ""
        var currentLocalId: Int = 0
        var currentSnsLocalIdStr: String = ""
        var currentSnsId: Long = 0L
        var currentLiked: Boolean = false
        var currentLikeCount: Int = 0
        var currentCommentCount: Int = 0
        var nativeAvatarRef: WeakReference<ImageView>? = null
        var nativeNickRef: WeakReference<TextView>? = null
        var nativePublishTimeRef: WeakReference<TextView>? = null
        var nativeContentViewRef: WeakReference<ViewGroup>? = null
        var nativeContentContainerRef: WeakReference<ViewGroup>? = null
        var nativeRightPanelRef: WeakReference<ViewGroup>? = null
        var nativeSubLayoutRef: WeakReference<ViewGroup>? = null
        var nativeCommentImageRef: WeakReference<ImageView>? = null
        var nativeCommentContainerRef: WeakReference<ViewGroup>? = null
        var nativeDividerRef: WeakReference<View>? = null
        var nativeWeComTagRef: WeakReference<View>? = null
        var nativeCompanyNameRef: WeakReference<View>? = null
        var nativeRefsCaptured: Boolean = false
        var itemViewRef: WeakReference<ViewGroup>? = null
        var contentViewRef: WeakReference<ViewGroup>? = null
        var contentTvRef: WeakReference<TextView>? = null
        var opTvRef: WeakReference<TextView>? = null
        var textToggleListener: View.OnClickListener? = null
        var sideBySideApplied: Boolean = false
        var sideBySideLeftW: Int = 0
        var sideBySideRightW: Int = 0
        var sideBySideGapPx: Int = 0
        var sideBySideMediaSlotRef: WeakReference<View>? = null
        var sideBySideLayoutListener: View.OnLayoutChangeListener? = null

        var lastStyledDataIdentity: Int = 0
        var lastStyledConfigSig: Int = 0
        var lastStyledNight: Boolean = false
        var lastStyledExpanded: Boolean = false
        var lastStyledAvatarIdentity: Int = 0
        var lastStyledTextIdentity: Int = 0
        var lastStyledTextLen: Int = -1
        var lastStyledNickHash: Int = 0
        var lastStyledCommentChildren: Int = -1
        var lastStyledMediaHeight: Int = -1
        var lastStyledOverrideHash: Int = 0
        var lastFullMetricsSyncMs: Long = 0L
        var mediaCompactionDataId: Int = 0
        var mediaCompactionCount: Int = 0
    }

    private data class PostMetrics(
        val postKey: String,
        val talker: String,
        val localId: Int,
        val snsLocalIdStr: String,
        val snsId: Long,
        val liked: Boolean,
        val likeCount: Int,
        val commentCount: Int
    )

    @Volatile private var contentViewGetTvMethod: Method? = null
    @Volatile private var interactionGetSnsInfoMethod: Method? = null
    @Volatile private var dataGetSnsInfoField: Field? = null
    @Volatile private var snsInfoToSnsObjectMethod: Method? = null
    @Volatile private var improveToSnsInfoMethod: Method? = null
    @Volatile private var setMeasuredDimensionMethod: Method? = null

    fun resetHookState() {
        coreHooksInstalled.set(false)
        hookedMultiPhotoClasses.clear()
        MomentsCommentBeautifier.resetHookState()
    }

    fun install(config: DxConfig, hooker: DxHooker, classLoader: ClassLoader) {
        activeConfig = config
        activeHooker = hooker
        if (coreHooksInstalled.compareAndSet(false, true)) {
            hooker.registerOwnerResetCallback("global_bg") { resetHookState() }
            installCoverCollapseHook(hooker, classLoader)
            installHeaderNotifyHook(hooker, classLoader)
            installCommentFooterHooks(hooker, classLoader)
            installInteractionUtilHooks(hooker, classLoader)
            installPopupSuppressHooks(hooker)
            installProactiveMediaHooks(hooker, classLoader)
            MomentsCommentBeautifier.installHooks(
                hooker = hooker,
                classLoader = classLoader,
                isEnabledProvider = ::isEnabled,
                isTimelineCtx = ::isInsideTimelineActivity,
                paletteProvider = { ctx ->
                    val scheme = com.example.dx.feature.globalBg.GlobalBgFeature.resolveMonetScheme(ctx, activeConfig)
                    val night = scheme.isDark
                    val strokeLvl = (activeConfig?.getDotLineStrokeLevel() ?: 1).coerceIn(0, 2)
                    val outlineRgb = if (night) 0xFFFFFF else 0x000000
                    MomentsCommentBeautifier.CommentStylePalette(
                        isNight = night,
                        strokeLevel = strokeLvl,
                        outlineRgb = outlineRgb,
                        diy = buildCommentDiyOptions(activeConfig, scheme)
                    )
                }
            )
        }
    }

    fun isEnabled(): Boolean {
        val cfg = activeConfig ?: return true
        val now = SystemClock.uptimeMillis()
        if (now - lastEnabledCheckMs >= 250L) {
            lastEnabledCheckMs = now
            cachedEnabled = cfg.isFeatureEnabled("global_bg") && cfg.isMomentsCardEnabled()
        }
        return cachedEnabled
    }

    fun isActionPopupWindowActive(): Boolean {
        val now = SystemClock.uptimeMillis()
        if (pendingAction != AutoAction.NONE && (now - pendingActionAtMs) <= 1200L) return true
        if ((now - lastActionConsumedAtMs) <= 650L) return true
        return false
    }

    private fun computeConfigSignature(scheme: MaterialMonetScheme?, isNight: Boolean): Int {
        val now = SystemClock.uptimeMillis()
        val schemeId = System.identityHashCode(scheme)
        if (now - lastCfgSigCheckMs < 250L && cachedCfgSigNight == isNight && cachedCfgSigSchemeId == schemeId) {
            return cachedCfgSig
        }
        val cfg = activeConfig
        var h = if (isNight) 1 else 0
        h = h * 31 + (cfg?.getMomentsCardOpacityPct() ?: 88)
        h = h * 31 + (cfg?.getDotLineStrokeLevel() ?: 1)
        h = h * 31 + (cfg?.getMomentsMaxTextLines() ?: MAX_TEXT_LINES)
        h = h * 31 + if (cfg?.isMomentsShowExpandHintEnabled() != false) 1 else 0
        h = h * 31 + (cfg?.getMomentsPhotoLayout()?.hashCode() ?: 0)
        h = h * 31 + (cfg?.getMomentsMaxHorizontalPhotos() ?: MAX_HORIZONTAL_PHOTOS)
        h = h * 31 + if (cfg?.isMomentsCompactSingleMediaEnabled() != false) 1 else 0
        h = h * 31 + (scheme?.cardSurface ?: 0)
        h = h * 31 + (scheme?.outlineVariant ?: 0)
        h = h * 31 + (scheme?.primary ?: 0)
        h = h * 31 + (cfg?.getMomentsCommentSymbolStyle()?.hashCode() ?: 0)
        h = h * 31 + (cfg?.getMomentsCommentContainerStyle()?.hashCode() ?: 0)
        h = h * 31 + (cfg?.getMomentsCommentSaturationPct() ?: 35)
        h = h * 31 + (cfg?.getMomentsCommentLineGapPct() ?: 100)
        h = h * 31 + (cfg?.getMomentsCommentDashDensityPct() ?: 100)
        h = h * 31 + (cfg?.getMomentsCommentRadiusDp() ?: 12)
        h = h * 31 + (cfg?.getGlobalCardRadiusDp() ?: 18)
        h = h * 31 + (cfg?.getGlobalAvatarRadiusPct() ?: 50)
        cachedCfgSig = h
        cachedCfgSigNight = isNight
        cachedCfgSigSchemeId = schemeId
        lastCfgSigCheckMs = now
        return h
    }

    private fun buildCommentDiyOptions(
        cfg: DxConfig?,
        scheme: MaterialMonetScheme?
    ): MomentsCommentBeautifier.CommentDiyOptions = MomentsCommentBeautifier.CommentDiyOptions(
        symbolStyle = cfg?.getMomentsCommentSymbolStyle() ?: DxConfig.COMMENT_SYMBOL_CURVE,
        containerStyle = cfg?.getMomentsCommentContainerStyle() ?: DxConfig.COMMENT_STYLE_RAIL,
        saturationPct = cfg?.getMomentsCommentSaturationPct() ?: 35,
        lineGapPct = cfg?.getMomentsCommentLineGapPct() ?: 100,
        dashDensityPct = cfg?.getMomentsCommentDashDensityPct() ?: 100,
        radiusDp = cfg?.getMomentsCommentRadiusDp() ?: 12,
        accentColor = scheme?.primary ?: 0xFF14161B.toInt()
    )

    fun isMomentsActivityName(name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        return name.contains("ImproveSnsTimeline") || name.contains("SnsTimeLineUI")
    }

    private fun getSetMeasuredMethod(): Method? {
        setMeasuredDimensionMethod?.let { return it }
        return try {
            View::class.java.getDeclaredMethod(
                "setMeasuredDimension",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            ).apply {
                isAccessible = true
                setMeasuredDimensionMethod = this
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun installCoverCollapseHook(hooker: DxHooker, classLoader: ClassLoader) {
        try {
            val coverCls = Class.forName(
                "com.tencent.mm.plugin.sns.ui.improve.cover.SnsImproveCoverLayout",
                false,
                classLoader
            )
            val onMeasure = coverCls.getDeclaredMethod(
                "onMeasure",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            ).apply { isAccessible = true }
            val setMeasured = getSetMeasuredMethod() ?: return

            hooker.hook("global_bg", "dx.moments-card.cover-measure", onMeasure) { chain ->
                val self = chain.thisObject as? View
                val hideCover = activeConfig?.isMomentsHideCoverEnabled() ?: true
                if (self != null && isEnabled() && hideCover && isInsideTimelineActivity(self.context)) {
                    setMeasured.invoke(self, 0, 0)
                    null
                } else {
                    chain.proceed()
                }
            }
            DxLog.i(TAG, "Installed SnsImproveCoverLayout zero-height hook")
        } catch (t: Throwable) {
            DxLog.w(TAG, "SnsImproveCoverLayout hook fallback: ${t.message}")
        }
    }

    private fun installHeaderNotifyHook(hooker: DxHooker, classLoader: ClassLoader) {
        try {
            val uicCls = Class.forName(IMPROVE_HEADER_UIC, false, classLoader)
            val syncUic: (Any?) -> Unit = { uic ->
                if (uic != null) {
                    val act = resolveUicActivity(uic)
                    if (act != null) {
                        headerUicByActivity[act] = WeakReference(uic)
                        val count = readHeaderUnreadCount(uic)
                        if (count >= 0) {
                            unreadCountByActivity[act] = count
                            mainHandler.post {
                                notifyBtnByActivity[act]?.get()?.updateUnread(count)
                            }
                        }
                    }
                }
            }
            for (m in uicCls.declaredMethods) {
                if (m.name == "onCreate" || m.name == "onResume" || m.name == "onNotifyChange") {
                    m.isAccessible = true
                    hooker.hook("global_bg", "dx.moments-card.header-${m.name}", m) { chain ->
                        val res = chain.proceed()
                        syncUic(chain.thisObject)
                        res
                    }
                }
            }
            DxLog.i(TAG, "Installed ImproveHeaderUIC unread notification sync hooks")
        } catch (t: Throwable) {
            DxLog.w(TAG, "ImproveHeaderUIC notify hook skipped: ${t.message}")
        }
    }

    private fun installCommentFooterHooks(hooker: DxHooker, classLoader: ClassLoader) {
        try {
            val footerCls = Class.forName(SNS_COMMENT_FOOTER_CLASS, false, classLoader)
            var hooked = 0
            footerCls.declaredConstructors.forEachIndexed { idx, ctor ->
                try {
                    ctor.isAccessible = true
                    hooker.hook("global_bg", "dx.moments-card.comment-footer-ctor-$idx", ctor) { chain ->
                        val res = chain.proceed()
                        val vg = chain.thisObject as? ViewGroup
                        if (vg != null && activeConfig?.isFeatureEnabled("global_bg") != false) {
                            registerAndWatchCommentFooter(vg)
                        }
                        res
                    }
                    hooked++
                } catch (_: Throwable) {
                }
            }
            val watchMethods = setOf("setVisibility", "onLayout", "onFinishInflate", "onAttachedToWindow")
            var mIdx = 0
            for (m in footerCls.declaredMethods) {
                if (m.name !in watchMethods) continue
                try {
                    m.isAccessible = true
                    hooker.hook("global_bg", "dx.moments-card.comment-footer-${m.name}-${mIdx++}", m) { chain ->
                        val res = chain.proceed()
                        val vg = chain.thisObject as? ViewGroup
                        if (vg != null && activeConfig?.isFeatureEnabled("global_bg") != false) {
                            registerAndWatchCommentFooter(vg)
                            if (vg.visibility == View.VISIBLE) {
                                styleSnsCommentFooter(vg)
                            }
                        }
                        res
                    }
                    hooked++
                } catch (_: Throwable) {
                }
            }
            DxLog.i(TAG, "Installed SnsCommentFooter opaque-surface protection hooks ($hooked)")
        } catch (t: Throwable) {
            DxLog.w(TAG, "SnsCommentFooter hook fallback (will use decorView scan): ${t.message}")
        }
    }

    private fun registerAndWatchCommentFooter(footer: ViewGroup) {
        val act = unwrapActivityFromCtx(footer.context)
        if (act != null) {
            commentFooterByActivity[act] = WeakReference(footer)
        }
        if (footer.getTag(TAG_KEY_FOOTER_WATCHED) != true) {
            footer.setTag(TAG_KEY_FOOTER_WATCHED, true)
            footer.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                if (v is ViewGroup && v.visibility == View.VISIBLE && activeConfig?.isFeatureEnabled("global_bg") != false) {
                    styleSnsCommentFooter(v)
                }
            }
        }
    }

    private fun ensureCommentFooterStyledForContext(ctx: Context?, forceScan: Boolean = false) {
        if (activeConfig?.isFeatureEnabled("global_bg") == false) return
        val act = unwrapActivityFromCtx(ctx) ?: return
        var footer = commentFooterByActivity[act]?.get()
        if (footer == null || !footer.isAttachedToWindow) {
            val now = SystemClock.uptimeMillis()
            val lastScan = lastFooterScanMsByActivity[act] ?: 0L
            if (forceScan || (now - lastScan) >= 400L) {
                lastFooterScanMsByActivity[act] = now
                val decor = act.window?.decorView as? ViewGroup
                if (decor != null) {
                    footer = findCommentFooterInTree(decor, 0)
                    if (footer != null) {
                        registerAndWatchCommentFooter(footer)
                    }
                }
            }
        }
        if (footer != null && footer.visibility == View.VISIBLE) {
            styleSnsCommentFooter(footer)
        }
    }

    private fun findCommentFooterInTree(node: View, depth: Int): ViewGroup? {
        if (depth > 14) return null
        val cn = node.javaClass.name
        if (node is ViewGroup) {
            if (cn.contains("SnsCommentFooter", ignoreCase = true) ||
                cn.contains("CommentFooter", ignoreCase = true)
            ) {
                return node
            }
            if (cn.contains("RecyclerView") || cn.contains("ListView") || cn.contains("ActionBar")) {
                return null
            }
            if (node.visibility == View.VISIBLE) {
                for (i in 0 until node.childCount) {
                    val c = node.getChildAt(i) ?: continue
                    if (c is EditText && c.visibility == View.VISIBLE) {
                        val hint = c.hint?.toString().orEmpty()
                        if (hint.contains("发表评论") || hint.contains("回复") || hint.contains("Comment", ignoreCase = true)) {
                            return node
                        }
                    }
                }
            }
            for (i in 0 until node.childCount) {
                val found = findCommentFooterInTree(node.getChildAt(i) ?: continue, depth + 1)
                if (found != null) return found
            }
        }
        return null
    }

    internal fun isProtectedCommentFooterView(v: View): Boolean {
        if (v.background is SnsCommentFooterDrawable || v.background is SnsCommentInputPillDrawable) return true
        if (MomentsCommentBeautifier.isProtectedCommentFooterView(v)) return true
        if (v is ViewGroup && v.childCount in 1..12) {
            for (i in 0 until v.childCount) {
                val c = v.getChildAt(i) ?: continue
                if (c is EditText) return true
            }
        }
        return false
    }

    private fun styleSnsCommentFooter(footer: ViewGroup) {
        try {
            val ctx = footer.context ?: return
            val dp = ctx.resources.displayMetrics.density
            val screenH = ctx.resources.displayMetrics.heightPixels
            val scheme = com.example.dx.feature.globalBg.GlobalBgFeature.resolveMonetScheme(ctx, activeConfig)
            val isNight = scheme.isDark

            val opaqueCardBg = (0xFF shl 24) or (scheme.cardSurface and 0x00FFFFFF)
            val hairlineColor = ((if (isNight) 0xA8 else 0xC8) shl 24) or (scheme.outlineVariant and 0x00FFFFFF)
            val opaquePillBg = (0xFF shl 24) or (scheme.searchPillSurface and 0x00FFFFFF)
            val pillStrokeColor = ((if (isNight) 0x62 else 0x7E) shl 24) or (scheme.outlineVariant and 0x00FFFFFF)
            val borderPx = (1f * dp).coerceAtLeast(1f)
            val pillStrokePx = (0.85f * dp).coerceAtLeast(1f)
            val pillRadiusPx = 12f * dp

            fun applyOpaqueBarBg(target: View, withTopHairline: Boolean) {
                val wantBorder = if (withTopHairline) borderPx else 0f
                val cur = target.background
                if (cur !is SnsCommentFooterDrawable ||
                    cur.fillColor != opaqueCardBg ||
                    cur.borderColor != hairlineColor ||
                    kotlin.math.abs(cur.borderWidthPx - wantBorder) > 0.1f
                ) {
                    target.background = SnsCommentFooterDrawable(opaqueCardBg, hairlineColor, wantBorder)
                }
                if (target.alpha < 0.99f) target.alpha = 1f
            }

            val isFullHeightWrapper = footer.height > (screenH * 0.65f).toInt()
            if (!isFullHeightWrapper) {
                applyOpaqueBarBg(footer, withTopHairline = true)
            }
            if (footer.elevation < 4f * dp) {
                footer.elevation = 4f * dp
            }

            val footerW = footer.width.takeIf { it > 0 } ?: ctx.resources.displayMetrics.widthPixels
            val minPadH = (12f * dp).toInt()
            val minPadV = (6f * dp).toInt()

            fun walk(node: View, depth: Int) {
                if (depth > 7) return
                if (node is Button) return
                if (node is EditText) {
                    val cur = node.background
                    if (cur !is SnsCommentInputPillDrawable ||
                        cur.fillColor != opaquePillBg ||
                        cur.strokeColor != pillStrokeColor
                    ) {
                        node.background = SnsCommentInputPillDrawable(
                            fillColor = opaquePillBg,
                            strokeColor = pillStrokeColor,
                            radiusPx = pillRadiusPx,
                            strokeWidthPx = pillStrokePx
                        )
                    }
                    if (node.currentTextColor != scheme.onSurface) {
                        node.setTextColor(scheme.onSurface)
                    }
                    if (node.hintTextColors?.defaultColor != scheme.onSurfaceVariant) {
                        node.setHintTextColor(scheme.onSurfaceVariant)
                    }
                    val pL = maxOf(node.paddingLeft, minPadH)
                    val pR = maxOf(node.paddingRight, minPadH)
                    val pT = maxOf(node.paddingTop, minPadV)
                    val pB = maxOf(node.paddingBottom, minPadV)
                    if (node.paddingLeft != pL || node.paddingTop != pT || node.paddingRight != pR || node.paddingBottom != pB) {
                        node.setPadding(pL, pT, pR, pB)
                    }

                    var p = node.parent as? ViewGroup
                    var hops = 0
                    while (p != null && hops++ < 3) {
                        val pw = if (p.width > 0) p.width else p.measuredWidth
                        val ph = if (p.height > 0) p.height else p.measuredHeight
                        if (pw >= (footerW * 0.85f).toInt() && ph in 1..(180f * dp).toInt()) {
                            applyOpaqueBarBg(p, withTopHairline = isFullHeightWrapper || p === footer)
                            break
                        }
                        if (p === footer) break
                        p = p.parent as? ViewGroup
                    }
                    return
                }
                if (node is ViewGroup) {
                    val cn = node.javaClass.name
                    if (node !== footer && node.visibility == View.VISIBLE &&
                        (cn.contains("SmileyPanel", ignoreCase = true) ||
                            cn.contains("ChatFooterPanel", ignoreCase = true) ||
                            cn.contains("EmojiPanel", ignoreCase = true) ||
                            cn.contains("CommentFooter", ignoreCase = true))
                    ) {
                        val nh = if (node.height > 0) node.height else node.measuredHeight
                        if (nh <= (screenH * 0.65f).toInt()) {
                            applyOpaqueBarBg(node, withTopHairline = true)
                        }
                    }
                    for (i in 0 until node.childCount) {
                        val c = node.getChildAt(i) ?: continue
                        walk(c, depth + 1)
                    }
                }
            }
            walk(footer, 0)
        } catch (_: Throwable) {
        }
    }

    private fun installInteractionUtilHooks(hooker: DxHooker, classLoader: ClassLoader) {
        try {
            val candidates = (
                WeChatRealDataProvider.resolveTagCandidates("MicroMsg.ImproveInteractionUtil") +
                    listOf("fl4.z", "mp4.z", "gl4.s")
                ).distinct()
            for (clsName in candidates) {
                val utilCls = try {
                    Class.forName(clsName, false, classLoader)
                } catch (_: Throwable) {
                    continue
                }
                var instField: Field? = null
                var pwField: Field? = null
                var clipField: Field? = null
                for (f in utilCls.declaredFields) {
                    val isStatic = java.lang.reflect.Modifier.isStatic(f.modifiers)
                    when {
                        isStatic && f.type == utilCls -> instField = f.apply { isAccessible = true }
                        f.type == PopupWindow::class.java -> {
                            if (pwField == null || isStatic) pwField = f.apply { isAccessible = true }
                        }
                        f.type == FrameLayout::class.java -> {
                            if (clipField == null || isStatic) clipField = f.apply { isAccessible = true }
                        }
                    }
                }
                if (instField == null || pwField == null) continue

                var loadMethod: Method? = null
                var dismiss1: Method? = null
                var dismiss2: Method? = null
                for (m in utilCls.declaredMethods) {
                    if (java.lang.reflect.Modifier.isStatic(m.modifiers)) continue
                    if (m.returnType != Void.TYPE) continue
                    val pt = m.parameterTypes
                    if (pt.size == 3 &&
                        pt[0] == View::class.java &&
                        !pt[1].isPrimitive &&
                        pt[2] == Int::class.javaPrimitiveType
                    ) {
                        loadMethod = m.apply { isAccessible = true }
                    } else if (pt.size == 1 && pt[0] == Boolean::class.javaPrimitiveType) {
                        dismiss1 = m.apply { isAccessible = true }
                    } else if (pt.size == 2 &&
                        pt[0] == Boolean::class.javaPrimitiveType &&
                        pt[1] == Boolean::class.javaPrimitiveType
                    ) {
                        dismiss2 = m.apply { isAccessible = true }
                    }
                }
                if (loadMethod == null) continue

                interactionUtilInstance = try { instField.get(null) } catch (_: Throwable) { null }
                interactionClipWrapperField = clipField
                interactionPopupWindowField = pwField
                interactionDismiss1Method = dismiss1
                interactionDismiss2Method = dismiss2

                hooker.hook("global_bg", "dx.moments-card.interaction-load", loadMethod) { chain ->
                    val contentView = chain.args.getOrNull(0) as? View
                    val now = SystemClock.uptimeMillis()
                    val isAutoActive = isEnabled() && (
                        (pendingAction != AutoAction.NONE && (now - pendingActionAtMs <= 1500L)) ||
                            (now - lastActionConsumedAtMs <= 650L)
                        )
                    if (contentView != null) {
                        lastInteractionContentViewRef = WeakReference(contentView)
                        if (!isAutoActive) {

                            restoreViewVisible(contentView)
                            getInteractionClipWrapper()?.let { restoreViewVisible(it) }
                        }
                    }
                    val res = chain.proceed()
                    if (isAutoActive && contentView != null) {

                        suppressViewInvisible(contentView)
                        getInteractionClipWrapper()?.let { suppressViewInvisible(it) }
                        getInteractionPopupWindow()?.let { pw ->
                            try {
                                pw.animationStyle = 0
                                pw.contentView?.let { suppressViewInvisible(it) }
                            } catch (_: Throwable) {
                            }
                        }
                    }
                    res
                }
                DxLog.i(TAG, "Hooked ImproveInteractionUtil ($clsName) load=${loadMethod.name} clip=${clipField?.name}")
                return
            }
            DxLog.w(TAG, "ImproveInteractionUtil class not found; falling back to PopupWindow hooks")
        } catch (t: Throwable) {
            DxLog.w(TAG, "installInteractionUtilHooks error: ${t.message}")
        }
    }

    private fun getInteractionClipWrapper(): FrameLayout? {
        val f = interactionClipWrapperField ?: return null
        val receiver = if (java.lang.reflect.Modifier.isStatic(f.modifiers)) null else interactionUtilInstance
        return try { f.get(receiver) as? FrameLayout } catch (_: Throwable) { null }
    }

    private fun getInteractionPopupWindow(): PopupWindow? {
        val f = interactionPopupWindowField ?: return null
        val receiver = if (java.lang.reflect.Modifier.isStatic(f.modifiers)) null else interactionUtilInstance
        return try { f.get(receiver) as? PopupWindow } catch (_: Throwable) { null }
    }

    private fun suppressViewInvisible(v: View) {
        try {
            v.clearAnimation()
            v.alpha = 0f
            v.scaleX = 0f
            v.scaleY = 0f
            if (v.visibility != View.INVISIBLE) v.visibility = View.INVISIBLE
        } catch (_: Throwable) {
        }
    }

    private fun restoreViewVisible(v: View) {
        try {
            if (v.alpha < 1f) v.alpha = 1f
            if (v.scaleX != 1f) v.scaleX = 1f
            if (v.scaleY != 1f) v.scaleY = 1f
            if (v.translationX != 0f) v.translationX = 0f
            if (v.visibility != View.VISIBLE) v.visibility = View.VISIBLE
        } catch (_: Throwable) {
        }
    }

    private fun clearAnimationsRecursive(v: View, depth: Int = 0) {
        if (depth > 5) return
        try {
            v.clearAnimation()
        } catch (_: Throwable) {
        }
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                clearAnimationsRecursive(v.getChildAt(i) ?: continue, depth + 1)
            }
        }
    }

    private fun dismissInteractionWindowNow() {
        try {
            lastInteractionContentViewRef?.get()?.let { cv ->
                clearAnimationsRecursive(cv)
                suppressViewInvisible(cv)
                cv.translationX = -10000f
                if (cv is ViewGroup) {
                    val wrap = findSmallPopupWrapper(cv)
                    clearAnimationsRecursive(wrap)
                    suppressViewInvisible(wrap)
                    wrap.translationX = -10000f
                }
            }
            getInteractionClipWrapper()?.let { clip ->
                clearAnimationsRecursive(clip)
                suppressViewInvisible(clip)
                clip.translationX = -10000f
                (clip.parent as? ViewGroup)?.removeView(clip)
            }
            getInteractionPopupWindow()?.let { pw ->
                pw.contentView?.let { cv ->
                    clearAnimationsRecursive(cv)
                    suppressViewInvisible(cv)
                    cv.translationX = -10000f
                }
                if (pw.isShowing) {
                    pw.dismiss()
                }
            }
            val inst = interactionUtilInstance
            if (inst != null) {
                val d1 = interactionDismiss1Method
                val d2 = interactionDismiss2Method
                if (d1 != null) {
                    d1.invoke(inst, false)
                } else if (d2 != null) {
                    d2.invoke(inst, false, false)
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun installPopupSuppressHooks(hooker: DxHooker) {
        val suppressIfPending: (Any?, View?) -> Unit = { popupObj, anchor ->
            val pw = popupObj as? PopupWindow
            val now = SystemClock.uptimeMillis()
            val activePending = pendingAction != AutoAction.NONE && (now - pendingActionAtMs <= 1200L)
            val recentlyConsumed = (now - lastActionConsumedAtMs) <= 550L
            if (pw != null && (activePending || recentlyConsumed) && isEnabled() &&
                (anchor == null || isInsideTimelineActivity(anchor.context))
            ) {
                try {
                    pw.animationStyle = 0
                    pw.contentView?.let { cv ->
                        cv.clearAnimation()
                        cv.alpha = 0f
                        cv.translationX = -10000f
                    }
                } catch (_: Throwable) {
                }
            }
        }
        try {
            val showAt = PopupWindow::class.java.getDeclaredMethod(
                "showAtLocation",
                View::class.java,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            ).apply { isAccessible = true }
            hooker.hook("global_bg", "dx.moments-card.pw-show-at", showAt) { chain ->
                suppressIfPending(chain.thisObject, chain.args.getOrNull(0) as? View)
                val res = chain.proceed()
                if (pendingAction != AutoAction.NONE) {
                    tryConsumePendingPopupAction()
                }
                res
            }
        } catch (_: Throwable) {
        }
        try {
            val showDrop = PopupWindow::class.java.getDeclaredMethod(
                "showAsDropDown",
                View::class.java,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            ).apply { isAccessible = true }
            hooker.hook("global_bg", "dx.moments-card.pw-show-drop", showDrop) { chain ->
                suppressIfPending(chain.thisObject, chain.args.getOrNull(0) as? View)
                val res = chain.proceed()
                if (pendingAction != AutoAction.NONE) {
                    tryConsumePendingPopupAction()
                }
                res
            }
        } catch (_: Throwable) {
        }
    }

    private fun resolveUicActivity(uic: Any): Activity? {
        var c: Class<*>? = uic.javaClass
        while (c != null && c != Any::class.java) {
            try {
                val m = c.getDeclaredMethod("getActivity")
                m.isAccessible = true
                val act = m.invoke(uic) as? Activity
                if (act != null) return act
            } catch (_: Throwable) {
            }
            c = c.superclass
        }
        return null
    }

    private fun readHeaderUnreadCount(uic: Any): Int {
        try {
            val f = uic.javaClass.getDeclaredField("msgNotifyNum").apply { isAccessible = true }
            val v = f.get(uic) as? Int
            if (v != null && v >= 0) return v
        } catch (_: Throwable) {
        }
        try {
            val m = uic.javaClass.getDeclaredMethod("getMsgNotifyContent").apply { isAccessible = true }
            val tv = m.invoke(uic) as? TextView
            val txt = tv?.text?.toString().orEmpty()
            val num = Regex("\\d+").find(txt)?.value?.toIntOrNull()
            if (num != null) return num
        } catch (_: Throwable) {
        }
        return -1
    }

    private fun openMomentsNotifications(activity: Activity) {

        val uic = headerUicByActivity[activity]?.get()
        if (uic != null) {
            try {
                val m = uic.javaClass.getDeclaredMethod("gotoNotifyMsgUI").apply { isAccessible = true }
                m.invoke(uic)
                unreadCountByActivity[activity] = 0
                notifyBtnByActivity[activity]?.get()?.updateUnread(0)
                DxLog.i(TAG, "Opened Moments notifications via ImproveHeaderUIC.gotoNotifyMsgUI()")
                return
            } catch (t: Throwable) {
                DxLog.w(TAG, "gotoNotifyMsgUI() invoke failed, using Intent fallback: ${t.message}")
            }
        }

        val candidates = listOf(
            "com.tencent.mm.plugin.sns.ui.SnsMsgUIWithAll",
            "com.tencent.mm.plugin.sns.ui.SnsMsgUIWithRelevance",
            "com.tencent.mm.plugin.sns.ui.SnsMsgUI"
        )
        for (clsName in candidates) {
            try {
                val intent = Intent().setClassName(activity.packageName, clsName).apply {
                    putExtra("sns_msg_force_show_all", false)
                    putExtra("sns_msg_comment_list_scene", 1)
                }
                activity.startActivity(intent)
                unreadCountByActivity[activity] = 0
                notifyBtnByActivity[activity]?.get()?.updateUnread(0)
                DxLog.i(TAG, "Opened Moments notifications via $clsName")
                return
            } catch (_: Throwable) {
            }
        }
    }

    private fun installProactiveMediaHooks(hooker: DxHooker, classLoader: ClassLoader) {
        try {

            val directLayouts = (
                WeChatRealDataProvider.resolveTagCandidates("MicroMsg.ImproveMultiPhotoLayout") +
                    listOf("ul4.b", "bq4.b", "vl4.b")
                ).distinct()
            for (clsName in directLayouts) {
                if (clsName.contains("FinderMultiPhotoLayout")) continue
                val ft = try {
                    Class.forName(clsName, false, classLoader)
                } catch (_: Throwable) {
                    continue
                }
                if (ViewGroup::class.java.isAssignableFrom(ft) &&
                    !ft.name.startsWith("android.") &&
                    !ft.name.startsWith("androidx.")
                ) {
                    val hasChildList = try {
                        ft.getMethod("getChildList") != null
                    } catch (_: Throwable) {
                        false
                    }
                    if (hasChildList) {
                        ensureMultiPhotoGridHooked(ft)
                    }
                }
            }

            val candidates = (
                WeChatRealDataProvider.resolveTagCandidates("MicroMsg.Improve.MultiPhotoTimelineItem") +
                    WeChatRealDataProvider.resolveTagCandidates("Improve.MultiPhotoTimelineItem") +
                    listOf("yk4.x2", "fp4.x2", "zk4.y2")
                ).distinct()
            for (clsName in candidates) {
                val itemCls = try {
                    Class.forName(clsName, false, classLoader)
                } catch (_: Throwable) {
                    continue
                }
                for (f in itemCls.declaredFields) {
                    val ft = f.type
                    if (ViewGroup::class.java.isAssignableFrom(ft) &&
                        !ft.name.startsWith("android.") &&
                        !ft.name.startsWith("androidx.")
                    ) {
                        val hasChildList = try {
                            ft.getMethod("getChildList") != null
                        } catch (_: Throwable) {
                            false
                        }
                        if (hasChildList) {
                            ensureMultiPhotoGridHooked(ft)
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            DxLog.w(TAG, "Proactive multi-photo discovery fallback: ${t.message}")
        }
    }

    private fun isInsideTimelineActivity(ctx: Context?): Boolean {
        if (ctx == null) return false
        timelineCtxCache[ctx]?.let { return it }
        var cur: Context? = ctx
        var guard = 0
        var result = false
        while (cur != null && guard++ < 8) {
            if (cur is Activity) {
                result = isMomentsActivityName(cur.javaClass.name)
                break
            }
            cur = (cur as? android.content.ContextWrapper)?.baseContext
        }
        timelineCtxCache[ctx] = result
        return result
    }

    fun styleMomentsActionBar(bar: View, isNight: Boolean, dp: Float) {
        if (!isEnabled()) return
        val act = unwrapActivityFromCtx(bar.context)
        val showBell = activeConfig?.isMomentsBannerBellEnabled() ?: true
        val unread = if (act != null) (unreadCountByActivity[act] ?: 0) else 0
        val now = SystemClock.uptimeMillis()
        val stateSig = ((if (isNight) 1 else 0).toLong() shl 40) or
            ((if (showBell) 1 else 0).toLong() shl 39) or
            ((unread and 0xFFFF).toLong() shl 20) or
            (bar.width and 0xFFFFF).toLong()
        val stamp = actionBarThrottleMap[bar]
        if (stamp != null && stamp[1] == stateSig && (now - stamp[0]) < 450L) {
            return
        }
        if (stamp != null) {
            stamp[0] = now
            stamp[1] = stateSig
        } else {
            actionBarThrottleMap[bar] = longArrayOf(now, stateSig)
        }

        val fgColor = if (isNight) 0xFFF5F5F7.toInt() else 0xFF14161A.toInt()

        if (bar.javaClass.name.contains("ActionBarContainer")) {
            try {
                val m = actionBarSetPrimaryBgMethod
                    ?: bar.javaClass.getMethod("setPrimaryBackground", Drawable::class.java)
                        .also { actionBarSetPrimaryBgMethod = it }
                m.invoke(bar, transparentColorDrawable)
            } catch (_: Throwable) {
            }
        }
        fun walk(node: View, d: Int) {
            if (d > 8) return
            if (node.tag == TAG_NOTIFY_BELL || isProtectedCommentFooterView(node)) return
            if (node is TextView) {
                val txt = node.text?.toString()?.trim().orEmpty()
                if (txt.isNotEmpty()) {
                    if (node.alpha < 0.99f) node.alpha = 1f
                    if (node.visibility != View.VISIBLE && (txt == "朋友圈" || txt == "Moments")) {
                        node.visibility = View.VISIBLE
                    }
                    if (node.currentTextColor != fgColor) {
                        node.setTextColor(fgColor)
                    }
                    if ((txt == "朋友圈" || txt == "Moments") && node.typeface !== Typeface.DEFAULT_BOLD) {
                        node.setTypeface(Typeface.DEFAULT_BOLD)
                    }
                }
                return
            }
            if (node is ImageView) {
                if (node.alpha < 0.99f && node.visibility == View.VISIBLE) node.alpha = 1f
                if (node.drawable != null && node.width <= (72 * dp).toInt() && node.height <= (72 * dp).toInt()) {
                    tintWeOrStdIcon(node, fgColor)
                } else if (node.drawable == null && node.background != null) {
                    node.background = null
                }
                return
            }
            if (node is ViewGroup) {
                if (node.alpha < 0.99f && node.visibility == View.VISIBLE) node.alpha = 1f
                if (node !== bar && node.background != null) {
                    node.background = null
                }
                for (i in 0 until node.childCount) {
                    val c = node.getChildAt(i) ?: continue
                    walk(c, d + 1)
                }
            } else {
                if (node.height >= (24 * dp).toInt() && node.width >= (160 * dp).toInt()) {
                    if (node.background != null) node.background = null
                    if (node.alpha > 0f) node.alpha = 0f
                }
            }
        }
        walk(bar, 0)

        if (bar is FrameLayout && bar.javaClass.name.contains("ActionBarContainer")) {
            syncMomentsBannerNotifyButton(bar, fgColor, isNight, dp)
        }
    }

    private fun unwrapActivityFromCtx(ctx: Context?): Activity? {
        var cur = ctx
        var guard = 0
        while (cur != null && guard++ < 8) {
            if (cur is Activity) return cur
            cur = (cur as? android.content.ContextWrapper)?.baseContext
        }
        return null
    }

    private fun syncMomentsBannerNotifyButton(
        bar: FrameLayout,
        fgColor: Int,
        isNight: Boolean,
        dp: Float
    ) {
        val act = unwrapActivityFromCtx(bar.context) ?: return
        val showBell = activeConfig?.isMomentsBannerBellEnabled() ?: true
        var bell = bar.findViewWithTag<MomentsNotifyBellView>(TAG_NOTIFY_BELL)
        if (!showBell) {
            if (bell != null && bell.visibility != View.GONE) bell.visibility = View.GONE
            return
        }
        if (bell == null) {
            bell = MomentsNotifyBellView(act).apply {
                tag = TAG_NOTIFY_BELL
                contentDescription = "朋友圈消息提醒"
                setOnClickListener { openMomentsNotifications(act) }
            }
            val sizePx = (38f * dp).toInt()
            val lp = FrameLayout.LayoutParams(sizePx, sizePx, Gravity.END or Gravity.CENTER_VERTICAL).apply {
                marginEnd = (52f * dp).toInt()
            }
            bar.addView(bell, lp)
            notifyBtnByActivity[act] = WeakReference(bell)
        } else if (bell.visibility != View.VISIBLE) {
            bell.visibility = View.VISIBLE
        }

        if (bar.width > 0) {
            val barLoc = IntArray(2)
            bar.getLocationOnScreen(barLoc)
            var camLeftInBar = Int.MAX_VALUE
            fun findRightmostCamera(v: View, depth: Int) {
                if (depth > 7 || v.tag == TAG_NOTIFY_BELL || v.visibility != View.VISIBLE) return
                if (v is ImageView && v.width in (18 * dp).toInt()..(76 * dp).toInt() && v.height > 0) {
                    val vLoc = IntArray(2)
                    v.getLocationOnScreen(vLoc)
                    val relLeft = vLoc[0] - barLoc[0]
                    if (relLeft > bar.width * 0.68f && relLeft < camLeftInBar) {
                        camLeftInBar = relLeft
                    }
                } else if (v is ViewGroup) {
                    for (i in 0 until v.childCount) {
                        findRightmostCamera(v.getChildAt(i) ?: continue, depth + 1)
                    }
                }
            }
            findRightmostCamera(bar, 0)
            val desiredMarginEnd = if (camLeftInBar < bar.width) {
                (bar.width - camLeftInBar) + (6f * dp).toInt()
            } else {
                (52f * dp).toInt()
            }
            val lp = bell.layoutParams as? FrameLayout.LayoutParams
            if (lp != null && lp.marginEnd != desiredMarginEnd) {
                lp.marginEnd = desiredMarginEnd
                bell.layoutParams = lp
            }
        }

        headerUicByActivity[act]?.get()?.let { uic ->
            val live = readHeaderUnreadCount(uic)
            if (live >= 0) unreadCountByActivity[act] = live
        }
        val unread = unreadCountByActivity[act] ?: 0
        bell.updateStyle(fgColor, isNight)
        bell.updateUnread(unread)
    }

    fun configureMomentsListContainer(listVg: ViewGroup, dp: Float) {
        ensureCommentFooterStyledForContext(listVg.context)
        if (!isEnabled()) return
        val hideCover = activeConfig?.isMomentsHideCoverEnabled() ?: true
        val topClearance = if (hideCover) computeMomentsTopClearancePx(listVg.context, dp) else 0
        if (!listVg.clipToPadding) {
            listVg.clipToPadding = true
        }
        if (listVg.paddingTop != topClearance) {
            listVg.setPadding(listVg.paddingLeft, topClearance, listVg.paddingRight, listVg.paddingBottom)
        }
    }

    fun styleMomentsListChild(
        row: View,
        isNight: Boolean,
        dp: Float,
        scheme: MaterialMonetScheme?
    ): Boolean {
        if (!isEnabled()) return false
        if (row !is ViewGroup) return false

        if (containsOwnCoverHeader(row, depth = 0)) {
            if (activeConfig?.isMomentsHideCoverEnabled() != false) {
                collapseOwnCoverHeader(row, dp)
                return true
            }
            return false
        }

        val ref = getReflector(row.javaClass)
        if (ref.isTimelineItem) {
            styleTimelineCardItem(row, ref, isNight, dp, scheme)
            return true
        }
        return false
    }

    private fun containsOwnCoverHeader(vg: ViewGroup, depth: Int): Boolean {
        if (depth > 5) return false
        val name = vg.javaClass.name
        if (name.endsWith("SnsImproveCoverLayout") ||
            name.endsWith("SnsHeader") ||
            name.endsWith("SnsCoverContainerLayout")
        ) {
            return true
        }
        for (i in 0 until vg.childCount) {
            val c = vg.getChildAt(i) ?: continue
            val cn = c.javaClass.name
            if (cn.endsWith("SnsImproveCoverLayout") ||
                cn.endsWith("SnsHeader") ||
                cn.endsWith("SnsCoverContainerLayout") ||
                cn.endsWith("SnsCoverFadeImageView")
            ) {
                return true
            }
            if (c is ViewGroup && containsOwnCoverHeader(c, depth + 1)) {
                return true
            }
        }
        return false
    }

    private fun collapseOwnCoverHeader(headerRoot: ViewGroup, dp: Float) {
        headerRoot.setBackgroundColor(Color.TRANSPARENT)
        val topClearance = computeMomentsTopClearancePx(headerRoot.context, dp)
        var hasUnreadNotice = false

        fun walkHide(v: View, depth: Int) {
            if (depth > 7) return
            val cn = v.javaClass.name
            if (v is ViewGroup && isUnreadMomentsNotifyContainer(v)) {

                val act = unwrapActivityFromCtx(v.context)
                if (act != null && v.visibility == View.VISIBLE) {
                    val num = extractUnreadCountFromView(v)
                    if (num > 0) {
                        unreadCountByActivity[act] = num
                        notifyBtnByActivity[act]?.get()?.updateUnread(num)
                    }
                }
                if (v.visibility != View.GONE) v.visibility = View.GONE
                return
            }
            if (cn.endsWith("SnsImproveCoverLayout") ||
                cn.endsWith("SnsCoverContainerLayout") ||
                cn.endsWith("SnsCoverFadeImageView") ||
                cn.contains("SnsBackPreview") ||
                cn.contains("Cover")
            ) {
                if (v.visibility != View.GONE) v.visibility = View.GONE
                val lp = v.layoutParams
                if (lp != null && lp.height != 0) {
                    lp.height = 0
                    v.layoutParams = lp
                }
                return
            }
            if (v is ImageView || v is TextView) {
                if (v.visibility != View.GONE) v.visibility = View.GONE
                return
            }
            if (v is ViewGroup) {
                v.setBackgroundColor(Color.TRANSPARENT)
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i) ?: continue
                    walkHide(c, depth + 1)
                }
            } else {
                if (v.visibility != View.GONE) v.visibility = View.GONE
            }
        }

        walkHide(headerRoot, 0)

        val padTop = (2f * dp).toInt()
        val padBot = (2f * dp).toInt()
        if (headerRoot.paddingTop != padTop || headerRoot.paddingBottom != padBot) {
            headerRoot.setPadding(headerRoot.paddingLeft, padTop, headerRoot.paddingRight, padBot)
        }
        val lp = headerRoot.layoutParams
        val targetH = if (hasUnreadNotice) ViewGroup.LayoutParams.WRAP_CONTENT else (4f * dp).toInt()
        if (lp != null && lp.height != targetH) {
            lp.height = targetH
            headerRoot.layoutParams = lp
        }
    }

    private fun isUnreadMomentsNotifyContainer(vg: ViewGroup): Boolean {
        for (i in 0 until vg.childCount) {
            val c = vg.getChildAt(i)
            if (c is TextView) {
                val t = c.text?.toString().orEmpty()
                if (t.contains("新消息") || t.contains("new message", ignoreCase = true)) {
                    return true
                }
            }
        }
        return false
    }

    private fun extractUnreadCountFromView(vg: ViewGroup): Int {
        for (i in 0 until vg.childCount) {
            val c = vg.getChildAt(i)
            if (c is TextView) {
                val n = Regex("\\d+").find(c.text?.toString().orEmpty())?.value?.toIntOrNull()
                if (n != null && n > 0) return n
            } else if (c is ViewGroup) {
                val nested = extractUnreadCountFromView(c)
                if (nested > 0) return nested
            }
        }
        return 0
    }

    private fun computeMomentsTopClearancePx(ctx: Context, dp: Float): Int {
        var statusH = (32 * dp).toInt()
        try {
            val id = ctx.resources.getIdentifier("status_bar_height", "dimen", "android")
            if (id > 0) statusH = ctx.resources.getDimensionPixelSize(id)
        } catch (_: Throwable) {
        }
        val actionBarH = (46 * dp).toInt()
        return statusH + actionBarH + (2 * dp).toInt()
    }

    private fun getReflector(cls: Class<*>): ItemReflector {
        return reflectorCache.computeIfAbsent(cls) { c ->
            val avatar = findNoArgMethod(c, "getAvatarImage")
            val right = findNoArgMethod(c, "getRightPanelLayout")
            val content = findNoArgMethod(c, "getContentText")
            if (avatar == null || right == null || content == null) {
                ItemReflector(isTimelineItem = false)
            } else {
                ItemReflector(
                    isTimelineItem = true,
                    getAvatarImage = avatar,
                    getNickNameText = findNoArgMethod(c, "getNickNameText"),
                    getPublishTimeText = findNoArgMethod(c, "getPublishTimeText"),
                    getContentText = content,
                    getContentContainer = findNoArgMethod(c, "getContentContainer"),
                    getRightPanelLayout = right,
                    getSubLayout = findNoArgMethod(c, "getSubLayout"),
                    getCommentImage = findNoArgMethod(c, "getCommentImage"),
                    getCommentContainer = findNoArgMethod(c, "getCommentContainer"),
                    getDivider = findNoArgMethod(c, "getDivider"),
                    getWeComTagImage = findNoArgMethod(c, "getWeComTagImage"),
                    getCompanyNameText = findNoArgMethod(c, "getCompanyNameText"),
                    getData = findNoArgMethod(c, "getData")
                )
            }
        }
    }

    private fun findNoArgMethod(cls: Class<*>, name: String): Method? {
        var cur: Class<*>? = cls
        while (cur != null && cur != View::class.java && cur != Object::class.java) {
            try {
                val m = cur.getDeclaredMethod(name)
                m.isAccessible = true
                return m
            } catch (_: Throwable) {
            }
            cur = cur.superclass
        }
        return null
    }

    private fun styleTimelineCardItem(
        itemView: ViewGroup,
        ref: ItemReflector,
        isNight: Boolean,
        dp: Float,
        scheme: MaterialMonetScheme?
    ) {

        val existingState = itemView.getTag(TAG_KEY_CARD_STATE) as? CardHolderState
        val cfgSig = computeConfigSignature(scheme, isNight)
        val rawDataObj = invokeSafe(ref.getData, itemView)
        val dataIdentity = System.identityHashCode(rawDataObj)

        val avatar: ImageView?
        val nickName: TextView?
        val publishTime: TextView?
        val contentView: ViewGroup?
        val contentContainer: ViewGroup?
        val rightPanel: ViewGroup?
        val subLayout: ViewGroup?
        val commentImage: ImageView?
        val commentContainer: ViewGroup?
        val divider: View?
        val weComTag: View?
        val companyName: View?

        if (existingState != null && existingState.nativeRefsCaptured) {
            avatar = existingState.nativeAvatarRef?.get()
            nickName = existingState.nativeNickRef?.get()
            publishTime = existingState.nativePublishTimeRef?.get()
            contentView = existingState.nativeContentViewRef?.get()
            contentContainer = existingState.nativeContentContainerRef?.get()
            rightPanel = existingState.nativeRightPanelRef?.get()
            subLayout = existingState.nativeSubLayoutRef?.get()
            commentImage = existingState.nativeCommentImageRef?.get()
            commentContainer = existingState.nativeCommentContainerRef?.get()
            divider = existingState.nativeDividerRef?.get()
            weComTag = existingState.nativeWeComTagRef?.get()
            companyName = existingState.nativeCompanyNameRef?.get()

            val avIdentity = System.identityHashCode(avatar?.drawable)
            val cachedTv = existingState.contentTvRef?.get()
            val curTvSeq = cachedTv?.text
            val tvIdentity = System.identityHashCode(curTvSeq)
            val tvLen = curTvSeq?.length ?: -1
            val nickHash = nickName?.text?.hashCode() ?: 0
            val cmtChildren = MomentsCommentBeautifier.computeCommentFingerprint(commentContainer)
            val mediaHNow = contentContainer?.height ?: -1
            val isExpNow = existingState.currentPostKey.isNotEmpty() && expandedPostKeys.contains(existingState.currentPostKey)
            val ovNow = optimisticLikeOverride[existingState.currentPostKey]?.hashCode() ?: 0
            val nowMs = SystemClock.uptimeMillis()
            val metricsFresh = (nowMs - existingState.lastFullMetricsSyncMs) < 2500L

            val mediaHeightStable = existingState.lastStyledMediaHeight == mediaHNow ||
                kotlin.math.abs(mediaHNow - existingState.lastStyledMediaHeight) <= (8f * dp).toInt() ||
                (existingState.mediaCompactionDataId == dataIdentity && existingState.mediaCompactionCount >= 2)

            if (existingState.lastStyledDataIdentity == dataIdentity &&
                existingState.lastStyledConfigSig == cfgSig &&
                existingState.lastStyledNight == isNight &&
                existingState.lastStyledExpanded == isExpNow &&
                existingState.lastStyledAvatarIdentity == avIdentity &&
                existingState.lastStyledTextIdentity == tvIdentity &&
                existingState.lastStyledTextLen == tvLen &&
                existingState.lastStyledNickHash == nickHash &&
                existingState.lastStyledCommentChildren == cmtChildren &&
                mediaHeightStable &&
                existingState.lastStyledOverrideHash == ovNow &&
                itemView.background is MomentsCardDrawable &&
                (!existingState.sideBySideApplied ||
                    (hasNonEmptyPostText(contentView) && hasVisiblePhotoOrVideoMedia(contentContainer)))
            ) {

                if (avatar != null && avatar.visibility != View.GONE) avatar.visibility = View.GONE
                if (nickName != null && nickName.visibility != View.GONE) nickName.visibility = View.GONE
                if (divider != null && divider.visibility != View.GONE) divider.visibility = View.GONE
                val liveAvPct = (activeConfig?.getGlobalAvatarRadiusPct() ?: 50).coerceIn(0, 50)
                existingState.dxAvatarView.setAvatarRadiusPct(liveAvPct)
                ensureFooterPlacedAboveComments(existingState.footerBar, itemView, rightPanel, commentContainer, dp)
                if (existingState.sideBySideApplied) {
                    syncSideBySideMarginsIfNeeded(existingState, contentView)
                }
                if (cachedTv != null) {
                    val clamp = activeConfig?.getMomentsMaxTextLines() ?: MAX_TEXT_LINES
                    val wantMax = if (clamp <= 0 || isExpNow) Int.MAX_VALUE else clamp
                    if (cachedTv.maxLines != wantMax) {
                        cachedTv.maxLines = wantMax
                    }
                }

                if (!metricsFresh) {
                    val mutedText = if (isNight) 0xFF989DA8.toInt() else 0xFF8A8F99.toInt()
                    val m = readPostMetrics(itemView, ref, commentContainer, preloadedData = rawDataObj)
                    val ov = optimisticLikeOverride[m.postKey]
                    updateFooterCountsOnly(
                        existingState,
                        displayLiked = ov?.first ?: m.liked,
                        displayLikeCount = ov?.second ?: m.likeCount,
                        displayCommentCount = m.commentCount,
                        mutedText = mutedText
                    )
                    existingState.lastFullMetricsSyncMs = nowMs
                }
                return
            }
        } else {
            avatar = invokeSafe(ref.getAvatarImage, itemView) as? ImageView
            nickName = invokeSafe(ref.getNickNameText, itemView) as? TextView
            publishTime = invokeSafe(ref.getPublishTimeText, itemView) as? TextView
            contentView = invokeSafe(ref.getContentText, itemView) as? ViewGroup
            contentContainer = invokeSafe(ref.getContentContainer, itemView) as? ViewGroup
            rightPanel = invokeSafe(ref.getRightPanelLayout, itemView) as? ViewGroup
            subLayout = invokeSafe(ref.getSubLayout, itemView) as? ViewGroup
            commentImage = invokeSafe(ref.getCommentImage, itemView) as? ImageView
            commentContainer = invokeSafe(ref.getCommentContainer, itemView) as? ViewGroup
            divider = invokeSafe(ref.getDivider, itemView) as? View
            weComTag = invokeSafe(ref.getWeComTagImage, itemView) as? View
            companyName = invokeSafe(ref.getCompanyNameText, itemView) as? View
        }

        val fillColor = resolveCardFillColor(isNight, scheme)
        val strokeLvl = (activeConfig?.getDotLineStrokeLevel() ?: 1).coerceIn(0, 2)
        val outlineRgb = (scheme?.outlineVariant ?: if (isNight) 0x2E3442 else 0xD5DCE6) and 0x00FFFFFF
        val strokeAlpha = when (strokeLvl) {
            0 -> if (isNight) 0x2A else 0x34
            2 -> if (isNight) 0xB8 else 0xD2
            else -> if (isNight) 0x72 else 0x8C
        }
        val strokeColor = (strokeAlpha shl 24) or outlineRgb
        val strokeW = (when (strokeLvl) {
            0 -> 0.55f
            2 -> 1.35f
            else -> 0.95f
        } * dp).coerceAtLeast(1f)
        val cardRadiusPx = (activeConfig?.getGlobalCardRadiusDp()?.toFloat() ?: 18f) * dp
        val curBg = itemView.background
        if (curBg !is MomentsCardDrawable || curBg.fillColor != fillColor || curBg.strokeColor != strokeColor || kotlin.math.abs(curBg.radiusPx - cardRadiusPx) > 0.5f) {
            itemView.background = MomentsCardDrawable(
                fillColor = fillColor,
                strokeColor = strokeColor,
                radiusPx = cardRadiusPx,
                insetHPx = (12f * dp).toInt(),
                insetVPx = (4f * dp).toInt(),
                strokeWidthPx = strokeW
            )
        }

        val padH = (24f * dp).toInt()
        val padTop = (13f * dp).toInt()
        val padBottom = (11f * dp).toInt()
        if (itemView.paddingLeft != padH || itemView.paddingTop != padTop ||
            itemView.paddingRight != padH || itemView.paddingBottom != padBottom
        ) {
            itemView.setPadding(padH, padTop, padH, padBottom)
        }
        if (divider != null && divider.visibility != View.GONE) {
            divider.visibility = View.GONE
        }

        val state = existingState ?: buildAndAttachMirrorStructure(itemView, rightPanel, commentContainer, isNight, dp)
        ensureFooterPlacedAboveComments(state.footerBar, itemView, rightPanel, commentContainer, dp)

        if (!state.nativeRefsCaptured) {
            state.nativeAvatarRef = if (avatar != null) WeakReference(avatar) else null
            state.nativeNickRef = if (nickName != null) WeakReference(nickName) else null
            state.nativePublishTimeRef = if (publishTime != null) WeakReference(publishTime) else null
            state.nativeContentViewRef = if (contentView != null) WeakReference(contentView) else null
            state.nativeContentContainerRef = if (contentContainer != null) WeakReference(contentContainer) else null
            state.nativeRightPanelRef = if (rightPanel != null) WeakReference(rightPanel) else null
            state.nativeSubLayoutRef = if (subLayout != null) WeakReference(subLayout) else null
            state.nativeCommentImageRef = if (commentImage != null) WeakReference(commentImage) else null
            state.nativeCommentContainerRef = if (commentContainer != null) WeakReference(commentContainer) else null
            state.nativeDividerRef = if (divider != null) WeakReference(divider) else null
            state.nativeWeComTagRef = if (weComTag != null) WeakReference(weComTag) else null
            state.nativeCompanyNameRef = if (companyName != null) WeakReference(companyName) else null
            state.nativeRefsCaptured = true
        }
        state.itemViewRef = WeakReference(itemView)

        if (avatar != null && avatar.visibility != View.GONE) {
            avatar.visibility = View.GONE
        }
        if (nickName != null && nickName.visibility != View.GONE) {
            nickName.visibility = View.GONE
        }
        if (weComTag != null && weComTag.visibility != View.GONE) {
            weComTag.visibility = View.GONE
        }
        if (companyName != null && companyName.visibility != View.GONE) {
            companyName.visibility = View.GONE
        }

        if (rightPanel != null) {
            compactRightPanelMargins(rightPanel, itemView)
        }

        clearNestedNativeBackgrounds(itemView, state, commentContainer)

        val primaryText = if (isNight) 0xFFF5F5F7.toInt() else 0xFF14161A.toInt()
        val bodyText = if (isNight) 0xFFE8EBF0.toInt() else 0xFF1F2229.toInt()
        val mutedText = if (isNight) 0xFF989DA8.toInt() else 0xFF8A8F99.toInt()

        if (avatar != null) {
            val avDrawable = avatar.drawable
            if (avDrawable != null && state.dxAvatarView.drawable !== avDrawable) {
                state.dxAvatarView.setImageDrawable(avDrawable)
            }
            applyLiveAvatarClip(avatar)
        }
        applyLiveAvatarClip(state.dxAvatarView)
        clipCardAvatarsRecursive(itemView, state.dxAvatarView, contentContainer, depth = 0)
        val nickStr = nickName?.text?.toString()?.trim().orEmpty()
        if (state.dxNickTv.currentTextColor != primaryText) {
            state.dxNickTv.setTextColor(primaryText)
        }
        if (state.dxNickTv.text?.toString() != nickStr) {
            state.dxNickTv.text = nickStr
        }
        val timeStr = publishTime?.text?.toString()?.trim().orEmpty()
        if (state.dxTimeTv.currentTextColor != mutedText) {
            state.dxTimeTv.setTextColor(mutedText)
        }
        if (state.dxTimeTv.text?.toString() != timeStr) {
            state.dxTimeTv.text = timeStr
        }
        val wantTimeVis = if (timeStr.isNotEmpty()) View.VISIBLE else View.GONE
        if (state.dxTimeTv.visibility != wantTimeVis) {
            state.dxTimeTv.visibility = wantTimeVis
        }

        val actionRow = (commentImage?.parent as? ViewGroup) ?: subLayout
        if (actionRow != null && actionRow !== rightPanel && actionRow !== itemView) {
            if (actionRow.alpha != 0f) actionRow.alpha = 0f
            val rlp = actionRow.layoutParams
            if (rlp != null && rlp.height != 1) {
                rlp.height = 1
                if (rlp is ViewGroup.MarginLayoutParams) {
                    rlp.topMargin = 0
                    rlp.bottomMargin = 0
                }
                actionRow.layoutParams = rlp
            }
        }
        if (subLayout != null && subLayout !== actionRow && subLayout.alpha != 0f) {
            subLayout.alpha = 0f
        }
        if (commentImage != null && commentImage.alpha != 0f) {
            commentImage.alpha = 0f
        }

        val metrics = readPostMetrics(itemView, ref, commentContainer, preloadedData = rawDataObj)
        state.currentPostKey = metrics.postKey
        state.currentTalker = metrics.talker
        state.currentLocalId = metrics.localId
        state.currentSnsLocalIdStr = metrics.snsLocalIdStr
        state.currentSnsId = metrics.snsId
        val override = optimisticLikeOverride[metrics.postKey]
        val displayLiked = override?.first ?: metrics.liked
        val displayLikeCount = override?.second ?: metrics.likeCount
        val displayCommentCount = metrics.commentCount

        val isSideBySideMode = activeConfig?.getMomentsPhotoLayout() == DxConfig.MOMENTS_PHOTO_SIDE_BY_SIDE
        val hasText = hasNonEmptyPostText(contentView)
        val hasMedia = hasVisiblePhotoOrVideoMedia(contentContainer)
        val commonParent = (contentView?.parent as? LinearLayout)?.takeIf { it.orientation == LinearLayout.VERTICAL }
        val mediaSlot = if (commonParent != null && contentContainer != null) {
            findDirectChildOf(commonParent, contentContainer)
        } else {
            null
        }
        val shouldSideBySide = isSideBySideMode && hasText && hasMedia &&
            commonParent != null && mediaSlot != null && mediaSlot !== contentView

        val sbsGapPx = if (shouldSideBySide) (10f * dp).toInt() else 0
        val sbsLeftW: Int
        val sbsRightW: Int
        if (shouldSideBySide) {
            val itemW = itemView.width.takeIf { it > 0 } ?: itemView.resources.displayMetrics.widthPixels
            val innerW = (itemW - itemView.paddingLeft - itemView.paddingRight).coerceAtLeast((240f * dp).toInt())
            sbsLeftW = (innerW * 0.42f).toInt()
            sbsRightW = (innerW - sbsLeftW - sbsGapPx).coerceAtLeast((120f * dp).toInt())
        } else {
            sbsLeftW = 0
            sbsRightW = 0
        }

        if (contentView != null) {
            val accentColor = scheme?.primary ?: if (isNight) 0xFF93C5FD.toInt() else 0xFF334155.toInt()
            stylePostTextContent(
                contentView = contentView,
                itemView = itemView,
                state = state,
                postKey = metrics.postKey,
                bodyColor = bodyText,
                accentColor = accentColor,
                dp = dp,
                overrideAvailW = sbsLeftW
            )
        }

        val curMediaH = contentContainer?.height ?: -1
        if (state.mediaCompactionDataId != dataIdentity) {
            state.mediaCompactionDataId = dataIdentity
            state.mediaCompactionCount = 0
        }
        val sideBySideStateChanged = state.sideBySideApplied != shouldSideBySide ||
            (shouldSideBySide && state.sideBySideRightW != sbsRightW)
        val mediaHeightJumped = kotlin.math.abs(curMediaH - state.lastStyledMediaHeight) > (8f * dp).toInt()
        val mediaNeedsSync = state.lastStyledDataIdentity != dataIdentity ||
            state.lastStyledConfigSig != cfgSig ||
            sideBySideStateChanged ||
            (mediaHeightJumped && state.mediaCompactionCount < 2)
        if (mediaNeedsSync) {
            state.mediaCompactionCount++
            if (contentContainer != null) {
                stylePostMediaContainer(contentContainer, dp, sideBySideRightW = sbsRightW)
                if (!contentContainer.hasOnClickListeners()) {
                    contentContainer.setOnClickListener { v -> openMomentsDetailPage(v.context, state) }
                }
            }
            if (rightPanel != null && rightPanel !== contentContainer) {
                scanAndHookMultiPhotoRecursive(rightPanel, contentContainer, dp, depth = 0, sideBySideRightW = sbsRightW)
                if (!rightPanel.hasOnClickListeners()) {
                    rightPanel.setOnClickListener { v -> openMomentsDetailPage(v.context, state) }
                }
            }
        }

        applyOrRestoreSideBySideLayout(
            state = state,
            itemView = itemView,
            contentView = contentView,
            commonParent = commonParent,
            mediaSlot = mediaSlot,
            shouldSideBySide = shouldSideBySide,
            leftW = sbsLeftW,
            rightW = sbsRightW,
            gapPx = sbsGapPx,
            dp = dp
        )

        updateFooterCountsOnly(state, displayLiked, displayLikeCount, displayCommentCount, mutedText)

        val cmtChildCnt = MomentsCommentBeautifier.computeCommentFingerprint(commentContainer)
        if (commentContainer != null &&
            (state.lastStyledDataIdentity != dataIdentity ||
                state.lastStyledConfigSig != cfgSig ||
                state.lastStyledNight != isNight ||
                state.lastStyledCommentChildren != cmtChildCnt)
        ) {
            val hasInteraction = displayLikeCount > 0 || displayCommentCount > 0 || hasVisibleChildText(commentContainer)
            if (hasInteraction) {
                if (commentContainer.background != null) commentContainer.background = null
                MomentsCommentBeautifier.styleCommentBlock(
                    interactionRoot = commentContainer,
                    postAuthorNick = nickStr,
                    isNight = isNight,
                    dp = dp,
                    strokeLevel = strokeLvl,
                    outlineRgb = if (isNight) 0xFFFFFF else 0x000000,
                    diy = buildCommentDiyOptions(activeConfig, scheme)
                )
            }
        }
        val finalCmtSig = MomentsCommentBeautifier.computeCommentFingerprint(commentContainer)

        val styledTv = state.contentTvRef?.get()
        state.lastStyledDataIdentity = dataIdentity
        state.lastStyledConfigSig = cfgSig
        state.lastStyledNight = isNight
        state.lastStyledExpanded = metrics.postKey.isNotEmpty() && expandedPostKeys.contains(metrics.postKey)
        state.lastStyledAvatarIdentity = System.identityHashCode(avatar?.drawable)
        state.lastStyledTextIdentity = System.identityHashCode(styledTv?.text)
        state.lastStyledTextLen = styledTv?.text?.length ?: -1
        state.lastStyledNickHash = nickName?.text?.hashCode() ?: 0
        state.lastStyledCommentChildren = finalCmtSig
        state.lastStyledMediaHeight = contentContainer?.height ?: -1
        state.lastStyledOverrideHash = override?.hashCode() ?: 0
        state.lastFullMetricsSyncMs = SystemClock.uptimeMillis()
    }

    private fun updateFooterCountsOnly(
        state: CardHolderState,
        displayLiked: Boolean,
        displayLikeCount: Int,
        displayCommentCount: Int,
        mutedText: Int
    ) {
        state.currentLiked = displayLiked
        state.currentLikeCount = displayLikeCount
        state.currentCommentCount = displayCommentCount

        if (state.heartDrawable.liked != displayLiked || state.heartDrawable.strokeColor != mutedText) {
            state.heartDrawable.liked = displayLiked
            state.heartDrawable.strokeColor = mutedText
            state.heartDrawable.invalidateSelf()
        }
        val wantLikeColor = if (displayLiked) 0xFFFF4D4F.toInt() else mutedText
        if (state.likeCountTv.currentTextColor != wantLikeColor) {
            state.likeCountTv.setTextColor(wantLikeColor)
        }
        val wantLikeTxt = if (displayLikeCount > 0) displayLikeCount.toString() else ""
        if (state.likeCountTv.text?.toString() != wantLikeTxt) {
            state.likeCountTv.text = wantLikeTxt
        }
        val wantLikeVis = if (displayLikeCount > 0) View.VISIBLE else View.GONE
        if (state.likeCountTv.visibility != wantLikeVis) {
            state.likeCountTv.visibility = wantLikeVis
        }

        if (state.commentIconDrawable.strokeColor != mutedText) {
            state.commentIconDrawable.strokeColor = mutedText
            state.commentIconDrawable.invalidateSelf()
        }
        if (state.commentCountTv.currentTextColor != mutedText) {
            state.commentCountTv.setTextColor(mutedText)
        }
        val wantCmtTxt = if (displayCommentCount > 0) displayCommentCount.toString() else ""
        if (state.commentCountTv.text?.toString() != wantCmtTxt) {
            state.commentCountTv.text = wantCmtTxt
        }
        val wantCmtVis = if (displayCommentCount > 0) View.VISIBLE else View.GONE
        if (state.commentCountTv.visibility != wantCmtVis) {
            state.commentCountTv.visibility = wantCmtVis
        }
    }

    private fun ensureFooterPlacedAboveComments(
        footerBar: LinearLayout,
        itemView: ViewGroup,
        rightPanel: ViewGroup?,
        commentContainer: ViewGroup?,
        dp: Float
    ) {
        if (commentContainer is LinearLayout) {
            if (commentContainer.orientation != LinearLayout.VERTICAL) {
                commentContainer.orientation = LinearLayout.VERTICAL
            }
            if (commentContainer.visibility != View.VISIBLE) {
                commentContainer.visibility = View.VISIBLE
            }
            val curParent = footerBar.parent as? ViewGroup
            if (curParent === commentContainer) {
                if (commentContainer.indexOfChild(footerBar) != 0) {
                    commentContainer.removeView(footerBar)
                    commentContainer.addView(footerBar, 0)
                }
            } else {
                curParent?.removeView(footerBar)
                commentContainer.addView(footerBar, 0)
            }

            if (commentContainer.childCount > 1) {
                val interaction = commentContainer.getChildAt(1)
                val ilp = interaction?.layoutParams as? ViewGroup.MarginLayoutParams
                val wantTop = (2f * dp).toInt()
                if (ilp != null && ilp.topMargin > (6f * dp).toInt()) {
                    ilp.topMargin = wantTop
                    interaction.layoutParams = ilp
                }
            }
            return
        }

        if (footerBar.parent == null) {
            val targetHost = if (rightPanel is LinearLayout && rightPanel.orientation == LinearLayout.VERTICAL) {
                rightPanel
            } else {
                itemView
            }
            val insertIdx = if (targetHost === itemView && itemView.childCount > 0 &&
                itemView.getChildAt(itemView.childCount - 1).javaClass.name.endsWith("ImproveItemFooter")
            ) itemView.childCount - 1 else targetHost.childCount
            targetHost.addView(footerBar, insertIdx.coerceAtLeast(0))
        }
    }

    private fun buildAndAttachMirrorStructure(
        itemView: ViewGroup,
        rightPanel: ViewGroup?,
        commentContainer: ViewGroup?,
        isNight: Boolean,
        dp: Float
    ): CardHolderState {
        val ctx = itemView.context

        val headerRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (6f * dp).toInt()
            }
        }

        val avSize = (34f * dp).toInt()
        val initialAvPct = (activeConfig?.getGlobalAvatarRadiusPct() ?: 50).coerceIn(0, 50)
        val dxAvatarView = ClippedAvatarImageView(ctx, initialAvPct).apply {
            layoutParams = LinearLayout.LayoutParams(avSize, avSize).apply {
                marginEnd = (9f * dp).toInt()
            }
        }

        val nameCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val dxNickTv = TextView(ctx).apply {
            textSize = 14.5f
            setTypeface(Typeface.DEFAULT_BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val dxTimeTv = TextView(ctx).apply {
            textSize = 11f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, (1f * dp).toInt(), 0, 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        nameCol.addView(dxNickTv)
        nameCol.addView(dxTimeTv)
        headerRow.addView(dxAvatarView)
        headerRow.addView(nameCol)

        if (rightPanel != null) {
            compactRightPanelMargins(rightPanel, itemView)
        }

        val insertIdx = if (itemView.childCount > 0 &&
            itemView.getChildAt(0).javaClass.name.endsWith("ImproveItemHeader")
        ) 1 else 0
        itemView.addView(headerRow, insertIdx.coerceAtMost(itemView.childCount))

        val mutedColor = if (isNight) 0xFF989DA8.toInt() else 0xFF8A8F99.toInt()
        val footerBar = LinearLayout(ctx).apply {
            tag = "dx_moments_footer_bar"
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (8f * dp).toInt(), 0, (4f * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val iconPx = (21f * dp).toInt()
        val heartDrawable = HeartIconDrawable(mutedColor, dp)
        val likeCountTv = TextView(ctx).apply {
            textSize = 14f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(mutedColor)
            setPadding((6f * dp).toInt(), 0, 0, 0)
        }
        val likeBtn = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setPadding((2f * dp).toInt(), (5f * dp).toInt(), (18f * dp).toInt(), (5f * dp).toInt())
            addView(View(ctx).apply {
                background = heartDrawable
                layoutParams = LinearLayout.LayoutParams(iconPx, iconPx)
            })
            addView(likeCountTv)
        }

        val spacer = View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        }

        val commentIconDrawable = CommentIconDrawable(mutedColor, dp)
        val commentCountTv = TextView(ctx).apply {
            textSize = 14f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(mutedColor)
            setPadding((6f * dp).toInt(), 0, 0, 0)
        }
        val commentBtn = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setPadding((18f * dp).toInt(), (5f * dp).toInt(), (2f * dp).toInt(), (5f * dp).toInt())
            addView(View(ctx).apply {
                background = commentIconDrawable
                layoutParams = LinearLayout.LayoutParams(iconPx, iconPx)
            })
            addView(commentCountTv)
        }

        footerBar.addView(likeBtn)
        footerBar.addView(spacer)
        footerBar.addView(commentBtn)

        ensureFooterPlacedAboveComments(footerBar, itemView, rightPanel, commentContainer, dp)

        val state = CardHolderState(
            headerRow = headerRow,
            dxAvatarView = dxAvatarView,
            dxNickTv = dxNickTv,
            dxTimeTv = dxTimeTv,
            footerBar = footerBar,
            likeBtn = likeBtn,
            heartDrawable = heartDrawable,
            likeCountTv = likeCountTv,
            commentBtn = commentBtn,
            commentIconDrawable = commentIconDrawable,
            commentCountTv = commentCountTv
        )

        dxAvatarView.setOnClickListener {
            try { state.nativeAvatarRef?.get()?.performClick() } catch (_: Throwable) {}
        }
        dxNickTv.setOnClickListener {
            try { state.nativeNickRef?.get()?.performClick() } catch (_: Throwable) {}
        }

        val openDetailClick = View.OnClickListener { v ->
            openMomentsDetailPage(v.context, state)
        }
        itemView.isClickable = true
        itemView.setOnClickListener(openDetailClick)
        headerRow.setOnClickListener(openDetailClick)
        nameCol.setOnClickListener(openDetailClick)
        dxTimeTv.setOnClickListener(openDetailClick)
        footerBar.setOnClickListener(openDetailClick)
        spacer.setOnClickListener(openDetailClick)
        if (rightPanel != null && !rightPanel.hasOnClickListeners()) {
            rightPanel.setOnClickListener(openDetailClick)
        }
        likeBtn.setOnClickListener {
            triggerNativeMomentsAction(state, AutoAction.LIKE)
        }
        commentBtn.setOnClickListener {
            triggerNativeMomentsAction(state, AutoAction.COMMENT)
        }

        itemView.setTag(TAG_KEY_CARD_STATE, state)
        return state
    }

    private fun compactRightPanelMargins(rightPanel: ViewGroup, itemView: ViewGroup) {
        if (rightPanel.paddingLeft != 0 || rightPanel.paddingTop != 0 || rightPanel.paddingRight != 0) {
            rightPanel.setPadding(0, 0, 0, rightPanel.paddingBottom)
        }
        val lp = rightPanel.layoutParams
        if (lp is ViewGroup.MarginLayoutParams) {
            var changed = false
            if (lp.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT
                changed = true
            }
            if (lp.marginStart != 0 || lp.leftMargin != 0 || lp.marginEnd != 0 || lp.rightMargin != 0 || lp.topMargin != 0) {
                lp.marginStart = 0
                lp.leftMargin = 0
                lp.marginEnd = 0
                lp.rightMargin = 0
                lp.topMargin = 0
                changed = true
            }
            if (changed) rightPanel.layoutParams = lp
        }
        (rightPanel.parent as? ViewGroup)?.let { p ->
            if (p !== itemView) {
                if (p.paddingLeft != 0 || p.paddingTop != 0 || p.paddingRight != 0 || p.paddingBottom != 0) {
                    p.setPadding(0, 0, 0, 0)
                }
                val plp = p.layoutParams
                if (plp is ViewGroup.MarginLayoutParams &&
                    (plp.marginStart != 0 || plp.leftMargin != 0 || plp.marginEnd != 0 || plp.topMargin != 0)
                ) {
                    plp.marginStart = 0
                    plp.leftMargin = 0
                    plp.marginEnd = 0
                    plp.rightMargin = 0
                    plp.topMargin = 0
                    p.layoutParams = plp
                }
            }
        }
    }

    private fun stylePostTextContent(
        contentView: ViewGroup,
        itemView: ViewGroup,
        state: CardHolderState,
        postKey: String,
        bodyColor: Int,
        accentColor: Int,
        dp: Float,
        overrideAvailW: Int = 0
    ) {

        if (contentView.paddingLeft != 0 || contentView.paddingRight != 0) {
            contentView.setPadding(0, 0, 0, 0)
        }
        val clp = contentView.layoutParams
        if (overrideAvailW <= 0 && clp is ViewGroup.MarginLayoutParams && (clp.topMargin != 0 || clp.marginStart != 0 || clp.leftMargin != 0)) {
            clp.topMargin = 0
            clp.marginStart = 0
            clp.leftMargin = 0
            contentView.layoutParams = clp
        }

        val tv = resolveContentTextView(contentView)
        val opTv = findNativeOpTextView(contentView, tv)
        state.contentViewRef = WeakReference(contentView)
        state.contentTvRef = if (tv != null) WeakReference(tv) else null
        state.opTvRef = if (opTv != null) WeakReference(opTv) else null

        val clampLines = activeConfig?.getMomentsMaxTextLines() ?: MAX_TEXT_LINES
        val showExpandHint = activeConfig?.isMomentsShowExpandHintEnabled() ?: true
        val isExpanded = clampLines <= 0 || (postKey.isNotEmpty() && expandedPostKeys.contains(postKey))

        val toggleListener = state.textToggleListener ?: View.OnClickListener { v ->
            try {
                val key = state.currentPostKey
                val cardRoot = state.itemViewRef?.get() ?: itemView
                val textView = state.contentTvRef?.get() ?: (v as? TextView) ?: return@OnClickListener
                val cView = state.contentViewRef?.get() ?: contentView
                val hintTv = state.opTvRef?.get()
                val curClamp = activeConfig?.getMomentsMaxTextLines() ?: MAX_TEXT_LINES
                val curShowHint = activeConfig?.isMomentsShowExpandHintEnabled() ?: true

                if (curClamp <= 0 || key.isEmpty()) {
                    openMomentsDetailPage(v.context, state)
                    return@OnClickListener
                }
                val currentlyExpanded = expandedPostKeys.contains(key)
                if (currentlyExpanded) {

                    val rvPair = findParentRecyclerViewAndDirectChild(cardRoot)
                    val rv = rvPair?.first
                    val rvChild = rvPair?.second ?: cardRoot
                    val rvPadTop = rv?.paddingTop ?: 0
                    val curTop = rvChild.top
                    val savedOffset = expandedCardAnchorOffset.remove(key) ?: (4f * dp).toInt()
                    val snapEnabled = activeConfig?.isMomentsCollapseSnapBackEnabled() ?: true
                    val targetTop = if (rv != null) {
                        rvPadTop + savedOffset.coerceIn(
                            (4f * dp).toInt(),
                            (rv.height * 0.35f).toInt().coerceAtLeast((8f * dp).toInt())
                        )
                    } else 0
                    val needSnap = snapEnabled && rv != null && (
                        curTop < rvPadTop + (2f * dp).toInt() ||
                            kotlin.math.abs(curTop - targetTop) > (24f * dp).toInt()
                        )

                    if (needSnap && rv != null) {
                        snapChildTopViaScrollBy(rv, rvChild, targetTop, dp)
                    }
                    val afterScrollTop = rvChild.top

                    expandedPostKeys.remove(key)
                    textView.maxLines = curClamp
                    textView.ellipsize = TextUtils.TruncateAt.END
                    if (hintTv != null) {
                        hintTv.text = "展开全文"
                        hintTv.visibility = if (curShowHint) View.VISIBLE else View.GONE
                    }
                    textView.requestLayout()
                    cView.requestLayout()
                    cardRoot.requestLayout()
                    if (state.sideBySideApplied) {
                        cView.post { syncSideBySideMarginsIfNeeded(state, cView) }
                    }

                    if (needSnap && rv != null) {
                        rv.post { snapChildTopViaScrollBy(rv, rvChild, targetTop, dp) }
                        rv.postDelayed({ snapChildTopViaScrollBy(rv, rvChild, targetTop, dp) }, 50L)
                    }
                    DxLog.i(TAG, "Collapsed long post key=$key curTop=$curTop afterScrollTop=$afterScrollTop targetTop=$targetTop snap=$needSnap")
                } else {
                    val isLong = (hintTv != null && hintTv.visibility == View.VISIBLE) ||
                        isPostTextTruncated(textView, cView, curClamp, if (state.sideBySideApplied) state.sideBySideLeftW else 0)
                    if (!isLong) {
                        openMomentsDetailPage(v.context, state)
                        return@OnClickListener
                    }
                    val rvPair = findParentRecyclerViewAndDirectChild(cardRoot)
                    if (rvPair != null) {
                        val (rv, rvChild) = rvPair
                        val anchor = (rvChild.top - rv.paddingTop).coerceIn(
                            (4f * dp).toInt(),
                            (rv.height * 0.35f).toInt().coerceAtLeast((8f * dp).toInt())
                        )
                        expandedCardAnchorOffset[key] = anchor
                    }
                    expandedPostKeys.add(key)
                    textView.maxLines = Int.MAX_VALUE
                    textView.ellipsize = null
                    if (hintTv != null) {
                        hintTv.text = "收起"
                        hintTv.visibility = if (curShowHint) View.VISIBLE else View.GONE
                    }
                    textView.requestLayout()
                    cView.requestLayout()
                    cardRoot.requestLayout()
                    if (state.sideBySideApplied) {
                        cView.post { syncSideBySideMarginsIfNeeded(state, cView) }
                    }

                    textView.postDelayed({
                        try {
                            if (expandedPostKeys.contains(key) && textView.maxLines != Int.MAX_VALUE) {
                                textView.maxLines = Int.MAX_VALUE
                                textView.ellipsize = null
                                textView.requestLayout()
                                if (state.sideBySideApplied) {
                                    cView.post { syncSideBySideMarginsIfNeeded(state, cView) }
                                }
                            }
                        } catch (_: Throwable) {
                        }
                    }, 60L)
                    DxLog.i(TAG, "Expanded long post key=$key")
                }
            } catch (t: Throwable) {
                DxLog.w(TAG, "text toggle error: ${t.message}")
            }
        }.also { state.textToggleListener = it }

        if (tv != null) {
            if (tv.currentTextColor != bodyColor) {
                tv.setTextColor(bodyColor)
            }
            val wantTextSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14f, tv.resources.displayMetrics)
            if (kotlin.math.abs(tv.textSize - wantTextSizePx) > 0.5f) {
                tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, wantTextSizePx)
            }
            val wantLineExtra = 1.5f * dp
            if (kotlin.math.abs(tv.lineSpacingExtra - wantLineExtra) > 0.5f || tv.lineSpacingMultiplier != 1.0f) {
                tv.setLineSpacing(wantLineExtra, 1.0f)
            }
            val wantGravity = Gravity.START or Gravity.TOP
            if (tv.gravity != wantGravity) {
                tv.gravity = wantGravity
            }
            val wantMax = if (isExpanded) Int.MAX_VALUE else clampLines
            if (tv.maxLines != wantMax) {
                tv.maxLines = wantMax
            }
            val wantEllip = if (wantMax == Int.MAX_VALUE) null else TextUtils.TruncateAt.END
            if (tv.ellipsize != wantEllip) {
                tv.ellipsize = wantEllip
            }

            if (!tv.isClickable) tv.isClickable = true
            tv.setTag(TAG_KEY_EXPAND_WIRED, postKey)
            tv.setOnClickListener(toggleListener)
        }

        if (opTv != null) {
            opTv.setTag(TAG_KEY_OP_TV, true)
            if (clampLines <= 0 || !showExpandHint || tv == null) {
                if (opTv.visibility != View.GONE) opTv.visibility = View.GONE
            } else {
                val truncated = isExpanded || isPostTextTruncated(tv, contentView, clampLines, overrideAvailW)
                applyExpandHintStyle(opTv, isExpanded, truncated, accentColor, dp, toggleListener)
                if (!truncated && tv.layout == null) {
                    tv.post {
                        try {
                            if (state.currentPostKey == postKey) {
                                val expNow = expandedPostKeys.contains(postKey)
                                val truncNow = expNow || isPostTextTruncated(tv, contentView, clampLines, overrideAvailW)
                                applyExpandHintStyle(opTv, expNow, truncNow, accentColor, dp, toggleListener)
                            }
                        } catch (_: Throwable) {
                        }
                    }
                }
            }
        }
    }

    private fun applyExpandHintStyle(
        opTv: TextView,
        isExpanded: Boolean,
        visible: Boolean,
        accentColor: Int,
        dp: Float,
        listener: View.OnClickListener
    ) {
        if (!visible) {
            if (opTv.visibility != View.GONE) opTv.visibility = View.GONE
            return
        }
        val label = if (isExpanded) "收起" else "展开全文"
        if (opTv.text?.toString() != label) opTv.text = label
        if (opTv.currentTextColor != accentColor) opTv.setTextColor(accentColor)
        val wantSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12.5f, opTv.resources.displayMetrics)
        if (kotlin.math.abs(opTv.textSize - wantSizePx) > 0.5f) {
            opTv.setTextSize(TypedValue.COMPLEX_UNIT_PX, wantSizePx)
        }
        if (opTv.background != null) opTv.background = null
        val pTop = (3f * dp).toInt()
        val pRight = (14f * dp).toInt()
        val pBot = (2f * dp).toInt()
        if (opTv.paddingLeft != 0 || opTv.paddingTop != pTop || opTv.paddingRight != pRight || opTv.paddingBottom != pBot) {
            opTv.setPadding(0, pTop, pRight, pBot)
        }
        if (!opTv.isClickable) opTv.isClickable = true
        opTv.setOnClickListener(listener)
        if (opTv.visibility != View.VISIBLE) opTv.visibility = View.VISIBLE
    }

    private fun findNativeOpTextView(contentView: ViewGroup, contentTv: TextView?): TextView? {
        for (i in 0 until contentView.childCount) {
            val c = contentView.getChildAt(i)
            if (c is TextView && c !== contentTv) {
                if (c.getTag(TAG_KEY_OP_TV) == true) return c
                val t = c.text?.toString()?.trim().orEmpty()
                if (t == "全文" || t == "收起" || t == "展开全文" || t == "Full Text" || t == "Collapse") {
                    return c
                }
            }
        }

        if (contentView.childCount >= 3) {
            val last = contentView.getChildAt(contentView.childCount - 1)
            if (last is TextView && last !== contentTv) return last
        }
        return null
    }

    private fun isPostTextTruncated(
        tv: TextView,
        contentView: ViewGroup,
        clampLines: Int,
        overrideAvailW: Int = 0
    ): Boolean {
        if (clampLines <= 0 || clampLines == Int.MAX_VALUE) return false
        val txt = tv.text?.toString().orEmpty()
        if (txt.isEmpty()) return false
        val layout = tv.layout
        if (layout != null) {
            val lc = layout.lineCount
            if (lc > clampLines) return true
            if (lc > 0 && layout.getEllipsisCount(lc - 1) > 0) return true
            if (lc > 0 && layout.getLineEnd(lc - 1) < txt.length) return true
        }
        var newlines = 0
        for (ch in txt) {
            if (ch == '\n') newlines++
        }
        if (newlines >= clampLines) return true
        try {
            val full = contentView.javaClass.getMethod("getContent").invoke(contentView)?.toString().orEmpty()
            if (full.length > txt.length + 2) return true
        } catch (_: Throwable) {
        }
        val availW = (if (overrideAvailW > 0) (overrideAvailW - tv.paddingLeft - tv.paddingRight) else (tv.width - tv.paddingLeft - tv.paddingRight))
            .takeIf { it > 0 }
            ?: (tv.resources.displayMetrics.widthPixels - (52f * tv.resources.displayMetrics.density).toInt())
        if (availW > 0) {
            val estimatedLines = txt.split('\n').sumOf { para ->
                if (para.isEmpty()) 1 else kotlin.math.ceil((tv.paint.measureText(para) / availW).toDouble()).toInt().coerceAtLeast(1)
            }
            if (estimatedLines > clampLines) return true
        }
        return false
    }

    private fun findParentRecyclerViewAndDirectChild(v: View): Pair<ViewGroup, View>? {
        var child: View = v
        var parent = v.parent
        var hops = 0
        while (parent is ViewGroup && hops++ < 6) {
            if (parent.javaClass.name.contains("RecyclerView")) {
                return parent to child
            }
            child = parent
            parent = parent.parent
        }
        return null
    }

    private fun snapChildTopViaScrollBy(rv: ViewGroup, rvChild: View, targetTop: Int, dp: Float) {
        try {
            try {
                rv.javaClass.getMethod("stopScroll").invoke(rv)
            } catch (_: Throwable) {
            }
            val tol = (3f * dp).toInt()
            val maxStep = (rv.height * 0.65f).toInt().coerceAtLeast(400)
            var guard = 0
            while (guard++ < 24 && rvChild.isAttachedToWindow && rvChild.parent === rv) {
                val remaining = rvChild.top - targetTop
                if (kotlin.math.abs(remaining) <= tol) break
                val step = remaining.coerceIn(-maxStep, maxStep)
                val beforeTop = rvChild.top
                rv.scrollBy(0, step)
                if (rvChild.top == beforeTop) break
            }
        } catch (t: Throwable) {
            DxLog.w(TAG, "snapChildTopViaScrollBy error: ${t.message}")
        }
    }

    private fun openMomentsDetailPage(context: Context, state: CardHolderState) {
        if (activeConfig?.isMomentsTapDetailEnabled() == false) return
        val act = unwrapActivityFromCtx(context) ?: return
        val rawLocalId = state.currentSnsLocalIdStr.trim()
        val localIdStr = when {
            rawLocalId.startsWith("sns_table_") || rawLocalId.startsWith("ad_table_") -> rawLocalId
            rawLocalId.isNotEmpty() && rawLocalId.all { it.isDigit() } -> "sns_table_$rawLocalId"
            rawLocalId.isNotEmpty() -> rawLocalId
            state.currentLocalId > 0 -> "sns_table_${state.currentLocalId}"
            else -> ""
        }
        if (localIdStr.isEmpty() && state.currentSnsId == 0L) {
            DxLog.w(TAG, "openMomentsDetailPage skipped: missing localId & snsId")
            return
        }
        try {
            val intent = Intent().apply {
                setClassName(act.packageName, "com.tencent.mm.plugin.sns.ui.SnsCommentDetailUI")
                if (state.currentTalker.isNotEmpty()) {
                    putExtra("INTENT_TALKER", state.currentTalker)
                }
                if (localIdStr.isNotEmpty()) {
                    putExtra("INTENT_SNS_LOCAL_ID", localIdStr)
                }
                if (state.currentSnsId != 0L) {
                    putExtra("INTENT_SNSID", state.currentSnsId)
                }
                putExtra("INTENT_FROMGALLERY", false)
            }
            act.startActivity(intent)
            DxLog.i(TAG, "Opened SnsCommentDetailUI localId=$localIdStr snsId=${state.currentSnsId}")
        } catch (t: Throwable) {
            DxLog.w(TAG, "openMomentsDetailPage failed: ${t.message}")
        }
    }

    private fun resolveContentTextView(contentView: ViewGroup): TextView? {
        try {
            val m = contentViewGetTvMethod
                ?: contentView.javaClass.getMethod("getContentTv").also { contentViewGetTvMethod = it }
            (m.invoke(contentView) as? TextView)?.let { return it }
        } catch (_: Throwable) {
        }
        for (i in 0 until contentView.childCount) {
            val c = contentView.getChildAt(i)
            if (c is TextView) return c
        }
        return null
    }

    private fun stylePostMediaContainer(container: ViewGroup, dp: Float, sideBySideRightW: Int = 0) {
        val clp = container.layoutParams
        var lpChanged = false
        if (sideBySideRightW <= 0 && clp is ViewGroup.MarginLayoutParams) {
            val wantTop = (6f * dp).toInt()
            if (clp.topMargin != wantTop || clp.marginStart != 0 || clp.leftMargin != 0) {
                clp.topMargin = wantTop
                clp.marginStart = 0
                clp.leftMargin = 0
                lpChanged = true
            }
        }

        if (container.minimumHeight > 0) {
            container.minimumHeight = 0
        }
        val compactSingle = activeConfig?.isMomentsCompactSingleMediaEnabled() != false
        if (clp != null && clp.height > 0 && (sideBySideRightW > 0 || compactSingle || !hasAnyVisibleChild(container))) {
            val maxAllowed = ((if (sideBySideRightW > 0) 240f else 118f) * dp).toInt()
            if (!hasAnyVisibleChild(container) || sideBySideRightW > 0 || clp.height > maxAllowed) {
                clp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                lpChanged = true
            }
        }
        if (lpChanged && clp != null) {
            container.layoutParams = clp
        }
        scanAndHookMultiPhotoRecursive(container, container, dp, depth = 0, sideBySideRightW = sideBySideRightW)
    }

    private fun hasAnyVisibleChild(vg: ViewGroup): Boolean {
        for (i in 0 until vg.childCount) {
            val c = vg.getChildAt(i) ?: continue
            if (c.visibility == View.VISIBLE) return true
        }
        return false
    }

    private fun hasNonEmptyPostText(contentView: ViewGroup?): Boolean {
        if (contentView == null || contentView.visibility != View.VISIBLE) return false
        val tv = resolveContentTextView(contentView) ?: return false
        return !tv.text?.toString()?.trim().isNullOrEmpty()
    }

    private fun hasVisiblePhotoOrVideoMedia(container: ViewGroup?, depth: Int = 0): Boolean {
        if (container == null || container.visibility != View.VISIBLE || depth > 5) return false
        if (isMultiPhotoGrid(container)) {
            return container.childCount > 0 && hasAnyVisibleChild(container)
        }
        for (i in 0 until container.childCount) {
            val c = container.getChildAt(i) ?: continue
            if (c.visibility != View.VISIBLE) continue
            val cn = c.javaClass.name
            if (c is ViewGroup && isMultiPhotoGrid(c)) {
                if (c.childCount > 0 && hasAnyVisibleChild(c)) return true
            } else if (cn.contains("MaskImageWithLivePhotoTagView") ||
                cn.contains("ImproveVideoFrameLayout") ||
                cn.contains("FlexibleVideoView") ||
                cn.contains("SnsVideoView")
            ) {
                return true
            } else if (c is ImageView && !cn.contains("Avatar") && (cn.contains("MaskImage") || cn.contains("TagImage"))) {
                return true
            } else if (c is ViewGroup) {

                if (cn.contains("RoundedCorner") && hasVisibleChildText(c)) continue
                if (hasVisiblePhotoOrVideoMedia(c, depth + 1)) return true
            }
        }
        return false
    }

    private fun findDirectChildOf(parent: ViewGroup, descendant: View): View? {
        var cur: View? = descendant
        var hops = 0
        while (cur != null && hops++ < 6) {
            val p = cur.parent
            if (p === parent) return cur
            cur = p as? View
        }
        return null
    }

    private fun measureVisibleBetweenHeight(parent: LinearLayout, first: View, second: View): Int {
        val idx1 = parent.indexOfChild(first)
        val idx2 = parent.indexOfChild(second)
        if (idx1 < 0 || idx2 <= idx1 + 1) return 0
        var sum = 0
        for (i in (idx1 + 1) until idx2) {
            val c = parent.getChildAt(i) ?: continue
            if (c.visibility == View.GONE) continue
            val lp = c.layoutParams as? ViewGroup.MarginLayoutParams
            val h = if (c.height > 0) c.height else c.measuredHeight
            sum += h + (lp?.topMargin ?: 0) + (lp?.bottomMargin ?: 0)
        }
        return sum
    }

    private fun applyOrRestoreSideBySideLayout(
        state: CardHolderState,
        itemView: ViewGroup,
        contentView: ViewGroup?,
        commonParent: LinearLayout?,
        mediaSlot: View?,
        shouldSideBySide: Boolean,
        leftW: Int,
        rightW: Int,
        gapPx: Int,
        dp: Float
    ) {
        if (!shouldSideBySide || contentView == null || commonParent == null || mediaSlot == null) {
            val prevSlot = state.sideBySideMediaSlotRef?.get()
            state.sideBySideLayoutListener?.let { l ->
                contentView?.removeOnLayoutChangeListener(l)
                mediaSlot?.removeOnLayoutChangeListener(l)
                if (prevSlot != null && prevSlot !== mediaSlot) {
                    prevSlot.removeOnLayoutChangeListener(l)
                }
            }
            if (contentView != null) {
                val clp = contentView.layoutParams
                if (clp is ViewGroup.MarginLayoutParams) {
                    var changed = false
                    if (clp.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                        clp.width = ViewGroup.LayoutParams.MATCH_PARENT
                        changed = true
                    }
                    if (clp.leftMargin != 0 || clp.marginStart != 0 || clp.rightMargin != 0 || clp.marginEnd != 0 ||
                        clp.topMargin != 0 || clp.bottomMargin != 0
                    ) {
                        clp.leftMargin = 0
                        clp.marginStart = 0
                        clp.rightMargin = 0
                        clp.marginEnd = 0
                        clp.topMargin = 0
                        clp.bottomMargin = 0
                        changed = true
                    }
                    if (changed) contentView.layoutParams = clp
                }
            }
            val restoreMedia: (View?) -> Unit = { slot ->
                if (slot != null && slot !== contentView) {
                    val mlp = slot.layoutParams
                    if (mlp is ViewGroup.MarginLayoutParams) {
                        val wantTop = (6f * dp).toInt()
                        if (state.sideBySideApplied || mlp.topMargin < 0 || mlp.leftMargin > 0 || mlp.marginStart > 0 ||
                            (mlp.width > 0 && mlp.width != ViewGroup.LayoutParams.MATCH_PARENT)
                        ) {
                            mlp.width = ViewGroup.LayoutParams.MATCH_PARENT
                            mlp.topMargin = wantTop
                            mlp.bottomMargin = 0
                            mlp.leftMargin = 0
                            mlp.marginStart = 0
                            mlp.rightMargin = 0
                            mlp.marginEnd = 0
                            slot.layoutParams = mlp
                        }
                    }
                }
            }
            restoreMedia(mediaSlot)
            if (prevSlot != null && prevSlot !== mediaSlot) {
                restoreMedia(prevSlot)
            }
            state.sideBySideApplied = false
            state.sideBySideLeftW = 0
            state.sideBySideRightW = 0
            state.sideBySideGapPx = 0
            state.sideBySideMediaSlotRef = null
            return
        }

        if (commonParent.clipChildren) commonParent.clipChildren = false
        if (itemView.clipChildren) itemView.clipChildren = false

        val textTopPad = (2f * dp).toInt()
        val clp = contentView.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        var cChanged = false
        if (clp.width != leftW) {
            clp.width = leftW
            cChanged = true
        }
        if (clp.height != ViewGroup.LayoutParams.WRAP_CONTENT) {
            clp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            cChanged = true
        }
        if (clp.leftMargin != 0 || clp.marginStart != 0 || clp.rightMargin != 0 || clp.marginEnd != 0 ||
            clp.topMargin != textTopPad || clp.bottomMargin != 0
        ) {
            clp.leftMargin = 0
            clp.marginStart = 0
            clp.rightMargin = 0
            clp.marginEnd = 0
            clp.topMargin = textTopPad
            clp.bottomMargin = 0
            cChanged = true
        }
        if (clp is LinearLayout.LayoutParams && clp.gravity != (Gravity.START or Gravity.TOP)) {
            clp.gravity = Gravity.START or Gravity.TOP
            cChanged = true
        }
        if (cChanged) contentView.layoutParams = clp

        val textWSpec = View.MeasureSpec.makeMeasureSpec(leftW, View.MeasureSpec.EXACTLY)
        val unspecH = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        contentView.measure(textWSpec, unspecH)
        val measuredTextH = contentView.measuredHeight

        val mediaWSpec = View.MeasureSpec.makeMeasureSpec(rightW, View.MeasureSpec.EXACTLY)
        mediaSlot.measure(mediaWSpec, unspecH)
        val measuredMediaH = mediaSlot.measuredHeight

        val betweenH = measureVisibleBetweenHeight(commonParent, contentView, mediaSlot)
        val wantTopMargin = -(measuredTextH + betweenH)
        val wantBottomMargin = (measuredTextH - measuredMediaH).coerceAtLeast(0)
        val wantLeftMargin = leftW + gapPx

        val mlp = mediaSlot.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        var mChanged = false
        if (mlp.width != rightW) {
            mlp.width = rightW
            mChanged = true
        }
        if (mlp.height != ViewGroup.LayoutParams.WRAP_CONTENT) {
            mlp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            mChanged = true
        }
        if (mlp.leftMargin != wantLeftMargin || mlp.marginStart != wantLeftMargin ||
            mlp.rightMargin != 0 || mlp.marginEnd != 0
        ) {
            mlp.leftMargin = wantLeftMargin
            mlp.marginStart = wantLeftMargin
            mlp.rightMargin = 0
            mlp.marginEnd = 0
            mChanged = true
        }
        if (kotlin.math.abs(mlp.topMargin - wantTopMargin) > 1 ||
            kotlin.math.abs(mlp.bottomMargin - wantBottomMargin) > 1
        ) {
            mlp.topMargin = wantTopMargin
            mlp.bottomMargin = wantBottomMargin
            mChanged = true
        }
        if (mlp is LinearLayout.LayoutParams && mlp.gravity != (Gravity.START or Gravity.TOP)) {
            mlp.gravity = Gravity.START or Gravity.TOP
            mChanged = true
        }
        if (mChanged) mediaSlot.layoutParams = mlp

        val prevSlot = state.sideBySideMediaSlotRef?.get()
        val listener = state.sideBySideLayoutListener ?: View.OnLayoutChangeListener { v, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (!state.sideBySideApplied) return@OnLayoutChangeListener
            if ((bottom - top) != (oldBottom - oldTop)) {
                v.post { syncSideBySideMarginsIfNeeded(state, state.nativeContentViewRef?.get()) }
            }
        }.also { state.sideBySideLayoutListener = it }

        if (prevSlot != null && prevSlot !== mediaSlot) {
            prevSlot.removeOnLayoutChangeListener(listener)
        }
        contentView.removeOnLayoutChangeListener(listener)
        contentView.addOnLayoutChangeListener(listener)
        mediaSlot.removeOnLayoutChangeListener(listener)
        mediaSlot.addOnLayoutChangeListener(listener)

        state.sideBySideApplied = true
        state.sideBySideLeftW = leftW
        state.sideBySideRightW = rightW
        state.sideBySideGapPx = gapPx
        state.sideBySideMediaSlotRef = WeakReference(mediaSlot)
    }

    private fun syncSideBySideMarginsIfNeeded(state: CardHolderState, contentView: ViewGroup?) {
        if (!state.sideBySideApplied || contentView == null) return
        val mediaSlot = state.sideBySideMediaSlotRef?.get() ?: return
        val commonParent = contentView.parent as? LinearLayout ?: return
        if (mediaSlot.parent !== commonParent) return
        val textH = if (contentView.height > 0) contentView.height else contentView.measuredHeight
        val mediaH = if (mediaSlot.height > 0) mediaSlot.height else mediaSlot.measuredHeight
        if (textH <= 0 && mediaH <= 0) return
        val betweenH = measureVisibleBetweenHeight(commonParent, contentView, mediaSlot)
        val wantTop = -(textH + betweenH)
        val wantBot = (textH - mediaH).coerceAtLeast(0)
        val mlp = mediaSlot.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        if (kotlin.math.abs(mlp.topMargin - wantTop) > 1 || kotlin.math.abs(mlp.bottomMargin - wantBot) > 1) {
            mlp.topMargin = wantTop
            mlp.bottomMargin = wantBot
            mediaSlot.layoutParams = mlp
        }
    }

    private fun scanAndHookMultiPhotoRecursive(
        vg: ViewGroup,
        stopAtContainer: ViewGroup?,
        dp: Float,
        depth: Int,
        sideBySideRightW: Int = 0
    ) {
        if (depth > 6) return
        val isSbs = activeConfig?.getMomentsPhotoLayout() == DxConfig.MOMENTS_PHOTO_SIDE_BY_SIDE
        val radiusPx = (if (isSbs) 8f else 10f) * dp

        val photoCfgSig = "${activeConfig?.getMomentsPhotoLayout()}:${activeConfig?.getMomentsMaxHorizontalPhotos()}:$sideBySideRightW"
        if (isMultiPhotoGrid(vg)) {
            ensureMultiPhotoGridHooked(vg.javaClass)
            vg.setTag(TAG_KEY_SIDE_BY_SIDE_WIDTH, if (sideBySideRightW > 0) sideBySideRightW else null)
            applyRoundedCornersToPhotoChildren(vg, radiusPx)
            if (vg.getTag(TAG_KEY_MULTI_HOOKED) != true || vg.getTag(TAG_KEY_PHOTO_CFG_SIG) != photoCfgSig) {
                vg.setTag(TAG_KEY_MULTI_HOOKED, true)
                vg.setTag(TAG_KEY_PHOTO_CFG_SIG, photoCfgSig)
                vg.requestLayout()
            }
            return
        }

        for (i in 0 until vg.childCount) {
            val child = vg.getChildAt(i) ?: continue
            val cn = child.javaClass.name
            if (child is ViewGroup && isMultiPhotoGrid(child)) {
                ensureMultiPhotoGridHooked(child.javaClass)
                child.setTag(TAG_KEY_SIDE_BY_SIDE_WIDTH, if (sideBySideRightW > 0) sideBySideRightW else null)
                applyRoundedCornersToPhotoChildren(child, radiusPx)
                if (child.getTag(TAG_KEY_MULTI_HOOKED) != true || child.getTag(TAG_KEY_PHOTO_CFG_SIG) != photoCfgSig) {
                    child.setTag(TAG_KEY_MULTI_HOOKED, true)
                    child.setTag(TAG_KEY_PHOTO_CFG_SIG, photoCfgSig)
                    child.requestLayout()
                }
            } else if (cn.contains("MaskImageWithLivePhotoTagView") ||
                cn.contains("ImproveVideoFrameLayout") ||
                cn.contains("FlexibleVideoView")
            ) {
                compactSingleMediaBounds(child, stopAtContainer, isVideo = cn.contains("Video"), dp = dp, sideBySideRightW = sideBySideRightW)
                applyRoundedOutline(child, 10f * dp)
                applyCenterCropRecursive(child)
            } else if (child is ImageView && !cn.contains("Avatar") && (cn.contains("MaskImage") || cn.contains("TagImage"))) {
                compactSingleMediaBounds(child, stopAtContainer, isVideo = false, dp = dp, sideBySideRightW = sideBySideRightW)
                applyRoundedOutline(child, 10f * dp)
                child.scaleType = ImageView.ScaleType.CENTER_CROP
            } else if (child is ViewGroup) {
                if (cn.contains("RoundedCorner") || cn.contains("Media") || cn.contains("Finder")) {
                    applyRoundedOutline(child, 10f * dp)
                    val lp = child.layoutParams
                    val maxMediaH = ((if (sideBySideRightW > 0) 152f else 112f) * dp).toInt()
                    if (lp != null && lp.height > maxMediaH) {
                        lp.height = maxMediaH
                        child.layoutParams = lp
                    }
                }
                scanAndHookMultiPhotoRecursive(child, stopAtContainer, dp, depth + 1, sideBySideRightW)
            }
        }
    }

    private fun isMultiPhotoGrid(vg: ViewGroup): Boolean {
        if (hookedMultiPhotoClasses.contains(vg.javaClass)) return true
        val hasGetChildList = try {
            vg.javaClass.getMethod("getChildList") != null
        } catch (_: Throwable) {
            false
        }
        if (hasGetChildList) return true

        if (vg.childCount >= 2 && vg.javaClass.superclass == ViewGroup::class.java) {
            var photoChildren = 0
            for (i in 0 until vg.childCount) {
                val c = vg.getChildAt(i) ?: continue
                val cn = c.javaClass.name
                if (c is ImageView || cn.contains("MaskImage") || cn.contains("LivePhoto") || cn.contains("TagImage")) {
                    photoChildren++
                }
            }
            return photoChildren >= 2
        }
        return false
    }

    private fun compactSingleMediaBounds(
        v: View,
        stopAtContainer: ViewGroup?,
        isVideo: Boolean,
        dp: Float,
        sideBySideRightW: Int = 0
    ) {
        if (sideBySideRightW <= 0 && activeConfig?.isMomentsCompactSingleMediaEnabled() == false) return
        val p1 = v.parent
        val p2 = p1?.parent
        if ((p1 != null && hookedMultiPhotoClasses.contains(p1.javaClass)) ||
            (p2 != null && hookedMultiPhotoClasses.contains(p2.javaClass))
        ) {
            return
        }
        val targetW: Int
        val targetH: Int
        if (sideBySideRightW > 0) {
            targetW = sideBySideRightW
            targetH = (sideBySideRightW * (if (isVideo) 0.68f else 0.80f)).toInt()
                .coerceIn((88f * dp).toInt(), (152f * dp).toInt())
        } else {
            targetH = ((if (isVideo) 88f else 82f) * dp).toInt()
            targetW = ((if (isVideo) 156f else 138f) * dp).toInt()
        }
        if (v.minimumHeight > targetH) {
            v.minimumHeight = 0
        }
        val lp = v.layoutParams
        if (lp != null && (lp.height != targetH || lp.width != targetW)) {
            lp.width = targetW
            lp.height = targetH
            v.layoutParams = lp
        }
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                val inner = v.getChildAt(i) ?: continue
                if (inner is ImageView) {
                    val ilp = inner.layoutParams
                    if (ilp != null && (ilp.height != targetH || ilp.width != targetW)) {
                        ilp.width = targetW
                        ilp.height = targetH
                        inner.layoutParams = ilp
                    }
                    inner.scaleType = ImageView.ScaleType.CENTER_CROP
                }
            }
        }
        collapseOversizedMediaAncestors(v, stopAtContainer, targetH, dp)
    }

    private fun collapseOversizedMediaAncestors(
        mediaView: View,
        stopAtContainer: ViewGroup?,
        targetH: Int,
        dp: Float
    ) {
        val slackPx = (14f * dp).toInt()
        var cur = mediaView.parent as? ViewGroup
        var hops = 0
        while (cur != null && hops < 4) {
            val cn = cur.javaClass.name
            if (cn.contains("TimelineItem") || cn.contains("RecyclerView") || cn.endsWith("RightPanelLayout")) {
                break
            }
            if (cur.minimumHeight > targetH + slackPx) {
                cur.minimumHeight = 0
            }
            if (cur.paddingBottom > (16f * dp).toInt()) {
                cur.setPadding(cur.paddingLeft, cur.paddingTop, cur.paddingRight, 0)
            }
            val clp = cur.layoutParams
            if (clp != null && clp.height > targetH + slackPx) {
                clp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                cur.layoutParams = clp
            }
            if (cur === stopAtContainer) break
            cur = cur.parent as? ViewGroup
            hops++
        }
    }

    private fun ensureMultiPhotoGridHooked(gridCls: Class<*>) {
        if (gridCls.name.startsWith("android.") || gridCls.name.startsWith("androidx.")) return
        if (!hookedMultiPhotoClasses.add(gridCls)) return
        val hooker = activeHooker ?: return
        val setMeasured = getSetMeasuredMethod() ?: return
        try {
            val onMeasure = gridCls.getDeclaredMethod(
                "onMeasure",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            ).apply { isAccessible = true }
            val onLayout = gridCls.getDeclaredMethod(
                "onLayout",
                Boolean::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            ).apply { isAccessible = true }

            hooker.hook("global_bg", "dx.moments-card.photo-measure.${gridCls.simpleName}", onMeasure) { chain ->
                val vg = chain.thisObject as? ViewGroup
                if (vg == null || !gridCls.isInstance(vg) || !isEnabled() || !isInsideTimelineActivity(vg.context)) {
                    return@hook chain.proceed()
                }
                val total = vg.childCount
                if (total <= 0) return@hook chain.proceed()

                val photoMode = activeConfig?.getMomentsPhotoLayout() ?: DxConfig.MOMENTS_PHOTO_HORIZONTAL
                if (photoMode == DxConfig.MOMENTS_PHOTO_GRID) {
                    for (i in 0 until total) {
                        val c = vg.getChildAt(i) ?: continue
                        if (c.visibility != View.VISIBLE) c.visibility = View.VISIBLE
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && c.foreground is ExtraPhotosBadgeDrawable) {
                            c.foreground = null
                        }
                    }
                    return@hook chain.proceed()
                }

                val dp = vg.resources.displayMetrics.density
                val wSpec = (chain.args[0] as? Int) ?: 0
                val availW = View.MeasureSpec.getSize(wSpec).takeIf { it > 0 }
                    ?: (vg.resources.displayMetrics.widthPixels - (48f * dp).toInt())

                if (photoMode == DxConfig.MOMENTS_PHOTO_SIDE_BY_SIDE) {
                    val taggedRightW = (vg.getTag(TAG_KEY_SIDE_BY_SIDE_WIDTH) as? Int)?.takeIf { it > 0 }
                    val effectiveW = taggedRightW ?: availW
                    val (cols, tileW, tileH, gapPx) = computeSideBySideGridSpec(effectiveW, total, taggedRightW != null, dp)
                    val rows = (total + cols - 1) / cols
                    val cwSpec = View.MeasureSpec.makeMeasureSpec(tileW, View.MeasureSpec.EXACTLY)
                    val chSpec = View.MeasureSpec.makeMeasureSpec(tileH, View.MeasureSpec.EXACTLY)
                    for (i in 0 until total) {
                        val child = vg.getChildAt(i) ?: continue
                        if (child.visibility != View.VISIBLE) child.visibility = View.VISIBLE
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && child.foreground is ExtraPhotosBadgeDrawable) {
                            child.foreground = null
                        }
                        child.measure(cwSpec, chSpec)
                    }
                    val totalW = (tileW * cols + gapPx * (cols - 1)).coerceAtMost(effectiveW)
                    val totalH = tileH * rows + gapPx * (rows - 1)
                    setMeasured.invoke(vg, totalW, totalH)
                    return@hook null
                }

                val maxHorizontal = activeConfig?.getMomentsMaxHorizontalPhotos() ?: MAX_HORIZONTAL_PHOTOS
                val visCount = minOf(total, maxHorizontal)
                val gapPx = (5f * dp).toInt()
                val (tileW, tileH) = computeCompactHorizontalTileSize(availW, visCount, gapPx, dp)
                val cwSpec = View.MeasureSpec.makeMeasureSpec(tileW, View.MeasureSpec.EXACTLY)
                val chSpec = View.MeasureSpec.makeMeasureSpec(tileH, View.MeasureSpec.EXACTLY)
                val zeroSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.EXACTLY)

                for (i in 0 until total) {
                    val child = vg.getChildAt(i) ?: continue
                    if (i < visCount) {
                        if (child.visibility != View.VISIBLE) child.visibility = View.VISIBLE
                        child.measure(cwSpec, chSpec)
                    } else {
                        if (child.visibility != View.GONE) child.visibility = View.GONE
                        child.measure(zeroSpec, zeroSpec)
                    }
                }
                val totalW = if (visCount == 1) tileW else (tileW * visCount + gapPx * (visCount - 1))
                setMeasured.invoke(vg, totalW.coerceAtMost(availW), tileH)
                null
            }

            hooker.hook("global_bg", "dx.moments-card.photo-layout.${gridCls.simpleName}", onLayout) { chain ->
                val vg = chain.thisObject as? ViewGroup
                if (vg == null || !isEnabled() || !isInsideTimelineActivity(vg.context)) {
                    return@hook chain.proceed()
                }
                val total = vg.childCount
                if (total <= 0) return@hook chain.proceed()

                val dp = vg.resources.displayMetrics.density
                val radiusPx = 10f * dp
                val photoMode = activeConfig?.getMomentsPhotoLayout() ?: DxConfig.MOMENTS_PHOTO_HORIZONTAL
                if (photoMode == DxConfig.MOMENTS_PHOTO_GRID) {
                    val res = chain.proceed()
                    for (i in 0 until total) {
                        val child = vg.getChildAt(i) ?: continue
                        if (child.visibility != View.VISIBLE) child.visibility = View.VISIBLE
                        applyRoundedOutline(child, radiusPx)
                        applyCenterCropRecursive(child)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && child.foreground is ExtraPhotosBadgeDrawable) {
                            child.foreground = null
                        }
                    }
                    return@hook res
                }

                val l = (chain.args[1] as? Int) ?: 0
                val r = (chain.args[3] as? Int) ?: vg.measuredWidth
                val availW = (r - l).takeIf { it > 0 } ?: vg.measuredWidth

                if (photoMode == DxConfig.MOMENTS_PHOTO_SIDE_BY_SIDE) {
                    val taggedRightW = (vg.getTag(TAG_KEY_SIDE_BY_SIDE_WIDTH) as? Int)?.takeIf { it > 0 }
                    val effectiveW = taggedRightW ?: availW
                    val (cols, tileW, tileH, gapPx) = computeSideBySideGridSpec(effectiveW, total, taggedRightW != null, dp)
                    val sbsRadiusPx = 8f * dp
                    for (i in 0 until total) {
                        val child = vg.getChildAt(i) ?: continue
                        if (child.visibility != View.VISIBLE) child.visibility = View.VISIBLE
                        val col = i % cols
                        val row = i / cols
                        val cx = col * (tileW + gapPx)
                        val cy = row * (tileH + gapPx)
                        child.layout(cx, cy, cx + tileW, cy + tileH)
                        applyRoundedOutline(child, sbsRadiusPx)
                        applyCenterCropRecursive(child)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && child.foreground is ExtraPhotosBadgeDrawable) {
                            child.foreground = null
                        }
                    }
                    return@hook null
                }

                val maxHorizontal = activeConfig?.getMomentsMaxHorizontalPhotos() ?: MAX_HORIZONTAL_PHOTOS
                val visCount = minOf(total, maxHorizontal)
                val gapPx = (5f * dp).toInt()
                val (tileW, tileH) = computeCompactHorizontalTileSize(availW, visCount, gapPx, dp)
                val extraCount = (total - maxHorizontal).coerceAtLeast(0)

                var curX = 0
                for (i in 0 until total) {
                    val child = vg.getChildAt(i) ?: continue
                    if (i < visCount) {
                        if (child.visibility != View.VISIBLE) child.visibility = View.VISIBLE
                        child.layout(curX, 0, curX + tileW, tileH)
                        applyRoundedOutline(child, radiusPx)
                        applyCenterCropRecursive(child)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            if (i == maxHorizontal - 1 && extraCount > 0) {
                                val existing = child.foreground as? ExtraPhotosBadgeDrawable
                                if (existing == null || existing.extra != extraCount) {
                                    child.foreground = ExtraPhotosBadgeDrawable(extraCount, radiusPx, dp)
                                }
                            } else if (child.foreground is ExtraPhotosBadgeDrawable) {
                                child.foreground = null
                            }
                        }
                        curX += tileW + gapPx
                    } else {
                        if (child.visibility != View.GONE) child.visibility = View.GONE
                        child.layout(0, 0, 0, 0)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && child.foreground is ExtraPhotosBadgeDrawable) {
                            child.foreground = null
                        }
                    }
                }
                null
            }
            DxLog.i(TAG, "Hooked Moments horizontal <=5 photo strip on ${gridCls.name}")
        } catch (t: Throwable) {
            DxLog.w(TAG, "Failed hooking multi-photo grid ${gridCls.name}: ${t.message}")
        }
    }

    private data class SideBySideGridSpec(
        val cols: Int,
        val tileW: Int,
        val tileH: Int,
        val gapPx: Int
    )

    private fun computeSideBySideGridSpec(
        availW: Int,
        total: Int,
        isRightColumn: Boolean,
        dp: Float
    ): SideBySideGridSpec {
        val gapPx = (4f * dp).toInt().coerceAtLeast(2)
        val cols = when {
            total <= 1 -> 1
            total == 2 || total == 4 -> 2
            else -> 3
        }
        return if (total <= 1) {
            if (isRightColumn) {
                val tw = availW.coerceAtLeast((80f * dp).toInt())
                val th = (tw * 0.80f).toInt().coerceIn((88f * dp).toInt(), (152f * dp).toInt())
                SideBySideGridSpec(1, tw, th, gapPx)
            } else {
                val tw = minOf(availW, (168f * dp).toInt()).coerceAtLeast((80f * dp).toInt())
                val th = (tw * 0.78f).toInt().coerceIn((82f * dp).toInt(), (138f * dp).toInt())
                SideBySideGridSpec(1, tw, th, gapPx)
            }
        } else {
            val gridW = if (isRightColumn) availW else minOf(availW, (256f * dp).toInt())
            val tile = ((gridW - gapPx * (cols - 1)) / cols).coerceAtLeast((36f * dp).toInt())
            SideBySideGridSpec(cols, tile, tile, gapPx)
        }
    }

    private fun computeCompactHorizontalTileSize(availW: Int, visCount: Int, gapPx: Int, dp: Float): Pair<Int, Int> {
        return when (visCount) {
            1 -> (134f * dp).toInt().coerceAtMost(availW) to (78f * dp).toInt()
            2 -> ((availW - gapPx) / 2).coerceAtLeast((56f * dp).toInt()) to (74f * dp).toInt()
            3 -> ((availW - gapPx * 2) / 3).coerceAtLeast((52f * dp).toInt()) to (68f * dp).toInt()
            else -> ((availW - gapPx * (visCount - 1)) / visCount).coerceAtLeast((42f * dp).toInt()) to (58f * dp).toInt()
        }
    }

    private fun applyRoundedCornersToPhotoChildren(vg: ViewGroup, radiusPx: Float) {
        for (i in 0 until vg.childCount) {
            val c = vg.getChildAt(i) ?: continue
            applyRoundedOutline(c, radiusPx)
            applyCenterCropRecursive(c)
        }
    }

    private fun applyCenterCropRecursive(v: View) {
        if (v is ImageView) {
            if (v.scaleType != ImageView.ScaleType.CENTER_CROP) {
                v.scaleType = ImageView.ScaleType.CENTER_CROP
            }
        } else if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                applyCenterCropRecursive(v.getChildAt(i) ?: continue)
            }
        }
    }

    private fun readPostMetrics(
        itemView: ViewGroup,
        ref: ItemReflector,
        commentContainer: ViewGroup?,
        preloadedData: Any? = null
    ): PostMetrics {
        var snsInfoObj: Any? = null

        val data = preloadedData ?: invokeSafe(ref.getData, itemView)
        if (data != null) {
            snsInfoObj = unwrapImproveSnsInfo(data)
        }

        if (snsInfoObj == null && commentContainer != null) {
            val inter = findInteractionLayout(commentContainer)
            if (inter != null) {
                try {
                    val m = interactionGetSnsInfoMethod
                        ?: inter.javaClass.getMethod("getSnsInfo").also { interactionGetSnsInfoMethod = it }
                    snsInfoObj = m.invoke(inter)
                } catch (_: Throwable) {
                }
            }
        }

        if (snsInfoObj != null) {
            val rawSnsInfo = extractRawSnsInfo(snsInfoObj)
            val talker = readStringMethodOrField(rawSnsInfo ?: snsInfoObj, "getUserName", "field_userName")
            val localId = readIntFieldAny(rawSnsInfo ?: snsInfoObj, "localid")
            val snsLocalIdStr = readStringMethodOrField(rawSnsInfo, "getLocalid", "").ifEmpty {
                if (localId > 0) "sns_table_$localId" else ""
            }
            val snsObj = extractSnsObject(snsInfoObj)
            val objId = if (snsObj != null) readLongField(snsObj, "Id") else 0L
            val fieldSnsId = readLongFieldAny(rawSnsInfo ?: snsInfoObj, "field_snsId")
            val resolvedSnsId = if (objId != 0L) objId else fieldSnsId
            if (snsObj != null) {
                val likeFlag = readIntField(snsObj, "LikeFlag")
                val likeListSz = (readObjField(snsObj, "LikeUserList") as? Collection<*>)?.size ?: 0
                val likeCount = maxOf(readIntField(snsObj, "LikeCount"), likeListSz)
                val cmtListSz = (readObjField(snsObj, "CommentUserList") as? Collection<*>)?.size ?: 0
                val cmtCount = maxOf(readIntField(snsObj, "CommentCount"), cmtListSz)
                return PostMetrics(
                    postKey = if (resolvedSnsId != 0L) resolvedSnsId.toString() else System.identityHashCode(snsInfoObj).toString(),
                    talker = talker,
                    localId = localId,
                    snsLocalIdStr = snsLocalIdStr,
                    snsId = resolvedSnsId,
                    liked = likeFlag == 1,
                    likeCount = likeCount.coerceAtLeast(0),
                    commentCount = cmtCount.coerceAtLeast(0)
                )
            }
            return PostMetrics(
                postKey = if (resolvedSnsId != 0L) resolvedSnsId.toString() else System.identityHashCode(snsInfoObj).toString(),
                talker = talker,
                localId = localId,
                snsLocalIdStr = snsLocalIdStr,
                snsId = resolvedSnsId,
                liked = false,
                likeCount = 0,
                commentCount = 0
            )
        }
        return PostMetrics(
            postKey = System.identityHashCode(itemView).toString(),
            talker = "",
            localId = 0,
            snsLocalIdStr = "",
            snsId = 0L,
            liked = false,
            likeCount = 0,
            commentCount = 0
        )
    }

    private fun findInteractionLayout(vg: ViewGroup): View? {
        if (vg.javaClass.name.endsWith("ImproveInteractionLayout")) return vg
        for (i in 0 until vg.childCount) {
            val c = vg.getChildAt(i) ?: continue
            if (c.javaClass.name.endsWith("ImproveInteractionLayout")) return c
            if (c is ViewGroup) findInteractionLayout(c)?.let { return it }
        }
        return null
    }

    private fun unwrapImproveSnsInfo(data: Any): Any? {
        if (findSnsObjectMethod(data.javaClass) != null) return data
        val cached = dataGetSnsInfoField
        if (cached != null && cached.declaringClass.isInstance(data)) {
            return try { cached.get(data) } catch (_: Throwable) { null }
        }
        for (f in data.javaClass.declaredFields) {
            if (f.type.isPrimitive || f.type == String::class.java) continue
            try {
                f.isAccessible = true
                val v = f.get(data) ?: continue
                if (findSnsObjectMethod(v.javaClass) != null) {
                    dataGetSnsInfoField = f
                    return v
                }
            } catch (_: Throwable) {
            }
        }
        return null
    }

    private fun findSnsObjectMethod(cls: Class<*>): Method? {
        val cached = snsInfoToSnsObjectMethod
        if (cached != null && cached.declaringClass.isAssignableFrom(cls)) return cached
        var cur: Class<*>? = cls
        while (cur != null && cur != Object::class.java) {
            for (m in cur.declaredMethods) {
                if (m.parameterCount == 0 && m.returnType.name.endsWith(".SnsObject")) {
                    m.isAccessible = true
                    snsInfoToSnsObjectMethod = m
                    return m
                }
            }
            cur = cur.superclass
        }
        return null
    }

    private fun extractSnsObject(snsInfo: Any): Any? {
        val m = findSnsObjectMethod(snsInfo.javaClass) ?: return null
        return try { m.invoke(snsInfo) } catch (_: Throwable) { null }
    }

    private fun extractRawSnsInfo(obj: Any): Any? {
        if (obj.javaClass.name == "com.tencent.mm.plugin.sns.storage.SnsInfo") return obj
        val cached = improveToSnsInfoMethod
        if (cached != null && cached.declaringClass.isAssignableFrom(obj.javaClass)) {
            return try { cached.invoke(obj) } catch (_: Throwable) { null }
        }
        var cur: Class<*>? = obj.javaClass
        while (cur != null && cur != Object::class.java) {
            for (m in cur.declaredMethods) {
                if (m.parameterCount == 0 && m.returnType.name == "com.tencent.mm.plugin.sns.storage.SnsInfo") {
                    m.isAccessible = true
                    improveToSnsInfoMethod = m
                    return try { m.invoke(obj) } catch (_: Throwable) { null }
                }
            }
            cur = cur.superclass
        }
        return null
    }

    private fun readStringMethodOrField(obj: Any?, methodName: String, fieldName: String): String {
        if (obj == null) return ""
        if (methodName.isNotEmpty()) {
            try {
                val m = findNoArgMethod(obj.javaClass, methodName)
                val v = m?.invoke(obj) as? String
                if (!v.isNullOrEmpty()) return v
            } catch (_: Throwable) {
            }
        }
        if (fieldName.isNotEmpty()) {
            var cur: Class<*>? = obj.javaClass
            while (cur != null && cur != Object::class.java) {
                try {
                    val f = cur.getDeclaredField(fieldName).apply { isAccessible = true }
                    val v = f.get(obj) as? String
                    if (!v.isNullOrEmpty()) return v
                } catch (_: Throwable) {
                }
                cur = cur.superclass
            }
        }
        return ""
    }

    private fun readIntFieldAny(obj: Any?, name: String): Int {
        if (obj == null) return 0
        var cur: Class<*>? = obj.javaClass
        while (cur != null && cur != Object::class.java) {
            try {
                val f = cur.getDeclaredField(name).apply { isAccessible = true }
                return f.getInt(obj)
            } catch (_: Throwable) {
            }
            cur = cur.superclass
        }
        return 0
    }

    private fun readLongFieldAny(obj: Any?, name: String): Long {
        if (obj == null) return 0L
        var cur: Class<*>? = obj.javaClass
        while (cur != null && cur != Object::class.java) {
            try {
                val f = cur.getDeclaredField(name).apply { isAccessible = true }
                return f.getLong(obj)
            } catch (_: Throwable) {
            }
            cur = cur.superclass
        }
        return 0L
    }

    private fun readIntField(obj: Any, name: String): Int =
        try { obj.javaClass.getField(name).getInt(obj) } catch (_: Throwable) { 0 }

    private fun readLongField(obj: Any, name: String): Long =
        try { obj.javaClass.getField(name).getLong(obj) } catch (_: Throwable) { 0L }

    private fun readObjField(obj: Any, name: String): Any? =
        try { obj.javaClass.getField(name).get(obj) } catch (_: Throwable) { null }

    private fun triggerNativeMomentsAction(state: CardHolderState, action: AutoAction) {
        val trigger = state.nativeCommentImageRef?.get() ?: return

        dismissInteractionWindowNow()

        pendingAction = action
        pendingActionAtMs = SystemClock.uptimeMillis()
        lastInteractionContentViewRef = null

        val prevLiked = state.currentLiked
        val prevCount = state.currentLikeCount
        if (action == AutoAction.LIKE && state.currentPostKey.isNotEmpty()) {
            val nextLiked = !prevLiked
            val nextCount = (prevCount + if (nextLiked) 1 else -1).coerceAtLeast(0)
            optimisticLikeOverride[state.currentPostKey] = nextLiked to nextCount
            state.currentLiked = nextLiked
            state.currentLikeCount = nextCount
            state.heartDrawable.liked = nextLiked
            state.heartDrawable.invalidateSelf()
            state.likeCountTv.text = if (nextCount > 0) nextCount.toString() else ""
            state.likeCountTv.visibility = if (nextCount > 0) View.VISIBLE else View.GONE
            if (nextLiked) state.likeCountTv.setTextColor(0xFFFF4D4F.toInt())
            val keyCopy = state.currentPostKey
            mainHandler.postDelayed({ optimisticLikeOverride.remove(keyCopy) }, 4000L)
        }

        try {
            trigger.performClick()
        } catch (t: Throwable) {
            DxLog.w(TAG, "trigger.performClick failed: ${t.message}")
            pendingAction = AutoAction.NONE
            return
        }

        val consumedDirect = consumeCapturedInteractionPopup(action)
        if (consumedDirect) {
            pendingAction = AutoAction.NONE
            lastActionConsumedAtMs = SystemClock.uptimeMillis()
            dismissInteractionWindowNow()
            mainHandler.post { dismissInteractionWindowNow() }
            mainHandler.postDelayed({ dismissInteractionWindowNow() }, 60L)
            mainHandler.postDelayed({ dismissInteractionWindowNow() }, 220L)
            if (action == AutoAction.COMMENT) {
                val ctx = trigger.context
                ensureCommentFooterStyledForContext(ctx, forceScan = true)
                mainHandler.post { ensureCommentFooterStyledForContext(ctx, forceScan = true) }
                mainHandler.postDelayed({ ensureCommentFooterStyledForContext(ctx, forceScan = true) }, 60L)
                mainHandler.postDelayed({ ensureCommentFooterStyledForContext(ctx, forceScan = true) }, 180L)
                mainHandler.postDelayed({ ensureCommentFooterStyledForContext(ctx, forceScan = true) }, 380L)
            }
            return
        }

        tryConsumePendingPopupAction()
        val delays = longArrayOf(0L, 16L, 45L, 100L)
        for (d in delays) {
            mainHandler.postDelayed({ tryConsumePendingPopupAction() }, d)
        }
        if (action == AutoAction.COMMENT) {
            val ctx = trigger.context
            for (d in longArrayOf(30L, 100L, 240L, 420L)) {
                mainHandler.postDelayed({ ensureCommentFooterStyledForContext(ctx, forceScan = true) }, d)
            }
        }
    }

    private fun consumeCapturedInteractionPopup(act: AutoAction): Boolean {
        val cv = (lastInteractionContentViewRef?.get() as? ViewGroup)
            ?: (getInteractionPopupWindow()?.contentView as? ViewGroup)
            ?: return false
        suppressViewInvisible(cv)
        getInteractionClipWrapper()?.let { suppressViewInvisible(it) }
        val target = findClickableActionButtonRecursive(cv, act) ?: return false
        try {
            target.performClick()
            clearAnimationsRecursive(cv)
            suppressViewInvisible(cv)
            getInteractionClipWrapper()?.let {
                clearAnimationsRecursive(it)
                suppressViewInvisible(it)
            }
            return true
        } catch (t: Throwable) {
            DxLog.w(TAG, "consumeCapturedInteractionPopup click failed: ${t.message}")
            return false
        }
    }

    private fun findClickableActionButtonRecursive(root: ViewGroup, act: AutoAction): View? {
        val wantLike = (act == AutoAction.LIKE)
        var matchedTv: TextView? = null
        fun walk(v: View, depth: Int) {
            if (matchedTv != null || depth > 6) return
            if (v is TextView) {
                val txt = v.text?.toString()?.trim().orEmpty()
                val desc = v.contentDescription?.toString()?.trim().orEmpty()
                val isLike = txt == "赞" || txt == "取消" || txt.equals("Like", true) || txt.equals("Cancel", true) ||
                    desc == "赞" || desc == "取消"
                val isCmt = txt == "评论" || txt.equals("Comment", true) || desc == "评论"
                if ((wantLike && isLike) || (!wantLike && isCmt)) {
                    matchedTv = v
                    return
                }
            } else if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    walk(v.getChildAt(i) ?: continue, depth + 1)
                }
            }
        }
        walk(root, 0)
        val tv = matchedTv ?: return null

        var cur: View? = tv
        var hops = 0
        while (cur != null && cur !== root && hops++ < 5) {
            if (cur.hasOnClickListeners() && cur.isEnabled) {
                return cur
            }
            cur = cur.parent as? View
        }
        return (tv.parent as? View)?.takeIf { it !== root && it.isEnabled } ?: tv
    }

    fun onActionPopupVisible(menuVg: ViewGroup): Boolean {
        val now = SystemClock.uptimeMillis()
        val act = pendingAction
        if (act != AutoAction.NONE) {
            if (now - pendingActionAtMs > 1200L) {
                pendingAction = AutoAction.NONE
            } else if (dispatchAutoClickOnPopup(menuVg, act)) {
                return true
            }
        }

        if (isEnabled() || now - lastActionConsumedAtMs <= 800L) {
            hidePopupContainerSilently(menuVg)
            dismissInteractionWindowNow()
            return true
        }
        return false
    }

    private fun hidePopupContainerSilently(vg: ViewGroup) {
        val dm = vg.resources.displayMetrics
        val maxW = (dm.widthPixels * 0.85f).toInt()
        val maxH = (128f * dm.density).toInt()

        val vw = if (vg.width > 0) vg.width else vg.measuredWidth
        val vh = if (vg.height > 0) vg.height else vg.measuredHeight
        if (vg === vg.rootView || (vw > maxW && vh > maxH) || vh > maxH) {
            return
        }
        val target = findSmallPopupWrapper(vg)
        val tw = if (target.width > 0) target.width else target.measuredWidth
        val th = if (target.height > 0) target.height else target.measuredHeight
        if (target !== vg.rootView && th <= maxH && tw <= maxW) {
            clearAnimationsRecursive(target)
            suppressViewInvisible(target)
            target.translationX = -10000f
        }
        clearAnimationsRecursive(vg)
        suppressViewInvisible(vg)
        vg.translationX = -10000f
    }

    private fun findSmallPopupWrapper(vg: ViewGroup): ViewGroup {
        val dm = vg.resources.displayMetrics
        val maxW = (dm.widthPixels * 0.78f).toInt()
        val maxH = (96f * dm.density).toInt()
        var cur: ViewGroup = vg
        var hops = 0
        while (hops < 3) {
            val p = cur.parent as? ViewGroup ?: break
            if (p === vg.rootView) break
            val pw = if (p.width > 0) p.width else p.measuredWidth
            val ph = if (p.height > 0) p.height else p.measuredHeight
            if (pw > 0 && ph > 0 && pw <= maxW && ph <= maxH) {
                cur = p
                hops++
            } else {
                break
            }
        }
        return cur
    }

    private fun tryConsumePendingPopupAction() {
        val act = pendingAction
        if (act == AutoAction.NONE) return
        if (SystemClock.uptimeMillis() - pendingActionAtMs > 1200L) {
            pendingAction = AutoAction.NONE
            return
        }
        val roots = getWindowManagerRootViews()
        for (i in roots.indices.reversed()) {
            val root = roots[i] as? ViewGroup ?: continue
            if (findAndClickPopupAction(root, act, depth = 0)) {
                return
            }
        }
    }

    private fun findAndClickPopupAction(vg: ViewGroup, act: AutoAction, depth: Int): Boolean {
        if (depth > 8) return false
        val dm = vg.resources.displayMetrics
        val maxPopupW = (dm.widthPixels * 0.82f).toInt()
        val maxPopupH = (116f * dm.density).toInt()
        val vw = if (vg.width > 0) vg.width else vg.measuredWidth
        val vh = if (vg.height > 0) vg.height else vg.measuredHeight
        val isSmallPopupContainer = vg !== vg.rootView && vw in 1..maxPopupW && vh in 1..maxPopupH
        if (isSmallPopupContainer && dispatchAutoClickOnPopup(vg, act)) return true
        for (i in 0 until vg.childCount) {
            val c = vg.getChildAt(i) as? ViewGroup ?: continue
            if (findAndClickPopupAction(c, act, depth + 1)) return true
        }
        return false
    }

    private fun dispatchAutoClickOnPopup(vg: ViewGroup, act: AutoAction): Boolean {
        val target = findClickableActionButtonRecursive(vg, act) ?: return false

        val wrapper = findSmallPopupWrapper(vg)
        hidePopupContainerSilently(vg)
        pendingAction = AutoAction.NONE
        lastActionConsumedAtMs = SystemClock.uptimeMillis()
        try {
            target.performClick()
            clearAnimationsRecursive(vg)
            dismissInteractionWindowNow()
            mainHandler.post { dismissInteractionWindowNow() }
            mainHandler.postDelayed({ dismissInteractionWindowNow() }, 80L)
            mainHandler.postDelayed({ dismissInteractionWindowNow() }, 240L)
        } catch (_: Throwable) {
        }

        mainHandler.postDelayed({
            try {
                if (!isEnabled() && SystemClock.uptimeMillis() - lastActionConsumedAtMs >= 550L) {
                    restoreViewVisible(vg)
                    restoreViewVisible(wrapper)
                }
            } catch (_: Throwable) {
            }
        }, 620L)
        return true
    }

    private fun findDirectOrChildLabel(v: View): String? {
        if (v is TextView) {
            val t = v.text?.toString()?.trim()
            if (!t.isNullOrEmpty()) return t
        }
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                val c = v.getChildAt(i)
                if (c is TextView) {
                    val t = c.text?.toString()?.trim()
                    if (!t.isNullOrEmpty()) return t
                }
            }
        }
        return null
    }

    private fun getWindowManagerRootViews(): List<View> {
        return try {
            val wmgCls = Class.forName("android.view.WindowManagerGlobal")
            val inst = wmgCls.getMethod("getInstance").invoke(null) ?: return emptyList()
            val f = wmgCls.getDeclaredField("mViews").apply { isAccessible = true }
            val list = f.get(inst) as? List<*> ?: return emptyList()
            list.filterIsInstance<View>()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    internal fun readCardAuthorNick(view: View): String? {
        val state = view.getTag(TAG_KEY_CARD_STATE) as? CardHolderState ?: return null
        val mirrored = state.dxNickTv.text?.toString()?.trim()
        if (!mirrored.isNullOrEmpty()) return mirrored
        return state.nativeNickRef?.get()?.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun styleCommentBlockInsideCard(commentContainer: ViewGroup, isNight: Boolean, dp: Float) {
        val textColor = if (isNight) 0xFFDADEE6.toInt() else 0xFF3A3F4A.toInt()
        val hairline = if (isNight) 0x1EFFFFFF else 0x14000000
        fun walk(v: View, d: Int) {
            if (d > 7) return
            if (v is TextView) {
                if (v.currentTextColor != textColor) v.setTextColor(textColor)
                return
            }
            if (v is ImageView) {
                if (v.width <= (20 * dp).toInt() && v.height <= (20 * dp).toInt()) {
                    tintWeOrStdIcon(v, textColor)
                }
                return
            }
            if (v is ViewGroup) {
                if (v.background != null) v.background = null
                for (i in 0 until v.childCount) {
                    walk(v.getChildAt(i) ?: continue, d + 1)
                }
            } else if (v.height <= (2 * dp).toInt()) {
                val bg = v.background as? android.graphics.drawable.ColorDrawable
                if (bg == null || bg.color != hairline) {
                    v.setBackgroundColor(hairline)
                }
            }
        }
        walk(commentContainer, 0)
    }

    private fun clearNestedNativeBackgrounds(
        itemView: ViewGroup,
        state: CardHolderState,
        commentContainer: ViewGroup?
    ) {
        for (i in 0 until itemView.childCount) {
            val c = itemView.getChildAt(i) ?: continue
            if (c === state.headerRow || c === state.footerBar || isProtectedCommentFooterView(c)) continue
            if (c is ViewGroup && c !== commentContainer) {
                if (c.background != null && c.background !is MomentsCardDrawable) {
                    c.background = null
                }
            }
        }
    }

    private fun hasVisibleChildText(vg: ViewGroup): Boolean {
        for (i in 0 until vg.childCount) {
            val c = vg.getChildAt(i) ?: continue
            if (c.visibility != View.VISIBLE) continue
            if (c is TextView && !c.text.isNullOrBlank()) return true
            if (c is ViewGroup && hasVisibleChildText(c)) return true
        }
        return false
    }

    private fun resolveCardFillColor(isNight: Boolean, scheme: MaterialMonetScheme?): Int {
        val opacityPct = activeConfig?.getMomentsCardOpacityPct() ?: 88
        val alpha = ((opacityPct.coerceIn(0, 100) * 255) / 100).coerceIn(0, 255)
        val base = when {
            scheme != null -> scheme.cardSurface and 0x00FFFFFF
            isNight -> 0x1C1C1E
            else -> 0xFFFFFF
        }
        return (alpha shl 24) or base
    }

    private val momentsAvatarOutlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            val w = view.width
            val h = view.height
            if (w <= 0 || h <= 0) return
            val pct = (activeConfig?.getGlobalAvatarRadiusPct() ?: 50).coerceIn(0, 50)
            val s = minOf(w, h)
            val l = (w - s) / 2
            val t = (h - s) / 2
            outline.setRoundRect(l, t, l + s, t + s, s * (pct / 100f))
        }
    }

    private fun applyLiveAvatarClip(iv: ImageView) {
        val pct = (activeConfig?.getGlobalAvatarRadiusPct() ?: 50).coerceIn(0, 50)
        if (iv is ClippedAvatarImageView) {
            iv.setAvatarRadiusPct(pct)
            return
        }
        if (iv.scaleType != ImageView.ScaleType.CENTER_CROP) {
            iv.scaleType = ImageView.ScaleType.CENTER_CROP
        }
        if (iv.outlineProvider !== momentsAvatarOutlineProvider) {
            iv.outlineProvider = momentsAvatarOutlineProvider
        }
        if (!iv.clipToOutline) {
            iv.clipToOutline = true
        }
        val sig = (pct shl 20) xor (iv.width shl 10) xor iv.height xor (System.identityHashCode(iv.drawable) and 0x3FF)
        if (iv.getTag(TAG_KEY_AVATAR_CLIP_SIG) != sig) {
            iv.setTag(TAG_KEY_AVATAR_CLIP_SIG, sig)
            iv.invalidateOutline()
        }
    }

    private fun clipCardAvatarsRecursive(
        node: View,
        skipDxAvatar: View,
        skipMediaContainer: View?,
        depth: Int
    ) {
        if (depth > 5 || node === skipDxAvatar || node === skipMediaContainer) return
        if (node is ImageView) {
            val cn = node.javaClass.name
            if (cn.contains("Avatar", ignoreCase = true) ||
                node.contentDescription?.toString()?.contains("头像") == true
            ) {
                applyLiveAvatarClip(node)
            }
            return
        }
        if (node is ViewGroup) {
            for (i in 0 until node.childCount) {
                val c = node.getChildAt(i) ?: continue
                clipCardAvatarsRecursive(c, skipDxAvatar, skipMediaContainer, depth + 1)
            }
        }
    }

    private fun applyCircularOutline(v: View) {
        if (v is ImageView) {
            applyLiveAvatarClip(v)
            return
        }
        if (v.getTag(TAG_KEY_PHOTO_OUTLINE) == "circle") return
        v.outlineProvider = momentsAvatarOutlineProvider
        v.clipToOutline = true
        v.setTag(TAG_KEY_PHOTO_OUTLINE, "circle")
    }

    private fun applyRoundedOutline(v: View, radiusPx: Float) {
        val key = radiusPx.toInt()
        if (v.getTag(TAG_KEY_PHOTO_OUTLINE) == key) return
        v.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
            }
        }
        v.clipToOutline = true
        v.setTag(TAG_KEY_PHOTO_OUTLINE, key)
    }

    private fun tintWeOrStdIcon(iv: ImageView, color: Int) {
        try {
            if (iv.javaClass.name.endsWith("WeImageView")) {
                iv.javaClass.getMethod("setIconColor", Int::class.javaPrimitiveType).invoke(iv, color)
                return
            }
        } catch (_: Throwable) {
        }
        try {
            iv.setColorFilter(color)
        } catch (_: Throwable) {
        }
    }

    private fun invokeSafe(m: Method?, target: Any): Any? {
        if (m == null) return null
        return try { m.invoke(target) } catch (_: Throwable) { null }
    }

    private class ClippedAvatarImageView(
        context: Context,
        initialRadiusPct: Int
    ) : ImageView(context) {
        var currentRadiusPct: Int = initialRadiusPct.coerceIn(0, 50)
            private set
        private val clipPath = Path()
        private val clipRect = RectF()
        private var pathW = 0
        private var pathH = 0
        private var pathPct = -1

        init {
            scaleType = ScaleType.CENTER_CROP
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    val w = view.width
                    val h = view.height
                    if (w <= 0 || h <= 0) return
                    val s = minOf(w, h)
                    val l = (w - s) / 2
                    val t = (h - s) / 2
                    outline.setRoundRect(l, t, l + s, t + s, s * (currentRadiusPct / 100f))
                }
            }
            clipToOutline = true
        }

        fun setAvatarRadiusPct(pct: Int) {
            val clamped = pct.coerceIn(0, 50)
            if (currentRadiusPct != clamped) {
                currentRadiusPct = clamped
                pathPct = -1
                if (!clipToOutline) clipToOutline = true
                invalidateOutline()
                invalidate()
            } else if (!clipToOutline) {
                clipToOutline = true
                invalidateOutline()
            }
        }

        override fun setImageDrawable(drawable: Drawable?) {
            if (scaleType != ScaleType.CENTER_CROP) scaleType = ScaleType.CENTER_CROP
            super.setImageDrawable(drawable)
            if (!clipToOutline) clipToOutline = true
            invalidateOutline()
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            rebuildClipPath(w, h)
            invalidateOutline()
        }

        private fun rebuildClipPath(w: Int, h: Int) {
            if (w <= 0 || h <= 0) return
            if (pathW == w && pathH == h && pathPct == currentRadiusPct) return
            pathW = w
            pathH = h
            pathPct = currentRadiusPct
            val s = minOf(w, h).toFloat()
            val l = (w - s) * 0.5f
            val t = (h - s) * 0.5f
            val r = s * (currentRadiusPct / 100f)
            clipPath.reset()
            clipRect.set(l, t, l + s, t + s)
            if (currentRadiusPct >= 50) {
                clipPath.addOval(clipRect, Path.Direction.CW)
            } else if (currentRadiusPct > 0) {
                clipPath.addRoundRect(clipRect, r, r, Path.Direction.CW)
            } else {
                clipPath.addRect(clipRect, Path.Direction.CW)
            }
        }

        override fun onDraw(canvas: Canvas) {
            val w = width
            val h = height
            if (w > 0 && h > 0 && currentRadiusPct > 0) {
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

    private class SnsCommentFooterDrawable(
        val fillColor: Int,
        val borderColor: Int,
        val borderWidthPx: Float
    ) : Drawable() {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = fillColor
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = borderColor
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.isEmpty) return
            canvas.drawRect(b, fillPaint)
            if (borderWidthPx > 0.1f) {
                canvas.drawRect(
                    b.left.toFloat(),
                    b.top.toFloat(),
                    b.right.toFloat(),
                    b.top + borderWidthPx,
                    borderPaint
                )
            }
        }

        override fun setAlpha(alpha: Int) { fillPaint.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { fillPaint.colorFilter = cf }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.OPAQUE
    }

    private class SnsCommentInputPillDrawable(
        val fillColor: Int,
        val strokeColor: Int,
        private val radiusPx: Float,
        private val strokeWidthPx: Float
    ) : Drawable() {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = fillColor
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = strokeColor
            strokeWidth = strokeWidthPx
        }
        private val rect = RectF()

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.isEmpty) return
            val inset = strokeWidthPx * 0.5f
            rect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset)
            if (rect.width() <= 0f || rect.height() <= 0f) return
            val r = minOf(radiusPx, rect.height() * 0.5f)
            canvas.drawRoundRect(rect, r, r, fillPaint)
            if (strokeWidthPx > 0.1f) {
                canvas.drawRoundRect(rect, r, r, strokePaint)
            }
        }

        override fun setAlpha(alpha: Int) { fillPaint.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { fillPaint.colorFilter = cf }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private class MomentsCardDrawable(
        val fillColor: Int,
        val strokeColor: Int,
        val radiusPx: Float,
        private val insetHPx: Int,
        private val insetVPx: Int,
        private val strokeWidthPx: Float
    ) : Drawable() {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = fillColor
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = strokeColor
            strokeWidth = strokeWidthPx
        }
        private val rect = RectF()

        override fun draw(canvas: Canvas) {
            val b: Rect = bounds
            rect.set(
                (b.left + insetHPx).toFloat(),
                (b.top + insetVPx).toFloat(),
                (b.right - insetHPx).toFloat(),
                (b.bottom - insetVPx).toFloat()
            )
            if (rect.width() <= 0f || rect.height() <= 0f) return
            canvas.drawRoundRect(rect, radiusPx, radiusPx, fillPaint)
            canvas.drawRoundRect(rect, radiusPx, radiusPx, strokePaint)
        }

        override fun setAlpha(alpha: Int) { fillPaint.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { fillPaint.colorFilter = cf }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private class HeartIconDrawable(
        var strokeColor: Int,
        private val dp: Float
    ) : Drawable() {
        var liked: Boolean = false
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 1.85f * dp
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val path = Path()
        private val rect = RectF()

        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 0f || h <= 0f) return
            val s = minOf(w, h)
            val color = if (liked) 0xFFFF4D4F.toInt() else strokeColor
            val glyph = if (liked) DotLineGlyph.HEART_FILL else DotLineGlyph.HEART
            DotLineIcons.draw(
                canvas, glyph, bounds.left + w * 0.5f, bounds.top + h * 0.5f, s,
                color, paint, fillPaint, path, rect, strokeScale = 1.0f
            )
        }

        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { paint.colorFilter = cf }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private class CommentIconDrawable(
        var strokeColor: Int,
        private val dp: Float
    ) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.85f * dp
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val path = Path()
        private val rect = RectF()

        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 0f || h <= 0f) return
            val s = minOf(w, h)
            DotLineIcons.draw(
                canvas, DotLineGlyph.COMMENT, bounds.left + w * 0.5f, bounds.top + h * 0.5f, s,
                strokeColor, paint, fillPaint, path, rect, strokeScale = 1.0f
            )
        }

        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { paint.colorFilter = cf }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private class ExtraPhotosBadgeDrawable(
        val extra: Int,
        private val radiusPx: Float,
        private val dp: Float
    ) : Drawable() {
        private val scrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x7A000000.toInt()
            style = Paint.Style.FILL
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 14f * dp
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        private val rect = RectF()

        override fun draw(canvas: Canvas) {
            rect.set(bounds)
            canvas.drawRoundRect(rect, radiusPx, radiusPx, scrim)
            val fm = textPaint.fontMetrics
            val y = rect.centerY() - (fm.ascent + fm.descent) * 0.5f
            canvas.drawText("+$extra", rect.centerX(), y, textPaint)
        }

        override fun setAlpha(alpha: Int) { scrim.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { scrim.colorFilter = cf }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private class MomentsNotifyBellView(context: Context) : View(context) {
        private val dp = resources.displayMetrics.density
        private var fgColor: Int = 0xFF14161A.toInt()
        private var isNight: Boolean = false
        private var unreadCount: Int = 0

        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 1.85f * dp
            color = fgColor
        }
        private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = 0xFFEF4444.toInt()
        }
        private val badgeRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * dp
            color = Color.WHITE
        }
        private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.5f * dp
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        private val bellPath = Path()
        private val rectF = RectF()

        init {
            isClickable = true
            isFocusable = true
        }

        fun updateStyle(color: Int, night: Boolean) {
            if (fgColor == color && isNight == night) return
            fgColor = color
            isNight = night
            strokePaint.color = color
            badgeRingPaint.color = if (night) 0xFF12151B.toInt() else Color.WHITE
            invalidate()
        }

        fun updateUnread(count: Int) {
            val c = count.coerceAtLeast(0)
            if (unreadCount != c) {
                unreadCount = c
                invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val cx = w * 0.5f
            val cy = h * 0.5f

            DotLineIcons.draw(
                canvas, DotLineGlyph.BELL, cx, cy, 21f * dp, fgColor,
                strokePaint, badgeBgPaint.let { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL } },
                bellPath, rectF, strokeScale = 1.0f
            )

            if (unreadCount > 0) {
                val label = if (unreadCount > 99) "99+" else unreadCount.toString()
                val textW = badgeTextPaint.measureText(label)
                val pillH = 14.5f * dp
                val pillW = maxOf(pillH, textW + 7.5f * dp)
                val bx = (cx + 8.5f * dp).coerceAtMost(w - pillW * 0.5f - 1f * dp)
                val by = (cy - 7.5f * dp).coerceAtLeast(pillH * 0.5f + 1f * dp)
                rectF.set(bx - pillW * 0.5f, by - pillH * 0.5f, bx + pillW * 0.5f, by + pillH * 0.5f)
                val r = pillH * 0.5f
                canvas.drawRoundRect(rectF, r, r, badgeBgPaint)
                canvas.drawRoundRect(rectF, r, r, badgeRingPaint)
                val fm = badgeTextPaint.fontMetrics
                val ty = by - (fm.ascent + fm.descent) * 0.5f
                canvas.drawText(label, bx, ty, badgeTextPaint)
            }
        }
    }
}
