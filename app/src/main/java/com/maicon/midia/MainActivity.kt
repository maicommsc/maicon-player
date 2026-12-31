package com.maicon.midia

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.Player
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder

private val Azul = Color(0xFF00CAFF)
private val Fundo = Color(0xFF0B0F1A)
private val Painel = Color(0xFF111B3A)

class MainActivity : ComponentActivity() {

    private var controlador: ControladorMidia? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Efeitos.carregarPrefs(applicationContext)
        val ctl = ControladorMidia(applicationContext)
        controlador = ctl
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Azul,
                    onPrimary = Fundo,
                    background = Fundo,
                    surface = Fundo,
                    onSurface = Color.White,
                    onBackground = Color.White
                )
            ) {
                var mostrandoAbertura by rememberSaveable { mutableStateOf(true) }
                Crossfade(
                    targetState = mostrandoAbertura,
                    animationSpec = tween(700),
                    label = "troca"
                ) { abertura ->
                    if (abertura) {
                        Abertura { mostrandoAbertura = false }
                    } else {
                        Principal(ctl)
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        controlador?.liberar()
        controlador = null
        super.onDestroy()
    }
}

// ================================================================ Abertura

@Composable
fun Abertura(aoTerminar: () -> Unit) {
    val escala = remember { Animatable(0.2f) }
    val textoAlpha = remember { Animatable(0f) }
    val infinito = rememberInfiniteTransition(label = "pulso")
    val pulso by infinito.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "p"
    )

    LaunchedEffect(Unit) {
        escala.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 120f))
    }
    LaunchedEffect(Unit) {
        delay(1000)
        textoAlpha.animateTo(1f, tween(1000))
        delay(1600)
        aoTerminar()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Fundo, Painel))),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(modifier = Modifier.size(240.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    for (i in 0..1) {
                        val p = (pulso + i * 0.5f) % 1f
                        drawCircle(
                            color = Azul.copy(alpha = (1f - p) * 0.6f),
                            radius = size.minDimension / 2f * (0.45f + p * 0.55f),
                            style = Stroke(width = 4.dp.toPx())
                        )
                    }
                }
                Canvas(modifier = Modifier.size(110.dp).scale(escala.value)) {
                    drawCircle(color = Azul)
                    val w = size.width
                    val h = size.height
                    val triangulo = Path().apply {
                        moveTo(w * 0.40f, h * 0.30f)
                        lineTo(w * 0.40f, h * 0.70f)
                        lineTo(w * 0.74f, h * 0.50f)
                        close()
                    }
                    drawPath(triangulo, color = Fundo)
                }
            }
            Text(
                text = "Bem-vindo,",
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 22.sp,
                modifier = Modifier.alpha(textoAlpha.value)
            )
            Text(
                text = "Maicon",
                color = Azul,
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.alpha(textoAlpha.value)
            )
        }
    }
}

// ================================================================ Permissões e ajudantes

