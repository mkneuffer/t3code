package com.mkneuffer.neuffxrcode.ui.connection

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.ui.attention.components.AppButton
import com.mkneuffer.neuffxrcode.ui.attention.components.ButtonKind
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.mkneuffer.neuffxrcode.ui.theme.Motion
import com.mkneuffer.neuffxrcode.ui.theme.PillShape
import com.mkneuffer.neuffxrcode.ui.theme.plate
import com.mkneuffer.neuffxrcode.ui.theme.riseIn
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text

/** The welcome's screens, in the order the user walks them. */
enum class WelcomeStep { Intro, Choose, Guide, Connect }

/** First launch: what the app is, then the two ways in. Connecting your own computer leads. */
@Composable
fun WelcomePanel() {
    val viewModel: ConnectionViewModel = viewModel(factory = ConnectionViewModel.Factory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val actions = remember(viewModel) { PairActions(viewModel::onAddressChange, viewModel::onCodeChange, viewModel::paste, viewModel::connect) }
    WelcomeContent(state, actions, viewModel::tryDemo)
}

@Composable
fun WelcomeContent(
    state: ConnectionUiState,
    actions: PairActions,
    onTryDemo: () -> Unit,
) {
    var step by rememberSaveable { mutableStateOf(WelcomeStep.Intro) }
    // A link handed to the app from outside goes straight to the screen that uses it. The guide
    // has its own code field, so a code typed there must not pull the user out of it.
    LaunchedEffect(state.code.isNotEmpty()) { if (state.code.isNotEmpty() && step != WelcomeStep.Guide) step = WelcomeStep.Connect }

    AnimatedContent(
        targetState = step,
        transitionSpec = { Motion.between(initialState.ordinal, targetState.ordinal) },
        label = "welcome-step",
        modifier = Modifier.fillMaxSize(),
    ) { shown ->
        when (shown) {
            WelcomeStep.Intro -> Intro(onNext = { step = WelcomeStep.Choose })
            WelcomeStep.Choose -> Choose(
                liveDemo = state.liveReplies != null,
                onConnect = { step = WelcomeStep.Guide },
                onTryDemo = onTryDemo,
                onBack = { step = WelcomeStep.Intro },
            )
            WelcomeStep.Guide -> ConnectGuide(
                state,
                actions,
                onSkip = { step = WelcomeStep.Connect },
                onBack = { step = WelcomeStep.Choose },
            )
            WelcomeStep.Connect -> Connect(
                state,
                actions,
                onGuide = { step = WelcomeStep.Guide },
                onBack = { step = WelcomeStep.Choose },
            )
        }
    }
}

@Composable
private fun Intro(onNext: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
    ) {
        Image(
            painter = painterResource(R.mipmap.ic_spatial_launcher),
            contentDescription = null,
            modifier = Modifier.riseIn(0).size(112.dp).clip(RoundedCornerShape(28.dp)),
        )
        Text(
            stringResource(R.string.welcome_title),
            style = PicoTheme.typography.titleLarge,
            color = BrandColors.White,
            modifier = Modifier.riseIn(1),
        )
        Text(
            stringResource(R.string.tagline),
            style = PicoTheme.typography.bodyMedium,
            color = BrandColors.Steel,
            modifier = Modifier.riseIn(2),
        )
        Column(
            modifier = Modifier.widthIn(max = 560.dp).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Point(R.string.welcome_point_see, 3)
            Point(R.string.welcome_point_act, 4)
            Point(R.string.welcome_point_hud, 5)
        }
        AppButton(stringResource(R.string.welcome_start), onNext, Modifier.riseIn(6), kind = ButtonKind.Primary)
    }
}

@Composable
private fun Point(text: Int, index: Int) {
    Row(
        modifier = Modifier.riseIn(index).fillMaxWidth().plate(RoundedCornerShape(18.dp)).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(width = 4.dp, height = 22.dp).background(BrandColors.White, PillShape))
        Text(stringResource(text), style = PicoTheme.typography.bodyMedium, color = BrandColors.Body, modifier = Modifier.weight(1f).padding(top = 3.dp))
    }
}

