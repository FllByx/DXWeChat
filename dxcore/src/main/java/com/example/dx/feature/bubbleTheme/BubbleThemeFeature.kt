package com.example.dx.feature.bubbleTheme

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.NinePatchDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.provider.OpenableColumns
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import com.example.dx.anchor.ModuleAssetLoader
import com.example.dx.feature.BaseDxFeature
import com.example.dx.feature.FeatureContext
import com.example.dx.infra.DxLog
import com.example.dx.infra.FeatureState
import java.io.File
import java.io.FileOutputStream
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicInteger

class BubbleThemeFeature : BaseDxFeature() {
    override val key = "bubble_theme"
    override val displayName = "消息气泡美化"
    override val description = "替换聊天文本/引用/语音/通话消息气泡（默认内置透明 .9.png，支持 sdcard 自定义热替换）"

    companion object {
        private const val TAG = "BubbleTheme"
        private const val TAG_KEY_ORIG_BUBBLE = 0x5A584A42
        private const val TAG_KEY_APPLIED_SIDE = 0x5A584A53
        private const val TAG_KEY_RP_ALPHA = 0x5A585254
        private const val TAG_KEY_RP_PROTECTED = 0x5A585251
        private const val TAG_KEY_GLOBAL_BG_ORIG = 0x5A584247

        private const val RED_PACKET_TRANSPARENT_ALPHA = 0.78f

        private const val ASSET_DEFAULT_FROM = "bubbles/default_from.9.png"
        private const val ASSET_DEFAULT_TO = "bubbles/default_to.9.png"

        private val RED_PACKET_AND_TRANSFER_MSG_TYPES = setOf(
            419430449,
            436207665,
            452984881,
            469762097,
            486539313,
            503316529,
            520093745,
            536870961
        )

        private val PURE_TEXT_APPMSG_TYPES = setOf(
            822083633,
            1107296305,
            1090519089,
            1040187441,
            16777265
        )

        private val VOICE_ACTION_LABELS = setOf(
            "转文字", "语音转文字", "收起", "翻译", "转换中", "正在转换", "转文字中",
            "已转文字", "取消", "重试", "重新转换", "重转", "原音", "倍速",
            "1.5x", "2x", "2.0x", "1.5倍", "2倍", "展开", "停止", "播放", "暂停",
            "convert to text", "collapse", "retry", "cancel", "translating"
        )

        private val RED_PACKET_CARD_LABELS = setOf(
            "微信红包", "微信转账", "企业微信红包", "专属红包", "拜年红包",
            "微信群收款", "群收款", "wechat red packet", "wechat transfer"
        )

        private val SKIPPED_MSG_TYPES = setOf(
            3,
            37,
            40,
            42,
            43,
            47,
            48,
            62,
            66,
            10000,
            10002,
            268445456,
            285222674
        ) + RED_PACKET_AND_TRANSFER_MSG_TYPES

        private class RedPacketProtectedDrawable(
            val wrapped: Drawable
        ) : Drawable(), Drawable.Callback {
            fun attachCallback() {
                wrapped.callback = this
            }

            fun detachCallback() {
                if (wrapped.callback === this) {
                    wrapped.callback = null
                }
            }

            override fun draw(canvas: Canvas) {
                wrapped.bounds = bounds
                wrapped.draw(canvas)
            }

            override fun onBoundsChange(bounds: Rect) {
                super.onBoundsChange(bounds)
                wrapped.bounds = bounds
            }

            override fun isStateful(): Boolean = wrapped.isStateful

            override fun onStateChange(state: IntArray): Boolean {
                val changed = wrapped.setState(state)
                if (changed) invalidateSelf()
                return changed
            }

            override fun onLevelChange(level: Int): Boolean {
                val changed = wrapped.setLevel(level)
                if (changed) invalidateSelf()
                return changed
            }

            override fun getPadding(padding: Rect): Boolean = wrapped.getPadding(padding)
            override fun getIntrinsicWidth(): Int = wrapped.intrinsicWidth
            override fun getIntrinsicHeight(): Int = wrapped.intrinsicHeight
            override fun getMinimumWidth(): Int = wrapped.minimumWidth
            override fun getMinimumHeight(): Int = wrapped.minimumHeight
            override fun setAlpha(alpha: Int) {
                wrapped.alpha = alpha
            }

            override fun getAlpha(): Int = wrapped.alpha
            override fun setColorFilter(colorFilter: ColorFilter?) {
                wrapped.colorFilter = colorFilter
            }

            override fun jumpToCurrentState() {
                wrapped.jumpToCurrentState()
            }

            @Deprecated("Deprecated in Android API")
            override fun getOpacity(): Int = wrapped.opacity

            override fun invalidateDrawable(who: Drawable) {
                invalidateSelf()
            }

            override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
                scheduleSelf(what, `when`)
            }

            override fun unscheduleDrawable(who: Drawable, what: Runnable) {
                unscheduleSelf(what)
            }
        }

        private data class OrigBubbleState(
            val drawable: Drawable?,
            val padLeft: Int,
            val padTop: Int,
            val padRight: Int,
            val padBottom: Int
        )

        data class BubblePack(
            val fromBubble: NinePatchCodec.DecodedBubble,
            val toBubble: NinePatchCodec.DecodedBubble,
            val fromSource: String,
            val toSource: String
        ) {
            fun summary(): String = "接收: $fromSource | 发送: $toSource"
        }

        @Volatile
        var currentPack: BubblePack? = null
            private set

        @Volatile
        private var lastAssetLoader: ModuleAssetLoader? = null

        @Volatile
        private var lastDataDir: File? = null

