// port-lint: source arch/all/shiftor.rs
package io.github.kotlinmania.memchr.arch.all.shiftor

import io.github.kotlinmania.memchr.arch.all.normalizeUByteList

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
 * is a UByte, UShort, UInt or ULong.
 */
public typealias Mask = UShort

/**
 * A forward substring searcher using the Shift-Or algorithm.
 */
public class Finder(
    public var masks: MutableList<Mask>,
    public var needleLen: Int,
) {
    /**
     * Return the first occurrence of the needle given to `Finder.new` in
     * the `haystack` given. If no such occurrence exists, then `null` is
     * returned.
     *
     * Unlike most other substring search implementations in this crate, this
     * finder does not require passing the needle at search time. A match can
     * be determined without the needle at all since the required information
     * is already encoded into this finder at construction time.
     *
     * The maximum value this can return is `haystack.size`, which can only
     * occur when the needle and haystack both have length zero. Otherwise,
     * for non-empty haystacks, the maximum value is `haystack.size - 1`.
     */
    public fun find(haystack: List<UByte>): Int? {
        if (this.needleLen == 0) {
            return 0
        }
        val h = haystack.normalizeUByteList()
        var result: UShort = 1u.toUShort().inv()
        val matchBit: UInt = 1u shl this.needleLen
        for (i in h.indices) {
            val byte = h[i]
            result = result or this.masks[byte.toInt()]
            result = (result.toUInt() shl 1).toUShort()
            if ((result.toUInt() and matchBit) == 0u) {
                return i + 1 - this.needleLen
            }
        }
        return null
    }

    public companion object {
        public val MAX_NEEDLE_LEN: Int = Mask.SIZE_BITS - 1

        /**
         * Create a new Shift-Or forward searcher for the given `needle`.
         *
         * The needle may be empty. The empty needle matches at every byte offset.
         */
        public fun new(needle: List<UByte>): Finder? {
            val n = needle.normalizeUByteList()
            val needleLen = n.size
            if (needleLen > Finder.MAX_NEEDLE_LEN) {
                return null
            }
            val initialMask = 0u.toUShort().inv()
            val searcher = Finder(masks = MutableList(256) { initialMask }, needleLen = needleLen)
            for (i in n.indices) {
                val idx = n[i].toInt()
                searcher.masks[idx] = searcher.masks[idx] and (1u shl i).toUShort().inv()
            }
            return searcher
        }
    }
}
