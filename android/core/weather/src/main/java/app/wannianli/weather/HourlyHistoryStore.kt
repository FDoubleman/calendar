package app.wannianli.weather

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Calendar
import java.util.TimeZone

/**
 * 逐小时天气的本地历史（用于 24h 时间轴补「过去 2 小时」）。
 *
 * 彩云 v2.6 的普通预报只给未来 24h；它另有一个 `dailystart=-1` 的过去一天接口，
 * 但只应在本地缺最近两小时时补拉一次。之后每次正常预报里的小时数据都会并入本存储，
 * 随时间自然沉淀成历史。
 *
 * 存储按 `yyyy-MM-ddTHH` 去重，最多保留 48 小时；读写由调用方注入（Android 侧是
 * SharedPreferences，单测里可以是内存 Map），保持 core:weather 不依赖 Android API。
 */
class HourlyHistoryStore(
    private val readRaw: () -> String?,
    private val writeRaw: (String) -> Unit,
    private val maxEntries: Int = 48,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun load(): List<HourlyForecast> = runCatching {
        readRaw()?.takeIf { it.isNotBlank() }?.let { raw ->
            json.decodeFromString<List<StoredHour>>(raw).map { it.toModel() }
        }
    }.getOrNull().orEmpty()

    /** 合并新数据并写回；返回合并后的完整历史（按时间升序）。 */
    fun merge(hours: List<HourlyForecast>): List<HourlyForecast> {
        if (hours.isEmpty()) return load()
        val map = LinkedHashMap<String, HourlyForecast>()
        for (h in load()) {
            if (h.timeKey.isNotBlank()) map[h.timeKey] = h
        }
        for (h in hours) {
            if (h.timeKey.isBlank()) continue
            map[h.timeKey] = h
        }
        val sorted = map.values.sortedBy { it.timeKey }.takeLast(maxEntries)
        runCatching { writeRaw(json.encodeToString(sorted.map { StoredHour.from(it) })) }
        return sorted
    }

    /** 当前小时之前、最近的 [count] 个小时。 */
    fun past(currentKey: String, count: Int): List<HourlyForecast> =
        load().filter { it.timeKey.isNotBlank() && it.timeKey < currentKey }
            .sortedBy { it.timeKey }
            .takeLast(count)

    /** 本地是否已覆盖 `nowKey-1h .. nowKey-count h` 这些小时。 */
    fun hasRecentPast(nowKey: String, count: Int): Boolean {
        val keys = (1..count).mapNotNull { hourKeyBefore(nowKey, it) }.toSet()
        if (keys.isEmpty()) return true
        val available = load().map { it.timeKey }.toSet()
        return available.containsAll(keys)
    }

    companion object {
        /** 本地小时键：`yyyy-MM-ddTHH`（与彩云/和风 datetime 的前 13 位一致）。 */
        fun hourKey(millis: Long): String {
            val c = Calendar.getInstance()
            c.timeInMillis = millis
            return "%04d-%02d-%02dT%02d".format(
                c.get(Calendar.YEAR),
                c.get(Calendar.MONTH) + 1,
                c.get(Calendar.DAY_OF_MONTH),
                c.get(Calendar.HOUR_OF_DAY),
            )
        }

        /** `yyyy-MM-ddTHH` 往前推 [hours] 小时；无法解析时返回 null。 */
        fun hourKeyBefore(key: String, hours: Int): String? {
            if (key.length < 13 || key[10] != 'T') return null
            val year = key.substring(0, 4).toIntOrNull() ?: return null
            val month = key.substring(5, 7).toIntOrNull() ?: return null
            val day = key.substring(8, 10).toIntOrNull() ?: return null
            val hour = key.substring(11, 13).toIntOrNull() ?: return null
            val c = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
            c.clear()
            c.set(year, month - 1, day, hour, 0, 0)
            c.add(Calendar.HOUR_OF_DAY, -hours)
            return "%04d-%02d-%02dT%02d".format(
                c.get(Calendar.YEAR),
                c.get(Calendar.MONTH) + 1,
                c.get(Calendar.DAY_OF_MONTH),
                c.get(Calendar.HOUR_OF_DAY),
            )
        }
    }

    @Serializable
    private data class StoredHour(
        val hour: Int,
        val timeLabel: String,
        val temp: Int,
        val text: String,
        val icon: String,
        val pop: Int,
        val windScale: String,
        val aqi: Int = -1,
        val aqiCategory: String = "",
        val timeKey: String = "",
    ) {
        fun toModel() = HourlyForecast(
            hour, timeLabel, temp, text, icon, pop, windScale, aqi, aqiCategory, timeKey,
        )

        companion object {
            fun from(h: HourlyForecast) = StoredHour(
                h.hour, h.timeLabel, h.temp, h.text, h.icon, h.pop, h.windScale,
                h.aqi, h.aqiCategory, h.timeKey,
            )
        }
    }
}
