package org.fim.wallet.domain.crypto

import com.ionspin.kotlin.bignum.integer.BigInteger
import org.fim.wallet.domain.poseidon.PoseidonHash
import org.fim.wallet.domain.poseidon.toPoseidonHashable


class BinaryMerkleTreeTest {
    //TODO
    private val leaves = Array(8){n -> BigInteger(n).toPoseidonHashable() as Hashable<*,PoseidonHash> }

}
