package com.maicon.midia

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL

object Baixador {

    // 0..100 = baixando, 101 = concluído, -1 = erro
    val progresso = mutableStateMapOf<String, Int>()
    var concluidos by mutableIntStateOf(0)

    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun baixar(contexto: Context, faixa: FaixaOnline) {
        val atual = progresso[faixa.id]
        if (atual != null && atual >= 0) return
        val app = contexto.applicationContext
        progresso[faixa.id] = 0
        escopo.launch {
            try {
                salvar(app, faixa)
                progresso[faixa.id] = 101
                concluidos += 1
            } catch (e: Exception) {
                progresso[faixa.id] = -1
            }
        }
    }

    private fun salvar(ctx: Context, f: FaixaOnline) {
        val con = URL(f.urlBaixar).openConnection() as HttpURLConnection
        con.connectTimeout = 20000
        con.readTimeout = 30000
        try {
            if (con.responseCode !in 200..299) throw Exception("HTTP ${con.responseCode}")

            val tipo = (con.contentType ?: "audio/mpeg").substringBefore(";").trim().lowercase()
            val mime = if (tipo.startsWith("audio/")) tipo else "audio/mpeg"
            val extensao = when {
                mime.contains("wav") -> "wav"
                mime.contains("flac") -> "flac"
                mime.contains("mp4") || mime.contains("aac") || mime.contains("m4a") -> "m4a"
                mime.contains("ogg") -> "ogg"
                else -> "mp3"
            }
            val nome = "${f.artista} - ${f.titulo}"
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .take(120)

            val valores = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, "$nome.$extensao")
                put(MediaStore.Audio.Media.MIME_TYPE, mime)
                put(MediaStore.Audio.Media.TITLE, f.titulo)
                put(MediaStore.Audio.Media.ARTIST, f.artista)
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/MaiconPlayer")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val colecao = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val destino = ctx.contentResolver.insert(colecao, valores) ?: throw Exception("sem destino")

            try {
                val total = con.contentLengthLong
                var lido = 0L
                var ultimo = -1
                val saida = ctx.contentResolver.openOutputStream(destino) ?: throw Exception("sem saída")
                saida.use { out ->
                    con.inputStream.use { entrada ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            val n = entrada.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            lido += n
                            if (total > 0) {
                                val p = (lido * 100 / total).toInt().coerceIn(0, 99)
                                if (p != ultimo) {
                                    ultimo = p
                                    progresso[f.id] = p
                                }
                            }
                        }
                    }
                }
                val fim = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
                ctx.contentResolver.update(destino, fim, null, null)

                if (f.genero.isNotBlank()) {
                    ctx.getSharedPreferences("generos", Context.MODE_PRIVATE)
                        .edit()
                        .putString(ContentUris.parseId(destino).toString(), f.genero)
                        .apply()
                }
            } catch (e: Exception) {
                ctx.contentResolver.delete(destino, null, null)
                throw e
            }
        } finally {
            con.disconnect()
        }
    }
}
