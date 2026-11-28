// port-lint: source arch/all/rabinkarp.rs
package io.github.kotlinmania.memchr.arch.all.rabinkarp

import io.github.kotlinmania.memchr.ext.distance
import io.github.kotlinmania.memchr.normalizeUByteList
import io.github.kotlinmania.memchr.toSinglePtrRange
import io.github.kotlinmania.rustlang.core.mem.PrimitiveLayouts
import io.github.kotlinmania.rustlang.core.mem.TypeLayout
import io.github.kotlinmania.rustlang.core.num.rustWrappingAdd
import io.github.kotlinmania.rustlang.core.num.rustWrappingMul
import io.github.kotlinmania.rustlang.core.num.rustWrappingShl
import io.github.kotlinmania.rustlang.core.ptr.ConstPtr

// An implementation of the [Rabin-Karp substring search algorithm][rabinkarp].
//
// Rabin-Karp works by creating a hash of the needle provided and then computing
// a rolling hash for each needle sized window in the haystack. When the rolling
// hash matches the hash of the needle, a byte-wise comparison is done to check
// if a match exists. The worst case time complexity of Rabin-Karp is `O(m *
// n)`where`m ~ len(needle)`and`n ~ len(haystack)`. Its worst case space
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
public open class Finder(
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
    public open fun clone(): Finder = Finder(hash, hash2pow)

    /**
     * Return the first occurrence of the `needle` in the `haystack`
     * given. If no such occurrence exists, then `None` is returned.
     *
     * The `needle` provided must match the needle given to this finder at
     * construction time.
     *
     * The maximum value this can return is `haystack.len()`, which can only
     * occur when the needle and haystack both have length zero. Otherwise,
     * for non-empty haystacks, the maximum value is `haystack.len() - 1`.
     */
    public open fun find(haystack: List<UByte>, needle: List<UByte>): Int? {
        return run {
            val (hstart, hend) = haystack.toSinglePtrRange()
            val (nstart, nend) = needle.toSinglePtrRange()
            val found = (this.findRaw(hstart, hend, nstart, nend) ?: return null)
            found.distance(hstart)
        }
    }

    /**
     * Like `find`, but accepts and returns raw pointers.
     *
     * When a match is found, the pointer returned is guaranteed to be
     * `>= start` and `<= end`. The pointer returned is only ever equivalent
     * to `end` when both the needle and haystack are empty. (That is, the
     * empty string matches the empty string.)
     *
     * This routine is useful if you're already using raw pointers and would
     * like to avoid converting back to a slice before executing a search.
     *
     * # Safety
     *
     * Note that `start` and `end` below refer to both pairs of pointers given
     * to this routine. That is, the conditions apply to both `hstart`/`hend`
     * and `nstart`/`nend`.
     *
     * * Both `start` and `end` must be valid for reads.
     * * Both `start` and `end` must point to an initialized value.
     * * Both `start` and `end` must point to the same allocated object and
     * must either be in bounds or at most one byte past the end of the
     * allocated object.
     * * Both `start` and `end` must be _derived from_ a pointer to the same
     * object.
     * * The distance between `start` and `end` must not overflow `Long`.
     * * The distance being in bounds must not rely on "wrapping around" the
     * address space.
     * * It must be the case that `start <= end`.
     */
    public open fun findRaw(hstart: ConstPtr, hend: ConstPtr, nstart: ConstPtr, nend: ConstPtr): ConstPtr? {
        val hlen = hend.distance(hstart)
        val nlen = nend.distance(nstart)
        if (nlen > hlen) {
            return null
        }
        var cur = hstart
        val end = ConstPtr((hend).rawAddress - ((nlen).toLong() * (PrimitiveLayouts.U8).strideBytes))
        val hash = Hash.forward(cur, ConstPtr((cur).rawAddress + ((nlen).toLong() * (PrimitiveLayouts.U8).strideBytes)))
        while (true) {
            if (this.hash == hash && isEqualRaw(cur, nstart, nlen)) {
                return cur
            }
            if (((cur).rawAddress.toULong() >= (end).rawAddress.toULong())) {
                return null
            }
            hash.roll(this, (PrimitiveLayouts.U8).readNative((cur).rawAddress), (PrimitiveLayouts.U8).readNative((ConstPtr((cur).rawAddress + ((nlen).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress))
            cur = ConstPtr((cur).rawAddress + ((1).toLong() * (PrimitiveLayouts.U8).strideBytes))
        }
    }

    public companion object {
        public fun typeLayout(): TypeLayout<Finder> =
            object : TypeLayout<Finder> {
                override val alignBytes: Long = 4L
                override val sizeBytes: Long = 8L
                override fun readNative(addr: Long): Finder =
                    Finder(
                        (Hash.typeLayout()).readNative(addr),
                        (PrimitiveLayouts.U32).readNative(addr + 4L),
                    )
                override fun writeNative(addr: Long, value: Finder) {
                    (Hash.typeLayout()).writeNative(addr, value.hash)
                    (PrimitiveLayouts.U32).writeNative(addr + 4L, value.hash2pow)
                }
                override fun readBytes(buf: ByteArray, offset: Int): Finder =
                    Finder(
                        (Hash.typeLayout()).readBytes(buf, offset),
                        (PrimitiveLayouts.U32).readBytes(buf, offset + 4),
                    )
                override fun writeBytes(buf: ByteArray, offset: Int, value: Finder) {
                    (Hash.typeLayout()).writeBytes(buf, offset, value.hash)
                    (PrimitiveLayouts.U32).writeBytes(buf, offset + 4, value.hash2pow)
                }
            }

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
            val firstByte1 =
                when (val matchVal = n.firstOrNull()) {
                    null -> {
                        return s
                    }
                    else -> {
                        val firstByte = matchVal
                        firstByte
                    }
                }
            s.hash.add(firstByte1)
            for (b in n.drop(1)) {
                s.hash.add(b)
                s.hash2pow = rustWrappingShl(s.hash2pow, 1u)
            }
            return s
        }
    }
}

/**
 * A reverse substring searcher using the Rabin-Karp algorithm.
 */
public open class FinderRev(
    public var value: Finder,
) {
    public var field0: Finder
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): FinderRev = FinderRev(value)

    /**
     * Return the last occurrence of the `needle` in the `haystack`
     * given. If no such occurrence exists, then `None` is returned.
     *
     * The `needle` provided must match the needle given to this finder at
     * construction time.
     *
     * The maximum value this can return is `haystack.len()`, which can only
     * occur when the needle and haystack both have length zero. Otherwise,
     * for non-empty haystacks, the maximum value is `haystack.len() - 1`.
     */
    public open fun rfind(haystack: List<UByte>, needle: List<UByte>): Int? {
        return run {
            val (hstart, hend) = haystack.toSinglePtrRange()
            val (nstart, nend) = needle.toSinglePtrRange()
            val found = (this.rfindRaw(hstart, hend, nstart, nend) ?: return null)
            found.distance(hstart)
        }
    }

    /**
     * Like `rfind`, but accepts and returns raw pointers.
     *
     * When a match is found, the pointer returned is guaranteed to be
     * `>= start` and `<= end`. The pointer returned is only ever equivalent
     * to `end` when both the needle and haystack are empty. (That is, the
     * empty string matches the empty string.)
     *
     * This routine is useful if you're already using raw pointers and would
     * like to avoid converting back to a slice before executing a search.
     *
     * # Safety
     *
     * Note that `start` and `end` below refer to both pairs of pointers given
     * to this routine. That is, the conditions apply to both `hstart`/`hend`
     * and `nstart`/`nend`.
     *
     * * Both `start` and `end` must be valid for reads.
     * * Both `start` and `end` must point to an initialized value.
     * * Both `start` and `end` must point to the same allocated object and
     * must either be in bounds or at most one byte past the end of the
     * allocated object.
     * * Both `start` and `end` must be _derived from_ a pointer to the same
     * object.
     * * The distance between `start` and `end` must not overflow `Long`.
     * * The distance being in bounds must not rely on "wrapping around" the
     * address space.
     * * It must be the case that `start <= end`.
     */
    public open fun rfindRaw(hstart: ConstPtr, hend: ConstPtr, nstart: ConstPtr, nend: ConstPtr): ConstPtr? {
        val hlen = hend.distance(hstart)
        val nlen = nend.distance(nstart)
        if (nlen > hlen) {
            return null
        }
        var cur = ConstPtr((hend).rawAddress - ((nlen).toLong() * (PrimitiveLayouts.U8).strideBytes))
        val start = hstart
        val hash = Hash.reverse(cur, ConstPtr((cur).rawAddress + ((nlen).toLong() * (PrimitiveLayouts.U8).strideBytes)))
        while (true) {
            if (this.value.hash == hash && isEqualRaw(cur, nstart, nlen)) {
                return cur
            }
            if (((cur).rawAddress.toULong() <= (start).rawAddress.toULong())) {
                return null
            }
            cur = ConstPtr((cur).rawAddress - ((1).toLong() * (PrimitiveLayouts.U8).strideBytes))
            hash.roll(this.value, (PrimitiveLayouts.U8).readNative((ConstPtr((cur).rawAddress + ((nlen).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress), (PrimitiveLayouts.U8).readNative((cur).rawAddress))
        }
    }

    public companion object {
        public fun typeLayout(): TypeLayout<FinderRev> =
            object : TypeLayout<FinderRev> {
                override val alignBytes: Long = 4L
                override val sizeBytes: Long = 8L
                override fun readNative(addr: Long): FinderRev =
                    FinderRev(
                        (Finder.typeLayout()).readNative(addr),
                    )
                override fun writeNative(addr: Long, value: FinderRev) {
                    (Finder.typeLayout()).writeNative(addr, value.value)
                }
                override fun readBytes(buf: ByteArray, offset: Int): FinderRev =
                    FinderRev(
                        (Finder.typeLayout()).readBytes(buf, offset),
                    )
                override fun writeBytes(buf: ByteArray, offset: Int, value: FinderRev) {
                    (Finder.typeLayout()).writeBytes(buf, offset, value.value)
                }
            }

        /**
         * Create a new Rabin-Karp reverse searcher for the given `needle`.
         */
        public fun new(needle: List<UByte>): FinderRev {
            val n = needle.normalizeUByteList()
            val s = FinderRev(Finder(hash = Hash.new(), hash2pow = 1u))
            val lastByte1 =
                when (val matchVal = n.lastOrNull()) {
                    null -> {
                        return s
                    }
                    else -> {
                        val lastByte = matchVal
                        lastByte
                    }
                }
            s.value.hash.add(lastByte1)
            for (b in n.asReversed().drop(1)) {
                s.value.hash.add(b)
                s.value.hash2pow = rustWrappingShl(s.value.hash2pow, 1u)
            }
            return s
        }
    }
}

/**
 * Whether RK is believed to be very fast for the given needle/haystack.
 */
public fun isFast(haystack: List<UByte>, needle: List<UByte>): Boolean = haystack.size < 16

/**
 * A Rabin-Karp hash. This might represent the hash of a needle, or the hash
 * of a rolling window in the haystack.
 */
public open class Hash(
    public var value: UInt,
) {
    public var field0: UInt
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): Hash = Hash(value)

    override fun equals(other: Any?): Boolean = other is Hash && this.value == other.value

    override fun hashCode(): Int = this.value.hashCode()

    /**
     * Add `new` and remove `old` from this hash. The given needle hash should
     * correspond to the hash computed for the needle being searched for.
     *
     * This is meant to be used when the rolling window of the haystack is
     * advanced.
     */
    public open fun roll(finder: Finder, old: UByte, new: UByte) {
        this.del(finder, old)
        this.add(new)
    }

    /**
     * Add a byte to this hash.
     */
    public open fun add(byte: UByte) {
        this.value = rustWrappingAdd(rustWrappingShl(this.value, 1u), byte.toUInt())
    }

    /**
     * Remove a byte from this hash. The given needle hash should correspond
     * to the hash computed for the needle being searched for.
     */
    public open fun del(finder: Finder, byte: UByte) {
        val factor = finder.hash2pow
        this.value = (this.value - rustWrappingMul(byte.toUInt(), factor))
    }

    public companion object {
        public fun typeLayout(): TypeLayout<Hash> =
            object : TypeLayout<Hash> {
                override val alignBytes: Long = 4L
                override val sizeBytes: Long = 4L
                override fun readNative(addr: Long): Hash =
                    Hash(
                        (PrimitiveLayouts.U32).readNative(addr),
                    )
                override fun writeNative(addr: Long, value: Hash) {
                    (PrimitiveLayouts.U32).writeNative(addr, value.value)
                }
                override fun readBytes(buf: ByteArray, offset: Int): Hash =
                    Hash(
                        (PrimitiveLayouts.U32).readBytes(buf, offset),
                    )
                override fun writeBytes(buf: ByteArray, offset: Int, value: Hash) {
                    (PrimitiveLayouts.U32).writeBytes(buf, offset, value.value)
                }
            }

        /**
         * Create a new hash that represents the empty string.
         */
        public fun new(): Hash = Hash(0u)

        /**
         * Create a new hash from the bytes given for use in forward searches.
         *
         * # Safety
         *
         * The given pointers must be valid to read from within their range.
         */
        public fun forward(start: ConstPtr, end: ConstPtr): Hash {
            var start1 = start
            val hash = Hash.new()
            while (((start1).rawAddress.toULong() < (end).rawAddress.toULong())) {
                hash.add((PrimitiveLayouts.U8).readNative((start1).rawAddress))
                start1 = ConstPtr((start1).rawAddress + ((1).toLong() * (PrimitiveLayouts.U8).strideBytes))
            }
            return hash
        }

        /**
         * Create a new hash from the bytes given for use in reverse searches.
         *
         * # Safety
         *
         * The given pointers must be valid to read from within their range.
         */
        public fun reverse(start: ConstPtr, end: ConstPtr): Hash {
            var end1 = end
            val hash = Hash.new()
            while (((start).rawAddress.toULong() < (end1).rawAddress.toULong())) {
                end1 = ConstPtr((end1).rawAddress - ((1).toLong() * (PrimitiveLayouts.U8).strideBytes))
                hash.add((PrimitiveLayouts.U8).readNative((end1).rawAddress))
            }
            return hash
        }
    }
}

/**
 * Returns true when `x[i] == y[i]` for all `0 <= i<n`.
 *
 * We forcefully don't inline this to hint at the compiler that it is unlikely
 * to be called. This causes the inner rabinkarp loop above to be a bit
 * tighter and leads to some performance improvement. See the
 * memmem/krate/prebuilt/sliceslice-words/words benchmark.
 *
 * # Safety
 *
 * Same as `arch.all.isEqualRaw`.
 */
public fun isEqualRaw(x: ConstPtr, y: ConstPtr, n: Int): Boolean =
    io.github.kotlinmania.memchr.arch.all
        .isEqualRaw(x, y, n)
