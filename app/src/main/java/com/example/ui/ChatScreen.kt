package com.example.ui

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AiModelOption
import com.example.data.ChatMessage
import com.example.data.Conversation
import com.example.ui.components.AnnouncementBanner
import com.example.ui.components.MarkdownRichText
import com.example.ui.components.copyToClipboard
import com.example.ui.theme.AmberCoin
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.IndigoGlow
import com.example.util.FileHelper
import com.example.viewmodel.MainViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val activeConvId by viewModel.activeConvId.collectAsStateWithLifecycle()
    val messages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val selectedModel by viewModel.selectedModel.collectAsStateWithLifecycle()
    val languageMode by viewModel.languageMode.collectAsStateWithLifecycle()
    val attachment by viewModel.chatAttachment.collectAsStateWithLifecycle()
    val isStreaming by viewModel.isChatStreaming.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingReplyText.collectAsStateWithLifecycle()
    val chatError by viewModel.chatError.collectAsStateWithLifecycle()
    val announcements by viewModel.announcements.collectAsStateWithLifecycle()
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    var showHistorySheet by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Conversation?>(null) }
    var renameText by remember { mutableStateOf("") }

    val listState = rememberLazyListState()

    // Text-to-Speech engine for voice responses
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        val engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = if (languageMode == "Hindi") Locale("hi", "IN") else Locale.US
            }
        }
        tts = engine
        onDispose { engine.shutdown() }
    }

    // Zero-permission Photo Picker
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            FileHelper.readDocument(context, uri)?.let { viewModel.setChatAttachment(it) }
        }
    }

    // Zero-permission SAF Document Picker (PDF/TXT)
    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            FileHelper.readDocument(context, uri)?.let { viewModel.setChatAttachment(it) }
        }
    }

    // System Voice Input Intent
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                inputText = if (inputText.isBlank()) spoken else "$inputText $spoken"
            }
        }
    }

    LaunchedEffect(messages.size, streamingText) {
        if (messages.isNotEmpty() || streamingText.isNotEmpty()) {
            listState.animateScrollToItem((messages.size + if (isStreaming) 1 else 0).coerceAtLeast(0))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header Controls: History, Model Switch, New Chat
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = { showHistorySheet = true },
                modifier = Modifier.testTag("chat_history_button")
            ) {
                Icon(Icons.Rounded.History, contentDescription = "Chat history")
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                AiModelOption.entries.forEach { opt ->
                    val unlocked = profile?.canUseModel(opt) ?: (opt == AiModelOption.FLASH_LITE)
                    FilterChip(
                        selected = selectedModel == opt,
                        onClick = { viewModel.selectModel(opt) },
                        label = {
                            Text(opt.shortLabel, style = MaterialTheme.typography.labelMedium)
                        },
                        leadingIcon = when {
                            !unlocked -> {
                                { Icon(Icons.Rounded.Lock, contentDescription = "Locked", modifier = Modifier.size(14.dp), tint = AmberCoin) }
                            }
                            selectedModel == opt -> {
                                { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp)) }
                            }
                            else -> null
                        }
                    )
                }
            }

            IconButton(
                onClick = { viewModel.startNewChat() },
                modifier = Modifier.testTag("new_chat_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "New conversation")
            }
        }

        // Language chips (English, Hinglish, Hindi) + Usage pill
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(listOf("English", "Hinglish", "Hindi")) { lang ->
                FilterChip(
                    selected = languageMode == lang,
                    onClick = {
                        viewModel.selectLanguage(lang)
                        tts?.language = if (lang == "Hindi") Locale("hi", "IN") else Locale.US
                    },
                    label = { Text(lang, style = MaterialTheme.typography.labelSmall) }
                )
            }
            item {
                profile?.let { p ->
                    val expired = p.isPlanExpired
                    Surface(
                        shape = CircleShape,
                        color = if (expired) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = if (expired) "Plan expired • ${p.remainingChats} left" else "${p.remainingChats} chats left",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (expired) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        if (isStreaming) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp))
        }

        // Messages List
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (messages.isEmpty() && !isStreaming) {
                item {
                    announcements.firstOrNull()?.let { ann ->
                        AnnouncementBanner(ann)
                        Spacer(Modifier.height(12.dp))
                    }
                    EmptyChatWelcome(
                        onPromptClick = { viewModel.sendChatMessage(it) }
                    )
                }
            }

            items(messages, key = { it.id.ifBlank { "${it.role}_${it.text.hashCode()}" } }) { msg ->
                val voiceUnlocked = profile?.canUseVoice == true
                MessageBubble(
                    message = msg,
                    voiceUnlocked = voiceUnlocked,
                    onCopy = { copyToClipboard(context, "Reply", msg.text) },
                    onSpeak = {
                        if (voiceUnlocked) {
                            tts?.speak(msg.text.take(2000), TextToSpeech.QUEUE_FLUSH, null, "aether_tts")
                        } else {
                            viewModel.notifyFeatureLocked("Upgrade to Pro or Ultra to unlock Voice Replies.")
                        }
                    },
                    onRegenerate = if (msg.role == "model" && msg == messages.lastOrNull()) {
                        { viewModel.regenerateLastResponse() }
                    } else null
                )
            }

            if (isStreaming) {
                item {
                    val liveText = streamingText.ifBlank { "Thinking…" }
                    MessageBubble(
                        message = ChatMessage(role = "model", text = liveText),
                        voiceUnlocked = false,
                        onCopy = {},
                        onSpeak = {},
                        onRegenerate = null
                    )
                }
            }

            if (chatError != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = chatError.orEmpty(),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        // Attachment chip preview
        AnimatedVisibility(visible = attachment != null) {
            attachment?.let { doc ->
                Surface(
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Attached: ${doc.name}",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.setChatAttachment(null) }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove attachment", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Composer Bar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                IconButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = "Attach image")
                }
                IconButton(
                    onClick = { docPicker.launch(arrayOf("application/pdf", "text/plain")) }
                ) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = "Attach PDF or text")
                }
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Ask Aether AI…") },
                    maxLines = 4,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_prompt_input")
                )
                val voiceUnlocked = profile?.canUseVoice == true
                IconButton(
                    onClick = {
                        if (!voiceUnlocked) {
                            viewModel.notifyFeatureLocked("Upgrade to Pro or Ultra to unlock Voice Input.")
                            return@IconButton
                        }
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (languageMode == "Hindi") "hi-IN" else "en-IN")
                        }
                        try {
                            voiceLauncher.launch(intent)
                        } catch (_: Exception) {
                        }
                    }
                ) {
                    Icon(
                        if (voiceUnlocked) Icons.Rounded.Mic else Icons.Rounded.Lock,
                        contentDescription = if (voiceUnlocked) "Voice input" else "Voice input requires Pro or Ultra",
                        tint = if (voiceUnlocked) MaterialTheme.colorScheme.onSurface else AmberCoin
                    )
                }
                if (isStreaming) {
                    IconButton(
                        onClick = { viewModel.stopChatGeneration() },
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.error, CircleShape)
                            .testTag("stop_generation_button")
                    ) {
                        Icon(
                            Icons.Rounded.Stop,
                            contentDescription = "Stop generation",
                            tint = MaterialTheme.colorScheme.onError
                        )
                    }
                } else {
                    IconButton(
                        onClick = {
                            val toSend = inputText
                            inputText = ""
                            viewModel.sendChatMessage(toSend)
                        },
                        enabled = inputText.isNotBlank(),
                        modifier = Modifier
                            .background(
                                if (inputText.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                                CircleShape
                            )
                            .testTag("send_chat_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send message",
                            tint = if (inputText.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    // History Bottom Sheet with Search, Rename, Delete
    if (showHistorySheet) {
        var searchQuery by remember { mutableStateOf("") }
        val filtered = conversations.filter {
            searchQuery.isBlank() || it.title.contains(searchQuery, ignoreCase = true) ||
                it.lastMessagePreview.contains(searchQuery, ignoreCase = true)
        }
        ModalBottomSheet(onDismissRequest = { showHistorySheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Conversations", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("Search chats…") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (filtered.isEmpty()) {
                    Text(
                        "No saved chats yet. Start a conversation to save it here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filtered, key = { it.id }) { conv ->
                            val isSelected = conv.id == activeConvId
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.selectConversation(conv.id)
                                        showHistorySheet = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            conv.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            conv.lastMessagePreview.ifBlank { "${conv.messageCount} messages" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = {
                                        renameTarget = conv
                                        renameText = conv.title
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Rename chat", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { viewModel.deleteConversation(conv.id) }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete chat",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename conversation") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("Title") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.renameConversation(target.id, renameText)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun EmptyChatWelcome(onPromptClick: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .clip(RoundedCornerShape(22.dp))
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_hero_aether),
                contentDescription = "Aether AI studio wave",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(18.dp)
            ) {
                Text(
                    "Ask anything in English, Hindi or Hinglish",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    "Upload images or PDFs right from the composer",
                    style = MaterialTheme.typography.bodySmall,
                    color = CyanGlow
                )
            }
        }
        val starters = listOf(
            "Explain REST API vs GraphQL in simple Hinglish",
            "Write a clean Python FastAPI starter with error handling",
            "Create a 7-day study roadmap for Data Structures & SQL",
            "Mujhe startup pitch deck ke 8 slides ka outline do"
        )
        starters.forEach { prompt ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPromptClick(prompt) }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = IndigoGlow, modifier = Modifier.size(18.dp))
                    Text(prompt, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    voiceUnlocked: Boolean,
    onCopy: () -> Unit,
    onSpeak: () -> Unit,
    onRegenerate: (() -> Unit)?
) {
    val isUser = message.role == "user"
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            color = if (isUser) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(
                1.dp,
                if (isUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.widthIn(max = 520.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!message.attachmentLabel.isNullOrBlank()) {
                    Text(
                        text = "📎 ${message.attachmentLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (isUser) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                } else {
                    MarkdownRichText(markdown = message.text)
                }
            }
        }
        if (!isUser && message.text != "Thinking…") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onCopy) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy response", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onSpeak) {
                    Icon(
                        if (voiceUnlocked) Icons.Rounded.VolumeUp else Icons.Rounded.Lock,
                        contentDescription = if (voiceUnlocked) "Read aloud" else "Voice replies require Pro/Ultra",
                        modifier = Modifier.size(18.dp),
                        tint = if (voiceUnlocked) MaterialTheme.colorScheme.onSurface else AmberCoin
                    )
                }
                if (onRegenerate != null) {
                    IconButton(onClick = onRegenerate) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Regenerate response", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
