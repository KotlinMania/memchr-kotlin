// port-lint: source memmem/searcher.rs
package io.github.kotlinmania.memchr.memmem.searcher

import io.github.kotlinmania.memchr.arch.all.memchr.One
import io.github.kotlinmania.memchr.arch.all.normalizeUByteList
import io.github.kotlinmania.memchr.arch.all.packedpair.HeuristicFrequencyRank
import io.github.kotlinmania.memchr.arch.all.packedpair.Finder as PackedPairFinder
import io.github.kotlinmania.memchr.arch.all.packedpair.Pair as PackedPair
import io.github.kotlinmania.memchr.arch.all.rabinkarp.Finder as RabinKarpFinder
import io.github.kotlinmania.memchr.arch.all.rabinkarp.FinderRev as RabinKarpFinderRev
import io.github.kotlinmania.memchr.arch.all.rabinkarp.isFast as rabinkarpIsFast
import io.github.kotlinmania.memchr.arch.all.twoway.Finder as TwoWayFinder
import io.github.kotlinmania.memchr.arch.all.twoway.FinderRev as TwoWayFinderRev
import io.github.kotlinmania.memchr.memchr.memchr
import io.github.kotlinmania.memchr.memchr.memrchr

/**
 * A "meta" substring searcher.
 *
 * To a first approximation, this chooses what it believes to be the "best"
 * substring search implementation based on the needle at construction time.
 * Then, every call to `find` will execute that particular implementation. To
 * a second approximation, multiple substring search algorithms may be used,
 * depending on the haystack. For example, for supremely short haystacks,
 * Rabin-Karp is typically used.
 */
public class Searcher internal constructor(
    internal var kind: SearcherKind,
    internal var rabinkarp: RabinKarpFinder,
) {
    internal fun clone(): Searcher = Searcher(kind = kind.clone(), rabinkarp = rabinkarp.clone())

    /**
     * Searches the given haystack for the given needle. The needle given
     * should be the same as the needle that this finder was initialized
     * with.
     */
    public fun find(
        prestate: PrefilterState,
        haystack: List<UByte>,
        needle: List<UByte>,
    ): Int? {
        val h = haystack.normalizeUByteList()
        val n = needle.normalizeUByteList()
        if (h.size < n.size) {
            return null
        }
        return when (val k = this.kind) {
            is SearcherKind.Empty -> 0
            is SearcherKind.OneByte -> memchr(k.needle, h)
            is SearcherKind.TwoWay ->
                if (rabinkarpIsFast(h, n)) {
                    this.rabinkarp.find(h, n)
                } else {
                    k.finder.find(h, n)
                }
            is SearcherKind.TwoWayWithPrefilter ->
                if (rabinkarpIsFast(h, n)) {
                    this.rabinkarp.find(h, n)
                } else {
                    val pre = Pre(prestate = prestate, prestrat = k.prestrat)
                    k.finder.findWithPrefilter(pre, h, n)
                }
        }
    }

    public companion object {
        /**
         * Creates a new "meta" substring searcher that attempts to choose the
         * best algorithm based on the needle, heuristics and what the current
         * target supports.
         */
        public fun new(
            prefilter: PrefilterConfig,
            ranker: HeuristicFrequencyRank,
            needle: List<UByte>,
        ): Searcher {
            val n = needle.normalizeUByteList()
            val rabinkarp = RabinKarpFinder.new(n)
            if (n.size <= 1) {
                return if (n.isEmpty()) {
                    Searcher(kind = SearcherKind.Empty, rabinkarp = rabinkarp)
                } else {
                    Searcher(kind = SearcherKind.OneByte(n[0]), rabinkarp = rabinkarp)
                }
            }
            val pair = PackedPair.withRanker(n, ranker) ?: return twoway(n, rabinkarp, null)
            check(pair.index1() != pair.index2()) { "pair offsets should not be equivalent" }
            return if (prefilter.isNone()) {
                twoway(n, rabinkarp, null)
            } else {
                val prestrat = Prefilter.fallback(ranker, pair, n)
                twoway(n, rabinkarp, prestrat)
            }
        }

        /**
         * Creates a new searcher that always uses the Two-Way algorithm.
         *
         * If a prefilter is given, then the searcher returned will be accelerated
         * by the prefilter.
         */
        internal fun twoway(
            needle: List<UByte>,
            rabinkarp: RabinKarpFinder,
            prestrat: Prefilter?,
        ): Searcher {
            val finder = TwoWayFinder.new(needle)
            return when (prestrat) {
                null -> Searcher(kind = SearcherKind.TwoWay(finder), rabinkarp = rabinkarp)
                else -> Searcher(
                    kind = SearcherKind.TwoWayWithPrefilter(finder = finder, prestrat = prestrat),
                    rabinkarp = rabinkarp,
                )
            }
        }
    }
}

