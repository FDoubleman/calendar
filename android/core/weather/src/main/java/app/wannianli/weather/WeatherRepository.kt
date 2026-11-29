package app.wannianli.weather

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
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
 * - 成功快照写内存 + 磁盘（[WeatherStore]），冷启动/断网先渲染缓存。
 */
class WeatherRepository(
    private val client: QWeatherClient,
    private val caiyun: CaiyunClient? = null,
    private val historyStore: HourlyHistoryStore? = null,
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

            // 24h 时间轴补「过去 2 小时」：本地历史优先；缺最近两小时时用彩云
            // dailystart=-1 历史接口补一次，之后随正常预报沉淀。
            val withHistory = if (caiyunWeather != null && historyStore != null) {
                // 用彩云自己的时区/当前小时做基准，避免手机时区与城市不一致时选错历史。
                val nowKey = caiyunWeather.nowKey ?: HourlyHistoryStore.hourKey(clock())
                historyStore.merge(hourly)
                if (!historyStore.hasRecentPast(nowKey, 2)) {
                    // 彩云免费档是 QPS=1：主请求刚结束立刻再打历史接口会 429。
                    // 首次补历史时错开 1.2s；失败再等 1.5s 重试一次。
                    var extra: List<HourlyForecast> = emptyList()
                    for (attempt in 0..1) {
                        delay(if (attempt == 0) 1_200 else 1_500)
                        extra = withTimeoutOrNull(8_000) {
                            runCatching { caiyun?.loadHistory(city.id) }.getOrNull()
                        }.orEmpty()
                        if (extra.isNotEmpty()) break
                    }
                    if (extra.isNotEmpty()) historyStore.merge(extra)
                }
                val past = historyStore.past(nowKey, 2)
                if (past.isEmpty()) {
                    hourly
                } else {
                    (past + hourly)
                        .filter { it.timeKey.isNotBlank() }
                        .distinctBy { it.timeKey }
                        .sortedBy { it.timeKey }
                        .take(24)
                }
            } else {
                hourly
            }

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

            WeatherSnapshot(
                city = city,
                now = now,
                hourly = withHistory,
                daily = mergeToday(qDaily),
                daily30 = mergeToday(qDaily30),
                indices = indicesDeferred.await(),
                air = caiyunWeather?.air ?: airDeferred.await(),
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
