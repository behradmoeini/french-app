package app.captef.audio

import app.captef.i18n.tr

interface Stt {
    val available: Boolean
    /**
     * Starts one listening turn. [onResult] receives the alternatives (best first), or an empty
     * list when nothing was understood. [onError] receives a message in the interface language.
     */
    fun listen(accent: String, onPartial: (String) -> Unit, onResult: (List<String>) -> Unit, onError: (String) -> Unit)
    fun stop()
    fun destroy() {}
}

class NoStt : Stt {
    override val available = false
    override fun listen(accent: String, onPartial: (String) -> Unit, onResult: (List<String>) -> Unit, onError: (String) -> Unit) =
        onError(tr("تشخیص گفتار در دسترس نیست.", "Speech recognition is not available.", "语音识别不可用。"))
    override fun stop() {}
}