fun permissoesNecessarias(): Array<String> =
    if (Build.VERSION.SDK_INT >= 33) {
        arrayOf(
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.POST_NOTIFICATIONS
        )
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

fun temPermissao(ctx: Context): Boolean {
    val chave = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    return ContextCompat.checkSelfPermission(ctx, chave) == PackageManager.PERMISSION_GRANTED
}

fun temMicrofone(ctx: Context): Boolean =
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

fun tocarMusicas(ctl: ControladorMidia, lista: List<Musica>, i: Int) {
    val de = maxOf(0, i - 150)
    val ate = minOf(lista.size, i + 150)
    ctl.tocarLista(lista.subList(de, ate).map { it.paraItem() }, i - de)
}

@Composable
fun rememberVoz(aoTexto: (String) -> Unit): () -> Unit {
    val contexto = LocalContext.current
    val lancador = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { r ->
        val texto = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (r.resultCode == Activity.RESULT_OK && !texto.isNullOrBlank()) aoTexto(texto)
    }
    return {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Diga o nome da música ou do artista")
        }
        try {
            lancador.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(
                contexto,
                "Pesquisa por voz indisponível neste aparelho.",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}

// ================================================================ Tela principal

@Composable
fun Principal(ctl: ControladorMidia) {
    val contexto = LocalContext.current
    var permitido by remember { mutableStateOf(temPermissao(contexto)) }
    val pedir = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permitido = temPermissao(contexto) }

    LaunchedEffect(Unit) {
        if (!permitido) pedir.launch(permissoesNecessarias())
    }

    val dono = LocalLifecycleOwner.current
    DisposableEffect(dono) {
        val observador = LifecycleEventObserver { _, evento ->
            if (evento == Lifecycle.Event.ON_RESUME) permitido = temPermissao(contexto)
        }
        dono.lifecycle.addObserver(observador)
        onDispose { dono.lifecycle.removeObserver(observador) }
    }

    var musicas by remember { mutableStateOf<List<Musica>>(emptyList()) }
    var videos by remember { mutableStateOf<List<Video>>(emptyList()) }
    LaunchedEffect(permitido, Baixador.concluidos) {
        if (permitido) {
            musicas = withContext(Dispatchers.IO) { carregarMusicas(contexto) }
            videos = withContext(Dispatchers.IO) { carregarVideos(contexto) }
        }
    }

    var aba by rememberSaveable { mutableIntStateOf(0) }
    var playerAberto by remember { mutableStateOf(false) }

    Surface(
        color = Fundo,
        contentColor = Color.White,
        modifier = Modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                Text(
                    text = "Maicon Player",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Azul,
                    modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 8.dp)
                )
                ScrollableTabRow(
                    selectedTabIndex = aba,
                    containerColor = Fundo,
                    contentColor = Azul,
                    edgePadding = 8.dp
                ) {
                    listOf("Músicas", "Gêneros", "Vídeos", "Online", "Reconhecer", "Áudio")
                        .forEachIndexed { i, nome ->
                            Tab(
                                selected = aba == i,
                                onClick = { aba = i },
                                text = { Text(nome) }
                            )
                        }
                }
                Box(modifier = Modifier.weight(1f)) {
                    val pedirAcesso = { pedir.launch(permissoesNecessarias()) }
                    val abrirConfig = {
                        contexto.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", contexto.packageName, null)
                            )
                        )
                    }
                    when (aba) {
                        0 -> if (permitido) AbaMusicas(ctl, musicas) else SemPermissao(pedirAcesso, abrirConfig)
                        1 -> if (permitido) AbaGeneros(ctl, musicas) else SemPermissao(pedirAcesso, abrirConfig)
                        2 -> if (permitido) AbaVideos(videos) else SemPermissao(pedirAcesso, abrirConfig)
                        3 -> AbaOnline(ctl)
                        4 -> AbaReconhecer(ctl, musicas)
                        else -> AbaAudio()
                    }
                }
                if (ctl.temItem) {
                    MiniPlayer(ctl) { playerAberto = true }
                }
            }
            if (playerAberto) {
                BackHandler { playerAberto = false }
                PlayerCheio(ctl) { playerAberto = false }
            }
        }
    }
}

@Composable
fun SemPermissao(aoPedir: () -> Unit, aoAbrirConfig: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Para tocar suas músicas e vídeos, o app precisa de permissão para acessar os arquivos de mídia.",
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = aoPedir) { Text("Permitir acesso") }
        TextButton(onClick = aoAbrirConfig) { Text("Abrir configurações do app") }
    }
}

@Composable
fun Centro(texto: String) {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(texto, color = Color.White.copy(alpha = 0.7f), textAlign = TextAlign.Center)
    }
}

@Composable
fun Titulo(texto: String) {
    Text(
        text = texto,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        color = Azul,
        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
    )
}

