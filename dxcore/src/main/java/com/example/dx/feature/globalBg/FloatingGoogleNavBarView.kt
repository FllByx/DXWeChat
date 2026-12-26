package com.example.dx.feature.globalBg

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.example.dx.infra.DxFontManager
import com.example.dx.ui.DotLineGlyph
import com.example.dx.ui.DotLineIcons
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

internal class FloatingGoogleNavBarView(
    context: Context,
    private val onTabClick: (Int) -> Unit,
    private val onPlusClick: () -> Unit,
    private val onScrubProgress: (Float) -> Unit = {},
    private val onScrubEnd: (Int) -> Unit = {}
) : View(context) {

    private val dp = resources.displayMetrics.density
    private val labels = arrayOf("微信", "通讯录", "发现", "我")

    private var selectedIndex = 0
    private var animatedPos = 0f
    private var tabAnimator: ValueAnimator? = null

    private var darkCardTheme = false
    private var isNight = false
    private var monetScheme: MaterialMonetScheme? = null

    private val unreadCounts = arrayOfNulls<String>(4)
    private val redDots = BooleanArray(4)

    private val dockRect = RectF()
    private val plusRect = RectF()
    private val orbRect = RectF()
    private val tmpRect = RectF()
    private val tmpPath = Path()

    private var pressedTab = -1
    private var pressedPlus = false
    private var scrubbingDock = false
    private var scrubPos = 0f
    private var showPlusButton = true
    private var plusPressScale = 1f
    private var plusPressAnim: ValueAnimator? = null
    private var lastAppliedTf: Typeface? = null
    private var tfInitialized = false
    private var liveScrollDriven = false
    private var leftHanded = false
    private var extraBottomInsetPx = 0
    private var diyOffsetYDp = 0
    private var diyHeightDp = 60
    private var diyScale = 1.0f
    private var diyWidthPct = 92
    private var downX = 0f
    private var downY = 0f
    private val screenLocBuf = IntArray(2)

    private fun animatePlusPressScale(target: Float) {
        plusPressAnim?.cancel()
        val start = plusPressScale
        if (abs(target - start) < 0.003f) {
            plusPressScale = target
            invalidate()
            return
        }
        plusPressAnim = ValueAnimator.ofFloat(start, target).apply {
            duration = if (target < start) 90L else 180L
            interpolator = if (target < start) {
                android.view.animation.DecelerateInterpolator(1.8f)
            } else {
                android.view.animation.PathInterpolator(0.22f, 1.35f, 0.36f, 1f)
            }
            addUpdateListener { a ->
                plusPressScale = a.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val dockFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val dockRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.1f * dp
    }
    private val plusFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val plusRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.1f * dp
    }
    private val orbGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val orbFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val orbRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.0f * dp
    }

    private val iconStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val iconFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 9.5f * dp
    }
    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFEA4335.toInt()
    }
    private val badgeRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * dp
    }
    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 9.5f * dp
    }

    init {
        isClickable = false
        isFocusable = false
        syncThemePaints()
    }

    fun updateTheme(night: Boolean, darkCard: Boolean, scheme: MaterialMonetScheme? = null) {
        if (isNight == night && darkCardTheme == darkCard && monetScheme == scheme) return
        isNight = night
        darkCardTheme = darkCard
        monetScheme = scheme
        syncThemePaints()
        rebuildShaders()
        invalidate()
    }

    fun setLiveScrollPosition(exactPos: Float, targetTab: Int) {
        val clampedPos = exactPos.coerceIn(0f, 3f)
        val clampedTab = targetTab.coerceIn(0, 3)
        liveScrollDriven = true
        if (tabAnimator != null) {
            tabAnimator?.cancel()
            tabAnimator = null
        }
        val posChanged = abs(animatedPos - clampedPos) > 0.0005f
        val tabChanged = selectedIndex != clampedTab
        if (posChanged || tabChanged) {
            animatedPos = clampedPos
            selectedIndex = clampedTab
            invalidate()
        }
    }

    fun setSelectedTab(index: Int, animate: Boolean = true) {
        val clamped = index.coerceIn(0, 3)
        if (liveScrollDriven) {
            if (selectedIndex != clamped) {
                selectedIndex = clamped
                invalidate()
            }
            return
        }
        if (clamped == selectedIndex) {
            if (tabAnimator == null && abs(animatedPos - clamped) > 0.001f) {
                animatedPos = clamped.toFloat()
                invalidate()
            }
            return
        }
        selectedIndex = clamped
        if (!animate || width <= 0 || visibility != VISIBLE || !isAttachedToWindow) {
            tabAnimator?.cancel()
            tabAnimator = null
            animatedPos = clamped.toFloat()
            invalidate()
            return
        }
        val start = animatedPos
        if (abs(start - clamped) < 0.001f) {
            animatedPos = clamped.toFloat()
            invalidate()
            return
        }
        tabAnimator?.cancel()
        tabAnimator = ValueAnimator.ofFloat(start, clamped.toFloat()).apply {
            duration = 220L
            interpolator = DecelerateInterpolator(2.0f)
            addUpdateListener { anim ->
                animatedPos = anim.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (tabAnimator === animation) {
                        tabAnimator = null
                    }
                }
            })
            start()
        }
    }

    fun updateBadge(index: Int, countText: String?, hasRedDot: Boolean) {
        if (index !in 0..3) return
        val normCount = countText?.trim()?.takeIf { it.isNotEmpty() }
        if (unreadCounts[index] != normCount || redDots[index] != hasRedDot) {
            unreadCounts[index] = normCount
            redDots[index] = hasRedDot
            invalidate()
        }
    }

    private fun syncThemePaints() {
        val s = if (darkCardTheme) monetScheme else null
        when {
            s != null -> {

                shadowPaint.color = if (s.isDark) 0x52000000 else 0x160F172A
                dockFillPaint.color = (0xEC shl 24) or (s.navDockSurface and 0x00FFFFFF)
                val rimCol = ((if (s.isDark) 0x88 else 0xA8) shl 24) or (s.outlineVariant and 0x00FFFFFF)
                dockRimPaint.color = rimCol
                plusRimPaint.color = rimCol
                badgeBgPaint.color = s.badgeBg
                badgeTextPaint.color = s.badgeText
                badgeRingPaint.color = s.navDockSurface
                orbFillPaint.shader = null
                orbFillPaint.color = s.primary
                orbRimPaint.color = Color.TRANSPARENT
            }
            darkCardTheme -> {
                shadowPaint.color = 0x48000000
                dockFillPaint.color = 0xFF1E1E1E.toInt()
                dockRimPaint.color = Color.TRANSPARENT
                plusRimPaint.color = Color.TRANSPARENT
                badgeBgPaint.color = 0xFFEA4335.toInt()
                badgeTextPaint.color = Color.WHITE
                badgeRingPaint.color = 0xFF1E1E1E.toInt()
                orbFillPaint.shader = null
                orbFillPaint.color = 0xFF4F8AFE.toInt()
                orbRimPaint.color = Color.TRANSPARENT
            }
            isNight -> {
                shadowPaint.color = 0x44000000
                dockFillPaint.color = 0xD81E1E1E.toInt()
                dockRimPaint.color = 0x26FFFFFF
                plusRimPaint.color = 0x26FFFFFF
                badgeBgPaint.color = 0xFFEA4335.toInt()
                badgeTextPaint.color = Color.WHITE
                badgeRingPaint.color = 0xFF1E1E1E.toInt()
                orbFillPaint.shader = null
                orbFillPaint.color = 0xFF4F8AFE.toInt()
                orbRimPaint.color = Color.TRANSPARENT
            }
            else -> {
                shadowPaint.color = 0x1C0F172A
                dockFillPaint.color = 0xCCF4F7FC.toInt()
                dockRimPaint.color = 0xD8FFFFFF.toInt()
                plusRimPaint.color = 0xD8FFFFFF.toInt()
                badgeBgPaint.color = 0xFFEA4335.toInt()
                badgeTextPaint.color = Color.WHITE
                badgeRingPaint.color = 0xFFF4F7FC.toInt()
                orbFillPaint.shader = null
                orbFillPaint.color = 0xFF4F8AFE.toInt()
                orbRimPaint.color = Color.TRANSPARENT
            }
        }
    }

    fun isScrubbing(): Boolean = scrubbingDock

    fun isPointInDockExclusionZone(rawX: Float, rawY: Float): Boolean {
        if (visibility != VISIBLE || width <= 0 || height <= 0 || alpha < 0.05f) return false
        getLocationOnScreen(screenLocBuf)
        val localTop = if (!dockRect.isEmpty) dockRect.top else 0f
        val exclusionTopScreenY = screenLocBuf[1] + localTop - 24f * dp
        return rawY >= exclusionTopScreenY
    }

    fun setShowPlusButton(show: Boolean) {
        if (showPlusButton == show) return
        showPlusButton = show
        if (width > 0 && height > 0) {
            updateLayoutRects(width, height)
            rebuildShaders()
        }
        invalidate()
    }

    fun setLeftHanded(left: Boolean) {
        if (leftHanded == left) return
        leftHanded = left
        if (width > 0 && height > 0) {
            updateLayoutRects(width, height)
            rebuildShaders()
        }
        invalidate()
    }

    fun setExtraBottomInsetPx(insetPx: Int) {
        val clamped = insetPx.coerceAtLeast(0)
        if (extraBottomInsetPx == clamped) return
        extraBottomInsetPx = clamped
        if (width > 0 && height > 0) {
            updateLayoutRects(width, height)
            rebuildShaders()
        }
        invalidate()
    }

    fun setDiyLayout(offsetYDp: Int, heightDp: Int, scalePct: Int, widthPct: Int) {
        val o = offsetYDp.coerceIn(-24, 64)
        val hDp = heightDp.coerceIn(38, 88)
        val sc = scalePct.coerceIn(65, 135) / 100f
        val wPct = widthPct.coerceIn(55, 100)
        if (diyOffsetYDp == o && diyHeightDp == hDp && abs(diyScale - sc) < 0.004f && diyWidthPct == wPct) return
        diyOffsetYDp = o
        diyHeightDp = hDp
        diyScale = sc
        diyWidthPct = wPct
        labelPaint.textSize = 9.5f * dp * diyScale
        badgeTextPaint.textSize = 9.5f * dp * diyScale
        if (width > 0 && height > 0) {
            updateLayoutRects(width, height)
            rebuildShaders()
        }
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        updateLayoutRects(w, h)
        rebuildShaders()
    }

    private fun updateLayoutRects(w: Int, h: Int) {
        val sideMargin = (w * ((100f - diyWidthPct) / 200f)).coerceAtLeast(6f * dp)
        val pillH = diyHeightDp * dp
        val bottomInset = (18f + diyOffsetYDp).coerceAtLeast(4f) * dp + extraBottomInsetPx
        val top = (h - bottomInset - pillH).coerceAtLeast(4f * dp)
        val bot = top + pillH

        val plusDiam = pillH
        val gap = 11f * dp
        if (!showPlusButton) {
            plusRect.setEmpty()
            dockRect.set(sideMargin, top, w - sideMargin, bot)
        } else if (leftHanded) {
            val plusLeft = sideMargin
            val plusRight = plusLeft + plusDiam
            plusRect.set(plusLeft, top, plusRight, bot)
            dockRect.set((plusRight + gap).coerceAtMost(w - sideMargin - pillH), top, w - sideMargin, bot)
        } else {
            val plusRight = w - sideMargin
            val plusLeft = plusRight - plusDiam
            plusRect.set(plusLeft, top, plusRight, bot)
            dockRect.set(sideMargin, top, (plusLeft - gap).coerceAtLeast(sideMargin + pillH), bot)
        }
    }

    private fun rebuildShaders() {
        if (width <= 0 || height <= 0) return
        val s = if (darkCardTheme) monetScheme else null

        scrimPaint.shader = null
        if (darkCardTheme) {

            plusFillPaint.shader = null
            plusFillPaint.color = s?.fabContainer ?: 0xFF343434.toInt()
        } else {
            plusFillPaint.shader = if (isNight) {
                LinearGradient(
                    0f, plusRect.top, 0f, plusRect.bottom,
                    0xD8343434.toInt(), 0xD8242424.toInt(), Shader.TileMode.CLAMP
                )
            } else {
                LinearGradient(
                    0f, plusRect.top, 0f, plusRect.bottom,
                    0xDCFFFFFF.toInt(), 0xC8EAF0FA.toInt(), Shader.TileMode.CLAMP
                )
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (dockRect.isEmpty) return

        val customTf = DxFontManager.currentTypeface()
        if (!tfInitialized || customTf !== lastAppliedTf) {
            tfInitialized = true
            lastAppliedTf = customTf
            labelPaint.typeface = customTf ?: Typeface.DEFAULT_BOLD
            badgeTextPaint.typeface = customTf ?: Typeface.DEFAULT_BOLD
        }

        if (darkCardTheme && scrimPaint.shader != null) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)
        }

        val dockR = dockRect.height() * 0.5f

        tmpRect.set(dockRect.left, dockRect.top + 2.0f * dp, dockRect.right, dockRect.bottom + 3.0f * dp)
        canvas.drawRoundRect(tmpRect, dockR, dockR, shadowPaint)
        canvas.drawRoundRect(dockRect, dockR, dockR, dockFillPaint)
        if (!darkCardTheme) {
            canvas.drawRoundRect(dockRect, dockR, dockR, dockRimPaint)
        }

        val innerPad = dockRect.height() * 0.10f
        val slotW = (dockRect.width() - innerPad * 2f) / 4f
        val orbH = dockRect.height() - innerPad * 2f
        val baseOrbW = min(slotW - 2f * dp, max(slotW * 0.90f, orbH * 1.15f))
        val nearestIdx = kotlin.math.round(animatedPos)
        val glideFrac = abs(animatedPos - nearestIdx).coerceIn(0f, 0.5f)
        val stretchFactor = 1f + 0.18f * kotlin.math.sin((glideFrac * 2f * Math.PI).toFloat()).coerceAtLeast(0f)
        val orbW = (baseOrbW * stretchFactor).coerceAtMost(slotW * 1.28f)
        val activeCenterX = dockRect.left + innerPad + slotW * (animatedPos + 0.5f)
        val minOrbLeft = dockRect.left + innerPad
        val maxOrbLeft = (dockRect.right - innerPad - orbW).coerceAtLeast(minOrbLeft)
        val orbLeft = (activeCenterX - orbW * 0.5f).coerceIn(minOrbLeft, maxOrbLeft)
        val orbTop = dockRect.top + innerPad
        orbRect.set(orbLeft, orbTop, orbLeft + orbW, orbTop + orbH)
        val orbR = orbH * 0.5f

        canvas.drawRoundRect(orbRect, orbR, orbR, orbFillPaint)

        val s = if (darkCardTheme) monetScheme else null
        val inactiveColor = when {
            s != null -> s.onSurfaceVariant
            darkCardTheme -> 0xFFB8BAC0.toInt()
            isNight -> 0xFFE2E8F0.toInt()
            else -> 0xFF1F2937.toInt()
        }
        val activeColor = s?.onPrimary ?: 0xFF111111.toInt()

        for (i in 0 until 4) {
            val cx = dockRect.left + innerPad + slotW * (i + 0.5f)
            val cy = dockRect.centerY()
            val t = (1f - abs(animatedPos - i)).coerceIn(0f, 1f)
            val pressScale = if (pressedTab == i) 0.90f else 1.0f
            val iconSize = (22f - 4f * t) * dp * diyScale
            val iconCy = cy - (6.2f * t) * dp * diyScale
            val blendedColor = blendArgb(inactiveColor, activeColor, t)

            canvas.save()
            canvas.scale(pressScale, pressScale, cx, cy)
            drawGoogleTabIcon(canvas, i, cx, iconCy, iconSize, blendedColor, active = t >= 0.5f)
            if (t > 0.25f) {
                val labelAlpha = (((t - 0.25f) / 0.75f) * Color.alpha(activeColor)).toInt().coerceIn(0, 255)
                labelPaint.color = (labelAlpha shl 24) or (activeColor and 0x00FFFFFF)
                val labelCy = cy + (13.6f - 2.6f * t) * dp * diyScale
                val labelY = DxFontManager.visualCenterBaseline(labelPaint, labelCy, labels[i])
                canvas.drawText(labels[i], cx, labelY, labelPaint)
            }
            drawTabBadge(canvas, i, cx, iconCy, t >= 0.5f)
            canvas.restore()
        }

        if (showPlusButton && !plusRect.isEmpty) {
            val pCx = plusRect.centerX()
            val pCy = plusRect.centerY()
            val pR = plusRect.width() * 0.5f
            val plusScale = plusPressScale

            canvas.save()
            canvas.scale(plusScale, plusScale, pCx, pCy)
            canvas.drawCircle(pCx, pCy + 2.2f * dp, pR, shadowPaint)
            canvas.drawCircle(pCx, pCy, pR, plusFillPaint)
            if (!darkCardTheme) {
                canvas.drawCircle(pCx, pCy, pR, plusRimPaint)
            }

            val plusIconColor = when {
                s != null -> s.onFabContainer
                darkCardTheme || isNight -> Color.WHITE
                else -> 0xFF111827.toInt()
            }
            DotLineIcons.draw(
                canvas, DotLineGlyph.PLUS, pCx, pCy, 25f * dp * diyScale, plusIconColor,
                iconStrokePaint, iconFillPaint, tmpPath, tmpRect, strokeScale = 1.05f
            )
            canvas.restore()
        }
    }

    private fun blendArgb(from: Int, to: Int, ratio: Float): Int {
        val t = ratio.coerceIn(0f, 1f)
        val a = (Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * t).toInt()
        val r = (Color.red(from) + (Color.red(to) - Color.red(from)) * t).toInt()
        val g = (Color.green(from) + (Color.green(to) - Color.green(from)) * t).toInt()
        val b = (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t).toInt()
        return Color.argb(a, r, g, b)
    }

    private fun drawGoogleTabIcon(
        canvas: Canvas,
        index: Int,
        cx: Float,
        cy: Float,
        size: Float,
        color: Int,
        active: Boolean
    ) {
        val glyph = when (index) {
            0 -> DotLineGlyph.CHAT
            1 -> DotLineGlyph.CONTACTS
            2 -> DotLineGlyph.DISCOVER
            else -> DotLineGlyph.ME
        }
        DotLineIcons.draw(
            canvas, glyph, cx, cy, size, color,
            iconStrokePaint, iconFillPaint, tmpPath, tmpRect,
            strokeScale = if (active) 1.08f else 0.98f
        )
    }

    private fun drawTabBadge(canvas: Canvas, index: Int, iconCx: Float, iconCy: Float, isActive: Boolean) {
        val count = unreadCounts[index]
        val hasDot = redDots[index]
        val s = if (darkCardTheme) monetScheme else null
        val activeRing = s?.primary ?: 0xFF4F8AFE.toInt()
        val inactiveRing = s?.navDockSurface ?: if (darkCardTheme) 0xFF1E1E1E.toInt() else 0xFFF4F7FC.toInt()
        if (count != null) {
            val bx = iconCx + 11.5f * dp
            val by = iconCy - 7.5f * dp
            val h = 15.5f * dp
            val textW = badgeTextPaint.measureText(count)
            val w = max(h, textW + 7.5f * dp)
            tmpRect.set(bx - w * 0.5f, by - h * 0.5f, bx + w * 0.5f, by + h * 0.5f)
            val r = h * 0.5f
            canvas.drawRoundRect(tmpRect, r, r, badgeBgPaint)
            badgeRingPaint.color = if (isActive) activeRing else inactiveRing
            canvas.drawRoundRect(tmpRect, r, r, badgeRingPaint)
            val textY = DxFontManager.visualCenterBaseline(badgeTextPaint, by, count)
            canvas.drawText(count, bx, textY, badgeTextPaint)
        } else if (hasDot) {
            val bx = iconCx + 10.5f * dp
            val by = iconCy - 8.5f * dp
            val r = 4.2f * dp
            canvas.drawCircle(bx, by, r, badgeBgPaint)
            badgeRingPaint.color = if (isActive) activeRing else inactiveRing
            canvas.drawCircle(bx, by, r, badgeRingPaint)
        }
    }

    private fun hitTestTab(x: Float, y: Float): Int {
        if (!dockRect.contains(x, y)) return -1
        val innerPad = 4f * dp
        val slotW = (dockRect.width() - innerPad * 2f) / 4f
        val idx = ((x - dockRect.left - innerPad) / slotW).toInt()
        return idx.coerceIn(0, 3)
    }

    private fun hitTestPlus(x: Float, y: Float): Boolean {
        if (!showPlusButton || plusRect.isEmpty) return false
        val dx = x - plusRect.centerX()
        val dy = y - plusRect.centerY()
        val r = plusRect.width() * 0.5f + 4f * dp
        return hypot(dx.toDouble(), dy.toDouble()) <= r
    }

    private fun computeScrubPosition(x: Float): Float {
        val innerPad = dockRect.height() * 0.10f
        val slotW = ((dockRect.width() - innerPad * 2f) / 4f).coerceAtLeast(1f)
        return ((x - dockRect.left - innerPad) / slotW - 0.5f).coerceIn(0f, 3f)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = x
                downY = y
                scrubbingDock = false
                val tab = hitTestTab(x, y)
                if (tab >= 0) {
                    pressedTab = tab
                    pressedPlus = false

                    parent?.requestDisallowInterceptTouchEvent(true)
                    invalidate()
                    return true
                }
                if (hitTestPlus(x, y)) {
                    pressedPlus = true
                    pressedTab = -1
                    parent?.requestDisallowInterceptTouchEvent(true)
                    animatePlusPressScale(0.88f)
                    return true
                }
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                if (pressedTab >= 0 || scrubbingDock) {
                    val dx = x - downX
                    val dy = y - downY
                    if (!scrubbingDock && abs(dx) > 10f * dp && abs(dx) >= abs(dy) * 1.1f) {
                        scrubbingDock = true
                        pressedTab = -1
                        tabAnimator?.cancel()
                        tabAnimator = null
                    }
                    if (scrubbingDock) {
                        scrubPos = computeScrubPosition(x)
                        animatedPos = scrubPos
                        selectedIndex = kotlin.math.round(scrubPos).toInt().coerceIn(0, 3)
                        invalidate()
                        onScrubProgress(scrubPos)
                        return true
                    }
                    if (hypot(dx.toDouble(), dy.toDouble()) > 20f * dp) {
                        pressedTab = -1
                        invalidate()
                    }
                    return true
                }
                if (pressedPlus) {
                    if (hypot((x - downX).toDouble(), (y - downY).toDouble()) > 18f * dp) {
                        pressedPlus = false
                        animatePlusPressScale(1f)
                    }
                    return true
                }
                return false
            }
            MotionEvent.ACTION_UP -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                if (scrubbingDock) {
                    val finalTab = kotlin.math.round(scrubPos).toInt().coerceIn(0, 3)
                    scrubbingDock = false
                    pressedTab = -1
                    setSelectedTab(finalTab, animate = true)
                    onScrubEnd(finalTab)
                    return true
                }
                val fireTab = if (pressedTab >= 0 && hitTestTab(x, y) == pressedTab) pressedTab else -1
                val firePlus = pressedPlus && hitTestPlus(x, y)
                val wasPlus = pressedPlus
                pressedTab = -1
                pressedPlus = false
                if (wasPlus) animatePlusPressScale(1f) else invalidate()
                if (fireTab >= 0) {
                    setSelectedTab(fireTab, animate = true)
                    onTabClick(fireTab)
                    return true
                }
                if (firePlus) {
                    onPlusClick()
                    return true
                }
                return false
            }
            MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                if (scrubbingDock) {
                    val finalTab = kotlin.math.round(scrubPos).toInt().coerceIn(0, 3)
                    scrubbingDock = false
                    setSelectedTab(finalTab, animate = true)
                    onScrubEnd(finalTab)
                    return true
                }
                if (pressedTab >= 0 || pressedPlus) {
                    val wasPlus = pressedPlus
                    pressedTab = -1
                    pressedPlus = false
                    if (wasPlus) animatePlusPressScale(1f) else invalidate()
                    return true
                }
                return false
            }
        }
        return super.onTouchEvent(event)
    }
}
