package app.wannianli.ui.almanac

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import app.wannianli.R
import app.wannianli.almanac.AlmanacDetail
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.CalligraphyFont
import app.wannianli.ui.calligraphy

/**
 * 黄历 Tab 第 1 页：逐项对齐官方 view_almanac.xml + layout_huangli_item.xml。
 *
 * 参数来源全部为反编译产物（不使用截图量取）：
 * - 布局 / 尺寸 / 文案：apktool_out/res/layout 下的 view_almanac、layout_huangli_item、
 *   layout_huangli_wuxing_item、layout_huangli_luopan_item、layout_view_almanac_yiji、
 *   fragment_almanac_main、fragment_huang_li、include_almanac_share_action
 * - 背景 / 图标：apktool_out/res/drawable-xxhdpi 下的原版 PNG（已拷入 app 模块 res）
 * - 颜色 / 字号：res/values/colors.xml，以及 AlmanacView.java 里的 setTextSize / setTextColor 覆盖
 * - 文本拼接：AlmanacView.java 的 setAlmanacData / setTraditionalAlmanacData /
 *   setTimeJiXiong / setChipGroupText
 *
 * 行高：官方全部是 Android TextView（includeFontPadding=true + 中文 Noto 字体），
 * 单行行盒 ≈ fontSize × 1.343。Compose 默认行盒只有 ≈1.18×，故这里统一显式给 lineHeight。
 */

// ---------------------------------------------------------------- 官方色板
private val C333 = Color(0xFF333333)
private val C666 = Color(0xFF666666)
private val CRed = Color(0xFFD03D3D)
private val C985F1C = Color(0xFF985F1C)
private val CC28237 = Color(0xFFC28237)
private val CC28237_50 = Color(0x7FC28237)
private val CC28237_70 = Color(0x4DC28237)
private val CA34E1D = Color(0xFFA34E1D)
private val CE0433A = Color(0xFFE0433A)
private val C389929 = Color(0xFF389929)
private val C444444 = Color(0xFF444444)
private val CFCD7A7_80 = Color(0x33FCD7A7)
private val C2B2B2B = Color(0xFF2B2B2B)
private val White = Color.White
private val PageBg = Color(0xFFF4F5F7)

/** 1 物理像素（官方大量 layout_height="1px"）：1px / 3.5density 约 0.29dp。 */
private val Hairline = 0.29.dp

/** 官方 Android TextView 中文单行行盒系数（16dp → 75px/3.5 = 21.4dp）。 */
private const val LINE_FACTOR = 1.343f

