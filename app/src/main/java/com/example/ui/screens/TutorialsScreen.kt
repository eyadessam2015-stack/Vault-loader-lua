package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.FormatUtils
import com.example.data.TutorialVideo
import com.example.data.UiState
import com.example.data.VideoCategory
import com.example.ui.SoundKind
import com.example.ui.components.EmptyVaultCard
import com.example.ui.components.GlassCard
import com.example.ui.components.SecureVideoPlayer
import com.example.ui.components.StaggeredEnter
import com.example.ui.components.StatusPill
import com.example.ui.components.TelegramSupportCard
import com.example.ui.theme.ObsidianCardHigh

@Composable
fun TutorialsScreen(
    videosState: UiState<List<TutorialVideo>>,
    isAdmin: Boolean,
    onWatchVideo: (TutorialVideo) -> Unit,
    onOpenAdminVideos: () -> Unit,
    onCopyToast: (String) -> Unit,
    onSound: (SoundKind) -> Unit
) {
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf<VideoCategory?>(null) }
    var activeVideo by remember { mutableStateOf<TutorialVideo?>(null) }

    // Full inline player detail view
    val currentVideo = activeVideo
    if (currentVideo != null) {
        BackHandler { activeVideo = null }
        VideoPlayerDetailView(
            video = currentVideo,
            onBack = {
                onSound(SoundKind.TAP)
                activeVideo = null
            },
            onCopyToast = onCopyToast,
            onSound = onSound
        )
        return
    }

    val allVideos = (videosState as? UiState.Success)?.data ?: emptyList()
    val filtered = remember(allVideos, selectedCategory) {
        if (selectedCategory == null) allVideos
        else allVideos.filter { it.category.equals(selectedCategory!!.name, ignoreCase = true) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("tutorials_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Tutorial Streaming",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Watch step-by-step video guides uploaded by the owner.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = {
                        onSound(SoundKind.TAP)
                        selectedCategory = null
                    },
                    label = { Text("All") }
                )
                VideoCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = {
                            onSound(SoundKind.TAP)
                            selectedCategory = if (selectedCategory == cat) null else cat
                        },
                        label = { Text(cat.label) }
                    )
                }
            }
        }

        when (videosState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            is UiState.Error -> {
                item {
                    EmptyVaultCard(
                        icon = Icons.Default.VideoLibrary,
                        title = "Couldn't load tutorials",
                        subtitle = videosState.message
                    )
                }
            }
            is UiState.Success -> {
                if (filtered.isEmpty()) {
                    item {
                        EmptyVaultCard(
                            icon = Icons.Default.PlayCircle,
                            title = "No tutorial videos yet",
                            subtitle = if (isAdmin) {
                                "Publish your first HTTPS tutorial video in Admin → Video tab."
                            } else {
                                "Tutorials will appear here as soon as the owner uploads them. Reach out on @Eyad9123 for guidance."
                            },
                            actionLabel = if (isAdmin) "Upload Tutorial" else null,
                            onAction = if (isAdmin) onOpenAdminVideos else null
                        )
                    }
                } else {
                    itemsIndexed(filtered, key = { _, v -> v.id }) { idx, video ->
                        StaggeredEnter(delayMs = (idx * 40).coerceAtMost(200)) {
                            VideoTutorialCard(
                                video = video,
                                onPlay = {
                                    onSound(SoundKind.TAP)
                                    onWatchVideo(video)
                                    activeVideo = video
                                }
                            )
                        }
                    }
                }
            }
        }

        item {
            TelegramSupportCard(
                onOpenTelegram = {
                    onSound(SoundKind.TAP)
                    val ok = FormatUtils.openTelegram(context)
                    if (!ok) onCopyToast(context.getString(R.string.msg_telegram_copied))
                },
                onCopyHandle = {
                    onSound(SoundKind.TAP)
                    FormatUtils.copyToClipboard(context, "Telegram", FormatUtils.TELEGRAM_HANDLE)
                    onCopyToast(context.getString(R.string.msg_telegram_copied))
                }
            )
        }
    }
}

@Composable
private fun VideoTutorialCard(
    video: TutorialVideo,
    onPlay: () -> Unit
) {
    val category = VideoCategory.fromRaw(video.category)
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("video_card_${video.id}"),
        onClick = onPlay
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(ObsidianCardHigh)
            ) {
                if (video.thumbnailUrl.startsWith("https://")) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.img_tutorial_cover_1797670871594),
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color(0xBB090E17))
                            )
                        )
                )

                // Center Play Icon
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play tutorial",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(34.dp)
                    )
                }

                // Bottom metadata chips
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(category.label.uppercase(), MaterialTheme.colorScheme.secondary)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xCC090E17)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = video.durationLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (video.description.isNotBlank()) {
                    Text(
                        text = video.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.RemoveRedEye,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${video.viewCount} views",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (video.steps.isNotEmpty()) {
                        Text(
                            text = "• ${video.steps.size} steps",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoPlayerDetailView(
    video: TutorialVideo,
    onBack: () -> Unit,
    onCopyToast: (String) -> Unit,
    onSound: (SoundKind) -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("video_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to tutorials"
                )
            }
            Text(
                text = "Now Streaming",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        SecureVideoPlayer(videoUrl = video.videoUrl)

        Text(
            text = video.title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusPill(VideoCategory.fromRaw(video.category).label.uppercase(), MaterialTheme.colorScheme.secondary)
            StatusPill(video.durationLabel, MaterialTheme.colorScheme.primary, Icons.Default.Schedule)
            StatusPill("${video.viewCount} views", MaterialTheme.colorScheme.onSurfaceVariant, Icons.Default.RemoveRedEye)
        }

        if (video.description.isNotBlank()) {
            Text(
                text = video.description,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        OutlinedButton(
            onClick = {
                onSound(SoundKind.TAP)
                FormatUtils.openExternalHttpsUrl(context, video.videoUrl)
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("Open Stream Externally")
        }

        if (video.steps.isNotEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Step-by-Step Guide",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    video.steps.forEachIndexed { idx, step ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = step,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        TelegramSupportCard(
            onOpenTelegram = {
                onSound(SoundKind.TAP)
                val ok = FormatUtils.openTelegram(context)
                if (!ok) onCopyToast(context.getString(R.string.msg_telegram_copied))
            },
            onCopyHandle = {
                onSound(SoundKind.TAP)
                FormatUtils.copyToClipboard(context, "Telegram", FormatUtils.TELEGRAM_HANDLE)
                onCopyToast(context.getString(R.string.msg_telegram_copied))
            }
        )
        Spacer(Modifier.height(12.dp))
    }
}
