// port-lint: source tests/packedpair.rs
package io.github.kotlinmania.memchr.tests.packedpair

import io.github.kotlinmania.memchr.memchr.memchr
import io.github.kotlinmania.rustlang.core.mem.PrimitiveLayouts
import io.github.kotlinmania.rustlang.core.mem.TypeLayout

/**
 * A set of "packed pair" test seeds. Each seed serves as the base for the
 * generation of many other tests. In essence, the seed captures the pair of
 * bytes we used for a predicate and first byte among our needle. The tests
 * generated from each seed essentially vary the length of the needle and
 * haystack, while using the rare/first byte configuration from the seed.
 *
 * The purpose of this is to test many different needle/haystack lengths.
 * In particular, some of the vector optimizations might only have bugs
 * in haystacks of a certain size.
 */
public val SEEDS: List<Seed> = listOf(Seed(first = 120u, index1 = 121u, index2 = 122u), Seed(first = 120u, index1 = 120u, index2 = 122u), Seed(first = 120u, index1 = 121u, index2 = 120u), Seed(first = 120u, index1 = 120u, index2 = 120u), Seed(first = 120u, index1 = 121u, index2 = 121u))

/**
 * Runs a host of "packed pair" search tests.
 *
 * These tests specifically look for the occurrence of a possible substring
 * match based on a pair of bytes matching at the right offsets.
 */
