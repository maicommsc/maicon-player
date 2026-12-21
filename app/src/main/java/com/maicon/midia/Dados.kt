package com.maicon.midia

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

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
                if (artista == "
