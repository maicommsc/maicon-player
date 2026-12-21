package com.maicon.midia

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken

class ControladorMidia(contexto: Context) {

    var pronto by mutableStateOf(false)
    var tocando by mutableStateOf(false)
    var temItem by mutableStateOf(false)
    var titulo by mutableStateOf("")
    var artista by mutableStateOf("")
    var duracao by mutableStateOf(0L)
    var aleatorio by mutableStateOf(false)
    var repetir by mutableStateOf(Player.REPEAT_MODE_OFF)

    private var c: MediaController? = null

    private val ouvinte = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            atualizar(player)
        }
    }

    private val futuro = MediaController.Builder(
        contexto,
        SessionToken(contexto, ComponentName(contexto, PlayerService::class.java))
    ).buildAsync()

    init {
        futuro.addListener({
            try {
                val ctl = futuro.get()
                c = ctl
                ctl.addListener(ouvinte)
                atualizar(ctl)
                pronto = true
            } catch (e: Exception) {
            }
        }, ContextCompat.getMainExecutor(contexto))
    }

    private fun atualizar(p: Player) {
        tocando = p.isPlaying
        temItem = p.mediaItemCount > 0
        titulo = p.mediaMetadata.title?.toString() ?: ""
        artista = p.mediaMetadata.artist?.toString() ?: ""
        duracao = if (p.duration == C.TIME_UNSET) 0L else p.duration
        aleatorio = p.shuffleModeEnabled
        repetir = p.repeatMode
    }

    fun tocarLista(itens: List<MediaItem>, inicio: Int) {
        val p = c ?: return
        p.setMediaItems(itens, inicio, 0L)
        p.prepare()
        p.play()
    }

    fun alternar() {
        val p = c ?: return
        if (p.isPlaying) {
            p.pause()
        } else {
            if (p.playbackState == Player.STATE_IDLE) p.prepare()
            p.play()
        }
    }

    fun pausar() {
        c?.pause()
    }

    fun proxima() {
        c?.seekToNext()
    }

    fun anterior() {
        c?.seekToPrevious()
    }

    fun buscar(ms: Long) {
        c?.seekTo(ms)
    }

    fun posicaoAtual(): Long = c?.currentPosition ?: 0L

    fun alternarAleatorio() {
        c?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    }

    fun alternarRepetir() {
        c?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }

    fun liberar() {
        MediaController.releaseFuture(futuro)
        c = null
    }
}
