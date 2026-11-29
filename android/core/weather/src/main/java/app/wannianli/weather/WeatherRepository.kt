package app.wannianli.weather

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * 天气仓库：拉取「实时 + 24h + 15d + 生活指数 + 空气质量 + 预警」，合成 [WeatherSnapshot]。
 *
 * 关键策略（对齐官方 `WeatherView.refreshNowWeather` + `GetWeatherInfoManager`）：
 *
 * - **实时天气是主数据**，失败才算整页失败；
 * - 逐小时/逐日/指数/空气/预警都是可选区块，单个接口失败不拖垮整页
 *   （官方在 `f100856b == 1` 时只结束刷新，保留上一次的缓存内容）；
 * - 15d 不可用时自动回退 7d / 3d，避免套餐差异导致页面空白；
 * - 成功快照写内存 + 磁盘（[WeatherStore]），冷启动/断网先渲染缓存。
 */
class WeatherRepository(
    private val client: QWeatherClient,
    private val cacheTtlMillis: Long = DEFAULT_TTL,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val store: WeatherStore? = null,
) {
    companion object {
        const val DEFAULT_TTL = 10 * 60 * 1000L
    }

    private class Entry(val snapshot: WeatherSnapshot, val at: Long)

    private val cache = HashMap<String, Entry>()

    suspend fun load(city: City, force: Boolean = false): WeatherSnapshot {
        val cached = cache[city.id]
        if (!force && cached != null && clock() - cached.at < cacheTtlMillis) {
            return cached.snapshot.copy(city = city)
        }

        val snapshot = coroutineScope {
            // 主数据：实时天气。失败则抛出，由 ViewModel 决定是否回退缓存。
            val nowDeferred = async { client.now(city.id) }
            val hourlyDeferred = async {
                runCatching { client.hourly24(city.id) }.getOrDefault(emptyList())
            }
            val hourlyAirDeferred = async {
                runCatching { client.hourlyAir(city.id) }.getOrDefault(emptyMap())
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

            val hourlyAir = hourlyAirDeferred.await()
            val hourly = hourlyDeferred.await().map { h ->
                hourlyAir[h.hour]?.let { a ->
                    if (h.aqi == a.aqi && h.aqiCategory == a.category) h
                    else h.copy(aqi = a.aqi, aqiCategory = a.category)
                } ?: h
            }

            WeatherSnapshot(
                city = city,
                now = nowDeferred.await(),
                hourly = hourly,
                daily = dailyDeferred.await(),
                daily30 = daily30Deferred.await(),
                indices = indicesDeferred.await(),
                air = airDeferred.await(),
                warnings = warnDeferred.await(),
                updateTimeMillis = clock(),
            )
        }
        cache[city.id] = Entry(snapshot, clock())
        WeatherCache.put(snapshot)
        store?.save(snapshot)
        return snapshot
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
