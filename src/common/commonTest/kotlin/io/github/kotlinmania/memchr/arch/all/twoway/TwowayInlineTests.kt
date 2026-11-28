// port-lint: tests arch/all/twoway.rs
package io.github.kotlinmania.memchr.arch.all.twoway

import io.github.kotlinmania.memchr.arch.all.twoway.SuffixOrdering.*
import io.github.kotlinmania.memchr.tests.substring.Runner
import io.github.kotlinmania.memchr.tests.substring.SearchAttempt

// An implementation of the [Two-Way substring search algorithm][two-way].
//
// [Finder] can be built for forward searches, while [FinderRev] can be built
// for reverse searches.
//
// Two-Way makes for a nice general purpose substring search algorithm because of
// its time and space complexity properties. It also performs well in practice.
// Namely, with `m = len(needle)` and `n = len(haystack)`, Two-Way takes `O(m)`
// time to create a finder, `O(1)` space and `O(n)` search time. In other words,
// the preprocessing step is quick, doesn't require any heap memory and the worst
// case search time is guaranteed to be linear in the haystack regardless of the
// size of the needle.
//
// While vector algorithms will usually beat Two-Way handedly, vector algorithms
// also usually have pathological or edge cases that are better handled by Two-Way.
// Moreover, not all targets support vector algorithms or implementations for them
// simply may not exist yet.
//
// Two-Way can be found in the `memmem` implementations in at least [GNU libc] and
// [musl].
//
// [two-way]: https://en.wikipedia.org/wiki/Two-wayString-matchingAlgorithm
// [GNU libc]: https://www.gnu.org/software/libc/
// [musl]: https://www.musl-libc.org/

// Omitted quickcheck/rand property test items pending quickcheck-kotlin / rand-kotlin port (Hermes Kanban card 19971811).

/**
 * Convenience wrapper for computing the suffix as a byte string.
 */
public fun getSuffixForward(needle: List<UByte>, kind: SuffixKind): Pair<List<UByte>, Int> {
    val s = Suffix.forward(needle, kind)
    return Pair(((needle).subList(s.pos, (needle).size)), s.period)
}

/**
 * Convenience wrapper for computing the reverse suffix as a byte string.
 */
public fun getSuffixReverse(needle: List<UByte>, kind: SuffixKind): Pair<List<UByte>, Int> {
    val s = Suffix.reverse(needle, kind)
    return Pair(((needle).subList(0, s.pos)), s.period)
}

/**
 * Return all of the non-empty suffixes in the given byte string.
 */
public fun suffixes(bytes: List<UByte>): MutableList<List<UByte>> = (0 until bytes.size).map({ i -> ((bytes).subList(i, (bytes).size)) }).toMutableList()

/**
 * Return the lexicographically maximal suffix of the given byte string.
 */
public fun naiveMaximalSuffixForward(needle: List<UByte>): List<UByte> {
    val sufs = suffixes(needle)
    sufs.sortWith { a, b ->
        val minLen = kotlin.math.min(a.size, b.size)
        var cmp = 0
        for (idx in 0 until minLen) {
            cmp = a[idx].compareTo(b[idx])
            if (cmp != 0) break
        }
        if (cmp != 0) cmp else a.size.compareTo(b.size)
    }
    return sufs.removeAt(sufs.lastIndex)
}

private fun List<UByte>.asUtf8String(): String = map { it.toByte() }.toByteArray().decodeToString()

/**
 * Return the lexicographically maximal suffix of the reverse of the given
 * byte string.
 */
public fun naiveMaximalSuffixReverse(needle: List<UByte>): List<UByte> {
    val reversed = needle.toMutableList()
    reversed.reverse()
    val got = naiveMaximalSuffixForward(reversed).toMutableList()
    got.reverse()
    return got
}

public class TwowayInlineTests {
    @kotlin.test.Test
    public fun forward() {
        Runner.new().fwd({ h, n -> SearchAttempt(Finder.new(n).find(h, n)) }).run()
    }

    @kotlin.test.Test
    public fun reverse() {
        Runner.new().rev({ h, n -> SearchAttempt(FinderRev.new(n).rfind(h, n)) }).run()
    }

