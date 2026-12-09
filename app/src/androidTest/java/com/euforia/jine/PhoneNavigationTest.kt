package com.euforia.jine

import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.euforia.jine.core.assets.JineAssets
import com.euforia.jine.core.audio.AudioSessionViewModel
import com.euforia.jine.core.audio.ChatSoundCoordinator
import com.euforia.jine.core.audio.JineAudioManager
import com.euforia.jine.core.audio.MusicPlayer
import com.euforia.jine.core.audio.SoundEffect
import com.euforia.jine.core.audio.SoundEffectPlayer
import com.euforia.jine.data.model.MessageContent
import com.euforia.jine.data.repository.DialogueRepository
import com.euforia.jine.ui.components.CHAT_CHOICE_PANEL_TAG
import com.euforia.jine.ui.components.CHAT_HISTORY_TAG
import com.euforia.jine.ui.components.CHAT_MESSAGE_TAG_PREFIX
import com.euforia.jine.ui.components.JINE_CLOSE_TAG
import com.euforia.jine.ui.components.PICKER_STICKER_TAG_PREFIX
import com.euforia.jine.ui.components.PhoneAppGrid
import com.euforia.jine.ui.components.PhoneAppShortcut
import com.euforia.jine.ui.screens.CHAT_PANEL_TAG
import com.euforia.jine.ui.screens.ChatInputMode
import com.euforia.jine.ui.screens.ChatViewModel
import com.euforia.jine.ui.screens.PHONE_CLOCK_TAG
import com.euforia.jine.ui.screens.PHONE_DATE_TAG
import com.euforia.jine.ui.screens.PHONE_HOME_TAG
import com.euforia.jine.ui.screens.PHONE_JINE_ICON_TAG
import com.euforia.jine.ui.theme.ChatAnimationSpec
import com.euforia.jine.ui.theme.LocalChatAnimationSpec
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class PhoneNavigationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation get() = instrumentation.uiAutomation
    private val density get() = instrumentation.targetContext.resources.displayMetrics.density

    @Before
    fun reportAccessibilityTags() {
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
        }
    }

    @Test
    fun mainActivityStartsAtHomeAndKeepsTheSameOwnersWhenOpeningAndClosingJine() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            node(PHONE_HOME_TAG)
            assertTrue(find { it.viewIdResourceName == CHAT_HISTORY_TAG } == null)
            lateinit var originalChat: ChatViewModel
            lateinit var originalAudio: AudioSessionViewModel
            scenario.onActivity { activity ->
                assertEquals("Pchan Simulator", activity.applicationInfo.loadLabel(activity.packageManager).toString())
                assertTrue(activity.applicationInfo.loadIcon(activity.packageManager) is AdaptiveIconDrawable)
                val owner = ViewModelProvider(activity)
                originalChat = owner[ChatViewModel::class.java]
                originalAudio = owner[AudioSessionViewModel::class.java]
            }
            val history = originalChat.uiState.value.messages
            val access = node(PHONE_JINE_ICON_TAG)
            assertTrue(access.isClickable)
            assertTrue(access.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            access.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            assertCloseControl("Cerrar JINE").click()
            node(PHONE_HOME_TAG)
            openJine()
            node(CHAT_HISTORY_TAG)
            scenario.onActivity { activity ->
                assertSame(originalChat, ViewModelProvider(activity)[ChatViewModel::class.java])
                assertSame(originalAudio, ViewModelProvider(activity)[AudioSessionViewModel::class.java])
                assertEquals(history, originalChat.uiState.value.messages)
                activity.onBackPressedDispatcher.onBackPressed()
            }
            node(PHONE_HOME_TAG)
        }
    }

    @Test
    fun bothDestinationsUsePastelSystemBarsWithDarkIndicators() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            node(PHONE_HOME_TAG)
            lateinit var status: List<Rect>
            lateinit var navigation: List<Rect>
            scenario.onActivity { activity ->
                val decor = activity.window.decorView
                val controller = WindowCompat.getInsetsController(activity.window, decor)
                assertTrue(controller.isAppearanceLightStatusBars)
                assertTrue(controller.isAppearanceLightNavigationBars)
                val location = IntArray(2)
                decor.getLocationOnScreen(location)
                val window = Rect(location[0], location[1], location[0] + decor.width, location[1] + decor.height)
                val insets = checkNotNull(ViewCompat.getRootWindowInsets(decor))
                status = insetRegions(window, insets.getInsets(WindowInsetsCompat.Type.statusBars()))
                navigation = insetRegions(window, insets.getInsets(WindowInsetsCompat.Type.navigationBars()))
            }
            assertTrue(status.isNotEmpty())
            assertTrue(navigation.isNotEmpty())
            assertPastelBars(status + navigation)
            openJine()
            node(CHAT_HISTORY_TAG)
            assertPastelBars(status + navigation)
        }
    }

    @Test
    fun gridWrapsInOrderAndKeepsThreeEqualCellsInNarrowSpace() {
        val opened = AtomicReference<Int>()
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    Box(Modifier.width(177.dp).semantics {
                        testTagsAsResourceId = true
                        testTag = "test-phone-grid"
                    }) {
                        PhoneAppGrid((1..4).map { id ->
                            PhoneAppShortcut("test-app-$id", JineAssets.Ui.APP_ICON, R.string.jine_name) {
                                opened.set(id)
                            }
                        })
                    }
                }
            }
            val cells = (1..4).map { node("test-app-$it") }
            val (first, second, third, fourth) = cells.map { it.bounds() }
            assertEquals(first.top, second.top)
            assertEquals(first.top, third.top)
            assertEquals(first.right, second.left)
            assertEquals(second.right, third.left)
            assertEquals(first.left, fourth.left)
            assertEquals(first.right, fourth.right)
            assertTrue(fourth.top > first.bottom)
            cells.forEach { assertEquals(first.width().toFloat(), it.bounds().width().toFloat(), 1f) }
            assertEquals(4, node("test-phone-grid").visibleSubtree().count { it.isClickable })
            cells.last().click()
            assertEquals(4, opened.get())
        }
    }

    @Test
    fun originalPhoneAssetsDecodeAtTheirNativeSizes() {
        val assets = instrumentation.targetContext.assets
        val originals = mapOf(
            JineAssets.Backgrounds.PHONE to 72,
            JineAssets.Ui.SIMULATOR_ICON to 51,
            JineAssets.Ui.APP_ICON to 64
        )
        originals.forEach { (asset, size) ->
            val bitmap = assets.open(asset).use { BitmapFactory.decodeStream(it) }
            assertEquals(asset, size, bitmap.width)
            assertEquals(asset, size, bitmap.height)
            bitmap.recycle()
        }
    }

    @Test
    fun timeTicksAcrossMidnightAndThePhoneRepeatsTheTile() = withPhone { phone ->
        phone.now.set(ZonedDateTime.parse("2026-12-04T23:59:59.950+09:00[Asia/Tokyo]"))
        phone.bind()
        assertEquals("23:59", node(PHONE_CLOCK_TAG).text.toString())
        assertEquals("viernes, 4 de diciembre", node(PHONE_DATE_TAG).text.toString())
        phone.now.set(phone.now.get().plusSeconds(1))
        text("00:00")
        text("sábado, 5 de diciembre")
        phone.onMain { phone.language.value = "en" }
        text("Saturday, December 5")

        val homeNode = node(PHONE_HOME_TAG)
        assertEquals(1, homeNode.visibleSubtree().count { it.text?.toString() == "00:00" })
        assertEquals(listOf(PHONE_JINE_ICON_TAG, PIXEL_DEMO_ENTRY_TAG), homeNode.visibleSubtree()
            .filter { it.isClickable }.map { it.viewIdResourceName }.toList())
        val home = homeNode.bounds()
        val icon = node(PHONE_JINE_ICON_TAG).bounds()
        val tile = (72 * density).roundToInt()
        val clockTop = node(PHONE_CLOCK_TAG).bounds().top
        val topBand = minOf(tile, clockTop - home.top, home.height() - tile)
        val gutter = (16 * density).roundToInt()
        assertTrue(topBand > 0)
        withScreenshot { image ->
            val colors = mutableSetOf<Int>()
            for (dy in 0 until topBand step 9) {
                for (dx in 0 until tile step 9) {
                    val x = home.left + dx
                    val y = home.top + dy
                    val color = image.getPixel(x, y)
                    colors.add(color)
                    assertEquals(color, image.getPixel(x + tile, y))
                    if (dx < gutter) assertEquals(color, image.getPixel(x, y + tile))
                }
            }
            assertTrue(colors.size > 2)
            assertTrue((icon.top until icon.bottom).any { y ->
                (icon.left until icon.right).any { x ->
                    val color = image.getPixel(x, y)
                    Color.green(color) > 153 && Color.red(color) < 51
                }
            })
        }
        openJine()
        assertCloseControl("Close JINE")
    }

    @Test
    fun freeBatchesFinishAtHomeWithoutReplayAndMusicRemainsPrepared() = withPhone { phone ->
        phone.bind()
        openJine()
        node("${PICKER_STICKER_TAG_PREFIX}ok").click()
        phone.advance(300)
        node(JINE_CLOSE_TAG).click()
        node(PHONE_HOME_TAG)
        phone.advance(350)
        assertEquals(650L, phone.messages[3].readAt)
        phone.advance(950)
        assertEquals(MessageContent.Text("dialogue.demo.reply.ok.01"), phone.messages[4].content)
        val sentEffects = listOf(SoundEffect.CLICK, SoundEffect.SEND_STAMP)
        assertEquals(sentEffects, phone.effects)
        openJine()
        message("phone-2")
        assertEquals(sentEffects, phone.effects)

        node("${PICKER_STICKER_TAG_PREFIX}love").click()
        phone.advance(300)
        message("phone-3")
        assertEquals(sentEffects + sentEffects, phone.effects)
        phone.advance(1_300)
        message("phone-4")
        val beforeBack = phone.effects.toList()
        assertEquals(sentEffects + sentEffects + SoundEffect.RECEIVE, beforeBack)
        phone.back()
        node(PHONE_HOME_TAG)
        phone.advance(700)
        assertEquals(listOf(
            MessageContent.Text("dialogue.demo.reply.love.01"), MessageContent.Text("dialogue.demo.reply.love.02")
        ), phone.messages.takeLast(2).map { it.content })
        openJine()
        message("phone-5")
        assertEquals(beforeBack, phone.effects)
        assertEquals(listOf(1, 1, 0), phone.musicCounts)
        assertEquals(1, phone.focus.requests)

        phone.back()
        node(PHONE_HOME_TAG)
        phone.back()
        assertEquals(1, phone.systemBacks)
        phone.scenario.moveToState(Lifecycle.State.CREATED)
        phone.onMain {
            assertEquals(listOf(1, 1, 1), phone.musicCounts)
            assertEquals(1, phone.focus.abandons)
        }
        phone.scenario.moveToState(Lifecycle.State.RESUMED)
        phone.onMain {
            assertEquals(listOf(1, 2, 1), phone.musicCounts)
            assertEquals(2, phone.focus.requests)
        }
    }

    @Test
    fun narrativeContinuesAtHomeAndRetainsTheSamePromptAcrossRecreation() = withPhone { phone ->
        phone.bind()
        openJine()
        node("${PICKER_STICKER_TAG_PREFIX}ok")
        val context = instrumentation.targetContext
        val dialogue = DialogueRepository.load(context, JineAssets.Dialogues.AME_STICKERS_DEMO)
        phone.onMain { assertTrue(phone.chat.requestDialogue(dialogue)) }
        phone.advance(0)
        message("phone-1")
        phone.onMain { assertEquals(listOf(SoundEffect.RECEIVE), phone.effects) }
        node(JINE_CLOSE_TAG).click()
        node(PHONE_HOME_TAG)
        phone.advance(1_400)
        val prompt = phone.chat.uiState.value.inputMode as ChatInputMode.Choices
        val originalChat = phone.chat
        val originalAudio = phone.session
        phone.scenario.recreate()
        phone.bind()
        node(PHONE_HOME_TAG)
        openJine()
        node(CHAT_CHOICE_PANEL_TAG)
        phone.back()
        node(PHONE_HOME_TAG)
        openJine()
        node(CHAT_CHOICE_PANEL_TAG)
        phone.scenario.recreate()
        phone.bind()
        node(PHONE_JINE_SCREEN_TAG)
        node(CHAT_CHOICE_PANEL_TAG)
        assertSame(originalChat, phone.chat)
        assertSame(originalAudio, phone.session)
        assertEquals(prompt, phone.chat.uiState.value.inputMode)
        assertEquals(listOf("cute", "funny"), prompt.options.map { it.id })
        assertEquals(listOf(SoundEffect.RECEIVE), phone.effects)
    }

    @Test
    fun returningFromGalleryAndHomeRestoresTheReadingAnchor() = withPhone { phone ->
        phone.bind()
        repeat(10) {
            phone.onMain { assertTrue(phone.chat.sendSticker("ok", setOf("ok"))) }
            phone.advance(1_600)
        }
        openJine()
        val tail = message("phone-20").bounds()
        assertTrue(node(CHAT_HISTORY_TAG).performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD))
        automation.waitForIdle(250, 5_000)
        val historicalRow = awaitNode("visible message above the original tail") {
            val tag = it.viewIdResourceName.orEmpty()
            val id = tag.removePrefix("${CHAT_MESSAGE_TAG_PREFIX}phone-").toIntOrNull()
            id != null && id < 15 && it.bounds().top in (tail.top - tail.height() * 2)..tail.top
        }
        val rowTag = historicalRow.viewIdResourceName
        val top = historicalRow.bounds().top
        text("Debug · Stickers de Ame").click()
        text("Añadir sticker de Ame")
        phone.back()
        node(CHAT_PANEL_TAG)
        assertEquals(top.toFloat(), node(rowTag).bounds().top.toFloat(), 2f)
        phone.back()
        node(PHONE_HOME_TAG)
        openJine()
        assertEquals(top.toFloat(), node(rowTag).bounds().top.toFloat(), 2f)
        text("Debug · Stickers de Ame").click()
        text("Añadir sticker de Ame")
        node(JINE_CLOSE_TAG).click()
        node(CHAT_PANEL_TAG)
        assertEquals(top.toFloat(), node(rowTag).bounds().top.toFloat(), 2f)
        text("Debug · Demo narrativa")
        text("Debug · Narrativa con stickers")
        assertEquals(23, phone.messages.size)
        assertTrue(phone.effects.isEmpty())
    }

    private fun node(tag: String) = awaitNode(tag) { it.viewIdResourceName == tag }
    private fun message(id: String) = node("$CHAT_MESSAGE_TAG_PREFIX$id")
    private fun openJine() = node(PHONE_JINE_ICON_TAG).click()
    private fun text(label: String) = awaitNode(label) { it.text?.toString() == label }

    private fun assertCloseControl(label: String): AccessibilityNodeInfo {
        val close = node(JINE_CLOSE_TAG)
        val history = node(CHAT_HISTORY_TAG).bounds()
        val chat = node(PHONE_JINE_SCREEN_TAG)
        val header = chat.visibleSubtree().filter { it.bounds().bottom <= history.top }.toList()
        val descriptions = header.map { it.contentDescription?.toString() }
        assertTrue(descriptions.none { it in listOf("Minimizar", "Maximizar", "Minimize", "Maximize") })
        assertEquals(1, descriptions.count { it == label })
        assertEquals(label, close.contentDescription.toString())
        assertTrue(close.isClickable)
        assertEquals(JINE_CLOSE_TAG, header.single { it.isClickable }.viewIdResourceName)
        val target = close.bounds()
        val touchSize = (48 * density).roundToInt()
        assertEquals(touchSize, target.width())
        assertEquals(touchSize, target.height())
        assertTrue(target.bottom <= history.top)
        return close
    }

    private fun insetRegions(window: Rect, insets: Insets) = listOf(
        Rect(window.left, window.top, window.left + insets.left, window.bottom),
        Rect(window.left, window.top, window.right, window.top + insets.top),
        Rect(window.right - insets.right, window.top, window.right, window.bottom),
        Rect(window.left, window.bottom - insets.bottom, window.right, window.bottom)
    ).filterNot { it.isEmpty }

    private fun assertPastelBars(bars: List<Rect>) = withScreenshot { image ->
        val pastel = Color.rgb(234, 200, 237)
        for (bar in bars) {
            val samples = (1..5).flatMap { row ->
                (1..7).map { column ->
                    image.getPixel(bar.left + bar.width() * column / 8, bar.top + bar.height() * row / 6)
                }
            }
            assertTrue("Expected pastel behind the Android indicators in $bar",
                samples.count { it == pastel } >= samples.size * 3 / 4)
        }
    }

    private fun withScreenshot(check: (Bitmap) -> Unit) {
        val screen = checkNotNull(automation.takeScreenshot())
        val image = screen.copy(Bitmap.Config.ARGB_8888, false)
        screen.recycle()
        try {
            check(image)
        } finally {
            image.recycle()
        }
    }

    private fun AccessibilityNodeInfo.click() {
        val target = if (isClickable) this else requireNotNull(parent)
        assertTrue(target.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        instrumentation.waitForIdleSync()
    }

    private fun AccessibilityNodeInfo.bounds() = Rect().also(::getBoundsInScreen)

    private fun awaitNode(label: String, matches: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + 5_000
        do {
            find(matches)?.let { return it }
            instrumentation.waitForIdleSync()
        } while (SystemClock.uptimeMillis() < deadline)
        throw AssertionError("Could not find visible node: $label")
    }

    private fun find(matches: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) automation.clearCache()
        return automation.rootInActiveWindow?.visibleSubtree()?.firstOrNull(matches)
    }

    private fun AccessibilityNodeInfo.visibleSubtree(): Sequence<AccessibilityNodeInfo> = sequence {
        if (isVisibleToUser) yield(this@visibleSubtree)
        for (index in 0 until childCount) {
            getChild(index)?.let { yieldAll(it.visibleSubtree()) }
        }
    }

    private fun withPhone(test: (PhoneFixture) -> Unit) {
        ActivityScenario.launch(ComponentActivity::class.java).use { test(PhoneFixture(it)) }
    }

    private class PhoneFixture(val scenario: ActivityScenario<ComponentActivity>) {
        private val scheduler = TestCoroutineScheduler()
        val language = mutableStateOf("es")
        val now = AtomicReference(ZonedDateTime.parse("2026-12-04T17:37:00Z"))
        val effects = mutableListOf<SoundEffect>()
        val focus = TestAudioFocus()
        private var preparations = 0
        private var plays = 0
        private var pauses = 0
        var systemBacks = 0
            private set
        val musicCounts get() = listOf(preparations, plays, pauses)
        lateinit var chat: ChatViewModel
            private set
        lateinit var session: AudioSessionViewModel
            private set
        val messages get() = chat.uiState.value.messages

        private val chatFactory = viewModelFactory {
            initializer {
                var id = 0
                ChatViewModel(
                    now = { scheduler.currentTime },
                    newMessageId = { "phone-${++id}" },
                    dispatcher = StandardTestDispatcher(scheduler)
                )
            }
        }
        private val audioFactory = viewModelFactory {
            initializer {
                val music = object : MusicPlayer {
                    override fun prepare() { preparations++ }
                    override fun play() { plays++ }
                    override fun pause() { pauses++ }
                    override fun setVolume(volume: Float) = Unit
                    override fun release() = Unit
                }
                val sfx = object : SoundEffectPlayer {
                    override fun play(effect: SoundEffect, volume: Float) = effects.add(effect)
                    override fun stopAll() = Unit
                    override fun release() = Unit
                }
                AudioSessionViewModel(JineAudioManager(music, ChatSoundCoordinator(sfx), focus))
            }
        }

        fun bind() = scenario.onActivity { activity ->
            chat = ViewModelProvider(activity, chatFactory)[ChatViewModel::class.java]
            session = ViewModelProvider(activity, audioFactory)[AudioSessionViewModel::class.java]
            val host = session.bindHost(activity.lifecycle)
            activity.onBackPressedDispatcher.addCallback(activity, object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() { systemBacks++ }
            })
            activity.setContent {
                CompositionLocalProvider(LocalChatAnimationSpec provides ChatAnimationSpec.Static) {
                    PchanSimulatorApp(chat, host, language.value, now::get)
                }
            }
        }

        fun onMain(action: () -> Unit) = scenario.onActivity { action() }
        fun back() = scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        fun advance(ms: Long) = onMain {
            scheduler.advanceTimeBy(ms)
            scheduler.runCurrent()
        }
    }
}