/**
 * Indicates one of several possible substring search implementations.
 */
internal sealed class SearcherKind {
    internal fun clone(): SearcherKind =
        when (this) {
            is Empty -> Empty
            is OneByte -> OneByte(needle)
            is TwoWay -> TwoWay(finder.clone())
            is TwoWayWithPrefilter -> TwoWayWithPrefilter(finder.clone(), prestrat.clone())
        }

    data object Empty : SearcherKind()

    data class OneByte(
        val needle: UByte,
    ) : SearcherKind()

    data class TwoWay(
        val finder: TwoWayFinder,
    ) : SearcherKind()

    data class TwoWayWithPrefilter(
        val finder: TwoWayFinder,
        val prestrat: Prefilter,
    ) : SearcherKind()
}

/**
 * A reverse substring searcher.
 */
public class SearcherRev internal constructor(
    internal var kind: SearcherRevKind,
    internal var rabinkarp: RabinKarpFinderRev,
) {
    internal fun clone(): SearcherRev = SearcherRev(kind = kind.clone(), rabinkarp = rabinkarp.clone())

    /**
     * Searches the given haystack for the last occurrence of the given
     * needle. The needle given should be the same as the needle that this
     * finder was initialized with.
     */
    public fun rfind(haystack: List<UByte>, needle: List<UByte>): Int? {
        val h = haystack.normalizeUByteList()
        val n = needle.normalizeUByteList()
        if (h.size < n.size) {
            return null
        }
        return when (val k = this.kind) {
            is SearcherRevKind.Empty -> h.size
            is SearcherRevKind.OneByte -> memrchr(k.needle, h)
            is SearcherRevKind.TwoWay ->
                if (rabinkarpIsFast(h, n)) {
                    this.rabinkarp.rfind(h, n)
                } else {
                    k.finder.rfind(h, n)
                }
        }
    }

    public companion object {
        /**
         * Creates a new searcher for finding occurrences of the given needle in
         * reverse. That is, it reports the last (instead of the first) occurrence
         * of a needle in a haystack.
         */
        public fun new(needle: List<UByte>): SearcherRev {
            val n = needle.normalizeUByteList()
            val kind =
                if (n.size <= 1) {
                    if (n.isEmpty()) {
                        SearcherRevKind.Empty
                    } else {
                        SearcherRevKind.OneByte(n[0])
                    }
                } else {
                    SearcherRevKind.TwoWay(TwoWayFinderRev.new(n))
                }
            val rabinkarp = RabinKarpFinderRev.new(n)
            return SearcherRev(kind = kind, rabinkarp = rabinkarp)
        }
    }
}

/**
 * The kind of the reverse searcher.
 */
internal sealed class SearcherRevKind {
    internal fun clone(): SearcherRevKind =
        when (this) {
            is Empty -> Empty
            is OneByte -> OneByte(needle)
            is TwoWay -> TwoWay(finder.clone())
        }

    data object Empty : SearcherRevKind()

    data class OneByte(
        val needle: UByte,
    ) : SearcherRevKind()

    data class TwoWay(
        val finder: TwoWayFinderRev,
    ) : SearcherRevKind()
}

/**
 * Prefilter controls whether heuristics are used to accelerate searching.
 *
 * A prefilter refers to the idea of detecting candidate matches very quickly,
 * and then confirming whether those candidates are full matches. This
 * idea can be quite effective since it's often the case that looking for
 * candidates can be a lot faster than running a complete substring search
 * over the entire input.
 *
 * The use of prefilters in this implementation does use a heuristic to detect
 * when a prefilter might not be carrying its weight, and will dynamically
 * disable its use. Nevertheless, this configuration option gives callers
 * the ability to disable prefilters if you have knowledge that they won't be
 * useful.
 */
public sealed class PrefilterConfig {
    /**
     * Never use a prefilter in substring search.
     */
    public data object None : PrefilterConfig()

    /**
     * Automatically detect whether a heuristic prefilter should be used. If
     * it is used, then heuristics will be used to dynamically disable the
     * prefilter if it is believed to not be carrying its weight.
     */
    public data object Auto : PrefilterConfig()

    /**
     * Returns true when this prefilter is set to the `None` variant.
     */
    internal fun isNone(): Boolean = this === None

    public companion object {
        /**
         * Returns the default prefilter configuration (`Auto`).
         */
        public fun default(): PrefilterConfig = Auto
    }
}

/**
 * The implementation of a prefilter.
 */