@Composable
fun OfficialAlmanacPage(
    detail: AlmanacDetail,
    isToday: Boolean,
    nowHourIndex: Int,
    onPrevDay: () -> Unit,
    onNextDay: () -> Unit,
    onPickDate: () -> Unit,
    onToday: () -> Unit,
    onOpenCompass: () -> Unit,
    onOpenShichen: () -> Unit,
    onOpenBaihua: () -> Unit,
    onOpenSchedule: (String) -> Unit,
    onAsk: () -> Unit,
    onOpenGuide: () -> Unit,
    /** 由 AppRoot 持有的纵向滚动状态，返回本页时恢复原位置。 */
    scrollState: ScrollState = rememberScrollState(),
) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PageBg)
            .verticalScroll(scrollState),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
                .background(White),
        ) {
            DateTitleRow(
                date = detail.day.date,
                isToday = isToday,
                onPick = onPickDate,
                onToday = onToday,
            )
            LunarHeader(detail = detail, onPrev = onPrevDay, onNext = onNextDay, onHeaderClick = onOpenBaihua)
            Txt(
                text = yearLine(detail),
                size = 15f,
                color = C666,
                align = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, end = 2.dp, top = 0.6.dp),
            )

            Spacer(Modifier.height(11.4.dp))
            NinePatchBox(
                id = R.drawable.huangli_img_kuang,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
            ) {
                YiJiCard(
                    detail = detail,
                    onTermClick = { onOpenBaihua() },
                    onSchedule = {
                        val d = detail.day.date
                        onOpenSchedule("%04d-%02d-%02d".format(d.year, d.month, d.day))
                    },
                    onAsk = onAsk,
                )
            }

            Spacer(Modifier.height(10.dp))
            AudioBar(onClick = { AudioSpeaker.speak(context, detail) })
            Spacer(Modifier.height(10.dp))

            NinePatchBox(
                id = R.drawable.huangli_img_kuang,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
            ) {
                if (expanded) {
                    HuangLiItemCard(
                        detail = detail,
                        isToday = isToday,
                        nowHourIndex = nowHourIndex,
                        onOpenBaihua = onOpenBaihua,
                        onOpenCompass = onOpenCompass,
                        onOpenShichen = onOpenShichen,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 10.dp)
                    .height(39.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(CFCD7A7_80)
                    .clickable { expanded = !expanded },
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt(text = if (expanded) "收起更多" else "点击查看更多", size = 15f, color = CA34E1D)
                    Spacer(Modifier.width(5.dp))
                    Image(
                        painter = painterResource(
                            if (expanded) R.drawable.arrow_red_up else R.drawable.arrow_red_down,
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(8.67.dp, 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        // 每日黄历指南卡（fragment_almanac_main 的 etTodayAlmanac；官方由广告位下发，
        // 离线时标题仍为「每日黄历指南」，banner 区留白）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 10.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(White)
                .padding(bottom = 12.dp),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    text = "每日黄历指南",
                    color = C2B2B2B,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 20.3.sp,
                    maxLines = 1,
                    // 官方 tvTodayAlmanacTitle 显式 includeFontPadding="false"
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    modifier = Modifier.padding(start = 12.dp, top = 10.dp),
                )
                Spacer(Modifier.height(12.dp))
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .aspectRatio(315f / 120f),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

// ------------------------------------------------------------------ 通用文字

/**
 * 官方 TextView 等价文字：显式行高（默认 size × 1.343，对齐 includeFontPadding 的中文行盒）。
 */
@Composable
private fun Txt(
    text: String,
    size: Float,
    color: Color,
    modifier: Modifier = Modifier,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    bold: Boolean = false,
    lineHeight: Float? = null,
    font: FontFamily? = null,
    weight: FontWeight? = null,
) {
    Text(
        text = text,
        color = color,
        fontSize = size.sp,
        fontFamily = font,
        fontWeight = weight ?: if (bold) FontWeight.Bold else null,
        lineHeight = (lineHeight ?: (size * LINE_FACTOR)).sp,
        textAlign = align,
        maxLines = maxLines,
        // 官方全是 Android TextView（includeFontPadding=true，中文行盒含字体上下留白），
        // Compose 默认 false 会让字形基线整体高约 3px；这里显式打开以对齐基线。
        style = androidx.compose.ui.text.TextStyle(
            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = true),
        ),
        modifier = modifier,
    )
}

// ------------------------------------------------------------------ 标题行

@Composable
private fun DateTitleRow(
    date: SolarDate,
    isToday: Boolean,
    onPick: () -> Unit,
    onToday: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .height(25.dp),
    ) {
        // 官方 RelativeLayout 只把 title_gtime 居中，箭头紧跟文字右侧，故自定义 Layout 摆放。
        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                Txt(
                    text = "%d年%02d月%02d日".format(date.year, date.month, date.day),
                    size = 14f,
                    color = C666,
                    lineHeight = 18.9f,
                    modifier = Modifier.clickable(onClick = onPick),
                )
                Image(
                    painter = painterResource(R.drawable.huangli_time_arrow_down),
                    contentDescription = null,
                    modifier = Modifier
                        .size(7.dp, 4.dp)
                        .clickable(onClick = onPick),
                )
                if (!isToday) {
                    Image(
                        painter = painterResource(R.drawable.huangli_time_backtoday),
                        contentDescription = "回到今天",
                        modifier = Modifier
                            .size(15.dp)
                            .clickable(onClick = onToday),
                    )
                }
            },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val placeables = measurables.map {
                it.measure(Constraints(maxWidth = constraints.maxWidth, maxHeight = height))
            }
            val text = placeables[0]
            val arrow = placeables[1]
            val textLeft = (width - text.width) / 2
            layout(width, height) {
                text.place(textLeft, (height - text.height) / 2)
                val gap3 = 3.dp.roundToPx()
                arrow.place(textLeft + text.width + gap3, (height - arrow.height) / 2)
                if (placeables.size > 2) {
                    val gap6 = 6.dp.roundToPx()
                    placeables[2].place(
                        textLeft + text.width + gap3 + arrow.width + gap6,
                        (height - placeables[2].height) / 2,
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 大字农历

@Composable
private fun LunarHeader(
    detail: AlmanacDetail,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onHeaderClick: () -> Unit,
) {
    val day = detail.day
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.btn_huangli_left),
            contentDescription = "前一天",
            modifier = Modifier
                .width(32.dp)
                .height(40.dp)
                .clickable(onClick = onPrev),
        )
        Spacer(Modifier.width(20.dp))
        // 官方 layout_time：tv_date 高 146px = 41.7dp，节气角标 18x30dp 与文字顶部对齐
        Row(verticalAlignment = Alignment.Top) {
            Txt(
                text = calligraphy(day.lunarDisplay),
                size = 41f,
                color = CRed,
                font = CalligraphyFont,
                lineHeight = 41.7f,
                modifier = Modifier.clickable(onClick = onHeaderClick),
            )
            day.solarTerm?.let { term ->
                Box(
                    modifier = Modifier
                        .width(18.dp)
                        .height(30.dp)
                        .backgroundNinePatch(R.drawable.jieqi_bg)
                        .clickable(onClick = onHeaderClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Txt(text = term, size = 10f, color = White, lineHeight = 13.4f, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.width(20.dp))
        Image(
            painter = painterResource(R.drawable.btn_huangli_right),
            contentDescription = "后一天",
            modifier = Modifier
                .width(32.dp)
                .height(40.dp)
                .clickable(onClick = onNext),
        )
    }
}

// ------------------------------------------------------------------ 宜忌

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YiJiCard(
    detail: AlmanacDetail,
    onTermClick: (String) -> Unit,
    onSchedule: () -> Unit,
    onAsk: () -> Unit,
) {
    // 官方 ll_yi_ji 是 ConstraintLayout：img_yi / img_ji 都贴父左边缘，
    // 两个 ChipGroup 在各自图标右侧，ll_jiri_search（日程/问问）贴父右边缘并上下居中。
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 5.dp, bottom = 5.86.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(top = 4.13.dp, bottom = 6.4.dp)) {
                Image(
                    painter = painterResource(R.drawable.huangli_img_yi),
                    contentDescription = null,
                    modifier = Modifier.size(21.dp),
                )
                Spacer(Modifier.width(5.dp))
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.85.dp),
                ) {
                    detail.yi.ifEmpty { listOf("暂无") }.forEach { Chip(it, C389929, onTermClick) }
                }
            }
            Spacer(Modifier.height(3.14.dp))
            Row(verticalAlignment = Alignment.Top) {
                Image(
                    painter = painterResource(R.drawable.huangli_img_ji),
                    contentDescription = null,
                    modifier = Modifier.size(21.dp),
                )
                Spacer(Modifier.width(5.dp))
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.85.dp),
                ) {
                    detail.ji.ifEmpty { listOf("暂无") }.forEach { Chip(it, C444444, onTermClick) }
                }
            }
        }
        Spacer(Modifier.width(11.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ImageButton56("日程", CE0433A, R.drawable.huangli_btn_ze, onSchedule)
            Spacer(Modifier.height(7.dp))
            ImageButton56("问问", CA34E1D, R.drawable.huangli_btn_ce, onAsk)
        }
    }
}
@Composable
private fun Chip(text: String, color: Color, onClick: (String) -> Unit) {
    if (text == "暂无") {
        Txt(text = text, size = 13f, color = color)
        return
    }
    // 官方 chip 是 13dp TextView + padding(4dp,0,4dp,1dp) + 1px 描边，实测行盒 65px(18.57dp)；
    // Compose 会把 lineHeight 量化到整数 dp，故这里显式固定高度。
    Box(
        modifier = Modifier
            .height(18.57.dp)
            .borderHairline(color, 4.dp)
            .clickable { onClick(text) }
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(
            text = text,
            size = 13f,
            color = color,
            lineHeight = 17.6f,
            maxLines = 1,
            // includeFontPadding 让字形整体下移约 3px，这里回补，保持墨迹与官方 chip 一致
            modifier = Modifier.offset(y = (-0.86).dp),
        )
    }
}

@Composable
private fun ImageButton56(text: String, textColor: Color, @DrawableRes bg: Int, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(56.dp)
            .height(28.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(bg),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
        )
        Txt(
            text = text,
            size = 14f,
            color = textColor,
            lineHeight = 18.9f,
            maxLines = 1,
            modifier = Modifier.offset(y = (-0.86).dp),
        )
    }
}

// ------------------------------------------------------------------ 收听条

@Composable
private fun AudioBar(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 15.dp)
            .height(40.dp)
            .backgroundNinePatch(R.drawable.huangli_img_btn)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 官方 ivAudioAnimation 只在上层有音频数据时才做扫光/呼吸动画，静默态 alpha=0（仍占位）
            Image(
                painter = painterResource(R.drawable.home_almanac_audio_play),
                contentDescription = null,
                alpha = 0f,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(6.dp))
            Txt(text = "今日宜忌，点击收听", size = 14f, color = White, lineHeight = 18.9f)
        }
    }
}

