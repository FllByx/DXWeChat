package com.example.dx.feature.globalBg

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.CornerPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.provider.MediaStore
import android.view.ViewOutlineProvider
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.ColorStateListDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.NinePatchDrawable
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.os.SystemClock
import android.text.Spannable
import android.text.TextPaint
import android.text.style.CharacterStyle
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowInsetsController
import android.view.animation.PathInterpolator
import android.widget.Button
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.RelativeLayout
import android.widget.TextView
import android.widget.Toast
import java.io.FileOutputStream
import com.example.dx.anchor.ModuleAssetLoader
import com.example.dx.feature.BaseDxFeature
import com.example.dx.feature.FeatureContext
import com.example.dx.infra.ChatInputEffectsEngine
import com.example.dx.infra.DxConfig
import com.example.dx.infra.PrivacyBlurEngine
import com.example.dx.infra.TabPurifyEngine
import com.example.dx.feature.personal.MePersonalHubEngine
import com.example.dx.feature.personal.MePersonalHubView
import com.example.dx.infra.DxFontManager
import com.example.dx.infra.DxLog
import com.example.dx.ui.SettingsEntry
import java.io.File
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min

class GlobalBgFeature : BaseDxFeature() {
    override val key = "global_bg"
    override val displayName = "全局背景替换"
    override val description = "为微信首页、通讯录、发现、我、朋友圈及聊天页设置全局沉浸背景（内置默认插画，支持自定义图片热替换）"

    companion object {
        private const val TAG = "GlobalBg"
        private const val ASSET_PAPER_BASE = "backgrounds/paper_base.jpg"
        private const val CUSTOM_WALLPAPER_FILENAME = "custom_wallpaper.jpg"
        internal const val REQ_PICK_CUSTOM_WALLPAPER = 0x4458
        internal const val REQ_PICK_BUBBLE_FROM = 0x4459
        internal const val REQ_PICK_BUBBLE_TO = 0x445A
        internal const val REQ_PICK_CUSTOM_FONT = 0x445B
        private const val TAG_BG_LAYER = "dx_global_bg_layer"
        private const val TAG_FLOATING_NAV = "dx_floating_google_nav"
        private const val TAG_MONET_BANNER = "dx_home_monet_banner"
        private const val TAG_CONTACTS_SHORTCUT_BAR = "dx_contacts_shortcut_bar"
        private const val TAG_CHAT_EXIT_MASK = "dx_chat_exit_mask"
        private const val TAG_KEY_ORIG_TOP_MARGIN = 0x5A584258
        private const val TAG_KEY_ORIG_VIS = 0x5A584259
        private const val TAG_KEY_ORIG_BG = 0x5A584247
        private const val TAG_KEY_ORIG_TEXT = 0x5A584254
        private const val TAG_KEY_ORIG_ALPHA = 0x5A584246
        private const val TAG_KEY_ORIG_DRAWABLE = 0x5A584244
        private const val TAG_KEY_ICON_TINTED = 0x5A584249
        private const val TAG_KEY_ORIG_PADDING = 0x5A584245
        private const val TAG_KEY_PLUS_HIDDEN = 0x5A584248
        private const val TAG_KEY_SEARCH_SHIFTED = 0x5A584253
        private const val TAG_KEY_ORIG_DIVIDER = 0x5A584256
        private const val TAG_KEY_FLUTTER_MOD = 0x5A58424B
        private const val TAG_KEY_ORIG_PAINTS = 0x5A584250
        private const val TAG_KEY_WATCHED = 0x5A584257
        private const val TAG_KEY_LIST_REG = 0x5A58424C
        private const val TAG_KEY_BAR_REG = 0x5A584241
        private const val TAG_KEY_ALPHA_PAINTS = 0x5A58424D
        private const val TAG_KEY_AVATAR_MASK = 0x5A584252
        private const val TAG_KEY_AVATAR_RAD = 0x5A584253
        private const val TAG_KEY_ROW_STYLE_SIG = 0x5A58425A
        private const val TAG_KEY_LIST_META = 0x5A58425B
        private const val TAG_KEY_ORIG_BOTTOM_MARGIN = 0x5A58425C
        private const val TAG_KEY_ORIG_CLIP_STATE = 0x5A58425D
        private const val TAG_KEY_ORIG_TRANS_Z = 0x5A58425E
        private const val TAG_KEY_PEEK_LAYOUT_WATCH = 0x5A58425F
        private const val TAG_KEY_PEEK_EXPANDED = 0x5A584260
        private const val TAG_KEY_CHAT_OVERLAY_SHIFT = 0x5A584261
        private const val TAG_KEY_ORIG_SIZE = 0x5A584262

        @Volatile private var cachedCardOpacityPct: Int = 88
        @Volatile private var cachedDotLineStrokeLevel: Int = 1
        @Volatile private var cachedChatCardMarginXPct: Int = 6
        @Volatile private var cachedChatCardGapYPct: Int = 5
        @Volatile private var cachedChatCardRadiusMode: Int = 1
        @Volatile private var cachedPinnedStarEnabled: Boolean = true
        @Volatile private var cachedLeftHanded: Boolean = false
        @Volatile private var cachedUiScaleFactor: Float = 1.0f
        @Volatile private var lastConfigCacheSyncMs: Long = 0L
        @Volatile private var lastTouchUptimeMs: Long = 0L
        @Volatile private var lastPcBannerCaptureMs: Long = 0L
        @Volatile private var cachedStatusBarHeightPx: Int = -1
        private val clipLocBuf = IntArray(2)
        private val convLocBuf = IntArray(2)

        private val lastSysBarSyncByWindow: MutableMap<android.view.Window, Long> =
            Collections.synchronizedMap(WeakHashMap())
        private val preBlurredWallpaperCache: MutableMap<String, Bitmap> =
            Collections.synchronizedMap(object : LinkedHashMap<String, Bitmap>(4, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > 3
            })

        internal fun getOrBuildPreBlurredWallpaper(src: Bitmap, blurLevel: Int): Bitmap {
            if (src.isRecycled || blurLevel <= 0) return src
            val clamped = blurLevel.coerceIn(1, 100)
            val key = "${System.identityHashCode(src)}:${src.width}x${src.height}:$clamped"
            preBlurredWallpaperCache[key]?.let { if (!it.isRecycled) return it }

            return try {
                val scale = if (clamped >= 25) 4 else 2
                val sw = (src.width / scale).coerceIn(32, 540)
                val sh = (src.height / scale).coerceIn(32, 960)
                val down = Bitmap.createScaledBitmap(src, sw, sh, true)
                val work = if (down.config == Bitmap.Config.ARGB_8888 && down.isMutable) {
                    down
                } else {
                    val copy = down.copy(Bitmap.Config.ARGB_8888, true)
                    if (down !== src) down.recycle()
                    copy
                }
                val rDp = DxConfig.wallpaperBlurRadiusDp(clamped)
                val radius = ((rDp * 2.5f) / scale).toInt().coerceIn(1, 28)
                fastSeparableBoxBlur(work, radius, passes = 3)
                preBlurredWallpaperCache[key] = work
                work
            } catch (_: Throwable) {
                src
            }
        }

        internal fun fastSeparableBoxBlur(bmp: Bitmap, radius: Int, passes: Int = 3) {
            val w = bmp.width
            val h = bmp.height
            if (w <= 2 || h <= 2 || radius <= 0) return
            val r = radius.coerceAtMost((min(w, h) - 1) / 2).coerceAtLeast(1)
            val pixels = IntArray(w * h)
            val tmp = IntArray(w * h)
            bmp.getPixels(pixels, 0, w, 0, 0, w, h)
            val div = r * 2 + 1

            repeat(passes.coerceIn(1, 3)) {

                for (y in 0 until h) {
                    val rowOff = y * w
                    var rSum = 0
                    var gSum = 0
                    var bSum = 0
                    for (i in -r..r) {
                        val c = pixels[rowOff + i.coerceIn(0, w - 1)]
                        rSum += (c ushr 16) and 0xFF
                        gSum += (c ushr 8) and 0xFF
                        bSum += c and 0xFF
                    }
                    for (x in 0 until w) {
                        tmp[rowOff + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                        val addC = pixels[rowOff + (x + r + 1).coerceAtMost(w - 1)]
                        val remC = pixels[rowOff + (x - r).coerceAtLeast(0)]
                        rSum += ((addC ushr 16) and 0xFF) - ((remC ushr 16) and 0xFF)
                        gSum += ((addC ushr 8) and 0xFF) - ((remC ushr 8) and 0xFF)
                        bSum += (addC and 0xFF) - (remC and 0xFF)
                    }
                }

                for (x in 0 until w) {
                    var rSum = 0
                    var gSum = 0
                    var bSum = 0
                    for (i in -r..r) {
                        val c = tmp[i.coerceIn(0, h - 1) * w + x]
                        rSum += (c ushr 16) and 0xFF
                        gSum += (c ushr 8) and 0xFF
                        bSum += c and 0xFF
                    }
                    for (y in 0 until h) {
                        pixels[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                        val addC = tmp[(y + r + 1).coerceAtMost(h - 1) * w + x]
                        val remC = tmp[(y - r).coerceAtLeast(0) * w + x]
                        rSum += ((addC ushr 16) and 0xFF) - ((remC ushr 16) and 0xFF)
                        gSum += ((addC ushr 8) and 0xFF) - ((remC ushr 8) and 0xFF)
                        bSum += (addC and 0xFF) - (remC and 0xFF)
                    }
                }
            }
            bmp.setPixels(pixels, 0, w, 0, 0, w, h)
        }

        private fun syncHotConfigCache(cfg: DxConfig?) {
            if (cfg == null) return
            val now = SystemClock.uptimeMillis()
            if (now - lastConfigCacheSyncMs < 250L) return
            lastConfigCacheSyncMs = now
            cachedCardOpacityPct = cfg.getMomentsCardOpacityPct().coerceIn(0, 100)
            cachedDotLineStrokeLevel = cfg.getDotLineStrokeLevel().coerceIn(0, 2)
            cachedChatCardMarginXPct = cfg.getChatCardMarginXPct()
            cachedChatCardGapYPct = cfg.getChatCardGapYPct()
            cachedChatCardRadiusMode = cfg.getChatCardRadiusMode()
            cachedPinnedStarEnabled = cfg.isPinnedStarEnabled()
            cachedLeftHanded = cfg.isGlobalBgLeftHanded()
            cachedGlobalCardRadiusDp = cfg.getGlobalCardRadiusDp()
            cachedGlobalAvatarRadiusPct = cfg.getGlobalAvatarRadiusPct()
            cachedChatCapsuleChrome = cfg.isChatCapsuleChromeEnabled()
            cachedChatCapsuleOpacityPct = cfg.getChatCapsuleOpacityPct().coerceIn(0, 100)
            cachedChatChromePeek = cfg.isChatChromePeekEnabled()
            cachedUiScaleFactor = cfg.uiScaleFactor().coerceIn(0.80f, 1.25f)
        }

        @Volatile internal var cachedGlobalCardRadiusDp: Int = 18
        @Volatile internal var cachedGlobalAvatarRadiusPct: Int = 50
        @Volatile private var cachedChatCapsuleChrome: Boolean = true
        @Volatile private var cachedChatCapsuleOpacityPct: Int = 82
        @Volatile private var cachedChatChromePeek: Boolean = false

        private fun computeEffectiveBannerHeightPx(screenH: Int, dp: Float, cfg: DxConfig? = lastConfig): Int {
            val uiScale = (cfg?.uiScaleFactor() ?: cachedUiScaleFactor).coerceIn(0.80f, 1.25f)
            val baseH = (screenH * 0.17f).toInt().coerceAtLeast((116f * dp).toInt())
            val pct = (cfg?.getBannerHeightPct() ?: 100).coerceIn(60, 160)
            val maxSafeH = (screenH * 0.26f).toInt().coerceAtLeast((148f * dp).toInt())
            return ((baseH * pct * uiScale) / 100f).toInt().coerceIn((68f * dp).toInt(), maxSafeH)
        }

        private fun computeBannerOffsetYPx(dp: Float, cfg: DxConfig? = lastConfig): Int =
            ((cfg?.getBannerOffsetYDp() ?: 0).coerceIn(-48, 64) * dp).toInt()

        private fun computeEffectiveNavHostHeightPx(extraInset: Int, dp: Float, cfg: DxConfig? = lastConfig): Int {
            val uiScale = (cfg?.uiScaleFactor() ?: cachedUiScaleFactor).coerceIn(0.80f, 1.25f)
            val hDp = ((cfg?.getDockHeightDp() ?: 60) * uiScale).toInt().coerceIn(40, 82)
            val offY = (cfg?.getDockOffsetYDp() ?: 0).coerceIn(-24, 64)
            return ((hDp + 30 + offY.coerceAtLeast(0)) * dp).toInt() + extraInset
        }

        private class CachedMonet(
            val presetId: String,
            val dark: Boolean,
            val sysAccentSample: Int,
            val customSeed: Int,
            val scheme: MaterialMonetScheme
        )

        @Volatile
        private var cachedMonet: CachedMonet? = null

        @Volatile
        private var cachedPaperBase: Bitmap? = null

        @Volatile
        private var pendingWallpaperPickerCallback: ((Int) -> Unit)? = null

        @Volatile
        private var pendingWallpaperPickerConfig: DxConfig? = null

        @Volatile
        private var pendingBubblePickerCallback: (() -> Unit)? = null

        @Volatile
        private var pendingBubblePickerDataDir: File? = null

        @Volatile
        private var pendingFontPickerCallback: ((String) -> Unit)? = null

        @Volatile
        private var pendingFontPickerConfig: DxConfig? = null

        private val SKIPPED_ACTIVITY_KEYWORDS = listOf(
            "ScanUI", "Gallery", "Voip", "Video", "Camera", "Record", "Sight",
            "AppBrand", "WebView", "SnsBrowse", "SnsUpload", "WalletPwd",
            "Lens", "ImagePreview", "CropImage", "Live", "Finder",
            "WebWX", "ExtDevice", "LoginDevice", "OnlineDevice", "MultiDevice",
            "Exdevice", "LiteApp",
            "ProfileHdHeadImg", "HdHeadImg", "GetHdHeadImage", "ShowHeadImg",
            "PreviewHdHeadImg", "AvatarPreview", "BigImage", "PhotoView"
        )

        data class BgPack(
            val bitmap: Bitmap,
            val sourceLabel: String,
            val blurredBitmap: Bitmap? = null
        )

        @Volatile
        var currentPack: BgPack? = null
            private set

        @Volatile
        private var lastAssetLoader: ModuleAssetLoader? = null

        @Volatile
        private var lastDataDir: File? = null

        @Volatile
        private var lastConfig: DxConfig? = null

        private val trackedActivities: MutableSet<Activity> =
            Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))

        private val modifiedViews: MutableSet<View> =
            Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))

        private val extraBgHosts: MutableSet<ViewGroup> =
            Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))

        private val listsByDecor: MutableMap<ViewGroup, MutableList<WeakReference<ViewGroup>>> =
            Collections.synchronizedMap(WeakHashMap())

        private val barsByDecor: MutableMap<ViewGroup, MutableList<Pair<WeakReference<View>, Int>>> =
            Collections.synchronizedMap(WeakHashMap())

        private class FloatingNavState(
            var activityRef: WeakReference<Activity?> = WeakReference(null),
            var navBarRef: WeakReference<FloatingGoogleNavBarView?> = WeakReference(null),
            var bannerRef: WeakReference<HomeMonetBannerView?> = WeakReference(null),
            var nativeTabRef: WeakReference<ViewGroup?> = WeakReference(null),
            var viewPagerRef: WeakReference<ViewGroup?> = WeakReference(null),
            var actionBarContainerRef: WeakReference<ViewGroup?> = WeakReference(null),
            var taskBarContainerRef: WeakReference<ViewGroup?> = WeakReference(null),
            var actionBarPlusRef: WeakReference<View>? = null,
            var taskBarPlusRef: WeakReference<View>? = null,
            var actionBarSearchRef: WeakReference<View>? = null,
            var chatHostRef: WeakReference<ViewGroup?> = WeakReference(null),
            var homeContainerRef: WeakReference<ViewGroup?> = WeakReference(null),
            var chatFooterRef: WeakReference<View?> = WeakReference(null),
            var isActivityResumed: Boolean = true,
            var lastActivityResumedMs: Long = 0L,
            var lastActivityPausedMs: Long = 0L,
            var wasChatOpen: Boolean = false,
            var wasHomeGoneInChat: Boolean = false,
            var isTouchDownInChat: Boolean = false,
            var didInteractiveSwipeDrag: Boolean = false,
            var chatEnteredAtMs: Long = 0L,
            var lastHandledAnimHash: Int = 0,
            var lastTappedCardRect: Rect? = null,
            var prevTappedCardRect: Rect? = null,
            var lastTappedCardRadiusPx: Float = 0f,
            var chatEnterAnimator: ValueAnimator? = null,
            var chatExitAnimator: ValueAnimator? = null,
            var chatEnterProgress: Float = 0f,
            var chatExitProgress: Float = 0f,
            var activeTransitionStyle: String = DxConfig.CHAT_ANIM_DEFAULT,
            var userRequestedExitAtMs: Long = 0L,
            var enterCancelReversing: Boolean = false,
            var persistentExitOverlayRef: WeakReference<ChatTransitionMaskView?> = WeakReference(null),
            var chatExitOverlayRef: WeakReference<ChatTransitionMaskView?> = WeakReference(null),
            var pendingExitSnapshot: Bitmap? = null,
            var pendingExitCapturedAtMs: Long = 0L,
            var selectedTab: Int = 0,
            var lastUserTabTapIdx: Int = -1,
            var lastUserTabTapMs: Long = 0L,
            var lastSysBarLight: Int = -1,
            var swipeDownX: Float = 0f,
            var swipeDownY: Float = 0f,
            var swipeEligible: Boolean = false,
            var swipeTriggered: Boolean = false,
            var lastProfileReadMs: Long = 0L,
            var cachedProfile: WeChatRealDataProvider.ProfileSnapshot? = null,
            var lastBadgeSyncMs: Long = 0L,
            var lastOverlayScanMs: Long = 0L,
            var cachedDesktopOverlayOpen: Boolean = false,
            var cachedSecondaryChatOverlay: Boolean = false,
            var lastChatHostScanMs: Long = 0L,
            var lastChatFooterSyncMs: Long = 0L,
            var lastSweptTab: Int = -1,
            var pendingTabSweep: Boolean = false,
            var lastPickupScanMs: Long = 0L,
            var lastExtraInsetMs: Long = 0L,
            var cachedExtraInsetPx: Int = 0,
            var lastDockPlusSyncMs: Long = 0L,
            var cachedDockPlusEnabled: Boolean = true,
            var pendingTabSweepRunnable: Runnable? = null
        )

        private class ChatTransitionMaskView(
            context: Context
        ) : View(context) {
            private val dp = resources.displayMetrics.density
            private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            private val edgeShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val srcRect = Rect()
            private val dstRectF = RectF()
            private val clipPath = Path()
            private val curRectF = RectF()
            private val targetRect = Rect()
            private var snapshot: Bitmap? = null
            private var style: String = DxConfig.CHAT_ANIM_WIPE_RTL
            private var targetRadius: Float = 0f
            private var progress: Float = 0f
            private var lastShadowLeft = Float.NaN

            init {
                isClickable = false
                isFocusable = false
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
                alpha = 0f
                visibility = View.INVISIBLE
            }

            fun bind(
                bmp: Bitmap,
                animStyle: String,
                cardRect: Rect,
                cardRadius: Float,
                initialProgress: Float = 1f
            ) {
                val old = snapshot
                if (old != null && old !== bmp && !old.isRecycled) {
                    try { old.recycle() } catch (_: Throwable) {}
                }
                snapshot = bmp
                style = animStyle
                targetRect.set(cardRect)
                targetRadius = cardRadius
                srcRect.set(0, 0, bmp.width, bmp.height)
                progress = initialProgress.coerceIn(0f, 1f)
                lastShadowLeft = Float.NaN
                alpha = 1f
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    try {
                        if (PrivacyBlurEngine.isActive()) {
                            val rPx = (18f * dp).coerceIn(18f, 72f)
                            setRenderEffect(RenderEffect.createBlurEffect(rPx, rPx, Shader.TileMode.CLAMP))
                        } else {
                            setRenderEffect(null)
                        }
                    } catch (_: Throwable) {
                    }
                }
                if (visibility != View.VISIBLE) visibility = View.VISIBLE
                invalidate()
            }

            fun setProgress(p: Float) {
                progress = p.coerceIn(0f, 1f)
                invalidate()
            }

            override fun onDraw(canvas: Canvas) {
                val bmp = snapshot ?: return
                if (bmp.isRecycled || width <= 0 || height <= 0 || alpha <= 0.001f) return
                val w = width.toFloat()
                val h = height.toFloat()
                dstRectF.set(0f, 0f, w, h)
                val p = progress
                if (style == DxConfig.CHAT_ANIM_WIPE_RTL) {
                    val left = (1f - p) * w
                    if (left > 1f && left < w - 1f) {
                        val shadowW = 14f * dp
                        val sLeft = (left - shadowW).coerceAtLeast(0f)
                        if (lastShadowLeft != left) {
                            lastShadowLeft = left
                            edgeShadowPaint.shader = LinearGradient(
                                sLeft, 0f, left, 0f,
                                0x00000000, 0x30000000, Shader.TileMode.CLAMP
                            )
                        }
                        canvas.drawRect(sLeft, 0f, left, h, edgeShadowPaint)
                    }
                    canvas.save()
                    canvas.clipRect(left, 0f, w, h)
                    bmpPaint.alpha = 255
                    canvas.drawBitmap(bmp, srcRect, dstRectF, bmpPaint)
                    canvas.restore()
                } else {
                    val l = targetRect.left + (0f - targetRect.left) * p
                    val t = targetRect.top + (0f - targetRect.top) * p
                    val r = targetRect.right + (w - targetRect.right) * p
                    val b = targetRect.bottom + (h - targetRect.bottom) * p
                    val rad = targetRadius * (1f - p)
                    curRectF.set(l, t, r, b)
                    clipPath.reset()
                    clipPath.addRoundRect(curRectF, rad, rad, Path.Direction.CW)
                    canvas.save()
                    canvas.clipPath(clipPath)
                    bmpPaint.alpha = if (p < 0.16f) ((p / 0.16f) * 255f).toInt().coerceIn(0, 255) else 255
                    canvas.drawBitmap(bmp, srcRect, dstRectF, bmpPaint)
                    canvas.restore()
                }
            }

            fun clearAndHide(keepInDisplayList: Boolean = false) {
                releaseBitmap()
                progress = 0f
                lastShadowLeft = Float.NaN
                alpha = 0f
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    try {
                        setRenderEffect(null)
                    } catch (_: Throwable) {
                    }
                }
                visibility = if (keepInDisplayList) View.VISIBLE else View.INVISIBLE
                invalidate()
            }

            fun releaseBitmap() {
                val bmp = snapshot
                snapshot = null
                if (bmp != null) {
                    try {
                        if (!bmp.isRecycled) bmp.recycle()
                    } catch (_: Throwable) {
                    }
                }
            }
        }

        @Volatile
        private var cachedMonetBg: Pair<String, Bitmap>? = null

        @Volatile
        private var securePayWindowActive: Boolean = false

        @Volatile
        private var convFlagFieldCache: Pair<Class<*>, Field?>? = null

        private val navStateByDecor: MutableMap<ViewGroup, FloatingNavState> =
            Collections.synchronizedMap(WeakHashMap())

        private const val BAR_KIND_FROSTED_CHROME = 1
        private const val BAR_KIND_TRANSPARENT = 2
        private const val BAR_KIND_HIDDEN = 3
        private const val BAR_KIND_EDGE_TO_EDGE = 4
        private const val BAR_KIND_FLUTTER_VIEW = 5

        private const val FLUTTER_LIGHT_KEY_AGSL = """
            uniform shader contents;
            half4 main(float2 coord) {
                half4 c = contents.eval(coord);
                half mx = max(c.r, max(c.g, c.b));
                half mn = min(c.r, min(c.g, c.b));
                half chroma = mx - mn;
                half lum = dot(c.rgb, half3(0.299, 0.587, 0.114));
                float isNeutral = 1.0 - smoothstep(0.02, 0.05, chroma);
                float isBg = smoothstep(0.85, 0.92, lum) * isNeutral;
                float outAlpha = 1.0 - isBg;
                return half4(c.rgb * outAlpha, c.a * outAlpha);
            }
        """

        private const val FLUTTER_DARK_KEY_AGSL = """
            uniform shader contents;
            half4 main(float2 coord) {
                half4 c = contents.eval(coord);
                half mx = max(c.r, max(c.g, c.b));
                half mn = min(c.r, min(c.g, c.b));
                half chroma = mx - mn;
                half lum = dot(c.rgb, half3(0.299, 0.587, 0.114));
                float isNeutral = 1.0 - smoothstep(0.02, 0.05, chroma);
                float isBg = (1.0 - smoothstep(0.10, 0.17, lum)) * isNeutral;
                float outAlpha = 1.0 - isBg;
                return half4(c.rgb * outAlpha, c.a * outAlpha);
            }
        """

        private const val LIQUID_GLASS_CARD_AGSL = """
            uniform shader wallpaper;
            uniform float4 uRect;
            uniform float2 uWinOffset;
            uniform float2 uScreenSize;
            uniform float2 uBmpSize;
            uniform float uRadius;
            uniform float uRimWidth;
            uniform float uDp;
            uniform float uVeilAlpha;
            uniform float uIsNight;

            float sdRoundedBox(float2 p, float2 b, float r) {
                float2 q = abs(p) - b + float2(r);
                return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
            }

            float2 sdNormal(float2 p, float2 b, float r) {
                float2 s = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
                float2 q = abs(p) - b + float2(r);
                if (q.x > 0.0 && q.y > 0.0) {
                    return normalize(q) * s;
                }
                return (q.x > q.y) ? float2(s.x, 0.0) : float2(0.0, s.y);
            }

            half3 sampleBackdrop(float2 winCoord) {
                float sc = max(uScreenSize.x / uBmpSize.x, uScreenSize.y / uBmpSize.y);
                float2 offset = (uScreenSize - uBmpSize * sc) * 0.5;
                float2 bmpCoord = clamp((winCoord - offset) / sc, float2(0.5), uBmpSize - float2(0.5));
                half3 col = wallpaper.eval(bmpCoord).rgb;
                half3 veilCol = (uIsNight > 0.5) ? half3(0.039, 0.047, 0.063) : half3(1.0, 1.0, 1.0);
                return mix(col, veilCol, half(uVeilAlpha));
            }

            half4 main(float2 fragCoord) {
                float2 center = (uRect.xy + uRect.zw) * 0.5;
                float2 halfSize = (uRect.zw - uRect.xy) * 0.5;
                float2 p = fragCoord - center;

                float sd = sdRoundedBox(p, halfSize, uRadius);

                // Soft floating ambient lift shadow outside the crystal glass capsule
                float sdSh = sdRoundedBox(p - float2(0.0, 1.5 * uDp), halfSize, uRadius);
                float shAlpha = (1.0 - smoothstep(0.0, 3.8 * uDp, max(sdSh, 0.0)))
                    * ((uIsNight > 0.5) ? 0.24 : 0.13);
                if (sd > 1.0) {
                    return half4(0.0, 0.0, 0.0, half(shAlpha));
                }

                float distIn = max(-sd, 0.0);
                float2 n = sdNormal(p, halfSize, uRadius);

                // Curved liquid bevel profile: 0 in crystal-clear center, 1 right at the curved glass rim
                float edgeT = clamp(1.0 - distIn / uRimWidth, 0.0, 1.0);
                float bend = edgeT * edgeT * (1.35 - 0.35 * edgeT);
                float maxDisp = 18.0 * uDp;
                float2 disp = -n * (bend * maxDisp);

                // Physical chromatic dispersion (RGB split along the refracting curved rim)
                float2 winPos = fragCoord + uWinOffset;
                half rCh = sampleBackdrop(winPos + disp * 0.84).r;
                half gCh = sampleBackdrop(winPos + disp * 1.00).g;
                half bCh = sampleBackdrop(winPos + disp * 1.18).b;
                half3 refracted = half3(rCh, gCh, bCh);

                // Ultra-clear Liquid Glass body tint (crystal-transparent interior, zero milky frost!)
                float normY = clamp((fragCoord.y - uRect.y) / max(uRect.w - uRect.y, 1.0), 0.0, 1.0);
                half3 glassColor;
                if (uIsNight > 0.5) {
                    half3 darkTint = half3(0.08, 0.10, 0.15);
                    glassColor = mix(refracted, darkTint, half(0.20));
                    // Delicate curved top sheen
                    float topSheen = (1.0 - smoothstep(0.0, 0.28, normY)) * 0.09;
                    glassColor += half3(1.0) * half(topSheen);
                } else {
                    // Crystal-clear ~13% glass tint so wallpaper shines vividly through like real clear glass
                    half3 clearTint = half3(0.98, 0.99, 1.0);
                    glassColor = mix(refracted, clearTint, half(0.13));
                    // Subtle optical top meniscus highlight + delicate bottom internal bounce
                    float topGloss = (1.0 - smoothstep(0.0, 0.26, normY)) * 0.14;
                    float botBounce = smoothstep(0.78, 1.0, normY) * 0.07;
                    glassColor = mix(glassColor, half3(1.0), half(topGloss + botBounce));
                }

                // Dual-angle Fresnel specular rim (signature iOS 26 Liquid Glass edge gleam)
                float2 L1 = normalize(float2(-0.62, -0.78));
                float2 L2 = normalize(float2(0.55, 0.83));
                float spec1 = pow(max(dot(n, L1), 0.0), 1.7);
                float spec2 = pow(max(dot(n, L2), 0.0), 2.3) * 0.72;
                float dirSpec = clamp(spec1 + spec2, 0.0, 1.0);

                // Razor-crisp bright outer Fresnel edge + soft inner curved caustic band
                float rimLine = smoothstep(2.1 * uDp, 0.0, distIn);
                float innerCaustic = smoothstep(uRimWidth * 0.45, 0.0, distIn) * dirSpec * 0.22;
                float rimStrength = rimLine * ((uIsNight > 0.5) ? (0.16 + 0.46 * dirSpec) : (0.34 + 0.62 * dirSpec));
                // Subtle dark micro-hairline on outer 0.8dp edge in Light mode so crystal glass pops even over bright sky
                float outerHairline = (uIsNight > 0.5) ? 0.0 : smoothstep(1.1 * uDp, 0.0, distIn) * (1.0 - dirSpec) * 0.16;

                glassColor = mix(glassColor, half3(1.0, 1.0, 1.0), half(clamp(rimStrength + innerCaustic, 0.0, 0.92)));
                glassColor *= half(1.0 - outerHairline);

                // Smooth anti-aliased composite over floating shadow
                float aa = smoothstep(0.85, -0.85, sd);
                half3 outRgb = glassColor * half(aa);
                half outA = half(aa + shAlpha * (1.0 - aa));
                return half4(outRgb, outA);
            }
        """

        @Volatile private var nmGetColor: Method? = null
        @Volatile private var nmSetColor: Method? = null
        @Volatile private var nmGetPaint: Method? = null
        @Volatile private var frostedSetEnabled: Method? = null
        @Volatile private var frostedSetColor: Method? = null
        @Volatile private var frostedSetTopBlurH: Method? = null
        @Volatile private var frostedSetBottomBlurH: Method? = null
        @Volatile private var viewPagerGetCurrentItem: Method? = null
        @Volatile private var viewPagerSetCurrentItem2: Method? = null
        @Volatile private var viewPagerGetPageMargin: Method? = null
        @Volatile private var bottomTabGetCurIdx: Method? = null
        @Volatile private var actionBarSetPrimaryBg: Method? = null
        @Volatile private var actionBarSetStackedBg: Method? = null
        @Volatile private var weImageSetIconColor: Method? = null
        private val edgeBarMethodsCache = ConcurrentHashMap<Class<*>, List<Pair<Method, Any>>>()
        @Volatile private var flutterIsInSwap: Method? = null
        @Volatile private var flutterSwitchSurface: Method? = null
        @Volatile private var flutterSetEnableSwitch: Method? = null
        @Volatile private var bounceMethods: List<Method>? = null
        @Volatile private var kindaBgColorField: Field? = null
        @Volatile private var kindaInsetDrawableField: Field? = null
        @Volatile private var kindaBtnColorField: Field? = null

        private val spanIntFieldsCache = ConcurrentHashMap<Class<*>, List<Field>>()

        private object NullBgSentinel

        private class TransparentSentinelDrawable(private val lockedColor: Int = Color.TRANSPARENT) : ColorDrawable(lockedColor) {
            override fun setColor(color: Int) {
                super.setColor(lockedColor)
            }

            override fun setAlpha(alpha: Int) {
                super.setAlpha(Color.alpha(lockedColor))
            }

            override fun mutate(): Drawable = this
        }
        private class FrostedCommentDrawable(color: Int, radiusPx: Float) : GradientDrawable() {
            init {
                setColor(color)
                cornerRadius = radiusPx
            }
        }

        private class ConversationGlassCardDrawable(
            host: View,
            private var isNight: Boolean,
            private var darkCardTheme: Boolean,
            private val dp: Float,
            initialCardColor: Int = 0xFF1E1E1E.toInt()
        ) : Drawable() {
            private val hostRef = WeakReference(host)
            private val loc = IntArray(2)
            private val cardRect = RectF()
            private val cardPath = Path()
            private var radiusPx = 22f * dp
            private val rimWidthPx = 18f * dp

            private var agslShader: RuntimeShader? = null
            private var boundWallpaper: Bitmap? = null
            private val agslPaint = Paint(Paint.ANTI_ALIAS_FLAG)

            private val darkCardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = initialCardColor
            }
            private val darkCardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.0f * dp
            }

            private val fallbackFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            private val fallbackRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.25f * dp
            }

            private var isPinned: Boolean = false
            private var hasBottomRightIcon: Boolean = false
            private var marginXPct: Int = 6
            private var gapYPct: Int = 5
            private var radiusMode: Int = 1
            private var globalRadiusDp: Int = 18
            private val starPath = Path()
            private val starFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                pathEffect = CornerPathEffect(1.35f * dp)
            }
            private val starStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 0.75f * dp
                pathEffect = CornerPathEffect(1.35f * dp)
            }
            private var starShaderKey: Long = 0L

            var lastWindowY: Int = Int.MIN_VALUE

            init {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    try {
                        agslShader = RuntimeShader(LIQUID_GLASS_CARD_AGSL)
                        agslPaint.shader = agslShader
                    } catch (t: Throwable) {
                        DxLog.w(TAG, "LiquidGlass RuntimeShader init failed: ${t.message}")
                    }
                }
                syncFallbackPaints()
            }

            fun updateTheme(night: Boolean, darkCard: Boolean, cardColor: Int = 0xFF1E1E1E.toInt()): Boolean {
                if (isNight == night && darkCardTheme == darkCard && darkCardFill.color == cardColor) return false
                val modeChanged = darkCardTheme != darkCard
                isNight = night
                darkCardTheme = darkCard
                darkCardFill.color = cardColor
                starShaderKey = 0L
                syncFallbackPaints()
                if (modeChanged && !bounds.isEmpty) {
                    updateCardRect(bounds)
                }
                return true
            }

            fun updateLayoutConfig(marginX: Int, gapY: Int, radiusStyle: Int, cardRadiusDp: Int = cachedGlobalCardRadiusDp): Boolean {
                val mx = marginX.coerceIn(0, 18)
                val gy = gapY.coerceIn(0, 16)
                val rm = radiusStyle.coerceIn(0, 2)
                val cr = cardRadiusDp.coerceIn(0, 36)
                if (marginXPct == mx && gapYPct == gy && radiusMode == rm && globalRadiusDp == cr) return false
                marginXPct = mx
                gapYPct = gy
                radiusMode = rm
                globalRadiusDp = cr
                if (!bounds.isEmpty) {
                    updateCardRect(bounds)
                }
                return true
            }

            fun updatePinnedState(pinned: Boolean, hasRightIcon: Boolean): Boolean {
                if (isPinned == pinned && hasBottomRightIcon == hasRightIcon) return false
                isPinned = pinned
                hasBottomRightIcon = hasRightIcon
                return true
            }

            fun isDarkCardMode(): Boolean = darkCardTheme

            private fun syncFallbackPaints() {
                fallbackFill.color = if (isNight) 0x38141820 else 0x26FFFFFF
                fallbackRim.color = if (isNight) 0x55FFFFFF else 0xCCFFFFFF.toInt()
            }

            private fun updateCardRect(b: Rect) {
                val w = b.width().toFloat()

                val padX = w * (marginXPct / 100f)
                val padY = w * (0.006f + gapYPct * 0.0024f)
                cardRect.set(
                    b.left + padX,
                    b.top + padY,
                    (b.right - padX).coerceAtLeast(b.left + padX + 1f),
                    (b.bottom - padY).coerceAtLeast(b.top + padY + 1f)
                )
                val cardH = cardRect.height().coerceAtLeast(0f)

                val uiScale = cachedUiScaleFactor.coerceIn(0.82f, 1.20f)
                radiusPx = min(globalRadiusDp * dp * uiScale, cardH * 0.48f)
                cardPath.reset()
                cardPath.addRoundRect(cardRect, radiusPx, radiusPx, Path.Direction.CW)
            }

            override fun onBoundsChange(bounds: Rect) {
                super.onBoundsChange(bounds)
                updateCardRect(bounds)
            }

            private fun drawPinnedStarBadge(canvas: Canvas) {
                if (!isPinned || cardRect.width() < 120f * dp || cardRect.height() < 40f * dp) return
                val starScale = cachedUiScaleFactor.coerceIn(0.85f, 1.18f)
                val outerR = 7.4f * dp * starScale
                val innerR = outerR * 0.45f

                val rightOffset = if (hasBottomRightIcon) 38f * dp else 20.5f * dp
                val cx = cardRect.right - rightOffset
                val cy = cardRect.top + cardRect.height() * 0.67f

                val key = ((if (isNight) 1L else 0L) shl 32) or (outerR.toBits().toLong() and 0xFFFFFFFFL)
                if (starShaderKey != key) {
                    starShaderKey = key
                    starPath.reset()
                    for (i in 0 until 10) {
                        val r = if (i % 2 == 0) outerR else innerR
                        val ang = Math.toRadians(-90.0 + i * 36.0)
                        val px = (r * kotlin.math.cos(ang)).toFloat()
                        val py = (r * kotlin.math.sin(ang)).toFloat()
                        if (i == 0) starPath.moveTo(px, py) else starPath.lineTo(px, py)
                    }
                    starPath.close()
                    val topCol = if (isNight) 0xFFFFE175.toInt() else 0xFFFFD859.toInt()
                    val botCol = if (isNight) 0xFFF5B223.toInt() else 0xFFEEA114.toInt()
                    starFillPaint.shader = LinearGradient(
                        -outerR, -outerR, outerR, outerR,
                        topCol, botCol, Shader.TileMode.CLAMP
                    )
                    starStrokePaint.color = if (isNight) 0x44FFF4C4.toInt() else 0x55C67C00.toInt()
                }

                canvas.save()
                canvas.translate(cx, cy)
                canvas.rotate(-14f)
                canvas.drawPath(starPath, starFillPaint)
                canvas.drawPath(starPath, starStrokePaint)
                canvas.restore()
            }

            override fun draw(canvas: Canvas) {
                if (bounds.isEmpty || cardRect.isEmpty) return

                if (darkCardTheme) {
                    val opPct = cachedCardOpacityPct.coerceIn(0, 100)
                    val strokeLvl = cachedDotLineStrokeLevel
                    val fillAlpha = (opPct * 255 / 100).coerceIn(0, 255)
                    if (fillAlpha > 0) {
                        darkCardFill.alpha = fillAlpha
                        canvas.drawRoundRect(cardRect, radiusPx, radiusPx, darkCardFill)
                    }
                    val strokeDp = when (strokeLvl) {
                        0 -> 0.5f
                        2 -> 1.35f
                        else -> 0.95f
                    }
                    val strokeAlpha = when (strokeLvl) {
                        0 -> if (isNight) 0x26 else 0x2E
                        2 -> if (isNight) 0xA8 else 0xC8
                        else -> if (isNight) 0x62 else 0x80
                    }
                    val borderRgb = if (isNight) 0x3A4252 else 0xCBD3DF
                    darkCardStroke.strokeWidth = strokeDp * dp
                    darkCardStroke.color = (strokeAlpha shl 24) or borderRgb
                    canvas.drawRoundRect(cardRect, radiusPx, radiusPx, darkCardStroke)
                    drawPinnedStarBadge(canvas)
                    return
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val shader = agslShader
                    val pack = currentPack
                    val bmp = pack?.bitmap
                    val host = hostRef.get()
                    if (shader != null && bmp != null && !bmp.isRecycled && host != null) {
                        val root = host.rootView
                        val rw = root?.width ?: 0
                        val rh = root?.height ?: 0
                        if (rw > 0 && rh > 0) {
                            if (boundWallpaper !== bmp) {
                                boundWallpaper = bmp
                                shader.setInputShader(
                                    "wallpaper",
                                    BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                                )
                            }
                            host.getLocationInWindow(loc)
                            lastWindowY = loc[1]
                            val veilPct = (lastConfig?.getGlobalBgVeilPercent() ?: 35).coerceIn(0, 85)
                            shader.setFloatUniform("uRect", cardRect.left, cardRect.top, cardRect.right, cardRect.bottom)
                            shader.setFloatUniform("uWinOffset", loc[0].toFloat(), loc[1].toFloat())
                            shader.setFloatUniform("uScreenSize", rw.toFloat(), rh.toFloat())
                            shader.setFloatUniform("uBmpSize", bmp.width.toFloat(), bmp.height.toFloat())
                            shader.setFloatUniform("uRadius", radiusPx)
                            shader.setFloatUniform("uRimWidth", rimWidthPx)
                            shader.setFloatUniform("uDp", dp)
                            shader.setFloatUniform("uVeilAlpha", (veilPct * 255 / 100).coerceIn(0, 220) / 255f)
                            shader.setFloatUniform("uIsNight", if (isNight) 1f else 0f)
                            canvas.drawRect(bounds, agslPaint)
                            drawPinnedStarBadge(canvas)
                            return
                        }
                    }
                }

                canvas.drawRoundRect(cardRect, radiusPx, radiusPx, fallbackFill)
                canvas.drawRoundRect(cardRect, radiusPx, radiusPx, fallbackRim)
                drawPinnedStarBadge(canvas)
            }

            override fun setAlpha(alpha: Int) {
                agslPaint.alpha = alpha
                darkCardFill.alpha = alpha
                fallbackFill.alpha = alpha
                fallbackRim.alpha = alpha
            }

            override fun setColorFilter(colorFilter: ColorFilter?) {
                agslPaint.colorFilter = colorFilter
            }

            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        }

        private class MaterialListCardDrawable(
            fillColor: Int,
            private val dp: Float,
            private var sideMarginRatio: Float = 0.0409f,
            private val padYDp: Float = 3.5f,
            private var radiusDp: Float = 18f
        ) : Drawable() {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = fillColor
            }
            private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 0.95f * dp
            }
            private val rect = RectF()
            private var radiusPx = radiusDp * dp

            fun updateColor(newColor: Int, newRadiusDp: Float = radiusDp, newMarginRatio: Float = sideMarginRatio): Boolean {
                val wantR = newRadiusDp * dp
                val marginChanged = kotlin.math.abs(sideMarginRatio - newMarginRatio) > 0.001f
                if (paint.color == newColor && kotlin.math.abs(radiusPx - wantR) < 0.5f && !marginChanged) return false
                paint.color = newColor
                radiusDp = newRadiusDp
                sideMarginRatio = newMarginRatio
                if (!bounds.isEmpty) {
                    val w = bounds.width().toFloat()
                    val padX = if (sideMarginRatio > 0f) w * sideMarginRatio else 0f
                    val padY = padYDp * dp
                    rect.set(
                        bounds.left + padX,
                        bounds.top + padY,
                        (bounds.right - padX).coerceAtLeast(bounds.left + padX + 1f),
                        (bounds.bottom - padY).coerceAtLeast(bounds.top + padY + 1f)
                    )
                    radiusPx = min(radiusDp * dp, rect.height() * 0.45f)
                } else {
                    radiusPx = wantR
                }
                return true
            }

            override fun onBoundsChange(bounds: Rect) {
                super.onBoundsChange(bounds)
                val w = bounds.width().toFloat()
                val padX = if (sideMarginRatio > 0f) w * sideMarginRatio else 0f
                val padY = padYDp * dp
                rect.set(
                    bounds.left + padX,
                    bounds.top + padY,
                    (bounds.right - padX).coerceAtLeast(bounds.left + padX + 1f),
                    (bounds.bottom - padY).coerceAtLeast(bounds.top + padY + 1f)
                )
                radiusPx = min(radiusDp * dp, rect.height() * 0.45f)
            }

            override fun draw(canvas: Canvas) {
                if (bounds.isEmpty || rect.isEmpty) return
                val opPct = cachedCardOpacityPct.coerceIn(0, 100)
                val strokeLvl = cachedDotLineStrokeLevel
                val lum = (Color.red(paint.color) * 77 + Color.green(paint.color) * 150 + Color.blue(paint.color) * 29) ushr 8
                val isDarkCard = lum < 128
                val fillAlpha = (opPct * 255 / 100).coerceIn(0, 255)
                if (fillAlpha > 0) {
                    paint.alpha = fillAlpha
                    canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)
                }
                val strokeDp = when (strokeLvl) {
                    0 -> 0.5f
                    2 -> 1.35f
                    else -> 0.95f
                }
                val strokeAlpha = when (strokeLvl) {
                    0 -> if (isDarkCard) 0x26 else 0x2E
                    2 -> if (isDarkCard) 0xA8 else 0xC8
                    else -> if (isDarkCard) 0x62 else 0x80
                }
                strokePaint.strokeWidth = strokeDp * dp
                strokePaint.color = (strokeAlpha shl 24) or (if (isDarkCard) 0x3A4252 else 0xCBD3DF)
                canvas.drawRoundRect(rect, radiusPx, radiusPx, strokePaint)
            }

            override fun setAlpha(alpha: Int) {
                paint.alpha = alpha
            }

            override fun setColorFilter(colorFilter: ColorFilter?) {
                paint.colorFilter = colorFilter
            }

            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        }

        private class ChatCapsulePillDrawable(
            fillColor: Int,
            strokeColor: Int,
            private val dp: Float,
            private val cornerRadiusDp: Float = 24f,
            private val padXDp: Float = 0f,
            private val padYDp: Float = 0f
        ) : Drawable() {
            private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = fillColor
            }
            private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 0.95f * dp
                color = strokeColor
            }
            private val rect = RectF()
            private var radiusPx = cornerRadiusDp * dp

            fun updateColors(newFill: Int, newStroke: Int, strokeDp: Float): Boolean {
                val sw = strokeDp * dp
                if (fillPaint.color == newFill && strokePaint.color == newStroke && kotlin.math.abs(strokePaint.strokeWidth - sw) < 0.2f) {
                    return false
                }
                fillPaint.color = newFill
                strokePaint.color = newStroke
                strokePaint.strokeWidth = sw
                return true
            }

            override fun onBoundsChange(bounds: Rect) {
                super.onBoundsChange(bounds)
                val px = padXDp * dp
                val py = padYDp * dp
                rect.set(
                    bounds.left + px,
                    bounds.top + py,
                    (bounds.right - px).coerceAtLeast(bounds.left + px + 1f),
                    (bounds.bottom - py).coerceAtLeast(bounds.top + py + 1f)
                )
                radiusPx = min(cornerRadiusDp * dp, min(rect.width(), rect.height()) * 0.5f)
            }

            override fun draw(canvas: Canvas) {
                if (bounds.isEmpty || rect.isEmpty) return
                canvas.drawRoundRect(rect, radiusPx, radiusPx, fillPaint)
                if (strokePaint.strokeWidth > 0.1f && Color.alpha(strokePaint.color) > 0) {
                    canvas.drawRoundRect(rect, radiusPx, radiusPx, strokePaint)
                }
            }

            override fun setAlpha(alpha: Int) {
                fillPaint.alpha = alpha
            }

            override fun setColorFilter(colorFilter: ColorFilter?) {
                fillPaint.colorFilter = colorFilter
            }

            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        }

        private class ChatFooterBtnCircleDrawable(
            host: ViewGroup,
            btns: List<View>,
            inputPill: View?,
            fillColor: Int,
            strokeColor: Int,
            private val dp: Float
        ) : Drawable() {
            private val hostRef = WeakReference(host)
            private var btnRefs: List<WeakReference<View>> = btns.map { WeakReference(it) }
            private var pillRef: WeakReference<View>? = inputPill?.let { WeakReference(it) }
            private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = fillColor
            }
            private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 0.95f * dp
                color = strokeColor
            }

            fun updateTargets(btns: List<View>, inputPill: View?, newFill: Int, newStroke: Int, strokeDp: Float): Boolean {
                btnRefs = btns.map { WeakReference(it) }
                pillRef = inputPill?.let { WeakReference(it) }
                val sw = strokeDp * dp
                val changed = fillPaint.color != newFill ||
                    strokePaint.color != newStroke ||
                    kotlin.math.abs(strokePaint.strokeWidth - sw) >= 0.2f
                fillPaint.color = newFill
                strokePaint.color = newStroke
                strokePaint.strokeWidth = sw
                return changed
            }

            private fun offsetRelativeToHost(v: View, host: ViewGroup): FloatArray? {
                var cur: View? = v
                var ox = 0f
                var oy = 0f
                var hops = 0
                while (cur != null && cur !== host && hops++ < 16) {
                    if (cur.visibility != View.VISIBLE || cur.alpha <= 0.05f) return null
                    ox += cur.left + cur.translationX
                    oy += cur.top + cur.translationY
                    cur = cur.parent as? View
                }
                if (cur !== host) return null
                return floatArrayOf(ox, oy)
            }

            override fun draw(canvas: Canvas) {
                val host = hostRef.get() ?: return
                val hostW = host.width.toFloat()
                val hostH = host.height.toFloat()
                if (hostW <= 0f || hostH <= 0f) return

                val cxs = FloatArray(btnRefs.size)
                val cys = FloatArray(btnRefs.size)
                var count = 0
                for (ref in btnRefs) {
                    val b = ref.get() ?: continue
                    if (b.visibility != View.VISIBLE || b.width <= 0 || b.height <= 0) continue
                    val off = offsetRelativeToHost(b, host) ?: continue
                    cxs[count] = off[0] + b.width * 0.5f
                    cys[count] = off[1] + b.height * 0.5f
                    count++
                }
                if (count == 0) return

                val pill = pillRef?.get()
                val baseR = if (pill != null && pill.visibility == View.VISIBLE && pill.height in (28 * dp).toInt()..(48 * dp).toInt()) {
                    (pill.height * 0.5f).coerceIn(17.5f * dp, 19.5f * dp)
                } else {
                    18.5f * dp
                }
                val edgePad = strokePaint.strokeWidth * 0.5f + 1.0f * dp
                var uniformR = baseR
                for (i in 0 until count) {
                    val cx = cxs[i]
                    val cy = cys[i]
                    val maxEdge = minOf(cx - edgePad, hostW - cx - edgePad, cy - edgePad, hostH - cy - edgePad)
                    if (maxEdge > 12f * dp) {
                        uniformR = minOf(uniformR, maxEdge)
                    }
                    for (j in i + 1 until count) {
                        if (kotlin.math.abs(cys[i] - cys[j]) < 14f * dp) {
                            val dist = kotlin.math.abs(cxs[i] - cxs[j])
                            val maxHalf = dist * 0.5f - 1.75f * dp
                            if (maxHalf > 12f * dp) {
                                uniformR = minOf(uniformR, maxHalf)
                            }
                        }
                    }
                }
                uniformR = uniformR.coerceIn(14f * dp, 19.5f * dp)

                val drawStroke = strokePaint.strokeWidth > 0.1f && Color.alpha(strokePaint.color) > 0
                for (i in 0 until count) {
                    canvas.drawCircle(cxs[i], cys[i], uniformR, fillPaint)
                    if (drawStroke) {
                        canvas.drawCircle(cxs[i], cys[i], uniformR, strokePaint)
                    }
                }
            }

            override fun setAlpha(alpha: Int) {
                fillPaint.alpha = alpha
            }

            override fun setColorFilter(colorFilter: ColorFilter?) {
                fillPaint.colorFilter = colorFilter
            }

            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        }

        internal val circularAvatarOutline = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                val padL = view.paddingLeft
                val padT = view.paddingTop
                val padR = view.paddingRight
                val padB = view.paddingBottom
                var boxL = padL
                var boxT = padT
                var boxW = (view.width - padL - padR).coerceAtLeast(0)
                var boxH = (view.height - padT - padB).coerceAtLeast(0)
                if (boxW <= 0 || boxH <= 0) return

                if (view is ImageView && view.scaleType != ImageView.ScaleType.FIT_XY) {
                    val d = view.drawable
                    if (d != null) {
                        val db = d.bounds
                        if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
                            val rect = RectF(0f, 0f, d.intrinsicWidth.toFloat(), d.intrinsicHeight.toFloat())
                            view.imageMatrix?.mapRect(rect)
                            val dl = (padL + rect.left).toInt().coerceIn(padL, view.width - padR)
                            val dt = (padT + rect.top).toInt().coerceIn(padT, view.height - padB)
                            val dr = (padL + rect.right).toInt().coerceIn(dl, view.width - padR)
                            val dbY = (padT + rect.bottom).toInt().coerceIn(dt, view.height - padB)
                            val dw = dr - dl
                            val dh = dbY - dt
                            if (dw >= (boxW * 0.50f).toInt() && dh >= (boxH * 0.50f).toInt()) {
                                boxL = dl
                                boxT = dt
                                boxW = dw
                                boxH = dh
                            }
                        } else if (!db.isEmpty && db.width() in (boxW * 0.50f).toInt() until boxW &&
                            db.height() in (boxH * 0.50f).toInt() until boxH
                        ) {
                            boxL = padL + db.left
                            boxT = padT + db.top
                            boxW = db.width()
                            boxH = db.height()
                        }
                    }
                }

                val size = min(boxW, boxH)
                if (size > 0) {
                    val left = boxL + (boxW - size) / 2
                    val top = boxT + (boxH - size) / 2
                    val pct = cachedGlobalAvatarRadiusPct.coerceIn(0, 50)
                    if (pct >= 49) {
                        outline.setOval(left, top, left + size, top + size)
                    } else {
                        val r = size * (pct / 100f)
                        outline.setRoundRect(left, top, left + size, top + size, r)
                    }
                }
            }
        }

        internal fun applyUnifiedAvatarClip(iv: View) {
            if (iv.getTag(TAG_KEY_AVATAR_MASK) == null) {
                iv.setTag(TAG_KEY_AVATAR_MASK, iv.outlineProvider to iv.clipToOutline)
                modifiedViews.add(iv)
            }
            if (iv.outlineProvider !== circularAvatarOutline) {
                iv.outlineProvider = circularAvatarOutline
            }
            if (!iv.clipToOutline) {
                iv.clipToOutline = true
            }
            val dId = if (iv is ImageView) System.identityHashCode(iv.drawable) else 0
            val sig = (cachedGlobalAvatarRadiusPct shl 16) xor (dId and 0xFFFF) xor (iv.width shl 4)
            if (iv.getTag(TAG_KEY_AVATAR_RAD) != sig) {
                iv.setTag(TAG_KEY_AVATAR_RAD, sig)
                iv.invalidateOutline()
            }
        }

        private class AvatarInnerEdgeFeatherDrawable(
            private var rimColor: Int
        ) : Drawable() {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            private var lastR = -1f
            private var lastColor = 0

            fun updateColor(c: Int): Boolean {
                if (rimColor == c) return false
                rimColor = c
                lastR = -1f
                return true
            }

            override fun draw(canvas: Canvas) {
                if (cachedGlobalAvatarRadiusPct < 45) return
                val b = bounds
                if (b.isEmpty) return
                val cx = b.exactCenterX()
                val cy = b.exactCenterY()
                val r = min(b.width(), b.height()) * 0.5f
                if (r <= 4f) return
                if (r != lastR || lastColor != rimColor) {
                    lastR = r
                    lastColor = rimColor
                    val rgb = rimColor and 0x00FFFFFF
                    val innerStop = ((r - 2.2f) / r).coerceIn(0.85f, 0.985f)
                    val midStop = ((r - 1.0f) / r).coerceIn(innerStop, 0.995f)
                    paint.shader = RadialGradient(
                        cx, cy, r,
                        intArrayOf(rgb, (0x24 shl 24) or rgb, (0x5A shl 24) or rgb),
                        floatArrayOf(innerStop, midStop, 1.0f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(cx, cy, r, paint)
            }

            override fun setAlpha(alpha: Int) {
                paint.alpha = alpha
            }

            override fun setColorFilter(colorFilter: ColorFilter?) {
                paint.colorFilter = colorFilter
            }

            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        }

        private class AvatarOuterEdgeBlurDrawable(
            avatar: View,
            private var haloColor: Int
        ) : Drawable() {
            private val avatarRef = WeakReference(avatar)
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            private var lastCx = -1f
            private var lastCy = -1f
            private var lastR = -1f
            private var lastColor = 0

            fun updateColor(c: Int): Boolean {
                if (haloColor == c) return false
                haloColor = c
                lastR = -1f
                return true
            }

            override fun draw(canvas: Canvas) {
                if (cachedGlobalAvatarRadiusPct < 45) return
                val av = avatarRef.get() ?: return
                val aw = av.width
                val ah = av.height
                if (aw <= 0 || ah <= 0) return
                val cx = av.left + aw * 0.5f
                val cy = av.top + ah * 0.5f
                val baseR = min(aw, ah) * 0.5f

                val blurSpread = 2.4f
                val outerR = baseR + blurSpread
                if (cx != lastCx || cy != lastCy || outerR != lastR || lastColor != haloColor) {
                    lastCx = cx
                    lastCy = cy
                    lastR = outerR
                    lastColor = haloColor
                    val rgb = haloColor and 0x00FFFFFF
                    val sEdge = (baseR / outerR).coerceIn(0.80f, 0.99f)
                    val sBlur1 = ((baseR + 1.0f) / outerR).coerceIn(sEdge, 0.995f)
                    paint.shader = RadialGradient(
                        cx, cy, outerR,
                        intArrayOf(
                            (0x52 shl 24) or rgb,
                            (0x48 shl 24) or rgb,
                            (0x22 shl 24) or rgb,
                            rgb
                        ),
                        floatArrayOf(0f, sEdge, sBlur1, 1.0f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(cx, cy, outerR, paint)
            }

            override fun setAlpha(alpha: Int) {
                paint.alpha = alpha
            }

            override fun setColorFilter(colorFilter: ColorFilter?) {
                paint.colorFilter = colorFilter
            }

            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        }

        private class MaterialTonalCircleDrawable(
            fillColor: Int,
            private val dp: Float
        ) : Drawable() {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = fillColor
            }

            fun updateColor(newColor: Int): Boolean {
                if (paint.color == newColor) return false
                paint.color = newColor
                return true
            }

            override fun draw(canvas: Canvas) {
                if (cachedGlobalAvatarRadiusPct < 45) return
                val b = bounds
                if (b.isEmpty) return
                val r = min(b.width(), b.height()) * 0.5f - 4f * dp
                if (r > 4f * dp) {
                    canvas.drawCircle(b.exactCenterX(), b.exactCenterY(), min(r, 20f * dp), paint)
                }
            }

            override fun setAlpha(alpha: Int) {
                paint.alpha = alpha
            }

            override fun setColorFilter(colorFilter: ColorFilter?) {
                paint.colorFilter = colorFilter
            }

            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        }

        private class ColorLockedPaint(orig: Paint, @Volatile var lockedColor: Int) : Paint(orig) {
            init {
                super.setColor(lockedColor)
            }

            fun updateLockedColor(c: Int) {
                lockedColor = c
                super.setColor(c)
            }

            override fun setColor(color: Int) {
                super.setColor(lockedColor)
            }
        }

        private class LockedTransparentPaint : Paint() {
            init {
                super.setColor(Color.TRANSPARENT)
                super.setAlpha(0)
                super.setShader(null)
            }

            override fun setColor(color: Int) {
                super.setColor(Color.TRANSPARENT)
            }

            override fun setAlpha(a: Int) {
                super.setAlpha(0)
            }

            override fun setARGB(a: Int, r: Int, g: Int, b: Int) {
                super.setARGB(0, 0, 0, 0)
            }

            override fun setShader(shader: Shader?): Shader? = super.setShader(null)
        }

        private class MomentsTwoDotsDrawable(private val dotColor: Int, private val dp: Float) : Drawable() {
            private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val path = Path()
            private val rect = RectF()

            override fun draw(canvas: Canvas) {
                if (cachedGlobalAvatarRadiusPct < 45) return
                val b = bounds
                if (b.isEmpty) return
                val size = min(b.width(), b.height()).toFloat().coerceAtLeast(18f * dp)
                com.example.dx.ui.DotLineIcons.draw(
                    canvas, com.example.dx.ui.DotLineGlyph.MORE,
                    b.exactCenterX(), b.exactCenterY(), size,
                    dotColor, strokePaint, fillPaint, path, rect
                )
            }

            override fun setAlpha(alpha: Int) {
                strokePaint.alpha = alpha
                fillPaint.alpha = alpha
            }

            override fun setColorFilter(colorFilter: ColorFilter?) {
                strokePaint.colorFilter = colorFilter
                fillPaint.colorFilter = colorFilter
            }

            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        }

        fun backgroundsDir(baseDir: File?): File? = baseDir?.let { File(it, "backgrounds") }

        fun triggerBannerWeatherAlertTest(ctx: Context): Boolean {
            val snap = WeChatRealDataProvider.triggerTestWeatherAlert(ctx)
            var hit = false
            val states = synchronized(navStateByDecor) { navStateByDecor.values.toList() }
            for (st in states) {
                val b = st.bannerRef.get() ?: continue
                b.post {
                    b.updateWeather(snap, alertEnabled = true, forceReplayAlert = true)
                }
                hit = true
            }
            return hit
        }

        fun registerLiveActivity(activity: Activity) {
            if (shouldApplyToActivity(activity)) {
                trackedActivities.add(activity)
            }
        }

        fun reloadBackground(
            assetLoader: ModuleAssetLoader? = lastAssetLoader,
            dataDir: File? = lastDataDir
        ): BgPack? {
            if (assetLoader != null) lastAssetLoader = assetLoader
            if (dataDir != null) lastDataDir = dataDir

            val dir = backgroundsDir(lastDataDir)
            if (dir != null && !dir.exists()) {
                try {
                    dir.mkdirs()
                } catch (_: Throwable) {
                }
            }

            val customFile = resolveCustomWallpaperFile(lastConfig, dir)
            preBlurredWallpaperCache.clear()
            cachedMonetBg = null
            val pack = if (customFile != null) {
                val bmp = decodeSampledFile(customFile, 1440, 3200)
                if (bmp != null) BgPack(bmp, "自定义(${customFile.name})", createBlurredWallpaper(bmp)) else null
            } else {
                val bmp = loadPaperBaseBitmap(lastAssetLoader)
                if (bmp != null) BgPack(bmp, "内置皱纸原图", createBlurredWallpaper(bmp)) else null
            }

            if (pack != null) {
                currentPack = pack
                DxLog.i(TAG, "Loaded global background: ${pack.sourceLabel} (${pack.bitmap.width}x${pack.bitmap.height})")
            } else {
                DxLog.e(TAG, "Failed loading global background (custom=${customFile?.name})")
            }
            return pack
        }

        fun refreshAllLiveActivities(config: DxConfig? = lastConfig) {
            if (config != null) lastConfig = config
            val cfg = lastConfig ?: return
            lastConfigCacheSyncMs = 0L
            syncHotConfigCache(cfg)
            lastSysBarSyncByWindow.clear()
            val acts = synchronized(trackedActivities) { trackedActivities.toList() }
            for (act in acts) {
                if (!act.isFinishing && !act.isDestroyed) {
                    act.runOnUiThread {
                        if (cfg.isFeatureEnabled("global_bg")) {
                            applyToActivity(act, cfg)
                        } else {
                            revertActivity(act)
                        }
                    }
                }
            }
        }

        private fun resolveCustomWallpaperFile(config: DxConfig?, dir: File?): File? {
            val configured = config?.getCustomWallpaperPath().orEmpty()
            if (configured.isNotBlank()) {
                val f = File(configured)
                if (f.isFile && f.length() > 1024L) return f
            }
            if (dir != null && dir.isDirectory) {
                val managed = File(dir, CUSTOM_WALLPAPER_FILENAME)
                if (managed.isFile && managed.length() > 1024L) return managed
            }
            return findCustomBgFile(dir)
        }

        private fun loadPaperBaseBitmap(assetLoader: ModuleAssetLoader? = lastAssetLoader): Bitmap? {
            val cached = cachedPaperBase
            if (cached != null && !cached.isRecycled) return cached
            val loader = assetLoader ?: lastAssetLoader ?: return null
            val bytes = loader.readAssetBytes(ASSET_PAPER_BASE) ?: return null
            val bmp = decodeSampledBytes(bytes, 1080, 2400) ?: return null
            cachedPaperBase = bmp
            return bmp
        }

        internal fun hasCustomWallpaper(config: DxConfig?, dataDir: File? = lastDataDir): Boolean =
            resolveCustomWallpaperFile(config, backgroundsDir(dataDir)) != null

        internal fun loadCustomWallpaperThumbnail(config: DxConfig?, dataDir: File? = lastDataDir): Bitmap? {
            val f = resolveCustomWallpaperFile(config, backgroundsDir(dataDir)) ?: return null
            return decodeSampledFile(f, 320, 320)
        }

        internal fun clearCustomWallpaper(config: DxConfig, dataDir: File? = lastDataDir) {
            val oldPath = config.getCustomWallpaperPath()
            if (oldPath.isNotBlank()) {
                try { File(oldPath).delete() } catch (_: Throwable) {}
            }
            backgroundsDir(dataDir)?.let { dir ->
                try {
                    dir.listFiles()?.forEach { f ->
                        if (f.isFile && f.name.startsWith("custom_wallpaper")) {
                            try { f.delete() } catch (_: Throwable) {}
                        }
                    }
                } catch (_: Throwable) {
                }
            }
            config.setCustomWallpaperPath("")
            config.setCustomMonetSeed(0)
            cachedMonet = null
            cachedMonetBg = null
            preBlurredWallpaperCache.clear()
            reloadBackground(lastAssetLoader, dataDir ?: lastDataDir)
            refreshAllLiveActivities(config)
        }

        @Suppress("DEPRECATION")
        internal fun launchCustomWallpaperPicker(
            activity: Activity,
            config: DxConfig,
            dataDir: File? = lastDataDir,
            onApplied: (Int) -> Unit
        ) {
            if (dataDir != null) lastDataDir = dataDir
            lastConfig = config
            pendingWallpaperPickerConfig = config
            pendingWallpaperPickerCallback = onApplied

            val intents = ArrayList<Intent>(3)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intents.add(Intent(MediaStore.ACTION_PICK_IMAGES).apply {
                    type = "image/*"
                })
            }
            intents.add(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            })
            intents.add(Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            })

            for (intent in intents) {
                try {
                    activity.startActivityForResult(intent, REQ_PICK_CUSTOM_WALLPAPER)
                    return
                } catch (_: Throwable) {
                }
            }
            pendingWallpaperPickerCallback = null
            Toast.makeText(activity, "未能拉起系统相册选择器", Toast.LENGTH_SHORT).show()
        }

        @Suppress("DEPRECATION")
        internal fun launchBubblePicker(
            activity: Activity,
            isSend: Boolean,
            dataDir: File? = lastDataDir,
            onImported: () -> Unit
        ) {
            if (dataDir != null) lastDataDir = dataDir
            pendingBubblePickerDataDir = dataDir ?: lastDataDir
            pendingBubblePickerCallback = onImported
            val reqCode = if (isSend) REQ_PICK_BUBBLE_TO else REQ_PICK_BUBBLE_FROM
            val intents = listOf(
                Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/png", "image/webp", "image/*"))
                },
                Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                }
            )
            for (intent in intents) {
                try {
                    activity.startActivityForResult(intent, reqCode)
                    return
                } catch (_: Throwable) {
                }
            }
            pendingBubblePickerCallback = null
            Toast.makeText(activity, "未能拉起系统文件/媒体选择器", Toast.LENGTH_SHORT).show()
        }

        @Suppress("DEPRECATION")
        internal fun launchCustomFontPicker(
            activity: Activity,
            config: DxConfig,
            onImported: (String) -> Unit
        ) {
            lastConfig = config
            pendingFontPickerConfig = config
            pendingFontPickerCallback = onImported
            val intents = listOf(
                Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    putExtra(
                        Intent.EXTRA_MIME_TYPES,
                        arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/octet-stream", "*/*")
                    )
                },
                Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
            )
            for (intent in intents) {
                try {
                    activity.startActivityForResult(intent, REQ_PICK_CUSTOM_FONT)
                    return
                } catch (_: Throwable) {
                }
            }
            pendingFontPickerCallback = null
            Toast.makeText(activity, "未能拉起系统文件管理器", Toast.LENGTH_SHORT).show()
        }

        internal fun handleWallpaperPickerResult(
            activity: Activity,
            requestCode: Int,
            resultCode: Int,
            data: Intent?
        ): Boolean {
            if (requestCode == REQ_PICK_BUBBLE_FROM || requestCode == REQ_PICK_BUBBLE_TO) {
                val cb = pendingBubblePickerCallback
                val appCtx = activity.applicationContext ?: activity
                val dir = pendingBubblePickerDataDir
                    ?: lastDataDir
                    ?: com.example.dx.infra.FeatureState.resolveBaseDir(appCtx)
                pendingBubblePickerCallback = null
                pendingBubblePickerDataDir = null
                val uri: Uri? = data?.data ?: data?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                if (resultCode != Activity.RESULT_OK || uri == null) return true
                val isSend = (requestCode == REQ_PICK_BUBBLE_TO)
                Thread({
                    val (ok, msg) = com.example.dx.feature.bubbleTheme.BubbleThemeFeature.importBubbleFromUri(
                        ctx = appCtx,
                        uri = uri,
                        isSend = isSend,
                        dataDir = dir,
                        assetLoader = lastAssetLoader
                    )
                    activity.runOnUiThread {
                        Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
                        if (ok) cb?.invoke()
                    }
                }, "dx-bubble-import").start()
                return true
            }

            if (requestCode == REQ_PICK_CUSTOM_FONT) {
                val cb = pendingFontPickerCallback
                val cfg = pendingFontPickerConfig ?: lastConfig
                pendingFontPickerCallback = null
                pendingFontPickerConfig = null
                val uri: Uri? = data?.data ?: data?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                if (resultCode != Activity.RESULT_OK || uri == null) return true
                val appCtx = activity.applicationContext ?: activity
                Thread({
                    val (styleId, msg) = DxFontManager.importCustomFontFromUri(appCtx, uri)
                    activity.runOnUiThread {
                        if (styleId != null && cfg != null) {
                            cfg.setAppFontStyle(styleId)
                            DxFontManager.onFontSettingChanged(styleId)
                            if (cfg.isFeatureEnabled("global_bg")) {
                                refreshAllLiveActivities(cfg)
                            }
                            cb?.invoke(styleId)
                        }
                        Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
                    }
                }, "dx-font-import").start()
                return true
            }

            if (requestCode != REQ_PICK_CUSTOM_WALLPAPER) return false
            val cb = pendingWallpaperPickerCallback
            val cfg = pendingWallpaperPickerConfig ?: lastConfig
            pendingWallpaperPickerCallback = null
            pendingWallpaperPickerConfig = null

            val uri: Uri? = data?.data ?: run {
                val clip = data?.clipData
                if (clip != null && clip.itemCount > 0) clip.getItemAt(0)?.uri else null
            }
            if (resultCode != Activity.RESULT_OK || uri == null || cfg == null) {
                return true
            }
            val appCtx = activity.applicationContext
            val targetDir = backgroundsDir(lastDataDir)
                ?: File(appCtx.filesDir, "dx_backgrounds")

            Thread({
                try {
                    if (!targetDir.exists()) targetDir.mkdirs()
                    val decoded = decodeSampledUri(appCtx, uri, 1440, 3200)
                    if (decoded == null) {
                        activity.runOnUiThread {
                            Toast.makeText(activity, "读取所选图片失败，请换一张图片重试", Toast.LENGTH_SHORT).show()
                        }
                        return@Thread
                    }
                    val stamp = System.currentTimeMillis()
                    val outFile = File(targetDir, "custom_wallpaper_$stamp.jpg")
                    FileOutputStream(outFile).use { fos ->
                        decoded.compress(Bitmap.CompressFormat.JPEG, 92, fos)
                        fos.fd.sync()
                    }

                    try {
                        targetDir.listFiles()?.forEach { old ->
                            if (old.isFile && old.name.startsWith("custom_wallpaper") && old.absolutePath != outFile.absolutePath) {
                                try { old.delete() } catch (_: Throwable) {}
                            }
                        }
                    } catch (_: Throwable) {
                    }

                    cfg.setCustomWallpaperPath(outFile.absolutePath)
                    cfg.setCustomMonetSeed(0)

                    cachedMonet = null
                    preBlurredWallpaperCache.clear()
                    cachedMonetBg = "custom:${outFile.absolutePath}:${outFile.lastModified()}:$stamp" to decoded
                    currentPack = BgPack(decoded, "自定义壁纸", createBlurredWallpaper(decoded))
                    DxLog.i(TAG, "Custom wallpaper applied (${decoded.width}x${decoded.height}) -> ${outFile.name}")

                    activity.runOnUiThread {
                        if (cfg.isFeatureEnabled("global_bg")) {
                            refreshAllLiveActivities(cfg)
                        }
                        cb?.invoke(0)
                        Toast.makeText(activity, "已应用自定义壁纸", Toast.LENGTH_SHORT).show()
                    }
                } catch (t: Throwable) {
                    DxLog.e(TAG, "Custom wallpaper import failed: ${t.message}", t)
                    activity.runOnUiThread {
                        Toast.makeText(activity, "导入壁纸失败：${t.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }, "dx-wallpaper-import").start()
            return true
        }

        private fun decodeSampledUri(ctx: Context, uri: Uri, reqW: Int, reqH: Int): Bitmap? {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                try {
                    val source = android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri)
                    return android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                        val srcW = info.size.width
                        val srcH = info.size.height
                        if (srcW > 0 && srcH > 0 && (srcW > reqW || srcH > reqH)) {
                            val scale = min(reqW.toFloat() / srcW.toFloat(), reqH.toFloat() / srcH.toFloat())
                            val dstW = (srcW * scale).toInt().coerceAtLeast(1)
                            val dstH = (srcH * scale).toInt().coerceAtLeast(1)
                            decoder.setTargetSize(dstW, dstH)
                        }
                    }
                } catch (t: Throwable) {
                    DxLog.w(TAG, "ImageDecoder decodeSampledUri fallback to BitmapFactory: ${t.message}")
                }
            }
            return try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                ctx.contentResolver.openInputStream(uri)?.use { ins ->
                    BitmapFactory.decodeStream(ins, null, bounds)
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, reqW, reqH)
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                ctx.contentResolver.openInputStream(uri)?.use { ins ->
                    BitmapFactory.decodeStream(ins, null, opts)
                }
            } catch (t: Throwable) {
                DxLog.w(TAG, "decodeSampledUri failed: ${t.message}")
                null
            }
        }

        private fun findCustomBgFile(dir: File?): File? {
            if (dir == null || !dir.isDirectory) return null
            for (name in listOf("bg.jpg", "bg.png", "bg.webp", "wallpaper.jpg", "wallpaper.png", "wallpaper.webp")) {
                val f = File(dir, name)
                if (f.isFile && f.length() > 1024L) return f
            }
            return null
        }

        private fun decodeSampledFile(file: File, reqW: Int, reqH: Int): Bitmap? {
            return try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, reqW, reqH)
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeFile(file.absolutePath, opts)
            } catch (t: Throwable) {
                DxLog.w(TAG, "decodeSampledFile failed: ${t.message}")
                null
            }
        }

        private fun decodeSampledBytes(bytes: ByteArray, reqW: Int, reqH: Int): Bitmap? {
            return try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, reqW, reqH)
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            } catch (t: Throwable) {
                DxLog.w(TAG, "decodeSampledBytes failed: ${t.message}")
                null
            }
        }

        private fun computeInSampleSize(w: Int, h: Int, reqW: Int, reqH: Int): Int {
            var sample = 1
            if (w > 0 && h > 0) {
                while ((w / (sample * 2)) >= reqW && (h / (sample * 2)) >= reqH) {
                    sample *= 2
                }
            }
            return sample
        }

        private fun createBlurredWallpaper(src: Bitmap): Bitmap? {
            return try {
                val sw = src.width
                val sh = src.height
                if (sw <= 0 || sh <= 0) return null
                val maxSide = 260f
                val scale = min(maxSide / sw, maxSide / sh).coerceAtMost(1f)
                val bw = (sw * scale).toInt().coerceAtLeast(16)
                val bh = (sh * scale).toInt().coerceAtLeast(16)
                val small = Bitmap.createScaledBitmap(src, bw, bh, true)
                val out = if (small.config == Bitmap.Config.ARGB_8888 && small.isMutable) {
                    small
                } else {
                    small.copy(Bitmap.Config.ARGB_8888, true).also {
                        if (small !== src) small.recycle()
                    }
                }
                val pix = IntArray(bw * bh)
                val tmp = IntArray(bw * bh)
                out.getPixels(pix, 0, bw, 0, 0, bw, bh)
                val radius = 4
                val div = radius * 2 + 1
                repeat(2) {

                    for (y in 0 until bh) {
                        val row = y * bw
                        var rSum = 0; var gSum = 0; var bSum = 0
                        for (dx in -radius..radius) {
                            val c = pix[row + dx.coerceIn(0, bw - 1)]
                            rSum += (c ushr 16) and 0xFF
                            gSum += (c ushr 8) and 0xFF
                            bSum += c and 0xFF
                        }
                        for (x in 0 until bw) {
                            tmp[row + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                            val rem = pix[row + (x - radius).coerceIn(0, bw - 1)]
                            val add = pix[row + (x + radius + 1).coerceIn(0, bw - 1)]
                            rSum += ((add ushr 16) and 0xFF) - ((rem ushr 16) and 0xFF)
                            gSum += ((add ushr 8) and 0xFF) - ((rem ushr 8) and 0xFF)
                            bSum += (add and 0xFF) - (rem and 0xFF)
                        }
                    }

                    for (x in 0 until bw) {
                        var rSum = 0; var gSum = 0; var bSum = 0
                        for (dy in -radius..radius) {
                            val c = tmp[dy.coerceIn(0, bh - 1) * bw + x]
                            rSum += (c ushr 16) and 0xFF
                            gSum += (c ushr 8) and 0xFF
                            bSum += c and 0xFF
                        }
                        for (y in 0 until bh) {
                            pix[y * bw + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                            val rem = tmp[(y - radius).coerceIn(0, bh - 1) * bw + x]
                            val add = tmp[(y + radius + 1).coerceIn(0, bh - 1) * bw + x]
                            rSum += ((add ushr 16) and 0xFF) - ((rem ushr 16) and 0xFF)
                            gSum += ((add ushr 8) and 0xFF) - ((rem ushr 8) and 0xFF)
                            bSum += (add and 0xFF) - (rem and 0xFF)
                        }
                    }
                }
                out.setPixels(pix, 0, bw, 0, 0, bw, bh)
                out
            } catch (t: Throwable) {
                DxLog.w(TAG, "createBlurredWallpaper failed: ${t.message}")
                null
            }
        }

        internal fun isSecurePayActivityDescriptor(name: String, extraStr: String = ""): Boolean {
            if (name.contains("Offline", ignoreCase = true) ||
                name.contains(".plugin.collect.", ignoreCase = true) ||
                name.contains("CollectMainUI", ignoreCase = true) ||
                name.contains("CollectHKMainUI", ignoreCase = true) ||
                name.contains("CollectQrCode", ignoreCase = true) ||
                name.contains("WalletBalance", ignoreCase = true) ||
                name.contains(".plugin.wallet.balance.", ignoreCase = true) ||
                name.contains("WalletIndexUI", ignoreCase = true) ||
                name.contains("WalletBaseUI", ignoreCase = true) ||
                name.contains("WalletLqt", ignoreCase = true) ||
                name.contains(".lqt.", ignoreCase = true) ||
                name.contains(".plugin.remittance.", ignoreCase = true) ||
                name.contains("Remittance", ignoreCase = true) ||
                name.contains("WalletPay", ignoreCase = true) ||
                name.contains("WalletCheckPwd", ignoreCase = true) ||
                name.contains("WalletOrderInfo", ignoreCase = true) ||
                name.contains("WalletBalanceFetch", ignoreCase = true) ||
                name.contains("WalletBalanceSave", ignoreCase = true) ||
                name.contains("F2fDynamicCode", ignoreCase = true) ||
                name.startsWith("com.tencent.kinda.") ||
                name.endsWith("UIPageFragmentActivity")
            ) {
                return true
            }
            if (extraStr.isNotEmpty() && (
                extraStr.contains("offline", ignoreCase = true) ||
                extraStr.contains("f2f", ignoreCase = true) ||
                extraStr.contains("qrcode", ignoreCase = true) ||
                extraStr.contains("qr_code", ignoreCase = true) ||
                extraStr.contains("coin_purse", ignoreCase = true) ||
                extraStr.contains("pay_code", ignoreCase = true) ||
                extraStr.contains("collect", ignoreCase = true) ||
                extraStr.contains("receive_qr", ignoreCase = true) ||
                extraStr.contains("remittance", ignoreCase = true) ||
                extraStr.contains("transfer", ignoreCase = true) ||
                extraStr.contains("lqt", ignoreCase = true)
            )) {
                return true
            }
            return false
        }

        private fun isSecurePayCodeActivity(activity: Activity): Boolean {
            val name = activity.javaClass.name
            val flags = try {
                activity.window?.attributes?.flags ?: 0
            } catch (_: Throwable) {
                0
            }
            if ((flags and WindowManager.LayoutParams.FLAG_SECURE) != 0) return true
            val extraStr = if (name.endsWith("UIPageFragmentActivity")) {
                try {
                    activity.intent?.extras?.let { b ->
                        b.keySet().joinToString(" ") { k -> "$k=${b.get(k)}" }
                    }.orEmpty()
                } catch (_: Throwable) {
                    ""
                }
            } else {
                ""
            }
            return isSecurePayActivityDescriptor(name, extraStr)
        }

        private fun isWalletOrPayActivity(activity: Activity): Boolean {
            val name = activity.javaClass.name
            return isSecurePayCodeActivity(activity) ||
                name.contains("Wallet", ignoreCase = true) ||
                name.contains("Kinda", ignoreCase = true) ||
                name.contains("CollectMainUI", ignoreCase = true) ||
                name.contains("MallIndexUI", ignoreCase = true) ||
                name.contains(".plugin.wallet", ignoreCase = true) ||
                name.contains(".plugin.offline.", ignoreCase = true) ||
                name.contains(".plugin.collect.", ignoreCase = true) ||
                name.contains(".plugin.remittance.", ignoreCase = true) ||
                name.endsWith("PayUI")
        }

        private fun ensureSolidOpaqueWalletBackdrop(activity: Activity) {
            try {
                val win = activity.window ?: return
                val attrs = win.attributes
                if (win.isFloating) return
                val isDimDialog = attrs != null &&
                    ((attrs.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND) != 0) &&
                    attrs.dimAmount > 0.05f &&
                    attrs.height != WindowManager.LayoutParams.MATCH_PARENT
                if (isDimDialog) return

                val decor = win.decorView as? ViewGroup ?: return
                val solidColor = if (isNightMode(activity)) 0xFF111111.toInt() else Color.WHITE

                fun isTransparentOrStripped(bg: Drawable?): Boolean =
                    bg == null ||
                        bg is TransparentSentinelDrawable ||
                        bg is GlobalBgBackdropDrawable ||
                        (bg is ColorDrawable && Color.alpha(bg.color) < 255)

                if (isTransparentOrStripped(decor.background)) {
                    win.setBackgroundDrawable(ColorDrawable(solidColor))
                }
                if (decor.willNotDraw()) decor.setWillNotDraw(false)

                if (decor.childCount > 0) {
                    val child0 = decor.getChildAt(0)
                    if (child0 != null && isTransparentOrStripped(child0.background)) {
                        child0.setBackgroundColor(solidColor)
                    }
                }

                val content = decor.findViewById<View>(android.R.id.content)
                if (content != null) {
                    if (isTransparentOrStripped(content.background)) {
                        content.setBackgroundColor(solidColor)
                    }
                    if (content is ViewGroup && content.childCount > 0) {
                        val rootContent = content.getChildAt(0)
                        if (rootContent != null) {
                            if (isTransparentOrStripped(rootContent.background)) {
                                rootContent.setBackgroundColor(solidColor)
                            }
                            if (rootContent is ViewGroup && rootContent.javaClass.name.endsWith("SwipeBackLayout")) {
                                for (i in 0 until rootContent.childCount) {
                                    val swChild = rootContent.getChildAt(i) ?: continue
                                    if (isTransparentOrStripped(swChild.background)) {
                                        swChild.setBackgroundColor(solidColor)
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (_: Throwable) {
            }
        }

        internal fun shouldApplyToActivity(activity: Activity): Boolean {
            val name = activity.javaClass.name
            if (!name.startsWith("com.tencent.mm.")) return false
            if (SKIPPED_ACTIVITY_KEYWORDS.any { name.contains(it, ignoreCase = true) }) return false
            if (isSecurePayCodeActivity(activity)) return false
            return true
        }

        private fun isNightMode(ctx: Context): Boolean =
            (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

        private fun isDarkCardTheme(config: DxConfig? = lastConfig): Boolean = true

        private fun wantMonetDark(ctx: Context, config: DxConfig? = lastConfig): Boolean {
            return when (config?.getGlobalBgMonetMode() ?: DxConfig.MONET_MODE_DARK) {
                DxConfig.MONET_MODE_LIGHT -> false
                DxConfig.MONET_MODE_AUTO -> isNightMode(ctx)
                else -> true
            }
        }

        internal fun resolveMonetScheme(ctx: Context, config: DxConfig? = lastConfig): MaterialMonetScheme {
            val presetId = config?.getDotLineAccent() ?: DxConfig.ACCENT_INK
            val dark = wantMonetDark(ctx, config)
            val customSeed = if (presetId == DxConfig.ACCENT_CUSTOM_RGB) {
                config?.getDotLineCustomAccentRgb() ?: 0xFF2563EB.toInt()
            } else 0
            val cached = cachedMonet
            if (cached != null && cached.presetId == presetId && cached.dark == dark && cached.customSeed == customSeed) {
                return cached.scheme
            }
            val built = MaterialMonetPalette.resolve(ctx, presetId, dark, customSeed)
            cachedMonet = CachedMonet(presetId, dark, 0, customSeed, built)
            DxLog.i(
                TAG,
                "DotLine UI scheme resolved: ${built.displayName}(dark=${built.isDark}) " +
                    "canvas=${MaterialMonetPalette.formatHex(built.canvasSurface)} " +
                    "card=${MaterialMonetPalette.formatHex(built.cardSurface)} " +
                    "primary=${MaterialMonetPalette.formatHex(built.primary)}"
            )
            return built
        }

        internal fun resolveMonetBgBitmap(
            scheme: MaterialMonetScheme?,
            assetLoader: ModuleAssetLoader? = lastAssetLoader,
            config: DxConfig? = lastConfig
        ): Bitmap? {
            if (scheme == null) return null
            if (assetLoader != null && lastAssetLoader == null) {
                lastAssetLoader = assetLoader
            }

            val customFile = resolveCustomWallpaperFile(config ?: lastConfig, backgroundsDir(lastDataDir))
                ?: return null
            val cacheKey = "custom:${customFile.absolutePath}:${customFile.lastModified()}"
            val cached = cachedMonetBg
            if (cached != null && cached.first == cacheKey && !cached.second.isRecycled) {
                return cached.second
            }
            val bmp = decodeSampledFile(customFile, 1440, 3200)
            if (bmp != null) {
                cachedMonetBg = cacheKey to bmp
                DxLog.i(TAG, "Loaded custom wallpaper: ${customFile.name} (${bmp.width}x${bmp.height})")
                return bmp
            }
            return null
        }

        private fun currentMonetIfSolid(ctx: Context, config: DxConfig? = lastConfig): MaterialMonetScheme? =
            if (isDarkCardTheme(config)) resolveMonetScheme(ctx, config) else null

        private fun isEffectiveDark(ctx: Context, config: DxConfig? = lastConfig): Boolean =
            if (isDarkCardTheme(config)) wantMonetDark(ctx, config) else isNightMode(ctx)

        private fun barTintFor(effectiveDark: Boolean, darkCard: Boolean, scheme: MaterialMonetScheme? = null): Int = when {
            darkCard && scheme != null -> scheme.topAppBarSurface
            darkCard -> 0xFF111111.toInt()
            effectiveDark -> 0x58000000
            else -> 0x58FFFFFF
        }

        private fun syncWindowSystemBars(
            activity: Activity,
            darkCard: Boolean,
            scheme: MaterialMonetScheme?,
            sysNight: Boolean,
            state: FloatingNavState? = null,
            force: Boolean = false
        ) {
            try {
                val win = activity.window ?: return
                val decor = win.decorView as? ViewGroup
                val navBgView = decor?.findViewById<View>(android.R.id.navigationBarBackground)
                val statusBgView = decor?.findViewById<View>(android.R.id.statusBarBackground)
                val wantLightBar = if (darkCard && scheme != null) !scheme.isDark else !sysNight
                val wantFlag = if (wantLightBar) 1 else 0
                val nowMs = SystemClock.uptimeMillis()

                @Suppress("DEPRECATION")
                val barsDirty = win.statusBarColor != Color.TRANSPARENT ||
                    win.navigationBarColor != Color.TRANSPARENT ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && win.navigationBarDividerColor != Color.TRANSPARENT) ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && win.isNavigationBarContrastEnforced) ||
                    (navBgView != null && navBgView.alpha > 0.01f) ||
                    (statusBgView != null && statusBgView.alpha > 0.01f)

                val packed = lastSysBarSyncByWindow[win]
                if (!force && !barsDirty && packed != null) {
                    val lastFlag = (packed and 1L).toInt()
                    val lastTs = packed ushr 1
                    if (lastFlag == wantFlag && (nowMs - lastTs) < 600L) {
                        return
                    }
                }
                lastSysBarSyncByWindow[win] = (nowMs shl 1) or wantFlag.toLong()

                val curFlags = win.attributes?.flags ?: 0
                if ((curFlags and WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS) == 0) {
                    win.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                }
                @Suppress("DEPRECATION")
                val translucentMask = WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION or
                    WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
                if ((curFlags and translucentMask) != 0) {
                    win.clearFlags(translucentMask)
                }
                @Suppress("DEPRECATION")
                if (win.statusBarColor != Color.TRANSPARENT) {
                    win.statusBarColor = Color.TRANSPARENT
                }
                @Suppress("DEPRECATION")
                if (win.navigationBarColor != Color.TRANSPARENT) {
                    win.navigationBarColor = Color.TRANSPARENT
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && win.navigationBarDividerColor != Color.TRANSPARENT) {
                    win.navigationBarDividerColor = Color.TRANSPARENT
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    if (win.isNavigationBarContrastEnforced) {
                        win.isNavigationBarContrastEnforced = false
                    }
                    if (win.isStatusBarContrastEnforced) {
                        win.isStatusBarContrastEnforced = false
                    }
                }

                if (navBgView != null) {
                    if (navBgView.alpha != 0f) navBgView.alpha = 0f
                    if (navBgView.background !is TransparentSentinelDrawable) {
                        navBgView.background = TransparentSentinelDrawable(Color.TRANSPARENT)
                    }
                }
                if (statusBgView != null) {
                    if (statusBgView.alpha != 0f) statusBgView.alpha = 0f
                    if (statusBgView.background !is TransparentSentinelDrawable) {
                        statusBgView.background = TransparentSentinelDrawable(Color.TRANSPARENT)
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && decor != null && activity.javaClass.simpleName == "LauncherUI") {
                    val navBottom = decor.rootWindowInsets?.getInsets(android.view.WindowInsets.Type.navigationBars())?.bottom ?: 0
                    if (navBottom > 0) {
                        val content = decor.findViewById<View>(android.R.id.content)
                        if (content != null && decor.height > 0 && content.bottom > 0 && (decor.height - content.bottom) >= navBottom - 2) {
                            win.setDecorFitsSystemWindows(false)
                        }
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val controller = win.insetsController
                    if (controller != null) {
                        val lightFlags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                        val curAppearance = controller.systemBarsAppearance
                        val wantAppearance = if (wantLightBar) lightFlags else 0
                        if (force || state?.lastSysBarLight != wantFlag || (curAppearance and lightFlags) != wantAppearance) {
                            controller.setSystemBarsAppearance(wantAppearance, lightFlags)
                            state?.lastSysBarLight = wantFlag
                        }
                    }
                }
            } catch (_: Throwable) {
            }
        }

        private fun installOrUpdateWindowBackdrop(activity: Activity, config: DxConfig): Boolean {
            val win = activity.window ?: return false
            val decor = win.decorView as? ViewGroup ?: return false
            val darkCard = isDarkCardTheme(config)
            val pack = currentPack
            if (pack == null && !darkCard) return false

            val sysNight = isNightMode(activity)
            val scheme = if (darkCard) resolveMonetScheme(activity, config) else null
            val effectiveDark = scheme?.isDark ?: sysNight
            val veilPct = config.getGlobalBgVeilPercent()
            val monetBmp = if (darkCard) resolveMonetBgBitmap(scheme) else null
            val edgeScrimOn = config.isWallpaperEdgeScrimEnabled()
            val blurLevel = config.getWallpaperBlurLevel()

            decor.findViewWithTag<View>(TAG_BG_LAYER)?.let { legacy ->
                if (legacy.parent === decor) decor.removeView(legacy)
            }

            val rootChild0 = if (decor.childCount > 0) decor.getChildAt(0) as? ViewGroup else null
            if (rootChild0 != null) {
                val existing0 = rootChild0.background as? GlobalBgBackdropDrawable
                val backdrop = existing0 ?: GlobalBgBackdropDrawable(activity.resources)
                backdrop.update(
                    bmp = pack?.bitmap,
                    night = effectiveDark,
                    veilPercent = veilPct,
                    darkCard = darkCard,
                    scheme = scheme,
                    monetBmp = monetBmp,
                    edgeScrim = edgeScrimOn,
                    wallpaperBlurLevel = blurLevel
                )

                if (rootChild0.background !== backdrop) {
                    if (rootChild0.getTag(TAG_KEY_ORIG_BG) == null && rootChild0.background !is GlobalBgBackdropDrawable) {
                        rootChild0.setTag(TAG_KEY_ORIG_BG, rootChild0.background ?: NullBgSentinel)
                        modifiedViews.add(rootChild0)
                    }
                    rootChild0.background = backdrop
                }
                if (rootChild0.willNotDraw()) {
                    rootChild0.setWillNotDraw(false)
                }

                val baseCol = backdrop.opaqueBaseColor()
                val curWinBg = decor.background
                if (curWinBg is GlobalBgBackdropDrawable || curWinBg == null ||
                    (curWinBg is ColorDrawable && curWinBg.color != baseCol)
                ) {
                    win.setBackgroundDrawable(ColorDrawable(baseCol))
                }
            } else {

                val existing = decor.background as? GlobalBgBackdropDrawable
                val backdrop = existing ?: GlobalBgBackdropDrawable(activity.resources)
                backdrop.update(
                    bmp = pack?.bitmap,
                    night = effectiveDark,
                    veilPercent = veilPct,
                    darkCard = darkCard,
                    scheme = scheme,
                    monetBmp = monetBmp,
                    edgeScrim = edgeScrimOn,
                    wallpaperBlurLevel = blurLevel
                )
                if (decor.background !== backdrop) {
                    win.setBackgroundDrawable(backdrop)
                }
                if (decor.willNotDraw()) {
                    decor.setWillNotDraw(false)
                }
            }
            return true
        }

        private fun ensurePreFrameBackdrop(activity: Activity, config: DxConfig) {
            if (!shouldApplyToActivity(activity)) return
            try {
                installOrUpdateWindowBackdrop(activity, config)
            } catch (_: Throwable) {
            }
        }

        private fun applyToActivity(activity: Activity, config: DxConfig) {
            if (!shouldApplyToActivity(activity)) return
            val darkCard = isDarkCardTheme(config)
            val pack = currentPack ?: reloadBackground()
            if (pack == null && !darkCard) return

            try {
                val sysNight = isNightMode(activity)
                val scheme = if (darkCard) resolveMonetScheme(activity, config) else null
                val effectiveDark = scheme?.isDark ?: sysNight
                val veilPct = config.getGlobalBgVeilPercent()

                val win = activity.window ?: return
                val decor = win.decorView as? ViewGroup ?: return
                PrivacyBlurEngine.registerActivity(activity)
                TabPurifyEngine.registerActivity(activity)
                MePersonalHubEngine.registerActivity(activity)
                syncWindowSystemBars(activity, darkCard, scheme, sysNight, navStateByDecor[decor])

                installOrUpdateWindowBackdrop(activity, config)

                val monetBmp = if (darkCard) resolveMonetBgBitmap(scheme) else null
                val edgeScrimOn = config.isWallpaperEdgeScrimEnabled()
                val blurLevel = config.getWallpaperBlurLevel()

                val hosts = synchronized(extraBgHosts) { extraBgHosts.toList() }
                for (h in hosts) {
                    for (i in 0 until h.childCount) {
                        val c = h.getChildAt(i)
                        if (c is GlobalBgCanvasView && c.tag == TAG_BG_LAYER) {
                            c.update(pack?.bitmap, effectiveDark, veilPct, darkCard, scheme, monetBmp, edgeScrimOn, blurLevel)
                        }
                    }
                }

                val dp = activity.resources.displayMetrics.density
                clearNeutralBackgrounds(decor, decor, effectiveDark, dp, depth = 0)

                if (com.example.dx.feature.profileId.FriendProfileEngine.isContactInfoActivity(activity)) {
                    com.example.dx.feature.profileId.FriendProfileEngine.applyIfEligible(
                        activity, config, scheme, effectiveDark
                    )
                }
                if (com.example.dx.feature.profileId.ChatroomInfoEngine.isChatroomInfoActivity(activity)) {
                    com.example.dx.feature.profileId.ChatroomInfoEngine.applyIfEligible(
                        activity, config, scheme, effectiveDark
                    )
                }

                installPreDrawWatcherOnce(activity, decor)
            } catch (t: Throwable) {
                DxLog.w(TAG, "applyToActivity(${activity.javaClass.simpleName}) failed: ${t.message}")
            }
        }

        private fun isScrollableListViewGroup(v: View): Boolean {
            if (v is ListView) return true
            val name = v.javaClass.name
            return v is ViewGroup && (name.contains("RecyclerView") || name.endsWith("PullDownListView"))
        }

        private fun registerListForDecor(decor: ViewGroup, listVg: ViewGroup) {
            if (listVg.getTag(TAG_KEY_LIST_REG) == true) return
            listVg.setTag(TAG_KEY_LIST_REG, true)
            val list = listsByDecor.computeIfAbsent(decor) { Collections.synchronizedList(ArrayList()) }
            list.add(WeakReference(listVg))

            val vgRef = WeakReference(listVg)
            listVg.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
                override fun onChildViewAdded(parent: View?, child: View?) {
                    try {
                        val cfg = lastConfig ?: return
                        if (!cfg.isFeatureEnabled("global_bg")) return
                        val vg = vgRef.get() ?: return
                        if (child != null) {
                            val isNight = isEffectiveDark(vg.context)
                            val dp = vg.resources.displayMetrics.density
                            val actName = unwrapActivity(vg.context)?.javaClass?.simpleName.orEmpty()
                            if (actName.contains("MallIndex")) {
                                styleMallIndexListRow(child, dp)
                            } else {
                                clearRowSubtree(child, isNight, dp, depth = 0)
                            }
                        }
                    } catch (t: Throwable) {
                        DxLog.w(TAG, "onChildViewAdded skipped: ${t.message}")
                    }
                }

                override fun onChildViewRemoved(parent: View?, child: View?) = Unit
            })
        }

        private fun registerBarForDecor(decor: ViewGroup, v: View, kind: Int) {
            if (v.getTag(TAG_KEY_BAR_REG) == kind) return
            v.setTag(TAG_KEY_BAR_REG, kind)
            val list = barsByDecor.computeIfAbsent(decor) { Collections.synchronizedList(ArrayList()) }
            list.add(WeakReference(v) to kind)
        }

        private fun disableFrostedContentOverlay(v: View) {
            try {
                val mEnable = frostedSetEnabled
                    ?: v.javaClass.getMethod("setFrostedEnabled", Boolean::class.javaPrimitiveType).also { frostedSetEnabled = it }
                val mColor = frostedSetColor
                    ?: v.javaClass.getMethod("setFrostedColor", Int::class.javaPrimitiveType).also { frostedSetColor = it }
                mEnable.invoke(v, false)
                mColor.invoke(v, Color.TRANSPARENT)
            } catch (_: Throwable) {
            }
            try {
                val mTop = frostedSetTopBlurH
                    ?: v.javaClass.getMethod("setTopBlurAreaHeight", Int::class.javaPrimitiveType).also { frostedSetTopBlurH = it }
                val mBot = frostedSetBottomBlurH
                    ?: v.javaClass.getMethod("setBottomBlurAreaHeight", Int::class.javaPrimitiveType).also { frostedSetBottomBlurH = it }
                mTop.invoke(v, 0)
                mBot.invoke(v, 0)
            } catch (_: Throwable) {
            }
        }

        private fun clearBounceViewColors(v: View) {
            try {
                val methods = bounceMethods ?: listOf(
                    "setStart2EndBgColor",
                    "setEnd2StartBgColor",
                    "setStart2EndBgColorByActionBar",
                    "setEnd2StartBgColorByNavigationBar",
                    "setBgColor"
                ).mapNotNull { name ->
                    try {
                        v.javaClass.getMethod(name, Int::class.javaPrimitiveType)
                    } catch (_: Throwable) {
                        null
                    }
                }.also { bounceMethods = it }
                for (m in methods) {
                    m.invoke(v, Color.TRANSPARENT)
                }
            } catch (_: Throwable) {
            }
        }

        private fun setActionBarPrimaryBg(v: View, color: Int) {
            try {
                val mPrimary = actionBarSetPrimaryBg
                    ?: v.javaClass.getMethod("setPrimaryBackground", Drawable::class.java).also { actionBarSetPrimaryBg = it }
                mPrimary.invoke(v, TransparentSentinelDrawable(color))
                val mStacked = actionBarSetStackedBg
                    ?: v.javaClass.getMethod("setStackedBackground", Drawable::class.java).also { actionBarSetStackedBg = it }
                mStacked.invoke(v, null)
            } catch (_: Throwable) {
            }
        }

        private fun ensureBgCanvasInHost(host: ViewGroup, isNight: Boolean, alignToWindow: Boolean = false) {
            val darkCard = isDarkCardTheme()
            val scheme = if (darkCard) resolveMonetScheme(host.context) else null
            val pack = currentPack
            if (pack == null && !darkCard) return
            val veilPct = lastConfig?.getGlobalBgVeilPercent() ?: 35
            var bgLayer: GlobalBgCanvasView? = null
            for (i in 0 until host.childCount) {
                val c = host.getChildAt(i)
                if (c is GlobalBgCanvasView && c.tag == TAG_BG_LAYER) {
                    bgLayer = c
                    break
                }
            }
            if (bgLayer == null) {
                bgLayer = GlobalBgCanvasView(host.context).apply {
                    tag = TAG_BG_LAYER
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
                host.addView(bgLayer, 0)
                extraBgHosts.add(host)
            }
            bgLayer.setAlignToWindow(alignToWindow)
            val monetBmp = if (darkCard) resolveMonetBgBitmap(scheme) else null
            val edgeScrimOn = lastConfig?.isWallpaperEdgeScrimEnabled() ?: true
            val blurLevel = lastConfig?.getWallpaperBlurLevel() ?: DxConfig.DEFAULT_WALLPAPER_BLUR_LEVEL
            bgLayer.update(pack?.bitmap, isNight, veilPct, darkCard, scheme, monetBmp, edgeScrimOn, blurLevel)
        }

        private fun applyFlutterWallpaperKey(flutterView: View, isNight: Boolean) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
            try {
                try {
                    val mInSwap = flutterIsInSwap
                        ?: flutterView.javaClass.getMethod("isInSwapSurface").also { flutterIsInSwap = it }
                    val mSwitch = flutterSwitchSurface
                        ?: flutterView.javaClass.getMethod("switchSurface", Boolean::class.javaPrimitiveType).also { flutterSwitchSurface = it }
                    val mEnable = flutterSetEnableSwitch
                        ?: flutterView.javaClass.getMethod("setEnableSwitchSurface", Boolean::class.javaPrimitiveType).also { flutterSetEnableSwitch = it }

                    val inSwap = (mInSwap.invoke(flutterView) as? Boolean) == true
                    if (inSwap) {

                        mEnable.invoke(flutterView, true)
                        mSwitch.invoke(flutterView, false)
                    }
                    mEnable.invoke(flutterView, false)
                } catch (_: Throwable) {
                }

                val modeTag = if (isNight) 2 else 1
                if (flutterView is ViewGroup) {
                    for (i in 0 until flutterView.childCount) {
                        val child = flutterView.getChildAt(i) ?: continue
                        if (child is TextureView) {
                            if (child.isOpaque) {
                                child.isOpaque = false
                            }
                            if (child.getTag(TAG_KEY_FLUTTER_MOD) != modeTag) {
                                val agsl = if (isNight) FLUTTER_DARK_KEY_AGSL else FLUTTER_LIGHT_KEY_AGSL
                                val shader = RuntimeShader(agsl)
                                child.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "contents"))
                                child.setTag(TAG_KEY_FLUTTER_MOD, modeTag)
                                modifiedViews.add(child)
                            }
                        }
                    }
                }
                if (flutterView.getTag(TAG_KEY_FLUTTER_MOD) == null) {
                    flutterView.setTag(TAG_KEY_FLUTTER_MOD, modeTag)
                    modifiedViews.add(flutterView)
                    val ctxName = flutterView.context?.javaClass?.simpleName.orEmpty()
                    val isBizTimeline = ctxName.contains("BizFlutter") || ctxName.contains("BrandService")
                    if (isBizTimeline) {
                        applyFlutterBoldAndScale(flutterView, enable = true)
                        flutterView.postDelayed({
                            if (flutterView.getTag(TAG_KEY_FLUTTER_MOD) != null) {
                                applyFlutterBoldAndScale(flutterView, enable = true)
                            }
                        }, 400L)
                    }
                }
            } catch (t: Throwable) {
                DxLog.w(TAG, "applyFlutterWallpaperKey failed: ${t.message}")
            }
        }

        private fun applyFlutterBoldAndScale(flutterView: View, enable: Boolean) {
            try {
                val cls = flutterView.javaClass
                val cl = cls.classLoader ?: return

                val delegateCls = Class.forName("io.flutter.embedding.android.FlutterView\$FontScaleDelegate", false, cl)
                val setDelegate = cls.getMethod("setFontScaleDelegate", delegateCls)
                val sendSettings = cls.getMethod("sendUserSettingsToFlutter")
                if (enable) {
                    val baseScale = flutterView.resources.configuration.fontScale.coerceIn(0.8f, 1.4f)
                    val boostedScale = (baseScale * 1.15f).coerceAtMost(1.40f)
                    val proxy = Proxy.newProxyInstance(cl, arrayOf(delegateCls)) { _, method, _ ->
                        if (method.name == "getFontScale") boostedScale else null
                    }
                    setDelegate.invoke(flutterView, proxy)
                } else {
                    setDelegate.invoke(flutterView, null)
                }
                sendSettings.invoke(flutterView)

                val getEngine = cls.getMethod("getAttachedFlutterEngine")
                val engine = getEngine.invoke(flutterView) ?: return
                val accChannel = engine.javaClass.getMethod("getAccessibilityChannel").invoke(engine) ?: return
                val setAccFlags = accChannel.javaClass.getMethod("setAccessibilityFeatures", Int::class.javaPrimitiveType)
                val boldFlag = if (enable) {
                    try {
                        val featCls = Class.forName("io.flutter.view.AccessibilityBridge\$AccessibilityFeature", false, cl)
                        val boldEnum = featCls.getField("BOLD_TEXT").get(null)
                        val valField = featCls.declaredFields.firstOrNull { it.type == Int::class.javaPrimitiveType }
                        valField?.isAccessible = true
                        (valField?.getInt(boldEnum) ?: 8)
                    } catch (_: Throwable) {
                        8
                    }
                } else {
                    0
                }
                setAccFlags.invoke(accChannel, boldFlag)
            } catch (t: Throwable) {
                DxLog.w(TAG, "applyFlutterBoldAndScale($enable) failed: ${t.message}")
            }
        }

        private fun neutralizeCanvasScrimPaints(targetView: View) {
            try {
                @Suppress("UNCHECKED_CAST")
                val saved = (targetView.getTag(TAG_KEY_ORIG_PAINTS) as? MutableList<Pair<Field, Paint>>)
                    ?: ArrayList<Pair<Field, Paint>>()
                var replacedAny = false
                var cur: Class<*>? = targetView.javaClass
                while (cur != null && cur.name.startsWith("com.tencent.mm.")) {
                    for (f in cur.declaredFields) {
                        if (!Modifier.isStatic(f.modifiers) && f.type == Paint::class.java) {
                            f.isAccessible = true
                            val orig = f.get(targetView) as? Paint
                            if (orig != null && orig !is LockedTransparentPaint) {
                                if (saved.none { it.first == f }) {
                                    saved.add(f to orig)
                                }
                                f.set(targetView, LockedTransparentPaint())
                                replacedAny = true
                            }
                        }
                    }
                    cur = cur.superclass
                }
                if (replacedAny) {
                    if (targetView.getTag(TAG_KEY_ORIG_PAINTS) == null) {
                        targetView.setTag(TAG_KEY_ORIG_PAINTS, saved)
                        modifiedViews.add(targetView)
                    }
                    targetView.invalidate()
                }
            } catch (_: Throwable) {
            }
        }

        private fun clearEdgeToEdgeSystemBars(v: View) {
            val cls = v.javaClass
            val ops = edgeBarMethodsCache.computeIfAbsent(cls) { c ->
                val list = ArrayList<Pair<Method, Any>>(4)
                val candidates: List<Pair<String, Pair<Class<*>, Any>>> = listOf(
                    "setStatusBarColor" to (Int::class.javaPrimitiveType!! to Color.TRANSPARENT),
                    "setNavigationBarBackgroundColor" to (Int::class.javaPrimitiveType!! to Color.TRANSPARENT),
                    "setNavigationBarColor" to (Int::class.javaPrimitiveType!! to Color.TRANSPARENT),
                    "setDisableNavigationBarContrastEnforced" to (Boolean::class.javaPrimitiveType!! to true)
                )
                for ((name, spec) in candidates) {
                    try {
                        val m = c.getMethod(name, spec.first)
                        list.add(m to spec.second)
                    } catch (_: Throwable) {
                    }
                }
                list
            }
            for ((m, arg) in ops) {
                try {
                    m.invoke(v, arg)
                } catch (_: Throwable) {
                }
            }

            neutralizeCanvasScrimPaints(v)
        }

        private fun isConversationListName(clsName: String): Boolean =
            clsName.endsWith("ConversationListView") || clsName.endsWith("ConversationRecyclerView")

        private fun isPurePurpleBackdrop(clsName: String): Boolean =
            clsName.endsWith("DynamicBgContainer") ||
                clsName.endsWith("GradientColorBackgroundView") ||
                clsName.endsWith("DynamicBackgroundGLSurfaceView") ||
                clsName.endsWith("DynamicBgGLSurfaceView") ||
                clsName.endsWith("StoryMuteView")

        private fun hidePureBackdropView(v: View) {
            if (v.getTag(TAG_KEY_ORIG_ALPHA) == null) {
                v.setTag(TAG_KEY_ORIG_ALPHA, v.alpha)
                modifiedViews.add(v)
            }
            if (v.alpha != 0f) {
                v.alpha = 0f
            }
            val cls = v.javaClass.name
            if (cls.endsWith("StoryMuteView")) {
                if (v.visibility != View.GONE) v.visibility = View.GONE
                if (v.scaleX != 0f) v.scaleX = 0f
                if (v.scaleY != 0f) v.scaleY = 0f
            } else if (isPurePurpleBackdrop(cls) || v is android.view.SurfaceView) {
                if (v.visibility == View.VISIBLE) {
                    v.visibility = View.INVISIBLE
                }
            }
            if (v is ViewGroup && isPurePurpleBackdrop(cls)) {
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i) ?: continue
                    hidePureBackdropView(c)
                }
            }
        }

        private fun watchOverlayContainerOnce(decor: ViewGroup, container: ViewGroup) {
            if (container.getTag(TAG_KEY_LIST_REG) == true) return
            container.setTag(TAG_KEY_LIST_REG, true)
            val decRef = WeakReference(decor)
            container.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
                override fun onChildViewAdded(parent: View?, child: View?) {
                    try {
                        val cfg = lastConfig ?: return
                        if (!cfg.isFeatureEnabled("global_bg")) return
                        val dec = decRef.get() ?: return
                        if (child is ViewGroup && child.javaClass.name.endsWith("SwipeBackLayout")) {
                            val isNight = isEffectiveDark(child.context)
                            val dp = child.resources.displayMetrics.density
                            attachWallpaperToSwipeBackFrosted(child, isNight)
                            clearNeutralBackgrounds(dec, child, isNight, dp, depth = 1)
                            dec.post {
                                try {
                                    syncFloatingNavBar(dec, isEffectiveDark(dec.context), isDarkCardTheme())
                                } catch (_: Throwable) {
                                }
                            }
                        } else if (child != null && isPurePurpleBackdrop(child.javaClass.name)) {
                            hidePureBackdropView(child)
                            registerBarForDecor(dec, child, BAR_KIND_HIDDEN)
                        }
                    } catch (_: Throwable) {
                    }
                }

                override fun onChildViewRemoved(parent: View?, child: View?) {
                    try {
                        val dec = decRef.get() ?: return
                        dec.post {
                            try {
                                syncFloatingNavBar(dec, isEffectiveDark(dec.context), isDarkCardTheme())
                            } catch (_: Throwable) {
                            }
                        }
                    } catch (_: Throwable) {
                    }
                }
            })
        }

        private fun attachWallpaperToSwipeBackFrosted(root: ViewGroup, isNight: Boolean, depth: Int = 0): Boolean {
            if (depth > 3) return false
            for (i in 0 until root.childCount) {
                val c = root.getChildAt(i)
                if (c is ViewGroup && c.javaClass.name.endsWith("FrostedContentView")) {
                    disableFrostedContentOverlay(c)
                    setSentinelBg(c, Color.TRANSPARENT)
                    ensureBgCanvasInHost(c, isNight)
                    return true
                }
                if (c is ViewGroup && attachWallpaperToSwipeBackFrosted(c, isNight, depth + 1)) {
                    return true
                }
            }
            return false
        }

        private fun clearNeutralBackgrounds(
            decor: ViewGroup,
            v: View,
            isNight: Boolean,
            dp: Float,
            depth: Int
        ) {
            if (depth > 42) return
            if (v.tag == TAG_BG_LAYER || v.tag == "dx_friend_profile_overlay" || v.tag == "dx_chatroom_info_overlay" || v.tag == "dx_moments_notify_btn" || v is MonetPlusSpeedDialOverlay || v is FloatingGoogleNavBarView || v is HomeMonetBannerView || v is MinusOneDrawerOverlay || v is ContactsShortcutBarView || v is ContactsMoreOverlay) return
            if (v is EditText || v is Button || v is CompoundButton) return

            val clsName = v.javaClass.name
            if (clsName.contains("MMNeat7extView") || clsName.endsWith("NeatTextView")) {
                enhanceNeatTextContrast(v, isNight)
                return
            }
            if (clsName.endsWith("AddressView")) {
                enhanceAddressViewContrast(v, isNight)
                return
            }
            if (clsName.contains("BubbleCornorLayout")) {
                return
            }

            if (clsName.endsWith("TaskBarBottomView") ||
                clsName.endsWith("StoryMuteView") ||
                isPurePurpleBackdrop(clsName)
            ) {
                hidePureBackdropView(v)
                registerBarForDecor(decor, v, BAR_KIND_HIDDEN)
                return
            }

            if (clsName.endsWith("TestTimeForChatting") && v is ViewGroup) {
                if (v.visibility == View.VISIBLE || findSwipeChild(v) != null) {
                    navStateByDecor[decor]?.chatHostRef = WeakReference(v)
                }
                watchOverlayContainerOnce(decor, v)
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i)
                    if (c is ViewGroup && c.javaClass.name.endsWith("SwipeBackLayout")) {
                        attachWallpaperToSwipeBackFrosted(c, isNight)
                    }
                }
                if (v.visibility != View.VISIBLE) {
                    return
                }
            } else if ((clsName.endsWith("VASRootLayout") || clsName.endsWith("VASFragmentContainerView")) && v is ViewGroup) {

                watchOverlayContainerOnce(decor, v)
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i)
                    if (c is ViewGroup && c.javaClass.name.endsWith("SwipeBackLayout")) {
                        attachWallpaperToSwipeBackFrosted(c, isNight)
                    }
                }
                if (v.visibility != View.VISIBLE) {
                    return
                }
            } else if (v.visibility != View.VISIBLE) {

                return
            }

            if (clsName.endsWith("ChatFooter")) {
                navStateByDecor[decor]?.chatFooterRef = WeakReference(v)
                clearChatFooterInputRow(decor, v, isNight, dp)
                return
            }

            if (clsName == "io.flutter.embedding.android.FlutterView") {
                val hostActName = unwrapActivity(v.context)?.javaClass?.simpleName.orEmpty()
                val isVerifiedBizFlutter = hostActName.contains("BizFlutter") || hostActName.contains("BrandService")
                if (isVerifiedBizFlutter) {
                    setSentinelBg(v, Color.TRANSPARENT)
                    applyFlutterWallpaperKey(v, isNight)
                    registerBarForDecor(decor, v, BAR_KIND_FLUTTER_VIEW)
                }
                return
            }
            if (v is android.webkit.WebView ||
                v is android.view.SurfaceView ||
                clsName.contains("LiteApp", ignoreCase = true) ||
                clsName.contains("WebView", ignoreCase = true) ||
                clsName.endsWith("KindaPlatformLayout")
            ) {
                return
            }

            if (clsName.endsWith("EdgeToEdgeWrapperLayout") || clsName.endsWith("DrawStatusBarFrameLayout")) {
                clearEdgeToEdgeSystemBars(v)
                setSentinelBg(v, Color.TRANSPARENT)
                registerBarForDecor(decor, v, BAR_KIND_EDGE_TO_EDGE)
            }

            if (clsName.endsWith("FirstScreenFrameLayout")) {
                setSentinelBg(v, Color.TRANSPARENT)
                registerBarForDecor(decor, v, BAR_KIND_TRANSPARENT)
                if (v is ViewGroup) {
                    watchOverlayContainerOnce(decor, v)
                }
            }

            if (clsName.endsWith("TaskBarContainer")) {
                if (v is ViewGroup) {
                    watchOverlayContainerOnce(decor, v)
                }
                styleTaskBarContainer(decor, v, isNight, dp)
                return
            }

            if (clsName.endsWith("AppBrandDesktopContainerView") && v is ViewGroup) {
                styleAppBrandDesktopContainer(decor, v, isNight, dp)
                return
            }

            if (clsName.endsWith("FrostedContentView")) {
                disableFrostedContentOverlay(v)
                setSentinelBg(v, Color.TRANSPARENT)
                registerBarForDecor(decor, v, BAR_KIND_TRANSPARENT)

                if (v is ViewGroup) {
                    var swipeParent: ViewGroup? = null
                    var anc = v.parent
                    var hops = 0
                    while (anc is ViewGroup && hops < 3) {
                        if (anc.javaClass.name.endsWith("SwipeBackLayout")) {
                            swipeParent = anc
                            break
                        }
                        anc = anc.parent
                        hops++
                    }
                    if (swipeParent != null) {
                        val grandParent = swipeParent.parent as? ViewGroup
                        val gpName = grandParent?.javaClass?.name.orEmpty()
                        val isChatSlideHost = gpName.endsWith("TestTimeForChatting")
                        val isVasSlideHost = gpName.endsWith("VASFragmentContainerView") || gpName.endsWith("VASRootLayout")
                        if (isChatSlideHost || isVasSlideHost) {
                            ensureBgCanvasInHost(v, isNight)
                            if (grandParent != null && isVasSlideHost) {
                                watchOverlayContainerOnce(decor, grandParent)
                            }
                        }
                    }
                }
            }

            if (clsName.endsWith("MMWeUIBounceView") || clsName.endsWith("WeUIBounceViewV2")) {
                clearBounceViewColors(v)
                setSentinelBg(v, Color.TRANSPARENT)
                registerBarForDecor(decor, v, BAR_KIND_TRANSPARENT)
            }

            if (clsName.endsWith("LauncherUIBottomTabView") && v is ViewGroup) {
                hidePureBackdropView(v)
                registerBarForDecor(decor, v, BAR_KIND_HIDDEN)
                installOrSyncFloatingNavBar(decor, v, isNight, dp)
                return
            }

            if (clsName.contains("ActionBarContainer") ||
                clsName.contains("ImproveActionBar") ||
                clsName.endsWith("SnsActionBar")
            ) {
                if (clsName.contains("ActionBarContainer") && v is ViewGroup && isHomeTopActionBar(v)) {

                    navStateByDecor.computeIfAbsent(decor) { FloatingNavState() }.actionBarContainerRef = WeakReference(v)
                    relocateHomeTopPlusButton(decor, v, isTaskBar = false)
                    hidePureBackdropView(v)
                    if (v.visibility == View.VISIBLE) v.visibility = View.INVISIBLE
                    registerBarForDecor(decor, v, BAR_KIND_HIDDEN)
                    return
                }
                val isMomentsBar = (clsName.contains("ImproveActionBar") || clsName.endsWith("SnsActionBar") ||
                    com.example.dx.feature.sns.MomentsCardEngine.isMomentsActivityName(
                        unwrapActivity(v.context)?.javaClass?.name
                    )) && com.example.dx.feature.sns.MomentsCardEngine.isEnabled()
                if (isMomentsBar) {
                    setSentinelBg(v, Color.TRANSPARENT)
                    if (clsName.contains("ActionBarContainer")) {
                        setActionBarPrimaryBg(v, Color.TRANSPARENT)
                    }
                    registerBarForDecor(decor, v, BAR_KIND_TRANSPARENT)
                    com.example.dx.feature.sns.MomentsCardEngine.styleMomentsActionBar(v, isNight, dp)
                    return
                }
                val darkCard = isDarkCardTheme()
                val scheme = if (darkCard) resolveMonetScheme(v.context) else null

                if (cachedChatCapsuleChrome && scheme != null && clsName.contains("ActionBarContainer") && isChatActionBar(v)) {
                    setSentinelBg(v, Color.TRANSPARENT)
                    setActionBarPrimaryBg(v, Color.TRANSPARENT)
                    registerBarForDecor(decor, v, BAR_KIND_TRANSPARENT)
                    if (v is ViewGroup) {
                        styleChatCapsuleActionBar(decor, v, scheme, isNight, dp)
                    }
                    return
                }
                val barTint = barTintFor(isNight, darkCard, scheme)
                setSentinelBg(v, barTint)
                if (clsName.contains("ActionBarContainer")) {
                    setActionBarPrimaryBg(v, barTint)
                }
                registerBarForDecor(decor, v, BAR_KIND_FROSTED_CHROME)
                if (v is ViewGroup) {
                    clearBarInnerTree(decor, v, isNight, dp, depth = 0, iconTintColor = scheme?.onSurface)
                }
                return
            }

            if (clsName.endsWith("AlphabetScrollBar") || clsName.endsWith("VerticalScrollBar")) {
                styleAlphabetScrollBar(v, currentMonetIfSolid(v.context), isNight)
                return
            }

            if (clsName.endsWith("ImproveInteractionLayout")) {
                styleMomentsCommentContainer(v, isNight, dp)
                return
            }

            if (v is ViewGroup && isMomentsActionPopup(v, dp)) {
                styleMomentsActionPopup(decor, v, isNight)
                return
            }

            if (isScrollableListViewGroup(v)) {
                val vg = v as ViewGroup
                setSentinelBg(vg, Color.TRANSPARENT)
                val isConvList = isConversationListName(clsName)
                if (isConvList || clsName.endsWith("GradientBackgroundRecyclerView")) {
                    neutralizeCanvasScrimPaints(vg)
                }
                if (vg is ListView) {
                    vg.cacheColorHint = Color.TRANSPARENT

                    val div = vg.divider
                    if (div != null && div !is TransparentSentinelDrawable &&
                        (isConvList || (vg.dividerHeight > (2 * dp).toInt() && isNeutralDrawable(div, allowComplex = true)))
                    ) {
                        if (vg.getTag(TAG_KEY_ORIG_DIVIDER) == null) {
                            vg.setTag(TAG_KEY_ORIG_DIVIDER, div)
                            modifiedViews.add(vg)
                        }
                        vg.divider = TransparentSentinelDrawable(Color.TRANSPARENT)
                    }
                }
                registerListForDecor(decor, vg)
                clearVisibleListChildren(vg, isNight, dp)
                return
            }

            if (v is TextView) {
                if (v.text.isNullOrEmpty() && v.width > (100 * dp).toInt() && isNeutralDrawable(v.background, allowComplex = true)) {
                    setSentinelBg(v, Color.TRANSPARENT)
                } else {
                    enhanceTextContrast(v, isNight)
                }
                return
            }

            if (clsName.endsWith("NoMeasuredTextView")) {
                enhanceNoMeasuredTextContrast(v, isNight)
                return
            }

            if (v is ViewGroup) {
                val bg = v.background
                val minWidthDp = if (clsName.endsWith("YogaLayout")) 110f else 180f
                val isLargeContainer = v.width == 0 || v.width >= (minWidthDp * dp).toInt()
                if (bg != null &&
                    bg !is TransparentSentinelDrawable &&
                    bg !is FrostedCommentDrawable &&
                    bg !is GlobalBgBackdropDrawable &&
                    bg !is ChatCapsulePillDrawable &&
                bg !is ChatFooterBtnCircleDrawable &&
                    bg !is MaterialListCardDrawable &&
                    bg !is ConversationGlassCardDrawable
                ) {
                    if (isLargeContainer && isNeutralDrawable(bg, allowComplex = depth >= 1)) {
                        setSentinelBg(v, Color.TRANSPARENT)

                        if (clsName.contains("ProfileDispatchTouchEventLayout") ||
                            clsName.contains("TouchableLayout") ||
                            clsName.endsWith("MainUIView") ||
                            v.height > (400 * dp).toInt()
                        ) {
                            registerBarForDecor(decor, v, BAR_KIND_TRANSPARENT)
                        }
                    }
                }
                val isPager = clsName.contains("ViewPager")
                val pagerLeft = if (isPager) v.scrollX else 0
                val pagerRight = if (isPager) v.scrollX + v.width else 0
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i) ?: continue
                    if (isPager && v.width > 0 && (c.right <= pagerLeft || c.left >= pagerRight)) {
                        continue
                    }
                    clearNeutralBackgrounds(decor, c, isNight, dp, depth + 1)
                }
            } else if (v !is ImageView) {

                if (v.height > (8 * dp).toInt() && v.width > (160 * dp).toInt()) {
                    if (isNeutralDrawable(v.background, allowComplex = true)) {
                        setSentinelBg(v, Color.TRANSPARENT)
                        registerBarForDecor(decor, v, BAR_KIND_TRANSPARENT)
                    }
                }
            }
        }

        private fun styleTaskBarContainer(decor: ViewGroup, root: View, isNight: Boolean, dp: Float) {
            val scheme = currentMonetIfSolid(root.context)
            val primaryInk = scheme?.onSurface ?: if (isNight) 0xFFF3F4F6.toInt() else 0xFF0A1428.toInt()
            val secondaryInk = scheme?.onSurfaceVariant ?: if (isNight) 0xFFD1D5DB.toInt() else 0xFF232A36.toInt()
            fun walk(node: View, depth: Int) {
                if (depth > 16) return
                val name = node.javaClass.name

                if (name.endsWith("AppBrandDesktopContainerView")) {
                    if (node is ViewGroup) {
                        styleAppBrandDesktopContainer(decor, node, isNight, dp)
                    }
                    return
                }
                if (name.endsWith("TaskBarBottomView") ||
                    name.endsWith("DynamicBgContainer") ||
                    name.endsWith("GradientColorBackgroundView")
                ) {
                    hidePureBackdropView(node)
                    registerBarForDecor(decor, node, BAR_KIND_HIDDEN)
                    return
                }
                if (node is TextView) {
                    if (isNeutralDrawable(node.background, allowComplex = true)) {
                        setSentinelBg(node, Color.TRANSPARENT)
                    }
                    val c = node.currentTextColor
                    val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
                    val lum = (r * 299 + g * 587 + b * 114) / 1000
                    val chroma = max(r, max(g, b)) - min(r, min(g, b))
                    if (scheme != null) {
                        if (chroma <= 50) {
                            saveOriginalTextColorOnce(node, c)
                            val want = if (scheme.isDark) {
                                if (lum < 140) primaryInk else secondaryInk
                            } else {
                                if (lum >= 140) primaryInk else secondaryInk
                            }
                            if (c != want) node.setTextColor(want)
                        }
                    } else if (!isNight) {
                        if (chroma <= 50 && lum >= 115) {
                            saveOriginalTextColorOnce(node, c)
                            node.setTextColor(if (lum >= 200) primaryInk else secondaryInk)
                        }
                    } else {
                        if (chroma <= 50 && lum < 140 && c != primaryInk) {
                            saveOriginalTextColorOnce(node, c)
                            node.setTextColor(primaryInk)
                        }
                    }
                    return
                }
                if (node is ImageView) {

                    if (name.endsWith("WeImageView") && node.width <= (56 * dp).toInt() && node.height <= (56 * dp).toInt()) {
                        if (scheme != null) {
                            tintIconView(node, primaryInk)
                        } else if (!isNight) {
                            tintIconView(node, secondaryInk)
                        }
                    }
                    return
                }
                if (node is ViewGroup) {

                    val isSearchPill = name == "android.widget.LinearLayout" &&
                        node.height in (28 * dp).toInt()..(60 * dp).toInt() &&
                        node.width in (220 * dp).toInt()..(350 * dp).toInt()
                    if (isSearchPill) {
                        applyFrostedCommentBox(node, isNight, dp)
                    } else if (node.background !is TransparentSentinelDrawable) {
                        setSentinelBg(node, Color.TRANSPARENT)
                        if (node === root || name.endsWith("TaskBarView")) {
                            registerBarForDecor(decor, node, BAR_KIND_TRANSPARENT)
                        }
                    }
                    for (i in 0 until node.childCount) {
                        val c = node.getChildAt(i) ?: continue
                        walk(c, depth + 1)
                    }
                } else {
                    if (node.height > (4 * dp).toInt() && isNeutralDrawable(node.background, allowComplex = true)) {
                        setSentinelBg(node, Color.TRANSPARENT)
                    }
                }
            }
            walk(root, 0)
            if (root is ViewGroup) {
                navStateByDecor.computeIfAbsent(decor) { FloatingNavState() }.taskBarContainerRef = WeakReference(root)
                relocateHomeTopPlusButton(decor, root, isTaskBar = true)
                hideHomeNativeHeaderText(decor, root)
            }
        }

        private fun styleAppBrandDesktopContainer(decor: ViewGroup, container: ViewGroup, isNight: Boolean, dp: Float) {
            if (container.background !is TransparentSentinelDrawable) {
                setSentinelBg(container, Color.TRANSPARENT)
            }
            val scheme = currentMonetIfSolid(container.context)
            val primaryInk = scheme?.onSurface ?: if (isNight) 0xFFF3F4F6.toInt() else 0xFF0A1428.toInt()
            val secondaryInk = scheme?.onSurfaceVariant ?: if (isNight) 0xFFD1D5DB.toInt() else 0xFF232A36.toInt()

            for (i in 0 until container.childCount) {
                val ch = container.getChildAt(i) ?: continue
                if (ch.visibility != View.VISIBLE) continue

                var hasGradientChild = false
                if (ch is ViewGroup) {
                    for (j in 0 until ch.childCount) {
                        val gc = ch.getChildAt(j) ?: continue
                        val gcn = gc.javaClass.name
                        if (gcn.endsWith("GradientColorBackgroundView") || gcn.endsWith("DynamicBgContainer")) {
                            hasGradientChild = true
                            hidePureBackdropView(gc)
                            registerBarForDecor(decor, gc, BAR_KIND_HIDDEN)
                        }
                    }
                }

                if (ch is FrameLayout && (hasGradientChild || i == 0)) {
                    ensureBgCanvasInHost(ch, isNight, alignToWindow = true)
                    for (j in 0 until ch.childCount) {
                        val gc = ch.getChildAt(j) ?: continue
                        if (gc.tag != TAG_BG_LAYER && gc is ViewGroup && gc.background !is TransparentSentinelDrawable) {
                            setSentinelBg(gc, Color.TRANSPARENT)
                        }
                    }
                } else {

                    fun styleContent(node: View, d: Int) {
                        if (d > 14 || node.visibility != View.VISIBLE || node.tag == TAG_BG_LAYER) return
                        val n = node.javaClass.name
                        if (n.endsWith("GradientColorBackgroundView") || n.endsWith("DynamicBgContainer")) {
                            hidePureBackdropView(node)
                            registerBarForDecor(decor, node, BAR_KIND_HIDDEN)
                            return
                        }
                        if (node is TextView) {
                            if (isNeutralDrawable(node.background, allowComplex = true)) {
                                setSentinelBg(node, Color.TRANSPARENT)
                            }
                            val c = node.currentTextColor
                            val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
                            val chroma = max(r, max(g, b)) - min(r, min(g, b))
                            if (chroma <= 55 && c != primaryInk) {
                                saveOriginalTextColorOnce(node, c)
                                node.setTextColor(primaryInk)
                            }
                            return
                        }
                        if (node is ImageView) {
                            if (n.endsWith("WeImageView") && node.width <= (64 * dp).toInt() && node.height <= (64 * dp).toInt()) {
                                tintIconView(node, if (scheme != null) primaryInk else secondaryInk)
                            }
                            return
                        }
                        if (node is ViewGroup) {
                            val isSearchPill = n == "android.widget.LinearLayout" &&
                                node.height in (30 * dp).toInt()..(66 * dp).toInt() &&
                                node.width in (220 * dp).toInt()..(380 * dp).toInt()
                            if (isSearchPill) {
                                applyFrostedCommentBox(node, isNight, dp)
                            } else if (node.background !is TransparentSentinelDrawable) {
                                setSentinelBg(node, Color.TRANSPARENT)
                            }
                            for (k in 0 until node.childCount) {
                                val childNode = node.getChildAt(k) ?: continue
                                styleContent(childNode, d + 1)
                            }
                        } else if (node.height > (4 * dp).toInt() && isNeutralDrawable(node.background, allowComplex = true)) {
                            setSentinelBg(node, Color.TRANSPARENT)
                        }
                    }
                    styleContent(ch, 0)
                }
            }
        }

        private fun isAppBrandDesktopVisible(decor: ViewGroup): Boolean {
            fun scan(v: View, depth: Int): Boolean {
                if (depth > 14 || v.visibility != View.VISIBLE) return false
                if (v is ViewGroup && v.javaClass.name.endsWith("AppBrandDesktopContainerView")) {

                    for (i in 0 until v.childCount) {
                        val c = v.getChildAt(i) ?: continue
                        if (c.visibility == View.VISIBLE && c.width > 0 && c.height > 0 && c.alpha > 0.05f) {
                            return true
                        }
                    }
                    return false
                }
                if (v is ViewGroup) {
                    for (i in 0 until v.childCount) {
                        val c = v.getChildAt(i) ?: continue
                        if (scan(c, depth + 1)) return true
                    }
                }
                return false
            }
            return scan(decor, 0)
        }

        private fun hideHomeNativeHeaderText(decor: ViewGroup, barRoot: ViewGroup) {
            fun walk(node: View, d: Int) {
                if (d > 8) return
                if (node is TextView) {
                    val t = node.text?.toString()?.trim().orEmpty()
                    val isHomeTitle = t.equals("WeChat", ignoreCase = true) ||
                        t.startsWith("WeChat(", ignoreCase = true) ||
                        t == "微信" ||
                        t.startsWith("微信(") ||
                        t.startsWith("微信（") ||
                        t == "通讯录" ||
                        t == "发现" ||
                        t.startsWith("连接中") ||
                        t.startsWith("收取中")
                    if (isHomeTitle) {
                        hidePureBackdropView(node)
                        registerBarForDecor(decor, node, BAR_KIND_HIDDEN)
                    }
                    return
                }
                if (node is ViewGroup) {
                    for (i in 0 until node.childCount) {
                        val c = node.getChildAt(i) ?: continue
                        walk(c, d + 1)
                    }
                }
            }
            walk(barRoot, 0)
        }

        private fun unwrapActivity(ctx: Context?): Activity? {
            var c = ctx
            var guard = 0
            while (c != null && guard++ < 8) {
                if (c is Activity) return c
                c = if (c is ContextWrapper) c.baseContext else null
            }
            return null
        }

        private fun isHomeTopActionBar(actionBar: View): Boolean {
            val actName = unwrapActivity(actionBar.context)?.javaClass?.simpleName ?: return false
            if (actName != "LauncherUI") return false
            var p = actionBar.parent
            while (p is View) {
                val n = p.javaClass.name
                if (n.endsWith("TestTimeForChatting") || n.endsWith("VASRootLayout") || n.endsWith("VASFragmentContainerView")) {
                    return false
                }
                p = p.parent
            }
            return true
        }

        private fun relocateHomeTopPlusButton(decor: ViewGroup, barRoot: ViewGroup, isTaskBar: Boolean) {
            fun findRightActionPair(vg: ViewGroup, depth: Int): LinearLayout? {
                if (depth > 8) return null
                if (vg is LinearLayout && vg.childCount == 2) {
                    val c0 = vg.getChildAt(0)
                    val c1 = vg.getChildAt(1)
                    val laidOutOk = !isTaskBar || (c0.width > 0 && c1.width > 0)
                    if (c0 is RelativeLayout && c1 is RelativeLayout &&
                        laidOutOk &&
                        hasWeImageChild(c0) && hasWeImageChild(c1)
                    ) {
                        val loc = IntArray(2)
                        vg.getLocationInWindow(loc)
                        val rootW = decor.width
                        if (rootW <= 0 || vg.width <= 0 || loc[0] >= rootW / 2) {
                            return vg
                        }
                    }
                }
                for (i in 0 until vg.childCount) {
                    val child = vg.getChildAt(i) as? ViewGroup ?: continue
                    val found = findRightActionPair(child, depth + 1)
                    if (found != null) return found
                }
                return null
            }

            val pairRow = findRightActionPair(barRoot, 0) ?: return
            val searchBox = pairRow.getChildAt(0) as? ViewGroup ?: return
            val plusBox = pairRow.getChildAt(1) as? ViewGroup ?: return

            if (plusBox.getTag(TAG_KEY_PLUS_HIDDEN) == null) {
                plusBox.setTag(TAG_KEY_PLUS_HIDDEN, true)
                modifiedViews.add(plusBox)
            }
            if (plusBox.alpha != 0f) plusBox.alpha = 0f
            if (plusBox.isClickable) plusBox.isClickable = false

            var clickableTarget: View = plusBox
            for (i in 0 until plusBox.childCount) {
                val c = plusBox.getChildAt(i)
                if (c != null && c.javaClass.name.endsWith("WeImageView")) {
                    if (c.isClickable || isTaskBar) {
                        if (c.getTag(TAG_KEY_PLUS_HIDDEN) == null) {
                            c.setTag(TAG_KEY_PLUS_HIDDEN, true)
                            modifiedViews.add(c)
                        }
                        if (c.isClickable) c.isClickable = false
                        if (isTaskBar) {
                            clickableTarget = c
                        }
                    }
                    break
                }
            }

            if (searchBox.getTag(TAG_KEY_PLUS_HIDDEN) == null) {
                searchBox.setTag(TAG_KEY_PLUS_HIDDEN, true)
                modifiedViews.add(searchBox)
            }
            if (searchBox.alpha != 0f) searchBox.alpha = 0f
            if (searchBox.isClickable) searchBox.isClickable = false
            for (i in 0 until searchBox.childCount) {
                val c = searchBox.getChildAt(i)
                if (c != null && c.javaClass.name.endsWith("WeImageView")) {
                    if (c.getTag(TAG_KEY_PLUS_HIDDEN) == null) {
                        c.setTag(TAG_KEY_PLUS_HIDDEN, true)
                        modifiedViews.add(c)
                    }
                    if (c.alpha != 0f) c.alpha = 0f
                    if (c.isClickable) c.isClickable = false
                }
            }

            val state = navStateByDecor.computeIfAbsent(decor) { FloatingNavState() }
            if (isTaskBar) {
                state.taskBarPlusRef = WeakReference(clickableTarget)
            } else {
                state.actionBarPlusRef = WeakReference(clickableTarget)
                state.actionBarSearchRef = WeakReference(searchBox)
            }
        }

        private fun hasWeImageChild(vg: ViewGroup): Boolean {
            for (i in 0 until vg.childCount) {
                val c = vg.getChildAt(i) ?: continue
                if (c.javaClass.name.endsWith("WeImageView")) return true
            }
            return false
        }

        private fun resolveFullScreenFrameHost(decor: ViewGroup, nativeTab: ViewGroup, screenH: Int): FrameLayout? {
            val minFullH = (screenH * 0.72f).toInt()
            var candidate = nativeTab.parent
            var fallbackFrame: FrameLayout? = null
            var hops = 0
            while (candidate is ViewGroup && hops++ < 6) {
                if (candidate is FrameLayout) {
                    if (fallbackFrame == null) fallbackFrame = candidate
                    val h = candidate.height
                    if (h == 0 || (candidate.top <= 4 && h >= minFullH)) {
                        return candidate
                    }
                }
                if (candidate === decor) break
                candidate = candidate.parent
            }
            return (decor as? FrameLayout) ?: fallbackFrame
        }

        private fun findHomeViewPager(host: ViewGroup, decor: ViewGroup): ViewGroup? {
            for (i in 0 until host.childCount) {
                val c = host.getChildAt(i)
                if (c is ViewGroup && c.javaClass.name.contains("ViewPager")) return c
            }
            fun walk(v: ViewGroup, d: Int): ViewGroup? {
                if (d > 10) return null
                if (v.javaClass.name.contains("ViewPager")) return v
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i) as? ViewGroup ?: continue
                    val found = walk(c, d + 1)
                    if (found != null) return found
                }
                return null
            }
            return walk(decor, 0)
        }

        private fun removeDuplicateChromeViews(
            root: ViewGroup,
            keepNavBar: FloatingGoogleNavBarView,
            keepBanner: HomeMonetBannerView,
            depth: Int = 0
        ) {
            if (depth > 14) return
            for (i in root.childCount - 1 downTo 0) {
                val c = root.getChildAt(i) ?: continue
                if ((c is HomeMonetBannerView && c !== keepBanner) ||
                    (c is FloatingGoogleNavBarView && c !== keepNavBar)
                ) {
                    root.removeViewAt(i)
                } else if (c is ViewGroup && c.tag != TAG_BG_LAYER) {
                    removeDuplicateChromeViews(c, keepNavBar, keepBanner, depth + 1)
                }
            }
        }

        private fun resolveLiveActiveHomeTab(
            decor: ViewGroup,
            state: FloatingNavState,
            nativeTab: ViewGroup
        ): Int {

            val host = state.bannerRef.get()?.parent as? ViewGroup ?: nativeTab.parent as? ViewGroup
            val pager = state.viewPagerRef.get()?.takeIf { it.isAttachedToWindow }
                ?: (if (host != null) findHomeViewPager(host, decor) else null)?.also {
                    state.viewPagerRef = WeakReference(it)
                }
            if (pager != null) {
                try {
                    val m = viewPagerGetCurrentItem
                        ?: pager.javaClass.getMethod("getCurrentItem").also { viewPagerGetCurrentItem = it }
                    val cur = (m.invoke(pager) as? Number)?.toInt() ?: -1
                    if (cur in 0..3) return cur
                } catch (_: Throwable) {
                }
            }

            try {
                val m = bottomTabGetCurIdx
                    ?: nativeTab.javaClass.getMethod("getCurIdx").also { bottomTabGetCurIdx = it }
                val cur = (m.invoke(nativeTab) as? Number)?.toInt() ?: -1
                if (cur in 0..3) return cur
            } catch (_: Throwable) {
            }
            return state.selectedTab.coerceIn(0, 3)
        }

        private fun resolveLiveViewPagerScrollPos(pager: ViewGroup?): Float? {
            if (pager == null || pager.width <= 0) return null
            val margin = try {
                val m = viewPagerGetPageMargin
                    ?: pager.javaClass.getMethod("getPageMargin").also { viewPagerGetPageMargin = it }
                (m.invoke(pager) as? Number)?.toInt() ?: 0
            } catch (_: Throwable) {
                0
            }
            val pageSpan = (pager.width + margin).coerceAtLeast(1)
            return (pager.scrollX.toFloat() / pageSpan.toFloat()).coerceIn(0f, 3f)
        }

        private fun switchHomeTabSmooth(decor: ViewGroup?, nativeTab: ViewGroup?, targetIdx: Int) {
            val st = decor?.let { navStateByDecor[it] }
            val host = st?.bannerRef?.get()?.parent as? ViewGroup ?: nativeTab?.parent as? ViewGroup
            val pager = st?.viewPagerRef?.get()?.takeIf { it.isAttachedToWindow }
                ?: (if (decor != null && host != null) findHomeViewPager(host, decor) else null)?.also {
                    st?.viewPagerRef = WeakReference(it)
                }

            val curIdx = if (pager != null) {
                try {
                    val m = viewPagerGetCurrentItem
                        ?: pager.javaClass.getMethod("getCurrentItem").also { viewPagerGetCurrentItem = it }
                    (m.invoke(pager) as? Number)?.toInt() ?: -1
                } catch (_: Throwable) {
                    -1
                }
            } else {
                -1
            }

            if (pager != null && targetIdx in 0..3 && curIdx in 0..3 && targetIdx != curIdx) {
                try {
                    val setCur = viewPagerSetCurrentItem2 ?: pager.javaClass.getMethod(
                        "setCurrentItem",
                        Int::class.javaPrimitiveType,
                        Boolean::class.javaPrimitiveType
                    ).also { viewPagerSetCurrentItem2 = it }
                    setCur.invoke(pager, targetIdx, true)

                    val afterIdx = try {
                        (viewPagerGetCurrentItem?.invoke(pager) as? Number)?.toInt() ?: targetIdx
                    } catch (_: Throwable) {
                        targetIdx
                    }
                    if (afterIdx == targetIdx) {
                        return
                    }
                } catch (t: Throwable) {
                    DxLog.d(TAG, "Smooth ViewPager switch fallback: ${t.message}")
                }
            }
            getNativeTabSlot(nativeTab, targetIdx)?.performClick()
        }

        private fun resolveSystemNavExtraInsetPx(decor: ViewGroup, nativeTab: ViewGroup, dp: Float): Int {
            var sysBottom = nativeTab.paddingBottom
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    val navBottom = decor.rootWindowInsets?.getInsets(android.view.WindowInsets.Type.navigationBars())?.bottom ?: 0
                    if (navBottom > sysBottom) sysBottom = navBottom
                } catch (_: Throwable) {
                }
            }

            val threshold = (26f * dp).toInt()
            return if (sysBottom > threshold) (sysBottom - (12f * dp).toInt()).coerceAtLeast(0) else 0
        }

        private fun installOrSyncFloatingNavBar(decor: ViewGroup, nativeTab: ViewGroup, isNight: Boolean, dp: Float) {
            val screenH = decor.resources.displayMetrics.heightPixels
            val host = resolveFullScreenFrameHost(decor, nativeTab, screenH) ?: return
            val decRef = WeakReference(decor)
            val tabRef = WeakReference(nativeTab)
            val extraNavInset = resolveSystemNavExtraInsetPx(decor, nativeTab, dp)
            val navH = computeEffectiveNavHostHeightPx(extraNavInset, dp, lastConfig)

            var navBar = host.findViewWithTag<FloatingGoogleNavBarView>(TAG_FLOATING_NAV)
            if (navBar == null) {
                navBar = FloatingGoogleNavBarView(
                    context = host.context,
                    onTabClick = { idx ->
                        val dec = decRef.get()
                        dec?.let { d ->
                            navStateByDecor[d]?.let { st ->
                                st.selectedTab = idx
                                st.lastUserTabTapIdx = idx
                                st.lastUserTabTapMs = SystemClock.uptimeMillis()
                            }
                        }
                        switchHomeTabSmooth(dec, tabRef.get(), idx)
                    },
                    onPlusClick = {
                        decRef.get()?.let { triggerNativeHomePlus(it) }
                    },
                    onScrubProgress = { exactPos ->
                        val dec = decRef.get() ?: return@FloatingGoogleNavBarView
                        val vp = navStateByDecor[dec]?.viewPagerRef?.get() ?: return@FloatingGoogleNavBarView
                        if (vp.width > 0) {
                            val targetScrollX = (exactPos * vp.width).toInt().coerceIn(0, vp.width * 3)
                            vp.scrollTo(targetScrollX, vp.scrollY)

                            val b = navStateByDecor[dec]?.bannerRef?.get()
                            if (b != null) {
                                val fade = (1f - (exactPos - 2.0f).coerceIn(0f, 1f))
                                b.alpha = fade
                                val wantVis = if (fade > 0.02f) View.VISIBLE else View.INVISIBLE
                                if (b.visibility != wantVis) b.visibility = wantVis
                            }
                        }
                    },
                    onScrubEnd = { finalTab ->
                        val dec = decRef.get()
                        dec?.let { d ->
                            navStateByDecor[d]?.let { st ->
                                st.selectedTab = finalTab
                                st.lastUserTabTapIdx = finalTab
                                st.lastUserTabTapMs = SystemClock.uptimeMillis()
                            }
                        }
                        switchHomeTabSmooth(dec, tabRef.get(), finalTab)
                    }
                ).apply {
                    tag = TAG_FLOATING_NAV
                    setExtraBottomInsetPx(extraNavInset)
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        navH,
                        Gravity.BOTTOM
                    )
                }
                host.addView(navBar)
            }

            var banner = host.findViewWithTag<HomeMonetBannerView>(TAG_MONET_BANNER)
            val bannerH = computeEffectiveBannerHeightPx(screenH, dp, lastConfig)
            val bannerOffY = computeBannerOffsetYPx(dp, lastConfig).toFloat()
            val isNewBanner = banner == null
            if (banner == null) {
                val created = HomeMonetBannerView(
                    context = host.context,
                    onAvatarClick = {
                        decRef.get()?.let { openMinusOneDrawer(it) }
                    },
                    onSearchClick = {
                        decRef.get()?.let { triggerHomeSearch(it) }
                    },
                    onWeatherClick = {
                        val b = decRef.get()?.let { navStateByDecor[it]?.bannerRef?.get() }
                        val alertOn = lastConfig?.isBannerWeatherAlertEnabled() != false
                        WeChatRealDataProvider.refreshWeatherAsync(host.context, force = true) { updated ->
                            b?.updateWeather(updated, alertEnabled = alertOn)
                        }
                    }
                ).apply {
                    tag = TAG_MONET_BANNER
                    elevation = 0f
                    translationY = bannerOffY
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        bannerH,
                        Gravity.TOP
                    )
                }
                banner = created
                host.addView(created)

                val bRef = WeakReference(created)
                val alertOn = lastConfig?.isBannerWeatherAlertEnabled() != false
                WeChatRealDataProvider.refreshWeatherAsync(host.context) { updated ->
                    bRef.get()?.updateWeather(updated, alertEnabled = alertOn)
                }
            } else {
                val curLp = banner.layoutParams as? FrameLayout.LayoutParams
                if (curLp == null || curLp.height != bannerH || curLp.gravity != Gravity.TOP) {
                    banner.layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        bannerH,
                        Gravity.TOP
                    )
                }
                if (kotlin.math.abs(banner.translationY - bannerOffY) > 0.5f) banner.translationY = bannerOffY
            }

            removeDuplicateChromeViews(decor, navBar, banner)

            val state = navStateByDecor.computeIfAbsent(decor) { FloatingNavState() }
            unwrapActivity(host.context)?.let { state.activityRef = WeakReference(it) }
            state.navBarRef = WeakReference(navBar)
            state.bannerRef = WeakReference(banner)
            state.nativeTabRef = WeakReference(nativeTab)
            findHomeViewPager(host, decor)?.let { state.viewPagerRef = WeakReference(it) }
            if (isNewBanner) {
                val liveTab = resolveLiveActiveHomeTab(decor, state, nativeTab)
                state.selectedTab = liveTab
                navBar.setSelectedTab(liveTab, animate = false)
            }
            syncFloatingNavBar(decor, isNight, isDarkCardTheme())
        }

        private fun resolveActivityForDecor(decor: ViewGroup): Activity? {
            navStateByDecor[decor]?.activityRef?.get()?.let { if (!it.isFinishing && !it.isDestroyed) return it }
            unwrapActivity(decor.context)?.let { return it }
            navStateByDecor[decor]?.nativeTabRef?.get()?.context?.let { unwrapActivity(it) }?.let { return it }
            return synchronized(trackedActivities) {
                trackedActivities.firstOrNull { !it.isFinishing && !it.isDestroyed && it.window?.decorView === decor }
            }
        }

        private fun openMinusOneDrawer(decor: ViewGroup) {
            val act = resolveActivityForDecor(decor)
            if (act == null) {
                DxLog.w(TAG, "openMinusOneDrawer: could not resolve LauncherUI Activity")
                return
            }
            val scheme = resolveMonetScheme(act)
            MinusOneDrawerOverlay.show(act, scheme, lastConfig)
        }

        private fun triggerHomeSearch(decor: ViewGroup) {
            val act = resolveActivityForDecor(decor)
            val state = navStateByDecor[decor]
            val searchView = state?.actionBarSearchRef?.get()
            if (searchView != null && searchView.isAttachedToWindow) {
                if (fireHiddenClick(searchView)) return
                if (searchView is ViewGroup) {
                    for (i in 0 until searchView.childCount) {
                        val c = searchView.getChildAt(i) ?: continue
                        if (fireHiddenClick(c)) return
                    }
                }
            }
            if (act != null) {
                WeChatRealDataProvider.startWeChatActivity(act, "com.tencent.mm.plugin.fts.ui.FTSMainUI")
            }
        }

        private fun getNativeTabSlot(nativeTab: ViewGroup?, index: Int): View? {
            if (nativeTab == null || nativeTab.childCount == 0) return null
            val row = nativeTab.getChildAt(0) as? ViewGroup ?: return null
            return if (index in 0 until row.childCount) row.getChildAt(index) else null
        }

        private fun triggerNativeHomePlus(
            decor: ViewGroup,
            allowFallbackOverlay: Boolean = true
        ): Boolean {
            val state = navStateByDecor[decor]
            val act = resolveActivityForDecor(decor)
            val isQuickActionDispatch = !allowFallbackOverlay || SettingsEntry.pendingQuickActionTitle != null

            if (!isQuickActionDispatch && act != null && SettingsEntry.customPlusMenuPresenter != null) {
                if (SettingsEntry.tryShowHomePlusMenu(act)) {
                    SettingsEntry.lastCustomPlusShowMs = SystemClock.uptimeMillis()
                    return true
                }
                if (showFallbackPlusSpeedDial(act)) {
                    SettingsEntry.lastCustomPlusShowMs = SystemClock.uptimeMillis()
                    DxLog.i(TAG, "Detached '+' opened direct Monet speed-dial (tab=${state?.selectedTab})")
                    return true
                }
            }

            val beforeMs = SettingsEntry.lastPlusMenuEventMs

            fun tryFireTarget(target: View?, label: String): Boolean {
                if (target == null || !target.isAttachedToWindow) return false
                fireHiddenClick(target)
                if (SettingsEntry.lastPlusMenuEventMs != beforeMs) {
                    DxLog.i(TAG, "Detached '+' opened menu via $label (${target.javaClass.simpleName}, tab=${state?.selectedTab})")
                    return true
                }
                if (target is ViewGroup) {
                    for (i in 0 until target.childCount) {
                        val c = target.getChildAt(i) ?: continue
                        fireHiddenClick(c)
                        if (SettingsEntry.lastPlusMenuEventMs != beforeMs) {
                            DxLog.i(TAG, "Detached '+' opened menu via $label child (${c.javaClass.simpleName}, tab=${state?.selectedTab})")
                            return true
                        }
                    }
                }
                return false
            }

            val abContainer = state?.actionBarContainerRef?.get()
            val wasInvisible = abContainer != null && abContainer.visibility == View.INVISIBLE
            try {
                if (wasInvisible) {
                    abContainer?.visibility = View.VISIBLE
                }
                if (abContainer != null && state?.actionBarPlusRef?.get()?.isAttachedToWindow != true) {
                    relocateHomeTopPlusButton(decor, abContainer, isTaskBar = false)
                }
                if (tryFireTarget(state?.actionBarPlusRef?.get(), "ActionBar+")) {
                    return true
                }
            } finally {
                if (wasInvisible) {
                    abContainer?.visibility = View.INVISIBLE
                }
            }

            if (tryFireTarget(state?.taskBarPlusRef?.get(), "TaskBar+")) {
                return true
            }

            if (act != null && SettingsEntry.tryShowHomePlusMenu(act)) {
                return if (isQuickActionDispatch) SettingsEntry.pendingQuickActionTitle == null else true
            }

            if (!isQuickActionDispatch && act != null && showFallbackPlusSpeedDial(act)) {
                SettingsEntry.lastCustomPlusShowMs = SystemClock.uptimeMillis()
                DxLog.i(TAG, "Detached '+' opened direct Monet speed-dial fallback (tab=${state?.selectedTab})")
                return true
            }
            DxLog.w(
                TAG,
                "Detached '+' failed to open menu (tab=${state?.selectedTab}, ab=${state?.actionBarPlusRef?.get() != null}, " +
                    "tb=${state?.taskBarPlusRef?.get() != null}, abCont=${abContainer != null})"
            )
            return false
        }

        private fun buildPrivacyPlusEntry(): SettingsEntry.PlusMenuEntry {
            val active = PrivacyBlurEngine.isActive()
            return SettingsEntry.PlusMenuEntry(
                nativeIndex = MonetPlusSpeedDialOverlay.MENU_ID_PRIVACY_BLUR,
                title = if (active) "关闭隐私防窥" else "开启隐私防窥",
                iconDrawable = null,
                isDxSettings = false
            )
        }

        private fun togglePrivacyBlurFromUi(act: Activity, cfg: DxConfig? = lastConfig) {
            val next = !PrivacyBlurEngine.isActive()
            val decor = act.window?.decorView as? ViewGroup
            PrivacyBlurEngine.registerActivity(act)
            PrivacyBlurEngine.setEnabled(next, cfg ?: lastConfig, decor)
            decor?.let { d -> navStateByDecor[d]?.bannerRef?.get()?.invalidate() }
            MinusOneDrawerOverlay.refreshPrivacyIfShowing(act)
            try {
                android.widget.Toast.makeText(
                    act,
                    if (next) "隐私防窥模式已开启" else "隐私防窥模式已关闭",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            } catch (_: Throwable) {
            }
        }

        private fun showFallbackPlusSpeedDial(act: Activity): Boolean {
            val scheme = resolveMonetScheme(act)
            val effectiveDark = scheme.isDark
            val leftHanded = lastConfig?.isGlobalBgLeftHanded() == true
            val entries = listOf(
                SettingsEntry.PlusMenuEntry(-1, "DX设置", null, true),
                buildPrivacyPlusEntry(),
                SettingsEntry.PlusMenuEntry(0, "发起群聊", null, false),
                SettingsEntry.PlusMenuEntry(1, "添加朋友", null, false),
                SettingsEntry.PlusMenuEntry(2, "扫一扫", null, false),
                SettingsEntry.PlusMenuEntry(3, "收付款", null, false)
            )
            return MonetPlusSpeedDialOverlay.show(act, entries, scheme, effectiveDark, leftHanded) { chosen ->
                if (chosen.nativeIndex == MonetPlusSpeedDialOverlay.MENU_ID_PRIVACY_BLUR) {
                    togglePrivacyBlurFromUi(act, lastConfig)
                } else if (chosen.isDxSettings) {
                    SettingsEntry.openDxPanel(act)
                } else {
                    val fallbackCls = when (chosen.title) {
                        "添加朋友" -> "com.tencent.mm.plugin.subapp.ui.pluginapp.AddMoreFriendsUI"
                        "扫一扫" -> "com.tencent.mm.plugin.scanner.ui.BaseScanUI"
                        "收付款" -> "com.tencent.mm.plugin.offline.ui.WalletOfflineEntranceUI"
                        else -> "com.tencent.mm.ui.contact.SelectContactUI"
                    }
                    WeChatRealDataProvider.openPlusQuickAction(act, chosen.title, fallbackCls)
                }
            }
        }

        private fun fireHiddenClick(v: View): Boolean {
            val wasClickable = v.isClickable
            val wasEnabled = v.isEnabled
            v.isClickable = true
            v.isEnabled = true
            return try {
                v.performClick()
            } catch (t: Throwable) {
                DxLog.w(TAG, "fireHiddenClick failed: ${t.message}")
                false
            } finally {
                v.isClickable = wasClickable
                v.isEnabled = wasEnabled
            }
        }

        private fun resolveCachedChatHost(decor: ViewGroup, state: FloatingNavState): ViewGroup? {
            val cached = state.chatHostRef.get()
            if (cached != null && cached.isAttachedToWindow) {
                return cached
            }
            val now = SystemClock.uptimeMillis()
            if (now - state.lastChatHostScanMs < 250L) return null
            state.lastChatHostScanMs = now
            return findActiveTestTimeForChatting(decor)?.also {
                state.chatHostRef = WeakReference(it)
            }
        }

        private fun syncFloatingNavBar(
            decor: ViewGroup,
            isNight: Boolean,
            darkCard: Boolean,
            forcedTab: Int = -1,
            preloadedScheme: MaterialMonetScheme? = null,
            fastSwipeOnly: Boolean = false,
            preloadedScrollPos: Float? = null
        ) {
            val state = navStateByDecor[decor] ?: return
            val navBar = state.navBarRef.get() ?: return
            val nativeTab = state.nativeTabRef.get() ?: return
            val dp = decor.resources.displayMetrics.density
            val nowMs = SystemClock.uptimeMillis()

            if (fastSwipeOnly) {
                val liveScrollPos = preloadedScrollPos ?: resolveLiveViewPagerScrollPos(state.viewPagerRef.get())
                if (liveScrollPos != null) {
                    val nearestTab = kotlin.math.round(liveScrollPos).toInt().coerceIn(0, 3)
                    state.selectedTab = nearestTab
                    if (!navBar.isScrubbing()) {
                        navBar.setLiveScrollPosition(liveScrollPos, nearestTab)
                    }
                    val b = state.bannerRef.get()
                    if (b != null && nativeTab.translationY <= 4f) {
                        val fade = (1f - (liveScrollPos - 2.0f).coerceIn(0f, 1f))

                        val wantVis = if (fade > 0.02f) View.VISIBLE else View.INVISIBLE
                        if (b.visibility != wantVis) b.visibility = wantVis
                        if (wantVis == View.VISIBLE && kotlin.math.abs(b.alpha - fade) > 0.01f) {
                            b.alpha = fade
                        }
                    }
                }
                return
            }

            val scheme = preloadedScheme ?: if (darkCard) resolveMonetScheme(decor.context) else null
            navBar.updateTheme(isNight, darkCard, scheme)
            navBar.setLeftHanded(cachedLeftHanded)
            lastConfig?.let { cfg ->
                val uiScale = cfg.uiScaleFactor().coerceIn(0.80f, 1.25f)
                val scaledDockH = (cfg.getDockHeightDp() * uiScale).toInt().coerceIn(40, 82)
                val scaledDockScalePct = (cfg.getDockScalePct() * uiScale).toInt().coerceIn(70, 130)
                navBar.setDiyLayout(
                    offsetYDp = cfg.getDockOffsetYDp(),
                    heightDp = scaledDockH,
                    scalePct = scaledDockScalePct,
                    widthPct = cfg.getDockWidthPct()
                )
            }

            if (nowMs - state.lastExtraInsetMs >= 600L || forcedTab in 0..3) {
                state.lastExtraInsetMs = nowMs
                state.cachedExtraInsetPx = resolveSystemNavExtraInsetPx(decor, nativeTab, dp)
            }
            val extraInset = state.cachedExtraInsetPx
            val wantNavH = computeEffectiveNavHostHeightPx(extraInset, dp, lastConfig)
            navBar.setExtraBottomInsetPx(extraInset)
            val curNavLp = navBar.layoutParams as? FrameLayout.LayoutParams
            if (curNavLp == null || curNavLp.height != wantNavH || curNavLp.gravity != Gravity.BOTTOM) {
                navBar.layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    wantNavH,
                    Gravity.BOTTOM
                )
            }

            state.bannerRef.get()?.let { b ->
                val screenH = decor.resources.displayMetrics.heightPixels
                val wantBH = computeEffectiveBannerHeightPx(screenH, dp, lastConfig)
                val wantOffY = computeBannerOffsetYPx(dp, lastConfig).toFloat()
                val curBLp = b.layoutParams as? FrameLayout.LayoutParams
                if (curBLp == null || curBLp.height != wantBH || curBLp.gravity != Gravity.TOP) {
                    b.layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        wantBH,
                        Gravity.TOP
                    )
                }
                if (kotlin.math.abs(b.translationY - wantOffY) > 0.5f) {
                    b.translationY = wantOffY
                }
            }

            val liveTab = if (forcedTab in 0..3) {
                state.lastUserTabTapIdx = -1
                forcedTab
            } else {
                val queried = resolveLiveActiveHomeTab(decor, state, nativeTab)
                val withinTapGrace = state.lastUserTabTapIdx in 0..3 && (nowMs - state.lastUserTabTapMs) < 280L
                if (withinTapGrace && queried != state.lastUserTabTapIdx) {
                    state.lastUserTabTapIdx
                } else {
                    if (queried == state.lastUserTabTapIdx) state.lastUserTabTapIdx = -1
                    queried
                }
            }
            if (state.selectedTab != liveTab) {
                state.selectedTab = liveTab
            }

            val activeChatHost = resolveCachedChatHost(decor, state)
            val homeCont = resolveHomeContainer(decor, activeChatHost, nativeTab, state)
            val activeSwipe = activeChatHost?.let { findSwipeChild(it) }
            val activeFrosted = activeChatHost?.let { findChatFrostedChild(it) }
            val interactiveChatDragging = state.didInteractiveSwipeDrag ||
                (activeSwipe != null && kotlin.math.abs(activeSwipe.scrollX) > (2 * dp).toInt()) ||
                (state.isTouchDownInChat && activeFrosted != null && activeFrosted.left > (2 * dp).toInt())
            val enterAnimating = state.chatEnterAnimator?.isRunning == true
            val exitAnimating = state.chatExitOverlayRef.get() != null
            val chatHostVisible = activeChatHost != null && activeChatHost.visibility == View.VISIBLE && activeChatHost.alpha > 0.01f
            val desktopOverlayOpen: Boolean
            val secondaryOverlay: Boolean
            if (chatHostVisible) {
                desktopOverlayOpen = false
                secondaryOverlay = true
            } else {
                if (nowMs - state.lastOverlayScanMs >= 160L || forcedTab in 0..3) {
                    state.lastOverlayScanMs = nowMs
                    state.cachedDesktopOverlayOpen = isAppBrandDesktopVisible(decor)
                    state.cachedSecondaryChatOverlay = !state.cachedDesktopOverlayOpen && hasVisibleChattingContainer(decor)
                }
                desktopOverlayOpen = state.cachedDesktopOverlayOpen
                secondaryOverlay = state.cachedSecondaryChatOverlay
            }
            val overlayOpen = desktopOverlayOpen ||
                chatHostVisible ||
                isEmbeddedChatOpen(state.bannerRef.get()?.parent as? ViewGroup) ||
                secondaryOverlay

            val keepHomeVisible = enterAnimating || exitAnimating || interactiveChatDragging || !overlayOpen
            if (keepHomeVisible) {
                ensureHomeChainVisible(decor, activeChatHost, nativeTab, state)
            }

            val homeContVisible = homeCont != null && homeCont.visibility == View.VISIBLE &&
                (nativeTab.parent as? View)?.visibility == View.VISIBLE
            val hideForOverlay = overlayOpen && !enterAnimating && !exitAnimating && !interactiveChatDragging && !homeContVisible
            val homeChromeEligible = nativeTab.visibility == View.VISIBLE || enterAnimating || exitAnimating || interactiveChatDragging || homeContVisible

            val banner = state.bannerRef.get()
            if (banner != null) {
                val monetForBanner = scheme ?: resolveMonetScheme(decor.context)
                val cachedWeather = WeChatRealDataProvider.getCachedWeather(decor.context)
                var prof = state.cachedProfile
                if (prof == null || (nowMs - state.lastProfileReadMs) >= 2500L) {
                    state.lastProfileReadMs = nowMs
                    prof = WeChatRealDataProvider.readProfile(decor.context)
                    state.cachedProfile = prof
                }
                val alertOn = lastConfig?.isBannerWeatherAlertEnabled() != false
                banner.update(monetForBanner, prof, cachedWeather, alertEnabled = alertOn, cfg = lastConfig)
                if (!cachedWeather.loaded) {
                    val bRef = WeakReference(banner)
                    WeChatRealDataProvider.refreshWeatherAsync(decor.context) { updated ->
                        bRef.get()?.updateWeather(updated, alertEnabled = alertOn)
                    }
                }
                if (nowMs - state.lastPickupScanMs >= 15000L) {
                    state.lastPickupScanMs = nowMs
                    if (lastConfig?.isMeHubEnabled() == true &&
                        lastConfig?.isMeHubPickupEnabled() == true &&
                        lastConfig?.isPickupAutoWeChatScanEnabled() != false
                    ) {
                        WeChatRealDataProvider.scanRecentWeChatPickupCodesAsync(decor.context) { added ->
                            if (added > 0) {
                                com.example.dx.feature.personal.MePersonalHubEngine.refreshAllLiveActivities(lastConfig, force = true)
                            }
                        }
                    }
                }

                val wantBannerOffY = computeBannerOffsetYPx(dp, lastConfig).toFloat()
                if (kotlin.math.abs(banner.translationY - wantBannerOffY) > 0.5f) {
                    banner.translationY = wantBannerOffY
                }
                if (banner.top > (4 * dp).toInt()) {
                    val screenH = decor.resources.displayMetrics.heightPixels
                    val bannerH = computeEffectiveBannerHeightPx(screenH, dp, lastConfig)
                    banner.layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        bannerH,
                        Gravity.TOP
                    )
                }
                val taskBarPulledDown = nativeTab.translationY > (24f * dp)
                val liveScrollPosForBanner = resolveLiveViewPagerScrollPos(state.viewPagerRef.get())
                val bannerFadeAlpha = if (liveScrollPosForBanner != null) {
                    (1f - (liveScrollPosForBanner - 2.0f).coerceIn(0f, 1f))
                } else {
                    if (liveTab == 3) 0f else 1f
                }
                val showBanner = !desktopOverlayOpen && !taskBarPulledDown && homeChromeEligible &&
                    !hideForOverlay && bannerFadeAlpha > 0.02f && nativeTab.translationY <= 4f

                val wantBannerVis = if (showBanner) View.VISIBLE else View.INVISIBLE
                if (banner.visibility != wantBannerVis) {
                    banner.visibility = wantBannerVis

                    val trackedLists = listsByDecor[decor]
                    if (trackedLists != null) {
                        val bH = banner.height.takeIf { it > 0 }
                            ?: (decor.resources.displayMetrics.heightPixels * 0.17f).toInt().coerceAtLeast((116f * dp).toInt())
                        val snap = synchronized(trackedLists) { trackedLists.mapNotNull { it.get() } }
                        for (lv in snap) {
                            if (isConversationListName(lv.javaClass.name)) {
                                applyConversationBannerClip(lv, bH, showBanner)
                            }
                        }
                    }
                }
                if (showBanner && kotlin.math.abs(banner.alpha - bannerFadeAlpha) > 0.01f) {
                    banner.alpha = bannerFadeAlpha
                }
            }

            val taskBarCont = state.taskBarContainerRef.get()
            if (taskBarCont != null && taskBarCont.isAttachedToWindow) {
                val wantTbAlpha = when {
                    desktopOverlayOpen -> 1f
                    nativeTab.translationY <= 4f -> 0f
                    else -> ((nativeTab.translationY - 4f) / (28f * dp)).coerceIn(0f, 1f)
                }
                if (kotlin.math.abs(taskBarCont.alpha - wantTbAlpha) > 0.01f) {
                    taskBarCont.alpha = wantTbAlpha
                }
            }

            val taskBarPulledDown = !overlayOpen && nativeTab.translationY > (24f * dp)
            val hideDockForChat = chatHostVisible && !enterAnimating && !exitAnimating && !interactiveChatDragging
            val wantVis = if (!desktopOverlayOpen && !taskBarPulledDown && homeChromeEligible && !hideForOverlay && !hideDockForChat) View.VISIBLE else View.GONE
            if (navBar.visibility != wantVis) {
                navBar.visibility = wantVis
            }
            val wantNavTransY = if (!overlayOpen && !enterAnimating && !exitAnimating && !interactiveChatDragging) {
                nativeTab.translationY.coerceAtLeast(0f)
            } else {
                0f
            }
            if (kotlin.math.abs(navBar.translationY - wantNavTransY) > 0.5f) {
                navBar.translationY = wantNavTransY
            }

            val wantNavTransX = if ((overlayOpen || interactiveChatDragging) && homeCont != null) {
                homeCont.translationX
            } else {
                0f
            }
            if (kotlin.math.abs(navBar.translationX - wantNavTransX) > 0.5f) {
                navBar.translationX = wantNavTransX
            }

            if (nowMs - state.lastDockPlusSyncMs >= 400L || forcedTab in 0..3) {
                state.lastDockPlusSyncMs = nowMs
                state.cachedDockPlusEnabled = lastConfig?.isDockPlusButtonEnabled() != false
            }
            navBar.setShowPlusButton(state.cachedDockPlusEnabled)

            val liveScrollPos = preloadedScrollPos ?: resolveLiveViewPagerScrollPos(state.viewPagerRef.get())
            if (!navBar.isScrubbing()) {
                if (liveScrollPos != null) {
                    navBar.setLiveScrollPosition(liveScrollPos, liveTab)
                } else {
                    navBar.setSelectedTab(liveTab, animate = wantVis == View.VISIBLE)
                }
            }

            if (liveTab != state.lastSweptTab) {
                state.lastSweptTab = liveTab
                state.pendingTabSweep = true
            }
            val settled = liveScrollPos == null || kotlin.math.abs(liveScrollPos - kotlin.math.round(liveScrollPos)) < 0.004f
            if (state.pendingTabSweep && settled && !navBar.isScrubbing() && (nowMs - lastTouchUptimeMs) >= 180L) {
                state.pendingTabSweep = false
                val vp = state.viewPagerRef.get()
                if (vp != null && vp.isAttachedToWindow) {
                    clearNeutralBackgrounds(decor, vp, isNight, dp, depth = 1)
                }
            }

            if (wantVis != View.VISIBLE || (nowMs - state.lastBadgeSyncMs) < 200L) return
            state.lastBadgeSyncMs = nowMs

            val row = nativeTab.getChildAt(0) as? ViewGroup ?: return
            val tabCount = min(4, row.childCount)
            for (i in 0 until tabCount) {
                val slot = row.getChildAt(i) as? ViewGroup ?: continue

                var countText: String? = null
                var hasRedDot = false
                val innerLinear = slot.getChildAt(0) as? ViewGroup
                val iconHolder = innerLinear?.getChildAt(0) as? ViewGroup
                if (iconHolder != null) {
                    for (j in 0 until iconHolder.childCount) {
                        val c = iconHolder.getChildAt(j) ?: continue
                        if (c.visibility != View.VISIBLE) continue
                        if (c is TextView) {
                            val t = c.text?.toString()?.trim()
                            if (!t.isNullOrEmpty()) countText = t
                        } else if (c is ImageView && !c.javaClass.name.endsWith("TabIconView")) {
                            hasRedDot = true
                        }
                    }
                }
                navBar.updateBadge(i, countText, hasRedDot)
            }
        }

        private fun findActiveTestTimeForChatting(decor: ViewGroup): ViewGroup? {
            var withSwipe: ViewGroup? = null
            var nonFirstScreenHost: ViewGroup? = null
            var anyHost: ViewGroup? = null
            fun scan(v: View, depth: Int): ViewGroup? {
                if (depth > 14) return null
                if (v is ViewGroup) {
                    if (v.javaClass.name.endsWith("TestTimeForChatting")) {
                        val parentName = (v.parent as? View)?.javaClass?.name.orEmpty()
                        val isDummyInFirstScreen = parentName.endsWith("FirstScreenFrameLayout")
                        if (!isDummyInFirstScreen && v.visibility == View.VISIBLE && v.childCount > 0) return v
                        if (!isDummyInFirstScreen && withSwipe == null && findSwipeChild(v) != null) withSwipe = v
                        if (!isDummyInFirstScreen && nonFirstScreenHost == null) nonFirstScreenHost = v
                        if (!isDummyInFirstScreen && anyHost == null) anyHost = v
                    }
                    for (i in 0 until v.childCount) {
                        val c = v.getChildAt(i) ?: continue
                        val hit = scan(c, depth + 1)
                        if (hit != null) return hit
                    }
                }
                return null
            }
            return scan(decor, 0) ?: withSwipe ?: nonFirstScreenHost ?: anyHost
        }

        private fun findSwipeChild(chatHost: ViewGroup): ViewGroup? {
            for (i in 0 until chatHost.childCount) {
                val c = chatHost.getChildAt(i)
                if (c is ViewGroup && c.javaClass.name.endsWith("SwipeBackLayout")) return c
            }
            return null
        }

        private fun captureTappedChatCardRect(decor: ViewGroup, state: FloatingNavState, rawX: Float, rawY: Float, dp: Float) {
            val lists = listsByDecor[decor] ?: return
            val loc = IntArray(2)
            val decorLoc = IntArray(2)
            decor.getLocationOnScreen(decorLoc)
            val cfg = lastConfig
            val marginPct = (cfg?.getChatCardMarginXPct() ?: 6) / 100f
            val gapY = cfg?.getChatCardGapYPct() ?: 5
            val radiusMode = cfg?.getChatCardRadiusMode() ?: 1

            synchronized(lists) {
                for (ref in lists) {
                    val lv = ref.get() ?: continue
                    if (!lv.isShown || !isConversationListName(lv.javaClass.name)) continue
                    for (i in 0 until lv.childCount) {
                        val row = lv.getChildAt(i) ?: continue
                        if (!row.isShown || row.width <= 0 || row.height <= 0) continue
                        row.getLocationOnScreen(loc)
                        val rx = loc[0]
                        val ry = loc[1]
                        if (rawX >= rx && rawX <= rx + row.width && rawY >= ry && rawY <= ry + row.height) {
                            val w = row.width.toFloat()
                            val padX = (w * marginPct).toInt()
                            val padY = (w * (0.006f + gapY * 0.0024f)).toInt()
                            val cardLeft = (rx - decorLoc[0]) + padX
                            val cardTop = (ry - decorLoc[1]) + padY
                            val cardRight = (rx - decorLoc[0]) + row.width - padX
                            val cardBottom = (ry - decorLoc[1]) + row.height - padY
                            val cardH = (cardBottom - cardTop).toFloat().coerceAtLeast(48f * dp)
                            state.prevTappedCardRect = state.lastTappedCardRect?.let { Rect(it) }
                            state.lastTappedCardRect = Rect(cardLeft, cardTop, cardRight, cardBottom)
                            state.lastTappedCardRadiusPx = when (radiusMode) {
                                0 -> {
                                    val maxR = min(18f * dp, cardH * 0.45f)
                                    (cardH * 0.16f).coerceIn(min(10f * dp, maxR), maxR)
                                }
                                2 -> {
                                    val maxR = cardH * 0.50f
                                    (cardH * 0.42f).coerceIn(min(18f * dp, maxR), maxR)
                                }
                                else -> {
                                    val maxR = cardH * 0.45f
                                    (cardH * 0.307f).coerceIn(min(14f * dp, maxR), maxR)
                                }
                            }
                            return
                        }
                    }
                }
            }
        }

        private fun findChatFrostedChild(chatHost: ViewGroup): View? {
            val swipe = findSwipeChild(chatHost) ?: return null
            for (i in 0 until swipe.childCount) {
                val c = swipe.getChildAt(i) ?: continue
                if (c.javaClass.name.endsWith("FrostedContentView") || (c.width > 0 && c.height > 0)) {
                    return c
                }
            }
            return null
        }

        private fun capturePendingChatExitSnapshot(
            state: FloatingNavState,
            explicitHost: ViewGroup? = null,
            force: Boolean = false
        ): Boolean {
            val style = lastConfig?.getChatTransitionStyle() ?: DxConfig.CHAT_ANIM_DEFAULT
            if (style == DxConfig.CHAT_ANIM_DEFAULT) return false
            val now = SystemClock.uptimeMillis()

            if (!force &&
                state.pendingExitSnapshot != null &&
                !state.pendingExitSnapshot!!.isRecycled &&
                (now - state.pendingExitCapturedAtMs) <= 650L
            ) {
                return true
            }
            val chatHost = explicitHost ?: state.chatHostRef.get() ?: return false

            val drawTarget: View = findChatFrostedChild(chatHost)?.takeIf { it.width > 0 && it.height > 0 }
                ?: chatHost
            if (drawTarget.width <= 0 || drawTarget.height <= 0) return false
            if (drawTarget === chatHost && (chatHost.visibility != View.VISIBLE || chatHost.alpha < 0.05f)) return false
            return try {
                state.pendingExitSnapshot?.let { old -> if (!old.isRecycled) old.recycle() }
                val privacyOn = PrivacyBlurEngine.isActive()
                val bmp = if (privacyOn) {

                    val sw = (drawTarget.width / 16).coerceAtLeast(36)
                    val sh = (drawTarget.height / 16).coerceAtLeast(64)
                    val small = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
                    val c = Canvas(small)
                    c.scale(sw.toFloat() / drawTarget.width.toFloat(), sh.toFloat() / drawTarget.height.toFloat())
                    drawTarget.draw(c)
                    small
                } else {

                    val full = Bitmap.createBitmap(drawTarget.width, drawTarget.height, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(full)
                    drawTarget.draw(canvas)
                    full
                }
                state.pendingExitSnapshot = bmp
                state.pendingExitCapturedAtMs = now
                true
            } catch (t: Throwable) {
                DxLog.d(TAG, "capturePendingChatExitSnapshot failed: ${t.message}")
                false
            }
        }

        private fun zeroAnimationDuration(anim: android.view.animation.Animation): Boolean {
            var changed = false
            if (anim.duration > 0L) {
                anim.duration = 0L
                changed = true
            }
            if (anim.startOffset > 0L) {
                anim.startOffset = 0L
                changed = true
            }
            if (anim is android.view.animation.AnimationSet) {
                for (child in anim.animations) {
                    if (child != null && zeroAnimationDuration(child)) {
                        changed = true
                    }
                }
            }
            return changed
        }

        private fun finishWeChatAnimGracefully(v: View?, state: FloatingNavState): Boolean {
            val anim = v?.animation ?: return false
            val hash = System.identityHashCode(anim)
            if (zeroAnimationDuration(anim)) {
                state.lastHandledAnimHash = hash
                return true
            }
            return state.lastHandledAnimHash != hash
        }

        private fun resolveHomeContainer(
            decor: ViewGroup,
            chatHost: ViewGroup?,
            nativeTab: ViewGroup?,
            state: FloatingNavState
        ): ViewGroup? {
            state.homeContainerRef.get()?.takeIf { cached ->
                cached.isAttachedToWindow &&
                    !(cached.parent as? View)?.javaClass?.name.orEmpty().endsWith("FirstScreenFrameLayout")
            }?.let { return it }

            if (nativeTab != null) {
                var cur: View? = nativeTab
                var hops = 0
                while (cur != null && hops++ < 12) {
                    if (cur.javaClass.name.endsWith("ActionBarOverlayLayout")) {
                        val p = cur.parent as? ViewGroup
                        if (p != null && p !== decor) {
                            state.homeContainerRef = WeakReference(p)
                            return p
                        }
                    }
                    cur = cur.parent as? View
                }
            }

            val chatParent = chatHost?.parent as? ViewGroup
            if (chatParent != null &&
                !chatParent.javaClass.name.endsWith("FirstScreenFrameLayout") &&
                nativeTab != null
            ) {
                var cur: View? = nativeTab
                var hops = 0
                while (cur != null && hops++ < 12) {
                    val p = cur.parent as? ViewGroup
                    if (p === chatParent && cur is ViewGroup && cur !== chatHost) {
                        state.homeContainerRef = WeakReference(cur)
                        return cur
                    }
                    cur = p
                }
            }
            return null
        }

        private fun ensureHomeChainVisible(
            decor: ViewGroup,
            chatHost: ViewGroup?,
            nativeTab: ViewGroup?,
            state: FloatingNavState
        ) {
            val topHome = resolveHomeContainer(decor, chatHost, nativeTab, state)
            var cur: View? = nativeTab?.parent as? View
            var hops = 0
            while (cur != null && cur !== decor && hops++ < 12) {
                if (cur.visibility != View.VISIBLE) cur.visibility = View.VISIBLE
                if (cur.translationX != 0f) cur.translationX = 0f
                if (cur.alpha < 1f) cur.alpha = 1f
                cur.animation?.let { zeroAnimationDuration(it) }
                if (cur === topHome) break
                cur = cur.parent as? View
            }
            if (topHome != null) {
                if (topHome.visibility != View.VISIBLE) topHome.visibility = View.VISIBLE
                if (topHome.translationX != 0f) topHome.translationX = 0f
                if (topHome.alpha < 1f) topHome.alpha = 1f
                topHome.animation?.let { zeroAnimationDuration(it) }
            }
            val nativeParent = nativeTab?.parent as? ViewGroup
            if (nativeParent != null) {
                for (i in 0 until nativeParent.childCount) {
                    val c = nativeParent.getChildAt(i) ?: continue
                    if (c.javaClass.name.endsWith("CustomViewPager")) {
                        if (c.translationX != 0f) c.translationX = 0f
                        if (c.alpha < 1f) c.alpha = 1f
                        c.animation?.let { zeroAnimationDuration(it) }
                    }
                }
            }
        }

        private fun keepHomeChromeVisible(state: FloatingNavState) {
            val banner = state.bannerRef.get()
            if (banner != null && state.selectedTab != 3) {
                if (banner.visibility != View.VISIBLE) banner.visibility = View.VISIBLE
                if (banner.translationX != 0f) banner.translationX = 0f
            }
            val navBar = state.navBarRef.get()
            if (navBar != null) {
                if (navBar.visibility != View.VISIBLE) navBar.visibility = View.VISIBLE
                if (navBar.translationX != 0f) navBar.translationX = 0f
            }
        }

        private fun isHomeContainerAnimTarget(v: View, decor: ViewGroup, state: FloatingNavState): Boolean {
            val nativeTab = state.nativeTabRef.get() ?: return false
            val topHome = resolveHomeContainer(decor, state.chatHostRef.get(), nativeTab, state)
            if (topHome != null && v === topHome) return true
            if (v.javaClass.name.endsWith("CustomViewPager")) return true
            var cur: View? = nativeTab.parent as? View
            var hops = 0
            while (cur != null && cur !== decor && hops++ < 12) {
                if (cur === v) return true
                if (cur === topHome) break
                cur = cur.parent as? View
            }
            return false
        }

        private fun finishFullScreenWeChatAnims(chatHost: ViewGroup, state: FloatingNavState) {
            finishWeChatAnimGracefully(chatHost, state)
            fun walk(v: View, d: Int) {
                if (d > 4) return
                finishWeChatAnimGracefully(v, state)
                if (v is ViewGroup) {
                    for (i in 0 until v.childCount) {
                        val c = v.getChildAt(i) ?: continue
                        if (c.width == 0 || c.width >= (chatHost.width * 0.75f).toInt()) {
                            walk(c, d + 1)
                        }
                    }
                }
            }
            walk(chatHost, 0)
        }

        private fun hasRunningFullScreenWeChatAnim(chatHost: ViewGroup): Boolean {
            fun walk(v: View, d: Int): Boolean {
                if (d > 4) return false
                val a = v.animation
                if (a != null && a.duration > 0L) return true
                if (v is ViewGroup) {
                    for (i in 0 until v.childCount) {
                        val c = v.getChildAt(i) ?: continue
                        if (c.width >= (chatHost.width * 0.75f).toInt() && walk(c, d + 1)) return true
                    }
                }
                return false
            }
            return walk(chatHost, 0)
        }

        private fun resolveChatHostFromAnimTarget(v: View): ViewGroup? {
            var cur: View? = v
            var hops = 0
            while (cur != null && hops <= 5) {
                if (cur is ViewGroup && cur.javaClass.name.endsWith("TestTimeForChatting")) {
                    return cur
                }
                cur = cur.parent as? View
                hops++
            }
            return null
        }

        private fun ensurePersistentExitMaskView(decor: ViewGroup, state: FloatingNavState): ChatTransitionMaskView {
            state.persistentExitOverlayRef.get()?.takeIf { it.parent === decor }?.let { return it }
            val existing = decor.findViewWithTag<ChatTransitionMaskView>(TAG_CHAT_EXIT_MASK)
            if (existing != null && existing.parent === decor) {
                state.persistentExitOverlayRef = WeakReference(existing)
                return existing
            }
            val ov = ChatTransitionMaskView(decor.context).apply {
                tag = TAG_CHAT_EXIT_MASK
                elevation = 999f
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            decor.addView(ov)
            val w = decor.width.takeIf { it > 0 } ?: decor.resources.displayMetrics.widthPixels
            val h = decor.height.takeIf { it > 0 } ?: decor.resources.displayMetrics.heightPixels
            ov.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            ov.layout(0, 0, w, h)
            state.persistentExitOverlayRef = WeakReference(ov)
            return ov
        }

        private fun containsTranslateAnimation(anim: android.view.animation.Animation): Boolean {
            if (anim is android.view.animation.TranslateAnimation) return true
            if (anim is android.view.animation.AnimationSet) {
                for (child in anim.animations) {
                    if (child != null && containsTranslateAnimation(child)) return true
                }
            }
            return false
        }

        private fun isDirectChatShellView(v: View, chatHost: ViewGroup): Boolean {
            if (v === chatHost) return true
            val name = v.javaClass.name
            return name.endsWith("SwipeBackLayout") || name.endsWith("FrostedContentView")
        }

        private fun beginChatEnterTransition(
            decor: ViewGroup,
            chatHost: ViewGroup,
            state: FloatingNavState,
            style: String,
            dp: Float
        ) {
            val now = SystemClock.uptimeMillis()

            if (state.chatEnterAnimator?.isRunning == true || (state.wasChatOpen && (now - state.chatEnteredAtMs) < 780L)) {
                return
            }

            val wasExiting = state.chatExitAnimator?.isRunning == true || state.chatExitOverlayRef.get() != null
            val prevExitP = if (wasExiting) state.chatExitProgress.coerceIn(0f, 1f) else 0f
            val prevStyle = state.activeTransitionStyle
            val sameCard = state.prevTappedCardRect != null &&
                state.lastTappedCardRect != null &&
                state.prevTappedCardRect == state.lastTappedCardRect
            val resumeStartP = if (wasExiting && prevExitP > 0.04f && prevStyle == style &&
                (style == DxConfig.CHAT_ANIM_WIPE_RTL || sameCard)
            ) {
                prevExitP
            } else {
                0f
            }

            state.chatHostRef = WeakReference(chatHost)
            state.wasChatOpen = true
            state.wasHomeGoneInChat = false
            state.didInteractiveSwipeDrag = false
            state.userRequestedExitAtMs = 0L
            state.enterCancelReversing = false
            state.chatEnteredAtMs = now
            state.lastHandledAnimHash = 0
            state.activeTransitionStyle = style
            state.pendingExitSnapshot?.let { if (!it.isRecycled) it.recycle() }
            state.pendingExitSnapshot = null
            state.chatExitAnimator?.cancel()
            state.chatExitAnimator = null
            state.chatExitProgress = 0f
            state.chatExitOverlayRef.get()?.clearAndHide(keepInDisplayList = style != DxConfig.CHAT_ANIM_DEFAULT)
            state.chatExitOverlayRef = WeakReference(null)
            resetChatHostMask(chatHost)

            if (PrivacyBlurEngine.isActive()) {

                PrivacyBlurEngine.applyToDecor(chatHost)
            }

            if (style != DxConfig.CHAT_ANIM_DEFAULT) {

                val persistentOv = ensurePersistentExitMaskView(decor, state)
                persistentOv.clearAndHide(keepInDisplayList = true)

                ensureHomeChainVisible(decor, chatHost, state.nativeTabRef.get(), state)
                finishFullScreenWeChatAnims(chatHost, state)
                startChatEnterMaskAnimation(decor, chatHost, state, style, dp, startProgress = resumeStartP)
                syncFloatingNavBar(decor, isEffectiveDark(decor.context), isDarkCardTheme())
            } else {
                state.persistentExitOverlayRef.get()?.clearAndHide(keepInDisplayList = false)
            }
        }

        private fun triggerChatExitTransition(
            decor: ViewGroup,
            chatHost: ViewGroup,
            state: FloatingNavState,
            style: String,
            dp: Float
        ) {
            val lockedStyle = state.activeTransitionStyle.takeIf { it != DxConfig.CHAT_ANIM_DEFAULT } ?: style
            if (lockedStyle == DxConfig.CHAT_ANIM_DEFAULT || state.chatExitOverlayRef.get() != null || state.didInteractiveSwipeDrag) return
            val swipeChild = findSwipeChild(chatHost)
            val frosted = findChatFrostedChild(chatHost)
            val isDragging = (swipeChild != null && kotlin.math.abs(swipeChild.scrollX) >= (8 * dp).toInt()) ||
                (state.isTouchDownInChat && frosted != null && frosted.left >= (8 * dp).toInt())
            if (isDragging) {
                state.didInteractiveSwipeDrag = true
                return
            }

            val wasEntering = state.chatEnterAnimator?.isRunning == true
            val startP = if (wasEntering) state.chatEnterProgress.coerceIn(0.05f, 1f) else 1f

            val capturedNow = capturePendingChatExitSnapshot(state, chatHost, force = wasEntering)
            val hasFreshSnap = capturedNow || (
                state.pendingExitSnapshot != null &&
                    !state.pendingExitSnapshot!!.isRecycled &&
                    (SystemClock.uptimeMillis() - state.pendingExitCapturedAtMs) <= 3500L
                )
            if (!hasFreshSnap) {
                if (wasEntering) {
                    state.chatEnterAnimator?.cancel()
                    state.chatEnterAnimator = null
                    resetChatHostMask(chatHost)
                }
                return
            }

            if (wasEntering) {
                state.enterCancelReversing = true
                state.chatEnterAnimator?.cancel()
                state.chatEnterAnimator = null
                state.enterCancelReversing = false
            } else {
                resetChatHostMask(chatHost)
            }

            finishFullScreenWeChatAnims(chatHost, state)
            startChatExitMaskAnimation(decor, chatHost, state, lockedStyle, dp, startProgress = startP)
        }

        private fun syncChatTransitionAndFooter(decor: ViewGroup, cfg: DxConfig, isNight: Boolean, dp: Float) {
            val state = navStateByDecor[decor] ?: return
            val nowMs = SystemClock.uptimeMillis()
            val chatHost = resolveCachedChatHost(decor, state)

            if (nowMs - state.lastChatFooterSyncMs >= 220L) {
                state.lastChatFooterSyncMs = nowMs
                val footer = state.chatFooterRef.get()
                if (footer != null && footer.isShown) {
                    clearChatFooterInputRow(decor, footer, isNight, dp)
                }
                if (chatHost != null && chatHost.visibility == View.VISIBLE) {
                    clearChatFooterCustomInHost(decor, chatHost, isNight, dp)
                    syncChatTransparentChromePeek(decor, chatHost, dp)
                }
            }

            if (chatHost == null) return

            val isOpen = chatHost.visibility == View.VISIBLE
            val style = cfg.getChatTransitionStyle()
            val homeCont = resolveHomeContainer(decor, chatHost, state.nativeTabRef.get(), state)

            if (isOpen && !state.wasChatOpen) {

                beginChatEnterTransition(decor, chatHost, state, style, dp)
            } else if (isOpen && state.wasChatOpen) {
                val frosted = findChatFrostedChild(chatHost)
                val swipeChild = findSwipeChild(chatHost)
                if (state.chatEnterAnimator?.isRunning == true) {

                    if ((state.isTouchDownInChat && frosted != null && frosted.left > (4 * dp).toInt()) ||
                        (swipeChild != null && kotlin.math.abs(swipeChild.scrollX) > (4 * dp).toInt())
                    ) {
                        state.didInteractiveSwipeDrag = true
                        state.chatEnterAnimator?.cancel()
                        state.chatEnterAnimator = null
                        resetChatHostMask(chatHost)
                        ensureHomeChainVisible(decor, chatHost, state.nativeTabRef.get(), state)
                    } else {
                        val now = SystemClock.uptimeMillis()
                        val elapsed = now - state.chatEnteredAtMs
                        val userAskedExit = (now - state.userRequestedExitAtMs) <= 650L
                        val programmaticSlideOutMidEnter = (userAskedExit || elapsed > 160L) &&
                            !state.isTouchDownInChat && !state.didInteractiveSwipeDrag &&
                            frosted != null && (frosted.left > 0 || kotlin.math.abs(frosted.translationX) > 0.5f)
                        val exitAnimMidEnter = userAskedExit && hasRunningFullScreenWeChatAnim(chatHost)
                        if (state.isActivityResumed && state.chatExitOverlayRef.get() == null &&
                            (programmaticSlideOutMidEnter || exitAnimMidEnter)
                        ) {

                            triggerChatExitTransition(decor, chatHost, state, style, dp)
                        } else {

                            finishFullScreenWeChatAnims(chatHost, state)
                            ensureHomeChainVisible(decor, chatHost, state.nativeTabRef.get(), state)
                        }
                    }
                } else if (style != DxConfig.CHAT_ANIM_DEFAULT && state.chatExitOverlayRef.get() == null) {
                    val nativeParent = state.nativeTabRef.get()?.parent as? View
                    val homeHiddenNow = (homeCont != null && homeCont.visibility != View.VISIBLE) ||
                        (nativeParent != null && nativeParent.visibility != View.VISIBLE)
                    if (homeHiddenNow) {
                        state.wasHomeGoneInChat = true
                    }

                    if ((state.isTouchDownInChat && frosted != null && frosted.left > (4 * dp).toInt()) ||
                        (swipeChild != null && kotlin.math.abs(swipeChild.scrollX) > (4 * dp).toInt())
                    ) {
                        state.didInteractiveSwipeDrag = true
                        ensureHomeChainVisible(decor, chatHost, state.nativeTabRef.get(), state)
                    } else if (state.didInteractiveSwipeDrag && frosted != null && frosted.left <= 0) {

                        state.didInteractiveSwipeDrag = false
                    }

                    val now = SystemClock.uptimeMillis()

                    val justReturnedFromGallery = state.lastActivityResumedMs > 0L &&
                        (now - state.lastActivityResumedMs) < 850L &&
                        state.userRequestedExitAtMs < state.lastActivityResumedMs
                    val settled = state.isActivityResumed && !justReturnedFromGallery &&
                        ((now - state.chatEnteredAtMs) > 220L || (now - state.userRequestedExitAtMs) <= 650L)
                    val homeJustReappeared = settled && state.wasHomeGoneInChat && !homeHiddenNow
                    val homeShifted = settled && !state.isTouchDownInChat && !state.didInteractiveSwipeDrag &&
                        homeCont != null && kotlin.math.abs(homeCont.translationX) > 0.5f
                    val programmaticSlideOut = settled && !state.isTouchDownInChat && !state.didInteractiveSwipeDrag &&
                        frosted != null && (frosted.left > 0 || kotlin.math.abs(frosted.translationX) > 0.5f)
                    val hasNewExitAnim = settled && hasRunningFullScreenWeChatAnim(chatHost)
                    if (!state.didInteractiveSwipeDrag && (homeJustReappeared || homeShifted || programmaticSlideOut || hasNewExitAnim)) {
                        state.wasHomeGoneInChat = false
                        triggerChatExitTransition(decor, chatHost, state, style, dp)
                    }
                }
            } else if (!isOpen && state.wasChatOpen) {

                if (!state.isActivityResumed) return

                val wasInteractiveSwipe = state.didInteractiveSwipeDrag
                val wasEntering = state.chatEnterAnimator?.isRunning == true
                val startP = if (wasEntering) state.chatEnterProgress.coerceIn(0.05f, 1f) else 1f
                val lockedStyle = state.activeTransitionStyle.takeIf { it != DxConfig.CHAT_ANIM_DEFAULT } ?: style
                state.wasChatOpen = false
                state.wasHomeGoneInChat = false
                state.isTouchDownInChat = false
                state.didInteractiveSwipeDrag = false
                state.lastHandledAnimHash = 0
                state.chatEnterAnimator?.cancel()
                state.chatEnterAnimator = null
                resetChatHostMask(chatHost)
                ensureHomeChainVisible(decor, chatHost, state.nativeTabRef.get(), state)
                if (!wasInteractiveSwipe && lockedStyle != DxConfig.CHAT_ANIM_DEFAULT && state.chatExitOverlayRef.get() == null) {
                    val fresh = state.pendingExitSnapshot != null &&
                        !state.pendingExitSnapshot!!.isRecycled &&
                        (SystemClock.uptimeMillis() - state.pendingExitCapturedAtMs) <= 3500L
                    if (fresh) {
                        startChatExitMaskAnimation(decor, chatHost, state, lockedStyle, dp, startProgress = startP)
                    } else if (capturePendingChatExitSnapshot(state, chatHost)) {
                        startChatExitMaskAnimation(decor, chatHost, state, lockedStyle, dp, startProgress = startP)
                    }
                }
            }
        }

        private fun resetChatHostMask(chatHost: ViewGroup) {
            chatHost.clipBounds = null
            chatHost.outlineProvider = ViewOutlineProvider.BACKGROUND
            chatHost.clipToOutline = false
            chatHost.alpha = 1f
            chatHost.scaleX = 1f
            chatHost.scaleY = 1f
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    chatHost.setRenderEffect(null)
                } catch (_: Throwable) {
                }
            }
        }

        private fun startChatEnterMaskAnimation(
            decor: ViewGroup,
            chatHost: ViewGroup,
            state: FloatingNavState,
            style: String,
            dp: Float,
            startProgress: Float = 0f
        ) {
            state.chatEnterAnimator?.cancel()

            if (PrivacyBlurEngine.isActive() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    val rPx = (16f * dp).coerceIn(16f, 64f)
                    chatHost.setRenderEffect(RenderEffect.createBlurEffect(rPx, rPx, Shader.TileMode.CLAMP))
                } catch (_: Throwable) {
                }
            }

            val fromP = startProgress.coerceIn(0f, 0.96f)
            state.activeTransitionStyle = style
            state.chatEnterProgress = fromP
            val w = chatHost.width.takeIf { it > 0 } ?: chatHost.resources.displayMetrics.widthPixels
            val h = chatHost.height.takeIf { it > 0 } ?: chatHost.resources.displayMetrics.heightPixels

            val scaledBaseEnterMs = lastConfig?.scaleChatTransitionDuration(680L) ?: 680L
            val minEnterMs = (scaledBaseEnterMs * 0.26f).toLong().coerceIn(50L, 180L)
            val durMs = (scaledBaseEnterMs * (1f - fromP)).toLong().coerceIn(minEnterMs, scaledBaseEnterMs.coerceAtLeast(minEnterMs))
            val smoothLinear = PathInterpolator(0.25f, 0.10f, 0.25f, 0.98f)
            val decRef = WeakReference(decor)

            fun finishEnter(animation: Animator, cancelled: Boolean) {
                if (PrivacyBlurEngine.isActive()) {
                    PrivacyBlurEngine.applyToDecor(chatHost)
                }

                if (!state.enterCancelReversing) {
                    resetChatHostMask(chatHost)
                }
                if (!cancelled) {
                    state.chatEnterProgress = 1f
                }
                if (state.chatEnterAnimator === animation) state.chatEnterAnimator = null

                decRef.get()?.let { d ->
                    if (!cancelled && chatHost.visibility == View.VISIBLE && state.wasChatOpen && state.chatExitOverlayRef.get() == null) {
                        resolveHomeContainer(d, chatHost, state.nativeTabRef.get(), state)?.let { hc ->
                            if (hc.visibility == View.VISIBLE) hc.visibility = View.GONE
                        }
                        state.wasHomeGoneInChat = true
                    }
                    syncFloatingNavBar(d, isEffectiveDark(d.context), isDarkCardTheme())
                }
            }

            if (style == DxConfig.CHAT_ANIM_WIPE_RTL) {

                val clipRect = Rect(((1f - fromP) * w).toInt().coerceIn(0, w), 0, w, h)
                chatHost.clipBounds = clipRect
                val anim = ValueAnimator.ofFloat(fromP, 1f).apply {
                    duration = durMs
                    interpolator = smoothLinear
                    addUpdateListener { va ->
                        val t = va.animatedValue as Float
                        state.chatEnterProgress = t
                        val cw = chatHost.width.takeIf { it > 0 } ?: w
                        val ch = chatHost.height.takeIf { it > 0 } ?: h

                        decRef.get()?.let { d ->
                            ensureHomeChainVisible(d, chatHost, state.nativeTabRef.get(), state)
                            keepHomeChromeVisible(state)
                        }
                        clipRect.set(((1f - t) * cw).toInt().coerceIn(0, cw), 0, cw, ch)
                        chatHost.clipBounds = clipRect
                    }
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) = finishEnter(animation, cancelled = false)
                        override fun onAnimationCancel(animation: Animator) = finishEnter(animation, cancelled = true)
                    })
                }
                state.chatEnterAnimator = anim
                anim.start()
            } else {

                val startRect = state.lastTappedCardRect ?: Rect(
                    (w * 0.06f).toInt(),
                    (h * 0.36f).toInt(),
                    (w * 0.94f).toInt(),
                    (h * 0.46f).toInt()
                )
                val startRad = state.lastTappedCardRadiusPx.takeIf { it > 0f } ?: (22f * dp)
                val curRect = Rect(
                    (startRect.left + (0 - startRect.left) * fromP).toInt(),
                    (startRect.top + (0 - startRect.top) * fromP).toInt(),
                    (startRect.right + (w - startRect.right) * fromP).toInt(),
                    (startRect.bottom + (h - startRect.bottom) * fromP).toInt()
                )
                var curRad = startRad * (1f - fromP)

                chatHost.outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        outline.setRoundRect(curRect, curRad)
                    }
                }
                chatHost.clipToOutline = true
                chatHost.alpha = 0.92f + 0.08f * (fromP / 0.16f).coerceAtMost(1f)

                val anim = ValueAnimator.ofFloat(fromP, 1f).apply {
                    duration = durMs
                    interpolator = smoothLinear
                    addUpdateListener { va ->
                        val t = va.animatedValue as Float
                        state.chatEnterProgress = t
                        val cw = chatHost.width.takeIf { it > 0 } ?: w
                        val ch = chatHost.height.takeIf { it > 0 } ?: h
                        decRef.get()?.let { d ->
                            ensureHomeChainVisible(d, chatHost, state.nativeTabRef.get(), state)
                            keepHomeChromeVisible(state)
                        }
                        curRect.set(
                            (startRect.left + (0 - startRect.left) * t).toInt(),
                            (startRect.top + (0 - startRect.top) * t).toInt(),
                            (startRect.right + (cw - startRect.right) * t).toInt(),
                            (startRect.bottom + (ch - startRect.bottom) * t).toInt()
                        )
                        curRad = startRad * (1f - t)
                        chatHost.alpha = 0.92f + 0.08f * (t / 0.16f).coerceAtMost(1f)
                        chatHost.invalidateOutline()
                    }
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) = finishEnter(animation, cancelled = false)
                        override fun onAnimationCancel(animation: Animator) = finishEnter(animation, cancelled = true)
                    })
                }
                state.chatEnterAnimator = anim
                anim.start()
            }
        }

        private fun startChatExitMaskAnimation(
            decor: ViewGroup,
            chatHost: ViewGroup,
            state: FloatingNavState,
            style: String,
            dp: Float,
            startProgress: Float = 1f
        ) {
            val bmp = state.pendingExitSnapshot ?: return
            if (bmp.isRecycled) {
                state.pendingExitSnapshot = null
                return
            }
            state.pendingExitSnapshot = null

            val fromP = startProgress.coerceIn(0.04f, 1f)
            state.activeTransitionStyle = style
            state.chatExitProgress = fromP

            val w = decor.width.takeIf { it > 0 } ?: decor.resources.displayMetrics.widthPixels
            val h = decor.height.takeIf { it > 0 } ?: decor.resources.displayMetrics.heightPixels
            val targetRect = state.lastTappedCardRect ?: Rect(
                (w * 0.06f).toInt(),
                (h * 0.36f).toInt(),
                (w * 0.94f).toInt(),
                (h * 0.46f).toInt()
            )
            val targetRad = state.lastTappedCardRadiusPx.takeIf { it > 0f } ?: (22f * dp)

            state.chatExitAnimator?.cancel()
            state.chatExitAnimator = null
            val overlay = ensurePersistentExitMaskView(decor, state)
            if (overlay.width != w || overlay.height != h) {
                overlay.measure(
                    View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
                )
                overlay.layout(0, 0, w, h)
            }
            overlay.bind(bmp, style, targetRect, targetRad, initialProgress = fromP)
            state.chatExitOverlayRef = WeakReference(overlay)

            ensureHomeChainVisible(decor, chatHost, state.nativeTabRef.get(), state)
            syncFloatingNavBar(decor, isEffectiveDark(decor.context), isDarkCardTheme())

            var chatHostHidden = false
            val scaledBaseExitMs = lastConfig?.scaleChatTransitionDuration(640L) ?: 640L
            val minExitMs = (scaledBaseExitMs * 0.28f).toLong().coerceIn(50L, 180L)
            val durMs = (scaledBaseExitMs * fromP).toLong().coerceIn(minExitMs, scaledBaseExitMs.coerceAtLeast(minExitMs))
            val smoothLinear = PathInterpolator(0.25f, 0.10f, 0.25f, 0.98f)
            val hostRef = WeakReference(chatHost)
            val decRef = WeakReference(decor)
            val anim = ValueAnimator.ofFloat(fromP, 0f).apply {
                duration = durMs
                interpolator = smoothLinear
                addUpdateListener { va ->
                    val p = va.animatedValue as Float
                    state.chatExitProgress = p
                    if (!chatHostHidden && p < fromP - 0.001f) {
                        chatHostHidden = true
                        hostRef.get()?.let { hView ->
                            if (hView.visibility == View.VISIBLE) {
                                hView.clipBounds = Rect(0, 0, 0, 0)
                                hView.alpha = 0f
                            }
                        }
                    }
                    decRef.get()?.let { d ->
                        ensureHomeChainVisible(d, hostRef.get(), state.nativeTabRef.get(), state)
                        keepHomeChromeVisible(state)
                    }
                    overlay.setProgress(p)
                }
                addListener(object : AnimatorListenerAdapter() {
                    private fun cleanup(animation: Animator) {
                        if (state.chatExitAnimator === animation) {
                            state.chatExitAnimator = null
                            state.chatExitProgress = 0f
                        }
                        if (state.chatExitOverlayRef.get() === overlay) {
                            state.chatExitOverlayRef = WeakReference(null)
                            overlay.clearAndHide(keepInDisplayList = false)
                        }
                        hostRef.get()?.let { hView ->
                            resetChatHostMask(hView)
                        }
                        decRef.get()?.let { d ->
                            ensureHomeChainVisible(d, hostRef.get(), state.nativeTabRef.get(), state)
                            syncFloatingNavBar(d, isEffectiveDark(d.context), isDarkCardTheme())
                        }
                    }
                    override fun onAnimationEnd(animation: Animator) = cleanup(animation)
                    override fun onAnimationCancel(animation: Animator) = cleanup(animation)
                })
            }
            state.chatExitAnimator = anim
            anim.start()
        }

        private fun containsSpeechInputLayout(v: View, depth: Int = 0): Boolean {
            if (depth > 8) return false
            if (v.javaClass.name.endsWith("SpeechInputLayout")) return true
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i) ?: continue
                    if (containsSpeechInputLayout(c, depth + 1)) return true
                }
            }
            return false
        }

        private fun suppressSpeechInputWhiteRing(decor: ViewGroup, speechOverlayHost: ViewGroup, scheme: MaterialMonetScheme?) {
            for (i in 0 until speechOverlayHost.childCount) {
                val child = speechOverlayHost.getChildAt(i) ?: continue
                val cn = child.javaClass.name

                if (cn.endsWith("RoundedCornerFrameLayout") || (!containsSpeechInputLayout(child) && child !is TextView && child !is ImageView)) {
                    hidePureBackdropView(child)
                    registerBarForDecor(decor, child, BAR_KIND_HIDDEN)
                    setSentinelBg(child, Color.TRANSPARENT)
                    if (child is ViewGroup) {
                        for (j in 0 until child.childCount) {
                            val gc = child.getChildAt(j) ?: continue
                            hidePureBackdropView(gc)
                            registerBarForDecor(decor, gc, BAR_KIND_HIDDEN)
                            setSentinelBg(gc, Color.TRANSPARENT)
                        }
                    }
                } else {
                    clearSpeechButtonContainer(decor, child, scheme)
                }
            }
        }

        private fun clearSpeechButtonContainer(decor: ViewGroup, node: View, scheme: MaterialMonetScheme?, depth: Int = 0) {
            if (depth > 8) return
            if (node is ImageView) {
                if (node.background != null && node.background !is TransparentSentinelDrawable) {
                    setSentinelBg(node, Color.TRANSPARENT)
                    registerBarForDecor(decor, node, BAR_KIND_TRANSPARENT)
                }
                if (scheme != null && node.javaClass.name.endsWith("WeImageView")) {
                    node.setTag(TAG_KEY_ICON_TINTED, true)
                    modifiedViews.add(node)
                    node.setColorFilter(scheme.onSurfaceVariant, PorterDuff.Mode.SRC_IN)
                }
                return
            }
            if (node is ViewGroup) {
                if (node.background != null && node.background !is TransparentSentinelDrawable) {
                    setSentinelBg(node, Color.TRANSPARENT)
                    registerBarForDecor(decor, node, BAR_KIND_TRANSPARENT)
                }
                for (i in 0 until node.childCount) {
                    val c = node.getChildAt(i) ?: continue
                    clearSpeechButtonContainer(decor, c, scheme, depth + 1)
                }
            } else if (node.background != null && node.background !is TransparentSentinelDrawable) {
                setSentinelBg(node, Color.TRANSPARENT)
                registerBarForDecor(decor, node, BAR_KIND_TRANSPARENT)
            }
        }

        private fun clearChatFooterCustomInHost(decor: ViewGroup, root: ViewGroup, isNight: Boolean, dp: Float) {
            fun findAndClear(v: View, depth: Int) {
                if (depth > 8 || v.visibility != View.VISIBLE) return
                if (v.javaClass.name.endsWith("ChatFooterCustom")) {
                    clearChatFooterCustom(decor, v as ViewGroup, isNight, dp)
                    return
                }
                if (v is ViewGroup) {
                    for (i in 0 until v.childCount) {
                        val c = v.getChildAt(i) ?: continue
                        findAndClear(c, depth + 1)
                    }
                }
            }
            findAndClear(root, 0)
        }

        private fun clearChatFooterCustom(decor: ViewGroup, customFooter: ViewGroup, isNight: Boolean, dp: Float) {
            fun walk(node: View, depth: Int) {
                if (depth > 8) return
                if (node is TextView) {
                    if (isNeutralDrawable(node.background, allowComplex = true)) {
                        setSentinelBg(node, Color.TRANSPARENT)
                    }
                    if (!isBadgeOrPillText(node, dp)) {
                        enhanceTextContrast(node, isNight)
                    }
                    return
                }
                if (node is ImageView) {

                    if (node.width > (4f * dp).toInt() && node.background != null &&
                        node.background !is TransparentSentinelDrawable
                    ) {
                        setSentinelBg(node, Color.TRANSPARENT)
                        registerBarForDecor(decor, node, BAR_KIND_TRANSPARENT)
                    }
                    return
                }
                if (node is ViewGroup) {
                    if (node.background !is TransparentSentinelDrawable) {
                        setSentinelBg(node, Color.TRANSPARENT)
                        registerBarForDecor(decor, node, BAR_KIND_TRANSPARENT)
                    }
                    for (i in 0 until node.childCount) {
                        val c = node.getChildAt(i) ?: continue
                        walk(c, depth + 1)
                    }
                }
            }
            walk(customFooter, 0)
        }

        private fun clearChatFooterInputRow(decor: ViewGroup, footer: View, isNight: Boolean, dp: Float) {
            val scheme = currentMonetIfSolid(footer.context)
            val textColor = scheme?.onSurface ?: if (isNight) 0xFFF3F4F6.toInt() else Color.BLACK
            val hintColor = scheme?.onSurfaceVariant ?: if (isNight) 0x99FFFFFF.toInt() else 0x88222222.toInt()
            val useCapsuleDock = cachedChatCapsuleChrome && scheme != null
            val inputPillTarget: ViewGroup? = if (useCapsuleDock && footer is ViewGroup) {
                findChatFooterInputBoxTarget(footer, dp)
            } else {
                null
            }
            if (inputPillTarget != null && scheme != null) {
                applyChatCapsulePillBg(inputPillTarget, scheme, dp, cornerRadiusDp = 18f, padXDp = 0f, padYDp = 0f)
                if (!inputPillTarget.clipToPadding) {
                    inputPillTarget.clipToPadding = true
                }
            }
            val footerActionBtns = ArrayList<View>(4)
            fun isInsideInputPill(v: View): Boolean {
                val pill = inputPillTarget ?: return false
                var cur: View? = v
                var hops = 0
                while (cur != null && hops++ < 8) {
                    if (cur === pill) return true
                    cur = cur.parent as? View
                }
                return false
            }
            fun walk(node: View, depth: Int) {
                if (depth > 14) return
                val name = node.javaClass.name

                if (name.endsWith("ChatFooterBottom") || name.endsWith("SmileyPanelImpl") || name.endsWith("AppPanel")) {
                    return
                }

                if (node is FrameLayout && node.childCount >= 2 && containsSpeechInputLayout(node)) {
                    var hasMaskChild = false
                    for (i in 0 until node.childCount) {
                        val ch = node.getChildAt(i)
                        if (ch != null && ch.javaClass.name.endsWith("RoundedCornerFrameLayout")) {
                            hasMaskChild = true
                            break
                        }
                    }
                    if (hasMaskChild) {
                        setSentinelBg(node, Color.TRANSPARENT)
                        registerBarForDecor(decor, node, BAR_KIND_TRANSPARENT)
                        suppressSpeechInputWhiteRing(decor, node, scheme)
                        return
                    }
                }

                if (node is Button && node !is EditText) {
                    return
                }
                if (node is EditText) {
                    if (useCapsuleDock) {

                        setSentinelBg(node, Color.TRANSPARENT)
                        registerBarForDecor(decor, node, BAR_KIND_TRANSPARENT)
                        val etOrigPad = (node.getTag(TAG_KEY_ORIG_PADDING) as? IntArray) ?: intArrayOf(
                            node.paddingLeft, node.paddingTop, node.paddingRight, node.paddingBottom
                        ).also {
                            node.setTag(TAG_KEY_ORIG_PADDING, it)
                            modifiedViews.add(node)
                        }
                        val wantEtL = max(etOrigPad[0], (14f * dp).toInt())
                        val wantEtR = max(etOrigPad[2], (14f * dp).toInt())
                        val wantEtT = max(etOrigPad[1], (6f * dp).toInt())
                        val wantEtB = max(etOrigPad[3], (6f * dp).toInt())
                        if (node.paddingLeft != wantEtL || node.paddingRight != wantEtR ||
                            node.paddingTop != wantEtT || node.paddingBottom != wantEtB
                        ) {
                            node.setPadding(wantEtL, wantEtT, wantEtR, wantEtB)
                        }
                        if (node.maxLines > 4 || node.maxLines <= 0) {
                            node.maxLines = 4
                        }
                    } else if (scheme != null) {
                        val curBg = node.background
                        if (curBg is MaterialListCardDrawable) {
                            if (curBg.updateColor(scheme.cardSurface)) node.invalidate()
                        } else {
                            if (node.getTag(TAG_KEY_ORIG_BG) == null) {
                                node.setTag(TAG_KEY_ORIG_BG, curBg ?: NullBgSentinel)
                                modifiedViews.add(node)
                            }
                            node.background = MaterialListCardDrawable(
                                fillColor = scheme.cardSurface,
                                dp = dp,
                                sideMarginRatio = 0f,
                                padYDp = 2f,
                                radiusDp = 20f
                            )
                        }
                    } else {
                        setSentinelBg(node, Color.TRANSPARENT)
                        registerBarForDecor(decor, node, BAR_KIND_TRANSPARENT)
                    }
                    if (node.currentTextColor != textColor) {
                        saveOriginalTextColorOnce(node, node.currentTextColor)
                        node.setTextColor(textColor)
                    }
                    node.setHintTextColor(hintColor)
                    ChatInputEffectsEngine.attachIfChatInput(node)
                    return
                }
                if (node is TextView) {
                    if (isNeutralDrawable(node.background, allowComplex = true)) {
                        setSentinelBg(node, Color.TRANSPARENT)
                    }
                    if (!isBadgeOrPillText(node, dp)) {
                        enhanceTextContrast(node, isNight)
                    }
                    return
                }
                if (node is ImageView) {
                    val isFooterActionBtn = useCapsuleDock && scheme != null &&
                        !isInsideInputPill(node) &&
                        (node is android.widget.ImageButton || name.endsWith("WeImageButton")) &&
                        node.visibility == View.VISIBLE &&
                        node.width in (20 * dp).toInt()..(52 * dp).toInt() &&
                        node.height in (20 * dp).toInt()..(52 * dp).toInt()
                    if (isFooterActionBtn) {

                        if (node.background !is TransparentSentinelDrawable) {
                            setSentinelBg(node, Color.TRANSPARENT)
                        }
                        footerActionBtns.add(node)
                        node.setTag(TAG_KEY_ICON_TINTED, true)
                        modifiedViews.add(node)
                        node.setColorFilter(scheme!!.onSurface, PorterDuff.Mode.SRC_IN)
                        return
                    }

                    if (node.background != null && isNeutralDrawable(node.background, allowComplex = true)) {
                        setSentinelBg(node, Color.TRANSPARENT)
                    }
                    if (useCapsuleDock && scheme != null && name.endsWith("WeImageView") &&
                        node.width in 1..(44 * dp).toInt() && node.height in 1..(44 * dp).toInt()
                    ) {
                        node.setTag(TAG_KEY_ICON_TINTED, true)
                        modifiedViews.add(node)
                        node.setColorFilter(scheme.onSurface, PorterDuff.Mode.SRC_IN)
                    }
                    return
                }
                if (node is ViewGroup) {
                    if (node !== inputPillTarget && node !== footer) {
                        val bg = node.background
                        if (bg !is TransparentSentinelDrawable) {
                            setSentinelBg(node, Color.TRANSPARENT)
                            registerBarForDecor(decor, node, BAR_KIND_TRANSPARENT)
                        }
                    }
                    for (i in 0 until node.childCount) {
                        val c = node.getChildAt(i) ?: continue
                        walk(c, depth + 1)
                    }
                } else {

                    if (node.height > (4 * dp).toInt() && isNeutralDrawable(node.background, allowComplex = true)) {
                        setSentinelBg(node, Color.TRANSPARENT)
                        registerBarForDecor(decor, node, BAR_KIND_TRANSPARENT)
                    } else if (node.height <= (2 * dp).toInt() && node.width > (120 * dp).toInt()) {
                        val lineCol = if (useCapsuleDock) Color.TRANSPARENT else if (isNight) 0x26FFFFFF else 0x1F000000
                        setSentinelBg(node, lineCol)
                    }
                }
            }
            walk(footer, 0)
            if (footer is ViewGroup) {
                if (useCapsuleDock && scheme != null && footerActionBtns.isNotEmpty()) {
                    val (fillCol, strokeCol, strokeDp) = resolveChatCapsuleColors(scheme)
                    val curFbg = footer.background
                    if (curFbg is ChatFooterBtnCircleDrawable) {
                        curFbg.updateTargets(footerActionBtns, inputPillTarget, fillCol, strokeCol, strokeDp)
                        footer.invalidate()
                    } else {
                        if (footer.getTag(TAG_KEY_ORIG_BG) == null) {
                            footer.setTag(TAG_KEY_ORIG_BG, curFbg ?: NullBgSentinel)
                            modifiedViews.add(footer)
                        }
                        footer.background = ChatFooterBtnCircleDrawable(
                            footer, footerActionBtns, inputPillTarget, fillCol, strokeCol, dp
                        )
                    }
                } else if (footer.background !is TransparentSentinelDrawable) {
                    setSentinelBg(footer, Color.TRANSPARENT)
                    registerBarForDecor(decor, footer, BAR_KIND_TRANSPARENT)
                }
            }
        }

        private fun isChatActionBar(actionBar: View): Boolean {
            val actName = unwrapActivity(actionBar.context)?.javaClass?.simpleName.orEmpty()
            if (actName.contains("ChattingUI")) return true
            var p = actionBar.parent
            var hops = 0
            while (p is View && hops++ < 12) {
                if (p.javaClass.name.endsWith("TestTimeForChatting")) return true
                p = p.parent
            }
            return false
        }

        private fun resolveChatCapsuleColors(scheme: MaterialMonetScheme): Triple<Int, Int, Float> {
            val opPct = cachedChatCapsuleOpacityPct.coerceIn(0, 100)
            val fillAlpha = (opPct * 255 / 100).coerceIn(0, 255)
            val fillCol = (fillAlpha shl 24) or (scheme.cardSurface and 0x00FFFFFF)
            val strokeLvl = (lastConfig?.getBannerCapsuleStrokeLevel() ?: 2).coerceIn(0, 3)
            val (strokeDp, strokeAlpha) = when (strokeLvl) {
                0 -> 0f to 0
                1 -> 0.55f to (if (scheme.isDark) 0x48 else 0x62)
                3 -> 1.4f to (if (scheme.isDark) 0xC8 else 0xE6)
                else -> 0.95f to (if (scheme.isDark) 0x8E else 0xBE)
            }
            val strokeCol = (strokeAlpha shl 24) or (scheme.outlineVariant and 0x00FFFFFF)
            return Triple(fillCol, strokeCol, strokeDp)
        }

        private fun applyChatCapsulePillBg(
            target: View,
            scheme: MaterialMonetScheme,
            dp: Float,
            cornerRadiusDp: Float,
            padXDp: Float = 0f,
            padYDp: Float = 0f
        ) {
            val (fillCol, strokeCol, strokeDp) = resolveChatCapsuleColors(scheme)
            val cur = target.background
            if (cur is ChatCapsulePillDrawable) {
                if (cur.updateColors(fillCol, strokeCol, strokeDp)) target.invalidate()
            } else {
                if (target.getTag(TAG_KEY_ORIG_BG) == null) {
                    target.setTag(TAG_KEY_ORIG_BG, cur ?: NullBgSentinel)
                    modifiedViews.add(target)
                }
                target.background = ChatCapsulePillDrawable(fillCol, strokeCol, dp, cornerRadiusDp, padXDp, padYDp)
            }
        }

        private fun isShortUnreadBadgeOnly(v: View, depth: Int = 0): Boolean {
            var foundAny = false
            var allBadges = true
            fun scan(node: View, d: Int) {
                if (!allBadges || d > 4 || node.visibility != View.VISIBLE) return
                if (node is TextView) {
                    val t = node.text?.toString()?.trim().orEmpty()
                    if (t.isNotEmpty()) {
                        foundAny = true
                        val badgeLike = t.length <= 5 && t.all { it.isDigit() || it == '+' || it == '(' || it == ')' || it == '·' }
                        if (!badgeLike) allBadges = false
                    }
                    return
                }
                if (node is ViewGroup) {
                    for (i in 0 until node.childCount) {
                        scan(node.getChildAt(i) ?: continue, d + 1)
                    }
                }
            }
            scan(v, depth)
            return foundAny && allBadges
        }

        private fun totalVisibleTextLength(v: View, depth: Int = 0): Int {
            if (depth > 5 || v.visibility != View.VISIBLE) return 0
            if (v is TextView) return v.text?.toString()?.trim()?.length ?: 0
            if (v.javaClass.name.endsWith("NoMeasuredTextView") || v.javaClass.name.contains("Neat7extView") || v.javaClass.name.endsWith("NeatTextView")) {
                return try {
                    val m = v.javaClass.getMethod("getText")
                    (m.invoke(v)?.toString()?.trim()?.length ?: 0).coerceAtLeast(1)
                } catch (_: Throwable) {
                    1
                }
            }
            var sum = 0
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    sum += totalVisibleTextLength(v.getChildAt(i) ?: continue, depth + 1)
                }
            }
            return sum
        }

        private fun styleChatCapsuleActionBar(
            decor: ViewGroup,
            bar: ViewGroup,
            scheme: MaterialMonetScheme,
            isNight: Boolean,
            dp: Float
        ) {
            clearBarInnerTree(decor, bar, isNight, dp, depth = 0, iconTintColor = scheme.onSurface)

            var row: ViewGroup? = null
            fun findRow(vg: ViewGroup, depth: Int) {
                if (row != null || depth > 6) return
                var visChildren = 0
                var hasText = false
                var singleWideContainer: ViewGroup? = null
                for (i in 0 until vg.childCount) {
                    val c = vg.getChildAt(i) ?: continue
                    if (c.visibility != View.VISIBLE || c.width <= 0) continue
                    visChildren++
                    if (hasNonEmptyTextView(c, depth = 0)) hasText = true
                    if (c is ViewGroup && vg.width > 0 && c.width >= (vg.width * 0.90f).toInt()) {
                        singleWideContainer = c
                    }
                }
                if (visChildren == 1 && singleWideContainer != null) {
                    findRow(singleWideContainer, depth + 1)
                    if (row != null) return
                }
                if (visChildren >= 2 && hasText && vg.height in (32 * dp).toInt()..(80 * dp).toInt()) {
                    row = vg
                    return
                }
                for (i in 0 until vg.childCount) {
                    val c = vg.getChildAt(i) as? ViewGroup ?: continue
                    if (c.visibility == View.VISIBLE) findRow(c, depth + 1)
                }
            }
            findRow(bar, 0)

            val targetRow = row ?: return
            val rowW = targetRow.width
            if (rowW <= 0) return

            val items = ArrayList<View>(6)
            for (i in 0 until targetRow.childCount) {
                val c = targetRow.getChildAt(i) ?: continue
                if (c.visibility != View.VISIBLE || c.width <= 0 || c.height <= 0) continue

                if (c.width >= (rowW * 0.94f).toInt() && !hasNonEmptyTextView(c, depth = 0) && !hasChildImageView(c)) {
                    continue
                }
                items.add(c)
            }
            if (items.isEmpty()) return
            items.sortBy { it.left }

            var leftSlot: View? = null
            var rightSlot: View? = null
            var centerSlot: View? = null

            val first = items.firstOrNull()
            if (first != null && first.left < rowW / 3) {
                val firstHasTxt = hasNonEmptyTextView(first, depth = 0)
                val firstIsBackWithBadge = hasChildImageView(first) && isShortUnreadBadgeOnly(first)
                val anotherHasTitle = items.any { it !== first && hasNonEmptyTextView(it, depth = 0) && it.left < (rowW * 3) / 4 }
                if (!firstHasTxt || firstIsBackWithBadge || anotherHasTitle) {
                    leftSlot = first
                }
            }

            val last = items.lastOrNull()
            if (last != null && last !== leftSlot && last.right > (rowW * 2) / 3) {
                val lastHasTxt = hasNonEmptyTextView(last, depth = 0)
                val anotherHasTitle = items.any { it !== leftSlot && it !== last && hasNonEmptyTextView(it, depth = 0) }
                if (!lastHasTxt || (last.width < rowW / 3 && anotherHasTitle)) {
                    rightSlot = last
                }
            }

            var bestTitleLen = -1
            for (c in items) {
                if (c === leftSlot || c === rightSlot) continue
                if (hasNonEmptyTextView(c, depth = 0)) {
                    val len = totalVisibleTextLength(c)
                    if (len > bestTitleLen) {
                        bestTitleLen = len
                        centerSlot = c
                    }
                }
            }

            val ls = leftSlot
            if (centerSlot == null && ls is ViewGroup && ls.childCount >= 2) {
                val subVis = ArrayList<View>(ls.childCount)
                for (i in 0 until ls.childCount) {
                    val ch = ls.getChildAt(i) ?: continue
                    if (ch.visibility == View.VISIBLE && ch.width > 0 && ch.height > 0) subVis.add(ch)
                }
                subVis.sortBy { it.left }
                if (subVis.size >= 2) {
                    val backCand = subVis.first()
                    val titleCand = subVis.drop(1).maxByOrNull { totalVisibleTextLength(it) }
                    if (titleCand != null && hasNonEmptyTextView(titleCand, depth = 0) && !isShortUnreadBadgeOnly(titleCand)) {
                        if (ls.background is ChatCapsulePillDrawable || isNeutralDrawable(ls.background, allowComplex = true)) {
                            setSentinelBg(ls, Color.TRANSPARENT)
                        }
                        leftSlot = backCand
                        centerSlot = titleCand
                    }
                }
            }

            val rowOrigPad = (targetRow.getTag(TAG_KEY_ORIG_PADDING) as? IntArray) ?: intArrayOf(
                targetRow.paddingLeft, targetRow.paddingTop, targetRow.paddingRight, targetRow.paddingBottom
            ).also {
                targetRow.setTag(TAG_KEY_ORIG_PADDING, it)
                modifiedViews.add(targetRow)
            }
            val wantRowL = max(rowOrigPad[0], (10f * dp).toInt())
            val wantRowR = max(rowOrigPad[2], (10f * dp).toInt())
            if (targetRow.paddingLeft != wantRowL || targetRow.paddingRight != wantRowR) {
                targetRow.setPadding(wantRowL, rowOrigPad[1], wantRowR, rowOrigPad[3])
            }
            val uiCapScale = cachedUiScaleFactor.coerceIn(0.88f, 1.12f)
            val circleMinPx = (44f * dp * uiCapScale).toInt().coerceIn((40f * dp).toInt(), (48f * dp).toInt())

            var leftCapsuleView: View? = null
            leftSlot?.let { lv ->
                val innerIndicator: View? = if (lv is ViewGroup && lv.width > (58f * dp).toInt() && !isShortUnreadBadgeOnly(lv)) {
                    var found: View? = null
                    for (i in 0 until lv.childCount) {
                        val ch = lv.getChildAt(i) ?: continue
                        if (ch.visibility == View.VISIBLE && ch is ViewGroup && ch.width > 0) {
                            found = ch
                            break
                        }
                    }
                    found
                } else if (lv is ViewGroup && lv.width > (78f * dp).toInt()) {
                    var found: View? = null
                    for (i in 0 until lv.childCount) {
                        val ch = lv.getChildAt(i) ?: continue
                        if (ch.visibility == View.VISIBLE && ch is ViewGroup && ch.width > 0 && hasChildImageView(ch)) {
                            found = ch
                            break
                        }
                    }
                    found
                } else null

                if (innerIndicator != null) {
                    if (lv.background is ChatCapsulePillDrawable || isNeutralDrawable(lv.background, allowComplex = true)) {
                        setSentinelBg(lv, Color.TRANSPARENT)
                    }
                    if (lv is LinearLayout) {
                        lv.gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    }
                    val hasUnreadTxt = hasNonEmptyTextView(innerIndicator, depth = 0)
                    centerActionBarCapsuleIcon(innerIndicator, circleMinPx, hasUnreadTxt, dp)
                    applyChatCapsulePillBg(innerIndicator, scheme, dp, cornerRadiusDp = 22f, padXDp = 2f, padYDp = 4f)
                    leftCapsuleView = innerIndicator
                } else {
                    val hasUnreadTxt = hasNonEmptyTextView(lv, depth = 0)
                    centerActionBarCapsuleIcon(lv, circleMinPx, hasUnreadTxt, dp)
                    applyChatCapsulePillBg(lv, scheme, dp, cornerRadiusDp = 22f, padXDp = 2f, padYDp = 4f)
                    leftCapsuleView = lv
                }
            }

            rightSlot?.let { rv ->
                val hasRightTxt = hasNonEmptyTextView(rv, depth = 0)
                centerActionBarCapsuleIcon(rv, circleMinPx, hasRightTxt, dp)
                applyChatCapsulePillBg(rv, scheme, dp, cornerRadiusDp = 22f, padXDp = 2f, padYDp = 4f)
            }

            centerSlot?.let { cv ->
                val leftCapRightInRow = run {
                    val lc = leftCapsuleView ?: leftSlot
                    if (lc == null) {
                        (56f * dp).toInt()
                    } else {
                        var relLeft = lc.left
                        var p = lc.parent
                        var hops = 0
                        while (p is View && p !== targetRow && hops++ < 4) {
                            relLeft += p.left
                            p = p.parent
                        }
                        val lcW = max(lc.width, lc.measuredWidth).coerceAtLeast(circleMinPx)
                        relLeft + lcW
                    }
                }
                val rightCapLeftInRow = run {
                    val rc = rightSlot
                    if (rc == null) {
                        rowW - (56f * dp).toInt()
                    } else {
                        var relLeft = rc.left
                        var p = rc.parent
                        var hops = 0
                        while (p is View && p !== targetRow && hops++ < 4) {
                            relLeft += p.left
                            p = p.parent
                        }
                        relLeft
                    }
                }

                val leftEdge = max(leftCapRightInRow, wantRowL + circleMinPx)
                val rightEdge = min(rightCapLeftInRow, rowW - wantRowR - circleMinPx)
                val gapPx = (8f * dp).toInt()
                val safeLeft = (leftEdge + gapPx).coerceAtMost(rowW / 2 - (36f * dp).toInt())
                val safeRight = (rightEdge - gapPx).coerceAtLeast(safeLeft + (72f * dp).toInt())
                val rawAvailW = (safeRight - safeLeft).coerceAtLeast((72f * dp).toInt())

                val cvLp = cv.layoutParams
                val isCenteredHoriz = (cvLp is RelativeLayout.LayoutParams) && (
                    cvLp.getRule(RelativeLayout.CENTER_HORIZONTAL) != 0 ||
                        cvLp.getRule(RelativeLayout.CENTER_IN_PARENT) != 0
                    )
                val symMaxW = min(rowW / 2 - safeLeft, safeRight - rowW / 2).coerceAtLeast((36f * dp).toInt()) * 2
                val maxCenterW = if (isCenteredHoriz && symMaxW >= (128f * dp).toInt()) {
                    min(rawAvailW, symMaxW)
                } else {
                    rawAvailW
                }.coerceAtLeast((72f * dp).toInt())
                val minCenterW = min((88f * dp).toInt(), maxCenterW)

                if (cv.minimumWidth != minCenterW) cv.minimumWidth = minCenterW
                if (cv is LinearLayout) cv.gravity = Gravity.CENTER
                if (cv is ViewGroup) {
                    cv.clipChildren = true
                    cv.clipToPadding = true
                }
                applyChatCapsulePillBg(cv, scheme, dp, cornerRadiusDp = 22f, padXDp = 4f, padYDp = 4f)
                val origPad = (cv.getTag(TAG_KEY_ORIG_PADDING) as? IntArray) ?: intArrayOf(
                    cv.paddingLeft, cv.paddingTop, cv.paddingRight, cv.paddingBottom
                ).also {
                    cv.setTag(TAG_KEY_ORIG_PADDING, it)
                    modifiedViews.add(cv)
                }
                val wantL = max(origPad[0], (14f * dp).toInt())
                val wantR = max(origPad[2], (14f * dp).toInt())
                if (cv.paddingLeft != wantL || cv.paddingRight != wantR) {
                    cv.setPadding(wantL, origPad[1], wantR, origPad[3])
                }

                val siblingExtraPx = estimateCenterCapsuleSiblingWidth(cv, dp)
                val maxTextPx = (maxCenterW - wantL - wantR - siblingExtraPx - (6f * dp).toInt())
                    .coerceAtLeast((48f * dp).toInt())
                clampChatTitleTexts(cv, maxTextPx)

                if (cvLp != null) {
                    val isWeightedLinear = cvLp is LinearLayout.LayoutParams && cvLp.weight > 0f
                    val overflows = cv.width > maxCenterW + (2 * dp).toInt() ||
                        cv.measuredWidth > maxCenterW + (2 * dp).toInt() ||
                        cvLp.width == ViewGroup.LayoutParams.MATCH_PARENT
                    if (overflows && !isWeightedLinear) {
                        if (cvLp.width != maxCenterW) {
                            cvLp.width = maxCenterW
                            cv.layoutParams = cvLp
                        }
                    } else if (!isWeightedLinear && cvLp.width > maxCenterW) {
                        cvLp.width = maxCenterW
                        cv.layoutParams = cvLp
                    } else if (!isWeightedLinear && cvLp.width > 0 && cv.width <= maxCenterW && totalVisibleTextLength(cv) <= 6) {
                        cvLp.width = ViewGroup.LayoutParams.WRAP_CONTENT
                        cv.layoutParams = cvLp
                    }
                }

                val wantShiftX = if (isCenteredHoriz && symMaxW < (128f * dp).toInt()) {
                    (((safeLeft + safeRight) * 0.5f) - (rowW * 0.5f)).coerceIn(-28f * dp, 28f * dp)
                } else {
                    0f
                }
                if (kotlin.math.abs(cv.translationX - wantShiftX) > 0.5f) {
                    cv.translationX = wantShiftX
                }
            }
        }

        private fun centerActionBarCapsuleIcon(container: View, circlePx: Int, hasText: Boolean, dp: Float) {
            val iconPx = (21f * dp * cachedUiScaleFactor.coerceIn(0.90f, 1.12f))
                .toInt()
                .coerceIn((19f * dp).toInt(), (circlePx - (14f * dp).toInt()).coerceAtLeast((19f * dp).toInt()))

            fun sanitizeIconView(v: View, depth: Int, centeredSingleIcon: Boolean) {
                if (depth > 4 || v.visibility != View.VISIBLE) return
                if (v is ImageView) {
                    if (v.getTag(TAG_KEY_ORIG_PADDING) == null) {
                        v.setTag(
                            TAG_KEY_ORIG_PADDING,
                            intArrayOf(v.paddingLeft, v.paddingTop, v.paddingRight, v.paddingBottom)
                        )
                        modifiedViews.add(v)
                    }

                    if (v.paddingLeft != 0 || v.paddingTop != 0 || v.paddingRight != 0 || v.paddingBottom != 0) {
                        v.setPadding(0, 0, 0, 0)
                    }
                    if (v.minimumWidth > iconPx) v.minimumWidth = 0
                    if (v.minimumHeight > iconPx) v.minimumHeight = 0

                    val ivLp = v.layoutParams
                    if (ivLp != null) {
                        if (v.getTag(TAG_KEY_ORIG_SIZE) == null) {
                            val mlp = ivLp as? ViewGroup.MarginLayoutParams
                            v.setTag(
                                TAG_KEY_ORIG_SIZE,
                                intArrayOf(ivLp.width, ivLp.height, mlp?.leftMargin ?: 0, mlp?.rightMargin ?: 0)
                            )
                            modifiedViews.add(v)
                        }
                        var lpChanged = false
                        if (ivLp.width != iconPx || ivLp.height != iconPx) {
                            ivLp.width = iconPx
                            ivLp.height = iconPx
                            lpChanged = true
                        }
                        if (ivLp is ViewGroup.MarginLayoutParams) {
                            val wantL = 0
                            val wantR = if (centeredSingleIcon) 0 else (3f * dp).toInt()
                            if (ivLp.leftMargin != wantL || ivLp.rightMargin != wantR || ivLp.topMargin != 0 || ivLp.bottomMargin != 0) {
                                ivLp.leftMargin = wantL
                                ivLp.rightMargin = wantR
                                ivLp.topMargin = 0
                                ivLp.bottomMargin = 0
                                lpChanged = true
                            }
                        }
                        if (centeredSingleIcon) {
                            if (ivLp is LinearLayout.LayoutParams && ivLp.gravity != Gravity.CENTER) {
                                ivLp.gravity = Gravity.CENTER
                                lpChanged = true
                            } else if (ivLp is FrameLayout.LayoutParams && ivLp.gravity != Gravity.CENTER) {
                                ivLp.gravity = Gravity.CENTER
                                lpChanged = true
                            } else if (ivLp is RelativeLayout.LayoutParams &&
                                ivLp.getRule(RelativeLayout.CENTER_IN_PARENT) == 0
                            ) {
                                ivLp.addRule(RelativeLayout.CENTER_IN_PARENT, RelativeLayout.TRUE)
                                lpChanged = true
                            }
                        } else {
                            if (ivLp is LinearLayout.LayoutParams && ivLp.gravity != Gravity.CENTER_VERTICAL) {
                                ivLp.gravity = Gravity.CENTER_VERTICAL
                                lpChanged = true
                            } else if (ivLp is FrameLayout.LayoutParams && ivLp.gravity != (Gravity.START or Gravity.CENTER_VERTICAL)) {
                                ivLp.gravity = Gravity.START or Gravity.CENTER_VERTICAL
                                lpChanged = true
                            }
                        }
                        if (lpChanged) {
                            v.layoutParams = ivLp
                        }
                    }
                    if (v.scaleType != ImageView.ScaleType.FIT_CENTER) {
                        v.scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                    return
                }
                if (v is ViewGroup) {
                    if (centeredSingleIcon) {
                        if (v is LinearLayout) v.gravity = Gravity.CENTER
                        if (v.getTag(TAG_KEY_ORIG_PADDING) == null) {
                            v.setTag(
                                TAG_KEY_ORIG_PADDING,
                                intArrayOf(v.paddingLeft, v.paddingTop, v.paddingRight, v.paddingBottom)
                            )
                            modifiedViews.add(v)
                        }
                        if (v.paddingLeft != 0 || v.paddingRight != 0) {
                            v.setPadding(0, v.paddingTop, 0, v.paddingBottom)
                        }
                    }
                    for (i in 0 until v.childCount) {
                        sanitizeIconView(v.getChildAt(i) ?: continue, depth + 1, centeredSingleIcon)
                    }
                }
            }

            if (container.minimumWidth < circlePx) container.minimumWidth = circlePx
            val clp = container.layoutParams
            if (!hasText) {
                if (clp != null && clp.width != circlePx) {
                    if (container.getTag(TAG_KEY_ORIG_SIZE) == null) {
                        val mlp = clp as? ViewGroup.MarginLayoutParams
                        container.setTag(
                            TAG_KEY_ORIG_SIZE,
                            intArrayOf(clp.width, clp.height, mlp?.leftMargin ?: 0, mlp?.rightMargin ?: 0)
                        )
                        modifiedViews.add(container)
                    }
                    clp.width = circlePx
                    container.layoutParams = clp
                }
                if (container is LinearLayout) container.gravity = Gravity.CENTER
                val origPad = (container.getTag(TAG_KEY_ORIG_PADDING) as? IntArray) ?: intArrayOf(
                    container.paddingLeft, container.paddingTop, container.paddingRight, container.paddingBottom
                ).also {
                    container.setTag(TAG_KEY_ORIG_PADDING, it)
                    modifiedViews.add(container)
                }
                if (container.paddingLeft != 0 || container.paddingRight != 0) {
                    container.setPadding(0, origPad[1], 0, origPad[3])
                }
                sanitizeIconView(container, 0, centeredSingleIcon = true)
            } else {

                if (clp != null && clp.width > 0 && clp.width <= circlePx + (2 * dp).toInt()) {
                    clp.width = ViewGroup.LayoutParams.WRAP_CONTENT
                    container.layoutParams = clp
                }
                if (container is LinearLayout) container.gravity = Gravity.CENTER
                val origPad = (container.getTag(TAG_KEY_ORIG_PADDING) as? IntArray) ?: intArrayOf(
                    container.paddingLeft, container.paddingTop, container.paddingRight, container.paddingBottom
                ).also {
                    container.setTag(TAG_KEY_ORIG_PADDING, it)
                    modifiedViews.add(container)
                }
                val wantL = (10f * dp).toInt()
                val wantR = (12f * dp).toInt()
                if (container.paddingLeft != wantL || container.paddingRight != wantR) {
                    container.setPadding(wantL, origPad[1], wantR, origPad[3])
                }
                sanitizeIconView(container, 0, centeredSingleIcon = false)
            }
        }

        private fun estimateCenterCapsuleSiblingWidth(cv: View, dp: Float): Int {
            if (cv !is ViewGroup) return 0
            var primaryTitle: View? = null
            var primaryScore = -1
            fun findTitle(v: View, depth: Int) {
                if (depth > 5 || v.visibility != View.VISIBLE) return
                val cn = v.javaClass.name
                val isTxt = (v is TextView) || cn.endsWith("NoMeasuredTextView") || cn.contains("Neat7extView") || cn.endsWith("NeatTextView")
                if (isTxt) {
                    val txtLen = totalVisibleTextLength(v)
                    val score = txtLen * 1000 + max(v.width, v.measuredWidth)
                    if (score > primaryScore) {
                        primaryScore = score
                        primaryTitle = v
                    }
                    return
                }
                if (v is ViewGroup) {
                    for (i in 0 until v.childCount) {
                        findTitle(v.getChildAt(i) ?: continue, depth + 1)
                    }
                }
            }
            findTitle(cv, 0)
            val title = primaryTitle ?: return 0
            var extra = 0
            var curChild: View = title
            var curParent = title.parent as? ViewGroup
            var hops = 0
            while (curParent != null && hops++ < 4) {
                for (i in 0 until curParent.childCount) {
                    val c = curParent.getChildAt(i) ?: continue
                    if (c === curChild || c.visibility != View.VISIBLE) continue
                    val cw = max(c.width, c.measuredWidth).coerceAtMost((64f * dp).toInt())
                    val lp = c.layoutParams as? ViewGroup.MarginLayoutParams
                    extra += cw + (lp?.leftMargin ?: 0) + (lp?.rightMargin ?: 0)
                }
                if (curParent === cv) break
                curChild = curParent
                curParent = curParent.parent as? ViewGroup
            }
            return extra.coerceAtMost((96f * dp).toInt())
        }

        private fun shiftChatTopOverlaysBelowCapsules(
            rootLayout: ViewGroup,
            actionBar: View,
            bodyContainer: ViewGroup,
            chatList: ViewGroup?,
            chatFooter: View?,
            wantPeek: Boolean,
            dp: Float
        ) {
            if (actionBar.visibility != View.VISIBLE || actionBar.height <= 0) return
            val abLoc = IntArray(2)
            actionBar.getLocationInWindow(abLoc)
            val headerTopWinY = abLoc[1]
            val headerBottomWinY = headerTopWinY + actionBar.height
            if (headerBottomWinY <= 0) return

            val clearancePx = (8f * dp)
            val targetTopWinY = headerBottomWinY + clearancePx
            val overlapThresholdY = if (wantPeek) headerBottomWinY + (10f * dp) else headerBottomWinY - (1f * dp)

            val chatListAncestors = HashSet<View>(8)
            var anc: android.view.ViewParent? = chatList?.parent
            var ahops = 0
            while (anc is View && ahops++ < 10) {
                chatListAncestors.add(anc)
                if (anc === rootLayout) break
                anc = anc.parent
            }

            val tmpLoc = IntArray(2)

            fun hasKnownChatTopOverlaySignal(v: View): Boolean {
                val cn = v.javaClass.name
                if (cn.contains("Unread", ignoreCase = true) ||
                    cn.contains("NewMsg", ignoreCase = true) ||
                    cn.contains("Jump", ignoreCase = true) ||
                    cn.contains("TipsBar", ignoreCase = true) ||
                    cn.contains("TopBanner", ignoreCase = true) ||
                    cn.contains("TopMsg", ignoreCase = true) ||
                    cn.contains("TalkRoom", ignoreCase = true) ||
                    cn.contains("MultiTalk", ignoreCase = true) ||
                    cn.contains("GroupTodo", ignoreCase = true) ||
                    cn.contains("ChattingBanner", ignoreCase = true) ||
                    cn.contains("Notice", ignoreCase = true)
                ) {
                    return true
                }
                var hit = false
                fun scanText(node: View, d: Int) {
                    if (hit || d > 4 || node.visibility != View.VISIBLE) return
                    if (node is TextView) {
                        val t = node.text?.toString().orEmpty()
                        if (t.contains("条新消息") ||
                            t.contains("新消息") ||
                            t.contains("有人@我") ||
                            t.contains("@我") ||
                            t.contains("语音通话") ||
                            t.contains("视频通话") ||
                            t.contains("群通话") ||
                            t.contains("群公告") ||
                            t.contains("待办") ||
                            t.contains("置顶")
                        ) {
                            hit = true
                        }
                        return
                    }
                    if (node is ViewGroup) {
                        for (i in 0 until node.childCount) {
                            scanText(node.getChildAt(i) ?: continue, d + 1)
                        }
                    }
                }
                scanText(v, 0)
                return hit
            }

            fun walk(v: View, depth: Int) {
                if (depth > 8 || v.visibility != View.VISIBLE) return
                if (v === actionBar || v === chatList || v === chatFooter || v.tag == TAG_BG_LAYER) return
                val cn = v.javaClass.name
                if (cn.endsWith("ChatFooter") || cn.endsWith("ChatFooterBottom") ||
                    cn.endsWith("SmileyPanelImpl") || cn.endsWith("AppPanel")
                ) {
                    return
                }
                if (v in chatListAncestors) {
                    if (v is ViewGroup) {
                        for (i in 0 until v.childCount) {
                            walk(v.getChildAt(i) ?: continue, depth + 1)
                        }
                    }
                    return
                }

                val prevShift = (v.getTag(TAG_KEY_CHAT_OVERLAY_SHIFT) as? Float) ?: 0f
                val h = v.height
                val w = v.width
                if (w > 0 && h > 0) {
                    v.getLocationInWindow(tmpLoc)
                    val baseTopWinY = tmpLoc[1] - prevShift
                    val isCompactTopOverlay = h in (16f * dp).toInt()..(136f * dp).toInt() &&
                        baseTopWinY >= headerTopWinY - (72f * dp) &&
                        baseTopWinY < overlapThresholdY
                    val isNamedOverlay = h in (16f * dp).toInt()..(150f * dp).toInt() &&
                        baseTopWinY >= headerTopWinY - (72f * dp) &&
                        baseTopWinY < targetTopWinY &&
                        hasKnownChatTopOverlaySignal(v)

                    if (cachedChatCapsuleChrome && (isCompactTopOverlay || isNamedOverlay)) {
                        val neededShift = (targetTopWinY - baseTopWinY).coerceIn(0f, 148f * dp)
                        if (neededShift > 0.5f) {
                            if (kotlin.math.abs(neededShift - prevShift) > 0.5f) {
                                v.translationY = (v.translationY - prevShift) + neededShift
                                v.setTag(TAG_KEY_CHAT_OVERLAY_SHIFT, neededShift)
                                modifiedViews.add(v)
                            }
                            return
                        }
                    }
                    if (prevShift > 0.5f) {
                        v.translationY = v.translationY - prevShift
                        v.setTag(TAG_KEY_CHAT_OVERLAY_SHIFT, null)
                    }
                }
                if (v is ViewGroup) {
                    for (i in 0 until v.childCount) {
                        walk(v.getChildAt(i) ?: continue, depth + 1)
                    }
                }
            }

            walk(bodyContainer, 0)
        }

        private fun syncChatTransparentChromePeek(decor: ViewGroup, chatScope: ViewGroup, dp: Float) {

            var chatLayout: ViewGroup? = null
            fun findChatLayout(v: View, depth: Int) {
                if (chatLayout != null || depth > 10) return
                if (v is ViewGroup && v.javaClass.name.endsWith("ChattingUILayout")) {
                    chatLayout = v
                    return
                }
                if (v is ViewGroup && v.visibility == View.VISIBLE) {
                    for (i in 0 until v.childCount) {
                        findChatLayout(v.getChildAt(i) ?: continue, depth + 1)
                    }
                }
            }
            findChatLayout(chatScope, 0)
            val rootLayout = chatLayout ?: return

            var actionBar: View? = null
            var bodyContainer: ViewGroup? = null
            var scrollLayout: ViewGroup? = null
            var chatContent: ViewGroup? = null
            var chatFooter: ViewGroup? = null
            var chatList: ViewGroup? = null

            fun findParts(vg: ViewGroup, depth: Int) {
                if (depth > 10) return
                for (i in 0 until vg.childCount) {
                    val c = vg.getChildAt(i) ?: continue
                    val cn = c.javaClass.name
                    if (actionBar == null && cn.contains("ActionBarContainer") && c.visibility == View.VISIBLE) {
                        actionBar = c

                        if (bodyContainer == null && i + 1 < vg.childCount) {
                            for (j in i + 1 until vg.childCount) {
                                val sib = vg.getChildAt(j) as? ViewGroup ?: continue
                                if (sib.visibility == View.VISIBLE && sib.height > (160f * dp).toInt()) {
                                    bodyContainer = sib
                                    break
                                }
                            }
                        }
                    } else if (scrollLayout == null && c is ViewGroup && cn.endsWith("ChattingScrollLayout")) {
                        scrollLayout = c
                    } else if (chatContent == null && c is ViewGroup && cn.endsWith("ChattingContent")) {
                        chatContent = c
                    } else if (chatFooter == null && c is ViewGroup && cn.endsWith("ChatFooter")) {
                        chatFooter = c
                    } else if (c is ViewGroup && cn.endsWith("ScrollControlRecyclerView")) {

                        chatList = c
                    } else if (chatList == null && c is ViewGroup &&
                        (cn.endsWith("ChattingListView") || (c is ListView && cn.contains("Chat")))
                    ) {
                        chatList = c
                    }
                    if (c is ViewGroup && c.visibility == View.VISIBLE && !cn.endsWith("ChatFooterBottom")) {
                        findParts(c, depth + 1)
                    }
                }
            }
            findParts(rootLayout, 0)

            val wantPeek = cachedChatCapsuleChrome && cachedChatChromePeek &&
                actionBar != null && bodyContainer != null && chatList != null

            fun setClipUnlock(vg: ViewGroup, unlock: Boolean) {
                if (unlock) {
                    if (vg.getTag(TAG_KEY_ORIG_CLIP_STATE) == null) {
                        vg.setTag(TAG_KEY_ORIG_CLIP_STATE, booleanArrayOf(vg.clipChildren, vg.clipToPadding))
                        modifiedViews.add(vg)
                    }
                    if (vg.clipChildren) vg.clipChildren = false
                    if (vg.clipToPadding) vg.clipToPadding = false
                } else {
                    val orig = vg.getTag(TAG_KEY_ORIG_CLIP_STATE) as? BooleanArray
                    if (orig != null && orig.size == 2) {
                        vg.clipChildren = orig[0]
                        vg.clipToPadding = orig[1]
                        vg.setTag(TAG_KEY_ORIG_CLIP_STATE, null)
                    }
                }
            }

            fun setBarElevated(v: View, elevate: Boolean) {
                if (elevate) {
                    if (v.getTag(TAG_KEY_ORIG_TRANS_Z) == null) {
                        v.setTag(TAG_KEY_ORIG_TRANS_Z, floatArrayOf(v.translationZ, v.elevation))
                        modifiedViews.add(v)
                    }
                    val wantZ = 12f * dp
                    if (kotlin.math.abs(v.translationZ - wantZ) > 0.5f) v.translationZ = wantZ
                    if (v.elevation > 0.1f) v.elevation = 0f
                } else {
                    val orig = v.getTag(TAG_KEY_ORIG_TRANS_Z) as? FloatArray
                    if (orig != null && orig.size == 2) {
                        v.translationZ = orig[0]
                        v.elevation = orig[1]
                        v.setTag(TAG_KEY_ORIG_TRANS_Z, null)
                    }
                }
            }

            if (!wantPeek) {
                actionBar?.let { setBarElevated(it, false) }
                chatFooter?.let { setBarElevated(it, false) }
                bodyContainer?.let { bc ->
                    val origTop = bc.getTag(TAG_KEY_ORIG_TOP_MARGIN) as? Int
                    if (origTop != null) {
                        (bc.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                            if (lp.topMargin != origTop) {
                                lp.topMargin = origTop
                                bc.layoutParams = lp
                            }
                        }
                        bc.setTag(TAG_KEY_ORIG_TOP_MARGIN, null)
                    }
                    setClipUnlock(bc, false)
                }
                chatContent?.let { cc ->
                    val origBot = cc.getTag(TAG_KEY_ORIG_BOTTOM_MARGIN) as? Int
                    if (origBot != null) {
                        (cc.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                            if (lp.bottomMargin != origBot) {
                                lp.bottomMargin = origBot
                                cc.layoutParams = lp
                            }
                        }
                        cc.setTag(TAG_KEY_ORIG_BOTTOM_MARGIN, null)
                    }
                    if (cc.getTag(TAG_KEY_PEEK_EXPANDED) == true) {
                        cc.setTag(TAG_KEY_PEEK_EXPANDED, null)
                        scrollLayout?.requestLayout()
                    }
                    setClipUnlock(cc, false)
                }
                scrollLayout?.let { setClipUnlock(it, false) }
                chatList?.let { cl ->
                    val origPad = cl.getTag(TAG_KEY_ORIG_PADDING) as? IntArray
                    if (origPad != null && origPad.size == 4) {
                        if (cl.paddingTop != origPad[1] || cl.paddingBottom != origPad[3]) {
                            cl.setPadding(origPad[0], origPad[1], origPad[2], origPad[3])
                        }
                        cl.setTag(TAG_KEY_ORIG_PADDING, null)
                    }
                    setClipUnlock(cl, false)
                    var p = cl.parent
                    var hops = 0
                    while (p is ViewGroup && p !== rootLayout && hops++ < 6) {
                        setClipUnlock(p, false)
                        p = p.parent
                    }
                }
                val abOff = actionBar
                val bcOff = bodyContainer
                if (abOff != null && bcOff != null) {
                    shiftChatTopOverlaysBelowCapsules(rootLayout, abOff, bcOff, chatList, chatFooter, wantPeek = false, dp = dp)
                }
                return
            }

            val ab = actionBar!!
            val bc = bodyContainer!!
            val cl = chatList!!
            val barH = ab.height.takeIf { it in (32 * dp).toInt()..(110 * dp).toInt() } ?: (48f * dp).toInt()

            setBarElevated(ab, true)
            chatFooter?.let { setBarElevated(it, true) }

            (bc.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                val origTop = (bc.getTag(TAG_KEY_ORIG_TOP_MARGIN) as? Int) ?: lp.topMargin.also {
                    bc.setTag(TAG_KEY_ORIG_TOP_MARGIN, it)
                    modifiedViews.add(bc)
                }
                val targetTop = origTop - barH
                if (lp.topMargin != targetTop) {
                    lp.topMargin = targetTop
                    bc.layoutParams = lp
                }
            }

            shiftChatTopOverlaysBelowCapsules(rootLayout, ab, bc, cl, chatFooter, wantPeek = true, dp = dp)

            fun isImeOrDrawerOpenNow(): Boolean {
                val vr = Rect()
                decor.getWindowVisibleDisplayFrame(vr)
                if (decor.height > 0 && (decor.height - vr.bottom) > (120f * dp).toInt()) return true
                var open = false
                chatFooter?.let { cf ->
                    fun checkDrawer(v: View, d: Int) {
                        if (open || d > 5) return
                        val cn = v.javaClass.name
                        if (cn.endsWith("ChatFooterBottom") || cn.endsWith("SmileyPanelImpl") || cn.endsWith("AppPanel")) {
                            if (v.visibility == View.VISIBLE && v.height > (16f * dp).toInt()) {
                                open = true
                            }
                            return
                        }
                        if (v is ViewGroup && v.visibility == View.VISIBLE) {
                            for (i in 0 until v.childCount) {
                                checkDrawer(v.getChildAt(i) ?: continue, d + 1)
                            }
                        }
                    }
                    checkDrawer(cf, 0)
                }
                return open
            }

            val imeOrDrawerOpen = isImeOrDrawerOpenNow()
            val sl = scrollLayout
            val cc = chatContent
            val cf = chatFooter
            if (cc != null) {
                val origBot = cc.getTag(TAG_KEY_ORIG_BOTTOM_MARGIN) as? Int
                if (origBot != null) {
                    (cc.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                        if (lp.bottomMargin != origBot) {
                            lp.bottomMargin = origBot
                            cc.layoutParams = lp
                        }
                    }
                    cc.setTag(TAG_KEY_ORIG_BOTTOM_MARGIN, null)
                }
            }

            val dockBarH = (sl?.let { s -> cf?.let { f -> s.height - f.top } }
                ?.takeIf { it in (44 * dp).toInt()..(112 * dp).toInt() }
                ?: (62f * dp).toInt())
            val wantBottomPeek = !imeOrDrawerOpen && sl != null && cc != null && cf != null

            val origPad = (cl.getTag(TAG_KEY_ORIG_PADDING) as? IntArray) ?: intArrayOf(
                cl.paddingLeft, cl.paddingTop, cl.paddingRight, cl.paddingBottom
            ).also {
                cl.setTag(TAG_KEY_ORIG_PADDING, it)
                modifiedViews.add(cl)
            }
            val wantPadT = origPad[1] + barH
            val wantPadB = origPad[3] + (if (wantBottomPeek) dockBarH else 0)
            if (cl.paddingTop != wantPadT || cl.paddingBottom != wantPadB) {
                cl.setPadding(origPad[0], wantPadT, origPad[2], wantPadB)
            }
            setClipUnlock(cl, true)
            var p = cl.parent
            var hops = 0
            while (p is ViewGroup && p !== rootLayout && hops++ < 6) {
                setClipUnlock(p, true)
                p = p.parent
            }
            setClipUnlock(bc, true)
            scrollLayout?.let { setClipUnlock(it, true) }

            fun expandChatContentFullHeight(scrollVg: ViewGroup, contentVg: ViewGroup, listVg: ViewGroup) {
                val w = scrollVg.width
                val fullH = scrollVg.height
                if (w <= 0 || fullH <= 0) return
                if (contentVg.bottom < fullH - 2 || contentVg.height < fullH - 2) {
                    val wSpec = View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY)
                    val hSpec = View.MeasureSpec.makeMeasureSpec(fullH, View.MeasureSpec.EXACTLY)
                    contentVg.measure(wSpec, hSpec)
                    contentVg.layout(0, 0, w, fullH)
                    contentVg.setTag(TAG_KEY_PEEK_EXPANDED, true)
                }

                val listParentScrollY = (listVg.parent as? View)?.scrollY?.coerceIn(0, listVg.top) ?: 0
                val wantListBottom = fullH + listParentScrollY
                val wantListH = (wantListBottom - listVg.top).coerceAtLeast(fullH - listVg.top)
                if (wantListH > 0 && listVg.bottom < wantListBottom - 2) {
                    val lw = if (listVg.width > 0) listVg.width else w
                    val lwSpec = View.MeasureSpec.makeMeasureSpec(lw, View.MeasureSpec.EXACTLY)
                    val lhSpec = View.MeasureSpec.makeMeasureSpec(wantListH, View.MeasureSpec.EXACTLY)
                    listVg.measure(lwSpec, lhSpec)
                    listVg.layout(listVg.left, listVg.top, listVg.left + lw, listVg.top + wantListH)
                    listVg.setTag(TAG_KEY_PEEK_EXPANDED, true)
                }
            }

            if (sl != null && cc != null && cf != null) {

                val attachExpandWatcher: (View) -> Unit = { target ->
                    if (target.getTag(TAG_KEY_PEEK_LAYOUT_WATCH) != true) {
                        target.setTag(TAG_KEY_PEEK_LAYOUT_WATCH, true)
                        var inExpand = false
                        val slRef = WeakReference(sl)
                        val ccRef = WeakReference(cc)
                        val clRef = WeakReference(cl)
                        val cfRef = WeakReference(cf)
                        val rlRef = WeakReference(rootLayout)
                        val abRef = WeakReference(ab)
                        val bcRef = WeakReference(bc)
                        val decRef = WeakReference(decor)
                        target.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                            if (inExpand) return@addOnLayoutChangeListener
                            val rl = rlRef.get()
                            val aBar = abRef.get()
                            val bCont = bcRef.get()
                            if (rl != null && aBar != null && bCont != null) {
                                shiftChatTopOverlaysBelowCapsules(
                                    rl, aBar, bCont, clRef.get(), cfRef.get(),
                                    wantPeek = cachedChatCapsuleChrome && cachedChatChromePeek,
                                    dp = dp
                                )
                            }
                            if (!cachedChatCapsuleChrome || !cachedChatChromePeek) return@addOnLayoutChangeListener
                            val s = slRef.get() ?: return@addOnLayoutChangeListener
                            val c = ccRef.get() ?: return@addOnLayoutChangeListener
                            val l = clRef.get() ?: return@addOnLayoutChangeListener
                            val f = cfRef.get() ?: return@addOnLayoutChangeListener
                            val d = decRef.get() ?: return@addOnLayoutChangeListener
                            if (s.height <= 0) return@addOnLayoutChangeListener
                            val pSy = (l.parent as? View)?.scrollY?.coerceIn(0, l.top) ?: 0
                            if (c.bottom >= s.height - 2 && l.bottom >= s.height + pSy - 2) return@addOnLayoutChangeListener
                            val vr = Rect()
                            d.getWindowVisibleDisplayFrame(vr)
                            if (d.height > 0 && (d.height - vr.bottom) > (120f * dp).toInt()) return@addOnLayoutChangeListener
                            var drOpen = false
                            fun chk(v: View, dep: Int) {
                                if (drOpen || dep > 5) return
                                val cn = v.javaClass.name
                                if (cn.endsWith("ChatFooterBottom") || cn.endsWith("SmileyPanelImpl") || cn.endsWith("AppPanel")) {
                                    if (v.visibility == View.VISIBLE && v.height > (16f * dp).toInt()) drOpen = true
                                    return
                                }
                                if (v is ViewGroup && v.visibility == View.VISIBLE) {
                                    for (i in 0 until v.childCount) chk(v.getChildAt(i) ?: continue, dep + 1)
                                }
                            }
                            chk(f, 0)
                            if (drOpen) return@addOnLayoutChangeListener
                            inExpand = true
                            try {
                                expandChatContentFullHeight(s, c, l)
                            } finally {
                                inExpand = false
                            }
                        }
                    }
                }
                attachExpandWatcher(cc)
                attachExpandWatcher(cl)
                if (wantBottomPeek) {
                    expandChatContentFullHeight(sl, cc, cl)
                } else if (cc.getTag(TAG_KEY_PEEK_EXPANDED) == true || cl.getTag(TAG_KEY_PEEK_EXPANDED) == true) {
                    cc.setTag(TAG_KEY_PEEK_EXPANDED, null)
                    cl.setTag(TAG_KEY_PEEK_EXPANDED, null)
                    sl.requestLayout()
                }
            }
        }

        private fun findChatFooterInputBoxTarget(footer: ViewGroup, dp: Float): ViewGroup? {
            var editText: EditText? = null
            fun findEt(v: View, depth: Int) {
                if (editText != null || depth > 16 || v.visibility != View.VISIBLE) return
                val cn = v.javaClass.name
                if (cn.endsWith("ChatFooterBottom") || cn.endsWith("SmileyPanelImpl") || cn.endsWith("AppPanel")) return
                if (v is EditText && v.isShown && v.width > (40 * dp).toInt()) {
                    editText = v
                    return
                }
                if (v is ViewGroup) {
                    for (i in 0 until v.childCount) {
                        findEt(v.getChildAt(i) ?: continue, depth + 1)
                    }
                }
            }
            findEt(footer, 0)
            val et = editText ?: return null
            val screenW = footer.resources.displayMetrics.widthPixels
            var cur = et.parent
            var best: ViewGroup? = null
            var hops = 0
            while (cur is ViewGroup && cur !== footer && hops++ < 6) {
                val w = cur.width
                val h = cur.height

                if (w >= (screenW * 0.78f).toInt()) break
                var hasActionBtn = false
                for (i in 0 until cur.childCount) {
                    val ch = cur.getChildAt(i) ?: continue
                    if (ch is android.widget.ImageButton || ch is Button || ch.javaClass.name.endsWith("WeImageButton")) {
                        hasActionBtn = true
                        break
                    }
                }
                if (hasActionBtn) break
                if (w >= (screenW * 0.35f).toInt() && h in (28 * dp).toInt()..(168 * dp).toInt()) {
                    best = cur

                    if (cur.left >= (4 * dp).toInt()) break
                }
                cur = cur.parent
            }
            return best
        }

        private fun clampChatTitleTexts(node: View, maxTextPx: Int, depth: Int = 0) {
            if (depth > 5) return
            if (node is TextView) {
                if (node.maxLines != 1) node.maxLines = 1
                if (node.ellipsize != android.text.TextUtils.TruncateAt.END) {
                    node.ellipsize = android.text.TextUtils.TruncateAt.END
                }
                if (node.maxWidth != maxTextPx) {
                    node.maxWidth = maxTextPx
                }
                return
            }
            if (node.javaClass.name.endsWith("NoMeasuredTextView") ||
                node.javaClass.name.contains("MMNeat7extView") ||
                node.javaClass.name.endsWith("NeatTextView")
            ) {
                try {
                    node.javaClass.getMethod("setMaxWidth", Int::class.javaPrimitiveType).invoke(node, maxTextPx)
                } catch (_: Throwable) {
                }
                try {
                    node.javaClass.getMethod("setMaxLines", Int::class.javaPrimitiveType).invoke(node, 1)
                } catch (_: Throwable) {
                }
                try {
                    node.javaClass.getMethod("setEllipsize", android.text.TextUtils.TruncateAt::class.java)
                        .invoke(node, android.text.TextUtils.TruncateAt.END)
                } catch (_: Throwable) {
                }
                return
            }
            if (node is ViewGroup) {
                for (i in 0 until node.childCount) {
                    clampChatTitleTexts(node.getChildAt(i) ?: continue, maxTextPx, depth + 1)
                }
            }
        }

        private fun findChatFooterMainInputRow(footer: ViewGroup, dp: Float): ViewGroup? {
            var editText: EditText? = null
            fun findEt(v: View, depth: Int) {
                if (editText != null || depth > 10) return
                val cn = v.javaClass.name
                if (cn.endsWith("ChatFooterBottom") || cn.endsWith("SmileyPanelImpl") || cn.endsWith("AppPanel")) return
                if (v is EditText && v.visibility == View.VISIBLE) {
                    editText = v
                    return
                }
                if (v is ViewGroup) {
                    for (i in 0 until v.childCount) {
                        findEt(v.getChildAt(i) ?: continue, depth + 1)
                    }
                }
            }
            findEt(footer, 0)
            val et = editText ?: return null
            val screenW = footer.resources.displayMetrics.widthPixels
            var cur = et.parent
            var best: ViewGroup? = null
            var hops = 0
            while (cur is ViewGroup && cur !== footer && hops++ < 6) {
                val h = cur.height
                val w = cur.width
                if (w >= (screenW * 0.85f).toInt() && h in (42 * dp).toInt()..(132 * dp).toInt() && cur.childCount >= 2) {
                    best = cur
                }
                cur = cur.parent
            }
            return best
        }

        private fun clearBarInnerTree(
            decor: ViewGroup,
            v: View,
            isNight: Boolean,
            dp: Float,
            depth: Int,
            iconTintColor: Int? = null
        ) {
            if (depth > 6) return
            if (v is EditText || v is Button) return
            if (v is ImageView) {
                if (v.javaClass.name.endsWith("WeImageView") && v.width <= (64 * dp).toInt() && v.height <= (64 * dp).toInt()) {
                    if (iconTintColor != null) {
                        v.setTag(TAG_KEY_ICON_TINTED, true)
                        modifiedViews.add(v)
                        v.setColorFilter(iconTintColor, PorterDuff.Mode.SRC_IN)
                    } else if (v.getTag(TAG_KEY_ICON_TINTED) == true) {
                        v.clearColorFilter()
                        v.setTag(TAG_KEY_ICON_TINTED, null)
                    }
                }
                return
            }
            if (v is TextView) {
                if (!isBadgeOrPillText(v, dp)) {
                    enhanceTextContrast(v, isNight)
                }
                return
            }
            if (v is ViewGroup) {
                if (depth > 0 && v.background !is ChatCapsulePillDrawable && isNeutralDrawable(v.background, allowComplex = true)) {
                    setSentinelBg(v, Color.TRANSPARENT)
                    registerBarForDecor(decor, v, BAR_KIND_TRANSPARENT)
                }
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i) ?: continue
                    clearBarInnerTree(decor, c, isNight, dp, depth + 1, iconTintColor)
                }
            } else if (v.height > (4 * dp).toInt() && v.width > (120 * dp).toInt() && isNeutralDrawable(v.background, allowComplex = true)) {
                setSentinelBg(v, Color.TRANSPARENT)
                registerBarForDecor(decor, v, BAR_KIND_TRANSPARENT)
            }
        }

        private fun styleAlphabetScrollBar(v: View, scheme: MaterialMonetScheme?, isNight: Boolean) {
            val targetColor = scheme?.onSurfaceVariant ?: if (isNight) 0xFFB8BAC0.toInt() else 0xFF374151.toInt()
            try {
                @Suppress("UNCHECKED_CAST")
                val saved = (v.getTag(TAG_KEY_ALPHA_PAINTS) as? MutableList<Pair<Field, Paint>>)
                    ?: ArrayList<Pair<Field, Paint>>()
                var changed = false
                var cur: Class<*>? = v.javaClass
                while (cur != null && cur.name.startsWith("com.tencent.mm.")) {
                    for (f in cur.declaredFields) {
                        if (!Modifier.isStatic(f.modifiers) && f.type == Paint::class.java) {
                            f.isAccessible = true
                            val p = f.get(v) as? Paint ?: continue
                            if (p is ColorLockedPaint) {
                                if (p.lockedColor != targetColor) {
                                    p.updateLockedColor(targetColor)
                                    changed = true
                                }
                            } else {
                                if (saved.none { it.first == f }) {
                                    saved.add(f to p)
                                }
                                f.set(v, ColorLockedPaint(p, targetColor))
                                changed = true
                            }
                        }
                    }
                    cur = cur.superclass
                }
                if (saved.isNotEmpty() && v.getTag(TAG_KEY_ALPHA_PAINTS) == null) {
                    v.setTag(TAG_KEY_ALPHA_PAINTS, saved)
                    modifiedViews.add(v)
                }
                if (changed) v.invalidate()
            } catch (_: Throwable) {
            }
        }

        private fun isInHomeLauncherNotChat(v: View): Boolean {
            val actName = unwrapActivity(v.context)?.javaClass?.simpleName ?: return false
            if (actName != "LauncherUI") return false
            var p = v.parent
            while (p is View) {
                val n = p.javaClass.name
                if (n.endsWith("TestTimeForChatting") || n.endsWith("VASRootLayout") || n.endsWith("VASFragmentContainerView")) {
                    return false
                }
                p = p.parent
            }
            return true
        }

        private fun hasChildImageView(v: View, depth: Int = 0): Boolean {
            if (depth > 4) return false
            if (v is ImageView && v.visibility == View.VISIBLE && v.width >= 20) return true
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i) ?: continue
                    if (hasChildImageView(c, depth + 1)) return true
                }
            }
            return false
        }

        private fun hasNonEmptyTextView(v: View, depth: Int = 0): Boolean {
            if (depth > 12) return false
            if (v is TextView && v.visibility == View.VISIBLE && !v.text.isNullOrBlank()) return true
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i) ?: continue
                    if (hasNonEmptyTextView(c, depth + 1)) return true
                }
            }
            return false
        }

        private fun hasVisibleChattingContainer(v: View, depth: Int = 0): Boolean {
            if (depth > 14) return false
            val name = v.javaClass.name
            if ((name.endsWith("TestTimeForChatting") || name.contains("ChattingUI")) &&
                v.visibility == View.VISIBLE && v.isShown && v.width > 0 && v.alpha > 0.01f
            ) {
                return true
            }
            if (name.endsWith("VASFragmentContainerView") && v is ViewGroup &&
                v.visibility == View.VISIBLE && v.isShown && v.childCount > 0
            ) {
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i) ?: continue
                    if (c.visibility == View.VISIBLE && c.width > 0 && c.alpha > 0.01f) {
                        return true
                    }
                }
            }
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i) ?: continue
                    if (hasVisibleChattingContainer(c, depth + 1)) return true
                }
            }
            return false
        }

        private fun isStrictlyOnHomeTab0(decor: ViewGroup, state: FloatingNavState): Boolean {
            if (state.selectedTab != 0) return false
            val nativeTab = state.nativeTabRef.get() ?: return false
            if (nativeTab.visibility != View.VISIBLE || !nativeTab.isShown || nativeTab.translationY > 4f) return false
            val banner = state.bannerRef.get() ?: return false
            if (banner.visibility != View.VISIBLE || !banner.isShown) return false
            if (isEmbeddedChatOpen(banner.parent as? ViewGroup)) return false
            if (hasVisibleChattingContainer(decor)) return false
            val act = resolveActivityForDecor(decor)
            if (act != null && MonetPlusSpeedDialOverlay.isShowing(act)) return false
            return true
        }

        private fun isEmbeddedChatOpen(host: ViewGroup?): Boolean {
            if (host == null) return false
            for (i in 0 until host.childCount) {
                val c = host.getChildAt(i) ?: continue
                if (c.javaClass.name.endsWith("TestTimeForChatting") && c.visibility == View.VISIBLE) {
                    return true
                }
            }
            return false
        }

        private data class CachedListMeta(
            val actName: String,
            val isHomeLauncherNotChat: Boolean,
            val isMallIndexList: Boolean,
            val isMomentsTimeline: Boolean
        )

        private fun resolveListMeta(listVg: ViewGroup): CachedListMeta {
            (listVg.getTag(TAG_KEY_LIST_META) as? CachedListMeta)?.let { return it }
            val actName = unwrapActivity(listVg.context)?.javaClass?.simpleName.orEmpty()
            val isHome = actName == "LauncherUI" && isInHomeLauncherNotChat(listVg)
            val meta = CachedListMeta(
                actName = actName,
                isHomeLauncherNotChat = isHome,
                isMallIndexList = actName.contains("MallIndex"),
                isMomentsTimeline = com.example.dx.feature.sns.MomentsCardEngine.isMomentsActivityName(actName)
            )
            listVg.setTag(TAG_KEY_LIST_META, meta)
            return meta
        }

        private fun computeFastRowFingerprint(
            row: View,
            themeSig: Int,
            extraSlot: Int = 0
        ): Int {
            var h = themeSig
            h = h * 31 + extraSlot
            h = h * 31 + row.width
            h = h * 31 + row.height
            h = h * 31 + System.identityHashCode(row.background)
            if (row is ViewGroup) {
                val cc = row.childCount
                h = h * 31 + cc
                val isShortcutHeader = row is LinearLayout &&
                    row.findViewWithTag<View>(TAG_CONTACTS_SHORTCUT_BAR) != null
                val lim = if (isShortcutHeader) cc else min(cc, 4)
                for (i in 0 until lim) {
                    val c = row.getChildAt(i) ?: continue
                    h = h * 31 + c.visibility
                    if (isShortcutHeader) h = h * 31 + c.height
                    h = h * 31 + System.identityHashCode(c)
                    h = h * 31 + System.identityHashCode(c.background)
                    when (c) {
                        is TextView -> h = h * 31 + System.identityHashCode(c.text)
                        is ImageView -> h = h * 31 + System.identityHashCode(c.drawable)
                        is ViewGroup -> if (c.childCount > 0) {
                            val gc = c.getChildAt(0)
                            if (gc != null) {
                                h = h * 31 + gc.visibility
                                h = h * 31 + System.identityHashCode(gc.background)
                                when (gc) {
                                    is TextView -> h = h * 31 + System.identityHashCode(gc.text)
                                    is ImageView -> h = h * 31 + System.identityHashCode(gc.drawable)
                                    else -> h = h * 31 + gc.visibility
                                }
                            }
                        }
                    }
                }
            }
            return h
        }

        private fun clearVisibleListChildren(
            listVg: ViewGroup,
            isNight: Boolean,
            dp: Float,
            preloadedScheme: MaterialMonetScheme? = null
        ) {
            if (listVg.background !is TransparentSentinelDrawable) {
                setSentinelBg(listVg, Color.TRANSPARENT)
            }
            val listName = listVg.javaClass.name
            val isConvList = isConversationListName(listName)
            val scheme = preloadedScheme ?: currentMonetIfSolid(listVg.context)
            val meta = resolveListMeta(listVg)
            val isHomeLauncherList = meta.isHomeLauncherNotChat && listVg.width > (280 * dp).toInt()
            val isHomeTabList = scheme != null && !isConvList && isHomeLauncherList
            val isContactsList = isHomeTabList && listName.endsWith("WxRecyclerView")
            val isDiscoverOrMeList = isHomeTabList && (listVg is ListView || listName.endsWith("PullDownListView"))

            if (isHomeLauncherList) {
                val screenH = listVg.resources.displayMetrics.heightPixels
                val bannerH = (computeEffectiveBannerHeightPx(screenH, dp, lastConfig) + computeBannerOffsetYPx(dp, lastConfig)).coerceAtLeast((84f * dp).toInt())
                val dec = listVg.rootView as? ViewGroup
                val navSt = dec?.let { navStateByDecor[it] }
                val bannerVis = navSt?.bannerRef?.get()?.visibility == View.VISIBLE &&
                    (navSt.nativeTabRef.get()?.translationY ?: 0f) <= 4f
                if (isConvList) {
                    applyConversationBannerTopMargin(listVg, bannerH, dp)
                    applyConversationBannerClip(listVg, bannerH, bannerVis)
                    val nowMs = SystemClock.uptimeMillis()
                    if (nowMs - lastPcBannerCaptureMs >= 3000L) {
                        lastPcBannerCaptureMs = nowMs
                        capturePcBannerIconFromConvList(listVg, dp)
                    }
                } else if (listName.endsWith("WxRecyclerView") ||
                    ((listVg is ListView || listName.endsWith("PullDownListView")) && !isMeTabPullDownList(listVg, dp))
                ) {
                    val nativeBarPx = (88f * dp).toInt()
                    val extraTop = (bannerH - nativeBarPx).coerceAtLeast(0)
                    val origPad = (listVg.getTag(TAG_KEY_ORIG_PADDING) as? IntArray) ?: intArrayOf(
                        listVg.paddingLeft, listVg.paddingTop, listVg.paddingRight, listVg.paddingBottom
                    ).also {
                        listVg.setTag(TAG_KEY_ORIG_PADDING, it)
                        modifiedViews.add(listVg)
                    }
                    val wantTop = origPad[1] + extraTop
                    if (listVg.paddingTop != wantTop || !listVg.clipToPadding) {
                        listVg.clipToPadding = true
                        listVg.setPadding(origPad[0], wantTop, origPad[2], origPad[3])
                    }
                }
            }

            val isMallIndexList = meta.isMallIndexList
            val isMomentsTimeline = meta.isMomentsTimeline
            if (isMomentsTimeline) {
                com.example.dx.feature.sns.MomentsCardEngine.configureMomentsListContainer(listVg, dp)
            }

            val themeSig = ((if (isNight) 1 else 0) shl 24) xor
                ((scheme?.cardSurface ?: 0) and 0xFFFFFF) xor
                (cachedCardOpacityPct shl 16) xor
                (cachedDotLineStrokeLevel shl 12) xor
                (cachedChatCardMarginXPct shl 8) xor
                (cachedChatCardGapYPct shl 4) xor
                (cachedChatCardRadiusMode shl 1) xor
                (cachedGlobalCardRadiusDp shl 20) xor
                (cachedGlobalAvatarRadiusPct shl 25) xor
                (cachedChatCapsuleOpacityPct shl 17) xor
                (((cachedUiScaleFactor * 100f).toInt()) shl 7) xor
                (if (cachedChatCapsuleChrome) 2 else 0) xor
                (if (cachedChatChromePeek) 4 else 0) xor
                (if (cachedPinnedStarEnabled) 1 else 0)
            val privacyActive = PrivacyBlurEngine.isActive()
            val privacyEligible = privacyActive && (isConvList || isContactsList || listName.contains("WxRecyclerView") || listName.contains("Address") || listName.contains("Chatting") || listName.contains("ImproveRecyclerView") || listName.contains("Sns"))
            val firstVisPos = (listVg as? ListView)?.firstVisiblePosition ?: 0

            if (isDiscoverOrMeList) {
                val isMeTabNow = isMeTabPullDownList(listVg, dp)
                TabPurifyEngine.applyToTabList(
                    listVg = listVg,
                    isMeTab = isMeTabNow,
                    config = lastConfig,
                    dp = dp
                )
                if (isMeTabNow) {
                    unwrapActivity(listVg.context)?.let { act ->
                        MePersonalHubEngine.syncMeTabList(listVg, act, lastConfig, scheme)
                    }
                }
            }

            for (i in 0 until listVg.childCount) {
                val child = listVg.getChildAt(i) ?: continue
                if (child is MePersonalHubView || child.tag == MePersonalHubView.VIEW_TAG) {
                    continue
                }
                if (isConvList && isMultiDeviceBannerRow(child, dp)) {

                    if (scheme != null) {
                        applyMaterialListCard(
                            child, scheme, isNight, dp,
                            extraLeftPct = 0.032f, extraRightPct = 0.032f,
                            padYDp = 3f, radiusDp = cachedGlobalCardRadiusDp.toFloat(),
                            tintChevronColor = scheme.onSurfaceVariant
                        )
                    } else {
                        clearRowSubtree(child, isNight, dp, depth = 0)
                    }
                    child.setTag(TAG_KEY_ROW_STYLE_SIG, null)
                } else if (isConvList && styleNestedMultiDeviceBannerIfPresent(child, scheme, isNight, dp)) {

                    child.setTag(TAG_KEY_ROW_STYLE_SIG, null)
                } else if (isConvList && (child.javaClass.name.endsWith("ConversationFolderItemView") ||
                        child.background is ConversationGlassCardDrawable ||
                        (hasNonEmptyTextView(child) && hasChildImageView(child) &&
                            (child.height == 0 || child.height in (46 * dp).toInt()..(155 * dp).toInt())))
                ) {
                    val slot = firstVisPos + i
                    val rowSig = computeFastRowFingerprint(child, themeSig, slot)
                    val bgCard = child.background as? ConversationGlassCardDrawable
                    val cardMissingOrStale = bgCard == null || (scheme != null && bgCard.isDarkCardMode() != isDarkCardTheme())
                    if (cardMissingOrStale || child.getTag(TAG_KEY_ROW_STYLE_SIG) != rowSig) {
                        styleConversationCardRow(child, isNight, dp, convLocBuf, scheme)
                        child.setTag(TAG_KEY_ROW_STYLE_SIG, computeFastRowFingerprint(child, themeSig, slot))
                    }
                } else if (isContactsList && scheme != null) {
                    val hasLeakedShortcutChild = child is LinearLayout &&
                        child.findViewWithTag<View>(TAG_CONTACTS_SHORTCUT_BAR) != null &&
                        hasVisibleNativeShortcutChild(child)
                    val hasNestedDoubleCard = child.background is MaterialListCardDrawable &&
                        (child as? ViewGroup)?.let { vg ->
                            (0 until vg.childCount).any { vg.getChildAt(it)?.background is MaterialListCardDrawable }
                        } == true
                    val rowSig = computeFastRowFingerprint(child, themeSig, i)
                    if (hasLeakedShortcutChild || hasNestedDoubleCard || child.getTag(TAG_KEY_ROW_STYLE_SIG) != rowSig) {
                        styleContactsM3Row(child, scheme, isNight, dp)
                        child.setTag(TAG_KEY_ROW_STYLE_SIG, computeFastRowFingerprint(child, themeSig, i))
                    }
                } else if (isDiscoverOrMeList && scheme != null) {
                    if (TabPurifyEngine.isRowCollapsed(child)) {
                        restoreMaterialCardIfNeeded(child)
                        child.background = null
                        child.setTag(TAG_KEY_ROW_STYLE_SIG, null)
                        continue
                    }
                    val rowSig = computeFastRowFingerprint(child, themeSig, i)
                    if (child.getTag(TAG_KEY_ROW_STYLE_SIG) != rowSig) {
                        styleDiscoverMeM3Row(child, scheme, isNight, dp)
                        child.setTag(TAG_KEY_ROW_STYLE_SIG, computeFastRowFingerprint(child, themeSig, i))
                    }
                } else if (isMallIndexList) {
                    val rowSig = computeFastRowFingerprint(child, themeSig, i)
                    if (child.getTag(TAG_KEY_ROW_STYLE_SIG) != rowSig) {
                        styleMallIndexListRow(child, dp)
                        child.setTag(TAG_KEY_ROW_STYLE_SIG, computeFastRowFingerprint(child, themeSig, i))
                    }
                } else if (isMomentsTimeline &&
                    com.example.dx.feature.sns.SnsNoAdFeature.collapseAdTimelineViewIfNeeded(child)
                ) {

                } else if (isMomentsTimeline &&
                    com.example.dx.feature.sns.MomentsCardEngine.styleMomentsListChild(child, isNight, dp, scheme)
                ) {

                } else {
                    val rowSig = computeFastRowFingerprint(child, themeSig, i)
                    if (child.getTag(TAG_KEY_ROW_STYLE_SIG) != rowSig) {
                        restoreMaterialCardIfNeeded(child)
                        clearRowSubtree(child, isNight, dp, depth = 0)
                        child.setTag(TAG_KEY_ROW_STYLE_SIG, computeFastRowFingerprint(child, themeSig, i))
                    }
                }
                if (privacyEligible) {
                    PrivacyBlurEngine.applyToRowIfActive(child, dp)
                }
            }
        }

        private fun styleMallIndexListRow(child: View, dp: Float) {

            restoreMaterialCardIfNeeded(child)
            if (child is ViewGroup && child.childCount >= 2) {
                val topGap = child.getChildAt(0)
                if (topGap != null && topGap.javaClass == View::class.java &&
                    topGap.height in 1..(14 * dp).toInt() &&
                    isNeutralDrawable(topGap.background, allowComplex = true)
                ) {
                    setSentinelBg(topGap, Color.TRANSPARENT)
                }
            }
        }

        private fun isMultiDeviceBannerRow(row: View, dp: Float): Boolean {
            val h = row.height
            if (h > (84 * dp).toInt() || row !is ViewGroup) return false
            val cn = row.javaClass.name
            if (cn.endsWith("ConversationFolderItemView")) return false
            if (cn.contains("MultiDevice", ignoreCase = true) ||
                cn.contains("NetWarn", ignoreCase = true) ||
                cn.contains("OnlineStatus", ignoreCase = true) ||
                cn.contains("Banner", ignoreCase = true)
            ) {
                return true
            }
            if (h <= 0) return false
            fun scanText(v: View, depth: Int): Boolean {
                if (depth > 5) return false
                if (v is TextView) {
                    val t = v.text?.toString().orEmpty()
                    if (t.contains("已登录") || t.contains("Windows") || t.contains("Mac") || t.contains("iPad") || t.contains("平板") || t.contains("电脑")) {
                        return true
                    }
                } else if (v.javaClass.name.endsWith("NoMeasuredTextView")) {
                    val t = try { v.javaClass.getMethod("getText").invoke(v)?.toString().orEmpty() } catch (_: Throwable) { "" }
                    if (t.contains("已登录") || t.contains("Windows") || t.contains("Mac") || t.contains("iPad") || t.contains("平板") || t.contains("电脑")) {
                        return true
                    }
                } else if (v is ViewGroup) {
                    for (i in 0 until v.childCount) {
                        val c = v.getChildAt(i) ?: continue
                        if (scanText(c, depth + 1)) return true
                    }
                }
                return false
            }
            return scanText(row, 0)
        }

        private fun styleNestedMultiDeviceBannerIfPresent(
            wrapper: View,
            scheme: MaterialMonetScheme?,
            isNight: Boolean,
            dp: Float
        ): Boolean {
            if (wrapper !is ViewGroup) return false
            val wName = wrapper.javaClass.name
            if (wName.endsWith("ConversationFolderItemView") || wName.endsWith("TaskBarContainer")) return false
            var styledAny = false
            for (i in 0 until min(wrapper.childCount, 8)) {
                val sub = wrapper.getChildAt(i) ?: continue
                if (sub.visibility == View.VISIBLE && isMultiDeviceBannerRow(sub, dp)) {
                    if (scheme != null) {
                        applyMaterialListCard(
                            sub, scheme, isNight, dp,
                            extraLeftPct = 0.032f, extraRightPct = 0.032f,
                            padYDp = 3f, radiusDp = cachedGlobalCardRadiusDp.toFloat(),
                            tintChevronColor = scheme.onSurfaceVariant
                        )
                    } else {
                        clearRowSubtree(sub, isNight, dp, depth = 0)
                    }
                    styledAny = true
                }
            }
            if (styledAny) {
                setSentinelBg(wrapper, Color.TRANSPARENT)
            }
            return styledAny
        }

        private fun restoreMaterialCardIfNeeded(row: View) {
            if (row.background is MaterialListCardDrawable) {
                setSentinelBg(row, Color.TRANSPARENT)
                val origPad = row.getTag(TAG_KEY_ORIG_PADDING) as? IntArray
                if (origPad != null && origPad.size == 4) {
                    row.setPadding(origPad[0], origPad[1], origPad[2], origPad[3])
                }
            }
        }

        private fun stripNestedMaterialCards(v: View, depth: Int = 0) {
            if (depth > 4) return
            if (depth > 0) {
                restoreMaterialCardIfNeeded(v)
            }
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i) ?: continue
                    stripNestedMaterialCards(c, depth + 1)
                }
            }
        }

        private fun styleContactsM3Row(row: View, scheme: MaterialMonetScheme, isNight: Boolean, dp: Float) {
            if (row.visibility != View.VISIBLE || row.height <= 0) return
            val h = row.height
            val w = row.width

            if (row is LinearLayout && isContactsShortcutHeader(row)) {
                restoreMaterialCardIfNeeded(row)
                stripNestedMaterialCards(row)
                setSentinelBg(row, Color.TRANSPARENT)
                transformContactsShortcutHeader(row, scheme, dp)
                return
            }

            if (row is ViewGroup && row.childCount == 2) {
                val c0 = row.getChildAt(0)
                val c1 = row.getChildAt(1)
                val c0IsHeader = c0 != null && !hasChildImageView(c0) &&
                    (c0.visibility != View.VISIBLE || c0.height in 0..(48 * dp).toInt())
                val c1IsContact = c1 != null && c1.visibility == View.VISIBLE &&
                    c1.height in (40 * dp).toInt()..(115 * dp).toInt() && hasChildImageView(c1)
                if (c0IsHeader && c1IsContact) {
                    restoreMaterialCardIfNeeded(row)
                    setSentinelBg(row, Color.TRANSPARENT)
                    restoreMaterialCardIfNeeded(c0!!)
                    stripNestedMaterialCards(c0)
                    if (c0.visibility == View.VISIBLE && c0.height > 0) {
                        clearRowSubtree(c0, isNight, dp, depth = 0)
                        if (w > 0) {
                            val origPad = (c0.getTag(TAG_KEY_ORIG_PADDING) as? IntArray) ?: intArrayOf(
                                c0.paddingLeft, c0.paddingTop, c0.paddingRight, c0.paddingBottom
                            ).also {
                                c0.setTag(TAG_KEY_ORIG_PADDING, it)
                                modifiedViews.add(c0)
                            }
                            val wantL = origPad[0] + (w * 0.032f).toInt()
                            if (c0.paddingLeft != wantL) {
                                c0.setPadding(wantL, origPad[1], origPad[2], origPad[3])
                            }
                        }
                        recolorHeaderAccentText(c0, scheme.primary, bold = true)
                    }
                    stripNestedMaterialCards(c1!!)
                    applyMaterialListCard(c1, scheme, isNight, dp, extraLeftPct = 0.022f, extraRightPct = 0.045f, padYDp = 3f, radiusDp = cachedGlobalCardRadiusDp.toFloat(), clipAvatars = true)
                    return
                }
            }

            if (h in 1 until (42 * dp).toInt() && !hasChildImageView(row)) {
                restoreMaterialCardIfNeeded(row)
                stripNestedMaterialCards(row)
                clearRowSubtree(row, isNight, dp, depth = 0)
                recolorHeaderAccentText(row, scheme.primary, bold = true)
                return
            }

            if (h in (42 * dp).toInt()..(115 * dp).toInt() && hasChildImageView(row)) {
                stripNestedMaterialCards(row)
                applyMaterialListCard(row, scheme, isNight, dp, extraLeftPct = 0.022f, extraRightPct = 0.045f, padYDp = 3f, radiusDp = cachedGlobalCardRadiusDp.toFloat(), clipAvatars = true)
                return
            }

            restoreMaterialCardIfNeeded(row)
            stripNestedMaterialCards(row)
            clearRowSubtree(row, isNight, dp, depth = 0)
        }

        private fun hasVisibleNativeShortcutChild(headerRoot: LinearLayout): Boolean {
            for (j in 0 until headerRoot.childCount) {
                val sub = headerRoot.getChildAt(j) ?: continue
                if (sub is ContactsShortcutBarView) continue
                if (sub.visibility != View.GONE || sub.height > 0) return true
            }
            return false
        }

        private fun isContactsShortcutHeader(container: LinearLayout): Boolean {
            if (container.findViewWithTag<View>(TAG_CONTACTS_SHORTCUT_BAR) != null) return true
            if (container.childCount < 3) return false
            var hits = 0
            for (i in 0 until container.childCount) {
                val child = container.getChildAt(i) ?: continue
                val texts = collectTextsInSubtree(child, maxDepth = 6)
                for (t in texts) {
                    if (t == "新的朋友" || t == "New Friends" ||
                        t == "群聊" || t == "Group Chats" ||
                        t == "公众号" || t == "Official Accounts" ||
                        t == "仅聊天的朋友" || t == "Chats Only" ||
                        t == "标签" || t == "Tags"
                    ) {
                        hits++
                        break
                    }
                }
                if (hits >= 2) return true
            }
            return false
        }

        private fun collectTextsInSubtree(v: View, maxDepth: Int, depth: Int = 0, out: MutableList<String> = ArrayList()): List<String> {
            if (depth > maxDepth) return out
            if (v is TextView) {
                val t = v.text?.toString()?.trim()
                if (!t.isNullOrEmpty()) out.add(t)
            } else if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i) ?: continue
                    collectTextsInSubtree(c, maxDepth, depth + 1, out)
                }
            }
            return out
        }

        private fun findFirstClickableTarget(v: View, maxDepth: Int = 6, depth: Int = 0): View? {
            if (depth > maxDepth) return null
            if (v.isClickable && v !is TextView) return v
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i) ?: continue
                    val found = findFirstClickableTarget(c, maxDepth, depth + 1)
                    if (found != null) return found
                }
            }
            return if (v.isClickable) v else null
        }

        private fun extractContactsRowBadge(row: View, primaryTitle: String): Pair<String?, Boolean> {
            var countText: String? = null
            var hasDot = false
            fun walk(node: View, d: Int) {
                if (d > 6) return
                if (node is TextView && node.visibility == View.VISIBLE) {
                    val t = node.text?.toString()?.trim().orEmpty()
                    if (t.isNotEmpty() && t != primaryTitle) {
                        if (t.all { it.isDigit() || it == '+' } && t.length <= 4) {
                            countText = t
                        } else if (node.width in 1..40 && node.height in 1..40) {
                            hasDot = true
                        }
                    }
                }
                if (node is ViewGroup) {
                    for (i in 0 until node.childCount) {
                        val c = node.getChildAt(i) ?: continue
                        walk(c, d + 1)
                    }
                }
            }
            walk(row, 0)
            return countText to hasDot
        }

        private fun triggerNativeContactsShortcut(target: View?, kind: ContactsShortcutKind, ctx: Context) {
            if (target != null && target.isAttachedToWindow) {
                if (fireHiddenClick(target)) return
            }
            val act = unwrapActivity(ctx) ?: return
            when (kind) {
                ContactsShortcutKind.NEW_FRIENDS ->
                    WeChatRealDataProvider.startWeChatPluginActivity(act, "subapp", ".ui.friend.FMessageConversationUI")
                ContactsShortcutKind.CHAT_ONLY ->
                    WeChatRealDataProvider.startWeChatActivity(act, "com.tencent.mm.ui.contact.OnlyChatContactMgrUI")
                ContactsShortcutKind.GROUP_CHAT ->
                    WeChatRealDataProvider.startWeChatActivity(act, "com.tencent.mm.ui.contact.ChatroomContactUI")
                ContactsShortcutKind.TAGS ->
                    WeChatRealDataProvider.startWeChatPluginActivity(act, "label", ".ui.ContactLabelManagerUI")
                ContactsShortcutKind.OFFICIAL_ACCOUNTS, ContactsShortcutKind.SERVICE_ACCOUNTS ->
                    WeChatRealDataProvider.startWeChatActivity(act, "com.tencent.mm.plugin.brandservice.ui.BrandServiceIndexUI")
                ContactsShortcutKind.ENTERPRISE ->
                    WeChatRealDataProvider.startWeChatActivity(act, "com.tencent.mm.ui.contact.OpenIMAddressUI")
                ContactsShortcutKind.MORE -> Unit
            }
        }

        private fun transformContactsShortcutHeader(headerRoot: LinearLayout, scheme: MaterialMonetScheme, dp: Float) {
            val nativeTargets = HashMap<ContactsShortcutKind, WeakReference<View>>()
            var newFriendsBadge: Pair<String?, Boolean> = null to false

            for (i in 0 until headerRoot.childCount) {
                val sub = headerRoot.getChildAt(i) ?: continue
                if (sub is ContactsShortcutBarView) continue

                val texts = collectTextsInSubtree(sub, maxDepth = 7)
                val joined = texts.joinToString("|")
                val matchedKind: ContactsShortcutKind? = when {
                    texts.any { it == "新的朋友" || it == "New Friends" } -> ContactsShortcutKind.NEW_FRIENDS
                    texts.any { it == "仅聊天的朋友" || it == "Chats Only" } -> ContactsShortcutKind.CHAT_ONLY
                    texts.any { it == "群聊" || it == "Group Chats" } -> ContactsShortcutKind.GROUP_CHAT
                    texts.any { it == "标签" || it == "Tags" } -> ContactsShortcutKind.TAGS
                    texts.any { it == "公众号" || it == "Official Accounts" } -> ContactsShortcutKind.OFFICIAL_ACCOUNTS
                    texts.any { it == "服务号" || it == "Service Accounts" } -> ContactsShortcutKind.SERVICE_ACCOUNTS
                    joined.contains("企业") || joined.contains("WeCom", ignoreCase = true) || joined.contains("Enterprise", ignoreCase = true) ->
                        ContactsShortcutKind.ENTERPRISE
                    else -> null
                }

                if (matchedKind != null) {
                    val clickable = findFirstClickableTarget(sub) ?: sub
                    if (nativeTargets[matchedKind] == null) {
                        nativeTargets[matchedKind] = WeakReference(clickable)
                    }
                    if (matchedKind == ContactsShortcutKind.NEW_FRIENDS) {
                        newFriendsBadge = extractContactsRowBadge(sub, "新的朋友")
                    }
                }

                if (sub.getTag(TAG_KEY_ORIG_VIS) == null) {
                    sub.setTag(TAG_KEY_ORIG_VIS, sub.visibility)
                    modifiedViews.add(sub)
                }
                if (sub.visibility != View.GONE) {
                    sub.visibility = View.GONE
                }
                if (sub.visibility != View.GONE || sub.height > 0) {
                    val lp = sub.layoutParams
                    if (lp != null && lp.height != 0) {
                        lp.height = 0
                        sub.layoutParams = lp
                    }
                    if (sub.alpha != 0f) sub.alpha = 0f
                    if (sub is ViewGroup) {
                        for (k in 0 until sub.childCount) {
                            val inner = sub.getChildAt(k) ?: continue
                            if (inner.visibility != View.GONE) {
                                inner.visibility = View.GONE
                            }
                        }
                    }
                }
            }

            var bar = headerRoot.findViewWithTag<ContactsShortcutBarView>(TAG_CONTACTS_SHORTCUT_BAR)
            if (bar == null) {
                bar = ContactsShortcutBarView(headerRoot.context).apply {
                    tag = TAG_CONTACTS_SHORTCUT_BAR
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                headerRoot.addView(bar, 0)
            }

            val ctxRef = WeakReference(headerRoot.context)
            fun makeAction(kind: ContactsShortcutKind, customLabel: String = kind.defaultLabel): ContactsShortcutAction {
                val targetRef = nativeTargets[kind]
                val badge = if (kind == ContactsShortcutKind.NEW_FRIENDS) newFriendsBadge else (null to false)
                return ContactsShortcutAction(
                    kind = kind,
                    label = customLabel,
                    badgeText = badge.first,
                    hasRedDot = badge.second,
                    onClick = {
                        val c = ctxRef.get() ?: return@ContactsShortcutAction
                        triggerNativeContactsShortcut(targetRef?.get(), kind, c)
                    }
                )
            }

            val moreEntries = listOf(
                makeAction(ContactsShortcutKind.NEW_FRIENDS, "新的朋友"),
                makeAction(ContactsShortcutKind.CHAT_ONLY, "仅聊天的朋友"),
                makeAction(ContactsShortcutKind.GROUP_CHAT, "群聊"),
                makeAction(ContactsShortcutKind.TAGS, "标签"),
                makeAction(ContactsShortcutKind.OFFICIAL_ACCOUNTS, "公众号"),
                makeAction(ContactsShortcutKind.SERVICE_ACCOUNTS, "服务号"),
                makeAction(ContactsShortcutKind.ENTERPRISE, "企业用户")
            )

            val topFour = listOf(
                makeAction(ContactsShortcutKind.NEW_FRIENDS, "新的朋友"),
                makeAction(ContactsShortcutKind.GROUP_CHAT, "群聊"),
                makeAction(ContactsShortcutKind.OFFICIAL_ACCOUNTS, "公众号"),
                ContactsShortcutAction(
                    kind = ContactsShortcutKind.MORE,
                    label = "更多",
                    onClick = {
                        val c = ctxRef.get() ?: return@ContactsShortcutAction
                        val act = unwrapActivity(c) ?: return@ContactsShortcutAction
                        ContactsMoreOverlay.show(act, resolveMonetScheme(act), moreEntries)
                    }
                )
            )

            bar.update(scheme, topFour)
        }

        private fun styleContactsCompositeBlock(vg: ViewGroup, scheme: MaterialMonetScheme, isNight: Boolean, dp: Float) {
            val inner = if (vg.childCount == 1 && vg.getChildAt(0) is ViewGroup) vg.getChildAt(0) as ViewGroup else vg
            setSentinelBg(inner, Color.TRANSPARENT)
            for (i in 0 until inner.childCount) {
                val c = inner.getChildAt(i) ?: continue
                if (c is TextView && !c.text.isNullOrBlank()) {
                    setSentinelBg(c, Color.TRANSPARENT)
                    val w = inner.width
                    if (w > 0) {
                        val origPad = (c.getTag(TAG_KEY_ORIG_PADDING) as? IntArray) ?: intArrayOf(
                            c.paddingLeft, c.paddingTop, c.paddingRight, c.paddingBottom
                        ).also {
                            c.setTag(TAG_KEY_ORIG_PADDING, it)
                            modifiedViews.add(c)
                        }
                        val wantL = origPad[0] + (w * 0.045f).toInt()
                        if (c.paddingLeft != wantL) {
                            c.setPadding(wantL, origPad[1], origPad[2], origPad[3])
                        }
                    }
                    recolorHeaderAccentText(c, scheme.primary, bold = true)
                } else if (c.height in (42 * dp).toInt()..(80 * dp).toInt() && hasChildImageView(c)) {
                    applyMaterialListCard(c, scheme, isNight, dp, extraLeftPct = 0.022f, extraRightPct = 0.045f, padYDp = 3f, radiusDp = cachedGlobalCardRadiusDp.toFloat(), clipAvatars = true)
                } else {
                    clearRowSubtree(c, isNight, dp, depth = 0)
                }
            }
        }

        private fun applyConversationBannerTopMargin(convList: ViewGroup, bannerH: Int, dp: Float) {
            val lp = convList.layoutParams as? ViewGroup.MarginLayoutParams ?: return
            val origTop = (convList.getTag(TAG_KEY_ORIG_TOP_MARGIN) as? Int) ?: lp.topMargin.also {
                convList.setTag(TAG_KEY_ORIG_TOP_MARGIN, it)
                modifiedViews.add(convList)
            }
            val statusBarH = cachedStatusBarHeightPx.takeIf { it > 0 } ?: run {
                val res = convList.resources
                val sbId = res.getIdentifier("status_bar_height", "dimen", "android")
                (if (sbId > 0) res.getDimensionPixelSize(sbId) else (36f * dp).toInt()).also {
                    cachedStatusBarHeightPx = it
                }
            }

            val restingNativeHeaderPx = statusBarH + (48f * dp).toInt()
            val wantMargin = origTop + (bannerH - restingNativeHeaderPx + (4f * dp).toInt()).coerceAtLeast(0)
            if (lp.topMargin != wantMargin) {
                lp.topMargin = wantMargin
                convList.layoutParams = lp
            }
        }

        private fun applyConversationBannerClip(convList: ViewGroup, bannerH: Int, bannerVisible: Boolean) {

            if (MinusOneDrawerOverlay.isShowingOrAnimating(convList.rootView as? ViewGroup)) {
                return
            }

            val isCapsuleBanner = lastConfig?.getBannerStyle() == DxConfig.BANNER_STYLE_CAPSULE
            if (!bannerVisible || isCapsuleBanner || convList.width <= 0 || convList.height <= 0) {
                if (convList.clipBounds != null) {
                    convList.clipBounds = null
                }
                return
            }
            convList.getLocationInWindow(clipLocBuf)
            val clipTop = (bannerH - clipLocBuf[1]).coerceIn(0, convList.height)
            val cur = convList.clipBounds
            if (cur == null || cur.left != 0 || cur.top != clipTop || cur.right != convList.width || cur.bottom != convList.height) {
                convList.clipBounds = Rect(0, clipTop, convList.width, convList.height)
            }
        }

        private fun capturePcBannerIconFromConvList(convList: ViewGroup, dp: Float) {
            for (i in 0 until min(convList.childCount, 10)) {
                val c = convList.getChildAt(i) as? ViewGroup ?: continue
                if (c.visibility != View.VISIBLE || c.height !in (36 * dp).toInt()..(70 * dp).toInt()) continue
                var hasPcText = false
                var iconDrawable: Drawable? = null
                fun walk(v: View, d: Int) {
                    if (d > 5) return
                    if (v is TextView) {
                        val t = v.text?.toString().orEmpty()
                        if (t.contains("Windows") || t.contains("Mac") || t.contains("电脑") || t.contains("iPad") || t.contains("已登录")) {
                            hasPcText = true
                        }
                    } else if (v is ImageView && v.drawable != null && iconDrawable == null) {
                        iconDrawable = v.drawable
                    } else if (v is ViewGroup) {
                        for (j in 0 until v.childCount) {
                            v.getChildAt(j)?.let { walk(it, d + 1) }
                        }
                    }
                }
                walk(c, 0)
                if (hasPcText && iconDrawable != null) {
                    WeChatRealDataProvider.capturePcLoginIcon(iconDrawable)
                    return
                }
            }
        }

        private fun isMeTabPullDownList(listVg: ViewGroup, dp: Float): Boolean {
            if (listVg.childCount == 0) return false
            val first = listVg.getChildAt(0) ?: return false
            return TabPurifyEngine.isMeProfileHeader(first, dp)
        }

        private fun captureProfileFromMeHeader(header: View, dp: Float) {
            var nick: String? = null
            var avatarDrawable: Drawable? = null
            fun walk(v: View, d: Int) {
                if (d > 7) return
                if (avatarDrawable == null && v is ImageView && !v.javaClass.name.endsWith("WeImageView") &&
                    v.width in (50 * dp).toInt()..(90 * dp).toInt() && kotlin.math.abs(v.width - v.height) <= (6 * dp).toInt()
                ) {
                    avatarDrawable = v.drawable
                    applyUnifiedAvatarClip(v)
                } else if (nick == null && v.javaClass.name.endsWith("NoMeasuredTextView")) {
                    try {
                        val m = v.javaClass.getMethod("getText")
                        val t = (m.invoke(v) as? CharSequence)?.toString()?.trim()
                        if (!t.isNullOrEmpty() && !t.startsWith("ID:") && !t.startsWith("微信号")) {
                            nick = t
                        }
                    } catch (_: Throwable) {
                    }
                }
                if (v is ViewGroup) {
                    for (i in 0 until v.childCount) {
                        val c = v.getChildAt(i) ?: continue
                        walk(c, d + 1)
                    }
                }
            }
            walk(header, 0)
            WeChatRealDataProvider.updateFromMeTab(nick, avatarDrawable)
        }

        private fun styleDiscoverMeM3Row(row: View, scheme: MaterialMonetScheme, isNight: Boolean, dp: Float) {
            val h = row.height
            if (TabPurifyEngine.isMeProfileHeader(row, dp)) {
                captureProfileFromMeHeader(row, dp)
                restoreMaterialCardIfNeeded(row)
                clearRowSubtree(row, isNight, dp, depth = 0)
                return
            }

            val actName = unwrapActivity(row.context)?.javaClass?.simpleName.orEmpty()
            val screenW = row.resources.displayMetrics.widthPixels
            val isNarrowGridCell = row.width in 1 until (screenW * 0.72f).toInt()
            val isMallOrWallet = actName.contains("MallIndex") || actName.contains("Wallet")
            if (h in (42 * dp).toInt()..(96 * dp).toInt() && hasNonEmptyTextView(row) && !isNarrowGridCell && !isMallOrWallet) {
                applyMaterialListCard(row, scheme, isNight, dp, extraLeftPct = 0.022f, extraRightPct = 0.022f, padYDp = 3.5f, radiusDp = cachedGlobalCardRadiusDp.toFloat(), tintChevronColor = scheme.onSurfaceVariant, clipRightAvatar = true)
                return
            }
            restoreMaterialCardIfNeeded(row)
            clearRowSubtree(row, isNight, dp, depth = 0)
        }

        private fun applyMaterialListCard(
            row: View,
            scheme: MaterialMonetScheme,
            isNight: Boolean,
            dp: Float,
            extraLeftPct: Float,
            extraRightPct: Float,
            padYDp: Float,
            radiusDp: Float,
            tintChevronColor: Int? = null,
            clipAvatars: Boolean = false,
            clipRightAvatar: Boolean = false
        ) {
            stripNestedMaterialCards(row)
            val uiScale = cachedUiScaleFactor.coerceIn(0.82f, 1.20f)
            val effRadiusDp = (radiusDp * uiScale).coerceIn(0f, 36f)
            val effPadYDp = (padYDp * uiScale).coerceIn(1.5f, 8f)
            val sideMarginRatio = (cachedChatCardMarginXPct.coerceIn(0, 18) / 100f).coerceIn(0f, 0.14f)
            val cur = row.background
            if (cur is MaterialListCardDrawable) {
                if (cur.updateColor(scheme.cardSurface, effRadiusDp, sideMarginRatio)) row.invalidate()
            } else {
                if (row.getTag(TAG_KEY_ORIG_BG) == null) {
                    row.setTag(TAG_KEY_ORIG_BG, cur ?: NullBgSentinel)
                    modifiedViews.add(row)
                }
                row.background = MaterialListCardDrawable(scheme.cardSurface, dp, sideMarginRatio, effPadYDp, effRadiusDp)
            }
            val origPad = (row.getTag(TAG_KEY_ORIG_PADDING) as? IntArray) ?: intArrayOf(
                row.paddingLeft, row.paddingTop, row.paddingRight, row.paddingBottom
            ).also {
                row.setTag(TAG_KEY_ORIG_PADDING, it)
                modifiedViews.add(row)
            }
            val rowW = if (row.width > 0) row.width else row.resources.displayMetrics.widthPixels
            if (rowW > 0) {

                val cardInsetPx = (rowW * sideMarginRatio).toInt()
                val insetPadPx = (14f * dp * uiScale).toInt().coerceIn((10f * dp).toInt(), (20f * dp).toInt())
                val minInsetL = cardInsetPx + insetPadPx
                val minInsetR = cardInsetPx + insetPadPx
                val wantL = max(origPad[0] + max(cardInsetPx, (rowW * extraLeftPct).toInt()), minInsetL)
                val wantR = max(origPad[2] + max(cardInsetPx, (rowW * extraRightPct).toInt()), minInsetR)
                if (row.paddingLeft != wantL || row.paddingRight != wantR) {
                    row.setPadding(wantL, origPad[1], wantR, origPad[3])
                }
            }
            val avHalo = if (clipAvatars) {
                if (scheme.isDark) scheme.primary else scheme.outlineVariant
            } else {
                null
            }
            if (row is ViewGroup) {
                for (i in 0 until row.childCount) {
                    val c = row.getChildAt(i) ?: continue
                    clearConversationCardInner(
                        c, isNight, dp, depth = 0,
                        tintChevronColor = tintChevronColor,
                        avatarHaloColor = avHalo,
                        clipRightAvatar = clipRightAvatar,
                        rowRoot = row
                    )
                }
            }
        }

        private fun recolorHeaderAccentText(v: View, accentColor: Int, bold: Boolean = false, depth: Int = 0) {
            if (depth > 5) return
            if (v is TextView && !v.text.isNullOrBlank()) {
                saveOriginalTextColorOnce(v, v.currentTextColor)
                if (v.currentTextColor != accentColor) {
                    v.setTextColor(accentColor)
                }
                if (bold && v.typeface?.isBold != true) {
                    v.setTypeface(v.typeface, Typeface.BOLD)
                }
                return
            }
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i) ?: continue
                    recolorHeaderAccentText(c, accentColor, bold, depth + 1)
                }
            }
        }

        private val convFlagFieldMap = java.util.concurrent.ConcurrentHashMap<Class<*>, java.util.Optional<Field>>()
        private val convBoolTopFieldMap = java.util.concurrent.ConcurrentHashMap<Class<*>, java.util.Optional<Field>>()

        private fun findFieldFlag(cls: Class<*>): Field? {
            convFlagFieldMap[cls]?.let { return it.orElse(null) }
            var cur: Class<*>? = cls
            while (cur != null && cur != Any::class.java) {
                try {
                    val f = cur.getDeclaredField("field_flag")
                    f.isAccessible = true
                    convFlagFieldMap[cls] = java.util.Optional.of(f)
                    return f
                } catch (_: NoSuchFieldException) {
                    cur = cur.superclass
                }
            }
            convFlagFieldMap[cls] = java.util.Optional.empty()
            return null
        }

        private fun findPinnedBoolField(cls: Class<*>): Field? {
            convBoolTopFieldMap[cls]?.let { return it.orElse(null) }
            var cur: Class<*>? = cls
            while (cur != null && cur != Any::class.java) {
                for (name in arrayOf("isPlacedTop", "placedTop", "isTop", "field_isPlacedTop")) {
                    try {
                        val f = cur.getDeclaredField(name)
                        if (f.type == Boolean::class.javaPrimitiveType || f.type == Boolean::class.javaObjectType) {
                            f.isAccessible = true
                            convBoolTopFieldMap[cls] = java.util.Optional.of(f)
                            return f
                        }
                    } catch (_: NoSuchFieldException) {
                    }
                }
                cur = cur.superclass
            }
            convBoolTopFieldMap[cls] = java.util.Optional.empty()
            return null
        }

        private fun extractPinnedFromObject(obj: Any?, depth: Int): Boolean? {
            if (obj == null || depth > 2) return null
            val cls = obj.javaClass
            val cn = cls.name
            if (cn.startsWith("android.") || cn.startsWith("java.") || cn.startsWith("kotlin.")) return null

            val directField = findFieldFlag(cls)
            if (directField != null) {
                val flag = (directField.get(obj) as? Number)?.toLong() ?: 0L
                return (flag and (1L shl 62)) != 0L
            }
            val boolField = findPinnedBoolField(cls)
            if (boolField != null) {
                return (boolField.get(obj) as? Boolean) == true
            }

            if (depth < 2) {
                var cur: Class<*>? = cls
                while (cur != null && cur != Any::class.java && !cur.name.startsWith("android.") && !cur.name.startsWith("java.")) {
                    for (f in cur.declaredFields) {
                        if (Modifier.isStatic(f.modifiers) || f.type.isPrimitive) continue
                        val ft = f.type.name
                        if (ft.startsWith("android.") || ft.startsWith("java.") || ft.startsWith("kotlin.")) continue
                        try {
                            f.isAccessible = true
                            val sub = f.get(obj) ?: continue
                            val res = extractPinnedFromObject(sub, depth + 1)
                            if (res != null) return res
                        } catch (_: Throwable) {
                        }
                    }
                    cur = cur.superclass
                }
            }
            return null
        }

        private fun resolveRecyclerAdapterItem(rv: ViewGroup, row: View): Any? {
            return try {

                for (mName in arrayOf("getChildViewHolder", "findContainingViewHolder")) {
                    try {
                        val vh = rv.javaClass.getMethod(mName, View::class.java).invoke(rv, row)
                        if (vh != null) {
                            extractPinnedFromObject(vh, 0)?.let { return vh }
                        }
                    } catch (_: Throwable) {
                    }
                }

                var pos = -1
                for (mName in arrayOf("getChildAdapterPosition", "getChildLayoutPosition", "getChildPosition")) {
                    try {
                        val p = (rv.javaClass.getMethod(mName, View::class.java).invoke(rv, row) as? Int) ?: -1
                        if (p >= 0) {
                            pos = p
                            break
                        }
                    } catch (_: Throwable) {
                    }
                }
                if (pos < 0) return null
                val adapter = try {
                    rv.javaClass.getMethod("getAdapter").invoke(rv)
                } catch (_: Throwable) {
                    null
                } ?: return null
                for (mName in arrayOf("getItem", "getItemData", "getData")) {
                    try {
                        val m = adapter.javaClass.getMethod(mName, Int::class.javaPrimitiveType)
                        m.invoke(adapter, pos)?.let { return it }
                    } catch (_: Throwable) {
                    }
                }

                var cur: Class<*>? = adapter.javaClass
                while (cur != null && cur != Any::class.java && !cur.name.startsWith("androidx.")) {
                    for (f in cur.declaredFields) {
                        if (Modifier.isStatic(f.modifiers)) continue
                        if (List::class.java.isAssignableFrom(f.type)) {
                            f.isAccessible = true
                            val list = f.get(adapter) as? List<*> ?: continue
                            if (pos in list.indices) {
                                list[pos]?.let { return it }
                            }
                        }
                    }
                    cur = cur.superclass
                }
                null
            } catch (_: Throwable) {
                null
            }
        }

        private fun isConversationRowPinned(row: View): Boolean {
            return try {

                val parent = row.parent
                if (parent is ListView) {
                    val pos = parent.getPositionForView(row)
                    if (pos >= 0) {
                        val adapter = parent.adapter
                        if (adapter != null) {
                            val directItem = try { adapter.getItem(pos) } catch (_: Throwable) { null }
                            extractPinnedFromObject(directItem, 0)?.let { return it }
                            val hdrCnt = parent.headerViewsCount
                            if (hdrCnt > 0 && pos >= hdrCnt) {
                                val adjItem = try { adapter.getItem(pos - hdrCnt) } catch (_: Throwable) { null }
                                extractPinnedFromObject(adjItem, 0)?.let { return it }
                            }
                        }
                    }
                }

                if (parent is ViewGroup && parent.javaClass.name.contains("RecyclerView")) {
                    val rvItem = resolveRecyclerAdapterItem(parent, row)
                    extractPinnedFromObject(rvItem, 0)?.let { return it }
                }

                extractPinnedFromObject(row.tag, 0)?.let { return it }
                if (row is ViewGroup) {
                    for (i in 0 until min(row.childCount, 3)) {
                        extractPinnedFromObject(row.getChildAt(i)?.tag, 0)?.let { return it }
                    }
                }
                false
            } catch (_: Throwable) {
                false
            }
        }

        private fun hasBottomRightMuteIcon(row: View, dp: Float): Boolean {
            if (row !is ViewGroup || row.width <= 0 || row.height <= 0) return false
            val rowLoc = IntArray(2)
            row.getLocationInWindow(rowLoc)
            val childLoc = IntArray(2)
            val minX = rowLoc[0] + (row.width * 0.72f).toInt()
            val minY = rowLoc[1] + (row.height * 0.45f).toInt()
            val minW = (8f * dp).toInt()
            val maxW = (28f * dp).toInt()
            fun scan(v: View, depth: Int): Boolean {
                if (depth > 6 || v.visibility != View.VISIBLE) return false
                if (v is ImageView && v.drawable != null && v.width in minW..maxW && v.height in minW..maxW) {
                    v.getLocationInWindow(childLoc)
                    if (childLoc[0] >= minX && childLoc[1] >= minY) return true
                }
                if (v is ViewGroup) {
                    for (i in 0 until v.childCount) {
                        val c = v.getChildAt(i) ?: continue
                        if (scan(c, depth + 1)) return true
                    }
                }
                return false
            }
            return scan(row, 0)
        }

        private fun styleConversationCardRow(
            row: View,
            isNight: Boolean,
            dp: Float,
            loc: IntArray,
            preloadedScheme: MaterialMonetScheme? = null
        ) {
            val darkCard = isDarkCardTheme()
            val scheme = preloadedScheme ?: if (darkCard) resolveMonetScheme(row.context) else null
            val cardColor = scheme?.cardSurface ?: 0xFF1E1E1E.toInt()
            val cur = row.background
            val card = if (cur is ConversationGlassCardDrawable) {
                if (cur.updateTheme(isNight, darkCard, cardColor)) row.invalidate()
                cur
            } else {
                if (row.getTag(TAG_KEY_ORIG_BG) == null) {
                    row.setTag(TAG_KEY_ORIG_BG, cur ?: NullBgSentinel)
                    modifiedViews.add(row)
                }
                ConversationGlassCardDrawable(row, isNight, darkCard, dp, cardColor).also { row.background = it }
            }
            val marginXPct = cachedChatCardMarginXPct
            val gapYPct = cachedChatCardGapYPct
            val radiusMode = cachedChatCardRadiusMode
            val starEnabled = cachedPinnedStarEnabled
            if (card.updateLayoutConfig(marginXPct, gapYPct, radiusMode, cachedGlobalCardRadiusDp)) {
                row.invalidate()
            }
            val pinned = starEnabled && isConversationRowPinned(row)
            val hasMute = if (pinned) hasBottomRightMuteIcon(row, dp) else false
            if (card.updatePinnedState(pinned, hasMute)) {
                row.invalidate()
            }

            val origPad = (row.getTag(TAG_KEY_ORIG_PADDING) as? IntArray) ?: intArrayOf(
                row.paddingLeft, row.paddingTop, row.paddingRight, row.paddingBottom
            ).also {
                row.setTag(TAG_KEY_ORIG_PADDING, it)
                modifiedViews.add(row)
            }
            val rowW = row.width
            val uiScale = cachedUiScaleFactor.coerceIn(0.82f, 1.20f)
            val marginRatio = marginXPct / 100f
            val extraL = if (rowW > 0) (rowW * marginRatio * 0.80f).toInt() else 0
            val extraR = if (rowW > 0) (rowW * marginRatio * 0.73f).toInt() else 0
            val extraV = if (rowW > 0) (rowW * (0.003f + gapYPct * 0.0017f) * uiScale).toInt().coerceAtMost((16f * dp).toInt()) else 0
            val wantL = origPad[0] + extraL
            val wantT = origPad[1] + extraV
            val wantR = origPad[2] + extraR
            val wantB = origPad[3] + extraV
            if (row.paddingLeft != wantL || row.paddingTop != wantT || row.paddingRight != wantR || row.paddingBottom != wantB) {
                row.setPadding(wantL, wantT, wantR, wantB)
            }

            if (!darkCard) {
                row.getLocationInWindow(loc)
                if (loc[1] != card.lastWindowY) {
                    row.invalidate()
                }
            }
            val avatarHaloColor = when {
                scheme != null && scheme.isDark -> scheme.primary
                scheme != null -> scheme.outlineVariant
                isNight -> 0xFFD8E4FF.toInt()
                else -> 0xFF1F2937.toInt()
            }
            if (row is ViewGroup) {
                for (i in 0 until row.childCount) {
                    val c = row.getChildAt(i) ?: continue
                    clearConversationCardInner(c, isNight, dp, depth = 0, avatarHaloColor = avatarHaloColor)
                }
            }
        }

        private fun applyCircularBlurredAvatar(iv: ImageView, haloColor: Int) {
            applyUnifiedAvatarClip(iv)
            val isCircular = cachedGlobalAvatarRadiusPct >= 45
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val fg = iv.foreground
                if (isCircular) {
                    if (fg is AvatarInnerEdgeFeatherDrawable) {
                        if (fg.updateColor(haloColor)) iv.invalidate()
                    } else {
                        iv.foreground = AvatarInnerEdgeFeatherDrawable(haloColor)
                    }
                } else if (fg is AvatarInnerEdgeFeatherDrawable) {
                    iv.foreground = null
                }
            }

            val holder = iv.parent as? ViewGroup
            if (holder != null && holder is RelativeLayout) {
                if (holder.clipChildren) holder.clipChildren = false
                val bg = holder.background
                if (bg is AvatarOuterEdgeBlurDrawable) {
                    if (bg.updateColor(haloColor)) holder.invalidate()
                    if (!isCircular) holder.invalidate()
                } else if (isCircular) {
                    if (holder.getTag(TAG_KEY_ORIG_BG) == null) {
                        holder.setTag(TAG_KEY_ORIG_BG, bg ?: NullBgSentinel)
                        modifiedViews.add(holder)
                    }
                    holder.background = AvatarOuterEdgeBlurDrawable(iv, haloColor)
                }
            }
        }

        private fun clearConversationCardInner(
            v: View,
            isNight: Boolean,
            dp: Float,
            depth: Int,
            tintChevronColor: Int? = null,
            avatarHaloColor: Int? = null,
            clipRightAvatar: Boolean = false,
            rowRoot: View? = null
        ) {
            if (depth > 12 || v.visibility != View.VISIBLE) return
            if (v is EditText || v is Button || v is CompoundButton) return
            val clsName = v.javaClass.name
            if (v is ImageView) {

                if (avatarHaloColor != null && !clsName.endsWith("WeImageView") &&
                    v.width in (30 * dp).toInt()..(64 * dp).toInt() &&
                    kotlin.math.abs(v.width - v.height) <= (6 * dp).toInt()
                ) {
                    applyCircularBlurredAvatar(v, avatarHaloColor)
                    return
                }

                if (clipRightAvatar && !clsName.endsWith("WeImageView") && !clsName.endsWith("MMImageView") &&
                    v.drawable != null &&
                    v.width in (24 * dp).toInt()..(48 * dp).toInt() &&
                    kotlin.math.abs(v.width - v.height) <= (5 * dp).toInt()
                ) {
                    val rootW = rowRoot?.width ?: v.resources.displayMetrics.widthPixels
                    var relLeft = v.left
                    var curP = v.parent
                    var hops = 0
                    while (curP is View && curP !== rowRoot && hops++ < 8) {
                        relLeft += curP.left
                        curP = curP.parent
                    }
                    if (rootW <= 0 || relLeft >= rootW / 3) {
                        applyUnifiedAvatarClip(v)
                        return
                    }
                }

                if (tintChevronColor != null && clsName.endsWith("WeImageView") &&
                    v.width in 1..(22 * dp).toInt() && v.height in 1..(34 * dp).toInt()
                ) {
                    v.setTag(TAG_KEY_ICON_TINTED, true)
                    modifiedViews.add(v)
                    v.setColorFilter(tintChevronColor, PorterDuff.Mode.SRC_IN)
                }
                return
            }
            if (v is TextView) {
                if (!isBadgeOrPillText(v, dp)) {
                    enhanceTextContrast(v, isNight)
                }
                return
            }
            if (clsName.endsWith("NoMeasuredTextView")) {
                enhanceNoMeasuredTextContrast(v, isNight)
                return
            }
            if (clsName.endsWith("AddressView")) {
                enhanceAddressViewContrast(v, isNight)
                return
            }
            if (clsName.contains("MMNeat7extView") || clsName.endsWith("NeatTextView")) {
                enhanceNeatTextContrast(v, isNight)
                return
            }
            if (v is ViewGroup) {
                val bg = v.background
                if (bg != null && bg !is TransparentSentinelDrawable && bg !is FrostedCommentDrawable && bg !is ConversationGlassCardDrawable && bg !is MaterialListCardDrawable && bg !is MaterialTonalCircleDrawable && bg !is AvatarOuterEdgeBlurDrawable) {
                    if (isNeutralDrawable(bg, allowComplex = true)) {
                        setSentinelBg(v, Color.TRANSPARENT)
                    }
                }
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i) ?: continue
                    clearConversationCardInner(c, isNight, dp, depth + 1, tintChevronColor, avatarHaloColor, clipRightAvatar, rowRoot)
                }
            } else {

                if (v.width > (120 * dp).toInt() && v.background !is TransparentSentinelDrawable) {
                    setSentinelBg(v, Color.TRANSPARENT)
                }
            }
        }

        private fun clearRowSubtree(v: View, isNight: Boolean, dp: Float, depth: Int) {
            if (depth > 14) return
            if (v is ImageView) {

                if (isMomentsDotsButton(v, dp)) {
                    styleMomentsDotsButton(v, isNight, dp)
                    return
                }

                val ivCls = v.javaClass.name
                if (ivCls.contains("Avatar", ignoreCase = true) ||
                    (!ivCls.endsWith("WeImageView") && v.drawable != null &&
                        v.width in (34 * dp).toInt()..(52 * dp).toInt() &&
                        kotlin.math.abs(v.width - v.height) <= (4 * dp).toInt() &&
                        (v.parent?.javaClass?.name?.contains("MaskLayout") == true ||
                            v.parent?.javaClass?.name?.contains("Avatar") == true))
                ) {
                    applyUnifiedAvatarClip(v)
                    return
                }

                if (v.drawable == null && v.width >= (260 * dp).toInt() && v.height >= (40 * dp).toInt()) {
                    if (isNeutralDrawable(v.background, allowComplex = true)) {
                        setSentinelBg(v, Color.TRANSPARENT)
                    }
                }
                return
            }
            if (v is EditText || v is Button || v is CompoundButton) return

            val clsName = v.javaClass.name
            if (clsName.contains("MMNeat7extView") || clsName.endsWith("NeatTextView")) {
                enhanceNeatTextContrast(v, isNight)
                return
            }
            if (clsName.endsWith("AddressView")) {
                enhanceAddressViewContrast(v, isNight)
                return
            }
            if (clsName.contains("ChatFooter") || clsName.contains("BubbleCornorLayout")) {
                return
            }

            if (clsName.endsWith("ConversationFolderItemView")) {
                styleConversationCardRow(v, isNight, dp, IntArray(2))
                return
            }

            if (clsName.endsWith("TaskBarBottomView") ||
                clsName.endsWith("StoryMuteView") ||
                clsName.endsWith("DynamicBgContainer") ||
                clsName.endsWith("GradientColorBackgroundView")
            ) {
                hidePureBackdropView(v)
                return
            }

            if (clsName.endsWith("TaskBarContainer")) {
                (v.rootView as? ViewGroup)?.let { rootDecor ->
                    styleTaskBarContainer(rootDecor, v, isNight, dp)
                }
                return
            }

            if (clsName.endsWith("ImproveInteractionLayout")) {
                styleMomentsCommentContainer(v, isNight, dp)
                return
            }

            if (clsName.endsWith("RoundedCornerFrameLayout") && v.width > (160 * dp).toInt()) {
                applyFrostedCommentBox(v, isNight, dp)
                return
            }

            if (v is TextView) {
                if (v.text.isNullOrEmpty()) {
                    if (v.width > (100 * dp).toInt() && isNeutralDrawable(v.background, allowComplex = true)) {
                        setSentinelBg(v, Color.TRANSPARENT)
                    }
                    return
                }
                if (!isBadgeOrPillText(v, dp)) {
                    enhanceTextContrast(v, isNight)
                }
                return
            }

            if (clsName.endsWith("NoMeasuredTextView")) {
                enhanceNoMeasuredTextContrast(v, isNight)
                return
            }

            if (v is ViewGroup) {
                val bg = v.background
                if (bg != null && bg !is TransparentSentinelDrawable && bg !is FrostedCommentDrawable && bg !is ConversationGlassCardDrawable && bg !is MaterialListCardDrawable && bg !is MaterialTonalCircleDrawable) {
                    val wideEnough = v.width == 0 || v.width >= (140 * dp).toInt()
                    if (wideEnough && isNeutralDrawable(bg, allowComplex = depth <= 6)) {
                        setSentinelBg(v, Color.TRANSPARENT)
                    }
                }
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i) ?: continue
                    clearRowSubtree(c, isNight, dp, depth + 1)
                }
            } else {

                if (v.height > (4 * dp).toInt() && v.width > (120 * dp).toInt() && isNeutralDrawable(v.background, allowComplex = true)) {
                    setSentinelBg(v, Color.TRANSPARENT)
                }
            }
        }

        private fun styleMomentsCommentContainer(v: View, isNight: Boolean, dp: Float) {
            val cardCommentsOwned = com.example.dx.feature.sns.MomentsCardEngine.isEnabled()
            setSentinelBg(v, Color.TRANSPARENT)
            val textColor = if (isNight) 0xFFF2F4F8.toInt() else Color.BLACK
            fun walk(node: View, d: Int) {
                if (d > 8) return

                if (cardCommentsOwned && com.example.dx.feature.sns.MomentsCommentBeautifier.isOwnedCommentView(node)) {
                    return
                }
                if (node is TextView) {
                    if (cardCommentsOwned && com.example.dx.feature.sns.MomentsCommentBeautifier.isFormattedCommentTextView(node)) {
                        return
                    }
                    if (node.text.isNullOrEmpty()) {
                        if (isNeutralDrawable(node.background, allowComplex = true)) {
                            setSentinelBg(node, Color.TRANSPARENT)
                        }
                        return
                    }
                    recolorTextAndSpans(node, textColor, recolorAllSpans = true)
                    return
                }
                if (node is ImageView) {
                    if (node.width <= (24 * dp).toInt() && node.height <= (24 * dp).toInt()) {
                        tintIconView(node, textColor)
                    }
                    return
                }
                if (node is ViewGroup) {
                    if (node !== v && node.background != null && node.background !is TransparentSentinelDrawable) {
                        setSentinelBg(node, Color.TRANSPARENT)
                    }
                    for (i in 0 until node.childCount) {
                        val c = node.getChildAt(i) ?: continue
                        walk(c, d + 1)
                    }
                } else {

                    if (node.height <= (2 * dp).toInt() && node.width > (80 * dp).toInt()) {
                        setSentinelBg(node, if (isNight) 0x33FFFFFF else 0x26000000)
                    } else if (isNeutralDrawable(node.background, allowComplex = true)) {
                        setSentinelBg(node, Color.TRANSPARENT)
                    }
                }
            }
            walk(v, 0)
        }

        private fun isMomentsDotsButton(v: ImageView, dp: Float): Boolean {
            if (!v.isClickable) return false
            val w = v.width
            val h = v.height
            if (w !in (18 * dp).toInt()..(48 * dp).toInt()) return false
            if (h !in (12 * dp).toInt()..(32 * dp).toInt()) return false
            val parent = v.parent as? ViewGroup ?: return false
            if (parent.childCount !in 2..4) return false

            for (i in 0 until parent.childCount) {
                val sib = parent.getChildAt(i)
                if (sib !== v && sib is ViewGroup) {
                    for (j in 0 until sib.childCount) {
                        if (sib.getChildAt(j)?.javaClass?.name?.endsWith("ImproveTextView") == true) {
                            return true
                        }
                    }
                }
            }
            return false
        }

        private fun styleMomentsDotsButton(v: ImageView, isNight: Boolean, dp: Float) {
            setSentinelBg(v, Color.TRANSPARENT)
            val cur = v.drawable
            if (cur !is MomentsTwoDotsDrawable) {
                if (v.getTag(TAG_KEY_ORIG_DRAWABLE) == null) {
                    v.setTag(TAG_KEY_ORIG_DRAWABLE, cur ?: NullBgSentinel)
                    modifiedViews.add(v)
                }
                v.setImageDrawable(MomentsTwoDotsDrawable(if (isNight) Color.WHITE else Color.BLACK, dp))
            }
        }

        private fun isMomentsActionPopup(vg: ViewGroup, dp: Float): Boolean {
            if (vg.javaClass.name != "android.widget.LinearLayout") return false
            val w = vg.width
            val h = vg.height
            if (w !in (100 * dp).toInt()..(260 * dp).toInt()) return false
            if (h !in (24 * dp).toInt()..(56 * dp).toInt()) return false
            var hasLikeOrComment = false
            for (i in 0 until vg.childCount) {
                val child = vg.getChildAt(i) as? ViewGroup ?: continue
                for (j in 0 until child.childCount) {
                    val tv = child.getChildAt(j) as? TextView ?: continue
                    val t = tv.text?.toString()?.trim()
                    if (t == "赞" || t == "取消" || t == "评论" || t == "Like" || t == "Cancel" || t == "Comment") {
                        hasLikeOrComment = true
                        break
                    }
                }
                if (hasLikeOrComment) break
            }
            return hasLikeOrComment
        }

        private fun styleMomentsActionPopup(decor: ViewGroup, menuVg: ViewGroup, isNight: Boolean) {
            if (com.example.dx.feature.sns.MomentsCardEngine.onActionPopupVisible(menuVg)) {
                return
            }
            val fgColor = if (isNight) Color.WHITE else Color.BLACK
            setSentinelBg(menuVg, Color.TRANSPARENT)
            registerBarForDecor(decor, menuVg, BAR_KIND_TRANSPARENT)
            (menuVg.parent as? View)?.let { p ->
                if (p.width <= menuVg.width + 20 && p.height <= menuVg.height + 20) {
                    setSentinelBg(p, Color.TRANSPARENT)
                    registerBarForDecor(decor, p, BAR_KIND_TRANSPARENT)
                }
            }
            fun walk(node: View, d: Int) {
                if (d > 4) return
                when (node) {
                    is TextView -> recolorTextAndSpans(node, fgColor, recolorAllSpans = true)
                    is ImageView -> {
                        if (node.width <= 8) {

                            setSentinelBg(node, if (isNight) 0x44FFFFFF else 0x38000000)
                        } else {
                            tintIconView(node, fgColor)
                        }
                    }
                    is ViewGroup -> {
                        if (node !== menuVg) {
                            setSentinelBg(node, Color.TRANSPARENT)
                        }
                        for (i in 0 until node.childCount) {
                            val c = node.getChildAt(i) ?: continue
                            walk(c, d + 1)
                        }
                    }
                }
            }
            walk(menuVg, 0)
        }

        private fun tintIconView(iv: ImageView, color: Int) {
            try {
                if (iv.javaClass.name.endsWith("WeImageView")) {
                    val m = weImageSetIconColor
                        ?: iv.javaClass.getMethod("setIconColor", Int::class.javaPrimitiveType).also { weImageSetIconColor = it }
                    m.invoke(iv, color)
                }
            } catch (_: Throwable) {
            }
            iv.setColorFilter(color, PorterDuff.Mode.SRC_IN)
        }

        private fun recolorTextAndSpans(tv: TextView, targetColor: Int, recolorAllSpans: Boolean) {
            val curColor = tv.currentTextColor
            if (curColor != targetColor) {
                saveOriginalTextColorOnce(tv, curColor)
                tv.setTextColor(targetColor)
            }
            val text = tv.text
            if (text is Spannable && text.isNotEmpty()) {
                val spans = text.getSpans(0, text.length, CharacterStyle::class.java)
                var mutated = false
                for (span in spans) {
                    if (span is ForegroundColorSpan) {
                        if (recolorAllSpans || isWeChatLinkBlue(span.foregroundColor)) {
                            val s = text.getSpanStart(span)
                            val e = text.getSpanEnd(span)
                            val f = text.getSpanFlags(span)
                            text.removeSpan(span)
                            text.setSpan(ForegroundColorSpan(targetColor), s, e, f)
                            mutated = true
                        }
                    } else if (recolorSpanFields(span, targetColor, recolorAllSpans)) {
                        mutated = true
                    }
                }
                if (mutated) {
                    tv.invalidate()
                }
            }
        }

        private fun applyFrostedCommentBox(v: View, isNight: Boolean, dp: Float) {
            val targetColor = if (isNight) 0x56000000 else 0x62FFFFFF
            val cur = v.background
            if (cur is FrostedCommentDrawable) return
            if (v.getTag(TAG_KEY_ORIG_BG) == null) {
                v.setTag(TAG_KEY_ORIG_BG, cur ?: NullBgSentinel)
                modifiedViews.add(v)
            }
            v.background = FrostedCommentDrawable(targetColor, 8f * dp)
        }

        private fun isNeutralDrawable(bg: Drawable?, allowComplex: Boolean): Boolean {
            if (bg == null ||
                bg is TransparentSentinelDrawable ||
                bg is GlobalBgBackdropDrawable ||
                bg is FrostedCommentDrawable ||
                bg is ConversationGlassCardDrawable ||
                bg is MaterialListCardDrawable ||
                bg is MaterialTonalCircleDrawable ||
                bg is AvatarOuterEdgeBlurDrawable ||
                bg is ChatCapsulePillDrawable ||
                bg is ChatFooterBtnCircleDrawable ||
                bg is com.example.dx.feature.bubbleTheme.NinePatchCodec.DxBubbleNinePatchDrawable
            ) return false

            if (bg is ColorDrawable) {
                return isNeutralColor(bg.color)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && bg is ColorStateListDrawable) {
                return isNeutralColor(bg.colorStateList.defaultColor)
            }

            if (bg is ShapeDrawable) {
                return isNeutralColor(bg.paint.color)
            }

            if (bg is GradientDrawable) {
                val c = extractGradientColor(bg)
                if (c != null) return isNeutralColor(c)
                return allowComplex
            }

            if (bg is DrawableWrapper) {
                val inner = bg.drawable
                if (inner != null) return isNeutralDrawable(inner, allowComplex)
            }

            if (bg is StateListDrawable) {
                val cur: Drawable? = try { bg.current } catch (_: Throwable) { null }
                if (cur != null && cur !== bg) {
                    return isNeutralDrawable(cur, allowComplex)
                }
                return allowComplex
            }

            if (bg is LayerDrawable) {
                if (bg.numberOfLayers > 0) {
                    val base = bg.getDrawable(0)
                    if (base != null && base !== bg) {
                        return isNeutralDrawable(base, allowComplex)
                    }
                }
                return allowComplex
            }

            if (bg is NinePatchDrawable) {
                return allowComplex
            }

            val bgName = bg.javaClass.name
            if (bgName == "com.tencent.kinda.framework.widget.base.MMKViewBackgroundBorderDrawable" ||
                bgName == "com.tencent.kinda.framework.widget.base.MMKButton\$BackgroundColorDrawable"
            ) {
                return false
            }

            return false
        }

        private fun isNeutralKindaBorderDrawable(bg: Drawable, allowComplex: Boolean): Boolean {
            return try {
                val fColor = kindaBgColorField ?: bg.javaClass.getDeclaredField("backgroundColor").apply {
                    isAccessible = true
                }.also { kindaBgColorField = it }
                val c = fColor.getInt(bg)
                if (Color.alpha(c) >= 20) {
                    isNeutralColor(c)
                } else {
                    val fInset = kindaInsetDrawableField ?: bg.javaClass.getDeclaredField("insetDrawable").apply {
                        isAccessible = true
                    }.also { kindaInsetDrawableField = it }
                    val inset = fInset.get(bg) as? Drawable
                    inset != null && isNeutralDrawable(inset, allowComplex)
                }
            } catch (_: Throwable) {
                false
            }
        }

        private fun isNeutralKindaBtnDrawable(bg: Drawable): Boolean {
            return try {
                val fColor = kindaBtnColorField ?: bg.javaClass.getDeclaredField("color").apply {
                    isAccessible = true
                }.also { kindaBtnColorField = it }
                isNeutralColor(fColor.getInt(bg))
            } catch (_: Throwable) {
                false
            }
        }

        private fun extractGradientColor(gd: GradientDrawable): Int? {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                gd.color?.let { return it.defaultColor }
                gd.colors?.firstOrNull()?.let { return it }
            }
            return null
        }

        private fun isNeutralColor(color: Int): Boolean {
            val a = Color.alpha(color)
            if (a < 20) return false
            val r = Color.red(color)
            val g = Color.green(color)
            val b = Color.blue(color)
            val chroma = max(r, max(g, b)) - min(r, min(g, b))
            return chroma <= 26
        }

        private fun isWeChatLinkBlue(color: Int): Boolean {
            val a = Color.alpha(color)
            if (a < 160) return false
            val r = Color.red(color)
            val g = Color.green(color)
            val b = Color.blue(color)

            return b > r + 12 && b >= g + 4 && r < 165
        }

        private fun isBadgeOrPillText(tv: TextView, dp: Float): Boolean {
            val bg = tv.background ?: return false
            val txt = tv.text?.toString()?.trim().orEmpty()
            if (txt == "全文" || txt == "收起" || txt == "Full Text" || txt == "Collapse") return false
            if (txt.contains("状态") || txt.contains("朋友") || txt.startsWith("+")) return false
            if (txt.all { it.isDigit() || it == '+' } && txt.length <= 4) return true
            if (bg is StateListDrawable) {
                val cur: Drawable? = try { bg.current } catch (_: Throwable) { null }
                if (cur is ColorDrawable && Color.alpha(cur.color) < 20) return false
            }
            if (tv.width in 1..(110 * dp).toInt() && !isNeutralDrawable(bg, allowComplex = false)) return true
            return false
        }

        private fun enhanceTextContrast(tv: TextView, isNight: Boolean) {
            DxFontManager.applyToTextView(tv)
            val curColor = tv.currentTextColor
            val scheme = currentMonetIfSolid(tv.context)
            val targetNameColor = scheme?.primary ?: if (isNight) 0xFF93C5FD.toInt() else 0xFF0A1428.toInt()
            val clsName = tv.javaClass.name

            val text = tv.text
            if (text is Spannable && text.isNotEmpty()) {
                val spans = text.getSpans(0, text.length, CharacterStyle::class.java)
                var spanMutated = false
                for (span in spans) {
                    if (span is ForegroundColorSpan) {
                        if (isWeChatLinkBlue(span.foregroundColor)) {
                            val s = text.getSpanStart(span)
                            val e = text.getSpanEnd(span)
                            val f = text.getSpanFlags(span)
                            text.removeSpan(span)
                            text.setSpan(ForegroundColorSpan(targetNameColor), s, e, f)
                            spanMutated = true
                        }
                    } else if (recolorSpanFields(span, targetNameColor, recolorAll = false)) {
                        spanMutated = true
                    }
                }
                if (spanMutated) {
                    tv.invalidate()
                }
            }

            val savedOrig = tv.getTag(TAG_KEY_ORIG_TEXT) as? Int
            val baseColor = savedOrig ?: curColor
            val baseAlpha = Color.alpha(baseColor)
            val br = Color.red(baseColor)
            val bg = Color.green(baseColor)
            val bb = Color.blue(baseColor)
            val baseLum = (br * 299 + bg * 587 + bb * 114) / 1000
            val baseChroma = max(br, max(bg, bb)) - min(br, min(bg, bb))

            val r = Color.red(curColor)
            val g = Color.green(curColor)
            val b = Color.blue(curColor)
            val lum = (r * 299 + g * 587 + b * 114) / 1000
            val chroma = max(r, max(g, b)) - min(r, min(g, b))

            val primaryTextColor = scheme?.onSurface ?: if (isNight) Color.WHITE else 0xFF0A0F1A.toInt()
            val secondaryTextColor = scheme?.onSurfaceVariant ?: if (isNight) 0xFF90939C.toInt() else 0xFF1E2430.toInt()

            val curAlpha = Color.alpha(curColor)
            val dp = tv.resources.displayMetrics.density
            val isBadge = isBadgeOrPillText(tv, dp)

            if (!isNight) {
                if (scheme != null) {
                    if (isWeChatLinkBlue(baseColor)) {
                        saveOriginalTextColorOnce(tv, curColor)
                        if (curColor != targetNameColor) tv.setTextColor(targetNameColor)
                    } else if (!isBadge && (baseChroma <= 32 || chroma <= 32)) {

                        val isSecondary = (baseAlpha in 40..199) || (curAlpha in 40..199) ||
                            (baseLum in 95..205 && baseAlpha >= 200)
                        val want = if (isSecondary) secondaryTextColor else primaryTextColor
                        saveOriginalTextColorOnce(tv, curColor)
                        if (curColor != want) tv.setTextColor(want)
                    }
                    return
                }

                if (savedOrig != null && chroma <= 26 && lum >= 135) {
                    tv.setTextColor(savedOrig)
                    return
                }
                if (isWeChatLinkBlue(curColor)) {
                    saveOriginalTextColorOnce(tv, curColor)
                    tv.setTextColor(targetNameColor)
                    if (clsName.endsWith("AsyncTextView")) {
                        tv.setTypeface(tv.typeface, Typeface.BOLD)
                    }
                } else if (!isBadge && chroma <= 28 && lum >= 205) {
                    saveOriginalTextColorOnce(tv, curColor)
                    tv.setTextColor(0xFF0A0F1A.toInt())
                } else if (chroma <= 24 && lum in 105..204) {
                    saveOriginalTextColorOnce(tv, curColor)
                    tv.setTextColor(0xFF1E2430.toInt())
                }
            } else {
                if (isWeChatLinkBlue(baseColor)) {
                    saveOriginalTextColorOnce(tv, curColor)
                    if (curColor != targetNameColor) tv.setTextColor(targetNameColor)
                } else if (!isBadge && (baseChroma <= 32 || chroma <= 32)) {

                    val isSecondary = (baseAlpha in 40..199) || (curAlpha in 40..199) ||
                        (baseLum in 95..205 && lum in 95..205)
                    val isDarkOrHidden = lum < 105 || baseLum < 105
                    if (isSecondary && curColor != secondaryTextColor) {
                        saveOriginalTextColorOnce(tv, curColor)
                        tv.setTextColor(secondaryTextColor)
                    } else if (isDarkOrHidden && curColor != primaryTextColor) {
                        saveOriginalTextColorOnce(tv, curColor)
                        tv.setTextColor(primaryTextColor)
                    }
                }
            }
        }

        private fun recolorSpanFields(span: Any, targetColor: Int, recolorAll: Boolean): Boolean {
            val cls = span.javaClass
            val name = cls.name
            if (!name.startsWith("com.tencent.mm.")) return false
            val intFields = spanIntFieldsCache.computeIfAbsent(cls) { c ->
                val found = ArrayList<Field>()
                var cur: Class<*>? = c
                while (cur != null && cur != Any::class.java) {
                    for (f in cur.declaredFields) {
                        if (!Modifier.isStatic(f.modifiers) && f.type == Int::class.javaPrimitiveType) {
                            f.isAccessible = true
                            found.add(f)
                        }
                    }
                    cur = cur.superclass
                }
                found
            }
            var changed = false
            for (f in intFields) {
                try {
                    val v = f.getInt(span)
                    val shouldUpdate = if (recolorAll) {

                        Color.alpha(v) >= 180 && (isWeChatLinkBlue(v) || isNeutralColor(v)) && v != targetColor
                    } else {
                        isWeChatLinkBlue(v)
                    }
                    if (shouldUpdate) {
                        f.setInt(span, targetColor)
                        changed = true
                    }
                } catch (_: Throwable) {
                }
            }
            return changed
        }

        private fun enhanceNoMeasuredTextContrast(v: View, isNight: Boolean) {
            DxFontManager.applyToCustomTextView(v)
            try {
                val getColor = nmGetColor ?: v.javaClass.getMethod("getCurrentTextColor").also { nmGetColor = it }
                val setColor = nmSetColor ?: v.javaClass.getMethod("setTextColor", Int::class.javaPrimitiveType).also { nmSetColor = it }
                val getPaint = nmGetPaint ?: v.javaClass.getMethod("getPaint").also { nmGetPaint = it }

                val curColor = (getColor.invoke(v) as? Number)?.toInt() ?: return
                val r = Color.red(curColor)
                val g = Color.green(curColor)
                val b = Color.blue(curColor)
                val chroma = max(r, max(g, b)) - min(r, min(g, b))
                val lum = (r * 299 + g * 587 + b * 114) / 1000

                val savedOrig = v.getTag(TAG_KEY_ORIG_TEXT) as? Int
                val baseColor = savedOrig ?: curColor
                val baseAlpha = Color.alpha(baseColor)
                val br = Color.red(baseColor)
                val bg = Color.green(baseColor)
                val bb = Color.blue(baseColor)
                val baseChroma = max(br, max(bg, bb)) - min(br, min(bg, bb))
                val baseLum = (br * 299 + bg * 587 + bb * 114) / 1000

                val scheme = currentMonetIfSolid(v.context)
                val primaryTextColor = scheme?.onSurface ?: if (isNight) Color.WHITE else 0xFF0A0F1A.toInt()
                val secondaryTextColor = scheme?.onSurfaceVariant ?: if (isNight) 0xFF90939C.toInt() else 0xFF1E2430.toInt()

                val curAlpha = Color.alpha(curColor)
                if (!isNight) {
                    if (scheme != null) {
                        if (baseChroma <= 32 || chroma <= 32) {
                            val isSecondary = (baseAlpha in 40..199) || (curAlpha in 40..199) ||
                                (baseLum in 95..205 && baseAlpha >= 200)
                            val want = if (isSecondary) secondaryTextColor else primaryTextColor
                            saveOriginalTextColorOnce(v, curColor)
                            if (curColor != want) setColor.invoke(v, want)
                        }
                        return
                    }
                    if (savedOrig != null && chroma <= 26 && lum >= 135) {
                        setColor.invoke(v, savedOrig)
                        return
                    }
                    if (chroma <= 28 && lum >= 205) {
                        saveOriginalTextColorOnce(v, curColor)
                        setColor.invoke(v, 0xFF0A0F1A.toInt())
                    } else if (chroma <= 24 && lum in 95..204) {
                        saveOriginalTextColorOnce(v, curColor)
                        setColor.invoke(v, 0xFF1E2430.toInt())
                    } else if (chroma <= 24 && lum < 95 && curColor != 0xFF0A0F1A.toInt()) {
                        saveOriginalTextColorOnce(v, curColor)
                        setColor.invoke(v, 0xFF0A0F1A.toInt())
                    }
                } else {
                    if (baseChroma <= 32 || chroma <= 32) {
                        val isSecondary = (baseAlpha in 40..199) || (curAlpha in 40..199) ||
                            (baseLum in 95..205 && lum in 95..205)
                        val isDarkOrHidden = lum < 105 || baseLum < 105
                        if (isSecondary && curColor != secondaryTextColor) {
                            saveOriginalTextColorOnce(v, curColor)
                            setColor.invoke(v, secondaryTextColor)
                        } else if (isDarkOrHidden && curColor != primaryTextColor) {
                            saveOriginalTextColorOnce(v, curColor)
                            setColor.invoke(v, primaryTextColor)
                        }
                    }
                }
            } catch (_: Throwable) {
            }
        }

        private data class AddressViewReflect(
            val setNickCsl: Method?,
            val setTextColorInt: Method?,
            val paintFields: List<Field>,
            val colorIntFields: List<Field>,
            val cslFields: List<Field>
        )

        private val addressReflectCache = java.util.concurrent.ConcurrentHashMap<Class<*>, AddressViewReflect>()
        private val neatGetColorCache = java.util.concurrent.ConcurrentHashMap<Class<*>, java.util.Optional<Method>>()
        private val neatSetColorCache = java.util.concurrent.ConcurrentHashMap<Class<*>, java.util.Optional<Method>>()

        private fun getAddressViewReflect(cls: Class<*>): AddressViewReflect {
            return addressReflectCache.computeIfAbsent(cls) { c ->
                val setNickCsl = try {
                    c.getMethod("setNickNameTextColor", android.content.res.ColorStateList::class.java)
                } catch (_: Throwable) {
                    null
                }
                val setTextColorInt = try {
                    c.getMethod("setTextColor", Int::class.javaPrimitiveType)
                } catch (_: Throwable) {
                    null
                }
                val paints = ArrayList<Field>(4)
                val colorInts = ArrayList<Field>(4)
                val csls = ArrayList<Field>(2)
                var cur: Class<*>? = c
                while (cur != null && cur != View::class.java && cur != Any::class.java) {
                    for (f in cur.declaredFields) {
                        if (java.lang.reflect.Modifier.isStatic(f.modifiers)) continue
                        val fn = f.name
                        when {
                            Paint::class.java.isAssignableFrom(f.type) -> {
                                f.isAccessible = true
                                paints.add(f)
                            }
                            f.type == android.content.res.ColorStateList::class.java -> {
                                f.isAccessible = true
                                csls.add(f)
                            }
                            f.type == Int::class.javaPrimitiveType &&
                                (fn.contains("Color", ignoreCase = true) || fn.contains("nickName", ignoreCase = true)) &&
                                !fn.contains("Size", ignoreCase = true) && !fn.contains("Width", ignoreCase = true) && !fn.contains("Height", ignoreCase = true) -> {
                                f.isAccessible = true
                                colorInts.add(f)
                            }
                        }
                    }
                    cur = cur.superclass
                }
                AddressViewReflect(setNickCsl, setTextColorInt, paints, colorInts, csls)
            }
        }

        private fun enhanceAddressViewContrast(v: View, isNight: Boolean) {
            DxFontManager.applyToCustomTextView(v)
            try {
                val ref = getAddressViewReflect(v.javaClass)
                val scheme = currentMonetIfSolid(v.context)
                val primaryTextColor = scheme?.onSurface ?: if (isNight) Color.WHITE else 0xFF0A0F1A.toInt()
                val secondaryTextColor = scheme?.onSurfaceVariant ?: if (isNight) 0xFF90939C.toInt() else 0xFF4B5563.toInt()

                var changed = false

                val wantCsl = android.content.res.ColorStateList.valueOf(primaryTextColor)
                if (ref.setNickCsl != null) {
                    val curCsl = ref.cslFields.firstOrNull()?.let { try { it.get(v) as? android.content.res.ColorStateList } catch (_: Throwable) { null } }
                    val curDefault = curCsl?.defaultColor ?: 0
                    if (curDefault != primaryTextColor) {
                        if (curDefault != 0) saveOriginalTextColorOnce(v, curDefault)
                        ref.setNickCsl.invoke(v, wantCsl)
                        changed = true
                    }
                } else if (ref.setTextColorInt != null) {
                    ref.setTextColorInt.invoke(v, primaryTextColor)
                    changed = true
                }

                for (pf in ref.paintFields) {
                    val p = try { pf.get(v) as? Paint } catch (_: Throwable) { null } ?: continue
                    val cur = p.color
                    val r = Color.red(cur); val g = Color.green(cur); val b = Color.blue(cur)
                    val chroma = max(r, max(g, b)) - min(r, min(g, b))
                    if (chroma <= 40 || Color.alpha(cur) == 0) {
                        val isDesc = pf.name.contains("desc", ignoreCase = true) || pf.name.contains("sub", ignoreCase = true)
                        val want = if (isDesc) secondaryTextColor else primaryTextColor
                        if (cur != want) {
                            saveOriginalTextColorOnce(v, cur)
                            p.color = want
                            changed = true
                        }
                    }
                }

                for (cf in ref.colorIntFields) {
                    val cur = try { cf.getInt(v) } catch (_: Throwable) { continue }
                    if (Color.alpha(cur) < 60 && cur != 0) continue
                    val r = Color.red(cur); val g = Color.green(cur); val b = Color.blue(cur)
                    val chroma = max(r, max(g, b)) - min(r, min(g, b))
                    if (chroma <= 40) {
                        val isDesc = cf.name.contains("desc", ignoreCase = true) || cf.name.contains("sub", ignoreCase = true)
                        val want = if (isDesc) secondaryTextColor else primaryTextColor
                        if (cur != want) {
                            cf.setInt(v, want)
                            changed = true
                        }
                    }
                }

                if (changed) v.invalidate()
            } catch (_: Throwable) {
            }
        }

        private fun enhanceNeatTextContrast(v: View, isNight: Boolean) {
            DxFontManager.applyToCustomTextView(v)
            try {
                val cls = v.javaClass
                val getColor = neatGetColorCache.computeIfAbsent(cls) { c ->
                    java.util.Optional.ofNullable(try { c.getMethod("getCurrentTextColor") } catch (_: Throwable) { null })
                }.orElse(null) ?: return
                val setColor = neatSetColorCache.computeIfAbsent(cls) { c ->
                    java.util.Optional.ofNullable(try { c.getMethod("setTextColor", Int::class.javaPrimitiveType) } catch (_: Throwable) { null })
                }.orElse(null) ?: return

                val curColor = (getColor.invoke(v) as? Number)?.toInt() ?: return
                val r = Color.red(curColor); val g = Color.green(curColor); val b = Color.blue(curColor)
                val chroma = max(r, max(g, b)) - min(r, min(g, b))
                if (chroma > 32) return
                val lum = (r * 299 + g * 587 + b * 114) / 1000

                val sysNight = isNightMode(v.context)
                val scheme = currentMonetIfSolid(v.context)
                val primaryTextColor = scheme?.onSurface ?: if (isNight) Color.WHITE else 0xFF0A0F1A.toInt()
                if (!isNight && lum >= 195 && sysNight) {
                    saveOriginalTextColorOnce(v, curColor)
                    if (curColor != primaryTextColor) {
                        setColor.invoke(v, primaryTextColor)
                        v.invalidate()
                    }
                } else if (isNight && lum < 95 && !sysNight) {
                    saveOriginalTextColorOnce(v, curColor)
                    if (curColor != primaryTextColor) {
                        setColor.invoke(v, primaryTextColor)
                        v.invalidate()
                    }
                }
            } catch (_: Throwable) {
            }
        }

        private fun saveOriginalTextColorOnce(v: View, color: Int) {
            if (v.getTag(TAG_KEY_ORIG_TEXT) == null) {
                v.setTag(TAG_KEY_ORIG_TEXT, color)
                modifiedViews.add(v)
            }
        }

        private fun setSentinelBg(v: View, color: Int) {
            val cur = v.background
            if (cur is TransparentSentinelDrawable && cur.color == color) return
            if (v.getTag(TAG_KEY_ORIG_BG) == null) {
                v.setTag(TAG_KEY_ORIG_BG, cur ?: NullBgSentinel)
                modifiedViews.add(v)
            }
            v.background = TransparentSentinelDrawable(color)
        }

        private fun sweepVisibleSnsActionPopups(decor: ViewGroup, isNight: Boolean, dp: Float) {
            fun walk(v: View, depth: Int) {
                if (depth > 14 || v.visibility != View.VISIBLE || v.tag == TAG_BG_LAYER) return
                if (isScrollableListViewGroup(v)) return
                if (v is ViewGroup) {
                    if (isMomentsActionPopup(v, dp)) {
                        styleMomentsActionPopup(decor, v, isNight)
                        return
                    }
                    for (i in 0 until v.childCount) {
                        val c = v.getChildAt(i) ?: continue
                        walk(c, depth + 1)
                    }
                }
            }
            walk(decor, 0)
        }

        private fun installPreDrawWatcherOnce(activity: Activity, decor: ViewGroup) {
            if (decor.getTag(TAG_KEY_WATCHED) == true) return
            decor.setTag(TAG_KEY_WATCHED, true)
            val actRef = WeakReference(activity)
            val decRef = WeakReference(decor)
            val actName = activity.javaClass.name
            val actSimple = activity.javaClass.simpleName
            val isLauncherAct = actSimple == "LauncherUI"
            val isSnsAct = actSimple.contains("Sns")
            val isMomentsAct = com.example.dx.feature.sns.MomentsCardEngine.isMomentsActivityName(actName)
            val isWalletMirrorEligible = isLauncherAct || actSimple.contains("Wallet") || actSimple.contains("Mall") || actSimple.contains("Pay")
            val isFriendProfileAct = com.example.dx.feature.profileId.FriendProfileEngine.isContactInfoActivity(activity)
            val isChatroomInfoAct = com.example.dx.feature.profileId.ChatroomInfoEngine.isChatroomInfoActivity(activity)
            val visRect = Rect()
            val barBuf = ArrayList<Pair<WeakReference<View>, Int>>(32)
            val listBuf = ArrayList<WeakReference<ViewGroup>>(8)
            var lastFullSweepMs = 0L
            var lastBarReflectMs = 0L
            var lastWalletMirrorMs = 0L
            var lastPreDrawErrMs = 0L

            decor.viewTreeObserver.addOnPreDrawListener(ViewTreeObserver.OnPreDrawListener {
                try {
                val cfg = lastConfig ?: return@OnPreDrawListener true
                if (!cfg.isFeatureEnabled("global_bg")) return@OnPreDrawListener true
                val act = actRef.get() ?: return@OnPreDrawListener true
                if (act.isFinishing || act.isDestroyed) return@OnPreDrawListener true
                val dec = decRef.get() ?: return@OnPreDrawListener true

                val rootChild0 = if (dec.childCount > 0) dec.getChildAt(0) as? ViewGroup else null
                if (rootChild0 != null) {
                    if (rootChild0.background !is GlobalBgBackdropDrawable || rootChild0.willNotDraw()) {
                        installOrUpdateWindowBackdrop(act, cfg)
                    }
                } else if (dec.background !is GlobalBgBackdropDrawable || dec.willNotDraw()) {
                    installOrUpdateWindowBackdrop(act, cfg)
                }

                val nowUptime = SystemClock.uptimeMillis()

                val isFastSlide = if (isLauncherAct) {
                    val navSt = navStateByDecor[dec]
                    val scrubbing = navSt?.navBarRef?.get()?.isScrubbing() == true
                    val livePos = navSt?.viewPagerRef?.get()?.let { resolveLiveViewPagerScrollPos(it) }
                    val vpSliding = livePos != null && kotlin.math.abs(livePos - kotlin.math.round(livePos)) > 0.004f
                    if (scrubbing || vpSliding) {
                        syncFloatingNavBar(
                            dec,
                            isNight = isEffectiveDark(act, cfg),
                            darkCard = true,
                            fastSwipeOnly = true,
                            preloadedScrollPos = livePos
                        )
                        true
                    } else false
                } else false

                syncHotConfigCache(cfg)
                val darkCard = isDarkCardTheme(cfg)
                val scheme = if (darkCard) resolveMonetScheme(act, cfg) else null
                val sysNight = isNightMode(act)
                val isNight = scheme?.isDark ?: sysNight
                val dp = act.resources.displayMetrics.density
                val barTint = barTintFor(isNight, darkCard, scheme)

                if (!isFastSlide) {
                    syncWindowSystemBars(act, darkCard, scheme, sysNight, navStateByDecor[dec])
                }

                val doBarReflect = !isFastSlide && (nowUptime - lastBarReflectMs) >= 150L
                if (doBarReflect) lastBarReflectMs = nowUptime
                val trackedBars = barsByDecor[dec]
                if (trackedBars != null) {
                    barBuf.clear()
                    synchronized(trackedBars) {
                        var idx = trackedBars.size - 1
                        while (idx >= 0) {
                            if (trackedBars[idx].first.get() == null) {
                                trackedBars.removeAt(idx)
                            }
                            idx--
                        }
                        barBuf.addAll(trackedBars)
                    }
                    val momentsEnabled = isMomentsAct && com.example.dx.feature.sns.MomentsCardEngine.isEnabled()
                    for (i in 0 until barBuf.size) {
                        val entry = barBuf[i]
                        val v = entry.first.get() ?: continue
                        val kind = entry.second
                        if (kind == BAR_KIND_HIDDEN) {
                            if (v.alpha != 0f) v.alpha = 0f
                            val vn = v.javaClass.name
                            if (vn.endsWith("StoryMuteView")) {
                                if (v.visibility != View.GONE) v.visibility = View.GONE
                            } else if (v.visibility == View.VISIBLE) {
                                if (vn.contains("ActionBarContainer") || isPurePurpleBackdrop(vn) || v is android.view.SurfaceView) {
                                    v.visibility = View.INVISIBLE
                                }
                            }
                        } else if (kind == BAR_KIND_EDGE_TO_EDGE) {
                            if (doBarReflect) clearEdgeToEdgeSystemBars(v)
                            if (v.background !is TransparentSentinelDrawable) {
                                setSentinelBg(v, Color.TRANSPARENT)
                            }
                        } else if (kind == BAR_KIND_FLUTTER_VIEW) {
                            if (doBarReflect && v.isShown) {
                                applyFlutterWallpaperKey(v, isNight)
                            }
                        } else if (v.isShown) {
                            val cName = v.javaClass.name
                            if (doBarReflect) {
                                if (cName.endsWith("FrostedContentView")) {
                                    disableFrostedContentOverlay(v)
                                } else if (cName.endsWith("MMWeUIBounceView") || cName.endsWith("WeUIBounceViewV2")) {
                                    clearBounceViewColors(v)
                                }
                            }
                            val isMomentsBar = momentsEnabled &&
                                (cName.contains("ActionBarContainer") || cName.contains("ImproveActionBar") || cName.endsWith("SnsActionBar"))
                            val isChatCapBar = cachedChatCapsuleChrome && scheme != null &&
                                cName.contains("ActionBarContainer") && isChatActionBar(v)
                            val wanted = if (kind == BAR_KIND_FROSTED_CHROME && !isMomentsBar && !isChatCapBar) barTint else Color.TRANSPARENT
                            val curBg = v.background

                            if (curBg !is ChatCapsulePillDrawable && curBg !is ChatFooterBtnCircleDrawable &&
                                (curBg !is TransparentSentinelDrawable || curBg.color != wanted)
                            ) {
                                setSentinelBg(v, wanted)
                            }
                            if (doBarReflect && cName.contains("ActionBarContainer")) {
                                setActionBarPrimaryBg(v, if (isMomentsBar || isChatCapBar) Color.TRANSPARENT else barTint)
                            }
                            if (isChatCapBar && doBarReflect && v is ViewGroup) {
                                styleChatCapsuleActionBar(dec, v, scheme!!, isNight, dp)
                            }
                            if (isMomentsBar) {
                                com.example.dx.feature.sns.MomentsCardEngine.styleMomentsActionBar(v, isNight, dp)
                            }
                        }
                    }
                    barBuf.clear()
                }

                val trackedLists = listsByDecor[dec]
                if (trackedLists != null) {
                    listBuf.clear()
                    synchronized(trackedLists) {
                        var idx = trackedLists.size - 1
                        while (idx >= 0) {
                            if (trackedLists[idx].get() == null) {
                                trackedLists.removeAt(idx)
                            }
                            idx--
                        }
                        listBuf.addAll(trackedLists)
                    }
                    for (i in 0 until listBuf.size) {
                        val vg = listBuf[i].get() ?: continue
                        if (vg.isShown && vg.width > 0 && vg.height > 0 && vg.getGlobalVisibleRect(visRect)) {
                            clearVisibleListChildren(vg, isNight, dp, scheme)
                        }
                    }
                    listBuf.clear()
                }

                if (isFastSlide) {
                    return@OnPreDrawListener true
                }

                if (isLauncherAct) {
                    syncChatTransitionAndFooter(dec, cfg, isNight, dp)
                    syncFloatingNavBar(dec, isNight, darkCard, preloadedScheme = scheme)
                } else if (doBarReflect && actSimple.contains("ChattingUI")) {
                    syncChatTransparentChromePeek(dec, dec, dp)
                }

                if (isSnsAct &&
                    (!com.example.dx.feature.sns.MomentsCardEngine.isEnabled() ||
                        com.example.dx.feature.sns.MomentsCardEngine.isActionPopupWindowActive())
                ) {
                    sweepVisibleSnsActionPopups(dec, isNight, dp)
                }

                if (isFriendProfileAct) {
                    com.example.dx.feature.profileId.FriendProfileEngine.onPreDrawRefresh(act, cfg, scheme, isNight)
                }
                if (isChatroomInfoAct) {
                    com.example.dx.feature.profileId.ChatroomInfoEngine.onPreDrawRefresh(act, cfg, scheme, isNight)
                }

                val userScrolling = (nowUptime - lastTouchUptimeMs) < 450L
                val fullSweepInterval = if (isMomentsAct) 3000L else 2500L
                if (!userScrolling && (nowUptime - lastFullSweepMs) >= fullSweepInterval) {
                    lastFullSweepMs = nowUptime
                    clearNeutralBackgrounds(dec, dec, isNight, dp, depth = 0)
                    if (isWalletMirrorEligible && (nowUptime - lastWalletMirrorMs) >= 5000L) {
                        lastWalletMirrorMs = nowUptime
                        WeChatRealDataProvider.mirrorWalletFromActivity(act, dec)
                    }
                }
                } catch (t: Throwable) {
                    val now = SystemClock.uptimeMillis()
                    if (now - lastPreDrawErrMs > 5000L) {
                        lastPreDrawErrMs = now
                        DxLog.e(TAG, "OnPreDraw isolated error: ${t.javaClass.simpleName}: ${t.message}", t)
                    }
                }
                true
            })
        }

        private fun revertActivity(activity: Activity) {
            try {
                MonetPlusSpeedDialOverlay.dismissIfShowing(activity)
                MinusOneDrawerOverlay.dismissIfShowing(activity)
                ContactsMoreOverlay.dismissIfShowing(activity)
                com.example.dx.feature.profileId.FriendProfileEngine.detach(activity)
                com.example.dx.feature.profileId.ChatroomInfoEngine.detach(activity)
                val decor = activity.window?.decorView as? ViewGroup
                if (decor?.background is GlobalBgBackdropDrawable) {
                    val fallbackBg = if (isNightMode(activity)) 0xFF111111.toInt() else Color.WHITE
                    activity.window?.setBackgroundDrawable(ColorDrawable(fallbackBg))
                }
                if (decor != null && decor.childCount > 0) {
                    val child0 = decor.getChildAt(0)
                    if (child0 != null && child0.background is GlobalBgBackdropDrawable) {
                        val orig0 = child0.getTag(TAG_KEY_ORIG_BG)
                        child0.background = if (orig0 is Drawable) orig0 else null
                        child0.setTag(TAG_KEY_ORIG_BG, null)
                    }
                }
                decor?.findViewWithTag<View>(TAG_BG_LAYER)?.let { decor.removeView(it) }
                decor?.findViewWithTag<View>(TAG_CONTACTS_SHORTCUT_BAR)?.let { bar ->
                    (bar.parent as? ViewGroup)?.removeView(bar)
                }
                if (decor != null) {
                    val navState = navStateByDecor.remove(decor)
                    navState?.chatEnterAnimator?.cancel()
                    navState?.chatExitAnimator?.cancel()
                    navState?.chatHostRef?.get()?.let { resetChatHostMask(it) }
                    navState?.persistentExitOverlayRef?.get()?.let { ov ->
                        (ov.parent as? ViewGroup)?.removeView(ov)
                        ov.releaseBitmap()
                    }
                    decor.findViewWithTag<ChatTransitionMaskView>(TAG_CHAT_EXIT_MASK)?.let { ov ->
                        (ov.parent as? ViewGroup)?.removeView(ov)
                        ov.releaseBitmap()
                    }
                    navState?.pendingExitSnapshot?.let { if (!it.isRecycled) it.recycle() }
                    navState?.navBarRef?.get()?.let { nav ->
                        (nav.parent as? ViewGroup)?.removeView(nav)
                    }
                    navState?.bannerRef?.get()?.let { banner ->
                        (banner.parent as? ViewGroup)?.removeView(banner)
                    }
                }
                val hosts = synchronized(extraBgHosts) { extraBgHosts.toList() }
                for (h in hosts) {
                    if (decor != null && h.rootView !== decor) continue
                    for (i in h.childCount - 1 downTo 0) {
                        val c = h.getChildAt(i)
                        if (c is GlobalBgCanvasView && c.tag == TAG_BG_LAYER) {
                            h.removeViewAt(i)
                        }
                    }
                }
                val views = synchronized(modifiedViews) { modifiedViews.toList() }
                for (v in views) {
                    if (decor != null && v.rootView !== decor) continue
                    val origVis = v.getTag(TAG_KEY_ORIG_VIS) as? Int
                    if (origVis != null) {
                        v.visibility = origVis
                        v.setTag(TAG_KEY_ORIG_VIS, null)
                    }
                    val appliedOverlayShift = v.getTag(TAG_KEY_CHAT_OVERLAY_SHIFT) as? Float
                    if (appliedOverlayShift != null) {
                        v.translationY = v.translationY - appliedOverlayShift
                        v.setTag(TAG_KEY_CHAT_OVERLAY_SHIFT, null)
                    }
                    val origSize = v.getTag(TAG_KEY_ORIG_SIZE) as? IntArray
                    if (origSize != null && origSize.size == 4) {
                        v.layoutParams?.let { lp ->
                            lp.width = origSize[0]
                            lp.height = origSize[1]
                            if (lp is ViewGroup.MarginLayoutParams) {
                                lp.leftMargin = origSize[2]
                                lp.rightMargin = origSize[3]
                            }
                            v.layoutParams = lp
                        }
                        v.setTag(TAG_KEY_ORIG_SIZE, null)
                    }
                    val origTopMargin = v.getTag(TAG_KEY_ORIG_TOP_MARGIN) as? Int
                    if (origTopMargin != null) {
                        (v.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                            lp.topMargin = origTopMargin
                            v.layoutParams = lp
                        }
                        v.clipBounds = null
                        v.setTag(TAG_KEY_ORIG_TOP_MARGIN, null)
                    }
                    val origBotMargin = v.getTag(TAG_KEY_ORIG_BOTTOM_MARGIN) as? Int
                    if (origBotMargin != null) {
                        (v.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                            lp.bottomMargin = origBotMargin
                            v.layoutParams = lp
                        }
                        v.setTag(TAG_KEY_ORIG_BOTTOM_MARGIN, null)
                    }
                    val origClip = v.getTag(TAG_KEY_ORIG_CLIP_STATE) as? BooleanArray
                    if (origClip != null && origClip.size == 2 && v is ViewGroup) {
                        v.clipChildren = origClip[0]
                        v.clipToPadding = origClip[1]
                        v.setTag(TAG_KEY_ORIG_CLIP_STATE, null)
                    }
                    val origTransZ = v.getTag(TAG_KEY_ORIG_TRANS_Z) as? FloatArray
                    if (origTransZ != null && origTransZ.size == 2) {
                        v.translationZ = origTransZ[0]
                        v.elevation = origTransZ[1]
                        v.setTag(TAG_KEY_ORIG_TRANS_Z, null)
                    }
                    val origBg = v.getTag(TAG_KEY_ORIG_BG)
                    if (origBg != null) {
                        v.background = if (origBg === NullBgSentinel) null else origBg as? Drawable
                        v.setTag(TAG_KEY_ORIG_BG, null)
                    }
                    val origAlpha = v.getTag(TAG_KEY_ORIG_ALPHA) as? Float
                    if (origAlpha != null) {
                        v.alpha = origAlpha
                        val vn = v.javaClass.name
                        if ((vn.contains("ActionBarContainer") || isPurePurpleBackdrop(vn) || v is android.view.SurfaceView) &&
                            v.visibility == View.INVISIBLE
                        ) {
                            v.visibility = View.VISIBLE
                        }
                        v.setTag(TAG_KEY_ORIG_ALPHA, null)
                    }
                    if (v.getTag(TAG_KEY_PLUS_HIDDEN) == true) {
                        v.alpha = 1f
                        v.isClickable = true
                        v.setTag(TAG_KEY_PLUS_HIDDEN, null)
                    }
                    if (v.getTag(TAG_KEY_SEARCH_SHIFTED) == true) {
                        v.translationX = 0f
                        v.setTag(TAG_KEY_SEARCH_SHIFTED, null)
                    }
                    val origPad = v.getTag(TAG_KEY_ORIG_PADDING) as? IntArray
                    if (origPad != null && origPad.size == 4) {
                        v.setPadding(origPad[0], origPad[1], origPad[2], origPad[3])
                        v.setTag(TAG_KEY_ORIG_PADDING, null)
                    }
                    if (v is ImageView && v.getTag(TAG_KEY_ICON_TINTED) == true) {
                        v.clearColorFilter()
                        v.setTag(TAG_KEY_ICON_TINTED, null)
                    }
                    val origDrawable = v.getTag(TAG_KEY_ORIG_DRAWABLE)
                    if (origDrawable != null && v is ImageView) {
                        v.setImageDrawable(if (origDrawable === NullBgSentinel) null else origDrawable as? Drawable)
                        v.clearColorFilter()
                        v.setTag(TAG_KEY_ORIG_DRAWABLE, null)
                    }
                    val origDivider = v.getTag(TAG_KEY_ORIG_DIVIDER) as? Drawable
                    if (origDivider != null && v is ListView) {
                        v.divider = origDivider
                        v.setTag(TAG_KEY_ORIG_DIVIDER, null)
                    }
                    @Suppress("UNCHECKED_CAST")
                    val origPaints = v.getTag(TAG_KEY_ORIG_PAINTS) as? List<Pair<Field, Paint>>
                    if (origPaints != null) {
                        for ((f, origPaint) in origPaints) {
                            try {
                                f.set(v, origPaint)
                            } catch (_: Throwable) {
                            }
                        }
                        v.setTag(TAG_KEY_ORIG_PAINTS, null)
                    }
                    if (v.getTag(TAG_KEY_FLUTTER_MOD) != null) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && v is TextureView) {
                            v.setRenderEffect(null)
                            v.isOpaque = true
                        } else if (v.javaClass.name == "io.flutter.embedding.android.FlutterView") {
                            try {
                                applyFlutterBoldAndScale(v, enable = false)
                                flutterSetEnableSwitch?.invoke(v, true)
                            } catch (_: Throwable) {
                            }
                        }
                        v.setTag(TAG_KEY_FLUTTER_MOD, null)
                    }
                    @Suppress("UNCHECKED_CAST")
                    val origAlphaPaints = v.getTag(TAG_KEY_ALPHA_PAINTS) as? List<Pair<Field, Paint>>
                    if (origAlphaPaints != null) {
                        for ((f, origPaint) in origAlphaPaints) {
                            try {
                                f.set(v, origPaint)
                            } catch (_: Throwable) {
                            }
                        }
                        v.setTag(TAG_KEY_ALPHA_PAINTS, null)
                        v.invalidate()
                    }
                    @Suppress("UNCHECKED_CAST")
                    val origAvatarMask = v.getTag(TAG_KEY_AVATAR_MASK) as? Pair<ViewOutlineProvider?, Boolean>
                    if (origAvatarMask != null) {
                        v.outlineProvider = origAvatarMask.first
                        v.clipToOutline = origAvatarMask.second
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && v.foreground is AvatarInnerEdgeFeatherDrawable) {
                            v.foreground = null
                        }
                        v.setTag(TAG_KEY_AVATAR_MASK, null)
                    }
                    val origColor = v.getTag(TAG_KEY_ORIG_TEXT) as? Int
                    if (origColor != null) {
                        val vClsName = v.javaClass.name
                        if (v is TextView) {
                            v.setTextColor(origColor)
                            v.setShadowLayer(0f, 0f, 0f, 0)
                        } else if (vClsName.endsWith("NoMeasuredTextView")) {
                            try {
                                nmSetColor?.invoke(v, origColor)
                                (nmGetPaint?.invoke(v) as? TextPaint)?.setShadowLayer(0f, 0f, 0f, 0)
                            } catch (_: Throwable) {
                            }
                        } else if (vClsName.endsWith("AddressView")) {
                            try {
                                val ref = getAddressViewReflect(v.javaClass)
                                val csl = android.content.res.ColorStateList.valueOf(origColor)
                                ref.setNickCsl?.invoke(v, csl) ?: ref.setTextColorInt?.invoke(v, origColor)
                                ref.paintFields.forEach { pf -> (pf.get(v) as? Paint)?.color = origColor }
                                v.invalidate()
                            } catch (_: Throwable) {
                            }
                        } else if (vClsName.contains("MMNeat7extView") || vClsName.endsWith("NeatTextView")) {
                            try {
                                neatSetColorCache[v.javaClass]?.orElse(null)?.invoke(v, origColor)
                                v.invalidate()
                            } catch (_: Throwable) {
                            }
                        }
                        v.setTag(TAG_KEY_ORIG_TEXT, null)
                    }
                }
            } catch (t: Throwable) {
                DxLog.w(TAG, "revertActivity failed: ${t.message}")
            }
        }
    }

    private class GlobalBgBackdropDrawable(private val resources: android.content.res.Resources) : Drawable() {
        private var bitmap: Bitmap? = null
        private var rawMonetBgBitmap: Bitmap? = null
        private var monetBgBitmap: Bitmap? = null
        private var isNight: Boolean = false
        private var veilPct: Int = 35
        private var darkCardTheme: Boolean = false
        private var monetScheme: MaterialMonetScheme? = null
        private var edgeScrimEnabled: Boolean = true
        private var blurLevel: Int = DxConfig.DEFAULT_WALLPAPER_BLUR_LEVEL

        private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val veilPaint = Paint()
        private val topScrimPaint = Paint()
        private val bottomScrimPaint = Paint()
        private val darkCanvasPaint = Paint().apply { color = 0xFF0D0F13.toInt() }
        private val dotGridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private var dotTileBitmap: Bitmap? = null
        private var dotTileShader: android.graphics.BitmapShader? = null
        private var lastPatternSpec: DotLinePatternRenderer.PatternSpec? = null
        private var patternSpec: DotLinePatternRenderer.PatternSpec? = null
        private val drawMatrix = Matrix()
        private var lastW = -1
        private var lastH = -1
        private var lastScrimH = -1
        private var lastScrimColor = 0
        private var lastScrimCustom = false

        fun update(
            bmp: Bitmap?,
            night: Boolean,
            veilPercent: Int,
            darkCard: Boolean = false,
            scheme: MaterialMonetScheme? = null,
            monetBmp: Bitmap? = null,
            edgeScrim: Boolean = true,
            wallpaperBlurLevel: Int = DxConfig.DEFAULT_WALLPAPER_BLUR_LEVEL
        ): Boolean {
            val clampedBlur = wallpaperBlurLevel.coerceIn(0, 100)
            val newSpec = DotLinePatternRenderer.buildSpec(
                lastConfig,
                scheme,
                night,
                resources.displayMetrics.density
            )
            val changed = bitmap !== bmp || rawMonetBgBitmap !== monetBmp || isNight != night ||
                veilPct != veilPercent || darkCardTheme != darkCard || monetScheme != scheme ||
                edgeScrimEnabled != edgeScrim || blurLevel != clampedBlur || patternSpec != newSpec
            bitmap = bmp
            rawMonetBgBitmap = monetBmp
            monetBgBitmap = monetBmp
            isNight = night
            darkCardTheme = darkCard
            monetScheme = scheme
            edgeScrimEnabled = edgeScrim
            blurLevel = clampedBlur
            veilPct = veilPercent.coerceIn(0, 95)
            patternSpec = newSpec

            if (monetBmp != null && !monetBmp.isRecycled && clampedBlur > 0) {
                monetBgBitmap = getOrBuildPreBlurredWallpaper(monetBmp, clampedBlur)
            }
            val alpha = (veilPct * 255 / 100).coerceIn(0, 220)
            veilPaint.color = if (isNight) Color.argb(alpha, 10, 12, 16) else Color.argb(alpha, 255, 255, 255)
            darkCanvasPaint.color = (if (scheme != null) {
                DotLinePatternRenderer.resolveCanvasColor(newSpec)
            } else {
                0xFF2A2A2A.toInt()
            }) or 0xFF000000.toInt()
            if (changed) {
                lastW = -1
                invalidateSelf()
            }
            return changed
        }

        fun opaqueBaseColor(): Int = darkCanvasPaint.color or 0xFF000000.toInt()

        private fun updateCenterCropMatrix(vw: Int, vh: Int, bmp: Bitmap) {
            if (vw != lastW || vh != lastH) {
                lastW = vw
                lastH = vh
                val bw = bmp.width.toFloat()
                val bh = bmp.height.toFloat()
                val scale = max(vw / bw, vh / bh)
                val dx = (vw - bw * scale) * 0.5f
                val dy = (vh - bh * scale) * 0.5f
                drawMatrix.reset()
                drawMatrix.setScale(scale, scale)
                drawMatrix.postTranslate(dx, dy)
            }
        }

        private fun drawAdaptiveEdgeScrims(canvas: Canvas, vw: Int, vh: Int, isCustomPhoto: Boolean) {
            if (!edgeScrimEnabled) return
            val dp = resources.displayMetrics.density
            val topH = (156f * dp).coerceAtMost(vh * 0.34f)
            val botH = (168f * dp).coerceAtMost(vh * 0.36f)
            val baseColor = monetScheme?.topAppBarSurface ?: monetScheme?.canvasSurface
                ?: if (isNight) 0xFF101318.toInt() else 0xFFF4F6FA.toInt()
            val rgb = baseColor and 0x00FFFFFF

            if (lastScrimH != vh || lastScrimColor != rgb || lastScrimCustom != isCustomPhoto) {
                lastScrimH = vh
                lastScrimColor = rgb
                lastScrimCustom = isCustomPhoto
                val peakTop = when {
                    isCustomPhoto && isNight -> 0xDC
                    isCustomPhoto -> 0xCC
                    isNight -> 0xB8
                    else -> 0xA6
                }
                val peakBot = when {
                    isCustomPhoto && isNight -> 0xE0
                    isCustomPhoto -> 0xD2
                    isNight -> 0xBE
                    else -> 0xAC
                }
                val topColors = intArrayOf(
                    (peakTop shl 24) or rgb,
                    (((peakTop * 64) / 100) shl 24) or rgb,
                    (((peakTop * 22) / 100) shl 24) or rgb,
                    0x00000000 or rgb
                )
                val botColors = intArrayOf(
                    0x00000000 or rgb,
                    (((peakBot * 22) / 100) shl 24) or rgb,
                    (((peakBot * 66) / 100) shl 24) or rgb,
                    (peakBot shl 24) or rgb
                )
                val stops = floatArrayOf(0f, 0.38f, 0.74f, 1f)
                topScrimPaint.shader = LinearGradient(0f, 0f, 0f, topH, topColors, stops, Shader.TileMode.CLAMP)
                bottomScrimPaint.shader = LinearGradient(0f, vh - botH, 0f, vh.toFloat(), botColors, stops, Shader.TileMode.CLAMP)
            }
            canvas.drawRect(0f, 0f, vw.toFloat(), topH, topScrimPaint)
            canvas.drawRect(0f, vh - botH, vw.toFloat(), vh.toFloat(), bottomScrimPaint)
        }

        fun drawBackdrop(canvas: Canvas, drawW: Int, drawH: Int) {
            if (drawW <= 0 || drawH <= 0) return
            if (darkCardTheme) {
                val mBmp = monetBgBitmap
                if (mBmp != null && !mBmp.isRecycled) {
                    updateCenterCropMatrix(drawW, drawH, mBmp)
                    canvas.drawBitmap(mBmp, drawMatrix, bmpPaint)
                    val customAlpha = ((veilPct.coerceIn(0, 95) * 242) / 100).coerceIn(0, 242)
                    if (customAlpha > 0) {
                        val tintBase = monetScheme?.scrimBase ?: if (isNight) 0x000D0F13 else 0x00F4F5F7
                        veilPaint.color = (customAlpha shl 24) or (tintBase and 0x00FFFFFF)
                        canvas.drawRect(0f, 0f, drawW.toFloat(), drawH.toFloat(), veilPaint)
                    }
                    drawAdaptiveEdgeScrims(canvas, drawW, drawH, isCustomPhoto = true)
                    return
                }
                canvas.drawRect(0f, 0f, drawW.toFloat(), drawH.toFloat(), darkCanvasPaint)
                val spec = patternSpec ?: DotLinePatternRenderer.buildSpec(
                    lastConfig,
                    monetScheme,
                    isNight,
                    resources.displayMetrics.density
                )
                if (spec.style != DxConfig.PATTERN_NONE) {
                    if (dotTileShader == null || lastPatternSpec != spec) {
                        dotTileBitmap = null
                        val built = DotLinePatternRenderer.createTileShader(spec, resources.displayMetrics.density)
                        dotTileBitmap = built?.first
                        dotTileShader = built?.second
                        lastPatternSpec = spec
                        dotGridPaint.shader = built?.second
                    }
                    if (dotTileShader != null) {
                        canvas.drawRect(0f, 0f, drawW.toFloat(), drawH.toFloat(), dotGridPaint)
                    }
                }
                return
            }

            val bmp = bitmap ?: return
            if (bmp.isRecycled) return
            updateCenterCropMatrix(drawW, drawH, bmp)
            canvas.drawBitmap(bmp, drawMatrix, bmpPaint)
            if (veilPct > 0) {
                canvas.drawRect(0f, 0f, drawW.toFloat(), drawH.toFloat(), veilPaint)
            }
            drawAdaptiveEdgeScrims(canvas, drawW, drawH, isCustomPhoto = true)
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            val w = b.width().takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
            val h = b.height().takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
            val saved = if (b.left != 0 || b.top != 0) {
                canvas.save().also { canvas.translate(b.left.toFloat(), b.top.toFloat()) }
            } else -1
            try {
                drawBackdrop(canvas, w, h)
            } finally {
                if (saved >= 0) canvas.restoreToCount(saved)
            }
        }

        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(colorFilter: ColorFilter?) = Unit
        @Suppress("OVERRIDE_DEPRECATION")
        override fun getOpacity(): Int = PixelFormat.OPAQUE
    }

    private class GlobalBgCanvasView(context: Context) : View(context) {
        private val painter = GlobalBgBackdropDrawable(context.resources)
        private var alignToWindow: Boolean = false
        private val winLoc = IntArray(2)

        fun setAlignToWindow(align: Boolean) {
            if (alignToWindow != align) {
                alignToWindow = align
                invalidate()
            }
        }

        fun update(
            bmp: Bitmap?,
            night: Boolean,
            veilPercent: Int,
            darkCard: Boolean = false,
            scheme: MaterialMonetScheme? = null,
            monetBmp: Bitmap? = null,
            edgeScrim: Boolean = true,
            wallpaperBlurLevel: Int = DxConfig.DEFAULT_WALLPAPER_BLUR_LEVEL
        ) {
            if (painter.update(bmp, night, veilPercent, darkCard, scheme, monetBmp, edgeScrim, wallpaperBlurLevel)) {
                invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) {
            val vw = width
            val vh = height
            if (vw <= 0 || vh <= 0) return
            var drawW = vw
            var drawH = vh
            val saved = if (alignToWindow) {
                val rw = rootView?.width?.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
                val rh = rootView?.height?.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
                getLocationInWindow(winLoc)
                drawW = rw
                drawH = rh
                canvas.save().also {
                    canvas.translate(-winLoc[0].toFloat(), -winLoc[1].toFloat())
                }
            } else {
                -1
            }
            try {
                painter.drawBackdrop(canvas, drawW, drawH)
            } finally {
                if (saved >= 0) canvas.restoreToCount(saved)
            }
        }
    }

    override fun installHooks(ctx: FeatureContext): Int {
        lastAssetLoader = ctx.assetLoader
        lastDataDir = ctx.dataDir
        lastConfig = ctx.config
        WeChatRealDataProvider.init(ctx.assetLoader, ctx.classLoader)
        if (currentPack == null) {
            reloadBackground(ctx.assetLoader, ctx.dataDir)
        }

        var hooks = 0

        ctx.anchor("global-bg.launcher-resume")?.executable?.let { exec ->
            ctx.hooker.hook(key, "dx.global-bg.launcher-resume", exec) { chain ->
                val result = chain.proceed()
                val act = chain.thisObject as? Activity
                if (act != null && ctx.config.isFeatureEnabled(key)) {
                    trackedActivities.add(act)
                    act.window?.decorView?.post {
                        try {
                            if (!act.isFinishing && !act.isDestroyed) {
                                applyToActivity(act, ctx.config)
                            }
                        } catch (t: Throwable) {
                            DxLog.e(TAG, "launcher-resume post error: ${t.message}", t)
                        }
                    }
                }
                result
            }
            hooks++
        }

        ctx.anchor("global-bg.bottom-tab-set-to")?.executable?.let { exec ->
            ctx.hooker.hook(key, "dx.global-bg.bottom-tab-set-to", exec) { chain ->
                val result = chain.proceed()
                val tabView = chain.thisObject as? View
                if (tabView != null && ctx.config.isFeatureEnabled(key)) {
                    val decor = tabView.rootView as? ViewGroup
                    if (decor != null) {
                        val isNight = isEffectiveDark(tabView.context)
                        val darkCard = isDarkCardTheme()
                        val tabIdx = (chain.args.getOrNull(0) as? Number)?.toInt() ?: -1
                        val st = navStateByDecor.computeIfAbsent(decor) { FloatingNavState() }
                        if (tabIdx in 0..3) {
                            st.selectedTab = tabIdx
                        }

                        val livePos = resolveLiveViewPagerScrollPos(st.viewPagerRef.get())
                        val isSliding = livePos != null && kotlin.math.abs(livePos - kotlin.math.round(livePos)) > 0.004f
                        syncFloatingNavBar(
                            decor,
                            isNight,
                            darkCard,
                            forcedTab = tabIdx,
                            fastSwipeOnly = isSliding,
                            preloadedScrollPos = livePos
                        )

                        st.pendingTabSweepRunnable?.let { tabView.removeCallbacks(it) }
                        val dp = tabView.resources.displayMetrics.density
                        val settledSweep = Runnable {
                            try {
                                val vp = st.viewPagerRef.get()
                                if (vp != null && vp.isAttachedToWindow) {
                                    val posNow = resolveLiveViewPagerScrollPos(vp)
                                    val stillMoving = posNow != null && kotlin.math.abs(posNow - kotlin.math.round(posNow)) > 0.004f
                                    if (!stillMoving) {
                                        clearNeutralBackgrounds(decor, vp, isNight, dp, depth = 1)
                                    }
                                }
                            } catch (_: Throwable) {
                            }
                        }
                        st.pendingTabSweepRunnable = settledSweep
                        tabView.postDelayed(settledSweep, 110L)
                    }
                }
                result
            }
            hooks++
        }

        com.example.dx.infra.DxActivityLifecycleHub.ensureInstalled(ctx.hooker)

        com.example.dx.infra.DxActivityLifecycleHub.registerOnCreate(
            id = "global_bg.lifecycle",
            priority = com.example.dx.infra.DxActivityLifecycleHub.PRIORITY_BACKDROP
        ) { act, _ ->
            if (ctx.config.isFeatureEnabled(key)) {
                val isSecurePay = isSecurePayCodeActivity(act)
                if (isSecurePay) {
                    securePayWindowActive = true
                    ensureSolidOpaqueWalletBackdrop(act)
                    act.window?.decorView?.post {
                        try {
                            if (!act.isFinishing && !act.isDestroyed) {
                                ensureSolidOpaqueWalletBackdrop(act)
                            }
                        } catch (_: Throwable) {
                        }
                    }
                } else if (shouldApplyToActivity(act)) {
                    ensurePreFrameBackdrop(act, ctx.config)
                }
            }
        }

        com.example.dx.infra.DxActivityLifecycleHub.registerBeforeResume(
            id = "global_bg.lifecycle",
            priority = com.example.dx.infra.DxActivityLifecycleHub.PRIORITY_BACKDROP
        ) { actBefore ->
            if (ctx.config.isFeatureEnabled(key)) {
                securePayWindowActive = isSecurePayCodeActivity(actBefore)
                if (securePayWindowActive) {
                    ensureSolidOpaqueWalletBackdrop(actBefore)
                }
            }
        }

        com.example.dx.infra.DxActivityLifecycleHub.registerOnResume(
            id = "global_bg.lifecycle",
            priority = com.example.dx.infra.DxActivityLifecycleHub.PRIORITY_BACKDROP
        ) { act ->
            if (ctx.config.isFeatureEnabled(key)) {
                if (act.javaClass.simpleName == "LauncherUI") {
                    (act.window?.decorView as? ViewGroup)?.let { d ->
                        navStateByDecor[d]?.let { st ->
                            st.isActivityResumed = true
                            st.lastActivityResumedMs = SystemClock.uptimeMillis()
                        }
                    }
                }
                val isSecurePay = isSecurePayCodeActivity(act)
                securePayWindowActive = isSecurePay
                if (isSecurePay) {
                    ensureSolidOpaqueWalletBackdrop(act)
                    act.window?.decorView?.post {
                        try {
                            if (!act.isFinishing && !act.isDestroyed) {
                                revertActivity(act)
                                ensureSolidOpaqueWalletBackdrop(act)
                            }
                        } catch (_: Throwable) {
                        }
                    }
                    act.window?.decorView?.postDelayed({
                        try {
                            if (!act.isFinishing && !act.isDestroyed) {
                                ensureSolidOpaqueWalletBackdrop(act)
                            }
                        } catch (_: Throwable) {
                        }
                    }, 150L)
                    if (isWalletOrPayActivity(act)) {
                        act.window?.decorView?.postDelayed({
                            try {
                                if (!act.isFinishing && !act.isDestroyed) {
                                    val dec = act.window?.decorView as? ViewGroup ?: return@postDelayed
                                    WeChatRealDataProvider.mirrorWalletFromActivity(act, dec)
                                }
                            } catch (_: Throwable) {
                            }
                        }, 650L)
                    }
                } else if (shouldApplyToActivity(act)) {
                    trackedActivities.add(act)

                    ensurePreFrameBackdrop(act, ctx.config)
                    act.window?.decorView?.post {
                        try {
                            if (act.isFinishing || act.isDestroyed) return@post
                            if (isSecurePayCodeActivity(act)) {
                                securePayWindowActive = true
                                revertActivity(act)
                                ensureSolidOpaqueWalletBackdrop(act)
                            } else {
                                applyToActivity(act, ctx.config)
                            }
                        } catch (t: Throwable) {
                            DxLog.e(TAG, "activity-resume post error (${act.javaClass.simpleName}): ${t.message}", t)
                        }
                    }
                }
            }
        }

        com.example.dx.infra.DxActivityLifecycleHub.registerOnPause(
            id = "global_bg.lifecycle",
            priority = com.example.dx.infra.DxActivityLifecycleHub.PRIORITY_BACKDROP
        ) { act ->
            if (act.javaClass.simpleName == "LauncherUI") {
                (act.window?.decorView as? ViewGroup)?.let { d ->
                    navStateByDecor[d]?.let { st ->
                        st.isActivityResumed = false
                        st.lastActivityPausedMs = SystemClock.uptimeMillis()

                        if (st.wasChatOpen) {
                            st.pendingExitSnapshot?.let { if (!it.isRecycled) it.recycle() }
                            st.pendingExitSnapshot = null
                        }
                    }
                }
            }
        }
        hooks++

        try {
            val actDispatch = Activity::class.java.getDeclaredMethod("dispatchTouchEvent", MotionEvent::class.java)
            actDispatch.isAccessible = true
            ctx.hooker.hook(key, "dx.global-bg.minus-one-swipe", actDispatch) { chain ->
                val act = chain.thisObject as? Activity
                val ev = chain.args.getOrNull(0) as? MotionEvent
                if (ev != null) {
                    lastTouchUptimeMs = SystemClock.uptimeMillis()
                }
                if (act != null && ev != null &&
                    ctx.config.isFeatureEnabled(key) &&
                    act.javaClass.simpleName == "LauncherUI" &&
                    !MinusOneDrawerOverlay.isShowing(act)
                ) {
                    val decor = act.window?.decorView as? ViewGroup
                    val state = decor?.let { navStateByDecor[it] }
                    if (decor != null && state != null) {
                        val dp = act.resources.displayMetrics.density
                        when (ev.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {

                                val navBar = state.navBarRef.get()
                                val screenH = act.resources.displayMetrics.heightPixels
                                val inDockZone = (navBar != null && (navBar.isPointInDockExclusionZone(ev.rawX, ev.rawY) || navBar.isScrubbing())) ||
                                    (navBar != null && navBar.visibility == View.VISIBLE && ev.rawY >= screenH - 118f * dp)
                                state.swipeEligible = !inDockZone && isStrictlyOnHomeTab0(decor, state)
                                state.swipeDownX = ev.rawX
                                state.swipeDownY = ev.rawY
                                state.swipeTriggered = false

                                if (state.wasChatOpen) {
                                    state.isTouchDownInChat = true
                                    val sbId = act.resources.getIdentifier("status_bar_height", "dimen", "android")
                                    val sbH = if (sbId > 0) act.resources.getDimensionPixelSize(sbId) else (32f * dp).toInt()
                                    if (ev.rawX < 120f * dp && ev.rawY < sbH + 88f * dp) {
                                        capturePendingChatExitSnapshot(state)
                                    }
                                }
                            }
                            MotionEvent.ACTION_MOVE -> {
                                val dockScrubbing = state.navBarRef.get()?.isScrubbing() == true
                                if (state.swipeEligible && !state.swipeTriggered && !dockScrubbing && isStrictlyOnHomeTab0(decor, state)) {
                                    val dx = ev.rawX - state.swipeDownX
                                    val dy = ev.rawY - state.swipeDownY

                                    if (dx > 48f * dp && dx > kotlin.math.abs(dy) * 1.55f) {
                                        state.swipeTriggered = true
                                        state.swipeEligible = false
                                        openMinusOneDrawer(decor)
                                        val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
                                        try {
                                            chain.proceed(arrayOf<Any?>(cancel))
                                        } finally {
                                            cancel.recycle()
                                        }
                                        return@hook true
                                    }
                                }
                            }
                            MotionEvent.ACTION_UP -> {
                                val dx = kotlin.math.abs(ev.rawX - state.swipeDownX)
                                val dy = kotlin.math.abs(ev.rawY - state.swipeDownY)
                                val canCaptureCardTap = state.swipeEligible ||
                                    (state.selectedTab == 0 && state.chatExitOverlayRef.get() != null)
                                if (canCaptureCardTap && !state.swipeTriggered && dx < 24f * dp && dy < 24f * dp) {

                                    captureTappedChatCardRect(decor, state, ev.rawX, ev.rawY, dp)
                                } else if (state.wasChatOpen && dx < 24f * dp && dy < 24f * dp) {

                                    val sbId = act.resources.getIdentifier("status_bar_height", "dimen", "android")
                                    val sbH = if (sbId > 0) act.resources.getDimensionPixelSize(sbId) else (32f * dp).toInt()
                                    val topBackLimitY = sbH + (72f * dp)
                                    if (ev.rawX < 108f * dp && ev.rawY < topBackLimitY) {
                                        state.userRequestedExitAtMs = SystemClock.uptimeMillis()
                                        capturePendingChatExitSnapshot(state, force = state.chatEnterAnimator?.isRunning == true)
                                        if (state.chatEnterAnimator?.isRunning == true && state.chatExitOverlayRef.get() == null) {
                                            val activeHost = state.chatHostRef.get() ?: findActiveTestTimeForChatting(decor)
                                            if (activeHost != null) {
                                                triggerChatExitTransition(decor, activeHost, state, ctx.config.getChatTransitionStyle(), dp)
                                            }
                                        }
                                    }
                                }
                                state.swipeEligible = false
                                state.swipeTriggered = false
                                state.isTouchDownInChat = false
                            }
                            MotionEvent.ACTION_CANCEL -> {
                                state.swipeEligible = false
                                state.swipeTriggered = false
                                state.isTouchDownInChat = false

                                val activeHost = state.chatHostRef.get()
                                val frosted = activeHost?.let { findChatFrostedChild(it) }
                                if (state.didInteractiveSwipeDrag && (frosted == null || frosted.left < (16 * dp).toInt())) {
                                    state.didInteractiveSwipeDrag = false
                                }
                            }
                        }
                    }
                }
                chain.proceed()
            }
            hooks++
        } catch (t: Throwable) {
            DxLog.w(TAG, "Activity.dispatchTouchEvent swipe hook skipped: ${t.message}")
        }

        try {
            val launcherCls = Class.forName("com.tencent.mm.ui.LauncherUI", false, ctx.classLoader)
            try {
                val lDispatch = launcherCls.getDeclaredMethod("dispatchKeyEvent", KeyEvent::class.java).apply {
                    isAccessible = true
                }
                ctx.hooker.hook(key, "dx.global-bg.minus-one-launcher-key", lDispatch) { chain ->
                    val act = chain.thisObject as? Activity
                    val ev = chain.args.getOrNull(0) as? KeyEvent
                    if (act != null && ev != null &&
                        ev.keyCode == KeyEvent.KEYCODE_BACK &&
                        ctx.config.isFeatureEnabled(key) &&
                        MinusOneDrawerOverlay.isShowing(act)
                    ) {
                        if (ev.action == KeyEvent.ACTION_UP) {
                            MinusOneDrawerOverlay.closeIfShowing(act)
                        }
                        return@hook true
                    }
                    chain.proceed()
                }
                hooks++
            } catch (t: Throwable) {
                DxLog.w(TAG, "LauncherUI.dispatchKeyEvent hook skipped: ${t.message}")
            }
            try {
                val lBack = launcherCls.getDeclaredMethod("onBackPressed").apply { isAccessible = true }
                ctx.hooker.hook(key, "dx.global-bg.minus-one-launcher-back", lBack) { chain ->
                    val act = chain.thisObject as? Activity
                    if (act != null &&
                        ctx.config.isFeatureEnabled(key) &&
                        MinusOneDrawerOverlay.isShowing(act)
                    ) {
                        MinusOneDrawerOverlay.closeIfShowing(act)
                        return@hook null
                    }
                    chain.proceed()
                }
                hooks++
            } catch (t: Throwable) {
                DxLog.w(TAG, "LauncherUI.onBackPressed hook skipped: ${t.message}")
            }
        } catch (t: Throwable) {
            DxLog.w(TAG, "LauncherUI back hook class load skipped: ${t.message}")
        }

        try {
            val actKey = Activity::class.java.getDeclaredMethod("dispatchKeyEvent", KeyEvent::class.java)
            actKey.isAccessible = true
            ctx.hooker.hook(key, "dx.global-bg.chat-exit-back", actKey) { chain ->
                val act = chain.thisObject as? Activity
                val ev = chain.args.getOrNull(0) as? KeyEvent
                if (act != null && ev != null &&
                    ev.keyCode == KeyEvent.KEYCODE_BACK &&
                    (ev.action == KeyEvent.ACTION_DOWN || ev.action == KeyEvent.ACTION_UP) &&
                    ctx.config.isFeatureEnabled(key) &&
                    act.javaClass.simpleName == "LauncherUI"
                ) {
                    if (MinusOneDrawerOverlay.isShowing(act)) {
                        if (ev.action == KeyEvent.ACTION_UP) {
                            MinusOneDrawerOverlay.closeIfShowing(act)
                        }
                        return@hook true
                    }
                    val decor = act.window?.decorView as? ViewGroup
                    val state = decor?.let { navStateByDecor[it] }
                    if (decor != null && state != null && state.wasChatOpen && state.chatExitOverlayRef.get() == null) {
                        state.userRequestedExitAtMs = SystemClock.uptimeMillis()
                        val enteringNow = state.chatEnterAnimator?.isRunning == true
                        capturePendingChatExitSnapshot(state, force = enteringNow)
                        if (enteringNow && ev.action == KeyEvent.ACTION_UP) {
                            val activeHost = state.chatHostRef.get() ?: findActiveTestTimeForChatting(decor)
                            if (activeHost != null) {
                                val dp = act.resources.displayMetrics.density
                                triggerChatExitTransition(decor, activeHost, state, ctx.config.getChatTransitionStyle(), dp)
                            }
                        }
                    }
                }
                chain.proceed()
            }
            hooks++
        } catch (t: Throwable) {
            DxLog.w(TAG, "Activity.dispatchKeyEvent hook skipped: ${t.message}")
        }

        try {
            val actBack = Activity::class.java.getDeclaredMethod("onBackPressed")
            actBack.isAccessible = true
            ctx.hooker.hook(key, "dx.global-bg.chat-exit-onback", actBack) { chain ->
                val act = chain.thisObject as? Activity
                if (act != null &&
                    ctx.config.isFeatureEnabled(key) &&
                    act.javaClass.simpleName == "LauncherUI"
                ) {
                    if (MinusOneDrawerOverlay.isShowing(act)) {
                        MinusOneDrawerOverlay.closeIfShowing(act)
                        return@hook null
                    }
                    val decor = act.window?.decorView as? ViewGroup
                    val state = decor?.let { navStateByDecor[it] }
                    if (decor != null && state != null && state.wasChatOpen && state.chatExitOverlayRef.get() == null) {
                        state.userRequestedExitAtMs = SystemClock.uptimeMillis()
                        val enteringNow = state.chatEnterAnimator?.isRunning == true
                        capturePendingChatExitSnapshot(state, force = enteringNow)
                        if (enteringNow) {
                            val activeHost = state.chatHostRef.get() ?: findActiveTestTimeForChatting(decor)
                            if (activeHost != null) {
                                val dp = act.resources.displayMetrics.density
                                triggerChatExitTransition(decor, activeHost, state, ctx.config.getChatTransitionStyle(), dp)
                            }
                        }
                    }
                }
                chain.proceed()
            }
            hooks++
        } catch (t: Throwable) {
            DxLog.w(TAG, "Activity.onBackPressed hook skipped: ${t.message}")
        }

        try {
            val startAnimM = View::class.java.getDeclaredMethod(
                "startAnimation",
                android.view.animation.Animation::class.java
            )
            startAnimM.isAccessible = true
            ctx.hooker.hook(key, "dx.global-bg.chat-start-anim", startAnimM) { chain ->
                val v = chain.thisObject as? View
                val anim = chain.args.getOrNull(0) as? android.view.animation.Animation
                if (v != null && anim != null && ctx.config.isFeatureEnabled(key)) {
                    val style = ctx.config.getChatTransitionStyle()
                    if (style != DxConfig.CHAT_ANIM_DEFAULT) {
                        val decor = v.rootView as? ViewGroup
                        val state = decor?.let { navStateByDecor[it] }
                        val isLauncher = decor != null && state != null &&
                            unwrapActivity(v.context)?.javaClass?.simpleName == "LauncherUI"
                        if (isLauncher && decor != null && state != null && state.isActivityResumed) {
                            val dp = v.resources.displayMetrics.density
                            val chatHost = resolveChatHostFromAnimTarget(v)
                            if (chatHost != null) {

                                val isShellTarget = isDirectChatShellView(v, chatHost)
                                val isLargeMeasured =
                                    v.width >= (decor.width * 0.85f).toInt() &&
                                    v.height >= (decor.height * 0.85f).toInt()
                                val isEnterSized =
                                    (v.width == 0 || v.width >= (decor.width * 0.85f).toInt()) &&
                                    (v.height == 0 || v.height >= (decor.height * 0.85f).toInt())
                                if (isShellTarget) {
                                    val now = SystemClock.uptimeMillis()
                                    val elapsed = now - state.chatEnteredAtMs
                                    val userAskedExit = (now - state.userRequestedExitAtMs) <= 650L
                                    if (!state.wasChatOpen && chatHost.visibility == View.VISIBLE && isEnterSized) {

                                        zeroAnimationDuration(anim)
                                        beginChatEnterTransition(decor, chatHost, state, style, dp)
                                    } else if (state.chatEnterAnimator?.isRunning == true) {

                                        if (isLargeMeasured &&
                                            containsTranslateAnimation(anim) &&
                                            state.chatExitOverlayRef.get() == null &&
                                            !state.didInteractiveSwipeDrag &&
                                            (userAskedExit || elapsed > 200L)
                                        ) {
                                            if (zeroAnimationDuration(anim)) {
                                                triggerChatExitTransition(decor, chatHost, state, style, dp)
                                            }
                                        } else {

                                            zeroAnimationDuration(anim)
                                        }
                                    } else if (state.wasChatOpen &&
                                        isLargeMeasured &&
                                        containsTranslateAnimation(anim) &&
                                        state.chatExitOverlayRef.get() == null &&
                                        !state.didInteractiveSwipeDrag &&
                                        (userAskedExit || elapsed > 180L)
                                    ) {

                                        if (zeroAnimationDuration(anim)) {
                                            triggerChatExitTransition(decor, chatHost, state, style, dp)
                                        }
                                    }
                                }
                            } else if ((state.wasChatOpen || state.chatEnterAnimator?.isRunning == true || state.chatExitOverlayRef.get() != null) &&
                                isHomeContainerAnimTarget(v, decor, state)
                            ) {

                                zeroAnimationDuration(anim)
                                if (v.translationX != 0f) v.translationX = 0f

                                val now = SystemClock.uptimeMillis()
                                val canInterruptHome = (now - state.userRequestedExitAtMs) <= 650L || (now - state.chatEnteredAtMs) > 220L
                                if (state.wasChatOpen &&
                                    state.chatExitOverlayRef.get() == null &&
                                    !state.didInteractiveSwipeDrag &&
                                    containsTranslateAnimation(anim) &&
                                    canInterruptHome
                                ) {
                                    val activeHost = state.chatHostRef.get() ?: findActiveTestTimeForChatting(decor)
                                    if (activeHost != null) {
                                        triggerChatExitTransition(decor, activeHost, state, style, dp)
                                    }
                                }
                            }
                        }
                    }
                }
                chain.proceed()
            }
            hooks++
        } catch (t: Throwable) {
            DxLog.w(TAG, "View.startAnimation chat hook skipped: ${t.message}")
        }

        try {
            val swipeCls = Class.forName("com.tencent.mm.ui.widget.SwipeBackLayout", false, ctx.classLoader)
            val computeScrollM = swipeCls.getDeclaredMethod("computeScroll")
            computeScrollM.isAccessible = true
            ctx.hooker.hook(key, "dx.global-bg.swipe-compute-scroll", computeScrollM) { chain ->
                val swipeView = chain.thisObject as? ViewGroup
                var decor: ViewGroup? = null
                var state: FloatingNavState? = null
                var chatHost: ViewGroup? = null
                if (swipeView != null && ctx.config.isFeatureEnabled(key)) {
                    val style = ctx.config.getChatTransitionStyle()
                    if (style != DxConfig.CHAT_ANIM_DEFAULT) {
                        val host = resolveChatHostFromAnimTarget(swipeView)
                        if (host != null) {
                            val d = host.rootView as? ViewGroup
                            val st = d?.let { navStateByDecor[it] }
                            if (d != null && st != null && unwrapActivity(host.context)?.javaClass?.simpleName == "LauncherUI") {
                                decor = d
                                state = st
                                chatHost = host
                                val now = SystemClock.uptimeMillis()
                                val canInterruptSwipe = (now - st.userRequestedExitAtMs) <= 650L || (now - st.chatEnteredAtMs) > 160L
                                if (st.isActivityResumed &&
                                    st.wasChatOpen &&
                                    st.chatExitOverlayRef.get() == null &&
                                    !st.isTouchDownInChat &&
                                    !st.didInteractiveSwipeDrag &&
                                    canInterruptSwipe
                                ) {
                                    val frosted = findChatFrostedChild(host)
                                    if (frosted != null && frosted.left > 0) {
                                        val dp = host.resources.displayMetrics.density
                                        triggerChatExitTransition(d, host, st, style, dp)
                                    }
                                }
                            }
                        }
                    }
                }
                val res = chain.proceed()
                val d = decor
                val st = state
                if (d != null && st != null) {
                    val enterRunning = st.chatEnterAnimator?.isRunning == true
                    val exitRunning = st.chatExitOverlayRef.get() != null
                    if (enterRunning || exitRunning) {
                        ensureHomeChainVisible(d, chatHost, st.nativeTabRef.get(), st)
                        keepHomeChromeVisible(st)
                    } else if (st.isActivityResumed &&
                        st.wasChatOpen &&
                        !st.isTouchDownInChat &&
                        !st.didInteractiveSwipeDrag &&
                        ((SystemClock.uptimeMillis() - st.userRequestedExitAtMs) <= 650L ||
                            (SystemClock.uptimeMillis() - st.chatEnteredAtMs) > 160L)
                    ) {
                        val host = chatHost
                        val frosted = host?.let { findChatFrostedChild(it) }
                        if (host != null && frosted != null && frosted.left > 0) {
                            val dp = host.resources.displayMetrics.density
                            triggerChatExitTransition(d, host, st, ctx.config.getChatTransitionStyle(), dp)
                            ensureHomeChainVisible(d, host, st.nativeTabRef.get(), st)
                            keepHomeChromeVisible(st)
                        }
                    }
                }
                res
            }
            hooks++
        } catch (t: Throwable) {
            DxLog.d(TAG, "SwipeBackLayout.computeScroll hook skipped: ${t.message}")
        }

        try {
            val launcherCls = Class.forName("com.tencent.mm.ui.LauncherUI", false, ctx.classLoader)
            var curCls: Class<*>? = launcherCls
            var onSwipeM: Method? = null
            while (curCls != null && onSwipeM == null) {
                onSwipeM = try {
                    curCls.getDeclaredMethod("onSwipe", Float::class.javaPrimitiveType)
                } catch (_: NoSuchMethodException) {
                    null
                }
                curCls = curCls.superclass
            }
            if (onSwipeM != null) {
                onSwipeM.isAccessible = true
                ctx.hooker.hook(key, "dx.global-bg.launcher-onswipe", onSwipeM) { chain ->
                    val act = chain.thisObject as? Activity
                    val pct = (chain.args.getOrNull(0) as? Number)?.toFloat() ?: 1f
                    var decor: ViewGroup? = null
                    var state: FloatingNavState? = null
                    if (act != null && ctx.config.isFeatureEnabled(key) && act.javaClass.simpleName == "LauncherUI") {
                        val style = ctx.config.getChatTransitionStyle()
                        if (style != DxConfig.CHAT_ANIM_DEFAULT) {
                            val d = act.window?.decorView as? ViewGroup
                            val st = d?.let { navStateByDecor[it] }
                            if (d != null && st != null) {
                                decor = d
                                state = st
                                val now = SystemClock.uptimeMillis()
                                val canInterruptOnSwipe = (now - st.userRequestedExitAtMs) <= 650L || (now - st.chatEnteredAtMs) > 160L
                                if (st.isActivityResumed &&
                                    st.wasChatOpen &&
                                    st.chatExitOverlayRef.get() == null &&
                                    !st.isTouchDownInChat &&
                                    !st.didInteractiveSwipeDrag &&
                                    pct > 0.001f && pct < 0.999f &&
                                    canInterruptOnSwipe
                                ) {
                                    val host = st.chatHostRef.get() ?: findActiveTestTimeForChatting(d)
                                    if (host != null) {
                                        val dp = act.resources.displayMetrics.density
                                        triggerChatExitTransition(d, host, st, style, dp)
                                    }
                                }
                            }
                        }
                    }
                    val res = chain.proceed()
                    val d = decor
                    val st = state
                    if (d != null && st != null &&
                        (st.chatEnterAnimator?.isRunning == true || st.chatExitOverlayRef.get() != null)
                    ) {
                        ensureHomeChainVisible(d, st.chatHostRef.get(), st.nativeTabRef.get(), st)
                        keepHomeChromeVisible(st)
                    }
                    res
                }
                hooks++
            }
        } catch (t: Throwable) {
            DxLog.d(TAG, "LauncherUI.onSwipe hook skipped: ${t.message}")
        }

        try {
            val ttfcCls = Class.forName("com.tencent.mm.ui.tools.TestTimeForChatting", false, ctx.classLoader)
            val setVisM = ttfcCls.getDeclaredMethod("setVisibility", Int::class.javaPrimitiveType)
            setVisM.isAccessible = true
            ctx.hooker.hook(key, "dx.global-bg.chat-set-vis", setVisM) { chain ->
                val chatHost = chain.thisObject as? ViewGroup
                val newVis = (chain.args.getOrNull(0) as? Number)?.toInt() ?: View.VISIBLE
                if (chatHost != null && ctx.config.isFeatureEnabled(key)) {
                    val style = ctx.config.getChatTransitionStyle()
                    if (style != DxConfig.CHAT_ANIM_DEFAULT &&
                        newVis != View.VISIBLE &&
                        chatHost.visibility == View.VISIBLE &&
                        chatHost.childCount > 0
                    ) {
                        val decor = chatHost.rootView as? ViewGroup
                        val state = decor?.let { navStateByDecor[it] }
                        if (decor != null && state != null && state.isActivityResumed && state.wasChatOpen && state.chatExitOverlayRef.get() == null) {
                            val dp = chatHost.resources.displayMetrics.density
                            triggerChatExitTransition(decor, chatHost, state, style, dp)
                        }
                    }
                }
                chain.proceed()
            }
            hooks++
        } catch (_: NoSuchMethodException) {

        } catch (t: Throwable) {
            DxLog.d(TAG, "TestTimeForChatting.setVisibility hook skipped: ${t.message}")
        }

        try {
            val muteCls = Class.forName("com.tencent.mm.plugin.story.ui.view.StoryMuteView", false, ctx.classLoader)
            val mSetVis = View::class.java.getDeclaredMethod("setVisibility", Int::class.javaPrimitiveType).apply { isAccessible = true }
            val ownSetVis = try {
                muteCls.getDeclaredMethod("setVisibility", Int::class.javaPrimitiveType).apply { isAccessible = true }
            } catch (_: NoSuchMethodException) {
                null
            }
            if (ownSetVis != null) {
                ctx.hooker.hook(key, "dx.global-bg.story-mute-vis", ownSetVis) { chain ->
                    if (ctx.config.isFeatureEnabled(key)) {
                        return@hook chain.proceed(arrayOf<Any?>(View.GONE))
                    }
                    chain.proceed()
                }
                hooks++
            }
            val ownDispatchDraw = try {
                muteCls.getDeclaredMethod("dispatchDraw", Canvas::class.java).apply { isAccessible = true }
            } catch (_: NoSuchMethodException) {
                null
            }
            if (ownDispatchDraw != null) {
                ctx.hooker.hook(key, "dx.global-bg.story-mute-draw", ownDispatchDraw) { chain ->
                    if (ctx.config.isFeatureEnabled(key)) {
                        (chain.thisObject as? View)?.let { v ->
                            if (v.alpha != 0f) v.alpha = 0f
                            if (v.visibility != View.GONE) v.visibility = View.GONE
                        }
                        return@hook null
                    }
                    chain.proceed()
                }
                hooks++
            }
            val ownOnDraw = try {
                muteCls.getDeclaredMethod("onDraw", Canvas::class.java).apply { isAccessible = true }
            } catch (_: NoSuchMethodException) {
                null
            }
            if (ownOnDraw != null) {
                ctx.hooker.hook(key, "dx.global-bg.story-mute-ondraw", ownOnDraw) { chain ->
                    if (ctx.config.isFeatureEnabled(key)) {
                        (chain.thisObject as? View)?.let { v ->
                            if (v.alpha != 0f) v.alpha = 0f
                            if (v.visibility != View.GONE) v.visibility = View.GONE
                        }
                        return@hook null
                    }
                    chain.proceed()
                }
                hooks++
            }

            val ownOnLayout = try {
                muteCls.getDeclaredMethod(
                    "onLayout",
                    Boolean::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType
                ).apply { isAccessible = true }
            } catch (_: NoSuchMethodException) {
                null
            }
            if (ownOnLayout != null) {
                ctx.hooker.hook(key, "dx.global-bg.story-mute-layout", ownOnLayout) { chain ->
                    val res = chain.proceed()
                    if (ctx.config.isFeatureEnabled(key)) {
                        (chain.thisObject as? View)?.let { v ->
                            if (v.alpha != 0f) v.alpha = 0f
                            if (v.visibility != View.GONE) v.visibility = View.GONE
                        }
                    }
                    res
                }
                hooks++
            }

            for ((idx, ctor) in muteCls.declaredConstructors.withIndex()) {
                ctor.isAccessible = true
                ctx.hooker.hook(key, "dx.global-bg.story-mute-ctor-$idx", ctor) { chain ->
                    val res = chain.proceed()
                    try {
                        if (ctx.config.isFeatureEnabled(key)) {
                            val v = chain.thisObject as? View
                            if (v != null) {
                                v.visibility = View.GONE
                                v.alpha = 0f
                                v.scaleX = 0f
                                v.scaleY = 0f
                            }
                        }
                    } catch (_: Throwable) {
                    }
                    res
                }
                hooks++
            }
        } catch (t: Throwable) {
            DxLog.d(TAG, "StoryMuteView hook skipped: ${t.message}")
        }

        try {
            val gradBgCls = Class.forName(
                "com.tencent.mm.dynamicbackground.view.GradientColorBackgroundView",
                false,
                ctx.classLoader
            )
            val mOnDraw = gradBgCls.getDeclaredMethod("onDraw", Canvas::class.java).apply { isAccessible = true }
            ctx.hooker.hook(key, "dx.global-bg.purple-grad-ondraw", mOnDraw) { chain ->
                if (ctx.config.isFeatureEnabled(key)) {
                    return@hook null
                }
                chain.proceed()
            }
            hooks++
        } catch (t: Throwable) {
            DxLog.d(TAG, "GradientColorBackgroundView#onDraw hook skipped: ${t.message}")
        }

        SettingsEntry.customPlusMenuPresenter = { act, entries, onSelect ->
            if (ctx.config.isFeatureEnabled(key)) {
                val darkCard = isDarkCardTheme(ctx.config)
                val scheme = if (darkCard) resolveMonetScheme(act, ctx.config) else null
                val effectiveDark = scheme?.isDark ?: isNightMode(act)
                val leftHanded = ctx.config.isGlobalBgLeftHanded()
                val augmented = ArrayList<SettingsEntry.PlusMenuEntry>(entries.size + 1)
                augmented.addAll(entries)
                if (augmented.none { it.nativeIndex == MonetPlusSpeedDialOverlay.MENU_ID_PRIVACY_BLUR }) {
                    augmented.add(buildPrivacyPlusEntry())
                }
                MonetPlusSpeedDialOverlay.show(act, augmented, scheme, effectiveDark, leftHanded) { chosen ->
                    if (chosen.nativeIndex == MonetPlusSpeedDialOverlay.MENU_ID_PRIVACY_BLUR) {
                        togglePrivacyBlurFromUi(act, ctx.config)
                    } else {
                        onSelect(chosen)
                    }
                }
            } else {
                false
            }
        }
        SettingsEntry.customNativePlusFallback = { act ->
            val decor = act.window?.decorView as? ViewGroup
            if (decor != null) triggerNativeHomePlus(decor, allowFallbackOverlay = false) else false
        }

        try {
            val phoneWinCls = Class.forName("com.android.internal.policy.PhoneWindow")
            val mSetNavColor = phoneWinCls.getDeclaredMethod("setNavigationBarColor", Int::class.javaPrimitiveType)
                .apply { isAccessible = true }
            ctx.hooker.hook(key, "dx.global-bg.phonewin-nav-color", mSetNavColor) { chain ->
                if (ctx.config.isFeatureEnabled(key) && !securePayWindowActive) {
                    val color = (chain.args.getOrNull(0) as? Number)?.toInt() ?: 0
                    if (color != Color.TRANSPARENT && isNeutralColor(color)) {
                        val win = chain.thisObject as? android.view.Window
                        val act = unwrapActivity(win?.context)
                        if (act == null || shouldApplyToActivity(act)) {
                            return@hook chain.proceed(arrayOf<Any?>(Color.TRANSPARENT))
                        }
                    }
                }
                chain.proceed()
            }
            hooks++
        } catch (t: Throwable) {
            DxLog.d(TAG, "PhoneWindow.setNavigationBarColor hook skipped: ${t.message}")
        }

        DotLinePopupMenuEngine.install(ctx.config, ctx.hooker)

        com.example.dx.feature.sns.MomentsCardEngine.install(ctx.config, ctx.hooker, ctx.classLoader)

        com.example.dx.feature.profileId.FriendProfileEngine.install(ctx.config, ctx.hooker, ctx.classLoader)
        com.example.dx.feature.profileId.ChatroomInfoEngine.install(ctx.config, ctx.hooker, ctx.classLoader)

        refreshAllLiveActivities(ctx.config)
        return hooks
    }

    override fun revert(ctx: FeatureContext) {
        com.example.dx.infra.DxActivityLifecycleHub.unregister("global_bg.lifecycle")
        SettingsEntry.customPlusMenuPresenter = null
        SettingsEntry.customNativePlusFallback = null
        super.revert(ctx)
        val acts = synchronized(trackedActivities) { trackedActivities.toList() }
        for (act in acts) {
            if (!act.isFinishing && !act.isDestroyed) {
                act.runOnUiThread { revertActivity(act) }
            }
        }
        modifiedViews.clear()
        extraBgHosts.clear()
        navStateByDecor.clear()
        listsByDecor.clear()
        barsByDecor.clear()
    }
}
