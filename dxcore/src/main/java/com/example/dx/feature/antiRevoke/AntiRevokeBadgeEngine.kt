package com.example.dx.feature.antiRevoke

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.TextView
import com.example.dx.infra.DxLog
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.max

object AntiRevokeBadgeEngine {
    private const val TAG = "DxAntiRevokeBadge"
    private const val STORE_FILE = "dx_recalled_badges.json"
    private const val MAX_STORED = 400

    private const val TAG_KEY_OVERLAY = 0x5A585242
    private const val TAG_KEY_ORIG_PAD_BOT = 0x5A585250

    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var loaded = false
    @Volatile private var storeFileRef: File? = null

    private val recalledMsgIds = Collections.synchronizedSet(HashSet<Long>())
    private val recalledSvrIds = Collections.synchronizedSet(HashSet<Long>())
    private val recalledTalkerTimes = Collections.synchronizedSet(HashSet<String>())
    private val persistedList = ArrayList<RecallRecord>(64)

    private data class RecallRecord(
        val talker: String,
        val msgId: Long,
        val msgSvrId: Long,
        val createTime: Long,
        val capturedAt: Long
    )

    private data class BoundRowMeta(
        val msgId: Long,
        val msgSvrId: Long,
        val createTime: Long,
        val talker: String,
        val bubbleRef: WeakReference<View?>
    )

    private val liveBoundRows: MutableMap<ViewGroup, BoundRowMeta> =
        Collections.synchronizedMap(WeakHashMap())

