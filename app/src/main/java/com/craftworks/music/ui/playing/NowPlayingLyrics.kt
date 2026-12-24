package com.craftworks.music.ui.playing

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.craftworks.music.R
import com.craftworks.music.data.model.LyricSource
import com.craftworks.music.data.model.LyricsAgentType
import com.craftworks.music.data.providers.media.local.LocalMediaProvider
import com.craftworks.music.data.repository.LyricsState
import com.craftworks.music.managers.MediaProviderManager
import com.craftworks.music.managers.settings.AppearanceSettingsManager
import com.craftworks.music.managers.settings.MediaProviderSettingsManager
import com.craftworks.music.chords.isWordless
import com.craftworks.music.chords.wordSynced
import com.craftworks.music.ui.playing.lyrics.PassageChords
import com.craftworks.music.ui.playing.lyrics.SyncedLyricItem
import com.craftworks.music.ui.playing.lyrics.WordSyncedLyricItem
import com.gigamole.composefadingedges.FadingEdgesGravity
import com.gigamole.composefadingedges.content.FadingEdgesContentType
import com.gigamole.composefadingedges.content.scrollconfig.FadingEdgesScrollConfig
import com.gigamole.composefadingedges.verticalFadingEdges
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LyricsView(
    color: Color,
    isLandscape: Boolean = false,
    mediaController: MediaController?,
    paddingValues: PaddingValues = PaddingValues(),
    onRefreshLyrics: () -> Unit = {},
) {
    val lyrics = LyricsState.lyrics.collectAsStateWithLifecycle().value ?: return

    val loading by LyricsState.loading.collectAsStateWithLifecycle()
    var isRefreshing by remember { mutableStateOf(false) }

    val appearanceSettingsManager = AppearanceSettingsManager(LocalContext.current)

    val useBlur by appearanceSettingsManager.nowPlayingLyricsBlurFlow.collectAsState(
        true
    )
    val lyricsAnimationSpeed by appearanceSettingsManager.lyricsAnimationSpeedFlow.collectAsState(
        100
    )
    val lyricsAlignment by appearanceSettingsManager.nowPlayingLyricsAlignment.collectAsStateWithLifecycle(
        NowPlayingAlignment.CENTER
    )
    val lyricsAutoscroll by appearanceSettingsManager.lyricsAutoScroll.collectAsStateWithLifecycle(
        true
    )
    val lyricsRecenter by appearanceSettingsManager.lyricsRecenterAfterScroll.collectAsStateWithLifecycle(
        true
    )
    val lyricsWordBounce by appearanceSettingsManager.lyricsBounce.collectAsStateWithLifecycle(
        true
    )

    // State holding the current position
    var currentPositionLyrics by remember {
        mutableIntStateOf(mediaController?.currentPosition?.toInt() ?: 0)
    }
    var currentPositionScroll by remember {
        mutableIntStateOf(mediaController?.currentPosition?.toInt() ?: 0)
    }

    // the speed the song plays at, slowed down in a jam, which the lyrics' timing follows
    var playbackSpeed by remember(mediaController) { mutableFloatStateOf(mediaController?.playbackParameters?.speed ?: 1f) }

    val currentLyricIndex = remember { mutableIntStateOf(-1) }
    var lastScrolledIndex by remember { mutableIntStateOf(-2) }

    val state = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    // whether the current line shows, which alone the lines' blur needs
    val currentVisible by state.rememberShowing { currentLyricIndex.intValue }

    var scrollOffset = dpToPx(128)
    val interludeHeight = dpToPx(48)

    var userScrolled by remember { mutableStateOf(false) }
    val isDragged by state.interactionSource.collectIsDraggedAsState()

    LaunchedEffect(isDragged) {
        if (state.isScrollInProgress) {
            userScrolled = true
        }
    }

    val chords = lyrics.chords
    val chordsByLine = remember(chords) { chords.filter { it.line != null }.groupBy { it.line!! } }

    val lineTimestamps = remember (lyrics) {
        lyrics.lines.asSequence()
            .flatMap { lyric ->
                val timestamps = mutableListOf(lyric.startMs)
                lyric.endMs?.let { timestamps.add(it) }
                lyric.lines.forEach { line ->
                    line.words?.forEach { word ->
                        timestamps.add(word.startMs)
                        //word.endMs?.let { timestamps.add(it) }
                    }
                }
                timestamps
            }
            .distinct()
            .sorted()
            .toList()
    }
    // the position also follows the chords, which the scroll does not need
    val positionTimestamps = remember(lineTimestamps, chords) {
        (lineTimestamps + chords.map { it.atMs.toInt() }).distinct().sorted()
    }

    // Update current position only each lyrics change.
    LaunchedEffect(mediaController, lyrics) {
        if (mediaController == null)
            return@LaunchedEffect

        var lyricsTrackingJob: Job? = null
        var scrollTrackingJob: Job? = null

        if (mediaController.isPlaying) {
            lyricsTrackingJob = launch {
                var position = mediaController.currentPosition.toInt()
                currentPositionLyrics = position

                while (isActive) {
                    position = mediaController.currentPosition.toInt()
                    currentPositionLyrics = position
                    delay(getNextUpdateDelay(position, positionTimestamps, playbackSpeed).milliseconds)
                }
            }

            scrollTrackingJob = launch {
                var position = mediaController.currentPosition.toInt() + (lyricsAnimationSpeed * playbackSpeed).toInt()
                currentPositionScroll = position

                while (isActive) {
                    position = mediaController.currentPosition.toInt() + (lyricsAnimationSpeed * playbackSpeed).toInt()
                    currentPositionScroll = position
                    delay(getNextUpdateDelay(position, lineTimestamps, playbackSpeed).milliseconds)
                }
            }
        }

        val listener = object : Player.Listener {
            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                playbackSpeed = playbackParameters.speed
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                super.onIsPlayingChanged(isPlaying)
                if (isPlaying) {
                    if (lyricsTrackingJob?.isActive == true) return
                    if (scrollTrackingJob?.isActive == true) return

                    lyricsTrackingJob = launch {
                        var position = mediaController.currentPosition.toInt()
                        currentPositionLyrics = position

                        while (isActive) {
                            position = mediaController.currentPosition.toInt()
                            currentPositionLyrics = position
                            delay(getNextUpdateDelay(position, positionTimestamps, playbackSpeed).milliseconds)
                        }
                    }

                    scrollTrackingJob = launch {
                        var position = mediaController.currentPosition.toInt() + (lyricsAnimationSpeed * playbackSpeed).toInt() / 2
                        currentPositionScroll = position

                        while (isActive) {
                            position = mediaController.currentPosition.toInt() + (lyricsAnimationSpeed * playbackSpeed).toInt() / 2
                            currentPositionScroll = position
                            delay(getNextUpdateDelay(position, lineTimestamps, playbackSpeed).milliseconds)
                        }
                    }
                } else {
                    lyricsTrackingJob?.cancel()
                    scrollTrackingJob?.cancel()
                }
            }
        }

        mediaController.addListener(listener)
        try { awaitCancellation() }
        finally { mediaController.removeListener(listener) }
    }

    // Lyrics index update
    LaunchedEffect(currentPositionLyrics, lyrics) {
        val newCurrentLyricIndex =
            lyrics.lines.indexOfFirst { it.startMs > currentPositionLyrics }
                .takeIf { it >= 0 } ?: lyrics.lines.size

        val targetIndex = (newCurrentLyricIndex - 1).coerceAtLeast(-1)

        if (targetIndex != currentLyricIndex.intValue) {
            currentLyricIndex.intValue = targetIndex
        }
    }

    // Lyrics scrolling
    LaunchedEffect(currentPositionScroll, lyrics) {
        val newCurrentLyricIndex =
            lyrics.lines.indexOfFirst { it.startMs > currentPositionScroll }
                .takeIf { it >= 0 } ?: lyrics.lines.size

        val targetIndex = (newCurrentLyricIndex - 1).coerceAtLeast(-1)

        if (targetIndex != lastScrolledIndex) {
            lastScrolledIndex = targetIndex

            if (lyricsRecenter || !(!lyricsRecenter && userScrolled)) {
                coroutineScope.launch {
                    val targetItemAfter =
                        state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }

                    if (targetItemAfter != null) {
                        var finalScrollDelta = targetItemAfter.offset - scrollOffset

                        // an interlude's dots fold away once past; a passage's chords stay
                        val previous = (targetIndex - 1).coerceAtLeast(0)
                        if (lyrics.lines[previous].isWordless() && chordsByLine[previous] == null)
                            finalScrollDelta -= interludeHeight

                        state.animateScrollBy(
                            value = finalScrollDelta.toFloat(),
                            animationSpec = tween(lyricsAnimationSpeed, 0,
                                CubicBezierEasing(0.5f, 0.5f, 0.2f, 1f)
                            )
                        )
                    } else
                        state.animateScrollToItem(
                            index = targetIndex.coerceAtLeast(0),
                            scrollOffset = -scrollOffset
                        )
                }
            }
        }
    }

    // Plain lyrics scrolling
    var plainLyricsViewportHeightPx by remember { mutableFloatStateOf(0f) }
    var plainLyricsItemHeightPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(mediaController, lyrics, plainLyricsItemHeightPx, plainLyricsViewportHeightPx) {
        if (lyrics.lines.size == 1 && lyricsAutoscroll) {
            val updateIntervalMs = 500L

            while (isActive) {
                if (mediaController?.isPlaying == true) {
                    val totalDuration = mediaController.duration
                    val position = mediaController.currentPosition

                    val maxScroll = (plainLyricsItemHeightPx - plainLyricsViewportHeightPx).coerceAtLeast(0f)
                    val currentScrollPx = state.firstVisibleItemScrollOffset.toFloat()

                    val remainingDuration = totalDuration - position
                    val remainingScroll = maxScroll - currentScrollPx

                    if (remainingDuration > 0 && maxScroll > 0f) {
                        val speedPxPerMs = remainingScroll / remainingDuration.toFloat()

                        val delta = speedPxPerMs * updateIntervalMs

                        if (abs(delta) > 0.5f) {
                            launch {
                                state.animateScrollBy(
                                    value = delta,
                                    animationSpec = tween(updateIntervalMs.toInt(), 0, LinearEasing)
                                )
                            }
                        }
                    }
                }
                delay(updateIntervalMs.milliseconds)
            }
        }
    }

    val agentAlignment = remember(lyrics.agents, lyricsAlignment) {
        val opposite = when (lyricsAlignment) {
            NowPlayingAlignment.LEFT -> NowPlayingAlignment.RIGHT
            NowPlayingAlignment.RIGHT -> NowPlayingAlignment.LEFT
            NowPlayingAlignment.CENTER -> NowPlayingAlignment.RIGHT
        }

        var preferredTaken = false
        var oppositeTaken = false

        lyrics.agents.associate { agent ->
            val alignment = when (agent.type) {
                LyricsAgentType.GROUP -> NowPlayingAlignment.CENTER
                else -> when {
                    !preferredTaken -> { preferredTaken = true; lyricsAlignment }
                    !oppositeTaken -> { oppositeTaken = true; opposite }
                    else -> if (lyricsAlignment == NowPlayingAlignment.CENTER)
                                NowPlayingAlignment.LEFT
                            else
                                NowPlayingAlignment.CENTER
                }
            }
            agent.id to alignment
        }
    }

    Crossfade(
        loading
    ) {
        if (it) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                LoadingIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = color
                )
            }
        } else {
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = {
                    if (mediaController?.currentMediaItem != null) {
                        isRefreshing = true
                        try {
                            onRefreshLyrics()
                        } finally {
                            isRefreshing = false
                        }
                    }
                },
                modifier = if (isLandscape) {
                    Modifier
                        .widthIn(min = 256.dp)
                        .fillMaxHeight()
                } else {
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                }
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .semantics { testTagsAsResourceId = true }
                        .onSizeChanged { size ->
                            scrollOffset = (size.height * 0.2f).toInt()
                            plainLyricsViewportHeightPx = size.height.toFloat()
                        }
                        .verticalFadingEdges(
                            FadingEdgesContentType.Dynamic.Lazy.List(
                                FadingEdgesScrollConfig.Dynamic(),
                                state
                            ),
                            FadingEdgesGravity.All,
                            96.dp
                        ),
                    verticalArrangement = Arrangement.Top,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    contentPadding = PaddingValues(vertical = 32.dp),
                    state = state,
                ) {
                    // synced lyrics in one line too, when they have chords, which only this draws
                    if (lyrics.lines.size > 1 || lyrics.chords.isNotEmpty()) {
                        itemsIndexed(
                            lyrics.lines,
                            key = { index, lyric -> "${index}:${lyric.startMs}" }
                        ) { index, lyric ->
                            val alignment = agentAlignment[lyric.agentId] ?: lyricsAlignment
                            val passage = chordsByLine[index]?.takeIf { lyric.isWordless() }
                            val seekHere = {
                                mediaController?.seekTo(lyric.startMs.toLong())
                                currentPositionLyrics = lyric.startMs
                                currentPositionScroll = lyric.startMs
                                userScrolled = false
                            }

                            if (passage != null) {
                                PassageChords(
                                    chords = passage,
                                    // the chord playing, while the passage is: it alone redraws it
                                    playing = if (index != currentLyricIndex.intValue) -1
                                        else passage.indexOfLast { it.atMs <= currentPositionLyrics },
                                    isCurrent = index == currentLyricIndex.intValue,
                                    color = color,
                                    alignment = alignment,
                                    lyricsAnimationSpeed = lyricsAnimationSpeed,
                                    onClick = seekHere
                                )
                            } else if (lyric.wordSynced()) {
                                WordSyncedLyricItem(
                                    lyric = lyric,
                                    index = index,
                                    currentLyricIndex = currentLyricIndex.intValue,
                                    currentPosition = currentPositionLyrics,
                                    useBlur = useBlur,
                                    useWordBounce = lyricsWordBounce,
                                    playbackSpeed = playbackSpeed,
                                    currentVisible = currentVisible,
                                    color = color,
                                    lyricsAnimationSpeed = lyricsAnimationSpeed,
                                    lyricsAlignment = alignment,
                                    chords = chordsByLine[index],
                                    onClick = seekHere
                                )
                            } else {
                                SyncedLyricItem(
                                    lyric = lyric,
                                    index = index,
                                    currentLyricIndex = currentLyricIndex.intValue,
                                    useBlur = useBlur,
                                    currentVisible = currentVisible,
                                    color = color,
                                    lyricsAnimationSpeed = lyricsAnimationSpeed,
                                    lyricsAlignment = alignment,
                                    chords = chordsByLine[index],
                                    onClick = seekHere
                                )
                            }
                        }
                        item {
                            val provider by MediaProviderManager.currentProvider.collectAsStateWithLifecycle()
                            val url = when (lyrics.source) {
                                LyricSource.MEDIA_PROVIDER -> {
                                    stringResource(provider?.providerName ?: androidx.media3.session.R.string.error_message_bad_value)
                                }
                                LyricSource.LRCLIB -> MediaProviderSettingsManager(LocalContext.current).lrcLibEndpointFlow.collectAsStateWithLifecycle("https://lrclib.net").value
                                LyricSource.LRCRED -> "https://lrc.red"
                                LyricSource.UNISON -> lyrics.credit?.songUrl ?: "https://unison.betterlyrics.org"
                                LyricSource.NETEASE -> "https://music.163.com"
                            }

                            val uriHandler = LocalUriHandler.current

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.now_playing_lyrics_credit,
                                        lyrics.source.displayName
                                    ),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = color.copy(0.5f),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.clickable(
                                        enabled = !(lyrics.source == LyricSource.MEDIA_PROVIDER && provider is LocalMediaProvider),
                                        onClick = { uriHandler.openUri(url) }
                                    )
                                )
                                if (lyrics.credit != null) {
                                    Text(
                                        text = stringResource(
                                            R.string.now_playing_lyrics_uploader_credit,
                                            lyrics.credit.curatorName
                                        ),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = color.copy(0.5f),
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.clickable{ uriHandler.openUri(lyrics.credit.curatorUrl) }
                                    )
                                }
                            }
                        }
                    } else if (lyrics.lines.isNotEmpty()) {
                        item {
                            Text(
                                text = lyrics.lines[0].lines[0].text,
                                style = MaterialTheme.typography.headlineMedium,
                                lineHeight = MaterialTheme.typography.displayMedium.lineHeight,
                                color = color,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onSizeChanged { size ->
                                        plainLyricsItemHeightPx = size.height.toFloat()
                                    },
                                textAlign = when (lyricsAlignment) {
                                    NowPlayingAlignment.LEFT -> TextAlign.Start
                                    NowPlayingAlignment.CENTER -> TextAlign.Center
                                    NowPlayingAlignment.RIGHT -> TextAlign.End
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * A blur of [radius] on the layer, as Modifier.blur's, the layer clipped, but read as the layer is
 * drawn: a line blurring in and out is not composed again at each frame.
 */
fun GraphicsLayerScope.blurBy(radius: Dp) {
    val px = radius.toPx()
    renderEffect = if (px > 0f) BlurEffect(px, px, TileMode.Clamp) else null
    clip = true
}

/**
 * Whether the item at [index] shows in the list: it alone read by the items, not the visible items,
 * a new list at each frame of a scroll, which would compose every item again.
 */
@Composable
fun LazyListState.rememberShowing(index: () -> Int): State<Boolean> =
    remember(this) { derivedStateOf { layoutInfo.visibleItemsInfo.any { it.index == index() } } }

@Stable
fun calculateLyricBlur(
    index: Int,
    currentLyricIndex: Int,
    currentVisible: Boolean,
): Dp {
    return when {
        index == currentLyricIndex || !currentVisible -> 0.dp
        else -> minOf(abs(currentLyricIndex - index).toFloat(), 8f).dp
    }
}

private fun getNextUpdateDelay(currentTime: Int, lyrics: List<Int>, speed: Float = 1f): Long {
    val nextTimestamp = lyrics
        .firstOrNull { it > currentTime }
        ?: return 1000L

    // in real time, the song playing at [speed]
    return ((nextTimestamp - currentTime).toLong().coerceIn(1L, 1000L) / speed).toLong()
}