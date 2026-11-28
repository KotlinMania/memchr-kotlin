package io.github.kotlinmania.memchr.memmem

import io.github.kotlinmania.memchr.SizeHint
import io.github.kotlinmania.memchr.arch.all.packedpair.DefaultFrequencyRank
import io.github.kotlinmania.memchr.arch.all.packedpair.HeuristicFrequencyRank
import io.github.kotlinmania.memchr.cow.CowBytes
import io.github.kotlinmania.memchr.memmem.searcher.PrefilterState
import io.github.kotlinmania.memchr.memmem.searcher.Searcher
import io.github.kotlinmania.memchr.memmem.searcher.SearcherRev
import io.github.kotlinmania.memchr.normalizeUByteList
import io.github.kotlinmania.rustlang.core.num.rustCheckedSub
import io.github.kotlinmania.rustlang.core.num.rustSaturatingAdd
import kotlin.math.max
import io.github.kotlinmania.memchr.memmem.searcher.PrefilterConfig as Prefilter

/**
 * An iterator over non-overlapping substring matches.
 *
 * Matches are reported by the byte offset at which they begin.
 *
 * `h` is the scope of the haystack while `n` is the scope of the
 * needle.
 */
public open class FindIter internal constructor(
    internal var haystack: List<UByte>,
    internal var prestate: PrefilterState,
    internal var finder: Finder,
    internal var pos: Int,
) : Iterable<Int> {
    override fun iterator(): Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@FindIter.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public open fun clone(): FindIter = FindIter(haystack, prestate, finder, pos)

    /**
     * Convert this iterator into its owned variant, such that it no longer
     * borrows the finder and needle.
     *
     * If this is already an owned iterator, then this is a no-op. Otherwise,
     * this copies the needle.
     *
     * This is only available when the `alloc` feature is enabled.
     */
    public open fun intoOwned(): FindIter = FindIter(haystack = this.haystack, prestate = this.prestate, finder = this.finder.intoOwned(), pos = this.pos)

    public open fun next(): Int? {
        val needle = this.finder.needle()
        if (this.pos > this.haystack.size) return null
        val haystack = this.haystack.subList(this.pos, this.haystack.size)
        val idx = (this.finder.searcher.find(this.prestate, haystack, needle) ?: return null)
        val pos = this.pos + idx
        this.pos = pos + max(needle.size, 1)
        return pos
    }

    public open fun sizeHint(): SizeHint {
        // The largest possible number of non-overlapping matches is the
        // quotient of the haystack and the needle (or the length of the
        // haystack, if the needle is empty)
        return when (val matchVal = ((this.haystack.size).toLong() - (this.pos).toLong()).takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()) {
            null -> SizeHint(0, 0)
            else -> {
                val haystackLen = matchVal
                when (val matchVal1 = this.finder.needle().size) {
                    // Empty needles always succeed and match at every point
                    // (including the very end)
                    0 -> SizeHint(rustSaturatingAdd(haystackLen, 1), ((haystackLen).toLong() + (1).toLong()).takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt())
                    else -> {
                        val needleLen = matchVal1
                        SizeHint(0, haystackLen / needleLen)
                    }
                }
            }
        }
    }

    public companion object {
        public fun new(haystack: List<UByte>, finder: Finder): FindIter {
            val prestate = PrefilterState.new()
            return FindIter(haystack = haystack.normalizeUByteList(), prestate = prestate, finder = finder, pos = 0)
        }
    }
}

/**
 * An iterator over non-overlapping substring matches in reverse.
 *
 * Matches are reported by the byte offset at which they begin.
 *
 * `h` is the scope of the haystack while `n` is the scope of the
 * needle.
 */
