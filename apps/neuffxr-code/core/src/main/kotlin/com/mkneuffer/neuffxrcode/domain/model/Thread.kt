package com.mkneuffer.neuffxrcode.domain.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** The part of a thread list row this app reads. Unknown fields from the server are ignored. */
@Serializable
data class ThreadShell(
    val id: String,
    val projectId: String = "",
    val title: String = "",
    val providerInstanceId: String? = null,
    /** Opaque; passed back unchanged when the user sends a reply. */
    val modelSelection: JsonElement? = null,
    val lineage: Lineage = Lineage(),
    val status: String = "idle",
    val activityRunStatus: String? = null,
    val lastErrorClass: String? = null,
    val latestRunId: String? = null,
    val latestRunRequestedAt: String? = null,
    val latestRunStartedAt: String? = null,
    val latestRunCompletedAt: String? = null,
    val latestRunQuiet: Boolean? = null,
    val blockedOnThreadWait: Boolean? = null,
    val pendingRuntimeRequest: PendingRequestSummary? = null,
    val pendingGuestMessageCount: Int? = null,
    val latestVisibleMessage: VisibleMessage? = null,
    val updatedAt: String? = null,
    val archivedAt: String? = null,
    /** "settled" when the user, or the server on their behalf, has put the thread away. */
    val settledOverride: String? = null,
    val snoozedUntil: String? = null,
    val snoozedAt: String? = null,
    val lastVisitedAt: String? = null,
    val deletedAt: String? = null,
    /** Filled in by the app from the project list; the server sends only [projectId]. */
    val projectTitle: String? = null,
) {
    /** Put away: archived, deleted or settled. Such a thread is in no list. */
    val isPutAway: Boolean get() = archivedAt != null || deletedAt != null || settledOverride == "settled"

    /** When something last happened on the thread, as the server wrote it. */
    val lastActiveAt: String get() = listOfNotNull(latestRunRequestedAt, latestRunCompletedAt, updatedAt).maxOrNull().orEmpty()
}

@Serializable
data class Lineage(
    val relationshipToParent: String? = null,
    val sideChat: Boolean? = null,
    val workflowStep: Boolean? = null,
) {
    /** Subagents, side chats and workflow steps live inside their parent, never in lists. */
    val isListed: Boolean
        get() = relationshipToParent != "subagent" && sideChat != true && workflowStep != true
}

@Serializable
data class PendingRequestSummary(
    val id: String,
    val kind: String,
    val createdAt: String? = null,
)

@Serializable
data class VisibleMessage(
    val id: String,
    val role: String,
    val text: String = "",
    val updatedAt: String? = null,
)

@Serializable
data class RuntimeRequest(
    val id: String,
    val kind: String,
    val status: String,
    val responseCapability: ResponseCapability? = null,
    val createdAt: String? = null,
)

@Serializable
data class ResponseCapability(val type: String)

@Serializable
data class Message(
    val id: String,
    val role: String,
    val text: String = "",
    val streaming: Boolean = false,
)

@Serializable
data class Question(
    val id: String,
    val header: String = "",
    val question: String = "",
    val options: List<QuestionOption> = emptyList(),
    val multiSelect: Boolean? = null,
    val allowCustomAnswer: Boolean? = null,
)

@Serializable
data class QuestionOption(
    val label: String,
    val description: String = "",
    val value: String? = null,
) {
    val answer: String get() = value ?: label
}

/** One open thread: only the parts the cards and thread windows read. */
data class ThreadDetail(
    val threadId: String,
    val runtimeRequests: List<RuntimeRequest> = emptyList(),
    val messages: List<Message> = emptyList(),
    val turnItems: List<TurnItem> = emptyList(),
    /** The server would not show this thread; there is nothing more to wait for. */
    val unavailable: Boolean = false,
)

/**
 * A turn item is a tagged union with many shapes on the wire, so it stays as its JSON object
 * and is read by field. A new item type from a newer server then cannot break decoding.
 */
data class TurnItem(val json: kotlinx.serialization.json.JsonObject) {
    val id: String get() = string("id").orEmpty()
    val type: String get() = string("type").orEmpty()

    fun string(key: String): String? =
        (json[key] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content
}
