@file:Suppress("UnsafeCastFromDynamic")

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlin.js.json

/**
 * Simple OEM whitelist loader. If no whitelist is present, everything is trusted.
 * Expects a JSON array of issuer public keys (serialized) at OEM_WHITELIST_PATH or /app/config/oem_whitelist.json.
 */
object OemWhitelist {
  @Suppress("UnsafeCastFromDynamic")
  private val nodeRequire: dynamic = js("require")
  private val trusted: Set<String> = load()

  private fun load(): Set<String> {
    val fs = nodeRequire("fs")
    val path = js("process.env.OEM_WHITELIST_PATH") as? String ?: "/app/config/oem_whitelist.json"
    return try {
      val exists = fs.existsSync(path) as Boolean
      if (!exists) return emptySet()
      val content = fs.readFileSync(path, "utf-8") as String
      val parsed: JsonElement = Json.parseToJsonElement(content)
      if (parsed is JsonArray) {
        parsed.mapNotNull {
          when (it) {
            is JsonPrimitive -> it.content
            else -> null
          }
        }.toSet()
      } else {
        emptySet()
      }
    } catch (_: dynamic) {
      emptySet()
    }
  }

  fun isTrusted(encodedIssuer: String): Boolean =
    trusted.isEmpty() || trusted.contains(encodedIssuer)
}
