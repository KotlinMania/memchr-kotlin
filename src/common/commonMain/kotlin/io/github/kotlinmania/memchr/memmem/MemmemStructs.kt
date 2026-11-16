package io.github.kotlinmania.memchr.memmem

import io.github.kotlinmania.memchr.arch.all.normalizeUByteList
import io.github.kotlinmania.memchr.arch.all.packedpair.DefaultFrequencyRank
import io.github.kotlinmania.memchr.arch.all.packedpair.HeuristicFrequencyRank
import io.github.kotlinmania.memchr.cow.CowBytes
import io.github.kotlinmania.memchr.memmem.searcher.PrefilterState
import io.github.kotlinmania.memchr.memmem.searcher.Searcher
import io.github.kotlinmania.memchr.memmem.searcher.SearcherRev
import io.github.kotlinmania.memchr.memmem.searcher.PrefilterConfig as Prefilter

/**
 * An iterator over non-overlapping substring matches.
 *
 * Matches are reported by the byte offset at which they begin.
 */
public class FindIter(
    public var haystack: List<UByte>,
    public var prestate: PrefilterState,
    public var finder: Finder,
    public var pos: Int,
) : Iterable<Int> {
    override fun iterator(): kotlin.collections.Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@FindIter.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    /**
     * Convert this iterator into its owned variant, such that it no longer
     * borrows the finder and needle.
     */
    public fun intoOwned(): FindIter =
        FindIter(
            haystack = this.haystack,
            prestate = this.prestate,
            finder = this.finder.intoOwned(),
            pos = this.pos,
        )

    public fun next(): Int? {
        val needle = this.finder.needle()
        if (this.pos > this.haystack.size) {
            return null
        }
        val slice = this.haystack.subList(this.pos, this.haystack.size)
        val idx = this.finder.searcher.find(this.prestate, slice, needle) ?: return null
        val matchPos = this.pos + idx
        this.pos = matchPos + maxOf(needle.size, 1)
        return matchPos
    }

    internal fun sizeHint(): Pair<Int, Int?> {
        // The largest possible number of non-overlapping matches is the
        // quotient of the haystack and the needle (or the length of the
        // haystack, if the needle is empty)
        val haystackLen =
            if (this.haystack.size >= this.pos) {
                this.haystack.size - this.pos
            } else {
                return Pair(0, 0)
            }
        val needleLen = this.finder.needle().size
        return if (needleLen == 0) {
            val lower = if (haystackLen == Int.MAX_VALUE) Int.MAX_VALUE else haystackLen + 1
            val upper = if (haystackLen == Int.MAX_VALUE) null else haystackLen + 1
            Pair(lower, upper)
        } else {
            Pair(0, haystackLen / needleLen)
        }
    }

    public companion object {
        internal fun new(haystack: List<UByte>, finder: Finder): FindIter {
            val prestate = PrefilterState.new()
            return FindIter(haystack = haystack.normalizeUByteList(), prestate = prestate, finder = finder, pos = 0)
        }
    }
}

/**
 * An iterator over non-overlapping substring matches in reverse.
 *
 * Matches are reported by the byte offset at which they begin.
 */
public class FindRevIter(
    public var haystack: List<UByte>,
    public var finder: FinderRev,
    /**
     * When searching with an empty needle, this gets set to `null` after
     * we've yielded the last element at `0`.
     */
    public var pos: Int?,
) : Iterable<Int> {
    override fun iterator(): kotlin.collections.Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@FindRevIter.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    /**
     * Convert this iterator into its owned variant, such that it no longer
     * borrows the finder and needle.
     */
    public fun intoOwned(): FindRevIter =
        FindRevIter(haystack = this.haystack, finder = this.finder.intoOwned(), pos = this.pos)

    public fun next(): Int? {
        val pos1 = this.pos ?: return null
        val result = this.finder.rfind(this.haystack.subList(0, pos1)) ?: return null
        this.pos =
            if (pos1 == result) {
                if (pos1 == 0) null else pos1 - 1
            } else {
                result
            }
        return result
    }

    public companion object {
        internal fun new(haystack: List<UByte>, finder: FinderRev): FindRevIter {
            val h = haystack.normalizeUByteList()
            val pos = h.size
            return FindRevIter(haystack = h, finder = finder, pos = pos)
        }
    }
}

/**
 * A single substring searcher fixed to a particular needle.
 *
 * The purpose of this type is to permit callers to construct a substring
 * searcher that can be used to search haystacks without the overhead of
 * constructing the searcher in the first place.
 */
