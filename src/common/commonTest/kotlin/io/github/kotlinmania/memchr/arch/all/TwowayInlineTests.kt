// port-lint: tests arch/all/twoway.rs
package io.github.kotlinmania.memchr.arch.all.twoway

import io.github.kotlinmania.memchr.tests.substring.Runner

/**
 * Convenience wrapper for computing the suffix as a byte string.
 */
internal fun getSuffixForward(needle: List<UByte>, kind: SuffixKind): Pair<List<UByte>, Int> {
    val s = Suffix.forward(needle, kind)
    return Pair(needle.subList(s.pos, needle.size), s.period)
}

/**
 * Convenience wrapper for computing the reverse suffix as a byte string.
 */
internal fun getSuffixReverse(needle: List<UByte>, kind: SuffixKind): Pair<List<UByte>, Int> {
    val s = Suffix.reverse(needle, kind)
    return Pair(needle.subList(0, s.pos), s.period)
}

internal fun compareByteLists(a: List<UByte>, b: List<UByte>): Int {
    val minLen = minOf(a.size, b.size)
    for (i in 0 until minLen) {
        val cmp = a[i].compareTo(b[i])
        if (cmp != 0) {
            return cmp
        }
    }
    return a.size.compareTo(b.size)
}

/**
 * Return all of the non-empty suffixes in the given byte string.
 */
internal fun suffixes(bytes: List<UByte>): MutableList<List<UByte>> =
    (0 until bytes.size).map { i -> bytes.subList(i, bytes.size) }.toMutableList()

/**
 * Return the lexicographically maximal suffix of the given byte string.
 */
internal fun naiveMaximalSuffixForward(needle: List<UByte>): List<UByte> {
    val sufs = suffixes(needle)
    sufs.sortWith(::compareByteLists)
    return sufs.removeAt(sufs.size - 1)
}

/**
 * Return the lexicographically maximal suffix of the reverse of the given
 * byte string.
 */
internal fun naiveMaximalSuffixReverse(needle: List<UByte>): List<UByte> {
    val reversed = needle.reversed()
    return naiveMaximalSuffixForward(reversed).reversed()
}

public class AllTwowayInlineTests {
    private fun assertSuffix(
        given: String,
        kind: SuffixKind,
        expected: String,
        period: Int,
        forward: Boolean,
    ) {
        val bytes = given.encodeToByteArray().map { it.toUByte() }
        val (gotBytes, gotPeriod) =
            if (forward) {
                getSuffixForward(bytes, kind)
            } else {
                getSuffixReverse(bytes, kind)
            }
        val gotStr = gotBytes.map { it.toByte() }.toByteArray().decodeToString()
        check(expected == gotStr && period == gotPeriod) {
            "Expected ($expected, $period) for '$given' ($kind, fwd=$forward), got ($gotStr, $gotPeriod)"
        }
    }

    @kotlin.test.Test
    public fun forward() {
        Runner.new().fwdAll { h, n -> Finder.new(n).find(h, n) }.run()
    }

    @kotlin.test.Test
    public fun reverse() {
        Runner.new().revAll { h, n -> FinderRev.new(n).rfind(h, n) }.run()
    }