// ------------------------------------------------------------------ 黄历大卡

@Composable
private fun HuangLiItemCard(
    detail: AlmanacDetail,
    isToday: Boolean,
    nowHourIndex: Int,
    onOpenBaihua: () -> Unit,
    onOpenCompass: () -> Unit,
    onOpenShichen: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        // huangli_guide：左右 15dp
        Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp)) {
            // 黄帝纪元：paddingTop/Bottom 9dp + 单行 21.4dp
            Txt(
                text = "黄帝纪元" + ChineseYearText.of(detail.huangDiYear) + "年",
                size = 16f,
                color = C333,
                align = TextAlign.Center,
                lineHeight = 21.4f,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenBaihua)
                    .padding(start = 0.dp, end = 0.dp, top = 8.86.dp, bottom = 7.71.dp),
            )
            HLine(0.5.dp, C985F1C)
            HLine(2.dp, CC28237_50, top = 2.dp)

            // 四宫格（58dp）
            Row(
                modifier = Modifier.fillMaxWidth().height(58.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuadCell("五行", detail.wuxing, Modifier.weight(1f))
                VLine(height = 14.dp)
                QuadCell("值神", detail.zhiShen, Modifier.weight(1f))
                VLine(height = 14.dp)
                QuadCell("冲煞", chongShaShort(detail.chongSha), Modifier.weight(1f))
                VLine(height = 14.dp)
                QuadCell("星宿", detail.xingXiu.take(3), Modifier.weight(1f))
            }
            HLine(Hairline, CC28237_70)

            // 方位区（74dp）：财神/喜神 | 罗盘图 | 福神/阳贵
            Row(Modifier.fillMaxWidth().height(74.dp)) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    DirCell("财神", detail.directions.caiShen, Modifier.weight(1f), onOpenCompass)
                    HLine(Hairline, CC28237_70)
                    DirCell("喜神", detail.directions.xiShen, Modifier.weight(1f), onOpenCompass)
                }
                VLine(fill = true)
                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight().clickable(onClick = onOpenCompass),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.huangli_img_luopan),
                        contentDescription = "罗盘",
                        modifier = Modifier.size(65.dp),
                    )
                }
                VLine(fill = true)
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    DirCell("福神", detail.directions.fuShen, Modifier.weight(1f), onOpenCompass)
                    HLine(Hairline, CC28237_70)
                    DirCell("阳贵", detail.directions.yangGui, Modifier.weight(1f), onOpenCompass)
                }
            }
            HLine(Hairline, CC28237_70)

            // 三栏明细（163dp）：胎神+吉神 | 彭祖 | 建除+凶神
            // 与真机基线对齐：方位区（74dp）与三栏之间的留白比 Compose 默认多约 5px
            Row(Modifier.fillMaxWidth().padding(top = 0.71.dp).height(163.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    DetailCell("今日胎神", detail.taiShen, Modifier.weight(59f), onOpenBaihua, lines = 1)
                    HLine(Hairline, CC28237_70)
                    DetailCell("吉神宜趋", wrapPairs(detail.jiShen, 3), Modifier.weight(104f), onOpenBaihua, lines = 2)
                }
                VLine(fill = true)
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    DetailCell(
                        "彭祖百忌",
                        pengZuLines(detail.pengZu),
                        Modifier.weight(1f),
                        onOpenBaihua,
                        lines = 4,
                        lineHeight = 17.7f,
                    )
                }
                VLine(fill = true)
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    DetailCell("建除十二神", detail.jianChuDay, Modifier.weight(59f), onOpenBaihua, lines = 1)
                    HLine(Hairline, CC28237_70)
                    DetailCell("凶神宜忌", wrapPairs(detail.xiongShen, 3), Modifier.weight(104f), onOpenBaihua, lines = 2)
                }
            }
        }

        // 时辰 / 白话文：左右 15dp
        Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp)) {
            HLine(Hairline, CC28237_70)
            // ll_time_jixiong：上下 5dp，右侧 5dp；12 列各 16dp 文字（代码里覆盖成 13sp）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 5.dp, end = 5.dp, bottom = 5.dp)
                    .clickable(onClick = onOpenShichen),
            ) {
                Txt(
                    text = "时辰\n宜忌",
                    size = 16f,
                    color = CRed,
                    align = TextAlign.Center,
                    lineHeight = 26.1f,
                    modifier = Modifier.padding(horizontal = 2.dp).align(Alignment.CenterVertically),
                )
                detail.shichen.take(12).forEachIndexed { index, row ->
                    val highlight = isToday && index == nowHourIndex
                    val color = if (highlight) CRed else C333
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Txt(row.ganzhi.take(1), size = 13f, color = color, lineHeight = 17.4f, maxLines = 1)
                        Txt(row.ganzhi.drop(1).take(1), size = 13f, color = color, lineHeight = 17.4f, maxLines = 1)
                        Txt(if (row.lucky) "吉" else "凶", size = 13f, color = color, lineHeight = 17.4f, maxLines = 1)
                    }
                }
            }
            HLine(2.dp, CC28237_50)
            HLine(0.5.dp, C985F1C, top = 2.dp)
            // 查看白话文（35dp）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(35.dp)
                    .clickable(onClick = onOpenBaihua),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.icon_huangli_book),
                    contentDescription = null,
                    modifier = Modifier.size(19.dp, 13.67.dp),
                )
                Spacer(Modifier.width(5.dp))
                Txt(text = "查看白话文", size = 15f, color = CA34E1D, lineHeight = 20.3f)
            }
        }
    }
}

