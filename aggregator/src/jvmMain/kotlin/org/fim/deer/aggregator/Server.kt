package org.fim.deer.aggregator

import com.ionspin.kotlin.bignum.integer.BigInteger
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import org.fim.wallet.adapter.`in`.module.Wallet
import org.fim.wallet.adapter.`in`.module.defaultDependencyInit
import org.fim.wallet.adapter.`in`.module.getAllCredentials
import org.fim.wallet.adapter.`in`.module.storeCredential
import org.fim.wallet.adapter.`in`.module.storePresentation
import org.fim.wallet.domain.MutableCreationExtras
import org.fim.wallet.domain.credential.ConsentCredential
import org.fim.wallet.domain.credential.Credential
import org.fim.wallet.domain.credential.DeviceSpecificationsCredential
import org.fim.wallet.domain.credential.PrequalificationCredential
import org.fim.wallet.domain.presentation.AggregatorPresentation

@Serializable
data class TimeframeRequest(val tStart: String, val tEnd: String)

fun main() = runBlocking { startServer() }

suspend fun startServer() {
    val (agentWallet, aggregatorWallet, tsoWallet) = bootstrapWallets()

    embeddedServer(Netty, port = 8080) {
        install(ContentNegotiation) { json() }

        routing {
            // OEM -> Agent: Credential importieren
            post("/agent/credentials/import") {
                val body = call.receive<JsonElement>()
                agentWallet.storeCredential(body)
                call.respondText("OK")
            }

            // Agent -> Aggregator: Credentials importieren
            post("/aggregator/credentials") {
                val body = call.receive<JsonElement>()
                aggregatorWallet.storeCredential(body)
                call.respondText("OK")
            }

            // Aggregator -> TSO: Presentation bauen und zurückgeben
            post("/aggregator/presentations") {
                val req = call.receive<TimeframeRequest>()
                val tStart = BigInteger.parseString(req.tStart)
                val tEnd = BigInteger.parseString(req.tEnd)

                val creds = collectTriples(aggregatorWallet)
                if (creds.isEmpty()) {
                    call.respond(HttpStatusCode.BadRequest, "Keine vollständigen Credential-Trios gefunden.")
                    return@post
                }

                val extras = MutableCreationExtras(
                    AggregatorPresentation::tStart to tStart,
                    AggregatorPresentation::tEnd to tEnd
                )
                val pres = aggregatorWallet.createPresentation<AggregatorPresentation>(creds, extras)
                aggregatorWallet.storePresentation(pres)

                call.respondText(pres.toJson().toString(), ContentType.Application.Json)
            }

            // TSO: Presentation verifizieren
            post("/tso/presentations/verify") {
                val body = call.receiveText()
                val serializer = tsoWallet.getModuleSerializer()
                val pres = serializer.decodeFromString(AggregatorPresentation.serializer(), body)
                val ok = tsoWallet.verifyPresentation(pres)
                if (ok) {
                    tsoWallet.storePresentation(pres)
                    call.respond(HttpStatusCode.OK, "valid")
                } else {
                    call.respond(HttpStatusCode.BadRequest, "invalid")
                }
            }
        }
    }.start(wait = true)
}

private suspend fun bootstrapWallets(): Triple<Wallet, Wallet, Wallet> {
    val agent = Wallet { defaultDependencyInit() }
    val aggregator = Wallet { defaultDependencyInit() }
    val tso = Wallet { defaultDependencyInit() }
    return Triple(agent, aggregator, tso)
}

/**
 * Sammelt DeviceSpec + PreQuali + Consent je deviceID und baut die Liste
 * in der Reihenfolge, die AggregatorPresentation erwartet (DS, PreQ, Consent pro Agent).
 */
private fun collectTriples(wallet: Wallet): List<Credential> {
    val deviceSpecs = wallet.getAllCredentials<DeviceSpecificationsCredential>()
    val prequals = wallet.getAllCredentials<PrequalificationCredential>().associateBy { it.deviceID }
    val consents = wallet.getAllCredentials<ConsentCredential>().associateBy { it.deviceID }

    val triples = mutableListOf<Credential>()
    deviceSpecs.forEach { ds ->
        val preq = prequals[ds.deviceID]
        val cons = consents[ds.deviceID]
        if (preq != null && cons != null) {
            triples += listOf(ds, preq, cons)
        }
    }
    return triples
}
