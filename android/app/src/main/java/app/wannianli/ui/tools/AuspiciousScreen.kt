package app.wannianli.ui.tools

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.R
import app.wannianli.ui.theme.AppColor

/**
 * 查吉日（原版 `cn.etouch.ecalendar.tools.almanac.QueryYiJiActivity`）。
 *
 * 版式 100% 取自反编译产物：
 * - `res/layout/activity_query_yiji.xml`：红色 46dp 导航栏 + 居中「宜 / 忌」两个 45dp Tab
 *   （18sp 选中 / 16sp 未选中、80% 白、15×2dp 白色下划线、距底 4dp），无标题文字；
 * - `res/layout/view_yiji_content_item.xml`：分组头（17dp 图标 + 8dp 间距 + 20sp 粗体 #9B6A31，
 *   paddingLeft 15 / paddingTop 15 / paddingBottom 12）；
 * - `res/layout/view_yiji_contem_line.xml`：每行 3 个 41dp 高格子，格子间距/左右边距 15dp，
 *   背景 `yiji_img_kuang.png`（10% 填充 + 23% 描边的金色圆角），文字 18sp #9B6A31；
 * - 内容背景 `color_F7F5EF`。
 *
 * 分组与词条逐条照抄 `res/values/arrays.xml` 的 `yiji_item_name` / `yiji_hot` / `yiji_marriage` /
 * `yiji_life` / `yiji_commercial` / `yiji_build` / `yiji_sacrifice`。
 * 点击格子进入三级页 `ChooseDayActivity`，`isYi` 决定筛选「宜」还是「忌」。
 */
private val C9B6A31 = Color(0xFF9B6A31)
private val CPageBg = Color(0xFFF7F5EF)
private val CWhite = Color.White

private data class YijiGroup(
    val title: String,
    @DrawableRes val icon: Int,
    val items: List<String>,
)

private val YIJI_GROUPS = listOf(
    YijiGroup(
        "热门", R.drawable.icon_remen,
        listOf("嫁娶", "入宅", "会亲友", "开市", "出行", "订盟", "置产", "盖屋", "祈福"),
    ),
    YijiGroup(
        "婚姻", R.drawable.icon_hunyin,
        listOf("嫁娶", "纳采", "纳婿", "安床", "问名", "合帐"),
    ),
    YijiGroup(
        "生活", R.drawable.icon_shenghuo,
        listOf("会亲友", "出行", "扫舍", "入学", "理发", "习艺", "伐木", "栽种", "求医", "探病", "针灸", "移徙"),
    ),
    YijiGroup(
        "工商", R.drawable.icon_gongshang,
        listOf("开市", "开仓", "出货财", "赴任", "订盟", "纳财", "立券", "交易", "置产"),
    ),
    YijiGroup(
        "建筑", R.drawable.icon_jianzhu,
        listOf("入宅", "盖屋", "开渠", "动土", "作灶", "造仓", "作梁", "上梁", "掘井"),
    ),
    YijiGroup(
        "祭祀", R.drawable.icon_jisi,
        listOf("祭祀", "求嗣", "开光", "祈福", "入殓", "安葬", "安香", "修坟", "行丧"),
    ),
)

@Composable
fun AuspiciousScreen(
    onBack: () -> Unit,
    onOpenChooseDay: (item: String, isYi: Boolean) -> Unit,
) {
    var isYi by remember { mutableStateOf(true) }

    Column(Modifier.fillMaxSize().background(CPageBg)) {
        QueryYiJiTopBar(
            isYi = isYi,
            onBack = onBack,
            onSelect = { isYi = it },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            YIJI_GROUPS.forEach { group ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 15.dp, end = 15.dp, top = 15.dp, bottom = 9.7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painter = painterResource(group.icon),
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = group.title,
                        fontSize = 20.sp,
                        lineHeight = (20 * 1.343f).sp,
                        fontWeight = FontWeight.Bold,
                        color = C9B6A31,
                        style = androidx.compose.ui.text.TextStyle(
                            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                                alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                                trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
                            ),
                        ),
                        modifier = Modifier.offset(y = (-2).dp),
                    )
                }
                group.items.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 15.dp, end = 15.dp)
                            .height(41.dp),
                    ) {
                        rowItems.forEachIndexed { index, item ->
                            if (index > 0) Spacer(Modifier.width(15.dp))
                            YijiCell(
                                text = item,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                onClick = { onOpenChooseDay(item, isYi) },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun QueryYiJiTopBar(
    isYi: Boolean,
    onBack: () -> Unit,
    onSelect: (Boolean) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColor.Primary)
            .statusBarsPadding()
            .height(46.dp),
    ) {
        Row(
            modifier = Modifier.align(Alignment.Center).height(46.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            YiJiTab(text = "宜", selected = isYi) { onSelect(true) }
            YiJiTab(text = "忌", selected = !isYi) { onSelect(false) }
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(46.dp)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.icon_back),
                contentDescription = "返回",
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

@Composable
private fun YiJiTab(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(45.dp)
            .fillMaxHeight()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = if (selected) 18.sp else 16.sp,
            color = if (selected) CWhite else CWhite.copy(alpha = 0.8f),
        )
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp)
                    .width(15.dp)
                    .height(2.dp)
                    .background(CWhite),
            )
        }
    }
}

@Composable
private fun YijiCell(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // 直接使用原版 315×123px 背景（含 10% 金色填充 + 23% 描边 + 5.3dp 圆角），
        // 由 Android 按密度缩放后拉伸填满 41dp 格子，与官方 ImageView 行为一致。
        Image(
            painter = painterResource(R.drawable.yiji_img_kuang),
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.FillBounds,
        )
        Text(
            text = text,
            fontSize = 18.sp,
            lineHeight = (18 * 1.343f).sp,
            color = C9B6A31,
            modifier = Modifier.offset(y = (-1.1).dp),
            style = androidx.compose.ui.text.TextStyle(
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                    alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                    trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
                ),
            ),
        )
    }
}
