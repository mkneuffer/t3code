package com.mkneuffer.neuffxrcode.ui.thread

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.domain.model.QuestionOption
import com.mkneuffer.neuffxrcode.domain.usecase.CardTone
import com.mkneuffer.neuffxrcode.domain.usecase.CommandRun
import com.mkneuffer.neuffxrcode.domain.usecase.FileChange
import com.mkneuffer.neuffxrcode.domain.usecase.PendingApproval
import com.mkneuffer.neuffxrcode.domain.usecase.PendingAsk
import com.mkneuffer.neuffxrcode.domain.usecase.ThreadView
import com.mkneuffer.neuffxrcode.domain.usecase.VoiceDraft
import com.mkneuffer.neuffxrcode.ui.attention.components.AppButton
import com.mkneuffer.neuffxrcode.ui.attention.components.ButtonKind
import com.mkneuffer.neuffxrcode.ui.attention.components.ToneChip
import com.mkneuffer.neuffxrcode.ui.attention.components.problemText
import com.mkneuffer.neuffxrcode.ui.attention.components.rememberSpeak
import com.mkneuffer.neuffxrcode.ui.connection.Field
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.mkneuffer.neuffxrcode.ui.theme.HoverLift
import com.mkneuffer.neuffxrcode.ui.theme.RichTextView
import com.mkneuffer.neuffxrcode.ui.theme.ScrollArea
import com.mkneuffer.neuffxrcode.ui.theme.plate
import com.mkneuffer.neuffxrcode.ui.theme.riseIn
import com.mkneuffer.neuffxrcode.ui.theme.shell
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator

private const val MESSAGE_PAGE = 30
private const val MAX_LINES = 300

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
    val gone by viewModel.gone.collectAsStateWithLifecycle()
    val waiting = stringResource(if (gone) R.string.thread_gone else R.string.loading)
    val composer by viewModel.composer.collectAsStateWithLifecycle()
    val title = when (part) {
        ThreadPart.Conversation -> current?.title ?: waiting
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
    val loaded = current != null && current.loaded && !current.unavailable
    ThreadFrame(
        title, current, onClose = close,
        startAtEnd = part == ThreadPart.Conversation,
        // Typing a new message stays in reach below the conversation; answers sit at its end.
        // A request that cannot be answered in place is answered here too, as a plain message.
        footer = if (part == ThreadPart.Conversation && loaded && current?.approval?.canRespond != true && current?.ask?.canAnswer != true) {
            { ReplyBox(composer, threadId, viewModel) }
        } else null,
    ) {
        when {
            // A gone thread's title already says so.
            current == null -> if (!gone) Note(waiting)
            !current.loaded -> Note(stringResource(R.string.loading))
            current.unavailable -> Note(stringResource(R.string.detail_unavailable))
            part == ThreadPart.Conversation -> Conversation(
                current,
                onChanges = { navigator.openChanges(threadId) },
                onOutput = { navigator.openOutput(threadId) },
                modelUri = viewModel::modelUri,
                onViewModel = { name, uri ->
                    viewModel.onModelOpened()
                    navigator.openModel(threadId, name, uri)
                },
                composer = composer,
                actions = viewModel,
            )
            part == ThreadPart.Changes ->
                if (current.changes.isEmpty()) Note(stringResource(R.string.thread_no_changes)) else current.changes.forEach { Change(it) }
            else ->
                if (current.commands.isEmpty()) Note(stringResource(R.string.thread_no_output)) else current.commands.forEach { Command(it) }
        }
    }
}

@Composable
private fun ThreadFrame(
    title: String,
    view: ThreadView?,
    onClose: () -> Unit,
    startAtEnd: Boolean = false,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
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
        ScrollArea(Modifier.riseIn(1).weight(1f).fillMaxWidth(), spacing = 12.dp, startAtEnd = startAtEnd) { content() }
        footer?.invoke()
    }
}