public class Finder internal constructor(
    internal var needle: CowBytes,
    internal var searcher: Searcher,
) {
    /**
     * Returns the index of the first occurrence of this needle in the given
     * haystack.
     *
     * # Complexity
     *
     * This routine is guaranteed to have worst case linear time complexity
     * with respect to both the needle and the haystack. That is, this runs
     * in `O(needle.size + haystack.size)` time.
     *
     * This routine is also guaranteed to have worst case constant space
     * complexity.
     */
    public fun find(haystack: List<UByte>): Int? {
        val prestate = PrefilterState.new()
        val needle = this.needle.asSlice()
        return this.searcher.find(prestate, haystack.normalizeUByteList(), needle)
    }

    /**
     * Returns an iterator over all occurrences of a substring in a haystack.
     */
    public fun findIter(haystack: List<UByte>): FindIter =
        FindIter.new(haystack, this.asRef())

    /**
     * Convert this finder into its owned variant, such that it no longer
     * borrows the needle.
     */
    public fun intoOwned(): Finder =
        Finder(needle = this.needle.intoOwned(), searcher = this.searcher.clone())

    /**
     * Convert this finder into its borrowed variant.
     */
    public fun asRef(): Finder =
        Finder(needle = CowBytes.new(this.needle()), searcher = this.searcher.clone())

    /**
     * Returns the needle that this finder searches for.
     */
    public fun needle(): List<UByte> = this.needle.asSlice()

    public companion object {
        /**
         * Create a new finder for the given needle.
         */
        public fun new(needle: List<UByte>): Finder =
            FinderBuilder.new().buildForward(needle)
    }
}

/**
 * A single substring reverse searcher fixed to a particular needle.
 */
public class FinderRev internal constructor(
    internal var needle: CowBytes,
    internal var searcher: SearcherRev,
) {
    /**
     * Returns the index of the last occurrence of this needle in the given
     * haystack.
     */
    public fun rfind(haystack: List<UByte>): Int? =
        this.searcher.rfind(haystack.normalizeUByteList(), this.needle.asSlice())

    /**
     * Returns a reverse iterator over all occurrences of a substring in a
     * haystack.
     */
    public fun rfindIter(haystack: List<UByte>): FindRevIter =
        FindRevIter.new(haystack, this.asRef())

    /**
     * Convert this finder into its owned variant, such that it no longer
     * borrows the needle.
     */
    public fun intoOwned(): FinderRev =
        FinderRev(needle = this.needle.intoOwned(), searcher = this.searcher.clone())

    /**
     * Convert this finder into its borrowed variant.
     */
    public fun asRef(): FinderRev =
        FinderRev(needle = CowBytes.new(this.needle()), searcher = this.searcher.clone())

    /**
     * Returns the needle that this finder searches for.
     */
    public fun needle(): List<UByte> = this.needle.asSlice()

    public companion object {
        /**
         * Create a new reverse finder for the given needle.
         */
        public fun new(needle: List<UByte>): FinderRev =
            FinderBuilder.new().buildReverse(needle)
    }
}

/**
 * A builder for constructing non-default forward or reverse memmem finders.
 *
 * A builder is primarily useful for configuring a substring searcher.
 * Currently, the only configuration exposed is the ability to disable
 * heuristic prefilters used to speed up certain searches.
 */
public class FinderBuilder(
    public var prefilter: Prefilter,
) {
    /**
     * Build a forward finder using the given needle from the current
     * settings.
     */
    public fun buildForward(needle: List<UByte>): Finder =
        this.buildForwardWithRanker(DefaultFrequencyRank(), needle)

    /**
     * Build an owned forward finder using the given needle from the current
     * settings.
     */
    public fun buildForwardOwned(needle: List<UByte>): Finder =
        this.buildForwardWithRankerOwned(DefaultFrequencyRank(), needle)

    /**
     * Build a forward finder using the given needle and a custom heuristic
     * for determining the frequency of a given byte in the dataset. See
     * [HeuristicFrequencyRank] for more details.
     */
    public fun buildForwardWithRanker(ranker: HeuristicFrequencyRank, needle: List<UByte>): Finder {
        val needle1 = needle.normalizeUByteList()
        return Finder(
            needle = CowBytes.new(needle1),
            searcher = Searcher.new(this.prefilter, ranker, needle1),
        )
    }

    /**
     * Build an owned forward finder using the given needle and a custom
     * heuristic for determining the frequency of a given byte in the dataset.
     * See [HeuristicFrequencyRank] for more details.
     */
    public fun buildForwardWithRankerOwned(
        ranker: HeuristicFrequencyRank,
        needle: List<UByte>,
    ): Finder {
        val needle1 = needle.normalizeUByteList()
        val searcher = Searcher.new(this.prefilter, ranker, needle1)
        return Finder(needle = CowBytes.newOwned(needle1), searcher = searcher)
    }

    /**
     * Build a reverse finder using the given needle from the current
     * settings.
     */
    public fun buildReverse(needle: List<UByte>): FinderRev {
        val needle1 = needle.normalizeUByteList()
        return FinderRev(needle = CowBytes.new(needle1), searcher = SearcherRev.new(needle1))
    }

    /**
     * Build an owned reverse finder using the given needle from the current
     * settings.
     */
    public fun buildReverseOwned(needle: List<UByte>): FinderRev {
        val needle1 = needle.normalizeUByteList()
        val searcher = SearcherRev.new(needle1)
        return FinderRev(needle = CowBytes.newOwned(needle1), searcher = searcher)
    }

    /**
     * Configure the prefilter setting for the finder.
     */
    public fun prefilter(prefilter: Prefilter): FinderBuilder {
        this.prefilter = prefilter
        return this
    }

    public companion object {
        /**
         * Create a new finder builder with default settings.
         */
        public fun default(): FinderBuilder = FinderBuilder(prefilter = Prefilter.Auto)

        /**
         * Create a new finder builder with default settings.
         */
        public fun new(): FinderBuilder = FinderBuilder.default()
    }
}