    @kotlin.test.Test
    public fun suffixForward() {
        val (gotSuffix, gotPeriod) = getSuffixForward("a".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix1 = gotSuffix.asUtf8String()
        check(Pair("a", 1) == Pair(gotSuffix1, gotPeriod))
        val (gotSuffix2, gotPeriod1) = getSuffixForward("a".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix3 = gotSuffix2.asUtf8String()
        check(Pair("a", 1) == Pair(gotSuffix3, gotPeriod1))
        val (gotSuffix4, gotPeriod2) = getSuffixForward("ab".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix5 = gotSuffix4.asUtf8String()
        check(Pair("ab", 2) == Pair(gotSuffix5, gotPeriod2))
        val (gotSuffix6, gotPeriod3) = getSuffixForward("ab".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix7 = gotSuffix6.asUtf8String()
        check(Pair("b", 1) == Pair(gotSuffix7, gotPeriod3))
        val (gotSuffix8, gotPeriod4) = getSuffixForward("ba".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix9 = gotSuffix8.asUtf8String()
        check(Pair("a", 1) == Pair(gotSuffix9, gotPeriod4))
        val (gotSuffix10, gotPeriod5) = getSuffixForward("ba".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix11 = gotSuffix10.asUtf8String()
        check(Pair("ba", 2) == Pair(gotSuffix11, gotPeriod5))
        val (gotSuffix12, gotPeriod6) = getSuffixForward("abc".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix13 = gotSuffix12.asUtf8String()
        check(Pair("abc", 3) == Pair(gotSuffix13, gotPeriod6))
        val (gotSuffix14, gotPeriod7) = getSuffixForward("abc".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix15 = gotSuffix14.asUtf8String()
        check(Pair("c", 1) == Pair(gotSuffix15, gotPeriod7))
        val (gotSuffix16, gotPeriod8) = getSuffixForward("acb".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix17 = gotSuffix16.asUtf8String()
        check(Pair("acb", 3) == Pair(gotSuffix17, gotPeriod8))
        val (gotSuffix18, gotPeriod9) = getSuffixForward("acb".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix19 = gotSuffix18.asUtf8String()
        check(Pair("cb", 2) == Pair(gotSuffix19, gotPeriod9))
        val (gotSuffix20, gotPeriod10) = getSuffixForward("cba".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix21 = gotSuffix20.asUtf8String()
        check(Pair("a", 1) == Pair(gotSuffix21, gotPeriod10))
        val (gotSuffix22, gotPeriod11) = getSuffixForward("cba".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix23 = gotSuffix22.asUtf8String()
        check(Pair("cba", 3) == Pair(gotSuffix23, gotPeriod11))
        val (gotSuffix24, gotPeriod12) = getSuffixForward("abcabc".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix25 = gotSuffix24.asUtf8String()
        check(Pair("abcabc", 3) == Pair(gotSuffix25, gotPeriod12))
        val (gotSuffix26, gotPeriod13) = getSuffixForward("abcabc".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix27 = gotSuffix26.asUtf8String()
        check(Pair("cabc", 3) == Pair(gotSuffix27, gotPeriod13))
        val (gotSuffix28, gotPeriod14) = getSuffixForward("abcabcabc".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix29 = gotSuffix28.asUtf8String()
        check(Pair("abcabcabc", 3) == Pair(gotSuffix29, gotPeriod14))
        val (gotSuffix30, gotPeriod15) = getSuffixForward("abcabcabc".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix31 = gotSuffix30.asUtf8String()
        check(Pair("cabcabc", 3) == Pair(gotSuffix31, gotPeriod15))
        val (gotSuffix32, gotPeriod16) = getSuffixForward("abczz".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix33 = gotSuffix32.asUtf8String()
        check(Pair("abczz", 5) == Pair(gotSuffix33, gotPeriod16))
        val (gotSuffix34, gotPeriod17) = getSuffixForward("abczz".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix35 = gotSuffix34.asUtf8String()
        check(Pair("zz", 1) == Pair(gotSuffix35, gotPeriod17))
        val (gotSuffix36, gotPeriod18) = getSuffixForward("zzabc".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix37 = gotSuffix36.asUtf8String()
        check(Pair("abc", 3) == Pair(gotSuffix37, gotPeriod18))
        val (gotSuffix38, gotPeriod19) = getSuffixForward("zzabc".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix39 = gotSuffix38.asUtf8String()
        check(Pair("zzabc", 5) == Pair(gotSuffix39, gotPeriod19))
        val (gotSuffix40, gotPeriod20) = getSuffixForward("aaa".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix41 = gotSuffix40.asUtf8String()
        check(Pair("aaa", 1) == Pair(gotSuffix41, gotPeriod20))
        val (gotSuffix42, gotPeriod21) = getSuffixForward("aaa".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix43 = gotSuffix42.asUtf8String()
        check(Pair("aaa", 1) == Pair(gotSuffix43, gotPeriod21))
        val (gotSuffix44, gotPeriod22) = getSuffixForward("foobar".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix45 = gotSuffix44.asUtf8String()
        check(Pair("ar", 2) == Pair(gotSuffix45, gotPeriod22))
        val (gotSuffix46, gotPeriod23) = getSuffixForward("foobar".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix47 = gotSuffix46.asUtf8String()
        check(Pair("r", 1) == Pair(gotSuffix47, gotPeriod23))
    }

    @kotlin.test.Test
    public fun suffixReverse() {
        val (gotSuffix, gotPeriod) = getSuffixReverse("a".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix1 = gotSuffix.asUtf8String()
        check(Pair("a", 1) == Pair(gotSuffix1, gotPeriod))
        val (gotSuffix2, gotPeriod1) = getSuffixReverse("a".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix3 = gotSuffix2.asUtf8String()
        check(Pair("a", 1) == Pair(gotSuffix3, gotPeriod1))
        val (gotSuffix4, gotPeriod2) = getSuffixReverse("ab".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix5 = gotSuffix4.asUtf8String()
        check(Pair("a", 1) == Pair(gotSuffix5, gotPeriod2))
        val (gotSuffix6, gotPeriod3) = getSuffixReverse("ab".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix7 = gotSuffix6.asUtf8String()
        check(Pair("ab", 2) == Pair(gotSuffix7, gotPeriod3))
        val (gotSuffix8, gotPeriod4) = getSuffixReverse("ba".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix9 = gotSuffix8.asUtf8String()
        check(Pair("ba", 2) == Pair(gotSuffix9, gotPeriod4))
        val (gotSuffix10, gotPeriod5) = getSuffixReverse("ba".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix11 = gotSuffix10.asUtf8String()
        check(Pair("b", 1) == Pair(gotSuffix11, gotPeriod5))
        val (gotSuffix12, gotPeriod6) = getSuffixReverse("abc".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix13 = gotSuffix12.asUtf8String()
        check(Pair("a", 1) == Pair(gotSuffix13, gotPeriod6))
        val (gotSuffix14, gotPeriod7) = getSuffixReverse("abc".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix15 = gotSuffix14.asUtf8String()
        check(Pair("abc", 3) == Pair(gotSuffix15, gotPeriod7))
        val (gotSuffix16, gotPeriod8) = getSuffixReverse("acb".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix17 = gotSuffix16.asUtf8String()
        check(Pair("a", 1) == Pair(gotSuffix17, gotPeriod8))
        val (gotSuffix18, gotPeriod9) = getSuffixReverse("acb".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix19 = gotSuffix18.asUtf8String()
        check(Pair("ac", 2) == Pair(gotSuffix19, gotPeriod9))
        val (gotSuffix20, gotPeriod10) = getSuffixReverse("cba".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix21 = gotSuffix20.asUtf8String()
        check(Pair("cba", 3) == Pair(gotSuffix21, gotPeriod10))
        val (gotSuffix22, gotPeriod11) = getSuffixReverse("cba".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix23 = gotSuffix22.asUtf8String()
        check(Pair("c", 1) == Pair(gotSuffix23, gotPeriod11))
        val (gotSuffix24, gotPeriod12) = getSuffixReverse("abcabc".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix25 = gotSuffix24.asUtf8String()
        check(Pair("abca", 3) == Pair(gotSuffix25, gotPeriod12))
        val (gotSuffix26, gotPeriod13) = getSuffixReverse("abcabc".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix27 = gotSuffix26.asUtf8String()
        check(Pair("abcabc", 3) == Pair(gotSuffix27, gotPeriod13))
        val (gotSuffix28, gotPeriod14) = getSuffixReverse("abcabcabc".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix29 = gotSuffix28.asUtf8String()
        check(Pair("abcabca", 3) == Pair(gotSuffix29, gotPeriod14))
        val (gotSuffix30, gotPeriod15) = getSuffixReverse("abcabcabc".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix31 = gotSuffix30.asUtf8String()
        check(Pair("abcabcabc", 3) == Pair(gotSuffix31, gotPeriod15))
        val (gotSuffix32, gotPeriod16) = getSuffixReverse("abczz".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix33 = gotSuffix32.asUtf8String()
        check(Pair("a", 1) == Pair(gotSuffix33, gotPeriod16))
        val (gotSuffix34, gotPeriod17) = getSuffixReverse("abczz".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix35 = gotSuffix34.asUtf8String()
        check(Pair("abczz", 5) == Pair(gotSuffix35, gotPeriod17))
        val (gotSuffix36, gotPeriod18) = getSuffixReverse("zzabc".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix37 = gotSuffix36.asUtf8String()
        check(Pair("zza", 3) == Pair(gotSuffix37, gotPeriod18))
        val (gotSuffix38, gotPeriod19) = getSuffixReverse("zzabc".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix39 = gotSuffix38.asUtf8String()
        check(Pair("zz", 1) == Pair(gotSuffix39, gotPeriod19))
        val (gotSuffix40, gotPeriod20) = getSuffixReverse("aaa".encodeToByteArray().map { it.toUByte() }, SuffixKind.Minimal)
        val gotSuffix41 = gotSuffix40.asUtf8String()
        check(Pair("aaa", 1) == Pair(gotSuffix41, gotPeriod20))
        val (gotSuffix42, gotPeriod21) = getSuffixReverse("aaa".encodeToByteArray().map { it.toUByte() }, SuffixKind.Maximal)
        val gotSuffix43 = gotSuffix42.asUtf8String()
        check(Pair("aaa", 1) == Pair(gotSuffix43, gotPeriod21))
    }

    // This is a regression test caught by quickcheck that exercised a bug in
    // the reverse small period handling. The bug was that we were using if j
    // == shift' to determine if a match occurred, but the correct guard is if
    // j >= shift', which matches the corresponding guard in the forward impl.
    @kotlin.test.Test
    public fun regressionRevSmallPeriod() {
        val rfind: (List<UByte>, List<UByte>) -> Int? = { h, n -> FinderRev.new(n).rfind(h, n) }
        val haystack = "ababaz"
        val needle = "abab"
        check(0 == rfind(haystack.encodeToByteArray().map { it.toUByte() }, needle.encodeToByteArray().map { it.toUByte() }))
    }
}
