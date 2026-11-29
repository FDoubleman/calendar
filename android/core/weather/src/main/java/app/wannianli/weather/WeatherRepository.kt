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
            // 原版扩展数据：逐日 AQI、穿衣/雨具、生活服务 16 项、限行、更多指数入口。
            // 一次请求全部拿回；失败时各区块回退和风。
            val etouchDeferred = async {
                etouch?.let {
                    withTimeoutOrNull(6_000) {
                        runCatching { it.extras(city.id, today) }.getOrNull()
                    }
                }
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
            val etouchExtras = etouchDeferred.await()
            val etouchAqi = etouchExtras?.aqiByDate.orEmpty()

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

            val qIndices = indicesDeferred.await()
            WeatherSnapshot(
                city = city,
                now = now,
                hourly = hourly,
                daily = withAqi(mergeToday(qDaily)),
                daily30 = withAqi(mergeToday(qDaily30)),
                indices = qIndices,
                air = caiyunWeather?.air ?: airDeferred.await(),
                warnings = warnDeferred.await(),
                updateTimeMillis = clock(),
                yesterday = yesterdayDeferred.await()?.let { y ->
                    etouchAqi[y.date]?.let { y.copy(aqi = it) } ?: y
                },
                lifeTips = etouchExtras?.basicLife.orEmpty()
                    .ifEmpty { fallbackLifeTips(qIndices, qDaily, hourly) },
                lifeIndexes = buildLifeGrid(etouchExtras, qIndices, today),
                moreIndexUrl = etouchExtras?.moreIndexUrl.orEmpty(),
                trend40 = etouchExtras?.trend40,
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

    // ------------------------------------------------------- 原版生活指数与回退

    /**
     * 生活服务宫格：优先用原版 `all_life_indexes`（16 项），并把当天命中的 `xianhao`
     * 覆盖到第 1 项（原版 `WeatherIndexView.i()` 的 `listSubList.set(0, e1Var)`）。
     *
     * 原版接口不可用时回退和风 `indices`（顺序/名称不同，但图标、取值、弹窗仍可用）。
     */
    private fun buildLifeGrid(
        extras: EtouchWeatherClient.Extras?,
        qIndices: List<LifeIndex>,
        today: SolarDate,
    ): List<LifeIndexItem> {
        val all = extras?.allLife.orEmpty()
        if (all.isNotEmpty()) {
            val list = all.toMutableList()
            val xianhao = extras?.xianhao?.firstOrNull { it.date == today }
            if (xianhao != null) list[0] = xianhao.toLifeIndex()
            return list.take(16)
        }
        return fallbackLifeGrid(qIndices)
    }

    /** `xianhao` → 宫格首项（原版 `WeatherIndexView.i()` 的 e1 组装规则）。 */
    private fun XianhaoItem.toLifeIndex(): LifeIndexItem {
        val parts = number.split(",")
        val value = if (parts.size >= 2) parts[0].trim() + "，" + parts[1].trim() else number
        return LifeIndexItem(
            name = title.ifBlank { "限行" },
            shortName = newTitle.ifBlank { "限行尾号" },
            value = value,
            valueV2 = value,
            link = clickUrl,
            iconUrl = iconUrl,
            xianhao = true,
        )
    }

    /**
     * 穿衣/雨具回退：原版 `basic_life_indexes` 不可用时用和风穿衣指数 + 未来降水推导。
     *
     * 文案/配色仍按原版两条生活提示的固定值（第一条蓝、第二条雨具橙），
     * 这样接口失败时页面不会整块消失。
     */
    private fun fallbackLifeTips(
        indices: List<LifeIndex>,
        daily: List<DailyForecast>,
        hourly: List<HourlyForecast>,
    ): List<LifeIndexItem> {
        val dress = indices.firstOrNull { it.type == 3 }
        val today = daily.firstOrNull()
        val rain = (today != null && (
            today.textDay.contains("雨") || today.textDay.contains("雪") || today.precip > 0.0
            )) || hourly.take(2).any {
            it.pop >= 40 || it.text.contains("雨") || it.text.contains("雪")
        }
        return listOf(
            LifeIndexItem(
                name = "穿衣指数",
                shortName = "穿衣",
                value = dress?.category.orEmpty().ifBlank { "--" },
                valueV2 = dress?.category.orEmpty(),
                desc = dress?.text.orEmpty(),
                backgroundColor = "#E1F5FF",
                buttonColor = "#70BCF3",
            ),
            LifeIndexItem(
                name = "雨具指数",
                shortName = "雨具",
                value = if (rain) "需要" else "不需要",
                valueV2 = if (rain) "需要" else "不需要",
                desc = if (rain) "未来有降水，出门记得带伞" else "不必带雨具",
                backgroundColor = "#FFF0DF",
                buttonColor = "#F89F5B",
            ),
        )
    }

    /** 和风 `indices` → 原版宫格条目（保留和风顺序；配色按原版同义指数的配色）。 */
    private fun fallbackLifeGrid(indices: List<LifeIndex>): List<LifeIndexItem> =
        indices.map { item ->
            val (bg, button) = lifeColors(item.shortName)
            LifeIndexItem(
                name = item.name.ifBlank { item.shortName + "指数" },
                shortName = item.shortName,
                value = item.category,
                valueV2 = item.category,
                desc = item.text,
                backgroundColor = bg,
                buttonColor = button,
            )
        }

    /** 原版 `all_life_indexes` 实测配色（与 `WeatherLifeDialog` 的渐变/按钮一致）。 */
    private fun lifeColors(shortName: String): Pair<String, String> = when (shortName) {
        "路况" -> "#FFF6E1" to "#F2B02F"
        "约会" -> "#FFEFF4" to "#F480B2"
        "运动" -> "#E1FFEA" to "#4BD587"
        "骑行" -> "#E1F5FF" to "#73BCF0"
        "钓鱼" -> "#E1F5FF" to "#88B2E9"
        "紫外线", "紫外线强度" -> "#FFECE1" to "#F48B71"
        "晾晒" -> "#FFE7E1" to "#F57D78"
        "心情" -> "#FFEEE0" to "#F09073"
        "舒适度" -> "#E7FFE4" to "#84CB58"
        "旅游" -> "#E1F5FF" to "#70BCF3"
        "洗车" -> "#DCF9FC" to "#5CC9E4"
        "晨练" -> "#E1F5FF" to "#73BCF0"
        "感冒" -> "#E7FFE4" to "#84CB58"
        "过敏" -> "#FFF6E1" to "#F2B02F"
        "污染" -> "#FFF0DF" to "#F89F5B"
        "中暑" -> "#DCF9FC" to "#5CC9E4"
        "穿衣" -> "#E1F5FF" to "#70BCF3"
        "雨具" -> "#FFF0DF" to "#F89F5B"
        else -> "#E1FFEA" to "#4BD587"
    }
}
