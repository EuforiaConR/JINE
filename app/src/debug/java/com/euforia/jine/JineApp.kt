package com.euforia.jine

import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.euforia.jine.core.assets.JineAssets
import com.euforia.jine.core.audio.JineAudioManager
import com.euforia.jine.core.localization.JineLanguageManager
import com.euforia.jine.core.localization.ProvideLocalizedResources
import com.euforia.jine.core.localization.localizedStringResource
import com.euforia.jine.data.model.dialogue.DialogueDefinition
import com.euforia.jine.data.repository.DialogueContentException
import com.euforia.jine.data.repository.DialogueRepository
import com.euforia.jine.ui.screens.ChatScreen
import com.euforia.jine.ui.screens.ChatUiState
import com.euforia.jine.ui.screens.ChatViewModel
import com.euforia.jine.ui.screens.CommunicationState
import com.euforia.jine.ui.screens.rememberStickerCatalogs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun JineApp(
    chat: ChatViewModel,
    audioHost: JineAudioManager.Host? = null,
    loadDialogue: (Context) -> DialogueDefinition = { DialogueRepository.load(it, JineAssets.Dialogues.STREAM_DEMO) },
    loadStickerDialogue: (Context) -> DialogueDefinition = { DialogueRepository.load(it, JineAssets.Dialogues.AME_STICKERS_DEMO) },
    language: String = JineLanguageManager.DEFAULT_LANGUAGE,
    onClose: (() -> Unit)? = null
) {
    val chatState by chat.uiState.collectAsStateWithLifecycle()
    if (!chatState.historyStatus.isReady) {
        ChatScreen(chat, language = language, audioHost = audioHost, onClose = onClose)
        return
    }

    val context = LocalContext.current.applicationContext
    val catalogs = rememberStickerCatalogs()
    val chatScreenState = rememberSaveableStateHolder()
    var showAmeDemo by remember { mutableStateOf(false) }
    var streamAttempt by remember { mutableIntStateOf(0) }
    var stickerAttempt by remember { mutableIntStateOf(0) }
    val stream by rememberDebugDialogue(context, streamAttempt, loadDialogue)
    val stickerDialogue by rememberDebugDialogue(context, stickerAttempt, loadStickerDialogue)

    if (showAmeDemo) {
        AmeStickerDemo(catalogs, audioHost, initialLanguage = language, onClose = { showAmeDemo = false })
        return
    }

    ProvideLocalizedResources(language) {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            Box(Modifier.weight(1f)) {
                chatScreenState.SaveableStateProvider("real-chat") {
                    ChatScreen(chat, language = language, audioHost = audioHost, catalogs = catalogs, onClose = onClose)
                }
            }
            Row(Modifier.fillMaxWidth()) {
                DebugDialogueButton(
                    result = stream,
                    readyLabel = localizedStringResource(R.string.debug_stream_demo),
                    loadingLabel = localizedStringResource(R.string.debug_stream_loading),
                    retryLabel = localizedStringResource(R.string.debug_stream_retry),
                    onStart = chat::requestDialogue,
                    onRetry = { streamAttempt++ },
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { if (chat.uiState.value.canOpenAmeDemo) showAmeDemo = true },
                    enabled = chatState.canOpenAmeDemo,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(localizedStringResource(R.string.debug_ame_stickers_demo))
                }
            }
            DebugDialogueButton(
                result = stickerDialogue,
                readyLabel = localizedStringResource(R.string.debug_sticker_dialogue_demo),
                loadingLabel = localizedStringResource(R.string.debug_sticker_dialogue_loading),
                retryLabel = localizedStringResource(R.string.debug_sticker_dialogue_retry),
                onStart = chat::requestDialogue,
                onRetry = { stickerAttempt++ },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun rememberDebugDialogue(
    context: Context,
    attempt: Int,
    load: (Context) -> DialogueDefinition
) = produceState<Result<DialogueDefinition>?>(null, context, attempt) {
    value = null
    value = withContext(Dispatchers.IO) {
        try {
            Result.success(load(context))
        } catch (error: DialogueContentException) {
            Log.e("JineDialogue", "Could not load the debug dialogue", error)
            Result.failure(error)
        }
    }
}

@Composable
private fun DebugDialogueButton(
    result: Result<DialogueDefinition>?,
    readyLabel: String,
    loadingLabel: String,
    retryLabel: String,
    onStart: (DialogueDefinition) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val definition = result?.getOrNull()
    TextButton(
        onClick = { if (definition != null) onStart(definition) else onRetry() },
        enabled = result != null,
        modifier = modifier
    ) {
        Text(when {
            result == null -> loadingLabel
            definition == null -> retryLabel
            else -> readyLabel
        })
    }
}

private val ChatUiState.canOpenAmeDemo: Boolean
    get() = canSendSticker && communicationState == CommunicationState.AVAILABLE
