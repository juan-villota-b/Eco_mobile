package com.juanvillota.eco.contract

/**
 * Counting ledger update. The ledger is a pure Kotlin class in core and is
 * exposed to the ViewModel through this contract.
 */
data class CountUpdate(
    val added: Int? = null,
    val total: Long = 0L,
    val count: Int = 0,
    val byDenomination: Map<Int, Int> = emptyMap(),
    val counting: Boolean = false,
) {
    fun toUi(lastAdded: Int? = added) = CountUi(
        counting = counting,
        count = count,
        total = total,
        byDenomination = byDenomination,
        lastAdded = lastAdded,
    )
}
