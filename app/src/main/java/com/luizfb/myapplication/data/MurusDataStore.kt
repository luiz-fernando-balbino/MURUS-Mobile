package com.luizfb.myapplication.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore

/**
 * Único DataStore de preferências do app MURUS.
 *
 * O DataStore exige uma instância por arquivo em todo o processo, por isso
 * todos os repositórios (servidor, configurações do usuário etc.) usam esta
 * mesma extensão em vez de declarar a sua própria.
 */
internal val Context.murusDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "murus_settings"
)