public open class FindRevIter internal constructor(
    internal var haystack: List<UByte>,
    internal var finder: FinderRev,
    /**
     * When searching with an empty needle, this gets set to `None` after
     * we've yielded the last element at `0`.
     */
    internal var pos: Int?,
) : Iterable<Int> {
    override fun iterator(): Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@FindRevIter.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public open fun clone(): FindRevIter = FindRevIter(haystack, finder, pos)

    /**
     * Convert this iterator into its owned variant, such that it no longer
     * borrows the finder and needle.
     *
     * If this is already an owned iterator, then this is a no-op. Otherwise,
     * this copies the needle.
     *
     * This is only available when the `std` feature is enabled.
     */
    public open fun intoOwned(): FindRevIter = FindRevIter(haystack = this.haystack, finder = this.finder.intoOwned(), pos = this.pos)

    public open fun next(): Int? {
        val pos1 =
            when (val matchVal = this.pos) {
                null -> {
                    return null
                }
                else -> {
                    val pos = matchVal
                    pos
                }
            }
        val result = this.finder.rfind(((this.haystack).subList(0, pos1)))
        return when (result) {
            null -> null
            else -> {
                val i = result
                if (pos1 == i) {
                    this.pos = rustCheckedSub(pos1, 1)
                } else {
                    this.pos = i
                }
                i
            }
        }
    }

    public companion object {
        public fun new(haystack: List<UByte>, finder: FinderRev): FindRevIter {
            val normalizedHaystack = haystack.normalizeUByteList()
            val pos = normalizedHaystack.size
            return FindRevIter(haystack = normalizedHaystack, finder = finder, pos = pos)
        }
    }
}

/**
 * A single substring searcher fixed to a particular needle.
 *
 * The purpose of this type is to permit callers to construct a substring
 * searcher that can be used to search haystacks without the overhead of
 * constructing the searcher in the first place. This is a somewhat niche
 * concern when it's necessary to re-use the same needle to search multiple
 * different haystacks with as little overhead as possible. In general, using
 * [find] is good enough, but `Finder` is useful when you can meaningfully
 * observe searcher construction time in a profile.
 *
 * When the `std` feature is enabled, then this type has an `intoOwned`
 * version which permits building a `Finder` that is not connected to
 * the scope of its needle.
 */
public open class Finder internal constructor(
    internal var needle: CowBytes,
    internal var searcher: Searcher,
) {
    public open fun clone(): Finder = Finder(needle, searcher)

    /**
     * Returns the index of the first occurrence of this needle in the given
     * haystack.
     *
     * # Complexity
     *
     * This routine is guaranteed to have worst case linear time complexity
     * with respect to both the needle and the haystack. That is, this runs
     * in `O(needle.len() + haystack.len())` time.
     *
     * This routine is also guaranteed to have worst case constant space
     * complexity.
     *
     * # Examples
     *
     * Basic usage:
     *
     * ```kotlin
     * val haystack = "foo bar baz".encodeToByteArray()
     * check(0 == Finder.new("foo").indexOf(haystack).takeIf { it >= 0 })
     * check(4 == Finder.new("bar").indexOf(haystack).takeIf { it >= 0 })
     * check(null == Finder.new("quux").indexOf(haystack).takeIf { it >= 0 })
     * ```
     */
    public open fun find(haystack: List<UByte>): Int? {
        val prestate = PrefilterState.new()
        val needle = this.needle.asSlice()
        return this.searcher.find(prestate, haystack.normalizeUByteList(), needle)
    }

    /**
     * Returns an iterator over all occurrences of a substring in a haystack.
     *
     * # Complexity
     *
     * This routine is guaranteed to have worst case linear time complexity
     * with respect to both the needle and the haystack. That is, this runs
     * in `O(needle.len() + haystack.len())` time.
     *
     * This routine is also guaranteed to have worst case constant space
     * complexity.
     *
     * # Examples
     *
     * Basic usage:
     *
     * ```kotlin
     * val haystack = "foo bar foo baz foo".encodeToByteArray()
     * val finder = Finder.new("foo".encodeToByteArray())
     * var it = finder.findIter(haystack)
     * check(0 == it.next())
     * check(8 == it.next())
     * check(16 == it.next())
     * check(null == it.next())
     * ```
     */
    public open fun findIter(haystack: List<UByte>): FindIter = FindIter.new(haystack.normalizeUByteList(), this.asRef())

    /**
     * Convert this finder into its owned variant, such that it no longer
     * borrows the needle.
     *
     * If this is already an owned finder, then this is a no-op. Otherwise,
     * this copies the needle.
     *
     * This is only available when the `alloc` feature is enabled.
     */
    public open fun intoOwned(): Finder = Finder(needle = this.needle.intoOwned(), searcher = this.searcher.clone())

    /**
     * Convert this finder into its borrowed variant.
     *
     * This is primarily useful if your finder is owned and you'd like to
     * store its borrowed variant in some intermediate data structure.
     *
     * Note that the scope parameter of the returned finder is tied to the
     * scope of `self`, and may be shorter than the `n` scope of the
     * needle itself. Namely, a finder's needle can be either borrowed or
     * owned, so the scope of the needle returned must necessarily be the
     * shorter of the two.
     */
    public open fun asRef(): Finder = Finder(needle = CowBytes.new(this.needle()), searcher = this.searcher.clone())

    /**
     * Returns the needle that this finder searches for.
     *
     * Note that the scope of the needle returned is tied to the scope
     * of the finder, and may be shorter than the `n` scope. Namely, a
     * finder's needle can be either borrowed or owned, so the scope of the
     * needle returned must necessarily be the shorter of the two.
     */
    public open fun needle(): List<UByte> = this.needle.asSlice()

    public companion object {
        /**
         * Create a new finder for the given needle.
         */
        public fun new(needle: List<UByte>): Finder = FinderBuilder.new().buildForward(needle)
    }
}