@Composable
private fun Choose(liveDemo: Boolean, onConnect: () -> Unit, onTryDemo: () -> Unit, onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(
            stringResource(R.string.welcome_choose_title),
            style = PicoTheme.typography.titleLarge,
            color = BrandColors.White,
            modifier = Modifier.riseIn(0),
        )

        // The recommended way in is the larger card and holds the screen's one white button.
        Column(
            modifier = Modifier.riseIn(1).fillMaxWidth().plate(RoundedCornerShape(24.dp)).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.welcome_connect_title), style = PicoTheme.typography.titleMedium, color = BrandColors.White)
                Text(
                    stringResource(R.string.welcome_recommended),
                    style = PicoTheme.typography.labelMedium,
                    color = BrandColors.Done,
                    maxLines = 1,
                    modifier = Modifier.background(BrandColors.Done.copy(alpha = 0.14f), PillShape).padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
            Text(stringResource(R.string.welcome_connect_body), style = PicoTheme.typography.bodyMedium, color = BrandColors.Body)
            AppButton(stringResource(R.string.welcome_connect_button), onConnect, kind = ButtonKind.Primary)
        }

        Row(
            modifier = Modifier.riseIn(2).fillMaxWidth().plate(RoundedCornerShape(24.dp)).padding(24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.welcome_demo_title), style = PicoTheme.typography.titleMedium, color = BrandColors.White)
                Text(
                    text = stringResource(R.string.welcome_demo_body) +
                        if (liveDemo) " " + stringResource(R.string.welcome_demo_live) else "",
                    style = PicoTheme.typography.bodyMedium,
                    color = BrandColors.Steel,
                )
            }
            AppButton(stringResource(R.string.welcome_demo_button), onTryDemo)
        }

        Row(Modifier.riseIn(3), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppButton(stringResource(R.string.welcome_back), onBack, kind = ButtonKind.Quiet)
            Text(stringResource(R.string.welcome_later), style = PicoTheme.typography.labelMedium, color = BrandColors.Steel)
        }
    }
}

@Composable
private fun Connect(state: ConnectionUiState, actions: PairActions, onGuide: () -> Unit, onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(R.string.welcome_connect_title),
            style = PicoTheme.typography.titleLarge,
            color = BrandColors.White,
            modifier = Modifier.riseIn(0),
        )
        Column(Modifier.riseIn(1), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Step(1, R.string.welcome_step_start)
            Step(2, R.string.welcome_step_open)
            Step(3, R.string.welcome_step_network)
            Step(4, R.string.welcome_step_link)
            Step(5, R.string.welcome_step_connect)
        }
        Column(Modifier.riseIn(2), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            PairFields(state, actions)
        }
        Text(
            stringResource(R.string.server_privacy),
            style = PicoTheme.typography.labelMedium,
            color = BrandColors.Steel,
            modifier = Modifier.riseIn(3),
        )
        Row(Modifier.riseIn(3), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppButton(stringResource(R.string.welcome_back), onBack, kind = ButtonKind.Quiet, enabled = !state.pairing)
            AppButton(stringResource(R.string.guide_show), onGuide, kind = ButtonKind.Quiet, enabled = !state.pairing)
        }
    }
}

@Composable
private fun Step(number: Int, text: Int) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            number.toString(),
            style = PicoTheme.typography.labelMedium,
            color = BrandColors.White,
            textAlign = TextAlign.Center,
            modifier = Modifier.size(28.dp).background(BrandColors.PlateRaised, PillShape).padding(top = 5.dp),
        )
        Text(stringResource(text), style = PicoTheme.typography.bodyMedium, color = BrandColors.Body, modifier = Modifier.weight(1f).padding(top = 3.dp))
    }
}
