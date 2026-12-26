package com.example.dx.service

import android.content.Context
import android.content.Intent
import android.os.Environment
import com.example.dx.infra.DxConstants
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

object DxHubBridgeStorage {
    private val lock = Any()
    const val ACTION_HUB_SYNC = "com.example.dx.opensource.ACTION_HUB_SYNC"
    const val EXTRA_HUB_SYNC_JSON = "dx_hub_sync_json"

    data class ParsedPickup(
        val code: String,
        val station: String,
        val carrier: String,
        val summary: String
    )

    private val OTP_EXCLUDE = listOf("验证码", "校验码", "动态密码", "登录密码", "支付密码", "授权码", "安全码", "切勿泄露")
    private val PARCEL_HINTS = listOf(
        "取件码", "取货码", "提货码", "取件密码", "驿站", "快递柜", "丰巢", "菜鸟",
        "兔喜", "妈妈驿站", "近邻宝", "蜜罐", "速递易", "小兵驿站", "代收点", "包裹", "快递已到", "凭码"
    )
    private val CARRIERS = listOf(
        "顺丰", "京东", "菜鸟", "丰巢", "中通", "圆通", "申通", "韵达", "极兔", "邮政", "EMS", "德邦", "兔喜"
    )
    private val EXPLICIT_CODE = Regex(
        "(?:取件码|取货码|提货码|取件密码|取件号|凭码|密码为|取件口令|凭)[：:\\s为是]*([A-Za-z0-9]{1,4}(?:[-—][A-Za-z0-9]{1,5}){1,3}|[A-Za-z]?\\d{4,8})"
    )
    private val SHELF_CODE = Regex("(?<![0-9A-Za-z])([A-Za-z]?\\d{1,3}-\\d{1,3}(?:-\\d{1,5})?)(?![0-9A-Za-z])")
    private val STATION_BRACKET = Regex("【([^】]{2,18})】")
    private val STATION_LOC = Regex(
        "(?:已到达|已存放在|已放入|已放至|请到|到|至|在)\\s*([^，,。！!\\n]{2,22}?(?:驿站|快递柜|丰巢|代收点|超市|丰巢柜|兔喜生活|妈妈驿站|近邻宝|小兵|服务站|柜))"
    )

    private fun resolveAppBridgeDir(ctx: Context): File =
        File(ctx.filesDir, "dx_hub_bridge").apply { mkdirs() }

    private fun resolveAppHubFile(ctx: Context): File =
        File(resolveAppBridgeDir(ctx), "personal_hub.json")

    private fun resolvePendingQueueFile(ctx: Context): File =
        File(resolveAppBridgeDir(ctx), "pending_sync.json")

