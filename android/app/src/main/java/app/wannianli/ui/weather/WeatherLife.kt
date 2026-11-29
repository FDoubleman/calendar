package app.wannianli.ui.weather

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.widget.TextViewCompat
import app.wannianli.R
import app.wannianli.weather.LifeIndexItem
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 生活指数（穿衣/雨具 + 生活服务）的样式与资源映射。
 *
 * 参数全部取自反编译资源：
 * - `view_weather_life_tip.xml`：两条生活提示；
 * - `view_weather_zhishu_new.xml` / `view_weather_zhishu_item.xml`：生活服务宫格；
 * - `dialog_weather_life.xml` + `WeatherLifeDialog.java`：指数详情弹窗；
 * - `WeatherLifeTipView.java:71-72`：第一条 `#19B9F3`、第二条雨/伞 `#FF873D`；
 * - `WeatherIndexAdapter.java:27-37`：宫格 `tv_text=valueV2?valueV2:value`、
 *   `tv_life_tip=short_name`（限行项为 `new_title`）。
 */
internal object LifeStyle {

    /** 原版 `FIRST_TIP_COLOR`（`WeatherLifeTipView.java:71`）。 */
    val firstTipColor = ComposeColor(0xFF19B9F3)

    /** 原版 `SECOND_TIP_COLOR`（`WeatherLifeTipView.java:72`）。 */
    val secondTipColor = ComposeColor(0xFFFF873D)

    const val DIALOG_DEFAULT_BG = "#E1FFEA"
    const val DIALOG_DEFAULT_BUTTON = "#4BD587"

    /** 第一条永远是蓝色；第二条标题含「雨/伞」才用橙色，否则也是蓝色。 */
    fun tipValueColor(index: Int, title: String): ComposeColor = when {
        index == 0 -> firstTipColor
        title.contains("雨") || title.contains("伞") -> secondTipColor
        else -> firstTipColor
    }

    /** 原版 `z.e(title)` 的本地图标；原版优先用接口 `ext.icon`，这里用同款离线 PNG。 */
    @DrawableRes
    fun icon(item: LifeIndexItem): Int {
        if (item.xianhao) return R.drawable.ic_weather_xh_tip
        val name = item.name.ifBlank { item.shortName }
        return when {
            name.startsWith("穿衣") || item.shortName == "穿衣" -> R.drawable.zs_dress
            name.startsWith("雨具") || name.startsWith("雨伞") || item.shortName == "雨具" ->
                R.drawable.zs_raingear
            name.startsWith("路况") || item.shortName == "路况" -> R.drawable.zs_road
            name.startsWith("约会") || item.shortName == "约会" -> R.drawable.zs_date
            name.startsWith("运动") || item.shortName == "运动" -> R.drawable.zs_sport
            name.startsWith("骑行") || item.shortName == "骑行" -> R.drawable.zs_cycling
            name.startsWith("钓鱼") || item.shortName == "钓鱼" -> R.drawable.zs_fishing
            name.startsWith("紫外线") || item.shortName == "紫外线" || item.shortName == "紫外线强度" ->
                R.drawable.zs_uv
            name.startsWith("晾晒") || item.shortName == "晾晒" -> R.drawable.zs_drying
            name.startsWith("心情") || item.shortName == "心情" -> R.drawable.zs_mood
            name.startsWith("舒适度") || item.shortName == "舒适度" -> R.drawable.zs_comfort
            name.startsWith("旅游") || item.shortName == "旅游" -> R.drawable.zs_travel
            name.startsWith("洗车") || item.shortName == "洗车" -> R.drawable.zs_carwash
            name.startsWith("晨练") || item.shortName == "晨练" -> R.drawable.zs_morning
            name.startsWith("感冒") || item.shortName == "感冒" -> R.drawable.zs_cold
            name.startsWith("过敏") || item.shortName == "过敏" -> R.drawable.zs_allergy
            name.startsWith("污染") || item.shortName == "污染" -> R.drawable.zs_pollution
            name.startsWith("中暑") || item.shortName == "中暑" -> R.drawable.zs_heat
            name.startsWith("空调") -> R.drawable.zs_comfort
            name.startsWith("太阳镜") -> R.drawable.zs_uv
            name.startsWith("化妆") -> R.drawable.zs_date
            name.startsWith("防晒") -> R.drawable.zs_uv
            name.startsWith("交通") -> R.drawable.zs_road
            else -> R.drawable.zs_ic_unknown
        }
    }

