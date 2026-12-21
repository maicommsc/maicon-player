package com.maicon.midia

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import org.json.JSONArray
import org.json.JSONObject

@OptIn(UnstableApi::class)
class PlayerService : MediaSessionService() {

    private var sessao: MediaSession? = null
    private lateinit var exo: ExoPlayer
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("retomar", Context.MODE_PRIVATE) }

    private val ciclo = object : Runnable {
        override fun run() {
            salvarPosicao()
            handler.postDelayed(this, 5000)
        }
    }

    override fun onCreate() {
        super.onCreate()

        val fonte = DefaultDataSource.Factory(
            this,
            DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)
        )

        exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(fonte))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        val abrirApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        sessao = MediaSession.Builder(this, exo)
            .setSessionActivity(abrirApp)
            .build()

        Efeitos.carregarPrefs(this)
        Efeitos.iniciar(exo.audioSessionId)

        restaurar()

        exo.addListener(object : Player.Listener {
            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                    salvarFila()
                }
                salvarPosicao()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                salvarPosicao()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                salvarPosicao()
                handler.removeCallbacks(ciclo)
                if (isPlaying) handler.postDelayed(ciclo, 5000)
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                Efeitos.iniciar(audioSessionId)
            }
        })
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = sessao

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = sessao?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(ciclo)
        salvarPosicao()
        Espectro.parar()
        Efeitos.liberar()
        sessao?.run {
            player.release()
            release()
        }
        sessao = null
        super.onDestroy()
    }

    private fun salvarFila() {
        val arr = JSONArray()
        for (i in 0 until exo.mediaItemCount) {
            val m = exo.getMediaItemAt(i)
            arr.put(
                JSONObject()
                    .put("id", m.mediaId)
                    .put("uri", m.localConfiguration?.uri?.toString() ?: "")
                    .put("titulo", m.mediaMetadata.title?.toString() ?: "")
                    .put("artista", m.mediaMetadata.artist?.toString() ?: "")
            )
        }
        prefs.edit().putString("fila", arr.toString()).apply()
    }

    private fun salvarPosicao() {
        if (exo.mediaItemCount == 0) return
        val fim = exo.playbackState == Player.STATE_ENDED
        prefs.edit()
            .putInt("indice", if (fim) 0 else exo.currentMediaItemIndex)
            .putLong("posicao", if (fim) 0L else exo.currentPosition)
            .apply()
    }

    private fun restaurar() {
        val texto = prefs.getString("fila", null) ?: return
        try {
            val arr = JSONArray(texto)
            val itens = mutableListOf<MediaItem>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val uri = o.getString("uri")
                if (uri.isEmpty()) continue
                itens.add(criarItem(o.getString("id"), uri, o.getString("titulo"), o.getString("artista")))
            }
            if (itens.isEmpty()) return
            val indice = prefs.getInt("indice", 0).coerceIn(0, itens.size - 1)
            exo.setMediaItems(itens, indice, prefs.getLong("posicao", 0L))
            exo.prepare()
        } catch (e: Exception) {
        }
    }
}
