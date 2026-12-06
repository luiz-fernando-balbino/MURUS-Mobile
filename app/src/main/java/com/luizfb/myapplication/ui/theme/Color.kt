package com.luizfb.myapplication.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Estilo minimalista executivo: superfícies planas com borda fina e o azul como
// única cor de destaque. Cores de estado só onde há significado.
//
// Há duas paletas (escura e clara). Os tokens abaixo (MurusBlack, MurusOnDark…) são
// propriedades @Composable que devolvem a cor da paleta ativa; por isso só podem ser
// lidos dentro de composição (em lambdas de desenho, leia antes e capture o valor).
// Os NOMES descrevem o papel, não a cor: MurusBlack é o fundo da tela (preto no escuro,
// branco no claro) e MurusOnDark é o texto principal (claro no escuro, quase preto no claro).

/** Conjunto completo de cores de um tema. */
@Immutable
class MurusColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val blue: Color,
    val blueDeep: Color,
    val accentText: Color,
    val ice: Color,
    /** Texto/ícone sobre preenchimento azul sólido (botão primário, seleção). */
    val onBlue: Color,
    val onBackground: Color,
    val onBackgroundMuted: Color,
    val hairline: Color,
    val hairlineStrong: Color,
    val great: Color,
    val good: Color,
    val limited: Color,
    val bad: Color,
    val income: Color,
    val investment: Color,
    val balance: Color,
)

val DarkMurusColors = MurusColors(
    isDark = true,
    background = Color(0xFF000000),
    surface = Color(0xFF0B0D11),
    surfaceVariant = Color(0xFF12151B),
    blue = Color(0xFF2F6BFF),
    blueDeep = Color(0xFF1F4FD1),
    /** Azul mais claro para texto e ícones de destaque sobre o preto (contraste AA). */
    accentText = Color(0xFF5B93FF),
    ice = Color(0xFFDCE6FF),
    onBlue = Color(0xFFFFFFFF),
    onBackground = Color(0xFFF2F4F8),
    onBackgroundMuted = Color(0xFF8A93A6),
    hairline = Color(0xFF1E222A),
    hairlineStrong = Color(0xFF2B313C),
    great = Color(0xFF2FBF71),
    good = Color(0xFF5B93FF),
    limited = Color(0xFFE0A84A),
    bad = Color(0xFFE5555F),
    income = Color(0xFF23955E),
    investment = Color(0xFF4C86FF),
    balance = Color(0xFF3DD68C),
)

/**
 * Paleta clara: fundo branco, painéis cinza muito claros, borda fina e o mesmo azul
 * como único destaque. Textos e estados escurecidos para manter contraste AA (4,5:1+)
 * sobre o fundo e sobre os painéis.
 */
val LightMurusColors = MurusColors(
    isDark = false,
    background = Color(0xFFFFFFFF),
    surface = Color(0xFFF4F6F9),
    surfaceVariant = Color(0xFFEAEEF4),
    blue = Color(0xFF2F6BFF),
    blueDeep = Color(0xFF1F4FD1),
    accentText = Color(0xFF1F4FD1),
    ice = Color(0xFF14264D),
    onBlue = Color(0xFFFFFFFF),
    onBackground = Color(0xFF0B0D11),
    onBackgroundMuted = Color(0xFF515B70),
    hairline = Color(0xFFDDE2EA),
    hairlineStrong = Color(0xFFC3CAD6),
    great = Color(0xFF17794A),
    good = Color(0xFF1F4FD1),
    limited = Color(0xFF8F5E00),
    bad = Color(0xFFC22D3A),
    income = Color(0xFF17794A),
    investment = Color(0xFF1F4FD1),
    balance = Color(0xFF0F6B40),
)

val LocalMurusColors = staticCompositionLocalOf { DarkMurusColors }

// Fundo, superfícies e bordas
val MurusBlack: Color @Composable @ReadOnlyComposable get() = LocalMurusColors.current.background
val MurusNight: Color @Composable @ReadOnlyComposable get() = LocalMurusColors.current.surface
val MurusNavy: Color @Composable @ReadOnlyComposable get() = LocalMurusColors.current.surfaceVariant
val SurfaceColor: Color @Composable @ReadOnlyComposable get() = LocalMurusColors.current.surface
val Hairline: Color @Composable @ReadOnlyComposable get() = LocalMurusColors.current.hairline
val HairlineStrong: Color @Composable @ReadOnlyComposable get() = LocalMurusColors.current.hairlineStrong

// Azul de destaque
val MurusBlue: Color @Composable @ReadOnlyComposable get() = LocalMurusColors.current.blue
val MurusBlueDeep: Color @Composable @ReadOnlyComposable get() = LocalMurusColors.current.blueDeep
/** Azul para texto e ícones de destaque sobre o fundo (contraste AA nos dois temas). */
val MurusCyan: Color @Composable @ReadOnlyComposable get() = LocalMurusColors.current.accentText
val MurusIce: Color @Composable @ReadOnlyComposable get() = LocalMurusColors.current.ice
/** Texto e ícone sobre preenchimento azul sólido. Branco nos dois temas. */
val MurusOnBlue: Color @Composable @ReadOnlyComposable get() = LocalMurusColors.current.onBlue

// Texto
val MurusOnDark: Color @Composable @ReadOnlyComposable get() = LocalMurusColors.current.onBackground
val MurusOnDarkMuted: Color @Composable @ReadOnlyComposable get() = LocalMurusColors.current.onBackgroundMuted

// Estados
val StatusGreat: Color @Composable @ReadOnlyComposable get() = LocalMurusColors.current.great
val StatusGood: Color @Composable @ReadOnlyComposable get() = LocalMurusColors.current.good
val StatusLimited: Color @Composable @ReadOnlyComposable get() = LocalMurusColors.current.limited
val StatusBad: Color @Composable @ReadOnlyComposable get() = LocalMurusColors.current.bad

// Finanças
/** Renda: verde escuro. */
val FinanceIncome: Color @Composable @ReadOnlyComposable get() = LocalMurusColors.current.income
/** Investido: azul. */
val FinanceInvestment: Color @Composable @ReadOnlyComposable get() = LocalMurusColors.current.investment
/** Renda final: verde. */
val FinanceBalance: Color @Composable @ReadOnlyComposable get() = LocalMurusColors.current.balance
