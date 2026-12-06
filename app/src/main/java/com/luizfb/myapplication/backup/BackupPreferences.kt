package com.luizfb.myapplication.backup

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * DataStore próprio do backup, fora de `backup_rules.xml` e `data_extraction_rules.xml`:
 * a marca d'água usa IDs do MediaStore deste celular e não vale em outro aparelho
 * (restauração de backup do Android), onde o backup deve começar desligado.
 */
private val Context.backupDataStore: DataStore<Preferences> by preferencesDataStore(name = "murus_backup")

/** Configurações e estado do backup automático. */
class BackupPreferences(private val context: Context) : WatermarkStore {

    private object Keys {
        val ENABLED = booleanPreferencesKey("backup_enabled")
        val WIFI_ONLY = booleanPreferencesKey("backup_wifi_only")
        val INCLUDE_EXISTING = booleanPreferencesKey("backup_include_existing")
        val WATERMARK_DATE = longPreferencesKey("backup_wm_date")
        val WATERMARK_ID = longPreferencesKey("backup_wm_id")
        val LAST_RUN = longPreferencesKey("backup_last_run")
        val LAST_UPLOADED = intPreferencesKey("backup_last_uploaded")
        val LAST_ISSUE = stringPreferencesKey("backup_last_issue")
    }

    val settings: Flow<BackupSettings> = context.backupDataStore.data.map { it.toSettings() }

    suspend fun current(): BackupSettings = settings.first()

    /**
     * Liga ou desliga o backup. Na primeira vez cria a marca d'água inicial;
     * nas seguintes continua de onde parou, então o que foi tirado enquanto
     * estava desligado também entra.
     */
    suspend fun setEnabled(enabled: Boolean, nowSeconds: Long = System.currentTimeMillis() / 1000) {
        context.backupDataStore.edit { prefs ->
            prefs[Keys.ENABLED] = enabled
            if (enabled) {
                if (prefs[Keys.WATERMARK_DATE] == null) {
                    val initial = Watermark.initial(prefs[Keys.INCLUDE_EXISTING] ?: false, nowSeconds)
                    prefs[Keys.WATERMARK_DATE] = initial.dateAdded
                    prefs[Keys.WATERMARK_ID] = initial.id
                }
                prefs.remove(Keys.LAST_ISSUE)
            }
        }
    }

    suspend fun setWifiOnly(value: Boolean) {
        context.backupDataStore.edit { it[Keys.WIFI_ONLY] = value }
    }

    suspend fun setIncludeExisting(value: Boolean) {
        context.backupDataStore.edit { it[Keys.INCLUDE_EXISTING] = value }
    }

    /** Registra o resultado de uma execução; [issue] `null` = terminou sem problemas. */
    suspend fun recordRun(atMillis: Long, uploaded: Int, issue: BackupIssue?) {
        context.backupDataStore.edit { prefs ->
            prefs[Keys.LAST_RUN] = atMillis
            prefs[Keys.LAST_UPLOADED] = uploaded
            if (issue == null) prefs.remove(Keys.LAST_ISSUE) else prefs[Keys.LAST_ISSUE] = issue.name
        }
    }

    override suspend fun watermark(): Watermark {
        val prefs = context.backupDataStore.data.first()
        return Watermark(prefs[Keys.WATERMARK_DATE] ?: 0L, prefs[Keys.WATERMARK_ID] ?: 0L)
    }

    override suspend fun saveWatermark(watermark: Watermark) {
        context.backupDataStore.edit {
            it[Keys.WATERMARK_DATE] = watermark.dateAdded
            it[Keys.WATERMARK_ID] = watermark.id
        }
    }

    private fun Preferences.toSettings() = BackupSettings(
        enabled = this[Keys.ENABLED] ?: false,
        wifiOnly = this[Keys.WIFI_ONLY] ?: true,
        includeExisting = this[Keys.INCLUDE_EXISTING] ?: false,
        started = this[Keys.WATERMARK_DATE] != null,
        lastRunAt = this[Keys.LAST_RUN] ?: 0L,
        lastUploaded = this[Keys.LAST_UPLOADED] ?: 0,
        lastIssue = this[Keys.LAST_ISSUE]?.let { name -> BackupIssue.entries.firstOrNull { it.name == name } },
    )
}
