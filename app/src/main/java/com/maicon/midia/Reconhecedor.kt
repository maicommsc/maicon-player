package com.maicon.midia

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class Reconhecido(
    val titulo: String,
    val artista: String,
    val album: String,
    val link: String
)

object Reconhecedor {

    fun token(ctx: Context): String =
        ctx.getSharedPreferences("reconhecer", Context.MODE_PRIVATE)
            .getString("token", "") ?: ""

    fun salvarToken(ctx: Context, valor: String) {
        ctx.getSharedPreferences("reconhecer", Context.MODE_PRIVATE)
            .edit()
            .putString("token", valor.trim())
            .apply()
    }

    suspend fun gravar(ctx: Context, segundos: Int): File = withContext(Dispatchers.IO) {
        val arquivo = File(ctx.cacheDir, "trecho.m4a")
        if (arquivo.exists()) arquivo.delete()

        @Suppress("DEPRECATION")
        val rec = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else MediaRecorder()
        try {
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioSamplingRate(44100)
            rec.setAudioEncodingBitRate(128000)
            rec.setOutputFile(arquivo.absolutePath)
            rec.prepare()
            rec.start()
            delay(segundos * 1000L)
            rec.stop()
        } finally {
            rec.release()
        }
        arquivo
    }

    suspend fun identificar(token: String, arquivo: File): Reconhecido? = withContext(Dispatchers.IO) {
        val limite = "----MaiconPlayer" + System.currentTimeMillis()
        val con = URL("https://api.audd.io/").openConnection() as HttpURLConnection
        con.requestMethod = "POST"
        con.doOutput = true
        con.connectTimeout = 20000
        con.readTimeout = 40000
        con.setRequestProperty("Content-Type", "multipart/form-data; boundary=$limite")
        try {
            con.outputStream.use { saida ->
                fun campo(nome: String, valor: String) {
                    saida.write(
                        "--$limite\r\nContent-Disposition: form-data; name=\"$nome\"\r\n\r\n$valor\r\n"
                            .toByteArray()
                    )
                }
                campo("api_token", token)
                campo("return", "apple_music,spotify")
                saida.write(
                    ("--$limite\r\nContent-Disposition: form-data; name=\"file\"; " +
                        "filename=\"trecho.m4a\"\r\nContent-Type: audio/mp4\r\n\r\n").toByteArray()
                )
                saida.write(arquivo.readBytes())
                saida.write("\r\n--$limite--\r\n".toByteArray())
            }
            val codigo = con.responseCode
            val fluxo = if (codigo in 200..299) con.inputStream else (con.errorStream ?: con.inputStream)
            val texto = fluxo.bufferedReader().use { it.readText() }
            val json = JSONObject(texto)
            if (json.optString("status") != "success") {
                val msg = json.optJSONObject("error")?.optString("error_message") ?: "falha no serviço"
                throw Exception(msg)
            }
            val r = json.optJSONObject("result") ?: return@withContext null
            val titulo = r.optString("title", "")
            if (titulo.isEmpty()) return@withContext null
            Reconhecido(
                titulo = titulo,
                artista = r.optString("artist", ""),
                album = r.optString("album", ""),
                link = r.optString("song_link", "")
            )
        } finally {
            con.disconnect()
        }
    }
}
