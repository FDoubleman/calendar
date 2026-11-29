package app.wannianli.weather

import app.wannianli.lunar.SolarDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 原版天气接口（`v2-zhwnlapi.etouch.cn/Ecalender/api/sign/weather`）。
 *
 * 用途：补齐和风免费档拿不到、但原版页面需要的字段——
 *
 * - `forecast15[i].aqi`：15 日卡逐日 AQI（16 天，含昨天）；
 * - `basic_life_indexes`：24h 预报上方的穿衣/雨具两条生活提示（文字、颜色、弹窗文案）；
 * - `all_life_indexes`：生活服务 4×4 宫格的 16 项（名称/取值/短名/图标/弹窗配色）；
 * - `xianhao`：限行尾号（命中当天时替换宫格第 1 项，逻辑见 `WeatherIndexView.i()`）；
 * - `weatherUrls.w_life_index_more`：「更多指数」入口，空串时原版 GONE。
 *
 * 接口失败时上层静默回退和风数据，不拖垮整页。
 *
 * 注意：该接口是原版 App 的第三方私有接口（无鉴权、硬编码 app_key），仅作为本地还原的
 * 数据补齐；正式发布时应替换为有授权的数据服务。城市 id 与和风 LocationID 一致
 * （如北京 101010100），不一致的城市会请求失败并回退。
 */
