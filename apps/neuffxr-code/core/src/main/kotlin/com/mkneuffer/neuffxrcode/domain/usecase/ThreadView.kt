package com.mkneuffer.neuffxrcode.domain.usecase

import com.mkneuffer.neuffxrcode.domain.model.Message
import com.mkneuffer.neuffxrcode.domain.model.ThreadDetail
import com.mkneuffer.neuffxrcode.domain.model.ThreadShell
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** What a thread's own window shows: the conversation, and what the agent changed and ran. */
data class ThreadView(
    val threadId: String,
    val title: String,
    val agent: String?,
    /** Null for a thread that is idle and seen. */
    val tone: CardTone?,
    /** False until the thread's detail has arrived. */
    val loaded: Boolean,
    val messages: List<Message>,
    val changes: List<FileChange>,
    val commands: List<CommandRun>,
) {
    /** Changed files that are 3D models the app can show in the room. */
    val models: List<FileChange> get() = changes.filter { it.isModel }
}

data class FileChange(val id: String, val fileName: String, val additions: Int, val deletions: Int, val diff: String) {
    val isModel: Boolean get() = fileName.endsWith(".glb", ignoreCase = true) || fileName.endsWith(".gltf", ignoreCase = true)
}

data class CommandRun(val id: String, val input: String, val output: String, val exitCode: Int?)

object ThreadViews {
    fun build(thread: ThreadShell, detail: ThreadDetail?): ThreadView {
        val items = detail?.turnItems.orEmpty()
        return ThreadView(
            threadId = thread.id,
            title = thread.title,
            agent = thread.providerInstanceId,
            tone = AttentionRules.status(thread),
            loaded = detail != null,
            messages = detail?.messages.orEmpty().filter { it.text.isNotBlank() },
            changes = items.filter { it.type == "file_change" }.map {
                FileChange(it.id, it.string("fileName").orEmpty(), it.int("additions"), it.int("deletions"), it.string("diffStr").orEmpty())
            },
            commands = items.filter { it.type == "command_execution" }.map {
                CommandRun(it.id, it.string("input").orEmpty(), it.string("output").orEmpty(), (it.json["exitCode"] as? JsonPrimitive)?.intOrNull)
            },
        )
    }

    private fun com.mkneuffer.neuffxrcode.domain.model.TurnItem.int(key: String): Int =
        (json[key] as? JsonPrimitive)?.intOrNull ?: 0
}
