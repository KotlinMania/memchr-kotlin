// port-lint: source tests/memchr/prop.rs
package io.github.kotlinmania.memchr.tests.memchr.prop

// Omitted quickcheck/rand property test items pending quickcheck-kotlin / rand-kotlin port (Hermes Kanban card 19971811).

// take items from a DEI, taking front for each true and back for each false.
// Return a vector with the concatenation of the fronts and the reverse of the
// backs.
public fun <T> doubleEndedTake(
    nextFront: () -> T?,
    nextBack: () -> T?,
    takeSide: Iterator<Boolean>,
): List<T> {
    val foundFront = mutableListOf<T>()
    val foundBack = mutableListOf<T>()
    for (takeFront in takeSide) {
        if (takeFront) {
            val pos = nextFront() ?: break
            foundFront.add(pos)
        } else {
            val pos1 = nextBack() ?: break
            foundBack.add(pos1)
        }
    }
    val allFound = foundFront
    allFound.addAll(foundBack.asReversed())
    return allFound
}

// return an iterator of the 0-based indices of haystack that match the needle
public fun naive1Iter(n1: UByte, haystack: List<UByte>): List<Int> =
    haystack.mapIndexed { index, item -> Pair(index, item) }.filter { (_, b) -> b == n1 }.map { t -> t.first }

public fun naive2Iter(n1: UByte, n2: UByte, haystack: List<UByte>): List<Int> =
    haystack.mapIndexed { index, item -> Pair(index, item) }.filter { (_, b) -> b == n1 || b == n2 }.map { t -> t.first }

public fun naive3Iter(n1: UByte, n2: UByte, n3: UByte, haystack: List<UByte>): List<Int> =
    haystack.mapIndexed { index, item -> Pair(index, item) }.filter { (_, b) -> b == n1 || b == n2 || b == n3 }.map { t -> t.first }

public const val CFG_MIRI: Boolean = true
