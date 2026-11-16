// port-lint: source arch/all/memchr.rs
package io.github.kotlinmania.memchr.arch.all.memchr

import io.github.kotlinmania.memchr.arch.all.normalizeUByteList

// Provides architecture independent implementations of `memchr` and friends.
//
// The main types in this module are [One], [Two] and [Three]. They are for
// searching for one, two or three distinct bytes, respectively, in a haystack.
// Each type also has corresponding double ended iterators. These searchers
// treat a 64-bit word (`ULong`) as a vector of 8-bit lanes (SWAR) for fast
// scanning in pure Kotlin Multiplatform without raw pointers.
//
// The `One` searcher also provides a [One.count] routine for counting the
// number of times a single byte occurs in a haystack.

/**
 * The number of bytes in a single 64-bit SWAR word.
 */
internal const val USIZE_BYTES: Int = 8

/**
 * Double-ended slice cursor holding half-open bounds `[start, end)` inside `haystack`.
 */
internal class SliceIter(
    haystack: List<UByte>,
    private var start: Int = 0,
    end: Int = -1,
) {
    private val haystack: List<UByte> = haystack.normalizeUByteList()
    private var end: Int = if (end < 0) this.haystack.size else end
    fun next(findRange: (List<UByte>, Int, Int) -> Int?): Int? {
        val found = findRange(this.haystack, this.start, this.end) ?: return null
        this.start = found + 1
        return found
    }

    fun nextBack(rfindRange: (List<UByte>, Int, Int) -> Int?): Int? {
        val found = rfindRange(this.haystack, this.start, this.end) ?: return null
        this.end = found
        return found
    }

    fun count(countRange: (List<UByte>, Int, Int) -> Int): Int =
        countRange(this.haystack, this.start, this.end)

    fun remaining(): Int = (this.end - this.start).coerceAtLeast(0)
}

internal fun fwdByteByByte(
    haystack: List<UByte>,
    start: Int,
    end: Int,
    confirm: (UByte) -> Boolean,
): Int? {
    var i = start
    while (i < end) {
        if (confirm(haystack[i])) {
            return i
        }
        i += 1
    }
    return null
}

internal fun revByteByByte(
    haystack: List<UByte>,
    start: Int,
    end: Int,
    confirm: (UByte) -> Boolean,
): Int? {
    var i = end
    while (i > start) {
        i -= 1
        if (confirm(haystack[i])) {
            return i
        }
    }
    return null
}

internal fun readU64(haystack: List<UByte>, offset: Int): ULong =
    haystack[offset].toULong() or
        (haystack[offset + 1].toULong() shl 8) or
        (haystack[offset + 2].toULong() shl 16) or
        (haystack[offset + 3].toULong() shl 24) or
        (haystack[offset + 4].toULong() shl 32) or
        (haystack[offset + 5].toULong() shl 40) or
        (haystack[offset + 6].toULong() shl 48) or
        (haystack[offset + 7].toULong() shl 56)

/**
 * Finds all occurrences of a single byte in a haystack.
 */
