package io.github.kotlinmania.memchr.arch.all.packedpair

import io.github.kotlinmania.memchr.arch.all.normalizeUByteList
import io.github.kotlinmania.memchr.arch.all.packedpair.defaultrank.RANK
import io.github.kotlinmania.memchr.memchr.memchr

/**
 * An architecture independent "packed pair" finder.
 *
 * This finder picks two bytes that it believes have high predictive power for
 * indicating an overall match of a needle. At search time, it reports offsets
 * where the needle could match based on whether the pair of bytes it chose
 * match.
 *
 * This is architecture independent because it utilizes `memchr` to find the
 * occurrence of one of the bytes in the pair, and then checks whether the
 * second byte matches. If it does, in the case of [Finder.findPrefilter],
 * the location at which the needle could match is returned.
 *
 * It is generally preferred to use architecture specific routines for a
 * "packed pair" prefilter, but this can be a useful fallback when the
 * architecture independent routines are unavailable.
 */
public class Finder internal constructor(
    internal var pair: Pair,
    internal var byte1: UByte,
    internal var byte2: UByte,
) {
    internal fun clone(): Finder = Finder(pair = pair.clone(), byte1 = byte1, byte2 = byte2)

    /**
     * Run this finder on the given haystack as a prefilter.
     *
     * If a candidate match is found, then an offset where the needle *could*
     * begin in the haystack is returned.
     */
    public fun findPrefilter(haystack: List<UByte>): Int? {
        val h = haystack.normalizeUByteList()
        var i = 0
        val index1 = this.pair.index1().toInt()
        val index2 = this.pair.index2().toInt()
        while (true) {
            val foundRel = memchr(this.byte1, h.subList(i, h.size)) ?: return null
            i += foundRel
            val found = i
            i += 1
            // If we can't align our first byte match with the haystack, then a
            // match is impossible.
            if (found < index1) {
                continue
            }
            val aligned1 = found - index1
            // Now align the second byte match with the haystack. A mismatch
            // means that a match is impossible.
            val aligned2 =
                (aligned1.toLong() + index2.toLong())
                    .takeIf { it in 0L..Int.MAX_VALUE.toLong() }
                    ?.toInt()
                    ?: continue
            val b2 = h.getOrNull(aligned2)
            if (b2 == null || b2 != this.byte2) {
                continue
            }
            // We've done what we can. There might be a match here.
            return aligned1
        }
    }

    /**
     * Returns the pair of offsets (into the needle) used to check as a
     * predicate before confirming whether a needle exists at a particular
     * position.
     */
    public fun pair(): Pair = this.pair

    public companion object {
        /**
         * Create a new prefilter that reports possible locations where the given
         * needle matches.
         */
        public fun new(needle: List<UByte>): Finder? {
            val pair = Pair.new(needle) ?: return null
            return Finder.withPair(needle, pair)
        }

        /**
         * Create a new prefilter using the pair given.
         *
         * If the prefilter could not be constructed, then `null` is returned.
         *
         * This constructor permits callers to control precisely which pair of
         * bytes is used as a predicate.
         */
        public fun withPair(needle: List<UByte>, pair: Pair): Finder? {
            val n = needle.normalizeUByteList()
            val byte1 = n[pair.index1().toInt()]
            val byte2 = n[pair.index2().toInt()]
            return Finder(pair = pair, byte1 = byte1, byte2 = byte2)
        }
    }
}

