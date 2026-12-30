package com.metrolist.shared.friends

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.model.AlbumItem
import com.metrolist.shared.model.SearchFilter
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.GlobalYouTubeRepository
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.glyph.glyphPress
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.playback.LocalPlaybackController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.launch

/** Width from which the cards and the gap beside the wire get their full size. */
private val WideChat = 620.dp

/** The chat is a signal wire: every message plugs into it, theirs from one side and yours from the other. */
@Composable
internal fun Chat(
    friend: Friend,
    attempt: (suspend () -> Unit) -> Unit,
    onRemoved: () -> Unit,
) {
    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    // Messages that were already there do not animate in.
    val seen = remember { HashSet<String>() }
    var first by remember { mutableStateOf(true) }
    var draft by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(false) }
    val playback = LocalPlaybackController.current
    val state by playback.state.collectAsState()
    val scope = rememberCoroutineScope()
    val accent = accentFor(friend.uid)

    suspend fun refresh() {
        val latest = FriendsClient.messages(friend.uid)
        if (first) {
            latest.forEach { seen.add(it.id) }
            first = false
        }
        messages = latest
    }
    LaunchedEffect(friend.uid) {
        while (true) {
            attempt { refresh() }
            delay(2_000)
        }
    }

    fun send(
        text: String,
        song: SongItem? = null,
        album: SharedAlbum? = null,
    ) = attempt {
        FriendsClient.message(friend.uid, text, song, album)
        refresh()
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 860.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ChatHeader(friend) { history = !history }
            AnimatedVisibility(history, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(plate().padding(16.dp)) {
                    Text("Recently played", style = MaterialTheme.typography.titleMedium)
                    LazyColumn(Modifier.heightIn(max = 200.dp)) { items(friend.recent) { song -> SongRow(song) { playback.play(song) } } }
                    TextButton(
                        onClick = {
                            scope.launch {
                                runCatching { FriendsClient.removeFriend(friend.uid) }.onSuccess { onRemoved() }
                            }
                        },
                    ) { Text("Remove friend", color = MaterialTheme.colorScheme.error) }
                }
            }

            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val wide = maxWidth >= WideChat
                val gap = if (wide) 60.dp else 28.dp
                // Each side gets half of what is left beside the wire, so cards scale with the screen.
                val sleeve = if (wide) 176.dp else (((maxWidth - gap) / 2 - 20.dp) / 1.44f).coerceIn(72.dp, 132.dp)
                if (messages.isEmpty()) {
                    Column(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Record(friend.photo, 132.dp, accent, spinning = true, letter = friend.name.take(1).uppercase())
                        Text("Drop the first track", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleLarge)
                        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { picking = true }) { Text("Pick a song") }
                            FilledTonalButton(onClick = { send("👋") }) { Text("Wave 👋") }
                        }
                    }
                } else {
                    // Newest at the bottom, and the list stays there as messages arrive.
                    LazyColumn(Modifier.fillMaxSize(), reverseLayout = true) {
                        items(messages.asReversed(), key = { it.id }) { message ->
                            val mine = message.from == Settings.shared.friendsUid
                            val color = if (mine) signalColor() else accent
                            val arrive = remember { Animatable(if (message.id in seen) 1f else 0f) }
                            LaunchedEffect(message.id) {
                                seen.add(message.id)
                                arrive.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 320f))
                            }
                            Wire(
                                mine = mine,
                                gap = gap,
                                color = color,
                                modifier =
                                    Modifier.animateItem().graphicsLayer {
                                        alpha = arrive.value.coerceIn(0f, 1f)
                                        translationX = (1f - arrive.value) * (if (mine) 80f else -80f)
                                    },
                            ) {
                                val song = message.song
                                val album = message.album
                                when {
                                    album != null -> {
                                        Drop(album.art, album.title, "Album · ${album.artist}", color, sleeve, active = false, album = true) {
                                            attempt {
                                                val songs =
                                                    GlobalYouTubeRepository.instance
                                                        .getAlbumPages(album.id)
                                                        .last()
                                                        .songs
                                                check(songs.isNotEmpty()) { "Couldn't open that album" }
                                                playback.playQueue(songs)
                                            }
                                        }
                                    }

                                    song != null -> {
                                        val current = state.currentSong?.id == song.id
                                        Drop(
                                            song.thumbnail,
                                            song.title,
                                            song.artists.joinToString { it.name },
                                            color,
                                            sleeve,
                                            active = current && state.isPlaying,
                                        ) { if (current) playback.togglePlayPause() else playback.play(song) }
                                    }

                                    else -> {
                                        Note(message.text, mine, color)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(picking, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Picker(
                    current = state.currentSong,
                    onSong = {
                        picking = false
                        send("", song = it)
                    },
                    onAlbum = {
                        picking = false
                        send("", album = SharedAlbum(it.id, it.title, it.artists.joinToString { artist -> artist.name }, it.thumbnail))
                    },
                )
            }

            Surface(shape = RoundedCornerShape(36.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    // The send-music button is a record with the current cover on it.
                    Box(
                        Modifier.glyphPress().clip(CircleShape).clickable(onClickLabel = "Send music") { picking = !picking },
                        contentAlignment = Alignment.Center,
                    ) {
                        Record(state.currentSong?.thumbnail, 52.dp, signalColor(), spinning = state.isPlaying && !picking, letter = "♪")
                        if (picking) {
                            Box(Modifier.size(52.dp).background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                                Icon(MetrolistIcons.Filled.Close, "Close", tint = Color.White)
                            }
                        }
                    }
                    TextField(
                        draft,
                        { draft = it.take(500) },
                        Modifier.weight(1f),
                        placeholder = { Text("Message @${friend.name}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        maxLines = 4,
                        colors =
                            TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                    )
                    AnimatedVisibility(draft.isNotBlank(), enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                        FilledIconButton(
                            onClick = {
                                val text = draft.trim()
                                draft = ""
                                if (text.isNotEmpty()) send(text)
                            },
                            modifier = Modifier.size(52.dp),
                            colors =
                                IconButtonDefaults
                                    .filledIconButtonColors(containerColor = signalColor(), contentColor = signalColor().readable()),
                        ) { Icon(MetrolistIcons.AutoMirrored.Filled.KeyboardArrowRight, "Send") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatHeader(
    friend: Friend,
    onHistory: () -> Unit,
) {
    val accent = accentFor(friend.uid)
    val live = FriendsClient.isLive(friend)
    val song = friend.now
    Row(
        plate().clickable(onClick = onHistory).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Record(friend.photo, 52.dp, accent, spinning = live, letter = friend.name.take(1).uppercase())
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("@${friend.name}", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                song?.let { (if (live) "Listening to " else "Last played ") + it.title } ?: "Nothing played yet",
                style = MaterialTheme.typography.bodySmall,
                color = if (live) LiveGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (live) LiveBars(LiveGreen, Modifier.padding(end = 8.dp))
        song?.let {
            AsyncImage(
                url = it.thumbnail,
                modifier = Modifier.size(44.dp).clip(MaterialTheme.shapes.medium),
                shape = MaterialTheme.shapes.medium,
            )
        }
    }
}

/** Draws this message's stretch of the wire, its plug, and the lead to the message. */
@Composable
private fun Wire(
    mine: Boolean,
    gap: Dp,
    color: Color,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val wire = MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier
            .fillMaxWidth()
            .drawBehind {
                val x = size.width / 2f
                val y = 30.dp.toPx().coerceAtMost(size.height / 2f)
                // The lead spans half the gap. It flips with the layout direction, like the Row.
                val toEnd = mine == (layoutDirection == LayoutDirection.Ltr)
                val end = if (toEnd) x + gap.toPx() / 2 else x - gap.toPx() / 2
                drawLine(wire, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
                drawLine(color.copy(alpha = 0.7f), Offset(x, y), Offset(end, y), 2.dp.toPx())
                drawCircle(color.copy(alpha = 0.25f), 9.dp.toPx(), Offset(x, y))
                drawCircle(color, 4.5.dp.toPx(), Offset(x, y))
            }.padding(vertical = 7.dp),
    ) {
        Row {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { if (!mine) content() }
            Spacer(Modifier.width(gap))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { if (mine) content() }
        }
    }
}

@Composable
private fun Note(
    text: String,
    mine: Boolean,
    color: Color,
) {
    val shape =
        if (mine) {
            RoundedCornerShape(topStart = 4.dp, topEnd = 26.dp, bottomStart = 26.dp, bottomEnd = 26.dp)
        } else {
            RoundedCornerShape(topStart = 26.dp, topEnd = 4.dp, bottomStart = 26.dp, bottomEnd = 26.dp)
        }
    val fill =
        if (mine) {
            Brush.linearGradient(listOf(color, color.copy(alpha = 0.75f)))
        } else {
            Brush.linearGradient(listOf(color.copy(alpha = 0.22f), MaterialTheme.colorScheme.surfaceContainerHigh))
        }
    Text(
        text,
        Modifier
            .widthIn(max = 340.dp)
            .clip(shape)
            .background(fill)
            .border(1.dp, color.copy(alpha = 0.6f), shape)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        color = if (mine) color.readable() else MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.bodyLarge,
    )
}

/** Shared music: a sleeve with its record peeking out. The record slides further and turns while it plays. */
@Composable
private fun Drop(
    art: String?,
    title: String,
    subtitle: String,
    color: Color,
    sleeve: Dp,
    active: Boolean,
    album: Boolean = false,
    onClick: () -> Unit,
) {
    val out by animateDpAsState(if (active) sleeve * 0.44f else sleeve * 0.22f, spring(dampingRatio = 0.65f, stiffness = 180f))
    val shape = RoundedCornerShape(26.dp)
    Column(
        Modifier
            .width(sleeve * 1.44f + 20.dp)
            .glyphPress()
            .clip(shape)
            .background(Brush.linearGradient(listOf(color.copy(alpha = 0.30f), MaterialTheme.colorScheme.surfaceContainerHigh)))
            .border(if (active) 2.dp else 1.dp, color.copy(alpha = if (active) 1f else 0.5f), shape)
            .clickable(onClick = onClick)
            .padding(10.dp),
    ) {
        Box(Modifier.width(sleeve * 1.44f).height(sleeve)) {
            Record(art, sleeve * 0.94f, color, Modifier.offset(x = out, y = sleeve * 0.03f), spinning = active)
            // A second sleeve behind marks a whole album.
            if (album) {
                Box(
                    Modifier
                        .offset(x = 7.dp)
                        .size(sleeve)
                        .clip(MaterialTheme.shapes.large)
                        .background(color.copy(alpha = 0.6f)),
                )
            }
            AsyncImage(url = art, modifier = Modifier.size(sleeve).clip(MaterialTheme.shapes.large), shape = MaterialTheme.shapes.large)
        }
        Text(
            title,
            Modifier.padding(top = 8.dp),
            style = if (sleeve < 132.dp) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (active) {
                LiveBars(color)
            } else {
                Icon(if (album) MetrolistIcons.Filled.Album else MetrolistIcons.Filled.PlayArrow, null, Modifier.size(16.dp))
            }
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SongRow(
    song: SongItem,
    onPlay: () -> Unit,
) {
    PickRow(song.thumbnail, song.title, song.artists.joinToString { it.name }, onPlay)
}

@Composable
private fun PickRow(
    art: String?,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(url = art, modifier = Modifier.size(46.dp).clip(MaterialTheme.shapes.small), shape = MaterialTheme.shapes.small)
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun Picker(
    current: SongItem?,
    onSong: (SongItem) -> Unit,
    onAlbum: (AlbumItem) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var albums by remember { mutableStateOf(false) }
    var songResults by remember { mutableStateOf<List<SongItem>>(emptyList()) }
    var albumResults by remember { mutableStateOf<List<AlbumItem>>(emptyList()) }
    LaunchedEffect(query, albums) {
        songResults = emptyList()
        albumResults = emptyList()
        if (query.isBlank()) return@LaunchedEffect
        delay(400)
        try {
            val repository = GlobalYouTubeRepository.instance
            if (albums) {
                albumResults = repository.searchFiltered(query, SearchFilter.ALBUM).items.filterIsInstance<AlbumItem>()
            } else {
                songResults = repository.search(query).filterIsInstance<SongItem>()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }
    Column(plate().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !albums, onClick = { albums = false }, label = { Text("Song") })
            FilterChip(selected = albums, onClick = { albums = true }, label = { Text("Album") })
        }
        OutlinedTextField(
            query,
            { query = it },
            Modifier.fillMaxWidth(),
            placeholder = { Text(if (albums) "Search albums" else "Search songs") },
            leadingIcon = { Icon(MetrolistIcons.Filled.Search, null) },
            singleLine = true,
            shape = CircleShape,
        )
        LazyColumn(Modifier.heightIn(max = 220.dp)) {
            if (albums) {
                items(albumResults) { album ->
                    PickRow(album.thumbnail, album.title, album.artists.joinToString { it.name }) { onAlbum(album) }
                }
            } else {
                items(if (query.isBlank()) listOfNotNull(current) else songResults) { song -> SongRow(song) { onSong(song) } }
            }
        }
    }
}
