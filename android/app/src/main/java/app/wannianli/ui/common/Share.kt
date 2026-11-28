package app.wannianli.ui.common

import android.content.Context
import android.content.Intent
import app.wannianli.almanac.AlmanacDetail

/** 分享纯文本（系统分享面板）。 */
fun Context.shareText(text: String, subject: String = "万年历") {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    startActivity(Intent.createChooser(intent, "分享到"))
}

/** 把一天的黄历拼成可分享的纯文本。 */
fun AlmanacDetail.toShareText(): String {
    val d = day
    return buildString {
        appendLine("【${d.date.year}年${d.date.month}月${d.date.day}日 ${d.weekName}】")
        appendLine("农历${d.lunarDisplay}  ${d.ganzhi.year}年 ${d.ganzhi.month}月 ${d.ganzhi.day}日")
        appendLine()
        appendLine("宜：${yi.joinToString(" ")}")
        appendLine("忌：${ji.joinToString(" ")}")
        appendLine()
        appendLine("五行 ${wuxing}　值神 $zhiShen　${jianChu}日")
        appendLine("冲煞 $chongSha　星宿 $xingXiu")
        appendLine("财神 ${directions.caiShen}　喜神 ${directions.xiShen}　福神 ${directions.fuShen}")
        appendLine("胎神 $taiShen")
        appendLine("彭祖 $pengZu")
        append("—— 来自「万年历」")
    }
}