public class One(
    public var s1: UByte,
    public var v1: ULong,
) {
    /**
     * Return the first occurrence of the needle in the given haystack. If no
     * such occurrence exists, then `null` is returned.
     *
     * The occurrence is reported as an offset into `haystack`. Its maximum
     * value for a non-empty haystack is `haystack.size - 1`.
     */
    public fun find(haystack: List<UByte>): Int? {
        val h = haystack.normalizeUByteList()
        return findRange(h, 0, h.size)
    }

    internal fun findRange(haystack: List<UByte>, start: Int, end: Int): Int? {
        if (start >= end) {
            return null
        }
        val confirm = { b: UByte -> this.confirm(b) }
        val len = end - start
        if (len < USIZE_BYTES) {
            return fwdByteByByte(haystack, start, end, confirm)
        }
        var cur = start
        while (cur <= end - LOOP_BYTES) {
            val a = readU64(haystack, cur)
            val b = readU64(haystack, cur + USIZE_BYTES)
            if (this.hasNeedle(a) || this.hasNeedle(b)) {
                break
            }
            cur += LOOP_BYTES
        }
        while (cur <= end - USIZE_BYTES) {
            val chunk = readU64(haystack, cur)
            if (this.hasNeedle(chunk)) {
                break
            }
            cur += USIZE_BYTES
        }
        return fwdByteByByte(haystack, cur, end, confirm)
    }

    /**
     * Return the last occurrence of the needle in the given haystack. If no
     * such occurrence exists, then `null` is returned.
     *
     * The occurrence is reported as an offset into `haystack`. Its maximum
     * value for a non-empty haystack is `haystack.size - 1`.
     */
    public fun rfind(haystack: List<UByte>): Int? {
        val h = haystack.normalizeUByteList()
        return rfindRange(h, 0, h.size)
    }

    internal fun rfindRange(haystack: List<UByte>, start: Int, end: Int): Int? {
        if (start >= end) {
            return null
        }
        val confirm = { b: UByte -> this.confirm(b) }
        val len = end - start
        if (len < USIZE_BYTES) {
            return revByteByByte(haystack, start, end, confirm)
        }
        var cur = end
        while (cur >= start + LOOP_BYTES) {
            val a = readU64(haystack, cur - (2 * USIZE_BYTES))
            val b = readU64(haystack, cur - USIZE_BYTES)
            if (this.hasNeedle(a) || this.hasNeedle(b)) {
                break
            }
            cur -= LOOP_BYTES
        }
        while (cur >= start + USIZE_BYTES) {
            val chunk = readU64(haystack, cur - USIZE_BYTES)
            if (this.hasNeedle(chunk)) {
                break
            }
            cur -= USIZE_BYTES
        }
        return revByteByByte(haystack, start, cur, confirm)
    }

    /**
     * Counts all occurrences of this byte in the given haystack.
     */
    public fun count(haystack: List<UByte>): Int {
        val h = haystack.normalizeUByteList()
        return countRange(h, 0, h.size)
    }

    internal fun countRange(haystack: List<UByte>, start: Int, end: Int): Int {
        if (start >= end) {
            return 0
        }
        var ptr = start
        var count = 0
        while (ptr < end) {
            if (haystack[ptr] == this.s1) {
                count += 1
            }
            ptr += 1
        }
        return count
    }

    /**
     * Returns an iterator over all occurrences of the needle byte in the
     * given haystack.
     *
     * The iterator returned supports both forward (`next`) and reverse
     * (`nextBack`) iteration.
     */
    public fun iter(haystack: List<UByte>): OneIter =
        OneIter(searcher = this, it = SliceIter(haystack))

    internal fun hasNeedle(chunk: ULong): Boolean = hasZeroByte(this.v1 xor chunk)

    internal fun confirm(haystackByte: UByte): Boolean = this.s1 == haystackByte

    public companion object {
        /**
         * The number of bytes we examine per each iteration of our unrolled search loop.
         */
        public const val LOOP_BYTES: Int = 2 * USIZE_BYTES

        /**
         * Create a new searcher that finds occurrences of the byte given.
         */
        public fun new(needle: UByte): One = One(s1 = needle, v1 = splat(needle))

        /**
         * Optional fallible-shaped constructor equivalent to [new].
         */
        public fun tryNew(needle: UByte): One? = new(needle)
    }
}

/**
 * An iterator over all occurrences of a single byte in a haystack.
 *
 * This iterator supports double-ended traversal via [next] and [nextBack],
 * as well as [rev] for reversed iteration.
 */
public class OneIter internal constructor(
    public var searcher: One,
    internal var it: SliceIter,
) : Iterable<Int> {
    override fun iterator(): kotlin.collections.Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@OneIter.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public fun next(): Int? =
        this.it.next { h, s, e -> this.searcher.findRange(h, s, e) }

    public fun count(): Int =
        this.it.count { h, s, e -> this.searcher.countRange(h, s, e) }

    internal fun sizeHint(): Pair<Int, Int?> = Pair(0, this.it.remaining())

    public fun nextBack(): Int? =
        this.it.nextBack { h, s, e -> this.searcher.rfindRange(h, s, e) }

    public fun rev(): OneIterRev = OneIterRev(this)
}

/**
 * Reversed double-ended iterator over [OneIter].
 */
public class OneIterRev internal constructor(
    private val inner: OneIter,
) : Iterable<Int> {
    override fun iterator(): kotlin.collections.Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@OneIterRev.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public fun next(): Int? = this.inner.nextBack()

    public fun nextBack(): Int? = this.inner.next()

    public fun count(): Int = this.inner.count()

    public fun rev(): OneIter = this.inner
}

/**
 * Finds all occurrences of two bytes in a haystack.
 *
 * That is, this reports matches of one of two possible bytes. For example,
 * searching for `a` or `b` in `afoobar` would report matches at offsets `0`,
 * `3` and `4`.
 */
