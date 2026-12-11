package com.euforia.jine

import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.euforia.jine.core.assets.JineAssets
import com.euforia.jine.core.settings.PhoneSettingsViewModel
import com.euforia.jine.ui.components.JINE_CLOSE_TAG
import com.euforia.jine.ui.components.PIXEL_BUTTON_FOCUS_PERIOD
import com.euforia.jine.ui.components.PixelButton
import com.euforia.jine.ui.components.PixelButtonInsets
import com.euforia.jine.ui.components.PixelCheckbox
import com.euforia.jine.ui.components.PixelRadioButton
import com.euforia.jine.ui.components.PixelSlider
import com.euforia.jine.ui.components.PixelWindow
import com.euforia.jine.ui.components.PixelWindowHeader
import com.euforia.jine.ui.screens.ChatViewModel
import com.euforia.jine.ui.screens.PHONE_HOME_TAG
import com.euforia.jine.ui.screens.PHONE_JINE_ICON_TAG
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PixelComponentsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation get() = instrumentation.uiAutomation
    private val density get() = instrumentation.targetContext.resources.displayMetrics.density

    @Before
    fun enableViewIds() {
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
        }
    }

    @Test
    fun originalTexturesHaveRoomForTheMeasuredReliefAndTheRepeatingFocusEdge() {
        val buttons = listOf(
            JineAssets.Ui.BUTTON_NORMAL, JineAssets.Ui.BUTTON_DISABLED,
            JineAssets.Ui.BUTTON_HOVERED, JineAssets.Ui.BUTTON_PRESSED
        )
        val assets = instrumentation.targetContext.assets
        val sizes = buttons.associateWith { 200 to 40 } + mapOf(
            JineAssets.Ui.SLIDER_THUMB to (40 to 38),
            JineAssets.Ui.SETTINGS_ICON to (64 to 64),
            JineAssets.Ui.SIMULATOR_ICON to (51 to 51),
            JineAssets.Ui.BUTTON_CLOSE to (20 to 20),
            "textures/ui/gear.png" to (40 to 40),
            JineAssets.Ui.ONE_PIXEL to (1 to 1)
        )
        for ((path, size) in sizes) {
            val bitmap = assets.open(path).use { BitmapFactory.decodeStream(it) }
            try {
                assertEquals(path, size.first, bitmap.width)
                assertEquals(path, size.second, bitmap.height)
                if (path in buttons) {
                    val slices = PixelButtonInsets
                    assertTrue(slices.left >= 2 && slices.right >= 2 && slices.top >= 2 && slices.bottom >= 2)
                    assertTrue(bitmap.width - slices.left - slices.right >= PIXEL_BUTTON_FOCUS_PERIOD)
                    assertTrue(bitmap.height - slices.top - slices.bottom >= PIXEL_BUTTON_FOCUS_PERIOD)
                    if (path == JineAssets.Ui.BUTTON_HOVERED) {
                        val start = slices.left
                        val edgeY = slices.top - 2
                        val edge = (start until start + 8).map { Color.red(bitmap.getPixel(it, edgeY)) < 128 }
                        assertEquals(listOf(false, false, true, true), edge.take(4))
                        assertEquals(edge.take(4), edge.drop(4))
                    }
                }
            } finally {
                bitmap.recycle()
            }
        }
    }

    @Test
    fun buttonDrawsItsOriginalStatesAndIgnoresCancellationAndDisabledInput() {
        var clicks = 0
        withFixture({
            Column {
                PixelButton("Short", { clicks++ }, Modifier.width(132.dp).testTag("enabled"))
                PixelButton("Disabled", { clicks++ }, Modifier.width(132.dp).testTag("disabled"), enabled = false)
            }
        }) { scenario ->
            val enabled = node("enabled").bounds()
            val disabled = node("disabled").bounds()
            assertTrue(enabled.height() >= px(48))
            assertFalse(node("disabled").isEnabled)
            assertButtonTop(enabled, Color.rgb(253, 242, 254))
            assertButtonTop(disabled, Color.rgb(226, 216, 240))

            val start = SystemClock.uptimeMillis()
            pointer(start, MotionEvent.ACTION_DOWN, enabled.centerX(), enabled.centerY())
            assertButtonTop(enabled, Color.rgb(129, 92, 221))
            scenario.onActivity { assertEquals(0, clicks) }
            pointer(start, MotionEvent.ACTION_CANCEL, enabled.centerX(), enabled.centerY())
            assertButtonTop(enabled, Color.rgb(253, 242, 254))
            tap(disabled)
            tap(enabled)
            scenario.onActivity { assertEquals(1, clicks) }
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB)
            awaitNode("button focused by Tab") { it.viewIdResourceName == "enabled" && it.isFocused }
            await("focused button with a repeated dotted edge") {
                withImage { image ->
                    val top = enabled.top + px(4)
                    (top + px(2) until top + px(5)).any { y ->
                        val pixels = (enabled.left + px(8) until enabled.right - px(8)).map { x ->
                            Color.red(image.getPixel(x, y)) < 128
                        }
                        pixels.zipWithNext().count { (a, b) -> a != b } >= 20
                    }
                }
            }
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER)
            scenario.onActivity { assertEquals(2, clicks) }
        }
    }

    @Test
    fun sliderSupportsCallerUpdatesTouchAndAccessibilityAtNarrowWidth() {
        val value = mutableFloatStateOf(0f)
        val emitted = mutableListOf<Float>()
        var finishes = 0
        withFixture({
            Column {
                Box(Modifier.width(112.dp).testTag("slider-frame")) {
                    PixelSlider(value.floatValue, { value.floatValue = it; emitted.add(it) },
                        Modifier.testTag("slider"), onValueChangeFinished = { finishes++ })
                }
                PixelSlider(0.4f, { emitted.add(it) }, Modifier.width(112.dp).testTag("blocked"), enabled = false)
            }
        }) { scenario ->
            expectProgress("slider", 0f)
            assertFullSizeThumbAtEndpoint(node("slider-frame").bounds(), atStart = true)
            scenario.onActivity { value.floatValue = 0.6f }
            expectProgress("slider", 0.6f)
            scenario.onActivity { value.floatValue = 1f }
            expectProgress("slider", 1f)
            assertFullSizeThumbAtEndpoint(node("slider-frame").bounds(), atStart = false)
            scenario.onActivity { value.floatValue = Float.NaN }
            expectProgress("slider", 0f)
            assertTrue(node("slider").performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id,
                Bundle().apply { putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, 0.75f) }))
            expectProgress("slider", 0.75f)

            assertTrue(node("slider").bounds().height() >= px(48))
            val slider = node("slider-frame").bounds()
            tap(Rect(slider.left + 1, slider.top, slider.left + 3, slider.bottom))
            expectProgress("slider", 0f)
            val start = SystemClock.uptimeMillis()
            pointer(start, MotionEvent.ACTION_DOWN, slider.left + px(10), slider.centerY())
            pointer(start, MotionEvent.ACTION_MOVE, slider.centerX(), slider.centerY())
            pointer(start, MotionEvent.ACTION_MOVE, slider.right - 1, slider.centerY())
            pointer(start, MotionEvent.ACTION_UP, slider.right - 1, slider.centerY())
            expectProgress("slider", 1f)

            val disabled = node("blocked")
            assertFalse(disabled.isEnabled)
            assertFalse(disabled.actionList.any { it == AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS })
            var callbackCount = 0
            scenario.onActivity { callbackCount = emitted.size }
            tap(disabled.bounds())
            expectProgress("blocked", 0.4f)
            scenario.onActivity {
                assertEquals(callbackCount, emitted.size)
                assertEquals(3, finishes)
                assertTrue(emitted.all { it.isFinite() && it in 0f..1f })
            }
        }
    }

    @Test
    fun checkboxAndRadioKeepDistinctStateSemanticsAndStableLabelPositions() {
        val first = mutableStateOf(false)
        val second = mutableStateOf(true)
        val selected = mutableStateOf(false)
        var switches = 0
        withFixture({
            Column {
                PixelCheckbox(first.value, { first.value = it; switches++ }, "First", Modifier.testTag("first"))
                PixelCheckbox(second.value, { second.value = it; switches++ }, "Second", Modifier.testTag("second"))
                PixelCheckbox(true, { switches++ }, "Disabled check", Modifier.testTag("disabled-check"), enabled = false)
                Column(Modifier.selectableGroup()) {
                    PixelRadioButton(!selected.value, { selected.value = false; switches++ }, "Español", Modifier.testTag("es"))
                    PixelRadioButton(selected.value, { selected.value = true; switches++ }, "English", Modifier.testTag("en"))
                    PixelRadioButton(false, { switches++ }, "Disabled radio", Modifier.testTag("disabled-radio"), enabled = false)
                }
            }
        }) { scenario ->
            val initial = node("first")
            assertTrue(initial.isCheckable)
            assertFalse(initial.isChecked)
            assertChecked("second", true)
            val label = awaitNode { it.text?.toString() == "First" }.bounds()
            tap(label)
            assertChecked("first", true)
            assertChecked("second", true)
            assertEquals(label, awaitNode { it.text?.toString() == "First" }.bounds())
            val secondBounds = node("second").bounds()
            tap(Rect(secondBounds.left, secondBounds.top, secondBounds.left + px(24), secondBounds.bottom))
            assertChecked("second", false)
            tap(node("disabled-check").bounds())
            assertChecked("disabled-check", true)
            assertFalse(node("disabled-check").isEnabled)

            assertChecked("es", true)
            assertChecked("en", false)
            val english = node("en").bounds()
            tap(english)
            assertChecked("en", true)
            assertChecked("es", false)
            tap(english)
            tap(node("disabled-radio").bounds())
            assertFalse(node("disabled-radio").isEnabled)
            assertChecked("en", true)
            scenario.onActivity {
                assertEquals(3, switches)
                first.value = false
            }
            assertChecked("first", false)
        }
    }

    @Test
    fun longWindowTitleLeavesRoomForTheCloseArtworkAndItsSingleTouchTarget() {
        val title = "A long window title that must fit beside the original close artwork"
        val interactive = mutableStateOf(true)
        var closes = 0
        withFixture({
            PixelWindow(
                header = {
                    PixelWindowHeader(title, iconPath = null, closeImageDescription = if (interactive.value) null else "Artwork")
                },
                modifier = Modifier.width(220.dp),
                onClose = if (interactive.value) ({ closes++ }) else null,
                closeDescription = "Close sample",
                closeTag = "sample-close"
            ) {
                Box(Modifier.fillMaxSize().testTag("sample-content"))
            }
        }) { scenario ->
            val close = node("sample-close")
            val hitBox = close.bounds()
            assertEquals(px(48), hitBox.width())
            assertEquals(px(48), hitBox.height())
            assertEquals("Close sample", close.contentDescription.toString())
            assertTrue(hitBox.bottom <= node("sample-content").bounds().top)
            click(close)
            scenario.onActivity {
                assertEquals(1, closes)
                interactive.value = false
            }
            val image = awaitNode { it.contentDescription?.toString() == "Artwork" }
            assertFalse(image.isClickable)
            assertEquals(px(20), image.bounds().width())
            assertEquals(px(20), image.bounds().height())
            assertTrue(awaitNode { it.text?.toString() == title }.bounds().right <= image.bounds().left)
        }
    }

    @Test
    fun debugGalleryReturnsByCloseAndBackAndKeepsTheRealChatUntouched() {
        TestPhoneSettings().use { fixture ->
            assertGalleryIsolation(fixture)
            assertTrue(fixture.writes.isEmpty())
        }
    }

    private fun assertGalleryIsolation(fixture: TestPhoneSettings) {
        TestChatHistory().use { history ->
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                lateinit var chat: ChatViewModel
                lateinit var settings: PhoneSettingsViewModel
                scenario.onActivity {
                    val factory = viewModelFactory {
                        initializer { ChatViewModel(history = history.repository()) }
                    }
                    chat = ViewModelProvider(it, factory)[ChatViewModel::class.java]
                    settings = ViewModelProvider(it, fixture.factory)[PhoneSettingsViewModel::class.java]
                    it.setContent { PchanSimulatorApp(chat, settings) }
                }
                val baseline = chat.uiState.value
                val preferences = settings.uiState.value
                click(node(PIXEL_DEMO_ENTRY_TAG))
                node(PIXEL_DEMO_TAG)
                click(node("demo-button"))
                awaitNode { it.text?.toString() == "Pulsaciones: 1" }
                assertTrue(node("demo-slider").performAction(
                    AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id,
                    Bundle().apply { putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, 0.2f) }
                ))
                expectProgress("demo-slider", 0.2f)
                click(node("demo-radio-en"))
                assertChecked("demo-radio-en", true)
                val close = node(PIXEL_DEMO_CLOSE_TAG)
                assertEquals("Cerrar galería de componentes", close.contentDescription.toString())
                click(close)
                node(PHONE_HOME_TAG)
                click(node(PIXEL_DEMO_ENTRY_TAG))
                awaitNode { it.text?.toString() == "Pulsaciones: 0" }
                scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
                node(PHONE_HOME_TAG)
                click(node(PHONE_JINE_ICON_TAG))
                node(JINE_CLOSE_TAG)
                scenario.onActivity {
                    assertSame(chat, ViewModelProvider(it)[ChatViewModel::class.java])
                    assertEquals(baseline, chat.uiState.value)
                    assertEquals(preferences, settings.uiState.value)
                }
            }
            assertTrue(history.writes == 0)
        }
    }

    private fun withFixture(content: @Composable () -> Unit, test: (ActivityScenario<ComponentActivity>) -> Unit) {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { it.setContent {
                Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) { content() }
            } }
            test(scenario)
        }
    }

    private fun node(tag: String) = awaitNode { it.viewIdResourceName == tag }
    private fun AccessibilityNodeInfo.bounds() = Rect().also(::getBoundsInScreen)
    private fun px(dp: Int) = (dp * density).roundToInt()

    private fun assertChecked(tag: String, checked: Boolean) {
        awaitNode { it.viewIdResourceName == tag && it.isChecked == checked }
    }

    private fun expectProgress(tag: String, value: Float) {
        awaitNode { it.viewIdResourceName == tag && it.rangeInfo?.current == value }
    }

    private fun assertFullSizeThumbAtEndpoint(bounds: Rect, atStart: Boolean) {
        val expectedLeft = if (atStart) bounds.left + px(4) else bounds.right - px(36)
        val colors = setOf(Color.rgb(143, 145, 145), Color.rgb(121, 108, 144))
        var measured = IntRange.EMPTY
        try {
            await("the 40 dp thumb draws both edges within the slider at its endpoint") {
                withImage { image ->
                    val edges = (bounds.left until bounds.right).filter { x ->
                        (bounds.centerY() - px(8)..bounds.centerY() + px(8)).any { y -> image.getPixel(x, y) in colors }
                    }
                    if (edges.isNotEmpty()) measured = edges.first()..edges.last()
                    edges.isNotEmpty() && kotlin.math.abs(measured.first - expectedLeft) <= 2 &&
                        kotlin.math.abs(measured.last - measured.first + 1 - px(32)) <= 2
                }
            }
        } catch (failure: AssertionError) {
            throw AssertionError("Thumb edge pixels $measured, expected at $expectedLeft with width ${px(32)} in $bounds", failure)
        }
    }

    private fun click(node: AccessibilityNodeInfo) {
        assertTrue(node.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        instrumentation.waitForIdleSync()
    }

    private fun tap(rect: Rect) {
        val start = SystemClock.uptimeMillis()
        pointer(start, MotionEvent.ACTION_DOWN, rect.centerX(), rect.centerY())
        pointer(start, MotionEvent.ACTION_UP, rect.centerX(), rect.centerY())
    }

    private fun pointer(start: Long, action: Int, x: Int, y: Int) {
        val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, x.toFloat(), y.toFloat(), 0)
        try {
            instrumentation.sendPointerSync(event)
            instrumentation.waitForIdleSync()
        } finally {
            event.recycle()
        }
    }

    private fun assertButtonTop(bounds: Rect, vararg colors: Int) {
        await("button texture colors ${colors.joinToString { Integer.toHexString(it) }}") {
            withImage { it.getPixel(bounds.left + px(24), bounds.top + px(4) + 1) in colors }
        }
    }

    private fun <T> withImage(block: (Bitmap) -> T): T {
        val screenshot = checkNotNull(automation.takeScreenshot())
        val pixels = screenshot.copy(Bitmap.Config.ARGB_8888, false)
        screenshot.recycle()
        try {
            return block(pixels)
        } finally {
            pixels.recycle()
        }
    }

    private fun awaitNode(
        description: String = "accessibility node",
        matches: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo {
        var found: AccessibilityNodeInfo? = null
        await(description) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) automation.clearCache()
            found = automation.rootInActiveWindow?.find(matches)
            found != null
        }
        return checkNotNull(found)
    }

    private fun AccessibilityNodeInfo.find(matches: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (isVisibleToUser && matches(this)) return this
        for (index in 0 until childCount) {
            getChild(index)?.find(matches)?.let { return it }
        }
        return null
    }

    private fun await(description: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        do {
            if (condition()) return
            instrumentation.waitForIdleSync()
        } while (SystemClock.uptimeMillis() < deadline)
        throw AssertionError("Timed out waiting for $description")
    }
}
