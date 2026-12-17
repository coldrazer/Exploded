package com.lennie.exploded.data

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsTest {
    @Test
    fun upgradeSeparatesInstallIdentityFromPortableSettings() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val context = object : ContextWrapper(app) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
                app.getSharedPreferences("test_upgrade_$name", mode)
        }
        val prefs = context.getSharedPreferences("exploded", Context.MODE_PRIVATE)
        val identity = context.getSharedPreferences("exploded_install", Context.MODE_PRIVATE)
        try {
            identity.edit { clear() }
            prefs.edit {
                putString("install_token", "old")
                putBoolean("muted", true)
            }
            val settings = Settings(context)
            assertTrue(settings.muted)
            assertEquals("old", settings.token())
            assertNull(prefs.getString("install_token", null))
            assertEquals("old", identity.getString("install_token", null))
            settings.saveToken("new")
            assertEquals("new", Settings(context).token())
            settings.saveToken(null)
            assertNull(Settings(context).token())
        } finally {
            app.deleteSharedPreferences("test_upgrade_exploded")
            app.deleteSharedPreferences("test_upgrade_exploded_install")
        }
    }
}
