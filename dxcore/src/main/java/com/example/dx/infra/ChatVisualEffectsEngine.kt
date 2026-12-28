package com.example.dx.infra

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.AnimationDrawable
import android.graphics.drawable.Drawable
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.example.dx.feature.globalBg.GlobalBgFeature
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import kotlin.math.PI
import kotlin.math.sin

object ChatVisualEffectsEngine {
    private const val TAG = "DxChatVisualFx"
    private const val OWNER_KEY = "infra_chat_visual_fx"
    private const val TAG_KEY_TYPING_WAVE = 0x5A585457
    private const val TAG_KEY_VOICE_WAVE = 0x5A585657

    @Volatile private var configRef: DxConfig? = null
    @Volatile private var hooksInstalled: Boolean = false
    @Volatile private var animPlayingField: Field? = null

    private fun currentBubbleSpeedScale(): Float =
        ((configRef?.getBubbleAnimSpeedPct() ?: 100) / 100f).coerceIn(0.4f, 2.5f)

    internal fun isTypingIndicatorText(text: CharSequence?): Boolean {
        if (text == null) return false
        val len = text.length
        if (len !in 3..22) return false
        val s = text.toString()
        return s.contains("正在输入") ||
            s.contains("正在讲话") ||
            s.contains("正在说话") ||
            s.contains("Typing", ignoreCase = true)
    }

    internal fun evalVoiceEqualizerBars(
        timeMs: Long,
        barCount: Int = 7,
        speedScale: Float = 1f
    ): FloatArray {
        val out = FloatArray(barCount)
        val t = (timeMs / 1000.0) * speedScale.coerceIn(0.4f, 2.5f).toDouble()
        for (i in 0 until barCount) {
            val phase = i * 0.85
            val wave1 = 0.5 + 0.5 * sin(t * 7.2 + phase)
            val wave2 = 0.5 + 0.5 * sin(t * 11.4 - phase * 1.3)

            val centerBoost = 1.0 - kotlin.math.abs(i - (barCount - 1) * 0.5) / (barCount * 0.72)
            val h = (0.20 + 0.80 * (0.62 * wave1 + 0.38 * wave2) * centerBoost).toFloat()
            out[i] = h.coerceIn(0.16f, 1.0f)
        }
        return out
    }

    internal fun evalTypingDotWave(
        timeMs: Long,
        dotIndex: Int,
        speedScale: Float = 1f
    ): Pair<Float, Float> {
        val scaledTime = timeMs * speedScale.coerceIn(0.4f, 2.5f).toDouble()
        val phase = (scaledTime / 160.0) - dotIndex * (2.0 * PI / 3.0)
        val s = sin(phase).toFloat()
        val offset = -s
        val alpha = 0.40f + 0.60f * ((s + 1f) * 0.5f)
        return offset to alpha.coerceIn(0.38f, 1.0f)
    }

