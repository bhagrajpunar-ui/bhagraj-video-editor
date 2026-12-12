package com.bhagraj.videoeditor

import android.net.Uri
import android.content.ContentValues
import android.os.Build
import android.provider.MediaStore
import android.media.MediaScannerConnection
import android.os.Bundle
import android.os.Environment
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.Composition
import androidx.media3.ui.PlayerView
import java.io.File
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { BhagrajEditorApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BhagrajEditorApp() {
    val context = LocalContext.current
    var selectedVideo by remember { mutableStateOf<Uri?>(null) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var trimStartMs by remember { mutableLongStateOf(0L) }
    var trimEndMs by remember { mutableLongStateOf(0L) }
    var exporting by remember { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        selectedVideo = uri
        durationMs = 0L
        positionMs = 0L
        trimStartMs = 0L
        trimEndMs = 0L
    }
    val player = remember { ExoPlayer.Builder(context).build() }

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && player.duration > 0) {
                    durationMs = player.duration
                    trimEndMs = player.duration
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(selectedVideo) {
        selectedVideo?.let {
            player.setMediaItem(MediaItem.fromUri(it))
            player.prepare()
            player.playWhenReady = false
        }
    }
    LaunchedEffect(player.isPlaying) {
        while (true) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            kotlinx.coroutines.delay(250)
        }
    }

    fun exportTrimmedVideo() {
        val source = selectedVideo ?: return
        if (trimEndMs <= trimStartMs) {
            Toast.makeText(context, "Trim range सही चुनें", Toast.LENGTH_SHORT).show()
            return
        }
        // Export to a temporary file, then publish it to the public Gallery.
        val outputFile = File(context.cacheDir, "BHAGRAJ_EDIT_${System.currentTimeMillis()}.mp4")
        val clippedItem = MediaItem.Builder()
            .setUri(source)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(trimStartMs)
                    .setEndPositionMs(trimEndMs)
                    .build()
            )
            .build()
        val editedItem = EditedMediaItem.Builder(clippedItem).build()
        exporting = true
        exportMessage = "वीडियो एक्सपोर्ट हो रहा है…"
        val transformer = Transformer.Builder(context)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    try {
                        val displayName = outputFile.name
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val values = ContentValues().apply {
                                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/BHAGRAJ")
                                put(MediaStore.Video.Media.IS_PENDING, 1)
                            }
                            val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                            val itemUri = context.contentResolver.insert(collection, values)
                                ?: throw IllegalStateException("Gallery में वीडियो की जगह नहीं बन सकी")
                            try {
                                context.contentResolver.openOutputStream(itemUri)?.use { output ->
                                    outputFile.inputStream().use { input -> input.copyTo(output) }
                                } ?: throw IllegalStateException("Gallery में वीडियो कॉपी नहीं हो सका")
                                val publish = ContentValues().apply {
                                    put(MediaStore.Video.Media.IS_PENDING, 0)
                                }
                                context.contentResolver.update(itemUri, publish, null, null)
                            } catch (e: Exception) {
                                context.contentResolver.delete(itemUri, null, null)
                                throw e
                            }
                        } else {
                            val publicDir = File(
                                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                                "BHAGRAJ"
                            )
                            if (!publicDir.exists() && !publicDir.mkdirs()) {
                                throw IllegalStateException("Movies/BHAGRAJ फोल्डर नहीं बन सका")
                            }
                            val publicFile = File(publicDir, displayName)
                            outputFile.copyTo(publicFile, overwrite = true)
                            MediaScannerConnection.scanFile(context, arrayOf(publicFile.absolutePath), arrayOf("video/mp4"), null)
                        }
                        outputFile.delete()
                        exporting = false
                        exportMessage = "गैलरी में सेव हुआ: Movies/BHAGRAJ/$displayName"
                        Toast.makeText(context, "वीडियो Gallery → Movies → BHAGRAJ में सेव हुआ", Toast.LENGTH_LONG).show()
                    } catch (e: Exception) {
                        exporting = false
                        exportMessage = "Export हुआ, लेकिन Gallery में सेव नहीं हुआ: ${e.message}"
                        Toast.makeText(context, exportMessage, Toast.LENGTH_LONG).show()
                    }
                }
                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    exporting = false
                    exportMessage = "Export में समस्या: ${exportException.message ?: "Unknown error"}"
                    Toast.makeText(context, exportMessage, Toast.LENGTH_LONG).show()
                }
            })
            .build()
        try {
            transformer.start(editedItem, outputFile.absolutePath)
        } catch (e: Exception) {
            exporting = false
            exportMessage = "Export शुरू नहीं हुआ: ${e.message}"
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Color(0xFFB68CFF),
        secondary = Color(0xFF8D6BFF),
        background = Color(0xFF090910),
        surface = Color(0xFF171722)
    )) {
        Column(
            modifier = Modifier.fillMaxSize().background(Color(0xFF090910)).padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("BHAGRAJ", color = Color.White, fontSize = 25.sp)
            Text("VIDEO EDITOR", color = Color(0xFFB68CFF), fontSize = 13.sp, letterSpacing = 4.sp)
            Spacer(Modifier.height(12.dp))

            Box(
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .background(Color(0xFF171722), RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (selectedVideo != null) {
                    AndroidView(
                        factory = { ctx -> PlayerView(ctx).apply { this.player = player; useController = false } },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.VideoLibrary, null, tint = Color(0xFFB68CFF), modifier = Modifier.size(54.dp))
                        Text("आपका वीडियो यहाँ दिखाई देगा", color = Color.White)
                        Text("शुरू करने के लिए वीडियो चुनें", color = Color.LightGray, fontSize = 12.sp)
                    }
                }
            }

            if (selectedVideo != null) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(timeLabel(positionMs), color = Color.White, fontSize = 12.sp)
                    Slider(
                        value = positionMs.toFloat().coerceIn(0f, durationMs.coerceAtLeast(1L).toFloat()),
                        onValueChange = { player.seekTo(it.toLong()) },
                        valueRange = 0f..durationMs.coerceAtLeast(1L).toFloat(),
                        modifier = Modifier.weight(1f)
                    )
                    Text(timeLabel(durationMs), color = Color.LightGray, fontSize = 12.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { if (player.isPlaying) player.pause() else player.play() }) {
                        Icon(if (player.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null)
                        Text(if (player.isPlaying) "Pause" else "Play")
                    }
                    Text("Timeline / Trim", color = Color.White, fontSize = 14.sp)
                }
                if (durationMs > 0L) {
                    Text("Trim range: ${timeLabel(trimStartMs)} – ${timeLabel(trimEndMs)}", color = Color(0xFFB68CFF), fontSize = 13.sp)
                    RangeSlider(
                        value = trimStartMs.toFloat()..trimEndMs.toFloat(),
                        onValueChange = { range ->
                            trimStartMs = range.start.toLong()
                            trimEndMs = range.endInclusive.toLong()
                        },
                        valueRange = 0f..durationMs.toFloat(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { trimStartMs = positionMs.coerceIn(0L, trimEndMs - 1L) },
                            modifier = Modifier.weight(1f)
                        ) { Icon(Icons.Default.ContentCut, null); Text("Start यहाँ") }
                        OutlinedButton(
                            onClick = { trimEndMs = positionMs.coerceIn(trimStartMs + 1L, durationMs) },
                            modifier = Modifier.weight(1f)
                        ) { Icon(Icons.Default.ContentCut, null); Text("End यहाँ") }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { picker.launch("video/*") },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp)
            ) { Text("＋  वीडियो चुनें", fontSize = 17.sp) }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { exportTrimmedVideo() },
                enabled = selectedVideo != null && durationMs > 0L && !exporting,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (exporting) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text("Trim करके Export करें")
            }
            if (exportMessage.isNotBlank()) {
                Text(exportMessage, color = Color.LightGray, fontSize = 11.sp)
            }
            Text("Made by BHAGRAJ", color = Color.Gray, fontSize = 11.sp)
        }
    }
}

private fun timeLabel(ms: Long): String {
    val seconds = (ms.coerceAtLeast(0L) / 1000L).toInt()
    return String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60)
}
