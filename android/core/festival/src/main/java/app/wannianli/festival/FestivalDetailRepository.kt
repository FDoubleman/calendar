package app.wannianli.festival

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 节日详情里的一组标签（如「别称：新春」「节日时间：农历正月初一」）。 */
@Serializable
data class DetailTag(
    val title: String = "",
    val value: String = "",
)

/** 节日详情的一张卡片（简介 / 来历 / 习俗 …）。 */
@Serializable
data class DetailCard(
    val title: String = "",
    val tags: List<DetailTag> = emptyList(),
    val detail: List<String> = emptyList(),
) {
    /** 过滤掉官方数据里的空行。 */
    val paragraphs: List<String> get() = detail.filter { it.isNotBlank() }
}

/** 一个节日的完整详情。 */
@Serializable
data class FestivalDetail(
    val disp_name: String = "",
    val area: Int = 0,
    val type: Int = 0,
    val cards: List<DetailCard> = emptyList(),
) {
    val isEmpty: Boolean get() = cards.isEmpty()
}

/**
 * 节日 / 节气详情仓库。
 *
 * 数据来自官方 APK 的 SQLite 表 `festivalDetail2016`（153 条），已导出为
 * `festival_details.json`（约 460 KB）。每条是「标题 + 标签 + 段落」的卡片结构。
 */
class FestivalDetailRepository(rawJson: String) {

    companion object {
        fun fromClasspath(): FestivalDetailRepository {
            val text = FestivalDetailRepository::class.java.classLoader
                .getResourceAsStream("festival_details.json")
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("festival_details.json 未打包进 APK")
            return FestivalDetailRepository(text)
        }
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    private val details: Map<String, FestivalDetail> by lazy {
        runCatching {
            json.decodeFromString<Map<String, FestivalDetail>>(rawJson)
        }.getOrElse { emptyMap() }
    }

    fun detailOf(name: String): FestivalDetail? = details[name]

    /** 是否有该节日的详情（用于决定是否显示「详情 ›」入口）。 */
    fun hasDetail(name: String): Boolean = details[name]?.isEmpty == false

    val count: Int get() = details.size
    val names: List<String> get() = details.keys.toList()
}
