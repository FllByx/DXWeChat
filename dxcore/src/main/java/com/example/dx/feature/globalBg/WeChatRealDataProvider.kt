package com.example.dx.feature.globalBg

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.media.AudioManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.ViewGroup
import com.example.dx.anchor.ModuleAssetLoader
import com.example.dx.infra.DxLog
import com.example.dx.ui.SettingsEntry
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import android.util.Xml
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.security.MessageDigest
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

internal object WeChatRealDataProvider {
    private const val TAG = "WeChatRealData"

    data class ProfileSnapshot(
        val nickname: String,
        val username: String,
        val avatarBitmap: Bitmap?
    )

    data class ContactDisplayInfo(
        val userName: String,
        val remark: String,
        val nickname: String,
        val alias: String
    ) {
        val displayName: String
            get() = remark.ifBlank { nickname.ifBlank { alias.ifBlank { userName } } }
    }

    data class WalletSnapshot(
        val balanceText: String,
        val lqtText: String,
        val loaded: Boolean
    )

    enum class WeatherKind { SUN, PARTLY_CLOUDY, CLOUDY, FOG, RAIN, SNOW, THUNDER }

    data class HourlyTempPoint(
        val hourLabel: String,
        val tempC: Int
    )

    data class WeatherAlert(
        val title: String,
        val detail: String,
        val severity: Int,
        val isTest: Boolean = false,
        val isExtreme: Boolean = severity >= 3
    )

    data class WeatherSnapshot(
        val tempC: Int,
        val condition: String,
        val advisory: String,
        val locationLabel: String,
        val kind: WeatherKind,
        val loaded: Boolean,
        val hourlyTemps: List<HourlyTempPoint> = emptyList(),
        val todayMinC: Int = tempC,
        val todayMaxC: Int = tempC,
        val windKmh: Int = 0,
        val precipProbPct: Int = 0,
        val alert: WeatherAlert? = null,
        val alertSeq: Long = 0L
    )

    data class DailyCashflowPoint(
        val dayLabel: String,
        val incomeYuan: Double,
        val expenseYuan: Double
    )

    data class CashflowSnapshot(
        val days: List<DailyCashflowPoint>,
        val totalIncomeYuan: Double,
        val totalExpenseYuan: Double,
        val txCount: Int,
        val loaded: Boolean
    )

    @Volatile private var tagMap: Map<String, List<String>> = emptyMap()
    @Volatile private var hostClassLoader: ClassLoader? = null

    fun resolveTagCandidates(tag: String): List<String> {
        return tagMap[tag].orEmpty()
    }
    fun currentHostClassLoader(): ClassLoader? = hostClassLoader

    @Volatile private var cachedNickname: String? = null
    @Volatile private var cachedUsername: String? = null
    @Volatile private var cachedAvatar: Bitmap? = null
    @Volatile private var cachedAvatarPath: String? = null
    @Volatile private var cachedAvatarMtime: Long = 0L
    @Volatile private var lastAvatarScanMs: Long = 0L
    @Volatile private var cachedPcLoginIcon: Drawable? = null

    @Volatile private var cachedWallet: WalletSnapshot = WalletSnapshot("--", "--", loaded = false)
    @Volatile private var walletCacheHydrated: Boolean = false
    @Volatile private var cachedWalletUsername: String = ""
    @Volatile private var uiMirroredBalanceYuan: Double? = null
    @Volatile private var uiMirroredLqtYuan: Double? = null
    @Volatile private var lastWalletUiScanMs: Long = 0L
    @Volatile private var lastWalletDiagLogMs: Long = 0L
    @Volatile private var cachedWeather: WeatherSnapshot = WeatherSnapshot(
        tempC = 0,
        condition = "定位中",
        advisory = "正在获取当前位置天气...",
        locationLabel = "定位中",
        kind = WeatherKind.PARTLY_CLOUDY,
        loaded = false
    )
    @Volatile private var lastWeatherFetchMs: Long = 0L
    @Volatile private var weatherFetching: Boolean = false
    @Volatile private var diskCacheHydrated: Boolean = false
    @Volatile private var persistedLat: Double = Double.NaN
    @Volatile private var persistedLon: Double = Double.NaN
    @Volatile private var persistedLocLabel: String = ""
    @Volatile var momentsUnreadSummary: String = "查看好友最新动态"
    private val alertSeqCounter = java.util.concurrent.atomic.AtomicLong(1L)
    @Volatile private var preTestWeatherBackup: WeatherSnapshot? = null

    @Volatile private var cachedCashflow: CashflowSnapshot = buildEmptyCashflow7d(loaded = false)
    @Volatile private var cashflowCacheHydrated: Boolean = false
    @Volatile private var cachedCashflowUser: String = ""
    @Volatile private var lastCashflowFetchMs: Long = 0L
    @Volatile private var cashflowFetching: Boolean = false

    private const val WEATHER_CACHE_FILE = "dx_location_weather_cache.json"
    private const val WALLET_CACHE_FILE = "dx_wallet_balance_cache.json"
    private const val CASHFLOW_CACHE_FILE = "dx_cashflow_7d_cache.json"

    private val ioPool = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val contactDisplayCache = java.util.concurrent.ConcurrentHashMap<String, ContactDisplayInfo>()
    @Volatile private var cachedContactDb: Any? = null
    @Volatile private var cachedContactRawQuery: Method? = null
    @Volatile private var cachedManifestActivities: Set<String>? = null

    fun init(assetLoader: ModuleAssetLoader?, classLoader: ClassLoader?) {
        if (classLoader != null) hostClassLoader = classLoader
        if (assetLoader != null && tagMap.isEmpty()) {
            try {
                tagMap = assetLoader.loadBuiltinDexLibrary().tagMap
            } catch (t: Throwable) {
                DxLog.w(TAG, "loadBuiltinDexLibrary failed: ${t.message}")
            }
        }
    }

    fun capturePcLoginIcon(drawable: Drawable?) {
        if (drawable == null) return
        val copy = drawable.constantState?.newDrawable()?.mutate() ?: drawable
        cachedPcLoginIcon = copy
    }

    fun getPcLoginIconDrawable(ctx: Context): Drawable? {
        cachedPcLoginIcon?.let { d ->
            return d.constantState?.newDrawable(ctx.resources)?.mutate() ?: d
        }
        val pkg = ctx.packageName
        for (resName in listOf("icons_outlined_display", "icons_outlined_computer", "connect_pc", "webwx_online_icon")) {
            for (defType in listOf("drawable", "raw")) {
                val id = ctx.resources.getIdentifier(resName, defType, pkg)
                if (id != 0) {
                    try {
                        val d = ctx.resources.getDrawable(id, ctx.theme)
                        if (d != null) {
                            cachedPcLoginIcon = d
                            return d.constantState?.newDrawable(ctx.resources)?.mutate() ?: d
                        }
                    } catch (_: Throwable) {
                    }
                }
            }
        }
        return null
    }

