package com.bhagraj.videoeditor

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { BhagrajEditorApp() }
    }
}

@Composable
fun BhagrajEditorApp() {
    val context = LocalContext.current
    var selectedVideo by remember { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        selectedVideo = uri
    }
    val player = remember { ExoPlayer.Builder(context).build() }

    DisposableEffect(Unit) {
        onDispose { player.release() }
    }
    LaunchedEffect(selectedVideo) {
        selectedVideo?.let {
            player.setMediaItem(MediaItem.fromUri(it))
            player.prepare()
            player.playWhenReady = false
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFFB68CFF),
            secondary = Color(0xFF8D6BFF),
            background = Color(0xFF090910),
            surface = Color(0xFF171722)
        )
    ) {
        Column(
            modifier = Modifier.fillMaxSize().background(Color(0xFF090910)).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("BHAGRAJ", color = Color.White, fontSize = 25.sp)
            Text("VIDEO EDITOR", color = Color(0xFFB68CFF), fontSize = 13.sp, letterSpacing = 4.sp)
            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .background(Color(0xFF171722), RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (selectedVideo != null) {
                    AndroidView(
                        factory = { ctx -> PlayerView(ctx).apply { this.player = player } },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("▶", color = Color(0xFFB68CFF), fontSize = 48.sp)
                        Text("आपका वीडियो यहाँ दिखाई देगा", color = Color.White)
                        Text("शुरू करने के लिए वीडियो चुनें", color = Color.LightGray, fontSize = 12.sp)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { picker.launch("video/*") },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(14.dp)
            ) { Text("＋  वीडियो चुनें", fontSize = 17.sp) }
            Spacer(Modifier.height(12.dp))
            Text("अगला चरण: Timeline • Trim • Filters • Export", color = Color.LightGray, fontSize = 12.sp)
        }
    }
}
