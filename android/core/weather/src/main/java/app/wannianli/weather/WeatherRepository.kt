package app.wannianli.weather

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * 天气仓库：并发拉取「实时 + 24h + 15d + 生活指数 + 空气质量 + 预警」，
 * 合成一个 [WeatherSnapshot]；带**按城市的内存缓存**（默认 10 分钟）。
 *
 * 缓存策略与官方 App（SQLite + 6h TTL）不同：这里只做进程内缓存，
 * 前台每次进入天气页超过 TTL 才请求，避免频繁调用配额。
 */
class WeatherRepository(
    private val client: QWeatherClient,
    private val cacheTtlMillis: Long = DEFAULT_TTL,
    private val clock: () -> Long = { System.currentTimeMillis() },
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
            val nowDeferred = async { client.now(city.id) }
            val hourlyDeferred = async { client.hourly24(city.id) }
            val dailyDeferred = async { client.daily(city.id, 15) }
            val daily30Deferred = async { runCatching { client.daily(city.id, 30) }.getOrDefault(emptyList()) }
            val indicesDeferred = async { client.indices(city.id) }
            val airDeferred = async { runCatching { client.air(city.id) }.getOrNull() }
            val warnDeferred = async { runCatching { client.warnings(city.id) }.getOrDefault(emptyList()) }

            WeatherSnapshot(
                city = city,
                now = nowDeferred.await(),
                hourly = hourlyDeferred.await(),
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
        return snapshot
    }

    suspend fun searchCity(keyword: String): List<City> = client.searchCity(keyword)

    /** 上次成功加载的城市（进程内），用于启动时先渲染缓存。 */
    fun lastSnapshot(): WeatherSnapshot? = cache.values.maxByOrNull { it.at }?.snapshot

    fun clearCache() = cache.clear()
}
