package com.mkneuffer.neuffxrcode.domain.usecase

/** Speech to text for one reply at a time. The app supplies it; the rules here never touch audio. */
interface Dictation {
    /** Starts listening. [onPartial] receives the words heard so far. Throws if the microphone cannot start. */
    suspend fun start(onPartial: (String) -> Unit)

    /** Stops listening and returns everything that was said. */
    suspend fun stop(): String

    /** Stops listening and throws the words away. */
    fun cancel()
}