    @kotlin.test.Test
    public fun suffixForward() {
        assertSuffix("a", SuffixKind.Minimal, "a", 1, forward = true)
        assertSuffix("a", SuffixKind.Maximal, "a", 1, forward = true)
        assertSuffix("ab", SuffixKind.Minimal, "ab", 2, forward = true)
        assertSuffix("ab", SuffixKind.Maximal, "b", 1, forward = true)
        assertSuffix("ba", SuffixKind.Minimal, "a", 1, forward = true)
        assertSuffix("ba", SuffixKind.Maximal, "ba", 2, forward = true)
        assertSuffix("abc", SuffixKind.Minimal, "abc", 3, forward = true)
        assertSuffix("abc", SuffixKind.Maximal, "c", 1, forward = true)
        assertSuffix("acb", SuffixKind.Minimal, "acb", 3, forward = true)
        assertSuffix("acb", SuffixKind.Maximal, "cb", 2, forward = true)
        assertSuffix("cba", SuffixKind.Minimal, "a", 1, forward = true)
        assertSuffix("cba", SuffixKind.Maximal, "cba", 3, forward = true)
        assertSuffix("abcabc", SuffixKind.Minimal, "abcabc", 3, forward = true)
        assertSuffix("abcabc", SuffixKind.Maximal, "cabc", 3, forward = true)
        assertSuffix("abcabcabc", SuffixKind.Minimal, "abcabcabc", 3, forward = true)
        assertSuffix("abcabcabc", SuffixKind.Maximal, "cabcabc", 3, forward = true)
        assertSuffix("abczz", SuffixKind.Minimal, "abczz", 5, forward = true)
        assertSuffix("abczz", SuffixKind.Maximal, "zz", 1, forward = true)
        assertSuffix("zzabc", SuffixKind.Minimal, "abc", 3, forward = true)
        assertSuffix("zzabc", SuffixKind.Maximal, "zzabc", 5, forward = true)
        assertSuffix("aaa", SuffixKind.Minimal, "aaa", 1, forward = true)
        assertSuffix("aaa", SuffixKind.Maximal, "aaa", 1, forward = true)
        assertSuffix("foobar", SuffixKind.Minimal, "ar", 2, forward = true)
        assertSuffix("foobar", SuffixKind.Maximal, "r", 1, forward = true)
    }

    @kotlin.test.Test
    public fun suffixReverse() {
        assertSuffix("a", SuffixKind.Minimal, "a", 1, forward = false)
        assertSuffix("a", SuffixKind.Maximal, "a", 1, forward = false)
        assertSuffix("ab", SuffixKind.Minimal, "a", 1, forward = false)
        assertSuffix("ab", SuffixKind.Maximal, "ab", 2, forward = false)
        assertSuffix("ba", SuffixKind.Minimal, "ba", 2, forward = false)
        assertSuffix("ba", SuffixKind.Maximal, "b", 1, forward = false)
        assertSuffix("abc", SuffixKind.Minimal, "a", 1, forward = false)
        assertSuffix("abc", SuffixKind.Maximal, "abc", 3, forward = false)
        assertSuffix("acb", SuffixKind.Minimal, "a", 1, forward = false)
        assertSuffix("acb", SuffixKind.Maximal, "ac", 2, forward = false)
        assertSuffix("cba", SuffixKind.Minimal, "cba", 3, forward = false)
        assertSuffix("cba", SuffixKind.Maximal, "c", 1, forward = false)
        assertSuffix("abcabc", SuffixKind.Minimal, "abca", 3, forward = false)
        assertSuffix("abcabc", SuffixKind.Maximal, "abcabc", 3, forward = false)
        assertSuffix("abcabcabc", SuffixKind.Minimal, "abcabca", 3, forward = false)
        assertSuffix("abcabcabc", SuffixKind.Maximal, "abcabcabc", 3, forward = false)
        assertSuffix("abczz", SuffixKind.Minimal, "a", 1, forward = false)
        assertSuffix("abczz", SuffixKind.Maximal, "abczz", 5, forward = false)
        assertSuffix("zzabc", SuffixKind.Minimal, "zza", 3, forward = false)
        assertSuffix("zzabc", SuffixKind.Maximal, "zz", 1, forward = false)
        assertSuffix("aaa", SuffixKind.Minimal, "aaa", 1, forward = false)
        assertSuffix("aaa", SuffixKind.Maximal, "aaa", 1, forward = false)

        // Sanity check against naive maximal suffix computation
        val sample = "abcabcabc".encodeToByteArray().map { it.toUByte() }
        check(getSuffixForward(sample, SuffixKind.Maximal).first == naiveMaximalSuffixForward(sample))
        check(getSuffixReverse(sample, SuffixKind.Maximal).first == naiveMaximalSuffixReverse(sample))
    }

    @kotlin.test.Test
    public fun regressionRevSmallPeriod() {
        val haystack = "ababaz".encodeToByteArray().map { it.toUByte() }
        val needle = "abab".encodeToByteArray().map { it.toUByte() }
        check(0 == FinderRev.new(needle).rfind(haystack, needle))
    }
}
