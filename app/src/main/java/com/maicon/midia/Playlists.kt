package com.maicon.midia

import android.content.Context
import android.content.SharedPreferences
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Azul = Color(0xFF00CAFF)
private val Fundo = Color(0xFF0B0F1A)
private val Painel = Color(0xFF111B3A)

private val CRITERIOS = listOf(
    "nome" to "Nome",
    "artista" to "Artista",
    "genero" to "Gênero",
    "data" to "Data",
    "duracao" to "Duração"
)

// ================================================================ Dados das playlists

object Biblioteca {

    const val FAVORITOS = "Favoritos"

    var listas by mutableStateOf<Map<String, List<Long>>>(mapOf(FAVORITOS to emptyList()))
        private set
    var criterio by mutableStateOf("nome")
        private set
    var crescente by mutableStateOf(true)
        private set

    private var prefs: SharedPreferences? = null
    private var carregada = false

    fun carregar(ctx: Context) {
        if (carregada) return
        val p = ctx.applicationContext.getSharedPreferences("biblioteca", Context.MODE_PRIVATE)
        prefs = p
        criterio = p.getString("criterio", "nome") ?: "nome"
        crescente = p.getBoolean("crescente", true)
        val mapa = LinkedHashMap<String, List<Long>>()
        mapa[FAVORITOS] = emptyList()
        try {
            val json = JSONObject(p.getString("listas", "{}") ?: "{}")
            val nomes = json.keys()
            while (nomes.hasNext()) {
                val nome = nomes.next()
                val arr = json.getJSONArray(nome)
                val ids = ArrayList<Long>()
                for (i in 0 until arr.length()) ids.add(arr.getLong(i))
                mapa[nome] = ids
            }
        } catch (e: Exception) {
        }
        listas = mapa
        carregada = true
    }

    private fun salvar() {
        val json = JSONObject()
        for ((nome, ids) in listas) {
            val arr = JSONArray()
            for (id in ids) arr.put(id)
            json.put(nome, arr)
        }
        prefs?.edit()
            ?.putString("listas", json.toString())
            ?.putString("criterio", criterio)
            ?.putBoolean("crescente", crescente)
            ?.apply()
    }

    private fun atualizar(nome: String, novos: List<Long>) {
        val mapa = LinkedHashMap<String, List<Long>>(listas)
        mapa[nome] = novos
        listas = mapa
        salvar()
    }

    fun ids(nome: String): List<Long> = listas[nome] ?: emptyList()

    fun ehFavorito(id: Long): Boolean = ids(FAVORITOS).contains(id)

    fun alternarFavorito(id: Long) {
        if (ehFavorito(id)) remover(FAVORITOS, id) else adicionar(FAVORITOS, id)
    }

    fun adicionar(nome: String, id: Long) {
        val atual = ids(nome)
        if (!atual.contains(id)) atualizar(nome, atual + id)
    }

    fun remover(nome: String, id: Long) {
        atualizar(nome, ids(nome).filter { it != id })
    }

    fun mover(nome: String, id: Long, delta: Int) {
        val a = ids(nome).toMutableList()
        val i = a.indexOf(id)
        val j = i + delta
        if (i < 0 || j < 0 || j >= a.size) return
        a.removeAt(i)
        a.add(j, id)
        atualizar(nome, a)
    }

    fun criar(nome: String): Boolean {
        val n = nome.trim()
        if (n.isEmpty() || listas.containsKey(n)) return false
        atualizar(n, emptyList())
        return true
    }

    fun apagar(nome: String) {
        if (nome == FAVORITOS) return
        val mapa = LinkedHashMap<String, List<Long>>(listas)
        mapa.remove(nome)
        listas = mapa
        salvar()
    }

    fun definirOrdem(novo: String, asc: Boolean) {
        criterio = novo
        crescente = asc
        salvar()
    }
}

// ================================================================ Ordenação

fun mapaDatas(ctx: Context): Map<Long, Long> {
    val mapa = HashMap<Long, Long>()
    try {
        ctx.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DATE_ADDED),
            null, null, null
        )?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val iData = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            while (c.moveToNext()) {
                mapa[c.getLong(iId)] = c.getLong(iData)
            }
        }
    } catch (e: Exception) {
    }
    return mapa
}