@Composable
private fun QuadCell(title: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Txt(text = title, size = 16f, color = CRed, lineHeight = 21.4f, maxLines = 1)
        // 官方 tv_value：15dp + lineSpacingMultiplier 1.2 → 行盒 71px(20.3dp)；
        // Compose 单行行盒实测 75px，这里用固定高度盒把多出的 4px 去掉
        Box(Modifier.padding(top = 1.dp).height(20.3.dp), contentAlignment = Alignment.Center) {
            Txt(
                text = value,
                size = 15f,
                color = C333,
                lineHeight = 20.3f,
                maxLines = 1,
                modifier = Modifier.offset(y = (-1.14).dp),
            )
        }
    }
}

@Composable
private fun DirCell(title: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier = modifier.fillMaxWidth().clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(text = title, size = 16f, color = CC28237, lineHeight = 21.4f, maxLines = 1)
            Spacer(Modifier.width(2.5.dp))
            Txt(text = value, size = 15f, color = C333, lineHeight = 20.3f, maxLines = 1)
        }
    }
}

@Composable
private fun DetailCell(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    lines: Int = 1,
    lineHeight: Float? = null,
) {
    Box(modifier = modifier.fillMaxWidth().clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        // 官方三栏内容在 163dp 区块内垂直居中；本机字形行盒略高于官方，
        // 实测整块内容比官方高 2px，这里下移 0.57dp 对齐（与官方实测行位置逐行一致）。
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier,
        ) {
            Txt(text = title, size = 16f, color = CRed, lineHeight = 21.4f, maxLines = 1)
            Txt(
                text = value,
                size = 15f,
                color = C333,
                align = TextAlign.Center,
                maxLines = lines,
                lineHeight = lineHeight ?: 21.7f,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
    }
}

// ------------------------------------------------------------------ 线条 / 背景

@Composable
private fun HLine(thickness: Dp, color: Color, top: Dp = 0.dp) {
    Column {
        if (top > 0.dp) Spacer(Modifier.height(top))
        Box(Modifier.fillMaxWidth().height(thickness).background(color))
    }
}

@Composable
private fun VLine(height: Dp = 0.dp, fill: Boolean = false) {
    if (fill) {
        Box(Modifier.width(Hairline).fillMaxHeight().background(CC28237_70))
    } else {
        Box(Modifier.width(Hairline).height(height).background(CC28237_70))
    }
}

/** 用官方 9-patch / 位图作为背景：NinePatchDrawable 由系统按拉伸标记绘制，与官方渲染一致。 */
@Composable
private fun Modifier.backgroundNinePatch(@DrawableRes id: Int): Modifier {
    val context = LocalContext.current
    return this.drawBehind {
        val drawable = ResourcesCompat.getDrawable(context.resources, id, context.theme) ?: return@drawBehind
        drawable.setBounds(0, 0, size.width.toInt(), size.height.toInt())
        drawIntoCanvas { canvas -> drawable.draw(canvas.nativeCanvas) }
    }
}

@Composable
private fun NinePatchBox(
    @DrawableRes id: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier.backgroundNinePatch(id)) { content() }
}

