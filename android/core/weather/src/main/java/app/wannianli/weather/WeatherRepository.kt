package app.wannianli.weather

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import app.wannianli.lunar.SolarDate
import java.io.IOException

/**
 * 天气仓库：拉取「实时 + 24h + 15d + 生活指数 + 空气质量 + 预警」，合成 [WeatherSnapshot]。
 *
 * 关键策略（对齐官方 `WeatherView.refreshNowWeather` + `GetWeatherInfoManager`）：
 *
 * - **实时天气是主数据**，失败才算整页失败；
 * - 逐小时/逐日/指数/空气/预警都是可选区块，单个接口失败不拖垮整页
 *   （官方在 `f100856b == 1` 时只结束刷新，保留上一次的缓存内容）；
 * - 15d 不可用时自动回退 7d / 3d，避免套餐差异导致页面空白；
 * - **昨天**：原版 `forecast15` 首条是昨天；和风 15d 从今天开始，这里优先用前一天落盘的
 *   预报（同一城市、日期正好是昨天），其次拉 `/v7/historical/weather` 实况补齐；
 * - **逐日 AQI**：原版每天一个 `aqi`；和风用 `/v7/air/5d` 补前 5 天；
 * - 成功快照写内存 + 磁盘（[WeatherStore]），冷启动/断网先渲染缓存。
 */