public open class Runner(
    public var fwd: ((List<UByte>, List<UByte>, UByte, UByte) -> Int?)?,
) {
    /**
     * Run all tests. This panics on the first failure.
     *
     * If the implementation being tested returns `None` for a particular
     * haystack/needle combination, then that test is skipped.
     *
     * This runs tests on both the forward and reverse implementations given.
     * If either (or both) are missing, then tests for that implementation are
     * skipped.
     */
    public open fun run() {
        when (val matchVal = this.fwd) {
            null -> {}
            else -> {
                val fwd = matchVal
                for (seed in SEEDS) {
                    for (t in seed.generate()) {
                        when (val matchVal1 = fwd(t.haystack, t.needle, t.index1, t.index2)) {
                            null -> {
                                continue
                            }
                            else -> {
                                val result = matchVal1
                                check(t.fwd == result)
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Set the implementation for forward "packed pair" substring search.
     *
     * If the closure returns `None`, then it is assumed that the given
     * test cannot be applied to the particular implementation and it is
     * skipped. For example, if a particular implementation only supports
     * needles or haystacks for some minimum length.
     *
     * If this is not set, then forward "packed pair" search is not tested.
     */
    public open fun fwd(search: (List<UByte>, List<UByte>, UByte, UByte) -> Int?): Runner {
        this.fwd = search
        return this
    }

    public companion object {
        /**
         * Create a new test runner for "packed pair" substring search.
         */
        public fun new(): Runner = Runner(fwd = null)
    }
}

/**
 * A test that represents the input and expected output to a "packed pair"
 * search function. The test should be able to run with any "packed pair"
 * implementation and get the expected output.
 */
public open class Test(
    public var haystack: List<UByte>,
    public var needle: List<UByte>,
    public var index1: UByte,
    public var index2: UByte,
    public var fwd: Int?,
) {
    public companion object {
        /**
         * Create a new "packed pair" test from a seed and some given offsets to
         * the pair of bytes to use as a predicate in the seed's needle.
         *
         * If a valid test could not be constructed, then None is returned.
         * (Currently, we take the approach of massaging tests to be valid
         * instead of rejecting them outright.)
         */
        public fun new(seed: Seed, index1: Int, index2: Int, haystackLen: Int, needleLen: Int, fwd: Int?): Test? {
            if (index1 !in 0..255 || index2 !in 0..255) return null
            var index12: UByte = index1.toUByte()
            var index22: UByte = index2.toUByte()
            // The '#' byte is never used in a haystack (unless we're expecting
            // a match), while the '@' byte is never used in a needle.
            val haystack = MutableList(haystackLen) { 64u.toUByte() }
            val needle = MutableList(needleLen) { 35u.toUByte() }
            needle[0] = seed.first
            needle[index12.toInt()] = seed.index1
            needle[index22.toInt()] = seed.index2
            // If we're expecting a match, then make sure the needle occurs
            // in the haystack at the expected position.
            if (fwd != null) {
                val i = fwd
                run {
                    val dstTmp0 = haystack
                    val srcTmp0 = needle
                    for (idxTmp0 in srcTmp0.indices) dstTmp0[(i) + idxTmp0] = srcTmp0[idxTmp0]
                }
            }
            // If the operations above lead to rare offsets pointing to the
            // non-first occurrence of a byte, then adjust it. This might lead
            // to redundant tests, but it's simpler than trying to change the
            // generation process I think.
            when (val matchVal = memchr(seed.index1, needle)) {
                null -> {}
                else -> {
                    val i1 = matchVal
                    index12 = i1.takeIf { it in 0..255 }?.toUByte() ?: return null
                }
            }
            when (val matchVal1 = memchr(seed.index2, needle)) {
                null -> {}
                else -> {
                    val i2 = matchVal1
                    index22 = i2.takeIf { it in 0..255 }?.toUByte() ?: return null
                }
            }
            return Test(haystack = haystack, needle = needle, index1 = index12, index2 = index22, fwd = fwd)
        }
    }
}

/**
 * Data that describes a single prefilter test seed.
 */
public open class Seed(
    public var first: UByte,
    public var index1: UByte,
    public var index2: UByte,
) {
    public open fun clone(): Seed = Seed(first, index1, index2)

    /**
     * Generate a series of prefilter tests from this seed.
     */
    public open fun generate(): Sequence<Test> {
        val lenStart = 2
        // The iterator below generates *a lot* of tests. The number of
        // tests was chosen somewhat empirically to be "bearable" when
        // running the test suite.
        //
        // We use an iterator here because the collective haystacks of all
        // these test cases add up to enough memory to OOM a conservative
        // sandbox or a small laptop.
        return (lenStart..Seed.NEEDLE_LENGTH_LIMIT).asSequence().flatMap({ needleLen ->
            val indexStart = lenStart - 1
            (indexStart until needleLen).asSequence().flatMap({ index1 ->
                (index1 until needleLen).asSequence().flatMap({ index2 ->
                    (needleLen..Seed.HAYSTACK_LENGTH_LIMIT).asSequence().flatMap({ haystackLen ->
                        val noneSeq = listOfNotNull(Test.new(this, index1, index2, haystackLen, needleLen, null)).asSequence()
                        val someSeq =
                            (0..(haystackLen - needleLen)).asSequence().mapNotNull({ output ->
                                Test.new(this, index1, index2, haystackLen, needleLen, output)
                            })
                        noneSeq + someSeq
                    })
                })
            })
        })
    }

    public companion object {
        public fun typeLayout(): TypeLayout<Seed> =
            object : TypeLayout<Seed> {
                override val alignBytes: Long = 1L
                override val sizeBytes: Long = 3L
                override fun readNative(addr: Long): Seed =
                    Seed(
                        (PrimitiveLayouts.U8).readNative(addr),
                        (PrimitiveLayouts.U8).readNative(addr + 1L),
                        (PrimitiveLayouts.U8).readNative(addr + 2L),
                    )
                override fun writeNative(addr: Long, value: Seed) {
                    (PrimitiveLayouts.U8).writeNative(addr, value.first)
                    (PrimitiveLayouts.U8).writeNative(addr + 1L, value.index1)
                    (PrimitiveLayouts.U8).writeNative(addr + 2L, value.index2)
                }
                override fun readBytes(buf: ByteArray, offset: Int): Seed =
                    Seed(
                        (PrimitiveLayouts.U8).readBytes(buf, offset),
                        (PrimitiveLayouts.U8).readBytes(buf, offset + 1),
                        (PrimitiveLayouts.U8).readBytes(buf, offset + 2),
                    )
                override fun writeBytes(buf: ByteArray, offset: Int, value: Seed) {
                    (PrimitiveLayouts.U8).writeBytes(buf, offset, value.first)
                    (PrimitiveLayouts.U8).writeBytes(buf, offset + 1, value.index1)
                    (PrimitiveLayouts.U8).writeBytes(buf, offset + 2, value.index2)
                }
            }

        // Use upstream packedpair.rs's #[cfg(miri)] limits (5 / 8) because KMP
        // List<UByte>.asPtr() marshals slices through kmAlloc/FFI linear memory.
        public val NEEDLE_LENGTH_LIMIT: Int =
            run {
                5
            }

        public val HAYSTACK_LENGTH_LIMIT: Int =
            run {
                8
            }
    }
}
