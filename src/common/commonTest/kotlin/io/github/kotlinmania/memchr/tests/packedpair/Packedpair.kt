// port-lint: tests tests/packedpair.rs
package io.github.kotlinmania.memchr.tests.packedpair

import io.github.kotlinmania.memchr.memchr.memchr

internal sealed class PackedPairOutcome {
    data object Skip : PackedPairOutcome()

    data class Result(val index: Int?) : PackedPairOutcome()
}

/**
 * A set of "packed pair" test seeds. Each seed serves as the base for the
 * generation of many other tests.
 */
internal val SEEDS: List<Seed> =
    listOf(
        Seed(first = 120u, index1 = 121u, index2 = 122u),
        Seed(first = 120u, index1 = 120u, index2 = 122u),
        Seed(first = 120u, index1 = 121u, index2 = 120u),
        Seed(first = 120u, index1 = 120u, index2 = 120u),
        Seed(first = 120u, index1 = 121u, index2 = 121u),
    )

/**
 * Runs a host of "packed pair" search tests.
 */
internal class Runner(
    var fwd: ((List<UByte>, List<UByte>, UByte, UByte) -> PackedPairOutcome)? = null,
) {
    internal fun run() {
        val fwdFn = this.fwd ?: return
        for (seed in SEEDS) {
            for (t in seed.generate()) {
                when (val outcome = fwdFn(t.haystack, t.needle, t.index1, t.index2)) {
                    is PackedPairOutcome.Skip -> continue
                    is PackedPairOutcome.Result ->
                        check(t.fwd == outcome.index) {
                            "packedpair failed: expected ${t.fwd}, got ${outcome.index}"
                        }
                }
            }
        }
    }

    internal fun fwd(
        search: (List<UByte>, List<UByte>, UByte, UByte) -> PackedPairOutcome,
    ): Runner {
        this.fwd = search
        return this
    }

    companion object {
        internal fun new(): Runner = Runner(fwd = null)
    }
}

/**
 * A test that represents the input and expected output to a "packed pair"
 * search function.
 */
internal class Test(
    val haystack: List<UByte>,
    val needle: List<UByte>,
    val index1: UByte,
    val index2: UByte,
    val fwd: Int?,
) {
    companion object {
        internal fun new(
            seed: Seed,
            index1: Int,
            index2: Int,
            haystackLen: Int,
            needleLen: Int,
            fwd: Int?,
        ): Test {
            var index1U = index1.toUByte()
            var index2U = index2.toUByte()
            val haystack = MutableList(haystackLen) { 64u.toUByte() }
            val needle = MutableList(needleLen) { 35u.toUByte() }
            needle[0] = seed.first
            needle[index1] = seed.index1
            needle[index2] = seed.index2
            if (fwd != null) {
                for (j in needle.indices) {
                    haystack[fwd + j] = needle[j]
                }
            }
            memchr(seed.index1, needle)?.let { i1 -> index1U = i1.toUByte() }
            memchr(seed.index2, needle)?.let { i2 -> index2U = i2.toUByte() }
            return Test(
                haystack = haystack,
                needle = needle,
                index1 = index1U,
                index2 = index2U,
                fwd = fwd,
            )
        }
    }
}

/**
 * Data that describes a single prefilter test seed.
 */
internal class Seed(
    val first: UByte,
    val index1: UByte,
    val index2: UByte,
) {
    /**
     * Generate a series of prefilter tests from this seed.
     */
    internal fun generate(): Sequence<Test> {
        val lenStart = 2
        return sequence {
            for (needleLen in lenStart..NEEDLE_LENGTH_LIMIT) {
                val indexStart = lenStart - 1
                for (index1 in indexStart until needleLen) {
                    for (index2 in index1 until needleLen) {
                        for (haystackLen in needleLen..HAYSTACK_LENGTH_LIMIT) {
                            yield(Test.new(this@Seed, index1, index2, haystackLen, needleLen, null))
                            for (output in 0..(haystackLen - needleLen)) {
                                yield(
                                    Test.new(
                                        this@Seed,
                                        index1,
                                        index2,
                                        haystackLen,
                                        needleLen,
                                        output,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val NEEDLE_LENGTH_LIMIT: Int = 5
        const val HAYSTACK_LENGTH_LIMIT: Int = 16
    }
}
