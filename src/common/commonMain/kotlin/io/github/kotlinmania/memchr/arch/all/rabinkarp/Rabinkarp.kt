// port-lint: source arch/all/rabinkarp.rs
package io.github.kotlinmania.memchr.arch.all.rabinkarp

import io.github.kotlinmania.memchr.arch.all.isEqual
import io.github.kotlinmania.memchr.arch.all.normalizeUByteList

// An implementation of the [Rabin-Karp substring search algorithm][rabinkarp].
//
// Rabin-Karp works by creating a hash of the needle provided and then computing
// a rolling hash for each needle sized window in the haystack. When the rolling
// hash matches the hash of the needle, a byte-wise comparison is done to check
// if a match exists. The worst case time complexity of Rabin-Karp is `O(m *
// n)` where `m ~ len(needle)` and `n ~ len(haystack)`. Its worst case space
// complexity is constant.
//
// The main utility of Rabin-Karp is that the searcher can be constructed very
// quickly with very little memory. This makes it especially useful when searching
// for small needles in small haystacks, as it might finish its search before a
// beefier algorithm (like Two-Way) even starts.
//
// [rabinkarp]: https://en.wikipedia.org/wiki/Rabin%E2%80%93KarpAlgorithm

/**
 * A forward substring searcher using the Rabin-Karp algorithm.
 *
 * Note that, as a lower level API, a `Finder` does not have access to the
 * needle it was constructed with. For this reason, executing a search
 * with a `Finder` requires passing both the needle and the haystack,
 * where the needle is exactly equivalent to the one given to the `Finder`
 * at construction time. This design was chosen so that callers can have
 * more precise control over where and how many times a needle is stored.
 * For example, in cases where Rabin-Karp is just one of several possible
 * substring search algorithms.
 */
public class Finder(
    /**
     * The actual hash.
     */
    public var hash: Hash,
    /**
     * The factor needed to multiply a byte by in order to subtract it from
     * the hash. It is defined to be 2^(n-1) (using wrapping exponentiation),
     * where n is the length of the needle. This is how we "remove" a byte
     * from the hash once the hash window rolls past it.
     */
    public var hash2pow: UInt,
) {
    internal fun clone(): Finder = Finder(hash = hash.clone(), hash2pow = hash2pow)

    /**
     * Return the first occurrence of the `needle` in the `haystack`
     * given. If no such occurrence exists, then `null` is returned.
     *
     * The `needle` provided must match the needle given to this finder at
     * construction time.
     *
     * The maximum value this can return is `haystack.size`, which can only
     * occur when the needle and haystack both have length zero. Otherwise,
     * for non-empty haystacks, the maximum value is `haystack.size - 1`.
     */
    public fun find(haystack: List<UByte>, needle: List<UByte>): Int? {
        val h = haystack.normalizeUByteList()
        val n = needle.normalizeUByteList()
        val hlen = h.size
        val nlen = n.size
        if (nlen > hlen) {
            return null
        }
        var cur = 0
        val end = hlen - nlen
        val curHash = Hash.forward(h, cur, cur + nlen)
        while (true) {
            if (this.hash == curHash && isEqual(h.subList(cur, cur + nlen), n)) {
                return cur
            }
            if (cur >= end) {
                return null
            }
            curHash.roll(this, h[cur], h[cur + nlen])
            cur += 1
        }
    }

    public companion object {
        /**
         * Create a new Rabin-Karp forward searcher for the given `needle`.
         *
         * The needle may be empty. The empty needle matches at every byte offset.
         *
         * Note that callers must pass the same needle to all search calls using
         * this `Finder`.
         */
        public fun new(needle: List<UByte>): Finder {
            val n = needle.normalizeUByteList()
            val s = Finder(hash = Hash.new(), hash2pow = 1u)
            val firstByte = n.firstOrNull() ?: return s
            s.hash.add(firstByte)
            for (i in 1 until n.size) {
                s.hash.add(n[i])
                s.hash2pow = s.hash2pow shl 1
            }
            return s
        }
    }
}

