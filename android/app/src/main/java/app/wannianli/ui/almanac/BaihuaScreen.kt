package app.wannianli.ui.almanac

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.AppContainer
import app.wannianli.R
import app.wannianli.almanac.AlmanacDetail
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.common.shareText
import app.wannianli.ui.common.toShareText

/**
 * 黄历「现代文」（官方 `AlmanacModernChineseActivity` + `activity_almanac_modern_chinese.xml`）。
 *
 * 逐项还原官方结构：
 * - 顶栏 `rl_title`（46dp，红底）：左 46dp 返回按钮（`icon_back`）、居中 20dp 白字「黄历现代文」、
 *   右侧 `include_almanac_share_action`（30dp 图标 + 15dp「分享」）
 * - 内容区 `@color/color_FFF7ED`，`ll_content` 左右 5dp
 * - 每个词条：`view_almanac_item.xml`
 *   - 标题卡：48dp 高、左右 10dp、上间距 18dp；背景 `bg_almanac_yellow_stroke`（2dp #F7D5B2 描边 + #FFF7ED 填充）、
 *     四角 `ic_almanac_corner_*`（24.86dp）、内衬 #F7D5B2 条（左右 12dp、上下 4dp）、
 *     标题 17dp #8c3006、左 padding 29dp、`ic_almanac_item_title` 图标 + 5dp 间距
 *   - 说明 `tv_desc`：15dp #666666、padding 10dp/5dp、上间距 10dp、行间距 +5dp
 *   - 正文卡：上间距 7dp，同款描边背景；内边距 10/20/10/30dp
 *     - 宜/忌：先一行 `ic_yi`/`ic_ji` 图标（17.14dp，左外边距 10dp），再逐词「值 + 解释」两行
 *     - 每条：外层 padding 10dp/5dp，值 15dp（类型色），解释 15dp #666666（空则「无」）
 */
