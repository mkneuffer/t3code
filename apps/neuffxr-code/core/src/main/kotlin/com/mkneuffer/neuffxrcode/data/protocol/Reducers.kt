package com.mkneuffer.neuffxrcode.data.protocol

import com.mkneuffer.neuffxrcode.domain.model.Message
import com.mkneuffer.neuffxrcode.domain.model.RuntimeRequest
import com.mkneuffer.neuffxrcode.domain.model.ThreadDetail
import com.mkneuffer.neuffxrcode.domain.model.ThreadShell
import com.mkneuffer.neuffxrcode.domain.model.TurnItem
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

/**
 * Folds `orchestration.subscribeShell` items into the thread list. Rows stay as JSON so a
 * `thread.patched` item can be merged field by field, and are decoded only when read.
 */
class ShellReducer {
    /** Decoded once: a busy server patches one row many times a second, and the rest have not changed. */
    private inner class Row(val json: JsonObject) {
        val shell by lazy(LazyThreadSafetyMode.NONE) { decodeRow(json) }
    }

    private val rows = LinkedHashMap<String, Row>()
    private val projects = HashMap<String, String>()

    /** Returns true when the list changed. */
    fun apply(item: JsonElement): Boolean {
        val obj = item as? JsonObject ?: return false
        when (obj.text("kind")) {
            "snapshot" -> {
                // A snapshot naming resolved roots only refreshes project metadata; its thread list is empty.
                val snapshot = obj["snapshot"] as? JsonObject
                (snapshot?.get("projects") as? JsonArray).orEmpty().forEach(::putProject)
                if (obj.containsKey("resolvedRepositoryIdentityRoots")) return true
                rows.clear()
                (snapshot?.get("threads") as? JsonArray).orEmpty().forEach { put(it) }
            }
            "thread.updated" -> put(obj["thread"])
            "thread.patched" -> {
                val id = obj.text("threadId") ?: return false
                val current = rows[id] ?: return false
                val patch = obj["patch"] as? JsonObject ?: return false
                rows[id] = Row(JsonObject(current.json + patch))
            }
            "project.updated" -> putProject(obj["project"])
            "project.removed" -> return projects.remove(obj.text("projectId")) != null
            "thread.removed" -> return rows.remove(obj.text("threadId")) != null
            else -> return false
        }
        return true
    }

    fun threads(): List<ThreadShell> = rows.values.mapNotNull { it.shell }
        .filter { it.deletedAt == null }.map { it.copy(projectTitle = projects[it.projectId]) }

    private fun decodeRow(row: JsonObject): ThreadShell? = decode(row) ?: run {
        // A field shaped differently from what this app expects is dropped alone, so the row
        // keeps the rest: whether it is settled or archived, and when it was last active.
        val id = row["id"] ?: return null
        val kept = row.filter { (key, value) -> key == "id" || decode(JsonObject(mapOf("id" to id, key to value))) != null }
        decode(JsonObject(kept))
    }

    private fun decode(row: JsonObject): ThreadShell? =
        runCatching { RpcFrameCodec.json.decodeFromJsonElement<ThreadShell>(row) }.getOrNull()

    private fun putProject(project: JsonElement?) {
        val obj = project as? JsonObject ?: return
        val title = obj.text("title")?.takeIf { it.isNotBlank() } ?: return
        projects[obj.text("id") ?: return] = title
    }

    private fun put(thread: JsonElement?) {
        val obj = thread as? JsonObject ?: return
        rows[obj.text("id") ?: return] = Row(obj)
    }
}

/** Folds `orchestration.subscribeThread` items into one thread's detail. */
class ThreadReducer(private val threadId: String) {
    private val requests = LinkedHashMap<String, RuntimeRequest>()
    private val messages = LinkedHashMap<String, Message>()
    private val turnItems = LinkedHashMap<String, TurnItem>()

    /** Returns true when the detail changed. */
    fun apply(item: JsonElement): Boolean {
        val obj = item as? JsonObject ?: return false
        when (obj.text("kind")) {
            "snapshot" -> {
                val projection = obj["projection"] as? JsonObject ?: return false
                requests.clear(); messages.clear(); turnItems.clear()
                (projection["runtimeRequests"] as? JsonArray).orEmpty().forEach(::putRequest)
                (projection["messages"] as? JsonArray).orEmpty().forEach(::putMessage)
                (projection["turnItems"] as? JsonArray).orEmpty().forEach(::putTurnItem)
            }
            "event" -> {
                val event = obj["event"] as? JsonObject ?: return false
                when (event.text("type")) {
                    "runtime-request.updated" -> putRequest(event["payload"])
                    "message.updated" -> putMessage(event["payload"])
                    "turn-item.updated" -> putTurnItem(event["payload"])
                    else -> return false
                }
            }
            else -> return false
        }
        return true
    }

    fun detail(): ThreadDetail = ThreadDetail(
        threadId = threadId,
        runtimeRequests = requests.values.toList(),
        messages = messages.values.toList(),
        turnItems = turnItems.values.toList(),
    )

    private fun putRequest(element: JsonElement?) {
        val value = decode<RuntimeRequest>(element) ?: return
        requests[value.id] = value
    }

    private fun putMessage(element: JsonElement?) {
        val value = decode<Message>(element) ?: return
        messages[value.id] = value
    }

    private fun putTurnItem(element: JsonElement?) {
        val value = TurnItem(element as? JsonObject ?: return)
        if (value.id.isNotEmpty()) turnItems[value.id] = value
    }

    private inline fun <reified T> decode(element: JsonElement?): T? =
        element?.let { runCatching { RpcFrameCodec.json.decodeFromJsonElement<T>(it) }.getOrNull() }
}