public class Two(
    public var s1: UByte,
    public var s2: UByte,
    public var v1: ULong,
    public var v2: ULong,
) {
    /**
     * Return the first occurrence of one of the needle bytes in the given
     * haystack. If no such occurrence exists, then `null` is returned.
     *
     * The occurrence is reported as an offset into `haystack`. Its maximum
     * value for a non-empty haystack is `haystack.size - 1`.
     */
    public fun find(haystack: List<UByte>): Int? {
        val h = haystack.normalizeUByteList()
        return findRange(h, 0, h.size)
    }

    internal fun findRange(haystack: List<UByte>, start: Int, end: Int): Int? {
        if (start >= end) {
            return null
        }
        val confirm = { b: UByte -> this.confirm(b) }
        val len = end - start
        if (len < USIZE_BYTES) {
            return fwdByteByByte(haystack, start, end, confirm)
        }
        var cur = start
        while (cur <= end - USIZE_BYTES) {
            val chunk = readU64(haystack, cur)
            if (this.hasNeedle(chunk)) {
                break
            }
            cur += USIZE_BYTES
        }
        return fwdByteByByte(haystack, cur, end, confirm)
    }

    /**
     * Return the last occurrence of one of the needle bytes in the given
     * haystack. If no such occurrence exists, then `null` is returned.
     *
     * The occurrence is reported as an offset into `haystack`. Its maximum
     * value for a non-empty haystack is `haystack.size - 1`.
     */
    public fun rfind(haystack: List<UByte>): Int? {
        val h = haystack.normalizeUByteList()
        return rfindRange(h, 0, h.size)
    }

    internal fun rfindRange(haystack: List<UByte>, start: Int, end: Int): Int? {
        if (start >= end) {
            return null
        }
        val confirm = { b: UByte -> this.confirm(b) }
        val len = end - start
        if (len < USIZE_BYTES) {
            return revByteByByte(haystack, start, end, confirm)
        }
        var cur = end
        while (cur >= start + USIZE_BYTES) {
            val chunk = readU64(haystack, cur - USIZE_BYTES)
            if (this.hasNeedle(chunk)) {
                break
            }
            cur -= USIZE_BYTES
        }
        return revByteByByte(haystack, start, cur, confirm)
    }

    /**
     * Returns an iterator over all occurrences of one of the needle bytes in
     * the given haystack.
     */
    public fun iter(haystack: List<UByte>): TwoIter =
        TwoIter(searcher = this, it = SliceIter(haystack))

    internal fun hasNeedle(chunk: ULong): Boolean =
        hasZeroByte(this.v1 xor chunk) || hasZeroByte(this.v2 xor chunk)

    internal fun confirm(haystackByte: UByte): Boolean =
        this.s1 == haystackByte || this.s2 == haystackByte

    public companion object {
        /**
         * Create a new searcher that finds occurrences of the two needle bytes
         * given.
         */
        public fun new(needle1: UByte, needle2: UByte): Two =
            Two(s1 = needle1, s2 = needle2, v1 = splat(needle1), v2 = splat(needle2))

        /**
         * Optional fallible-shaped constructor equivalent to [new].
         */
        public fun tryNew(needle1: UByte, needle2: UByte): Two? = new(needle1, needle2)
    }
}

/**
 * An iterator over all occurrences of two possible bytes in a haystack.
 */
public class TwoIter internal constructor(
    public var searcher: Two,
    internal var it: SliceIter,
) : Iterable<Int> {
    override fun iterator(): kotlin.collections.Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@TwoIter.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public fun next(): Int? =
        this.it.next { h, s, e -> this.searcher.findRange(h, s, e) }

    internal fun sizeHint(): Pair<Int, Int?> = Pair(0, this.it.remaining())

    public fun nextBack(): Int? =
        this.it.nextBack { h, s, e -> this.searcher.rfindRange(h, s, e) }

    public fun rev(): TwoIterRev = TwoIterRev(this)
}

/**
 * Reversed double-ended iterator over [TwoIter].
 */
public class TwoIterRev internal constructor(
    private val inner: TwoIter,
) : Iterable<Int> {
    override fun iterator(): kotlin.collections.Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@TwoIterRev.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public fun next(): Int? = this.inner.nextBack()

    public fun nextBack(): Int? = this.inner.next()

    public fun rev(): TwoIter = this.inner
}

/**
 * Finds all occurrences of three bytes in a haystack.
 *
 * That is, this reports matches of one of three possible bytes. For example,
 * searching for `a`, `b` or `o` in `afoobar` would report matches at offsets
 * `0`, `2`, `3`, `4` and `5`.
 */