@Composable
fun BaihuaScreen(date: SolarDate, onBack: () -> Unit) {
    val context = LocalContext.current
    val detail = remember(date) { AppContainer.almanac.detailOf(date) }
    val explain: (String) -> String? = { AppContainer.almanac.explain(it) }
    val sections = remember(detail) { buildSections(detail) }
    val navTitles = remember { sections.map { it.navTitle } }

    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var navVisible by remember { mutableStateOf(false) }
    var currentSection by remember { mutableIntStateOf(0) }
    val sectionTops = remember { IntArray(sections.size) }

    // 官方：滚动时显示右侧导航，停止 2.5s 后隐藏（handler 1001/1002）
    LaunchedEffect(Unit) {
        snapshotFlow { scroll.isScrollInProgress }.collect { scrolling ->
            if (scrolling) {
                navVisible = true
            } else {
                delay(2500)
                navVisible = false
            }
        }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { scroll.value }.collect { v ->
            currentSection = sectionTops.indexOfLast { it <= v }.coerceAtLeast(0)
        }
    }

    Column(Modifier.fillMaxSize().background(OfficialBaihuaColor.ContentBg)) {
        BaihuaTopBar(
            onBack = onBack,
            onShare = { context.shareText(detail.toShareText()) },
        )
        Box(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(horizontal = 5.dp),
            ) {
                sections.forEachIndexed { index, section ->
                    // 注意：分区根节点是「标题卡 + 说明 + 正文卡」多段，必须用 Column 竖排（Box 会叠在一起）
                    Column(
                        modifier = Modifier.onGloballyPositioned {
                            sectionTops[index] = it.positionInParent().y.toInt()
                        },
                    ) {
                        BaihuaSection(section = section, explain = explain)
                    }
                    if (index == sections.lastIndex) Spacer(Modifier.height(20.dp))
                }
            }
            // 右侧「分区导航」：官方 r0（25dp×40dp 单元、13sp 白字、上/下内边距 10dp、左右 2.5dp、
            // 单元下间距 5dp；滚动时淡入，停止 2.5s 后淡出；点击跳转到对应分区）
            androidx.compose.animation.AnimatedVisibility(
                visible = navVisible,
                enter = fadeIn(animationSpec = tween(200)),
                exit = fadeOut(animationSpec = tween(300)),
                modifier = Modifier.align(Alignment.CenterEnd),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 2.5.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    navTitles.forEachIndexed { index, title ->
                        Box(
                            modifier = Modifier
                                .padding(bottom = 5.dp)
                                .width(25.dp)
                                .height(40.dp)
                                .clickable {
                                    scope.launch {
                                        scroll.animateScrollTo(sectionTops.getOrElse(index) { 0 })
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(
                                    if (index == currentSection) R.drawable.ic_right_nav_selected
                                    else R.drawable.ic_right_nav,
                                ),
                                contentDescription = null,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Text(
                                text = title,
                                color = Color.White,
                                fontSize = 13.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 顶部栏

@Composable
private fun BaihuaTopBar(onBack: () -> Unit, onShare: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(OfficialBaihuaColor.NavBg)
            .statusBarsPadding()
            .height(46.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // button_back：46dp 宽（nav btn：paddingHorizontal 8dp + icon）
        Box(
            modifier = Modifier
                .width(46.dp)
                .height(46.dp)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.icon_back),
                contentDescription = "返回",
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White),
                modifier = Modifier.size(30.dp),
            )
        }
        Text(
            text = "黄历现代文",
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Normal,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier
                .weight(1f)
                .offset(y = (-0.86).dp)
                .padding(horizontal = 4.dp),
        )
        // include_almanac_share_action：30dp 图标 + 2dp + 15dp「分享」，paddingStart 4dp / end 12dp
        Row(
            modifier = Modifier
                .height(46.dp)
                .clickable(onClick = onShare)
                .padding(start = 4.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_almanac_daily_sign_share),
                contentDescription = null,
                modifier = Modifier.size(30.dp),
            )
            Spacer(Modifier.width(2.dp))
            Text("分享", color = Color.White, fontSize = 15.sp, maxLines = 1)
        }
    }
}

// ------------------------------------------------------------------ 区块

private data class BaihuaSection(
    val title: String,
    /** 右侧导航用短标题（官方 
avTitleList） */
    val navTitle: String,
    val desc: String,
    val groups: List<BaihuaGroup>, // 每组 = 一块正文卡（官方一个 k0）
)

/**
 * 一块正文卡：官方 k0。
 * 宜/忌组在卡片顶部先画一次 ic_yi / ic_ji 图标，再逐条「值 + 解释」。
 */
private data class BaihuaGroup(
    val kind: Int = 0,
    val items: List<BaihuaEntry>,
)

/**
 * [kind] 0=普通（#dc915b）、1=宜（#4A923E）、2=忌（#d44429）。
 * [desc] 为显式解释（官方部分条目直接给定，如「黄帝纪元」），为 null 时查 `huanglibaihua`。
 */
private data class BaihuaEntry(
    val value: String,
    val kind: Int = 0,
    val desc: String? = null,
)

@Composable
private fun BaihuaSection(section: BaihuaSection, explain: (String) -> String?) {
    // ---- 标题卡（48dp，左右 10dp，上间距 18dp）
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .padding(top = 18.57.dp)
            .height(48.dp),
    ) {
        YellowStrokeCard()
        // 内衬 #F7D5B2 条：左右 12dp、上下 4dp（描边 2dp 之内）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 4.dp)
                .background(OfficialBaihuaColor.Band),
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 29.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_almanac_item_title),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = section.title,
                color = OfficialBaihuaColor.TitleText,
                fontSize = 17.sp,
                maxLines = 1,
                style = OfficialBaihuaText,
            )
        }
    }

    // ---- 说明（15dp #666，padding 10/5dp，上间距 10dp，行间距 +5dp）
    if (section.desc.isNotEmpty()) {
        DescText(
            text = section.desc,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .padding(top = 10.dp, bottom = 5.dp),
        )
    }

    // ---- 正文卡（官方每个 k0 一块，上间距 7dp）
    section.groups.forEach { group ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .padding(top = 7.dp),
        ) {
            YellowStrokeCard()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 20.dp, bottom = 30.dp),
            ) {
                // 宜 / 忌：卡片顶部先画一次图标（官方 k0.c 只在循环外调用一次）
                if (group.kind == 1 || group.kind == 2) {
                    Image(
                        painter = painterResource(
                            if (group.kind == 1) R.drawable.ic_yi else R.drawable.ic_ji,
                        ),
                        contentDescription = null,
                        modifier = Modifier
                            .padding(start = 10.dp)
                            .size(20.dp),
                    )
                }
                group.items.forEach { entry ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 10.dp, top = 5.dp, bottom = 5.71.dp),
                    ) {
                        // 官方「值」= 15dp TextView：行盒 20.3dp（71px），墨迹在盒内居中
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(20.3.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                text = entry.value,
                                color = when (group.kind) {
                                    1 -> OfficialBaihuaColor.YiText
                                    2 -> OfficialBaihuaColor.JiText
                                    else -> OfficialBaihuaColor.ValueText
                                },
                                fontSize = 15.sp,
                                lineHeight = 20.3.sp,
                                style = OfficialBaihuaText,
                                maxLines = 1,
                                modifier = Modifier.offset(y = (-1.14).dp),
                            )
                        }
                        // 官方 value 与 desc 间距 2dp(7px)；Compose 文本盒自带 4px 上留白，这里回补
                        Spacer(Modifier.height(1.43.dp))
                        val desc = entry.desc ?: explain(entry.value)
                        DescText(text = if (desc.isNullOrEmpty()) "无" else desc)
                    }
                }
            }
        }
    }
}

