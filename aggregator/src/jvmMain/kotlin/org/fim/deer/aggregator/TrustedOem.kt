package org.fim.deer.aggregator

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

@Serializable
data class TrustedOem(
    val issuerId: String,
    val name: String,
    val status: Status,
    val addedAt: String,
    val meta: Map<String, String>? = null,
    val revokedAt: String? = null,
    val reason: String? = null
) {
    @Serializable
    enum class Status { @SerialName("active") ACTIVE, @SerialName("revoked") REVOKED }
}

class TrustedOemRegistry(private val entries: List<TrustedOem>) {
    fun isTrusted(issuerId: String): Boolean =
        entries.any { it.issuerId == issuerId && it.status == TrustedOem.Status.ACTIVE }

    fun all(): List<TrustedOem> = entries
}

object TrustedOemLoader {
    private val json = Json { ignoreUnknownKeys = true }

    fun load(resourcePath: String = "/trusted-oems.json"): TrustedOemRegistry {
        val text = object {}.javaClass.getResource(resourcePath)?.readText()
            ?: error("Trusted OEM list not found at $resourcePath")
        val list = json.decodeFromString<List<TrustedOem>>(text)
        return TrustedOemRegistry(list)
    }
}
