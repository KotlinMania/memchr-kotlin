// port-lint: source arch/generic/packedpair.rs
package io.github.kotlinmania.memchr.arch.generic.packedpair

import io.github.kotlinmania.memchr.arch.all.isEqualRaw
import io.github.kotlinmania.memchr.arch.all.packedpair.Pair
import io.github.kotlinmania.memchr.ext.distance
import io.github.kotlinmania.memchr.toSinglePtrRange
import io.github.kotlinmania.memchr.vector.MoveMask
import io.github.kotlinmania.memchr.vector.Vector
import io.github.kotlinmania.memchr.vector.VectorSpec
import io.github.kotlinmania.rustlang.core.mem.PrimitiveLayouts
import io.github.kotlinmania.rustlang.core.ptr.ConstPtr
import io.github.kotlinmania.rustlang.core.slice.asPtr
import kotlin.math.max

// Generic crate-internal routines for the "packed pair" SIMD algorithm.
//
// The "packed pair" algorithm is based on the [generic SIMD] algorithm. The main
// difference is that it (by default) uses a background distribution of byte
// frequencies to heuristically select the pair of bytes to search for.
//
// [generic SIMD]: http://0x80.pl/articles/simd-strfind.html#first-and-last

/**
 * A generic architecture dependent "packed pair" finder.
 *
 * This finder picks two bytes that it believes have high predictive power
 * for indicating an overall match of a needle. Depending on whether
 * `Finder.find` or `Finder.findPrefilter` is used, it reports offsets
 * where the needle matches or could match. In the prefilter case, candidates
 * are reported whenever the [Pair] of bytes given matches.
 *
 * This is architecture dependent because it uses specific vector operations
 * to look for occurrences of the pair of bytes.
 *
 * This type is not meant to be exported and is instead meant to be used as
 * the implementation for architecture specific facades. Why? Because it's a
 * bit of a quirky API that requires `inline(always)` annotations. And pretty
 * much everything has safety obligations due (at least) to the caller needing
 * to inline calls into routines marked with
 * `@targetFeature(enable = "...")`.
 */