@Composable
private fun Conversation(
    view: ThreadView,
    onChanges: () -> Unit,
    onOutput: () -> Unit,
    modelUri: (String) -> String?,
    onViewModel: (name: String, uri: String) -> Unit,
    composer: ComposerState,
    actions: ThreadViewModel,
) {
    if (view.messages.isEmpty() && view.approval == null && view.ask == null) Note(stringResource(R.string.thread_no_messages))
    // A long thread opens on its latest messages; drawing hundreds of them at once is what makes a window stutter.
    var shown by rememberSaveable(view.threadId) { mutableIntStateOf(MESSAGE_PAGE) }
    val earlier = (view.messages.size - shown).coerceAtLeast(0)
    if (earlier > 0) {
        AppButton(pluralStringResource(R.plurals.thread_earlier, earlier, earlier), { shown += MESSAGE_PAGE }, kind = ButtonKind.Quiet)
    }
    view.messages.drop(earlier).forEach { message -> key(message.id) {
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
    } }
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
    view.approval?.let { ApprovalBox(it, composer, actions::respond) }
    view.ask?.let { AskBox(it, composer, actions) }
}

/** What the thread is stopped on, with the two answers it takes. */
@Composable
private fun ApprovalBox(approval: PendingApproval, composer: ComposerState, onRespond: (Boolean) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().plate(RoundedCornerShape(20.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ToneChip(CardTone.Approval)
        if (approval.body.isNotBlank()) Text(approval.body, style = PicoTheme.typography.bodyLargeMultiline, color = BrandColors.White)
        if (!approval.canRespond) {
            Text(stringResource(R.string.thread_cannot_answer), style = PicoTheme.typography.bodyMedium, color = BrandColors.Steel)
            return@Column
        }
        SendProblem(composer)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Spacer(Modifier.weight(1f))
            AppButton(stringResource(R.string.action_deny), { onRespond(false) }, enabled = composer.canAnswer(approval.requestId))
            AppButton(
                stringResource(R.string.action_approve),
                { onRespond(true) },
                kind = ButtonKind.Primary,
                enabled = composer.canAnswer(approval.requestId),
            )
        }
    }
}

/** Every question the thread asked, answered together: pick options, or type where that is allowed. */
@Composable
private fun AskBox(ask: PendingAsk, composer: ComposerState, actions: ThreadViewModel) {
    val draft = composer.draftFor(ask.requestId)
    Column(
        modifier = Modifier.fillMaxWidth().plate(RoundedCornerShape(20.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ToneChip(CardTone.Question)
        if (!ask.canAnswer) {
            ask.questions.forEach { question ->
                Text(question.question.ifBlank { question.header }, style = PicoTheme.typography.bodyLargeMultiline, color = BrandColors.White)
            }
            Text(stringResource(R.string.thread_answer_below), style = PicoTheme.typography.bodyMedium, color = BrandColors.Steel)
            return@Column
        }
        ask.questions.forEach { question ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    question.question.ifBlank { question.header },
                    style = PicoTheme.typography.bodyLargeMultiline,
                    color = BrandColors.White,
                )
                if (question.multiSelect == true && question.options.isNotEmpty()) {
                    Text(stringResource(R.string.thread_pick_many), style = PicoTheme.typography.labelMedium, color = BrandColors.Steel)
                }
                val picked = draft.chosen[question.id].orEmpty()
                question.options.forEach { option ->
                    Option(option, selected = option.answer in picked, enabled = !composer.sending) {
                        actions.choose(question, option.answer)
                    }
                }
                if (question.allowCustomAnswer != false) {
                    Field(
                        label = stringResource(if (question.options.isEmpty()) R.string.thread_your_answer else R.string.thread_or_type),
                        hint = stringResource(R.string.thread_answer_hint),
                        value = draft.typed[question.id].orEmpty(),
                        onChange = { actions.typeAnswer(question, it) },
                        enabled = !composer.sending,
                        options = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    )
                }
            }
        }
        SendProblem(composer)
        Row {
            Spacer(Modifier.weight(1f))
            AppButton(
                stringResource(if (composer.sending) R.string.voice_sending else R.string.thread_send_answer),
                actions::sendAnswers,
                kind = ButtonKind.Primary,
                enabled = composer.canAnswer(ask.requestId) && draft.answers(ask.questions) != null,
            )
        }
    }
}

