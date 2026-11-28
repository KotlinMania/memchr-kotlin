// port-lint: source arch/all/shiftor.rs
@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.kotlinmania.memchr.arch.all.shiftor

import io.github.kotlinmania.memchr.normalizeUByteList

// An implementation of the [Shift-Or substring search algorithm][shiftor].
//
// [shiftor]: https://en.wikipedia.org/wiki/BitapAlgorithm

/**
 * The type of our mask.
 *
 * While we don't expose anyway to configure this in the public API, if one
 * really needs less memory usage or support for longer needles, then it is
 * suggested to copy the code from this module and modify it to fit your
 * needs. The code below is written to be correct regardless of whether Mask
 * is a u8, u16, u32, u64 or u128.
 */
public typealias Mask = UShort

/**
 * A forward substring searcher using the Shift-Or algorithm.
 */
public open class Finder internal constructor(
    internal var masks: UShortArray,
    internal var needleLen: Int,
) {
    /**
     * Return the first occurrence of the needle given to `Finder.new` in
     * the `haystack` given. If no such occurrence exists, then `None` is
     * returned.
     *
     * Unlike most other substring search implementations in this crate, this
     * finder does not require passing the needle at search time. A match can
     * be determined without the needle at all since the required information
     * is already encoded into this finder at construction time.
     *
     * The maximum value this can return is `haystack.len()`, which can only
     * occur when the needle and haystack both have length zero. Otherwise,
     * for non-empty haystacks, the maximum value is `haystack.len() - 1`.
     */
    public open fun find(haystack: List<UByte>): Int? {
        val h = haystack.normalizeUByteList()
        if (this.needleLen == 0) {
            return 0
        }
        var result: UShort = (1u.toUShort()).inv()
        for ((i, byte) in h.withIndex()) {
            result = result or this.masks[byte.toInt()]
            result = (result.toInt() shl 1).toUShort()
            if ((result.toInt() and (1 shl this.needleLen)) == 0) {
                return i + 1 - this.needleLen
            }
        }
        return null
    }

    public companion object {
        public val MAX_NEEDLE_LEN: Int = UShort.SIZE_BITS - 1

        /**
         * Create a new Shift-Or forward searcher for the given `needle`.
         *
         * The needle may be empty. The empty needle matches at every byte offset.
         */
        public fun new(needle: List<UByte>): Finder? {
            val n = needle.normalizeUByteList()
            val needleLen = n.size
            if (needleLen > Finder.MAX_NEEDLE_LEN) {
                // A match is found when bit 7 is set in `result` in the search
                // routine below. So our needle can't be bigger than 7. We could
                // permit bigger needles by using u16, u32 or u64 for our mask
                // entries. But this is all we need for this example.
                return null
            }
            val allOnes = (0u.toUShort()).inv()
            val searcher = Finder(masks = UShortArray(256) { allOnes }, needleLen = needleLen)
            for ((i, byte) in n.withIndex()) {
                val maskIdx = byte.toInt()
                searcher.masks[maskIdx] = searcher.masks[maskIdx] and ((1u shl i).toUShort()).inv()
            }
            return searcher
        }
    }
}
