package dev.wonderdesk.echo

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dev.wonderdesk.shared.*
import kotlinx.coroutines.delay

/** Is this a file on a computer, reached through Ripple? Those are played straight from the computer instead of being copied first. */
fun isOnComputer(uri: Uri): Boolean = uri.authority?.startsWith("dev.wonderdesk.ripple.") == true && uri.authority != "dev.wonderdesk.ripple.share"

/**
 * Listen to a sound without making a project of it: it plays as it arrives, so a file on a computer (through Ripple) is never
 * copied to the phone. "Edit in Echo" brings it in when you do want to change it.
 */
@Composable
fun ListenScreen(uri: Uri, onEdit: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val p = wonderPalette()
    val name = remember(uri) { runCatching { ctx.displayName(uri) }.getOrDefault("Sound") }
    val remote = remember(uri) { isOnComputer(uri) }
    val player = remember(uri) { ExoPlayer.Builder(ctx).build().apply { setMediaItem(MediaItem.fromUri(uri)); prepare(); playWhenReady = true } }
    var playing by remember { mutableStateOf(true) }
    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    var buffering by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlaybackStateChanged(state: Int) { buffering = state == Player.STATE_BUFFERING; if (state == Player.STATE_ENDED) { player.pause(); player.seekTo(0) } }
            override fun onPlayerError(e: androidx.media3.common.PlaybackException) { error = if (remote) "Couldn't play it from the computer. Check that Ripple is connected." else "Couldn't play this file (${e.errorCodeName})" }
        }
        player.addListener(l)
        onDispose { player.removeListener(l); player.release() }
    }
    LaunchedEffect(player) { while (true) { pos = player.currentPosition; dur = player.duration.coerceAtLeast(0L); delay(250) } }
    fun t(ms: Long) = (ms / 1000).let { s -> if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }

    WonderApp(appName = "Echo", about = "Echo records and polishes sound. This screen plays a sound file without copying it, so files on your computer stream straight through Ripple.", title = name, subtitle = if (remote) "Playing from your computer" else "Listening", onBack = onClose) {
        Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Spacer(Modifier.height(24.dp))
            Icon(WonderIcons.MusicNote, null, Modifier.size(96.dp), tint = Color(0xFF1E7FE8))
            Text(name, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            if (error != null) Text(error!!, color = p.danger, textAlign = TextAlign.Center)
            else Text(if (buffering) (if (remote) "Fetching from the computer…" else "Opening the sound file") else if (playing) "Playing" else "Paused", color = p.secondaryText)
            Slider(dragging ?: if (dur > 0) pos.toFloat() / dur else 0f, { dragging = it }, onValueChangeFinished = { dragging?.let { player.seekTo((it * dur).toLong()) }; dragging = null }, enabled = dur > 0, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth()) {
                Text(t(dragging?.let { (it * dur).toLong() } ?: pos), style = MaterialTheme.typography.labelMedium, color = p.secondaryText)
                Spacer(Modifier.weight(1f))
                Text(if (dur > 0) t(dur) else "", style = MaterialTheme.typography.labelMedium, color = p.secondaryText)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                WButton("−10 s", { player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0)) })
                WButton(if (playing) "Pause" else "Play", { if (playing) player.pause() else player.play() }, kind = ButtonKind.Primary, icon = if (playing) WonderIcons.Pause else WonderIcons.PlayArrow)
                WButton("+10 s", { player.seekTo(player.currentPosition + 10_000) })
            }
            Spacer(Modifier.height(8.dp))
            WButton("Edit in Echo", { player.pause(); onEdit() }, icon = WonderIcons.Edit)
            Text(if (remote) "It plays straight from the computer through Ripple and nothing is saved on this phone. Edit in Echo brings a copy in to work on."
                 else "Edit in Echo makes a project of it, keeping the original as it is.",
                style = MaterialTheme.typography.bodySmall, color = p.secondaryText, textAlign = TextAlign.Center)
        }
    }
}
