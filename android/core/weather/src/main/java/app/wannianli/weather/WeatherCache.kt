package app.wannianli.weather

/**
 * 进程内最近一次天气快照的共享缓存。
 *
 * 天气页刷新成功后写入，日历页的「天气小卡」直接读取，避免重复请求或让日历页持有网络层。
 */
object WeatherCache {
    @Volatile
    var last: WeatherSnapshot? = null
        private set

    fun put(snapshot: WeatherSnapshot) {
        last = snapshot
    }
}