/**
 * A reverse substring searcher using the Rabin-Karp algorithm.
 */
public class FinderRev(
    public var value: Finder,
) {
    internal fun clone(): FinderRev = FinderRev(value = value.clone())

    /**
     * Return the last occurrence of the `needle` in the `haystack`
     * given. If no such occurrence exists, then `null` is returned.
     *
     * The `needle` provided must match the needle given to this finder at
     * construction time.
     *
     * The maximum value this can return is `haystack.size`, which can only
     * occur when the needle and haystack both have length zero. Otherwise,
     * for non-empty haystacks, the maximum value is `haystack.size - 1`.
     */
    public fun rfind(haystack: List<UByte>, needle: List<UByte>): Int? {
        val h = haystack.normalizeUByteList()
        val n = needle.normalizeUByteList()
        val hlen = h.size
        val nlen = n.size
        if (nlen > hlen) {
            return null
        }
        var cur = hlen - nlen
        val curHash = Hash.reverse(h, cur, cur + nlen)
        while (true) {
            if (this.value.hash == curHash && isEqual(h.subList(cur, cur + nlen), n)) {
                return cur
            }
            if (cur <= 0) {
                return null
            }
            cur -= 1
            curHash.roll(this.value, h[cur + nlen], h[cur])
        }
    }

    public companion object {
        /**
         * Create a new Rabin-Karp reverse searcher for the given `needle`.
         */
        public fun new(needle: List<UByte>): FinderRev {
            val n = needle.normalizeUByteList()
            val s = FinderRev(Finder(hash = Hash.new(), hash2pow = 1u))
            val lastByte = n.lastOrNull() ?: return s
            s.value.hash.add(lastByte)
            for (i in n.size - 2 downTo 0) {
                s.value.hash.add(n[i])
                s.value.hash2pow = s.value.hash2pow shl 1
            }
            return s
        }
    }
}

/**
 * Whether RK is believed to be very fast for the given needle/haystack.
 */
internal fun isFast(haystack: List<UByte>, needle: List<UByte>): Boolean =
    haystack.size < 16 && needle.isNotEmpty() || haystack.size < 16

/**
 * A Rabin-Karp hash. This might represent the hash of a needle, or the hash
 * of a rolling window in the haystack.
 */
public data class Hash(
    public var value: UInt,
) {
    internal fun clone(): Hash = Hash(value)

    /**
     * Add `newByte` and remove `oldByte` from this hash. The given needle hash should
     * correspond to the hash computed for the needle being searched for.
     *
     * This is meant to be used when the rolling window of the haystack is
     * advanced.
     */
    public fun roll(finder: Finder, old: UByte, new: UByte) {
        this.del(finder, old)
        this.add(new)
    }

    /**
     * Add a byte to this hash.
     */
    public fun add(byte: UByte) {
        this.value = (this.value shl 1) + byte.toUInt()
    }

    /**
     * Remove a byte from this hash. The given needle hash should correspond
     * to the hash computed for the needle being searched for.
     */
    public fun del(finder: Finder, byte: UByte) {
        this.value = this.value - (byte.toUInt() * finder.hash2pow)
    }

    public companion object {
        /**
         * Create a new hash that represents the empty string.
         */
        public fun new(): Hash = Hash(0u)

        /**
         * Create a new hash from the bytes given for use in forward searches.
         */
        public fun forward(bytes: List<UByte>, start: Int, end: Int): Hash {
            val bs = bytes.normalizeUByteList()
            val hash = Hash.new()
            var i = start
            while (i < end) {
                hash.add(bs[i])
                i += 1
            }
            return hash
        }

        /**
         * Create a new hash from the bytes given for use in reverse searches.
         */
        public fun reverse(bytes: List<UByte>, start: Int, end: Int): Hash {
            val bs = bytes.normalizeUByteList()
            val hash = Hash.new()
            var i = end
            while (start < i) {
                i -= 1
                hash.add(bs[i])
            }
            return hash
        }
    }
}