internal open class Finder<V : Vector<V, M>, M : MoveMask<M>>(
    public var pair: Pair,
    public var v1: V,
    public var v2: V,
    public var minHaystackLen: Int,
) {
    public open fun clone(): Finder<V, M> = Finder(pair, v1, v2, minHaystackLen)

    /**
     * Searches the given haystack for the given needle. The needle given
     * should be the same as the needle that this finder was initialized
     * with.
     *
     * # Panics
     *
     * When `haystack.len()` is less than [Finder.minHaystackLen].
     *
     * # Safety
     *
     * Since this is meant to be used with vector functions, callers need to
     * specialize this inside of a function with a `targetFeature` attribute.
     * Therefore, callers must ensure that whatever target feature is being
     * used supports the vector functions that this function is specialized
     * for. (For the specific vector functions used, see the Vector trait
     * implementations.)
     */
    public open fun find(vector: VectorSpec<V, M>, haystack: List<UByte>, needle: List<UByte>): Int? {
        check(haystack.size >= this.minHaystackLen) { "haystack too small, should be at least ${this.minHaystackLen} but got ${haystack.size}" }
        val all = vector.maskAllZerosExceptLeastSignificant(0)
        val (start, end) = haystack.toSinglePtrRange()
        val maxPtr = ConstPtr((end).rawAddress - ((this.minHaystackLen).toLong() * (PrimitiveLayouts.U8).strideBytes))
        var cur = start
        // N.B. I did experiment with unrolling the loop to deal with size(V)
        // bytes at a time and 2*size(V) bytes at a time. The double unroll
        // was marginally faster while the quadruple unroll was unambiguously
        // slower. In the end, I decided the complexity from unrolling wasn't
        // worth it. I used the memmem/krate/prebuilt/huge-en/ benchmarks to
        // compare.
        while (((cur).rawAddress.toULong() <= (maxPtr).rawAddress.toULong())) {
            when (val matchVal = this.findInChunk(vector, needle, cur, end, all)) {
                null -> {}
                else -> {
                    val chunki = matchVal
                    return matched(start, cur, chunki)
                }
            }
            cur = ConstPtr((cur).rawAddress + ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))
        }
        if (((cur).rawAddress.toULong() < (end).rawAddress.toULong())) {
            val remaining = end.distance(cur)
            check(remaining < this.minHaystackLen) { "remaining bytes should be smaller than the minimum haystack length of ${this.minHaystackLen}, but there are $remaining bytes remaining" }
            if (remaining < needle.size) {
                return null
            }
            check(((maxPtr).rawAddress.toULong() < (cur).rawAddress.toULong())) { "after main loop, cur should have exceeded max" }
            val overlap = cur.distance(maxPtr)
            check(overlap > 0) { "overlap ($overlap) must always be non-zero" }
            check(overlap < vector.bytes) { "overlap ($overlap) cannot possibly be >= than a vector (${vector.bytes})" }
            // The mask has all of its bits set except for the first N least
            // significant bits, where N=overlap. This way, any matches that
            // occur in findInChunk within the overlap are automatically
            // ignored.
            val mask = vector.maskAllZerosExceptLeastSignificant(overlap)
            cur = maxPtr
            val m = this.findInChunk(vector, needle, cur, end, mask)
            if (m != null) {
                val chunki1 = m
                return matched(start, cur, chunki1)
            }
        }
        return null
    }

    /**
     * Searches the given haystack for offsets that represent candidate
     * matches of the `needle` given to this finder's constructor. The offsets
     * returned, if they are a match, correspond to the starting offset of
     * `needle` in the given `haystack`.
     *
     * # Panics
     *
     * When `haystack.len()` is less than [Finder.minHaystackLen].
     *
     * # Safety
     *
     * Since this is meant to be used with vector functions, callers need to
     * specialize this inside of a function with a `targetFeature` attribute.
     * Therefore, callers must ensure that whatever target feature is being
     * used supports the vector functions that this function is specialized
     * for. (For the specific vector functions used, see the Vector trait
     * implementations.)
     */
    public open fun findPrefilter(vector: VectorSpec<V, M>, haystack: List<UByte>): Int? {
        check(haystack.size >= this.minHaystackLen) { "haystack too small, should be at least ${this.minHaystackLen} but got ${haystack.size}" }
        val (start, end) = haystack.toSinglePtrRange()
        val maxPtr = ConstPtr((end).rawAddress - ((this.minHaystackLen).toLong() * (PrimitiveLayouts.U8).strideBytes))
        var cur = start
        // N.B. I did experiment with unrolling the loop to deal with size(V)
        // bytes at a time and 2*size(V) bytes at a time. The double unroll
        // was marginally faster while the quadruple unroll was unambiguously
        // slower. In the end, I decided the complexity from unrolling wasn't
        // worth it. I used the memmem/krate/prebuilt/huge-en/ benchmarks to
        // compare.
        while (((cur).rawAddress.toULong() <= (maxPtr).rawAddress.toULong())) {
            when (val matchVal = this.findPrefilterInChunk(vector, cur)) {
                null -> {}
                else -> {
                    val chunki = matchVal
                    return matched(start, cur, chunki)
                }
            }
            cur = ConstPtr((cur).rawAddress + ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))
        }
        if (((cur).rawAddress.toULong() < (end).rawAddress.toULong())) {
            // This routine immediately quits if a candidate match is found.
            // That means that if we're here, no candidate matches have been
            // found at or before `ptr`. Thus, we don't need to mask anything
            // out even though we might technically search part of the haystack
            // that we've already searched (because we know it can't match).
            cur = maxPtr
            when (val matchVal1 = this.findPrefilterInChunk(vector, cur)) {
                null -> {}
                else -> {
                    val chunki1 = matchVal1
                    return matched(start, cur, chunki1)
                }
            }
        }
        return null
    }

    /**
     * Search for an occurrence of our byte pair from the needle in the chunk
     * pointed to by cur, with the end of the haystack pointed to by end.
     * When an occurrence is found, memcmp is run to check if a match occurs
     * at the corresponding position.
     *
     * `mask` should have bits set corresponding the positions in the chunk
     * in which matches are considered. This is only used for the last vector
     * load where the beginning of the vector might have overlapped with the
     * last load in the main loop. The mask lets us avoid visiting positions
     * that have already been discarded as matches.
     *
     * # Safety
     *
     * It must be safe to do an unaligned read of size(V) bytes starting at
     * both (cur + self.index1) and (cur + self.index2). It must also be safe
     * to do unaligned loads on cur up to (end - needle.len()).
     */
    public open fun findInChunk(vector: VectorSpec<V, M>, needle: List<UByte>, cur: ConstPtr, end: ConstPtr, mask: M): Int? {
        val index1 = this.pair.index1().toInt()
        val index2 = this.pair.index2().toInt()
        val chunk1 = vector.loadUnaligned(ConstPtr((cur).rawAddress + ((index1).toLong() * (PrimitiveLayouts.U8).strideBytes)))
        val chunk2 = vector.loadUnaligned(ConstPtr((cur).rawAddress + ((index2).toLong() * (PrimitiveLayouts.U8).strideBytes)))
        val eq1 = chunk1.cmpeq(this.v1)
        val eq2 = chunk2.cmpeq(this.v2)
        var offsets = eq1.and(eq2).movemask().and(mask)
        while (offsets.hasNonZero()) {
            val offset = offsets.firstOffset()
            val cur1 = ConstPtr((cur).rawAddress + ((offset).toLong() * (PrimitiveLayouts.U8).strideBytes))
            if (((ConstPtr((end).rawAddress - ((needle.size).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong() < (cur1).rawAddress.toULong())) {
                return null
            }
            if (isEqualRaw(needle.asPtr(), cur1, needle.size)) {
                return offset
            }
            offsets = offsets.clearLeastSignificantBit()
        }
        return null
    }

    /**
     * Search for an occurrence of our byte pair from the needle in the chunk
     * pointed to by cur, with the end of the haystack pointed to by end.
     * When an occurrence is found, memcmp is run to check if a match occurs
     * at the corresponding position.
     *
     * # Safety
     *
     * It must be safe to do an unaligned read of size(V) bytes starting at
     * both (cur + self.index1) and (cur + self.index2). It must also be safe
     * to do unaligned reads on cur up to (end - needle.len()).
     */
    public open fun findPrefilterInChunk(vector: VectorSpec<V, M>, cur: ConstPtr): Int? {
        val index1 = this.pair.index1().toInt()
        val index2 = this.pair.index2().toInt()
        val chunk1 = vector.loadUnaligned(ConstPtr((cur).rawAddress + ((index1).toLong() * (PrimitiveLayouts.U8).strideBytes)))
        val chunk2 = vector.loadUnaligned(ConstPtr((cur).rawAddress + ((index2).toLong() * (PrimitiveLayouts.U8).strideBytes)))
        val eq1 = chunk1.cmpeq(this.v1)
        val eq2 = chunk2.cmpeq(this.v2)
        val offsets = eq1.and(eq2).movemask()
        if (!offsets.hasNonZero()) {
            return null
        }
        return offsets.firstOffset()
    }

    /**
     * Returns the pair of offsets (into the needle) used to check as a
     * predicate before confirming whether a needle exists at a particular
     * position.
     */
    public open fun pair(): Pair = this.pair

    /**
     * Returns the minimum haystack length that this `Finder` can search.
     *
     * Providing a haystack to this `Finder` shorter than this length is
     * guaranteed to result in a panic.
     */
    public open fun minHaystackLen(): Int = this.minHaystackLen

    public companion object {
        /**
         * Create a new pair searcher. The searcher returned can either report
         * exact matches of `needle` or act as a prefilter and report candidate
         * positions of `needle`.
         *
         * # Safety
         *
         * Callers must ensure that whatever vector type this routine is called
         * with is supported by the current environment.
         *
         * Callers must also ensure that `needle.len() >= 2`.
         */
        public fun <V : Vector<V, M>, M : MoveMask<M>> new(vector: VectorSpec<V, M>, needle: List<UByte>, pair: Pair): Finder<V, M> {
            val maxIndex = max(pair.index1().toInt(), pair.index2().toInt())
            val minHaystackLen = max(needle.size, maxIndex + vector.bytes)
            val v1 = vector.splat(needle[pair.index1().toInt()])
            val v2 = vector.splat(needle[pair.index2().toInt()])
            return Finder(pair = pair, v1 = v1, v2 = v2, minHaystackLen = minHaystackLen)
        }
    }
}

/**
 * Accepts a chunk-relative offset and returns a haystack relative offset.
 *
 * This used to be marked `@cold` and `@inline(never)`, but I couldn't
 * observe a consistent measureable difference between that and just inlining
 * it. So we go with inlining it.
 *
 * # Safety
 *
 * Same at `ptr.offsetFrom` in addition to `cur >= start`.
 */
internal fun matched(start: ConstPtr, cur: ConstPtr, chunki: Int): Int = cur.distance(start) + chunki