internal class Prefilter(
    internal val kind: PrefilterKind,
    internal val rarestByte: UByte,
    internal val rarestOffset: UByte,
) {
    internal fun clone(): Prefilter =
        Prefilter(kind = kind.clone(), rarestByte = rarestByte, rarestOffset = rarestOffset)

    /**
     * Return a *candidate* position for a match.
     *
     * When `null` is returned, it is guaranteed that there are no matches
     * for the needle in the given haystack.
     */
    internal fun find(haystack: List<UByte>): Int? =
        when (val k = this.kind) {
            is PrefilterKind.Fallback -> k.finder.findPrefilter(haystack)
        }

    /**
     * A "simple" prefilter that just looks for the occurrence of the rarest
     * byte from the needle.
     */
    internal fun findSimple(haystack: List<UByte>): Int? =
        One.new(this.rarestByte)
            .find(haystack)
            ?.let { i ->
                val offset = this.rarestOffset.toInt()
                if (i >= offset) i - offset else 0
            }

    internal companion object {
        /**
         * The maximum frequency rank permitted for the fallback prefilter.
         */
        private const val MAX_FALLBACK_RANK: UByte = 250u

        /**
         * Return a "fallback" prefilter, but only if it is believed to be
         * effective.
         */
        internal fun fallback(
            ranker: HeuristicFrequencyRank,
            pair: PackedPair,
            needle: List<UByte>,
        ): Prefilter? {
            val rarestOffset = pair.index1()
            val rarestByte = needle[rarestOffset.toInt()]
            val rarestRank = ranker.rank(rarestByte)
            if (rarestRank > MAX_FALLBACK_RANK) {
                return null
            }
            val finder = PackedPairFinder.withPair(needle, pair.clone()) ?: return null
            return Prefilter(
                kind = PrefilterKind.Fallback(finder),
                rarestByte = rarestByte,
                rarestOffset = rarestOffset,
            )
        }
    }
}

/**
 * Indicates one of several possible prefilters that are in active use.
 */
internal sealed class PrefilterKind {
    internal fun clone(): PrefilterKind =
        when (this) {
            is Fallback -> Fallback(finder.clone())
        }

    data class Fallback(
        val finder: PackedPairFinder,
    ) : PrefilterKind()
}

/**
 * PrefilterState tracks state associated with the effectiveness of a
 * prefilter. It is used to track how many bytes, on average, are skipped by
 * the prefilter. If this average dips below a certain threshold over time,
 * then the state renders the prefilter inert and stops using it.
 */
public class PrefilterState(
    internal var skips: UInt,
    internal var skipped: UInt,
) {
    /**
     * Update this state with the number of bytes skipped on the last
     * invocation of the prefilter.
     */
    internal fun update(skipped: Int) {
        this.skips = saturatingAddUInt(this.skips, 1u)
        val add = if (skipped <= 0) 0u else skipped.toUInt()
        this.skipped = saturatingAddUInt(this.skipped, add)
    }

    /**
     * Return true if and only if this state indicates that a prefilter is
     * still effective.
     */
    internal fun isEffective(): Boolean {
        if (this.isInert()) {
            return false
        }
        val actualSkips = this.skips()
        if (actualSkips < MIN_SKIPS) {
            return true
        }
        if (this.skipped.toULong() >= MIN_SKIP_BYTES.toULong() * actualSkips.toULong()) {
            return true
        }
        this.skips = 0u
        return false
    }

    /**
     * Returns true if the prefilter this state represents should no longer
     * be used.
     */
    internal fun isInert(): Boolean = this.skips == 0u

    /**
     * Returns the total number of times the prefilter has been used.
     */
    internal fun skips(): UInt = if (this.skips == 0u) 0u else this.skips - 1u

    public companion object {
        private const val MIN_SKIPS: UInt = 50u
        private const val MIN_SKIP_BYTES: UInt = 8u

        private fun saturatingAddUInt(a: UInt, b: UInt): UInt {
            val sum = a.toULong() + b.toULong()
            return if (sum > UInt.MAX_VALUE.toULong()) UInt.MAX_VALUE else sum.toUInt()
        }

        /**
         * Create a fresh prefilter state.
         */
        public fun new(): PrefilterState = PrefilterState(skips = 1u, skipped = 0u)
    }
}

/**
 * A combination of prefilter effectiveness state and the prefilter itself.
 */
internal class Pre(
    internal val prestate: PrefilterState,
    internal val prestrat: Prefilter,
) {
    /**
     * Call this prefilter on the given haystack.
     */
    internal fun find(haystack: List<UByte>): Int? {
        val result = this.prestrat.find(haystack)
        this.prestate.update(result ?: haystack.size)
        return result
    }

    /**
     * Return true if and only if this prefilter should be used.
     */
    internal fun isEffective(): Boolean = this.prestate.isEffective()
}

/**
 * Returns true if the needle has the right characteristics for a vector
 * algorithm to handle the entirety of substring search.
 */
internal fun doPackedSearch(needle: List<UByte>): Boolean {
    val minLen = 2
    val maxLen = 32
    return needle.size in minLen..maxLen
}
