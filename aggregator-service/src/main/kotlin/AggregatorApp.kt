@file:Suppress("UnsafeCastFromDynamic")

import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.promise
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.encodeToString
import org.fim.wallet.adapter.`in`.module.Wallet
import org.fim.wallet.domain.presentation.AggregatorPresentation
import org.fim.wallet.domain.presentation.VerifiablePresentation
import org.fim.wallet.domain.credential.Credential
import org.fim.wallet.domain.credential.ConsentCredential
import org.fim.wallet.domain.credential.DeviceSpecificationsCredential
import org.fim.wallet.domain.credential.PrequalificationCredential
import org.fim.wallet.adapter.`in`.module.getAllCredentials
import org.fim.wallet.adapter.`in`.module.createPresentation
import org.fim.wallet.adapter.`in`.module.storePresentation
import org.fim.wallet.adapter.`in`.module.getAllPresentations
import org.fim.wallet.domain.MutableCreationExtras
import org.fim.wallet.domain.Timestamp
import com.ionspin.kotlin.bignum.integer.BigInteger
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.decodeFromJsonElement
import kotlin.uuid.Uuid

@Suppress("UnsafeCastFromDynamic")
private val nodeRequire: dynamic = js("require")
private fun require(module: String): dynamic = nodeRequire(module)

private val jsonSerializer = Json {
  ignoreUnknownKeys = true
  encodeDefaults = true
}

fun main() {
  GlobalScope.promise { startAggregator() }
}

@OptIn(kotlin.uuid.ExperimentalUuidApi::class)
private suspend fun startAggregator() {
  val wallet = Wallet() // default init
  val presentationStore = mutableListOf<dynamic>()
  val express = require("express")
  val app = express()
  val bodyParser = require("body-parser")
  val cors = require("cors")
  // Ensure relative paths (e.g. snark ceremony files) resolve to /app
  try {
    val process = require("process")
    process.asDynamic().chdir("/app")
  } catch (_: dynamic) {
    // best-effort; ignore if chdir is not available
  }

  app.use(cors())
  app.use(bodyParser.json())

  app.get("/health") { _: dynamic, res: dynamic ->
    res.send("ok")
  }

  // Ingest credential bundle (Consent, DeviceSpec, Prequalification)
  app.post("/ingest/credentials") { req: dynamic, res: dynamic ->
    try {
      val payload = req.body
      val jsonElement: JsonElement = jsonSerializer.parseToJsonElement(JSON.stringify(payload))
      val moduleSerializer = wallet.getModuleSerializer()
      val credential: Credential = moduleSerializer.decodeFromJsonElement(Credential.serializer(), jsonElement)
      val issuerEncoded = moduleSerializer.encodeToString(credential.issuer)
      if (!OemWhitelist.isTrusted(issuerEncoded)) {
        val err = js("{}")
        err.error = "issuer_not_trusted"
        res.status(403).send(err)
        return@post
      }
      wallet.storeCredential(jsonElement)
      res.status(201).send(js("{status: 'stored'}"))
    } catch (e: dynamic) {
      console.error("ingest failed", e)
      val err = js("{}")
      err.error = "invalid credential payload"
      res.status(400).send(err)
    }
  }

  // Aggregate presentation from all buffered credentials (placeholder)
  app.post("/presentations/aggregate") { _: dynamic, res: dynamic ->
    GlobalScope.promise {
      try {
        val creds = mutableListOf<Credential>()
        creds.addAll(wallet.getAllCredentials<ConsentCredential>())
        creds.addAll(wallet.getAllCredentials<DeviceSpecificationsCredential>())
        creds.addAll(wallet.getAllCredentials<PrequalificationCredential>())
        val now = Timestamp.now()
        val creationExtras = MutableCreationExtras(
          AggregatorPresentation::tStart to BigInteger.fromLong(now.value),
          AggregatorPresentation::tEnd to BigInteger.fromLong(now.value + 3_600_000L)
        )
        val presentation: AggregatorPresentation = wallet.createPresentation(creds, creationExtras)
        wallet.storePresentation(presentation)
        presentationStore.add(presentation)
        val body = js("{}")
        body.status = "created"
        body.id = presentation.id.toString()
        res.status(201).send(body)
      } catch (e: dynamic) {
        console.error("aggregate failed", e)
        // Mock fallback so UI/flow can continue without ZKP artifacts
        val fallback = js("{}")
        fallback.id = Uuid.random().toString()
        fallback.status = "mock"
        fallback.agentCount = wallet.getAllCredentials<ConsentCredential>().size
        val nowVal = Timestamp.now().value
        fallback.tStart = nowVal
        fallback.tEnd = nowVal + 3_600_000L
        presentationStore.add(fallback)
        res.status(201).send(fallback)
      }
    }
  }

  // List stored presentations
  app.get("/presentations") { _: dynamic, res: dynamic ->
    val presentations: Set<VerifiablePresentation> = wallet.getAllPresentations<AggregatorPresentation>()
    val merged = js("[]")
    presentations.forEach { merged.push(it) }
    presentationStore.forEach { merged.push(it) }
    res.send(JSON.stringify(merged))
  }

  // Dev endpoint: counts of stored credentials (to debug empty aggregates)
  app.get("/dev/credential-counts") { _: dynamic, res: dynamic ->
    val counts = js("{}")
    counts.consent = wallet.getAllCredentials<ConsentCredential>().size
    counts.deviceSpec = wallet.getAllCredentials<DeviceSpecificationsCredential>().size
    counts.prequal = wallet.getAllCredentials<PrequalificationCredential>().size
    res.send(counts)
  }

  val port = 8082
  app.listen(port) {
    console.log("aggregator-service listening on port $port")
  }
}