        private val styledViews: MutableSet<View> =
            Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))

        private val styledRedPacketViews: MutableSet<View> =
            Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))

        private val styleLogCounter = AtomicInteger(0)
        private val missLogCounter = AtomicInteger(0)

        @Volatile private var getTypeMethod: Method? = null
        @Volatile private var fieldType: Field? = null
        @Volatile private var getIsSendMethod: Method? = null
        @Volatile private var fieldIsSend: Field? = null
        @Volatile private var fieldContent: Field? = null
        @Volatile private var getContentMethod: Method? = null
        @Volatile private var getMainContainerMethod: Method? = null
        @Volatile private var clickAreaField: Field? = null
        @Volatile private var convertViewField: Field? = null
        @Volatile private var neatTextMethod: Method? = null
        private val baseChromeFieldCache = java.util.concurrent.ConcurrentHashMap<String, java.util.Optional<Field>>()

        fun bubblesDir(baseDir: File?): File? = baseDir?.let { File(it, "bubbles") }

        fun presetsDir(baseDir: File?): File? = bubblesDir(baseDir)?.let { File(it, "presets") }

        fun importBubbleFromUri(
            ctx: Context,
            uri: Uri,
            isSend: Boolean,
            dataDir: File? = lastDataDir,
            assetLoader: ModuleAssetLoader? = lastAssetLoader
        ): Pair<Boolean, String> {
            val targetBase = dataDir ?: lastDataDir ?: FeatureState.resolveBaseDir(ctx)
            val dir = bubblesDir(targetBase) ?: return false to "气泡目录不可用"
            try {
                if (!dir.exists()) dir.mkdirs()
                val rawName = try {
                    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                } catch (_: Throwable) {
                    null
                } ?: uri.lastPathSegment?.substringAfterLast('/').orEmpty()
                val isNinePatchName = rawName.endsWith(".9.png", ignoreCase = true)
                val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return false to "无法读取所选图片"
                if (bytes.size < 32) return false to "所选图片文件无效"
                val decoded = NinePatchCodec.decodeBubbleBytes(bytes, mirrorHorizontally = false)
                    ?: return false to "图片解析失败，请选择有效的 .9.png 或 PNG/WebP 图片"

                val side = if (isSend) "to" else "from"
                val targetName = if (isNinePatchName || decoded.isRawNinePatch) "$side.9.png" else "$side.png"

                for (old in listOf(
                    "$side.9.png", "$side.png", "bubble_$side.9.png", "bubble_$side.png",
                    "default.9.png", "default.png", "bubble.9.png", "bubble.png"
                )) {
                    if (old != targetName) {
                        try { File(dir, old).delete() } catch (_: Throwable) {}
                    }
                }
                val outFile = File(dir, targetName)
                FileOutputStream(outFile).use { it.write(bytes) }
                reloadBubblePack(assetLoader ?: lastAssetLoader, targetBase)
                val sideLabel = if (isSend) "发送气泡" else "接收气泡"
                val kindLabel = if (decoded.isRawNinePatch) ".9.png" else "PNG"
                return true to "已导入$sideLabel（${decoded.bitmap.width}×${decoded.bitmap.height} $kindLabel）"
            } catch (t: Throwable) {
                DxLog.e(TAG, "Import bubble failed: ${t.message}", t)
                return false to "导入气泡失败：${t.message}"
            }
        }

        fun listBubblePresets(dataDir: File? = lastDataDir): List<String> {
            val pDir = presetsDir(dataDir ?: lastDataDir) ?: return emptyList()
            if (!pDir.isDirectory) return emptyList()
            return pDir.listFiles()
                ?.filter { it.isDirectory && (it.listFiles()?.isNotEmpty() == true) }
                ?.map { it.name }
                ?.sorted()
                ?: emptyList()
        }

        fun saveCurrentBubblePreset(name: String, dataDir: File? = lastDataDir): Pair<Boolean, String> {
            val clean = name.trim().replace(Regex("[^\\p{L}\\p{N}_\\- ]"), "_").take(28)
            if (clean.isBlank()) return false to "预设名称不能为空"
            val base = dataDir ?: lastDataDir ?: return false to "数据目录未初始化"
            val dir = bubblesDir(base) ?: return false to "气泡目录不可用"
            val pDir = File(presetsDir(base) ?: return false to "预设目录不可用", clean)
            return try {
                if (!pDir.exists()) pDir.mkdirs()
                pDir.listFiles()?.forEach { it.delete() }
                var copied = 0
                for (fn in listOf("from.9.png", "from.png", "to.9.png", "to.png", "default.9.png", "default.png")) {
                    val src = File(dir, fn)
                    if (src.isFile && src.length() > 32L) {
                        src.copyTo(File(pDir, fn), overwrite = true)
                        copied++
                    }
                }
                if (copied == 0) {

                    lastAssetLoader?.readAssetBytes(ASSET_DEFAULT_FROM)?.let {
                        File(pDir, "from.9.png").writeBytes(it)
                        copied++
                    }
                    lastAssetLoader?.readAssetBytes(ASSET_DEFAULT_TO)?.let {
                        File(pDir, "to.9.png").writeBytes(it)
                        copied++
                    }
                }
                if (copied > 0) true to "已保存气泡预设：$clean" else false to "当前没有可保存的气泡文件"
            } catch (t: Throwable) {
                false to "保存气泡预设失败：${t.message}"
            }
        }

        fun applyBubblePreset(
            name: String,
            dataDir: File? = lastDataDir,
            assetLoader: ModuleAssetLoader? = lastAssetLoader
        ): Pair<Boolean, String> {
            val base = dataDir ?: lastDataDir ?: return false to "数据目录未初始化"
            val dir = bubblesDir(base) ?: return false to "气泡目录不可用"
            val pDir = File(presetsDir(base) ?: return false to "预设目录不可用", name)
            if (!pDir.isDirectory) return false to "未找到气泡预设：$name"
            return try {
                if (!dir.exists()) dir.mkdirs()
                clearCustomBubbleFiles(dir)
                pDir.listFiles()?.forEach { f ->
                    if (f.isFile && f.length() > 32L) {
                        f.copyTo(File(dir, f.name), overwrite = true)
                    }
                }
                val reloaded = reloadBubblePack(assetLoader ?: lastAssetLoader, base)
                if (reloaded != null) true to "已切换气泡预设：$name" else false to "加载气泡预设失败"
            } catch (t: Throwable) {
                false to "切换气泡预设失败：${t.message}"
            }
        }

        fun deleteBubblePreset(name: String, dataDir: File? = lastDataDir): Boolean {
            val pDir = File(presetsDir(dataDir ?: lastDataDir) ?: return false, name)
            return try {
                pDir.deleteRecursively()
            } catch (_: Throwable) {
                false
            }
        }

        fun resetToDefaultBubbles(
            dataDir: File? = lastDataDir,
            assetLoader: ModuleAssetLoader? = lastAssetLoader
        ): BubblePack? {
            val base = dataDir ?: lastDataDir
            bubblesDir(base)?.let { clearCustomBubbleFiles(it) }
            return reloadBubblePack(assetLoader ?: lastAssetLoader, base)
        }

        private fun clearCustomBubbleFiles(dir: File) {
            for (fn in listOf(
                "from.9.png", "from.png", "bubble_from.9.png", "bubble_from.png",
                "to.9.png", "to.png", "bubble_to.9.png", "bubble_to.png",
                "default.9.png", "default.png", "bubble.9.png", "bubble.png"
            )) {
                try { File(dir, fn).delete() } catch (_: Throwable) {}
            }
        }

        fun reloadBubblePack(
            assetLoader: ModuleAssetLoader? = lastAssetLoader,
            dataDir: File? = lastDataDir
        ): BubblePack? {
            if (assetLoader != null) lastAssetLoader = assetLoader
            if (dataDir != null) lastDataDir = dataDir

            val dir = bubblesDir(lastDataDir)
            if (dir != null && !dir.exists()) {
                try {
                    dir.mkdirs()
                } catch (_: Throwable) {
                }
            }

            val customFromFile = findFirstExisting(dir, listOf("from.9.png", "from.png", "bubble_from.9.png", "bubble_from.png"))
            val customToFile = findFirstExisting(dir, listOf("to.9.png", "to.png", "bubble_to.9.png", "bubble_to.png"))
            val customSharedFile = findFirstExisting(dir, listOf("default.9.png", "default.png", "bubble.9.png", "bubble.png"))

            val (fromDecoded, fromSrc) = when {
                customFromFile != null -> {
                    NinePatchCodec.decodeBubbleBytes(customFromFile.readBytes(), mirrorHorizontally = false) to "自定义(${customFromFile.name})"
                }
                customToFile != null -> {
                    NinePatchCodec.decodeBubbleBytes(customToFile.readBytes(), mirrorHorizontally = true) to "自定义镜像(${customToFile.name})"
                }
                customSharedFile != null -> {
                    NinePatchCodec.decodeBubbleBytes(customSharedFile.readBytes(), mirrorHorizontally = false) to "自定义(${customSharedFile.name})"
                }
                else -> {
                    val bytes = lastAssetLoader?.readAssetBytes(ASSET_DEFAULT_FROM)
                    val decoded = bytes?.let { NinePatchCodec.decodeBubbleBytes(it, mirrorHorizontally = false) }
                    decoded to "内置默认(.9.png)"
                }
            }

            val (toDecoded, toSrc) = when {
                customToFile != null -> {
                    NinePatchCodec.decodeBubbleBytes(customToFile.readBytes(), mirrorHorizontally = false) to "自定义(${customToFile.name})"
                }
                customFromFile != null -> {
                    NinePatchCodec.decodeBubbleBytes(customFromFile.readBytes(), mirrorHorizontally = true) to "自定义镜像(${customFromFile.name})"
                }
                customSharedFile != null -> {
                    NinePatchCodec.decodeBubbleBytes(customSharedFile.readBytes(), mirrorHorizontally = true) to "自定义镜像(${customSharedFile.name})"
                }
                else -> {
                    val bytes = lastAssetLoader?.readAssetBytes(ASSET_DEFAULT_TO)
                        ?: lastAssetLoader?.readAssetBytes(ASSET_DEFAULT_FROM)
                    val decoded = bytes?.let { NinePatchCodec.decodeBubbleBytes(it, mirrorHorizontally = true) }
                    decoded to "内置默认(.9.png)"
                }
            }

            if (fromDecoded == null || toDecoded == null) {
                DxLog.w(TAG, "Bubble pack unavailable (from=$fromSrc, to=$toSrc; APK may have been uninstalled or updated)")
                return currentPack
            }

            val pack = BubblePack(fromDecoded, toDecoded, fromSrc, toSrc)
            currentPack = pack
            DxLog.i(
                TAG,
                "Loaded bubble pack: ${pack.summary()} | from=${fromDecoded.bitmap.width}x${fromDecoded.bitmap.height} " +
                    "pad=${fromDecoded.padding} dpi=${fromDecoded.sourceDensityDpi} transparent=${fromDecoded.isFullyTransparent}"
            )
            refreshLiveStyledViews(pack)
            return pack
        }

        private fun refreshLiveStyledViews(pack: BubblePack) {
            val snapshot = synchronized(styledViews) { styledViews.toList() }
            if (snapshot.isEmpty()) return
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                for (v in snapshot) {
                    try {
                        if (!v.isAttachedToWindow) continue
                        val side = (v.getTag(TAG_KEY_APPLIED_SIDE) as? Int) ?: continue
                        val bubble = if (side == 2) pack.toBubble else pack.fromBubble
                        v.background = bubble.newDrawable(v.resources)
                        v.invalidate()
                    } catch (_: Throwable) {
                    }
                }
            }
        }

        fun refreshRedPacketCardStyle(transparent: Boolean) {
            val snapshot = synchronized(styledRedPacketViews) { styledRedPacketViews.toList() }
            if (snapshot.isEmpty()) return
            val targetAlpha = if (transparent) RED_PACKET_TRANSPARENT_ALPHA else 1f
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                for (v in snapshot) {
                    try {
                        if (!v.isAttachedToWindow) continue
                        if (v.getTag(TAG_KEY_RP_ALPHA) == true && v.alpha != targetAlpha) {
                            v.alpha = targetAlpha
                            v.invalidate()
                        }
                    } catch (_: Throwable) {
                    }
                }
            }
        }

        private fun findFirstExisting(dir: File?, names: List<String>): File? {
            if (dir == null || !dir.isDirectory) return null
            for (n in names) {
                val f = File(dir, n)
                if (f.isFile && f.length() > 32L) return f
            }
            return null
        }

        internal fun shouldSkipMsgType(msgType: Int): Boolean = msgType in SKIPPED_MSG_TYPES

        internal fun isRedPacketOrTransferMsgType(msgType: Int): Boolean =
            msgType in RED_PACKET_AND_TRANSFER_MSG_TYPES

        internal fun isRedPacketOrTransferContent(content: String?): Boolean {
            if (content.isNullOrBlank()) return false
            return content.contains("<wcpayinfo>", ignoreCase = true) ||
                content.contains("wxpay://c2cbizmessagehandler", ignoreCase = true) ||
                content.contains("<paysubtype>", ignoreCase = true) ||
                content.contains("<feedesc>", ignoreCase = true) ||
                content.contains("<c2cmsg>", ignoreCase = true) ||
                content.contains("<sendertitle>", ignoreCase = true) ||
                content.contains("<receivertitle>", ignoreCase = true) ||
                content.contains("<type>2000</type>", ignoreCase = true) ||
                content.contains("<type>2001</type>", ignoreCase = true) ||
                content.contains("<type>2002</type>", ignoreCase = true) ||
                content.contains("<type>2003</type>", ignoreCase = true)
        }

        internal fun isVoiceActionLabel(raw: String?): Boolean {
            val s = raw?.trim()?.lowercase() ?: return false
            if (s.isEmpty()) return false
            if (s in VOICE_ACTION_LABELS) return true
            if (s.length <= 6 && (s.startsWith("转文字") || s.startsWith("收起") || s.endsWith("倍速"))) {
                return true
            }
            return false
        }
    }

    override fun installHooks(ctx: FeatureContext): Int {
        lastAssetLoader = ctx.assetLoader
        lastDataDir = ctx.dataDir
        if (currentPack == null) {
            reloadBubblePack(ctx.assetLoader, ctx.dataDir)
        }
        var hooks = 0
        ctx.anchor("bubble-theme.bind-post")?.executable?.let { exec ->
            ctx.hooker.hook(key, "dx.bubble-theme.bind-post", exec) { chain ->
                val result = chain.proceed()
                val holder = chain.args.getOrNull(0)
                val msg = chain.args.getOrNull(3)
                applyBubbleToHolder(ctx, holder, msg)
                result
            }
            hooks++
        }

        ctx.anchor("avatar-time.bind-avatar")?.executable?.let { exec ->
            ctx.hooker.hook(key, "dx.bubble-theme.bind-avatar", exec) { chain ->
                val result = chain.proceed()
                val holder = chain.args.getOrNull(0)
                val msg = chain.args.getOrNull(3)
                applyBubbleToHolder(ctx, holder, msg)
                result
            }
            hooks++
        }
        return hooks
    }

    override fun revert(ctx: FeatureContext) {
        super.revert(ctx)
        val snapshot = synchronized(styledViews) { styledViews.toList() }
        for (v in snapshot) {
            restoreBubble(v)
        }
        styledViews.clear()

        val rpSnapshot = synchronized(styledRedPacketViews) { styledRedPacketViews.toList() }
        for (v in rpSnapshot) {
            restoreRedPacketView(v)
        }
        styledRedPacketViews.clear()
    }

    private fun applyBubbleToHolder(ctx: FeatureContext, holder: Any?, msg: Any?) {
        if (holder == null || msg == null) return

        val msgType = readMsgType(msg)
        if (msgType < 0) return
        val convertView = readConvertView(holder)

        if (isRedPacketOrTransferMsg(msg, msgType, holder, convertView)) {
            restoreStaleBubblesInSubtree(convertView, emptySet())
            applyRedPacketCardStyle(ctx, holder, convertView)
            return
        }

        restoreRedPacketStyleInSubtree(convertView)

        if (shouldSkipMsgType(msgType)) {
            restoreStaleBubblesInSubtree(convertView, emptySet())
            return
        }

        val pack = currentPack ?: reloadBubblePack(ctx.assetLoader, ctx.dataDir) ?: return
        val isSend = readIsSend(msg) == 1
        val bubble = if (isSend) pack.toBubble else pack.fromBubble
        val sideTag = if (isSend) 2 else 1

        val targets = collectBubbleViews(holder, msgType, convertView)

        restoreStaleBubblesInSubtree(convertView, targets.toSet())

        if (targets.isEmpty()) {
            if (isPureTextOrQuoteMsgType(msgType) && missLogCounter.getAndIncrement() < 6) {
                val mv = invokeMainContainer(holder)
                DxLog.w(
                    TAG,
                    "No bubble target found for type=$msgType isSend=$isSend holder=${holder.javaClass.name} " +
                        "mainView=${mv?.javaClass?.name} mainBg=${mv?.background?.javaClass?.simpleName}"
                )
            }
            return
        }

        for (view in targets) {
            applyBubbleToView(view, bubble, sideTag, msgType, isSend, holder)
        }
    }

    private fun isRedPacketOrTransferMsg(msg: Any, msgType: Int, holder: Any, convertView: View?): Boolean {
        if (isRedPacketOrTransferMsgType(msgType)) return true
        val hn = holder.javaClass.name
        if (hn.contains("LuckyMoney", ignoreCase = true) ||
            hn.contains("Remittance", ignoreCase = true) ||
            hn.contains("AppMsgC2C", ignoreCase = true)
        ) {
            return true
        }

        if ((msgType and 0xFF) == 49 && msgType !in PURE_TEXT_APPMSG_TYPES) {
            val content = readMsgContent(msg)
            if (isRedPacketOrTransferContent(content)) return true
            val cardProbe = readClickArea(holder) ?: invokeMainContainer(holder) ?: convertView
            if (cardProbe is ViewGroup && containsRedPacketFooterLabel(cardProbe, 0)) {
                return true
            }
        }
        return false
    }

    private fun containsRedPacketFooterLabel(root: ViewGroup, depth: Int): Boolean {
        if (depth > 4) return false
        for (i in 0 until root.childCount) {
            val c = root.getChildAt(i) ?: continue
            if (c.visibility != View.VISIBLE) continue
            if (c is TextView && c !is CompoundButton) {
                val txt = c.text?.toString()?.trim()?.lowercase()
                if (!txt.isNullOrEmpty() && txt in RED_PACKET_CARD_LABELS) {
                    return true
                }
            } else if (c is ViewGroup && containsRedPacketFooterLabel(c, depth + 1)) {
                return true
            }
        }
        return false
    }

    private fun applyRedPacketCardStyle(ctx: FeatureContext, holder: Any, convertView: View?) {
        val cardRoot = findRedPacketCardContainer(holder, convertView) ?: return
        val transparent = ctx.config.isRedPacketTransparentEnabled()
        val targetAlpha = if (transparent) RED_PACKET_TRANSPARENT_ALPHA else 1f

        if (convertView is ViewGroup) {
            clearStaleRedPacketAlphaExcept(convertView, cardRoot, 0)
        }

        if (cardRoot.alpha != targetAlpha) {
            cardRoot.alpha = targetAlpha
        }
        cardRoot.setTag(TAG_KEY_RP_ALPHA, true)
        styledRedPacketViews.add(cardRoot)

        protectRedPacketSubtreeBackgrounds(cardRoot, depth = 0)

        val cardRef = WeakReference(cardRoot)
        cardRoot.post {
            val v = cardRef.get() ?: return@post
            if (!v.isAttachedToWindow) return@post
            if (v.getTag(TAG_KEY_RP_ALPHA) != true) return@post
            val wantAlpha = if (ctx.config.isRedPacketTransparentEnabled()) RED_PACKET_TRANSPARENT_ALPHA else 1f
            if (v.alpha != wantAlpha) {
                v.alpha = wantAlpha
            }
            protectRedPacketSubtreeBackgrounds(v, depth = 0)
        }
    }

    private fun findRedPacketCardContainer(holder: Any, convertView: View?): View? {
        val clickArea = readClickArea(holder)
        if (clickArea != null && clickArea !== convertView && clickArea.visibility == View.VISIBLE) {
            return clickArea
        }
        val mainView = invokeMainContainer(holder)
        if (mainView != null && mainView !== convertView && mainView.visibility == View.VISIBLE) {
            return mainView
        }
        if (convertView is ViewGroup) {
            val excluded = collectBaseHolderChromeViews(holder, convertView)
            return findLargestCardContainer(convertView, excluded, 0)
        }
        return null
    }

    private fun findLargestCardContainer(root: ViewGroup, excluded: Set<View>, depth: Int): View? {
        if (depth > 4) return null
        var best: View? = null
        var bestScore = -1
        for (i in 0 until root.childCount) {
            val c = root.getChildAt(i) ?: continue
            if (c.visibility != View.VISIBLE || c in excluded || isNonBubbleView(c, allowAnimImageView = false)) continue
            if (c is ViewGroup) {
                var score = 0
                if (c.background != null) score += 50
                if (containsRedPacketFooterLabel(c, 0)) score += 60
                if (score > bestScore && score >= 50) {
                    bestScore = score
                    best = c
                }
                if (bestScore < 100) {
                    val nested = findLargestCardContainer(c, excluded, depth + 1)
                    if (nested != null && best == null) {
                        best = nested
                    }
                }
            }
        }
        return best
    }

    private fun protectRedPacketSubtreeBackgrounds(v: View, depth: Int) {
        if (depth > 3 || v.visibility != View.VISIBLE) return
        if (v is ViewGroup || depth == 0) {
            protectRedPacketBackground(v)
        }
        if (v is ViewGroup && depth < 3) {
            for (i in 0 until v.childCount) {
                val c = v.getChildAt(i) ?: continue
                if (c is ViewGroup) {
                    protectRedPacketSubtreeBackgrounds(c, depth + 1)
                }
            }
        }
    }

    private fun protectRedPacketBackground(v: View) {
        val bg = v.background ?: return
        if (bg is RedPacketProtectedDrawable) return

        val sourceBg: Drawable = if (bg.javaClass.simpleName == "TransparentSentinelDrawable") {
            val rescued = v.getTag(TAG_KEY_GLOBAL_BG_ORIG) as? Drawable
            if (rescued != null && rescued !is RedPacketProtectedDrawable &&
                rescued.javaClass.simpleName != "TransparentSentinelDrawable"
            ) {
                rescued
            } else {
                return
            }
        } else if (bg is NinePatchDrawable || bg is StateListDrawable ||
            bg is LayerDrawable || bg is DrawableWrapper || bg is GradientDrawable
        ) {
            bg
        } else {
            return
        }

        val pL = v.paddingLeft
        val pT = v.paddingTop
        val pR = v.paddingRight
        val pB = v.paddingBottom
        val wrapper = RedPacketProtectedDrawable(sourceBg)
        v.background = wrapper
        wrapper.attachCallback()
        try {
            sourceBg.state = v.drawableState
        } catch (_: Throwable) {
        }
        if (v.paddingLeft != pL || v.paddingTop != pT || v.paddingRight != pR || v.paddingBottom != pB) {
            v.setPadding(pL, pT, pR, pB)
        }
        v.setTag(TAG_KEY_RP_PROTECTED, true)
        styledRedPacketViews.add(v)
    }

    private fun clearStaleRedPacketAlphaExcept(root: ViewGroup, keep: View, depth: Int) {
        if (depth > 5) return
        for (i in 0 until root.childCount) {
            val c = root.getChildAt(i) ?: continue
            if (c !== keep && c.getTag(TAG_KEY_RP_ALPHA) == true) {
                if (c.alpha != 1f) c.alpha = 1f
                c.setTag(TAG_KEY_RP_ALPHA, null)
            }
            if (c is ViewGroup) {
                clearStaleRedPacketAlphaExcept(c, keep, depth + 1)
            }
        }
    }

    private fun restoreRedPacketStyleInSubtree(root: View?, depth: Int = 0) {
        if (root == null || depth > 5) return
        if (root.getTag(TAG_KEY_RP_ALPHA) == true || root.getTag(TAG_KEY_RP_PROTECTED) == true) {
            restoreRedPacketView(root)
        }
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val c = root.getChildAt(i) ?: continue
                restoreRedPacketStyleInSubtree(c, depth + 1)
            }
        }
    }

    private fun restoreRedPacketView(v: View) {
        try {
            if (v.getTag(TAG_KEY_RP_ALPHA) == true) {
                if (v.alpha != 1f) v.alpha = 1f
                v.setTag(TAG_KEY_RP_ALPHA, null)
            }
            val bg = v.background
            if (bg is RedPacketProtectedDrawable) {
                val pL = v.paddingLeft
                val pT = v.paddingTop
                val pR = v.paddingRight
                val pB = v.paddingBottom
                bg.detachCallback()
                v.background = bg.wrapped
                if (v.paddingLeft != pL || v.paddingTop != pT || v.paddingRight != pR || v.paddingBottom != pB) {
                    v.setPadding(pL, pT, pR, pB)
                }
            }
            v.setTag(TAG_KEY_RP_PROTECTED, null)
        } catch (_: Throwable) {
        }
    }

    private fun restoreStaleBubblesInSubtree(root: View?, keep: Set<View>, depth: Int = 0) {
        if (root == null || depth > 6) return
        if (root.getTag(TAG_KEY_ORIG_BUBBLE) != null && root !in keep) {
            restoreBubble(root)
        }
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val c = root.getChildAt(i) ?: continue
                restoreStaleBubblesInSubtree(c, keep, depth + 1)
            }
        }
    }

    private fun collectBubbleViews(holder: Any, msgType: Int, convertView: View?): List<View> {
        val excludedChrome = collectBaseHolderChromeViews(holder, convertView)

        if (msgType == 34) {
            return collectVoiceBubbleViews(holder, convertView, excludedChrome)
        }

        val out = ArrayList<View>(2)
        val isGenericAppMsg = (msgType and 0xFF) == 49 && msgType !in PURE_TEXT_APPMSG_TYPES

        val mainView = invokeMainContainer(holder)
        if (mainView != null && mainView !== convertView && mainView !in excludedChrome &&
            mainView.visibility == View.VISIBLE && !isNonBubbleView(mainView, allowAnimImageView = false)
        ) {
            val clsName = mainView.javaClass.name
            if (isNeatTextViewName(clsName)) {
                if (hasReplaceableBackground(mainView)) {
                    out.add(mainView)
                } else {
                    val parentView = mainView.parent as? View
                    if (parentView != null && parentView !== convertView && parentView !in excludedChrome &&
                        !isNonBubbleView(parentView, allowAnimImageView = false) &&
                        hasReplaceableBackground(parentView)
                    ) {
                        out.add(parentView)
                    } else {
                        out.add(mainView)
                    }
                }
            } else if (mainView is ViewGroup) {
                findBubbleTextViewsInSubtree(mainView, depth = 0, excluded = excludedChrome, out = out)
                if (out.isEmpty() && hasReplaceableBackground(mainView)) {

                    val allowContainer = if (isGenericAppMsg) {
                        containsNeatTextChild(mainView, 0) && !looksLikeRichCardContainer(mainView)
                    } else {
                        isPureTextOrQuoteMsgType(msgType) || containsNonBlankTextChild(mainView, 0)
                    }
                    if (allowContainer) {
                        out.add(mainView)
                    }
                }
            } else if (mainView is TextView && hasReplaceableBackground(mainView) && !mainView.text.isNullOrBlank()) {
                out.add(mainView)
            }
        }

        if (out.isEmpty() && (isPureTextOrQuoteMsgType(msgType) || isGenericAppMsg)) {
            val clickArea = readClickArea(holder)
            if (clickArea != null && clickArea !== convertView && clickArea !in excludedChrome &&
                clickArea.visibility == View.VISIBLE && !isNonBubbleView(clickArea, allowAnimImageView = false)
            ) {
                if (clickArea is ViewGroup) {
                    findBubbleTextViewsInSubtree(clickArea, depth = 0, excluded = excludedChrome, out = out)
                }
                if (out.isEmpty() && hasReplaceableBackground(clickArea)) {
                    val allowClickArea = if (isGenericAppMsg) {
                        clickArea is ViewGroup && containsNeatTextChild(clickArea, 0) && !looksLikeRichCardContainer(clickArea)
                    } else {
                        clickArea !is TextView || !clickArea.text.isNullOrBlank()
                    }
                    if (allowClickArea) {
                        out.add(clickArea)
                    }
                }
            }
            if (out.isEmpty() && convertView is ViewGroup) {
                findBubbleTextViewsInSubtree(convertView, depth = 0, excluded = excludedChrome, out = out)
            }
        }

        if (msgType == 50) {
            val clickArea = readClickArea(holder)
            if (clickArea != null && clickArea !== convertView && clickArea !in excludedChrome &&
                !isNonBubbleView(clickArea, allowAnimImageView = false) &&
                hasReplaceableBackground(clickArea) && !out.contains(clickArea)
            ) {
                out.add(clickArea)
            } else {
                for (fieldName in listOf("c", "b", "d")) {
                    val v = readDeclaredView(holder, fieldName)
                    if (v != null && v !== convertView && v !in excludedChrome &&
                        v.visibility == View.VISIBLE && !isNonBubbleView(v, allowAnimImageView = false) &&
                        hasReplaceableBackground(v) && !out.contains(v)
                    ) {
                        out.add(v)
                    }
                }
            }
        }

        return removeNestedAncestors(out)
    }

    private fun collectVoiceBubbleViews(
        holder: Any,
        convertView: View?,
        excludedChrome: Set<View>
    ): List<View> {
        val candidates = ArrayList<View>(6)
        val mainView = invokeMainContainer(holder)
        val clickArea = readClickArea(holder)

        fun addCandidate(v: View?) {
            if (v == null || v === convertView || v in excludedChrome) return
            if (v.visibility != View.VISIBLE) return
            if (isNonBubbleView(v, allowAnimImageView = true)) return
            if (!candidates.contains(v)) {
                candidates.add(v)
            }
        }

        addCandidate(mainView)
        addCandidate(clickArea)

        var cls: Class<*>? = holder.javaClass
        while (cls != null && cls != Any::class.java && cls.name.startsWith("com.tencent.mm.")) {
            for (f in cls.declaredFields) {
                if (java.lang.reflect.Modifier.isStatic(f.modifiers)) continue
                if (!View::class.java.isAssignableFrom(f.type)) continue
                try {
                    f.isAccessible = true
                    val v = f.get(holder) as? View ?: continue
                    addCandidate(v)
                } catch (_: Throwable) {
                }
            }
            cls = cls.superclass
        }

        if (convertView is ViewGroup) {
            val neatList = ArrayList<View>(2)
            findNeatViewsInSubtree(convertView, 0, excludedChrome, neatList)
            for (nv in neatList) {
                addCandidate(nv)
                if (!hasReplaceableBackground(nv)) {
                    val p = nv.parent as? ViewGroup
                    if (p != null && p !== convertView && p !in excludedChrome && hasReplaceableBackground(p)) {
                        addCandidate(p)
                    }
                }
            }
        }

        val out = ArrayList<View>(2)
        for (v in candidates) {
            if (!hasVoiceBubbleBackground(v, convertView)) continue
            if (isValidVoiceBubbleCandidate(v, mainView, clickArea, checkLayoutOverlap = false)) {
                if (!out.contains(v)) {
                    out.add(v)
                }
            }
        }
        return removeNestedAncestors(out)
    }

    private fun isValidVoiceBubbleCandidate(
        v: View,
        mainView: View?,
        clickArea: View?,
        checkLayoutOverlap: Boolean
    ): Boolean {
        if (v.visibility != View.VISIBLE) return false
        if (isNonBubbleView(v, allowAnimImageView = true)) return false

        val dp = v.resources.displayMetrics.density
        val minW = (46f * dp).toInt()
        val minH = (30f * dp).toInt()
        val w = if (v.width > 0) v.width else v.measuredWidth
        val h = if (v.height > 0) v.height else v.measuredHeight
        if (w in 1 until minW) return false
        if (h in 1 until minH) return false
        val lp = v.layoutParams
        if (lp != null) {
            if (lp.width > 0 && lp.width < minW) return false
            if (lp.height > 0 && lp.height < minH) return false
        }

        val directText = readNeatOrTextViewText(v)
        if (isVoiceActionLabel(directText)) return false

        if (isPrimaryVoiceAudioBubble(v, mainView, clickArea, checkLayoutOverlap)) {
            return true
        }

        return isRealVoiceTranscriptBubble(v, directText)
    }

    private fun isPrimaryVoiceAudioBubble(
        v: View,
        mainView: View?,
        clickArea: View?,
        checkLayoutOverlap: Boolean
    ): Boolean {
        val cn = v.javaClass.name
        if (cn.contains("AnimImageView")) return true
        if (v is ViewGroup && containsAnimImageView(v, 0)) return true
        if (v is TextView) {
            val txt = v.text?.toString()?.trim().orEmpty()
            if (isVoiceActionLabel(txt)) return false

            if (txt.matches(Regex("^\\d{1,3}[\"”']{1,2}$"))) return true

            if (hasStackedAnimImageViewSibling(v, checkLayoutOverlap)) return true

            if ((v === mainView || v === clickArea) && txt.isEmpty()) {
                val dp = v.resources.displayMetrics.density
                val hasBubbleMinSize = (v.minimumWidth >= (46f * dp).toInt()) ||
                    (v.width >= (46f * dp).toInt()) ||
                    (v.layoutParams != null && v.layoutParams.width >= (46f * dp).toInt())
                if (hasBubbleMinSize) return true
            }
        }
        return false
    }

    private fun isRealVoiceTranscriptBubble(v: View, directText: String?): Boolean {
        val cn = v.javaClass.name
        if (isNeatTextViewName(cn)) {
            val txt = directText?.trim().orEmpty()
            return txt.isNotEmpty() && !isVoiceActionLabel(txt)
        }
        if (v is TextView) {
            val txt = directText?.trim().orEmpty()
            if (txt.isEmpty() || isVoiceActionLabel(txt)) return false
            val sp = v.resources.displayMetrics.scaledDensity.coerceAtLeast(1f)
            if (v.textSize > 0f && v.textSize < 12.5f * sp) return false
            return true
        }
        if (v is ViewGroup) {

            return containsValidVoiceTranscriptChild(v, 0)
        }
        return false
    }

    private fun containsValidVoiceTranscriptChild(root: ViewGroup, depth: Int): Boolean {
        if (depth > 3) return false
        for (i in 0 until root.childCount) {
            val c = root.getChildAt(i) ?: continue
            if (c.visibility != View.VISIBLE) continue
            if (isNonBubbleView(c, allowAnimImageView = false)) continue
            val cn = c.javaClass.name
            if (isNeatTextViewName(cn)) {
                val txt = readNeatOrTextViewText(c)?.trim().orEmpty()
                if (txt.isNotEmpty() && !isVoiceActionLabel(txt)) return true
            } else if (c is TextView) {
                val txt = c.text?.toString()?.trim().orEmpty()
                val sp = c.resources.displayMetrics.scaledDensity.coerceAtLeast(1f)
                if (txt.isNotEmpty() && !isVoiceActionLabel(txt) && (c.textSize <= 0f || c.textSize >= 12.5f * sp)) {
                    return true
                }
            } else if (c is ViewGroup && containsValidVoiceTranscriptChild(c, depth + 1)) {
                return true
            }
        }
        return false
    }

    private fun containsAnimImageView(root: ViewGroup, depth: Int): Boolean {
        if (depth > 3) return false
        for (i in 0 until root.childCount) {
            val c = root.getChildAt(i) ?: continue
            if (c.visibility == View.GONE) continue
            if (c.javaClass.name.contains("AnimImageView")) return true
            if (c is ViewGroup && containsAnimImageView(c, depth + 1)) return true
        }
        return false
    }

    private fun hasStackedAnimImageViewSibling(v: View, requireSpatialOverlap: Boolean): Boolean {
        val parent = v.parent as? ViewGroup ?: return false
        for (i in 0 until parent.childCount) {
            val sib = parent.getChildAt(i) ?: continue
            if (sib === v || sib.visibility == View.GONE) continue
            if (!sib.javaClass.name.contains("AnimImageView")) continue
            if (v.width > 0 && sib.width > 0 && v.height > 0 && sib.height > 0) {
                val overlaps = v.left < sib.right && v.right > sib.left && v.top < sib.bottom && v.bottom > sib.top
                if (overlaps) return true
            } else if (!requireSpatialOverlap) {

                if (parent is FrameLayout) return true

                if (parent.childCount <= 4) return true
            }
        }
        return false
    }

    private fun isPureTextOrQuoteMsgType(msgType: Int): Boolean =
        msgType == 1 || msgType in PURE_TEXT_APPMSG_TYPES

    private fun isNeatTextViewName(clsName: String): Boolean =
        clsName.contains("MMNeat7extView") || clsName.contains("NeatTextView")

    private fun isNonBubbleView(v: View, allowAnimImageView: Boolean): Boolean {
        if (v is CompoundButton) return true
        if (v is Button) return true
        if (v is ProgressBar) return true
        if (v is EditText) return true
        val cn = v.javaClass.name
        if (allowAnimImageView && cn.contains("AnimImageView")) return false
        if (v is ImageView) return true
        if (cn.contains("CheckBox") ||
            cn.contains("ProgressBar") ||
            cn.contains("WeImageView") ||
            cn.contains("Avatar") ||
            cn.contains("MaskLayout") ||
            cn.contains("ChattingTime") ||
            cn.contains("RedDot") ||
            cn.contains("DotView")
        ) {
            return true
        }
        return false
    }

    private fun collectBaseHolderChromeViews(holder: Any, convertView: View?): Set<View> {
        val set = HashSet<View>(8)
        if (convertView != null) set.add(convertView)
        for (name in listOf("avatarIV", "avatarMask", "timeTV", "userTV", "checkBox", "maskView", "uploadingPB", "stateIV")) {
            readCachedHolderView(holder, name)?.let { set.add(it) }
        }
        return set
    }

    private fun readCachedHolderView(holder: Any, fieldName: String): View? {
        val key = "${holder.javaClass.name}#$fieldName"
        val cachedOpt = baseChromeFieldCache[key]
        if (cachedOpt != null) {
            val f = cachedOpt.orElse(null) ?: return null
            return try { f.get(holder) as? View } catch (_: Throwable) { null }
        }
        var cls: Class<*>? = holder.javaClass
        while (cls != null && cls != Any::class.java) {
            try {
                val f = cls.getDeclaredField(fieldName)
                f.isAccessible = true
                baseChromeFieldCache[key] = java.util.Optional.of(f)
                return f.get(holder) as? View
            } catch (_: NoSuchFieldException) {
                cls = cls.superclass
            } catch (_: Throwable) {
                baseChromeFieldCache[key] = java.util.Optional.empty()
                return null
            }
        }
        baseChromeFieldCache[key] = java.util.Optional.empty()
        return null
    }

    private fun containsNeatTextChild(root: ViewGroup, depth: Int): Boolean {
        if (depth > 3) return false
        for (i in 0 until root.childCount) {
            val c = root.getChildAt(i) ?: continue
            if (c.visibility == View.GONE) continue
            if (isNeatTextViewName(c.javaClass.name)) return true
            if (c is ViewGroup && containsNeatTextChild(c, depth + 1)) return true
        }
        return false
    }

    private fun looksLikeRichCardContainer(root: ViewGroup): Boolean {
        var visibleImageCount = 0
        var visibleTextCount = 0
        fun walk(vg: ViewGroup, depth: Int) {
            if (depth > 3) return
            for (i in 0 until vg.childCount) {
                val c = vg.getChildAt(i) ?: continue
                if (c.visibility != View.VISIBLE) continue
                if (c is ImageView) {
                    visibleImageCount++
                } else if (c is TextView && c !is CompoundButton && !c.text.isNullOrBlank()) {
                    visibleTextCount++
                } else if (c is ViewGroup) {
                    walk(c, depth + 1)
                }
            }
        }
        walk(root, 0)
        return visibleImageCount > 0 && visibleTextCount >= 2
    }

    private fun containsNonBlankTextChild(root: ViewGroup, depth: Int): Boolean {
        if (depth > 3) return false
        for (i in 0 until root.childCount) {
            val c = root.getChildAt(i) ?: continue
            if (c.visibility != View.VISIBLE || isNonBubbleView(c, allowAnimImageView = false)) continue
            if (isNeatTextViewName(c.javaClass.name)) {
                val txt = readNeatOrTextViewText(c)
                if (!txt.isNullOrBlank()) return true
            } else if (c is TextView && !c.text.isNullOrBlank()) {
                return true
            }
            if (c is ViewGroup && containsNonBlankTextChild(c, depth + 1)) {
                return true
            }
        }
        return false
    }

    private fun findNeatViewsInSubtree(root: ViewGroup, depth: Int, excluded: Set<View>, out: MutableList<View>) {
        if (depth > 5) return
        for (i in 0 until root.childCount) {
            val c = root.getChildAt(i) ?: continue
            if (c.visibility != View.VISIBLE || c in excluded) continue
            if (isNeatTextViewName(c.javaClass.name)) {
                if (!out.contains(c)) out.add(c)
                continue
            }
            if (c is ViewGroup) {
                findNeatViewsInSubtree(c, depth + 1, excluded, out)
            }
        }
    }

    private fun findBubbleTextViewsInSubtree(
        root: ViewGroup,
        depth: Int,
        excluded: Set<View>,
        out: MutableList<View>
    ) {
        if (depth > 4) return
        for (i in 0 until root.childCount) {
            val c = root.getChildAt(i) ?: continue
            if (c.visibility != View.VISIBLE || c in excluded) continue
            if (isNonBubbleView(c, allowAnimImageView = false)) continue
            val cn = c.javaClass.name
            if (isNeatTextViewName(cn)) {
                if (hasReplaceableBackground(c) && !out.contains(c)) {
                    out.add(c)
                }
                continue
            }
            if (c is ViewGroup) {
                findBubbleTextViewsInSubtree(c, depth + 1, excluded, out)
            } else if (c is TextView && !c.text.isNullOrBlank() && hasReplaceableBackground(c)) {
                val dp = c.resources.displayMetrics.density
                val minPad = (6f * dp).toInt()
                if ((c.paddingLeft >= minPad || c.paddingRight >= minPad) && !out.contains(c)) {
                    out.add(c)
                }
            }
        }
    }

    private fun removeNestedAncestors(views: List<View>): List<View> {
        if (views.size <= 1) return views
        return views.filter { candidate ->
            views.none { other -> other !== candidate && isAncestorView(candidate, other) }
        }
    }

    private fun isAncestorView(possibleAncestor: View, target: View): Boolean {
        var cur = target.parent
        var hops = 0
        while (cur is View && hops++ < 10) {
            if (cur === possibleAncestor) return true
            cur = cur.parent
        }
        return false
    }

    private fun hasVoiceBubbleBackground(v: View, convertView: View?): Boolean {
        if (!hasReplaceableBackground(v)) return false
        val bg = v.background

        if (bg is ColorDrawable) return false
        val dp = v.resources.displayMetrics.density
        val minW = (46f * dp).toInt()
        val minH = (30f * dp).toInt()
        val w = if (v.width > 0) v.width else v.measuredWidth
        val h = if (v.height > 0) v.height else v.measuredHeight
        if (w in 1 until minW) return false
        if (h in 1 until minH) return false
        if (convertView != null && convertView.width > 0 && w >= (convertView.width * 0.88f).toInt()) {
            return false
        }
        return true
    }

    private fun readNeatOrTextViewText(v: View): String? {
        if (v is TextView) {
            return v.text?.toString()
        }
        if (isNeatTextViewName(v.javaClass.name)) {
            return try {
                var m = neatTextMethod
                if (m == null || !m.declaringClass.isInstance(v)) {
                    m = findCharSequenceNoArgMethod(v.javaClass, "a")
                        ?: findCharSequenceNoArgMethod(v.javaClass, "getText")
                    if (m != null) neatTextMethod = m
                }
                (m?.invoke(v) as? CharSequence)?.toString()
            } catch (_: Throwable) {
                null
            }
        }
        return null
    }

    private fun findCharSequenceNoArgMethod(startCls: Class<*>, name: String): Method? {
        var cls: Class<*>? = startCls
        while (cls != null && cls != Any::class.java) {
            try {
                val m = cls.getDeclaredMethod(name)
                if (CharSequence::class.java.isAssignableFrom(m.returnType)) {
                    m.isAccessible = true
                    return m
                }
            } catch (_: NoSuchMethodException) {
            } catch (_: Throwable) {
                return null
            }
            cls = cls.superclass
        }
        return null
    }

    private fun readMsgContent(msg: Any): String? {
        val cachedF = fieldContent
        if (cachedF != null) {
            try {
                return cachedF.get(msg) as? String
            } catch (_: Throwable) {
            }
        }
        var cls: Class<*>? = msg.javaClass
        while (cls != null && cls != Any::class.java) {
            try {
                val f = cls.getDeclaredField("field_content")
                f.isAccessible = true
                fieldContent = f
                return f.get(msg) as? String
            } catch (_: NoSuchFieldException) {
                cls = cls.superclass
            } catch (_: Throwable) {
                break
            }
        }
        val cachedM = getContentMethod
        if (cachedM != null) {
            return try { cachedM.invoke(msg) as? String } catch (_: Throwable) { null }
        }
        var c: Class<*>? = msg.javaClass
        while (c != null && c != Any::class.java) {
            try {
                val m = c.getDeclaredMethod("j")
                if (m.returnType == String::class.java) {
                    m.isAccessible = true
                    getContentMethod = m
                    return m.invoke(msg) as? String
                }
            } catch (_: NoSuchMethodException) {
            } catch (_: Throwable) {
                break
            }
            c = c.superclass
        }
        return null
    }

    private fun readConvertView(holder: Any): View? {
        val cached = convertViewField
        if (cached != null) {
            return try { cached.get(holder) as? View } catch (_: Throwable) { null }
        }
        var cls: Class<*>? = holder.javaClass
        while (cls != null && cls != Any::class.java) {
            try {
                val f = cls.getDeclaredField("convertView")
                f.isAccessible = true
                convertViewField = f
                return f.get(holder) as? View
            } catch (_: NoSuchFieldException) {
                cls = cls.superclass
            } catch (_: Throwable) {
                return null
            }
        }
        return null
    }

    private fun readMsgType(msg: Any): Int {
        val cachedF = fieldType
        if (cachedF != null) {
            try {
                return (cachedF.get(msg) as? Number)?.toInt() ?: -1
            } catch (_: Throwable) {
            }
        }
        var cls: Class<*>? = msg.javaClass
        while (cls != null && cls != Any::class.java) {
            try {
                val f = cls.getDeclaredField("field_type")
                f.isAccessible = true
                fieldType = f
                return (f.get(msg) as? Number)?.toInt() ?: -1
            } catch (_: NoSuchFieldException) {
                cls = cls.superclass
            } catch (_: Throwable) {
                break
            }
        }
        return invokeInt(msg, "getType") { getTypeMethod = it } ?: -1
    }

    private fun hasReplaceableBackground(v: View): Boolean {
        if (v.getTag(TAG_KEY_ORIG_BUBBLE) != null) return true
        val bg = v.background ?: return false
        if (bg is ColorDrawable && bg.alpha == 0) return false
        return true
    }

    private fun applyBubbleToView(
        view: View,
        bubble: NinePatchCodec.DecodedBubble,
        sideTag: Int,
        msgType: Int,
        isSend: Boolean,
        holder: Any? = null
    ) {

        val existingOrig = view.getTag(TAG_KEY_ORIG_BUBBLE) as? OrigBubbleState
        val orig = existingOrig ?: OrigBubbleState(
            drawable = view.background,
            padLeft = view.paddingLeft,
            padTop = view.paddingTop,
            padRight = view.paddingRight,
            padBottom = view.paddingBottom
        ).also {
            view.setTag(TAG_KEY_ORIG_BUBBLE, it)
            styledViews.add(view)
        }

        val res = view.resources
        val drawable = bubble.newDrawable(res)
        view.background = drawable

        if (bubble.padding.left == 0 && bubble.padding.top == 0 &&
            bubble.padding.right == 0 && bubble.padding.bottom == 0
        ) {
            view.setPadding(orig.padLeft, orig.padTop, orig.padRight, orig.padBottom)
        }
        view.setTag(TAG_KEY_APPLIED_SIDE, sideTag)

        val expectedPack = currentPack
        val viewRef = WeakReference(view)
        val holderRef = holder?.let { WeakReference(it) }
        view.post {
            val v = viewRef.get() ?: return@post
            if (!v.isAttachedToWindow) return@post
            if (v.getTag(TAG_KEY_ORIG_BUBBLE) == null) return@post
            val curSide = (v.getTag(TAG_KEY_APPLIED_SIDE) as? Int) ?: return@post
            if (curSide != sideTag) return@post

            if (isNonBubbleView(v, allowAnimImageView = (msgType == 34))) {
                restoreBubble(v)
                return@post
            }
            if (msgType == 34) {
                val h = holderRef?.get()
                val mainV = h?.let { invokeMainContainer(it) }
                val clickV = h?.let { readClickArea(it) }
                if (!isValidVoiceBubbleCandidate(v, mainV, clickV, checkLayoutOverlap = true)) {
                    restoreBubble(v)
                    return@post
                }
            } else if (v is TextView && !isNeatTextViewName(v.javaClass.name) && v.text.isNullOrBlank()) {
                restoreBubble(v)
                return@post
            }

            if (v.background !is NinePatchCodec.DxBubbleNinePatchDrawable) {
                val activePack = currentPack ?: expectedPack ?: return@post
                val latestBubble = if (curSide == 2) activePack.toBubble else activePack.fromBubble
                v.background = latestBubble.newDrawable(v.resources)
                if (latestBubble.padding.left == 0 && latestBubble.padding.top == 0 &&
                    latestBubble.padding.right == 0 && latestBubble.padding.bottom == 0
                ) {
                    v.setPadding(orig.padLeft, orig.padTop, orig.padRight, orig.padBottom)
                }
                v.invalidate()
            }
        }

        if (styleLogCounter.getAndIncrement() < 6) {
            DxLog.i(
                TAG,
                "Styled bubble type=$msgType isSend=$isSend view=${view.javaClass.simpleName} " +
                    "pad=(${view.paddingLeft},${view.paddingTop},${view.paddingRight},${view.paddingBottom}) " +
                    "transparent=${bubble.isFullyTransparent}"
            )
        }
    }

    private fun restoreBubble(view: View) {
        val orig = view.getTag(TAG_KEY_ORIG_BUBBLE) as? OrigBubbleState ?: return
        try {
            view.background = orig.drawable
            view.setPadding(orig.padLeft, orig.padTop, orig.padRight, orig.padBottom)
            view.setTag(TAG_KEY_ORIG_BUBBLE, null)
            view.setTag(TAG_KEY_APPLIED_SIDE, null)
            view.invalidate()
        } catch (_: Throwable) {
        }
    }

    private fun invokeMainContainer(holder: Any): View? {
        val cached = getMainContainerMethod
        if (cached != null) {
            return try {
                cached.invoke(holder) as? View
            } catch (_: Throwable) {
                null
            }
        }

        var cls: Class<*>? = holder.javaClass
        var highestMethod: Method? = null
        while (cls != null && cls != Any::class.java) {
            try {
                val m = cls.getDeclaredMethod("getMainContainerView")
                m.isAccessible = true
                highestMethod = m
            } catch (_: NoSuchMethodException) {
            } catch (_: Throwable) {
                return null
            }
            cls = cls.superclass
        }
        if (highestMethod != null) {
            getMainContainerMethod = highestMethod
        }
        return try {
            highestMethod?.invoke(holder) as? View
        } catch (_: Throwable) {
            null
        }
    }

    private fun readClickArea(holder: Any): View? {
        val cached = clickAreaField
        if (cached != null) {
            return try {
                cached.get(holder) as? View
            } catch (_: Throwable) {
                null
            }
        }
        var cls: Class<*>? = holder.javaClass
        while (cls != null && cls != Any::class.java) {
            try {
                val f = cls.getDeclaredField("clickArea")
                f.isAccessible = true
                clickAreaField = f
                return f.get(holder) as? View
            } catch (_: NoSuchFieldException) {
                cls = cls.superclass
            } catch (_: Throwable) {
                return null
            }
        }
        return null
    }

    private fun readDeclaredView(holder: Any, name: String): View? {
        return try {
            val f = holder.javaClass.getDeclaredField(name)
            f.isAccessible = true
            f.get(holder) as? View
        } catch (_: Throwable) {
            null
        }
    }

    private fun readIsSend(msg: Any): Int {

        val cachedF = fieldIsSend
        if (cachedF != null) {
            try {
                return (cachedF.get(msg) as? Number)?.toInt() ?: 0
            } catch (_: Throwable) {
            }
        }
        var cls: Class<*>? = msg.javaClass
        while (cls != null && cls != Any::class.java) {
            try {
                val f = cls.getDeclaredField("field_isSend")
                f.isAccessible = true
                fieldIsSend = f
                return (f.get(msg) as? Number)?.toInt() ?: 0
            } catch (_: NoSuchFieldException) {
                cls = cls.superclass
            } catch (_: Throwable) {
                break
            }
        }

        return invokeInt(msg, "A0") { getIsSendMethod = it }
            ?: invokeInt(msg, "getIsSend") { getIsSendMethod = it }
            ?: 0
    }

    private fun invokeInt(target: Any, name: String, cacheSetter: (Method) -> Unit): Int? {
        val cached = when (name) {
            "getType" -> getTypeMethod
            "A0" -> getIsSendMethod
            else -> null
        }
        if (cached != null) {
            return try {
                (cached.invoke(target) as? Number)?.toInt()
            } catch (_: Throwable) {
                null
            }
        }
        var cls: Class<*>? = target.javaClass
        while (cls != null && cls != Any::class.java) {
            try {
                val m = cls.getDeclaredMethod(name)
                m.isAccessible = true
                cacheSetter(m)
                return (m.invoke(target) as? Number)?.toInt()
            } catch (_: NoSuchMethodException) {
                cls = cls.superclass
            } catch (_: Throwable) {
                return null
            }
        }
        return null
    }
}
