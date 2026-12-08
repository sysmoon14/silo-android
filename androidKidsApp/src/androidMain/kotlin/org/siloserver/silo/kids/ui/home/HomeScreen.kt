package org.siloserver.silo.kids.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.ui.components.KidsLogo
import org.siloserver.silo.kids.ui.components.KidsOverlay
import org.siloserver.silo.kids.ui.components.KidsPrimaryButton
import org.siloserver.silo.kids.ui.components.KidsQuietButton
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType

@Composable
fun HomeScreen(viewModel: HomeViewModel, onSignedOut: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.signedOut) {
        if (state.signedOut) onSignedOut()
    }
    HomeContent(state = state, onSignOut = viewModel::onSignOut)
}

@Composable
fun HomeContent(state: HomeUiState, onSignOut: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().systemBarsPadding().padding(48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            KidsLogo()
            Spacer(Modifier.height(40.dp))
            Text(
                text = state.childName?.let { stringResource(R.string.home_hello, it) }
                    ?: stringResource(R.string.home_hello_plain),
                style = KidsType.Title,
                color = KidsColors.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.home_coming),
                style = KidsType.Body,
                color = KidsColors.Soft,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(40.dp))
            KidsQuietButton(stringResource(R.string.home_start_again), { confirming = true })
        }
        if (confirming) {
            KidsOverlay(onDismiss = { confirming = false }) {
                Text(
                    stringResource(R.string.home_start_again_confirm_title),
                    style = KidsType.Heading,
                    color = KidsColors.White,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    stringResource(R.string.home_start_again_confirm_body),
                    style = KidsType.Body,
                    color = KidsColors.Soft,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(28.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    KidsQuietButton(stringResource(R.string.pin_cancel), { confirming = false })
                    KidsPrimaryButton(
                        stringResource(R.string.home_start_again_confirm),
                        onSignOut,
                        busy = state.signingOut,
                    )
                }
            }
        }
    }
}
