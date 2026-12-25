package com.maicon.midia

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// Chave grátis do Audius (opcional). Crie em api.audius.co/plans e cole entre as aspas.
// Use só a "API Key". Nunca use o "Bearer Token" aqui.
private const val CHAVE_AUDIUS = ""

// Client ID grátis do Jamendo (opcional). Crie em devportal.jamendo.com e cole entre as aspas.
private const val CLIENT_ID_JAMENDO = ""

data class Musica(
    val id: Long,
    val titulo: String,
    val artista: String,
    val genero: String,
    val duracao: Long,
    val uri: Uri
)

data class Video(
    val id: Long,
    val titulo: String,
    val duracao: Long,
    val uri: Uri
)

data class FaixaOnline(
    val id: String,
    val titulo: String,
    val artista: String,
    val genero: String,
    val duracao: Long,
    val url: String,
    val urlBaixar: String,
    val baixavel: Boolean
)

fun criarItem(id: String, uri: String, titulo: String, artista: String): MediaItem {
    val endereco = Uri.parse(uri)
    return MediaItem.Builder()
        .setMediaId(id)
        .setUri(endereco)
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(endereco).build())
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(titulo)
                .setArtist(artista)
                .build()
        )
        .build()
}

fun Musica.paraItem(): MediaItem = criarItem("m:$id", uri.toString(), titulo, artista)

fun FaixaOnline.paraItem(): MediaItem = criarItem("o:$id", url, titulo, artista)

fun formatar(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

fun limparGenero(g: String?): String {
    val t = g?.trim() ?: ""
    if (t.isEmpty() || t.equals("<unknown>", true) || t.equals("unknown", true)) return "Sem gênero"
    return t
}

private fun mapaGeneros(ctx: Context): Map<Long, String> {
    val mapa = HashMap<Long, String>()
    try {
        val campos = arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME)
        ctx.contentResolver.query(
            MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI, campos, null, null, null
        )?.use { g ->
            val iId = g.getColumnIndexOrThrow(MediaStore.Audio.Genres._ID)
            val iNome = g.getColumnIndexOrThrow(MediaStore.Audio.Genres.NAME)
            while (g.moveToNext()) {
                val idGenero = g.getLong(iId)
                val nome = limparGenero(g.getString(iNome))
                val uriMembros = MediaStore.Audio.Genres.Members.getContentUri("external", idGenero)
                ctx.contentResolver.query(
                    uriMembros,
                    arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID),
                    null, null, null
                )?.use { m ->
                    val iAudio = m.getColumnIndexOrThrow(MediaStore.Audio.Genres.Members.AUDIO_ID)
                    while (m.moveToNext()) {
                        mapa[m.getLong(iAudio)] = nome
                    }
                }
            }
        }
    } catch (e: Exception) {
    }
    return mapa
}

fun carregarMusicas(ctx: Context): List<Musica> {
    val lista = mutableListOf<Musica>()
    try {
        val generos = mapaGeneros(ctx)
        val baixados = ctx.getSharedPreferences("generos", Context.MODE_PRIVATE)
        val colecao = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val campos = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION
        )
        val filtro = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 30000"
        val ordem = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        ctx.contentResolver.query(colecao, campos, filtro, null, ordem)?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val iTitulo = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val iArtista = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val iDuracao = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                var artista = c.getString(iArtista) ?: "Artista desconhecido"
                if (artista == "<unknown>") artista = "Artista desconhecido"
                val genero = generos[id]
                    ?: baixados.getString(id.toString(), null)?.let { limparGenero(it) }
                    ?: "Sem gênero"
                lista.add(
                    Musica(
                        id = id,
                        titulo = c.getString(iTitulo) ?: "Sem título",
                        artista = artista,
                        genero = genero,
                        duracao = c.getLong(iDuracao),
                        uri = ContentUris.withAppendedId(colecao, id)
                    )
                )
            }
        }
    } catch (e: Exception) {
    }
    return lista
}

fun carregarVideos(ctx: Context): List<Video> {
    val lista = mutableListOf<Video>()
    try {
        val colecao = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val campos = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DURATION
        )
        val ordem = "${MediaStore.Video.Media.DATE_ADDED} DESC"
        ctx.contentResolver.query(colecao, campos, null, null, ordem)?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val iTitulo = c.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
            val iDuracao = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                lista.add(
                    Video(
                        id = id,
                        titulo = c.getString(iTitulo) ?: "Sem título",
                        duracao = c.getLong(iDuracao),
                        uri = ContentUris.withAppendedId(colecao, id)
                    )
                )
            }
        }
    } catch (e: Exception) {
    }
    return lista
}

// ---------------------------------------------------------------- Busca online

private fun baixarTexto(endereco: String): String {
    val con = URL(endereco).openConnection() as HttpURLConnection
    con.connectTimeout = 15000
    con.readTimeout = 15000
    con.setRequestProperty("Accept", "application/json")
    con.setRequestProperty("User-Agent", "MaiconPlayer/4.0 (Android)")
    try {
        val codigo = con.responseCode
        if (codigo !in 200..299) throw Exception("HTTP $codigo")
        return con.inputStream.bufferedReader().use { it.readText() }
    } finally {
        con.disconnect()
    }
}

