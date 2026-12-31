package com.maicon.midia

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast

fun abrirEspelhamento(ctx: Context) {
    val opcoes = listOf(
        Settings.ACTION_CAST_SETTINGS,
        "android.settings.WIFI_DISPLAY_SETTINGS",
        Settings.ACTION_WIRELESS_SETTINGS
    )
    for (acao in opcoes) {
        try {
            ctx.startActivity(Intent(acao).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (e: Exception) {
        }
    }
    Toast.makeText(
        ctx,
        "Deslize o painel rápido de cima e toque em Transmitir, Smart View ou Espelhar tela.",
        Toast.LENGTH_LONG
    ).show()
}