@Composable
private fun Modifier.borderHairline(color: Color, radius: Dp): Modifier {
    val density = LocalDensity.current
    val onePx = with(density) { 1.toDp() }
    return this
        .clip(RoundedCornerShape(radius))
        .then(Modifier.border(onePx, color, RoundedCornerShape(radius)))
}

// ------------------------------------------------------------------ 文本拼接（对齐 AlmanacView）

/** tv_year 文案：丙午年 己亥月 丙午日[属马] 周六 第48周 （官方末尾还带一个空格）。 */
private fun yearLine(detail: AlmanacDetail): String {
    val day = detail.day
    return buildString {
        append(day.ganzhi.year).append("年 ")
        append(day.ganzhi.month).append("月 ")
        append(day.ganzhi.day).append("日[属").append(day.zodiac).append("] ")
        append(day.weekName)
        append(" 第").append(day.weekOfYear).append("周 ")
    }
}

/** 冲煞：主卡用 `d.b()` 的简写「冲X 煞Y」，不带括号干支（完整版在白话文页）。 */
private fun chongShaShort(full: String): String {
    val noParen = full.replace(Regex("\\([^)]*\\)"), "")
    return if ("煞" in noParen && " 煞" !in noParen) noParen.replaceFirst("煞", " 煞") else noParen
}