class EtouchWeatherClient(
    private val appKey: String = DEFAULT_APP_KEY,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    private val http: OkHttpClient = defaultHttpClient()

    companion object {
        const val DEFAULT_APP_KEY = "99817749"
        const val DEFAULT_BASE_URL = "https://v2-zhwnlapi.etouch.cn"

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    /** 一次请求拿到的原版扩展数据。字段缺省都是空集合，调用方无需判空。 */
    data class Extras(
        val aqiByDate: Map<SolarDate, Int> = emptyMap(),
        val basicLife: List<LifeIndexItem> = emptyList(),
        val allLife: List<LifeIndexItem> = emptyList(),
        val xianhao: List<XianhaoItem> = emptyList(),
        val moreIndexUrl: String = "",
        val trend40: FortyDayTrend? = null,
    )

    /** 拉取原版天气扩展数据；网络/解析失败返回 null，由仓库回退和风。 */
    suspend fun extras(cityId: String, today: SolarDate): Extras? = withContext(Dispatchers.IO) {
        val url = (baseUrl + "/Ecalender/api/sign/weather").toHttpUrl().newBuilder()
            .addQueryParameter("app_key", appKey)
            .addQueryParameter("citykey", cityId)
            .addQueryParameter("date", "%04d%02d%02d".format(today.year, today.month, today.day))
            .addQueryParameter("pic_ver", "4")
            .addQueryParameter("alarm_ver", "2")
            .build()
        val body = runCatching {
            http.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                resp.body?.string().orEmpty()
            }
        }.getOrNull() ?: return@withContext null
        if (body.isBlank()) return@withContext null

        val dto = runCatching { json.decodeFromString<Response>(body) }.getOrNull()
            ?: return@withContext null

        val aqi = dto.forecast15.orEmpty().mapNotNull { item ->
            val date = parseDate(item.date) ?: return@mapNotNull null
            val value = runCatching { item.aqi?.jsonPrimitive?.content?.toInt() }.getOrNull()
                ?: return@mapNotNull null
            if (value < 0) return@mapNotNull null
            date to value
        }.toMap()

        Extras(
            aqiByDate = aqi,
            basicLife = dto.basicLife.orEmpty().mapNotNull { it.toModel() },
            allLife = dto.allLife.orEmpty().mapNotNull { it.toModel() },
            xianhao = dto.xianhao.orEmpty().map { it.toModel() },
            moreIndexUrl = dto.weatherUrls?.lifeIndexMore.orEmpty(),
            trend40 = parseTrend40(dto.futureRemind),
        )
    }

    private fun parseDate(text: String?): SolarDate? {
        if (text == null || text.length < 8) return null
        val y = text.substring(0, 4).toIntOrNull() ?: return null
        val m = text.substring(4, 6).toIntOrNull() ?: return null
        val d = text.substring(6, 8).toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        return SolarDate(y, m, d)
    }

    @Serializable
    private data class Response(
        val forecast15: List<ForecastDto>? = null,
        @SerialName("basic_life_indexes") val basicLife: List<LifeDto>? = null,
        @SerialName("all_life_indexes") val allLife: List<LifeDto>? = null,
        val xianhao: List<XianhaoDto>? = null,
        val weatherUrls: WeatherUrlsDto? = null,
        @SerialName("future_remind") val futureRemind: String? = null,
    )

    @Serializable
    private data class ForecastDto(
        val date: String? = null,
        val aqi: JsonElement? = null,
    )

    @Serializable
    private data class LifeDto(
        val name: String? = null,
        @SerialName("short_name") val shortName: String? = null,
        val value: String? = null,
        val valueV2: String? = null,
        val desc: String? = null,
        val link: String? = null,
        val ext: ExtDto? = null,
        @SerialName("background_color") val backgroundColor: String? = null,
        @SerialName("button_color") val buttonColor: String? = null,
    ) {
        fun toModel(): LifeIndexItem? {
            if (name.isNullOrBlank() && shortName.isNullOrBlank()) return null
            return LifeIndexItem(
                name = name.orEmpty(),
                shortName = shortName.orEmpty(),
                value = value.orEmpty(),
                valueV2 = valueV2.orEmpty(),
                desc = desc.orEmpty(),
                link = link.orEmpty(),
                iconUrl = ext?.icon.orEmpty(),
                backgroundColor = backgroundColor.orEmpty(),
                buttonColor = buttonColor.orEmpty(),
            )
        }
    }

    @Serializable
    private data class ExtDto(
        val icon: String? = null,
        val statsKey: String? = null,
    )

    @Serializable
    private data class XianhaoDto(
        @SerialName("f_date") val date: String? = null,
        @SerialName("f_number") val number: String? = null,
        val title: String? = null,
        @SerialName("new_title") val newTitle: String? = null,
        @SerialName("click_url") val clickUrl: String? = null,
        val icon: String? = null,
        @SerialName("action_type") val actionType: String? = null,
        @SerialName("item_id") val itemId: String? = null,
        @SerialName("post_id") val postId: String? = null,
    ) {
        fun toModel() = XianhaoItem(
            date = parseXianhaoDate(date),
            number = number.orEmpty(),
            title = title.orEmpty(),
            newTitle = newTitle.orEmpty(),
            clickUrl = clickUrl.orEmpty(),
            iconUrl = icon.orEmpty(),
            actionType = actionType.orEmpty(),
            itemId = itemId.orEmpty(),
            postId = postId.orEmpty(),
        )
    }

    @Serializable
    private data class WeatherUrlsDto(
        @SerialName("w_life_index_more") val lifeIndexMore: String? = null,
    )
}

/** `f_date` 形如 `20261130`（旧数据里也有 `20131202` 这种占位）。 */
private fun parseXianhaoDate(text: String?): SolarDate? {
    if (text == null || text.length != 8) return null
    val y = text.substring(0, 4).toIntOrNull() ?: return null
    val m = text.substring(4, 6).toIntOrNull() ?: return null
    val d = text.substring(6, 8).toIntOrNull() ?: return null
    if (y < 2000 || m !in 1..12 || d !in 1..31) return null
    return SolarDate(y, m, d)
}

/**
 * 解析原版 `future_remind`：「未来40天无降温、2天升温、1天降雨」。
 *
 * 原版 40 日卡按 40 天统计（服务端已汇总），客户端不能只用 30 天重算。
 * 命中不到的关键字按 0 处理（原版「无降温」也是 0）。
 */
private fun parseTrend40(text: String?): FortyDayTrend? {
    if (text.isNullOrBlank()) return null
    fun count(keyword: String): Int =
        Regex("(\\d+)\\s*天${keyword}").find(text)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

    return FortyDayTrend(
        upDays = count("升温"),
        downDays = count("降温"),
        rainDays = count("降雨"),
        snowDays = count("降雪"),
    )
}
