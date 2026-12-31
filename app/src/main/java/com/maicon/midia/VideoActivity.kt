package com.maicon.midia

import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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
    private var streamer = false
    private lateinit var botaoStreamer: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.getStringExtra("uri")
        if (uri == null) {
            finish()
            return
        }
        chave = "video_$uri"

        val vista = PlayerView(this)
        vista.setBackgroundColor(Color.BLACK)

        val botaoEspelhar = criarBotao("📺 Espelhar na TV") { abrirEspelhamento(this) }
        botaoStreamer = criarBotao("🎬 Modo streamer") { alternarStreamer() }

        val barra = LinearLayout(this)
        barra.orientation = LinearLayout.HORIZONTAL
        barra.addView(botaoEspelhar)
        barra.addView(botaoStreamer)

        val raiz = FrameLayout(this)
        raiz.addView(
            vista,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        raiz.addView(
            barra,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END
            )
        )
        setContentView(raiz)

        vista.setControllerVisibilityListener(
            PlayerView.ControllerVisibilityListener { visibilidade ->
                barra.visibility = visibilidade
            }
        )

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

    private fun criarBotao(texto: String, acao: () -> Unit): TextView {
        val t = TextView(this)
        t.text = texto
        t.textSize = 14f
        t.setTextColor(Color.WHITE)
        t.setBackgroundColor(0x99000000.toInt())
        t.setPadding(28, 20, 28, 20)
        val medidas = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        medidas.setMargins(8, 8, 8, 8)
        t.layoutParams = medidas
        t.setOnClickListener { acao() }
        return t
    }

    private fun alternarStreamer() {
        streamer = !streamer
        val controle = WindowInsetsControllerCompat(window, window.decorView)
        if (streamer) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            controle.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controle.hide(WindowInsetsCompat.Type.systemBars())
            botaoStreamer.text = "🎬 Sair do modo streamer"
            Toast.makeText(
                this,
                "Modo streamer: tela cheia e deitada. Ative o espelhamento pelo botão 📺 ou pelo painel rápido.",
                Toast.LENGTH_LONG
            ).show()
        } else {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            controle.show(WindowInsetsCompat.Type.systemBars())
            botaoStreamer.text = "🎬 Modo streamer"
        }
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
