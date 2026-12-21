package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.GlassCard
import com.example.ui.components.copyToClipboard
import com.example.ui.theme.AmberCoin
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.IndigoGlow
import com.example.util.FileHelper
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.StudioImageState

@Composable
fun StudioScreen(viewModel: MainViewModel) {
    var selectedTab by remember { mutableIntStateOf(0) }
    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Image Studio") },
                icon = { Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Video Storyboard") },
                icon = { Icon(Icons.Rounded.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
        }

        if (selectedTab == 0) {
            ImageStudioTab(viewModel)
        } else {
            VideoStoryboardTab(viewModel)
        }
    }
}

@Composable
private fun ImageStudioTab(viewModel: MainViewModel) {
    val context = LocalContext.current
    val state by viewModel.studioImageState.collectAsStateWithLifecycle()
    val refBitmap by viewModel.studioRefBitmap.collectAsStateWithLifecycle()
    val history by viewModel.generatedImages.collectAsStateWithLifecycle()
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()

    var prompt by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("Text-to-Image") }
    var style by remember { mutableStateOf("Photorealistic") }
    var aspectRatio by remember { mutableStateOf("1:1") }
    var resolution by remember { mutableStateOf("1K") }

    val modes = listOf("Text-to-Image", "Image-to-Image", "Remove Background", "Enhance")
    val styles = listOf("Photorealistic", "Cyberpunk", "3D Render", "Anime", "Minimalist", "Watercolor")
    val ratios = listOf("1:1", "16:9", "9:16", "4:3", "3:4")
    val resolutions = listOf("1K", "2K")

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.setStudioReferenceBitmap(FileHelper.loadBitmapScaled(context, uri, 1280))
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
                Column {
                    Text("AI Image Studio", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Powered by Gemini Nano Banana 2.1",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                profile?.let { p ->
                    val expired = p.isPlanExpired
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (expired) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = if (expired) "Expired • ${p.remainingImages} left" else "${p.remainingImages} left",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (expired) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Result Canvas
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = CyanGlow.copy(alpha = 0.25f)
            ) {
                when (val s = state) {
                    is StudioImageState.Idle -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 10f)
                                .clip(RoundedCornerShape(14.dp))
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_studio_backdrop),
                                contentDescription = "Image studio canvas placeholder",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.35f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "Enter a prompt below to synthesize artwork",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    is StudioImageState.Loading -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(color = CyanGlow)
                            Spacer(Modifier.height(14.dp))
                            Text("Synthesizing image (may take 30–60s)…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    is StudioImageState.Success -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Image(
                                bitmap = s.bitmap.asImageBitmap(),
                                contentDescription = "Generated image: ${s.prompt}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { viewModel.saveBitmapToGallery(s.bitmap, s.prompt) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Save")
                                }
                                OutlinedButton(
                                    onClick = {
                                        viewModel.generateStudioImage(prompt.ifBlank { s.prompt }, style, aspectRatio, resolution, mode)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Regenerate")
                                }
                            }
                        }
                    }
                    is StudioImageState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Generation failed", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                            Text(s.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Controls
        item {
            Text("Mode", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(modes) { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { mode = m },
                        label = { Text(m) }
                    )
                }
            }
        }

        if (mode != "Text-to-Image") {
            item {
                OutlinedButton(
                    onClick = {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (refBitmap != null) "Change reference image (loaded)" else "Pick source image")
                }
            }
        }

        item {
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text("Describe your image or edit instruction") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_image_prompt")
            )
        }

        item {
            Text("Style", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(styles) { s ->
                    FilterChip(selected = style == s, onClick = { style = s }, label = { Text(s) })
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.weight(1.4f)) {
                    Text("Aspect Ratio", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ratios) { r ->
                            FilterChip(selected = aspectRatio == r, onClick = { aspectRatio = r }, label = { Text(r) })
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Size", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val canUse2K = profile?.canUse2K == true
                        resolutions.forEach { res ->
                            val locked = res == "2K" && !canUse2K
                            FilterChip(
                                selected = resolution == res,
                                onClick = { if (!locked) resolution = res else resolution = "1K" },
                                label = { Text(res) },
                                leadingIcon = if (locked) {
                                    { Icon(Icons.Rounded.Lock, contentDescription = "Requires Ultra plan", modifier = Modifier.size(14.dp), tint = AmberCoin) }
                                } else null
                            )
                        }
                    }
                }
            }
        }

        item {
            Button(
                onClick = { viewModel.generateStudioImage(prompt, style, aspectRatio, resolution, mode) },
                enabled = state !is StudioImageState.Loading,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("generate_image_button")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (state is StudioImageState.Loading) "Generating…" else "Generate Image")
            }
        }

        if (history.isNotEmpty()) {
            item {
                Text("Recent Creations", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(history, key = { it.id }) { item ->
                        val bmp = remember(item.localPath) { FileHelper.loadInternalBitmap(item.localPath) }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.width(148.dp)
                        ) {
                            Column {
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = item.prompt,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(108.dp)
                                    )
                                }
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(
                                        item.prompt,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${item.style} • ${item.aspectRatio}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun VideoStoryboardTab(viewModel: MainViewModel) {
    val context = LocalContext.current
    val shots by viewModel.storyboardShots.collectAsStateWithLifecycle()
    val isLoading by viewModel.isStoryboardLoading.collectAsStateWithLifecycle()
    val error by viewModel.storyboardError.collectAsStateWithLifecycle()
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()

    var concept by remember { mutableStateOf("") }
    var style by remember { mutableStateOf("Cinematic") }
    var duration by remember { mutableIntStateOf(16) }
    var aspect by remember { mutableStateOf("16:9") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, IndigoGlow.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = IndigoGlow, modifier = Modifier.size(20.dp))
                    Text(
                        "Direct cloud MP4 rendering is not provisioned in Firebase AI Logic yet. This studio generates real shot-by-shot AI video storyboards, camera moves, and voiceover scripts with Gemini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("AI Video Storyboard", style = MaterialTheme.typography.headlineSmall)
                profile?.let {
                    Text(
                        if (it.isPlanExpired) "Expired • ${it.remainingVideos} left" else "${it.remainingVideos} plans left",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (it.isPlanExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = concept,
                onValueChange = { concept = it },
                label = { Text("Describe your video concept") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Text("Style", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("Cinematic", "Anime Reel", "Product Ad", "Documentary", "Sci-Fi Trailer")) { s ->
                    FilterChip(selected = style == s, onClick = { style = s }, label = { Text(s) })
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Duration", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(12, 16, 24, 32).forEach { sec ->
                            FilterChip(selected = duration == sec, onClick = { duration = sec }, label = { Text("${sec}s") })
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("16:9", "9:16", "1:1").forEach { r ->
                    FilterChip(selected = aspect == r, onClick = { aspect = r }, label = { Text(r) })
                }
            }
        }

        item {
            Button(
                onClick = { viewModel.generateVideoStoryboard(concept, style, duration, aspect) },
                enabled = !isLoading,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Generating Storyboard…")
                } else {
                    Icon(Icons.Rounded.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Generate Shot-by-Shot Script")
                }
            }
        }

        if (error != null) {
            item {
                Text(error.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }

        items(shots, key = { it.shotNumber }) { shot ->
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("SHOT ${shot.shotNumber}  •  ${shot.timeRange}", style = MaterialTheme.typography.labelSmall, color = CyanGlow)
                    IconButton(onClick = {
                        copyToClipboard(context, "Shot ${shot.shotNumber}", "${shot.visualPrompt}\nCamera: ${shot.cameraMove}\nVO: ${shot.voiceover}")
                    }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy shot prompt", modifier = Modifier.size(18.dp))
                    }
                }
                Text(shot.visualPrompt, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(6.dp))
                Text("Camera: ${shot.cameraMove}", style = MaterialTheme.typography.bodySmall, color = IndigoGlow)
                Text("VO / Audio: ${shot.voiceover}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
