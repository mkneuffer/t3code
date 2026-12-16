package com.mkneuffer.neuffxrcode.ui.thread

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.domain.usecase.CommandRun
import com.mkneuffer.neuffxrcode.domain.usecase.FileChange
import com.mkneuffer.neuffxrcode.domain.usecase.ThreadView
import com.mkneuffer.neuffxrcode.ui.attention.components.AppButton
import com.mkneuffer.neuffxrcode.ui.attention.components.ButtonKind
import com.mkneuffer.neuffxrcode.ui.attention.components.ToneChip
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.mkneuffer.neuffxrcode.ui.theme.RichTextView
import com.mkneuffer.neuffxrcode.ui.theme.plate
import com.mkneuffer.neuffxrcode.ui.theme.riseIn
import com.mkneuffer.neuffxrcode.ui.theme.shell
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator

/** Which part of a thread a window shows. */
enum class ThreadPart { Conversation, Changes, Output }

/** One thread in its own window: the conversation, or one of its companions. */
@Composable
fun ThreadScreen(threadId: String?, part: ThreadPart) {
    val navigator = LocalSpatialNavigator.current
    if (threadId == null) {
        ThreadFrame(title = stringResource(R.string.thread_gone), view = null, onClose = { navigator.closeWindowContainer() }) {}
        return
    }
    // Keyed by thread: two windows never share one thread's state by accident.
    val viewModel: ThreadViewModel = viewModel(key = "thread-$threadId", factory = ThreadViewModel.factory(threadId))
    val view by viewModel.state.collectAsStateWithLifecycle()
    val current = view
    val title = when (part) {
        ThreadPart.Conversation -> current?.title ?: stringResource(R.string.loading)
        ThreadPart.Changes -> stringResource(R.string.thread_changes_title, current?.title.orEmpty())
        ThreadPart.Output -> stringResource(R.string.thread_output_title, current?.title.orEmpty())
    }
    val close = {
        // A thread takes its companions with it.
        if (part == ThreadPart.Conversation) navigator.closeCompanions(threadId)
        navigator.closeWindowContainer()
    }
    if (part == ThreadPart.Conversation) {
        // The system's close button gives no callback; the window's own end of life is the signal.
        val owner = LocalLifecycleOwner.current
        DisposableEffect(owner, threadId) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_DESTROY) navigator.closeCompanions(threadId)
            }
            owner.lifecycle.addObserver(observer)
            onDispose { owner.lifecycle.removeObserver(observer) }
        }
    }
    ThreadFrame(title, current, onClose = close) {
        when {
            current == null || !current.loaded -> Note(stringResource(R.string.loading))
            part == ThreadPart.Conversation -> Conversation(
                current,
                onChanges = { navigator.openChanges(threadId) },
                onOutput = { navigator.openOutput(threadId) },
                modelUri = viewModel::modelUri,
                onViewModel = { name, uri -> navigator.openModel(threadId, name, uri) },
            )
            part == ThreadPart.Changes ->
                if (current.changes.isEmpty()) Note(stringResource(R.string.thread_no_changes)) else current.changes.forEach { Change(it) }
            else ->
                if (current.commands.isEmpty()) Note(stringResource(R.string.thread_no_output)) else current.commands.forEach { Command(it) }
        }
    }
}

@Composable
private fun ThreadFrame(title: String, view: ThreadView?, onClose: () -> Unit, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().shell(RoundedCornerShape(40.dp)).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(Modifier.riseIn(0), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = PicoTheme.typography.titleLarge, color = BrandColors.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    view?.tone?.let { ToneChip(it) }
                    view?.agent?.let { Text(it, style = PicoTheme.typography.labelMedium, color = BrandColors.Steel) }
                }
            }
            AppButton(stringResource(R.string.thread_close), onClose, kind = ButtonKind.Quiet)
        }
        Column(
            modifier = Modifier.riseIn(1).weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content() }
    }
}

@Composable
private fun Conversation(
    view: ThreadView,
    onChanges: () -> Unit,
    onOutput: () -> Unit,
    modelUri: (String) -> String?,
    onViewModel: (name: String, uri: String) -> Unit,
) {
    if (view.messages.isEmpty()) Note(stringResource(R.string.thread_no_messages))
    view.messages.forEach { message ->
        val mine = message.role == "user"
        Column(
            modifier = Modifier.fillMaxWidth().plate(RoundedCornerShape(20.dp)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = if (mine) stringResource(R.string.thread_you) else view.agent ?: stringResource(R.string.thread_agent),
                style = PicoTheme.typography.labelMedium,
                color = BrandColors.Steel,
            )
            if (mine) Text(message.text.trim(), style = PicoTheme.typography.bodyLargeMultiline, color = BrandColors.White)
            else RichTextView(message.text)
        }
    }
    // The first model this app can load gets the card's main action.
    val model = view.models.firstNotNullOfOrNull { file -> modelUri(file.fileName)?.let { file.fileName to it } }
    if (view.changes.isNotEmpty() || view.commands.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (model != null) {
                AppButton(stringResource(R.string.model_view_in_room), { onViewModel(model.first, model.second) }, kind = ButtonKind.Primary)
            }
            if (view.changes.isNotEmpty()) {
                val count = view.changes.size
                AppButton(pluralStringResource(R.plurals.thread_changes, count, count), onChanges)
            }
            if (view.commands.isNotEmpty()) AppButton(stringResource(R.string.thread_output), onOutput)
        }
    }
}

@Composable
private fun Change(change: FileChange) {
    Column(
        modifier = Modifier.fillMaxWidth().plate(RoundedCornerShape(20.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                change.fileName,
                style = PicoTheme.typography.titleMedium,
                color = BrandColors.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text("+${change.additions}", style = PicoTheme.typography.labelMedium, color = BrandColors.Done)
            Text("-${change.deletions}", style = PicoTheme.typography.labelMedium, color = BrandColors.Failed)
        }
        if (change.isModel && change.diff.isBlank()) {
            Text(stringResource(R.string.model_file_note), style = PicoTheme.typography.bodyMedium, color = BrandColors.Steel)
            return@Column
        }
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            change.diff.trimEnd().lines().forEach { line ->
                Code(
                    line,
                    when {
                        line.startsWith("+") -> BrandColors.Done
                        line.startsWith("-") -> BrandColors.Failed
                        line.startsWith("@@") -> BrandColors.Steel
                        else -> BrandColors.Body
                    },
                )
            }
        }
    }
}

@Composable
private fun Command(run: CommandRun) {
    Column(
        modifier = Modifier.fillMaxWidth().plate(RoundedCornerShape(20.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Code("$ ${run.input}", BrandColors.White)
            Spacer(Modifier.weight(1f))
            run.exitCode?.let { code ->
                Text(
                    stringResource(R.string.thread_exit_code, code),
                    style = PicoTheme.typography.labelMedium,
                    color = if (code == 0) BrandColors.Done else BrandColors.Failed,
                )
            }
        }
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            run.output.trimEnd().lines().forEach { Code(it, BrandColors.Body) }
        }
    }
}

@Composable
private fun Code(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        text = text.ifEmpty { " " },
        style = PicoTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
        color = color,
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
private fun Note(text: String) {
    Text(text, style = PicoTheme.typography.bodyMedium, color = BrandColors.Steel, modifier = Modifier.padding(8.dp))
}
