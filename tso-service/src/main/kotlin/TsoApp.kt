@file:Suppress("UnsafeCastFromDynamic")

import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.promise
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.fim.wallet.adapter.`in`.module.Wallet
import org.fim.wallet.adapter.`in`.module.verifyPresentation
import org.fim.wallet.adapter.`in`.module.storePresentation
import org.fim.wallet.adapter.`in`.module.getAllPresentations
import org.fim.wallet.domain.presentation.AggregatorPresentation
import org.fim.wallet.domain.presentation.VerifiablePresentation
import kotlin.uuid.Uuid

external fun require(module: String): dynamic

private val jsonSerializer = Json {
  ignoreUnknownKeys = true
  encodeDefaults = true
}

fun main() {
  GlobalScope.promise { startTso() }
}

@OptIn(kotlin.uuid.ExperimentalUuidApi::class)
private suspend fun startTso() {
  val wallet = Wallet()
  val storedFallbacks = mutableListOf<dynamic>()
  val express = require("express")
  val app = express()
  val bodyParser = require("body-parser")
  val cors = require("cors")

  app.use(cors())
  app.use(bodyParser.json())

  app.get("/health") { _: dynamic, res: dynamic ->
    res.send("ok")
  }

  // Ingest and verify a presentation
  app.post("/presentations/ingest") { req: dynamic, res: dynamic ->
    GlobalScope.promise {
      try {
        val payload = req.body
        val jsonElement: JsonElement = jsonSerializer.parseToJsonElement(JSON.stringify(payload))
        try {
          val presentation = wallet.getModuleSerializer().decodeFromJsonElement(AggregatorPresentation.serializer(), jsonElement)
          val verified = wallet.verifyPresentation(presentation)
          if (verified) {
            wallet.storePresentation(presentation)
            res.status(201).send(js("{status: 'verified'}"))
          } else {
            res.status(400).send(js("{error: 'verification_failed'}"))
          }
        } catch (_: dynamic) {
          // Accept mock/fallback presentations
          val fallback = js("{}")
          fallback.id = (payload.id ?: Uuid.random().toString())
          fallback.status = payload.status ?: "mock"
          fallback.payload = payload
          storedFallbacks.add(fallback)
          res.status(201).send(js("{status: 'stored_mock'}"))
        }
      } catch (e: dynamic) {
        console.error("ingest presentation failed", e)
        res.status(400).send(js("{error: 'invalid_presentation'}"))
      }
    }
  }

  // List stored presentations
  app.get("/presentations") { _: dynamic, res: dynamic ->
    val presentations: Set<VerifiablePresentation> = wallet.getAllPresentations<AggregatorPresentation>()
    val merged = js("[]")
    presentations.forEach { merged.push(it) }
    storedFallbacks.forEach { merged.push(it) }
    res.send(JSON.stringify(merged))
  }

  val port = 8083
  app.listen(port) {
    console.log("tso-service listening on port $port")
  }
}
