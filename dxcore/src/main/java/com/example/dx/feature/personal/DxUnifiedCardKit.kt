package com.example.dx.feature.personal

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.example.dx.feature.globalBg.MaterialMonetScheme
import com.example.dx.feature.globalBg.MinusOneFlipCardView
import com.example.dx.feature.globalBg.WeChatRealDataProvider
import com.example.dx.infra.DxConfig
import com.example.dx.infra.PrivacyBlurEngine
import com.example.dx.ui.DotLineGlyph
import com.example.dx.ui.DotLineIconView
import com.example.dx.ui.SettingsEntry
import com.example.dx.ui.components.DotLineNumberFlowView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

internal object DxUnifiedCardKit {

    private fun withAlpha(color: Int, alpha: Int): Int =
        ((alpha.coerceIn(0, 255)) shl 24) or (color and 0x00FFFFFF)

    private fun roundBg(fill: Int, radiusPx: Float, strokeColor: Int = Color.TRANSPARENT, strokePx: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fill)
            if (strokePx > 0 && strokeColor != Color.TRANSPARENT) setStroke(strokePx, strokeColor)
        }

    fun buildPersonalCardForMinusOne(
        activity: Activity,
        cardId: String,
        scheme: MaterialMonetScheme,
        config: DxConfig?,
        containerWidthPx: Int,
        onBeforeNavigate: (() -> Unit) -> Unit,
        onDataChanged: () -> Unit
    ): View? {
        val dp = activity.resources.displayMetrics.density
        val uiScale = config?.uiScaleFactor() ?: 1f
        val d = dp * uiScale
        fun px(v: Float): Int = (v * d + 0.5f).roundToInt()

        val cardBg = scheme.cardSurface
        val strokeColor = withAlpha(scheme.outlineVariant, if (scheme.isDark) 0xA8 else 0xC8)
        val strokePx = max(1, (1.0f * dp).toInt())
        val softBg = scheme.searchPillSurface
        val inkPrimary = scheme.onSurface
        val inkSecondary = scheme.onSurfaceVariant
        val accent = scheme.primary
        val radPx = (config?.getGlobalCardRadiusDp() ?: 18) * dp
        val snap = PersonalDataStore.load(activity)
        val compact = containerWidthPx < (310f * dp).toInt()

        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardBg, radPx, strokeColor, strokePx)
            val padH = px(if (compact) 12f else 14f)
            val padV = px(if (compact) 11f else 12f)
            setPadding(padH, padV, padH, padV)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        fun header(title: String, sub: String?, actionLabel: String, onAction: () -> Unit): LinearLayout {
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, px(8f))
            }
            row.addView(View(activity).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(accent) }
                layoutParams = LinearLayout.LayoutParams(px(5.5f), px(5.5f)).apply { marginEnd = px(6f) }
            })
            val titleWrap = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            titleWrap.addView(TextView(activity).apply {
                text = title
                textSize = 13.5f * uiScale
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(inkPrimary)
                maxLines = 1
                includeFontPadding = false
            })
            if (!sub.isNullOrBlank()) {
                titleWrap.addView(TextView(activity).apply {
                    text = " · $sub"
                    textSize = 11f * uiScale
                    setTextColor(inkSecondary)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    includeFontPadding = false
                })
            }
            row.addView(titleWrap)
            row.addView(TextView(activity).apply {
                text = actionLabel
                textSize = 10.5f * uiScale
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(accent)
                setPadding(px(8f), px(3.5f), px(8f), px(3.5f))
                background = roundBg(withAlpha(accent, 0x18), 999f * dp, withAlpha(accent, 0x48), strokePx)
                setOnClickListener { onAction() }
            })
            return row
        }

        when (cardId) {
            DxConfig.ME_HUB_CARD_SCHEDULE -> {
                val todayEd = ChineseLunarCalendar.todayEpochDay()
                val week = PersonalDataStore.computeSemesterWeek(snap.timetableMeta, todayEd)
                val dow = PersonalDataStore.dayOfWeekMon1Sun7(todayEd)
                val todayCourses = PersonalDataStore.coursesForDay(snap.courses, dow, week)
                val live = PersonalDataStore.findLiveOrNextCourse(todayCourses, snap.timetableMeta.nodeTimes)
                val openSchedule = {
                    onBeforeNavigate {
                        MePersonalHubDialogs.showTimetableDialog(
                            activity = activity,
                            onImportClick = { onDone ->
                                MePersonalHubEngine.launchScheduleImportPicker(activity) {
                                    onDataChanged()
                                    onDone()
                                }
                            },
                            onChanged = onDataChanged
                        )
                    }
                }
                card.addView(header("今日课程", "第${week}周 ${PersonalDataStore.dayOfWeekShortLabel(dow)}", "周课表", openSchedule))
                if (todayCourses.isEmpty()) {
                    card.addView(TextView(activity).apply {
                        text = if (snap.courses.isEmpty()) "尚未导入课程 · 点击管理或导入课表" else "今日无课 · 点击查看完整周课表"
                        textSize = 11.8f * uiScale
                        setTextColor(inkSecondary)
                        setOnClickListener { openSchedule() }
                    })
                } else {
                    if (live.course != null) {
                        val hero = LinearLayout(activity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPadding(px(10f), px(8f), px(10f), px(8f))
                            background = roundBg(withAlpha(accent, 0x14), px(11f).toFloat(), withAlpha(accent, 0x44), strokePx)
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply { bottomMargin = px(6f) }
                            setOnClickListener { openSchedule() }
                        }
                        val left = LinearLayout(activity).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        }
                        left.addView(TextView(activity).apply {
                            text = live.statusBadge
                            textSize = 10.5f * uiScale
                            typeface = Typeface.DEFAULT_BOLD
                            setTextColor(accent)
                        })
                        left.addView(TextView(activity).apply {
                            text = live.course.name
                            textSize = 13.5f * uiScale
                            typeface = Typeface.DEFAULT_BOLD
                            setTextColor(inkPrimary)
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        })
                        val right = LinearLayout(activity).apply {
                            orientation = LinearLayout.VERTICAL
                            gravity = Gravity.END
                        }
                        right.addView(TextView(activity).apply {
                            text = live.timeRange
                            textSize = 11f * uiScale
                            typeface = Typeface.DEFAULT_BOLD
                            setTextColor(inkPrimary)
                        })
                        if (live.course.room.isNotBlank()) {
                            right.addView(TextView(activity).apply {
                                text = "@${live.course.room}"
                                textSize = 10.2f * uiScale
                                setTextColor(inkSecondary)
                            })
                        }
                        hero.addView(left)
                        hero.addView(right)
                        card.addView(hero)
                    }
                    todayCourses.take(3).forEach { c ->
                        val (sStr, _) = PersonalDataStore.nodeTimeRange(c, snap.timetableMeta.nodeTimes)
                        val row = LinearLayout(activity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPadding(0, px(3f), 0, px(3f))
                            setOnClickListener { openSchedule() }
                        }
                        row.addView(TextView(activity).apply {
                            text = "${c.startNode}节"
                            textSize = 10.5f * uiScale
                            setTextColor(inkSecondary)
                            layoutParams = LinearLayout.LayoutParams(px(34f), ViewGroup.LayoutParams.WRAP_CONTENT)
                        })
                        row.addView(TextView(activity).apply {
                            text = c.name
                            textSize = 12.2f * uiScale
                            typeface = Typeface.DEFAULT_BOLD
                            setTextColor(inkPrimary)
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        })
                        row.addView(TextView(activity).apply {
                            text = sStr
                            textSize = 10.5f * uiScale
                            setTextColor(inkSecondary)
                        })
                        card.addView(row)
                    }
                }
            }

            DxConfig.ME_HUB_CARD_PICKUP -> {
                val pending = snap.pickups.filter { !it.pickedUp }
                val openPickup = {
                    onBeforeNavigate {
                        MePersonalHubDialogs.showPickupCodeDialog(activity) { onDataChanged() }
                    }
                }
                card.addView(header("待取快递", if (pending.isEmpty()) "空" else "${pending.size} 件", "+ 取件码", openPickup))
                if (pending.isEmpty()) {
                    card.addView(TextView(activity).apply {
                        text = "暂无待取包裹 · 点击添加或自动同步"
                        textSize = 11.8f * uiScale
                        setTextColor(inkSecondary)
                        setOnClickListener { openPickup() }
                    })
                } else {
                    pending.take(2).forEach { p ->
                        val pRow = LinearLayout(activity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPadding(px(8f), px(6f), px(8f), px(6f))
                            background = roundBg(softBg, px(10f).toFloat())
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply { bottomMargin = px(5f) }
                            setOnClickListener { openPickup() }
                        }
                        val left = LinearLayout(activity).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        }
                        left.addView(TextView(activity).apply {
                            text = if (PrivacyBlurEngine.isActive()) "••••••" else p.code
                            textSize = 14.5f * uiScale
                            typeface = Typeface.MONOSPACE
                            setTypeface(typeface, Typeface.BOLD)
                            setTextColor(accent)
                        })
                        left.addView(TextView(activity).apply {
                            text = "${p.station} · ${p.carrier}"
                            textSize = 10.5f * uiScale
                            setTextColor(inkSecondary)
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        })
                        pRow.addView(left)
                        pRow.addView(TextView(activity).apply {
                            text = "已取"
                            textSize = 10.5f * uiScale
                            typeface = Typeface.DEFAULT_BOLD
                            setTextColor(accent)
                            setPadding(px(8f), px(4f), px(8f), px(4f))
                            background = roundBg(cardBg, 999f * dp, strokeColor, strokePx)
                            setOnClickListener {
                                PersonalDataStore.togglePickupPicked(activity, p.id)
                                onDataChanged()
                            }
                        })
                        card.addView(pRow)
                    }
                }
            }

            DxConfig.ME_HUB_CARD_ANNIVERSARY -> {
                val todayEd = ChineseLunarCalendar.todayEpochDay()
                val top = snap.anniversaries.sortedByDescending { it.pinned }.take(2)
                val openAnn = {
                    onBeforeNavigate {
                        MePersonalHubDialogs.showAnniversaryDialog(activity) { onDataChanged() }
                    }
                }
                card.addView(header("纪念日", "${snap.anniversaries.size} 项", "管理", openAnn))
                if (top.isEmpty()) {
                    card.addView(TextView(activity).apply {
                        text = "记录重要纪念日或倒数 · 点击添加"
                        textSize = 11.8f * uiScale
                        setTextColor(inkSecondary)
                        setOnClickListener { openAnn() }
                    })
                } else {
                    val gridRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                    top.forEachIndexed { idx, item ->
                        val disp = PersonalDataStore.computeAnniversaryDisplay(item, todayEd)
                        val cell = LinearLayout(activity).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(px(10f), px(8f), px(10f), px(8f))
                            background = roundBg(softBg, px(11f).toFloat(), strokeColor, strokePx)
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                if (idx == 0 && top.size > 1) marginEnd = px(6f)
                            }
                            setOnClickListener { openAnn() }
                        }
                        cell.addView(TextView(activity).apply {
                            text = item.title
                            textSize = 11.5f * uiScale
                            typeface = Typeface.DEFAULT_BOLD
                            setTextColor(inkPrimary)
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        })
                        cell.addView(TextView(activity).apply {
                            text = "${disp.prefixLabel} ${if (disp.isToday) "今天" else "${disp.daysAbs}天"}"
                            textSize = 13.5f * uiScale
                            typeface = Typeface.DEFAULT_BOLD
                            setTextColor(if (disp.isCountdown) accent else inkPrimary)
                            setPadding(0, px(3f), 0, 0)
                        })
                        gridRow.addView(cell)
                    }
                    card.addView(gridRow)
                }
            }

            DxConfig.ME_HUB_CARD_NOTES -> {
                val topNotes = snap.notes.take(2)
                val timeFmt = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
                val openNotes = {
                    onBeforeNavigate {
                        MePersonalHubDialogs.showNotesDialog(activity) { onDataChanged() }
                    }
                }
                card.addView(header("随记", "${snap.notes.size} 条", "+ 记一笔", openNotes))
                if (topNotes.isEmpty()) {
                    card.addView(TextView(activity).apply {
                        text = "随手记下灵感或待办 · 点击记录"
                        textSize = 11.8f * uiScale
                        setTextColor(inkSecondary)
                        setOnClickListener { openNotes() }
                    })
                } else {
                    topNotes.forEach { n ->
                        val row = LinearLayout(activity).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(0, px(3f), 0, px(4f))
                            setOnClickListener { openNotes() }
                        }
                        row.addView(TextView(activity).apply {
                            text = (if (n.pinned) "● " else "") + n.content
                            textSize = 12.2f * uiScale
                            setTextColor(inkPrimary)
                            maxLines = 2
                            ellipsize = TextUtils.TruncateAt.END
                        })
                        row.addView(TextView(activity).apply {
                            text = timeFmt.format(Date(n.updatedAt.takeIf { it > 0 } ?: n.createdAt))
                            textSize = 10f * uiScale
                            setTextColor(inkSecondary)
                        })
                        card.addView(row)
                    }
                }
            }

            else -> return null
        }

        return card
    }

    fun buildMinusOneCardForMeHub(
        activity: Activity,
        cardId: String,
        scheme: MaterialMonetScheme,
        config: DxConfig,
        containerWidthPx: Int
    ): View? {
        val dp = activity.resources.displayMetrics.density
        val uiScale = config.uiScaleFactor()
        val d = dp * uiScale
        fun px(v: Float): Int = (v * d + 0.5f).roundToInt()

        val cardRadPx = config.getMeHubCardRadiusDp() * dp
        val strokeColor = if (scheme.isDark) 0x33FFFFFF else 0x1F14161A
        val strokePx = max(1, (1.0f * dp).toInt())
        val cardFill = scheme.cardSurface
        val softBg = scheme.searchPillSurface
        val inkPrimary = scheme.onSurface
        val inkSecondary = scheme.onSurfaceVariant

        when (cardId) {
            DxConfig.M1_CARD_FLIP -> {
                val initCashflow = config.getMinusOneCardMode() == DxConfig.MINUS_ONE_CARD_CASHFLOW
                val flip = MinusOneFlipCardView(
                    context = activity,
                    scheme = scheme,
                    initialCashflowMode = initCashflow,
                    onModeChanged = { isCashflow ->
                        config.setMinusOneCardMode(
                            if (isCashflow) DxConfig.MINUS_ONE_CARD_CASHFLOW else DxConfig.MINUS_ONE_CARD_WEATHER
                        )
                        if (isCashflow) {
                            WeChatRealDataProvider.refreshCashflowAsync(activity) { }
                        }
                    },
                    onRequestWeatherRefresh = {
                        WeChatRealDataProvider.refreshWeatherAsync(activity, force = true) { }
                    },
                    onRequestCashflowRefresh = {
                        WeChatRealDataProvider.refreshCashflowAsync(activity, force = true) { }
                    }
                )
                flip.bindWeather(WeChatRealDataProvider.getCachedWeather(activity))
                flip.bindCashflow(WeChatRealDataProvider.getCachedCashflow(activity))
                WeChatRealDataProvider.refreshWeatherAsync(activity) { flip.bindWeather(it) }
                WeChatRealDataProvider.refreshCashflowAsync(activity) { flip.bindCashflow(it) }
                return flip
            }

            DxConfig.M1_CARD_WALLET -> {
                val ledgerBg = if (scheme.isDark) 0xFF1D212B.toInt() else scheme.primary
                val ledgerFg = if (scheme.isDark) 0xFFF3F5F8.toInt() else scheme.onPrimary
                val ledgerSub = withAlpha(ledgerFg, 0xB8)
                val wallet = WeChatRealDataProvider.readWalletBalances(activity)
                val halfMaxW = ((containerWidthPx - px(52f)) * 0.5f).coerceAtLeast(90f * dp)

                val card = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    background = roundBg(ledgerBg, cardRadPx, if (scheme.isDark) strokeColor else Color.TRANSPARENT, if (scheme.isDark) strokePx else 0)
                    setPadding(px(16f), px(13f), px(16f), px(15f))
                }
                card.addView(TextView(activity).apply {
                    text = "● 资产概览"
                    textSize = 11.5f * uiScale
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(ledgerSub)
                    setPadding(0, 0, 0, px(10f))
                })
                val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                val balCol = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        WeChatRealDataProvider.startWeChatPluginActivity(
                            activity, "wallet", ".balance.ui.WalletBalanceManagerUI",
                            "com.tencent.mm.plugin.mall.ui.MallIndexUIv2"
                        )
                    }
                }
                balCol.addView(TextView(activity).apply { text = "零钱"; textSize = 11.5f * uiScale; setTextColor(ledgerSub) })
                val balFlow = DotLineNumberFlowView(activity).apply {
                    configure(19f * uiScale, ledgerFg, bold = true, maxWidthPx = halfMaxW, minSizeSp = 11.5f)
                    setFormattedText(if (PrivacyBlurEngine.isActive()) "¥ ••••" else wallet.balanceText, animate = false)
                    setPadding(0, px(5f), 0, 0)
                }
                balCol.addView(balFlow)

                val lqtCol = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(px(12f), 0, 0, 0)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        WeChatRealDataProvider.startWeChatPluginActivity(
                            activity, "wallet", ".balance.ui.lqt.WalletLqtDetailUI",
                            "com.tencent.mm.plugin.mall.ui.MallIndexUIv2"
                        )
                    }
                }
                lqtCol.addView(TextView(activity).apply { text = "零钱通"; textSize = 11.5f * uiScale; setTextColor(ledgerSub) })
                val lqtFlow = DotLineNumberFlowView(activity).apply {
                    configure(19f * uiScale, ledgerFg, bold = true, maxWidthPx = halfMaxW, minSizeSp = 11.5f)
                    setFormattedText(if (PrivacyBlurEngine.isActive()) "¥ ••••" else wallet.lqtText, animate = false)
                    setPadding(0, px(5f), 0, 0)
                }
                lqtCol.addView(lqtFlow)

                row.addView(balCol)
                row.addView(View(activity).apply {
                    setBackgroundColor(withAlpha(ledgerFg, 0x36))
                    layoutParams = LinearLayout.LayoutParams(strokePx, px(30f))
                })
                row.addView(lqtCol)
                card.addView(row)

                WeChatRealDataProvider.refreshWalletBalancesAsync(activity) { updated ->
                    val mask = PrivacyBlurEngine.isActive()
                    balFlow.setFormattedText(if (mask) "¥ ••••" else updated.balanceText, animate = true)
                    lqtFlow.setFormattedText(if (mask) "¥ ••••" else updated.lqtText, animate = true)
                }
                return card
            }

            DxConfig.M1_CARD_QUICK_RAIL -> {
                val rail = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = roundBg(cardFill, cardRadPx, strokeColor, strokePx)
                    setPadding(px(6f), px(12f), px(6f), px(12f))
                }
                val actions = listOf(
                    Triple(DotLineGlyph.SCAN, "扫一扫", "com.tencent.mm.plugin.scanner.ui.BaseScanUI"),
                    Triple(DotLineGlyph.PAY, "收付款", "com.tencent.mm.plugin.offline.ui.WalletOfflineEntranceUI"),
                    Triple(DotLineGlyph.GROUP_CHAT, "发起群聊", null as String?),
                    Triple(DotLineGlyph.NEW_FRIENDS, "添加朋友", "com.tencent.mm.plugin.subapp.ui.pluginapp.AddMoreFriendsUI")
                )
                actions.forEachIndexed { idx, (glyph, label, cls) ->
                    val cell = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        setOnClickListener { WeChatRealDataProvider.openPlusQuickAction(activity, label, cls) }
                    }
                    cell.addView(DotLineIconView(activity, glyph, inkPrimary).apply {
                        layoutParams = LinearLayout.LayoutParams(px(21f), px(21f))
                    })
                    cell.addView(TextView(activity).apply {
                        text = label
                        textSize = 11f * uiScale
                        setTextColor(inkSecondary)
                        setPadding(0, px(5f), 0, 0)
                        maxLines = 1
                    })
                    rail.addView(cell)
                    if (idx < actions.lastIndex) {
                        rail.addView(View(activity).apply {
                            setBackgroundColor(strokeColor)
                            layoutParams = LinearLayout.LayoutParams(strokePx, px(22f))
                        })
                    }
                }
                return rail
            }

            DxConfig.M1_CARD_MOMENTS_DX -> {
                val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                val mom = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = roundBg(cardFill, cardRadPx, strokeColor, strokePx)
                    setPadding(px(14f), px(13f), px(12f), px(13f))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.35f).apply {
                        marginEnd = px(10f)
                    }
                    setOnClickListener {
                        WeChatRealDataProvider.startWeChatActivity(
                            activity,
                            "com.tencent.mm.plugin.sns.ui.improve.ImproveSnsTimelineUI",
                            "com.tencent.mm.plugin.sns.ui.SnsTimeLineUI"
                        )
                    }
                }
                val momText = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                momText.addView(TextView(activity).apply {
                    text = "朋友圈"
                    textSize = 14f * uiScale
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(inkPrimary)
                })
                momText.addView(TextView(activity).apply {
                    text = if (PrivacyBlurEngine.isActive()) "已开启隐私保护" else WeChatRealDataProvider.momentsUnreadSummary
                    textSize = 11f * uiScale
                    setTextColor(inkSecondary)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                mom.addView(momText)
                mom.addView(FrameLayout(activity).apply {
                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(softBg) }
                    layoutParams = LinearLayout.LayoutParams(px(34f), px(34f))
                    addView(DotLineIconView(activity, DotLineGlyph.CAMERA, inkPrimary).apply {
                        layoutParams = FrameLayout.LayoutParams(px(17f), px(17f), Gravity.CENTER)
                    })
                })

                val dx = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = roundBg(scheme.primaryContainer, cardRadPx, withAlpha(scheme.primary, 0x55), strokePx)
                    setPadding(px(14f), px(13f), px(12f), px(13f))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener { SettingsEntry.openDxPanel(activity) }
                }
                dx.addView(TextView(activity).apply {
                    text = "DX 设置"
                    textSize = 14f * uiScale
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(scheme.onPrimaryContainer)
                })
                dx.addView(TextView(activity).apply {
                    text = "外观与功能"
                    textSize = 11f * uiScale
                    setTextColor(withAlpha(scheme.onPrimaryContainer, 0xB0))
                })
                row.addView(mom)
                row.addView(dx)
                return row
            }

            DxConfig.M1_CARD_UTILITY_GRID -> {
                val card = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    background = roundBg(cardFill, cardRadPx, strokeColor, strokePx)
                    setPadding(px(10f), px(14f), px(10f), px(14f))
                }
                val items = listOf(
                    Triple(DotLineGlyph.STAR, "收藏") {
                        WeChatRealDataProvider.startWeChatActivity(activity, "com.tencent.mm.plugin.fav.ui.FavoriteIndexUI")
                    },
                    Triple(DotLineGlyph.CARD, "卡包") {
                        WeChatRealDataProvider.startWeChatActivity(
                            activity,
                            "com.tencent.mm.plugin.card.ui.v3.CardHomePageV3UI",
                            "com.tencent.mm.plugin.card.ui.v2.CardHomePageNewUI",
                            "com.tencent.mm.plugin.card.ui.CardHomePageUI"
                        )
                    },
                    Triple(DotLineGlyph.EMOJI, "表情") {
                        WeChatRealDataProvider.startWeChatActivity(activity, "com.tencent.mm.plugin.emoji.ui.v2.EmojiStoreV2UI")
                    },
                    Triple(DotLineGlyph.VIDEO, "视频号") {
                        WeChatRealDataProvider.startWeChatActivity(
                            activity,
                            "com.tencent.mm.plugin.finder.ui.FinderHomeAffinityUI",
                            "com.tencent.mm.plugin.finder.ui.FinderHomeUI"
                        )
                    },
                    Triple(DotLineGlyph.PAY, "服务") {
                        WeChatRealDataProvider.startWeChatActivity(activity, "com.tencent.mm.plugin.mall.ui.MallIndexUIv2")
                    },
                    Triple(DotLineGlyph.SETTINGS, "微信设置") {
                        WeChatRealDataProvider.startWeChatActivity(
                            activity,
                            "com.tencent.mm.plugin.setting.ui.setting_new.MainSettingsUI",
                            "com.tencent.mm.plugin.setting.ui.setting.SettingsUI"
                        )
                    }
                )
                items.chunked(3).forEachIndexed { rowIdx, chunk ->
                    val r = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { if (rowIdx == 0) bottomMargin = px(12f) }
                    }
                    chunk.forEach { (glyph, label, action) ->
                        val cell = LinearLayout(activity).apply {
                            orientation = LinearLayout.VERTICAL
                            gravity = Gravity.CENTER_HORIZONTAL
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                            setOnClickListener { action() }
                        }
                        cell.addView(FrameLayout(activity).apply {
                            background = roundBg(softBg, px(13f).toFloat(), strokeColor, strokePx)
                            layoutParams = LinearLayout.LayoutParams(px(44f), px(44f))
                            addView(DotLineIconView(activity, glyph, inkPrimary).apply {
                                layoutParams = FrameLayout.LayoutParams(px(21f), px(21f), Gravity.CENTER)
                            })
                        })
                        cell.addView(TextView(activity).apply {
                            text = label
                            textSize = 11.2f * uiScale
                            setTextColor(inkPrimary)
                            setPadding(0, px(6f), 0, 0)
                            maxLines = 1
                        })
                        r.addView(cell)
                    }
                    card.addView(r)
                }
                return card
            }
        }
        return null
    }
}