/**
 * 官方 `bg_almanac_yellow_stroke`：2dp #F7D5B2 描边 + #FFF7ED 填充 + 四角 `ic_almanac_corner_*`。
 *
 * 走 `BoxScope.matchParentSize()`：外层 Box 的高度由内容决定，滚动容器里 `fillMaxSize()` 会塌成 0。
 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.YellowStrokeCard() {
    Box(
        modifier = Modifier
            .matchParentSize()
            .background(OfficialBaihuaColor.ContentBg)
            .border(2.dp, OfficialBaihuaColor.Band),
    )
    Box(Modifier.matchParentSize()) {
        // 四角装饰（官方 4 张 87px PNG，按密度换算 29dp）
        CornerImages()
    }
}


@Composable
private fun androidx.compose.foundation.layout.BoxScope.CornerImages() {
    Image(
        painter = painterResource(R.drawable.ic_almanac_corner_lefttop),
        contentDescription = null,
        modifier = Modifier.align(Alignment.TopStart).size(29.dp),
    )
    Image(
        painter = painterResource(R.drawable.ic_almanac_corner_righttop),
        contentDescription = null,
        modifier = Modifier.align(Alignment.TopEnd).size(29.dp),
    )
    Image(
        painter = painterResource(R.drawable.ic_almanac_corner_leftbottom),
        contentDescription = null,
        modifier = Modifier.align(Alignment.BottomStart).size(29.dp),
    )
    Image(
        painter = painterResource(R.drawable.ic_almanac_corner_rightbottom),
        contentDescription = null,
        modifier = Modifier.align(Alignment.BottomEnd).size(29.dp),
    )
}

// ------------------------------------------------------------------ 数据组装

/** 官方 `getData()`：11 个分区，标题 + 说明 + 条目值（解释来自 `huanglibaihua`）。 */
private fun buildSections(detail: AlmanacDetail): List<BaihuaSection> {
    val d = detail.day
    val huangDiLine = "公元%d年%02d月%02d日 = 黄帝纪元%d年"
        .format(d.date.year, d.date.month, d.date.day, detail.huangDiYear)
    val huangDiDesc = "黄帝纪年是根据黄帝历和天干地支，以及帝王世系表推算的华夏人文初祖黄帝即位，" +
        "以及创制历法的时间开始纪年。公元前2697年是干支纪年的开始，华夏族是最早创制历法的三大民族之一。" +
        "黄帝纪年影响深远，农历、道教历法均始于黄帝纪年为元年，为中国传统历法开始之年史开元。"

    fun plain(vararg values: String) = BaihuaGroup(0, values.map { BaihuaEntry(it) })

    return listOf(
        // 官方把「公元…= 黄帝纪元…年」作为值、长解释作为同一条目的说明（本区块无分区说明）
        BaihuaSection(
            title = "黄帝纪元",
            navTitle = "黄帝",
            desc = "",
            groups = listOf(BaihuaGroup(0, listOf(BaihuaEntry(huangDiLine, desc = huangDiDesc)))),
        ),
        // 宜 / 忌 = 两块正文卡（各带一次图标）
        BaihuaSection(
            title = "宜忌",
            navTitle = "宜忌",
            desc = "",
            groups = listOf(
                BaihuaGroup(1, detail.yi.map { BaihuaEntry(it) }),
                BaihuaGroup(2, detail.ji.map { BaihuaEntry(it) }),
            ),
        ),
        BaihuaSection(
            title = "冲煞",
            navTitle = "冲煞",
            desc = "",
            groups = listOf(plain(detail.chongShaPlain)),
        ),
        BaihuaSection(
            title = "值神",
            navTitle = "值神",
            desc = "古人认为每天都有一个星神值日，如果遇到青龙、明堂、金匮、天德、玉堂、司命六个吉神值日，诸事皆宜，称为黄道吉日。\n" +
                "如果遇到天刑、朱雀、白虎、天牢、玄武、勾陈六个凶神当道，或遇到天象异常如日食、月食、日中黑子、彗星见、变星见、陨石坠落等，这一天就是不吉利的，称为黑道凶日。",
            groups = listOf(plain(detail.zhiShen)),
        ),
        BaihuaSection(
            title = "五行",
            navTitle = "五行",
            desc = "今日的日柱干支。",
            groups = listOf(plain(detail.wuxing)),
        ),
        BaihuaSection(
            title = "吉神宜趋",
            navTitle = "吉神",
            desc = "宜接近，会有吉利的神明，吉神或凶神通称为神煞，一般代表的是天干地支特殊组合的关系，有年、月、日、时四类神煞。",
            groups = listOf(BaihuaGroup(0, detail.jiShen.map { BaihuaEntry(it) })),
        ),
        BaihuaSection(
            title = "凶神宜忌",
            navTitle = "凶神",
            desc = "应远离，会有冲犯不好的事发生的神明，吉神或凶神通称为神煞，一般代表的是天干地支特殊组合的关系，有年、月、日、时四类神煞。",
            groups = listOf(BaihuaGroup(0, detail.xiongShen.map { BaihuaEntry(it) })),
        ),
        BaihuaSection(
            title = "今日胎神",
            navTitle = "胎神",
            desc = "古老的传说中，一直有所谓的胎神存在，黄历上可见胎神的项目，胎神是保护胎儿的神明，" +
                "与胎儿的成长安危息息相关，因此胎神每日的位置所在，就不可以随意敲打或者移动物件，" +
                "会让胎神不高兴，使得胎儿不利，甚至造成胎儿流产。",
            groups = listOf(plain(detail.taiShen)),
        ),
        BaihuaSection(
            title = "彭祖百忌",
            navTitle = "彭祖",
            desc = "指天干地支记日中的某日或者当日里的某时不要做某事否则会发生某事。",
            groups = listOf(
                BaihuaGroup(0, detail.pengZu.split(" ").filter { it.isNotBlank() }.map { BaihuaEntry(it) }),
            ),
        ),
        BaihuaSection(
            title = "建除十二神",
            navTitle = "建除",
            desc = "指建、除、满、平、定、执、破、危、成、收、开、闭。在农历中值星即以此十二字为序，周而复始。",
            groups = listOf(plain(detail.jianChuDay)),
        ),
        BaihuaSection(
            title = "二十八星宿",
            navTitle = "星宿",
            desc = "二十八星宿又名二十八舍或二十八星，它把南中天的恒星分为二十八群，且其沿黄道或天球赤道" +
                "（地球赤道延伸到天上）所分布的一圈星宿。它分为四组，又称为四象、四兽、四维、四方神，" +
                "每组各有七个星宿，其起源至今尚不完全清楚。",
            groups = listOf(plain(detail.xingXiuFull)),
        ),
    )
}

