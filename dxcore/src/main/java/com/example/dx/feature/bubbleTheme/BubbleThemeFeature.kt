package com.example.dx.feature.bubbleTheme

import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.OpenableColumns
import android.view.View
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

        private const val ASSET_DEFAULT_FROM = "bubbles/default_from.9.png"
        private const val ASSET_DEFAULT_TO = "bubbles/default_to.9.png"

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
            285222674,
            419430449,
            436207665
        )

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

        private val styleLogCounter = AtomicInteger(0)
        private val missLogCounter = AtomicInteger(0)

        @Volatile private var getTypeMethod: Method? = null
        @Volatile private var fieldType: Field? = null
        @Volatile private var getIsSendMethod: Method? = null
        @Volatile private var fieldIsSend: Field? = null
        @Volatile private var getMainContainerMethod: Method? = null
        @Volatile private var clickAreaField: Field? = null
        @Volatile private var convertViewField: Field? = null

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

        private fun findFirstExisting(dir: File?, names: List<String>): File? {
            if (dir == null || !dir.isDirectory) return null
            for (n in names) {
                val f = File(dir, n)
                if (f.isFile && f.length() > 32L) return f
            }
            return null
        }

        internal fun shouldSkipMsgType(msgType: Int): Boolean = msgType in SKIPPED_MSG_TYPES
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
    }

    private fun applyBubbleToHolder(ctx: FeatureContext, holder: Any?, msg: Any?) {
        if (holder == null || msg == null) return
        val pack = currentPack ?: reloadBubblePack(ctx.assetLoader, ctx.dataDir) ?: return

        val msgType = readMsgType(msg)
        if (msgType < 0 || shouldSkipMsgType(msgType)) return

        val isSend = readIsSend(msg) == 1
        val bubble = if (isSend) pack.toBubble else pack.fromBubble
        val sideTag = if (isSend) 2 else 1

        val targets = collectBubbleViews(holder, msgType)
        if (targets.isEmpty()) {
            if (isTextOrQuoteMsgType(msgType) && missLogCounter.getAndIncrement() < 6) {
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
            applyBubbleToView(view, bubble, sideTag, msgType, isSend)
        }
    }

    private fun collectBubbleViews(holder: Any, msgType: Int): List<View> {
        val out = ArrayList<View>(2)
        val convertView = readConvertView(holder)

        val mainView = invokeMainContainer(holder)
        if (mainView != null) {
            val clsName = mainView.javaClass.name
            if (clsName.contains("MMNeat7extView") || clsName.contains("NeatTextView")) {
                if (hasReplaceableBackground(mainView)) {
                    out.add(mainView)
                } else {
                    val parentView = mainView.parent as? View
                    if (parentView != null && parentView !== convertView && hasReplaceableBackground(parentView)) {
                        out.add(parentView)
                    } else {
                        out.add(mainView)
                    }
                }
            } else if (mainView is android.view.ViewGroup) {
                findBubbleTextViewsInSubtree(mainView, depth = 0, out = out)
                if (out.isEmpty() && hasReplaceableBackground(mainView) &&
                    (isTextOrQuoteMsgType(msgType) || containsTextLikeChild(mainView, 0))
                ) {
                    out.add(mainView)
                }
            } else if (mainView is android.widget.TextView && hasReplaceableBackground(mainView)) {
                out.add(mainView)
            }
        }

        if (out.isEmpty() && isTextOrQuoteMsgType(msgType)) {
            val clickArea = readClickArea(holder)
            if (clickArea != null) {
                if (clickArea is android.view.ViewGroup) {
                    findBubbleTextViewsInSubtree(clickArea, depth = 0, out = out)
                }
                if (out.isEmpty() && hasReplaceableBackground(clickArea)) {
                    out.add(clickArea)
                }
            }
            if (out.isEmpty() && convertView is android.view.ViewGroup) {
                findBubbleTextViewsInSubtree(convertView, depth = 0, out = out)
            }
        }

        if (msgType == 34) {
            var cls: Class<*>? = holder.javaClass
            while (cls != null && cls != Any::class.java && cls.name.startsWith("com.tencent.mm.")) {
                for (f in cls.declaredFields) {
                    if (java.lang.reflect.Modifier.isStatic(f.modifiers)) continue
                    if (!View::class.java.isAssignableFrom(f.type)) continue
                    try {
                        f.isAccessible = true
                        val v = f.get(holder) as? View ?: continue
                        if (v === convertView || v.visibility != View.VISIBLE) continue
                        val vn = v.javaClass.name
                        if (v is android.widget.ImageView && !vn.contains("AnimImageView")) continue
                        if (hasVoiceBubbleBackground(v) && !out.contains(v)) {
                            out.add(v)
                        }
                    } catch (_: Throwable) {
                    }
                }
                cls = cls.superclass
            }
        }

        if (msgType == 50) {
            val clickArea = readClickArea(holder)
            if (clickArea != null && hasReplaceableBackground(clickArea) && !out.contains(clickArea)) {
                out.add(clickArea)
            } else {
                for (fieldName in listOf("c", "b", "d")) {
                    val v = readDeclaredView(holder, fieldName)
                    if (v != null && hasReplaceableBackground(v) && !out.contains(v)) {
                        out.add(v)
                    }
                }
            }
        }

        return out
    }

    private fun isTextOrQuoteMsgType(msgType: Int): Boolean =
        msgType == 1 || msgType == 49 || msgType == 822083633 || msgType == 1107296305 ||
            msgType == 1090519089 || msgType == 1040187441 || msgType == 16777265

    private fun containsTextLikeChild(root: android.view.ViewGroup, depth: Int): Boolean {
        if (depth > 3) return false
        for (i in 0 until root.childCount) {
            val c = root.getChildAt(i) ?: continue
            if (c.visibility == View.GONE) continue
            val cn = c.javaClass.name
            if (cn.contains("MMNeat7extView") || cn.contains("NeatTextView") || c is android.widget.TextView) {
                return true
            }
            if (c is android.view.ViewGroup && containsTextLikeChild(c, depth + 1)) {
                return true
            }
        }
        return false
    }

    private fun findBubbleTextViewsInSubtree(root: android.view.ViewGroup, depth: Int, out: MutableList<View>) {
        if (depth > 4) return
        for (i in 0 until root.childCount) {
            val c = root.getChildAt(i) ?: continue
            if (c.visibility == View.GONE) continue
            val cn = c.javaClass.name
            if (cn.contains("MMNeat7extView") || cn.contains("NeatTextView")) {
                if (hasReplaceableBackground(c) && !out.contains(c)) {
                    out.add(c)
                }
                continue
            }
            if (c is android.view.ViewGroup) {
                findBubbleTextViewsInSubtree(c, depth + 1, out)
            } else if (c is android.widget.TextView && hasReplaceableBackground(c)) {
                val dp = c.resources.displayMetrics.density
                val minPad = (6f * dp).toInt()
                if ((c.paddingLeft >= minPad || c.paddingRight >= minPad) && !out.contains(c)) {
                    out.add(c)
                }
            }
        }
    }

    private fun hasVoiceBubbleBackground(v: View): Boolean {
        if (!hasReplaceableBackground(v)) return false
        val bg = v.background

        if (bg is ColorDrawable) return false
        val dp = v.resources.displayMetrics.density
        val minW = (32f * dp).toInt()
        val w = if (v.width > 0) v.width else v.measuredWidth
        if (w in 1 until minW) return false
        return true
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
        isSend: Boolean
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
        view.post {
            val v = viewRef.get() ?: return@post
            if (!v.isAttachedToWindow) return@post
            if (v.getTag(TAG_KEY_ORIG_BUBBLE) == null) return@post
            val curSide = (v.getTag(TAG_KEY_APPLIED_SIDE) as? Int) ?: return@post
            if (curSide != sideTag) return@post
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
