package com.maicon.midia

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Visualizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object Efeitos {

    var ganhoDb by mutableIntStateOf(6)
    var graves by mutableIntStateOf(0)
    var eqAtivo by mutableStateOf(true)
    var disponivel by mutableStateOf(false)
    var nivelMin by mutableIntStateOf(-1500)
    var nivelMax by mutableIntStateOf(1500)
    var faixasHz by mutableStateOf<List<Int>>(emptyList())
    var presets by mutableStateOf<List<String>>(emptyList())
    val niveis = mutableStateListOf<Int>()
    var sessaoAudio = 0

    private var eq: Equalizer? = null
    private var turbo: LoudnessEnhancer? = null
    private var bass: BassBoost? = null
    private var prefs: SharedPreferences? = null
    private var niveisSalvos: List<Int> = emptyList()
    private var carregado = false

    fun carregarPrefs(ctx: Context) {
        if (carregado) return
        val p = ctx.applicationContext.getSharedPreferences("audio", Context.MODE_PRIVATE)
        prefs = p
        ganhoDb = p.getInt("ganho", 6)
        graves = p.getInt("graves", 0)
        eqAtivo = p.getBoolean("eqAtivo", true)
        niveisSalvos = (p.getString("niveis", "") ?: "").split(",").mapNotNull { it.toIntOrNull() }
        carregado = true
    }

    fun iniciar(sessao: Int) {
        liberar()
        sessaoAudio = sessao
        try { eq = Equalizer(0, sessao) } catch (ex: Exception) { eq = null }
        try { turbo = LoudnessEnhancer(sessao) } catch (ex: Exception) { turbo = null }
        try { bass = BassBoost(0, sessao) } catch (ex: Exception) { bass = null }

        val e = eq
        if (e != null) {
            try {
                val n = e.numberOfBands.toInt()
                val faixa = e.bandLevelRange
                nivelMin = faixa[0].toInt()
                nivelMax = faixa[1].toInt()
                faixasHz = (0 until n).map { e.getCenterFreq(it.toShort()) / 1000 }
                presets = (0 until e.numberOfPresets.toInt()).map { e.getPresetName(it.toShort()) }
                niveis.clear()
                for (i in 0 until n) {
                    niveis.add((niveisSalvos.getOrNull(i) ?: 0).coerceIn(nivelMin, nivelMax))
                }
            } catch (ex: Exception) {
            }
        }
        disponivel = e != null
        aplicar()
    }

    private fun aplicar() {
        try {
            eq?.let { e ->
                e.enabled = eqAtivo
                for (i in niveis.indices) {
                    e.setBandLevel(i.toShort(), niveis[i].toShort())
                }
            }
        } catch (ex: Exception) {
        }
        try {
            turbo?.let { t ->
                t.setTargetGain(ganhoDb * 100)
                t.enabled = ganhoDb > 0
            }
        } catch (ex: Exception) {
        }
        try {
            bass?.let { b ->
                if (b.strengthSupported) b.setStrength(graves.toShort())
                b.enabled = graves > 0
            }
        } catch (ex: Exception) {
        }
    }

    fun definirGanho(db: Int) {
        ganhoDb = db
        aplicar()
        salvar()
    }

    fun definirGraves(valor: Int) {
        graves = valor
        aplicar()
        salvar()
    }

    fun definirEq(ativo: Boolean) {
        eqAtivo = ativo
        aplicar()
        salvar()
    }

    fun definirBanda(i: Int, nivel: Int) {
        if (i !in niveis.indices) return
        niveis[i] = nivel.coerceIn(nivelMin, nivelMax)
        aplicar()
        salvar()
    }

    fun usarPreset(indice: Int) {
        val e = eq ?: return
        try {
            e.usePreset(indice.toShort())
            for (i in niveis.indices) {
                niveis[i] = e.getBandLevel(i.toShort()).toInt()
            }
        } catch (ex: Exception) {
        }
        salvar()
    }

    fun zerarEq() {
        for (i in niveis.indices) niveis[i] = 0
        aplicar()
        salvar()
    }

    private fun salvar() {
        niveisSalvos = niveis.toList()
        prefs?.edit()
            ?.putInt("ganho", ganhoDb)
            ?.putInt("graves", graves)
            ?.putBoolean("eqAtivo", eqAtivo)
            ?.putString("niveis", niveis.joinToString(","))
            ?.apply()
    }

    fun liberar() {
        try { eq?.release() } catch (ex: Exception) { }
        try { turbo?.release() } catch (ex: Exception) { }
        try { bass?.release() } catch (ex: Exception) { }
        eq = null
        turbo = null
        bass = null
    }
}

object Espectro {

    const val NUM = 32

    var barras by mutableStateOf(FloatArray(NUM))
    var graves by mutableFloatStateOf(0f)

    private var viz: Visualizer? = null

    private val limites = IntArray(NUM + 1).also { arr ->
        arr[0] = 1
        for (i in 1..NUM) {
            val alvo = Math.pow(220.0, i.toDouble() / NUM).toInt()
            arr[i] = maxOf(arr[i - 1] + 1, alvo)
        }
    }

    fun iniciar(sessao: Int) {
        parar()
        if (sessao == 0) return
        try {
            val v = Visualizer(sessao)
            val faixa = Visualizer.getCaptureSizeRange()
            v.captureSize = 1024.coerceIn(faixa[0], faixa[1])
            v.setDataCaptureListener(
                object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(
                        visualizer: Visualizer?, waveform: ByteArray?, samplingRate: Int
                    ) {
                    }

                    override fun onFftDataCapture(
                        visualizer: Visualizer?, fft: ByteArray?, samplingRate: Int
                    ) {
                        if (fft != null) processar(fft)
                    }
                },
                Visualizer.getMaxCaptureRate(),
                false,
                true
            )
            v.enabled = true
            viz = v
        } catch (ex: Exception) {
            viz = null
        }
    }

    fun parar() {
        try {
            viz?.enabled = false
            viz?.release()
        } catch (ex: Exception) {
        }
        viz = null
        barras = FloatArray(NUM)
        graves = 0f
    }

    private fun processar(fft: ByteArray) {
        val bins = fft.size / 2
        val novo = FloatArray(NUM)
        val antigo = barras
        for (i in 0 until NUM) {
            var maior = 0f
            val ini = limites[i]
            val fim = minOf(limites[i + 1], bins - 1)
            for (k in ini..fim) {
                val re = fft[2 * k].toInt()
                val im = fft[2 * k + 1].toInt()
                val mag = Math.sqrt((re * re + im * im).toDouble()).toFloat()
                if (mag > maior) maior = mag
            }
            val v = Math.pow((maior / 110f).coerceIn(0f, 1f).toDouble(), 0.9).toFloat()
            novo[i] = maxOf(v, antigo[i] * 0.8f)
        }
        barras = novo
        graves = (novo[0] + novo[1] + novo[2]) / 3f
    }
}
