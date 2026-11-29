package app.wannianli

import app.wannianli.almanac.AlmanacRepository
import app.wannianli.festival.FestivalRepository
import app.wannianli.lunar.LunarEngine
import app.wannianli.lunar.SolarDate

/**
 * 极简依赖容器：仓库都是无状态纯计算，进程内单例即可。
 *
 * 数据全部随 APK 打包（`core/almanac`、`core/festival` 的 resources），
 * 首次访问时懒解析，之后是数组下标查表，无 IO、无网络。
 */
object AppContainer {

    /** 由 Application/Activity 在启动时注入，供非 Composable 场景（如 TTS）使用。 */
    lateinit var applicationContext: android.content.Context
        private set

    fun init(context: android.content.Context) {
        if (!::applicationContext.isInitialized) {
            applicationContext = context.applicationContext
        }
    }

    val almanac: AlmanacRepository by lazy { AlmanacRepository.fromClasspath() }

    val festivals: FestivalRepository by lazy { FestivalRepository.fromClasspath() }

    /** 官方「节日与节气」页的服务端数据：151 条公众节日 + 2027 法定节假日。 */
    val publicFestivals: app.wannianli.festival.PublicFestivalRepository by lazy {
        app.wannianli.festival.PublicFestivalRepository.fromClasspath()
    }

    val festivalDetails: app.wannianli.festival.FestivalDetailRepository by lazy {
        app.wannianli.festival.FestivalDetailRepository.fromClasspath()
    }

    /** 今天（本地时区）。 */
    fun today(): SolarDate {
        val cal = java.util.Calendar.getInstance()
        return SolarDate(
            cal.get(java.util.Calendar.YEAR),
            cal.get(java.util.Calendar.MONTH) + 1,
            cal.get(java.util.Calendar.DAY_OF_MONTH),
        )
    }

    /** 把日期收敛到农历表可计算的范围（1900-01-31 … 2101-12-31）。 */
    fun clamp(date: SolarDate): SolarDate = when {
        date < LunarEngine.MIN_DATE -> LunarEngine.MIN_DATE
        date > LunarEngine.MAX_DATE -> LunarEngine.MAX_DATE
        else -> date
    }
}
