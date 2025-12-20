@file:Suppress("UnsafeCastFromDynamic")

import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.promise
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.encodeToString
import org.fim.wallet.adapter.`in`.module.Wallet
import org.fim.wallet.adapter.`in`.module.issueCredential
import org.fim.wallet.adapter.`in`.module.storeCredential
import kotlin.reflect.typeOf
import org.fim.wallet.adapter.out.signature.EDDSASignatureService
import org.fim.wallet.domain.Timestamp
import org.fim.wallet.domain.credential.ConsentCredential
import org.fim.wallet.domain.credential.DeviceSpecificationsCredential
import org.fim.wallet.domain.credential.PrequalificationCredential
import org.fim.wallet.domain.credential.PrequalificationTypes
import org.fim.wallet.domain.crypto.HashableCreationExtras
import org.fim.wallet.domain.eddsa.PublicKey
import org.fim.wallet.domain.eddsa.Signature
import org.fim.wallet.domain.poseidon.toPoseidonHashable
import com.ionspin.kotlin.bignum.integer.BigInteger
import kotlin.uuid.ExperimentalUuidApi

// Simple Express bindings
external fun require(module: String): dynamic

private val jsonSerializer = Json {
  ignoreUnknownKeys = true
  encodeDefaults = true
}

@OptIn(ExperimentalUuidApi::class)
fun main() {
  // Kotlin/JS entrypoint needs to return a Promise for async startup.
  GlobalScope.promise { startAgent() }
}

@OptIn(ExperimentalUuidApi::class)
private suspend fun startAgent() {
  val wallet = Wallet() // uses defaultDependencyInit internally

  val express = require("express")
  val app = express()
  val bodyParser = require("body-parser")
  val cors = require("cors")

  app.use(cors())
  app.use(bodyParser.json())

  // Health endpoint
  app.get("/health") { _: dynamic, res: dynamic ->
    res.send("ok")
  }

  // Store arbitrary credential JSON using wallet's factory/registry.
  app.post("/credentials") { req: dynamic, res: dynamic ->
    try {
      val payload = req.body
      val jsonElement: JsonElement = jsonSerializer.parseToJsonElement(JSON.stringify(payload))
      wallet.storeCredential(jsonElement)
      res.status(201).send(js("{status: 'stored'}"))
    } catch (e: dynamic) {
      console.error("store credential failed", e)
      res.status(400).send(js("{error: 'invalid credential'}"))
    }
  }

  // TODO: enrich with Consent creation + scheduled send-to-aggregator

  // Dev endpoint: issues sample DeviceSpec, Prequal, Consent credentials and stores them
  app.post("/dev/issue-sample") { _: dynamic, res: dynamic ->
    GlobalScope.promise {
      try {
        val holder: PublicKey = wallet.publicKey
        val deviceId = BigInteger.fromInt(1)
        val eddsa = EDDSASignatureService()
        val (secondaryPriv, secondaryPub) = eddsa.keyPair()
        val moduleSerializer = wallet.getModuleSerializer()
        // Device specification
        val deviceExtras = HashableCreationExtras<org.fim.wallet.domain.poseidon.PoseidonHashable<out Any>>(
          DeviceSpecificationsCredential::deviceID to deviceId.toPoseidonHashable(),
          DeviceSpecificationsCredential::deviceName to "Demo-Device".toPoseidonHashable(),
          DeviceSpecificationsCredential::deviceOEM to "Demo-OEM".toPoseidonHashable(),
          DeviceSpecificationsCredential::electronicDescription to "Demo description".toPoseidonHashable()
        )
        val deviceCred = wallet.issueCredential<DeviceSpecificationsCredential>(holder, deviceExtras)
        wallet.storeCredential(deviceCred)

        // Prequalification
        val prequalExtras = HashableCreationExtras<org.fim.wallet.domain.poseidon.PoseidonHashable<out Any>>(
          PrequalificationCredential::deviceID to deviceId.toPoseidonHashable(),
          PrequalificationCredential::prequalificationType to PrequalificationTypes.FLEX.toPoseidonHashable(),
          PrequalificationCredential::gridConnectionArea to "Zone-1".toPoseidonHashable()
        )
        val prequalCred = wallet.issueCredential<PrequalificationCredential>(holder, prequalExtras)
        wallet.storeCredential(prequalCred)

        // Consent (requires more fields)
        val now = Timestamp.now()
        val hemSig = Signature(
          listOf(
            BigInteger.ZERO,
            BigInteger.ONE,
            BigInteger.fromInt(2)
          )
        )
        val consentExtras = HashableCreationExtras<org.fim.wallet.domain.poseidon.PoseidonHashable<out Any>>(
          ConsentCredential::deviceID to deviceId.toPoseidonHashable(),
          ConsentCredential::hemIssuer to secondaryPub.toPoseidonHashable(),
          ConsentCredential::hemSignature to hemSig.toPoseidonHashable(),
          ConsentCredential::flexibilityGive to BigInteger.fromInt(10).toPoseidonHashable(),
          ConsentCredential::flexibilityReceive to BigInteger.fromInt(5).toPoseidonHashable(),
          ConsentCredential::consentForUsage to PrequalificationTypes.FLEX.toPoseidonHashable(),
          ConsentCredential::tStart to now.toPoseidonHashable(),
          ConsentCredential::tEnd to (now + 3_600_000L).toPoseidonHashable()
        )
        val consentCred = wallet.issueCredential<ConsentCredential>(holder, consentExtras, secondaryPriv)
        wallet.storeCredential(consentCred)

        val body = js("{}")
        body.deviceSpecId = deviceCred.id.toString()
        body.prequalId = prequalCred.id.toString()
        body.consentId = consentCred.id.toString()
        body.deviceSpecJson = moduleSerializer.encodeToString(deviceCred)
        body.prequalJson = moduleSerializer.encodeToString(prequalCred)
        body.consentJson = moduleSerializer.encodeToString(consentCred)
        res.status(201).send(body)
      } catch (e: dynamic) {
        console.error("issue sample failed", e)
        val err = js("{}")
        err.error = "issue_failed"
        res.status(500).send(err)
      }
    }
  }

  // Dev endpoint: list all credentials by type
  app.get("/dev/credentials") { _: dynamic, res: dynamic ->
    val moduleSerializer = wallet.getModuleSerializer()
    val deviceCreds = wallet.getAllCredentials<DeviceSpecificationsCredential>(typeOf<DeviceSpecificationsCredential>())
      .map { moduleSerializer.encodeToString(it) }
    val prequalCreds = wallet.getAllCredentials<PrequalificationCredential>(typeOf<PrequalificationCredential>())
      .map { moduleSerializer.encodeToString(it) }
    val consentCreds = wallet.getAllCredentials<ConsentCredential>(typeOf<ConsentCredential>())
      .map { moduleSerializer.encodeToString(it) }
    val body = js("{}")
    body.deviceSpecs = deviceCreds.toTypedArray()
    body.prequals = prequalCreds.toTypedArray()
    body.consents = consentCreds.toTypedArray()
    res.send(body)
  }

  val port = 8081
  app.listen(port) {
    console.log("agent-service listening on port $port")
  }
}
