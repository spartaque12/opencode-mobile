package almost.ears

/** tinyasr, built from native/ears. The handles are plain pointers: only [Ears] calls this, from its one thread. */
internal object Native {
    external fun load(asr: String, vad: String, threads: Int): Long
    /** Why the last load or open gave 0. */
    external fun why(): ByteArray
    external fun langs(models: Long): ByteArray
    external fun open(models: Long, lang: String): Long
    external fun push(session: Long, pcm: FloatArray, n: Int): ByteArray?
    external fun finish(session: Long): ByteArray?
    external fun close(session: Long)
    external fun free(models: Long)
}
