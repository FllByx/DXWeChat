package com.example.dx.ui.panel

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.Window
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import com.example.dx.feature.ApplyResult
import com.example.dx.feature.DxFeature
import com.example.dx.feature.FeatureManager
import com.example.dx.feature.bubbleTheme.BubbleThemeFeature
import com.example.dx.feature.globalBg.GlobalBgFeature
import com.example.dx.feature.globalBg.MaterialMonetPalette
import com.example.dx.feature.globalBg.MaterialMonetScheme
import com.example.dx.ui.DotLineGlyph
import com.example.dx.ui.DotLineIconView
import com.example.dx.ui.components.DotLineNumberFlowView
import com.example.dx.ui.components.DotLineSonnerHost
import com.example.dx.ui.components.DxCommandScore
import com.example.dx.feature.profileId.OpenInfoFeature
import com.example.dx.feature.personal.DxInAppEduImporter
import com.example.dx.feature.personal.PersonalDataStore
import com.example.dx.feature.personal.MePersonalHubDialogs
import com.example.dx.feature.personal.MePersonalHubEngine
import com.example.dx.infra.DxStealthCleanup
import com.example.dx.feature.sns.SnsNoDeleteFeature
import com.example.dx.infra.Diagnostics
import com.example.dx.infra.ChatInputEffectsEngine
import com.example.dx.infra.DxConfig
import com.example.dx.infra.DxConfigShareCodec
import com.example.dx.infra.DxConstants
import com.example.dx.infra.DxFontManager
import com.example.dx.infra.DxLog
import com.example.dx.infra.DxThemePackEngine
import com.example.dx.infra.PrivacyBlurEngine
import com.example.dx.infra.TabPurifyEngine
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DxPanelDialog {

    private enum class Page {
        HOME,
        APPEARANCE,
        APPEARANCE_THEME,
        APPEARANCE_CARDS,
        APPEARANCE_WALLPAPER,
        APPEARANCE_CHROME,
        APPEARANCE_FONT,
        CHAT, MOMENTS, PURIFY, FEATURES, MISC, ABOUT
    }

    private const val DOTLINE_PHILOSOPHY = "通过简单的卡片，线条布局框架，来实现界面的美化与提高可读性"
    private const val AUTHOR_NAME = "阿詀"
    private const val COAUTHOR_ANTIGRAVITY = "Antigravity"
    private const val COAUTHOR_XIAOTENGQUAN = "小藤泉"
    private const val COAUTHOR_TONG = "恸"
    private const val ASSET_AUTHOR_AVATAR = "about/author_avatar.png"
    private const val ASSET_COAUTHOR_AVATAR = "about/coauthor_avatar.png"
    private const val ASSET_COAUTHOR_XIAOTENGQUAN = "about/coauthor_xiaotengquan.png"
    private const val ASSET_COAUTHOR_TONG = "about/coauthor_tong.png"
    private const val ASSET_REWARD_QR = "about/reward_qr.png"

    @Volatile private var cachedAuthorAvatar: Bitmap? = null
    @Volatile private var cachedCoauthorAvatar: Bitmap? = null
    @Volatile private var cachedXiaoTengQuanAvatar: Bitmap? = null
    @Volatile private var cachedTongAvatar: Bitmap? = null
    @Volatile private var cachedRewardQr: Bitmap? = null

    private data class LogExportResult(
        val success: Boolean,
        val locationLabel: String,
        val displayPath: String,
        val errorDetail: String? = null,
        val rawPayload: String = "",
        val contentUri: Uri? = null,
        val fileName: String = ""
    )

    fun show(activity: Activity, featureManager: FeatureManager) {

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            statusBarColor = Color.TRANSPARENT
            navigationBarColor = Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                isNavigationBarContrastEnforced = false
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                attributes = attributes.apply {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }

        val dp = activity.resources.displayMetrics.density
        val dpPx: (Int) -> Int = { v -> (v * dp).toInt() }
        val statusBarH = getSystemBarHeight(activity, "status_bar_height", dpPx(32))
        val navBarH = getSystemBarHeight(activity, "navigation_bar_height", dpPx(20))

        var currentPage = Page.HOME
        var activeScheme: MaterialMonetScheme = GlobalBgFeature.resolveMonetScheme(activity, featureManager.config)
        var palette: MiuiPalette = MiuiPalette.fromMonet(activeScheme)

        val dialogOverlay = FrameLayout(activity).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            clipChildren = false
            clipToPadding = false
        }
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setPadding(dpPx(15), statusBarH + dpPx(6), dpPx(15), navBarH + dpPx(4))
        }
        val sonnerHost = DotLineSonnerHost(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ).apply {
                bottomMargin = navBarH + dpPx(6)
            }
        }
        dialogOverlay.addView(root)
        dialogOverlay.addView(sonnerHost)

        fun showSonner(
            msg: String,
            tone: DotLineSonnerHost.Tone = DotLineSonnerHost.Tone.INFO,
            actionLabel: String? = null,
            onAction: (() -> Unit)? = null
        ) {
            sonnerHost.show(msg, palette, tone = tone, actionLabel = actionLabel, onAction = onAction)
        }

        val headerContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dpPx(4) }
        }
        root.addView(headerContainer)

        val warningContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dpPx(4) }
        }
        root.addView(warningContainer)

        val pageStage = FrameLayout(activity).apply {
            clipChildren = true
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        val contentScroll = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_ALWAYS
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val contentBox = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dpPx(8))
        }
        contentScroll.addView(contentBox)
        pageStage.addView(contentScroll)
        root.addView(pageStage)

        lateinit var renderAll: () -> Unit
        lateinit var openCommandSearch: () -> Unit
        var switchAnimLockUntilMs = 0L
        var animateNextStagger = true
        var lastEnabledBadgeCount = -1
        val deferredRenderRunnable = Runnable {
            if (dialog.isShowing) renderAll()
        }
        var pageTransitionAnim: ValueAnimator? = null
        var ghostView: ImageView? = null
        var ghostBitmap: Bitmap? = null
        var dialogClosing = false

        fun cleanupGhost() {
            ghostView?.let { gv ->
                pageStage.removeView(gv)
            }
            ghostView = null
            ghostBitmap?.let { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
            ghostBitmap = null
        }

        fun attachPressFeedback(target: View, downScale: Float = 0.96f) {
            target.setOnTouchListener { v, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.animate().cancel()
                        v.animate().scaleX(downScale).scaleY(downScale)
                            .setDuration(85L)
                            .setInterpolator(DecelerateInterpolator(1.8f))
                            .start()
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.animate().cancel()
                        v.animate().scaleX(1f).scaleY(1f)
                            .setDuration(155L)
                            .setInterpolator(PathInterpolator(0.22f, 1.25f, 0.36f, 1f))
                            .start()
                    }
                }
                false
            }
        }

        fun dismissWithAnimation() {
            if (dialogClosing) return
            dialogClosing = true
            pageTransitionAnim?.cancel()
            cleanupGhost()
            root.animate().cancel()
            root.animate()
                .alpha(0f)
                .translationY(dpPx(20).toFloat())
                .scaleX(0.98f)
                .scaleY(0.98f)
                .setDuration(165L)
                .setInterpolator(DecelerateInterpolator(1.7f))
                .withEndAction {
                    try {
                        if (dialog.isShowing) dialog.dismiss()
                    } catch (_: Throwable) {
                    }
                }
                .start()
        }

        fun captureScrollSnapshot(): Bitmap? {
            val w = contentScroll.width
            val h = contentScroll.height
            if (w <= 0 || h <= 0) return null
            return try {
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                canvas.translate(-contentScroll.scrollX.toFloat(), -contentScroll.scrollY.toFloat())
                contentScroll.draw(canvas)
                bmp
            } catch (_: Throwable) {
                null
            }
        }

        fun triggerExportAndShareLog(triggerBtn: TextView? = null, idleLabel: String = "发送日志") {
            triggerBtn?.isEnabled = false
            triggerBtn?.text = "正在准备日志..."
            val appCtx = activity.applicationContext ?: activity
            Thread({
                val result = exportErrorLogToDownloads(appCtx, featureManager)
                activity.runOnUiThread {
                    triggerBtn?.isEnabled = true
                    triggerBtn?.text = idleLabel
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        shareLogResultViaSystemChooser(activity, result)
                    }
                }
            }, "dx-log-share").start()
        }

        fun parentPageOf(p: Page): Page = when (p) {
            Page.APPEARANCE_THEME,
            Page.APPEARANCE_CARDS,
            Page.APPEARANCE_WALLPAPER,
            Page.APPEARANCE_CHROME,
            Page.APPEARANCE_FONT -> Page.APPEARANCE
            else -> Page.HOME
        }

        fun pageDepth(p: Page): Int = when (p) {
            Page.HOME -> 0
            Page.APPEARANCE_THEME,
            Page.APPEARANCE_CARDS,
            Page.APPEARANCE_WALLPAPER,
            Page.APPEARANCE_CHROME,
            Page.APPEARANCE_FONT -> 2
            else -> 1
        }

        fun navigateTo(page: Page) {
            if (currentPage == page) return
            val prevPage = currentPage
            val isPush = pageDepth(page) > pageDepth(prevPage)
            val dir = if (isPush) 1f else -1f

            pageTransitionAnim?.cancel()
            cleanupGhost()

            val snap = captureScrollSnapshot()
            if (snap != null) {
                ghostBitmap = snap
                val gv = ImageView(activity).apply {
                    setImageBitmap(snap)
                    scaleType = ImageView.ScaleType.MATRIX
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
                ghostView = gv
                pageStage.addView(gv)
            }

            switchAnimLockUntilMs = 0L
            currentPage = page
            renderAll()
            contentScroll.scrollTo(0, 0)

            val stageW = (pageStage.width.takeIf { it > 0 }
                ?: activity.resources.displayMetrics.widthPixels).toFloat()
            val inStartX = if (isPush) stageW * 0.28f else -stageW * 0.18f
            val outEndX = if (isPush) -stageW * 0.20f else stageW * 0.26f

            contentScroll.translationX = inStartX
            contentScroll.alpha = 0f

            headerContainer.animate().cancel()
            headerContainer.translationX = dpPx(14).toFloat() * dir
            headerContainer.alpha = 0.38f
            headerContainer.animate()
                .translationX(0f)
                .alpha(1f)
                .setDuration(220L)
                .setInterpolator(PathInterpolator(0.20f, 0.92f, 0.25f, 1f))
                .start()

            val staggerCount = minOf(contentBox.childCount, 6)
            for (i in 0 until staggerCount) {
                val child = contentBox.getChildAt(i) ?: continue
                child.animate().cancel()
                child.translationY = dpPx(10).toFloat()
                child.animate()
                    .translationY(0f)
                    .setStartDelay(i * 18L)
                    .setDuration(220L)
                    .setInterpolator(DecelerateInterpolator(2.0f))
                    .start()
            }

            val activeGhost = ghostView
            var animCancelled = false
            pageTransitionAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = if (isPush) 245L else 225L
                interpolator = PathInterpolator(0.20f, 0.92f, 0.25f, 1f)
                addUpdateListener { anim ->
                    val t = anim.animatedValue as Float
                    contentScroll.translationX = inStartX * (1f - t)
                    contentScroll.alpha = (t * 1.25f).coerceIn(0f, 1f)
                    activeGhost?.let { gv ->
                        gv.translationX = outEndX * t
                        gv.alpha = (1f - t * 1.35f).coerceIn(0f, 1f)
                    }
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationCancel(animation: Animator) {
                        animCancelled = true
                    }

                    override fun onAnimationEnd(animation: Animator) {
                        if (!animCancelled) {
                            contentScroll.translationX = 0f
                            contentScroll.alpha = 1f
                            cleanupGhost()
                        }
                    }
                })
                start()
            }
        }

        fun modeDisplayLabel(cfg: DxConfig, scheme: MaterialMonetScheme): String = when (cfg.getGlobalBgMonetMode()) {
            DxConfig.MONET_MODE_LIGHT -> "浅色"
            DxConfig.MONET_MODE_AUTO -> if (scheme.isDark) "跟随系统 · 深色" else "跟随系统 · 浅色"
            else -> "深色"
        }

        fun syncSystemBarAppearance() {
            val win = dialog.window ?: return
            if (win.peekDecorView() == null) return
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    win.setDecorFitsSystemWindows(false)
                    val lightBars = if (activeScheme.isDark) 0 else (
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                        )
                    win.insetsController?.setSystemBarsAppearance(
                        lightBars,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                    )
                } else {
                    @Suppress("DEPRECATION")
                    var flags = View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    if (!activeScheme.isDark) {
                        @Suppress("DEPRECATION")
                        flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                    }
                    @Suppress("DEPRECATION")
                    win.decorView.systemUiVisibility = flags
                }
            } catch (_: Throwable) {
            }
        }

        fun refreshChrome() {
            activeScheme = GlobalBgFeature.resolveMonetScheme(activity, featureManager.config)
            palette = MiuiPalette.fromMonet(activeScheme)
            syncSystemBarAppearance()

            val bgBmp = GlobalBgFeature.resolveMonetBgBitmap(activeScheme, featureManager.assetLoader, featureManager.config)
            val patSpec = com.example.dx.feature.globalBg.DotLinePatternRenderer.buildSpec(
                featureManager.config,
                activeScheme,
                activeScheme.isDark,
                dp
            )
            root.background = MiuiWidgets.monetSheetBg(
                bitmap = bgBmp,
                fallbackColor = activeScheme.canvasSurface,
                radiusPx = 0f,
                strokeColor = 0,
                strokePx = 0f,
                patternSpec = patSpec,
                dp = dp
            )

            headerContainer.removeAllViews()
            val header = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpPx(2), dpPx(1), dpPx(2), dpPx(3))
            }

            val isSubPage = currentPage != Page.HOME
            if (isSubPage) {
                val backBtn = FrameLayout(activity).apply {
                    background = MiuiWidgets.roundedBg(palette.cardBg, dpPx(17).toFloat(), palette.divider, dpPx(1))
                    layoutParams = LinearLayout.LayoutParams(dpPx(34), dpPx(34)).apply {
                        marginEnd = dpPx(10)
                    }
                    addView(DotLineIconView(activity, DotLineGlyph.BACK, palette.textPrimary).apply {
                        layoutParams = FrameLayout.LayoutParams(dpPx(17), dpPx(17), Gravity.CENTER)
                    })
                    attachPressFeedback(this, 0.88f)
                    setOnClickListener { navigateTo(parentPageOf(currentPage)) }
                }
                header.addView(backBtn)
            } else {
                val emblem = ImageView(activity).apply {
                    setImageDrawable(MiuiIcons.createHeaderBadge(dp, palette))
                    layoutParams = LinearLayout.LayoutParams(dpPx(34), dpPx(34)).apply {
                        marginEnd = dpPx(10)
                    }
                }
                header.addView(emblem)
            }

            val titleCol = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val titleRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            titleRow.addView(TextView(activity).apply {
                text = when (currentPage) {
                    Page.HOME -> "DX"
                    Page.APPEARANCE -> "点线外观"
                    Page.APPEARANCE_THEME -> "明暗与强调色"
                    Page.APPEARANCE_CARDS -> "卡片、线条与头像"
                    Page.APPEARANCE_WALLPAPER -> "壁纸与几何底纹"
                    Page.APPEARANCE_CHROME -> "首页顶栏与底部 Dock"
                    Page.APPEARANCE_FONT -> "全局字体"
                    Page.CHAT -> "聊天"
                    Page.MOMENTS -> "朋友圈"
                    Page.PURIFY -> "净化"
                    Page.FEATURES -> "功能"
                    Page.MISC -> "杂项"
                    Page.ABOUT -> "关于 DX"
                }
                textSize = 19.5f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
            })
            if (currentPage == Page.HOME) {
                titleRow.addView(TextView(activity).apply {
                    text = "点线 UI"
                    textSize = 10f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(palette.textPrimary)
                    setPadding(dpPx(7), dpPx(2), dpPx(7), dpPx(2))
                    background = MiuiWidgets.roundedBg(palette.cardBg, dpPx(8).toFloat(), palette.divider, dpPx(1))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginStart = dpPx(7) }
                })
            }
            titleCol.addView(titleRow)
            titleCol.addView(TextView(activity).apply {
                text = when (currentPage) {
                    Page.HOME -> "v${DxConstants.MODULE_VERSION} · ${activeScheme.displayName} · ${modeDisplayLabel(featureManager.config, activeScheme)}"
                    Page.APPEARANCE -> "按分类管理配色、卡片、壁纸、顶底栏与字体"
                    Page.APPEARANCE_THEME -> "浅色 / 深色 / 跟随系统 · 9 套强调色与自定义 RGB"
                    Page.APPEARANCE_CARDS -> "描边强度、卡片透明度、圆角、头像弧度与首页布局"
                    Page.APPEARANCE_WALLPAPER -> "7 种免重载几何底纹 DIY 与自定义相册壁纸"
                    Page.APPEARANCE_CHROME -> "三胶囊 Banner 精调、天气课程提醒、负一屏与底栏"
                    Page.APPEARANCE_FONT -> "系统默认字体与自定义 TTF / OTF 字体库"
                    Page.CHAT -> "聊天胶囊与透明透视、防撤回、动效与快捷交互"
                    Page.MOMENTS -> "朋友圈卡片、朋友主页与历史缓存恢复"
                    Page.PURIFY -> "去广告、静音净化与隐私防窥保护"
                    Page.FEATURES -> "资料 ID 复制、直达详情与原图增强"
                    Page.MISC -> "DEX 扫描、日志导出与运行状态检查"
                    Page.ABOUT -> "v${DxConstants.MODULE_VERSION} · 点线 UI 微信增强插件"
                }
                textSize = 11f
                setTextColor(palette.textSecondary)
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(0, dpPx(1), 0, 0)
            })
            val searchBtn = FrameLayout(activity).apply {
                background = MiuiWidgets.roundedBg(palette.cardBg, dpPx(17).toFloat(), palette.divider, dpPx(1))
                layoutParams = LinearLayout.LayoutParams(dpPx(34), dpPx(34)).apply {
                    marginEnd = dpPx(7)
                }
                addView(DotLineIconView(activity, DotLineGlyph.SEARCH, palette.textPrimary).apply {
                    layoutParams = FrameLayout.LayoutParams(dpPx(16), dpPx(16), Gravity.CENTER)
                })
                attachPressFeedback(this, 0.88f)
                setOnClickListener { openCommandSearch() }
            }
            val closeBtn = FrameLayout(activity).apply {
                background = MiuiWidgets.roundedBg(palette.cardBg, dpPx(17).toFloat(), palette.divider, dpPx(1))
                layoutParams = LinearLayout.LayoutParams(dpPx(34), dpPx(34))
                addView(DotLineIconView(activity, DotLineGlyph.PLUS, palette.textPrimary).apply {
                    rotation = 45f
                    layoutParams = FrameLayout.LayoutParams(dpPx(17), dpPx(17), Gravity.CENTER)
                })
                attachPressFeedback(this, 0.88f)
                setOnClickListener { dismissWithAnimation() }
            }
            header.addView(titleCol)
            header.addView(searchBtn)
            header.addView(closeBtn)
            headerContainer.addView(header)
        }

        fun renderWarningBanner() {
            warningContainer.removeAllViews()
            if (currentPage != Page.HOME && currentPage != Page.MISC) {
                warningContainer.visibility = View.GONE
                return
            }
            val failures = featureManager.featureState.allFailures(
                featureManager.features.map { it.key }
            )
            if (failures.isEmpty()) {
                warningContainer.visibility = View.GONE
                return
            }
            warningContainer.visibility = View.VISIBLE
            val card = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpPx(14), dpPx(12), dpPx(14), dpPx(12))
                background = MiuiWidgets.roundedBg(
                    palette.warnBg,
                    dpPx(16).toFloat(),
                    palette.warnStroke,
                    dpPx(1)
                )
            }
            card.addView(TextView(activity).apply {
                text = "已自动保护关闭 ${failures.size} 项异常功能"
                textSize = 13.5f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.warnText)
            })
            val clearRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dpPx(8), 0, 0)
            }
            clearRow.addView(MiuiWidgets.makeChip(
                activity, "发送日志", selected = true, palette = palette, dpPx = dpPx, solidPrimary = true
            ) {
                triggerExportAndShareLog(null, "发送日志")
            }.apply {
                (layoutParams as? LinearLayout.LayoutParams)?.marginEnd = dpPx(8)
            })
            clearRow.addView(MiuiWidgets.makeChip(
                activity, "清除提示", selected = true, palette = palette, dpPx = dpPx
            ) {
                failures.keys.forEach { featureManager.featureState.clearFailure(it) }
                renderAll()
            })
            card.addView(clearRow)
            warningContainer.addView(card)
        }

        fun showTextInputDialog(
            title: String,
            hint: String,
            currentValue: String,
            defaultValue: String,
            onSave: (String) -> Unit
        ) {
            val inputDialog = Dialog(activity)
            inputDialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
            inputDialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

            val sheet = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpPx(18), dpPx(18), dpPx(18), dpPx(16))
                background = MiuiWidgets.roundedBg(
                    activeScheme.cardSurface,
                    dpPx(22).toFloat(),
                    palette.divider,
                    dpPx(1)
                )
            }
            sheet.addView(TextView(activity).apply {
                text = title
                textSize = 17f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
                setPadding(0, 0, 0, dpPx(10))
            })
            val edit = EditText(activity).apply {
                setText(currentValue)
                setHint(hint)
                setTextColor(palette.textPrimary)
                setHintTextColor(palette.textSecondary)
                textSize = 14f
                inputType = InputType.TYPE_CLASS_TEXT
                isSingleLine = true
                setPadding(dpPx(12), dpPx(10), dpPx(12), dpPx(10))
                background = MiuiWidgets.roundedBg(
                    palette.secondaryBtnBg,
                    dpPx(12).toFloat(),
                    palette.divider,
                    dpPx(1)
                )
                setSelection(text.length)
            }
            sheet.addView(edit)

            val btnRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                setPadding(0, dpPx(14), 0, 0)
            }
            btnRow.addView(MiuiWidgets.makeChip(
                activity, "恢复默认", selected = false, palette = palette, dpPx = dpPx
            ) {
                edit.setText(defaultValue)
                edit.setSelection(defaultValue.length)
            })
            btnRow.addView(MiuiWidgets.makeChip(
                activity, "取消", selected = false, palette = palette, dpPx = dpPx
            ) {
                inputDialog.dismiss()
            })
            btnRow.addView(MiuiWidgets.makeChip(
                activity, "保存", selected = true, palette = palette, dpPx = dpPx, solidPrimary = true
            ) {
                val newVal = edit.text?.toString()?.trim().orEmpty().ifBlank { defaultValue }
                onSave(newVal)
                inputDialog.dismiss()
                renderAll()
            })
            sheet.addView(btnRow)

            inputDialog.setContentView(sheet)
            val dm = activity.resources.displayMetrics
            inputDialog.window?.setLayout((dm.widthPixels * 0.86).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
            inputDialog.show()
        }

        fun showLogExportDialog(result: LogExportResult) {
            val popup = Dialog(activity)
            popup.requestWindowFeature(Window.FEATURE_NO_TITLE)
            popup.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

            val sheet = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpPx(20), dpPx(20), dpPx(20), dpPx(16))
                background = MiuiWidgets.roundedBg(
                    activeScheme.cardSurface,
                    dpPx(22).toFloat(),
                    palette.divider,
                    dpPx(1)
                )
            }
            sheet.addView(TextView(activity).apply {
                text = if (result.success) "错误日志已导出" else "导出日志失败"
                textSize = 18f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(if (result.success) palette.textPrimary else palette.errorText)
            })
            sheet.addView(TextView(activity).apply {
                text = if (result.success) {
                    "导出位置：${result.locationLabel}"
                } else {
                    result.errorDetail ?: "无法写入存储目录，请检查存储空间后重试。"
                }
                textSize = 13.5f
                setTextColor(palette.textSecondary)
                setPadding(0, dpPx(8), 0, dpPx(8))
            })
            if (result.success) {
                sheet.addView(TextView(activity).apply {
                    text = result.displayPath
                    textSize = 11.5f
                    typeface = Typeface.MONOSPACE
                    setTextColor(palette.primarySoftText)
                    setPadding(dpPx(12), dpPx(10), dpPx(12), dpPx(10))
                    background = MiuiWidgets.roundedBg(palette.primarySoftBg, dpPx(12).toFloat())
                })
                sheet.addView(TextView(activity).apply {
                    text = "请前往该路径找到日志文件并发送给开发者排查问题。"
                    textSize = 12f
                    setTextColor(palette.textSecondary)
                    setPadding(0, dpPx(10), 0, 0)
                })
            }

            val btnRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                setPadding(0, dpPx(16), 0, 0)
            }
            if (result.rawPayload.isNotEmpty()) {
                btnRow.addView(MiuiWidgets.makeChip(
                    activity, "复制全文", selected = false, palette = palette, dpPx = dpPx
                ) {
                    copyText(activity, "DX 运行日志", result.rawPayload)
                    Toast.makeText(activity, "已复制日志全文到剪贴板", Toast.LENGTH_SHORT).show()
                }.apply {
                    (layoutParams as? LinearLayout.LayoutParams)?.marginEnd = dpPx(6)
                })
            }
            if (result.success) {
                btnRow.addView(MiuiWidgets.makeChip(
                    activity, "复制路径", selected = false, palette = palette, dpPx = dpPx
                ) {
                    copyText(activity, "DX 错误日志路径", result.displayPath)
                    Toast.makeText(activity, "已复制日志路径", Toast.LENGTH_SHORT).show()
                }.apply {
                    (layoutParams as? LinearLayout.LayoutParams)?.marginEnd = dpPx(6)
                })
            }
            if (result.rawPayload.isNotEmpty() || result.contentUri != null) {
                btnRow.addView(MiuiWidgets.makeChip(
                    activity, "发送日志", selected = true, palette = palette, dpPx = dpPx, solidPrimary = true
                ) {
                    shareLogResultViaSystemChooser(activity, result)
                }.apply {
                    (layoutParams as? LinearLayout.LayoutParams)?.marginEnd = dpPx(6)
                })
            }
            btnRow.addView(MiuiWidgets.makeChip(
                activity, "知道了", selected = true, palette = palette, dpPx = dpPx
            ) {
                popup.dismiss()
            })
            sheet.addView(btnRow)

            val dm = activity.resources.displayMetrics
            val safeW = minOf(
                dm.widthPixels,
                android.content.res.Resources.getSystem().displayMetrics.widthPixels
            )
            val dlgW = (safeW * 0.90f).toInt().coerceAtMost(safeW - dpPx(20))
            popup.setContentView(sheet, ViewGroup.LayoutParams(dlgW, ViewGroup.LayoutParams.WRAP_CONTENT))
            popup.show()
            popup.window?.apply {
                decorView.setPadding(0, 0, 0, 0)
                setGravity(Gravity.CENTER)
                setLayout(dlgW, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            sheet.alpha = 0f
            sheet.scaleX = 0.92f
            sheet.scaleY = 0.92f
            sheet.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(190L)
                .setInterpolator(PathInterpolator(0.20f, 0.92f, 0.25f, 1f))
                .start()
        }

        fun buildFeatureRow(
            feature: DxFeature,
            health: Diagnostics.FeatureHealth?
        ): LinearLayout {
            val container = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpPx(16), dpPx(10), dpPx(16), dpPx(10))
            }

            val topRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val infoCol = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dpPx(12)
                }
            }

            val titleLine = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val isBroken = health != null &&
                (health.requiredResolved < health.requiredTotal || health.failure != null)
            titleLine.addView(TextView(activity).apply {
                text = feature.displayName
                textSize = 15.5f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(if (isBroken) palette.errorText else palette.textPrimary)
            })
            if (isBroken) {
                titleLine.addView(View(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(dpPx(6), 1)
                })
                titleLine.addView(MiuiWidgets.makeBadge(
                    activity, health?.statusLabel ?: "异常", palette.errorBg, palette.errorText, dpPx
                ))
            }
            infoCol.addView(titleLine)

            if (!health?.failure.isNullOrBlank()) {
                infoCol.addView(TextView(activity).apply {
                    text = "异常：${health?.failure}"
                    textSize = 11.5f
                    setTextColor(palette.errorText)
                    setPadding(0, dpPx(3), 0, 0)
                })
            }

            val missingReq = health != null && health.requiredTotal > 0 && health.requiredResolved < health.requiredTotal
            val sw = MiuiSwitchView(activity, palette).apply {
                isChecked = featureManager.config.isFeatureEnabled(feature.key)
                isEnabled = !missingReq
                onCheckedChangeListener = { isChecked ->
                    val res = featureManager.toggleFeature(feature.key, isChecked)
                    val msg = when (res) {
                        is ApplyResult.Applied -> "${feature.displayName}已开启"
                        is ApplyResult.SkippedDisabled -> "${feature.displayName}已关闭"
                        is ApplyResult.SkippedMissingRequired -> "启用失败：请先在「检查」页扫描 DEX 库"
                        is ApplyResult.Failed -> "异常已保护关闭：${res.reason}"
                    }
                    Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
                    renderWarningBanner()
                }
            }

            topRow.addView(infoCol)
            topRow.addView(sw)
            container.addView(topRow)

            when (feature.key) {
                "anti_revoke" -> {
                    val row1 = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(0, dpPx(10), 0, dpPx(6))
                    }
                    val grayOn = featureManager.config.isAntiRevokeGrayTipEnabled()
                    row1.addView(MiuiWidgets.makeChip(
                        activity,
                        if (grayOn) "灰字提示 · 开" else "灰字提示 · 关",
                        selected = grayOn,
                        palette = palette,
                        dpPx = dpPx
                    ) {
                        featureManager.config.setAntiRevokeGrayTipEnabled(!grayOn)
                        renderAll()
                    })
                    val selfOn = featureManager.config.isAntiRevokeBlockSelfEnabled()
                    row1.addView(MiuiWidgets.makeChip(
                        activity,
                        if (selfOn) "防自己撤回 · 开" else "防自己撤回 · 关",
                        selected = selfOn,
                        palette = palette,
                        dpPx = dpPx
                    ) {
                        featureManager.config.setAntiRevokeBlockSelfEnabled(!selfOn)
                        renderAll()
                    })
                    container.addView(row1)

                    val row2 = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                    }
                    val curPrefix = featureManager.config.getAntiRevokeTipPrefix()
                    row2.addView(MiuiWidgets.makeChip(
                        activity,
                        "防撤回提示：$curPrefix",
                        selected = true,
                        palette = palette,
                        dpPx = dpPx
                    ) {
                        showTextInputDialog(
                            title = "自定义防撤回提示前缀",
                            hint = "例如：「DX已拦截」",
                            currentValue = curPrefix,
                            defaultValue = "「DX已拦截」"
                        ) { newPrefix ->
                            featureManager.config.setAntiRevokeTipPrefix(newPrefix)
                            Toast.makeText(activity, "已保存防撤回提示前缀", Toast.LENGTH_SHORT).show()
                        }
                    })
                    container.addView(row2)
                }

                "avatar_time" -> {
                    val row1 = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(0, dpPx(10), 0, dpPx(6))
                    }
                    val curSz = featureManager.config.getAvatarTimeSizeTenthsDp()
                    for ((sz, label) in listOf(75 to "小号", 85 to "标准", 95 to "大号")) {
                        row1.addView(MiuiWidgets.makeChip(
                            activity, label, selected = (curSz == sz), palette = palette, dpPx = dpPx
                        ) {
                            featureManager.config.setAvatarTimeSizeTenthsDp(sz)
                            renderAll()
                        })
                    }
                    val showSec = featureManager.config.isAvatarTimeShowSeconds()
                    row1.addView(MiuiWidgets.makeChip(
                        activity,
                        if (showSec) "HH:mm:ss" else "HH:mm",
                        selected = true,
                        palette = palette,
                        dpPx = dpPx
                    ) {
                        featureManager.config.setAvatarTimeShowSeconds(!showSec)
                        renderAll()
                    })
                    container.addView(row1)

                    val row2 = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                    }
                    val curGap = featureManager.config.getAvatarTimeExtraTopDp()
                    for ((gapVal, label) in listOf(-1 to "间距 自动", 4 to "+4dp", 8 to "+8dp")) {
                        row2.addView(MiuiWidgets.makeChip(
                            activity, label, selected = (curGap == gapVal), palette = palette, dpPx = dpPx
                        ) {
                            featureManager.config.setAvatarTimeExtraTopDp(gapVal)
                            renderAll()
                        })
                    }
                    container.addView(row2)
                }

                "forward_limit" -> {
                    val row = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(0, dpPx(10), 0, 0)
                    }
                    val curMax = featureManager.config.getForwardLimitMax()
                    for (limit in listOf(99, 200, 500, 999)) {
                        row.addView(MiuiWidgets.makeChip(
                            activity, "${limit}人", selected = (curMax == limit), palette = palette, dpPx = dpPx
                        ) {
                            featureManager.config.setForwardLimitMax(limit)
                            Toast.makeText(activity, "转发上限已设为 ${limit} 人", Toast.LENGTH_SHORT).show()
                            renderAll()
                        })
                    }
                    container.addView(row)
                }

                "bubble_theme" -> {
                    val curPack = BubbleThemeFeature.currentPack
                    val activePreset = featureManager.config.getActiveBubblePreset()
                    container.addView(TextView(activity).apply {
                        text = buildString {
                            append("当前：")
                            append(curPack?.summary() ?: "内置默认(.9.png)")
                            if (activePreset.isNotBlank()) append(" · 预设[$activePreset]")
                        }
                        textSize = 11.5f
                        setTextColor(palette.textSecondary)
                        setPadding(0, dpPx(6), 0, dpPx(10))
                    })

                    val importRow = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dpPx(8) }
                    }
                    importRow.addView(MiuiWidgets.makeChip(
                        activity, "导入接收气泡", selected = true, palette = palette, dpPx = dpPx, solidPrimary = true
                    ) {
                        GlobalBgFeature.registerLiveActivity(activity)
                        GlobalBgFeature.launchBubblePicker(activity, isSend = false, dataDir = featureManager.reportDir) {
                            featureManager.config.setActiveBubblePreset("")
                            if (!featureManager.config.isFeatureEnabled("bubble_theme")) {
                                featureManager.toggleFeature("bubble_theme", true)
                            }
                            renderAll()
                        }
                    }.apply {
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginEnd = dpPx(8)
                        }
                    })
                    importRow.addView(MiuiWidgets.makeChip(
                        activity, "导入发送气泡", selected = true, palette = palette, dpPx = dpPx, solidPrimary = true
                    ) {
                        GlobalBgFeature.registerLiveActivity(activity)
                        GlobalBgFeature.launchBubblePicker(activity, isSend = true, dataDir = featureManager.reportDir) {
                            featureManager.config.setActiveBubblePreset("")
                            if (!featureManager.config.isFeatureEnabled("bubble_theme")) {
                                featureManager.toggleFeature("bubble_theme", true)
                            }
                            renderAll()
                        }
                    }.apply {
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    container.addView(importRow)

                    val actionRow = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dpPx(8) }
                    }
                    actionRow.addView(MiuiWidgets.makeChip(
                        activity, "保存为预设", selected = true, palette = palette, dpPx = dpPx
                    ) {
                        showTextInputDialog(
                            title = "保存气泡预设",
                            hint = "输入方案名称（如：极简圆角）",
                            currentValue = activePreset.ifBlank { "我的气泡" },
                            defaultValue = "我的气泡"
                        ) { name ->
                            val (ok, msg) = BubbleThemeFeature.saveCurrentBubblePreset(name, featureManager.reportDir)
                            if (ok) featureManager.config.setActiveBubblePreset(name.trim())
                            Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
                            renderAll()
                        }
                    })
                    actionRow.addView(MiuiWidgets.makeChip(
                        activity, "恢复内置", selected = false, palette = palette, dpPx = dpPx
                    ) {
                        BubbleThemeFeature.resetToDefaultBubbles(featureManager.reportDir, featureManager.assetLoader)
                        featureManager.config.setActiveBubblePreset("")
                        Toast.makeText(activity, "已恢复内置默认气泡", Toast.LENGTH_SHORT).show()
                        renderAll()
                    })
                    actionRow.addView(MiuiWidgets.makeChip(
                        activity, "重载", selected = false, palette = palette, dpPx = dpPx
                    ) {
                        val reloaded = BubbleThemeFeature.reloadBubblePack(
                            assetLoader = featureManager.assetLoader,
                            dataDir = featureManager.reportDir
                        )
                        val msg = reloaded?.let { "已重载：${it.summary()}" } ?: "气泡加载失败"
                        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
                        renderAll()
                    })
                    container.addView(actionRow)

                    val presets = BubbleThemeFeature.listBubblePresets(featureManager.reportDir)
                    if (presets.isNotEmpty()) {
                        container.addView(TextView(activity).apply {
                            text = "已保存预设（点击切换，长按删除）"
                            textSize = 11f
                            setTextColor(palette.textSecondary)
                            setPadding(0, dpPx(2), 0, dpPx(6))
                        })
                        for (rowItems in presets.chunked(3)) {
                            val pRow = LinearLayout(activity).apply {
                                orientation = LinearLayout.HORIZONTAL
                                layoutParams = LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT
                                ).apply { bottomMargin = dpPx(6) }
                            }
                            for (pName in rowItems) {
                                val isSel = activePreset == pName
                                val chip = MiuiWidgets.makeChip(
                                    activity, pName, selected = isSel, palette = palette, dpPx = dpPx, solidPrimary = isSel
                                ) {
                                    val (ok, msg) = BubbleThemeFeature.applyBubblePreset(
                                        pName, featureManager.reportDir, featureManager.assetLoader
                                    )
                                    if (ok) {
                                        featureManager.config.setActiveBubblePreset(pName)
                                        if (!featureManager.config.isFeatureEnabled("bubble_theme")) {
                                            featureManager.toggleFeature("bubble_theme", true)
                                        }
                                    }
                                    Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
                                    renderAll()
                                }
                                chip.setOnLongClickListener {
                                    if (BubbleThemeFeature.deleteBubblePreset(pName, featureManager.reportDir)) {
                                        if (featureManager.config.getActiveBubblePreset() == pName) {
                                            featureManager.config.setActiveBubblePreset("")
                                        }
                                        Toast.makeText(activity, "已删除气泡预设：$pName", Toast.LENGTH_SHORT).show()
                                        renderAll()
                                    }
                                    true
                                }
                                pRow.addView(chip)
                            }
                            container.addView(pRow)
                        }
                    }
                }

                "open_info" -> {
                    val chipRow = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(0, dpPx(10), 0, 0)
                    }
                    chipRow.addView(MiuiWidgets.makeChip(
                        activity, "打开指定资料页", selected = true, palette = palette, dpPx = dpPx
                    ) {
                        OpenInfoFeature.showOpenProfileDialog(activity)
                    })
                    container.addView(chipRow)
                }

                "sns_no_delete" -> {
                    val curTip = featureManager.config.getSnsNoDeleteTipText()
                    val trackedDel = SnsNoDeleteFeature.trackedDeletedCount()
                    val trackedRec = SnsNoDeleteFeature.trackedRecoveredCount()
                    val totalTracked = trackedDel + trackedRec
                    val autoRecoverOn = featureManager.config.isSnsCacheRecoverEnabled()

                    val row1 = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(0, dpPx(10), 0, dpPx(6))
                    }
                    row1.addView(MiuiWidgets.makeChip(
                        activity,
                        if (autoRecoverOn) "相册自动恢复 · 开" else "相册自动恢复 · 关",
                        selected = autoRecoverOn,
                        palette = palette,
                        dpPx = dpPx
                    ) {
                        featureManager.config.setSnsCacheRecoverEnabled(!autoRecoverOn)
                        Toast.makeText(
                            activity,
                            if (!autoRecoverOn) "打开好友相册将自动从本地缓存恢复历史动态" else "已关闭自动缓存恢复",
                            Toast.LENGTH_SHORT
                        ).show()
                        renderAll()
                    })
                    row1.addView(MiuiWidgets.makeChip(
                        activity, "标记：$curTip", selected = true, palette = palette, dpPx = dpPx
                    ) {
                        showTextInputDialog(
                            title = "自定义已删朋友圈标记",
                            hint = "例如：[已拦截]",
                            currentValue = curTip,
                            defaultValue = "[已拦截]"
                        ) { newTip ->
                            featureManager.config.setSnsNoDeleteTipText(newTip)
                            Toast.makeText(activity, "已更新朋友圈防删标记", Toast.LENGTH_SHORT).show()
                        }
                    })
                    container.addView(row1)

                    val row2 = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                    }
                    row2.addView(MiuiWidgets.makeChip(
                        activity, "检索好友历史朋友圈", selected = true, palette = palette, dpPx = dpPx, solidPrimary = true
                    ) {
                        val storageCls = featureManager.resolvedById["sns-no-delete.user-where"]?.executable?.declaringClass
                        SnsNoDeleteFeature.bindStorageHints(
                            classLoader = storageCls?.classLoader,
                            storageClass = storageCls,
                            dataDir = featureManager.reportDir
                        )
                        showSnsCacheRecoveryDialog(activity, palette, dpPx, featureManager) {
                            renderAll()
                        }
                    })
                    if (totalTracked > 0) {
                        row2.addView(MiuiWidgets.makeChip(
                            activity, "清空记录($totalTracked)", selected = false, palette = palette, dpPx = dpPx, danger = true
                        ) {
                            SnsNoDeleteFeature.clearTrackedDeletedIds()
                            Toast.makeText(activity, "已清除标记与恢复记录", Toast.LENGTH_SHORT).show()
                            renderAll()
                        })
                    }
                    container.addView(row2)
                }
            }

            return container
        }

        fun buildToggleRow(
            title: String,
            subtitle: String = "",
            checked: Boolean,
            onToggle: (Boolean) -> Unit
        ): LinearLayout {
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpPx(16), dpPx(10), dpPx(16), dpPx(10))
            }
            val col = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dpPx(12)
                }
            }
            col.addView(TextView(activity).apply {
                text = title
                textSize = 14.8f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
            })
            if (subtitle.isNotBlank()) {
                col.addView(TextView(activity).apply {
                    text = subtitle
                    textSize = 11.2f
                    setTextColor(palette.textSecondary)
                    setPadding(0, dpPx(2), 0, 0)
                })
            }
            val sw = MiuiSwitchView(activity, palette).apply {
                isChecked = checked
                onCheckedChangeListener = { isChecked ->
                    switchAnimLockUntilMs = android.os.SystemClock.uptimeMillis() + 305L
                    onToggle(isChecked)
                }
            }
            row.addView(col)
            row.addView(sw)
            row.setOnClickListener { sw.performClick() }
            return row
        }

        fun blurLevelSummary(level: Int): String = when {
            level <= 0 -> "原图清晰 (0%)"
            level <= 25 -> "轻柔景深 ($level%)"
            level <= 60 -> "磨砂模糊 ($level%)"
            else -> "强景深 ($level%)"
        }

        fun buildWallpaperBlurSliderSection(cfg: DxConfig): LinearLayout {
            val curBlur = cfg.getWallpaperBlurLevel()
            val box = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpPx(16), dpPx(12), dpPx(16), dpPx(14))
            }
            val headRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            headRow.addView(TextView(activity).apply {
                text = "全局壁纸模糊清晰度"
                textSize = 15.5f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            val valueTv = TextView(activity).apply {
                text = blurLevelSummary(curBlur)
                textSize = 12f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.primary)
                setPadding(dpPx(9), dpPx(3), dpPx(9), dpPx(3))
                background = MiuiWidgets.roundedBg(palette.primarySoftBg, dpPx(10).toFloat())
            }
            headRow.addView(valueTv)
            box.addView(headRow)

            val seekBar = SeekBar(activity).apply {
                max = 100
                progress = curBlur
                progressTintList = ColorStateList.valueOf(palette.primary)
                thumbTintList = ColorStateList.valueOf(palette.primary)
                progressBackgroundTintList = ColorStateList.valueOf(palette.divider)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dpPx(6)
                    bottomMargin = dpPx(6)
                }
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                        valueTv.text = blurLevelSummary(progress)
                        if (fromUser) {
                            cfg.setWallpaperBlurLevel(progress)
                            if (cfg.isFeatureEnabled("global_bg")) {
                                GlobalBgFeature.refreshAllLiveActivities(cfg)
                            }
                        }
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {
                        val p = sb?.progress ?: return
                        cfg.setWallpaperBlurLevel(p)
                        if (cfg.isFeatureEnabled("global_bg")) {
                            GlobalBgFeature.refreshAllLiveActivities(cfg)
                        }
                    }
                })
            }
            box.addView(seekBar)

            val chipRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
            val presets = listOf(
                0 to "原图 0%",
                25 to "轻柔 25%",
                55 to "磨砂 55%",
                85 to "强景深 85%"
            )
            for ((presetVal, presetLabel) in presets) {
                chipRow.addView(MiuiWidgets.makeChip(
                    activity,
                    presetLabel,
                    selected = (curBlur == presetVal),
                    palette = palette,
                    dpPx = dpPx
                ) {
                    cfg.setWallpaperBlurLevel(presetVal)
                    seekBar.progress = presetVal
                    valueTv.text = blurLevelSummary(presetVal)
                    if (cfg.isFeatureEnabled("global_bg")) {
                        GlobalBgFeature.refreshAllLiveActivities(cfg)
                    }
                    renderAll()
                })
            }
            box.addView(chipRow)
            return box
        }

        fun makeNavRow(
            badgeGlyph: DotLineGlyph,
            title: String,
            subtitle: String,
            statusPill: String? = null,
            target: Page,
            compact: Boolean = false
        ): LinearLayout {
            val padV = if (compact) dpPx(8) else dpPx(12)
            val padL = if (compact) dpPx(13) else dpPx(16)
            val padR = if (compact) dpPx(11) else dpPx(14)
            val boxSz = if (compact) dpPx(30) else dpPx(36)
            val glyphSz = if (compact) dpPx(16) else dpPx(19)
            return LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(padL, padV, padR, padV)
                isClickable = true
                isFocusable = true
                background = MiuiWidgets.rippleRoundedBg(Color.TRANSPARENT, palette.ripple, dpPx(13).toFloat())
                attachPressFeedback(this, 0.975f)
                setOnClickListener { navigateTo(target) }

                val iconBox = FrameLayout(activity).apply {
                    background = MiuiWidgets.roundedBg(
                        palette.secondaryBtnBg,
                        dpPx(if (compact) 9 else 11).toFloat(),
                        palette.divider,
                        dpPx(1)
                    )
                    layoutParams = LinearLayout.LayoutParams(boxSz, boxSz).apply {
                        marginEnd = dpPx(if (compact) 10 else 12)
                    }
                    addView(DotLineIconView(activity, badgeGlyph, palette.textPrimary).apply {
                        layoutParams = FrameLayout.LayoutParams(glyphSz, glyphSz, Gravity.CENTER)
                    })
                }
                addView(iconBox)

                val textCol = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                textCol.addView(TextView(activity).apply {
                    text = title
                    textSize = if (compact) 14.2f else 15.5f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(palette.textPrimary)
                })
                textCol.addView(TextView(activity).apply {
                    text = subtitle
                    textSize = if (compact) 10.8f else 11.8f
                    setTextColor(palette.textSecondary)
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(0, dpPx(1), 0, 0)
                })
                addView(textCol)

                if (!statusPill.isNullOrBlank()) {
                    addView(TextView(activity).apply {
                        text = statusPill
                        textSize = if (compact) 10.2f else 11f
                        setTextColor(palette.textSecondary)
                        setPadding(dpPx(7), dpPx(2), dpPx(7), dpPx(2))
                        background = MiuiWidgets.roundedBg(
                            palette.secondaryBtnBg,
                            dpPx(8).toFloat(),
                            palette.divider,
                            dpPx(1)
                        )
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = dpPx(5) }
                    })
                }

                addView(DotLineIconView(activity, DotLineGlyph.CHEVRON, palette.textSecondary).apply {
                    layoutParams = LinearLayout.LayoutParams(dpPx(15), dpPx(15)).apply {
                        marginStart = dpPx(3)
                        marginEnd = dpPx(1)
                    }
                })
            }
        }

        fun addFeatureGroupCard(sectionTitle: String?, keys: List<String>) {
            val report = featureManager.diagnostics.lastReport ?: featureManager.runDiagnostics(false)
            val healthByKey = report.features.associateBy { it.featureKey }
            val featureByKey = featureManager.features.associateBy { it.key }
            val groupFeatures = keys.mapNotNull { featureByKey[it] }
            if (groupFeatures.isEmpty()) return
            if (!sectionTitle.isNullOrBlank()) {
                contentBox.addView(MiuiWidgets.makeSectionHeader(activity, sectionTitle, palette, dpPx))
            }
            val card = MiuiWidgets.makeGroupCard(activity, palette, dpPx)
            groupFeatures.forEachIndexed { idx, f ->
                if (idx > 0) card.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                card.addView(buildFeatureRow(f, healthByKey[f.key]))
            }
            contentBox.addView(card)
        }

        fun buildCardOpacitySliderBox(cfg: DxConfig): LinearLayout {
            val curOp = cfg.getMomentsCardOpacityPct().coerceIn(0, 100)
            val opBox = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpPx(16), dpPx(10), dpPx(16), dpPx(10))
            }
            val opHead = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            opHead.addView(TextView(activity).apply {
                text = "卡片背景透明度"
                textSize = 14.5f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            val opValTv = TextView(activity).apply {
                text = "${curOp}%"
                textSize = 12.2f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.primary)
            }
            opHead.addView(opValTv)
            opBox.addView(opHead)

            val seekBar = SeekBar(activity).apply {
                max = 100
                progress = curOp
                progressTintList = ColorStateList.valueOf(palette.primary)
                thumbTintList = ColorStateList.valueOf(palette.primary)
                progressBackgroundTintList = ColorStateList.valueOf(palette.divider)
                setPadding(0, dpPx(8), 0, dpPx(6))
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                        val pct = p.coerceIn(0, 100)
                        opValTv.text = "${pct}%"
                        if (fromUser) {
                            cfg.setMomentsCardOpacityPct(pct)
                            if (cfg.isFeatureEnabled("global_bg")) {
                                GlobalBgFeature.refreshAllLiveActivities(cfg)
                            }
                        }
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            }
            opBox.addView(seekBar)

            val presetRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            for ((pct, label) in listOf(0 to "全透 0%", 35 to "轻透 35%", 65 to "磨砂 65%", 100 to "纯色 100%")) {
                val selected = kotlin.math.abs(curOp - pct) <= 4
                presetRow.addView(MiuiWidgets.makeChip(
                    activity, label, selected = selected, palette = palette, dpPx = dpPx, solidPrimary = selected
                ) {
                    cfg.setMomentsCardOpacityPct(pct)
                    if (cfg.isFeatureEnabled("global_bg")) {
                        GlobalBgFeature.refreshAllLiveActivities(cfg)
                    }
                    renderAll()
                })
            }
            opBox.addView(presetRow)
            return opBox
        }

        fun renderHomePage() {
            val cfg = featureManager.config
            val report = featureManager.diagnostics.lastReport ?: featureManager.runDiagnostics(false)
            val allReady = report.featureAnchorsResolvedCount == report.features.size
            val enabledCount = featureManager.features.count { cfg.isFeatureEnabled(it.key) }

            val searchPill = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpPx(12), dpPx(8), dpPx(12), dpPx(8))
                background = MiuiWidgets.roundedBg(palette.cardBg, dpPx(13).toFloat(), palette.divider, dpPx(1))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dpPx(7) }
                isClickable = true
                isFocusable = true
                attachPressFeedback(this, 0.98f)
                setOnClickListener { openCommandSearch() }
            }
            searchPill.addView(DotLineIconView(activity, DotLineGlyph.SEARCH, palette.textSecondary).apply {
                layoutParams = LinearLayout.LayoutParams(dpPx(15), dpPx(15)).apply { marginEnd = dpPx(8) }
            })
            searchPill.addView(TextView(activity).apply {
                text = "搜索设置、功能、净化项或拼音缩写…"
                textSize = 12.2f
                setTextColor(palette.textSecondary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            searchPill.addView(TextView(activity).apply {
                text = "⌘K"
                textSize = 10f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textSecondary)
                setPadding(dpPx(6), dpPx(2), dpPx(6), dpPx(2))
                background = MiuiWidgets.roundedBg(palette.secondaryBtnBg, dpPx(6).toFloat(), palette.divider, dpPx(1))
            })
            contentBox.addView(searchPill)

            val heroCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx).apply {
                setPadding(dpPx(14), dpPx(10), dpPx(14), dpPx(10))
            }
            val heroTop = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val heroTitleCol = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            heroTitleCol.addView(TextView(activity).apply {
                text = "点线 UI · Dot-Line"
                textSize = 15f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
            })
            heroTitleCol.addView(TextView(activity).apply {
                text = DOTLINE_PHILOSOPHY
                textSize = 10.8f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(palette.textSecondary)
                setPadding(0, dpPx(1), dpPx(8), 0)
            })
            heroTop.addView(heroTitleCol)
            val readyBadge = MiuiWidgets.makeBadge(
                activity,
                if (allReady) "${report.featureAnchorsResolvedCount}/${report.features.size} 就绪" else "需扫描",
                if (allReady) palette.successBg else palette.warnBg,
                if (allReady) palette.successText else palette.warnText,
                dpPx
            ).apply {
                setOnClickListener { navigateTo(Page.MISC) }
            }
            heroTop.addView(readyBadge)
            heroCard.addView(heroTop)

            heroCard.addView(View(activity).apply {
                setBackgroundColor(palette.divider)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    1.coerceAtLeast(dpPx(1) / 2)
                ).apply { topMargin = dpPx(7); bottomMargin = dpPx(7) }
            })
            val quickRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            quickRow.addView(TextView(activity).apply {
                text = "启用点线 UI 界面美化"
                textSize = 13.8f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            quickRow.addView(MiuiSwitchView(activity, palette).apply {
                isChecked = cfg.isFeatureEnabled("global_bg")
                onCheckedChangeListener = { checked ->
                    switchAnimLockUntilMs = android.os.SystemClock.uptimeMillis() + 305L
                    GlobalBgFeature.registerLiveActivity(activity)
                    val res = featureManager.toggleFeature("global_bg", checked)
                    val msg = when (res) {
                        is ApplyResult.Applied -> "点线 UI 已开启"
                        is ApplyResult.SkippedDisabled -> "点线 UI 已关闭"
                        is ApplyResult.SkippedMissingRequired -> "启用失败：请先前往「杂项」扫描 DEX 库"
                        is ApplyResult.Failed -> "异常已保护关闭：${res.reason}"
                    }
                    Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
                    renderAll()
                }
            })
            heroCard.addView(quickRow)
            contentBox.addView(heroCard)

            if (!allReady) {
                val warnCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx).apply {
                    setPadding(dpPx(14), dpPx(9), dpPx(14), dpPx(9))
                }
                val warnRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                warnRow.addView(TextView(activity).apply {
                    text = "检测到微信版本差异，建议先扫描 DEX 库"
                    textSize = 12f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(palette.warnText)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                warnRow.addView(MiuiWidgets.makeChip(
                    activity, "去扫描", selected = true, palette = palette, dpPx = dpPx, solidPrimary = true
                ) { navigateTo(Page.MISC) })
                warnCard.addView(warnRow)
                contentBox.addView(warnCard)
            }

            val catHeaderRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpPx(4), dpPx(8), dpPx(4), dpPx(4))
            }
            catHeaderRow.addView(TextView(activity).apply {
                text = "功能分类 · 已启用 "
                textSize = 11.8f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.sectionHeader)
            })
            val numFlow = DotLineNumberFlowView(activity).apply {
                configure(12.2f, palette.primary, bold = true, suffix = " 项")
                val shouldAnimate = lastEnabledBadgeCount >= 0 && lastEnabledBadgeCount != enabledCount
                if (shouldAnimate) {
                    setNumber(lastEnabledBadgeCount, animate = false)
                    setNumber(enabledCount, animate = true)
                } else {
                    setNumber(enabledCount, animate = lastEnabledBadgeCount < 0, rollFromZero = lastEnabledBadgeCount < 0 && enabledCount > 0)
                }
                lastEnabledBadgeCount = enabledCount
            }
            catHeaderRow.addView(numFlow)
            contentBox.addView(catHeaderRow)
            val mainMenuCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)

            val wpLabel = if (GlobalBgFeature.hasCustomWallpaper(cfg, featureManager.reportDir)) "自定义壁纸" else "纯净点线"
            mainMenuCard.addView(makeNavRow(
                badgeGlyph = DotLineGlyph.APPEARANCE,
                title = "点线外观",
                subtitle = "${activeScheme.displayName} · ${modeDisplayLabel(cfg, activeScheme)} · $wpLabel · 卡片/顶底栏/字体",
                statusPill = if (cfg.isFeatureEnabled("global_bg")) "已开" else "关闭",
                target = Page.APPEARANCE,
                compact = true
            ))
            mainMenuCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))

            val chatOn = listOf("anti_revoke", "avatar_time", "bubble_theme", "forward_limit").count { cfg.isFeatureEnabled(it) } +
                (if (cfg.isChatCapsuleChromeEnabled()) 1 else 0)
            mainMenuCard.addView(makeNavRow(
                badgeGlyph = DotLineGlyph.CHAT,
                title = "聊天",
                subtitle = "胶囊顶底栏与透明透视、防撤回、引用动效与气泡美化",
                statusPill = "${chatOn}项",
                target = Page.CHAT,
                compact = true
            ))
            mainMenuCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))

            val snsFlags = listOf(
                cfg.isMomentsCardEnabled(),
                cfg.isFriendProfileCardEnabled(),
                cfg.isFeatureEnabled("sns_no_delete"),
                cfg.isFeatureEnabled("sns_no_ad"),
                cfg.isFeatureEnabled("sns_no_autoplay")
            ).count { it }
            mainMenuCard.addView(makeNavRow(
                badgeGlyph = DotLineGlyph.DISCOVER,
                title = "朋友圈",
                subtitle = "独立卡片、朋友主页重构、防删缓存、去广告与视频控制",
                statusPill = "${snsFlags}项",
                target = Page.MOMENTS,
                compact = true
            ))
            mainMenuCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))

            val purifyOn = listOf("sns_no_ad", "biz_no_ad", "screenshot_tip", "no_hotpatch", "ringtone_mute").count { cfg.isFeatureEnabled(it) } +
                (if (cfg.isPrivacyBlurEnabled()) 1 else 0) +
                (if (cfg.hasAnyTabPurifyHidden()) 1 else 0)
            mainMenuCard.addView(makeNavRow(
                badgeGlyph = DotLineGlyph.PURIFY,
                title = "净化",
                subtitle = "去广告、发现与个人页条目净化、禁截图与隐私防窥",
                statusPill = "${purifyOn}项",
                target = Page.PURIFY,
                compact = true
            ))
            mainMenuCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))

            val featOn = listOf("chatroom_id", "profile_id", "open_info", "auto_view_original").count { cfg.isFeatureEnabled(it) } +
                if (cfg.isMeHubEnabled()) 1 else 0
            mainMenuCard.addView(makeNavRow(
                badgeGlyph = DotLineGlyph.FEATURES,
                title = "个人空间与工具",
                subtitle = "课程表、取件码、纪念日、随记与资料效率工具",
                statusPill = "${featOn}项",
                target = Page.FEATURES,
                compact = true
            ))
            contentBox.addView(mainMenuCard)

            contentBox.addView(TextView(activity).apply {
                text = "系统与支持"
                textSize = 11.8f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.sectionHeader)
                setPadding(dpPx(4), dpPx(8), dpPx(4), dpPx(4))
            })
            val sysMenuCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)
            val shareCfgRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpPx(13), dpPx(8), dpPx(11), dpPx(8))
            }
            val shareIconBox = FrameLayout(activity).apply {
                background = MiuiWidgets.roundedBg(palette.secondaryBtnBg, dpPx(9).toFloat(), palette.divider, dpPx(1))
                layoutParams = LinearLayout.LayoutParams(dpPx(30), dpPx(30)).apply { marginEnd = dpPx(10) }
                addView(DotLineIconView(activity, DotLineGlyph.SEND, palette.primary).apply {
                    layoutParams = FrameLayout.LayoutParams(dpPx(16), dpPx(16), Gravity.CENTER)
                })
            }
            shareCfgRow.addView(shareIconBox)
            shareCfgRow.addView(LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(activity).apply {
                    text = "配置分享与导入"
                    textSize = 14.2f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(palette.textPrimary)
                })
                addView(TextView(activity).apply {
                    text = "32进制配置码（外观 / RGB / DIY / 净化）"
                    textSize = 10.8f
                    setTextColor(palette.textSecondary)
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(0, dpPx(1), 0, 0)
                })
            })
            shareCfgRow.addView(MiuiWidgets.makeChip(
                activity, "导出", selected = true, palette = palette, dpPx = dpPx, solidPrimary = true
            ) {
                showConfigShareDialog(activity, cfg, palette, dpPx)
            })
            shareCfgRow.addView(MiuiWidgets.makeChip(
                activity, "导入", selected = false, palette = palette, dpPx = dpPx
            ) {
                showConfigImportDialog(activity, featureManager, palette, dpPx) {
                    renderAll()
                }
            })
            sysMenuCard.addView(shareCfgRow)
            sysMenuCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            sysMenuCard.addView(makeNavRow(
                badgeGlyph = DotLineGlyph.SETTINGS,
                title = "杂项",
                subtitle = "手动 DEX 扫描、导出日志与模块健康诊断",
                statusPill = if (allReady) "正常" else "检查",
                target = Page.MISC,
                compact = true
            ))
            sysMenuCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            sysMenuCard.addView(makeNavRow(
                badgeGlyph = DotLineGlyph.INFO,
                title = "关于",
                subtitle = "作者 $AUTHOR_NAME、共同开发者、开源致谢与赞赏码",
                statusPill = "v${DxConstants.MODULE_VERSION}",
                target = Page.ABOUT,
                compact = true
            ))
            contentBox.addView(sysMenuCard)
        }

        fun makeStepperRow(
            title: String,
            valueText: String,
            canDec: Boolean,
            canInc: Boolean,
            onDec: () -> Unit,
            onInc: () -> Unit
        ): LinearLayout {
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpPx(16), dpPx(9), dpPx(16), dpPx(9))
            }
            row.addView(TextView(activity).apply {
                text = title
                textSize = 14.5f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            val decBtn = TextView(activity).apply {
                text = "−"
                textSize = 16f
                setTypeface(Typeface.DEFAULT_BOLD)
                gravity = Gravity.CENTER
                setTextColor(if (canDec) palette.primarySoftText else palette.textSecondary)
                background = MiuiWidgets.rippleRoundedBg(
                    if (canDec) palette.primarySoftBg else palette.secondaryBtnBg,
                    palette.ripple,
                    dpPx(10).toFloat()
                )
                alpha = if (canDec) 1f else 0.45f
                isEnabled = canDec
                layoutParams = LinearLayout.LayoutParams(dpPx(34), dpPx(30))
                setOnClickListener { onDec() }
            }
            val valTv = TextView(activity).apply {
                text = valueText
                textSize = 14f
                setTypeface(Typeface.DEFAULT_BOLD)
                gravity = Gravity.CENTER
                setTextColor(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(dpPx(54), ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            val incBtn = TextView(activity).apply {
                text = "+"
                textSize = 16f
                setTypeface(Typeface.DEFAULT_BOLD)
                gravity = Gravity.CENTER
                setTextColor(if (canInc) palette.primarySoftText else palette.textSecondary)
                background = MiuiWidgets.rippleRoundedBg(
                    if (canInc) palette.primarySoftBg else palette.secondaryBtnBg,
                    palette.ripple,
                    dpPx(10).toFloat()
                )
                alpha = if (canInc) 1f else 0.45f
                isEnabled = canInc
                layoutParams = LinearLayout.LayoutParams(dpPx(34), dpPx(30))
                setOnClickListener { onInc() }
            }
            row.addView(decBtn)
            row.addView(valTv)
            row.addView(incBtn)
            return row
        }

        fun addLiveDiySlider(
            cfg: DxConfig,
            host: LinearLayout,
            title: String,
            minVal: Int,
            maxVal: Int,
            initVal: Int,
            unitSuffix: String,
            signedPrefix: Boolean = false,
            onChanged: (Int) -> Unit
        ) {
            val box = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpPx(16), dpPx(10), dpPx(16), dpPx(10))
            }
            val head = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            head.addView(TextView(activity).apply {
                text = title
                textSize = 14f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            fun fmt(v: Int): String = (if (signedPrefix && v > 0) "+" else "") + "$v$unitSuffix"
            val valTv = TextView(activity).apply {
                text = fmt(initVal)
                textSize = 12f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.primary)
                setPadding(dpPx(8), dpPx(2), dpPx(8), dpPx(2))
                background = MiuiWidgets.roundedBg(palette.primarySoftBg, dpPx(8).toFloat())
            }
            head.addView(valTv)
            box.addView(head)
            box.addView(SeekBar(activity).apply {
                max = maxVal - minVal
                progress = (initVal - minVal).coerceIn(0, max)
                progressTintList = ColorStateList.valueOf(palette.primary)
                thumbTintList = ColorStateList.valueOf(palette.primary)
                progressBackgroundTintList = ColorStateList.valueOf(palette.divider)
                setPadding(0, dpPx(6), 0, dpPx(2))
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                        val v = minVal + p
                        valTv.text = fmt(v)
                        if (fromUser) {
                            onChanged(v)
                            if (cfg.isFeatureEnabled("global_bg")) {
                                GlobalBgFeature.refreshAllLiveActivities(cfg)
                            }
                        }
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {
                        if (cfg.isFeatureEnabled("global_bg")) {
                            GlobalBgFeature.refreshAllLiveActivities(cfg)
                        }
                    }
                })
            })
            host.addView(box)
        }

        fun renderAppearancePage() {
            val cfg = featureManager.config
            val hasCustom = GlobalBgFeature.hasCustomWallpaper(cfg, featureManager.reportDir)
            val curPatStyle = cfg.getCanvasPatternStyle()
            val patLabel = com.example.dx.feature.globalBg.DotLinePatternRenderer.STYLE_OPTIONS
                .firstOrNull { it.id == curPatStyle }?.label ?: "几何"

            val masterCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx).apply {
                setPadding(dpPx(14), dpPx(11), dpPx(14), dpPx(11))
            }
            val masterRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val masterText = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            masterText.addView(TextView(activity).apply {
                text = "启用点线 UI"
                textSize = 15f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
            })
            masterText.addView(TextView(activity).apply {
                text = DOTLINE_PHILOSOPHY
                textSize = 11f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(palette.textSecondary)
                setPadding(0, dpPx(2), dpPx(10), 0)
            })
            masterRow.addView(masterText)
            masterRow.addView(MiuiSwitchView(activity, palette).apply {
                isChecked = cfg.isFeatureEnabled("global_bg")
                onCheckedChangeListener = { checked ->
                    switchAnimLockUntilMs = android.os.SystemClock.uptimeMillis() + 305L
                    GlobalBgFeature.registerLiveActivity(activity)
                    val res = featureManager.toggleFeature("global_bg", checked)
                    val msg = when (res) {
                        is ApplyResult.Applied -> "点线 UI 已开启"
                        is ApplyResult.SkippedDisabled -> "点线 UI 已关闭"
                        is ApplyResult.SkippedMissingRequired -> "启用失败：请先在「杂项」页扫描 DEX 库"
                        is ApplyResult.Failed -> "异常已保护关闭：${res.reason}"
                    }
                    Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
                    renderAll()
                }
            })
            masterCard.addView(masterRow)
            contentBox.addView(masterCard)

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "外观子分类", palette, dpPx))
            val hubCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)
            hubCard.addView(makeNavRow(
                badgeGlyph = DotLineGlyph.APPEARANCE,
                title = "明暗与强调色",
                subtitle = "${modeDisplayLabel(cfg, activeScheme)} · ${activeScheme.displayName} · 支持自定义 RGB #色号",
                statusPill = activeScheme.displayName,
                target = Page.APPEARANCE_THEME,
                compact = true
            ))
            hubCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            hubCard.addView(makeNavRow(
                badgeGlyph = DotLineGlyph.FEATURES,
                title = "卡片、线条与头像",
                subtitle = "卡片透明度 ${cfg.getMomentsCardOpacityPct()}% · 圆角 ${cfg.getGlobalCardRadiusDp()}dp · 头像 ${cfg.getGlobalAvatarRadiusPct()}% · 首页卡片布局",
                statusPill = "${cfg.getMomentsCardOpacityPct()}%",
                target = Page.APPEARANCE_CARDS,
                compact = true
            ))
            hubCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            hubCard.addView(makeNavRow(
                badgeGlyph = DotLineGlyph.QR_GRID,
                title = "壁纸与几何底纹",
                subtitle = if (hasCustom) "自定义相册壁纸 · 模糊 ${cfg.getWallpaperBlurLevel()}% · 柔雾遮罩" else "免重载热切几何底纹 · 当前：$patLabel",
                statusPill = if (hasCustom) "相册" else patLabel,
                target = Page.APPEARANCE_WALLPAPER,
                compact = true
            ))
            hubCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            val bannerLbl = if (cfg.getBannerStyle() == DxConfig.BANNER_STYLE_CAPSULE) "三胶囊" else "通栏"
            hubCard.addView(makeNavRow(
                badgeGlyph = DotLineGlyph.DISCOVER,
                title = "首页顶栏与底部 Dock",
                subtitle = "Banner 样式精调、天气/课程滚动提醒、负一屏翻折卡与 Dock 布局",
                statusPill = bannerLbl,
                target = Page.APPEARANCE_CHROME,
                compact = true
            ))
            hubCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            val fontLbl = if (cfg.getAppFontStyle() == DxConfig.FONT_DEFAULT) "系统 ${cfg.getFontScalePct()}%" else "自定义 ${cfg.getFontScalePct()}%"
            hubCard.addView(makeNavRow(
                badgeGlyph = DotLineGlyph.TAGS,
                title = "全局字体与字号",
                subtitle = "系统/自定义 .ttf 字体导入与全局字体大小缩放（当前 ${cfg.getFontScalePct()}%）",
                statusPill = fontLbl,
                target = Page.APPEARANCE_FONT,
                compact = true
            ))
            contentBox.addView(hubCard)

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "DX 底座主题包（.dxtheme 声明式扩展）", palette, dpPx))
            val themePackCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx).apply {
                setPadding(dpPx(16), dpPx(12), dpPx(16), dpPx(12))
            }
            val activePackId = cfg.getActiveThemePackId().ifBlank { DxThemePackEngine.BUILTIN_DEFAULT_ID }
            val allPacks = DxThemePackEngine.listAvailablePacks()
            val activePackName = allPacks.firstOrNull { it.manifest.id == activePackId }?.manifest?.name ?: activePackId
            themePackCard.addView(TextView(activity).apply {
                text = "当前主题包：$activePackName（共 ${allPacks.size} 套可用 · 支持放置 .dxtheme 至 dx/themes/）"
                textSize = 12f
                setTextColor(palette.textSecondary)
                setPadding(0, 0, 0, dpPx(8))
            })
            val packRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            for (pack in allPacks.take(3)) {
                val isSel = pack.manifest.id == activePackId
                packRow.addView(MiuiWidgets.makeChip(
                    activity, pack.manifest.name, selected = isSel, palette = palette, dpPx = dpPx, solidPrimary = isSel
                ) {
                    val applied = DxThemePackEngine.applyThemePack(pack, cfg, activity)
                    DxFontManager.onFontScaleChanged(cfg.getFontScalePct(), root)
                    if (cfg.isFeatureEnabled("global_bg")) GlobalBgFeature.refreshAllLiveActivities(cfg)
                    showSonner(applied.summary, DotLineSonnerHost.Tone.SUCCESS)
                    renderAll()
                })
            }
            themePackCard.addView(packRow)
            val packActRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                setPadding(0, dpPx(8), 0, 0)
            }
            if (allPacks.size > 3) {
                packActRow.addView(MiuiWidgets.makeChip(activity, "全部主题包(${allPacks.size})", false, palette, dpPx) {
                    val names = allPacks.map { "${it.manifest.name} · v${it.manifest.version} (${it.manifest.author})" }.toTypedArray()
                    android.app.AlertDialog.Builder(activity)
                        .setTitle("选择 DX 主题包")
                        .setItems(names) { _, which ->
                            val picked = allPacks[which]
                            val applied = DxThemePackEngine.applyThemePack(picked, cfg, activity)
                            DxFontManager.onFontScaleChanged(cfg.getFontScalePct(), root)
                            if (cfg.isFeatureEnabled("global_bg")) GlobalBgFeature.refreshAllLiveActivities(cfg)
                            showSonner(applied.summary, DotLineSonnerHost.Tone.SUCCESS)
                            renderAll()
                        }
                        .setNegativeButton("取消", null)
                        .show()
                })
            }
            packActRow.addView(MiuiWidgets.makeChip(activity, "导出主题 JSON", false, palette, dpPx) {
                val jsonText = DxThemePackEngine.exportCurrentConfigAsThemeJson(
                    config = cfg,
                    id = "my_dotline_theme",
                    name = "My Dot-Line Theme"
                )
                val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("DX Theme JSON", jsonText))
                showSonner("已复制当前 .dxtheme 清单 JSON", DotLineSonnerHost.Tone.SUCCESS)
            })
            if (cfg.getActiveThemePackId().isNotEmpty() && cfg.getActiveThemePackId() != DxThemePackEngine.BUILTIN_DEFAULT_ID) {
                packActRow.addView(MiuiWidgets.makeChip(activity, "恢复默认", false, palette, dpPx) {
                    val restored = DxThemePackEngine.restoreDefaultDotLineTheme(cfg, activity)
                    DxFontManager.onFontScaleChanged(cfg.getFontScalePct(), root)
                    if (cfg.isFeatureEnabled("global_bg")) GlobalBgFeature.refreshAllLiveActivities(cfg)
                    showSonner(restored.summary, DotLineSonnerHost.Tone.INFO)
                    renderAll()
                })
            }
            themePackCard.addView(packActRow)
            contentBox.addView(themePackCard)

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "快捷操作", palette, dpPx))
            val quickCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)
            quickCard.addView(makeNavRow(
                badgeGlyph = DotLineGlyph.CHAT,
                title = "聊天页胶囊顶底栏与透明透视",
                subtitle = "已归类至「聊天」设置页，点击直达调整透明度与内容透视",
                statusPill = if (cfg.isChatChromePeekEnabled()) "透视开" else "${cfg.getChatCapsuleOpacityPct()}%",
                target = Page.CHAT,
                compact = true
            ))
            quickCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            val resetRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                setPadding(dpPx(14), dpPx(9), dpPx(14), dpPx(10))
            }
            resetRow.addView(MiuiWidgets.makeChip(
                activity, "分享配置", selected = true, palette = palette, dpPx = dpPx, solidPrimary = true
            ) {
                showConfigShareDialog(activity, cfg, palette, dpPx)
            })
            resetRow.addView(MiuiWidgets.makeChip(
                activity, "导入配置码", selected = false, palette = palette, dpPx = dpPx
            ) {
                showConfigImportDialog(activity, featureManager, palette, dpPx) {
                    renderAll()
                }
            })
            resetRow.addView(MiuiWidgets.makeChip(
                activity, "恢复默认", selected = false, palette = palette, dpPx = dpPx
            ) {
                cfg.setChatCardMarginXPct(6)
                cfg.setChatCardGapYPct(5)
                cfg.setChatCardRadiusMode(1)
                cfg.setGlobalCardRadiusDp(18)
                cfg.setDotLineStrokeLevel(1)
                cfg.setMomentsCardOpacityPct(88)
                cfg.setPinnedStarEnabled(true)
                cfg.setDotLineCanvasGridEnabled(true)
                cfg.resetBannerDockDiyDefaults()
                GlobalBgFeature.refreshAllLiveActivities(cfg)
                Toast.makeText(activity, "已恢复默认点线与顶底栏布局", Toast.LENGTH_SHORT).show()
                renderAll()
            })
            quickCard.addView(resetRow)
            contentBox.addView(quickCard)
        }

        fun renderAppearanceThemePage() {
            val cfg = featureManager.config
            val curAccentId = cfg.getDotLineAccent()
            val curMode = cfg.getGlobalBgMonetMode()

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "明暗模式与点线强调色", palette, dpPx))
            val colorCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx).apply {
                setPadding(dpPx(16), dpPx(14), dpPx(16), dpPx(12))
            }
            colorCard.addView(TextView(activity).apply {
                text = "明暗模式"
                textSize = 13f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textSecondary)
                setPadding(0, 0, 0, dpPx(8))
            })
            val modeRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, 0, dpPx(14))
            }
            for ((modeId, label) in listOf(
                DxConfig.MONET_MODE_LIGHT to "浅色点线",
                DxConfig.MONET_MODE_DARK to "深色点线",
                DxConfig.MONET_MODE_AUTO to "跟随系统"
            )) {
                modeRow.addView(MiuiWidgets.makeChip(
                    activity, label, selected = (curMode == modeId), palette = palette, dpPx = dpPx,
                    solidPrimary = (curMode == modeId)
                ) {
                    GlobalBgFeature.registerLiveActivity(activity)
                    cfg.setGlobalBgMonetMode(modeId)
                    GlobalBgFeature.refreshAllLiveActivities(cfg)
                    renderAll()
                })
            }
            colorCard.addView(modeRow)

            colorCard.addView(TextView(activity).apply {
                text = "点线强调色（按钮与激活态）"
                textSize = 13f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textSecondary)
                setPadding(0, 0, 0, dpPx(8))
            })
            for (rowChunk in MaterialMonetPalette.PRESETS.chunked(3)) {
                val palRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, 0, 0, dpPx(8))
                }
                rowChunk.forEachIndexed { idx, preset ->
                    val swatch = MaterialMonetPalette.resolveSwatch(activity, preset.id)
                    val selected = curAccentId == preset.id
                    val chip = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dpPx(10), dpPx(7), dpPx(10), dpPx(7))
                        layoutParams = LinearLayout.LayoutParams(
                            0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f
                        ).apply { marginEnd = if (idx < rowChunk.lastIndex) dpPx(7) else 0 }
                        background = MiuiWidgets.roundedBg(
                            if (selected) palette.primary else palette.secondaryBtnBg,
                            dpPx(14).toFloat(),
                            if (selected) palette.primary else palette.divider,
                            dpPx(1)
                        )
                        addView(View(activity).apply {
                            layoutParams = LinearLayout.LayoutParams(dpPx(11), dpPx(11)).apply {
                                marginEnd = dpPx(6)
                            }
                            background = MiuiWidgets.roundedBg(
                                swatch,
                                dpPx(6).toFloat(),
                                if (selected) 0xCCFFFFFF.toInt() else 0x44000000,
                                dpPx(1)
                            )
                        })
                        addView(TextView(activity).apply {
                            text = preset.label
                            textSize = 11.5f
                            maxLines = 1
                            setTypeface(Typeface.DEFAULT, if (selected) Typeface.BOLD else Typeface.NORMAL)
                            setTextColor(if (selected) palette.onPrimary else palette.textPrimary)
                        })
                        setOnClickListener {
                            GlobalBgFeature.registerLiveActivity(activity)
                            cfg.setDotLineAccent(preset.id)
                            GlobalBgFeature.refreshAllLiveActivities(cfg)
                            renderAll()
                        }
                    }
                    palRow.addView(chip)
                }
                colorCard.addView(palRow)
            }

            val isCustomRgbSel = curAccentId == DxConfig.ACCENT_CUSTOM_RGB
            val curCustomRgb = cfg.getDotLineCustomAccentRgb()
            val curHex = MaterialMonetPalette.formatHex(curCustomRgb)
            val rgbRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpPx(12), dpPx(9), dpPx(12), dpPx(9))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dpPx(2) }
                background = MiuiWidgets.roundedBg(
                    if (isCustomRgbSel) palette.primarySoftBg else palette.secondaryBtnBg,
                    dpPx(14).toFloat(),
                    if (isCustomRgbSel) palette.primary else palette.divider,
                    dpPx(1)
                )
                isClickable = true
                isFocusable = true
                attachPressFeedback(this, 0.98f)
                setOnClickListener {
                    showRgbAccentPickerDialog(activity, cfg, palette, dpPx) {
                        GlobalBgFeature.registerLiveActivity(activity)
                        GlobalBgFeature.refreshAllLiveActivities(cfg)
                        renderAll()
                    }
                }
            }
            rgbRow.addView(View(activity).apply {
                layoutParams = LinearLayout.LayoutParams(dpPx(18), dpPx(18)).apply { marginEnd = dpPx(9) }
                background = MiuiWidgets.roundedBg(curCustomRgb, dpPx(9).toFloat(), 0x55000000, dpPx(1))
            })
            rgbRow.addView(LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(activity).apply {
                    text = if (isCustomRgbSel) "自定义 RGB 强调色 · 已启用" else "自定义 RGB 调色板 / 输入 #色号"
                    textSize = 13f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(if (isCustomRgbSel) palette.primary else palette.textPrimary)
                })
                addView(TextView(activity).apply {
                    text = "当前色号 $curHex · 支持 R/G/B 滑块与十六进制代码"
                    textSize = 11f
                    setTextColor(palette.textSecondary)
                })
            })
            rgbRow.addView(TextView(activity).apply {
                text = "调色"
                textSize = 11.8f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.onPrimary)
                setPadding(dpPx(11), dpPx(5), dpPx(11), dpPx(5))
                background = MiuiWidgets.roundedBg(palette.primary, dpPx(10).toFloat())
            })
            colorCard.addView(rgbRow)
            contentBox.addView(colorCard)
        }

        fun renderAppearanceCardsPage() {
            val cfg = featureManager.config

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "全局卡片、线条与头像", palette, dpPx))
            val frameCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)
            val strokeRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpPx(16), dpPx(12), dpPx(16), dpPx(12))
            }
            strokeRow.addView(TextView(activity).apply {
                text = "卡片线条强度"
                textSize = 15f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            val curStroke = cfg.getDotLineStrokeLevel()
            for ((lvl, label) in listOf(0 to "极细", 1 to "标准", 2 to "清晰")) {
                strokeRow.addView(MiuiWidgets.makeChip(
                    activity, label, selected = (curStroke == lvl), palette = palette, dpPx = dpPx,
                    solidPrimary = (curStroke == lvl)
                ) {
                    cfg.setDotLineStrokeLevel(lvl)
                    if (cfg.isFeatureEnabled("global_bg")) {
                        GlobalBgFeature.refreshAllLiveActivities(cfg)
                    }
                    renderAll()
                })
            }
            frameCard.addView(strokeRow)
            frameCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            frameCard.addView(buildCardOpacitySliderBox(cfg))
            frameCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            addLiveDiySlider(cfg, frameCard, "全局卡片圆角半径", 0, 36, cfg.getGlobalCardRadiusDp(), "dp") {
                cfg.setGlobalCardRadiusDp(it)
            }
            frameCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            addLiveDiySlider(cfg, frameCard, "全局头像圆角弧度（50%=纯圆）", 0, 50, cfg.getGlobalAvatarRadiusPct(), "%") {
                cfg.setGlobalAvatarRadiusPct(it)
            }
            val avPresetRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpPx(16), 0, dpPx(16), dpPx(10))
            }
            val curAvPct = cfg.getGlobalAvatarRadiusPct()
            for ((pctVal, avLabel) in listOf(50 to "纯圆", 28 to "超椭圆", 14 to "微圆", 0 to "方角")) {
                avPresetRow.addView(MiuiWidgets.makeChip(
                    activity, avLabel, selected = kotlin.math.abs(curAvPct - pctVal) <= 2,
                    palette = palette, dpPx = dpPx, solidPrimary = kotlin.math.abs(curAvPct - pctVal) <= 2
                ) {
                    cfg.setGlobalAvatarRadiusPct(pctVal)
                    if (cfg.isFeatureEnabled("global_bg")) {
                        GlobalBgFeature.refreshAllLiveActivities(cfg)
                    }
                    renderAll()
                })
            }
            frameCard.addView(avPresetRow)
            frameCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            addLiveDiySlider(cfg, frameCard, "全局界面大小缩放", 80, 125, cfg.getUiScalePct(), "%") {
                cfg.setUiScalePct(it)
            }
            val uiScalePresetRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpPx(16), 0, dpPx(16), dpPx(10))
            }
            val curUiScale = cfg.getUiScalePct()
            for ((pctVal, sLabel) in listOf(90 to "紧凑 90%", 100 to "标准 100%", 110 to "舒展 110%", 120 to "大号 120%")) {
                val isSel = kotlin.math.abs(curUiScale - pctVal) <= 2
                uiScalePresetRow.addView(MiuiWidgets.makeChip(
                    activity, sLabel, selected = isSel, palette = palette, dpPx = dpPx, solidPrimary = isSel
                ) {
                    cfg.setUiScalePct(pctVal)
                    if (cfg.isFeatureEnabled("global_bg")) GlobalBgFeature.refreshAllLiveActivities(cfg)
                    renderAll()
                })
            }
            frameCard.addView(uiScalePresetRow)
            contentBox.addView(frameCard)

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "首页消息卡片布局", palette, dpPx))
            val layoutCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)
            val curMarginX = cfg.getChatCardMarginXPct()
            layoutCard.addView(makeStepperRow(
                title = "卡片左右边距",
                valueText = "${curMarginX}%",
                canDec = curMarginX > 0,
                canInc = curMarginX < 18,
                onDec = {
                    cfg.setChatCardMarginXPct(curMarginX - 1)
                    GlobalBgFeature.refreshAllLiveActivities(cfg)
                    renderAll()
                },
                onInc = {
                    cfg.setChatCardMarginXPct(curMarginX + 1)
                    GlobalBgFeature.refreshAllLiveActivities(cfg)
                    renderAll()
                }
            ))
            layoutCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            val curGapY = cfg.getChatCardGapYPct()
            layoutCard.addView(makeStepperRow(
                title = "卡片上下间隔",
                valueText = "${curGapY}级",
                canDec = curGapY > 0,
                canInc = curGapY < 16,
                onDec = {
                    cfg.setChatCardGapYPct(curGapY - 1)
                    GlobalBgFeature.refreshAllLiveActivities(cfg)
                    renderAll()
                },
                onInc = {
                    cfg.setChatCardGapYPct(curGapY + 1)
                    GlobalBgFeature.refreshAllLiveActivities(cfg)
                    renderAll()
                }
            ))
            layoutCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            val radRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpPx(16), dpPx(10), dpPx(16), dpPx(10))
            }
            radRow.addView(TextView(activity).apply {
                text = "卡片圆角预设"
                textSize = 14.5f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            val curRad = cfg.getChatCardRadiusMode()
            for ((rm, label) in listOf(0 to "小", 1 to "标准", 2 to "大")) {
                radRow.addView(MiuiWidgets.makeChip(
                    activity, label, selected = (curRad == rm), palette = palette, dpPx = dpPx,
                    solidPrimary = (curRad == rm)
                ) {
                    cfg.setChatCardRadiusMode(rm)
                    cfg.setGlobalCardRadiusDp(when (rm) { 0 -> 12; 2 -> 24; else -> 18 })
                    GlobalBgFeature.refreshAllLiveActivities(cfg)
                    renderAll()
                })
            }
            layoutCard.addView(radRow)
            layoutCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            layoutCard.addView(
                buildToggleRow(
                    title = "置顶聊天金色星标",
                    checked = cfg.isPinnedStarEnabled()
                ) { checked ->
                    cfg.setPinnedStarEnabled(checked)
                    GlobalBgFeature.refreshAllLiveActivities(cfg)
                }
            )
            contentBox.addView(layoutCard)
        }

        fun renderAppearanceWallpaperPage() {
            val cfg = featureManager.config
            val hasCustom = GlobalBgFeature.hasCustomWallpaper(cfg, featureManager.reportDir)

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "几何壁纸（免重载热切换）", palette, dpPx))
            val patCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx).apply {
                setPadding(dpPx(16), dpPx(12), dpPx(16), dpPx(12))
            }
            val curPatStyle = cfg.getCanvasPatternStyle()
            val curPatTint = cfg.getCanvasPatternTintPreset()
            patCard.addView(TextView(activity).apply {
                text = "壁纸纹理"
                textSize = 14f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
                setPadding(0, 0, 0, dpPx(8))
            })
            val hotApplyPattern: () -> Unit = {
                if (GlobalBgFeature.hasCustomWallpaper(cfg, featureManager.reportDir)) {
                    GlobalBgFeature.clearCustomWallpaper(cfg, featureManager.reportDir)
                } else if (cfg.isFeatureEnabled("global_bg")) {
                    GlobalBgFeature.refreshAllLiveActivities(cfg)
                }
                val liveSpec = com.example.dx.feature.globalBg.DotLinePatternRenderer.buildSpec(
                    cfg, activeScheme, activeScheme.isDark, dp
                )
                root.background = MiuiWidgets.monetSheetBg(
                    bitmap = null,
                    fallbackColor = activeScheme.canvasSurface,
                    radiusPx = 0f,
                    patternSpec = liveSpec,
                    dp = dp
                )
            }
            for (rowOpts in com.example.dx.feature.globalBg.DotLinePatternRenderer.STYLE_OPTIONS.chunked(3)) {
                val pRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dpPx(6) }
                }
                for (opt in rowOpts) {
                    val isSel = !hasCustom && curPatStyle == opt.id
                    val chip = MiuiWidgets.makeChip(
                        activity, opt.label, selected = isSel, palette = palette, dpPx = dpPx, solidPrimary = isSel
                    ) {
                        cfg.setCanvasPatternStyle(opt.id)
                        hotApplyPattern()
                        renderAll()
                    }
                    chip.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dpPx(6)
                    }
                    pRow.addView(chip)
                }
                patCard.addView(pRow)
            }

            if (curPatStyle != DxConfig.PATTERN_NONE) {
                patCard.addView(TextView(activity).apply {
                    text = "底纹与画布色调"
                    textSize = 13f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(palette.textPrimary)
                    setPadding(0, dpPx(8), 0, dpPx(6))
                })
                for (rowTints in com.example.dx.feature.globalBg.DotLinePatternRenderer.TINT_OPTIONS.chunked(3)) {
                    val tRow = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dpPx(6) }
                    }
                    for (opt in rowTints) {
                        val isSel = curPatTint == opt.id
                        val chip = MiuiWidgets.makeChip(
                            activity, opt.label, selected = isSel, palette = palette, dpPx = dpPx, solidPrimary = isSel
                        ) {
                            cfg.setCanvasPatternTintPreset(opt.id)
                            if (opt.id != DxConfig.PATTERN_TINT_NEUTRAL && cfg.getCanvasPatternSaturationPct() == 0) {
                                cfg.setCanvasPatternSaturationPct(45)
                            }
                            hotApplyPattern()
                            renderAll()
                        }
                        chip.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginEnd = dpPx(6)
                        }
                        tRow.addView(chip)
                    }
                    patCard.addView(tRow)
                }

                fun addDiySlider(
                    title: String,
                    minVal: Int,
                    maxVal: Int,
                    initVal: Int,
                    unitSuffix: String,
                    onUpdate: (Int) -> Unit
                ) {
                    val rowHeader = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(0, dpPx(8), 0, dpPx(2))
                    }
                    rowHeader.addView(TextView(activity).apply {
                        text = title
                        textSize = 13f
                        setTextColor(palette.textPrimary)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    val valTv = TextView(activity).apply {
                        text = "$initVal$unitSuffix"
                        textSize = 12f
                        setTypeface(Typeface.DEFAULT_BOLD)
                        setTextColor(palette.primary)
                    }
                    rowHeader.addView(valTv)
                    patCard.addView(rowHeader)
                    patCard.addView(SeekBar(activity).apply {
                        max = maxVal - minVal
                        progress = (initVal - minVal).coerceIn(0, max)
                        progressTintList = ColorStateList.valueOf(palette.primary)
                        thumbTintList = ColorStateList.valueOf(palette.primary)
                        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                                val v = minVal + p
                                valTv.text = "$v$unitSuffix"
                                if (fromUser) {
                                    onUpdate(v)
                                    hotApplyPattern()
                                }
                            }
                            override fun onStartTrackingTouch(sb: SeekBar?) {}
                            override fun onStopTrackingTouch(sb: SeekBar?) {
                                hotApplyPattern()
                            }
                        })
                    })
                }

                addDiySlider("图案大小 / 间距", 35, 250, cfg.getCanvasPatternScalePct(), "%") {
                    cfg.setCanvasPatternScalePct(it)
                }
                addDiySlider("线条 / 点阵粗细", 35, 250, cfg.getCanvasPatternWeightPct(), "%") {
                    cfg.setCanvasPatternWeightPct(it)
                }
                addDiySlider("底纹浓度 / 对比度", 0, 100, cfg.getCanvasPatternOpacityPct(), "%") {
                    cfg.setCanvasPatternOpacityPct(it)
                }
                addDiySlider("色彩饱和度", 0, 100, cfg.getCanvasPatternSaturationPct(), "%") {
                    cfg.setCanvasPatternSaturationPct(it)
                }
            }
            contentBox.addView(patCard)

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "自定义相册壁纸", palette, dpPx))
            val customCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx).apply {
                setPadding(dpPx(16), dpPx(14), dpPx(16), dpPx(14))
            }
            val customInfoRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, dpPx(12))
            }
            val thumbBmp = if (hasCustom) {
                GlobalBgFeature.loadCustomWallpaperThumbnail(cfg, featureManager.reportDir)
            } else null
            if (thumbBmp != null) {
                customInfoRow.addView(ImageView(activity).apply {
                    setImageBitmap(thumbBmp)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    clipToOutline = true
                    outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(view: View, outline: Outline) {
                            outline.setRoundRect(0, 0, view.width, view.height, dpPx(12).toFloat())
                        }
                    }
                    layoutParams = LinearLayout.LayoutParams(dpPx(54), dpPx(72)).apply {
                        marginEnd = dpPx(12)
                    }
                })
            }
            customInfoRow.addView(LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(activity).apply {
                    text = if (hasCustom) "已启用自定义壁纸" else "纯净点线画布"
                    textSize = 14.2f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(palette.textPrimary)
                })
            })
            customCard.addView(customInfoRow)

            val customBtnRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            customBtnRow.addView(TextView(activity).apply {
                text = if (hasCustom) "更换壁纸" else "从相册选择壁纸"
                textSize = 13f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.onPrimary)
                gravity = Gravity.CENTER
                setPadding(dpPx(14), dpPx(10), dpPx(14), dpPx(10))
                background = MiuiWidgets.rippleRoundedBg(palette.primary, palette.ripple, dpPx(14).toFloat())
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    GlobalBgFeature.registerLiveActivity(activity)
                    GlobalBgFeature.launchCustomWallpaperPicker(activity, cfg, featureManager.reportDir) {
                        renderAll()
                    }
                }
            })
            if (hasCustom) {
                customBtnRow.addView(TextView(activity).apply {
                    text = "恢复纯色"
                    textSize = 13f
                    setTextColor(if (activeScheme.isDark) 0xFFFF6B6B.toInt() else 0xFFD93025.toInt())
                    gravity = Gravity.CENTER
                    setPadding(dpPx(12), dpPx(10), dpPx(12), dpPx(10))
                    background = MiuiWidgets.rippleRoundedBg(palette.secondaryBtnBg, palette.ripple, dpPx(14).toFloat())
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginStart = dpPx(8)
                    }
                    setOnClickListener {
                        GlobalBgFeature.clearCustomWallpaper(cfg, featureManager.reportDir)
                        Toast.makeText(activity, "已清除壁纸，恢复纯净点线底色", Toast.LENGTH_SHORT).show()
                        renderAll()
                    }
                })
            }
            customCard.addView(customBtnRow)
            contentBox.addView(customCard)

            if (hasCustom) {
                val blurCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)
                blurCard.addView(buildWallpaperBlurSliderSection(cfg))
                blurCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                addLiveDiySlider(cfg, blurCard, "壁纸柔雾遮罩", 0, 95, cfg.getGlobalBgVeilPercent(), "%") {
                    cfg.setGlobalBgVeilPercent(it)
                }
                blurCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                blurCard.addView(
                    buildToggleRow(
                        title = "壁纸上下边缘柔和渐隐",
                        checked = cfg.isWallpaperEdgeScrimEnabled()
                    ) { enabled ->
                        cfg.setWallpaperEdgeScrimEnabled(enabled)
                        if (cfg.isFeatureEnabled("global_bg")) {
                            GlobalBgFeature.refreshAllLiveActivities(cfg)
                        }
                    }
                )
                contentBox.addView(blurCard)
            }
        }

        fun renderAppearanceFontPage() {
            val cfg = featureManager.config
            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "全局字体管理", palette, dpPx))
            val curFont = cfg.getAppFontStyle()
            val fontCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx).apply {
                setPadding(dpPx(16), dpPx(12), dpPx(16), dpPx(12))
            }
            val fontHeader = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, dpPx(8))
            }
            fontHeader.addView(TextView(activity).apply {
                text = "字体样式"
                textSize = 14.5f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            fontHeader.addView(TextView(activity).apply {
                text = "点线 UI · 13:37"
                textSize = 12.5f * cfg.fontScaleFactor()
                setTextColor(palette.primary)
                DxFontManager.markSkipFontScale(this)
                DxFontManager.resolveTypeface(curFont)?.let { typeface = it }
            })
            fontCard.addView(fontHeader)

            val fontSizeCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)
            addLiveDiySlider(cfg, fontSizeCard, "全局字体大小缩放", 80, 130, cfg.getFontScalePct(), "%") { pct ->
                cfg.setFontScalePct(pct)
                DxFontManager.onFontScaleChanged(pct, root)
            }
            val fontScaleRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpPx(16), 0, dpPx(16), dpPx(10))
            }
            val curFontScale = cfg.getFontScalePct()
            for ((pctVal, fLabel) in listOf(88 to "精致 88%", 100 to "标准 100%", 112 to "舒适 112%", 124 to "大字 124%")) {
                val isSel = kotlin.math.abs(curFontScale - pctVal) <= 2
                fontScaleRow.addView(MiuiWidgets.makeChip(
                    activity, fLabel, selected = isSel, palette = palette, dpPx = dpPx, solidPrimary = isSel
                ) {
                    cfg.setFontScalePct(pctVal)
                    DxFontManager.onFontScaleChanged(pctVal, root)
                    if (cfg.isFeatureEnabled("global_bg")) GlobalBgFeature.refreshAllLiveActivities(cfg)
                    renderAll()
                })
            }
            fontSizeCard.addView(fontScaleRow)
            contentBox.addView(fontSizeCard)
            contentBox.addView(View(activity).apply {
                layoutParams = LinearLayout.LayoutParams(1, dpPx(10))
            })

            val isDefaultSel = curFont == DxConfig.FONT_DEFAULT
            val defaultRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dpPx(7) }
            }
            defaultRow.addView(
                MiuiWidgets.makeChip(
                    activity, "系统默认字体", isDefaultSel, palette, dpPx, solidPrimary = isDefaultSel
                ) {
                    cfg.setAppFontStyle(DxConfig.FONT_DEFAULT)
                    DxFontManager.onFontSettingChanged(DxConfig.FONT_DEFAULT, root)
                    if (cfg.isFeatureEnabled("global_bg")) {
                        GlobalBgFeature.refreshAllLiveActivities(cfg)
                    }
                    showSonner("已切换为系统默认字体", DotLineSonnerHost.Tone.SUCCESS)
                    renderAll()
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                }
            )
            fontCard.addView(defaultRow)

            val savedFonts = DxFontManager.listSavedCustomFonts(activity)
            if (savedFonts.isNotEmpty()) {
                fontCard.addView(TextView(activity).apply {
                    text = "已导入字体库（点击切换，长按删除）"
                    textSize = 11.5f
                    setTextColor(palette.textSecondary)
                    setPadding(0, dpPx(6), 0, dpPx(6))
                })
                for (rowFonts in savedFonts.chunked(2)) {
                    val cfRow = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dpPx(7) }
                    }
                    rowFonts.forEachIndexed { idx, sf ->
                        val isSel = curFont == sf.styleId
                        val chip = MiuiWidgets.makeChip(
                            activity, sf.displayName, isSel, palette, dpPx, solidPrimary = isSel
                        ) {
                            cfg.setAppFontStyle(sf.styleId)
                            DxFontManager.onFontSettingChanged(sf.styleId, root)
                            if (cfg.isFeatureEnabled("global_bg")) {
                                GlobalBgFeature.refreshAllLiveActivities(cfg)
                            }
                            Toast.makeText(activity, "已切换自定义字体：${sf.displayName}", Toast.LENGTH_SHORT).show()
                            renderAll()
                        }
                        chip.setOnLongClickListener {
                            if (DxFontManager.deleteCustomFont(sf.styleId, activity)) {
                                Toast.makeText(activity, "已删除字体：${sf.displayName}", Toast.LENGTH_SHORT).show()
                                renderAll()
                            }
                            true
                        }
                        chip.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (idx == 0 && rowFonts.size > 1) marginEnd = dpPx(8)
                        }
                        DxFontManager.resolveTypeface(sf.styleId)?.let { tf -> chip.typeface = tf }
                        cfRow.addView(chip)
                    }
                    fontCard.addView(cfRow)
                }
            }

            val importFontBtn = TextView(activity).apply {
                text = "导入自定义字体 (.ttf / .otf)"
                textSize = 13f
                setTypeface(Typeface.DEFAULT_BOLD)
                gravity = Gravity.CENTER
                setTextColor(palette.onPrimary)
                setPadding(dpPx(14), dpPx(10), dpPx(14), dpPx(10))
                background = MiuiWidgets.rippleRoundedBg(palette.primary, palette.ripple, dpPx(13).toFloat())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dpPx(6) }
                isClickable = true
                isFocusable = true
                attachPressFeedback(this, 0.96f)
                setOnClickListener {
                    GlobalBgFeature.registerLiveActivity(activity)
                    GlobalBgFeature.launchCustomFontPicker(activity, cfg) {
                        renderAll()
                    }
                }
            }
            fontCard.addView(importFontBtn)
            contentBox.addView(fontCard)
        }

        fun renderAppearanceChromePage() {
            val cfg = featureManager.config
            val isLeftHanded = cfg.isGlobalBgLeftHanded()

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "首页顶栏 Banner 与灵动提醒", palette, dpPx))
            val weatherCardCfg = MiuiWidgets.makeGroupCard(activity, palette, dpPx)

            val bStyleRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpPx(16), dpPx(12), dpPx(16), dpPx(10))
            }
            bStyleRow.addView(TextView(activity).apply {
                text = "顶栏样式"
                textSize = 14.5f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            val curBannerStyle = cfg.getBannerStyle()
            for ((stId, stLabel) in listOf(
                DxConfig.BANNER_STYLE_BAR to "经典通栏",
                DxConfig.BANNER_STYLE_CAPSULE to "独立三胶囊"
            )) {
                bStyleRow.addView(MiuiWidgets.makeChip(
                    activity, stLabel, selected = curBannerStyle == stId, palette = palette, dpPx = dpPx,
                    solidPrimary = curBannerStyle == stId
                ) {
                    cfg.setBannerStyle(stId)
                    GlobalBgFeature.refreshAllLiveActivities(cfg)
                    showSonner("顶栏已切换为「$stLabel」", DotLineSonnerHost.Tone.SUCCESS)
                    renderAll()
                })
            }
            weatherCardCfg.addView(bStyleRow)
            weatherCardCfg.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            addLiveDiySlider(cfg, weatherCardCfg, "顶栏垂直位置微调", -48, 64, cfg.getBannerOffsetYDp(), "dp", signedPrefix = true) {
                cfg.setBannerOffsetYDp(it)
            }
            weatherCardCfg.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            addLiveDiySlider(cfg, weatherCardCfg, "顶栏高度大小", 60, 160, cfg.getBannerHeightPct(), "%") {
                cfg.setBannerHeightPct(it)
            }
            weatherCardCfg.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            addLiveDiySlider(cfg, weatherCardCfg, "顶栏内部元素缩放", 60, 140, cfg.getBannerScalePct(), "%") {
                cfg.setBannerScalePct(it)
            }
            if (curBannerStyle == DxConfig.BANNER_STYLE_CAPSULE) {
                weatherCardCfg.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                weatherCardCfg.addView(TextView(activity).apply {
                    text = "三胶囊样式精调"
                    textSize = 13f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(palette.primary)
                    setPadding(dpPx(16), dpPx(10), dpPx(16), dpPx(2))
                })
                addLiveDiySlider(cfg, weatherCardCfg, "中央信息胶囊高度", 24, 72, cfg.getBannerCapsuleHeightDp(), "dp") {
                    cfg.setBannerCapsuleHeightDp(it)
                }
                weatherCardCfg.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                addLiveDiySlider(cfg, weatherCardCfg, "三胶囊圆角弧度", 0, 50, cfg.getBannerCapsuleRadiusPct(), "%") {
                    cfg.setBannerCapsuleRadiusPct(it)
                }
                weatherCardCfg.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                addLiveDiySlider(cfg, weatherCardCfg, "三胶囊背景不透明度", 0, 100, cfg.getBannerCapsuleOpacityPct(), "%") {
                    cfg.setBannerCapsuleOpacityPct(it)
                }
                weatherCardCfg.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                addLiveDiySlider(cfg, weatherCardCfg, "三胶囊横向间距", 0, 32, cfg.getBannerCapsuleGapDp(), "dp") {
                    cfg.setBannerCapsuleGapDp(it)
                }
                weatherCardCfg.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                addLiveDiySlider(cfg, weatherCardCfg, "左右头像与搜索胶囊尺寸", 24, 68, cfg.getBannerCapsuleSideSizeDp(), "dp") {
                    cfg.setBannerCapsuleSideSizeDp(it)
                }
                weatherCardCfg.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                val capStrokeRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dpPx(16), dpPx(9), dpPx(16), dpPx(10))
                }
                capStrokeRow.addView(TextView(activity).apply {
                    text = "三胶囊描边"
                    textSize = 14f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(palette.textPrimary)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                val curCapStroke = cfg.getBannerCapsuleStrokeLevel()
                for ((sl, slLabel) in listOf(0 to "无", 1 to "极细", 2 to "标准", 3 to "清晰")) {
                    capStrokeRow.addView(MiuiWidgets.makeChip(
                        activity, slLabel, selected = curCapStroke == sl, palette = palette, dpPx = dpPx,
                        solidPrimary = curCapStroke == sl
                    ) {
                        cfg.setBannerCapsuleStrokeLevel(sl)
                        GlobalBgFeature.refreshAllLiveActivities(cfg)
                        renderAll()
                    })
                }
                weatherCardCfg.addView(capStrokeRow)
            }
            weatherCardCfg.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            weatherCardCfg.addView(
                buildToggleRow(
                    title = "危险天气顶栏滚动提醒",
                    subtitle = "3小时防打扰，极端灾害直报",
                    checked = cfg.isBannerWeatherAlertEnabled()
                ) { checked ->
                    cfg.setBannerWeatherAlertEnabled(checked)
                    GlobalBgFeature.refreshAllLiveActivities(cfg)
                }
            )
            weatherCardCfg.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            weatherCardCfg.addView(
                buildToggleRow(
                    title = "课前 20 分钟课程滚动提醒",
                    checked = cfg.isBannerCourseAlertEnabled()
                ) { checked ->
                    cfg.setBannerCourseAlertEnabled(checked)
                    GlobalBgFeature.refreshAllLiveActivities(cfg)
                }
            )
            weatherCardCfg.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            val cardModeRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpPx(16), dpPx(12), dpPx(16), dpPx(10))
            }
            cardModeRow.addView(TextView(activity).apply {
                text = "负一屏默认翻折卡片"
                textSize = 14.5f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            val curCardMode = cfg.getMinusOneCardMode()
            for ((modeId, label) in listOf(
                DxConfig.MINUS_ONE_CARD_WEATHER to "6节点天气",
                DxConfig.MINUS_ONE_CARD_CASHFLOW to "消费曲线"
            )) {
                cardModeRow.addView(MiuiWidgets.makeChip(
                    activity,
                    label,
                    selected = (curCardMode == modeId),
                    palette = palette,
                    dpPx = dpPx,
                    solidPrimary = (curCardMode == modeId)
                ) {
                    cfg.setMinusOneCardMode(modeId)
                    showSonner("负一屏默认已切换为「$label」", DotLineSonnerHost.Tone.SUCCESS)
                    renderAll()
                })
            }
            weatherCardCfg.addView(cardModeRow)
            weatherCardCfg.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            val testAlertWrap = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpPx(16), dpPx(10), dpPx(16), dpPx(14))
            }
            testAlertWrap.addView(TextView(activity).apply {
                text = "测试异常天气滚动提醒（模拟预警 · 滚动两遍）"
                textSize = 13f
                setTypeface(Typeface.DEFAULT_BOLD)
                gravity = Gravity.CENTER
                setTextColor(palette.onPrimary)
                setPadding(dpPx(14), dpPx(10), dpPx(14), dpPx(10))
                background = MiuiWidgets.rippleRoundedBg(palette.primary, palette.ripple, dpPx(13).toFloat())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                isClickable = true
                isFocusable = true
                attachPressFeedback(this, 0.96f)
                setOnClickListener {
                    GlobalBgFeature.triggerBannerWeatherAlertTest(activity)
                    Toast.makeText(activity, "已触发异常天气测试提醒，返回首页顶栏即可查看两遍滚动效果", Toast.LENGTH_SHORT).show()
                    if (activity.javaClass.simpleName == "LauncherUI" && dialog.isShowing) {
                        dialog.dismiss()
                    }
                }
            })
            weatherCardCfg.addView(testAlertWrap)
            contentBox.addView(weatherCardCfg)

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "底部 Dock 导航栏", palette, dpPx))
            val handCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)
            val dockPlusOn = cfg.isDockPlusButtonEnabled()
            handCard.addView(
                buildToggleRow(
                    title = "显示底部独立「+」号按钮",
                    checked = dockPlusOn
                ) { enabled ->
                    GlobalBgFeature.registerLiveActivity(activity)
                    cfg.setDockPlusButtonEnabled(enabled)
                    GlobalBgFeature.refreshAllLiveActivities(cfg)
                    renderAll()
                }
            )
            if (dockPlusOn) {
                handCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                val handRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(dpPx(16), dpPx(10), dpPx(16), dpPx(10))
                }
                for ((leftFlag, label) in listOf(
                    false to "右手模式（+在右）",
                    true to "左撇子模式（+在左）"
                )) {
                    handRow.addView(MiuiWidgets.makeChip(
                        activity, label, selected = (isLeftHanded == leftFlag), palette = palette, dpPx = dpPx,
                        solidPrimary = (isLeftHanded == leftFlag)
                    ) {
                        GlobalBgFeature.registerLiveActivity(activity)
                        cfg.setGlobalBgLeftHanded(leftFlag)
                        GlobalBgFeature.refreshAllLiveActivities(cfg)
                        renderAll()
                    })
                }
                handCard.addView(handRow)
            }
            handCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            addLiveDiySlider(cfg, handCard, "Dock 底部位置微调", -24, 64, cfg.getDockOffsetYDp(), "dp", signedPrefix = true) {
                cfg.setDockOffsetYDp(it)
            }
            handCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            addLiveDiySlider(cfg, handCard, "Dock 胶囊高度大小", 38, 88, cfg.getDockHeightDp(), "dp") {
                cfg.setDockHeightDp(it)
            }
            handCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            addLiveDiySlider(cfg, handCard, "Dock 图标与文字缩放", 65, 135, cfg.getDockScalePct(), "%") {
                cfg.setDockScalePct(it)
            }
            handCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            addLiveDiySlider(cfg, handCard, "Dock 横向宽度比例", 55, 100, cfg.getDockWidthPct(), "%") {
                cfg.setDockWidthPct(it)
            }
            contentBox.addView(handCard)
        }

        fun renderChatPage() {
            val cfg = featureManager.config

            addFeatureGroupCard("核心聊天增强", listOf("anti_revoke", "avatar_time", "bubble_theme", "forward_limit"))

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "聊天顶栏与底栏胶囊", palette, dpPx))
            val chatChromeCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)
            val chatCapOn = cfg.isChatCapsuleChromeEnabled()
            chatChromeCard.addView(
                buildToggleRow(
                    title = "聊天页三胶囊顶栏与胶囊底栏",
                    subtitle = "独立返回 / 标题 / 更多三胶囊顶栏与悬浮输入底栏",
                    checked = chatCapOn
                ) { checked ->
                    cfg.setChatCapsuleChromeEnabled(checked)
                    GlobalBgFeature.refreshAllLiveActivities(cfg)
                    renderAll()
                }
            )
            if (chatCapOn) {
                chatChromeCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                chatChromeCard.addView(
                    buildToggleRow(
                        title = "透明 Banner 与 Dock 透视聊天内容",
                        subtitle = "消息可延伸滚动至顶栏与底栏胶囊下方透视显示（弹起键盘自动避让）",
                        checked = cfg.isChatChromePeekEnabled()
                    ) { enabled ->
                        cfg.setChatChromePeekEnabled(enabled)
                        if (enabled && cfg.getChatCapsuleOpacityPct() > 70) {
                            cfg.setChatCapsuleOpacityPct(62)
                            Toast.makeText(activity, "已开启透明透视（胶囊透明度自动调至 62%，可自由调整）", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(activity, if (enabled) "聊天透明透视已开启" else "聊天透明透视已关闭", Toast.LENGTH_SHORT).show()
                        }
                        GlobalBgFeature.refreshAllLiveActivities(cfg)
                        renderAll()
                    }
                )
                chatChromeCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                val curCapOp = cfg.getChatCapsuleOpacityPct()
                addLiveDiySlider(cfg, chatChromeCard, "聊天页胶囊透明度", 0, 100, curCapOp, "%") {
                    cfg.setChatCapsuleOpacityPct(it)
                }
                val capPresetRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dpPx(16), 0, dpPx(16), dpPx(10))
                }
                for ((pct, pLbl) in listOf(0 to "全透 0%", 45 to "轻透 45%", 75 to "磨砂 75%", 92 to "纯净 92%")) {
                    val isSel = kotlin.math.abs(curCapOp - pct) <= 4
                    capPresetRow.addView(MiuiWidgets.makeChip(
                        activity, pLbl, selected = isSel, palette = palette, dpPx = dpPx, solidPrimary = isSel
                    ) {
                        cfg.setChatCapsuleOpacityPct(pct)
                        GlobalBgFeature.refreshAllLiveActivities(cfg)
                        renderAll()
                    })
                }
                chatChromeCard.addView(capPresetRow)
            }
            chatChromeCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            run {
                val curRpStyle = cfg.getRedPacketCardStyle()
                val rpBox = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dpPx(16), dpPx(10), dpPx(16), dpPx(10))
                }
                rpBox.addView(TextView(activity).apply {
                    text = "红包与转账卡片样式"
                    textSize = 14.5f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(palette.textPrimary)
                    setPadding(0, 0, 0, dpPx(8))
                })
                val rpRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                for ((rpKey, rpLabel) in listOf(
                    DxConfig.RED_PACKET_STYLE_SOLID to "实体不透明（推荐）",
                    DxConfig.RED_PACKET_STYLE_TRANSPARENT to "半透明透视"
                )) {
                    val isSel = curRpStyle == rpKey
                    rpRow.addView(MiuiWidgets.makeChip(
                        activity, rpLabel, selected = isSel, palette = palette, dpPx = dpPx, solidPrimary = isSel
                    ) {
                        cfg.setRedPacketCardStyle(rpKey)
                        com.example.dx.feature.bubbleTheme.BubbleThemeFeature.refreshRedPacketCardStyle(
                            cfg.isRedPacketTransparentEnabled()
                        )
                        showSonner("红包与转账样式已设为：$rpLabel", DotLineSonnerHost.Tone.SUCCESS)
                        renderAll()
                    })
                }
                rpBox.addView(rpRow)
                chatChromeCard.addView(rpBox)
            }
            contentBox.addView(chatChromeCard)

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "聊天交互与动效", palette, dpPx))
            val interactCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)
            interactCard.addView(
                buildToggleRow(
                    title = "左滑消息引用回复",
                    checked = cfg.isSwipeQuoteEnabled()
                ) { enabled ->
                    cfg.setSwipeQuoteEnabled(enabled)
                    Toast.makeText(activity, if (enabled) "左滑引用回复已开启" else "左滑引用回复已关闭", Toast.LENGTH_SHORT).show()
                }
            )
            interactCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            run {
                val curMode = cfg.getDoubleTapBubbleMode()
                val dtBox = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dpPx(16), dpPx(10), dpPx(16), dpPx(10))
                }
                dtBox.addView(TextView(activity).apply {
                    text = "气泡双击快捷响应"
                    textSize = 14.5f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(palette.textPrimary)
                    setPadding(0, 0, 0, dpPx(8))
                })
                val chipRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                for ((mKey, mLabel) in listOf(
                    DxConfig.DOUBLE_TAP_PILL to "浮动胶囊",
                    DxConfig.DOUBLE_TAP_COPY to "一键复制",
                    DxConfig.DOUBLE_TAP_QUOTE to "一键引用",
                    DxConfig.DOUBLE_TAP_OFF to "关闭"
                )) {
                    chipRow.addView(MiuiWidgets.makeChip(
                        activity, mLabel, curMode == mKey, palette, dpPx, solidPrimary = (curMode == mKey)
                    ) {
                        cfg.setDoubleTapBubbleMode(mKey)
                        renderAll()
                        Toast.makeText(activity, "气泡双击响应：$mLabel", Toast.LENGTH_SHORT).show()
                    })
                }
                dtBox.addView(chipRow)
                interactCard.addView(dtBox)
            }
            interactCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            run {
                val curSendAnim = cfg.getSendAnimStyle()
                val sendBox = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dpPx(16), dpPx(10), dpPx(16), dpPx(10))
                }
                sendBox.addView(TextView(activity).apply {
                    text = "发送消息动效"
                    textSize = 14.5f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(palette.textPrimary)
                    setPadding(0, 0, 0, dpPx(8))
                })
                val chipRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                for ((sKey, sLabel) in listOf(
                    DxConfig.SEND_ANIM_POP_BOUNCE to "底部钻出弹跳",
                    DxConfig.SEND_ANIM_FLY_UP to "气泡飞入",
                    DxConfig.SEND_ANIM_OFF to "关闭"
                )) {
                    chipRow.addView(MiuiWidgets.makeChip(
                        activity, sLabel, curSendAnim == sKey, palette, dpPx, solidPrimary = (curSendAnim == sKey)
                    ) {
                        cfg.setSendAnimStyle(sKey)
                        renderAll()
                        Toast.makeText(activity, "发送消息动效：$sLabel", Toast.LENGTH_SHORT).show()
                    })
                }
                sendBox.addView(chipRow)
                interactCard.addView(sendBox)
            }
            interactCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            interactCard.addView(
                buildToggleRow(
                    title = "输入框打字跳动渐显",
                    checked = cfg.isInputPopAnimEnabled()
                ) { enabled ->
                    cfg.setInputPopAnimEnabled(enabled)
                    ChatInputEffectsEngine.onSettingsChanged()
                }
            )
            interactCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            interactCard.addView(
                buildToggleRow(
                    title = "输入框删除粒子破碎",
                    checked = cfg.isInputDeleteParticlesEnabled()
                ) { enabled ->
                    cfg.setInputDeleteParticlesEnabled(enabled)
                    ChatInputEffectsEngine.onSettingsChanged()
                }
            )
            interactCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            interactCard.addView(
                buildToggleRow(
                    title = "「正在输入中」呼吸波浪",
                    checked = cfg.isTypingWaveEnabled()
                ) { enabled ->
                    cfg.setTypingWaveEnabled(enabled)
                }
            )
            interactCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            interactCard.addView(
                buildToggleRow(
                    title = "语音气泡动态声波",
                    checked = cfg.isVoiceWaveEnabled()
                ) { enabled ->
                    cfg.setVoiceWaveEnabled(enabled)
                }
            )
            interactCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            addLiveDiySlider(cfg, interactCard, "消息气泡动画速度（越大越快）", 40, 250, cfg.getBubbleAnimSpeedPct(), "%") { pct ->
                cfg.setBubbleAnimSpeedPct(pct)
            }
            val bSpdRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpPx(16), 0, dpPx(16), dpPx(10))
            }
            val curBSpd = cfg.getBubbleAnimSpeedPct()
            for ((spdVal, spdLbl) in listOf(65 to "柔缓 65%", 100 to "标准 100%", 150 to "迅捷 150%", 200 to "极速 200%")) {
                val isSel = kotlin.math.abs(curBSpd - spdVal) <= 5
                bSpdRow.addView(MiuiWidgets.makeChip(
                    activity, spdLbl, selected = isSel, palette = palette, dpPx = dpPx, solidPrimary = isSel
                ) {
                    cfg.setBubbleAnimSpeedPct(spdVal)
                    renderAll()
                })
            }
            interactCard.addView(bSpdRow)
            contentBox.addView(interactCard)

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "聊天进出转场动画", palette, dpPx))
            val animCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx).apply {
                setPadding(dpPx(16), dpPx(14), dpPx(16), dpPx(10))
            }
            val curAnim = cfg.getChatTransitionStyle()
            val animRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
            for ((animId, label) in listOf(
                DxConfig.CHAT_ANIM_WIPE_RTL to "右滑遮罩",
                DxConfig.CHAT_ANIM_CARD_EXPAND to "卡片展开遮罩",
                DxConfig.CHAT_ANIM_DEFAULT to "微信默认"
            )) {
                animRow.addView(MiuiWidgets.makeChip(
                    activity, label, selected = (curAnim == animId), palette = palette, dpPx = dpPx,
                    solidPrimary = (curAnim == animId)
                ) {
                    cfg.setChatTransitionStyle(animId)
                    Toast.makeText(activity, "聊天进出动画已设为：$label", Toast.LENGTH_SHORT).show()
                    renderAll()
                })
            }
            animCard.addView(animRow)
            animCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            addLiveDiySlider(cfg, animCard, "聊天窗口动画速度（越大越快）", 40, 250, cfg.getChatTransitionSpeedPct(), "%") { pct ->
                cfg.setChatTransitionSpeedPct(pct)
            }
            contentBox.addView(animCard)
        }

        fun renderMomentsPage() {
            val cfg = featureManager.config
            val refreshLive = {
                if (cfg.isFeatureEnabled("global_bg")) {
                    GlobalBgFeature.refreshAllLiveActivities(cfg)
                }
            }

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "朋友圈卡片美化", palette, dpPx))
            val uiCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)
            uiCard.addView(
                buildToggleRow(
                    title = "朋友圈点线卡片美化",
                    checked = cfg.isMomentsCardEnabled()
                ) { enabled ->
                    cfg.setMomentsCardEnabled(enabled)
                    refreshLive()
                    renderAll()
                }
            )
            if (cfg.isMomentsCardEnabled()) {
                uiCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                uiCard.addView(
                    buildToggleRow(
                        title = "隐藏个人封面与头像",
                        checked = cfg.isMomentsHideCoverEnabled()
                    ) { enabled ->
                        cfg.setMomentsHideCoverEnabled(enabled)
                        refreshLive()
                    }
                )
                uiCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                uiCard.addView(
                    buildToggleRow(
                        title = "顶栏消息提醒铃铛",
                        checked = cfg.isMomentsBannerBellEnabled()
                    ) { enabled ->
                        cfg.setMomentsBannerBellEnabled(enabled)
                        refreshLive()
                    }
                )
                uiCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                uiCard.addView(
                    buildToggleRow(
                        title = "点击卡片空白处查看详情",
                        checked = cfg.isMomentsTapDetailEnabled()
                    ) { enabled ->
                        cfg.setMomentsTapDetailEnabled(enabled)
                        refreshLive()
                    }
                )
                uiCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                uiCard.addView(buildCardOpacitySliderBox(cfg))
            }
            contentBox.addView(uiCard)

            if (cfg.isMomentsCardEnabled()) {
                contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "文字行数与展开", palette, dpPx))
                val textCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)

                val lineBox = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dpPx(16), dpPx(10), dpPx(16), dpPx(10))
                }
                lineBox.addView(TextView(activity).apply {
                    text = "默认折叠行数"
                    textSize = 14.2f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(palette.textPrimary)
                    setPadding(0, 0, 0, dpPx(8))
                })
                val lineRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val curLines = cfg.getMomentsMaxTextLines()
                for ((linesVal, label) in listOf(2 to "2行", 3 to "3行", 4 to "4行", 6 to "6行", 0 to "不限")) {
                    lineRow.addView(
                        MiuiWidgets.makeChip(
                            activity,
                            label,
                            selected = (curLines == linesVal),
                            palette = palette,
                            dpPx = dpPx,
                            solidPrimary = (curLines == linesVal)
                        ) {
                            cfg.setMomentsMaxTextLines(linesVal)
                            refreshLive()
                            renderAll()
                        }
                    )
                }
                lineBox.addView(lineRow)
                textCard.addView(lineBox)

                if (curLines > 0) {
                    textCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                    textCard.addView(
                        buildToggleRow(
                            title = "显示「展开全文 / 收起」",
                            checked = cfg.isMomentsShowExpandHintEnabled()
                        ) { enabled ->
                            cfg.setMomentsShowExpandHintEnabled(enabled)
                            refreshLive()
                        }
                    )
                    textCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                    textCard.addView(
                        buildToggleRow(
                            title = "收起长文自动回到原位",
                            checked = cfg.isMomentsCollapseSnapBackEnabled()
                        ) { enabled ->
                            cfg.setMomentsCollapseSnapBackEnabled(enabled)
                        }
                    )
                }
                contentBox.addView(textCard)

                contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "图片与视频排布", palette, dpPx))
                val mediaCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)

                val photoModeBox = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dpPx(16), dpPx(10), dpPx(16), dpPx(10))
                }
                photoModeBox.addView(TextView(activity).apply {
                    text = "多图排布样式"
                    textSize = 14.2f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(palette.textPrimary)
                    setPadding(0, 0, 0, dpPx(8))
                })
                val photoModeRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val curPhotoMode = cfg.getMomentsPhotoLayout()
                for ((modeKey, label) in listOf(
                    DxConfig.MOMENTS_PHOTO_HORIZONTAL to "横排单行",
                    DxConfig.MOMENTS_PHOTO_GRID to "九宫格",
                    DxConfig.MOMENTS_PHOTO_SIDE_BY_SIDE to "左文右图"
                )) {
                    photoModeRow.addView(
                        MiuiWidgets.makeChip(
                            activity,
                            label,
                            selected = (curPhotoMode == modeKey),
                            palette = palette,
                            dpPx = dpPx,
                            solidPrimary = (curPhotoMode == modeKey)
                        ) {
                            cfg.setMomentsPhotoLayout(modeKey)
                            refreshLive()
                            renderAll()
                        }
                    )
                }
                photoModeBox.addView(photoModeRow)
                mediaCard.addView(photoModeBox)

                if (curPhotoMode == DxConfig.MOMENTS_PHOTO_HORIZONTAL) {
                    mediaCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                    val countRow = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dpPx(16), dpPx(10), dpPx(16), dpPx(10))
                    }
                    countRow.addView(TextView(activity).apply {
                        text = "横排上限"
                        textSize = 14.2f
                        setTypeface(Typeface.DEFAULT_BOLD)
                        setTextColor(palette.textPrimary)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    val curMaxPhotos = cfg.getMomentsMaxHorizontalPhotos()
                    for (cnt in listOf(2, 3, 4, 5, 6, 9)) {
                        countRow.addView(
                            MiuiWidgets.makeChip(
                                activity,
                                "${cnt}",
                                selected = (curMaxPhotos == cnt),
                                palette = palette,
                                dpPx = dpPx,
                                solidPrimary = (curMaxPhotos == cnt)
                            ) {
                                cfg.setMomentsMaxHorizontalPhotos(cnt)
                                refreshLive()
                                renderAll()
                            }
                        )
                    }
                    mediaCard.addView(countRow)
                }

                mediaCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                mediaCard.addView(
                    buildToggleRow(
                        title = "单图与视频紧凑缩放",
                        checked = cfg.isMomentsCompactSingleMediaEnabled()
                    ) { enabled ->
                        cfg.setMomentsCompactSingleMediaEnabled(enabled)
                        refreshLive()
                    }
                )
                contentBox.addView(mediaCard)

                contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "评论区样式 DIY", palette, dpPx))
                val cmtCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx).apply {
                    setPadding(dpPx(16), dpPx(12), dpPx(16), dpPx(12))
                }
                cmtCard.addView(TextView(activity).apply {
                    text = "评论容器结构"
                    textSize = 13.8f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(palette.textPrimary)
                    setPadding(0, 0, 0, dpPx(7))
                })
                val curCmtStyle = cfg.getMomentsCommentContainerStyle()
                val cmtStyleRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dpPx(10) }
                }
                for ((k, lbl) in listOf(
                    DxConfig.COMMENT_STYLE_RAIL to "点线左轨",
                    DxConfig.COMMENT_STYLE_CARD to "轻描边卡",
                    DxConfig.COMMENT_STYLE_MINIMAL to "极简无框"
                )) {
                    val isSel = curCmtStyle == k
                    val chip = MiuiWidgets.makeChip(
                        activity, lbl, selected = isSel, palette = palette, dpPx = dpPx, solidPrimary = isSel
                    ) {
                        cfg.setMomentsCommentContainerStyle(k)
                        refreshLive()
                        renderAll()
                    }
                    chip.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dpPx(6)
                    }
                    cmtStyleRow.addView(chip)
                }
                cmtCard.addView(cmtStyleRow)

                cmtCard.addView(TextView(activity).apply {
                    text = "回复符号样式"
                    textSize = 13.8f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(palette.textPrimary)
                    setPadding(0, 0, 0, dpPx(7))
                })
                val curSymStyle = cfg.getMomentsCommentSymbolStyle()
                for (pair in listOf(
                    DxConfig.COMMENT_SYMBOL_CURVE to "点线曲弧",
                    DxConfig.COMMENT_SYMBOL_NODE to "极简节点",
                    DxConfig.COMMENT_SYMBOL_BRACKET to "纤细折角",
                    DxConfig.COMMENT_SYMBOL_NONE to "纯净无符"
                ).chunked(2)) {
                    val symRow = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dpPx(6) }
                    }
                    pair.forEachIndexed { idx, (k, lbl) ->
                        val isSel = curSymStyle == k
                        val chip = MiuiWidgets.makeChip(
                            activity, lbl, selected = isSel, palette = palette, dpPx = dpPx, solidPrimary = isSel
                        ) {
                            cfg.setMomentsCommentSymbolStyle(k)
                            refreshLive()
                            renderAll()
                        }
                        chip.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (idx == 0 && pair.size > 1) marginEnd = dpPx(8)
                        }
                        symRow.addView(chip)
                    }
                    cmtCard.addView(symRow)
                }

                fun addCommentSlider(
                    title: String,
                    minVal: Int,
                    maxVal: Int,
                    initVal: Int,
                    unit: String,
                    onChange: (Int) -> Unit
                ) {
                    val hdr = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(0, dpPx(8), 0, dpPx(2))
                    }
                    hdr.addView(TextView(activity).apply {
                        text = title
                        textSize = 13f
                        setTextColor(palette.textPrimary)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    val tv = TextView(activity).apply {
                        text = "$initVal$unit"
                        textSize = 12f
                        setTypeface(Typeface.DEFAULT_BOLD)
                        setTextColor(palette.primary)
                    }
                    hdr.addView(tv)
                    cmtCard.addView(hdr)
                    cmtCard.addView(SeekBar(activity).apply {
                        max = maxVal - minVal
                        progress = (initVal - minVal).coerceIn(0, max)
                        progressTintList = ColorStateList.valueOf(palette.primary)
                        thumbTintList = ColorStateList.valueOf(palette.primary)
                        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                                val v = minVal + p
                                tv.text = "$v$unit"
                                if (fromUser) onChange(v)
                            }
                            override fun onStartTrackingTouch(sb: SeekBar?) {}
                            override fun onStopTrackingTouch(sb: SeekBar?) {
                                refreshLive()
                            }
                        })
                    })
                }

                addCommentSlider("色彩饱和度 / 浓度", 0, 100, cfg.getMomentsCommentSaturationPct(), "%") {
                    cfg.setMomentsCommentSaturationPct(it)
                }
                addCommentSlider("线条与行间距", 40, 200, cfg.getMomentsCommentLineGapPct(), "%") {
                    cfg.setMomentsCommentLineGapPct(it)
                }
                addCommentSlider("分隔虚线密度", 40, 220, cfg.getMomentsCommentDashDensityPct(), "%") {
                    cfg.setMomentsCommentDashDensityPct(it)
                }
                addCommentSlider("容器圆角大小", 0, 28, cfg.getMomentsCommentRadiusDp(), "dp") {
                    cfg.setMomentsCommentRadiusDp(it)
                }
                contentBox.addView(cmtCard)
            }

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "朋友与群聊主页", palette, dpPx))
            val profileCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)
            profileCard.addView(
                buildToggleRow(
                    title = "朋友主页美化",
                    checked = cfg.isFriendProfileCardEnabled()
                ) { enabled ->
                    cfg.setFriendProfileCardEnabled(enabled)
                    refreshLive()
                    renderAll()
                }
            )
            profileCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            profileCard.addView(
                buildToggleRow(
                    title = "群聊信息点线美化",
                    checked = cfg.isChatroomInfoCardEnabled()
                ) { enabled ->
                    cfg.setChatroomInfoCardEnabled(enabled)
                    refreshLive()
                    renderAll()
                }
            )
            if (!cfg.isMomentsCardEnabled() && (cfg.isFriendProfileCardEnabled() || cfg.isChatroomInfoCardEnabled())) {
                profileCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                profileCard.addView(buildCardOpacitySliderBox(cfg))
            }
            contentBox.addView(profileCard)

            addFeatureGroupCard("朋友圈增强与缓存", listOf("sns_no_ad", "sns_no_delete", "sns_no_autoplay"))
        }

        fun renderPurifyPage() {
            val cfg = featureManager.config
            addFeatureGroupCard("广告与干扰净化", listOf("sns_no_ad", "biz_no_ad", "screenshot_tip", "no_hotpatch", "ringtone_mute"))

            fun applyTabPurifyLive() {
                TabPurifyEngine.registerActivity(activity)
                TabPurifyEngine.refreshAllLiveActivities(cfg)
                if (cfg.isFeatureEnabled("global_bg")) {
                    GlobalBgFeature.refreshAllLiveActivities(cfg)
                }
            }

            fun buildPurifyChipGrid(
                card: LinearLayout,
                items: List<Pair<String, String>>,
                hiddenSet: Set<String>,
                onToggle: (String, Boolean) -> Unit
            ) {
                for (rowChunk in items.chunked(3)) {
                    val row = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(0, 0, 0, dpPx(8))
                    }
                    for (idx in 0 until 3) {
                        val entry = rowChunk.getOrNull(idx)
                        if (entry == null) {
                            row.addView(View(activity).apply {
                                layoutParams = LinearLayout.LayoutParams(0, 1, 1f).apply {
                                    if (idx < 2) marginEnd = dpPx(7)
                                }
                            })
                            continue
                        }
                        val (itemId, itemLabel) = entry
                        val isHidden = itemId in hiddenSet
                        val chip = LinearLayout(activity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER
                            setPadding(dpPx(8), dpPx(9), dpPx(8), dpPx(9))
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                if (idx < 2) marginEnd = dpPx(7)
                            }
                            background = MiuiWidgets.roundedBg(
                                if (isHidden) palette.secondaryBtnBg else palette.primarySoftBg,
                                dpPx(12).toFloat(),
                                if (isHidden) palette.divider else palette.primary,
                                dpPx(1)
                            )
                            alpha = if (isHidden) 0.62f else 1f
                            isClickable = true
                            isFocusable = true
                            attachPressFeedback(this, 0.96f)
                            addView(View(activity).apply {
                                layoutParams = LinearLayout.LayoutParams(dpPx(6), dpPx(6)).apply {
                                    marginEnd = dpPx(5)
                                }
                                background = MiuiWidgets.roundedBg(
                                    if (isHidden) Color.TRANSPARENT else palette.primary,
                                    dpPx(3).toFloat(),
                                    if (isHidden) palette.textSecondary else palette.primary,
                                    dpPx(1)
                                )
                            })
                            addView(TextView(activity).apply {
                                text = itemLabel
                                textSize = 12f
                                maxLines = 1
                                setTypeface(Typeface.DEFAULT, if (isHidden) Typeface.NORMAL else Typeface.BOLD)
                                setTextColor(if (isHidden) palette.textSecondary else palette.primarySoftText)
                                if (isHidden) {
                                    paintFlags = paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
                                }
                            })
                            setOnClickListener {
                                onToggle(itemId, !isHidden)
                            }
                        }
                        row.addView(chip)
                    }
                    card.addView(row)
                }
            }

            val hiddenDiscover = cfg.getHiddenDiscoverItems()
            val discoverHeaderSuffix = if (hiddenDiscover.isEmpty()) "全部显示" else "已隐藏 ${hiddenDiscover.size} 项"
            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "发现页功能净化 · $discoverHeaderSuffix", palette, dpPx))
            val discoverCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx).apply {
                setPadding(dpPx(16), dpPx(14), dpPx(16), dpPx(12))
            }
            discoverCard.addView(TextView(activity).apply {
                text = "点选切换显示 / 隐藏（划线即隐藏，免重启生效）"
                textSize = 11.2f
                setTextColor(palette.textSecondary)
                setPadding(0, 0, 0, dpPx(8))
            })
            buildPurifyChipGrid(discoverCard, DxConfig.DISCOVER_PURIFY_ITEMS, hiddenDiscover) { id, nextHide ->
                cfg.setDiscoverItemHidden(id, nextHide)
                applyTabPurifyLive()
                renderAll()
            }
            val discoverActions = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                setPadding(0, dpPx(4), 0, 0)
            }
            discoverActions.addView(MiuiWidgets.makeChip(
                activity, "一键极简净化", selected = false, palette = palette, dpPx = dpPx
            ) {
                cfg.setHiddenDiscoverItems(DxConfig.DISCOVER_PURIFY_RECOMMENDED_HIDE)
                applyTabPurifyLive()
                Toast.makeText(activity, "已隐藏视频号/直播/看一看等 8 项，保留朋友圈/扫一扫/小程序", Toast.LENGTH_SHORT).show()
                renderAll()
            })
            discoverActions.addView(MiuiWidgets.makeChip(
                activity, "全部恢复显示", selected = false, palette = palette, dpPx = dpPx
            ) {
                cfg.setHiddenDiscoverItems(emptySet())
                applyTabPurifyLive()
                Toast.makeText(activity, "已恢复发现页全部功能显示", Toast.LENGTH_SHORT).show()
                renderAll()
            })
            discoverCard.addView(discoverActions)
            contentBox.addView(discoverCard)

            val hiddenMe = cfg.getHiddenMeItems()
            val meHeaderSuffix = if (hiddenMe.isEmpty()) "全部显示" else "已隐藏 ${hiddenMe.size} 项"
            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "个人页（「我」）功能净化 · $meHeaderSuffix", palette, dpPx))
            val meCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx).apply {
                setPadding(dpPx(16), dpPx(14), dpPx(16), dpPx(12))
            }
            meCard.addView(TextView(activity).apply {
                text = "隐藏「设置」后仍可由主页 + 菜单进入"
                textSize = 11.2f
                setTextColor(palette.textSecondary)
                setPadding(0, 0, 0, dpPx(8))
            })
            buildPurifyChipGrid(meCard, DxConfig.ME_PURIFY_ITEMS, hiddenMe) { id, nextHide ->
                cfg.setMeItemHidden(id, nextHide)
                applyTabPurifyLive()
                renderAll()
            }
            val meActions = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                setPadding(0, dpPx(4), 0, 0)
            }
            meActions.addView(MiuiWidgets.makeChip(
                activity, "恢复个人页全部显示", selected = false, palette = palette, dpPx = dpPx
            ) {
                cfg.setHiddenMeItems(emptySet())
                applyTabPurifyLive()
                Toast.makeText(activity, "已恢复个人页全部功能显示", Toast.LENGTH_SHORT).show()
                renderAll()
            })
            meCard.addView(meActions)
            contentBox.addView(meCard)

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "隐私保护", palette, dpPx))
            val privCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)
            privCard.addView(
                buildToggleRow(
                    title = "隐私防窥模糊模式",
                    subtitle = "模糊头像、昵称、消息与余额",
                    checked = cfg.isPrivacyBlurEnabled()
                ) { enabled ->
                    val decor = activity.window?.decorView as? ViewGroup
                    PrivacyBlurEngine.registerActivity(activity)
                    PrivacyBlurEngine.setEnabled(enabled, cfg, decor)
                    if (cfg.isFeatureEnabled("global_bg")) {
                        GlobalBgFeature.refreshAllLiveActivities(cfg)
                    }
                    Toast.makeText(activity, if (enabled) "隐私防窥模糊模式已开启" else "隐私防窥模糊模式已关闭", Toast.LENGTH_SHORT).show()
                }
            )
            contentBox.addView(privCard)
        }

        fun renderFeaturesPage() {
            val cfg = featureManager.config
            val isZygisk = DxInAppEduImporter.isZygiskStandaloneRuntime(activity)
            fun syncHubLive() {
                MePersonalHubEngine.registerActivity(activity)
                MePersonalHubEngine.refreshAllLiveActivities(cfg, force = true)
                if (cfg.isFeatureEnabled("global_bg")) {
                    GlobalBgFeature.refreshAllLiveActivities(cfg)
                }
            }

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "课程表与教务导入", palette, dpPx))
            val schedCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)
            val snapNow = PersonalDataStore.load(activity)
            schedCard.addView(
                buildToggleRow(
                    title = "启用课程表卡片",
                    subtitle = if (snapNow.courses.isNotEmpty()) {
                        "已导入 ${snapNow.courses.size} 节（${snapNow.timetableMeta.semesterName}）"
                    } else {
                        "支持拾光 175+ 高校、WakeUp 与 ICS"
                    },
                    checked = cfg.isMeHubEnabled() && cfg.isMeHubScheduleEnabled()
                ) { enabled ->
                    if (enabled) cfg.setMeHubEnabled(true)
                    cfg.setMeHubScheduleEnabled(enabled)
                    syncHubLive()
                    showSonner(if (enabled) "课程表功能已开启" else "课程表卡片已关闭", DotLineSonnerHost.Tone.SUCCESS)
                    renderAll()
                }
            )
            schedCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            schedCard.addView(
                buildToggleRow(
                    title = "课前 20 分钟顶栏课程提醒",
                    checked = cfg.isBannerCourseAlertEnabled()
                ) { enabled ->
                    cfg.setBannerCourseAlertEnabled(enabled)
                    syncHubLive()
                }
            )
            val eduBtn = TextView(activity).apply {
                text = if (isZygisk) {
                    "教务课表一键导入（内置拾光 175+ 高校）"
                } else {
                    "教务课表一键导入（拾光 / edu-ai-dock）"
                }
                textSize = 13f
                setTypeface(Typeface.DEFAULT_BOLD)
                gravity = Gravity.CENTER
                setTextColor(palette.onPrimary)
                setPadding(dpPx(14), dpPx(10), dpPx(14), dpPx(10))
                background = MiuiWidgets.rippleRoundedBg(palette.primary, palette.ripple, dpPx(13).toFloat())
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    leftMargin = dpPx(16)
                    rightMargin = dpPx(16)
                    topMargin = dpPx(8)
                    bottomMargin = dpPx(8)
                }
                isClickable = true
                isFocusable = true
                attachPressFeedback(this, 0.96f)
                setOnClickListener {
                    cfg.setMeHubEnabled(true)
                    cfg.setMeHubScheduleEnabled(true)
                    DxInAppEduImporter.launchEduImport(activity, forceInApp = isZygisk) {
                        syncHubLive()
                        renderAll()
                    }
                }
            }
            schedCard.addView(eduBtn)

            val schedActions = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dpPx(16), dpPx(0), dpPx(16), dpPx(12))
            }
            schedActions.addView(MiuiWidgets.makeChip(activity, "文件导入 (.wakeup/.ics)", selected = false, palette = palette, dpPx = dpPx) {
                cfg.setMeHubEnabled(true)
                cfg.setMeHubScheduleEnabled(true)
                MePersonalHubEngine.launchScheduleImportPicker(activity) {
                    syncHubLive()
                    showSonner("课表已导入并同步至个人页", DotLineSonnerHost.Tone.SUCCESS)
                    renderAll()
                }
            })
            schedActions.addView(MiuiWidgets.makeChip(activity, "查看/编辑周课表", selected = true, palette = palette, dpPx = dpPx, solidPrimary = true) {
                cfg.setMeHubEnabled(true)
                cfg.setMeHubScheduleEnabled(true)
                MePersonalHubDialogs.showTimetableDialog(
                    activity = activity,
                    onImportClick = { onDone ->
                        MePersonalHubEngine.launchScheduleImportPicker(activity) {
                            syncHubLive()
                            onDone()
                        }
                    },
                    onChanged = { syncHubLive(); renderAll() }
                )
            })
            schedCard.addView(schedActions)
            contentBox.addView(schedCard)

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "取件码自动识别", palette, dpPx))
            val pickupCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)
            val pendingPickupCnt = snapNow.pickups.count { !it.pickedUp }
            pickupCard.addView(
                buildToggleRow(
                    title = "启用待取快递与取件码识别",
                    subtitle = if (pendingPickupCnt > 0) "当前待取 $pendingPickupCnt 件" else "",
                    checked = cfg.isMeHubEnabled() && cfg.isMeHubPickupEnabled()
                ) { enabled ->
                    if (enabled) cfg.setMeHubEnabled(true)
                    cfg.setMeHubPickupEnabled(enabled)
                    syncHubLive()
                    showSonner(if (enabled) "取件码识别已开启" else "取件码识别已关闭", DotLineSonnerHost.Tone.SUCCESS)
                    renderAll()
                }
            )
            pickupCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            pickupCard.addView(
                buildToggleRow(
                    title = "自动扫描微信快递通知",
                    checked = cfg.isPickupAutoWeChatScanEnabled()
                ) { enabled ->
                    cfg.setPickupAutoWeChatScanEnabled(enabled)
                    if (enabled) {
                        com.example.dx.feature.globalBg.WeChatRealDataProvider.scanRecentWeChatPickupCodesAsync(activity, force = true) { added ->
                            if (added > 0) syncHubLive()
                        }
                    }
                }
            )
            pickupCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))

            val pickupStatusTv = TextView(activity).apply {
                text = if (isZygisk) {
                    "通道状态：Zygisk 独立模式 · 可在模块 WebUI「开关 → 取件码自动识别」开启后台 Root 自动扫描系统短信与通知"
                } else {
                    "通道状态：正在检测 DX App 短信权限与通知使用权实时连接…"
                }
                textSize = 11.5f
                setTextColor(palette.textSecondary)
                setLineSpacing(dp * 2f, 1f)
                setPadding(dpPx(16), dpPx(10), dpPx(16), dpPx(6))
            }
            pickupCard.addView(pickupStatusTv)
            if (!isZygisk) {
                Thread({
                    val st = PersonalDataStore.queryLsposedPickupStatus(activity)
                    activity.runOnUiThread {
                        pickupStatusTv.text = if (!st.available) {
                            "通道状态：未检测到 DX App 桥接（请先打开一次 DX App）"
                        } else {
                            val smsTxt = when {
                                st.smsGranted && st.smsEnabled -> "短信读取：已授权并生效 ✓"
                                st.smsGranted -> "短信读取：已授权（已暂停）"
                                else -> "短信读取：未授权 ✗"
                            }
                            val notifTxt = when {
                                st.notifGranted && st.notifConnected && st.notifEnabled -> "通知监听：已实时连接 ✓"
                                st.notifGranted && !st.notifConnected -> "通知监听：已授权但未绑定（点授权页重连）"
                                st.notifGranted -> "通知监听：已授权（已暂停）"
                                else -> "通知监听：未授权 ✗"
                            }
                            val warnTxt = if (st.sensitiveBlocked && !st.smsGranted) "\n注意：系统已屏蔽敏感短信通知，请务必授予「短信读取权限」" else ""
                            "LSPosed 识别通道：$smsTxt  |  $notifTxt$warnTxt"
                        }
                    }
                }, "dx-panel-pickup-st").start()
            }

            val pickupActions = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dpPx(16), dpPx(4), dpPx(16), dpPx(12))
            }
            pickupActions.addView(MiuiWidgets.makeChip(activity, "管理取件码", selected = true, palette = palette, dpPx = dpPx, solidPrimary = true) {
                cfg.setMeHubEnabled(true)
                cfg.setMeHubPickupEnabled(true)
                MePersonalHubDialogs.showPickupCodeDialog(activity) { syncHubLive(); renderAll() }
            })
            pickupActions.addView(MiuiWidgets.makeChip(activity, "立即扫描识别", selected = false, palette = palette, dpPx = dpPx) {
                com.example.dx.feature.globalBg.WeChatRealDataProvider.scanRecentWeChatPickupCodesAsync(activity, force = true) { wcAdded ->
                    if (wcAdded > 0) syncHubLive()
                }
                if (!isZygisk) {
                    Thread({
                        val (ok, smsAdded) = PersonalDataStore.triggerLsposedSmsScan(activity)
                        activity.runOnUiThread {
                            syncHubLive()
                            val msg = if (ok && smsAdded > 0) "已识别并同步 $smsAdded 条新取件码" else "已完成短信与微信扫描"
                            showSonner(msg, DotLineSonnerHost.Tone.SUCCESS)
                            renderAll()
                        }
                    }, "dx-panel-scan-sms").start()
                } else {
                    showSonner("已扫描微信近 3 天消息（系统短信请在 WebUI 开关页同步）", DotLineSonnerHost.Tone.SUCCESS)
                }
            })
            if (!isZygisk) {
                pickupActions.addView(MiuiWidgets.makeChip(activity, "权限设置", selected = false, palette = palette, dpPx = dpPx) {
                    try {
                        val launch = activity.packageManager.getLaunchIntentForPackage("io.github.fllbyx.dxwechat")
                        if (launch != null) {
                            activity.startActivity(launch)
                        } else {
                            activity.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }
                    } catch (_: Throwable) {
                        Toast.makeText(activity, "请打开 DX App「功能」页授予短信与通知权限", Toast.LENGTH_LONG).show()
                    }
                })
            }
            pickupCard.addView(pickupActions)
            contentBox.addView(pickupCard)

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "个人页空间组件（纪念日 · 随记 · 排序）", palette, dpPx))
            val hubCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)
            hubCard.addView(
                buildToggleRow(
                    title = "启用个人页空间总挂载",
                    checked = cfg.isMeHubEnabled()
                ) { enabled ->
                    cfg.setMeHubEnabled(enabled)
                    syncHubLive()
                    showSonner(if (enabled) "个人页空间组件已开启" else "个人页空间组件已关闭", DotLineSonnerHost.Tone.SUCCESS)
                    renderAll()
                }
            )
            if (cfg.isMeHubEnabled()) {
                hubCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                hubCard.addView(
                    buildToggleRow(
                        title = "纪念日与农历倒数",
                        checked = cfg.isMeHubAnniversaryEnabled()
                    ) { enabled ->
                        cfg.setMeHubAnniversaryEnabled(enabled)
                        syncHubLive()
                    }
                )
                hubCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                hubCard.addView(
                    buildToggleRow(
                        title = "随记便签",
                        checked = cfg.isMeHubNotesEnabled()
                    ) { enabled ->
                        cfg.setMeHubNotesEnabled(enabled)
                        syncHubLive()
                    }
                )
                hubCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                val curHubRad = cfg.getMeHubCardRadiusDp()
                hubCard.addView(makeStepperRow(
                    title = "个人空间卡片圆角",
                    valueText = "${curHubRad}dp",
                    canDec = curHubRad > 0,
                    canInc = curHubRad < 36,
                    onDec = { cfg.setMeHubCardRadiusDp(curHubRad - 2); syncHubLive(); renderAll() },
                    onInc = { cfg.setMeHubCardRadiusDp(curHubRad + 2); syncHubLive(); renderAll() }
                ))
                hubCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))

                val orderBox = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dpPx(16), dpPx(10), dpPx(16), dpPx(10))
                }
                orderBox.addView(TextView(activity).apply {
                    text = "个人空间卡片排序"
                    textSize = 13.5f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(palette.textPrimary)
                    setPadding(0, 0, 0, dpPx(8))
                })
                val curOrder = cfg.getMeHubCardOrder()
                val orderLabels = DxConfig.UNIFIED_ALL_CARDS.toMap()
                val unifiedActionRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, 0, 0, dpPx(8))
                }
                unifiedActionRow.addView(MiuiWidgets.makeChip(activity, "+ 个人空间卡片", true, palette, dpPx, solidPrimary = true) {
                    val all = DxConfig.UNIFIED_ALL_CARDS
                    val labels = all.map { (id, nm) -> "$nm（${if (id in DxConfig.MINUS_ONE_DEFAULT_ORDER) "负一屏" else "个人空间"}）" }.toTypedArray()
                    val checked = BooleanArray(all.size) { i -> cfg.isMeHubCardActive(all[i].first) }
                    android.app.AlertDialog.Builder(activity)
                        .setTitle("个人空间卡片自由混排（全 9 张）")
                        .setMultiChoiceItems(labels, checked) { _, w, c -> checked[w] = c }
                        .setPositiveButton("应用") { _, _ ->
                            for (i in all.indices) {
                                if (checked[i]) cfg.addCardToMeHub(all[i].first) else cfg.removeCardFromMeHub(all[i].first)
                            }
                            syncHubLive()
                            renderAll()
                        }
                        .setNegativeButton("取消", null)
                        .show()
                })
                unifiedActionRow.addView(MiuiWidgets.makeChip(activity, "+ 负一屏卡片", false, palette, dpPx) {
                    val all = DxConfig.UNIFIED_ALL_CARDS
                    val vis = cfg.getMinusOneVisibleCards().toSet()
                    val labels = all.map { (id, nm) -> "$nm（${if (id in DxConfig.ME_HUB_DEFAULT_ORDER) "个人空间" else "负一屏"}）" }.toTypedArray()
                    val checked = BooleanArray(all.size) { i -> all[i].first in vis }
                    android.app.AlertDialog.Builder(activity)
                        .setTitle("负一屏卡片自由混排（全 9 张）")
                        .setMultiChoiceItems(labels, checked) { _, w, c -> checked[w] = c }
                        .setPositiveButton("应用") { _, _ ->
                            for (i in all.indices) {
                                if (checked[i]) cfg.addCardToMinusOne(all[i].first) else cfg.removeCardFromMinusOne(all[i].first)
                            }
                            showSonner("负一屏卡片组合已更新，左滑即刻生效", DotLineSonnerHost.Tone.SUCCESS)
                            renderAll()
                        }
                        .setNegativeButton("取消", null)
                        .show()
                })
                orderBox.addView(unifiedActionRow)
                curOrder.forEachIndexed { idx, cid ->
                    val oRow = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dpPx(10), dpPx(7), dpPx(10), dpPx(7))
                        background = MiuiWidgets.roundedBg(palette.secondaryBtnBg, dpPx(11).toFloat(), palette.divider, dpPx(1))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            bottomMargin = dpPx(6)
                        }
                    }
                    oRow.addView(TextView(activity).apply {
                        text = "${idx + 1}.  ${orderLabels[cid] ?: cid}"
                        textSize = 13f
                        setTypeface(Typeface.DEFAULT_BOLD)
                        setTextColor(palette.textPrimary)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    if (idx > 0) {
                        oRow.addView(MiuiWidgets.makeChip(activity, "↑", selected = false, palette = palette, dpPx = dpPx) {
                            val next = curOrder.toMutableList()
                            java.util.Collections.swap(next, idx, idx - 1)
                            cfg.setMeHubCardOrder(next)
                            syncHubLive()
                            showSonner("已调整个人空间卡片顺序", DotLineSonnerHost.Tone.SUCCESS)
                            renderAll()
                        })
                    }
                    if (idx < curOrder.lastIndex) {
                        oRow.addView(MiuiWidgets.makeChip(activity, "↓", selected = false, palette = palette, dpPx = dpPx) {
                            val next = curOrder.toMutableList()
                            java.util.Collections.swap(next, idx, idx + 1)
                            cfg.setMeHubCardOrder(next)
                            syncHubLive()
                            showSonner("已调整个人空间卡片顺序", DotLineSonnerHost.Tone.SUCCESS)
                            renderAll()
                        })
                    }
                    orderBox.addView(oRow)
                }
                hubCard.addView(orderBox)

                val quickBar = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(dpPx(16), dpPx(2), dpPx(16), dpPx(12))
                }
                quickBar.addView(MiuiWidgets.makeChip(activity, "纪念日", selected = false, palette = palette, dpPx = dpPx) {
                    MePersonalHubDialogs.showAnniversaryDialog(activity) { syncHubLive() }
                })
                quickBar.addView(MiuiWidgets.makeChip(activity, "随记", selected = false, palette = palette, dpPx = dpPx) {
                    MePersonalHubDialogs.showNotesDialog(activity) { syncHubLive() }
                })
                hubCard.addView(quickBar)
            }
            contentBox.addView(hubCard)

            addFeatureGroupCard("资料与效率工具", listOf("chatroom_id", "profile_id", "open_info", "auto_view_original"))
        }

        fun makeCreatorRow(
            name: String,
            roleBadge: String,
            avatarBmp: Bitmap?,
            fallbackInitial: String
        ): LinearLayout {
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpPx(16), dpPx(14), dpPx(16), dpPx(14))
            }
            val avSize = dpPx(48)
            val avatarView: View = if (avatarBmp != null && !avatarBmp.isRecycled) {
                ImageView(activity).apply {
                    setImageBitmap(avatarBmp)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    layoutParams = LinearLayout.LayoutParams(avSize, avSize).apply {
                        marginEnd = dpPx(14)
                    }
                    background = MiuiWidgets.roundedBg(Color.WHITE, (avSize / 2f))
                    outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(v: View, outline: Outline) {
                            outline.setOval(0, 0, v.width, v.height)
                        }
                    }
                    clipToOutline = true
                }
            } else {
                TextView(activity).apply {
                    text = fallbackInitial
                    textSize = 18f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    gravity = Gravity.CENTER
                    setTextColor(palette.onPrimary)
                    background = MiuiWidgets.roundedBg(palette.primary, (avSize / 2f))
                    layoutParams = LinearLayout.LayoutParams(avSize, avSize).apply {
                        marginEnd = dpPx(14)
                    }
                }
            }
            val nameTv = TextView(activity).apply {
                text = name
                textSize = 16.5f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val badge = MiuiWidgets.makeBadge(activity, roleBadge, palette.primarySoftBg, palette.primarySoftText, dpPx)
            row.addView(avatarView)
            row.addView(nameTv)
            row.addView(badge)
            return row
        }

        fun renderAboutPage() {

            val brandCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dpPx(18), dpPx(20), dpPx(18), dpPx(18))
            }
            brandCard.addView(ImageView(activity).apply {
                setImageDrawable(MiuiIcons.createHeaderBadge(dp, palette))
                layoutParams = LinearLayout.LayoutParams(dpPx(54), dpPx(54)).apply {
                    bottomMargin = dpPx(10)
                }
            })
            brandCard.addView(TextView(activity).apply {
                text = "DX · 点线 UI"
                textSize = 21f
                gravity = Gravity.CENTER
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
            })
            var aboutVerTapCount = 0
            var aboutVerLastTapMs = 0L
            brandCard.addView(TextView(activity).apply {
                text = "v${DxConstants.MODULE_VERSION}"
                textSize = 12.5f
                gravity = Gravity.CENTER
                setTextColor(palette.textSecondary)
                setPadding(0, dpPx(4), 0, 0)
                setOnClickListener {
                    val now = System.currentTimeMillis()
                    if (now - aboutVerLastTapMs > 1500L) aboutVerTapCount = 0
                    aboutVerLastTapMs = now
                    aboutVerTapCount++
                    if (aboutVerTapCount >= 7) {
                        aboutVerTapCount = 0

                    }
                }
            })
            brandCard.addView(TextView(activity).apply {
                text = "“$DOTLINE_PHILOSOPHY”"
                textSize = 12.5f
                gravity = Gravity.CENTER
                setTextColor(palette.textSecondary)
                setLineSpacing(dp * 2.5f, 1.0f)
                setPadding(dpPx(8), dpPx(10), dpPx(8), 0)
            })
            contentBox.addView(brandCard)

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "日志反馈", palette, dpPx))
            val feedbackCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx).apply {
                setPadding(dpPx(18), dpPx(16), dpPx(18), dpPx(16))
            }
            val aboutShareLogBtn = TextView(activity).apply {
                text = "发送日志"
                textSize = 13.5f
                setTypeface(Typeface.DEFAULT_BOLD)
                gravity = Gravity.CENTER
                setTextColor(palette.onPrimary)
                setPadding(dpPx(14), dpPx(11), dpPx(14), dpPx(11))
                background = MiuiWidgets.rippleRoundedBg(palette.primary, palette.ripple, dpPx(13).toFloat())
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                isClickable = true
                isFocusable = true
                attachPressFeedback(this, 0.96f)
                setOnClickListener { triggerExportAndShareLog(this@apply, "发送日志") }
            }
            feedbackCard.addView(aboutShareLogBtn)
            contentBox.addView(feedbackCard)

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "开源仓库调用与致谢", palette, dpPx))
            val ossCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)
            ossCard.addView(TextView(activity).apply {
                text = "DX 为公益免费项目，衷心感谢以下 GitHub 开源仓库及各位原作者的卓越贡献（点击条目可复制仓库地址）："
                textSize = 12f
                setTextColor(palette.textSecondary)
                setLineSpacing(dp * 2f, 1.0f)
                setPadding(dpPx(16), dpPx(13), dpPx(16), dpPx(10))
            })
            val ossItems = listOf(
                Triple("libxposed/api", "LSPosed 团队", "新一代 Xposed API 102 标准接口"),
                Triple("LSPosed/LSPlant", "LSPosed 团队", "ART 运行时 Java 方法 Hook 引擎（Zygisk 版）"),
                Triple("jmpews/Dobby", "jmpews", "跨平台轻量 Native Inline Hook 框架"),
                Triple("LuckyPray/DexKit", "LuckyPray", "高性能跨版本 DEX 字节码检索与锚点扫描"),
                Triple("topjohnwu/zygisk-module-sample", "topjohnwu & KernelSU/ReZygisk 社区", "Zygisk 模块注入规范与接口"),
                Triple("ShiGuangSchedule/shiguang_warehouse", "拾光课程表团队", "175+ 高校教务课表适配仓库与 JS Bridge 协议"),
                Triple("HaoZai000/edu-ai-dock", "HaoZai000", "高校教务 AI 课表抓取兼容协议与索引"),
                Triple("emilkowalski/sonner", "Emil Kowalski", "堆叠式轻提示动效参考（DotLineSonnerHost）"),
                Triple("pacocoursey/cmdk", "Paco Coursey", "命令面板模糊搜索评分交互参考（DxCommandScore）"),
                Triple("barvian/number-flow", "Maxwell Barvian", "数字平滑滚动加载动效参考（DotLineNumberFlowView）"),
                Triple("gpbl/react-day-picker", "Giampaolo Bellavite", "极简日历单日点选视图参考（DotLineCalendarPickerView）"),
                Triple("clauderic/dnd-kit", "Clauderic Demers", "负一屏卡片自由拖拽排序交互参考"),
                Triple("floating-ui/floating-ui", "Floating UI 团队", "悬浮胶囊菜单动态锚点定位思想"),
                Triple("davidjerleke/embla-carousel", "David Jerleke", "平滑物理惯性滚动与弹性阻尼曲线参考"),
                Triple("react-dropzone/react-dropzone", "react-dropzone 团队", "文件选取与导入交互模式参考")
            )
            ossItems.forEachIndexed { idx, (repo, author, usage) ->
                if (idx > 0) ossCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dpPx(16), dpPx(10), dpPx(16), dpPx(10))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        val url = "https://github.com/$repo"
                        copyText(activity, repo, url)
                        Toast.makeText(activity, "已复制开源地址：$url", Toast.LENGTH_SHORT).show()
                    }
                }
                val headRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                headRow.addView(TextView(activity).apply {
                    text = repo
                    textSize = 13.2f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(palette.textPrimary)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                headRow.addView(TextView(activity).apply {
                    text = "致谢 $author"
                    textSize = 11f
                    setTextColor(palette.textSecondary)
                })
                row.addView(headRow)
                row.addView(TextView(activity).apply {
                    text = usage
                    textSize = 11.6f
                    setTextColor(palette.textSecondary)
                    setPadding(0, dpPx(2), 0, 0)
                })
                ossCard.addView(row)
            }
            contentBox.addView(ossCard)
        }

        fun renderMiscPage() {
            val report = featureManager.diagnostics.lastReport ?: featureManager.runDiagnostics(false)
            val allReady = report.featureAnchorsResolvedCount == report.features.size
            val scanning = featureManager.isDexScanRunning()

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "防检测与 Hook 痕迹清理", palette, dpPx))
            val stealthCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)
            stealthCard.addView(
                buildToggleRow(
                    title = "关闭功能后自动清理 Hook 与缓存痕迹",
                    checked = featureManager.config.isAutoCleanupTracesEnabled()
                ) { checked ->
                    featureManager.config.setAutoCleanupTracesEnabled(checked)
                    if (checked) {
                        DxStealthCleanup.cleanupTempArtifacts(activity.applicationContext, featureManager.reportDir)
                    }
                }
            )
            stealthCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            val cleanRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpPx(16), dpPx(12), dpPx(16), dpPx(12))
            }
            cleanRow.addView(TextView(activity).apply {
                text = "当前活跃 Hook：${featureManager.hooker.totalActiveHooks()} 个"
                textSize = 13f
                setTextColor(palette.textSecondary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            cleanRow.addView(MiuiWidgets.makeChip(
                activity, "一键停用并彻底清理痕迹", selected = false, palette = palette, dpPx = dpPx, danger = true
            ) {
                val sum = DxStealthCleanup.disableAllAndCleanTraces(
                    appContext = activity.applicationContext,
                    featureManager = featureManager,
                    keepSettingsEntry = true
                )
                GlobalBgFeature.refreshAllLiveActivities(featureManager.config)
                Toast.makeText(
                    activity,
                    "已停用全部功能并清理 ${sum.unhookedCount} 项 Hook 与 ${sum.removedFiles} 个临时痕迹文件",
                    Toast.LENGTH_LONG
                ).show()
                renderAll()
            })
            stealthCard.addView(cleanRow)
            contentBox.addView(stealthCard)

            contentBox.addView(MiuiWidgets.makeSectionHeader(activity, "新手引导与快速上手", palette, dpPx))
            val guideCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx)
            val guideRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpPx(16), dpPx(13), dpPx(16), dpPx(13))
            }
            val guideTextCol = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dpPx(10)
                }
            }
            guideTextCol.addView(TextView(activity).apply {
                text = "重新查看新手引导"
                textSize = 14.2f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
            })
            guideRow.addView(guideTextCol)
            guideRow.addView(MiuiWidgets.makeChip(
                activity, "立即查看", selected = true, palette = palette, dpPx = dpPx, solidPrimary = true
            ) {
                dialog.dismiss()
                DxOnboardingDialog.show(activity, featureManager, forceShow = true)
            })
            guideCard.addView(guideRow)
            guideCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))

            val openRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpPx(16), dpPx(13), dpPx(16), dpPx(13))
            }
            val openTextCol = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dpPx(10)
                }
            }
            openTextCol.addView(TextView(activity).apply {
                text = "点线星轨 · 5秒开屏动效"
                textSize = 14.2f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
            })
            openTextCol.addView(TextView(activity).apply {
                text = "60/120Hz 原生矢量星轨 + 48kHz 原创音效 + 15 段线性马达震动"
                textSize = 11.5f
                setTextColor(palette.textSecondary)
                setPadding(0, dpPx(2), 0, 0)
            })
            openRow.addView(openTextCol)
            openRow.addView(MiuiWidgets.makeChip(
                activity, "立即预览", selected = true, palette = palette, dpPx = dpPx, solidPrimary = true
            ) {
                dialog.dismiss()
                DxOpeningAnimationOverlay.show(activity, featureManager, forcePreview = true)
            })
            guideCard.addView(openRow)
            guideCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            guideCard.addView(
                buildToggleRow(
                    title = "首次安装自动播放开屏动效",
                    subtitle = "仅在新安装或版本升级首次打开微信时播放一次",
                    checked = featureManager.config.isOpeningAnimEnabled()
                ) { on ->
                    featureManager.config.setOpeningAnimEnabled(on)
                    showSonner(if (on) "已开启首次开屏动效" else "已关闭首次开屏动效", DotLineSonnerHost.Tone.INFO)
                }
            )
            guideCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            guideCard.addView(
                buildToggleRow(
                    title = "开屏原创立体声音效",
                    subtitle = "自动播放时尊重系统静音模式；手动预览强制可听",
                    checked = featureManager.config.isOpeningAnimSoundEnabled()
                ) { on ->
                    featureManager.config.setOpeningAnimSoundEnabled(on)
                }
            )
            guideCard.addView(MiuiWidgets.makeInsetDivider(activity, palette, dpPx))
            guideCard.addView(
                buildToggleRow(
                    title = "开屏线性马达同步震动",
                    subtitle = "15 段逐帧对齐的 VibrationEffect 触感波形",
                    checked = featureManager.config.isOpeningAnimHapticsEnabled()
                ) { on ->
                    featureManager.config.setOpeningAnimHapticsEnabled(on)
                }
            )
            contentBox.addView(guideCard)

            val scanCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx).apply {
                setPadding(dpPx(18), dpPx(16), dpPx(18), dpPx(16))
            }
            val scanHeader = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            scanHeader.addView(TextView(activity).apply {
                text = "手动扫描 DEX 库"
                textSize = 16.5f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            scanHeader.addView(MiuiWidgets.makeBadge(
                activity,
                when {
                    scanning -> "扫描中"
                    allReady -> "已就绪"
                    else -> "需扫描"
                },
                when {
                    scanning -> palette.primarySoftBg
                    allReady -> palette.successBg
                    else -> palette.warnBg
                },
                when {
                    scanning -> palette.primarySoftText
                    allReady -> palette.successText
                    else -> palette.warnText
                },
                dpPx
            ))
            scanCard.addView(scanHeader)

            scanCard.addView(TextView(activity).apply {
                text = "微信更新或适配异常时点击重扫"
                textSize = 11.8f
                setTextColor(palette.textSecondary)
                setPadding(0, dpPx(4), 0, dpPx(10))
            })

            val scanProgressTv = TextView(activity).apply {
                text = if (scanning) "正在扫描本机微信 DEX，请稍候..." else ""
                textSize = 12f
                setTextColor(palette.primary)
                visibility = if (scanning) View.VISIBLE else View.GONE
                setPadding(0, 0, 0, dpPx(10))
            }
            scanCard.addView(scanProgressTv)

            lateinit var scanBtn: TextView
            scanBtn = TextView(activity).apply {
                text = if (scanning) "正在扫描..." else "手动扫描本机 DEX 库"
                textSize = 14.5f
                setTypeface(Typeface.DEFAULT_BOLD)
                gravity = Gravity.CENTER
                setTextColor(palette.onPrimary)
                setPadding(dpPx(16), dpPx(12), dpPx(16), dpPx(12))
                background = MiuiWidgets.rippleRoundedBg(palette.primary, palette.ripple, dpPx(14).toFloat())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (featureManager.isDexScanRunning()) {
                        Toast.makeText(activity, "DEX 扫描正在进行中，请稍候...", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    scanBtn.text = "扫描中..."
                    scanBtn.isEnabled = false
                    scanProgressTv.visibility = View.VISIBLE
                    scanProgressTv.text = "正在扫描本机微信 DEX，请稍候..."

                    featureManager.scanHostDexAsync(
                        onProgress = { done, total, _ ->
                            activity.runOnUiThread {
                                if (dialog.isShowing) {
                                    scanBtn.text = "扫描中 ($done/$total)"
                                    scanProgressTv.text = "已完成 $done / $total ..."
                                }
                            }
                        },
                        onComplete = { summary, newReport ->
                            activity.runOnUiThread {
                                val msg = if (summary.nativeEngineError != null && summary.dexCount == 0) {
                                    "扫描失败：${summary.nativeEngineError}"
                                } else if (newReport.featureAnchorsResolvedCount == newReport.features.size) {
                                    "DEX 库扫描完成，所有功能已就绪"
                                } else {
                                    "DEX 库扫描完成（${newReport.featureAnchorsResolvedCount}/${newReport.features.size} 项就绪）"
                                }
                                Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
                                if (dialog.isShowing) {
                                    renderAll()
                                }
                            }
                        }
                    )
                }
            }
            scanCard.addView(scanBtn)
            contentBox.addView(scanCard)

            val exportCard = MiuiWidgets.makeGroupCard(activity, palette, dpPx).apply {
                setPadding(dpPx(18), dpPx(16), dpPx(18), dpPx(16))
            }
            exportCard.addView(TextView(activity).apply {
                text = "导出错误日志"
                textSize = 16.5f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textPrimary)
            })
            exportCard.addView(TextView(activity).apply {
                text = "导出至下载目录或直接分享日志"
                textSize = 11.8f
                setTextColor(palette.textSecondary)
                setPadding(0, dpPx(4), 0, dpPx(10))
            })
            val exportBtnRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            val exportBtn = TextView(activity).apply {
                text = "导出错误日志"
                textSize = 14f
                setTypeface(Typeface.DEFAULT_BOLD)
                gravity = Gravity.CENTER
                setTextColor(palette.textPrimary)
                setPadding(dpPx(12), dpPx(12), dpPx(12), dpPx(12))
                background = MiuiWidgets.rippleRoundedBg(palette.secondaryBtnBg, palette.ripple, dpPx(14).toFloat())
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dpPx(8)
                }
                isClickable = true
                isFocusable = true
                attachPressFeedback(this, 0.96f)
                setOnClickListener {
                    this@apply.isEnabled = false
                    this@apply.text = "正在导出..."
                    val appCtx = activity.applicationContext ?: activity
                    Thread({
                        val result = exportErrorLogToDownloads(appCtx, featureManager)
                        activity.runOnUiThread {
                            this@apply.isEnabled = true
                            this@apply.text = "导出错误日志"
                            if (!activity.isFinishing && !activity.isDestroyed) {
                                showLogExportDialog(result)
                            }
                        }
                    }, "dx-log-export").start()
                }
            }
            val shareLogBtn = TextView(activity).apply {
                text = "发送日志"
                textSize = 14f
                setTypeface(Typeface.DEFAULT_BOLD)
                gravity = Gravity.CENTER
                setTextColor(palette.onPrimary)
                setPadding(dpPx(12), dpPx(12), dpPx(12), dpPx(12))
                background = MiuiWidgets.rippleRoundedBg(palette.primary, palette.ripple, dpPx(14).toFloat())
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                isClickable = true
                isFocusable = true
                attachPressFeedback(this, 0.96f)
                setOnClickListener {
                    triggerExportAndShareLog(this@apply, "发送日志")
                }
            }
            exportBtnRow.addView(exportBtn)
            exportBtnRow.addView(shareLogBtn)
            exportCard.addView(exportBtnRow)
            contentBox.addView(exportCard)
        }

        openCommandSearch = {
            data class SearchCmd(
                val title: String,
                val subtitle: String,
                val category: String,
                val aliases: List<String>,
                val targetPage: Page,
                val isChecked: (() -> Boolean)? = null,
                val onToggle: ((Boolean) -> Unit)? = null,
                val onAction: (() -> Unit)? = null
            )

            val cfg = featureManager.config
            val commands = mutableListOf(
                SearchCmd(
                    "重新查看首次安装新手引导", "回顾入口定位、推荐启航包、课表导入与取件码接入", "杂项",
                    listOf("onboarding", "guide", "yindao", "xinshou", "新手", "引导", "教程"),
                    Page.MISC,
                    onAction = {
                        dialog.dismiss()
                        DxOnboardingDialog.show(activity, featureManager, forceShow = true)
                    }
                ),
                SearchCmd(
                    "预览 5 秒点线星轨开屏动效", "全屏体验 60/120Hz 原创星轨动画、48kHz 音效与线性马达震动", "杂项",
                    listOf("opening", "splash", "constellation", "kaiping", "donghua", "zhendong", "开屏", "动画", "星轨", "震动", "配音"),
                    Page.MISC,
                    onAction = {
                        dialog.dismiss()
                        DxOpeningAnimationOverlay.show(activity, featureManager, forcePreview = true)
                    }
                ),
                SearchCmd(
                    "点线 UI 全局美化", "启用点线画布、悬浮底栏与重构卡片", "外观",
                    listOf("dlui", "dotline", "global_bg", "meihua", "zhuti", "主题", "美化"),
                    Page.APPEARANCE,
                    isChecked = { cfg.isFeatureEnabled("global_bg") },
                    onToggle = { on ->
                        GlobalBgFeature.registerLiveActivity(activity)
                        featureManager.toggleFeature("global_bg", on)
                        showSonner(if (on) "点线 UI 已开启" else "点线 UI 已关闭", DotLineSonnerHost.Tone.SUCCESS)
                        renderAll()
                    }
                ),
                SearchCmd(
                    "DL-UI 几何壁纸与自定义壁纸", "点阵 / 方格 / 斜线 / 十字星阵热切换与相册壁纸", "外观",
                    listOf("wallpaper", "bizhi", "dianzhen", "fangge", "壁纸", "点阵", "背景"),
                    Page.APPEARANCE_WALLPAPER
                ),
                SearchCmd(
                    "卡片、线条与头像设置", "卡片透明度、圆角、线条强度与头像圆角弧度", "外观",
                    listOf("card", "avatar", "kapian", "touxiang", "yuanjiao", "卡片", "头像", "圆角"),
                    Page.APPEARANCE_CARDS
                ),
                SearchCmd(
                    "全局字体与导入字体", "默认系统字体，支持原生文件管理器导入 TTF/OTF/TTC", "外观",
                    listOf("font", "ziti", "ttf", "otf", "字体"),
                    Page.APPEARANCE_FONT
                ),
                SearchCmd(
                    "聊天透明透视（Banner 与 Dock 透视聊天内容）", "聊天消息延伸滚动至半透明顶栏与底栏胶囊下方", "聊天",
                    listOf("peek", "transparent", "capsule", "toushi", "touming", "jiaonang", "透视", "透明", "胶囊"),
                    Page.CHAT,
                    isChecked = { cfg.isChatChromePeekEnabled() },
                    onToggle = { on ->
                        cfg.setChatChromePeekEnabled(on)
                        if (on && cfg.getChatCapsuleOpacityPct() > 70) cfg.setChatCapsuleOpacityPct(62)
                        GlobalBgFeature.refreshAllLiveActivities(cfg)
                        showSonner(if (on) "聊天透明透视已开启" else "聊天透明透视已关闭", DotLineSonnerHost.Tone.SUCCESS)
                        renderAll()
                    }
                ),
                SearchCmd(
                    "消息防撤回", "拦截好友撤回消息并保留撤回提醒", "聊天",
                    listOf("anti_revoke", "fch", "chehui", "防撤回", "撤回"),
                    Page.CHAT,
                    isChecked = { cfg.isFeatureEnabled("anti_revoke") },
                    onToggle = { on ->
                        featureManager.toggleFeature("anti_revoke", on)
                        showSonner(if (on) "消息防撤回已开启" else "消息防撤回已关闭", DotLineSonnerHost.Tone.SUCCESS)
                        renderAll()
                    }
                ),
                SearchCmd(
                    "左滑消息引用回复", "左滑任意气泡直接触发引用回复", "聊天",
                    listOf("swipe", "quote", "zuohua", "yinyong", "左滑", "引用"),
                    Page.CHAT,
                    isChecked = { cfg.isSwipeQuoteEnabled() },
                    onToggle = { on -> cfg.setSwipeQuoteEnabled(on); renderAll() }
                ),
                SearchCmd(
                    "输入框跳动渐显与删除粒子", "输入文字底部弹入 + 删除文字轻微粒子破碎", "聊天",
                    listOf("input", "particles", "lizi", "shuru", "输入", "动效", "粒子"),
                    Page.CHAT
                ),
                SearchCmd(
                    "气泡主题与气泡导入", "自定义收发气泡及系统文件管理导入", "聊天",
                    listOf("bubble", "qipao", "气泡"),
                    Page.CHAT,
                    isChecked = { cfg.isFeatureEnabled("bubble_theme") },
                    onToggle = { on -> featureManager.toggleFeature("bubble_theme", on); renderAll() }
                ),
                SearchCmd(
                    "头像时间显示", "在聊天气泡头像下方展示消息时间", "聊天",
                    listOf("avatar_time", "shijian", "时间"),
                    Page.CHAT,
                    isChecked = { cfg.isFeatureEnabled("avatar_time") },
                    onToggle = { on -> featureManager.toggleFeature("avatar_time", on); renderAll() }
                ),
                SearchCmd(
                    "突破转发人数限制", "解除单次转发 9 人上限", "聊天",
                    listOf("forward", "zhuanfa", "转发"),
                    Page.CHAT,
                    isChecked = { cfg.isFeatureEnabled("forward_limit") },
                    onToggle = { on -> featureManager.toggleFeature("forward_limit", on); renderAll() }
                ),
                SearchCmd(
                    "朋友圈独立卡片美化", "隐藏封面、独立点线卡片、横向排图与评论区 DIY", "朋友圈",
                    listOf("moments", "pyq", "pengyouquan", "kapian", "朋友圈", "卡片", "评论"),
                    Page.MOMENTS,
                    isChecked = { cfg.isMomentsCardEnabled() },
                    onToggle = { on ->
                        cfg.setMomentsCardEnabled(on)
                        GlobalBgFeature.refreshAllLiveActivities(cfg)
                        renderAll()
                    }
                ),
                SearchCmd(
                    "朋友圈防删除与历史缓存恢复", "拦截好友删除动态并从本地缓存检索恢复", "朋友圈",
                    listOf("sns_no_delete", "fangshan", "huancun", "防删", "恢复"),
                    Page.MOMENTS,
                    isChecked = { cfg.isFeatureEnabled("sns_no_delete") },
                    onToggle = { on -> featureManager.toggleFeature("sns_no_delete", on); renderAll() }
                ),
                SearchCmd(
                    "朋友主页与群聊信息点线美化", "居中圆头像、朋友圈 4 图预览与群 ID 复制", "朋友圈",
                    listOf("profile", "chatroom", "qunliao", "zhuye", "主页", "群聊"),
                    Page.MOMENTS
                ),
                SearchCmd(
                    "朋友圈去广告", "自动过滤朋友圈推广广告动态", "净化",
                    listOf("sns_no_ad", "ad", "guanggao", "去广告", "广告"),
                    Page.PURIFY,
                    isChecked = { cfg.isFeatureEnabled("sns_no_ad") },
                    onToggle = { on -> featureManager.toggleFeature("sns_no_ad", on); renderAll() }
                ),
                SearchCmd(
                    "公众号去广告", "拦截公众号文章与信息流推广卡片", "净化",
                    listOf("biz_no_ad", "gzh", "公众号"),
                    Page.PURIFY,
                    isChecked = { cfg.isFeatureEnabled("biz_no_ad") },
                    onToggle = { on -> featureManager.toggleFeature("biz_no_ad", on); renderAll() }
                ),
                SearchCmd(
                    "发现页功能自定义净化", "隐藏/显示视频号、直播、看一看、WeChat Out 等 12 项", "净化",
                    listOf("discover", "faxian", "shipinhao", "zhibo", "wechat out", "发现页", "净化"),
                    Page.PURIFY
                ),
                SearchCmd(
                    "个人页（「我」）功能净化", "隐藏服务、作品、小店与卡包、设置与状态胶囊", "净化",
                    listOf("me", "wo", "geren", "shezhi", "zhuangtai", "个人页", "设置", "状态"),
                    Page.PURIFY
                ),
                SearchCmd(
                    "隐私防窥模糊模式", "一键模糊好友头像、昵称、消息与负一屏余额", "净化",
                    listOf("privacy", "blur", "yinsi", "fangkui", "mohu", "隐私", "防窥", "模糊"),
                    Page.PURIFY,
                    isChecked = { cfg.isPrivacyBlurEnabled() },
                    onToggle = { on ->
                        PrivacyBlurEngine.registerActivity(activity)
                        PrivacyBlurEngine.setEnabled(on, cfg, activity.window?.decorView as? ViewGroup)
                        if (cfg.isFeatureEnabled("global_bg")) GlobalBgFeature.refreshAllLiveActivities(cfg)
                        showSonner(if (on) "隐私防窥已开启" else "隐私防窥已关闭", DotLineSonnerHost.Tone.SUCCESS)
                        renderAll()
                    }
                ),
                SearchCmd(
                    "个人页空间组件（随记/纪念日/课程表）", "在「我」页面底部展示今日课程、农历纪念日与随记", "功能",
                    listOf("hub", "personal", "suiji", "jinianri", "kechengbiao", "kcb", "随记", "纪念日", "课程表", "农历"),
                    Page.FEATURES,
                    isChecked = { cfg.isMeHubEnabled() },
                    onToggle = { on ->
                        cfg.setMeHubEnabled(on)
                        MePersonalHubEngine.registerActivity(activity)
                        MePersonalHubEngine.refreshAllLiveActivities(cfg, force = true)
                        if (cfg.isFeatureEnabled("global_bg")) GlobalBgFeature.refreshAllLiveActivities(cfg)
                        showSonner(if (on) "个人页空间组件已开启" else "个人页空间组件已关闭", DotLineSonnerHost.Tone.SUCCESS)
                        renderAll()
                    }
                ),
                SearchCmd(
                    "导入课程表 (.wakeup_schedule / .ics)", "直接拉起系统文件管理器导入 WakeUp 或 ICS 课表", "动作",
                    listOf("import", "wakeup", "ics", "daoru", "kcb", "导入", "课表"),
                    Page.FEATURES,
                    onAction = {
                        MePersonalHubEngine.launchScheduleImportPicker(activity) {
                            MePersonalHubEngine.refreshAllLiveActivities(cfg, force = true)
                            showSonner("课表已导入", DotLineSonnerHost.Tone.SUCCESS)
                        }
                    }
                ),
                SearchCmd(
                    "打开周课表网格", "查看 7 天点线课程表并添加/编辑课程", "动作",
                    listOf("timetable", "schedule", "zhoukebiao", "周课表", "课表"),
                    Page.FEATURES,
                    onAction = {
                        MePersonalHubDialogs.showTimetableDialog(
                            activity,
                            onImportClick = { done ->
                                MePersonalHubEngine.launchScheduleImportPicker(activity) {
                                    MePersonalHubEngine.refreshAllLiveActivities(cfg, force = true)
                                    done()
                                }
                            },
                            onChanged = { MePersonalHubEngine.refreshAllLiveActivities(cfg, force = true) }
                        )
                    }
                ),
                SearchCmd(
                    "打开纪念日与农历倒数", "管理生日、考试倒数与重要纪念日", "动作",
                    listOf("anniversary", "lunar", "jinianri", "daoshu", "nongli", "纪念日", "倒数", "农历"),
                    Page.FEATURES,
                    onAction = {
                        MePersonalHubDialogs.showAnniversaryDialog(activity) {
                            MePersonalHubEngine.refreshAllLiveActivities(cfg, force = true)
                        }
                    }
                ),
                SearchCmd(
                    "打开随记便签", "快速记一笔、搜索历史便签与置顶", "动作",
                    listOf("notes", "memo", "suiji", "bianqian", "随记", "便签"),
                    Page.FEATURES,
                    onAction = {
                        MePersonalHubDialogs.showNotesDialog(activity) {
                            MePersonalHubEngine.refreshAllLiveActivities(cfg, force = true)
                        }
                    }
                ),
                SearchCmd(
                    "待取快递 / 取件码管理", "剪贴板识别、微信扫描与 DX App 系统短信通知监听", "动作",
                    listOf("pickup", "parcel", "qujianma", "kuaidi", "cainiao", "fengchao", "取件码", "快递"),
                    Page.FEATURES,
                    onAction = {
                        MePersonalHubDialogs.showPickupCodeDialog(activity) {
                            MePersonalHubEngine.refreshAllLiveActivities(cfg, force = true)
                        }
                    }
                ),
                SearchCmd(
                    "教务课表一键导入 (拾光 / edu-ai-dock)", "抓取 175+ 高校课表（Zygisk 模式内置直连无需独立 App）", "动作",
                    listOf("edu", "edu-ai-dock", "shiguang", "jiaowu", "school", "教务", "课表", "拾光"),
                    Page.FEATURES,
                    onAction = {
                        cfg.setMeHubEnabled(true)
                        cfg.setMeHubScheduleEnabled(true)
                        DxInAppEduImporter.launchEduImport(activity) {
                            MePersonalHubEngine.refreshAllLiveActivities(cfg, force = true)
                        }
                    }
                ),
                SearchCmd(
                    "独立三胶囊 Banner 样式", "头像、灵动区与搜索拆分胶囊并透视下层聊天列表", "外观",
                    listOf("capsule", "banner", "jiaonang", "dinglan", "胶囊", "顶栏"),
                    Page.APPEARANCE_CHROME,
                    isChecked = { cfg.getBannerStyle() == DxConfig.BANNER_STYLE_CAPSULE },
                    onToggle = { on ->
                        cfg.setBannerStyle(if (on) DxConfig.BANNER_STYLE_CAPSULE else DxConfig.BANNER_STYLE_BAR)
                        GlobalBgFeature.refreshAllLiveActivities(cfg)
                        showSonner(if (on) "已开启独立三胶囊顶栏" else "已切回经典通栏", DotLineSonnerHost.Tone.SUCCESS)
                        renderAll()
                    }
                ),
                SearchCmd(
                    "底部 Dock 独立「+」号按钮", "控制是否显示底栏右侧/左侧独立 + 号胶囊", "外观",
                    listOf("dock", "plus", "jiahao", "dilan", "加号", "底栏"),
                    Page.APPEARANCE_CHROME,
                    isChecked = { cfg.isDockPlusButtonEnabled() },
                    onToggle = { on ->
                        cfg.setDockPlusButtonEnabled(on)
                        GlobalBgFeature.refreshAllLiveActivities(cfg)
                        renderAll()
                    }
                ),
                SearchCmd(
                    "测试异常天气滚动提醒", "模拟大风/暴雨预警在首页顶栏滚动两遍", "动作",
                    listOf("weather", "alert", "tianqi", "yujing", "天气", "预警"),
                    Page.APPEARANCE_CHROME,
                    onAction = {
                        GlobalBgFeature.triggerBannerWeatherAlertTest(activity)
                        showSonner("已触发顶栏异常天气两遍滚动测试", DotLineSonnerHost.Tone.INFO)
                    }
                ),
                SearchCmd(
                    "自动查看原图", "打开聊天图片时自动点击查看原图", "功能",
                    listOf("original", "yuantu", "原图"),
                    Page.FEATURES,
                    isChecked = { cfg.isFeatureEnabled("auto_view_original") },
                    onToggle = { on -> featureManager.toggleFeature("auto_view_original", on); renderAll() }
                ),
                SearchCmd(
                    "导出 / 分享当前配置码", "生成 32 进制字母数字配置码一键分享给好友", "杂项",
                    listOf("share", "export", "config", "peizhi", "fenxiang", "daochu", "配置", "分享"),
                    Page.HOME,
                    onAction = { showConfigShareDialog(activity, cfg, palette, dpPx) }
                ),
                SearchCmd(
                    "导入配置码 (DX1-...)", "粘贴配置文本码立即同步全部外观、DIY 与净化设置", "杂项",
                    listOf("import", "config", "peizhi", "daoru", "导入", "配置"),
                    Page.HOME,
                    onAction = { showConfigImportDialog(activity, featureManager, palette, dpPx) { renderAll() } }
                ),
                SearchCmd(
                    "自定义 RGB 强调色 / #色号", "打开 RGB 调色板与十六进制色号选择器", "外观",
                    listOf("rgb", "color", "hex", "accent", "seban", "yanse", "调色", "色板", "颜色"),
                    Page.APPEARANCE_THEME,
                    onAction = {
                        showRgbAccentPickerDialog(activity, cfg, palette, dpPx) {
                            GlobalBgFeature.registerLiveActivity(activity)
                            GlobalBgFeature.refreshAllLiveActivities(cfg)
                            renderAll()
                        }
                    }
                ),
                SearchCmd(
                    "手动扫描 DEX 库", "跨版本适配微信后重建本地锚点索引", "杂项",
                    listOf("dex", "scan", "saomiao", "shipei", "扫描", "适配"),
                    Page.MISC
                ),
                SearchCmd(
                    "导出 / 发送错误日志", "导出至下载目录或拉起系统分享给 QQ/微信/邮件", "杂项",
                    listOf("log", "export", "share", "rizhi", "daochu", "日志", "反馈"),
                    Page.MISC
                ),
                SearchCmd(
                    "关于 DX", "查看版本信息与开源致谢", "关于",
                    listOf("about", "qq", "guanyu", "author", "关于", "群"),
                    Page.ABOUT
                )
            )

            for ((pid, plabel) in DxConfig.DISCOVER_PURIFY_ITEMS) {
                commands.add(
                    SearchCmd(
                        title = "隐藏发现页 · $plabel",
                        subtitle = "开启即隐藏发现页中的「$plabel」",
                        category = "发现净化",
                        aliases = listOf("discover", "faxian", "yincang", "隐藏", "净化", plabel),
                        targetPage = Page.PURIFY,
                        isChecked = { cfg.isDiscoverItemHidden(pid) },
                        onToggle = { hide ->
                            cfg.setDiscoverItemHidden(pid, hide)
                            TabPurifyEngine.registerActivity(activity)
                            TabPurifyEngine.refreshAllLiveActivities(cfg)
                            if (cfg.isFeatureEnabled("global_bg")) GlobalBgFeature.refreshAllLiveActivities(cfg)
                            showSonner(if (hide) "已隐藏发现页「$plabel」" else "已恢复发现页「$plabel」", DotLineSonnerHost.Tone.SUCCESS)
                        }
                    )
                )
            }
            for ((pid, plabel) in DxConfig.ME_PURIFY_ITEMS) {
                commands.add(
                    SearchCmd(
                        title = "隐藏个人页 · $plabel",
                        subtitle = "开启即隐藏「我」页面中的「$plabel」",
                        category = "个人净化",
                        aliases = listOf("me", "wo", "geren", "yincang", "隐藏", "净化", plabel),
                        targetPage = Page.PURIFY,
                        isChecked = { cfg.isMeItemHidden(pid) },
                        onToggle = { hide ->
                            cfg.setMeItemHidden(pid, hide)
                            TabPurifyEngine.registerActivity(activity)
                            TabPurifyEngine.refreshAllLiveActivities(cfg)
                            if (cfg.isFeatureEnabled("global_bg")) GlobalBgFeature.refreshAllLiveActivities(cfg)
                            showSonner(if (hide) "已隐藏个人页「$plabel」" else "已恢复个人页「$plabel」", DotLineSonnerHost.Tone.SUCCESS)
                        }
                    )
                )
            }

            val cmdDialog = Dialog(activity)
            cmdDialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
            cmdDialog.setCanceledOnTouchOutside(true)

            val sheet = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpPx(14), dpPx(14), dpPx(14), dpPx(14))
                background = MiuiWidgets.roundedBg(palette.surface, dpPx(22).toFloat(), palette.divider, dpPx(1))
            }

            val inputBar = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpPx(12), dpPx(6), dpPx(10), dpPx(6))
                background = MiuiWidgets.roundedBg(palette.cardBg, dpPx(14).toFloat(), palette.primary, dpPx(1))
            }
            inputBar.addView(DotLineIconView(activity, DotLineGlyph.SEARCH, palette.primary).apply {
                layoutParams = LinearLayout.LayoutParams(dpPx(17), dpPx(17)).apply { marginEnd = dpPx(8) }
            })
            val queryEt = EditText(activity).apply {
                hint = "输入功能名、净化项或拼音首字母（如 fch / kcb / 隐藏）"
                textSize = 13.5f
                setTextColor(palette.textPrimary)
                setHintTextColor(palette.textSecondary)
                setSingleLine(true)
                background = null
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val clearTv = TextView(activity).apply {
                text = "×"
                textSize = 18f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(palette.textSecondary)
                setPadding(dpPx(8), dpPx(2), dpPx(6), dpPx(2))
                setOnClickListener {
                    if (queryEt.text.isNullOrEmpty()) cmdDialog.dismiss() else queryEt.setText("")
                }
            }
            inputBar.addView(queryEt)
            inputBar.addView(clearTv)
            sheet.addView(inputBar)

            val countTv = TextView(activity).apply {
                textSize = 11f
                setTextColor(palette.textSecondary)
                setPadding(dpPx(4), dpPx(8), dpPx(4), dpPx(6))
            }
            sheet.addView(countTv)

            val resultsBox = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            val resultsScroll = ScrollView(activity).apply {
                isVerticalScrollBarEnabled = false
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (activity.resources.displayMetrics.heightPixels * 0.52f).toInt()
                )
                addView(resultsBox)
            }
            sheet.addView(resultsScroll)

            fun renderMatches(rawQuery: String) {
                resultsBox.removeAllViews()
                val q = rawQuery.trim()
                val ranked = if (q.isEmpty()) {
                    commands.take(14)
                } else {
                    commands.mapNotNull { cmd ->
                        val s = DxCommandScore.score(
                            "${cmd.title} ${cmd.subtitle}",
                            q,
                            cmd.aliases + listOf(cmd.category)
                        )
                        if (s > 0.05) cmd to s else null
                    }.sortedByDescending { it.second }.map { it.first }.take(24)
                }
                countTv.text = if (q.isEmpty()) "常用快捷入口（共索引 ${commands.size} 项）" else "找到 ${ranked.size} 项匹配结果"
                if (ranked.isEmpty()) {
                    resultsBox.addView(TextView(activity).apply {
                        text = "未找到「$q」相关设置，可尝试输入「壁纸」「净化」「课表」「防撤回」"
                        textSize = 13f
                        gravity = Gravity.CENTER
                        setTextColor(palette.textSecondary)
                        setPadding(dpPx(12), dpPx(28), dpPx(12), dpPx(28))
                    })
                    return
                }
                for (cmd in ranked) {
                    val row = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dpPx(12), dpPx(10), dpPx(12), dpPx(10))
                        background = MiuiWidgets.roundedBg(palette.cardBg, dpPx(13).toFloat(), palette.divider, dpPx(1))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            bottomMargin = dpPx(7)
                        }
                        attachPressFeedback(this, 0.98f)
                        setOnClickListener {
                            cmdDialog.dismiss()
                            if (cmd.onAction != null) {
                                cmd.onAction.invoke()
                            } else if (currentPage != cmd.targetPage) {
                                navigateTo(cmd.targetPage)
                            }
                        }
                    }
                    val col = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginEnd = dpPx(8)
                        }
                    }
                    val head = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    head.addView(TextView(activity).apply {
                        text = cmd.category
                        textSize = 10f
                        setTypeface(Typeface.DEFAULT_BOLD)
                        setTextColor(palette.primarySoftText)
                        setPadding(dpPx(6), dpPx(1), dpPx(6), dpPx(1))
                        background = MiuiWidgets.roundedBg(palette.primarySoftBg, dpPx(6).toFloat())
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            marginEnd = dpPx(6)
                        }
                    })
                    head.addView(TextView(activity).apply {
                        text = cmd.title
                        textSize = 13.8f
                        setTypeface(Typeface.DEFAULT_BOLD)
                        setTextColor(palette.textPrimary)
                        maxLines = 1
                    })
                    col.addView(head)
                    col.addView(TextView(activity).apply {
                        text = cmd.subtitle
                        textSize = 11.2f
                        setTextColor(palette.textSecondary)
                        maxLines = 1
                        setPadding(0, dpPx(3), 0, 0)
                    })
                    row.addView(col)
                    if (cmd.isChecked != null && cmd.onToggle != null) {
                        row.addView(MiuiSwitchView(activity, palette).apply {
                            isChecked = cmd.isChecked.invoke()
                            onCheckedChangeListener = { checked -> cmd.onToggle.invoke(checked) }
                        })
                    } else {
                        row.addView(TextView(activity).apply {
                            text = if (cmd.onAction != null) "执行 ›" else "前往 ›"
                            textSize = 12f
                            setTypeface(Typeface.DEFAULT_BOLD)
                            setTextColor(palette.primary)
                        })
                    }
                    resultsBox.addView(row)
                }
            }

            queryEt.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    renderMatches(s?.toString().orEmpty())
                }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })

            cmdDialog.setContentView(sheet)
            cmdDialog.window?.apply {
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                setLayout((activity.resources.displayMetrics.widthPixels * 0.93f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
                setGravity(Gravity.TOP or Gravity.CENTER_HORIZONTAL)
                attributes = attributes.apply { y = statusBarH + dpPx(18) }
                setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
            }
            renderMatches("")
            cmdDialog.show()
            queryEt.requestFocus()
        }

        renderAll = {
            val nowMs = android.os.SystemClock.uptimeMillis()
            val remainMs = switchAnimLockUntilMs - nowMs
            if (remainMs > 0L) {
                contentBox.removeCallbacks(deferredRenderRunnable)
                contentBox.postDelayed(deferredRenderRunnable, remainMs)
            } else {
                contentBox.removeCallbacks(deferredRenderRunnable)
                refreshChrome()
                renderWarningBanner()
                contentBox.removeAllViews()
                when (currentPage) {
                    Page.HOME -> renderHomePage()
                    Page.APPEARANCE -> renderAppearancePage()
                    Page.APPEARANCE_THEME -> renderAppearanceThemePage()
                    Page.APPEARANCE_CARDS -> renderAppearanceCardsPage()
                    Page.APPEARANCE_WALLPAPER -> renderAppearanceWallpaperPage()
                    Page.APPEARANCE_CHROME -> renderAppearanceChromePage()
                    Page.APPEARANCE_FONT -> renderAppearanceFontPage()
                    Page.CHAT -> renderChatPage()
                    Page.MOMENTS -> renderMomentsPage()
                    Page.PURIFY -> renderPurifyPage()
                    Page.FEATURES -> renderFeaturesPage()
                    Page.MISC -> renderMiscPage()
                    Page.ABOUT -> renderAboutPage()
                }
                DxFontManager.applyToViewTree(root)
                if (animateNextStagger) {
                    animateNextStagger = false
                    val staggerEase = PathInterpolator(0.22f, 1f, 0.36f, 1f)
                    val limit = minOf(contentBox.childCount, 8)
                    for (i in 0 until limit) {
                        val child = contentBox.getChildAt(i) ?: continue
                        child.alpha = 0f
                        child.translationY = dpPx(10).toFloat()
                        child.animate()
                            .alpha(1f)
                            .translationY(0f)
                            .setStartDelay((i * 22L).coerceAtMost(140L))
                            .setDuration(220L)
                            .setInterpolator(staggerEase)
                            .start()
                    }
                }
            }
        }

        dialog.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                if (currentPage != Page.HOME) {
                    navigateTo(parentPageOf(currentPage))
                } else {
                    dismissWithAnimation()
                }
                true
            } else {
                false
            }
        }

        dialog.setOnDismissListener {
            pageTransitionAnim?.cancel()
            cleanupGhost()
        }

        dialog.setContentView(dialogOverlay)
        dialog.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setDimAmount(0f)
        }
        renderAll()
        root.alpha = 0f
        root.translationY = dpPx(26).toFloat()
        root.scaleX = 0.975f
        root.scaleY = 0.975f
        dialog.show()
        root.post {
            syncSystemBarAppearance()
            root.animate()
                .alpha(1f)
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(240L)
                .setInterpolator(PathInterpolator(0.20f, 0.92f, 0.25f, 1f))
                .start()
        }
    }

    private fun getSystemBarHeight(context: Context, resName: String, fallbackPx: Int): Int {
        return try {
            val id = context.resources.getIdentifier(resName, "dimen", "android")
            if (id > 0) context.resources.getDimensionPixelSize(id) else fallbackPx
        } catch (_: Throwable) {
            fallbackPx
        }
    }

    private fun loadFixedAboutBitmap(
        featureManager: FeatureManager,
        assetPath: String,
        cached: Bitmap?
    ): Bitmap? {
        if (cached != null && !cached.isRecycled) return cached
        return try {
            val bytes = featureManager.assetLoader?.readAssetBytes(assetPath) ?: return null
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Throwable) {
            null
        }
    }

    private fun exportErrorLogToDownloads(context: Context, featureManager: FeatureManager): LogExportResult {
        val ts = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        val fileName = "DX_log_$ts.txt"
        val payload = buildLogPayload(featureManager)
        val bytes = payload.toByteArray(Charsets.UTF_8)
        val errors = ArrayList<String>(6)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relPath = Environment.DIRECTORY_DOWNLOADS + "/"
            val uris = listOf(
                "Downloads(primary)" to MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                "Downloads(external)" to MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                "Files(external)" to MediaStore.Files.getContentUri("external")
            )
            val resolver = context.contentResolver
            for ((tag, collection) in uris) {
                try {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                        put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val uri = resolver.insert(collection, values)
                    if (uri == null) {
                        errors.add("$tag: insert=null")
                        continue
                    }
                    try {
                        resolver.openOutputStream(uri, "w")?.use { out ->
                            out.write(bytes)
                            out.flush()
                        } ?: throw IllegalStateException("openOutputStream returned null")
                        val finishVals = ContentValues().apply {
                            put(MediaStore.MediaColumns.IS_PENDING, 0)
                        }
                        try {
                            resolver.update(uri, finishVals, null, null)
                        } catch (_: Throwable) {
                        }
                        val displayPath = "/sdcard/Download/$fileName"
                        DxLog.i("LogExport", "Exported error log via MediaStore $tag -> $displayPath")
                        return LogExportResult(
                            success = true,
                            locationLabel = "手机下载目录（Download）",
                            displayPath = displayPath,
                            rawPayload = payload,
                            contentUri = uri,
                            fileName = fileName
                        )
                    } catch (t: Throwable) {
                        try { resolver.delete(uri, null, null) } catch (_: Throwable) {}
                        throw t
                    }
                } catch (t: Throwable) {
                    errors.add("$tag: ${t.javaClass.simpleName}: ${t.message}")
                    DxLog.w("LogExport", "MediaStore $tag export failed: ${t.message}")
                }
            }
        }

        val candidates = ArrayList<Pair<String, File>>(6)
        try {
            @Suppress("DEPRECATION")
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)?.let {
                candidates.add("手机下载目录（Download）" to it)
            }
        } catch (_: Throwable) {
        }
        candidates.add("微信媒体目录（Android/media）" to featureManager.reportDir)
        try {
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.let {
                candidates.add("微信外部下载目录（Android/data）" to it)
            }
        } catch (_: Throwable) {
        }
        candidates.add("微信下载目录（Download/WeiXin）" to File("/sdcard/Download/WeiXin"))
        candidates.add("微信私有目录（files/dx_logs）" to File(context.filesDir, "dx_logs"))

        for ((label, dir) in candidates) {
            try {
                if (!dir.exists()) dir.mkdirs()
                val outFile = File(dir, fileName)
                outFile.writeBytes(bytes)
                if (outFile.exists() && outFile.length() > 0L) {
                    DxLog.i("LogExport", "Exported error log ($label) -> ${outFile.absolutePath}")
                    return LogExportResult(
                        success = true,
                        locationLabel = label,
                        displayPath = outFile.absolutePath,
                        rawPayload = payload,
                        fileName = fileName
                    )
                }
            } catch (t: Throwable) {
                errors.add("${dir.name}: ${t.javaClass.simpleName}: ${t.message}")
                DxLog.w("LogExport", "Fallback export failed for ${dir.absolutePath}: ${t.message}")
            }
        }

        return LogExportResult(
            success = false,
            locationLabel = "",
            displayPath = "",
            errorDetail = "所有目录均无法写入（可点击下方「复制全文」或「发送日志」直接分享）：\n${errors.take(4).joinToString("\n")}",
            rawPayload = payload,
            fileName = fileName
        )
    }

    private fun shareLogResultViaSystemChooser(activity: Activity, result: LogExportResult) {
        try {
            val fileName = result.fileName.ifBlank { "DX_log.txt" }
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "DX 运行与错误日志 ($fileName)")
                if (result.contentUri != null) {
                    putExtra(Intent.EXTRA_STREAM, result.contentUri)
                    putExtra(Intent.EXTRA_TEXT, "DX v${DxConstants.MODULE_VERSION} 运行与错误日志（附件：$fileName）")
                    clipData = ClipData.newRawUri(fileName, result.contentUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } else {
                    val snippet = result.rawPayload.take(90_000).ifBlank { "(暂无日志内容)" }
                    putExtra(Intent.EXTRA_TEXT, snippet)
                }
            }
            val chooser = Intent.createChooser(sendIntent, "发送 DX 日志至...")
            if (activity !is Activity) {
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(chooser)
        } catch (t: Throwable) {
            DxLog.w("LogExport", "System share sheet failed: ${t.message}")
            if (result.rawPayload.isNotEmpty()) {
                copyText(activity, "DX 运行日志", result.rawPayload)
                Toast.makeText(activity, "无法拉起分享卡片，已自动复制日志全文到剪贴板", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(activity, "无法拉起系统分享卡片：${t.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun buildLogPayload(featureManager: FeatureManager): String {
        val sb = StringBuilder(8192)
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())
        val report = featureManager.diagnostics.lastReport
        sb.appendLine("===== DX Module Error & Runtime Log =====")
        sb.appendLine("ExportedAt: $now")
        sb.appendLine("ModuleVersion: ${DxConstants.MODULE_VERSION}")
        sb.appendLine("Framework: ${featureManager.frameworkLabel}")
        sb.appendLine("Host: ${featureManager.hostFingerprintLabel()}")
        sb.appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE} / API ${Build.VERSION.SDK_INT})")
        sb.appendLine("ActiveDexProfile: ${featureManager.activeDexProfileLabel()}")
        sb.appendLine()

        for ((title, fn) in listOf(
            "Last Uncaught Crash" to "last_crash.txt",
            "Process Exit Reasons (ApplicationExitInfo)" to "exit_reasons.txt"
        )) {
            try {
                val f = File(featureManager.reportDir, fn)
                if (f.isFile && f.length() > 0L) {
                    sb.appendLine("----- $title -----")
                    sb.appendLine(f.readText(Charsets.UTF_8).take(4096).trimEnd())
                    sb.appendLine()
                }
            } catch (_: Throwable) {
            }
        }

        if (report != null) {
            sb.appendLine("----- Diagnostics Summary -----")
            sb.appendLine(report.toCopyableText())
            sb.appendLine()
        }

        val failures = featureManager.featureState.allFailures(featureManager.features.map { it.key })
        if (failures.isNotEmpty()) {
            sb.appendLine("----- Circuit-Breaker Failures -----")
            for ((k, snap) in failures) {
                sb.appendLine("- $k: ${snap.failure}")
            }
            sb.appendLine()
        }

        sb.appendLine("----- Config Snapshot -----")
        sb.appendLine(featureManager.config.toJson().toString(2))
        sb.appendLine()

        sb.appendLine("----- Runtime Logs (All Levels) -----")
        val logs = DxLog.exportText(DxLog.Level.DEBUG)
        sb.appendLine(logs.ifBlank { "(empty)" })
        return sb.toString()
    }

    private fun copyText(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun showSnsCacheRecoveryDialog(
        activity: Activity,
        palette: MiuiPalette,
        dpPx: (Int) -> Int,
        featureManager: FeatureManager,
        onChanged: () -> Unit
    ) {
        val dlg = Dialog(activity)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dlg.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val sheet = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = MiuiWidgets.roundedBg(palette.surface, dpPx(24).toFloat(), palette.divider, dpPx(1))
            setPadding(dpPx(16), dpPx(16), dpPx(16), dpPx(14))
        }

        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(activity).apply {
            text = "本地缓存 · 好友历史朋友圈检索"
            textSize = 17f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(palette.textPrimary)
        })
        val summaryTv = TextView(activity).apply {
            text = "正在扫描本地 SnsInfo 缓存..."
            textSize = 11.5f
            setTextColor(palette.textSecondary)
            setPadding(0, dpPx(2), 0, 0)
        }
        titleCol.addView(summaryTv)
        header.addView(titleCol)
        header.addView(MiuiWidgets.makeChip(activity, "关闭", selected = false, palette = palette, dpPx = dpPx) {
            dlg.dismiss()
        })
        sheet.addView(header)

        val searchRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dpPx(10), 0, dpPx(8))
        }
        val searchInput = EditText(activity).apply {
            hint = "搜索备注 / 昵称 / 微信号 / wxid..."
            textSize = 13.5f
            setTextColor(palette.textPrimary)
            setHintTextColor(palette.textSecondary)
            setSingleLine(true)
            background = MiuiWidgets.roundedBg(palette.cardBg, dpPx(12).toFloat(), palette.divider, dpPx(1))
            setPadding(dpPx(12), dpPx(9), dpPx(12), dpPx(9))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dpPx(8)
            }
        }
        searchRow.addView(searchInput)

        val listContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        val scroll = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (activity.resources.displayMetrics.heightPixels * 0.52).toInt()
            )
            addView(listContainer)
        }

        lateinit var reloadList: () -> Unit

        searchRow.addView(MiuiWidgets.makeChip(activity, "检索", selected = true, palette = palette, dpPx = dpPx, solidPrimary = true) {
            reloadList()
        })
        sheet.addView(searchRow)

        val actionBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dpPx(8))
        }
        actionBar.addView(MiuiWidgets.makeChip(activity, "一键全量拦截恢复", selected = true, palette = palette, dpPx = dpPx) {
            if (!featureManager.config.isFeatureEnabled("sns_no_delete")) {
                featureManager.toggleFeature("sns_no_delete", true)
            }
            val res = SnsNoDeleteFeature.recoverAllHiddenCachedMoments()
            val msg = when {
                res.error != null -> res.error
                res.recoveredCount > 0 -> "已从本地缓存恢复 ${res.scannedUsers} 位好友共 ${res.recoveredCount} 条历史朋友圈并开启防删拦截"
                else -> "本地缓存中暂无可恢复的隐藏历史动态"
            }
            Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
            reloadList()
            onChanged()
        })
        sheet.addView(actionBar)
        sheet.addView(scroll)

        reloadList = {
            listContainer.removeAllViews()
            val query = searchInput.text?.toString().orEmpty()
            val (friends, err) = SnsNoDeleteFeature.listCachedFriends(query = query, limit = 150)
            if (err != null) {
                summaryTv.text = err
                listContainer.addView(TextView(activity).apply {
                    text = "$err\n\n提示：先进入一次微信「发现 -> 朋友圈」即可初始化本地缓存数据库。"
                    textSize = 13f
                    setTextColor(palette.textSecondary)
                    setPadding(dpPx(8), dpPx(20), dpPx(8), dpPx(20))
                })
            } else {
                val totalHidden = friends.sumOf { it.hiddenCount }
                val totalPosts = friends.sumOf { it.totalCount }
                summaryTv.text = "共匹配 ${friends.size} 位好友 · 本地缓存 $totalPosts 条 · 可恢复 $totalHidden 条"
                if (friends.isEmpty()) {
                    listContainer.addView(TextView(activity).apply {
                        text = if (query.isBlank()) "本地 SnsInfo 缓存中暂无好友朋友圈记录" else "未匹配到含 \"$query\" 的好友缓存"
                        textSize = 13f
                        setTextColor(palette.textSecondary)
                        setPadding(dpPx(8), dpPx(20), dpPx(8), dpPx(20))
                    })
                } else {
                    for (item in friends) {
                        val rowCard = LinearLayout(activity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            background = MiuiWidgets.rippleRoundedBg(palette.cardBg, palette.ripple, dpPx(14).toFloat())
                            setPadding(dpPx(13), dpPx(11), dpPx(13), dpPx(11))
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply { bottomMargin = dpPx(7) }
                            isClickable = true
                            isFocusable = true
                            setOnClickListener {
                                showFriendCachedMomentsSheet(activity, palette, dpPx, featureManager, item.userName, item.displayName) {
                                    reloadList()
                                    onChanged()
                                }
                            }
                        }

                        val col = LinearLayout(activity).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                marginEnd = dpPx(8)
                            }
                        }
                        col.addView(TextView(activity).apply {
                            text = item.displayName
                            textSize = 14.5f
                            setTypeface(Typeface.DEFAULT_BOLD)
                            setTextColor(palette.textPrimary)
                        })
                        val idPart = if (item.displayName != item.userName) "${item.alias.ifBlank { item.userName }} · " else ""
                        val rangeStr = "${SnsNoDeleteFeature.formatEpochDate(item.oldestCreateTime)} ~ ${SnsNoDeleteFeature.formatEpochDate(item.latestCreateTime)}"
                        col.addView(TextView(activity).apply {
                            text = "${idPart}缓存 ${item.totalCount} 条 · $rangeStr"
                            textSize = 11.5f
                            setTextColor(palette.textSecondary)
                            setPadding(0, dpPx(2), 0, 0)
                        })
                        rowCard.addView(col)

                        if (item.hiddenCount > 0) {
                            rowCard.addView(MiuiWidgets.makeBadge(
                                activity,
                                "可恢复 ${item.hiddenCount}",
                                palette.primarySoftBg,
                                palette.primarySoftText,
                                dpPx
                            ))
                        } else if (item.protectedCount > 0) {
                            rowCard.addView(MiuiWidgets.makeBadge(
                                activity,
                                "已保护 ${item.protectedCount}",
                                palette.successBg,
                                palette.successText,
                                dpPx
                            ))
                        } else {
                            rowCard.addView(TextView(activity).apply {
                                text = "›"
                                textSize = 18f
                                setTextColor(palette.textSecondary)
                            })
                        }
                        listContainer.addView(rowCard)
                    }
                }
            }
        }

        reloadList()
        dlg.setContentView(sheet)
        val dm = activity.resources.displayMetrics
        dlg.window?.setLayout((dm.widthPixels * 0.92).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        dlg.show()
    }

    private fun showFriendCachedMomentsSheet(
        activity: Activity,
        palette: MiuiPalette,
        dpPx: (Int) -> Int,
        featureManager: FeatureManager,
        userName: String,
        displayName: String = userName,
        onRecovered: () -> Unit
    ) {
        val dlg = Dialog(activity)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dlg.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val sheet = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = MiuiWidgets.roundedBg(palette.surface, dpPx(24).toFloat(), palette.divider, dpPx(1))
            setPadding(dpPx(16), dpPx(16), dpPx(16), dpPx(14))
        }

        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(activity).apply {
            text = if (displayName != userName) "$displayName ($userName)" else userName
            textSize = 15.5f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(palette.textPrimary)
        })
        val subTv = TextView(activity).apply {
            textSize = 11.5f
            setTextColor(palette.textSecondary)
            setPadding(0, dpPx(2), 0, 0)
        }
        titleCol.addView(subTv)
        header.addView(titleCol)
        header.addView(MiuiWidgets.makeChip(activity, "返回", selected = false, palette = palette, dpPx = dpPx) {
            dlg.dismiss()
        })
        sheet.addView(header)

        val btnBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dpPx(10), 0, dpPx(8))
        }
        val listContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        val scroll = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (activity.resources.displayMetrics.heightPixels * 0.48).toInt()
            )
            addView(listContainer)
        }

        lateinit var renderPosts: () -> Unit
        renderPosts = {
            btnBar.removeAllViews()
            listContainer.removeAllViews()
            val posts = SnsNoDeleteFeature.queryFriendCachedMoments(userName, limit = 100)
            val hiddenCount = posts.count { it.isHidden }
            val protectedCount = posts.count { it.isProtected }
            subTv.text = "共 ${posts.size} 条本地缓存 · 可恢复 $hiddenCount 条 · 已防删保护 $protectedCount 条"

            if (hiddenCount > 0) {
                btnBar.addView(MiuiWidgets.makeChip(
                    activity,
                    "拦截并恢复全部 ($hiddenCount)",
                    selected = true,
                    palette = palette,
                    dpPx = dpPx,
                    solidPrimary = true
                ) {
                    if (!featureManager.config.isFeatureEnabled("sns_no_delete")) {
                        featureManager.toggleFeature("sns_no_delete", true)
                    }
                    val res = SnsNoDeleteFeature.recoverFriendByUserName(userName)
                    val msg = if (res.error != null) {
                        res.error
                    } else {
                        "已恢复 ${res.recoveredCount} 条历史朋友圈并加入防删拦截"
                    }
                    Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
                    renderPosts()
                    onRecovered()
                })
            }
            btnBar.addView(MiuiWidgets.makeChip(activity, "打开好友相册", selected = true, palette = palette, dpPx = dpPx) {
                dlg.dismiss()
                if (!SnsNoDeleteFeature.openFriendAlbum(activity, userName)) {
                    Toast.makeText(activity, "无法直接跳转相册，请手动从联系人进入", Toast.LENGTH_SHORT).show()
                }
            })
            if (posts.isNotEmpty()) {
                btnBar.addView(MiuiWidgets.makeChip(activity, "导出长图/归档", selected = false, palette = palette, dpPx = dpPx) {
                    val scheme = GlobalBgFeature.resolveMonetScheme(activity, featureManager.config)
                    val res = SnsNoDeleteFeature.exportFriendMomentsArchive(
                        context = activity,
                        userName = userName,
                        displayName = displayName,
                        posts = posts,
                        scheme = scheme,
                        archiveDir = featureManager.reportDir
                    )
                    val msg = if (res.success) {
                        val imgNote = if (res.imagePath.isNotEmpty()) "相册长图：${res.imagePath}" else ""
                        val txtNote = if (res.textPath.isNotEmpty()) "文本归档已保存" else ""
                        "已导出 ${res.exportedCount} 条动态！${listOf(imgNote, txtNote).filter { it.isNotEmpty() }.joinToString(" · ")}"
                    } else {
                        res.error ?: "导出失败"
                    }
                    Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
                })
            }

            if (posts.isEmpty()) {
                listContainer.addView(TextView(activity).apply {
                    text = "该好友暂无本地缓存动态"
                    textSize = 13f
                    setTextColor(palette.textSecondary)
                    setPadding(dpPx(8), dpPx(20), dpPx(8), dpPx(20))
                })
            } else {
                for (p in posts) {
                    val card = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        background = MiuiWidgets.roundedBg(palette.cardBg, dpPx(13).toFloat())
                        setPadding(dpPx(12), dpPx(10), dpPx(12), dpPx(10))
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dpPx(6) }
                    }
                    val top = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    top.addView(TextView(activity).apply {
                        text = SnsNoDeleteFeature.formatEpochSeconds(p.createTime)
                        textSize = 11.5f
                        setTextColor(palette.textSecondary)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    val (badgeText, badgeBg, badgeFg) = when {
                        p.isHidden -> Triple("已隐藏 · 可恢复", palette.primarySoftBg, palette.primarySoftText)
                        p.isProtected -> Triple("已拦截保护", palette.successBg, palette.successText)
                        else -> Triple("相册可见", palette.surface, palette.textSecondary)
                    }
                    top.addView(MiuiWidgets.makeBadge(activity, badgeText, badgeBg, badgeFg, dpPx))
                    card.addView(top)

                    card.addView(TextView(activity).apply {
                        text = p.previewText
                        textSize = 13.5f
                        setTextColor(palette.textPrimary)
                        setPadding(0, dpPx(5), 0, 0)
                    })
                    listContainer.addView(card)
                }
            }
        }

        sheet.addView(btnBar)
        sheet.addView(scroll)
        renderPosts()

        dlg.setContentView(sheet)
        val dm = activity.resources.displayMetrics
        dlg.window?.setLayout((dm.widthPixels * 0.92).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        dlg.show()
    }

    private fun showRgbAccentPickerDialog(
        activity: Activity,
        cfg: DxConfig,
        palette: MiuiPalette,
        dpPx: (Int) -> Int,
        onApplied: () -> Unit
    ) {
        val dlg = Dialog(activity)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dlg.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        var curColor = cfg.getDotLineCustomAccentRgb()
        var curR = Color.red(curColor)
        var curG = Color.green(curColor)
        var curB = Color.blue(curColor)
        var updatingFromSlider = false
        var updatingFromEdit = false

        val sheet = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = MiuiWidgets.roundedBg(palette.surface, dpPx(22).toFloat(), palette.divider, dpPx(1))
            setPadding(dpPx(18), dpPx(18), dpPx(18), dpPx(16))
        }
        sheet.addView(TextView(activity).apply {
            text = "自定义 RGB 强调色板"
            textSize = 17f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(palette.textPrimary)
        })
        sheet.addView(TextView(activity).apply {
            text = "拖动 R / G / B 滑块或输入十六进制色号（如 #2563EB），实时同步点线按钮与激活态"
            textSize = 11.5f
            setTextColor(palette.textSecondary)
            setPadding(0, dpPx(3), 0, dpPx(12))
        })

        val previewBox = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpPx(14), dpPx(12), dpPx(14), dpPx(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dpPx(12) }
        }
        val previewHexTv = TextView(activity).apply {
            textSize = 15.5f
            typeface = Typeface.MONOSPACE
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val previewRgbTv = TextView(activity).apply {
            textSize = 11.5f
            typeface = Typeface.MONOSPACE
        }
        previewBox.addView(previewHexTv)
        previewBox.addView(previewRgbTv)
        sheet.addView(previewBox)

        val hexRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpPx(12), dpPx(6), dpPx(12), dpPx(6))
            background = MiuiWidgets.roundedBg(palette.cardBg, dpPx(12).toFloat(), palette.divider, dpPx(1))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dpPx(10) }
        }
        hexRow.addView(TextView(activity).apply {
            text = "HEX 色号"
            textSize = 12.5f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(palette.textSecondary)
            setPadding(0, 0, dpPx(10), 0)
        })
        val hexEt = EditText(activity).apply {
            setText(MaterialMonetPalette.formatHex(curColor))
            hint = "#RRGGBB"
            textSize = 14.5f
            typeface = Typeface.MONOSPACE
            setTextColor(palette.textPrimary)
            setHintTextColor(palette.textSecondary)
            setSingleLine(true)
            background = null
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        hexRow.addView(hexEt)
        sheet.addView(hexRow)

        lateinit var rSeek: SeekBar
        lateinit var gSeek: SeekBar
        lateinit var bSeek: SeekBar
        lateinit var rValTv: TextView
        lateinit var gValTv: TextView
        lateinit var bValTv: TextView

        fun refreshPreview(updateHexField: Boolean) {
            curColor = Color.rgb(curR, curG, curB)
            val luma = (0.299f * curR + 0.587f * curG + 0.114f * curB) / 255f
            val fg = if (luma > 0.58f) 0xFF111318.toInt() else Color.WHITE
            previewBox.background = MiuiWidgets.roundedBg(curColor, dpPx(14).toFloat(), palette.divider, dpPx(1))
            previewHexTv.text = MaterialMonetPalette.formatHex(curColor)
            previewHexTv.setTextColor(fg)
            previewRgbTv.text = "RGB($curR, $curG, $curB)"
            previewRgbTv.setTextColor(fg)
            rValTv.text = curR.toString()
            gValTv.text = curG.toString()
            bValTv.text = curB.toString()
            if (updateHexField && !updatingFromEdit) {
                updatingFromSlider = true
                val hex = MaterialMonetPalette.formatHex(curColor)
                if (hexEt.text?.toString() != hex) {
                    hexEt.setText(hex)
                    hexEt.setSelection(hex.length)
                }
                updatingFromSlider = false
            }
        }

        fun makeChannelSlider(label: String, tint: Int, initVal: Int, onVal: (Int) -> Unit): Pair<SeekBar, TextView> {
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dpPx(3), 0, dpPx(3))
            }
            row.addView(TextView(activity).apply {
                text = label
                textSize = 13f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(tint)
                layoutParams = LinearLayout.LayoutParams(dpPx(22), ViewGroup.LayoutParams.WRAP_CONTENT)
            })
            val sb = SeekBar(activity).apply {
                max = 255
                progress = initVal
                progressTintList = ColorStateList.valueOf(tint)
                thumbTintList = ColorStateList.valueOf(tint)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                        if (fromUser) {
                            onVal(p)
                            refreshPreview(updateHexField = true)
                        }
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }
            val tv = TextView(activity).apply {
                text = initVal.toString()
                textSize = 12f
                typeface = Typeface.MONOSPACE
                gravity = Gravity.END
                setTextColor(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(dpPx(34), ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            row.addView(sb)
            row.addView(tv)
            sheet.addView(row)
            return sb to tv
        }

        val (rs, rt) = makeChannelSlider("R", 0xFFEF4444.toInt(), curR) { curR = it }
        val (gs, gt) = makeChannelSlider("G", 0xFF16A34A.toInt(), curG) { curG = it }
        val (bs, bt) = makeChannelSlider("B", 0xFF2563EB.toInt(), curB) { curB = it }
        rSeek = rs; rValTv = rt
        gSeek = gs; gValTv = gt
        bSeek = bs; bValTv = bt

        hexEt.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                if (updatingFromSlider) return
                val parsed = MaterialMonetPalette.parseHexColor(s?.toString()) ?: return
                updatingFromEdit = true
                curR = Color.red(parsed)
                curG = Color.green(parsed)
                curB = Color.blue(parsed)
                rSeek.progress = curR
                gSeek.progress = curG
                bSeek.progress = curB
                refreshPreview(updateHexField = false)
                updatingFromEdit = false
            }
        })

        sheet.addView(TextView(activity).apply {
            text = "精选快捷色板"
            textSize = 12f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(palette.textSecondary)
            setPadding(0, dpPx(10), 0, dpPx(6))
        })
        val swatches = listOf(
            0xFF0EA5E9.toInt(), 0xFF3B82F6.toInt(), 0xFF6366F1.toInt(), 0xFF8B5CF6.toInt(), 0xFFEC4899.toInt(), 0xFFF43F5E.toInt(),
            0xFFF97316.toInt(), 0xFFEAB308.toInt(), 0xFF22C55E.toInt(), 0xFF14B8A6.toInt(), 0xFF78716C.toInt(), 0xFF1E293B.toInt()
        )
        for (rowSw in swatches.chunked(6)) {
            val sRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dpPx(7) }
            }
            for (swColor in rowSw) {
                sRow.addView(View(activity).apply {
                    background = MiuiWidgets.roundedBg(swColor, dpPx(13).toFloat(), palette.divider, dpPx(1))
                    layoutParams = LinearLayout.LayoutParams(dpPx(34), dpPx(26)).apply {
                        marginStart = dpPx(4)
                        marginEnd = dpPx(4)
                    }
                    setOnClickListener {
                        curR = Color.red(swColor)
                        curG = Color.green(swColor)
                        curB = Color.blue(swColor)
                        rSeek.progress = curR
                        gSeek.progress = curG
                        bSeek.progress = curB
                        refreshPreview(updateHexField = true)
                    }
                })
            }
            sheet.addView(sRow)
        }

        refreshPreview(updateHexField = false)

        val btnBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dpPx(10), 0, 0)
        }
        btnBar.addView(MiuiWidgets.makeChip(activity, "取消", selected = false, palette = palette, dpPx = dpPx) {
            dlg.dismiss()
        })
        btnBar.addView(MiuiWidgets.makeChip(activity, "应用强调色", selected = true, palette = palette, dpPx = dpPx, solidPrimary = true) {
            cfg.setDotLineCustomAccentRgb(curColor)
            cfg.setDotLineAccent(DxConfig.ACCENT_CUSTOM_RGB)
            dlg.dismiss()
            Toast.makeText(activity, "已应用自定义强调色 ${MaterialMonetPalette.formatHex(curColor)}", Toast.LENGTH_SHORT).show()
            onApplied()
        })
        sheet.addView(btnBar)

        dlg.setContentView(sheet)
        val dm = activity.resources.displayMetrics
        dlg.window?.setLayout((dm.widthPixels * 0.90).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        dlg.show()
    }

    private fun showConfigShareDialog(
        activity: Activity,
        cfg: DxConfig,
        palette: MiuiPalette,
        dpPx: (Int) -> Int
    ) {
        val code = DxConfigShareCodec.exportCode(cfg)
        val count = DxConfigShareCodec.inspectCode(code).getOrDefault(0)

        val dlg = Dialog(activity)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dlg.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val sheet = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = MiuiWidgets.roundedBg(palette.surface, dpPx(22).toFloat(), palette.divider, dpPx(1))
            setPadding(dpPx(18), dpPx(18), dpPx(18), dpPx(16))
        }
        sheet.addView(TextView(activity).apply {
            text = "分享 DX 配置码"
            textSize = 17f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(palette.textPrimary)
        })
        sheet.addView(TextView(activity).apply {
            text = "已采用 DX2 紧凑二进制差分编码打包 $count 项个性化设置（共 ${code.length} 位，比旧版缩短 60–80%，兼容 DX1/DX2 导入，含 CRC16 校验，零隐私数据）"
            textSize = 11.5f
            setTextColor(palette.textSecondary)
            setPadding(0, dpPx(4), 0, dpPx(12))
        })

        val codeBox = TextView(activity).apply {
            text = code
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(palette.textPrimary)
            setTextIsSelectable(true)
            setPadding(dpPx(12), dpPx(12), dpPx(12), dpPx(12))
            background = MiuiWidgets.roundedBg(palette.cardBg, dpPx(13).toFloat(), palette.divider, dpPx(1))
            maxLines = 8
        }
        val codeScroll = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dpPx(12) }
            addView(codeBox)
        }
        sheet.addView(codeScroll)

        val btnRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        btnRow.addView(MiuiWidgets.makeChip(activity, "关闭", selected = false, palette = palette, dpPx = dpPx) {
            dlg.dismiss()
        })
        btnRow.addView(MiuiWidgets.makeChip(activity, "系统分享", selected = false, palette = palette, dpPx = dpPx) {
            try {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "DX 点线 UI 配置分享码")
                    putExtra(Intent.EXTRA_TEXT, code)
                }
                activity.startActivity(Intent.createChooser(shareIntent, "分享 DX 配置码"))
            } catch (t: Throwable) {
                Toast.makeText(activity, "拉起分享失败，请直接复制配置码", Toast.LENGTH_SHORT).show()
            }
        })
        btnRow.addView(MiuiWidgets.makeChip(activity, "复制配置码", selected = true, palette = palette, dpPx = dpPx, solidPrimary = true) {
            val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("DX Config", code))
            Toast.makeText(activity, "已复制 DX 配置码（${code.length} 字符）", Toast.LENGTH_SHORT).show()
            dlg.dismiss()
        })
        sheet.addView(btnRow)

        dlg.setContentView(sheet)
        val dm = activity.resources.displayMetrics
        dlg.window?.setLayout((dm.widthPixels * 0.90).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        dlg.show()
    }

    private fun showConfigImportDialog(
        activity: Activity,
        featureManager: FeatureManager,
        palette: MiuiPalette,
        dpPx: (Int) -> Int,
        onImported: () -> Unit
    ) {
        val dlg = Dialog(activity)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dlg.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val sheet = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = MiuiWidgets.roundedBg(palette.surface, dpPx(22).toFloat(), palette.divider, dpPx(1))
            setPadding(dpPx(18), dpPx(18), dpPx(18), dpPx(16))
        }
        sheet.addView(TextView(activity).apply {
            text = "导入 DX 配置码"
            textSize = 17f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(palette.textPrimary)
        })
        sheet.addView(TextView(activity).apply {
            text = "粘贴好友分享的 DX1-... 配置文本码（支持含换行/空格），校验通过后即时热生效"
            textSize = 11.5f
            setTextColor(palette.textSecondary)
            setPadding(0, dpPx(4), 0, dpPx(10))
        })

        val statusTv = TextView(activity).apply {
            text = "等待粘贴配置码…"
            textSize = 12f
            setTextColor(palette.textSecondary)
            setPadding(0, 0, 0, dpPx(8))
        }

        val inputEt = EditText(activity).apply {
            hint = "DX1-XXXX...-XXXX"
            textSize = 12.5f
            typeface = Typeface.MONOSPACE
            setTextColor(palette.textPrimary)
            setHintTextColor(palette.textSecondary)
            minLines = 3
            maxLines = 6
            gravity = Gravity.TOP or Gravity.START
            setPadding(dpPx(12), dpPx(10), dpPx(12), dpPx(10))
            background = MiuiWidgets.roundedBg(palette.cardBg, dpPx(13).toFloat(), palette.divider, dpPx(1))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dpPx(8) }
        }

        fun updatePreview(raw: String) {
            if (raw.isBlank()) {
                statusTv.text = "等待粘贴配置码…"
                statusTv.setTextColor(palette.textSecondary)
                return
            }
            val check = DxConfigShareCodec.inspectCode(raw)
            if (check.isSuccess) {
                statusTv.text = "✓ 校验通过：检测到 ${check.getOrDefault(0)} 项配置设置，点击导入立即生效"
                statusTv.setTextColor(palette.successText)
            } else {
                statusTv.text = "✗ ${check.exceptionOrNull()?.message ?: "配置码格式无效"}"
                statusTv.setTextColor(palette.warnText)
            }
        }

        inputEt.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                updatePreview(s?.toString().orEmpty())
            }
        })

        try {
            val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(activity)?.toString()?.trim()
            if (!clip.isNullOrEmpty() && clip.uppercase().startsWith("DX1-")) {
                inputEt.setText(clip)
                updatePreview(clip)
            }
        } catch (_: Throwable) {
        }

        sheet.addView(inputEt)
        sheet.addView(statusTv)

        val btnRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dpPx(6), 0, 0)
        }
        btnRow.addView(MiuiWidgets.makeChip(activity, "粘贴剪贴板", selected = false, palette = palette, dpPx = dpPx) {
            val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(activity)?.toString().orEmpty()
            if (clip.isBlank()) {
                Toast.makeText(activity, "剪贴板为空", Toast.LENGTH_SHORT).show()
            } else {
                inputEt.setText(clip)
                updatePreview(clip)
            }
        })
        btnRow.addView(MiuiWidgets.makeChip(activity, "取消", selected = false, palette = palette, dpPx = dpPx) {
            dlg.dismiss()
        })
        btnRow.addView(MiuiWidgets.makeChip(activity, "导入并生效", selected = true, palette = palette, dpPx = dpPx, solidPrimary = true) {
            val raw = inputEt.text?.toString().orEmpty()
            val cfg = featureManager.config
            val res = DxConfigShareCodec.importCode(raw, cfg)
            if (res.isFailure) {
                Toast.makeText(activity, res.exceptionOrNull()?.message ?: "导入失败", Toast.LENGTH_LONG).show()
                return@makeChip
            }

            GlobalBgFeature.registerLiveActivity(activity)
            for (k in DxConfig.ALL_FEATURE_KEYS) {
                try {
                    featureManager.toggleFeature(k, cfg.isFeatureEnabled(k))
                } catch (_: Throwable) {
                }
            }
            GlobalBgFeature.refreshAllLiveActivities(cfg)
            TabPurifyEngine.registerActivity(activity)
            TabPurifyEngine.refreshAllLiveActivities(cfg)
            MePersonalHubEngine.registerActivity(activity)
            MePersonalHubEngine.refreshAllLiveActivities(cfg, force = true)
            ChatInputEffectsEngine.onSettingsChanged()
            dlg.dismiss()
            Toast.makeText(activity, res.getOrThrow().summary, Toast.LENGTH_LONG).show()
            onImported()
        })
        sheet.addView(btnRow)

        dlg.setContentView(sheet)
        val dm = activity.resources.displayMetrics
        dlg.window?.setLayout((dm.widthPixels * 0.90).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        dlg.show()
    }
}