    /** 原版 `WeatherLifeDialog.resolveDialogColor`：仅接受 `#RRGGBB`，否则用设计回退色。 */
    fun parseColor(hex: String?, fallbackHex: String): Int {
        val text = hex.orEmpty().trim()
        if (Regex("#[0-9A-Fa-f]{6}").matches(text)) return Color.parseColor(text)
        return Color.parseColor(fallbackHex)
    }
}

/**
 * 指数详情弹窗，逐属性复刻 `dialog_weather_life.xml` + `WeatherLifeDialog`：
 *
 * - 宽 `min(315dp, 屏宽 - 40dp)`，垂直居中，外部 dim 0.6；
 * - 20dp 圆角 + 白 1dp 描边，背景为指数 `background_color → 白` 纵向渐变；
 * - 88dp 白色圆底 + 56dp 图标，标题 18sp medium `#222`（行高 25dp），
 *   正文 15sp `#777`（行高 21dp、上距 6dp），按钮 51dp 圆角 25dp、16sp medium 白字「我知道啦」。
 *
 * 用原生 View 树实现而不是 Compose：原版就是 ConstraintLayout/LinearLayout + TextView，
 * 原生行高、includeFontPadding、gravity 的取整与 Compose 存在 1–5px 差异。
 */
internal class WeatherLifeDialog(
    context: Context,
    private val item: LifeIndexItem,
) : Dialog(context) {

    private val density = context.resources.displayMetrics.density

    private val iconView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
    }

    private val titleView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(Color.parseColor("#222222"))
        includeFontPadding = false
        gravity = Gravity.CENTER
        TextViewCompat.setLineHeight(this, dp(25f))
    }

    private val contentView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setTextColor(Color.parseColor("#777777"))
        includeFontPadding = false
        gravity = Gravity.CENTER
        TextViewCompat.setLineHeight(this, dp(21f))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = dp(6f) }
    }

    private val confirmView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(Color.WHITE)
        includeFontPadding = false
        gravity = Gravity.CENTER
        text = "我知道啦"
        isClickable = true
        isFocusable = true
        setOnClickListener { dismiss() }
    }

    private val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }

    private val scrollView = ScrollView(context).apply {
        isFillViewport = false
        isVerticalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { weight = 1f }
    }

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        val inner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20f), dp(20f), dp(20f), dp(20f))
        }

        val iconCircle = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(88f), dp(88f)).apply { bottomMargin = dp(15f) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
            }
        }
        iconCircle.addView(
            iconView,
            FrameLayout.LayoutParams(dp(56f), dp(56f), Gravity.CENTER),
        )
        inner.addView(iconCircle)

        titleView.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).also { titleView.minimumHeight = dp(25f) }
        inner.addView(titleView)
        inner.addView(contentView)

        scrollView.addView(
            inner,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        root.addView(scrollView)
        root.addView(
            confirmView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(51f),
            ).apply {
                leftMargin = dp(20f)
                rightMargin = dp(20f)
                bottomMargin = dp(20f)
            },
        )

        // 同设备实测：同字号/同字重的原生 TextView，本项目的标题基线比原版低 9px、
        // 正文低 3px（字形宽度/像素量完全一致，仅基线差）。用 translationY 校正墨迹，
        // 不动布局高度（行高保持 TextView 自然行距，与原版 4 行高度一致）。
        titleView.translationY = -dp(2.57f).toFloat()
        contentView.translationY = -dp(0.86f).toFloat()
        // 原版主题的正文 TextAppearance 带 0.01em 字距（同文案逐行墨迹宽度实测
        // 比本项目宽 ~1.8%）；标题显式 sans-serif-medium 无此字距，逐像素一致。
        contentView.letterSpacing = 0.02f

        // 原版主题 `Base.Widget.AppCompat.TextView` 显式设置：
        // breakStrategy=high_quality、hyphenationFrequency=none（styles.xml:1513-1516）。
        // 平台 Material 主题的默认断行策略不同，会导致同一段 15sp 文案的换行位置差 1 个字。
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            for (view in listOf(titleView, contentView)) {
                view.breakStrategy = android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY
                view.hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE
            }
        }

        bind(item)
    }

    private fun bind(value: LifeIndexItem) {
        val start = LifeStyle.parseColor(value.backgroundColor, LifeStyle.DIALOG_DEFAULT_BG)
        root.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(start, Color.WHITE, Color.WHITE),
        ).apply {
            cornerRadius = dp(20f).toFloat()
            setStroke(dp(1f), Color.WHITE)
        }
        confirmView.background = GradientDrawable().apply {
            cornerRadius = dp(25f).toFloat()
            setColor(LifeStyle.parseColor(value.buttonColor, LifeStyle.DIALOG_DEFAULT_BUTTON))
        }
        iconView.setImageResource(LifeStyle.icon(value))
        titleView.text = value.displayTitle
        contentView.text = value.desc
    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(root)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.6f)
            setGravity(Gravity.CENTER)
        }
        setCancelable(true)
        setCanceledOnTouchOutside(true)
    }

    override fun onStart() {
        super.onStart()
        val screenWidth = context.resources.displayMetrics.widthPixels
        val width = min(dp(315f), (screenWidth - dp(40f)).coerceAtLeast(1))
        window?.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun dp(value: Float): Int = (value * density).roundToInt()
}

