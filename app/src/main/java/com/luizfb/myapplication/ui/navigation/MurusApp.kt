package com.luizfb.myapplication.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luizfb.myapplication.BuildConfig
import com.luizfb.myapplication.R
import com.luizfb.myapplication.appContainer
import com.luizfb.myapplication.finance.ui.FinanceScreen
import com.luizfb.myapplication.finance.ui.FinanceViewModel
import com.luizfb.myapplication.gallery.GalleryScreen
import com.luizfb.myapplication.gallery.GalleryViewModel
import com.luizfb.myapplication.ui.components.AppBackground
import com.luizfb.myapplication.ui.components.MurusIcons
import com.luizfb.myapplication.ui.components.SlotIcon
import com.luizfb.myapplication.ui.connection.ConnectionScreen
import com.luizfb.myapplication.ui.connection.ConnectionViewModel
import com.luizfb.myapplication.ui.connection.ConnectionViewModelFactory
import com.luizfb.myapplication.ui.settings.SettingsScreen
import com.luizfb.myapplication.ui.settings.SettingsViewModel
import com.luizfb.myapplication.ui.settings.SettingsViewModelFactory
import com.luizfb.myapplication.ui.theme.Hairline
import com.luizfb.myapplication.ui.theme.MurusBlack
import com.luizfb.myapplication.ui.theme.MurusBlue
import com.luizfb.myapplication.ui.theme.MurusOnDark
import com.luizfb.myapplication.ui.theme.MurusOnDarkMuted

/** Abas da barra inferior. Para uma nova aba, adicione uma entrada e trate-a em [MurusApp]. */
enum class TopLevelDestination(@param:StringRes val label: Int, @param:DrawableRes val icon: Int?) {
    CONNECTION(R.string.nav_connection, MurusIcons.NavConnection),
    GALLERY(R.string.nav_gallery, MurusIcons.NavGallery),
    FINANCE(R.string.nav_finance, MurusIcons.NavFinance),
    SETTINGS(R.string.nav_settings, MurusIcons.NavSettings),
}

private val NAV_BAR_HEIGHT = 60.dp

@Composable
fun MurusApp() {
    val container = LocalContext.current.appContainer
    var destination by rememberSaveable { mutableStateOf(TopLevelDestination.CONNECTION) }

    // ViewModels criados aqui para sobreviver à troca de aba (o teste continua rodando).
    val connectionViewModel: ConnectionViewModel = viewModel(factory = ConnectionViewModelFactory(container))
    val settingsViewModel: SettingsViewModel = viewModel(factory = SettingsViewModelFactory(container))
    // A galeria mantém as mídias já carregadas ao trocar de aba.
    val galleryViewModel: GalleryViewModel = viewModel(factory = GalleryViewModel.Factory(container))

    val navInset = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val contentPadding = PaddingValues(bottom = navInset + NAV_BAR_HEIGHT)

    AppBackground {
        AnimatedContent(
            targetState = destination,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "destination",
        ) { target ->
            when (target) {
                TopLevelDestination.CONNECTION -> ConnectionScreen(connectionViewModel, contentPadding)
                TopLevelDestination.GALLERY -> GalleryScreen(
                    viewModel = galleryViewModel,
                    imageLoader = container.imageLoader,
                    contentPadding = contentPadding,
                    onOpenSettings = { destination = TopLevelDestination.SETTINGS },
                )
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
                .background(MurusBlack)
        )

        // Versão do app, discreta no canto inferior esquerdo, logo acima da barra.
        Text(
            text = stringResource(R.string.app_version_label, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.labelSmall,
            color = MurusOnDarkMuted.copy(alpha = 0.45f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = navInset + NAV_BAR_HEIGHT + 4.dp),
        )

        BottomBar(
            current = destination,
            onSelect = { destination = it },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/** Barra inferior plana, encaixada na base da tela, com indicador azul na aba ativa. */
@Composable
private fun BottomBar(
    current: TopLevelDestination,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MurusBlack)
            .navigationBarsPadding(),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Hairline)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(NAV_BAR_HEIGHT - 1.dp)
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopLevelDestination.entries.forEach { item ->
                val selected = item == current
                val textColor by animateColorAsState(if (selected) MurusOnDark else MurusOnDarkMuted, label = "navText")
                val indicator by animateColorAsState(if (selected) MurusBlue else Color.Transparent, label = "navIndicator")
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(item) }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .width(32.dp)
                            .height(2.dp)
                            .background(indicator)
                    )
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SlotIcon(item.icon, tint = textColor)
                        Text(
                            text = stringResource(item.label),
                            // labelMedium: com 4 abas, "Configurações" precisa caber em ~1/4 da tela.
                            style = MaterialTheme.typography.labelMedium,
                            color = textColor,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}