@Composable
fun LinhaMidia(titulo: String, sub: String, aoClicar: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { aoClicar() }
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            text = titulo,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = sub,
            fontSize = 13.sp,
            color = Color.White.copy(alpha = 0.6f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ================================================================ Abas

@Composable
fun AbaMusicas(ctl: ControladorMidia, musicas: List<Musica>) {
    var filtro by rememberSaveable { mutableStateOf("") }
    val falar = rememberVoz { filtro = it }
    val lista = remember(musicas, filtro) {
        if (filtro.isBlank()) {
            musicas
        } else {
            val f = filtro.trim().lowercase()
            musicas.filter {
                it.titulo.lowercase().contains(f) ||
                    it.artista.lowercase().contains(f) ||
                    it.genero.lowercase().contains(f)
            }
        }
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
        if (lista.isEmpty()) {
            Centro(
                if (musicas.isEmpty()) "Nenhuma música encontrada no aparelho."
                else "Nada encontrado para essa busca."
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(lista) { i, m ->
                    LinhaMidia(m.titulo, "${m.artista} · ${formatar(m.duracao)}") {
                        tocarMusicas(ctl, lista, i)
                    }
                }
            }
        }
    }
}

@Composable
fun AbaGeneros(ctl: ControladorMidia, musicas: List<Musica>) {
    var escolhido by rememberSaveable { mutableStateOf<String?>(null) }
    val grupos = remember(musicas) {
        musicas.groupBy { it.genero }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
    }
    val atual = escolhido

    if (atual == null || !grupos.containsKey(atual)) {
        if (grupos.isEmpty()) {
            Centro("Nenhuma música encontrada.")
            return
        }
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            itemsIndexed(grupos.entries.toList()) { _, par ->
                LinhaMidia(par.key, "${par.value.size} músicas") { escolhido = par.key }
            }
        }
    } else {
        BackHandler { escolhido = null }
        val lista = grupos[atual] ?: emptyList()
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                text = "◀  $atual",
                fontWeight = FontWeight.Bold,
                color = Azul,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { escolhido = null }
                    .padding(16.dp)
            )
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item {
                    LinhaMidia("▶  Tocar tudo", "${lista.size} músicas") {
                        tocarMusicas(ctl, lista, 0)
                    }
                }
                itemsIndexed(lista) { i, m ->
                    LinhaMidia(m.titulo, "${m.artista} · ${formatar(m.duracao)}") {
                        tocarMusicas(ctl, lista, i)
                    }
                }
            }
        }
    }
}

@Composable
fun AbaVideos(videos: List<Video>) {
    val contexto = LocalContext.current
    if (videos.isEmpty()) {
        Centro("Nenhum vídeo encontrado no aparelho.")
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        itemsIndexed(videos) { _, v ->
            LinhaMidia(v.titulo, formatar(v.duracao)) {
                contexto.startActivity(
                    Intent(contexto, VideoActivity::class.java)
                        .putExtra("uri", v.uri.toString())
                )
            }
        }
    }
}

@Composable
fun LinhaOnline(f: FaixaOnline, aoTocar: () -> Unit, aoBaixar: () -> Unit) {
    val prog = Baixador.progresso[f.id]
    val sub = buildString {
        append(f.artista)
        if (f.genero.isNotBlank()) append(" · ").append(f.genero)
        append(" · ").append(formatar(f.duracao))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { aoTocar() }
            .padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = f.titulo,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        when {
            !f.baixavel -> Text(
                "só online",
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.4f),
                modifier = Modifier.padding(8.dp)
            )
            prog == null || prog == -1 -> Botao("⬇", 22) { aoBaixar() }
            prog == 101 -> Text("✔", fontSize = 22.sp, color = Azul, modifier = Modifier.padding(10.dp))
            else -> Text("$prog%", fontSize = 14.sp, color = Azul, modifier = Modifier.padding(10.dp))
        }
    }
}