/**
 * A pair of byte offsets into a needle to use as a predicate.
 *
 * This pair is used as a predicate to quickly filter out positions in a
 * haystack in which a needle cannot match. In some cases, this pair can even
 * be used in vector algorithms such that the vector algorithm only switches
 * over to scalar code once this pair has been found.
 *
 * A pair of offsets can be used in both substring search implementations and
 * in prefilters. The former will report matches of a needle in a haystack
 * where as the latter will only report possible matches of a needle.
 *
 * The offsets are limited each to a maximum of 255 to keep memory usage low.
 * Moreover, it's rarely advantageous to create a predicate using offsets
 * greater than 255 anyway.
 *
 * The only guarantee enforced on the pair of offsets is that they are not
 * equivalent. It is not necessarily the case that `index1 < index2` for
 * example. By convention, `index1` corresponds to the byte in the needle
 * that is believed to be most predictive. Note also that because of the
 * requirement that the indices be both valid for the needle used to build
 * the pair and not equal, it follows that a pair can only be constructed for
 * needles with length at least 2.
 */
public class Pair internal constructor(
    internal var index1: UByte,
    internal var index2: UByte,
) {
    internal fun clone(): Pair = Pair(index1 = index1, index2 = index2)

    /**
     * Returns the first offset of the pair.
     */
    public fun index1(): UByte = this.index1

    /**
     * Returns the second offset of the pair.
     */
    public fun index2(): UByte = this.index2

    public companion object {
        /**
         * Create a new pair of offsets from the given needle.
         *
         * If a pair could not be created (for example, if the needle is too
         * short), then `null` is returned.
         *
         * This chooses the pair in the needle that is believed to be as
         * predictive of an overall match of the needle as possible.
         */
        public fun new(needle: List<UByte>): Pair? = Pair.withRanker(needle, DefaultFrequencyRank())

        /**
         * Create a new pair of offsets from the given needle and ranker.
         *
         * This permits the caller to choose a background frequency distribution
         * with which bytes are selected. The idea is to select a pair of bytes
         * that is believed to strongly predict a match in the haystack. This
         * usually means selecting bytes that occur rarely in a haystack.
         *
         * If a pair could not be created (for example, if the needle is too
         * short), then `null` is returned.
         */
        public fun withRanker(needle: List<UByte>, ranker: HeuristicFrequencyRank): Pair? {
            val n = needle.normalizeUByteList()
            if (n.size <= 1) {
                return null
            }
            var rare1 = n[0]
            var index1 = 0
            var rare2 = n[1]
            var index2 = 1
            if (ranker.rank(rare2) < ranker.rank(rare1)) {
                val tRare = rare1
                rare1 = rare2
                rare2 = tRare
                val tIndex = index1
                index1 = index2
                index2 = tIndex
            }
            val limit = minOf(n.size, UByte.MAX_VALUE.toInt())
            for (i in 2 until limit) {
                val b = n[i]
                if (ranker.rank(b) < ranker.rank(rare1)) {
                    rare2 = rare1
                    index2 = index1
                    rare1 = b
                    index1 = i
                } else if (b != rare1 && ranker.rank(b) < ranker.rank(rare2)) {
                    rare2 = b
                    index2 = i
                }
            }
            check(index1 != index2)
            return Pair(index1 = index1.toUByte(), index2 = index2.toUByte())
        }

        /**
         * Create a new pair using the offsets given for the needle given.
         *
         * This bypasses any sort of heuristic process for choosing the offsets
         * and permits the caller to choose the offsets themselves.
         *
         * Indices are limited to valid `UByte` values so that a `Pair` uses less
         * memory. It is not possible to create a `Pair` with offsets bigger than
         * `UByte.MAX_VALUE`.
         *
         * If a pair could not be created (for example, if the needle is too
         * short), then `null` is returned.
         */
        public fun withIndices(needle: List<UByte>, index1: UByte, index2: UByte): Pair? {
            if (index1 == index2) {
                return null
            }
            if (index1.toInt() >= needle.size) {
                return null
            }
            if (index2.toInt() >= needle.size) {
                return null
            }
            return Pair(index1 = index1, index2 = index2)
        }
    }
}

/**
 * The default byte frequency heuristic that is good for most haystacks.
 */
internal class DefaultFrequencyRank : HeuristicFrequencyRank {
    override fun rank(byte: UByte): UByte = RANK[byte.toInt()]
}
