package app.ocmobile.data

import app.ocmobile.api.OcJson
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/** What happens to a message sent while the agent works (#58): over the input in short, in Settings in full. */
val BUSY_SEND = listOf("steer" to "Add now", "queue" to "When done", "stop" to "Stop and send")
val BUSY_SEND_LONG = listOf("steer" to "Goes in while it works", "queue" to "Waits until it is done", "stop" to "Stops it and goes in")

/** A message waiting for the current task to end. */
class Queued(val text: String, val atts: List<Attachment> = emptyList(), val id: Long = System.nanoTime())

/** The messages that wait, per chat, and the chats whose queue stands still until you say so. */
internal data class Queue(val waiting: Map<String, List<Queued>> = emptyMap(), val held: Set<String> = emptySet()) {
    fun add(chat: String, m: Queued) = copy(waiting = waiting + (chat to waiting[chat].orEmpty() + m))
    /** Back at the front: it was taken but couldn't be sent. */
    fun putBack(chat: String, m: Queued) = copy(waiting = waiting + (chat to listOf(m) + waiting[chat].orEmpty()), held = held + chat)
    fun remove(chat: String, id: Long): Queue {
        val left = waiting[chat].orEmpty().filterNot { it.id == id }
        return if (left.isEmpty()) copy(waiting = waiting - chat, held = held - chat) else copy(waiting = waiting + (chat to left))
    }
    fun drop(chat: String) = copy(waiting = waiting - chat, held = held - chat)
    fun hold(chat: String) = if (chat in waiting) copy(held = held + chat) else this
    fun release(chat: String) = copy(held = held - chat)
    /** The chats whose next message may go, given which are [quiet]. */
    fun ready(quiet: (String) -> Boolean) = waiting.keys.filter { it !in held && quiet(it) }

    /** Words only: a picked file can't be opened again after a restart. */
    fun save(skip: (String) -> Boolean): String {
        val m = waiting.filterKeys { !skip(it) }.mapValues { (_, l) -> l.map { it.text }.filter { it.isNotBlank() } }.filterValues { it.isNotEmpty() }
        return if (m.isEmpty()) "" else OcJson.encodeToString(shape, m)
    }

    companion object {
        private val shape = MapSerializer(String.serializer(), ListSerializer(String.serializer()))
        /** After a restart they wait for you: what was running may have ended differently than you thought. */
        fun load(s: String): Queue {
            val m = if (s.isBlank()) emptyMap() else runCatching { OcJson.decodeFromString(shape, s) }.getOrDefault(emptyMap())
            return Queue(m.mapValues { (_, l) -> l.map { Queued(it) } }, m.keys)
        }
    }
}