/**
 * A single substring reverse searcher fixed to a particular needle.
 *
 * The purpose of this type is to permit callers to construct a substring
 * searcher that can be used to search haystacks without the overhead of
 * constructing the searcher in the first place. This is a somewhat niche
 * concern when it's necessary to re-use the same needle to search multiple
 * different haystacks with as little overhead as possible. In general,
 * using [rfind] is good enough, but `FinderRev` is useful when you can
 * meaningfully observe searcher construction time in a profile.
 *
 * When the `std` feature is enabled, then this type has an `intoOwned`
 * version which permits building a `FinderRev` that is not connected to
 * the scope of its needle.
 */
public open class FinderRev internal constructor(
    internal var needle: CowBytes,
    internal var searcher: SearcherRev,
) {
    public open fun clone(): FinderRev = FinderRev(needle, searcher)

    /**
     * Returns the index of the last occurrence of this needle in the given
     * haystack.
     *
     * The haystack may be any type that can be cheaply converted into a
     * `[UByte]`. This includes, but is not limited to, `String` and `[UByte]`.
     *
     * # Complexity
     *
     * This routine is guaranteed to have worst case linear time complexity
     * with respect to both the needle and the haystack. That is, this runs
     * in `O(needle.len() + haystack.len())` time.
     *
     * This routine is also guaranteed to have worst case constant space
     * complexity.
     *
     * # Examples
     *
     * Basic usage:
     *
     * ```kotlin
     * val haystack = "foo bar baz".encodeToByteArray()
     * check(0 == FinderRev.new("foo").rfind(haystack))
     * check(4 == FinderRev.new("bar").rfind(haystack))
     * check(null == FinderRev.new("quux").rfind(haystack))
     * ```
     */
    public open fun rfind(haystack: List<UByte>): Int? = this.searcher.rfind(haystack.normalizeUByteList(), this.needle.asSlice())

    /**
     * Returns a reverse iterator over all occurrences of a substring in a
     * haystack.
     *
     * # Complexity
     *
     * This routine is guaranteed to have worst case linear time complexity
     * with respect to both the needle and the haystack. That is, this runs
     * in `O(needle.len() + haystack.len())` time.
     *
     * This routine is also guaranteed to have worst case constant space
     * complexity.
     *
     * # Examples
     *
     * Basic usage:
     *
     * ```kotlin
     * val haystack = "foo bar foo baz foo".encodeToByteArray()
     * val finder = FinderRev.new("foo".encodeToByteArray())
     * var it = finder.rfindIter(haystack)
     * check(16 == it.next())
     * check(8 == it.next())
     * check(0 == it.next())
     * check(null == it.next())
     * ```
     */
    public open fun rfindIter(haystack: List<UByte>): FindRevIter = FindRevIter.new(haystack.normalizeUByteList(), this.asRef())

    /**
     * Convert this finder into its owned variant, such that it no longer
     * borrows the needle.
     *
     * If this is already an owned finder, then this is a no-op. Otherwise,
     * this copies the needle.
     *
     * This is only available when the `std` feature is enabled.
     */
    public open fun intoOwned(): FinderRev = FinderRev(needle = this.needle.intoOwned(), searcher = this.searcher.clone())

    /**
     * Convert this finder into its borrowed variant.
     *
     * This is primarily useful if your finder is owned and you'd like to
     * store its borrowed variant in some intermediate data structure.
     *
     * Note that the scope parameter of the returned finder is tied to the
     * scope of `self`, and may be shorter than the `n` scope of the
     * needle itself. Namely, a finder's needle can be either borrowed or
     * owned, so the scope of the needle returned must necessarily be the
     * shorter of the two.
     */
    public open fun asRef(): FinderRev = FinderRev(needle = CowBytes.new(this.needle()), searcher = this.searcher.clone())

    /**
     * Returns the needle that this finder searches for.
     *
     * Note that the scope of the needle returned is tied to the scope
     * of the finder, and may be shorter than the `n` scope. Namely, a
     * finder's needle can be either borrowed or owned, so the scope of the
     * needle returned must necessarily be the shorter of the two.
     */
    public open fun needle(): List<UByte> = this.needle.asSlice()

    public companion object {
        /**
         * Create a new reverse finder for the given needle.
         */
        public fun new(needle: List<UByte>): FinderRev = FinderBuilder.new().buildReverse(needle)
    }
}

