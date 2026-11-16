// port-lint: tests tests/substring/mod.rs
package io.github.kotlinmania.memchr.tests.substring

/**
 * Outcome of a single substring test invocation: either [Skip] when the
 * implementation does not support the input, or [Result] holding the search result.
 */
internal sealed class SearchOutcome {
    data object Skip : SearchOutcome()

    data class Result(val index: Int?) : SearchOutcome()
}

/**
 * Runs a host of substring search tests.
 *
 * This has support for "partial" substring search implementations that only
 * work for a subset of needles/haystacks.
 */
internal class Runner(
    public var fwd: ((List<UByte>, List<UByte>) -> SearchOutcome)? = null,
    public var rev: ((List<UByte>, List<UByte>) -> SearchOutcome)? = null,
) {
    /**
     * Run all tests. This panics on the first failure.
     */
    internal fun run() {
        val fwdFn = this.fwd
        if (fwdFn != null) {
            for (seed in SEEDS) {
                for (t in seed.generate()) {
                    when (val outcome = fwdFn(t.haystackBytes, t.needleBytes)) {
                        is SearchOutcome.Skip -> continue
                        is SearchOutcome.Result ->
                            check(t.fwd == outcome.index) {
                                "FORWARD, needle: ${t.needle}, haystack: ${t.haystack}, expected ${t.fwd}, got ${outcome.index}"
                            }
                    }
                }
            }
        }
        val revFn = this.rev
        if (revFn != null) {
            for (seed in SEEDS) {
                for (t in seed.generate()) {
                    when (val outcome = revFn(t.haystackBytes, t.needleBytes)) {
                        is SearchOutcome.Skip -> continue
                        is SearchOutcome.Result ->
                            check(t.rev == outcome.index) {
                                "REVERSE, needle: ${t.needle}, haystack: ${t.haystack}, expected ${t.rev}, got ${outcome.index}"
                            }
                    }
                }
            }
        }
    }

    /**
     * Set the implementation for forward substring search.
     */
    internal fun fwd(search: (List<UByte>, List<UByte>) -> SearchOutcome): Runner {
        this.fwd = search
        return this
    }

    /**
     * Set the implementation for forward substring search when all inputs are supported.
     */
    internal fun fwdAll(search: (List<UByte>, List<UByte>) -> Int?): Runner =
        fwd { h, n -> SearchOutcome.Result(search(h, n)) }

    /**
     * Set the implementation for reverse substring search.
     */
    internal fun rev(search: (List<UByte>, List<UByte>) -> SearchOutcome): Runner {
        this.rev = search
        return this
    }

    /**
     * Set the implementation for reverse substring search when all inputs are supported.
     */
    internal fun revAll(search: (List<UByte>, List<UByte>) -> Int?): Runner =
        rev { h, n -> SearchOutcome.Result(search(h, n)) }

    companion object {
        /**
         * Create a new test runner for forward and reverse substring search
         * implementations.
         */
        internal fun new(): Runner = Runner(fwd = null, rev = null)
    }
}

/**
 * A single substring test for forward and reverse searches.
 */
internal class Test(
    val needle: String,
    val haystack: String,
    val fwd: Int?,
    val rev: Int?,
) {
    val needleBytes: List<UByte> = needle.encodeToByteArray().map { it.toUByte() }
    val haystackBytes: List<UByte> = haystack.encodeToByteArray().map { it.toUByte() }
}

/**
 * A single substring test seed for forward and reverse searches.
 */
internal class Seed(
    val needle: String,
    val haystack: String,
    val fwd: Int?,
    val rev: Int?,
) {
    internal fun generate(): Sequence<Test> {
        check(!this.needle.contains('#')) { "needle must not contain '#'" }
        check(!this.haystack.contains('#')) { "haystack must not contain '#'" }
        return (0..MAX_PAD).asSequence().map { pad ->
            val prefix = "#".repeat(pad)
            val h = "$prefix${this.haystack}"
            val f = if (needle.isEmpty()) 0 else this.fwd?.let { it + pad }
            val r = if (needle.isEmpty()) h.encodeToByteArray().size else this.rev?.let { it + pad }
            Test(needle = needle, haystack = h, fwd = f, rev = r)
        } +
            (1..MAX_PAD).asSequence().map { pad ->
                val suffix = "#".repeat(pad)
                val h = "${this.haystack}$suffix"
                val f = if (needle.isEmpty()) 0 else this.fwd
                val r = if (needle.isEmpty()) h.encodeToByteArray().size else this.rev
                Test(needle = needle, haystack = h, fwd = f, rev = r)
            }
    }

    companion object {
        const val MAX_PAD: Int = 34

        fun new(needle: String, haystack: String, fwd: Int?, rev: Int?): Seed =
            Seed(needle = needle, haystack = haystack, fwd = fwd, rev = rev)
    }
}
