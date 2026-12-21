package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.QuizQuestion
import com.example.ui.components.GlassCard
import com.example.ui.components.MarkdownRichText
import com.example.ui.components.copyToClipboard
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldAccent
import com.example.util.FileHelper
import com.example.viewmodel.MainViewModel

@Composable
fun DocsScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val docs by viewModel.attachedDocs.collectAsStateWithLifecycle()
    val output by viewModel.docsOutput.collectAsStateWithLifecycle()
    val quiz by viewModel.docsQuiz.collectAsStateWithLifecycle()
    val isLoading by viewModel.isDocsLoading.collectAsStateWithLifecycle()
    val error by viewModel.docsError.collectAsStateWithLifecycle()
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()

    var question by remember { mutableStateOf("") }
    val selectedAnswers = remember(quiz) { mutableStateMapOf<Int, Int>() }

    // Zero-permission multi-file SAF document picker
    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach { uri ->
            FileHelper.readDocument(context, uri)?.let { viewModel.addDocument(it) }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("PDF & Document Intelligence", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Upload PDFs or TXT files to summarize, extract notes & generate quizzes",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                profile?.let { p ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (p.isPlanExpired || p.remainingChats == 0L) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "${p.remainingChats} left",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (p.isPlanExpired || p.remainingChats == 0L) MaterialTheme.colorScheme.onErrorContainer
                            else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        item {
            Button(
                onClick = { docPicker.launch(arrayOf("application/pdf", "text/plain", "text/markdown", "text/csv")) },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("upload_document_button")
            ) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Upload PDF / TXT Files")
            }
        }

        if (docs.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(docs, key = { it.name }) { doc ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    doc.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                IconButton(onClick = { viewModel.removeDocument(doc.name) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove ${doc.name}", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text("Quick Actions", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            val actions = listOf("Summarize", "Key Notes", "Explain Simply", "Key Facts", "Generate Quiz")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(actions) { action ->
                    FilterChip(
                        selected = false,
                        onClick = { viewModel.runDocsTask(action) },
                        leadingIcon = {
                            Icon(
                                if (action == "Generate Quiz") Icons.Rounded.Quiz else Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(action) }
                    )
                }
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    placeholder = { Text("Ask a question about your uploaded files…") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { viewModel.runDocsTask("Ask", question) },
                    enabled = question.isNotBlank() && !isLoading,
                    modifier = Modifier.height(54.dp)
                ) {
                    Text("Ask")
                }
            }
        }

        if (isLoading) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }

        if (error != null) {
            item {
                Text(error.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }

        if (output.isNotBlank()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Document Insights", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        IconButton(onClick = { copyToClipboard(context, "Notes", output) }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy notes", modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    MarkdownRichText(markdown = output)
                }
            }
        }

        if (quiz.isNotEmpty()) {
            item {
                val score = quiz.indices.count { selectedAnswers[it] == quiz[it].correctIndex }
                Text(
                    "Interactive Quiz (${selectedAnswers.size}/${quiz.size} answered • Score: $score)",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            itemsIndexed(quiz) { qIdx, q ->
                QuizCard(
                    index = qIdx,
                    question = q,
                    picked = selectedAnswers[qIdx],
                    onPick = { selectedAnswers[qIdx] = it }
                )
            }
        }
    }
}

@Composable
private fun QuizCard(
    index: Int,
    question: QuizQuestion,
    picked: Int?,
    onPick: (Int) -> Unit
) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text("Q${index + 1}. ${question.question}", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(10.dp))
        question.options.forEachIndexed { oIdx, opt ->
            val isChosen = picked == oIdx
            val isCorrect = oIdx == question.correctIndex
            val bg = when {
                picked == null -> MaterialTheme.colorScheme.surfaceContainer
                isCorrect -> EmeraldAccent.copy(alpha = 0.2f)
                isChosen -> CoralError.copy(alpha = 0.2f)
                else -> MaterialTheme.colorScheme.surfaceContainer
            }
            val border = when {
                picked == null -> MaterialTheme.colorScheme.outlineVariant
                isCorrect -> EmeraldAccent
                isChosen -> CoralError
                else -> MaterialTheme.colorScheme.outlineVariant
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = bg,
                border = BorderStroke(1.dp, border),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clickable { if (picked == null) onPick(oIdx) }
            ) {
                Text(
                    text = opt,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
        if (picked != null && question.explanation.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                question.explanation,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