/**
 * A builder for constructing non-default forward or reverse memmem finders.
 *
 * A builder is primarily useful for configuring a substring searcher.
 * Currently, the only configuration exposed is the ability to disable
 * heuristic prefilters used to speed up certain searches.
 */
public open class FinderBuilder internal constructor(
    internal var prefilter: Prefilter,
) {
    public open fun clone(): FinderBuilder = FinderBuilder(prefilter)

    /**
     * Build a forward finder using the given needle from the current
     * settings.
     */
    public open fun buildForward(needle: List<UByte>): Finder = this.buildForwardWithRanker(DefaultFrequencyRank(), needle)

    /**
     * Build an owned forward finder using the given needle from the current
     * settings.
     */
    public open fun buildForwardOwned(needle: List<UByte>): Finder = this.buildForwardWithRankerOwned(DefaultFrequencyRank(), needle)

    /**
     * Build a forward finder using the given needle and a custom heuristic
     * for determining the frequency of a given byte in the dataset. See
     * [HeuristicFrequencyRank] for more details.
     */
    public open fun buildForwardWithRanker(ranker: HeuristicFrequencyRank, needle: List<UByte>): Finder {
        val needle1 = needle.normalizeUByteList()
        return Finder(needle = CowBytes.new(needle1), searcher = Searcher.new(this.prefilter, ranker, needle1))
    }

    /**
     * Build an owned forward finder using the given needle and a custom
     * heuristic for determining the frequency of a given byte in the dataset.
     * See [HeuristicFrequencyRank] for more details.
     */
    public open fun buildForwardWithRankerOwned(ranker: HeuristicFrequencyRank, needle: List<UByte>): Finder {
        val needle1 = needle.normalizeUByteList()
        val searcher = Searcher.new(this.prefilter, ranker, needle1)
        return Finder(needle = CowBytes.newOwned(needle1), searcher = searcher)
    }

    /**
     * Build a reverse finder using the given needle from the current
     * settings.
     */
    public open fun buildReverse(needle: List<UByte>): FinderRev {
        val needle1 = needle.normalizeUByteList()
        return FinderRev(needle = CowBytes.new(needle1), searcher = SearcherRev.new(needle1))
    }

    /**
     * Build an owned reverse finder using the given needle from the current
     * settings.
     */
    public open fun buildReverseOwned(needle: List<UByte>): FinderRev {
        val needle1 = needle.normalizeUByteList()
        val searcher = SearcherRev.new(needle1)
        return FinderRev(needle = CowBytes.newOwned(needle1), searcher = searcher)
    }

    /**
     * Configure the prefilter setting for the finder.
     *
     * See the documentation for [Prefilter] for more discussion on why
     * you might want to configure this.
     */
    public open fun prefilter(prefilter: Prefilter): FinderBuilder {
        this.prefilter = prefilter
        return this
    }

    public companion object {
        /**
         * Create a new finder builder with default settings.
         */
        public fun default(): FinderBuilder = FinderBuilder(prefilter = Prefilter.default())

        /**
         * Create a new finder builder with default settings.
         */
        public fun new(): FinderBuilder = FinderBuilder.default()
    }
}
