package app.wannianli.ui

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * 底部 Tab 栏中间的「听日历」圆形按钮。
 *
 * 官方是音频节目流；复刻版没有版权音频，这里用系统 TTS 朗读当日农历/宜忌作为
 * 等价功能：点一下开始，再点一下停止；播放中按钮切成暂停图标。
 */
object TabAudio {
    private var tts: TextToSpeech? = null
    private var pendingText: String? = null

    var playing by mutableStateOf(false)
        private set

    fun toggle(context: Context, text: String) {
        if (playing) {
            stop()
            return
        }
        val existing = tts
        if (existing != null) {
            speak(existing, text)
            return
        }
        pendingText = text
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val e = engine ?: return@TextToSpeech
                runCatching { e.language = Locale.SIMPLIFIED_CHINESE }
                e.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        playing = true
                    }

                    override fun onDone(utteranceId: String?) {
                        playing = false
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        playing = false
                    }
                })
                pendingText?.let { speak(e, it) }
                pendingText = null
            } else {
                playing = false
                tts = null
            }
        }
        tts = engine
    }

    private fun speak(engine: TextToSpeech, text: String) {
        playing = true
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tab_audio")
    }

    fun stop() {
        tts?.stop()
        playing = false
    }
}