// ------------------------------------------------------------------ 官方色板 / 文字样式

private object OfficialBaihuaColor {
    val NavBg = Color(0xFFD03D3D)
    val ContentBg = Color(0xFFFFF7ED)
    val Band = Color(0xFFF7D5B2)
    val TitleText = Color(0xFF8C3006)
    val ValueText = Color(0xFFDC915B)
    val YiText = Color(0xFF4A923E)
    val JiText = Color(0xFFD44429)
    val DescText = Color(0xFF666666)
}

/** 官方是 `TextView`（includeFontPadding=true），字形基线比 Compose 默认低约 3px。 */
private val OfficialBaihuaText = TextStyle(
    platformStyle = PlatformTextStyle(includeFontPadding = true),
)

/** 单行「值」：官方 TextView 行盒 = 20.3dp（71px），字形在其中垂直居中。 */
private val OfficialBaihuaValueText = TextStyle(
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)
/**
 * 说明文字（官方 `TextView`：15dp + `lineSpacingExtra 5dp`）。
 *
 * Compose 段落的最后一行盒比官方 TextView 高约 4px（字体下沿留白），
 * 这里用自定义 Layout 把上报高度裁掉 4px（绘制不受影响），使后续内容与官方同高。
 */
@Composable
private fun DescText(text: String, modifier: Modifier = Modifier) {
    val shrinkPx = 4 // 4 物理像素（不是 4dp）
    Layout(
        content = {
            Text(
                text = text,
                color = OfficialBaihuaColor.DescText,
                fontSize = 15.sp,
                lineHeight = 26.5.sp,
                style = OfficialBaihuaText,
            )
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val placeable = measurables.first().measure(
            androidx.compose.ui.unit.Constraints(maxWidth = constraints.maxWidth),
        )
        layout(constraints.maxWidth, (placeable.height - shrinkPx).coerceAtLeast(0)) {
            placeable.place(0, 0)
        }
    }
}