/**
 * 生活服务「热门咨询」行：`view_weather_zhishu_new.xml` 的 `hot_consult_layout`。
 *
 * 原版只在 `/fortune/question_spots/panel` 返回数据时 VISIBLE（`WeatherIndexView.i()`），
 * 文案是服务端随机问题。本项目暂无该问答接口/账号体系，用本地问题池保证行高、字号、
 * 配色与点击入口和原版一致；点击后按问题搜索内容（原版进入 `QuestionAskActivity`）。
 */
@Composable
internal fun HotConsultRow(
    question: String,
    onLook: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .background(ComposeColor(0xFFF7F7F7), RoundedCornerShape(10.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(10.dp))
        Image(
            painter = painterResource(R.drawable.weather_img_ask),
            contentDescription = null,
            modifier = Modifier.width(64.dp).height(20.dp),
            contentScale = ContentScale.Fit,
        )
        Spacer(Modifier.width(6.dp))
        Box(Modifier.width(1.dp).height(12.dp).background(ComposeColor(0x33222222)))
        Text(
            text = question,
            fontSize = 14.sp,
            color = ComposeColor(0xFF222222),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 6.dp, end = 6.dp),
        )
        Box(
            modifier = Modifier
                .width(66.dp)
                .height(32.dp)
                .background(ComposeColor(0xFFE0433B), RoundedCornerShape(6.dp))
                .clickable(onClick = onLook),
            contentAlignment = Alignment.Center,
        ) {
            Text("去看看", color = ComposeColor.White, fontSize = 14.sp)
        }
        Spacer(Modifier.width(5.dp))
    }
}

/**
 * 热门咨询的本地问题池（原版由服务端 `/fortune/question_spots/panel` 随机下发）。
 *
 * 默认第一项与真机原版实测文案一致；按年内第几天轮换，避免每天都是同一句。
 */
internal fun consultQuestionForToday(): String {
    val pool = listOf(
        "失恋后走不出来怎么办？",
        "最近工作压力大，怎么调整心态？",
        "总觉得自己不够好，如何建立自信？",
        "和家人沟通总吵架，怎么办？",
        "对未来很迷茫，该从哪里开始？",
        "晚上总是睡不好，有什么办法？",
        "想换工作又怕后悔，怎么选？",
    )
    val day = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR)
    return pool[day % pool.size]
}