class WeatherRepository(
    private val client: QWeatherClient,
    private val caiyun: CaiyunClient? = null,
    private val cacheTtlMillis: Long = DEFAULT_TTL,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val store: WeatherStore? = null,
    /** 原版接口：只用来补齐 `forecast15[i].aqi`（16 天）；失败时回退和风 5 日。 */
    private val etouch: EtouchWeatherClient? = null,
) {
    companion object {
        const val DEFAULT_TTL = 10 * 60 * 1000L
    }

    private class Entry(val snapshot: WeatherSnapshot, val at: Long)

    private val cache = HashMap<String, Entry>()

    /** 昨天实况的进程内缓存（key = cityId|yyyyMMdd），避免每次刷新都打历史接口。 */
    private val yesterdayCache = HashMap<String, DailyForecast?>()

    suspend fun load(city: City, force: Boolean = false): WeatherSnapshot {
        val cached = cache[city.id]
        if (!force && cached != null && clock() - cached.at < cacheTtlMillis) {
            return cached.snapshot.copy(city = city)
        }

        val today = todaySolarDate(clock)
        val yesterdayDate = today.plusDays(-1)
        val stored = store?.load()?.takeIf { it.city.id == city.id }

        val snapshot = coroutineScope {
            // 彩云：实时 + 24h + 实时 AQI（原版数据源）。失败/限流时整块回退和风。
            val caiyunDeferred = async {
                caiyun?.let {
                    withTimeoutOrNull(8_000) {
                        runCatching { it.load(city.id) }.getOrNull()
                    }
                }
            }
            // 和风实时仅作为彩云失败时的兜底，失败不直接拖垮整页。
            val nowDeferred = async { runCatching { client.now(city.id) } }
            val hourlyDeferred = async {
                runCatching { client.hourly24(city.id) }.getOrDefault(emptyList())
            }
            val dailyDeferred = async { loadDaily(city.id) }
            val daily30Deferred = async {
                runCatching { client.daily(city.id, 30) }.getOrDefault(emptyList())
            }
            val indicesDeferred = async {
                runCatching { client.indices(city.id) }.getOrDefault(emptyList())
            }
            val airDeferred = async {
                runCatching { client.air(city.id) }.getOrNull()
            }
            val warnDeferred = async {
                runCatching { client.warnings(city.id) }.getOrDefault(emptyList())
            }
            val airDailyDeferred = async {
                withTimeoutOrNull(6_000) {
                    runCatching { client.airDaily(city.id) }.getOrDefault(emptyMap())
                } ?: emptyMap()
            }
            // 原版 forecast15 的逐日 AQI（16 天，含昨天）；失败回退和风 5 日。
            val etouchAqiDeferred = async {
                etouch?.let {
                    withTimeoutOrNull(5_000) {
                        runCatching { it.aqiByDate(city.id, today) }.getOrDefault(emptyMap())
                    }
                } ?: emptyMap()
            }
            val yesterdayDeferred = async {
                val storeHit = yesterdayFromStore(stored, yesterdayDate)
                if (storeHit != null) return@async storeHit
                val cacheKey = "${city.id}|$yesterdayDate"
                if (yesterdayCache.containsKey(cacheKey)) return@async yesterdayCache[cacheKey]
                val fetched = withTimeoutOrNull(6_000) {
                    runCatching { client.historicalDaily(city.id, yesterdayDate) }.getOrNull()
                }
                if (fetched != null) yesterdayCache[cacheKey] = fetched
                fetched
            }

            val caiyunWeather = caiyunDeferred.await()
            val qNow = nowDeferred.await()
            val now = caiyunWeather?.now
                ?: qNow.getOrNull()
                ?: throw (qNow.exceptionOrNull() ?: IOException("天气数据为空"))
            val hourly = caiyunWeather?.hourly ?: run {
                // 和风没有逐小时 AQI；仅在彩云不可用时补拉一次并合并。
                val hourlyAir = runCatching { client.hourlyAir(city.id) }.getOrDefault(emptyMap())
                hourlyDeferred.await().map { h ->
                    hourlyAir[h.hour]?.let { a ->
                        if (h.aqi == a.aqi && h.aqiCategory == a.category) h
                        else h.copy(aqi = a.aqi, aqiCategory = a.category)
                    } ?: h
                }
            }

            // 原版 24h 图表的 `a1.H` 只来自接口的 `hourfc`（当前小时起），不拼历史；
            // 时间轴第一列就是当前小时。
            val qDaily = dailyDeferred.await()
            val qDaily30 = daily30Deferred.await()
            // 彩云当日高低温与 24h 同源；只覆盖今天，15d 其余日期仍用和风（彩云免费档
            // 的 daily 只有 3 天，无法整表替换）。
            fun mergeToday(list: List<DailyForecast>): List<DailyForecast> {
                val max = caiyunWeather?.todayMax ?: return list
                val min = caiyunWeather.todayMin ?: return list
                if (list.isEmpty()) return list
                return list.mapIndexed { i, d ->
                    if (i == 0) d.copy(tempMax = max, tempMin = min) else d
                }
            }

            val airDaily = airDailyDeferred.await()
            val etouchAqi = etouchAqiDeferred.await()

            /**
             * 逐日 AQI：原版 forecast15（etouch）覆盖 16 天；拿不到时回退和风 5 日，
             * 再拿不到就保持 -1（徽标 GONE，与原版空值分支一致）。
             */
            fun withAqi(list: List<DailyForecast>): List<DailyForecast> =
                if (airDaily.isEmpty() && etouchAqi.isEmpty()) {
                    list
                } else {
                    list.map { d ->
                        val a = etouchAqi[d.date] ?: airDaily[d.date]
                        if (a != null) d.copy(aqi = a) else d
                    }
                }

            WeatherSnapshot(
                city = city,
                now = now,
                hourly = hourly,
                daily = withAqi(mergeToday(qDaily)),
                daily30 = withAqi(mergeToday(qDaily30)),
                indices = indicesDeferred.await(),
                air = caiyunWeather?.air ?: airDeferred.await(),
                warnings = warnDeferred.await(),
                updateTimeMillis = clock(),
                yesterday = yesterdayDeferred.await()?.let { y ->
                    etouchAqi[y.date]?.let { y.copy(aqi = it) } ?: y
                },
            )
        }
        cache[city.id] = Entry(snapshot, clock())
        WeatherCache.put(snapshot)
        store?.save(snapshot)
        return snapshot
    }

    /**
     * 昨天：优先复用磁盘里的上一份快照（如果它保存的逐日预报里正好有昨天）。
     *
     * 这样连续使用 App 时不额外请求历史接口；首次安装/当天没打开过则回退历史接口。
     */
    private fun yesterdayFromStore(stored: WeatherSnapshot?, yesterday: SolarDate): DailyForecast? {
        if (stored == null) return null
        return (listOfNotNull(stored.yesterday) + stored.daily)
            .firstOrNull { it.date == yesterday }
    }

    /** 15d 不可用（套餐/临时错误）时回退 7d、3d，保证页面至少有今明两天。 */
    private suspend fun loadDaily(cityId: String): List<DailyForecast> {
        for (days in intArrayOf(15, 7, 3)) {
            val result = runCatching { client.daily(cityId, days) }
            val list = result.getOrNull()
            if (!list.isNullOrEmpty()) return list
        }
        return emptyList()
    }

    suspend fun searchCity(keyword: String): List<City> = client.searchCity(keyword)

    /** 最近一次快照：优先进程内缓存，其次磁盘缓存（冷启动/断网）。 */
    fun lastSnapshot(): WeatherSnapshot? =
        cache.values.maxByOrNull { it.at }?.snapshot ?: store?.load()

    fun cachedSnapshot(city: City): WeatherSnapshot? =
        cache[city.id]?.snapshot?.copy(city = city)
            ?: store?.load()?.takeIf { it.city.id == city.id }

    fun clearCache() {
        cache.clear()
    }
}
