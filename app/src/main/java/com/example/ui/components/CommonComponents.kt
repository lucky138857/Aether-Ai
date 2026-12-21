package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Announcement
import com.example.data.PlanTier
import com.example.ui.theme.AmberCoin
import com.example.ui.theme.CodeBgDark
import com.example.ui.theme.CodeBorderDark
import com.example.ui.theme.CodeComment
import com.example.ui.theme.CodeKeyword
import com.example.ui.theme.CodeNumber
import com.example.ui.theme.CodeString
import com.example.ui.theme.CodeType
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.IndigoGlow
import com.example.ui.theme.JetBrainsMonoFontFamily

fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}

@Composable
fun AetherBrandMark(size: Dp = 36.dp) {
    Image(
        painter = painterResource(id = R.drawable.img_app_icon_src),
        contentDescription = "Aether AI logo",
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(listOf(CyanGlow.copy(alpha = 0.6f), IndigoGlow.copy(alpha = 0.6f))),
                shape = RoundedCornerShape(size * 0.28f)
            )
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun PlanBadge(plan: PlanTier, isGifted: Boolean = false) {
    val color = when {
        isGifted -> EmeraldAccent
        plan == PlanTier.ULTRA -> CyanGlow
        plan == PlanTier.PRO -> IndigoGlow
        plan == PlanTier.STARTER -> AmberCoin
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = CircleShape,
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = if (isGifted) "${plan.displayName} • GIFT" else plan.displayName.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun UsageMeter(
    label: String,
    used: Long,
    limit: Long,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val progress = if (limit <= 0L) 1f else (used.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = "$used / $limit",
                style = MaterialTheme.typography.labelSmall,
                color = if (used >= limit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(CircleShape),
            color = if (used >= limit) MaterialTheme.colorScheme.error else accent,
            trackColor = accent.copy(alpha = 0.14f)
        )
    }
}

@Composable
fun AnnouncementBanner(announcement: Announcement) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Campaign,
                contentDescription = "Announcement",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = announcement.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = announcement.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private data class MdBlock(val isCode: Boolean, val lang: String, val content: String)

private fun splitMarkdownBlocks(raw: String): List<MdBlock> {
    val result = mutableListOf<MdBlock>()
    val regex = Regex("```([a-zA-Z0-9_+#-]*)[\\r\\n]+([\\s\\S]*?)```")
    var cursor = 0
    for (match in regex.findAll(raw)) {
        if (match.range.first > cursor) {
            val textPart = raw.substring(cursor, match.range.first).trim()
            if (textPart.isNotEmpty()) result.add(MdBlock(false, "", textPart))
        }
        result.add(MdBlock(true, match.groupValues[1].ifBlank { "code" }, match.groupValues[2].trimEnd()))
        cursor = match.range.last + 1
    }
    if (cursor < raw.length) {
        val tail = raw.substring(cursor).trim()
        if (tail.isNotEmpty()) result.add(MdBlock(false, "", tail))
    }
    if (result.isEmpty() && raw.isNotBlank()) {
        result.add(MdBlock(false, "", raw))
    }
    return result
}

private fun highlightCode(code: String): AnnotatedString {
    val keywords = setOf(
        "fun", "val", "var", "class", "object", "interface", "return", "if", "else", "when", "for", "while",
        "def", "import", "from", "as", "try", "except", "finally", "async", "await", "const", "let", "function",
        "export", "default", "SELECT", "FROM", "WHERE", "INSERT", "UPDATE", "DELETE", "CREATE", "TABLE", "JOIN",
        "int", "float", "double", "char", "void", "struct", "include", "using", "namespace", "std", "true", "false", "null", "None"
    )
    return buildAnnotatedString {
        append(code)
        // Strings
        Regex("\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'").findAll(code).forEach {
            addStyle(SpanStyle(color = CodeString), it.range.first, it.range.last + 1)
        }
        // Numbers
        Regex("\\b\\d+(?:\\.\\d+)?\\b").findAll(code).forEach {
            addStyle(SpanStyle(color = CodeNumber), it.range.first, it.range.last + 1)
        }
        // Keywords
        Regex("\\b[A-Za-z_][A-Za-z0-9_]*\\b").findAll(code).forEach { m ->
            val word = m.value
            if (word in keywords) {
                addStyle(SpanStyle(color = CodeKeyword, fontWeight = FontWeight.SemiBold), m.range.first, m.range.last + 1)
            } else if (word.first().isUpperCase() && word.length > 1) {
                addStyle(SpanStyle(color = CodeType), m.range.first, m.range.last + 1)
            }
        }
        // Single-line comments (// or #)
        Regex("(?m)(//.*$|#.*$)").findAll(code).forEach {
            addStyle(SpanStyle(color = CodeComment, fontStyle = FontStyle.Italic), it.range.first, it.range.last + 1)
        }
    }
}

private fun formatInlineMarkdown(text: String, primaryTint: Color): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("**", i) -> {
                    val end = text.indexOf("**", i + 2)
                    if (end > i + 2) {
                        val start = length
                        append(text.substring(i + 2, end))
                        addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, length)
                        i = end + 2
                    } else {
                        append(text[i]); i++
                    }
                }
                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end > i + 1) {
                        val start = length
                        append(text.substring(i + 1, end))
                        addStyle(
                            SpanStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                color = primaryTint,
                                background = primaryTint.copy(alpha = 0.12f)
                            ),
                            start,
                            length
                        )
                        i = end + 1
                    } else {
                        append(text[i]); i++
                    }
                }
                else -> {
                    append(text[i]); i++
                }
            }
        }
    }
}

@Composable
fun SyntaxCodeBlock(language: String, code: String) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CodeBgDark)
            .border(1.dp, CodeBorderDark, RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0E1626))
                .padding(start = 14.dp, end = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = language.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = CyanGlow
            )
            IconButton(
                onClick = {
                    copyToClipboard(context, "Code", code)
                    copied = true
                }
            ) {
                Icon(
                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                    contentDescription = "Copy code",
                    tint = if (copied) EmeraldAccent else Color(0xFF94A3B8),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(14.dp)
        ) {
            Text(
                text = remember(code) { highlightCode(code) },
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFE2E8F0)
            )
        }
    }
}

@Composable
fun MarkdownRichText(
    markdown: String,
    textColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val blocks = remember(markdown) { splitMarkdownBlocks(markdown) }
    val primary = MaterialTheme.colorScheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        blocks.forEach { block ->
            if (block.isCode) {
                SyntaxCodeBlock(language = block.lang, code = block.content)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    block.content.lines().forEach { line ->
                        val trimmed = line.trimStart()
                        when {
                            trimmed.startsWith("### ") -> Text(
                                text = formatInlineMarkdown(trimmed.removePrefix("### "), primary),
                                style = MaterialTheme.typography.titleSmall,
                                color = textColor
                            )
                            trimmed.startsWith("## ") -> Text(
                                text = formatInlineMarkdown(trimmed.removePrefix("## "), primary),
                                style = MaterialTheme.typography.titleMedium,
                                color = textColor
                            )
                            trimmed.startsWith("# ") -> Text(
                                text = formatInlineMarkdown(trimmed.removePrefix("# "), primary),
                                style = MaterialTheme.typography.headlineSmall,
                                color = textColor
                            )
                            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("•", color = primary, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = formatInlineMarkdown(trimmed.drop(2), primary),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = textColor
                                )
                            }
                            else -> Text(
                                text = formatInlineMarkdown(line, primary),
                                style = MaterialTheme.typography.bodyMedium,
                                color = textColor
                            )
                        }
                    }
                }
            }
        }
    }
}
