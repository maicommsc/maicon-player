package com.maicon.midia

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

@OptIn(UnstableApi::class)
class VideoActivity : ComponentActivity() {

    private var player: ExoPlayer? = null
    private var chave = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.getStringExtra("uri")
        if (uri == null) {
            finish()
            return
        }
        chave = "video_$uri"

        val vista = PlayerView(this)
        vista.setBackgroundColor(android.graphics.Color.BLACK)
        setContentView(vista)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val p = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            .build()

        val salvo = getSharedPreferences("retomar", MODE_PRIVATE).getLong(chave, 0L)
        p.setMediaItem(MediaItem.fromUri(uri), salvo)
        p.prepare()
        p.playWhenReady = true
        vista.player = p
        player = p
    }

    override fun onStart() {
        super.onStart()
        player?.play()
    }

    override fun onStop() {
        super.onStop()
        salvar()
        player?.pause()
    }

    override fun onDestroy() {
        salvar()
        player?.release()
        player = null
        super.onDestroy()
    }

    private fun salvar() {
        val p = player ?: return
        val dur = p.duration
        val perto = dur != C.TIME_UNSET && dur - p.currentPosition < 3000
        val pos = if (perto) 0L else p.currentPosition
        getSharedPreferences("retomar", MODE_PRIVATE).edit().putLong(chave, pos).apply()
    }
}