    private fun resolveExternalHostHubFile(): File? {
        return try {
            val hostPkg = DxConstants.hostPackage()
            val extRoot = Environment.getExternalStorageDirectory()
            val mediaStateDir = File(extRoot, "Android/media/$hostPkg/dx/state")
            if (mediaStateDir.exists() && mediaStateDir.canWrite()) {
                File(mediaStateDir, "personal_hub.json")
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun parsePickupText(rawText: String, titleHint: String = ""): ParsedPickup? {
        val text = rawText.trim()
        if (text.length < 6) return null
        val combined = if (titleHint.isNotBlank()) "$titleHint $text" else text
        if (OTP_EXCLUDE.any { combined.contains(it) } && !combined.contains("取件码") && !combined.contains("驿站")) {
            return null
        }
        if (PARCEL_HINTS.none { combined.contains(it, ignoreCase = true) }) return null

        val rawCode = EXPLICIT_CODE.find(combined)?.groupValues?.getOrNull(1)?.replace("—", "-")
            ?: SHELF_CODE.find(combined)?.groupValues?.getOrNull(1)
            ?: return null
        val code = rawCode.trim().uppercase()
        if (code.matches(Regex("^20\\d{2}-\\d{1,2}(-\\d{1,2})?$"))) return null
        if (code.length < 3 || code.length > 16) return null

        val carrier = CARRIERS.firstOrNull { combined.contains(it, ignoreCase = true) } ?: "快递"
        val station = STATION_LOC.find(combined)?.groupValues?.getOrNull(1)?.trim()
            ?.replace(Regex("^[的在到至]"), "")?.trim()?.takeIf { it.length in 2..22 }
            ?: STATION_BRACKET.find(combined)?.groupValues?.getOrNull(1)?.trim()
                ?.takeIf { it.length in 2..16 && !it.contains("移动") && !it.contains("联通") && !it.contains("电信") }
            ?: titleHint.trim().takeIf { it.length in 2..16 }
            ?: "${carrier}驿站"

        return ParsedPickup(code, station, carrier, text.replace("\n", " ").take(100))
    }

    private fun readRootJson(file: File): JSONObject {
        if (!file.isFile) return JSONObject().put("schema", 1)
        return try {
            JSONObject(file.readText(Charsets.UTF_8))
        } catch (_: Throwable) {
            JSONObject().put("schema", 1)
        }
    }

    private fun writeRootJson(file: File, root: JSONObject): Boolean {
        return try {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(root.toString(2), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(root.toString(2), Charsets.UTF_8)
                tmp.delete()
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun enqueueAndPushSync(ctx: Context, deltaPayload: JSONObject) {
        val seq = System.currentTimeMillis()
        deltaPayload.put("seq", seq)

        val qFile = resolvePendingQueueFile(ctx)
        val qRoot = readRootJson(qFile)
        val events = qRoot.optJSONArray("events") ?: JSONArray()
        val nextEvents = JSONArray()
        val type = deltaPayload.optString("type", "")

        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            if (type == "schedule" && ev.optString("type") == "schedule") continue
            nextEvents.put(ev)
        }
        nextEvents.put(deltaPayload)
        while (nextEvents.length() > 45) {
            nextEvents.remove(0)
        }
        qRoot.put("seq", seq)
        qRoot.put("events", nextEvents)
        writeRootJson(qFile, qRoot)

        try {
            val intent = Intent(ACTION_HUB_SYNC).apply {
                setPackage(DxConstants.hostPackage())
                putExtra(EXTRA_HUB_SYNC_JSON, deltaPayload.toString())
            }
            ctx.sendBroadcast(intent)
        } catch (_: Throwable) {
        }
    }

    fun readPendingSyncQueue(ctx: Context): Pair<Long, String> = synchronized(lock) {
        val qFile = resolvePendingQueueFile(ctx)
        if (!qFile.isFile) return 0L to ""
        val root = readRootJson(qFile)
        val events = root.optJSONArray("events")
        if (events == null || events.length() == 0) return 0L to ""
        root.optLong("seq", 0L) to root.toString()
    }

    fun ackPendingSyncQueue(ctx: Context, ackSeq: Long): Unit = synchronized(lock) {
        val qFile = resolvePendingQueueFile(ctx)
        if (!qFile.isFile) return@synchronized
        val root = readRootJson(qFile)
        val curSeq = root.optLong("seq", 0L)
        if (ackSeq <= 0L || ackSeq >= curSeq) {
            qFile.delete()
        } else {
            val events = root.optJSONArray("events") ?: return@synchronized
            val kept = JSONArray()
            for (i in 0 until events.length()) {
                val ev = events.optJSONObject(i) ?: continue
                if (ev.optLong("seq", 0L) > ackSeq) kept.put(ev)
            }
            if (kept.length() == 0) {
                qFile.delete()
            } else {
                root.put("events", kept)
                writeRootJson(qFile, root)
            }
        }
    }

    fun mergePickupCode(
        ctx: Context,
        parsed: ParsedPickup,
        source: String = "notification",
        allowDuplicatePush: Boolean = false
    ): Boolean = synchronized(lock) {
        val appFile = resolveAppHubFile(ctx)
        val root = readRootJson(appFile)
        val arr = root.optJSONArray("pickups") ?: JSONArray()

        if (!allowDuplicatePush) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optString("code").equals(parsed.code, ignoreCase = true) &&
                    o.optString("station") == parsed.station
                ) {
                    return false
                }
            }
        }

        val itemObj = JSONObject()
            .put("id", UUID.randomUUID().toString().substring(0, 12))
            .put("code", parsed.code)
            .put("station", parsed.station)
            .put("carrier", parsed.carrier)
            .put("source", source)
            .put("rawText", parsed.summary)
            .put("pickedUp", false)
            .put("createdAt", System.currentTimeMillis())

        val nextArr = JSONArray()
        nextArr.put(itemObj)
        for (i in 0 until minOf(arr.length(), 79)) {
            val o = arr.optJSONObject(i) ?: continue
            if (!o.optBoolean("pickedUp", false) &&
                o.optString("code").equals(parsed.code, ignoreCase = true) &&
                o.optString("station") == parsed.station
            ) {
                continue
            }
            nextArr.put(o)
        }
        root.put("pickups", nextArr)
        val ok = writeRootJson(appFile, root)

        resolveExternalHostHubFile()?.let { extFile ->
            val extRoot = readRootJson(extFile)
            val extArr = extRoot.optJSONArray("pickups") ?: JSONArray()
            val merged = JSONArray().put(itemObj)
            for (i in 0 until minOf(extArr.length(), 79)) {
                extArr.optJSONObject(i)?.let { merged.put(it) }
            }
            extRoot.put("pickups", merged)
            writeRootJson(extFile, extRoot)
        }

        enqueueAndPushSync(
            ctx,
            JSONObject()
                .put("type", "pickup")
                .put("item", itemObj)
        )
        ok
    }

    fun countPendingPickups(ctx: Context): Int = synchronized(lock) {
        val extFile = resolveExternalHostHubFile()
        val file = if (extFile != null && extFile.isFile) extFile else resolveAppHubFile(ctx)
        val root = readRootJson(file)
        val arr = root.optJSONArray("pickups") ?: return 0
        var c = 0
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (!o.optBoolean("pickedUp", false)) c++
        }
        c
    }

    fun saveEduImportedSchedule(
        ctx: Context,
        coursesJson: String,
        configJson: String?,
        schoolLabel: String,
        presetTimeSlotsJson: String? = null
    ): Pair<Boolean, String> = synchronized(lock) {
        return try {
            val rawCourses = JSONArray(coursesJson)
            val dxCourses = JSONArray()
            val colorMap = HashMap<String, Int>()
            for (i in 0 until rawCourses.length()) {
                val o = rawCourses.optJSONObject(i) ?: continue
                val name = o.optString("name", o.optString("courseName", "")).trim()
                if (name.isEmpty()) continue
                val room = o.optString("position", o.optString("room", o.optString("location", ""))).trim()
                val teacher = o.optString("teacher", "").trim()
                val day = o.optInt("day", o.optInt("dayOfWeek", 1)).coerceIn(1, 7)
                val startSec = o.optInt("startSection", o.optInt("startNode", 1)).coerceIn(1, 14)
                val endSec = o.optInt("endSection", startSec + o.optInt("step", 2) - 1).coerceAtLeast(startSec)
                val step = (endSec - startSec + 1).coerceIn(1, 8)

                var startW = o.optInt("startWeek", 1).coerceIn(1, 30)
                var endW = o.optInt("endWeek", 20).coerceIn(startW, 30)
                var weekType = o.optInt("type", 0).coerceIn(0, 2)
                val weeksArr = o.optJSONArray("weeks")
                if (weeksArr != null && weeksArr.length() > 0) {
                    val ws = ArrayList<Int>(weeksArr.length())
                    for (k in 0 until weeksArr.length()) {
                        val w = weeksArr.optInt(k, -1)
                        if (w in 1..30) ws.add(w)
                    }
                    if (ws.isNotEmpty()) {
                        ws.sort()
                        startW = ws.first()
                        endW = ws.last()
                        weekType = when {
                            ws.size >= 2 && ws.all { it % 2 == 1 } -> 1
                            ws.size >= 2 && ws.all { it % 2 == 0 } -> 2
                            else -> 0
                        }
                    }
                }
                val accent = colorMap.getOrPut(name) { colorMap.size % 6 }
                dxCourses.put(
                    JSONObject()
                        .put("id", "edu_${i}_${System.currentTimeMillis() % 10000}")
                        .put("name", name)
                        .put("room", room)
                        .put("teacher", teacher)
                        .put("dayOfWeek", day)
                        .put("startNode", startSec)
                        .put("step", step)
                        .put("startWeek", startW)
                        .put("endWeek", endW)
                        .put("weekType", weekType)
                        .put("accentIndex", accent)
                )
            }
            if (dxCourses.length() == 0) {
                return false to "未从教务脚本中解析到有效课程"
            }

            val appFile = resolveAppHubFile(ctx)
            val root = readRootJson(appFile)
            root.put("courses", dxCourses)

            val meta = root.optJSONObject("timetableMeta") ?: JSONObject()
            meta.put("semesterName", schoolLabel.ifBlank { "教务导入课表" })
            if (!configJson.isNullOrBlank()) {
                try {
                    val cfgObj = JSONObject(configJson)
                    val startDate = cfgObj.optString("semesterStartDate", cfgObj.optString("startDate", "")).trim()
                    if (startDate.length >= 8) meta.put("semesterStartIso", startDate.take(10))
                    val totalW = cfgObj.optInt("semesterTotalWeeks", cfgObj.optInt("maxWeek", 20))
                    if (totalW in 1..30) meta.put("totalWeeks", totalW)
                    val slots = cfgObj.optJSONArray("timeSlots") ?: cfgObj.optJSONArray("nodeTimes")
                    if (slots != null && slots.length() >= 4) {
                        val dxTimes = JSONArray()
                        for (k in 0 until slots.length()) {
                            val sObj = slots.optJSONObject(k) ?: continue
                            val st = sObj.optString("startTime", sObj.optString("s", ""))
                            val et = sObj.optString("endTime", sObj.optString("e", ""))
                            if (st.contains(":") && et.contains(":")) {
                                dxTimes.put(JSONObject().put("s", st).put("e", et))
                            }
                        }
                        if (dxTimes.length() >= 4) meta.put("nodeTimes", dxTimes)
                    }
                } catch (_: Throwable) {
                }
            }
            if (!presetTimeSlotsJson.isNullOrBlank()) {
                try {
                    val slots = JSONArray(presetTimeSlotsJson)
                    val dxTimes = JSONArray()
                    for (k in 0 until slots.length()) {
                        val sObj = slots.optJSONObject(k) ?: continue
                        val st = sObj.optString("startTime", sObj.optString("s", ""))
                        val et = sObj.optString("endTime", sObj.optString("e", ""))
                        if (st.contains(":") && et.contains(":")) {
                            dxTimes.put(JSONObject().put("s", st).put("e", et))
                        }
                    }
                    if (dxTimes.length() >= 4) meta.put("nodeTimes", dxTimes)
                } catch (_: Throwable) {
                }
            }
            root.put("timetableMeta", meta)
            val ok = writeRootJson(appFile, root)

            resolveExternalHostHubFile()?.let { extFile ->
                val extRoot = readRootJson(extFile)
                extRoot.put("courses", dxCourses)
                extRoot.put("timetableMeta", meta)
                writeRootJson(extFile, extRoot)
            }

            enqueueAndPushSync(
                ctx,
                JSONObject()
                    .put("type", "schedule")
                    .put("courses", dxCourses)
                    .put("timetableMeta", meta)
            )
            if (ok) {
                true to "已成功导入 ${dxCourses.length()} 节课程并同步至微信个人页！"
            } else {
                false to "写入本地缓存失败"
            }
        } catch (t: Throwable) {
            false to "教务课表解析失败：${t.message}"
        }
    }
}