// 1ª opção: Audius (música inteira)
private fun buscarAudius(termo: String): List<FaixaOnline> {
    val chave = if (CHAVE_AUDIUS.isBlank()) "" else "&api_key=${URLEncoder.encode(CHAVE_AUDIUS, "UTF-8")}"
    val extra = "app_name=MaiconPlayer$chave"
    val base = "https://api.audius.co/v1/tracks"
    val endereco = if (termo.isBlank()) {
        "$base/trending?limit=30&$extra"
    } else {
        "$base/search?query=${URLEncoder.encode(termo.trim(), "UTF-8")}&limit=30&$extra"
    }
    val dados = JSONObject(baixarTexto(endereco)).getJSONArray("data")
    val lista = mutableListOf<FaixaOnline>()
    for (i in 0 until dados.length()) {
        val t = dados.getJSONObject(i)
        if (t.optBoolean("is_stream_gated", false)) continue
        val id = t.optString("id", "")
        if (id.isEmpty()) continue
        val artista = t.optJSONObject("user")?.optString("name") ?: ""
        val baixavel = t.optBoolean("is_downloadable", false) &&
            !t.optBoolean("is_download_gated", false)
        lista.add(
            FaixaOnline(
                id = id,
                titulo = t.optString("title", "Sem título"),
                artista = artista,
                genero = t.optString("genre", ""),
                duracao = t.optLong("duration", 0L) * 1000,
                url = "$base/$id/stream?$extra",
                urlBaixar = "$base/$id/download?$extra",
                baixavel = baixavel
            )
        )
    }
    return lista
}

// 2ª opção: Jamendo (música inteira, precisa do Client ID grátis)
private fun buscarJamendo(termo: String): List<FaixaOnline> {
    if (CLIENT_ID_JAMENDO.isBlank()) return emptyList()
    val busca = if (termo.isBlank()) {
        "&order=popularity_week"
    } else {
        "&search=${URLEncoder.encode(termo.trim(), "UTF-8")}"
    }
    val endereco = "https://api.jamendo.com/v3.0/tracks/?client_id=" +
        URLEncoder.encode(CLIENT_ID_JAMENDO, "UTF-8") +
        "&format=json&limit=30&type=single+albumtrack&include=musicinfo&audioformat=mp32" +
        busca
    val resultados = JSONObject(baixarTexto(endereco)).getJSONArray("results")
    val lista = mutableListOf<FaixaOnline>()
    for (i in 0 until resultados.length()) {
        val t = resultados.getJSONObject(i)
        val audio = t.optString("audio", "")
        if (audio.isEmpty()) continue
        val baixar = t.optString("audiodownload", "")
        val generos = t.optJSONObject("musicinfo")
            ?.optJSONObject("tags")
            ?.optJSONArray("genres")
        lista.add(
            FaixaOnline(
                id = "j" + t.optString("id", i.toString()),
                titulo = t.optString("name", "Sem título").trim(),
                artista = t.optString("artist_name", ""),
                genero = if (generos != null && generos.length() > 0) generos.optString(0, "") else "",
                duracao = t.optLong("duration", 0L) * 1000,
                url = audio,
                urlBaixar = baixar,
                baixavel = t.optBoolean("audiodownload_allowed", false) && baixar.isNotEmpty()
            )
        )
    }
    return lista
}

// 3ª opção: prévias de 30 segundos do iTunes (sem cadastro)
private fun buscarItunes(termo: String): List<FaixaOnline> {
    val consulta = if (termo.isBlank()) "hits" else termo.trim()
    val endereco = "https://itunes.apple.com/search?term=${URLEncoder.encode(consulta, "UTF-8")}" +
        "&media=music&entity=song&limit=30&country=BR"
    val resultados = JSONObject(baixarTexto(endereco)).getJSONArray("results")
    val lista = mutableListOf<FaixaOnline>()
    for (i in 0 until resultados.length()) {
        val t = resultados.getJSONObject(i)
        val previa = t.optString("previewUrl", "")
        if (previa.isEmpty()) continue
        lista.add(
            FaixaOnline(
                id = "i" + t.optLong("trackId", i.toLong()).toString(),
                titulo = t.optString("trackName", "Sem título"),
                artista = t.optString("artistName", "") + " · prévia 30s",
                genero = t.optString("primaryGenreName", ""),
                duracao = 30000L,
                url = previa,
                urlBaixar = "",
                baixavel = false
            )
        )
    }
    return lista
}

suspend fun buscarOnline(termo: String): List<FaixaOnline> = withContext(Dispatchers.IO) {
    var lista: List<FaixaOnline> = emptyList()
    try {
        lista = buscarAudius(termo)
    } catch (e: Exception) {
    }
    if (lista.isEmpty()) {
        try {
            lista = buscarJamendo(termo)
        } catch (e: Exception) {
        }
    }
    if (lista.isEmpty()) {
        lista = buscarItunes(termo)
    }
    lista
}
