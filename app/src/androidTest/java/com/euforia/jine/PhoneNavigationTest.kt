package com.euforia.jine

import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.euforia.jine.core.assets.JineAssets
import com.euforia.jine.core.audio.AudioSessionViewModel
import com.euforia.jine.core.audio.ChatAudioVolumes
import com.euforia.jine.core.audio.ChatSoundCoordinator
import com.euforia.jine.core.audio.JineAudioManager
import com.euforia.jine.core.audio.MusicPlayer
import com.euforia.jine.core.audio.SoundEffect
import com.euforia.jine.core.audio.SoundEffectPlayer
import com.euforia.jine.core.settings.PhoneSettingsViewModel
import com.euforia.jine.core.settings.PhoneSettings
import com.euforia.jine.core.settings.PhoneSettingsState
import com.euforia.jine.core.settings.SettingsSaveStatus
import com.euforia.jine.core.settings.bindPhoneAudio
import com.euforia.jine.data.model.MessageContent
import com.euforia.jine.data.model.Message
import com.euforia.jine.data.model.ActiveFreeReaction
import com.euforia.jine.data.model.FreeChatCheckpoint
import com.euforia.jine.data.local.PchanDatabase
import com.euforia.jine.data.model.MessageSender
import com.euforia.jine.data.model.PCHAN_PACK_ID
import com.euforia.jine.data.repository.DialogueRepository
import com.euforia.jine.data.repository.HistoryStatus
import com.euforia.jine.data.repository.RoomChatHistoryStore
import com.euforia.jine.ui.components.CHAT_CHOICE_PANEL_TAG
import com.euforia.jine.ui.components.CHAT_HISTORY_TAG
import com.euforia.jine.ui.components.CHAT_MESSAGE_TAG_PREFIX
import com.euforia.jine.ui.components.JINE_CLOSE_TAG
import com.euforia.jine.ui.components.PICKER_STICKER_TAG_PREFIX
import com.euforia.jine.ui.components.PhoneAppGrid
import com.euforia.jine.ui.components.PhoneAppShortcut
import com.euforia.jine.ui.screens.CHAT_PANEL_TAG
import com.euforia.jine.ui.screens.CHAT_HISTORY_STARTUP_TAG
import com.euforia.jine.ui.screens.ChatInputMode
import com.euforia.jine.ui.screens.ChatViewModel
import com.euforia.jine.ui.screens.PHONE_CLOCK_TAG
import com.euforia.jine.ui.screens.PHONE_DATE_TAG
import com.euforia.jine.ui.screens.PHONE_HOME_TAG
import com.euforia.jine.ui.screens.PHONE_JINE_ICON_TAG
import com.euforia.jine.ui.screens.PHONE_SETTINGS_ICON_TAG
import com.euforia.jine.ui.screens.SETTINGS_CLOSE_TAG
import com.euforia.jine.ui.screens.SETTINGS_EN_TAG
import com.euforia.jine.ui.screens.SETTINGS_ES_TAG
import com.euforia.jine.ui.screens.SETTINGS_MASTER_TAG
import com.euforia.jine.ui.screens.SETTINGS_MUSIC_TAG
import com.euforia.jine.ui.screens.SETTINGS_SCREEN_TAG
import com.euforia.jine.ui.screens.SETTINGS_SFX_TAG
import com.euforia.jine.ui.screens.SETTINGS_STARTUP_TAG
import com.euforia.jine.ui.theme.ChatAnimationSpec
import com.euforia.jine.ui.theme.LocalChatAnimationSpec
import java.time.ZonedDateTime
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class PhoneNavigationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation get() = instrumentation.uiAutomation
    private val density get() = instrumentation.targetContext.resources.displayMetrics.density
    @get:Rule val historyDirectory = TemporaryFolder(instrumentation.targetContext.cacheDir)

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
            lateinit var originalSettings: PhoneSettingsViewModel
            scenario.onActivity { activity ->
                assertEquals("Pchan Simulator", activity.applicationInfo.loadLabel(activity.packageManager).toString())
                assertTrue(activity.applicationInfo.loadIcon(activity.packageManager) is AdaptiveIconDrawable)
                val owner = ViewModelProvider(activity)
                originalChat = owner[ChatViewModel::class.java]
                originalAudio = owner[AudioSessionViewModel::class.java]
                originalSettings = owner[PhoneSettingsViewModel::class.java]
            }
            val english = (originalSettings.uiState.value as PhoneSettingsState.Ready).settings.language == "en"
            val access = node(PHONE_JINE_ICON_TAG)
            assertTrue(access.isClickable)
            assertTrue(access.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            access.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            node(CHAT_HISTORY_TAG)
            val history = originalChat.uiState.value.messages
            assertCloseControl(if (english) "Close JINE" else "Cerrar JINE").click()
            node(PHONE_HOME_TAG)
            openJine()
            node(CHAT_HISTORY_TAG)
            scenario.onActivity { activity ->
                assertSame(originalChat, ViewModelProvider(activity)[ChatViewModel::class.java])
                assertSame(originalAudio, ViewModelProvider(activity)[AudioSessionViewModel::class.java])
                assertSame(originalSettings, ViewModelProvider(activity)[PhoneSettingsViewModel::class.java])
                assertEquals(history, originalChat.uiState.value.messages)
            }
            node("${PICKER_STICKER_TAG_PREFIX}waritodoudemoii")
            scenario.onActivity { activity ->
                activity.onBackPressedDispatcher.onBackPressed()
            }
            node(PHONE_HOME_TAG)
        }
    }

    @Test
    fun allDestinationsUsePastelSystemBarsWithDarkIndicators() {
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
            node(JINE_CLOSE_TAG).click()
            openSettings()
            node(SETTINGS_SCREEN_TAG)
            assertPastelBars(status + navigation)
        }
    }

    @Test
    fun recoveredRoomHistoryMountsSilentlyAndAnOffscreenReplySurvivesReopeningTheFile() {
        val context = instrumentation.targetContext
        val file = File(historyDirectory.root, "phone-history-test.db")
        val saved = listOf(
            Message("saved-text", MessageSender.AME, MessageContent.Text("dialogue.preview.question"), 10),
            Message("saved-sticker", MessageSender.PCHAN, MessageContent.Sticker(PCHAN_PACK_ID, "love"), 8, 12),
            Message("saved-shared", MessageSender.AME, MessageContent.Sticker(PCHAN_PACK_ID, "love"), 8)
        )
        PchanDatabase.open(context, file.absolutePath).useHistoryDatabase { db ->
            runBlocking { RoomChatHistoryStore(db).load { saved } }
        }
        lateinit var expected: List<Message>
        PchanDatabase.open(context, file.absolutePath).useHistoryDatabase { db ->
            val gate = CompletableDeferred<Unit>()
            val fixture = TestChatHistory(backingStore = RoomChatHistoryStore(db)).apply { beforeLoad = { gate.await() } }
            withPhone(history = fixture) { phone ->
                phone.bind()
                openJine()
                node(CHAT_HISTORY_STARTUP_TAG)
                text("Cargando historial…")
                assertNull(find { it.viewIdResourceName == CHAT_PANEL_TAG })
                assertNull(find { it.text?.toString() == "Debug · Demo narrativa" })
                phone.onMain {
                    assertTrue(phone.effects.isEmpty())
                    gate.complete(Unit)
                }
                message("saved-shared")
                assertEquals(saved, phone.messages)
                assertTrue(phone.effects.isEmpty())

                node("${PICKER_STICKER_TAG_PREFIX}ok").click()
                message("phone-1")
                phone.advance(300)
                val sent = listOf(SoundEffect.CLICK, SoundEffect.SEND_STAMP)
                assertEquals(sent, phone.effects)
                node(JINE_CLOSE_TAG).click()
                openSettings()
                node(SETTINGS_EN_TAG).click()
                text("Control Panel")
                phone.advance(1_300)
                phone.back()
                node(PHONE_HOME_TAG)
                openJine()
                message("phone-2")
                val oldSticker = message("saved-shared")
                assertTrue(oldSticker.visibleSubtree().any { it.contentDescription?.toString() == "Love forever" })
                awaitNode("confirmed Room history") {
                    it.viewIdResourceName == CHAT_HISTORY_TAG && phone.chat.uiState.value.historyStatus == HistoryStatus.SAVED
                }
                assertEquals(sent, phone.effects)
                assertEquals("en", phone.preferences.language)
                assertEquals(saved, phone.messages.take(3))
                assertEquals(650L, phone.messages[3].readAt)
                assertEquals(MessageContent.Text("dialogue.demo.reply.ok.01"), phone.messages[4].content)
                expected = phone.messages
            }
        }
        PchanDatabase.open(context, file.absolutePath).useHistoryDatabase { db ->
            assertEquals(expected, runBlocking { RoomChatHistoryStore(db).load { error("Unexpected history seed") }.messages })
        }
    }

    @Test
    fun historyErrorsAllowClosingAndRetryingWithoutRepeatingMessagesOrSounds() {
        val fixture = TestChatHistory().apply {
            beforeLoad = { throw IOException("Fixture read failure") }
            beforeWrite = { throw IOException("Fixture write failure") }
        }
        withPhone(history = fixture) { phone ->
            phone.bind()
            openJine()
            text("No se pudo cargar el historial.")
            assertNull(find { it.viewIdResourceName == CHAT_HISTORY_TAG })
            node(JINE_CLOSE_TAG).click()
            node(PHONE_HOME_TAG)
            openJine()
            text("No se pudo cargar el historial.")
            phone.onMain { fixture.beforeLoad = {} }
            text("Reintentar").click()
            node(CHAT_HISTORY_TAG)
            node("${PICKER_STICKER_TAG_PREFIX}ok").click()
            message("phone-1")
            text("No se pudieron guardar algunos mensajes.")
            phone.advance(1_600)
            message("phone-2")
            val visible = phone.messages
            val effects = phone.effects.toList()
            assertEquals(listOf(SoundEffect.CLICK, SoundEffect.SEND_STAMP, SoundEffect.RECEIVE), effects)
            assertEquals(visible.take(3), fixture.persisted)
            assertEquals(1, fixture.writes)

            node(JINE_CLOSE_TAG).click()
            openSettings()
            node(SETTINGS_EN_TAG).click()
            text("Control Panel")
            phone.back()
            openJine()
            text("Some messages could not be saved.")
            phone.onMain { fixture.beforeWrite = {} }
            text("Retry").click()
            message("phone-2")
            assertEquals(visible, fixture.persisted)
            assertEquals(visible, phone.messages)
            assertEquals(effects, phone.effects)
            assertEquals(4, fixture.writes)
            assertEquals(HistoryStatus.SAVED, phone.chat.uiState.value.historyStatus)
        }
    }

    @Test
    fun recoveredFreeReactionSurvivesRotationAndReadsTheNextBatchWhileResponding() {
        val outgoing = Message("saved-love", MessageSender.PCHAN, MessageContent.Sticker(PCHAN_PACK_ID, "love"), 0, 10)
        val textReply = Message("saved-text", MessageSender.AME, MessageContent.Text("dialogue.demo.reply.love.01"), 11)
        val next = Message("queued-ok", MessageSender.PCHAN, MessageContent.Sticker(PCHAN_PACK_ID, "ok"), 12)
        val lastReply = MessageContent.Sticker(PCHAN_PACK_ID, "love")
        val checkpoint = FreeChatCheckpoint(
            4, listOf(next.id), ActiveFreeReaction("saved-reaction", listOf(textReply.content, lastReply), 1)
        )
        val history = TestChatHistory(listOf(outgoing, textReply, next), initialCheckpoint = checkpoint)
        withPhone(history = history) { phone ->
            phone.bind()
            node(PHONE_HOME_TAG)
            phone.advance(300)
            openJine()
            message("saved-text")
            assertTrue(phone.effects.isEmpty())
            val original = phone.chat
            phone.scenario.recreate()
            phone.bind()
            message("queued-ok")
            assertSame(original, phone.chat)
            phone.advance(349)
            assertNull(phone.messages.single { it.id == next.id }.readAt)
            phone.advance(1)
            assertEquals(650L, phone.messages.single { it.id == next.id }.readAt)
            assertTrue(phone.effects.isEmpty())
            phone.advance(49)
            assertEquals(3, phone.messages.size)
            phone.advance(1)
            message("phone-1")
            assertEquals(lastReply, phone.messages.last().content)
            assertEquals(listOf(SoundEffect.RECEIVE), phone.effects)

            node(JINE_CLOSE_TAG).click()
            openSettings()
            node(SETTINGS_EN_TAG).click()
            text("Control Panel")
            phone.advance(949)
            assertEquals(4, phone.messages.size)
            phone.advance(1)
            assertEquals(MessageContent.Text("dialogue.demo.reply.ok.01"), phone.messages.last().content)
            assertEquals(1_650L, phone.messages.last().sentAt)
            assertEquals(FreeChatCheckpoint(7), history.checkpoint)
            phone.back()
            openJine()
            message("phone-2")
            assertTrue(message("phone-1").visibleSubtree().any { it.contentDescription?.toString() == "Love forever" })
            assertEquals(listOf(SoundEffect.RECEIVE), phone.effects)
            assertEquals(phone.messages, history.persisted)
        }
    }

    @Test
    fun startupWaitsForSavedLanguageAndKeepsAudioSilentUntilMasterIsRaised() {
        val read = CompletableDeferred<Unit>()
        val saved = PhoneSettings("en", ChatAudioVolumes(master = 0f, sfx = 0.35f, bgm = 0.754f))
        val store = TestPhoneSettings(saved).apply { beforeRead = { read.await() } }
        withPhone(store) { phone ->
            phone.bind()
            node(SETTINGS_STARTUP_TAG)
            text("Cargando ajustes…")
            assertNull(find { it.viewIdResourceName == PHONE_HOME_TAG })
            assertNull(find { it.viewIdResourceName == PHONE_JINE_ICON_TAG })
            phone.onMain {
                assertEquals(0, phone.focus.requests)
                assertEquals(listOf(1, 0, 0), phone.musicCounts)
                assertTrue(phone.gainsAtMusicStart.isEmpty())
                assertTrue(store.writes.isEmpty())
                read.complete(Unit)
            }
            text("Friday, December 4")
            assertNull(find { it.text?.toString() == "viernes, 4 de diciembre" })
            assertEquals(saved, phone.preferences)
            openJine()
            text("Are you there?")
            node(JINE_CLOSE_TAG).click()
            openSettings()
            text("Control Panel")
            assertVolume(SETTINGS_MASTER_TAG, 0f)
            assertVolume(SETTINGS_MUSIC_TAG, 0.754f)
            assertVolume(SETTINGS_SFX_TAG, 0.35f)
            phone.onMain {
                assertEquals(0, phone.focus.requests)
                assertTrue(phone.gainsAtMusicStart.isEmpty())
                assertTrue(store.writes.isEmpty())
            }
            setVolume(SETTINGS_MASTER_TAG, 0.5f)
            phone.onMain {
                assertEquals(listOf(0.377f), phone.gainsAtMusicStart)
                assertEquals(listOf(1, 1, 0), phone.musicCounts)
                assertEquals(1, phone.focus.requests)
                assertEquals(saved.copy(volumes = saved.volumes.copy(master = 0.5f)), store.stored)
            }
        }
    }

    @Test
    fun readAndSaveErrorsOfferExplicitRetryWithoutDroppingTheVisibleEdit() {
        val store = TestPhoneSettings(PhoneSettings("en")).apply {
            beforeRead = { throw IOException("Fixture read failure") }
        }
        withPhone(store) { phone ->
            phone.bind()
            text("No se pudieron cargar los ajustes.")
            assertNull(find { it.viewIdResourceName == PHONE_HOME_TAG })
            phone.onMain {
                assertEquals(0, phone.focus.requests)
                assertTrue(store.writes.isEmpty())
                store.beforeRead = {}
                store.beforeWrite = { throw IOException("Fixture write failure") }
            }
            text("Reintentar").click()
            text("Friday, December 4")
            openSettings()
            setVolume(SETTINGS_MUSIC_TAG, 0.77f)
            val saveWarning = "Could not save settings. Your changes are still active for this session."
            text(saveWarning)
            assertVolume(SETTINGS_MUSIC_TAG, 0.77f)
            assertEquals(0.77f, phone.musicVolumes.last(), 0f)
            phone.onMain {
                assertEquals(0.5f, store.stored.volumes.bgm, 0f)
                store.beforeWrite = {}
            }
            node(SETTINGS_CLOSE_TAG).click()
            openSettings()
            text(saveWarning)
            text("Retry").click()
            assertVolume(SETTINGS_MUSIC_TAG, 0.77f)
            awaitNode("save warning removed") {
                it.viewIdResourceName == SETTINGS_SCREEN_TAG &&
                    it.visibleSubtree().none { node -> node.text?.toString() == saveWarning }
            }
            phone.onMain {
                assertEquals(2, store.reads)
                assertEquals(listOf(phone.preferences, phone.preferences), store.writes)
                assertEquals(phone.preferences, store.stored)
                assertEquals(SettingsSaveStatus.SAVED, (phone.settings.uiState.value as PhoneSettingsState.Ready).saving)
            }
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
        phone.onMain { phone.settings.setLanguage("en") }
        text("Saturday, December 5")

        val homeNode = node(PHONE_HOME_TAG)
        assertEquals(1, homeNode.visibleSubtree().count { it.text?.toString() == "00:00" })
        assertEquals(listOf(PHONE_JINE_ICON_TAG, PHONE_SETTINGS_ICON_TAG, PIXEL_DEMO_ENTRY_TAG), homeNode.visibleSubtree()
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
        val chat = phone.chat
        val beforeSettings = phone.messages
        phone.back()
        node(PHONE_HOME_TAG)
        openSettings()
        node(SETTINGS_EN_TAG).click()
        text("Control Panel")
        setVolume(SETTINGS_MASTER_TAG, 0.5f)
        setVolume(SETTINGS_SFX_TAG, 0.4f)
        phone.advance(700)
        assertEquals(listOf(
            MessageContent.Text("dialogue.demo.reply.love.01"), MessageContent.Sticker(PCHAN_PACK_ID, "love")
        ), phone.messages.takeLast(2).map { it.content })
        assertEquals(beforeSettings, phone.messages.dropLast(1))
        assertEquals(MessageSender.AME, phone.messages.last().sender)
        assertNull(phone.messages.last().readAt)
        assertEquals("en", phone.preferences.language)
        assertEquals(ChatAudioVolumes(master = 0.5f, bgm = 0.5f, sfx = 0.4f), phone.preferences.volumes)
        assertEquals(0.25f, phone.musicVolumes.last(), 0f)
        phone.back()
        node(PHONE_HOME_TAG)
        openJine()
        assertTrue(message("phone-5").visibleSubtree().any { it.contentDescription?.toString() == "Love forever" })
        assertSame(chat, phone.chat)
        assertEquals(beforeBack, phone.effects)
        assertEquals(listOf(1, 1, 0), phone.musicCounts)
        assertEquals(1, phone.focus.requests)

        node("${PICKER_STICKER_TAG_PREFIX}sorena").click()
        message("phone-6")
        assertEquals(beforeBack + sentEffects, phone.effects)
        phone.advance(1_600)
        message("phone-7")
        assertEquals(beforeBack + sentEffects + SoundEffect.RECEIVE, phone.effects)
        assertEquals(List(3) { 0.2f }, phone.effectVolumes.takeLast(3))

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
    fun settingsApplyEffectiveVolumesAndRetainTheOwnersThroughRecreation() = withPhone { phone ->
        phone.bind()
        val jine = node(PHONE_JINE_ICON_TAG).bounds()
        val shortcut = node(PHONE_SETTINGS_ICON_TAG)
        assertTrue(shortcut.isClickable)
        assertEquals(jine.top, shortcut.bounds().top)
        assertEquals(jine.right, shortcut.bounds().left)
        assertEquals(jine.width().toFloat(), shortcut.bounds().width().toFloat(), 1f)
        openSettings()
        text("Panel de control")
        assertVolume(SETTINGS_MASTER_TAG, 1f)
        assertVolume(SETTINGS_MUSIC_TAG, 0.5f)
        assertVolume(SETTINGS_SFX_TAG, 1f)
        assertSliderLabel(SETTINGS_MASTER_TAG, "Volumen general")
        assertSliderLabel(SETTINGS_MUSIC_TAG, "Música")
        assertSliderLabel(SETTINGS_SFX_TAG, "Efectos de sonido")
        assertTrue(radioIsSelected(SETTINGS_ES_TAG))
        assertTrue(!radioIsSelected(SETTINGS_EN_TAG))

        setVolume(SETTINGS_MASTER_TAG, 0.5f)
        setVolume(SETTINGS_MUSIC_TAG, 0.754f)
        setVolume(SETTINGS_SFX_TAG, 0.4f)
        phone.onMain {
            assertEquals(ChatAudioVolumes(master = 0.5f, bgm = 0.754f, sfx = 0.4f), phone.preferences.volumes)
            assertEquals(0.377f, phone.musicVolumes.last(), 0.0001f)
            assertEquals(listOf(1, 1, 0), phone.musicCounts)
        }
        setVolume(SETTINGS_MASTER_TAG, 0f)
        setVolume(SETTINGS_MUSIC_TAG, 0.64f)
        setVolume(SETTINGS_SFX_TAG, 0.6f)
        phone.onMain {
            assertEquals(0f, phone.musicVolumes.last(), 0f)
            assertEquals(listOf(1, 1, 1), phone.musicCounts)
            assertEquals(1, phone.focus.abandons)
        }
        setVolume(SETTINGS_MASTER_TAG, 1f)
        phone.onMain {
            assertEquals(0.64f, phone.musicVolumes.last(), 0f)
            assertEquals(listOf(1, 2, 1), phone.musicCounts)
            assertTrue(phone.effects.isEmpty())
        }

        val settings = phone.settings
        val audio = phone.session
        val chat = phone.chat
        val close = node(SETTINGS_CLOSE_TAG)
        assertEquals("Cerrar Panel de control", close.contentDescription.toString())
        assertEquals((48 * density).roundToInt(), close.bounds().height())
        close.click()
        node(PHONE_HOME_TAG)
        openSettings()
        assertVolume(SETTINGS_MUSIC_TAG, 0.64f)
        phone.scenario.recreate()
        phone.bind()
        node(SETTINGS_SCREEN_TAG)
        assertVolume(SETTINGS_MASTER_TAG, 1f)
        assertVolume(SETTINGS_MUSIC_TAG, 0.64f)
        assertVolume(SETTINGS_SFX_TAG, 0.6f)
        assertSame(settings, phone.settings)
        assertSame(audio, phone.session)
        assertSame(chat, phone.chat)
        assertEquals(1, phone.store.reads)

        phone.back()
        node(PHONE_HOME_TAG)
        phone.back()
        assertEquals(1, phone.systemBacks)
        openJine()
        node("${PICKER_STICKER_TAG_PREFIX}ok").click()
        message("phone-1")
        phone.onMain {
            assertEquals(listOf(SoundEffect.CLICK, SoundEffect.SEND_STAMP), phone.effects)
            assertEquals(listOf(0.6f, 0.6f), phone.effectVolumes)
            assertEquals(1, phone.musicCounts.first())
        }
    }

    @Test
    fun changingLanguageTranslatesTheExistingChatAndPreservesPendingNarrative() = withPhone { phone ->
        phone.bind()
        openJine()
        node("${PICKER_STICKER_TAG_PREFIX}ok").click()
        phone.advance(2_000)
        message("phone-2")
        val actualChat = phone.chat.uiState.value
        val heard = phone.effects.toList()
        val gainChanges = phone.musicVolumes.toList()
        node(JINE_CLOSE_TAG).click()
        openSettings()
        node(SETTINGS_EN_TAG).click()
        text("Control Panel")
        text("Master volume")
        assertTrue(radioIsSelected(SETTINGS_EN_TAG))
        assertTrue(!radioIsSelected(SETTINGS_ES_TAG))
        text("English")
        assertEquals("Close Control Panel", node(SETTINGS_CLOSE_TAG).contentDescription.toString())

        phone.scenario.recreate()
        phone.bind()
        text("Control Panel")
        assertTrue(radioIsSelected(SETTINGS_EN_TAG))
        phone.back()
        text("Friday, December 4")
        text("Settings")
        openJine()
        text("Are you there?")
        assertTrue(message("phone-1").visibleSubtree().any { it.contentDescription?.toString() == "Okay" })
        assertEquals(actualChat, phone.chat.uiState.value)
        assertEquals(heard, phone.effects)
        assertEquals(gainChanges, phone.musicVolumes)

        text("Debug · Ame stickers").click()
        text("Add Ame sticker")
        text("Español").click()
        text("Añadir sticker de Ame")
        text("Volver al chat").click()
        text("Debug · Sticker dialogue")
        assertEquals("en", phone.preferences.language)

        val dialogue = DialogueRepository.load(instrumentation.targetContext, JineAssets.Dialogues.AME_STICKERS_DEMO)
        phone.onMain { assertTrue(phone.chat.requestDialogue(dialogue)) }
        phone.advance(0)
        message("phone-3")
        node(JINE_CLOSE_TAG).click()
        openSettings()
        phone.advance(1_400)
        val prompt = phone.chat.uiState.value
        assertTrue(prompt.inputMode is ChatInputMode.Choices)
        val beforeReopening = phone.effects.toList()
        node(SETTINGS_ES_TAG).click()
        text("Panel de control")
        assertTrue(radioIsSelected(SETTINGS_ES_TAG))
        node(SETTINGS_CLOSE_TAG).click()
        text("viernes, 4 de diciembre")
        openJine()
        text("¡Qué mona!")
        assertEquals(prompt, phone.chat.uiState.value)
        assertEquals(beforeReopening, phone.effects)
        assertEquals(1, phone.musicCounts.first())
    }

    @Test
    fun settingsKeepGainChangesWhenThePlatformDeniesFocus() = withPhone { phone ->
        phone.focus.granted = false
        phone.bind()
        openSettings()
        setVolume(SETTINGS_MASTER_TAG, 0.5f)
        setVolume(SETTINGS_MUSIC_TAG, 0.3f)
        setVolume(SETTINGS_SFX_TAG, 0.4f)
        node(SETTINGS_CLOSE_TAG).click()
        openJine()
        node("${PICKER_STICKER_TAG_PREFIX}ok").click()
        message("phone-1")
        phone.onMain {
            assertEquals(0.15f, phone.musicVolumes.last(), 0.0001f)
            assertEquals(listOf(1, 0, 0), phone.musicCounts)
            assertTrue(phone.effects.isEmpty())
        }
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
        val (rowTag, top) = awaitStableAnchor {
            val tag = it.viewIdResourceName.orEmpty()
            val id = tag.removePrefix("${CHAT_MESSAGE_TAG_PREFIX}phone-").toIntOrNull()
            id != null && id < 15 && it.bounds().top in (tail.top - tail.height() * 2)..tail.top
        }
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
    private fun openSettings() = node(PHONE_SETTINGS_ICON_TAG).click()
    private fun text(label: String) = awaitNode(label) { it.text?.toString() == label }

    private fun setVolume(tag: String, value: Float) {
        assertTrue(node(tag).performAction(
            AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id,
            Bundle().apply { putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, value) }
        ))
        assertVolume(tag, value)
    }

    private fun assertVolume(tag: String, value: Float) {
        val slider = awaitNode("$tag at $value") { it.viewIdResourceName == tag && it.rangeInfo?.current == value }
        assertTrue(slider.bounds().height() >= (48 * density).roundToInt())
        assertEquals("${(value * 100).roundToInt()}%", node("$tag-value").text.toString())
    }

    private fun assertSliderLabel(tag: String, label: String) {
        val nodes = node(tag).visibleSubtree().toList()
        assertTrue(nodes.any { it.contentDescription?.toString() == label })
        assertEquals(1, nodes.count { AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS in it.actionList })
    }

    private fun awaitStableAnchor(matches: (AccessibilityNodeInfo) -> Boolean): Pair<String, Int> {
        val deadline = SystemClock.uptimeMillis() + 5_000
        var anchor: Pair<String, Int>? = null
        var stableSince = SystemClock.uptimeMillis()
        do {
            val current = find(matches)?.let { requireNotNull(it.viewIdResourceName) to it.bounds().top }
            val now = SystemClock.uptimeMillis()
            if (current != anchor) {
                anchor = current
                stableSince = now
            } else if (current != null && now - stableSince >= 250) {
                // Capture the reading position after the accessibility scroll has settled.
                return current
            }
            instrumentation.waitForIdleSync()
        } while (SystemClock.uptimeMillis() < deadline)
        throw AssertionError("The history did not settle on a visible reading anchor")
    }

    private fun radioIsSelected(tag: String): Boolean = AccessibilityNodeInfoCompat.wrap(node(tag)).isChecked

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

    private fun withPhone(
        store: TestPhoneSettings = TestPhoneSettings(),
        history: TestChatHistory = TestChatHistory(),
        test: (PhoneFixture) -> Unit
    ) {
        store.use {
            history.use {
                ActivityScenario.launch(ComponentActivity::class.java).use { test(PhoneFixture(it, store, history)) }
            }
        }
    }

    private class PhoneFixture(
        val scenario: ActivityScenario<ComponentActivity>,
        val store: TestPhoneSettings,
        val history: TestChatHistory
    ) {
        private val scheduler = TestCoroutineScheduler()
        val now = AtomicReference(ZonedDateTime.parse("2026-12-04T17:37:00Z"))
        val effects = mutableListOf<SoundEffect>()
        val effectVolumes = mutableListOf<Float>()
        val musicVolumes = mutableListOf<Float>()
        val gainsAtMusicStart = mutableListOf<Float>()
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
        lateinit var settings: PhoneSettingsViewModel
            private set
        val preferences get() = (settings.uiState.value as PhoneSettingsState.Ready).settings
        val messages get() = chat.uiState.value.messages

        private val chatFactory = viewModelFactory {
            initializer {
                var id = 0
                ChatViewModel(
                    now = { scheduler.currentTime },
                    newMessageId = { "phone-${++id}" },
                    dispatcher = StandardTestDispatcher(scheduler),
                    replyStickerExists = realReplyStickerValidator(InstrumentationRegistry.getInstrumentation().targetContext),
                    history = history.repository { scheduler.currentTime }
                )
            }
        }
        private val audioFactory = viewModelFactory {
            initializer {
                val music = object : MusicPlayer {
                    override fun prepare() { preparations++ }
                    override fun play() {
                        gainsAtMusicStart.add(musicVolumes.last())
                        plays++
                    }
                    override fun pause() { pauses++ }
                    override fun setVolume(volume: Float) { musicVolumes.add(volume) }
                    override fun release() = Unit
                }
                val sfx = object : SoundEffectPlayer {
                    override fun play(effect: SoundEffect, volume: Float): Boolean {
                        effectVolumes.add(volume)
                        return effects.add(effect)
                    }
                    override fun stopAll() = Unit
                    override fun release() = Unit
                }
                AudioSessionViewModel(JineAudioManager(music, ChatSoundCoordinator(sfx), focus))
            }
        }

        fun bind() = scenario.onActivity { activity ->
            chat = ViewModelProvider(activity, chatFactory)[ChatViewModel::class.java]
            session = ViewModelProvider(activity, audioFactory)[AudioSessionViewModel::class.java]
            settings = ViewModelProvider(activity, store.factory)[PhoneSettingsViewModel::class.java]
            val host = activity.bindPhoneAudio(session, settings)
            activity.onBackPressedDispatcher.addCallback(activity, object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() { systemBacks++ }
            })
            activity.setContent {
                CompositionLocalProvider(LocalChatAnimationSpec provides ChatAnimationSpec.Static) {
                    PchanSimulatorApp(chat, settings, audioHost = host, now = now::get)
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
