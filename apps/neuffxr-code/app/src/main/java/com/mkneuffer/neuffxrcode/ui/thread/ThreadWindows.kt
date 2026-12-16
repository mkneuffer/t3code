package com.mkneuffer.neuffxrcode.ui.thread

import android.os.Bundle
import com.pico.spatial.ui.platform.containers.SpatialNavigator

/** A thread's own window, and its two companions. Each is opened once per thread, by tag. */
const val THREAD_WINDOW = "thread"
const val CHANGES_WINDOW = "thread-changes"
const val OUTPUT_WINDOW = "thread-output"

const val MODEL_WINDOW = "thread-model"

const val THREAD_ARG = "thread"
const val MODEL_URI_ARG = "model-uri"
const val MODEL_NAME_ARG = "model-name"

private fun SpatialNavigator.openFor(window: String, threadId: String) =
    openWindowContainer(window, tag = threadId, bundle = Bundle().apply { putString(THREAD_ARG, threadId) })

/** Opens the thread's window, or brings it forward if it is already open. */
fun SpatialNavigator.openThread(threadId: String) = openFor(THREAD_WINDOW, threadId)

fun SpatialNavigator.openChanges(threadId: String) = openFor(CHANGES_WINDOW, threadId)

fun SpatialNavigator.openOutput(threadId: String) = openFor(OUTPUT_WINDOW, threadId)

fun SpatialNavigator.closeCompanions(threadId: String) {
    closeWindowContainer(CHANGES_WINDOW, threadId)
    closeWindowContainer(OUTPUT_WINDOW, threadId)
}

/** Opens a model in its own volume in the room, one per file. */
fun SpatialNavigator.openModel(threadId: String, name: String, uri: String) =
    openWindowContainer(
        MODEL_WINDOW,
        tag = "$threadId/$name",
        bundle = Bundle().apply {
            putString(MODEL_URI_ARG, uri)
            putString(MODEL_NAME_ARG, name)
        },
    )

/** Closes every thread window and companion; the HUD takes over with nothing else in view. */
fun SpatialNavigator.closeThreadWindows() {
    closeWindowContainer(THREAD_WINDOW)
    closeWindowContainer(CHANGES_WINDOW)
    closeWindowContainer(OUTPUT_WINDOW)
    closeWindowContainer(MODEL_WINDOW)
}
