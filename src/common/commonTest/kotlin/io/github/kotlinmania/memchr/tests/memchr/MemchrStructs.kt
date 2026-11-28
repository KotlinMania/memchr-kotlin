package io.github.kotlinmania.memchr.tests.memchr

import io.github.kotlinmania.rustlang.core.mem.PrimitiveLayouts
import io.github.kotlinmania.rustlang.core.mem.TypeLayout

/**
 * Runs a host of substring search tests.
 *
 * This has support for "partial" substring search implementations only work
 * for a subset of needles/haystacks. For example, the "packed pair" substring
 * search implementation only works for haystacks of some minimum length based
 * of the pair of bytes selected and the size of the vector used.
 */
public open class Runner(
    public var needleLen: Int,
) {
    /**
     * Run all tests. This panics on the first failure.
     *
     * If the implementation being tested returns `None` for a particular
     * haystack/needle combination, then that test is skipped.
     */
    public open fun forwardIter(test: (List<UByte>, List<UByte>) -> List<Int>?) {
        for (seed in SEEDS) {
            if (seed.needles.size > this.needleLen) {
                continue
            }
            for (t in seed.generate()) {
                val results1 =
                    when (val matchVal = test(t.haystack.encodeToByteArray().map { it.toUByte() }, t.needles)) {
                        null -> {
                            continue
                        }
                        else -> {
                            val results = matchVal
                            results
                        }
                    }
                check(t.expected == results1)
            }
        }
    }

    /**
     * Run all tests in the reverse direction. This panics on the first
     * failure.
     *
     * If the implementation being tested returns `None` for a particular
     * haystack/needle combination, then that test is skipped.
     */
    public open fun reverseIter(test: (List<UByte>, List<UByte>) -> List<Int>?) {
        for (seed in SEEDS) {
            if (seed.needles.size > this.needleLen) {
                continue
            }
            for (t in seed.generate()) {
                val results1 =
                    when (val matchVal = test(t.haystack.encodeToByteArray().map { it.toUByte() }, t.needles)) {
                        null -> {
                            continue
                        }
                        else -> {
                            val results = matchVal
                            results
                        }
                    }
                check(t.expected == results1.asReversed())
            }
        }
    }

    /**
     * Run all tests as counting tests. This panics on the first failure.
     *
     * That is, this only checks that the number of matches is correct and
     * not whether the offsets of each match are.
     */
    public open fun countIter(test: (List<UByte>, List<UByte>) -> Int?) {
        for (seed in SEEDS) {
            if (seed.needles.size > this.needleLen) {
                continue
            }
            for (t in seed.generate()) {
                val got1 =
                    when (val matchVal = test(t.haystack.encodeToByteArray().map { it.toUByte() }, t.needles)) {
                        null -> {
                            continue
                        }
                        else -> {
                            val got = matchVal
                            got
                        }
                    }
                check(t.expected.size == got1)
            }
        }
    }

    /**
     * Like `Runner.forward`, but for a function that returns only the next
     * match and not all matches.
     *
     * If the function returns `None`, then it is skipped.
     */
    public open fun forwardOneshot(test: (List<UByte>, List<UByte>) -> Int?) {
        this.forwardIter(
            closure@{ haystack, needles ->
                if (needles.size < this@Runner.needleLen) return@closure null
                var start = 0
                val results = mutableListOf<Int>()
                while (true) {
                    val i = test(haystack.subList(start, haystack.size), needles) ?: break
                    results.add(start + i)
                    start += i + 1
                }
                results
            },
        )
    }

    /**
     * Like `Runner.reverse`, but for a function that returns only the last
     * match and not all matches.
     *
     * If the function returns `None`, then it is skipped.
     */
    public open fun reverseOneshot(test: (List<UByte>, List<UByte>) -> Int?) {
        this.reverseIter(
            closure1@{ haystack, needles ->
                if (needles.size < this@Runner.needleLen) return@closure1 null
                var end = haystack.size
                val results = mutableListOf<Int>()
                while (true) {
                    val i = test(haystack.subList(0, end), needles) ?: break
                    results.add(i)
                    end = i
                }
                results
            },
        )
    }

    public companion object {
        public fun typeLayout(): TypeLayout<Runner> =
            object : TypeLayout<Runner> {
                override val alignBytes: Long = 4L
                override val sizeBytes: Long = 4L
                override fun readNative(addr: Long): Runner =
                    Runner(
                        (PrimitiveLayouts.I32).readNative(addr),
                    )
                override fun writeNative(addr: Long, value: Runner) {
                    (PrimitiveLayouts.I32).writeNative(addr, value.needleLen)
                }
                override fun readBytes(buf: ByteArray, offset: Int): Runner =
                    Runner(
                        (PrimitiveLayouts.I32).readBytes(buf, offset),
                    )
                override fun writeBytes(buf: ByteArray, offset: Int, value: Runner) {
                    (PrimitiveLayouts.I32).writeBytes(buf, offset, value.needleLen)
                }
            }

        /**
         * Create a new test runner for forward and reverse byte search
         * implementations.
         *
         * The `needleLen` given must be at most `3` and at least `1`. It
         * corresponds to the number of needle bytes to search for.
         */
        public fun new(needleLen: Int): Runner {
            check(needleLen >= 1) { "needle_len must be at least 1" }
            check(needleLen <= 3) { "needle_len must be at most 3" }
            return Runner(needleLen = needleLen)
        }
    }
}

