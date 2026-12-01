package app.captef.audio

interface Stt {
    val available: Boolean
    /**
     * Starts one listening turn. [onResult] receives the alternatives (best first), or an empty
     * list when nothing was understood. [onError] receives a Persian message.
     */
    fun listen(accent: String, onPartial: (String) -> Unit, onResult: (List<String>) -> Unit, onError: (String) -> Unit)
    fun stop()
    fun destroy() {}
}

class NoStt : Stt {
    override val available = false
    override fun listen(accent: String, onPartial: (String) -> Unit, onResult: (List<String>) -> Unit, onError: (String) -> Unit) =
        onError("تشخیص گفتار در دسترس نیست.")
    override fun stop() {}
}