/** 吉神宜趋 / 凶神宜忌：按官方规则每行 2 词、最多 maxLines 行（多余丢弃）。 */
private fun wrapPairs(words: List<String>, maxLines: Int): String {
    if (words.isEmpty()) return "暂无"
    val take = words.take(maxLines * 2)
    return take.chunked(2).joinToString("\n") { it.joinToString(" ") }
}

/** 彭祖百忌：两句各对半劈开，拼成 4 行（AlmanacView.java:1492-1508）。 */
private fun pengZuLines(pengZu: String): String {
    val parts = pengZu.split(" ").filter { it.isNotBlank() }
    if (parts.size < 2) return pengZu
    val a = parts[0]
    val b = parts[1]
    if (a.isEmpty() || b.isEmpty()) return pengZu
    val ai = a.length / 2
    val bi = b.length / 2
    return listOf(a.substring(0, ai), a.substring(ai), b.substring(0, bi), b.substring(bi))
        .joinToString("\n")
}

/** 黄帝纪元中文数字（官方 h1.e()：逐位 + 位权，非标准读数）。 */
private object ChineseYearText {
    private val DIGITS = arrayOf("零", "一", "二", "三", "四", "五", "六", "七", "八", "九")
    private val UNITS = arrayOf("", "十", "百", "千", "万", "十", "百", "千", "亿")

