package io.github.kotlinmania.memchr.tests.memchr

/**
 * Runs a host of memchr search tests.
 */
internal class Runner(
    val needleLen: Int,
) {
    /**
     * Run all tests. If the implementation returns `null` for a haystack/needle
     * combination, that test is skipped.
     */
    internal fun forwardIter(test: (List<UByte>, List<UByte>) -> List<Int>?) {
        for (seed in SEEDS) {
            if (seed.needles.size > this.needleLen) {
                continue
            }
            for (t in seed.generate()) {
                val results = test(t.haystackBytes, t.needles) ?: continue
                check(t.expected == results) {
                    "needles=${t.needles}, haystack=${t.haystack}, expected=${t.expected}, got=$results"
                }
            }
        }
    }

    /**
     * Run all tests in the reverse direction.
     */
    internal fun reverseIter(test: (List<UByte>, List<UByte>) -> List<Int>?) {
        for (seed in SEEDS) {
            if (seed.needles.size > this.needleLen) {
                continue
            }
            for (t in seed.generate()) {
                val results = test(t.haystackBytes, t.needles)?.toMutableList() ?: continue
                results.reverse()
                check(t.expected == results) {
                    "rev needles=${t.needles}, haystack=${t.haystack}, expected=${t.expected}, got=$results"
                }
            }
        }
    }

    /**
     * Run all tests as counting tests.
     */
    internal fun countIter(test: (List<UByte>, List<UByte>) -> Int?) {
        for (seed in SEEDS) {
            if (seed.needles.size > this.needleLen) {
                continue
            }
            for (t in seed.generate()) {
                val got = test(t.haystackBytes, t.needles) ?: continue
                check(t.expected.size == got) {
                    "count needles=${t.needles}, expected=${t.expected.size}, got=$got"
                }
            }
        }
    }

    /**
     * Like [forwardIter], but for a function returning only the next match.
     */
    internal fun forwardOneshot(test: (List<UByte>, List<UByte>) -> Int?) {
        this.forwardIter { haystack, needles ->
            if (needles.size < this.needleLen && needles.size != 1 && needles.size != 2 && needles.size != 3) {
                return@forwardIter null
            }
            if (this.needleLen > needles.size && needles.isEmpty()) {
                return@forwardIter null
            }
            if (this.needleLen == 2 && needles.size < 2) {
                return@forwardIter null
            }
            if (this.needleLen == 3 && needles.size < 3) {
                return@forwardIter null
            }
            var start = 0
            val results = mutableListOf<Int>()
            while (true) {
                val i = test(haystack.subList(start, haystack.size), needles) ?: break
                results.add(start + i)
                start += i + 1
            }
            results
        }
    }

    /**
     * Like [reverseIter], but for a function returning only the last match.
     */
    internal fun reverseOneshot(test: (List<UByte>, List<UByte>) -> Int?) {
        this.reverseIter { haystack, needles ->
            if (this.needleLen == 2 && needles.size < 2) {
                return@reverseIter null
            }
            if (this.needleLen == 3 && needles.size < 3) {
                return@reverseIter null
            }
            var end = haystack.size
            val results = mutableListOf<Int>()
            while (true) {
                val i = test(haystack.subList(0, end), needles) ?: break
                results.add(i)
                end = i
            }
            results
        }
    }

    companion object {
        internal fun new(needleLen: Int): Runner {
            check(needleLen >= 1) { "needle_len must be at least 1" }
            check(needleLen <= 3) { "needle_len must be at most 3" }
            return Runner(needleLen = needleLen)
        }
    }
}

/**
 * A single test for `memr?chr{,2,3}`.
 */
public class Test(
    public var haystack: String,
    public var needles: List<UByte>,
    public var expected: List<Int>,
) {
    val haystackBytes: List<UByte> = haystack.encodeToByteArray().map { it.toUByte() }

    public companion object {
        public fun new(seed: Seed): Test =
            Test(haystack = seed.haystack, needles = seed.needles.toList(), expected = seed.positions.toList())
    }
}

/**
 * Data that can be expanded into many memchr tests by padding out the corpus.
 */
public class Seed(
    public var haystack: String,
    public var needles: List<UByte>,
    public var positions: List<Int>,
) {
    /**
     * Expand this test into many variations of the same test.
     */
    public fun generate(): Sequence<Test> =
        sequence {
            for (i in 0 until EXPAND_LEN) {
                val t = Test.new(this@Seed)
                val prefix = "%".repeat(i)
                yield(
                    Test(
                        haystack = prefix + t.haystack,
                        needles = t.needles,
                        expected = t.expected.map { p -> p + i },
                    ),
                )
            }
            for (i in 1 until EXPAND_LEN) {
                val t = Test.new(this@Seed)
                val padding = "%".repeat(i)
                yield(
                    Test(
                        haystack = t.haystack + padding,
                        needles = t.needles,
                        expected = t.expected,
                    ),
                )
            }
        }

    public companion object {
        public const val EXPAND_LEN: Int = 515
    }
}