@Composable
fun AbaOnline(ctl: ControladorMidia) {
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()
    var consulta by rememberSaveable { mutableStateOf("") }
    var faixas by remember { mutableStateOf<List<FaixaOnline>>(emptyList()) }
    var carregando by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf("") }

    fun buscar(termo: String = consulta) {
        escopo.launch {
            carregando = true
            erro = ""
            try {
                faixas = buscarOnline(termo)
            } catch (e: Exception) {
                erro = "Não foi possível buscar agora. Verifique a internet e tente de novo."
            }
            carregando = false
        }
    }

    val falar = rememberVoz { texto ->
        consulta = texto
        buscar(texto)
    }

    LaunchedEffect(Unit) { buscar() }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = consulta,
            onValueChange = { consulta = it },
            singleLine = true,
            label = { Text("Buscar músicas online") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { buscar() }),
            trailingIcon = {
                Text(
                    "🎤",
                    fontSize = 22.sp,
                    modifier = Modifier.clickable { falar() }.padding(8.dp)
                )
            },
            modifier = Modifier.fillMaxWidth().padding(12.dp)
        )
        Text(
            text = "Resultados do Audius · ⬇ aparece nas faixas liberadas para download",
            fontSize = 12.sp,
            color = Color.White.copy(alpha = 0.5f),
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        if (carregando) {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Azul)
            }
        }
        if (erro.isNotEmpty()) {
            Text(erro, color = Color(0xFFFF8A80), modifier = Modifier.padding(16.dp))
        }
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            itemsIndexed(faixas) { i, f ->
                LinhaOnline(
                    f = f,
                    aoTocar = { ctl.tocarLista(faixas.map { it.paraItem() }, i) },
                    aoBaixar = { Baixador.baixar(contexto, f) }
                )
            }
        }
    }
}

