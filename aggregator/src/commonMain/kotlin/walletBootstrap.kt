package org.fim.deer.aggregator

import org.fim.wallet.adapter.`in`.module.Wallet

/**
 * Erzeugt drei voneinander getrennte Wallet-Instanzen für Agent, Aggregator und TSO.
 * Jede Wallet bekommt eigene Keys und eigenen Speicher (In-Memory, sofern nicht anders gebunden).
 */
suspend fun bootstrapWallets(): Triple<Wallet, Wallet, Wallet> {
    val agent = Wallet { defaultDependencyInit() }
    val aggregator = Wallet { defaultDependencyInit() }
    val tso = Wallet { defaultDependencyInit() }
    return Triple(agent, aggregator, tso)
}
