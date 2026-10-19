package com.luizfb.myapplication.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Unidade em que as velocidades são exibidas. Os valores internos são sempre em Mbps. */
enum class SpeedUnit(val storageKey: String) {
    MBPS("mbps"),
    MEGABYTES_PER_SECOND("MBps"),
    KILOBYTES_PER_SECOND("kBps");

    /** Converte um valor em megabits por segundo para esta unidade. */
    fun fromMbps(mbps: Double): Double = when (this) {
        MBPS -> mbps
        MEGABYTES_PER_SECOND -> mbps / 8.0
        KILOBYTES_PER_SECOND -> mbps * 1000.0 / 8.0
    }

    companion object {
        val DEFAULT = MBPS
        fun fromStorage(key: String?): SpeedUnit = entries.firstOrNull { it.storageKey == key } ?: DEFAULT
    }
}

/** Valor máximo do velocímetro, sempre em Mbps (convertido para a unidade escolhida na tela). */
enum class GaugeScale(val maxMbps: Int) {
    S100(100),
    S500(500),
    S1000(1000);

    companion object {
        val DEFAULT = S500
        fun fromStorage(value: Int?): GaugeScale = entries.firstOrNull { it.maxMbps == value } ?: DEFAULT
    }
}

data class UserSettings(
    val speedUnit: SpeedUnit = SpeedUnit.DEFAULT,
    val gaugeScale: GaugeScale = GaugeScale.DEFAULT,
)

/**
 * Configurações de exibição do usuário.
 *
 * O idioma não fica aqui: ele é gerenciado pelo sistema (per-app language),
 * veja [com.luizfb.myapplication.locale.AppLanguageManager].
 */
class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val SPEED_UNIT = stringPreferencesKey("speed_unit")
        val GAUGE_SCALE = intPreferencesKey("gauge_scale_mbps")
    }

    val settings: Flow<UserSettings> = context.murusDataStore.data
        .map { prefs ->
            UserSettings(
                speedUnit = SpeedUnit.fromStorage(prefs[Keys.SPEED_UNIT]),
                gaugeScale = GaugeScale.fromStorage(prefs[Keys.GAUGE_SCALE]),
            )
        }
        .distinctUntilChanged()

    suspend fun setSpeedUnit(unit: SpeedUnit) {
        context.murusDataStore.edit { it[Keys.SPEED_UNIT] = unit.storageKey }
    }

    suspend fun setGaugeScale(scale: GaugeScale) {
        context.murusDataStore.edit { it[Keys.GAUGE_SCALE] = scale.maxMbps }
    }
}