@Composable
fun AbaReconhecer(ctl: ControladorMidia, musicas: List<Musica>) {
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()
    var token by remember { mutableStateOf(Reconhecedor.token(contexto)) }
    var estado by remember { mutableIntStateOf(0) } // 0 parado, 1 ouvindo, 2 identificando
    var mensagem by remember { mutableStateOf("") }
    var resultado by remember { mutableStateOf<Reconhecido?>(null) }
    var locais by remember { mutableStateOf<List<Musica>>(emptyList()) }
    var online by remember { mutableStateOf<List<FaixaOnline>>(emptyList()) }
    var micOk by remember { mutableStateOf(temMicrofone(contexto)) }

    fun iniciar() {
        if (token.isBlank()) {
            mensagem = "Cole primeiro o seu token do AudD no campo acima."
            return
        }
        escopo.launch {
            resultado = null
            locais = emptyList()
            online = emptyList()
            mensagem = ""
            estado = 1
            ctl.pausar()
            try {
                val arquivo = Reconhecedor.gravar(contexto, 10)
                estado = 2
                val r = Reconhecedor.identificar(token, arquivo)
                if (r == null) {
                    mensagem = "Não consegui reconhecer essa música. Chegue mais perto da caixa de som e tente de novo."
                } else {
                    resultado = r
                    val chave = r.titulo.lowercase()
                    locais = musicas.filter { it.titulo.lowercase().contains(chave) }
                    try {
                        online = buscarOnline("${r.titulo} ${r.artista}")
                    } catch (e: Exception) {
                    }
                }
            } catch (e: Exception) {
                mensagem = "Erro: ${e.message ?: "falha ao reconhecer"}"
            }
            estado = 0
        }
    }

    val pedirMic = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { ok ->
        micOk = ok
        if (ok) iniciar()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        OutlinedTextField(
            value = token,
            onValueChange = {
                token = it
                Reconhecedor.salvarToken(contexto, it)
            },
            singleLine = true,
            label = { Text("Token do AudD") },
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = "Para pegar o token: abra dashboard.audd.io no navegador, crie a conta grátis (300 reconhecimentos, sem cartão) e copie o token.",
            fontSize = 12.sp,
            color = Color.White.copy(alpha = 0.5f),
            modifier = Modifier.padding(top = 6.dp, bottom = 20.dp)
        )

        Box(
            modifier = Modifier
                .size(140.dp)
                .align(Alignment.CenterHorizontally)
                .background(if (estado == 0) Azul else Painel, CircleShape)
                .clickable(enabled = estado == 0) {
                    if (micOk) iniciar() else pedirMic.launch(Manifest.permission.RECORD_AUDIO)
                },
            contentAlignment = Alignment.Center
        ) {
            if (estado == 0) {
                Text("🎧", fontSize = 56.sp)
            } else {
                CircularProgressIndicator(color = Azul)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = when (estado) {
                1 -> "Ouvindo… deixe a música tocando perto do celular"
                2 -> "Identificando…"
                else -> if (mensagem.isNotEmpty()) mensagem
                else "Toque no botão para reconhecer a música que está tocando"
            },
            textAlign = TextAlign.Center,
            color = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.fillMaxWidth()
        )

        resultado?.let { r ->
            Spacer(Modifier.height(20.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Painel, RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Text("Reconhecida!", color = Azul, fontSize = 12.sp)
                Text(r.titulo, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(r.artista, fontSize = 16.sp)
                if (r.album.isNotBlank()) {
                    Text(r.album, fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f))
                }
            }

            if (locais.isNotEmpty()) {
                Titulo("No seu aparelho")
                locais.forEachIndexed { i, m ->
                    LinhaMidia(m.titulo, "${m.artista} · ${formatar(m.duracao)}") {
                        tocarMusicas(ctl, locais, i)
                    }
                }
            }
            if (online.isNotEmpty()) {
                Titulo("Online (Audius)")
                online.forEachIndexed { i, f ->
                    LinhaOnline(
                        f = f,
                        aoTocar = { ctl.tocarLista(online.map { it.paraItem() }, i) },
                        aoBaixar = { Baixador.baixar(contexto, f) }
                    )
                }
            }
            if (locais.isEmpty() && online.isEmpty()) {
                Text(
                    text = "Não achei essa música no aparelho nem no Audius.",
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 16.dp)
                )
            }

            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = {
                val busca = URLEncoder.encode("${r.titulo} ${r.artista}", "UTF-8")
                try {
                    contexto.startActivity(
                        Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://www.youtube.com/results?search_query=$busca")
                        )
                    )
                } catch (e: Exception) {
                }
            }) { Text("Procurar no YouTube") }
            if (r.link.isNotBlank()) {
                OutlinedButton(onClick = {
                    try {
                        contexto.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.link)))
                    } catch (e: Exception) {
                    }
                }) { Text("Abrir links da música") }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun AbaAudio() {
    val contexto = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Titulo("Volume")
        Button(onClick = {
            val am = contexto.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.setStreamVolume(
                AudioManager.STREAM_MUSIC,
                am.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
                AudioManager.FLAG_SHOW_UI
            )
        }) { Text("Volume do aparelho no máximo") }

        Spacer(Modifier.height(12.dp))
        Text("Reforço de volume: +${Efeitos.ganhoDb} dB")
        Slider(
            value = Efeitos.ganhoDb.toFloat(),
            onValueChange = { Efeitos.definirGanho(it.toInt()) },
            valueRange = 0f..12f,
            steps = 11,
            colors = SliderDefaults.colors(thumbColor = Azul, activeTrackColor = Azul)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { Efeitos.definirGanho(0) }) { Text("Desligar") }
            OutlinedButton(onClick = { Efeitos.definirGanho(6) }) { Text("Padrão +6") }
            OutlinedButton(onClick = { Efeitos.definirGanho(12) }) { Text("Máximo +12") }
        }
        Text(
            text = "Perto do máximo o som pode distorcer, estragar o alto-falante e cansar o ouvido. Use com cuidado.",
            fontSize = 12.sp,
            color = Color.White.copy(alpha = 0.5f),
            modifier = Modifier.padding(top = 6.dp)
        )

        Titulo("Graves")
        Text("Reforço de graves: ${Efeitos.graves / 10}%")
        Slider(
            value = Efeitos.graves.toFloat(),
            onValueChange = { Efeitos.definirGraves(it.toInt()) },
            valueRange = 0f..1000f,
            colors = SliderDefaults.colors(thumbColor = Azul, activeTrackColor = Azul)
        )

        Titulo("Equalizador")
        if (!Efeitos.disponivel) {
            Text(
                "O equalizador ainda não está pronto. Toque uma música e volte aqui.",
                color = Color.White.copy(alpha = 0.6f)
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = Efeitos.eqAtivo,
                    onCheckedChange = { Efeitos.definirEq(it) }
                )
                Spacer(Modifier.width(12.dp))
                Text(if (Efeitos.eqAtivo) "Ligado" else "Desligado")
            }
            if (Efeitos.presets.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Efeitos.presets.forEachIndexed { i, nome ->
                        OutlinedButton(onClick = { Efeitos.usarPreset(i) }) { Text(nome) }
                    }
                    OutlinedButton(onClick = { Efeitos.zerarEq() }) { Text("Zerar") }
                }
            }
            for (i in Efeitos.niveis.indices) {
                val hz = Efeitos.faixasHz.getOrNull(i) ?: 0
                val rotulo = if (hz >= 1000) "${hz / 1000} kHz" else "$hz Hz"
                val db = Efeitos.niveis[i] / 100f
                Text("$rotulo   ${"%.1f".format(db)} dB", fontSize = 13.sp)
                Slider(
                    value = Efeitos.niveis[i].toFloat(),
                    onValueChange = { Efeitos.definirBanda(i, it.toInt()) },
                    valueRange = Efeitos.nivelMin.toFloat()..Efeitos.nivelMax.toFloat(),
                    colors = SliderDefaults.colors(thumbColor = Azul, activeTrackColor = Azul)
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ================================================================ Player

@Composable
fun rememberPosicao(ctl: ControladorMidia): Long {
    var pos by remember { mutableStateOf(0L) }
    LaunchedEffect(ctl.tocando, ctl.titulo, ctl.pronto) {
        while (true) {
            pos = ctl.posicaoAtual()
            delay(300)
        }
    }
    return pos
}

@Composable
fun Botao(texto: String, tamanho: Int = 28, ativo: Boolean = true, aoClicar: () -> Unit) {
    Text(
        text = texto,
        fontSize = tamanho.sp,
        color = Color.White,
        modifier = Modifier
            .alpha(if (ativo) 1f else 0.4f)
            .clickable { aoClicar() }
            .padding(10.dp)
    )
}

@Composable
fun MiniPlayer(ctl: ControladorMidia, aoAbrir: () -> Unit) {
    val pos = rememberPosicao(ctl)
    val fracao = if (ctl.duracao > 0) (pos.toFloat() / ctl.duracao).coerceIn(0f, 1f) else 0f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Painel)
            .clickable { aoAbrir() }
    ) {
        LinearProgressIndicator(
            progress = { fracao },
            modifier = Modifier.fillMaxWidth(),
            color = Azul,
            trackColor = Color.White.copy(alpha = 0.2f)
        )
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = ctl.titulo,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sub = if (!ctl.tocando && pos > 1000) {
                    "Continuar de ${formatar(pos)} · ${ctl.artista}"
                } else {
                    ctl.artista
                }
                Text(
                    text = sub,
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Botao("⏮", 22) { ctl.anterior() }
            Botao(if (ctl.tocando) "❚❚" else "▶", 26) { ctl.alternar() }
            Botao("⏭", 22) { ctl.proxima() }
        }
    }
}

