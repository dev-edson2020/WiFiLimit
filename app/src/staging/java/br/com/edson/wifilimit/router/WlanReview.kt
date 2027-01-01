package br.com.edson.wifilimit.router

import android.webkit.WebView
import androidx.compose.material3.*
import androidx.compose.runtime.*
import br.com.edson.wifilimit.BuildConfig
import org.json.JSONArray
import org.json.JSONObject

/** No physical transport. Only a network-disabled test document can issue a receipt. */
internal class WlanReview(private val cards: RouterCardsView, private val web: WebView) {
    private var prompt by mutableStateOf<Boolean?>(null)
    private var message by mutableStateOf("Simulação · Tráfego não verificado.")
    private var ticket = 0
    private var busy = false
    private var active = true
    private val isolated get() = RouterAdapters.wlanTransport(
        null, BuildConfig.FAMILY_STAGING, web.url, web.settings.blockNetworkLoads,
        web.settings.allowFileAccess, web.settings.allowContentAccess
    ) == RouterAdapters.WlanTransport.OFFLINE_FIXTURE

    private fun render(enabled: Boolean) {
        cards.setRows(JSONArray().put(JSONObject().put("nome","Celular de teste")
            .put("tipo","internet").put("ref","fixture-wlan").put("periodo","integral")
            .put("estado",if(enabled) "ligado" else "desligado")))
        cards.setInteractivity(true,null,false)
    }
    fun bind() {
        check(isolated && cards.wlanReview == null)
        cards.wlanReview = this
        cards.setToggleListener { row, desired ->
            if (!active || busy || !isolated || row.optString("ref")!="fixture-wlan") false
            else {
                busy = true
                cards.setInteractivity(false,null,false)
                evaluate("prepare("+desired+")") { result ->
                    if (result=="true") prompt=desired else stop("Aparelho não autorizado.")
                }
                true
            }
        }
        busy=true
        read(false,"Simulação · Tráfego não verificado.")
    }
    private fun stop(reason: String = "Alteração não confirmada.") {
        ticket++
        active=false
        prompt=null
        cards.setInteractivity(false,null,false)
        message=reason
    }
    fun close() { stop(); cards.wlanReview=null }
    private fun evaluate(call:String, done:(String)->Unit) {
        if(!active || !isolated) { stop(); return }
        val id=++ticket
        web.postDelayed({ if(active && ticket==id) stop() },5000)
        web.evaluateJavascript("window.fixture."+call) { raw ->
            if(active && ticket==id) {
                ticket++
                if(isolated && raw!=null && raw!="null") done(raw) else stop()
            }
        }
    }
    private fun read(expected:Boolean, feedback:String) {
        evaluate("inspect()") { raw ->
            val state=runCatching { JSONObject(raw).get("enabled") }.getOrNull()
            if(state!=expected) stop() else {
                busy=false
                render(expected)
                message=feedback
            }
        }
    }
    private fun resolve(confirm:Boolean) {
        val desired=prompt ?: return
        prompt=null
        if(!confirm) {
            evaluate("cancel() || true") { read(!desired,"Operação cancelada.") }
            return
        }
        message="Conferindo filtro…"
        evaluate("commit()") { result ->
            when(result) {
                JSONObject.quote("fixture-rule-only") -> read(desired,"Regra conferida na simulação. Tráfego não verificado.")
                JSONObject.quote("restored") -> read(!desired,"Estado anterior restaurado.")
                else -> stop()
            }
        }
    }
    @Composable fun Feedback() {
        Text(message)
        prompt?.let { block ->
            AlertDialog(onDismissRequest={resolve(false)},
                title={Text(if(block) "Aplicar filtro Wi-Fi?" else "Remover filtro Wi-Fi?")},
                text={Text("Celular de teste · Somente simulação")},
                confirmButton={TextButton(onClick={resolve(true)}) { Text("Confirmar") }},
                dismissButton={TextButton(onClick={resolve(false)}) { Text("Cancelar") }})
        }
    }
}
