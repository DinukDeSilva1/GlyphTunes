package com.metrolist.desktop.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.metrolist.desktop.state.playback.PlayerState
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.toSongItem
import com.metrolist.shared.friends.FriendsDialog
import com.metrolist.shared.recognition.RecognitionAudio
import com.metrolist.shared.recognition.RecognitionResult
import com.metrolist.shared.recognition.ShazamRecognitionClient
import com.metrolist.shared.recognition.ShazamSignatureGenerator
import com.metrolist.shared.recognition.resolveYoutubeVideoId
import com.metrolist.shared.recognition.toRecognitionHistory
import com.metrolist.shared.recognition.toSongItem
import com.metrolist.shared.ui.components.images.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.context.GlobalContext
import java.io.ByteArrayOutputStream
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.TargetDataLine

/** Screens opened from the sidebar, the home chips and the Glyph Bar. */
internal object GlyphPanels {
    var showRecognize by mutableStateOf(false)
    var showFriends by mutableStateOf(false)
}

@Composable
internal fun GlyphPanelHost() {
    if (GlyphPanels.showRecognize) RecognizeDialog { GlyphPanels.showRecognize = false }
    if (GlyphPanels.showFriends) FriendsDialog { GlyphPanels.showFriends = false }
}

/** Records from the default microphone and returns 16 kHz mono 16-bit little-endian PCM. */
private suspend fun recordSample(): ByteArray =
    withContext(Dispatchers.IO) {
        val (format, info) =
            listOf(RecognitionAudio.FINGERPRINT_SAMPLE_RATE, 44_100, 48_000)
                .map { AudioFormat(it.toFloat(), 16, 1, true, false) }
                .map { it to DataLine.Info(TargetDataLine::class.java, it) }
                .firstOrNull { AudioSystem.isLineSupported(it.second) }
                ?: error("No microphone found")
        val line = AudioSystem.getLine(info) as TargetDataLine
        val out = ByteArrayOutputStream()
        try {
            line.open(format)
            line.start()
            val rate = format.sampleRate.toInt()
            val total = (rate * 2L * RecognitionAudio.RECORDING_DURATION_MS / 1000).toInt()
            val buffer = ByteArray(4096)
            while (out.size() < total) {
                ensureActive()
                val read = line.read(buffer, 0, minOf(buffer.size, total - out.size()))
                if (read > 0) out.write(buffer, 0, read)
            }
            RecognitionAudio.resample16BitMono(out.toByteArray(), rate, RecognitionAudio.FINGERPRINT_SAMPLE_RATE)
        } finally {
            line.close()
        }
    }

@Composable
private fun RecognizeDialog(onDismiss: () -> Unit) {
    val database = remember { GlobalContext.get().get<MusicDatabase>() }
    val history by remember { database.dao().recognitionHistory() }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<RecognitionResult?>(null) }

    fun listen() {
        busy = true
        result = null
        scope.launch {
            try {
                status = "Listening..."
                val audio = recordSample()
                status = "Searching..."
                val signature = withContext(Dispatchers.Default) { ShazamSignatureGenerator.fromI16(audio) }
                val match = ShazamRecognitionClient.recognize(signature, RecognitionAudio.RECORDING_DURATION_MS).getOrThrow()
                val found = match.copy(youtubeVideoId = match.youtubeVideoId ?: resolveYoutubeVideoId(match))
                result = found
                status = ""
                database.dao().insert(found.toRecognitionHistory())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = e.message ?: "Couldn't recognize that. Try again."
            } finally {
                busy = false
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.width(420.dp).animateContentSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Recognize music", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                Button(onClick = ::listen, enabled = !busy, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text(if (busy) status else "Listen")
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (!busy && status.isNotEmpty()) Text(status, color = MaterialTheme.colorScheme.error)
                result?.let { found ->
                    SampleRow(found.title, found.artist, found.coverArtUrl, found.toSongItem()?.let { song -> { PlayerState.playTrack(song) } })
                }
                if (history.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("History", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { scope.launch { database.dao().clearRecognitionHistory() } }) { Text("Clear") }
                    }
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                        items(history, key = { it.id }) { item ->
                            SampleRow(item.title, item.artist, item.coverArtUrl, item.toSongItem()?.let { song -> { PlayerState.playTrack(song) } })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SampleRow(
    title: String,
    artist: String,
    art: String?,
    onPlay: (() -> Unit)?,
) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = onPlay != null) { onPlay?.invoke() }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AsyncImage(url = art, modifier = Modifier.size(48.dp))
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(artist, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onPlay != null) Text("Play", color = MaterialTheme.colorScheme.primary)
    }
}
