package com.luizfb.myapplication.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeModeTest {

    @Test
    fun padraoSegueOSistema() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.DEFAULT)
        assertEquals(ThemeMode.SYSTEM, UserSettings().themeMode)
    }

    @Test
    fun valorAusenteOuDesconhecidoCaiNoPadrao() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorage(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorage("roxo"))
    }

    @Test
    fun armazenamentoFazIdaEVolta() {
        ThemeMode.entries.forEach { assertEquals(it, ThemeMode.fromStorage(it.storageKey)) }
    }

    @Test
    fun resolveEscuroConformeOModo() {
        assertTrue(ThemeMode.SYSTEM.isDark(systemDark = true))
        assertFalse(ThemeMode.SYSTEM.isDark(systemDark = false))
        assertFalse(ThemeMode.LIGHT.isDark(systemDark = true))
        assertTrue(ThemeMode.DARK.isDark(systemDark = false))
    }
}
