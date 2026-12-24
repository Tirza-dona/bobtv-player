package com.tirzadona.bobtv

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Controle de clientes do dono do app.
 * O app baixa um JSON simples (clientes.json) de um endereço do dono e
 * confere se o cliente está ativo e em dia. Formato esperado:
 * { "clients": { "servidor|usuario": {"active": true, "expires": "2026-12-31"} } }
 * - chave Xtream: servidor|usuario (minúsculos, servidor sem barra no fim)
 * - chave M3U: o primeiro link M3U completo usado no login
 * Se LICENSE_URL estiver vazio, o controle fica desligado e o app abre normal.
 * Sem rede ou com erro no servidor, o app LIBERA (não pune cliente pagante offline).
 */
object LicenseGate {
    private const val LICENSE_URL = "__LICENSE_URL__"

    data class Verdict(val ok: Boolean, val message: String = "")

    fun clientKey(s: Session): String {
        return if (s.mode == "m3u") {
            s.m3uUrls.split('\n', ';', '\r').map { it.trim() }.firstOrNull { it.isNotBlank() } ?: ""
        } else {
            (s.server.trim() + "|" + s.user.trim()).lowercase()
        }
    }

    fun check(ctx: Context, s: Session): Verdict {
        val url = LICENSE_URL.trim()
        if (url.isBlank() || !url.startsWith("http")) return Verdict(true)
        val key = clientKey(s)
        if (key.isBlank()) return Verdict(true)
        return try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 15000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android TV) BOB-TV")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return Verdict(true)
            }
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()
            val clients = JSONObject(text).optJSONObject("clients")
                ?: return Verdict(false, "Servico nao configurado. Fale com quem te vendeu o BOB-TV.")
            val c = clients.optJSONObject(key)
                ?: return Verdict(false, "Este login nao esta liberado. Fale com quem te vendeu o BOB-TV.")
            if (!c.optBoolean("active", false)) {
                return Verdict(false, "Servico pausado no momento. Fale com quem te vendeu o BOB-TV.")
            }
            val exp = c.optString("expires", "")
            if (exp.isNotBlank()) {
                val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                val end = fmt.parse(exp)
                val today = fmt.parse(fmt.format(Date()))
                if (end != null && today != null && today.after(end)) {
                    return Verdict(false, "Sua assinatura venceu em $exp. Renove com quem te vendeu o BOB-TV pra voltar a assistir.")
                }
            }
            Verdict(true)
        } catch (e: Exception) {
            Verdict(true)
        }
    }
}
