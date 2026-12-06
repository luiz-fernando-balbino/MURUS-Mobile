package com.luizfb.myapplication.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.tooling.preview.Preview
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
import com.luizfb.myapplication.ui.theme.HairlineStrong
import com.luizfb.myapplication.ui.theme.MurusBlue
import com.luizfb.myapplication.ui.theme.MurusOnBlue
import com.luizfb.myapplication.ui.theme.MurusOnDark
import com.luizfb.myapplication.ui.theme.MurusOnDarkMuted
import com.luizfb.myapplication.ui.theme.MurusTheme
import com.luizfb.myapplication.ui.theme.SurfaceColor

/**
 * Abas da barra flutuante, na ordem em que aparecem. Para uma nova aba, adicione uma
 * entrada e trate-a em [MurusApp]. As Configurações NÃO são uma aba: abrem pela
 * engrenagem da barra superior.
 */
enum class TopLevelDestination(@param:StringRes val label: Int, @param:DrawableRes val icon: Int?) {
    GALLERY(R.string.nav_gallery, MurusIcons.NavGallery),
    FINANCE(R.string.nav_finance, MurusIcons.NavFinance),
    /** Conexão: o teste de velocidade da rede. */
    CONNECTION(R.string.nav_connection, MurusIcons.NavConnection),
}

/** Altura da pílula (item 48 dp + 6 dp de respiro em cima e embaixo). */
private val NAV_BAR_HEIGHT = 60.dp
/** Distância entre a pílula e a borda inferior (acima da barra de gestos). */
private val NAV_BAR_MARGIN = 12.dp
/** Folga extra para o conteúdo não encostar na pílula. */
private val NAV_CONTENT_GAP = 8.dp
private val TOP_BAR_HEIGHT = 48.dp

@Composable
fun MurusApp() {
    val container = LocalContext.current.appContainer
    var destination by rememberSaveable { mutableStateOf(TopLevelDestination.GALLERY) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    // ViewModels criados aqui para sobreviver à troca de aba (o teste continua rodando).
    val connectionViewModel: ConnectionViewModel = viewModel(factory = ConnectionViewModelFactory(container))
    val settingsViewModel: SettingsViewModel = viewModel(factory = SettingsViewModelFactory(container))
    // A galeria mantém as mídias já carregadas ao trocar de aba.
    val galleryViewModel: GalleryViewModel = viewModel(factory = GalleryViewModel.Factory(container))

    BackHandler(enabled = showSettings) { showSettings = false }

    val navInset = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    // Com a barra flutuante visível o conteúdo reserva o espaço dela; nas Configurações não há barra.
    val contentPadding = PaddingValues(
        bottom = if (showSettings) navInset else navInset + NAV_BAR_MARGIN + NAV_BAR_HEIGHT + NAV_CONTENT_GAP,
    )

    AppBackground {
        Column(Modifier.fillMaxSize()) {
            TopBar(
                showSettings = showSettings,
                onOpenSettings = { showSettings = true },
                onBack = { showSettings = false },
            )
            // A barra superior já cobre a status bar: as telas não precisam somá-la de novo.
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .consumeWindowInsets(WindowInsets.statusBars)
            ) {
                AnimatedContent(
                    targetState = if (showSettings) null else destination,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "destination",
                ) { target ->
                    when (target) {
                        null -> SettingsScreen(settingsViewModel, contentPadding)
                        TopLevelDestination.CONNECTION -> ConnectionScreen(connectionViewModel, contentPadding)
                        TopLevelDestination.GALLERY -> GalleryScreen(
                            viewModel = galleryViewModel,
                            imageLoader = container.imageLoader,
                            contentPadding = contentPadding,
                            onOpenSettings = { showSettings = true },
                        )
                        TopLevelDestination.FINANCE -> {
                            // Criado só ao abrir a aba: o banco financeiro não é aberto sem necessidade.
                            val financeViewModel: FinanceViewModel = viewModel(factory = FinanceViewModel.Factory(container.finance))
                            FinanceScreen(financeViewModel, contentPadding)
                        }
                    }
                }
            }
        }

        if (!showSettings) {
            FloatingNavBar(
                current = destination,
                onSelect = { destination = it },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/** Barra superior: marca à esquerda e engrenagem das Configurações à direita (ou voltar, dentro delas). */
@Composable
private fun TopBar(showSettings: Boolean, onOpenSettings: () -> Unit, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .heightIn(min = TOP_BAR_HEIGHT)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (showSettings) {
            IconButton(onClick = onBack) {
                SlotIcon(
                    MurusIcons.NavBack,
                    tint = MurusOnDark,
                    contentDescription = stringResource(R.string.nav_back),
                )
            }
        } else {
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    color = MurusOnDark,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = stringResource(R.string.app_version_label, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.labelSmall,
                    color = MurusOnDarkMuted,
                )
            }
            IconButton(onClick = onOpenSettings) {
                SlotIcon(
                    MurusIcons.NavSettings,
                    tint = MurusOnDark,
                    contentDescription = stringResource(R.string.nav_settings),
                )
            }
        }
    }
}

/**
 * Barra de navegação flutuante em pílula, inspirada na do Google Fotos: só a aba
 * selecionada mostra o rótulo, dentro de um destaque azul; as demais mostram só o ícone.
 * Superfície plana com borda fina, sem sombra.
 */
@Composable
private fun FloatingNavBar(
    current: TopLevelDestination,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = NAV_BAR_MARGIN),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .clip(CircleShape)
                .background(SurfaceColor)
                .border(1.dp, HairlineStrong, CircleShape)
                .padding(6.dp)
                .animateContentSize()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopLevelDestination.entries.forEach { item ->
                NavItem(item = item, selected = item == current, onClick = { onSelect(item) })
            }
        }
    }
}

@Composable
private fun NavItem(item: TopLevelDestination, selected: Boolean, onClick: () -> Unit) {
    val container by animateColorAsState(if (selected) MurusBlue else SurfaceColor, label = "navContainer")
    val content = if (selected) MurusOnBlue else MurusOnDarkMuted
    val label = stringResource(item.label)
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .clip(CircleShape)
            .background(container)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = if (selected) 16.dp else 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Só o ícone nas abas não selecionadas: o rótulo vai na descrição para leitores de tela.
        SlotIcon(item.icon, tint = content, size = 24.dp, contentDescription = if (selected) null else label)
        if (selected) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = content,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 360, heightDp = 120)
@Composable
private fun FloatingNavBarPreview() {
    MurusTheme {
        AppBackground {
            FloatingNavBar(current = TopLevelDestination.FINANCE, onSelect = {}, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFFFFFFF, widthDp = 360, heightDp = 120)
@Composable
private fun FloatingNavBarLightPreview() {
    MurusTheme(darkTheme = false) {
        AppBackground {
            FloatingNavBar(current = TopLevelDestination.GALLERY, onSelect = {}, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
}