fun ordenar(
    lista: List<Musica>,
    criterio: String,
    crescente: Boolean,
    datas: Map<Long, Long>
): List<Musica> {
    val ci = String.CASE_INSENSITIVE_ORDER
    val base: Comparator<Musica> = when (criterio) {
        "artista" -> compareBy(ci) { m: Musica -> m.artista }
        "genero" -> compareBy(ci) { m: Musica -> m.genero }
        "data" -> compareBy { m: Musica -> datas[m.id] ?: 0L }
        "duracao" -> compareBy { m: Musica -> m.duracao }
        else -> compareBy(ci) { m: Musica -> m.titulo }
    }
    val completo = base.thenBy(ci) { m: Musica -> m.titulo }
    return lista.sortedWith(if (crescente) completo else completo.reversed())
}

private fun efetivo(comManual: Boolean): String =
    if (!comManual && Biblioteca.criterio == "manual") "nome" else Biblioteca.criterio

@Composable
fun BarraOrdem(comManual: Boolean) {
    val opcoes = if (comManual) listOf("manual" to "Minha ordem") + CRITERIOS else CRITERIOS
    val atual = efetivo(comManual)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Ordenar:", fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f))
        for ((chave, nome) in opcoes) {
            val ativo = atual == chave
            Text(
                text = nome,
                fontSize = 13.sp,
                color = if (ativo) Fundo else Color.White,
                modifier = Modifier
                    .background(if (ativo) Azul else Painel, RoundedCornerShape(16.dp))
                    .clickable {
                        if (ativo) {
                            Biblioteca.definirOrdem(chave, !Biblioteca.crescente)
                        } else {
                            Biblioteca.definirOrdem(chave, chave != "data")
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
        if (atual != "manual") {
            Text(
                text = if (Biblioteca.crescente) "▲ Crescente" else "▼ Decrescente",
                fontSize = 13.sp,
                color = Azul,
                modifier = Modifier
                    .clickable { Biblioteca.definirOrdem(atual, !Biblioteca.crescente) }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    }
}

// ================================================================ Linhas e diálogos

@Composable
fun LinhaMusica(m: Musica, aoTocar: () -> Unit, acoes: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { aoTocar() }
            .padding(start = 16.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = m.titulo,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${m.artista} · ${m.genero} · ${formatar(m.duracao)}",
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        acoes()
    }
}

@Composable
fun DialogoPlaylist(m: Musica, aoFechar: () -> Unit) {
    var nova by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = aoFechar,
        confirmButton = { TextButton(onClick = aoFechar) { Text("Fechar") } },
        title = { Text("Adicionar à playlist") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = m.titulo,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                for (nome in Biblioteca.listas.keys) {
                    val dentro = Biblioteca.ids(nome).contains(m.id)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (dentro) Biblioteca.remover(nome, m.id)
                                else Biblioteca.adicionar(nome, m.id)
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (dentro) "✔" else "＋", color = Azul, modifier = Modifier.width(28.dp))
                        Text(nome)
                    }
                }
                OutlinedTextField(
                    value = nova,
                    onValueChange = { nova = it },
                    singleLine = true,
                    label = { Text("Nova playlist") },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                TextButton(onClick = {
                    val nome = nova.trim()
                    if (Biblioteca.criar(nome)) {
                        Biblioteca.adicionar(nome, m.id)
                        nova = ""
                    }
                }) { Text("Criar e adicionar") }
            }
        }
    )
}

// ================================================================ Aba Músicas

@Composable
fun AbaMusicas(ctl: ControladorMidia, musicas: List<Musica>) {
    val contexto = LocalContext.current
    var filtro by rememberSaveable { mutableStateOf("") }
    val falar = rememberVoz { filtro = it }
    var datas by remember { mutableStateOf<Map<Long, Long>>(emptyMap()) }
    var escolhida by remember { mutableStateOf<Musica?>(null) }

    LaunchedEffect(musicas) {
        datas = withContext(Dispatchers.IO) { mapaDatas(contexto) }
    }

    val criterio = efetivo(false)
    val crescente = Biblioteca.crescente
    val lista = remember(musicas, filtro, datas, criterio, crescente) {
        val f = filtro.trim().lowercase()
        val base = if (f.isEmpty()) {
            musicas
        } else {
            musicas.filter {
                it.titulo.lowercase().contains(f) ||
                    it.artista.lowercase().contains(f) ||
                    it.genero.lowercase().contains(f)
            }
        }
        ordenar(base, criterio, crescente, datas)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = filtro,
            onValueChange = { filtro = it },
            singleLine = true,
            label = { Text("Buscar no aparelho") },
            trailingIcon = {
                Text(
                    "🎤",
                    fontSize = 22.sp,
                    modifier = Modifier.clickable { falar() }.padding(8.dp)
                )
            },
            modifier = Modifier.fillMaxWidth().padding(12.dp)
        )
        BarraOrdem(false)
        if (lista.isEmpty()) {
            Centro(
                if (musicas.isEmpty()) "Nenhuma música encontrada no aparelho."
                else "Nada encontrado para essa busca."
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(lista) { i, m ->
                    LinhaMusica(m, { tocarMusicas(ctl, lista, i) }) {
                        Botao(if (Biblioteca.ehFavorito(m.id)) "♥" else "♡", 22) {
                            Biblioteca.alternarFavorito(m.id)
                        }
                        Botao("⋮", 22) { escolhida = m }
                    }
                }
            }
        }
    }

    escolhida?.let { DialogoPlaylist(it) { escolhida = null } }
}

// ================================================================ Aba Playlists

@Composable
fun AbaPlaylists(ctl: ControladorMidia, musicas: List<Musica>) {
    val contexto = LocalContext.current
    var aberta by rememberSaveable { mutableStateOf<String?>(null) }
    var criando by remember { mutableStateOf(false) }
    var apagando by remember { mutableStateOf(false) }
    var nome by remember { mutableStateOf("") }
    var datas by remember { mutableStateOf<Map<Long, Long>>(emptyMap()) }

    LaunchedEffect(musicas) {
        datas = withContext(Dispatchers.IO) { mapaDatas(contexto) }
    }

    val porId = remember(musicas) { musicas.associateBy { it.id } }
    val atual = aberta

    if (atual == null || !Biblioteca.listas.containsKey(atual)) {
        Column(modifier = Modifier.fillMaxSize()) {
            LinhaMidia("＋  Nova playlist", "Crie uma lista com as músicas que quiser") {
                criando = true
            }
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(Biblioteca.listas.entries.toList()) { _, par ->
                    val total = par.value.count { porId.containsKey(it) }
                    val icone = if (par.key == Biblioteca.FAVORITOS) "♥  " else "♪  "
                    LinhaMidia(icone + par.key, "$total músicas") { aberta = par.key }
                }
            }
        }
        if (criando) {
            AlertDialog(
                onDismissRequest = { criando = false },
                title = { Text("Nova playlist") },
                text = {
                    OutlinedTextField(
                        value = nome,
                        onValueChange = { nome = it },
                        singleLine = true,
                        label = { Text("Nome") }
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (Biblioteca.criar(nome)) {
                            nome = ""
                            criando = false
                        }
                    }) { Text("Criar") }
                },
                dismissButton = { TextButton(onClick = { criando = false }) { Text("Cancelar") } }
            )
        }
    } else {
        BackHandler { aberta = null }
        val criterio = Biblioteca.criterio
        val todas = Biblioteca.ids(atual).mapNotNull { porId[it] }
        val lista = if (criterio == "manual") {
            todas
        } else {
            ordenar(todas, criterio, Biblioteca.crescente, datas)
        }
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                text = "◀  $atual",
                fontWeight = FontWeight.Bold,
                color = Azul,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { aberta = null }
                    .padding(16.dp)
            )
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = {
                    if (lista.isNotEmpty()) tocarMusicas(ctl, lista, 0)
                }) { Text("▶ Tocar tudo") }
                if (atual != Biblioteca.FAVORITOS) {
                    OutlinedButton(onClick = { apagando = true }) { Text("Apagar playlist") }
                }
            }
            BarraOrdem(true)
            if (lista.isEmpty()) {
                Centro("Playlist vazia. Na aba Músicas, toque no ♡ ou no ⋮ de uma música para adicionar.")
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(lista) { i, m ->
                        LinhaMusica(m, { tocarMusicas(ctl, lista, i) }) {
                            if (criterio == "manual") {
                                Botao("▲", 18) { Biblioteca.mover(atual, m.id, -1) }
                                Botao("▼", 18) { Biblioteca.mover(atual, m.id, 1) }
                            }
                            Botao("✕", 18) { Biblioteca.remover(atual, m.id) }
                        }
                    }
                }
            }
        }
        if (apagando) {
            AlertDialog(
                onDismissRequest = { apagando = false },
                title = { Text("Apagar playlist?") },
                text = { Text("A playlist \"$atual\" será apagada. As músicas continuam no aparelho.") },
                confirmButton = {
                    TextButton(onClick = {
                        Biblioteca.apagar(atual)
                        apagando = false
                        aberta = null
                    }) { Text("Apagar") }
                },
                dismissButton = { TextButton(onClick = { apagando = false }) { Text("Cancelar") } }
            )
        }
    }
}