@Composable
fun Visualizador(modifier: Modifier) {
    val n = Espectro.NUM
    val exibido = remember { FloatArray(n) }
    var quadro by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos {
                val alvo = Espectro.barras
                for (i in 0 until n) {
                    val a = if (i < alvo.size) alvo[i] else 0f
                    val ritmo = if (a > exibido[i]) 0.6f else 0.15f
                    exibido[i] += (a - exibido[i]) * ritmo
                }
                quadro += 1
            }
        }
    }

    Canvas(modifier = modifier) {
        val gatilho = quadro
        val graves = (exibido[0] + exibido[1] + exibido[2]) / 3f
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Azul.copy(alpha = (0.12f + graves * 0.5f).coerceIn(0f, 1f)),
                    Color.Transparent
                ),
                center = Offset(size.width / 2f, size.height),
                radius = size.width * (0.5f + graves * 0.5f)
            )
        )
        val folga = 4.dp.toPx()
        val largura = (size.width - folga * (n - 1)) / n
        for (i in 0 until n) {
            val altura = (exibido[i] * size.height * 0.95f).coerceAtLeast(4.dp.toPx())
            val cor = Color.hsv(180f + i * (150f / n), 0.75f, 1f)
            drawRoundRect(
                color = cor,
                topLeft = Offset(i * (largura + folga), size.height - altura),
                size = Size(largura, altura),
                cornerRadius = CornerRadius(largura / 2f, largura / 2f)
            )
        }
        if (gatilho < 0) return@Canvas
    }
}