public class Three(
    public var s1: UByte,
    public var s2: UByte,
    public var s3: UByte,
    public var v1: ULong,
    public var v2: ULong,
    public var v3: ULong,
) {
    /**
     * Return the first occurrence of one of the needle bytes in the given
     * haystack. If no such occurrence exists, then `null` is returned.
     *
     * The occurrence is reported as an offset into `haystack`. Its maximum
     * value for a non-empty haystack is `haystack.size - 1`.
     */
    public fun find(haystack: List<UByte>): Int? {
        val h = haystack.normalizeUByteList()
        return findRange(h, 0, h.size)
    }

    internal fun findRange(haystack: List<UByte>, start: Int, end: Int): Int? {
        if (start >= end) {
            return null
        }
        val confirm = { b: UByte -> this.confirm(b) }
        val len = end - start
        if (len < USIZE_BYTES) {
            return fwdByteByByte(haystack, start, end, confirm)
        }
        var cur = start
        while (cur <= end - USIZE_BYTES) {
            val chunk = readU64(haystack, cur)
            if (this.hasNeedle(chunk)) {
                break
            }
            cur += USIZE_BYTES
        }
        return fwdByteByByte(haystack, cur, end, confirm)
    }

    /**
     * Return the last occurrence of one of the needle bytes in the given
     * haystack. If no such occurrence exists, then `null` is returned.
     *
     * The occurrence is reported as an offset into `haystack`. Its maximum
     * value for a non-empty haystack is `haystack.size - 1`.
     */
    public fun rfind(haystack: List<UByte>): Int? {
        val h = haystack.normalizeUByteList()
        return rfindRange(h, 0, h.size)
    }

    internal fun rfindRange(haystack: List<UByte>, start: Int, end: Int): Int? {
        if (start >= end) {
            return null
        }
        val confirm = { b: UByte -> this.confirm(b) }
        val len = end - start
        if (len < USIZE_BYTES) {
            return revByteByByte(haystack, start, end, confirm)
        }
        var cur = end
        while (cur >= start + USIZE_BYTES) {
            val chunk = readU64(haystack, cur - USIZE_BYTES)
            if (this.hasNeedle(chunk)) {
                break
            }
            cur -= USIZE_BYTES
        }
        return revByteByByte(haystack, start, cur, confirm)
    }

    /**
     * Returns an iterator over all occurrences of one of the needle bytes in
     * the given haystack.
     */
    public fun iter(haystack: List<UByte>): ThreeIter =
        ThreeIter(searcher = this, it = SliceIter(haystack))

    internal fun hasNeedle(chunk: ULong): Boolean =
        hasZeroByte(this.v1 xor chunk) || hasZeroByte(this.v2 xor chunk) || hasZeroByte(this.v3 xor chunk)

    internal fun confirm(haystackByte: UByte): Boolean =
        this.s1 == haystackByte || this.s2 == haystackByte || this.s3 == haystackByte

    public companion object {
        /**
         * Create a new searcher that finds occurrences of the three needle bytes
         * given.
         */
        public fun new(needle1: UByte, needle2: UByte, needle3: UByte): Three =
            Three(
                s1 = needle1,
                s2 = needle2,
                s3 = needle3,
                v1 = splat(needle1),
                v2 = splat(needle2),
                v3 = splat(needle3),
            )

        /**
         * Optional fallible-shaped constructor equivalent to [new].
         */
        public fun tryNew(needle1: UByte, needle2: UByte, needle3: UByte): Three? =
            new(needle1, needle2, needle3)
    }
}

/**
 * An iterator over all occurrences of three possible bytes in a haystack.
 */
public class ThreeIter internal constructor(
    public var searcher: Three,
    internal var it: SliceIter,
) : Iterable<Int> {
    override fun iterator(): kotlin.collections.Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@ThreeIter.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public fun next(): Int? =
        this.it.next { h, s, e -> this.searcher.findRange(h, s, e) }

    internal fun sizeHint(): Pair<Int, Int?> = Pair(0, this.it.remaining())

    public fun nextBack(): Int? =
        this.it.nextBack { h, s, e -> this.searcher.rfindRange(h, s, e) }

    public fun rev(): ThreeIterRev = ThreeIterRev(this)
}

/**
 * Reversed double-ended iterator over [ThreeIter].
 */
public class ThreeIterRev internal constructor(
    private val inner: ThreeIter,
) : Iterable<Int> {
    override fun iterator(): kotlin.collections.Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@ThreeIterRev.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public fun next(): Int? = this.inner.nextBack()

    public fun nextBack(): Int? = this.inner.next()

    public fun rev(): ThreeIter = this.inner
}

/**
 * Return `true` if `x` contains any zero byte.
 *
 * That is, this routine treats `x` as a register of 8-bit lanes and returns
 * true when any of those lanes is `0`.
 *
 * From "Matters Computational" by J. Arndt.
 */
internal fun hasZeroByte(x: ULong): Boolean {
    val lo = 0x0101_0101_0101_0101uL
    val hi = 0x8080_8080_8080_8080uL
    return ((x - lo) and x.inv() and hi) != 0uL
}

/**
 * Repeat the given byte into a 64-bit word. That is, every 8 bits is equivalent
 * to the given byte.
 */
internal fun splat(b: UByte): ULong = b.toULong() * 0x0101_0101_0101_0101uL