    @Volatile private var convertViewField: Field? = null
    @Volatile private var avatarIvField: Field? = null
    @Volatile private var getMsgIdMethod: Method? = null
    @Volatile private var getSvrIdMethod: Method? = null
    @Volatile private var getCreateTimeMethod: Method? = null
    @Volatile private var getTalkerMethod: Method? = null

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            val dir = File(context.filesDir, "dx/state").apply { mkdirs() }
            val file = File(dir, STORE_FILE)
            storeFileRef = file
            if (file.isFile) {
                try {
                    val arr = JSONArray(file.readText(Charsets.UTF_8))
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val rec = RecallRecord(
                            talker = o.optString("t", ""),
                            msgId = o.optLong("id", 0L),
                            msgSvrId = o.optLong("svr", 0L),
                            createTime = o.optLong("ct", 0L),
                            capturedAt = o.optLong("at", 0L)
                        )
                        indexRecordLocked(rec)
                        persistedList.add(rec)
                    }
                } catch (t: Throwable) {
                    DxLog.w(TAG, "Failed reading recall badge store: ${t.message}")
                }
            }
            loaded = true
        }
    }

    private fun indexRecordLocked(rec: RecallRecord) {
        if (rec.msgId > 0L) recalledMsgIds.add(rec.msgId)
        if (rec.msgSvrId > 0L) recalledSvrIds.add(rec.msgSvrId)
        if (rec.talker.isNotBlank() && rec.createTime > 0L) {
            recalledTalkerTimes.add("${rec.talker}:${rec.createTime}")
        }
    }

    fun recordInterceptedRevoke(
        context: Context,
        talker: String,
        msgId: Long,
        msgSvrId: Long,
        createTime: Long
    ) {
        ensureLoaded(context)
        val rec = RecallRecord(
            talker = talker,
            msgId = msgId,
            msgSvrId = msgSvrId,
            createTime = createTime,
            capturedAt = System.currentTimeMillis()
        )
        synchronized(lock) {
            indexRecordLocked(rec)
            persistedList.add(rec)
            while (persistedList.size > MAX_STORED) {
                persistedList.removeAt(0)
            }
            persistLocked()
        }

        mainHandler.post {
            val snap = synchronized(liveBoundRows) { liveBoundRows.entries.toList() }
            for ((row, meta) in snap) {
                if (!row.isAttachedToWindow) continue
                if (isRecalled(meta.msgId, meta.msgSvrId, meta.createTime, meta.talker)) {
                    applyBadgeToRow(row, meta.bubbleRef.get())
                }
            }
        }
    }

    private fun persistLocked() {
        val file = storeFileRef ?: return
        try {
            val arr = JSONArray()
            for (r in persistedList) {
                arr.put(
                    JSONObject()
                        .put("t", r.talker)
                        .put("id", r.msgId)
                        .put("svr", r.msgSvrId)
                        .put("ct", r.createTime)
                        .put("at", r.capturedAt)
                )
            }
            val tmp = File(file.parentFile, "$STORE_FILE.tmp")
            tmp.writeText(arr.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(arr.toString(), Charsets.UTF_8)
                tmp.delete()
            }
        } catch (_: Throwable) {
        }
    }

    internal fun isRecalled(msgId: Long, msgSvrId: Long, createTime: Long, talker: String): Boolean {
        if (msgId > 0L && recalledMsgIds.contains(msgId)) return true
        if (msgSvrId > 0L && recalledSvrIds.contains(msgSvrId)) return true
        if (talker.isNotBlank() && createTime > 0L && recalledTalkerTimes.contains("$talker:$createTime")) return true
        return false
    }

    fun onRowBound(context: Context, holder: Any?, msg: Any?) {
        if (holder == null || msg == null) return
        ensureLoaded(context)
        try {
            val root = extractConvertView(holder) ?: return
            val msgId = readMsgId(msg)
            val msgSvrId = readMsgSvrId(msg)
            val createTime = readCreateTime(msg)
            val talker = readTalker(msg)

            val avatarView = extractAvatarView(holder)
            val bubbleView = findBubbleContentView(root, avatarView)
            liveBoundRows[root] = BoundRowMeta(msgId, msgSvrId, createTime, talker, WeakReference(bubbleView))

            if (isRecalled(msgId, msgSvrId, createTime, talker)) {
                applyBadgeToRow(root, bubbleView)
            } else {
                clearBadgeFromRow(root)
            }
        } catch (_: Throwable) {
        }
    }

    fun clearAllLiveBadges() {
        val snap = synchronized(liveBoundRows) { liveBoundRows.keys.toList() }
        for (row in snap) {
            clearBadgeFromRow(row)
        }
        liveBoundRows.clear()
    }

    private fun applyBadgeToRow(root: ViewGroup, bubbleView: View?) {
        val dp = root.resources.displayMetrics.density
        val extraBottomPx = (24f * dp + 0.5f).toInt()
        if (root.getTag(TAG_KEY_ORIG_PAD_BOT) == null) {
            root.setTag(TAG_KEY_ORIG_PAD_BOT, root.paddingBottom)
        }
        val origBot = (root.getTag(TAG_KEY_ORIG_PAD_BOT) as? Int) ?: root.paddingBottom
        val wantBot = origBot + extraBottomPx
        if (root.paddingBottom != wantBot) {
            root.setPadding(root.paddingLeft, root.paddingTop, root.paddingRight, wantBot)
        }

        val isDark = (root.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val existing = root.getTag(TAG_KEY_OVERLAY) as? DotLineRecallOverlayDrawable
        if (existing != null) {
            existing.update(bubbleView, isDark)
            root.invalidate()
            return
        }
        val overlay = DotLineRecallOverlayDrawable(root, bubbleView, isDark)
        root.setTag(TAG_KEY_OVERLAY, overlay)
        overlay.attach()
    }

    private fun clearBadgeFromRow(root: ViewGroup) {
        val existing = root.getTag(TAG_KEY_OVERLAY) as? DotLineRecallOverlayDrawable
        if (existing != null) {
            existing.detach()
            root.setTag(TAG_KEY_OVERLAY, null)
        }
        val origBot = root.getTag(TAG_KEY_ORIG_PAD_BOT) as? Int
        if (origBot != null) {
            if (root.paddingBottom != origBot) {
                root.setPadding(root.paddingLeft, root.paddingTop, root.paddingRight, origBot)
            }
            root.setTag(TAG_KEY_ORIG_PAD_BOT, null)
        }
    }

    private fun findBubbleContentView(root: ViewGroup, avatarView: View?): View? {
        val dp = root.resources.displayMetrics.density
        val minW = (32f * dp).toInt()
        val minH = (26f * dp).toInt()
        var best: View? = null
        var bestScore = -1

        fun walk(v: View, depth: Int) {
            if (depth > 6 || v.visibility != View.VISIBLE) return
            if (v === avatarView) return
            if (v is CheckBox) return
            val clsName = v.javaClass.name
            if (clsName.contains("Avatar") || clsName.contains("ChattingTime") || clsName.contains("MaskLayout")) return

            val w = v.width
            val h = v.height
            val isBubbleCandidate = (v.background != null || v is TextView || clsName.contains("MMNeat7extView") || clsName.contains("ChattingText")) &&
                w >= minW && h >= minH && w < (root.width * 0.88f).toInt().coerceAtLeast(minW + 1)

            if (isBubbleCandidate && v !== root) {
                var score = 0
                if (v.background != null) score += 40
                if (clsName.contains("Neat") || v is TextView) score += 25
                if (w in (40 * dp).toInt()..(root.width * 0.78f).toInt()) score += 20
                if (h in (28 * dp).toInt()..(420 * dp).toInt()) score += 15
                if (score > bestScore) {
                    bestScore = score
                    best = v
                }
            }
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    v.getChildAt(i)?.let { walk(it, depth + 1) }
                }
            }
        }
        walk(root, 0)
        return best
    }

    private fun extractConvertView(holder: Any): ViewGroup? {
        var f = convertViewField
        if (f == null || !f.declaringClass.isInstance(holder)) {
            f = findFieldByName(holder.javaClass, "convertView")
            if (f != null) convertViewField = f
        }
        return (f?.get(holder) as? ViewGroup)
    }

    private fun extractAvatarView(holder: Any): View? {
        var f = avatarIvField
        if (f == null || !f.declaringClass.isInstance(holder)) {
            f = findFieldByName(holder.javaClass, "avatarIV")
            if (f != null) avatarIvField = f
        }
        return f?.get(holder) as? View
    }

    private fun findFieldByName(startCls: Class<*>, name: String): Field? {
        var cur: Class<*>? = startCls
        while (cur != null && cur != Any::class.java) {
            try {
                return cur.getDeclaredField(name).apply { isAccessible = true }
            } catch (_: NoSuchFieldException) {
                cur = cur.superclass
            }
        }
        return null
    }

    private fun findNoArgMethod(startCls: Class<*>, name: String): Method? {
        var cur: Class<*>? = startCls
        while (cur != null && cur != Any::class.java) {
            try {
                return cur.getDeclaredMethod(name).apply { isAccessible = true }
            } catch (_: NoSuchMethodException) {
                cur = cur.superclass
            }
        }
        return null
    }

    private fun readMsgId(msg: Any): Long {
        var m = getMsgIdMethod
        if (m == null || !m.declaringClass.isInstance(msg)) {
            m = findNoArgMethod(msg.javaClass, "getMsgId")
            if (m != null) getMsgIdMethod = m
        }
        val byMethod = (try { m?.invoke(msg) } catch (_: Throwable) { null } as? Number)?.toLong()
        if (byMethod != null && byMethod > 0L) return byMethod
        return (try { findFieldByName(msg.javaClass, "field_msgId")?.get(msg) } catch (_: Throwable) { null } as? Number)?.toLong() ?: 0L
    }

    private fun readMsgSvrId(msg: Any): Long {
        var m = getSvrIdMethod
        if (m == null || !m.declaringClass.isInstance(msg)) {
            m = findNoArgMethod(msg.javaClass, "G0")
            if (m != null) getSvrIdMethod = m
        }
        val byMethod = (try { m?.invoke(msg) } catch (_: Throwable) { null } as? Number)?.toLong()
        if (byMethod != null && byMethod > 0L) return byMethod
        return (try { findFieldByName(msg.javaClass, "field_msgSvrId")?.get(msg) } catch (_: Throwable) { null } as? Number)?.toLong() ?: 0L
    }

    private fun readCreateTime(msg: Any): Long {
        var m = getCreateTimeMethod
        if (m == null || !m.declaringClass.isInstance(msg)) {
            m = findNoArgMethod(msg.javaClass, "getCreateTime")
            if (m != null) getCreateTimeMethod = m
        }
        val byMethod = (try { m?.invoke(msg) } catch (_: Throwable) { null } as? Number)?.toLong()
        if (byMethod != null && byMethod > 0L) return byMethod
        return (try { findFieldByName(msg.javaClass, "field_createTime")?.get(msg) } catch (_: Throwable) { null } as? Number)?.toLong() ?: 0L
    }

    private fun readTalker(msg: Any): String {
        var m = getTalkerMethod
        if (m == null || !m.declaringClass.isInstance(msg)) {
            m = findNoArgMethod(msg.javaClass, "O0")
            if (m != null) getTalkerMethod = m
        }
        val byMethod = try { m?.invoke(msg) as? String } catch (_: Throwable) { null }
        if (!byMethod.isNullOrBlank()) return byMethod
        return (try { findFieldByName(msg.javaClass, "field_talker")?.get(msg) as? String } catch (_: Throwable) { null }).orEmpty()
    }

    private class DotLineRecallOverlayDrawable(
        root: ViewGroup,
        bubble: View?,
        private var isDark: Boolean
    ) : Drawable() {
        private val rootRef = WeakReference(root)
        private var bubbleRef = WeakReference(bubble)
        private val dp = root.resources.displayMetrics.density
        private var attached = false

        private val rectBuf = Rect()
        private val frameRect = RectF()
        private val pillRect = RectF()
        private val arcRect = RectF()
        private val arrowPath = Path()

        private val frameStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(1f, 1.0f * dp)
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val pillFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val pillStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(1f, 0.85f * dp)
        }
        private val iconStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 1.25f * dp
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 10.2f * dp
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        private val layoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            syncBounds()
        }

        fun update(bubble: View?, dark: Boolean) {
            bubbleRef = WeakReference(bubble)
            isDark = dark
            syncBounds()
            invalidateSelf()
        }

        fun attach() {
            val root = rootRef.get() ?: return
            if (attached) return
            attached = true
            syncBounds()
            root.addOnLayoutChangeListener(layoutListener)
            try {
                root.overlay.add(this)
            } catch (_: Throwable) {
            }
        }

        fun detach() {
            if (!attached) return
            attached = false
            val root = rootRef.get() ?: return
            root.removeOnLayoutChangeListener(layoutListener)
            try {
                root.overlay.remove(this)
            } catch (_: Throwable) {
            }
        }

        private fun syncBounds() {
            val root = rootRef.get() ?: return
            if (root.width > 0 && root.height > 0) {
                setBounds(0, 0, root.width, root.height)
            }
        }

        override fun draw(canvas: Canvas) {
            val root = rootRef.get() ?: return
            if (root.width <= 0 || root.height <= 0) return
            syncBounds()

            val inkPrimary = if (isDark) 0xFFB8C2D4.toInt() else 0xFF475061.toInt()
            val pillFill = if (isDark) 0xCC1E222B.toInt() else 0xECF4F6FA.toInt()
            val pillStroke = if (isDark) 0x805A6478.toInt() else 0x99CBD3E0.toInt()

            var bubble = bubbleRef.get()?.takeIf { it.isShown && it.width > 0 && it.height > 0 }
            if (bubble == null) {
                val resolved = findBubbleContentView(root, null)
                if (resolved != null && resolved.isShown && resolved.width > 0 && resolved.height > 0) {
                    bubbleRef = WeakReference(resolved)
                    bubble = resolved
                }
            }
            val hasBubbleRect = if (bubble != null) {
                try {
                    rectBuf.set(0, 0, bubble.width, bubble.height)
                    root.offsetDescendantRectToMyCoords(bubble, rectBuf)
                    rectBuf.width() > 0 && rectBuf.height() > 0
                } catch (_: Throwable) {
                    false
                }
            } else {
                false
            }

            val pillLeft: Float
            val pillTop: Float
            if (hasBubbleRect) {
                pillLeft = rectBuf.left.toFloat()
                pillTop = (rectBuf.bottom + 4.0f * dp).coerceAtMost(root.height - 21f * dp)
            } else {
                pillLeft = 58f * dp
                pillTop = (root.height - 22f * dp).coerceAtLeast(4f * dp)
            }

            val caption = "已保留 · 对方已撤回"
            val textW = textPaint.measureText(caption)
            val iconSize = 10.5f * dp
            val pillH = 18.5f * dp
            val pillW = 7f * dp + iconSize + 4.5f * dp + textW + 8f * dp
            val clampedLeft = pillLeft.coerceIn(8f * dp, (root.width - pillW - 8f * dp).coerceAtLeast(8f * dp))
            val clampedTop = pillTop.coerceIn(2f * dp, (root.height - pillH - 2f * dp).coerceAtLeast(2f * dp))

            pillRect.set(clampedLeft, clampedTop, clampedLeft + pillW, clampedTop + pillH)
            pillFillPaint.color = pillFill
            pillStrokePaint.color = pillStroke
            canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, pillFillPaint)
            canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, pillStrokePaint)

            val icx = clampedLeft + 7f * dp + iconSize * 0.5f
            val icy = clampedTop + pillH * 0.5f
            val ir = iconSize * 0.42f
            arcRect.set(icx - ir, icy - ir, icx + ir, icy + ir)
            iconStrokePaint.color = inkPrimary
            canvas.drawArc(arcRect, -40f, 265f, false, iconStrokePaint)

            val ax = icx - ir * 0.72f
            val ay = icy - ir * 0.68f
            arrowPath.reset()
            arrowPath.moveTo(ax - 1.5f * dp, ay + 1.8f * dp)
            arrowPath.lineTo(ax, ay)
            arrowPath.lineTo(ax + 2.2f * dp, ay + 0.8f * dp)
            canvas.drawPath(arrowPath, iconStrokePaint)

            dotPaint.color = inkPrimary
            canvas.drawCircle(icx, icy, 1.15f * dp, dotPaint)

            textPaint.color = inkPrimary
            val fm = textPaint.fontMetrics
            val baseline = icy - (fm.ascent + fm.descent) * 0.5f
            canvas.drawText(caption, clampedLeft + 7f * dp + iconSize + 4.5f * dp, baseline, textPaint)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Android API")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
