package io.github.kotlinmania.memchr.tests.substring

public data class SearchAttempt(
    public val pos: Int?,
)

/**
 * Runs a host of substring search tests.
 *
 * This has support for "partial" substring search implementations only work
 * for a subset of needles/haystacks. For example, the "packed pair" substring
 * search implementation only works for haystacks of some minimum length based
 * of the pair of bytes selected and the size of the vector used.
 */
public open class Runner(
    public var fwd: ((List<UByte>, List<UByte>) -> SearchAttempt?)?,
    public var rev: ((List<UByte>, List<UByte>) -> SearchAttempt?)?,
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
                        when (val matchVal1 = fwd(t.haystack.encodeToByteArray().map { it.toUByte() }, t.needle.encodeToByteArray().map { it.toUByte() })) {
                            null -> {
                                continue
                            }
                            else -> {
                                check(t.fwd == matchVal1.pos)
                            }
                        }
                    }
                }
            }
        }
        when (val matchVal2 = this.rev) {
            null -> {}
            else -> {
                val rev = matchVal2
                for (seed1 in SEEDS) {
                    for (t1 in seed1.generate()) {
                        when (val matchVal3 = rev(t1.haystack.encodeToByteArray().map { it.toUByte() }, t1.needle.encodeToByteArray().map { it.toUByte() })) {
                            null -> {
                                continue
                            }
                            else -> {
                                check(t1.rev == matchVal3.pos)
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Set the implementation for forward substring search.
     *
     * If the closure returns `None`, then it is assumed that the given
     * test cannot be applied to the particular implementation and it is
     * skipped. For example, if a particular implementation only supports
     * needles or haystacks for some minimum length.
     *
     * If this is not set, then forward substring search is not tested.
     */
    public open fun fwd(search: (List<UByte>, List<UByte>) -> SearchAttempt?): Runner {
        this.fwd = search
        return this
    }

    /**
     * Set the implementation for reverse substring search.
     *
     * If the closure returns `None`, then it is assumed that the given
     * test cannot be applied to the particular implementation and it is
     * skipped. For example, if a particular implementation only supports
     * needles or haystacks for some minimum length.
     *
     * If this is not set, then reverse substring search is not tested.
     */
    public open fun rev(search: (List<UByte>, List<UByte>) -> SearchAttempt?): Runner {
        this.rev = search
        return this
    }

    public companion object {
        /**
         * Create a new test runner for forward and reverse substring search
         * implementations.
         */
        public fun new(): Runner = Runner(fwd = null, rev = null)
    }
}

/**
 * A single substring test for forward and reverse searches.
 */
public open class Test(
    public var needle: String,
    public var haystack: String,
    public var fwd: Int?,
    public var rev: Int?,
) {
    public open fun clone(): Test = Test(needle, haystack, fwd, rev)
}

/**
 * A single substring test for forward and reverse searches.
 *
 * Each seed is valid on its own, but it also serves as a starting point
 * to generate more tests. Namely, we pad out the haystacks with other
 * characters so that we get more complete coverage. This is especially useful
 * for testing vector algorithms that tend to have weird special cases for
 * alignment and loop unrolling.
 *
 * Padding works by assuming certain characters never otherwise appear in a
 * needle or a haystack. Neither should contain a `#` character.
 */
public open class Seed(
    public var needle: String,
    public var haystack: String,
    public var fwd: Int?,
    public var rev: Int?,
) {
    public open fun clone(): Seed = Seed(needle, haystack, fwd, rev)

    public open fun generate(): Sequence<Test> {
        check(!this.needle.contains('#')) { "needle must not contain '#'" }
        check(!this.haystack.contains('#')) { "haystack must not contain '#'" }
        return (0..Seed.MAX_PAD).asSequence().map({ pad ->
            val needle = this.needle
            val prefix = "#".repeat(pad)
            val haystack = "$prefix${this.haystack}"
            val fwd =
                if (needle.isEmpty()) {
                    0
                } else {
                    this.fwd?.let({ i -> pad + i })
                }
            val rev =
                if (needle.isEmpty()) {
                    haystack.length
                } else {
                    this.rev?.let({ i -> pad + i })
                }
            Test(needle = needle, haystack = haystack, fwd = fwd, rev = rev)
        }) +
            (1..Seed.MAX_PAD).asSequence().map({ pad ->
                val needle = this.needle
                val suffix = "#".repeat(pad)
                val haystack = "${this.haystack}$suffix"
                val fwd =
                    if (needle.isEmpty()) {
                        0
                    } else {
                        this.fwd
                    }
                val rev =
                    if (needle.isEmpty()) {
                        haystack.length
                    } else {
                        this.rev
                    }
                Test(needle = needle, haystack = haystack, fwd = fwd, rev = rev)
            })
    }

    public companion object {
        public val MAX_PAD: Int = 34

        public fun new(needle: String, haystack: String, fwd: Int?, rev: Int?): Seed = Seed(needle = needle, haystack = haystack, fwd = fwd, rev = rev)
    }
}