/** One choice. The picked one turns white, like the main button it stands in for. */
@Composable
private fun Option(option: QuestionOption, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val fill by animateColorAsState(if (selected) BrandColors.White else BrandColors.PlateRaised, label = "option")
    val ink = if (selected) BrandColors.Ink else BrandColors.White
    HoverLift(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        surface = Modifier.background(fill, RoundedCornerShape(16.dp)),
        padding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        enabled = enabled,
        grow = 1.015f,
        contentAlignment = Alignment.CenterStart,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(option.label, style = PicoTheme.typography.titleMedium, color = ink)
            if (option.description.isNotBlank()) {
                Text(option.description, style = PicoTheme.typography.bodyMedium, color = if (selected) BrandColors.Ink else BrandColors.Steel)
            }
        }
    }
}

/** A new message to the thread, spoken or typed. Spoken words land in the field and wait there for Send. */
@Composable
private fun ReplyBox(composer: ComposerState, threadId: String, actions: ThreadViewModel) {
    val voice = composer.voice
    val speaking = voice !is VoiceDraft.Idle
    val speak = rememberSpeak(threadId, actions::speak)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SendProblem(composer)
        if (speak.waiting) {
            Text(stringResource(R.string.voice_allow_mic), style = PicoTheme.typography.bodyMedium, color = BrandColors.Body)
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(
                label = stringResource(
                    when (voice) {
                        VoiceDraft.Starting -> R.string.voice_starting
                        is VoiceDraft.Listening -> R.string.voice_listening
                        VoiceDraft.Transcribing -> R.string.voice_transcribing
                        else -> R.string.thread_reply
                    },
                ),
                hint = stringResource(if (speaking) R.string.voice_hint else R.string.thread_reply_hint),
                value = if (voice is VoiceDraft.Listening) voice.partial else composer.reply,
                onChange = actions::onReply,
                enabled = !composer.sending && !speaking,
                options = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Go),
                modifier = Modifier.weight(1f),
                onGo = actions::sendReply,
            )
            if (speaking) {
                AppButton(stringResource(R.string.voice_cancel), actions::cancelVoice, kind = ButtonKind.Quiet)
                AppButton(
                    stringResource(R.string.voice_done),
                    actions::stopSpeaking,
                    kind = ButtonKind.Primary,
                    enabled = voice is VoiceDraft.Listening,
                )
                return@Row
            }
            if (composer.canSpeak) AppButton(stringResource(R.string.voice_speak), speak.onClick, enabled = !composer.sending)
            AppButton(
                stringResource(if (composer.sending) R.string.voice_sending else R.string.voice_send),
                actions::sendReply,
                kind = ButtonKind.Primary,
                enabled = composer.canSend && composer.reply.isNotBlank(),
            )
        }
    }
}

@Composable
private fun SendProblem(composer: ComposerState) {
    if (composer.reconnecting) {
        Text(stringResource(R.string.reconnecting_wait), style = PicoTheme.typography.bodyMedium, color = BrandColors.Approval)
    } else {
        composer.problem?.let { Text(problemText(it), style = PicoTheme.typography.bodyMedium, color = BrandColors.Failed) }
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
            val lines = remember(change.diff) { change.diff.trimEnd().lines() }
            lines.take(MAX_LINES).forEach { line ->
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
            Cut(lines.size)
        }
    }
}

/** Says how much of a very long text is not drawn. */
@Composable
private fun Cut(lines: Int) {
    val more = lines - MAX_LINES
    if (more > 0) Note(pluralStringResource(R.plurals.thread_more_lines, more, more))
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
            val lines = remember(run.output) { run.output.trimEnd().lines() }
            // A command's outcome is at its end.
            Cut(lines.size)
            lines.takeLast(MAX_LINES).forEach { Code(it, BrandColors.Body) }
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
