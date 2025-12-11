package ui

import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.await
import org.w3c.dom.HTMLButtonElement
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.HTMLTextAreaElement
import org.w3c.fetch.Headers
import org.w3c.fetch.RequestInit
import kotlin.js.Json
import kotlin.js.Promise
import kotlin.js.json

private val scope = MainScope()
private const val BASE_URL = "http://localhost:8080"

fun main() {
    render()
    bindEvents()
}

private fun render() {
    val root = document.getElementById("root") ?: return
    root.innerHTML = """
        <style>
          :root { --panel: #f8f9fb; --border: #dfe3e8; --accent: #0f766e; --text: #1f2933; }
          body { font-family: 'Segoe UI', sans-serif; margin: 0; padding: 16px; background: #f4f6f8; color: var(--text); }
          h1 { margin: 0 0 16px 0; font-size: 22px; }
          .grid { display: grid; gap: 16px; grid-template-columns: repeat(auto-fit, minmax(340px, 1fr)); }
          section { background: var(--panel); border: 1px solid var(--border); border-radius: 10px; padding: 14px; box-shadow: 0 4px 10px rgba(0,0,0,0.04); }
          h2 { margin: 0 0 8px 0; font-size: 18px; color: var(--accent); }
          p { margin: 4px 0 8px 0; font-size: 14px; }
          label { display: block; margin-top: 8px; font-weight: 600; font-size: 13px; }
          textarea, input { width: 100%; box-sizing: border-box; margin-top: 4px; padding: 8px; border: 1px solid var(--border); border-radius: 6px; font-family: monospace; }
          .result { background: #fff; border: 1px dashed var(--border); padding: 8px; min-height: 60px; white-space: pre-wrap; border-radius: 6px; margin-top: 8px; }
          button { margin-top: 8px; padding: 8px 10px; border: none; border-radius: 6px; background: var(--accent); color: #fff; cursor: pointer; font-weight: 600; }
          button:hover { background: #0b5f58; }
        </style>
        <h1>Wallet Demo (Agent / Aggregator / TSO)</h1>
        <div class="grid">
          <section id="agent">
            <h2>Agent</h2>
            <p>OEM-Credential JSON importieren und speichern.</p>
            <label>OEM Credential JSON</label>
            <textarea id="agent-cred" rows="8" placeholder='{ ... }'></textarea>
            <button id="btn-agent-import">Importieren</button>
            <div class="result" id="agent-result"></div>
          </section>

          <section id="aggregator">
            <h2>Aggregator</h2>
            <p>Agent-Credentials importieren und Aggregator-Presentation erstellen.</p>
            <label>Agent Credential JSON</label>
            <textarea id="agg-cred" rows="8" placeholder='{ ... }'></textarea>
            <button id="btn-agg-import">Importieren</button>
            <label>tStart (BigInt als String)</label>
            <input id="tstart" type="text" placeholder="z.B. 0" />
            <label>tEnd (BigInt als String)</label>
            <input id="tend" type="text" placeholder="z.B. 1000" />
            <button id="btn-agg-create">Presentation erstellen</button>
            <div class="result" id="agg-result"></div>
          </section>

          <section id="tso">
            <h2>TSO</h2>
            <p>AggregatorPresentation prüfen und Ergebnis anzeigen.</p>
            <label>AggregatorPresentation JSON</label>
            <textarea id="tso-pres" rows="8" placeholder='{ ... }'></textarea>
            <button id="btn-tso-verify">Verifizieren</button>
            <div class="result" id="tso-result"></div>
          </section>
        </div>
    """.trimIndent()
}

private fun bindEvents() {
    val agentInput = document.getElementById("agent-cred") as? HTMLTextAreaElement
    val aggInput = document.getElementById("agg-cred") as? HTMLTextAreaElement
    val tsoInput = document.getElementById("tso-pres") as? HTMLTextAreaElement
    val tStartInput = document.getElementById("tstart") as? HTMLInputElement
    val tEndInput = document.getElementById("tend") as? HTMLInputElement

    val agentResult = document.getElementById("agent-result")
    val aggResult = document.getElementById("agg-result")
    val tsoResult = document.getElementById("tso-result")

    (document.getElementById("btn-agent-import") as? HTMLButtonElement)?.onclick = {
        scope.launch {
            val body = agentInput?.value ?: ""
            agentResult?.textContent = "Sende..."
            agentResult?.textContent = runCatching {
                post("$BASE_URL/agent/credentials/import", body)
            }.fold(
                onSuccess = { "OK" },
                onFailure = { "Fehler: ${it.message}" }
            )
        }
    }

    (document.getElementById("btn-agg-import") as? HTMLButtonElement)?.onclick = {
        scope.launch {
            val body = aggInput?.value ?: ""
            aggResult?.textContent = "Sende..."
            aggResult?.textContent = runCatching {
                post("$BASE_URL/aggregator/credentials", body)
            }.fold(
                onSuccess = { "OK" },
                onFailure = { "Fehler: ${it.message}" }
            )
        }
    }

    (document.getElementById("btn-agg-create") as? HTMLButtonElement)?.onclick = {
        scope.launch {
            val tStart = tStartInput?.value?.ifBlank { null }
            val tEnd = tEndInput?.value?.ifBlank { null }
            aggResult?.textContent = "Sende..."
            if (tStart == null || tEnd == null) {
                aggResult?.textContent = "tStart und tEnd sind erforderlich."
                return@launch
            }
            val payload = json("tStart" to tStart, "tEnd" to tEnd)
            aggResult?.textContent = runCatching {
                post("$BASE_URL/aggregator/presentations", JSON.stringify(payload))
            }.fold(
                onSuccess = { it },
                onFailure = { "Fehler: ${it.message}" }
            )
        }
    }

    (document.getElementById("btn-tso-verify") as? HTMLButtonElement)?.onclick = {
        scope.launch {
            val body = tsoInput?.value ?: ""
            tsoResult?.textContent = "Sende..."
            tsoResult?.textContent = runCatching {
                post("$BASE_URL/tso/presentations/verify", body)
            }.fold(
                onSuccess = { it },
                onFailure = { "Fehler: ${it.message}" }
            )
        }
    }
}

private suspend fun post(path: String, body: String): String {
    val headers = Headers()
    headers.append("Content-Type", "application/json")

    val init = RequestInit(
        method = "POST",
        headers = headers,
        body = body
    )

    val response = window.fetch(path, init).await()
    val text = response.text().await()
    if (!response.ok) throw RuntimeException("HTTP ${response.status}: $text")
    return text
}