    private fun getDeclaredWeChatActivities(ctx: Context): Set<String> {
        cachedManifestActivities?.let { return it }
        return try {
            val pkg = ctx.packageName
            val pm = ctx.packageManager
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(PackageManager.GET_ACTIVITIES.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES)
            }
            val activities = pkgInfo?.activities
            if (activities.isNullOrEmpty()) {
                emptySet()
            } else {
                val out = LinkedHashSet<String>(activities.size)
                for (info in activities) {
                    val raw = info.name ?: continue
                    val full = if (raw.startsWith(".")) pkg + raw else raw
                    out.add(full)
                }
                cachedManifestActivities = out
                out
            }
        } catch (t: Throwable) {
            DxLog.d(TAG, "getDeclaredWeChatActivities failed: ${t.message}")
            emptySet()
        }
    }

    private fun isActivityDeclaredInManifest(ctx: Context, clsName: String): Boolean {
        val declared = getDeclaredWeChatActivities(ctx)
        if (declared.isNotEmpty()) {
            return clsName in declared
        }
        return try {
            val intent = Intent().setClassName(ctx.packageName, clsName)
            ctx.packageManager.resolveActivity(intent, 0) != null
        } catch (_: Throwable) {
            true
        }
    }

    fun openOtherDevicesPage(activity: Activity) {
        val declared = getDeclaredWeChatActivities(activity)
        val ordered = LinkedHashSet<String>()

        val preferred = listOf(
            "com.tencent.mm.plugin.webwx.ui.WebWXLogoutUI",
            "com.tencent.mm.plugin.webwx.ui.ExtDeviceWXLoginUI",
            "com.tencent.mm.plugin.webwx.ui.LoginDeviceListUI",
            "com.tencent.mm.plugin.exdevice.ui.ExdeviceManageDeviceUI"
        )
        for (c in preferred) {
            if (declared.isEmpty() || c in declared) ordered.add(c)
        }

        if (declared.isNotEmpty()) {
            val dynamicHits = declared.filter { name ->
                name.contains("WebWXLogout", ignoreCase = true) ||
                    name.contains("LoginDevice", ignoreCase = true) ||
                    name.contains("OnlineDevice", ignoreCase = true) ||
                    (name.contains(".webwx.", ignoreCase = true) && name.contains("Device", ignoreCase = true))
            }.sortedWith(
                compareByDescending<String> { it.contains(".plugin.webwx.", ignoreCase = true) }
                    .thenByDescending { it.contains("Logout", ignoreCase = true) || it.contains("LoginDevice", ignoreCase = true) }
                    .thenBy { it.length }
            )
            ordered.addAll(dynamicHits)
        }

        val primaryWebWx = ordered.firstOrNull { it.startsWith("com.tencent.mm.plugin.webwx.ui.") }
        if (primaryWebWx != null) {
            val suffix = primaryWebWx.removePrefix("com.tencent.mm.plugin.webwx")
            if (startWeChatPluginActivity(activity, "webwx", suffix, *ordered.toTypedArray())) {
                return
            }
        }
        if (ordered.isNotEmpty() && startWeChatActivity(activity, *ordered.toTypedArray())) {
            return
        }
        DxLog.w(TAG, "openOtherDevicesPage: no declared device login activity found (manifestSize=${declared.size})")
    }

    @Volatile private var lastMeAvatarDrawableId: Int = 0

    fun updateFromMeTab(nickname: String?, avatarDrawable: Drawable?) {
        if (!nickname.isNullOrBlank() && nickname != cachedNickname) {
            cachedNickname = nickname.trim()
        }
        if (avatarDrawable != null) {
            val dId = System.identityHashCode(avatarDrawable)
            if (dId != lastMeAvatarDrawableId || cachedAvatar == null || cachedAvatar?.isRecycled == true) {
                drawableToBitmap(avatarDrawable)?.let { bmp ->
                    if (bmp.width >= 32 && bmp.height >= 32) {
                        cachedAvatar = bmp
                        lastMeAvatarDrawableId = dId
                    }
                }
            }
        }
    }

    fun getGreeting(): String {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when (h) {
            in 0..4 -> "夜深了"
            in 5..8 -> "早上好"
            in 9..11 -> "上午好"
            in 12..13 -> "中午好"
            in 14..17 -> "下午好"
            in 18..21 -> "晚上好"
            else -> "夜深了"
        }
    }

    fun readProfile(ctx: Context): ProfileSnapshot {
        val appCtx = ctx.applicationContext ?: ctx
        val now = SystemClock.elapsedRealtime()
        val shouldRefresh = cachedAvatar == null || cachedNickname.isNullOrBlank() || (now - lastAvatarScanMs > 15_000L)

        if (shouldRefresh) {
            lastAvatarScanMs = now
            var xmlNick: String? = null
            var xmlUser: String? = null
            var xmlAvatarPath: String? = null

            try {
                val dataDir = appCtx.applicationInfo?.dataDir
                if (!dataDir.isNullOrBlank()) {
                    val xmlFile = File(dataDir, "shared_prefs/com.tencent.mm_preferences.xml")
                    if (xmlFile.isFile && xmlFile.canRead()) {
                        val parsed = parsePrefsXmlStrings(
                            xmlFile,
                            setOf("last_login_nick_name", "login_weixin_username", "login_user_name", "last_avatar_path")
                        )
                        xmlNick = parsed["last_login_nick_name"]?.trim()?.takeIf { it.isNotEmpty() }
                        xmlUser = parsed["login_weixin_username"]?.trim()?.takeIf { it.isNotEmpty() }
                            ?: parsed["login_user_name"]?.trim()?.takeIf { it.isNotEmpty() }
                        xmlAvatarPath = parsed["last_avatar_path"]?.trim()?.takeIf { it.isNotEmpty() }
                    }
                }
            } catch (t: Throwable) {
                DxLog.d(TAG, "readProfile direct xml failed: ${t.message}")
            }

            try {
                val prefs = appCtx.getSharedPreferences("com.tencent.mm_preferences", Context.MODE_PRIVATE)
                if (xmlNick == null) {
                    xmlNick = prefs.getString("last_login_nick_name", null)?.trim()?.takeIf { it.isNotEmpty() }
                }
                if (xmlUser == null) {
                    xmlUser = prefs.getString("login_weixin_username", null)?.trim()?.takeIf { it.isNotEmpty() }
                        ?: prefs.getString("login_user_name", null)?.trim()?.takeIf { it.isNotEmpty() }
                }
                if (xmlAvatarPath == null) {
                    xmlAvatarPath = prefs.getString("last_avatar_path", null)?.trim()?.takeIf { it.isNotEmpty() }
                }
            } catch (t: Throwable) {
                DxLog.d(TAG, "readProfile prefs failed: ${t.message}")
            }

            if (xmlNick != null) cachedNickname = xmlNick
            if (xmlUser != null) cachedUsername = xmlUser

            if (xmlAvatarPath != null) {
                tryDecodeAvatarFile(File(xmlAvatarPath))
            }

            if (cachedAvatar == null) {
                tryLoadAvatarFromMicroMsgDir(appCtx, cachedUsername)
            }
        }

        if (cachedNickname.isNullOrBlank()) {
            tryReadNickFromConfigStorageLogic()?.let { cachedNickname = it }
        }

        return ProfileSnapshot(
            nickname = cachedNickname?.takeIf { it.isNotBlank() } ?: "微信用户",
            username = cachedUsername.orEmpty(),
            avatarBitmap = cachedAvatar
        )
    }

    private fun parsePrefsXmlStrings(xmlFile: File, wantedKeys: Set<String>): Map<String, String> {
        val out = HashMap<String, String>(wantedKeys.size)
        FileInputStream(xmlFile).use { fis ->
            val parser = Xml.newPullParser()
            parser.setInput(fis, "UTF-8")
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "string") {
                    val key = parser.getAttributeValue(null, "name")
                    if (key != null && key in wantedKeys) {
                        val value = try { parser.nextText() } catch (_: Throwable) { null }
                        if (!value.isNullOrEmpty()) {
                            out[key] = value
                            if (out.size >= wantedKeys.size) break
                        }
                    }
                }
                event = parser.next()
            }
        }
        return out
    }

    private fun tryDecodeAvatarFile(file: File): Boolean {
        return try {
            if (!file.isFile || !file.canRead() || file.length() <= 100L) return false
            val path = file.absolutePath
            val mtime = file.lastModified()
            if (cachedAvatar != null && !cachedAvatar!!.isRecycled && cachedAvatarPath == path && cachedAvatarMtime == mtime) {
                return true
            }
            val bmp = BitmapFactory.decodeFile(path)
            if (bmp != null && bmp.width >= 24 && bmp.height >= 24) {
                cachedAvatar = bmp
                cachedAvatarPath = path
                cachedAvatarMtime = mtime
                DxLog.i(TAG, "Loaded banner avatar: $path (${bmp.width}x${bmp.height})")
                true
            } else {
                false
            }
        } catch (t: Throwable) {
            DxLog.d(TAG, "tryDecodeAvatarFile failed (${file.name}): ${t.message}")
            false
        }
    }

    private fun tryLoadAvatarFromMicroMsgDir(appCtx: Context, username: String?) {
        try {
            val dataDir = appCtx.applicationInfo?.dataDir ?: return
            val lastDir = File(dataDir, "MicroMsg/last_avatar_dir")
            if (lastDir.isDirectory) {
                val files = lastDir.listFiles()?.filter { it.isFile && it.length() > 100L } ?: emptyList()

                if (!username.isNullOrBlank()) {
                    val md5 = md5Hex(username)
                    for (cand in files) {
                        if (cand.name.contains(md5, ignoreCase = true) && tryDecodeAvatarFile(cand)) {
                            return
                        }
                    }
                }

                val ordered = files.sortedWith(
                    compareByDescending<File> { it.name.startsWith("user_") && it.name.endsWith(".png") }
                        .thenByDescending { it.lastModified() }
                )
                for (cand in ordered) {
                    if (tryDecodeAvatarFile(cand)) return
                }
            }
        } catch (t: Throwable) {
            DxLog.d(TAG, "tryLoadAvatarFromMicroMsgDir failed: ${t.message}")
        }
    }

    private fun md5Hex(text: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(text.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) sb.append(String.format(Locale.US, "%02x", b.toInt() and 0xFF))
        return sb.toString()
    }

    fun readWalletBalances(ctx: Context): WalletSnapshot {
        val appCtx = ctx.applicationContext
        val userKey = resolveCurrentAccountKey(appCtx)
        if (!walletCacheHydrated || (userKey.isNotEmpty() && cachedWalletUsername != userKey)) {
            hydrateWalletCacheFromDisk(appCtx, userKey)
        }

        try {
            val cl = hostClassLoader ?: ctx.classLoader
            val (svcInstance, mgr, diag) = obtainWalletCoreServiceAndManager(cl)
            var balanceYuan: Double? = null
            var lqtYuan: Double? = null
            var userInfo: Any? = null
            val cards = ArrayList<Any>()
            val bankcardCls = try {
                Class.forName("com.tencent.mm.plugin.wallet_core.model.Bankcard", false, cl)
            } catch (_: Throwable) {
                null
            }

            if (mgr != null) {

                userInfo = findWalletUserInfoOnManager(mgr)
                if (bankcardCls != null) collectBankcardsFromFields(mgr, bankcardCls, cards)

                if (userInfo == null || cards.isEmpty()) {
                    hydrateManagerViaGetters(mgr, bankcardCls, cards)?.let { foundUi ->
                        if (userInfo == null) userInfo = foundUi
                    }

                    if (userInfo == null) userInfo = findWalletUserInfoOnManager(mgr)
                    if (bankcardCls != null) collectBankcardsFromFields(mgr, bankcardCls, cards)
                }
            }

            if ((userInfo == null || cards.isEmpty()) && svcInstance != null) {
                val (svcUi, svcCards) = probeWalletServiceStorages(svcInstance, bankcardCls)
                if (userInfo == null && svcUi != null) userInfo = svcUi
                for (c in svcCards) {
                    if (cards.none { it === c }) cards.add(c)
                }
            }

            userInfo?.let { ui ->
                val balFen = readNumberField(ui, "field_wallet_balance")?.toLong()
                if (balFen != null && balFen >= 0L) {
                    balanceYuan = balFen / 100.0
                }
                lqtYuan = extractLqtFromUserInfo(ui)
            }

            val seenTypes = LinkedHashSet<String>()
            for (card in cards) {
                val bType = readStringField(card, "field_bankcardType")?.trim()?.uppercase(Locale.US).orEmpty()
                val bName = readStringField(card, "field_bankName")?.trim().orEmpty()
                if (bType.isNotEmpty()) seenTypes.add(bType)
                val amt = extractBankcardBalanceYuan(card)
                if (amt != null) {
                    val isLqtCard = bType == "LQT" || bType == "LQB" ||
                        bName.contains("零钱通") || bName.contains("零錢通") ||
                        bName.contains("Mini Fund", ignoreCase = true)
                    val isCftCard = !isLqtCard && (
                        bType == "CFT" || bType == "BALANCE" ||
                            bName.contains("零钱") || bName.contains("零錢") ||
                            bName.equals("Balance", ignoreCase = true)
                        )
                    when {
                        isLqtCard -> {
                            if (lqtYuan == null || (lqtYuan == 0.0 && amt > 0.0)) lqtYuan = amt
                        }
                        isCftCard -> {
                            if (balanceYuan == null || (balanceYuan == 0.0 && amt > 0.0)) balanceYuan = amt
                        }
                    }
                }
            }

            val liveBal = balanceYuan
            val liveLqt = lqtYuan
            val mergedBal = liveBal ?: uiMirroredBalanceYuan
            val mergedLqt = liveLqt ?: uiMirroredLqtYuan

            if (mergedBal != null || mergedLqt != null) {
                val snap = WalletSnapshot(
                    balanceText = mergedBal?.let { formatMoney(it) } ?: "¥0.00",
                    lqtText = mergedLqt?.let { formatMoney(it) } ?: "¥0.00",
                    loaded = true
                )
                cachedWallet = snap
                if (liveBal != null || liveLqt != null) {
                    saveWalletCacheToDisk(appCtx, userKey, mergedBal, mergedLqt)
                }
                val src = when {
                    liveBal != null && liveLqt != null -> "live-mgr"
                    liveBal != null || liveLqt != null -> "hybrid"
                    else -> "ui-mirror"
                }
                logWalletDiagThrottled(
                    "Wallet balances synced (src=$src, cards=${cards.size}, types=${seenTypes.take(6)}, hasUserInfo=${userInfo != null}, hasBal=${mergedBal != null}, hasLqt=${mergedLqt != null})"
                )
                return snap
            }

            logWalletDiagThrottled(
                "Wallet balances unavailable ($diag, hasUserInfo=${userInfo != null}, cards=${cards.size}, types=${seenTypes.take(6)})",
                warn = true
            )
        } catch (t: Throwable) {
            DxLog.w(TAG, "readWalletBalances failed: ${t.message}")
        }
        return cachedWallet
    }

    fun refreshWalletBalancesAsync(ctx: Context, onUpdated: (WalletSnapshot) -> Unit) {
        val appCtx = ctx.applicationContext
        ioPool.execute {
            val first = readWalletBalances(appCtx)
            mainHandler.post { onUpdated(first) }
            if (!first.loaded) {
                try {
                    Thread.sleep(700L)
                    val retry = readWalletBalances(appCtx)
                    if (retry.loaded) {
                        mainHandler.post { onUpdated(retry) }
                    }
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun mirrorWalletFromActivity(activity: Activity, decor: ViewGroup) {
        val clsName = activity.javaClass.name
        val isWalletPage = clsName.contains("MallIndexUI") ||
            clsName.contains("WalletIndexUI") ||
            clsName.contains("WalletBalanceManagerUI") ||
            clsName.contains("WalletLqtDetailUI") ||
            clsName.contains("UIPageFragmentActivity")
        if (!isWalletPage) return
        val now = SystemClock.uptimeMillis()
        if (now - lastWalletUiScanMs < 900L) return
        lastWalletUiScanMs = now

        try {
            val texts = ArrayList<Pair<android.widget.TextView, String>>(32)
            fun collect(v: android.view.View, depth: Int) {
                if (depth > 14 || v.visibility != android.view.View.VISIBLE) return
                if (v is android.widget.TextView) {
                    val t = v.text?.toString()?.trim()
                    if (!t.isNullOrEmpty() && t.length <= 48) {
                        texts.add(v to t)
                    }
                } else if (v is ViewGroup) {
                    for (i in 0 until v.childCount) {
                        val c = v.getChildAt(i) ?: continue
                        collect(c, depth + 1)
                    }
                }
            }
            collect(decor, 0)
            if (texts.isEmpty()) return

            var foundBal: Double? = null
            var foundLqt: Double? = null
            val currencyRegex = Regex("[¥￥]\\s*(\\d[\\d,]*(?:\\.\\d{1,2})?)")
            val pureNumRegex = Regex("^(\\d[\\d,]*\\.\\d{2})$")

            fun parseNearbyMoney(anchor: android.widget.TextView, anchorText: String, allowBareDecimal: Boolean): Double? {
                currencyRegex.find(anchorText)?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()?.let { return it }
                val p1 = anchor.parent as? ViewGroup ?: return null
                val containers = listOfNotNull(p1, p1.parent as? ViewGroup)
                for (box in containers) {
                    for ((tv, txt) in texts) {
                        if (tv === anchor || !isDescendantOf(tv, box)) continue
                        currencyRegex.find(txt)?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()?.let { return it }
                        if (allowBareDecimal) {
                            pureNumRegex.find(txt)?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()?.let { return it }
                        }
                    }
                }
                return null
            }

            val isBalanceDetail = clsName.contains("WalletBalanceManagerUI")
            val isLqtDetail = clsName.contains("WalletLqtDetailUI")
            for ((tv, txt) in texts) {
                when {
                    txt == "零钱通" || txt == "零錢通" || txt.equals("Mini Fund", ignoreCase = true) ||
                        (isLqtDetail && (txt.contains("总金额") || txt.contains("零钱通"))) -> {
                        if (foundLqt == null) foundLqt = parseNearbyMoney(tv, txt, allowBareDecimal = isLqtDetail)
                    }
                    txt == "零钱" || txt == "零錢" || txt == "我的零钱" || txt.equals("Balance", ignoreCase = true) ||
                        (isBalanceDetail && txt.contains("零钱")) -> {
                        if (foundBal == null) foundBal = parseNearbyMoney(tv, txt, allowBareDecimal = isBalanceDetail)
                    }
                }
            }

            if (foundBal != null || foundLqt != null) {
                val appCtx = activity.applicationContext
                val userKey = resolveCurrentAccountKey(appCtx)
                var changed = false
                if (foundBal != null && foundBal != uiMirroredBalanceYuan) {
                    uiMirroredBalanceYuan = foundBal
                    changed = true
                }
                if (foundLqt != null && foundLqt != uiMirroredLqtYuan) {
                    uiMirroredLqtYuan = foundLqt
                    changed = true
                }
                if (changed) {
                    val curBal = uiMirroredBalanceYuan
                    val curLqt = uiMirroredLqtYuan
                    cachedWallet = WalletSnapshot(
                        balanceText = curBal?.let { formatMoney(it) } ?: cachedWallet.balanceText.takeIf { cachedWallet.loaded } ?: "¥0.00",
                        lqtText = curLqt?.let { formatMoney(it) } ?: cachedWallet.lqtText.takeIf { cachedWallet.loaded } ?: "¥0.00",
                        loaded = true
                    )
                    saveWalletCacheToDisk(appCtx, userKey, curBal, curLqt)
                    DxLog.i(TAG, "Wallet balances mirrored from ${activity.javaClass.simpleName} (hasBal=${foundBal != null}, hasLqt=${foundLqt != null})")
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun isDescendantOf(child: android.view.View, ancestor: ViewGroup): Boolean {
        var cur: android.view.ViewParent? = child.parent
        var hops = 0
        while (cur != null && hops++ < 6) {
            if (cur === ancestor) return true
            cur = cur.parent
        }
        return false
    }

    private fun resolveCurrentAccountKey(ctx: Context): String {
        cachedUsername?.takeIf { it.isNotBlank() }?.let { return it }
        return try {
            val prefs = ctx.getSharedPreferences("com.tencent.mm_preferences", Context.MODE_PRIVATE)
            (prefs.getString("login_weixin_username", null)
                ?: prefs.getString("login_user_name", null)
                ?: "").trim()
        } catch (_: Throwable) {
            ""
        }
    }

    private fun hydrateWalletCacheFromDisk(ctx: Context, userKey: String) {
        walletCacheHydrated = true
        cachedWalletUsername = userKey
        uiMirroredBalanceYuan = null
        uiMirroredLqtYuan = null
        cachedWallet = WalletSnapshot("--", "--", loaded = false)
        try {
            val f = File(ctx.filesDir, WALLET_CACHE_FILE)
            if (!f.isFile) return
            val obj = JSONObject(f.readText(Charsets.UTF_8))
            val savedUser = obj.optString("u", "")
            if (userKey.isNotEmpty() && savedUser.isNotEmpty() && savedUser != userKey) return
            val bal = if (obj.has("bal") && !obj.isNull("bal")) obj.optDouble("bal", Double.NaN).takeIf { !it.isNaN() && it >= 0.0 } else null
            val lqt = if (obj.has("lqt") && !obj.isNull("lqt")) obj.optDouble("lqt", Double.NaN).takeIf { !it.isNaN() && it >= 0.0 } else null
            if (bal != null || lqt != null) {
                uiMirroredBalanceYuan = bal
                uiMirroredLqtYuan = lqt
                cachedWallet = WalletSnapshot(
                    balanceText = bal?.let { formatMoney(it) } ?: "¥0.00",
                    lqtText = lqt?.let { formatMoney(it) } ?: "¥0.00",
                    loaded = true
                )
            }
        } catch (_: Throwable) {
        }
    }

    private fun saveWalletCacheToDisk(ctx: Context, userKey: String, bal: Double?, lqt: Double?) {
        try {
            val obj = JSONObject().put("u", userKey).put("ts", System.currentTimeMillis())
            if (bal != null) obj.put("bal", bal)
            if (lqt != null) obj.put("lqt", lqt)
            File(ctx.filesDir, WALLET_CACHE_FILE).writeText(obj.toString(), Charsets.UTF_8)
        } catch (_: Throwable) {
        }
    }

    private fun logWalletDiagThrottled(msg: String, warn: Boolean = false) {
        val now = SystemClock.uptimeMillis()
        if (now - lastWalletDiagLogMs < 1500L) return
        lastWalletDiagLogMs = now
        if (warn) DxLog.w(TAG, msg) else DxLog.i(TAG, msg)
    }

    fun getCachedWeather(ctx: Context? = null): WeatherSnapshot {
        if (ctx != null && !diskCacheHydrated) {
            hydrateWeatherCacheFromDisk(ctx.applicationContext)
        }
        return cachedWeather
    }

    private const val WEATHER_AUTO_REFRESH_MS = 60L * 60L * 1000L
    internal const val WEATHER_ALERT_COOLDOWN_MS = 3L * 60L * 60L * 1000L

    internal fun shouldTriggerWeatherBannerAlert(
        alert: WeatherAlert?,
        lastShownMs: Long,
        lastAlertKey: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (alert == null) return false
        if (alert.isTest || alert.isExtreme || alert.severity >= 3) return true
        if (lastShownMs <= 0L) return true
        val elapsed = nowMs - lastShownMs
        if (elapsed >= WEATHER_ALERT_COOLDOWN_MS) return true

        val key = "${alert.severity}:${alert.title}"
        val prevSev = lastAlertKey.substringBefore(':').toIntOrNull() ?: 0
        if (alert.severity > prevSev && key != lastAlertKey) return true
        return false
    }

    fun refreshWeatherAsync(ctx: Context, force: Boolean = false, onUpdated: (WeatherSnapshot) -> Unit) {
        val appCtx = ctx.applicationContext
        if (!diskCacheHydrated) {
            hydrateWeatherCacheFromDisk(appCtx)
        }
        val now = System.currentTimeMillis()
        if (!force && cachedWeather.loaded && now - lastWeatherFetchMs < WEATHER_AUTO_REFRESH_MS) {
            mainHandler.post { onUpdated(cachedWeather) }
            return
        }
        if (weatherFetching) {
            if (cachedWeather.loaded) {
                mainHandler.post { onUpdated(cachedWeather) }
            }
            return
        }
        weatherFetching = true

        ioPool.execute {
            try {
                val coords = readAccurateLocationCoords(appCtx)
                if (coords == null) {
                    DxLog.w(TAG, "All 5 location layers returned null; keeping fallback state")
                    if (!cachedWeather.loaded) {
                        val fallback = WeatherSnapshot(0, "未定位", "请允许微信获取定位以同步天气", "未获取定位", WeatherKind.PARTLY_CLOUDY, loaded = false)
                        cachedWeather = fallback
                        mainHandler.post { onUpdated(fallback) }
                    } else {
                        mainHandler.post { onUpdated(cachedWeather) }
                    }
                    return@execute
                }
                val (lat, lon, source) = coords
                val locLabel = reverseGeocodeCityDistrict(appCtx, lat, lon).ifBlank {
                    persistedLocLabel.ifBlank { String.format(Locale.US, "%.2f°N %.2f°E", lat, lon) }
                }
                val urlStr = String.format(
                    Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                        "&current=temperature_2m,weather_code,wind_speed_10m,wind_gusts_10m,precipitation" +
                        "&hourly=temperature_2m,precipitation_probability,weather_code,wind_gusts_10m" +
                        "&daily=temperature_2m_max,temperature_2m_min&forecast_days=2&timezone=auto",
                    lat, lon
                )
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6500
                    readTimeout = 6500
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "WeChat-DX-DLUI/1.0")
                }
                try {
                    if (conn.responseCode == 200) {
                        val body = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
                        val rootJson = JSONObject(body)
                        val current = rootJson.optJSONObject("current")
                        if (current != null) {
                            val temp = kotlin.math.round(current.optDouble("temperature_2m", 0.0)).toInt()
                            val code = current.optInt("weather_code", 0)
                            val windKmh = kotlin.math.round(current.optDouble("wind_speed_10m", 0.0)).toInt().coerceAtLeast(0)
                            val gustKmh = kotlin.math.round(current.optDouble("wind_gusts_10m", 0.0)).toInt().coerceAtLeast(windKmh)
                            val curPrecipMm = current.optDouble("precipitation", 0.0)
                            val (cond, kind, tip) = mapWmoWeather(code, temp)

                            val parsedSeries = parseOpenMeteoForecast(rootJson, temp, code, windKmh, gustKmh, curPrecipMm)
                            val seismicAlert = checkRecentSeismicTsunamiHazard(lat, lon)
                            val prevAlert = cachedWeather.alert
                            val nextAlert = seismicAlert ?: parsedSeries.alert
                            val seq = if (nextAlert != null &&
                                (prevAlert == null || prevAlert.title != nextAlert.title || prevAlert.detail != nextAlert.detail)
                            ) {
                                alertSeqCounter.incrementAndGet()
                            } else {
                                cachedWeather.alertSeq
                            }

                            val snap = WeatherSnapshot(
                                tempC = temp,
                                condition = cond,
                                advisory = tip,
                                locationLabel = locLabel,
                                kind = kind,
                                loaded = true,
                                hourlyTemps = parsedSeries.hourlyTemps,
                                todayMinC = parsedSeries.todayMinC,
                                todayMaxC = parsedSeries.todayMaxC,
                                windKmh = windKmh,
                                precipProbPct = parsedSeries.maxPrecipProbPct,
                                alert = nextAlert,
                                alertSeq = seq
                            )
                            cachedWeather = snap
                            lastWeatherFetchMs = System.currentTimeMillis()

                            val isHardwareOrWeChat = !source.startsWith("IP:")
                            if (isHardwareOrWeChat || !isValidCoord(persistedLat, persistedLon)) {
                                persistedLat = lat
                                persistedLon = lon
                                persistedLocLabel = locLabel
                            }
                            saveWeatherCacheToDisk(appCtx, lat, lon, snap)
                            DxLog.i(
                                TAG,
                                String.format(
                                    Locale.US,
                                    "Live weather synced (%s, %.2f,%.2f, %s): %d°C %s (code=%d, pts=%d, alert=%s)",
                                    source, lat, lon, locLabel, temp, cond, code,
                                    snap.hourlyTemps.size, snap.alert?.title ?: "none"
                                )
                            )
                            mainHandler.post { onUpdated(snap) }
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (t: Throwable) {
                DxLog.w(TAG, "refreshWeatherAsync failed: ${t.message}")
                if (cachedWeather.loaded) {
                    mainHandler.post { onUpdated(cachedWeather) }
                }
            } finally {
                weatherFetching = false
            }
        }
    }

    private fun hydrateWeatherCacheFromDisk(ctx: Context) {
        diskCacheHydrated = true
        try {
            val f = File(ctx.filesDir, WEATHER_CACHE_FILE)
            if (!f.isFile) return
            val obj = JSONObject(f.readText(Charsets.UTF_8))
            val lat = obj.optDouble("lat", Double.NaN)
            val lon = obj.optDouble("lon", Double.NaN)
            val locLabel = obj.optString("locLabel", "")
            if (isValidCoord(lat, lon)) {
                persistedLat = lat
                persistedLon = lon
                persistedLocLabel = locLabel
            }
            val updatedAt = obj.optLong("updatedAtMs", 0L)
            val temp = obj.optInt("tempC", Int.MIN_VALUE)
            val cond = obj.optString("condition", "")
            val tip = obj.optString("advisory", "")
            val kindName = obj.optString("kind", WeatherKind.PARTLY_CLOUDY.name)
            val kind = try { WeatherKind.valueOf(kindName) } catch (_: Throwable) { WeatherKind.PARTLY_CLOUDY }
            if (temp != Int.MIN_VALUE && cond.isNotBlank() && locLabel.isNotBlank()) {
                val ageMs = System.currentTimeMillis() - updatedAt
                if (ageMs in 0..(12 * 60 * 60 * 1000L)) {
                    val pts = ArrayList<HourlyTempPoint>()
                    obj.optJSONArray("hourlyTemps")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val itObj = arr.optJSONObject(i) ?: continue
                            val hl = itObj.optString("h", "")
                            if (hl.isNotEmpty()) {
                                pts.add(HourlyTempPoint(hl, itObj.optInt("t", temp)))
                            }
                        }
                    }
                    val alertObj = obj.optJSONObject("alert")
                    val cachedAlert = if (alertObj != null && alertObj.optString("title").isNotBlank()) {
                        val sev = alertObj.optInt("severity", 1)
                        WeatherAlert(
                            title = alertObj.optString("title"),
                            detail = alertObj.optString("detail"),
                            severity = sev,
                            isTest = false,
                            isExtreme = alertObj.optBoolean("isExtreme", sev >= 3)
                        )
                    } else {
                        null
                    }
                    cachedWeather = WeatherSnapshot(
                        tempC = temp,
                        condition = cond,
                        advisory = tip,
                        locationLabel = locLabel,
                        kind = kind,
                        loaded = true,
                        hourlyTemps = pts,
                        todayMinC = obj.optInt("todayMinC", temp),
                        todayMaxC = obj.optInt("todayMaxC", temp),
                        windKmh = obj.optInt("windKmh", 0),
                        precipProbPct = obj.optInt("precipProbPct", 0),
                        alert = cachedAlert,
                        alertSeq = if (cachedAlert != null) alertSeqCounter.incrementAndGet() else 0L
                    )

                    if (ageMs < WEATHER_AUTO_REFRESH_MS && pts.size >= 6) {
                        lastWeatherFetchMs = updatedAt
                    }
                    DxLog.i(TAG, "Hydrated cached weather from disk: ${temp}°C $cond ($locLabel, pts=${pts.size})")
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun saveWeatherCacheToDisk(ctx: Context, lat: Double, lon: Double, snap: WeatherSnapshot) {
        try {
            val ptsArr = org.json.JSONArray()
            for (pt in snap.hourlyTemps) {
                ptsArr.put(JSONObject().put("h", pt.hourLabel).put("t", pt.tempC))
            }
            val obj = JSONObject()
                .put("lat", lat)
                .put("lon", lon)
                .put("locLabel", snap.locationLabel)
                .put("tempC", snap.tempC)
                .put("condition", snap.condition)
                .put("advisory", snap.advisory)
                .put("kind", snap.kind.name)
                .put("todayMinC", snap.todayMinC)
                .put("todayMaxC", snap.todayMaxC)
                .put("windKmh", snap.windKmh)
                .put("precipProbPct", snap.precipProbPct)
                .put("hourlyTemps", ptsArr)
                .put("updatedAtMs", System.currentTimeMillis())
            val a = snap.alert
            if (a != null && !a.isTest) {
                obj.put(
                    "alert",
                    JSONObject()
                        .put("title", a.title)
                        .put("detail", a.detail)
                        .put("severity", a.severity)
                        .put("isExtreme", a.isExtreme)
                )
            }
            File(ctx.filesDir, WEATHER_CACHE_FILE).writeText(obj.toString(), Charsets.UTF_8)
        } catch (_: Throwable) {
        }
    }

    private data class ParsedForecastExtras(
        val hourlyTemps: List<HourlyTempPoint>,
        val todayMinC: Int,
        val todayMaxC: Int,
        val maxPrecipProbPct: Int,
        val alert: WeatherAlert?
    )

    private fun parseOpenMeteoForecast(
        rootJson: JSONObject,
        curTempC: Int,
        curCode: Int,
        curWindKmh: Int,
        curGustKmh: Int,
        curPrecipMm: Double
    ): ParsedForecastExtras {
        val daily = rootJson.optJSONObject("daily")
        val dailyMinArr = daily?.optJSONArray("temperature_2m_min")
        val dailyMaxArr = daily?.optJSONArray("temperature_2m_max")
        var minC = if (dailyMinArr != null && dailyMinArr.length() > 0) {
            kotlin.math.round(dailyMinArr.optDouble(0, curTempC.toDouble())).toInt()
        } else curTempC
        var maxC = if (dailyMaxArr != null && dailyMaxArr.length() > 0) {
            kotlin.math.round(dailyMaxArr.optDouble(0, curTempC.toDouble())).toInt()
        } else curTempC

        val hourly = rootJson.optJSONObject("hourly")
        val times = hourly?.optJSONArray("time")
        val temps = hourly?.optJSONArray("temperature_2m")
        val probs = hourly?.optJSONArray("precipitation_probability")
        val codes = hourly?.optJSONArray("weather_code")
        val gusts = hourly?.optJSONArray("wind_gusts_10m")

        val points = ArrayList<HourlyTempPoint>(8)
        val curHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        var maxProb12h = 0
        var maxGust12h = curGustKmh
        val next12hCodes = ArrayList<Int>(12)
        val next12hTemps = ArrayList<Int>(12)

        if (times != null && temps != null && times.length() >= 8) {

            val startIdx = curHour.coerceIn(0, (times.length() - 1).coerceAtLeast(0))
            for (offset in 0 until 12) {
                val idx = startIdx + offset
                if (idx >= temps.length()) break
                val tVal = kotlin.math.round(temps.optDouble(idx, curTempC.toDouble())).toInt()
                next12hTemps.add(tVal)
                if (probs != null && idx < probs.length()) {
                    maxProb12h = maxOf(maxProb12h, probs.optInt(idx, 0))
                }
                if (gusts != null && idx < gusts.length()) {
                    maxGust12h = maxOf(maxGust12h, kotlin.math.round(gusts.optDouble(idx, 0.0)).toInt())
                }
                if (codes != null && idx < codes.length()) {
                    next12hCodes.add(codes.optInt(idx, curCode))
                }
            }

            for (step in 0 until 6) {
                val idx = (startIdx + step * 4).coerceAtMost(temps.length() - 1)
                val tVal = if (step == 0) curTempC else kotlin.math.round(temps.optDouble(idx, curTempC.toDouble())).toInt()
                val rawTime = times.optString(idx, "")
                val label = if (step == 0) {
                    "现在"
                } else {
                    val tPart = rawTime.substringAfter("T", "")
                    if (tPart.length >= 2) "${tPart.substring(0, 2)}时" else "+${step * 4}h"
                }
                points.add(HourlyTempPoint(label, tVal))
                if (tVal < minC) minC = tVal
                if (tVal > maxC) maxC = tVal
            }
        }

        val alert = detectAbnormalWeatherAlert(
            curTempC = curTempC,
            todayMinC = minC,
            todayMaxC = maxC,
            curCode = curCode,
            curWindKmh = curWindKmh,
            maxGust12hKmh = maxGust12h,
            curPrecipMm = curPrecipMm,
            maxPrecipProb12h = maxProb12h,
            next12hCodes = next12hCodes,
            next12hTemps = next12hTemps
        )
        return ParsedForecastExtras(points, minC, maxC, maxProb12h, alert)
    }

    internal fun detectAbnormalWeatherAlert(
        curTempC: Int,
        todayMinC: Int,
        todayMaxC: Int,
        curCode: Int,
        curWindKmh: Int,
        maxGust12hKmh: Int,
        curPrecipMm: Double,
        maxPrecipProb12h: Int,
        next12hCodes: List<Int> = emptyList(),
        next12hTemps: List<Int> = emptyList()
    ): WeatherAlert? {
        val allCodes = listOf(curCode) + next12hCodes
        val tempDrop12h = if (next12hTemps.isNotEmpty()) curTempC - (next12hTemps.minOrNull() ?: curTempC) else 0
        return when {
            maxGust12hKmh >= 90 || curWindKmh >= 62 -> WeatherAlert(
                title = "台风/狂风红色预警",
                detail = "预计出现极端狂风（阵风达${maxGust12hKmh}km/h），请立即停留在安全室内并远离窗户",
                severity = 3,
                isExtreme = true
            )
            curPrecipMm >= 30.0 -> WeatherAlert(
                title = "特大暴雨红色预警",
                detail = "小时强降水超过30mm，请警惕内涝滑坡并立即转移至安全高处",
                severity = 3,
                isExtreme = true
            )
            allCodes.any { it == 96 || it == 99 } -> WeatherAlert(
                title = "强雷暴冰雹预警",
                detail = "预计未来12小时有强对流雷暴伴冰雹，请减少外出并注意防雷避险",
                severity = 2
            )
            allCodes.any { it == 95 } -> WeatherAlert(
                title = "雷电强对流预警",
                detail = "当前或未来12小时有雷阵雨天气，出行请远离空旷高处",
                severity = 2
            )
            allCodes.any { it == 66 || it == 67 } -> WeatherAlert(
                title = "冻雨结冰预警",
                detail = "出现冻雨天气，道路湿滑易结冰，驾车与步行务必减速慢行",
                severity = 2
            )
            allCodes.any { it == 65 || it == 82 } || curPrecipMm >= 6.0 -> WeatherAlert(
                title = "强降雨预警",
                detail = "短时降水量较大（降水概率${maxPrecipProb12h}%），低洼路段注意积水防滑",
                severity = 2
            )
            allCodes.any { it == 75 || it == 86 } -> WeatherAlert(
                title = "强降雪预警",
                detail = "强降雪导致道路积雪湿滑，请注意防寒保暖与出行安全",
                severity = 2
            )
            maxGust12hKmh >= 55 || curWindKmh >= 42 -> WeatherAlert(
                title = "大风蓝色预警",
                detail = "阵风可达${maxGust12hKmh}km/h，请关好门窗并远离高空广告牌",
                severity = 2
            )
            curTempC >= 37 || todayMaxC >= 37 -> WeatherAlert(
                title = "高温橙色预警",
                detail = "最高气温达${maxOf(curTempC, todayMaxC)}°C，午后尽量减少户外活动并及时补水",
                severity = 2
            )
            curTempC <= -10 || todayMinC <= -12 -> WeatherAlert(
                title = "寒潮严寒预警",
                detail = "最低气温降至${minOf(curTempC, todayMinC)}°C，户外注意防冻保暖",
                severity = 2
            )
            tempDrop12h >= 10 -> WeatherAlert(
                title = "剧烈降温提醒",
                detail = "未来12小时降温幅度达${tempDrop12h}°C，请及时增添衣物防着凉",
                severity = 1
            )
            curTempC >= 35 || todayMaxC >= 35 -> WeatherAlert(
                title = "高温黄色提醒",
                detail = "今日最高${maxOf(curTempC, todayMaxC)}°C，户外注意防晒防暑",
                severity = 1
            )
            allCodes.any { it == 45 || it == 48 } -> WeatherAlert(
                title = "大雾低能见度提醒",
                detail = "局部有浓雾或冻雾，能见度较低，出行请开启雾灯谨慎驾驶",
                severity = 1
            )
            maxGust12hKmh >= 42 -> WeatherAlert(
                title = "大风提醒",
                detail = "未来12小时阵风约${maxGust12hKmh}km/h，外出注意防风",
                severity = 1
            )
            else -> null
        }
    }

    private fun checkRecentSeismicTsunamiHazard(lat: Double, lon: Double): WeatherAlert? {
        return try {
            val cal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
            cal.add(Calendar.HOUR_OF_DAY, -3)
            val startIso = String.format(
                Locale.US,
                "%04d-%02d-%02dT%02d:%02d:%02d",
                cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH),
                cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), cal.get(Calendar.SECOND)
            )
            val urlStr = String.format(
                Locale.US,
                "https://earthquake.usgs.gov/fdsnws/event/1/query?format=geojson&starttime=%s&latitude=%.3f&longitude=%.3f&maxradiuskm=300&minmagnitude=5.0&limit=1",
                startIso, lat, lon
            )
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 2500
                readTimeout = 2500
                requestMethod = "GET"
                setRequestProperty("User-Agent", "WeChat-DX-DLUI/1.0")
            }
            try {
                if (conn.responseCode != 200) return null
                val body = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
                val feats = JSONObject(body).optJSONArray("features") ?: return null
                if (feats.length() == 0) return null
                val props = feats.optJSONObject(0)?.optJSONObject("properties") ?: return null
                val mag = props.optDouble("mag", 0.0)
                val place = props.optString("place", "周边区域")
                val tsunami = props.optInt("tsunami", 0) == 1
                if (tsunami) {
                    WeatherAlert(
                        title = "海啸地震红色预警",
                        detail = String.format(Locale.US, "附近海域监测到 M%.1f 地震并伴海啸风险（%s），请立即撤离至高地", mag, place),
                        severity = 3,
                        isExtreme = true
                    )
                } else if (mag >= 5.0) {
                    WeatherAlert(
                        title = "地震紧急预警",
                        detail = String.format(Locale.US, "周边300km内发生 M%.1f 地震（%s），请注意余震与应急避险", mag, place),
                        severity = 3,
                        isExtreme = true
                    )
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        } catch (_: Throwable) {
            null
        }
    }

    @Volatile private var lastWeChatPickupScanMs: Long = 0L

    fun scanRecentWeChatPickupCodesAsync(ctx: Context, force: Boolean = false, onImported: (Int) -> Unit = {}) {
        val now = System.currentTimeMillis()
        if (!force && (now - lastWeChatPickupScanMs) < 90_000L) return
        lastWeChatPickupScanMs = now
        val appCtx = ctx.applicationContext
        ioPool.execute {
            var addedCount = 0
            try {
                val (db, rawQuery) = obtainContactDbAndRawQuery() ?: return@execute
                val startMs = now - 3L * 24L * 3600L * 1000L
                val sql = "SELECT talker, content FROM message WHERE createTime >= $startMs AND " +
                    "(content LIKE '%取件码%' OR content LIKE '%取货码%' OR content LIKE '%驿站%' OR content LIKE '%丰巢%' OR content LIKE '%快递柜%') " +
                    "ORDER BY createTime DESC LIMIT 40"
                val cursor = rawQuery.invoke(db, sql, null) as? android.database.Cursor
                cursor?.use { c ->
                    while (c.moveToNext()) {
                        val content = c.getString(1).orEmpty()
                        val cleaned = content
                            .replace(Regex("<[^>]+>"), " ")
                            .replace(Regex("\\s+"), " ")
                            .trim()
                        val parsed = com.example.dx.feature.personal.PickupCodeParser.parse(cleaned) ?: continue
                        val (_, added) = com.example.dx.feature.personal.PersonalDataStore.addOrMergePickupCode(
                            context = appCtx,
                            code = parsed.code,
                            station = parsed.station,
                            carrier = parsed.carrier,
                            source = "wechat",
                            rawText = parsed.summary
                        )
                        if (added) addedCount++
                    }
                }
            } catch (t: Throwable) {
                DxLog.d(TAG, "scanRecentWeChatPickupCodesAsync skipped: ${t.message}")
            }
            if (addedCount > 0) {
                DxLog.i(TAG, "Captured $addedCount new pickup code(s) from WeChat messages")
                mainHandler.post { onImported(addedCount) }
            }
        }
    }

    fun triggerTestWeatherAlert(ctx: Context? = null): WeatherSnapshot {
        val current = getCachedWeather(ctx)
        val realBase = preTestWeatherBackup ?: current.takeUnless { it.alert?.isTest == true } ?: current.copy(alert = null)
        preTestWeatherBackup = realBase
        val seq = alertSeqCounter.incrementAndGet()
        val loc = realBase.locationLabel.takeIf { it.isNotBlank() && it != "定位中" } ?: "当前区域"
        val testAlert = WeatherAlert(
            title = "强对流大风预警(测试)",
            detail = "${loc}未来2小时阵风7级伴短时强降雨，外出注意避风防滑",
            severity = 2,
            isTest = true
        )
        val snap = realBase.copy(alert = testAlert, alertSeq = seq)
        cachedWeather = snap
        DxLog.i(TAG, "Triggered test weather alert seq=$seq: ${testAlert.title}")
        return snap
    }

    fun clearTestWeatherAlert(): WeatherSnapshot {
        val backup = preTestWeatherBackup
        preTestWeatherBackup = null
        if (backup != null) {
            cachedWeather = backup
            return backup
        }
        val cur = cachedWeather
        if (cur.alert?.isTest == true) {
            val cleaned = cur.copy(alert = null)
            cachedWeather = cleaned
            return cleaned
        }
        return cur
    }

    fun getCachedCashflow(ctx: Context? = null): CashflowSnapshot {
        if (ctx != null) {
            val appCtx = ctx.applicationContext
            val userKey = resolveCurrentAccountKey(appCtx)
            if (!cashflowCacheHydrated || (userKey.isNotEmpty() && cachedCashflowUser != userKey)) {
                hydrateCashflowCacheFromDisk(appCtx, userKey)
            }
        }
        return cachedCashflow
    }

    fun refreshCashflowAsync(ctx: Context, force: Boolean = false, onUpdated: (CashflowSnapshot) -> Unit) {
        val appCtx = ctx.applicationContext
        val userKey = resolveCurrentAccountKey(appCtx)
        if (!cashflowCacheHydrated || (userKey.isNotEmpty() && cachedCashflowUser != userKey)) {
            hydrateCashflowCacheFromDisk(appCtx, userKey)
        }
        val now = System.currentTimeMillis()
        if (!force && cachedCashflow.loaded && (now - lastCashflowFetchMs) < 120_000L) {
            mainHandler.post { onUpdated(cachedCashflow) }
            return
        }
        if (cashflowFetching) {
            if (cachedCashflow.loaded) mainHandler.post { onUpdated(cachedCashflow) }
            return
        }
        cashflowFetching = true
        ioPool.execute {
            try {
                val snap = queryRealWeChatCashflow7d()
                if (snap != null) {
                    cachedCashflow = snap
                    lastCashflowFetchMs = System.currentTimeMillis()
                    saveCashflowCacheToDisk(appCtx, userKey, snap)
                    DxLog.i(
                        TAG,
                        String.format(
                            Locale.US,
                            "7d cashflow synced: tx=%d, income=%.2f, expense=%.2f",
                            snap.txCount, snap.totalIncomeYuan, snap.totalExpenseYuan
                        )
                    )
                    mainHandler.post { onUpdated(snap) }
                } else {
                    mainHandler.post { onUpdated(cachedCashflow) }
                }
            } catch (t: Throwable) {
                DxLog.w(TAG, "refreshCashflowAsync failed: ${t.message}")
                mainHandler.post { onUpdated(cachedCashflow) }
            } finally {
                cashflowFetching = false
            }
        }
    }

    private fun buildEmptyCashflow7d(loaded: Boolean): CashflowSnapshot {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val pts = ArrayList<DailyCashflowPoint>(7)
        for (i in 6 downTo 0) {
            val dCal = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -i) }
            val label = if (i == 0) "今日" else "${dCal.get(Calendar.DAY_OF_MONTH)}日"
            pts.add(DailyCashflowPoint(label, 0.0, 0.0))
        }
        return CashflowSnapshot(pts, 0.0, 0.0, 0, loaded)
    }

    private fun queryRealWeChatCashflow7d(): CashflowSnapshot? {
        val (db, rawQuery) = obtainContactDbAndRawQuery() ?: return null
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val todayStartMs = cal.timeInMillis
        val startMs = todayStartMs - 6L * 24L * 3600L * 1000L

        val dayStarts = LongArray(7) { idx -> startMs + idx * 24L * 3600L * 1000L }
        val dayLabels = Array(7) { idx ->
            if (idx == 6) "今日"
            else {
                val c = Calendar.getInstance().apply { timeInMillis = dayStarts[idx] }
                "${c.get(Calendar.DAY_OF_MONTH)}日"
            }
        }
        val incomes = DoubleArray(7)
        val expenses = DoubleArray(7)
        var txCount = 0

        val sql = "SELECT createTime, type, isSend, talker, content FROM message " +
            "WHERE createTime >= $startMs AND (" +
            "talker = 'gh_3dfda90e39d6' OR type = 419430449 OR type = 436207665" +
            ") ORDER BY createTime ASC LIMIT 600"

        try {
            val cursor = rawQuery.invoke(db, sql, null) as? android.database.Cursor ?: return null
            cursor.use { c ->
                while (c.moveToNext()) {
                    val ts = c.getLong(0)
                    val msgType = c.getInt(1)
                    val isSend = c.getInt(2)
                    val talker = c.getString(3).orEmpty()
                    val content = c.getString(4).orEmpty()
                    val parsed = parseWeChatPayMessageAmount(talker, msgType, isSend, content) ?: continue
                    val dayIdx = ((ts - startMs) / (24L * 3600L * 1000L)).toInt().coerceIn(0, 6)
                    if (parsed.first) {
                        incomes[dayIdx] += parsed.second
                    } else {
                        expenses[dayIdx] += parsed.second
                    }
                    txCount++
                }
            }
        } catch (t: Throwable) {
            DxLog.w(TAG, "queryRealWeChatCashflow7d SQL error: ${t.message}")
            return null
        }

        val pts = (0 until 7).map { i ->
            DailyCashflowPoint(dayLabels[i], incomes[i], expenses[i])
        }
        return CashflowSnapshot(
            days = pts,
            totalIncomeYuan = incomes.sum(),
            totalExpenseYuan = expenses.sum(),
            txCount = txCount,
            loaded = true
        )
    }

    internal fun parseWeChatPayMessageAmount(
        talker: String,
        msgType: Int,
        isSend: Int,
        content: String
    ): Pair<Boolean, Double>? {
        if (content.isBlank()) return null

        val feeTag = Regex("<feedesc>(?:<!\\[CDATA\\[)?\\s*[¥￥]?\\s*([\\d,]+(?:\\.\\d{1,2})?)").find(content)
            ?.groupValues?.getOrNull(1)
        val yenMatch = feeTag ?: Regex("[¥￥]\\s*([\\d,]+(?:\\.\\d{1,2})?)").find(content)
            ?.groupValues?.getOrNull(1)
        val yuan = yenMatch?.replace(",", "")?.toDoubleOrNull() ?: return null
        if (yuan <= 0.0 || yuan > 5_000_000.0) return null

        if (talker == "gh_3dfda90e39d6") {

            if (content.contains("免费提现") || content.contains("记账本") || content.contains("支付分") || content.contains("安全提醒")) {
                return null
            }
            val isIncome = content.contains("收款到账") ||
                content.contains("二维码收款") ||
                content.contains("收款通知") ||
                content.contains("退款到账") ||
                content.contains("退款成功") ||
                content.contains("退回通知") ||
                content.contains("入账通知") ||
                content.contains("收款金额")
            val isExpense = !isIncome && (
                content.contains("支付凭证") ||
                    content.contains("付款金额") ||
                    content.contains("支付成功") ||
                    content.contains("扣费凭证") ||
                    content.contains("自动扣费") ||
                    content.contains("消费") ||
                    content.contains("付款")
                )
            return when {
                isIncome -> true to yuan
                isExpense -> false to yuan
                else -> null
            }
        }

        if (msgType == 419430449) {
            val subType = Regex("<paysubtype>(\\d+)</paysubtype>").find(content)?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (subType != null && subType != 1) return null
            return (isSend == 0) to yuan
        }

        return null
    }

    private fun hydrateCashflowCacheFromDisk(ctx: Context, userKey: String) {
        cashflowCacheHydrated = true
        cachedCashflowUser = userKey
        try {
            val f = File(ctx.filesDir, CASHFLOW_CACHE_FILE)
            if (!f.isFile) return
            val obj = JSONObject(f.readText(Charsets.UTF_8))
            val savedUser = obj.optString("user", "")
            if (userKey.isNotEmpty() && savedUser.isNotEmpty() && savedUser != userKey) return
            val arr = obj.optJSONArray("days") ?: return
            if (arr.length() != 7) return
            val pts = ArrayList<DailyCashflowPoint>(7)
            for (i in 0 until 7) {
                val d = arr.optJSONObject(i) ?: return
                pts.add(DailyCashflowPoint(d.optString("l", ""), d.optDouble("in", 0.0), d.optDouble("out", 0.0)))
            }
            cachedCashflow = CashflowSnapshot(
                days = pts,
                totalIncomeYuan = obj.optDouble("totalIn", 0.0),
                totalExpenseYuan = obj.optDouble("totalOut", 0.0),
                txCount = obj.optInt("txCount", 0),
                loaded = true
            )
            lastCashflowFetchMs = obj.optLong("updatedAtMs", 0L)
        } catch (_: Throwable) {
        }
    }

    private fun saveCashflowCacheToDisk(ctx: Context, userKey: String, snap: CashflowSnapshot) {
        try {
            val arr = org.json.JSONArray()
            for (pt in snap.days) {
                arr.put(JSONObject().put("l", pt.dayLabel).put("in", pt.incomeYuan).put("out", pt.expenseYuan))
            }
            val obj = JSONObject()
                .put("user", userKey)
                .put("totalIn", snap.totalIncomeYuan)
                .put("totalOut", snap.totalExpenseYuan)
                .put("txCount", snap.txCount)
                .put("days", arr)
                .put("updatedAtMs", System.currentTimeMillis())
            File(ctx.filesDir, CASHFLOW_CACHE_FILE).writeText(obj.toString(), Charsets.UTF_8)
        } catch (_: Throwable) {
        }
    }

    private fun readAccurateLocationCoords(ctx: Context): Triple<Double, Double, String>? {
        val lm = try { ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager } catch (_: Throwable) { null }

        if (lm != null) {
            try {
                val providers = ArrayList<String>()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    providers.add(LocationManager.FUSED_PROVIDER)
                }
                providers.add(LocationManager.GPS_PROVIDER)
                providers.add(LocationManager.NETWORK_PROVIDER)
                providers.add(LocationManager.PASSIVE_PROVIDER)

                var bestLoc: Location? = null
                var bestProv = "LocationManager"
                for (p in providers) {
                    val loc = try {
                        @Suppress("MissingPermission")
                        lm.getLastKnownLocation(p)
                    } catch (_: Throwable) {
                        null
                    }
                    if (loc != null && isValidCoord(loc.latitude, loc.longitude)) {
                        if (bestLoc == null || loc.time > bestLoc.time) {
                            bestLoc = loc
                            bestProv = "LM:$p"
                        }
                    }
                }
                if (bestLoc != null) {
                    return Triple(bestLoc.latitude, bestLoc.longitude, bestProv)
                }
            } catch (t: Throwable) {
                DxLog.d(TAG, "LocationManager lastKnown probe skipped: ${t.message}")
            }
        }

        readWeChatLocationGeo(ctx)?.let { return it }

        if (lm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val activeProviders = ArrayList<String>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                activeProviders.add(LocationManager.FUSED_PROVIDER)
            }
            activeProviders.add(LocationManager.NETWORK_PROVIDER)
            activeProviders.add(LocationManager.GPS_PROVIDER)
            for (p in activeProviders) {
                try {
                    if (!lm.isProviderEnabled(p)) continue
                    val ref = AtomicReference<Location?>(null)
                    val latch = CountDownLatch(1)
                    val cancel = CancellationSignal()
                    @Suppress("MissingPermission")
                    lm.getCurrentLocation(p, cancel, { r -> r.run() }) { loc ->
                        ref.set(loc)
                        latch.countDown()
                    }
                    if (!latch.await(3500L, TimeUnit.MILLISECONDS)) {
                        cancel.cancel()
                    }
                    val loc = ref.get()
                    if (loc != null && isValidCoord(loc.latitude, loc.longitude)) {
                        return Triple(loc.latitude, loc.longitude, "LM-Active:$p")
                    }
                } catch (_: Throwable) {
                }
            }
        }

        if (isValidCoord(persistedLat, persistedLon)) {
            return Triple(persistedLat, persistedLon, "DiskGPS")
        }

        readIpGeolocationCoords()?.let { return it }

        return null
    }

    private fun readWeChatLocationGeo(ctx: Context): Triple<Double, Double, String>? {
        return try {
            val cl = hostClassLoader ?: ctx.classLoader
            val candidates = findClassesForTag("LocationGeo")
            for (clsName in candidates) {
                val cls = try { Class.forName(clsName, false, cl) } catch (_: Throwable) { continue }
                val getter = cls.declaredMethods.firstOrNull { m ->
                    Modifier.isStatic(m.modifiers) && m.parameterTypes.isEmpty() && m.returnType == cls
                } ?: continue
                getter.isAccessible = true
                val instance = getter.invoke(null) ?: continue
                val vals = ArrayList<Double>()
                var cur: Class<*>? = cls
                while (cur != null && cur != Any::class.java) {
                    for (f in cur.declaredFields) {
                        if (Modifier.isStatic(f.modifiers)) continue
                        if (f.type == Double::class.javaPrimitiveType || f.type == Float::class.javaPrimitiveType) {
                            f.isAccessible = true
                            val v = (f.get(instance) as? Number)?.toDouble() ?: continue
                            if (!v.isNaN() && !v.isInfinite() && v != 0.0 && kotlin.math.abs(v - kotlin.math.round(v)) > 0.0001) {
                                vals.add(v)
                            }
                        }
                    }
                    cur = cur.superclass
                }
                for (i in 0 until vals.size - 1) {
                    val a = vals[i]; val b = vals[i + 1]
                    if (isChinaOrGlobalLat(a) && isChinaOrGlobalLon(b)) return Triple(a, b, "LocationGeo")
                    if (isChinaOrGlobalLat(b) && isChinaOrGlobalLon(a)) return Triple(b, a, "LocationGeo")
                }
            }
            null
        } catch (t: Throwable) {
            DxLog.d(TAG, "LocationGeo fallback skipped: ${t.message}")
            null
        }
    }

    private fun readIpGeolocationCoords(): Triple<Double, Double, String>? {
        val endpoints = listOf(
            "https://ipwho.is/" to ("latitude" to "longitude"),
            "https://ipapi.co/json/" to ("latitude" to "longitude")
        )
        for ((urlStr, keys) in endpoints) {
            try {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4500
                    readTimeout = 4500
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "WeChat-DX-M3/1.0")
                }
                try {
                    if (conn.responseCode == 200) {
                        val body = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
                        val obj = JSONObject(body)
                        val lat = obj.optDouble(keys.first, Double.NaN)
                        val lon = obj.optDouble(keys.second, Double.NaN)
                        if (isValidCoord(lat, lon)) {
                            return Triple(lat, lon, "IP:geo")
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (_: Throwable) {
            }
        }
        return null
    }

    private fun isValidCoord(lat: Double, lon: Double): Boolean =
        !lat.isNaN() && !lon.isNaN() && lat in -85.0..85.0 && lon in -180.0..180.0 &&
            (kotlin.math.abs(lat) > 0.5 || kotlin.math.abs(lon) > 0.5)

    private fun isChinaOrGlobalLat(v: Double): Boolean = v in 3.0..55.0 || v in -55.0..-3.0
    private fun isChinaOrGlobalLon(v: Double): Boolean = v in 72.0..136.0 || v in -175.0..-60.0

    private fun reverseGeocodeCityDistrict(ctx: Context, lat: Double, lon: Double): String {

        try {
            if (Geocoder.isPresent()) {
                val geo = Geocoder(ctx, Locale.SIMPLIFIED_CHINESE)
                @Suppress("DEPRECATION")
                val list = geo.getFromLocation(lat, lon, 1)
                val addr = list?.firstOrNull()
                if (addr != null) {
                    val city = addr.locality?.trim().orEmpty()
                    val district = addr.subLocality?.trim().orEmpty()
                    val formatted = formatCityDistrict(city, district)
                    if (formatted.isNotEmpty()) return formatted
                }
            }
        } catch (_: Throwable) {
        }

        try {
            val urlStr = String.format(
                Locale.US,
                "https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=%.4f&longitude=%.4f&localityLanguage=zh",
                lat, lon
            )
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "WeChat-DX-M3/1.0")
            }
            try {
                if (conn.responseCode == 200) {
                    val body = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
                    val obj = JSONObject(body)
                    val city = obj.optString("city").trim()
                    val locality = obj.optString("locality").trim()
                    val formatted = formatCityDistrict(city, locality)
                    if (formatted.isNotEmpty()) return formatted
                }
            } finally {
                conn.disconnect()
            }
        } catch (_: Throwable) {
        }

        try {
            val urlStr = String.format(
                Locale.US,
                "https://nominatim.openstreetmap.org/reverse?format=json&lat=%.4f&lon=%.4f&zoom=12&accept-language=zh-CN",
                lat, lon
            )
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "WeChat-DX-M3/1.0")
            }
            try {
                if (conn.responseCode == 200) {
                    val body = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
                    val addr = JSONObject(body).optJSONObject("address")
                    if (addr != null) {
                        val city = addr.optString("city").ifBlank { addr.optString("prefecture") }.trim()
                        val district = addr.optString("county")
                            .ifBlank { addr.optString("district") }
                            .ifBlank { addr.optString("suburb") }.trim()
                        val formatted = formatCityDistrict(city, district)
                        if (formatted.isNotEmpty()) return formatted
                    }
                }
            } finally {
                conn.disconnect()
            }
        } catch (_: Throwable) {
        }

        return String.format(Locale.US, "%.2f°N %.2f°E", lat, lon)
    }

    private fun formatCityDistrict(city: String, district: String): String {
        val c = city.trim()
        val d = district.trim()
        return when {
            c.isNotEmpty() && d.isNotEmpty() && c != d && !d.contains(c) -> "$c · $d"
            d.isNotEmpty() && c.isNotEmpty() && d.contains(c) -> d
            c.isNotEmpty() -> c
            d.isNotEmpty() -> d
            else -> ""
        }
    }

    private fun mapWmoWeather(code: Int, tempC: Int): Triple<String, WeatherKind, String> {
        return when (code) {
            0 -> Triple("晴", WeatherKind.SUN, "${tempC}°C，天气晴朗，适合出行")
            1, 2 -> Triple("多云", WeatherKind.PARTLY_CLOUDY, "${tempC}°C，云层轻柔，体感舒适")
            3 -> Triple("阴", WeatherKind.CLOUDY, "${tempC}°C，阴天微凉，注意保暖")
            45, 48 -> Triple("雾", WeatherKind.FOG, "${tempC}°C，出行留意能见度")
            51, 53, 55, 56, 57 -> Triple("细雨", WeatherKind.RAIN, "${tempC}°C，细雨蒙蒙，备好雨伞")
            61, 63, 65, 66, 67, 80, 81, 82 -> Triple("雨", WeatherKind.RAIN, "${tempC}°C，降雨天气，出行带伞")
            71, 73, 75, 77, 85, 86 -> Triple("雪", WeatherKind.SNOW, "${tempC}°C，降雪路滑，注意防寒")
            95, 96, 99 -> Triple("雷阵雨", WeatherKind.THUNDER, "${tempC}°C，雷雨天气，注意安全")
            else -> Triple("多云", WeatherKind.PARTLY_CLOUDY, "${tempC}°C，气候宜人")
        }
    }

    fun openPlusQuickAction(activity: Activity, actionTitle: String, fallbackActivityClass: String? = null) {

        if (SettingsEntry.triggerHomePlusActionByTitle(activity, actionTitle)) {
            return
        }

        val launched = when (actionTitle) {
            "扫一扫" -> {
                startWeChatActivityWithExtras(
                    activity,
                    listOf("com.tencent.mm.plugin.scanner.ui.BaseScanUI")
                ) {
                    putExtra("BaseScanUI_select_scan_mode", 1)
                    putExtra("key_scan_report_enter_scene", 1)
                    putExtra("GetFriendQRCodeUI.INTENT_FROM_ACTIVITY", 0)
                    putExtra("key_enable_multi_code", true)
                } || startWeChatPluginActivity(
                    activity,
                    "scanner",
                    ".ui.BaseScanUI",
                    "com.tencent.mm.plugin.scanner.ui.BaseScanUI"
                )
            }
            "收付款" -> {
                startWeChatActivityWithExtras(
                    activity,
                    listOf("com.tencent.mm.plugin.offline.ui.WalletOfflineEntranceUI")
                ) {
                    putExtra("key_from_scene", 2)
                } || startWeChatPluginActivity(
                    activity,
                    "offline",
                    ".ui.WalletOfflineEntranceUI",
                    "com.tencent.mm.plugin.offline.ui.WalletOfflineEntranceUI"
                )
            }
            "添加朋友" -> {
                startWeChatActivity(
                    activity,
                    "com.tencent.mm.plugin.subapp.ui.pluginapp.AddMoreFriendsUI"
                ) || startWeChatPluginActivity(
                    activity,
                    "subapp",
                    ".ui.pluginapp.AddMoreFriendsUI",
                    "com.tencent.mm.plugin.subapp.ui.pluginapp.AddMoreFriendsUI"
                )
            }
            "发起群聊" -> {
                startWeChatActivityWithExtras(
                    activity,
                    listOf("com.tencent.mm.ui.contact.SelectContactUI")
                ) {
                    putExtra("list_type", 0)
                    putExtra("list_attr", 64)
                    putExtra("titile", "发起群聊")
                    putExtra("show_too_many_member", false)
                }
            }
            else -> {
                fallbackActivityClass != null && startWeChatActivity(activity, fallbackActivityClass)
            }
        }
        if (!launched && fallbackActivityClass != null) {
            startWeChatActivity(activity, fallbackActivityClass)
        }
    }

    fun startWeChatActivityWithExtras(
        activity: Activity,
        candidateClassNames: List<String>,
        configureIntent: Intent.() -> Unit
    ): Boolean {
        val cl = hostClassLoader ?: activity.classLoader
        for (clsName in candidateClassNames) {
            try {
                if (!isActivityDeclaredInManifest(activity, clsName)) {
                    DxLog.d(TAG, "startWeChatActivityWithExtras($clsName) skipped: not declared in manifest")
                    continue
                }
                Class.forName(clsName, false, cl)
                val intent = Intent().apply {
                    setClassName(activity.packageName, clsName)
                    configureIntent()
                }
                activity.startActivity(intent)
                DxLog.i(TAG, "Started WeChat activity directly: $clsName")
                return true
            } catch (t: Throwable) {
                DxLog.w(TAG, "startWeChatActivityWithExtras($clsName) failed: ${t.message}")
            }
        }
        return false
    }

    fun startWeChatActivity(activity: Activity, vararg candidateClassNames: String): Boolean {
        val cl = hostClassLoader ?: activity.classLoader
        for (clsName in candidateClassNames) {
            try {
                if (!isActivityDeclaredInManifest(activity, clsName)) {
                    DxLog.d(TAG, "startWeChatActivity($clsName) skipped: not declared in manifest")
                    continue
                }
                Class.forName(clsName, false, cl)
                val intent = Intent().apply {
                    setClassName(activity.packageName, clsName)
                }
                activity.startActivity(intent)
                return true
            } catch (t: Throwable) {
                DxLog.w(TAG, "startWeChatActivity($clsName) failed: ${t.message}")
            }
        }
        return false
    }

    fun startWeChatPluginActivity(activity: Activity, plugin: String, entry: String, vararg fallbackClasses: String): Boolean {
        try {
            val cl = hostClassLoader ?: activity.classLoader
            for (helperName in findClassesForTag("PluginHelper")) {
                val cls = try { Class.forName(helperName, false, cl) } catch (_: Throwable) { continue }
                val m = cls.declaredMethods.firstOrNull { method ->
                    Modifier.isStatic(method.modifiers) &&
                        method.returnType == Void.TYPE &&
                        method.parameterTypes.size == 3 &&
                        Context::class.java.isAssignableFrom(method.parameterTypes[0]) &&
                        method.parameterTypes[1] == String::class.java &&
                        method.parameterTypes[2] == String::class.java
                } ?: continue
                m.isAccessible = true
                m.invoke(null, activity, plugin, entry)
                return true
            }
        } catch (t: Throwable) {
            DxLog.d(TAG, "PluginHelper($plugin, $entry) fallback: ${t.message}")
        }
        return startWeChatActivity(activity, *fallbackClasses)
    }

    fun isMusicPlaying(ctx: Context): Boolean {
        return try {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            am?.isMusicActive == true
        } catch (_: Throwable) {
            false
        }
    }

    fun dispatchMediaKey(ctx: Context, keyCode: Int) {
        try {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val now = SystemClock.uptimeMillis()
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
        } catch (t: Throwable) {
            DxLog.w(TAG, "dispatchMediaKey($keyCode) failed: ${t.message}")
        }
    }

    private fun findClassesForTag(shortTag: String): List<String> {
        val exact = tagMap["MicroMsg.$shortTag"]
        if (!exact.isNullOrEmpty()) return exact
        val result = ArrayList<String>()
        for ((k, v) in tagMap) {
            if (k.endsWith(".$shortTag") || k == shortTag) {
                result.addAll(v)
            }
        }
        return result
    }

    private fun collectServiceLookupMethods(cl: ClassLoader, candidateNames: List<String>): List<Method> {
        val ifaceReturning = ArrayList<Method>()
        val otherReturning = ArrayList<Method>()
        for (name in candidateNames.distinct()) {
            val cls = try { Class.forName(name, false, cl) } catch (_: Throwable) { continue }
            for (m in cls.declaredMethods) {
                if (!Modifier.isStatic(m.modifiers)) continue
                val pts = m.parameterTypes
                if (pts.size != 1 || pts[0] != Class::class.java) continue
                val rt = m.returnType
                if (rt.isPrimitive || rt == Void.TYPE) continue
                m.isAccessible = true
                if (rt.isInterface && rt != Any::class.java) {
                    ifaceReturning.add(m)
                } else {
                    otherReturning.add(m)
                }
            }
        }
        return ifaceReturning + otherReturning
    }

    private fun collectAllInterfaces(cls: Class<*>): List<Class<*>> {
        val out = LinkedHashSet<Class<*>>()
        fun addIfaceTree(c: Class<*>) {
            for (i in c.interfaces) {
                if (i.name.startsWith("java.")) continue
                if (out.add(i)) addIfaceTree(i)
            }
        }
        var cur: Class<*>? = cls
        while (cur != null && cur != Any::class.java) {
            addIfaceTree(cur)
            cur = cur.superclass
        }
        return out.toList()
    }

    private fun obtainWalletCoreServiceAndManager(cl: ClassLoader): Triple<Any?, Any?, String> {
        val mgrCandidates = findClassesForTag("WalletUserInfoManger")
        val serviceCandidates = findClassesForTag("WalletCoreService")
        val smCandidates = findClassesForTag("ServiceManager")
        val kernelCandidates = (findClassesForTag("MMKernel") + listOf("com.tencent.mm.kernel.h", "com.tencent.mm.kernel.g")).distinct()
        val diagPrefix = "tagMgr=${mgrCandidates.size}, tagSvc=${serviceCandidates.size}, tagSm=${smCandidates.size}"
        if (mgrCandidates.isEmpty() || serviceCandidates.isEmpty() || (smCandidates.isEmpty() && kernelCandidates.isEmpty())) {
            return Triple(null, null, "$diagPrefix, svcFound=false, mgrFound=false")
        }

        val mgrClasses = mgrCandidates.mapNotNull { try { Class.forName(it, false, cl) } catch (_: Throwable) { null } }

        val lookupMethods = collectServiceLookupMethods(cl, smCandidates + kernelCandidates)

        var foundSvc: Any? = null
        for (svcName in serviceCandidates) {
            val svcCls = try { Class.forName(svcName, false, cl) } catch (_: Throwable) { continue }
            var svcInstance: Any? = null
            val queryTargets = ArrayList<Class<*>>().apply {
                add(svcCls)
                addAll(collectAllInterfaces(svcCls))
            }
            outer@ for (lookup in lookupMethods) {
                for (qCls in queryTargets) {
                    if (lookup.returnType != Any::class.java && !lookup.returnType.isAssignableFrom(qCls)) continue
                    val res = try { lookup.invoke(null, qCls) } catch (_: Throwable) { null } ?: continue
                    if (svcCls.isInstance(res)) {
                        svcInstance = res
                        break@outer
                    }
                }
            }

            if (svcInstance == null) {
                for (m in svcCls.declaredMethods) {
                    if (Modifier.isStatic(m.modifiers) && m.parameterTypes.isEmpty() && svcCls.isAssignableFrom(m.returnType)) {
                        m.isAccessible = true
                        svcInstance = try { m.invoke(null) } catch (_: Throwable) { null }
                        if (svcInstance != null) break
                    }
                }
            }
            if (svcInstance != null && foundSvc == null) foundSvc = svcInstance

            var cur: Class<*>? = svcInstance?.javaClass ?: svcCls
            while (cur != null && cur != Any::class.java) {
                for (m in cur.declaredMethods) {
                    if (m.parameterTypes.isNotEmpty()) continue
                    if (!mgrClasses.any { it.isAssignableFrom(m.returnType) }) continue
                    val isStatic = Modifier.isStatic(m.modifiers)
                    if (!isStatic && svcInstance == null) continue
                    m.isAccessible = true
                    val res = try { m.invoke(if (isStatic) null else svcInstance) } catch (_: Throwable) { null }
                    if (res != null) {
                        return Triple(foundSvc ?: svcInstance, res, "$diagPrefix, svcFound=${foundSvc != null}, mgrFound=true")
                    }
                }
                if (svcInstance != null) {
                    for (f in cur.declaredFields) {
                        if (Modifier.isStatic(f.modifiers)) continue
                        if (!mgrClasses.any { it.isAssignableFrom(f.type) }) continue
                        f.isAccessible = true
                        val res = try { f.get(svcInstance) } catch (_: Throwable) { null }
                        if (res != null) {
                            return Triple(foundSvc ?: svcInstance, res, "$diagPrefix, svcFound=true, mgrFound=true")
                        }
                    }
                }
                cur = cur.superclass
            }
        }

        for (mgrCls in mgrClasses) {
            for (m in mgrCls.declaredMethods) {
                if (Modifier.isStatic(m.modifiers) && m.parameterTypes.isEmpty() && mgrCls.isAssignableFrom(m.returnType)) {
                    m.isAccessible = true
                    val res = try { m.invoke(null) } catch (_: Throwable) { null }
                    if (res != null) {
                        return Triple(foundSvc, res, "$diagPrefix, svcFound=${foundSvc != null}, mgrFound=true(static)")
                    }
                }
            }
            for (lookup in lookupMethods) {
                val res = try { lookup.invoke(null, mgrCls) } catch (_: Throwable) { null }
                if (res != null && mgrCls.isInstance(res)) {
                    return Triple(foundSvc, res, "$diagPrefix, svcFound=${foundSvc != null}, mgrFound=true(lookup)")
                }
            }
        }

        return Triple(foundSvc, null, "$diagPrefix, lookups=${lookupMethods.size}, svcFound=${foundSvc != null}, mgrFound=false")
    }

    private fun collectBankcardsFromFields(host: Any, bankcardCls: Class<*>, out: MutableList<Any>) {
        var cur: Class<*>? = host.javaClass
        while (cur != null && cur != Any::class.java) {
            for (f in cur.declaredFields) {
                if (Modifier.isStatic(f.modifiers)) continue
                try {
                    f.isAccessible = true
                    val v = f.get(host) ?: continue
                    if (bankcardCls.isInstance(v)) {
                        if (out.none { it === v }) out.add(v)
                    } else if (v is Collection<*>) {
                        for (item in v) {
                            if (item != null && bankcardCls.isInstance(item) && out.none { it === item }) {
                                out.add(item)
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
            }
            cur = cur.superclass
        }
    }

    private fun hydrateManagerViaGetters(mgr: Any, bankcardCls: Class<*>?, outCards: MutableList<Any>): Any? {
        var foundUserInfo: Any? = null
        var cur: Class<*>? = mgr.javaClass
        while (cur != null && cur != Any::class.java) {
            for (m in cur.declaredMethods) {
                if (Modifier.isStatic(m.modifiers) || m.parameterTypes.isNotEmpty()) continue
                val rt = m.returnType
                if (rt == Void.TYPE || rt.isPrimitive || rt == String::class.java || rt == Any::class.java) continue
                val isBankcardRet = bankcardCls != null && bankcardCls.isAssignableFrom(rt)
                val isCollectionRet = Collection::class.java.isAssignableFrom(rt)
                val isUserInfoRet = !isBankcardRet && !isCollectionRet &&
                    (hasFieldNamed(rt, "field_wallet_balance") || hasFieldNamed(rt, "field_is_reg"))
                if (!isBankcardRet && !isCollectionRet && !isUserInfoRet) continue
                try {
                    m.isAccessible = true
                    val res = m.invoke(mgr) ?: continue
                    when {
                        isBankcardRet -> {
                            if (outCards.none { it === res }) outCards.add(res)
                        }
                        isCollectionRet && bankcardCls != null && res is Collection<*> -> {
                            for (item in res) {
                                if (item != null && bankcardCls.isInstance(item) && outCards.none { it === item }) {
                                    outCards.add(item)
                                }
                            }
                        }
                        isUserInfoRet -> {
                            if (foundUserInfo == null) foundUserInfo = res
                        }
                    }
                } catch (_: Throwable) {
                }
            }
            cur = cur.superclass
        }
        return foundUserInfo
    }

    private fun probeWalletServiceStorages(svcInstance: Any, bankcardCls: Class<*>?): Pair<Any?, List<Any>> {
        var foundUserInfo: Any? = null
        val foundCards = ArrayList<Any>()
        val storages = ArrayList<Any>()
        var cur: Class<*>? = svcInstance.javaClass
        while (cur != null && cur != Any::class.java) {
            for (m in cur.declaredMethods) {
                if (Modifier.isStatic(m.modifiers) || m.parameterTypes.isNotEmpty()) continue
                val rt = m.returnType
                if (rt == Void.TYPE || rt.isPrimitive || rt == String::class.java || rt == Any::class.java) continue
                if (!rt.name.startsWith("com.tencent.mm.") && !rt.name.contains("wallet", ignoreCase = true)) {

                    val hasWalletGetter = rt.declaredMethods.any { sm ->
                        !Modifier.isStatic(sm.modifiers) && sm.parameterTypes.isEmpty() && (
                            (bankcardCls != null && bankcardCls.isAssignableFrom(sm.returnType)) ||
                                Collection::class.java.isAssignableFrom(sm.returnType) ||
                                hasFieldNamed(sm.returnType, "field_wallet_balance")
                            )
                    }
                    if (!hasWalletGetter) continue
                }
                val hasWalletGetter = rt.declaredMethods.any { sm ->
                    !Modifier.isStatic(sm.modifiers) && sm.parameterTypes.isEmpty() && (
                        (bankcardCls != null && bankcardCls.isAssignableFrom(sm.returnType)) ||
                            Collection::class.java.isAssignableFrom(sm.returnType) ||
                            hasFieldNamed(sm.returnType, "field_wallet_balance")
                        )
                }
                if (!hasWalletGetter) continue
                try {
                    m.isAccessible = true
                    val st = m.invoke(svcInstance) ?: continue
                    if (storages.none { it === st }) storages.add(st)
                } catch (_: Throwable) {
                }
            }
            cur = cur.superclass
        }

        for (st in storages) {
            val ui = hydrateManagerViaGetters(st, bankcardCls, foundCards)
            if (foundUserInfo == null && ui != null) foundUserInfo = ui
        }
        return foundUserInfo to foundCards
    }

    private fun extractLqtFromUserInfo(userInfo: Any): Double? {
        val moneyRegex = Regex("(\\d[\\d,]*(?:\\.\\d{1,2})?)")
        val decimalRegex = Regex("\\b(\\d[\\d,]*\\.\\d{2})\\b")
        var cur: Class<*>? = userInfo.javaClass
        while (cur != null && cur != Any::class.java) {
            for (f in cur.declaredFields) {
                if (Modifier.isStatic(f.modifiers)) continue
                val name = f.name.lowercase(Locale.US)
                if (!name.contains("lqt")) continue
                try {
                    f.isAccessible = true
                    val v = f.get(userInfo) ?: continue
                    if (v is Number && (name.contains("balance") || name.contains("amount") || name.contains("money") || name.contains("total"))) {
                        val l = v.toLong()
                        if (l >= 0L) return if (v is Double || v is Float) v.toDouble() else l / 100.0
                    } else if (v is String && v.isNotBlank()) {
                        val m = if (v.contains("¥") || v.contains("￥") || v.contains("元")) {
                            moneyRegex.find(v)
                        } else {
                            decimalRegex.find(v)
                        }
                        val d = m?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()
                        if (d != null && d >= 0.0) return d
                    }
                } catch (_: Throwable) {
                }
            }
            cur = cur.superclass
        }
        return null
    }

    private fun extractBankcardBalanceYuan(card: Any): Double? {

        var best: Double? = null
        var cur: Class<*>? = card.javaClass
        while (cur != null && cur != Any::class.java) {
            for (f in cur.declaredFields) {
                if (Modifier.isStatic(f.modifiers)) continue
                val n = f.name.lowercase(Locale.US)
                if (n.contains("quota") || n.contains("limit") || n.contains("fee") || n.contains("rate")) continue
                if (f.type == Double::class.javaPrimitiveType || f.type == Double::class.javaObjectType) {
                    try {
                        f.isAccessible = true
                        val d = (f.get(card) as? Number)?.toDouble() ?: continue
                        if (!d.isNaN() && !d.isInfinite() && d >= 0.0 && d < 100_000_000.0) {

                            val isDeclaredOnBankcard = cur.name.endsWith(".Bankcard") && !n.startsWith("field_")
                            if (isDeclaredOnBankcard) {
                                return d
                            }
                            if (d > 0.0 && (best == null || best == 0.0)) {
                                best = d
                            } else if (best == null) {
                                best = d
                            }
                        }
                    } catch (_: Throwable) {
                    }
                } else if ((f.type == Long::class.javaPrimitiveType || f.type == Long::class.javaObjectType) &&
                    n.contains("balance")
                ) {
                    try {
                        f.isAccessible = true
                        val l = (f.get(card) as? Number)?.toLong() ?: continue
                        if (l >= 0L && l < 10_000_000_000L) {
                            val yuan = l / 100.0
                            if (yuan > 0.0 && (best == null || best == 0.0)) best = yuan
                            else if (best == null) best = yuan
                        }
                    } catch (_: Throwable) {
                    }
                }
            }
            cur = cur.superclass
        }
        return best
    }

    private fun findWalletUserInfoOnManager(mgr: Any): Any? {
        var cur: Class<*>? = mgr.javaClass
        while (cur != null && cur != Any::class.java) {
            for (f in cur.declaredFields) {
                if (Modifier.isStatic(f.modifiers)) continue
                try {
                    f.isAccessible = true
                    val v = f.get(mgr) ?: continue

                    if (hasFieldNamed(v.javaClass, "field_wallet_balance") || hasFieldNamed(v.javaClass, "field_is_reg")) {
                        return v
                    }
                } catch (_: Throwable) {
                }
            }
            cur = cur.superclass
        }
        return null
    }

    private fun tryReadNickFromConfigStorageLogic(): String? {
        return try {
            val cl = hostClassLoader ?: return null
            for (clsName in findClassesForTag("ConfigStorageLogic")) {
                val cls = try { Class.forName(clsName, false, cl) } catch (_: Throwable) { continue }

                for (m in cls.declaredMethods) {
                    if (Modifier.isStatic(m.modifiers) && m.parameterTypes.isEmpty() && m.returnType == String::class.java) {
                        m.isAccessible = true
                        val s = try { m.invoke(null) as? String } catch (_: Throwable) { null }
                        if (!s.isNullOrBlank() && !s.startsWith("wxid_") && s.length in 1..32 && !s.contains("/") && !s.contains("@")) {
                            return s
                        }
                    }
                }
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    private fun hasFieldNamed(cls: Class<*>, name: String): Boolean {
        var cur: Class<*>? = cls
        while (cur != null && cur != Any::class.java) {
            try {
                cur.getDeclaredField(name)
                return true
            } catch (_: NoSuchFieldException) {
                cur = cur.superclass
            }
        }
        return false
    }

    private fun readStringField(obj: Any, name: String): String? {
        var cur: Class<*>? = obj.javaClass
        while (cur != null && cur != Any::class.java) {
            try {
                val f = cur.getDeclaredField(name)
                f.isAccessible = true
                return f.get(obj) as? String
            } catch (_: NoSuchFieldException) {
                cur = cur.superclass
            } catch (_: Throwable) {
                return null
            }
        }
        return null
    }

    private fun readNumberField(obj: Any, name: String): Number? {
        var cur: Class<*>? = obj.javaClass
        while (cur != null && cur != Any::class.java) {
            try {
                val f = cur.getDeclaredField(name)
                f.isAccessible = true
                return f.get(obj) as? Number
            } catch (_: NoSuchFieldException) {
                cur = cur.superclass
            } catch (_: Throwable) {
                return null
            }
        }
        return null
    }

    private fun formatMoney(yuan: Double): String = String.format(Locale.US, "¥%.2f", yuan)

    private fun drawableToBitmap(d: Drawable): Bitmap? {
        return try {
            if (d is BitmapDrawable && d.bitmap != null && !d.bitmap.isRecycled) {
                return d.bitmap
            }
            val origBounds = d.copyBounds()
            val w = (origBounds.width().takeIf { it > 0 } ?: d.intrinsicWidth.takeIf { it > 0 } ?: 160).coerceIn(32, 512)
            val h = (origBounds.height().takeIf { it > 0 } ?: d.intrinsicHeight.takeIf { it > 0 } ?: 160).coerceIn(32, 512)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            try {
                d.setBounds(0, 0, w, h)
                d.draw(canvas)
            } finally {
                if (!origBounds.isEmpty) {
                    d.bounds = origBounds
                }
            }
            bmp
        } catch (_: Throwable) {
            null
        }
    }

    fun resolveContactDisplayMap(userNames: Collection<String>): Map<String, ContactDisplayInfo> {
        val result = LinkedHashMap<String, ContactDisplayInfo>(userNames.size)
        val missing = ArrayList<String>()
        for (raw in userNames) {
            val u = raw.trim()
            if (u.isEmpty()) continue
            val cached = contactDisplayCache[u]
            if (cached != null) {
                result[u] = cached
            } else {
                missing.add(u)
            }
        }
        if (missing.isEmpty()) return result

        val (db, rawQuery) = obtainContactDbAndRawQuery() ?: return result
        var resolvedCount = 0
        try {
            for (chunk in missing.distinct().chunked(120)) {
                val inClause = chunk.joinToString(",") { "'${it.replace("'", "''")}'" }
                val sql = "SELECT username, conRemark, nickname, alias FROM rcontact WHERE username IN ($inClause)"
                val cursor = rawQuery.invoke(db, sql, null) as? android.database.Cursor ?: continue
                cursor.use { c ->
                    while (c.moveToNext()) {
                        val u = c.getString(0)?.trim().orEmpty()
                        if (u.isEmpty()) continue
                        val remark = c.getString(1)?.trim().orEmpty()
                        val nick = c.getString(2)?.trim().orEmpty()
                        val alias = c.getString(3)?.trim().orEmpty()
                        val info = ContactDisplayInfo(u, remark, nick, alias)
                        contactDisplayCache[u] = info
                        result[u] = info
                        resolvedCount++
                    }
                }
            }
            if (resolvedCount > 0) {
                DxLog.i(TAG, "Resolved $resolvedCount/${missing.size} real friend remark/nickname entries from rcontact")
            }
        } catch (t: Throwable) {
            DxLog.w(TAG, "resolveContactDisplayMap batch query failed: ${t.message}")
        }
        return result
    }

    private fun obtainContactDbAndRawQuery(): Pair<Any, Method>? {
        val prevDb = cachedContactDb
        val prevMethod = cachedContactRawQuery
        if (prevDb != null && prevMethod != null) return prevDb to prevMethod

        val cl = hostClassLoader ?: return null
        val kernelCandidates = (findClassesForTag("MMKernel") + listOf("com.tencent.mm.kernel.h", "com.tencent.mm.kernel.g")).distinct()
        val smCandidates = findClassesForTag("ServiceManager")
        val contactStorageCandidates = findClassesForTag("ContactStorage")
        val messengerCandidates = findClassesForTag("ConvRedHintStorage")
        if (contactStorageCandidates.isEmpty() || messengerCandidates.isEmpty()) {
            DxLog.w(TAG, "obtainContactDbAndRawQuery: missing tags (kernel=${kernelCandidates.size}, cs=${contactStorageCandidates.size}, ms=${messengerCandidates.size})")
            return null
        }

        val contactStorageClasses = contactStorageCandidates.mapNotNull {
            try { Class.forName(it, false, cl) } catch (_: Throwable) { null }
        }
        if (contactStorageClasses.isEmpty()) return null

        // Collect ALL static 1-arg `(Class) -> Object` service lookup methods from MMKernel & ServiceManager
        val lookupMethods = collectServiceLookupMethods(cl, kernelCandidates + smCandidates)

        // Resolve MessengerStorage service instance (`h2`) via MMKernel/ServiceManager -> ContactStorage
        for (mName in messengerCandidates) {
            val mCls = try { Class.forName(mName, false, cl) } catch (_: Throwable) { continue }
            val ifaces = collectAllInterfaces(mCls) + listOf(mCls)
            for (iface in ifaces) {
                for (lookup in lookupMethods) {
                    if (!lookup.returnType.isAssignableFrom(iface) && lookup.returnType != Any::class.java) continue
                    val svc = try { lookup.invoke(null, iface) } catch (_: Throwable) { null } ?: continue
                    if (!mCls.isInstance(svc)) continue

                    for (method in svc.javaClass.methods) {
                        if (method.parameterTypes.isNotEmpty()) continue
                        if (contactStorageClasses.none { it.isAssignableFrom(method.returnType) }) continue
                        val storage = try {
                            method.isAccessible = true
                            method.invoke(svc)
                        } catch (_: Throwable) {
                            null
                        } ?: continue

                        val pair = extractRawQueryFromStorage(storage)
                        if (pair != null) {
                            cachedContactDb = pair.first
                            cachedContactRawQuery = pair.second
                            DxLog.i(TAG, "Resolved live ContactStorage DB via ${lookup.declaringClass.name}#${lookup.name} -> ${storage.javaClass.name}")
                            return pair
                        }
                    }
                }
            }
        }

        // Fallback: traverse MMKernel singleton -> CoreStorage -> EnMicroMsg SqliteDB directly (verified via rcontact probe!)
        for (kName in kernelCandidates.distinct()) {
            val kCls = try { Class.forName(kName, false, cl) } catch (_: Throwable) { continue }
            for (m in kCls.declaredMethods) {
                if (!Modifier.isStatic(m.modifiers) || m.parameterTypes.isNotEmpty()) continue
                if (m.returnType.isPrimitive || m.returnType == Void.TYPE) continue
                val holder = try {
                    m.isAccessible = true
                    m.invoke(null)
                } catch (_: Throwable) {
                    null
                } ?: continue
                val probed = probeContactDbRecursive(holder, depth = 0, visited = HashSet())
                if (probed != null) {
                    cachedContactDb = probed.first
                    cachedContactRawQuery = probed.second
                    DxLog.i(TAG, "Resolved live ContactStorage DB via MMKernel fallback ${kCls.name}#${m.name}")
                    return probed
                }
            }
        }

        DxLog.w(TAG, "obtainContactDbAndRawQuery could not locate ContactStorage DB (lookups=${lookupMethods.size})")
        return null
    }

    private fun probeContactDbRecursive(obj: Any, depth: Int, visited: MutableSet<Int>): Pair<Any, Method>? {
        if (depth > 2) return null
        val id = System.identityHashCode(obj)
        if (!visited.add(id)) return null
        val directRq = findCursorRawQueryMethod(obj.javaClass)
        if (directRq != null && verifyIsContactDb(obj, directRq)) {
            return obj to directRq
        }
        var cur: Class<*>? = obj.javaClass
        while (cur != null && cur != Any::class.java) {
            if (cur.name.startsWith("java.") || cur.name.startsWith("android.")) break
            for (f in cur.declaredFields) {
                if (Modifier.isStatic(f.modifiers) || f.type.isPrimitive || f.type == String::class.java) continue
                val v = try {
                    f.isAccessible = true
                    f.get(obj)
                } catch (_: Throwable) {
                    null
                } ?: continue
                val rq = findCursorRawQueryMethod(v.javaClass)
                if (rq != null && verifyIsContactDb(v, rq)) {
                    return v to rq
                }
                if (depth < 2) {
                    probeContactDbRecursive(v, depth + 1, visited)?.let { return it }
                }
            }
            cur = cur.superclass
        }
        return null
    }

    private fun verifyIsContactDb(db: Any, rawQuery: Method): Boolean {
        return try {
            val c = rawQuery.invoke(db, "SELECT 1 FROM rcontact LIMIT 1", null) as? android.database.Cursor ?: return false
            c.use { true }
        } catch (_: Throwable) {
            false
        }
    }

    private fun extractRawQueryFromStorage(storage: Any): Pair<Any, Method>? {
        var cur: Class<*>? = storage.javaClass
        while (cur != null && cur != Any::class.java) {
            for (f in cur.declaredFields) {
                try {
                    f.isAccessible = true
                    val v = f.get(storage) ?: continue
                    val rawQuery = findCursorRawQueryMethod(v.javaClass)
                    if (rawQuery != null) return v to rawQuery
                } catch (_: Throwable) {
                }
            }
            cur = cur.superclass
        }
        return null
    }

    private fun findCursorRawQueryMethod(cls: Class<*>): Method? {
        try {
            val m = cls.getDeclaredMethod("B", String::class.java, Array<String>::class.java)
            if (android.database.Cursor::class.java.isAssignableFrom(m.returnType)) {
                m.isAccessible = true
                return m
            }
        } catch (_: Throwable) {
        }
        var cur: Class<*>? = cls
        while (cur != null && cur != Any::class.java) {
            for (m in cur.declaredMethods) {
                val p = m.parameterTypes
                if (p.size == 2 && p[0] == String::class.java && p[1] == Array<String>::class.java &&
                    android.database.Cursor::class.java.isAssignableFrom(m.returnType)
                ) {
                    m.isAccessible = true
                    return m
                }
            }
            cur = cur.superclass
        }
        return null
    }
}