    fun install(
        appContext: Context,
        classLoader: ClassLoader,
        config: DxConfig,
        hooker: DxHooker
    ) {
        configRef = config
        if (hooksInstalled) return
        hooksInstalled = true
        hooker.registerOwnerResetCallback(OWNER_KEY) { hooksInstalled = false }

        try {
            val setText = TextView::class.java.getDeclaredMethod(
                "setText",
                CharSequence::class.java,
                TextView.BufferType::class.java
            )
            setText.isAccessible = true
            hooker.hook(OWNER_KEY, "dx.chat-fx.typing-wave", setText) { chain ->
                val result = chain.proceed()
                try {
                    val cfg = configRef
                    if (cfg != null && cfg.isTypingWaveEnabled() && Looper.myLooper() === Looper.getMainLooper()) {
                        val tv = chain.thisObject as? TextView
                        val text = chain.args.getOrNull(0) as? CharSequence
                        if (tv != null) {
                            val isTyping = isTypingIndicatorText(text)
                            val existing = tv.getTag(TAG_KEY_TYPING_WAVE) as? TypingWaveOverlayDrawable
                            if (isTyping) {
                                if (existing == null) {
                                    val scheme = GlobalBgFeature.resolveMonetScheme(tv.context, cfg)
                                    val wave = TypingWaveOverlayDrawable(tv, scheme.primary)
                                    tv.setTag(TAG_KEY_TYPING_WAVE, wave)
                                    wave.start()
                                } else {
                                    existing.start()
                                }
                            } else if (existing != null) {
                                existing.stopAndDetach()
                                tv.setTag(TAG_KEY_TYPING_WAVE, null)
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
                result
            }
        } catch (t: Throwable) {
            DxLog.w(TAG, "TextView.setText typing wave hook skipped: ${t.message}")
        }

        try {
            val animCls = Class.forName("com.tencent.mm.ui.base.AnimImageView", false, classLoader)
            val onDraw = animCls.getDeclaredMethod("onDraw", Canvas::class.java)
            onDraw.isAccessible = true
            hooker.hook(OWNER_KEY, "dx.chat-fx.voice-wave", onDraw) { chain ->
                val result = chain.proceed()
                try {
                    val cfg = configRef
                    if (cfg != null && cfg.isVoiceWaveEnabled()) {
                        val v = chain.thisObject as? View
                        if (v != null && v.isShown && v.width > 0 && v.height > 0) {
                            val playing = isAnimImageViewPlaying(v)
                            val existing = v.getTag(TAG_KEY_VOICE_WAVE) as? VoiceEqualizerOverlayDrawable
                            if (playing) {
                                if (existing == null) {
                                    val host = (v.parent as? ViewGroup) ?: v
                                    val scheme = GlobalBgFeature.resolveMonetScheme(v.context, cfg)
                                    val eq = VoiceEqualizerOverlayDrawable(host, v, scheme.primary)
                                    v.setTag(TAG_KEY_VOICE_WAVE, eq)
                                    eq.start()
                                } else {
                                    existing.keepAlive()
                                }
                            } else if (existing != null) {
                                existing.stopAndDetach()
                                v.setTag(TAG_KEY_VOICE_WAVE, null)
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
                result
            }
            DxLog.i(TAG, "Voice waveform hook installed on AnimImageView#onDraw")
        } catch (t: Throwable) {
            DxLog.w(TAG, "AnimImageView voice waveform hook skipped: ${t.message}")
        }

        DxLog.i(TAG, "ChatVisualEffectsEngine installed")
    }

    private fun isAnimImageViewPlaying(view: View): Boolean {

        if (view is TextView) {
            for (d in view.compoundDrawables) {
                if (d is AnimationDrawable && d.isRunning) return true
            }
        }

        return try {
            var f = animPlayingField
            if (f == null || !f.declaringClass.isInstance(view)) {
                f = view.javaClass.declaredFields.firstOrNull {
                    it.type == Boolean::class.javaPrimitiveType
                }?.apply { isAccessible = true }
                animPlayingField = f
            }
            (f?.get(view) as? Boolean) == true
        } catch (_: Throwable) {
            false
        }
    }

    private class TypingWaveOverlayDrawable(
        tv: TextView,
        private val accentColor: Int
    ) : Drawable() {
        private val tvRef = WeakReference(tv)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accentColor
        }
        private var attached = false
        private var running = false
        private var lastTickMs = 0L
        private var phaseMs = 0.0
        private val ticker = Runnable { tick() }

        fun start() {
            val tv = tvRef.get() ?: return
            if (!attached) {
                attached = true
                setBounds(0, 0, tv.width, tv.height)
                try {
                    tv.overlay.add(this)
                } catch (_: Throwable) {
                }
            }
            if (!running) {
                running = true
                lastTickMs = SystemClock.uptimeMillis()
                tv.postOnAnimation(ticker)
            }
        }

        fun stopAndDetach() {
            running = false
            val tv = tvRef.get()
            tv?.removeCallbacks(ticker)
            if (attached) {
                attached = false
                try {
                    tv?.overlay?.remove(this)
                } catch (_: Throwable) {
                }
            }
        }

        private fun tick() {
            val tv = tvRef.get()
            if (!running || tv == null || !tv.isAttachedToWindow || !isTypingIndicatorText(tv.text)) {
                stopAndDetach()
                return
            }
            val now = SystemClock.uptimeMillis()
            val dt = (now - lastTickMs).coerceIn(0L, 64L)
            lastTickMs = now
            phaseMs += dt * currentBubbleSpeedScale().toDouble()
            setBounds(0, 0, tv.width, tv.height)
            invalidateSelf()
            tv.postOnAnimation(ticker)
        }

        override fun draw(canvas: Canvas) {
            val tv = tvRef.get() ?: return
            if (tv.width <= 0 || tv.height <= 0) return
            val dp = tv.resources.displayMetrics.density
            val textW = try {
                tv.paint.measureText(tv.text?.toString().orEmpty())
            } catch (_: Throwable) {
                0f
            }
            val startX = (tv.paddingLeft + textW + 8f * dp).coerceAtMost(tv.width - 28f * dp)
            val centerY = tv.height * 0.54f
            val animMs = phaseMs.toLong()
            val dotR = 2.6f * dp
            val spacing = 7.5f * dp
            val amp = 2.6f * dp

            for (i in 0 until 3) {
                val (offsetNorm, alpha) = evalTypingDotWave(animMs, i)
                paint.color = accentColor
                paint.alpha = (255 * alpha).toInt().coerceIn(0, 255)
                canvas.drawCircle(startX + i * spacing, centerY + offsetNorm * amp, dotR, paint)
            }
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
        @Deprecated("Deprecated in Android API")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private class VoiceEqualizerOverlayDrawable(
        host: View,
        animView: View,
        private val accentColor: Int
    ) : Drawable() {
        private val hostRef = WeakReference(host)
        private val animRef = WeakReference(animView)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accentColor
        }
        private val rect = RectF()
        private var attached = false
        private var running = false
        private var lastHeartbeatMs = SystemClock.uptimeMillis()
        private var lastTickMs = 0L
        private var phaseMs = 0.0
        private val ticker = Runnable { tick() }

        fun start() {
            val now = SystemClock.uptimeMillis()
            lastHeartbeatMs = now
            val host = hostRef.get() ?: return
            if (!attached) {
                attached = true
                setBounds(0, 0, host.width, host.height)
                try {
                    host.overlay.add(this)
                } catch (_: Throwable) {
                }
            }
            if (!running) {
                running = true
                lastTickMs = now
                host.postOnAnimation(ticker)
            }
        }

        fun keepAlive() {
            lastHeartbeatMs = SystemClock.uptimeMillis()
            if (!running) start()
        }

        fun stopAndDetach() {
            running = false
            val host = hostRef.get()
            host?.removeCallbacks(ticker)
            if (attached) {
                attached = false
                try {
                    host?.overlay?.remove(this)
                } catch (_: Throwable) {
                }
            }
        }

        private fun tick() {
            val host = hostRef.get()
            val av = animRef.get()
            val now = SystemClock.uptimeMillis()
            val stale = (now - lastHeartbeatMs) > 900L
            if (!running || host == null || av == null || !host.isAttachedToWindow || !av.isShown || stale) {
                stopAndDetach()
                return
            }
            val dt = (now - lastTickMs).coerceIn(0L, 64L)
            lastTickMs = now
            phaseMs += dt * currentBubbleSpeedScale().toDouble()
            setBounds(0, 0, host.width, host.height)
            invalidateSelf()
            host.postOnAnimation(ticker)
        }

        override fun draw(canvas: Canvas) {
            val host = hostRef.get() ?: return
            if (host.width <= 0 || host.height <= 0) return
            val dp = host.resources.displayMetrics.density
            val barCount = 7
            val bars = evalVoiceEqualizerBars(phaseMs.toLong(), barCount)
            val barW = 2.4f * dp
            val gap = 3.2f * dp
            val totalW = barCount * barW + (barCount - 1) * gap
            val maxBarH = (host.height * 0.44f).coerceIn(10f * dp, 18f * dp)

            val startX = ((host.width - totalW) * 0.5f).coerceAtLeast(8f * dp)
            val cy = host.height * 0.5f
            paint.color = accentColor
            paint.alpha = 205

            for (i in 0 until barCount) {
                val bh = (maxBarH * bars[i]).coerceAtLeast(3f * dp)
                val x = startX + i * (barW + gap)
                rect.set(x, cy - bh * 0.5f, x + barW, cy + bh * 0.5f)
                canvas.drawRoundRect(rect, barW * 0.5f, barW * 0.5f, paint)
            }
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
        @Deprecated("Deprecated in Android API")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