/**
 * A single test for memr?chr{,2,3}.
 */
public open class Test(
    /**
     * The string to search in.
     */
    public var haystack: String,
    /**
     * The needles to look for.
     */
    public var needles: List<UByte>,
    /**
     * The offsets that are expected to be found for all needles in the
     * forward direction.
     */
    public var expected: List<Int>,
) {
    public open fun clone(): Test = Test(haystack, needles, expected)

    public companion object {
        public fun new(seed: Seed): Test = Test(haystack = seed.haystack, needles = seed.needles.toMutableList(), expected = seed.positions.toMutableList())
    }
}

/**
 * Data that can be expanded into many memchr tests by padding out the corpus.
 */
public open class Seed(
    /**
     * The thing to search. We use `String` instead of `[UByte]` because they
     * are nicer to write in tests, and we don't miss much since memchr
     * doesn't care about UTF-8.
     *
     * Corpora cannot contain either '%' or '#'. We use these bytes when
     * expanding test cases into many test cases, and we assume they are not
     * used. If they are used, `memchrTests` will panic.
     */
    public var haystack: String,
    /**
     * The needles to search for. This is intended to be an alternation of
     * needles. The number of needles may cause this test to be skipped for
     * some memchr variants. For example, a test with 2 needles cannot be used
     * to test `memchr`, but can be used to test `memchr2` and `memchr3`.
     * However, a test with only 1 needle can be used to test all of `memchr`,
     * `memchr2` and `memchr3`. We achieve this by filling in the needles with
     * bytes that we never used in the corpus (such as '#').
     */
    public var needles: List<UByte>,
    /**
     * The positions expected to match for all of the needles.
     */
    public var positions: List<Int>,
) {
    public open fun clone(): Seed = Seed(haystack, needles, positions)

    /**
     * Expand this test into many variations of the same test.
     *
     * In particular, this will generate more tests with larger corpus sizes.
     * The expected positions are updated to maintain the integrity of the
     * test.
     *
     * This is important in testing a memchr implementation, because there are
     * often different cases depending on the length of the corpus.
     *
     * Note that we extend the corpus by adding `%` bytes, which we
     * don't otherwise use as a needle.
     */
    public open fun generate(): List<Test> {
        val more = mutableListOf<Test>()
        // Add bytes to the start of the corpus.
        for (i in 0 until Seed.EXPAND_LEN) {
            val t = Test.new(this)
            var new: String = "%".repeat(i)
            new += t.haystack
            t.haystack = new
            t.expected = t.expected.map({ p -> p + i }).toMutableList()
            more.add(t)
        }
        // Add bytes to the end of the corpus.
        for (i1 in 1 until Seed.EXPAND_LEN) {
            val t1 = Test.new(this)
            val padding: String = "%".repeat(i1)
            t1.haystack += padding
            more.add(t1)
        }
        return more
    }

    public companion object {
        /**
         * Controls how much we expand the haystack on either side for each test.
         * We lower this on Miri because otherwise running the tests would take
         * forever.
         */
        public val EXPAND_LEN: Int =
            run {
                515
            }
    }
}
