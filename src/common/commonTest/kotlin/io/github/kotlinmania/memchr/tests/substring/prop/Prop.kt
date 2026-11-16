// port-lint: tests tests/substring/prop.rs
package io.github.kotlinmania.memchr.tests.substring.prop

import io.github.kotlinmania.memchr.arch.all.rabinkarp.Finder as RabinKarpFinder
import io.github.kotlinmania.memchr.arch.all.rabinkarp.FinderRev as RabinKarpFinderRev
import io.github.kotlinmania.memchr.arch.all.shiftor.Finder as ShiftOrFinder
import io.github.kotlinmania.memchr.arch.all.twoway.Finder as TwoWayFinder
import io.github.kotlinmania.memchr.arch.all.twoway.FinderRev as TwoWayFinderRev
import io.github.kotlinmania.memchr.memmem.Finder
import io.github.kotlinmania.memchr.memmem.FinderRev
import io.github.kotlinmania.memchr.tests.substring.SearchOutcome
import io.github.kotlinmania.memchr.tests.substring.naive
import kotlin.random.Random
import kotlin.test.Test

/**
 * Check that every prefix of the given byte string is a substring.
 */
internal fun prefixIsSubstring(
    bs: List<UByte>,
    search: (List<UByte>, List<UByte>) -> SearchOutcome,
): Boolean {
    val limit = if (bs.isEmpty()) 0 else bs.size - 1
    for (i in 0 until limit) {
        val prefix = bs.subList(0, i)
        when (val res = search(bs, prefix)) {
            is SearchOutcome.Skip -> continue
            is SearchOutcome.Result -> if (res.index == null) return false
        }
    }
    return true
}

/**
 * Check that every suffix of the given byte string is a substring.
 */
internal fun suffixIsSubstring(
    bs: List<UByte>,
    search: (List<UByte>, List<UByte>) -> SearchOutcome,
): Boolean {
    val limit = if (bs.isEmpty()) 0 else bs.size - 1
    for (i in 0 until limit) {
        val suffix = bs.subList(i, bs.size)
        when (val res = search(bs, suffix)) {
            is SearchOutcome.Skip -> continue
            is SearchOutcome.Result -> if (res.index == null) return false
        }
    }
    return true
}

/**
 * Check that naive substring search matches the result of the given search
 * algorithm.
 */
internal fun sameAsNaive(
    reverse: Boolean,
    haystack: List<UByte>,
    needle: List<UByte>,
    search: (List<UByte>, List<UByte>) -> SearchOutcome,
): Boolean {
    val res =
        when (val outcome = search(haystack, needle)) {
            is SearchOutcome.Skip -> return true
            is SearchOutcome.Result -> outcome.index
        }
    return if (reverse) {
        res == naive.rfind(haystack, needle)
    } else {
        res == naive.find(haystack, needle)
    }
}

public class SubstringPropTests {
    private fun checkForwardProps(
        label: String,
        search: (List<UByte>, List<UByte>) -> SearchOutcome,
    ) {
        val rng = Random(0x5EED_CAFE)
        val alphabet = listOf<UByte>(0u, 1u, 2u, 97u, 98u, 99u, 255u)
        val corpora = mutableListOf<List<UByte>>()
        corpora.add(emptyList())
        corpora.add(listOf(97u))
        corpora.add(List(64) { 97u.toUByte() })
        corpora.add(List(64) { (it % 3).toUByte() })
        for (len in 0..80) {
            corpora.add(List(len) { alphabet[rng.nextInt(alphabet.size)] })
        }
        for (bs in corpora) {
            check(prefixIsSubstring(bs, search)) { "$label: prefixIsSubstring failed" }
            check(suffixIsSubstring(bs, search)) { "$label: suffixIsSubstring failed" }
        }
        for (i in 0 until 200) {
            val hLen = rng.nextInt(0, 128)
            val nLen = if (i % 5 == 0) 0 else rng.nextInt(1, 24)
            val haystack = List(hLen) { alphabet[rng.nextInt(alphabet.size)] }
            val needle =
                if (nLen <= hLen && i % 2 == 0) {
                    val start = rng.nextInt(0, hLen - nLen + 1)
                    haystack.subList(start, start + nLen)
                } else {
                    List(nLen) { alphabet[rng.nextInt(alphabet.size)] }
                }
            check(sameAsNaive(false, haystack, needle, search)) {
                "$label: sameAsNaive failed for hLen=$hLen nLen=$nLen"
            }
        }
    }

    private fun checkReverseProps(
        label: String,
        search: (List<UByte>, List<UByte>) -> SearchOutcome,
    ) {
        val rng = Random(0xCAFE_BEEF)
        val alphabet = listOf<UByte>(0u, 1u, 2u, 97u, 98u, 99u, 255u)
        val corpora = mutableListOf<List<UByte>>()
        corpora.add(emptyList())
        corpora.add(listOf(97u))
        corpora.add(List(64) { 97u.toUByte() })
        for (len in 0..80) {
            corpora.add(List(len) { alphabet[rng.nextInt(alphabet.size)] })
        }
        for (bs in corpora) {
            check(prefixIsSubstring(bs, search)) { "$label: rev prefixIsSubstring failed" }
            check(suffixIsSubstring(bs, search)) { "$label: rev suffixIsSubstring failed" }
        }
        for (i in 0 until 200) {
            val hLen = rng.nextInt(0, 128)
            val nLen = if (i % 5 == 0) 0 else rng.nextInt(1, 24)
            val haystack = List(hLen) { alphabet[rng.nextInt(alphabet.size)] }
            val needle =
                if (nLen <= hLen && i % 2 == 0) {
                    val start = rng.nextInt(0, hLen - nLen + 1)
                    haystack.subList(start, start + nLen)
                } else {
                    List(nLen) { alphabet[rng.nextInt(alphabet.size)] }
                }
            check(sameAsNaive(true, haystack, needle, search)) {
                "$label: rev sameAsNaive failed for hLen=$hLen nLen=$nLen"
            }
        }
    }

    @Test
    public fun quickcheckForwardSubstringSearchers() {
        checkForwardProps("memmem.Finder") { h, n -> SearchOutcome.Result(Finder.new(n).find(h)) }
        checkForwardProps("twoway.Finder") { h, n -> SearchOutcome.Result(TwoWayFinder.new(n).find(h, n)) }
        checkForwardProps("rabinkarp.Finder") { h, n ->
            SearchOutcome.Result(RabinKarpFinder.new(n).find(h, n))
        }
        checkForwardProps("shiftor.Finder") { h, n ->
            val f = ShiftOrFinder.new(n) ?: return@checkForwardProps SearchOutcome.Skip
            SearchOutcome.Result(f.find(h))
        }
    }

    @Test
    public fun quickcheckReverseSubstringSearchers() {
        checkReverseProps("memmem.FinderRev") { h, n -> SearchOutcome.Result(FinderRev.new(n).rfind(h)) }
        checkReverseProps("twoway.FinderRev") { h, n ->
            SearchOutcome.Result(TwoWayFinderRev.new(n).rfind(h, n))
        }
        checkReverseProps("rabinkarp.FinderRev") { h, n ->
            SearchOutcome.Result(RabinKarpFinderRev.new(n).rfind(h, n))
        }
    }
}
