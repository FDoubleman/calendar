package app.wannianli.ui

/** 中文数字转换：用于「黄帝纪元四千七百二十三年」这类写法。 */
object ChineseNumber {

    private val DIGITS = arrayOf("零", "一", "二", "三", "四", "五", "六", "七", "八", "九")
    private val UNITS = arrayOf("", "十", "百", "千")

    /** 0..9999 的中文读法（省略末尾「零」，如 4723 → 四千七百二十三）。 */
    fun of(value: Int): String {
        if (value == 0) return "零"
        require(value in 0..9999) { "仅支持 0..9999，收到 $value" }
        val sb = StringBuilder()
        var zeroPending = false
        val digits = value.toString()
        val len = digits.length
        for (i in 0 until len) {
            val d = digits[i] - '0'
            val unit = UNITS[len - 1 - i]
            if (d == 0) {
                zeroPending = sb.isNotEmpty()
            } else {
                if (zeroPending) {
                    sb.append("零")
                    zeroPending = false
                }
                sb.append(DIGITS[d]).append(unit)
            }
        }
        var s = sb.toString()
        // 「一十三」→「十三」
        if (s.startsWith("一十")) s = s.substring(1)
        return s
    }
}