@Composable
fun PlayerCheio(ctl: ControladorMidia, aoFechar: () -> Unit) {
    val contexto = LocalContext.current
    val vistaTela = LocalView.current
    val pos = rememberPosicao(ctl)
    val dur = ctl.duracao.coerceAtLeast(1L)
    var arrastando by remember { mutableStateOf(false) }
    var valorArrasto by remember { mutableStateOf(0f) }
    var modoTv by remember { mutableStateOf(false) }

    var micOk by remember { mutableStateOf(temMicrofone(contexto)) }
    val pedirMic = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { micOk = it }

    DisposableEffect(Unit) {
        vistaTela.keepScreenOn = true
        onDispose { vistaTela.keepScreenOn = false }
    }

    DisposableEffect(micOk, ctl.pronto) {
        if (micOk && ctl.pronto) Espectro.iniciar(Efeitos.sessaoAudio)
        onDispose { Espectro.parar() }
    }

    BackHandler(enabled = modoTv) { modoTv = false }

    if (modoTv) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Fundo, Painel)))
                .clickable { modoTv = false }
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                Visualizador(Modifier.fillMaxSize())
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = ctl.titulo,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = ctl.artista,
                fontSize = 20.sp,
                color = Color.White.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Toque na tela para sair do modo TV",
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.4f)
            )
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Fundo, Painel)))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "▼",
                    fontSize = 24.sp,
                    modifier = Modifier.clickable { aoFechar() }.padding(8.dp)
                )
                Spacer(Modifier.weight(1f))
                Botao("📺 Espelhar", 14) { abrirEspelhamento(contexto) }
                Botao("🎆 Modo TV", 14) { modoTv = true }
            }
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier.fillMaxWidth().height(240.dp),
                contentAlignment = Alignment.Center
            ) {
                Visualizador(Modifier.fillMaxSize())
                if (!micOk) {
                    Button(onClick = { pedirMic.launch(Manifest.permission.RECORD_AUDIO) }) {
                        Text("Ativar visualizador")
                    }
                }
            }
            if (!micOk) {
                Text(
                    text = "O Android exige a permissão de microfone para o visualizador. O app não grava nada.",
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.5f),
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = ctl.titulo,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = ctl.artista,
                fontSize = 16.sp,
                color = Color.White.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(16.dp))
            Slider(
                value = if (arrastando) valorArrasto else pos.toFloat().coerceIn(0f, dur.toFloat()),
                onValueChange = {
                    arrastando = true
                    valorArrasto = it
                },
                onValueChangeFinished = {
                    ctl.buscar(valorArrasto.toLong())
                    arrastando = false
                },
                valueRange = 0f..dur.toFloat(),
                colors = SliderDefaults.colors(thumbColor = Azul, activeTrackColor = Azul)
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatar(if (arrastando) valorArrasto.toLong() else pos), fontSize = 13.sp)
                Text(formatar(ctl.duracao), fontSize = 13.sp)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Botao("🔀", 24, ctl.aleatorio) { ctl.alternarAleatorio() }
                Botao("⏮", 32) { ctl.anterior() }
                Botao(if (ctl.tocando) "❚❚" else "▶", 44) { ctl.alternar() }
                Botao("⏭", 32) { ctl.proxima() }
                Botao(
                    if (ctl.repetir == Player.REPEAT_MODE_ONE) "🔂" else "🔁",
                    24,
                    ctl.repetir != Player.REPEAT_MODE_OFF
                ) { ctl.alternarRepetir() }
            }
            Spacer(Modifier.weight(1f))
        }
    }
}