    fun of(value: Int): String {
        val s = value.toString()
        val sb = StringBuilder()
        for ((i, ch) in s.withIndex()) {
            val d = ch - '0'
            sb.append(DIGITS[d])
            if (d != 0) sb.append(UNITS[s.length - 1 - i])
        }
        return sb.toString()
    }
}

/** 用系统 TTS 朗读当日宜忌（官方为音频节目，此处用本地 TTS 兜底）。 */
private object AudioSpeaker {
    private var tts: android.speech.tts.TextToSpeech? = null
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    /**
     * 用系统 TTS 朗读当日宜忌（官方为音频节目流，离线版做等价兜底）。
     *
     * 注意：`TextToSpeech` 的初始化是异步的，必须等 `onInit(SUCCESS)` 之后才能
     * `setLanguage` / `speak`，否则 logcat 会报 "not bound to TTS engine"（R36 实测踩到）。
     */
    fun speak(context: android.content.Context, detail: AlmanacDetail) {
        val appContext = context.applicationContext
        val text = "农历${detail.day.lunarDisplay}。宜：${detail.yi.joinToString("，")}。忌：${detail.ji.joinToString("，")}。"
        runCatching {
            tts?.stop()
            tts?.shutdown()
            tts = null
            handler.post {
                var engine: android.speech.tts.TextToSpeech? = null
                engine = android.speech.tts.TextToSpeech(appContext) { status ->
                    if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                        runCatching {
                            engine?.language = java.util.Locale.SIMPLIFIED_CHINESE
                            engine?.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "almanac")
                        }.onFailure {
                            Toast.makeText(appContext, "朗读不可用", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(appContext, "朗读不可用", Toast.LENGTH_SHORT).show()
                        engine?.shutdown()
                    }
                }
                tts = engine
                // 官方音频约 20~40s，这里 45s 后释放，避免长驻占用引擎
                handler.postDelayed({ engine?.stop(); engine?.shutdown(); if (tts === engine) tts = null }, 45_000)
            }
        }.onFailure {
            Toast.makeText(appContext, "朗读不可用", Toast.LENGTH_SHORT).show()
        }
    }
}