package com.mkneuffer.neuffxrcode.domain.usecase

/** Speech to text for one reply at a time. The app supplies it; the rules here never touch audio. */
interface Dictation {
    /**
     * Returns once the microphone is on, so the user is never told to talk before they are heard.
     * [onPartial] receives the words so far. There is one microphone: starting takes it from
     * whoever had it, who hears so through their [onTaken]. Throws if it cannot start.
     */
    suspend fun start(onPartial: (String) -> Unit, onTaken: () -> Unit): Recording

    interface Recording {
        /** Stops listening and returns everything that was said. */
        suspend fun stop(): String

        /** Stops listening and throws the words away. */
        fun cancel()
    }
}
