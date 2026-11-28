package app.wannianli.almanac

import app.wannianli.lunar.DayInfo
import app.wannianli.lunar.LunarEngine
import app.wannianli.lunar.SolarDate

/**
 * 黄历数据仓库：把 `almanac.tsv`（由官方 `etouch_ecalendar.db` 导出）读进内存，供 [AlmanacEngine] 查表。
 *
 * 文件格式（UTF-8，制表符分隔，首行 `V1`）：
 * ```
 * YIJI      jx  gz  yi  ji        12 × 60 = 720 行
 * JIXIONG   jx  gz  js  xs        720 行
 * SHICHEN   gz  sc  yi  ji        720 行
 * BAIHUA    key     value         416 行（宜忌词条白话解释）
 * ```
 * 数据量约 280 KB，首次访问时解析一次（< 30 ms），之后全部为数组下标查表。
 */
class AlmanacRepository(private val tsv: () -> String) {

    companion object {
        /** 从 classpath 资源加载（Android 上同样可用：资源被打进 APK 的 classes 区）。 */
        fun fromClasspath(): AlmanacRepository = AlmanacRepository {
            AlmanacRepository::class.java.classLoader
                .getResourceAsStream("almanac.tsv")
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                ?: error("almanac.tsv 未打包进 APK")
        }

        fun fromText(text: String): AlmanacRepository = AlmanacRepository { text }
    }

    private val tables: Tables by lazy { parse(tsv()) }

    /** 某日的完整黄历。 */
    fun detailOf(date: SolarDate): AlmanacDetail =
        AlmanacEngine.build(
            day = LunarEngine.dayOf(date),
            yiJi = { jx, gz -> tables.yiJi[jx][gz] },
            jiXiong = { jx, gz -> tables.jiXiong[jx][gz] },
            shichen = { gz, sc -> tables.shichen[gz][sc] },
        )

    fun detailOf(day: DayInfo): AlmanacDetail =
        AlmanacEngine.build(
            day = day,
            yiJi = { jx, gz -> tables.yiJi[jx][gz] },
            jiXiong = { jx, gz -> tables.jiXiong[jx][gz] },
            shichen = { gz, sc -> tables.shichen[gz][sc] },
        )

    /** 宜忌词的现代汉语解释；没有对应词条时返回 null。 */
    fun explain(term: String): String? = tables.baihua[term]

    // ------------------------------------------------------------------ 解析

    private class Tables(
        val yiJi: Array<Array<Pair<List<String>, List<String>>>>,
        val jiXiong: Array<Array<Pair<List<String>, List<String>>>>,
        val shichen: Array<Array<Pair<List<String>, List<String>>>>,
        val baihua: Map<String, String>,
    )

    private fun parse(text: String): Tables {
        val yiJi = Array(12) { arrayOfNulls<Pair<List<String>, List<String>>>(60) }
        val jiXiong = Array(12) { arrayOfNulls<Pair<List<String>, List<String>>>(60) }
        val shichen = Array(60) { arrayOfNulls<Pair<List<String>, List<String>>>(12) }
        val baihua = HashMap<String, String>(512)

        var section = ""
        for (raw in text.lineSequence()) {
            if (raw.isEmpty()) continue
            when {
                raw == "V1" -> continue
                raw == "YIJI" || raw == "JIXIONG" || raw == "SHICHEN" || raw == "BAIHUA" -> {
                    section = raw
                    continue
                }
                raw.startsWith("YIJI\t") -> { section = "YIJI"; continue }
            }
            val cols = raw.split('\t')
            when (section) {
                "YIJI" -> {
                    if (cols.size < 4) continue
                    val jx = cols[0].toInt(); val gz = cols[1].toInt()
                    yiJi[jx][gz] = cols[2].words() to cols[3].words()
                }
                "JIXIONG" -> {
                    if (cols.size < 4) continue
                    val jx = cols[0].toInt(); val gz = cols[1].toInt()
                    jiXiong[jx][gz] = cols[2].words() to cols[3].words()
                }
                "SHICHEN" -> {
                    if (cols.size < 4) continue
                    val gz = cols[0].toInt(); val sc = cols[1].toInt()
                    shichen[gz][sc] = cols[2].words() to cols[3].words()
                }
                "BAIHUA" -> {
                    if (cols.size < 2) continue
                    baihua[cols[0]] = cols[1]
                }
            }
        }

        @Suppress("UNCHECKED_CAST")
        fun check2D(name: String, arr: Array<Array<Pair<List<String>, List<String>>?>>) {
            arr.forEachIndexed { i, row ->
                row.forEachIndexed { j, v -> requireNotNull(v) { "$name 缺行 [$i][$j]" } }
            }
        }
        check2D("YIJI", yiJi)
        check2D("JIXIONG", jiXiong)
        check2D("SHICHEN", shichen)

        return Tables(
            yiJi = yiJi as Array<Array<Pair<List<String>, List<String>>>>,
            jiXiong = jiXiong as Array<Array<Pair<List<String>, List<String>>>>,
            shichen = shichen as Array<Array<Pair<List<String>, List<String>>>>,
            baihua = baihua,
        )
    }

    private fun String.words(): List<String> =
        if (isBlank()) emptyList() else split(' ').filter { it.isNotBlank() }
}
