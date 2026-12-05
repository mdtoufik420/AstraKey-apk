package com.example

import android.content.Context
import android.view.MotionEvent
import androidx.test.core.app.ApplicationProvider
import com.example.ime.AstraKeyboardView
import com.example.prefs.AstraRgbTheme
import com.example.prefs.KeyboardLanguageMode
import com.example.prefs.KeyboardPrefs
import com.example.prefs.KeyboardSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches AstraKey`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("AstraKey", appName)
    }

    @Test
    fun `keyboard prefs persist and reset accurately`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val custom = KeyboardSettings(
            rgbTheme = AstraRgbTheme.SOLAR_SUPERNOVA,
            languageMode = KeyboardLanguageMode.BANGLA_AVRO,
            glowRadiusScale = 1.75f,
            animationSpeedScale = 1.9f,
            keyHeightScale = 1.15f,
            soundVolume = 0.4f,
            vibrationStrength = 0.9f,
            showKeyPopups = false,
        )
        KeyboardPrefs.save(context, custom)
        val loaded = KeyboardPrefs.load(context)
        assertEquals(custom, loaded)

        val reset = KeyboardPrefs.reset(context)
        assertEquals(AstraRgbTheme.COSMIC_NEBULA, reset.rgbTheme)
        assertEquals(KeyboardLanguageMode.ENGLISH_QWERTY, reset.languageMode)
        assertTrue(reset.showKeyPopups)
    }

    @Test
    fun `astra keyboard view measures and processes touch events`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val view = AstraKeyboardView(context).apply {
            isInlinePreview = true
            measure(
                android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(800, android.view.View.MeasureSpec.AT_MOST),
            )
            layout(0, 0, measuredWidth, measuredHeight)
        }
        assertTrue(view.measuredWidth == 1080)
        assertTrue(view.measuredHeight > 0)

        val down = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, 540f, 300f, 0)
        val up = MotionEvent.obtain(0L, 40L, MotionEvent.ACTION_UP, 540f, 300f, 0)
        assertTrue(view.onTouchEvent(down))
        assertTrue(view.onTouchEvent(up))
        down.recycle()
        up.recycle()
    }
}
