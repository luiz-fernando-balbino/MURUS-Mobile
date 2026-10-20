package com.luizfb.myapplication.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luizfb.myapplication.R
import com.luizfb.myapplication.appContainer
import com.luizfb.myapplication.finance.ui.FinanceScreen
import com.luizfb.myapplication.finance.ui.FinanceViewModel
import com.luizfb.myapplication.ui.components.GlassBackground
import com.luizfb.myapplication.ui.components.MurusIcons
import com.luizfb.myapplication.ui.components.SlotIcon
import com.luizfb.myapplication.ui.components.bottomScrim
import com.luizfb.myapplication.ui.components.glass
import com.luizfb.myapplication.ui.connection.ConnectionScreen
import com.luizfb.myapplication.ui.connection.ConnectionViewModel
import com.luizfb.myapplication.ui.connection.ConnectionViewModelFactory
import com.luizfb.myapplication.ui.settings.SettingsScreen
import com.luizfb.myapplication.ui.settings.SettingsViewModel
import com.luizfb.myapplication.ui.settings.SettingsViewModelFactory
import com.luizfb.myapplication.ui.theme.MurusBlack
import com.luizfb.myapplication.ui.theme.MurusBlue
import com.luizfb.myapplication.ui.theme.MurusOnDark
import com.luizfb.myapplication.ui.theme.MurusOnDarkMuted

/** Abas da barra inferior. Para uma nova aba, adicione uma entrada e trate-a em [MurusApp]. */
enum class TopLevelDestination(@param:StringRes val label: Int, @param:DrawableRes val icon: Int?) {
    CONNECTION(R.string.nav_connection, MurusIcons.NavConnection),
    FINANCE(R.string.nav_finance, MurusIcons.NavFinance),
    SETTINGS(R.string.nav_settings, MurusIcons.NavSettings),
}

private val NAV_BAR_HEIGHT = 64.dp
private val NAV_BAR_MARGIN = 12.dp

@Composable
fun MurusApp() {
    val container = LocalContext.current.appContainer
    var destination by rememberSaveable { mutableStateOf(TopLevelDestination.CONNECTION) }

    // ViewModels criados aqui para sobreviver à troca de aba (o teste continua rodando).
    val connectionViewModel: ConnectionViewModel = viewModel(factory = ConnectionViewModelFactory(container))
    val settingsViewModel: SettingsViewModel = viewModel(factory = SettingsViewModelFactory(container))

    val navInset = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val contentPadding = PaddingValues(bottom = navInset + NAV_BAR_HEIGHT + NAV_BAR_MARGIN * 2)

    GlassBackground {
        AnimatedContent(
            targetState = destination,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "destination",
        ) { target ->
            when (target) {
                TopLevelDestination.CONNECTION -> ConnectionScreen(connectionViewModel, contentPadding)
                TopLevelDestination.FINANCE -> {
                    // Criado só ao abrir a aba: o banco financeiro não é aberto sem necessidade.
                    val financeViewModel: FinanceViewModel = viewModel(factory = FinanceViewModel.Factory(container.finance))
                    FinanceScreen(financeViewModel, contentPadding)
                }
                TopLevelDestination.SETTINGS -> SettingsScreen(settingsViewModel, contentPadding)
            }
        }

        // Faixa escura sob a status bar para o conteúdo rolado não competir com o relógio/ícones.
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(MurusBlack.copy(alpha = 0.8f))
        )

        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(contentPadding.calculateBottomPadding())
                .bottomScrim()
        )

        GlassBottomBar(
            current = destination,
            onSelect = { destination = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = NAV_BAR_MARGIN),
        )
    }
}

@Composable
private fun GlassBottomBar(
    current: TopLevelDestination,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .widthIn(max = 420.dp)
            .heightIn(min = NAV_BAR_HEIGHT)
            .glass(shape = CircleShape, strong = true)
            .padding(6.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TopLevelDestination.entries.forEach { item ->
            val selected = item == current
            val textColor by animateColorAsState(if (selected) MurusOnDark else MurusOnDarkMuted, label = "navText")
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = NAV_BAR_HEIGHT - 12.dp)
                    .then(
                        if (selected) Modifier.glass(shape = CircleShape, tint = MurusBlue, strong = true)
                        else Modifier.clip(CircleShape)
                    )
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(item) }),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SlotIcon(item.icon, tint = textColor)
                    Text(
                        text = stringResource(item.label),
                        style = MaterialTheme.typography.labelLarge,
                        color = textColor,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
