// port-lint: source arch/all/memchr.rs
package io.github.kotlinmania.memchr.arch.all.memchr

import io.github.kotlinmania.memchr.SizeHint
import io.github.kotlinmania.memchr.arch.generic.memchr.Iter
import io.github.kotlinmania.memchr.arch.generic.memchr.fwdByteByByte
import io.github.kotlinmania.memchr.arch.generic.memchr.revByteByByte
import io.github.kotlinmania.memchr.arch.generic.memchr.searchSliceWithRaw
import io.github.kotlinmania.memchr.ext.asUsize
import io.github.kotlinmania.memchr.ext.distance
import io.github.kotlinmania.memchr.normalizeUByteList
import io.github.kotlinmania.memchr.withSlicePtrRange
import io.github.kotlinmania.rustlang.core.mem.PrimitiveLayouts
import io.github.kotlinmania.rustlang.core.mem.TypeLayout
import io.github.kotlinmania.rustlang.core.ptr.ConstPtr

// Provides architecture independent implementations of `memchr` and friends.
//
// The main types in this module are [One], [Two] and [Three]. They are for
// searching for one, two or three distinct bytes, respectively, in a haystack.
// Each type also has corresponding double ended iterators. These searchers
// are typically slower than hand-coded vector routines accomplishing the same
// task, but are also typically faster than naive scalar code. These routines
// effectively work by treating a `Int` as a vector of 8-bit lanes, and thus
// achieves some level of data parallelism even without explicit vector support.
//
// The `One` searcher also provides a [One.count] routine for efficiently
// counting the number of times a single byte occurs in a haystack. This is
// useful, for example, for counting the number of lines in a haystack. This
// routine exists because it is usually faster, especially with a high match
// count, than using [One.find] repeatedly. ([OneIter] specializes its
// `Iterator.count` implementation to use this routine.)
//
// Only one, two and three bytes are supported because three bytes is about
// the point where one sees diminishing returns. Beyond this point and it's
// probably (but not necessarily) better to just use a simple `[Boolean; 256]` array
// or similar. However, it depends mightily on the specific work-load and the
// expected match frequency.

/**
 * The number of bytes in a single `Int` value.
 */
public val USIZE_BYTES: Int = (32u / 8u).toInt()

/**
 * The bits that must be zero for a `* const Int` to be properly aligned.
 */
public val USIZE_ALIGN: Int = USIZE_BYTES - 1

/**
 * Finds all occurrences of a single byte in a haystack.
 */
public open class One(
    public var s1: UByte,
    public var v1: Int,
) {
    public open fun clone(): One = One(s1, v1)

    /**
     * Return the first occurrence of the needle in the given haystack. If no
     * such occurrence exists, then `None` is returned.
     *
     * The occurrence is reported as an offset into `haystack`. Its maximum
     * value for a non-empty haystack is `haystack.len() - 1`.
     */
    public open fun find(haystack: List<UByte>): Int? {
        // SAFETY: `findRaw` guarantees that if a pointer is returned, it
        // falls within the bounds of the start and end pointers.
        return searchSliceWithRaw(haystack.normalizeUByteList(), { s, e ->
            this.findRaw(s, e)
        })
    }

    /**
     * Return the last occurrence of the needle in the given haystack. If no
     * such occurrence exists, then `None` is returned.
     *
     * The occurrence is reported as an offset into `haystack`. Its maximum
     * value for a non-empty haystack is `haystack.len() - 1`.
     */
    public open fun rfind(haystack: List<UByte>): Int? {
        // SAFETY: `findRaw` guarantees that if a pointer is returned, it
        // falls within the bounds of the start and end pointers.
        return searchSliceWithRaw(haystack.normalizeUByteList(), { s, e ->
            this.rfindRaw(s, e)
        })
    }

    /**
     * Counts all occurrences of this byte in the given haystack.
     */
    public open fun count(haystack: List<UByte>): Int =
        haystack.withSlicePtrRange { start, end ->
            this.countRaw(start, end)
        }

    /**
     * Like `find`, but accepts and returns raw pointers.
     *
     * When a match is found, the pointer returned is guaranteed to be
     * `>= start` and `<end`.
     *
     * This routine is useful if you're already using raw pointers and would
     * like to avoid converting back to a slice before executing a search.
     *
     * # Safety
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
     *
     * Note that callers may pass a pair of pointers such that `start >= end`.
     * In that case, `None` will always be returned.
     */
    public open fun findRaw(start: ConstPtr, end: ConstPtr): ConstPtr? {
        if (((start).rawAddress.toULong() >= (end).rawAddress.toULong())) {
            return null
        }
        val confirm: (UByte) -> Boolean = { b -> this.confirm(b) }
        val len = end.distance(start)
        if (len < USIZE_BYTES) {
            return fwdByteByByte(start, end, confirm)
        }
        // The start of the search may not be aligned to `* const Int`,
        // so we do an unaligned load here.
        val chunk = (PrimitiveLayouts.U32).readNative((ConstPtr((start).rawAddress)).rawAddress).toInt()
        if (this.hasNeedle(chunk)) {
            return fwdByteByByte(start, end, confirm)
        }
        // And now we start our search at a guaranteed aligned position.
        // The first iteration of the loop below will overlap with the the
        // unaligned chunk above in cases where the search starts at an
        // unaligned offset, but that's okay as we're only here if that
        // above didn't find a match.
        var cur = ConstPtr((start).rawAddress + ((USIZE_BYTES - (start.asUsize() and USIZE_ALIGN)).toLong() * (PrimitiveLayouts.U8).strideBytes))
        check(((cur).rawAddress.toULong() > (start).rawAddress.toULong()))
        if (len <= One.LOOP_BYTES) {
            return fwdByteByByte(cur, end, confirm)
        }
        check(((ConstPtr((end).rawAddress - ((One.LOOP_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong() >= (start).rawAddress.toULong()))
        while (((cur).rawAddress.toULong() <= (ConstPtr((end).rawAddress - ((One.LOOP_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong())) {
            check(0 == (cur.asUsize() and USIZE_ALIGN))
            val a = (PrimitiveLayouts.U32).readNative((ConstPtr((cur).rawAddress)).rawAddress).toInt()
            val b = (PrimitiveLayouts.U32).readNative((ConstPtr((ConstPtr((cur).rawAddress + ((USIZE_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress)).rawAddress).toInt()
            if (this.hasNeedle(a) || this.hasNeedle(b)) {
                break
            }
            cur = ConstPtr((cur).rawAddress + ((One.LOOP_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))
        }
        return fwdByteByByte(cur, end, confirm)
    }

    /**
     * Like `rfind`, but accepts and returns raw pointers.
     *
     * When a match is found, the pointer returned is guaranteed to be
     * `>= start` and `<end`.
     *
     * This routine is useful if you're already using raw pointers and would
     * like to avoid converting back to a slice before executing a search.
     *
     * # Safety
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
     *
     * Note that callers may pass a pair of pointers such that `start >= end`.
     * In that case, `None` will always be returned.
     */
    public open fun rfindRaw(start: ConstPtr, end: ConstPtr): ConstPtr? {
        if (((start).rawAddress.toULong() >= (end).rawAddress.toULong())) {
            return null
        }
        val confirm: (UByte) -> Boolean = { b -> this.confirm(b) }
        val len = end.distance(start)
        if (len < USIZE_BYTES) {
            return revByteByByte(start, end, confirm)
        }
        val chunk = (PrimitiveLayouts.U32).readNative((ConstPtr((ConstPtr((end).rawAddress - ((USIZE_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress)).rawAddress).toInt()
        if (this.hasNeedle(chunk)) {
            return revByteByByte(start, end, confirm)
        }
        var cur = ConstPtr((end).rawAddress - ((end.asUsize() and USIZE_ALIGN).toLong() * (PrimitiveLayouts.U8).strideBytes))
        check(((start).rawAddress.toULong() <= (cur).rawAddress.toULong()) && ((cur).rawAddress.toULong() <= (end).rawAddress.toULong()))
        if (len <= One.LOOP_BYTES) {
            return revByteByByte(start, cur, confirm)
        }
        while (((cur).rawAddress.toULong() >= (ConstPtr((start).rawAddress + ((One.LOOP_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong())) {
            check(0 == (cur.asUsize() and USIZE_ALIGN))
            val a = (PrimitiveLayouts.U32).readNative((ConstPtr((ConstPtr((cur).rawAddress - ((2 * USIZE_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress)).rawAddress).toInt()
            val b = (PrimitiveLayouts.U32).readNative((ConstPtr((ConstPtr((cur).rawAddress - ((1 * USIZE_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress)).rawAddress).toInt()
            if (this.hasNeedle(a) || this.hasNeedle(b)) {
                break
            }
            cur = ConstPtr((cur).rawAddress - ((One.LOOP_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))
        }
        return revByteByByte(start, cur, confirm)
    }

    /**
     * Counts all occurrences of this byte in the given haystack represented
     * by raw pointers.
     *
     * This routine is useful if you're already using raw pointers and would
     * like to avoid converting back to a slice before executing a search.
     *
     * # Safety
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
     *
     * Note that callers may pass a pair of pointers such that `start >= end`.
     * In that case, `0` will always be returned.
     */
    public open fun countRaw(start: ConstPtr, end: ConstPtr): Int {
        if (((start).rawAddress.toULong() >= (end).rawAddress.toULong())) {
            return 0
        }
        // Sadly I couldn't get the SWAR approach to work here, so we just do
        // one byte at a time for now. PRs to improve this are welcome.
        var ptr = start
        var count = 0
        while (((ptr).rawAddress.toULong() < (end).rawAddress.toULong())) {
            count += (if ((PrimitiveLayouts.U8).readNative((ptr).rawAddress) == this.s1) 1 else 0)
            ptr = ConstPtr((ptr).rawAddress + ((1).toLong() * (PrimitiveLayouts.U8).strideBytes))
        }
        return count
    }

    /**
     * Returns an iterator over all occurrences of the needle byte in the
     * given haystack.
     *
     * The iterator returned implements `DoubleEndedIterator`. This means it
     * can also be used to find occurrences in reverse order.
     */
    public open fun iter(haystack: List<UByte>): OneIter = OneIter(searcher = this, it = Iter.new(haystack))

    public open fun hasNeedle(chunk: Int): Boolean = hasZeroByte(this.v1 xor chunk)

    public open fun confirm(haystackByte: UByte): Boolean = this.s1 == haystackByte

    public companion object {
        public fun typeLayout(): TypeLayout<One> =
            object : TypeLayout<One> {
                override val alignBytes: Long = 4L
                override val sizeBytes: Long = 8L
                override fun readNative(addr: Long): One =
                    One(
                        (PrimitiveLayouts.U8).readNative(addr),
                        (PrimitiveLayouts.I32).readNative(addr + 4L),
                    )
                override fun writeNative(addr: Long, value: One) {
                    (PrimitiveLayouts.U8).writeNative(addr, value.s1)
                    (PrimitiveLayouts.I32).writeNative(addr + 4L, value.v1)
                }
                override fun readBytes(buf: ByteArray, offset: Int): One =
                    One(
                        (PrimitiveLayouts.U8).readBytes(buf, offset),
                        (PrimitiveLayouts.I32).readBytes(buf, offset + 4),
                    )
                override fun writeBytes(buf: ByteArray, offset: Int, value: One) {
                    (PrimitiveLayouts.U8).writeBytes(buf, offset, value.s1)
                    (PrimitiveLayouts.I32).writeBytes(buf, offset + 4, value.v1)
                }
            }

        /**
         * The number of bytes we examine per each iteration of our search loop.
         */
        public val LOOP_BYTES: Int = 2 * USIZE_BYTES

        /**
         * Create a new searcher that finds occurrences of the byte given.
         */
        public fun new(needle: UByte): One = One(s1 = needle, v1 = splat(needle))
    }
}

/**
 * An iterator over all occurrences of a single byte in a haystack.
 *
 * This iterator implements `DoubleEndedIterator`, which means it can also be
 * used to find occurrences in reverse order.
 *
 * This iterator is created by the [One.iter] method.
 *
 * The scope parameters are as follows:
 *
 * * `a` refers to the scope of the underlying [One] searcher.
 * * `h` refers to the scope of the haystack being searched.
 */
public open class OneIter internal constructor(
    /**
     * The underlying memchr searcher.
     */
    internal var searcher: One,
    /**
     * Generic iterator implementation.
     */
    internal var it: Iter,
) : Iterable<Int> {
    override fun iterator(): Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@OneIter.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public open fun clone(): OneIter = OneIter(searcher, it)

    public open fun next(): Int? {
        // SAFETY: We rely on the generic iterator to provide valid start
        // and end pointers, but we guarantee that any pointer returned by
        // `findRaw` falls within the bounds of the start and end pointer.
        return this.it.next({ s, e -> this.searcher.findRaw(s, e) })
    }

    public open fun count(): Int =
        this.it.count({ s, e ->
            // SAFETY: We rely on our generic iterator to return valid start
            // and end pointers.
            this.searcher.countRaw(s, e)
        })

    public open fun sizeHint(): SizeHint = this.it.sizeHint()

    public open fun nextBack(): Int? {
        // SAFETY: We rely on the generic iterator to provide valid start
        // and end pointers, but we guarantee that any pointer returned by
        // `rfindRaw` falls within the bounds of the start and end pointer.
        return this.it.nextBack({ s, e -> this.searcher.rfindRaw(s, e) })
    }

    public open fun rev(): OneIterRev = OneIterRev(this)
}

public open class OneIterRev internal constructor(
    internal var inner: OneIter,
) : Iterable<Int> {
    override fun iterator(): Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@OneIterRev.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public open fun clone(): OneIterRev = OneIterRev(inner.clone())

    public open fun next(): Int? = this.inner.nextBack()

    public open fun nextBack(): Int? = this.inner.next()

    public open fun sizeHint(): SizeHint = this.inner.sizeHint()

    public open fun rev(): OneIter = this.inner
}

/**
 * Finds all occurrences of two bytes in a haystack.
 *
 * That is, this reports matches of one of two possible bytes. For example,
 * searching for `a` or `b` in `afoobar` would report matches at offsets `0`,
 * `4` and `5`.
 */
public open class Two(
    public var s1: UByte,
    public var s2: UByte,
    public var v1: Int,
    public var v2: Int,
) {
    public open fun clone(): Two = Two(s1, s2, v1, v2)

    /**
     * Return the first occurrence of one of the needle bytes in the given
     * haystack. If no such occurrence exists, then `None` is returned.
     *
     * The occurrence is reported as an offset into `haystack`. Its maximum
     * value for a non-empty haystack is `haystack.len() - 1`.
     */
    public open fun find(haystack: List<UByte>): Int? {
        // SAFETY: `findRaw` guarantees that if a pointer is returned, it
        // falls within the bounds of the start and end pointers.
        return searchSliceWithRaw(haystack.normalizeUByteList(), { s, e ->
            this.findRaw(s, e)
        })
    }

    /**
     * Return the last occurrence of one of the needle bytes in the given
     * haystack. If no such occurrence exists, then `None` is returned.
     *
     * The occurrence is reported as an offset into `haystack`. Its maximum
     * value for a non-empty haystack is `haystack.len() - 1`.
     */
    public open fun rfind(haystack: List<UByte>): Int? {
        // SAFETY: `findRaw` guarantees that if a pointer is returned, it
        // falls within the bounds of the start and end pointers.
        return searchSliceWithRaw(haystack.normalizeUByteList(), { s, e ->
            this.rfindRaw(s, e)
        })
    }

    /**
     * Like `find`, but accepts and returns raw pointers.
     *
     * When a match is found, the pointer returned is guaranteed to be
     * `>= start` and `<end`.
     *
     * This routine is useful if you're already using raw pointers and would
     * like to avoid converting back to a slice before executing a search.
     *
     * # Safety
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
     *
     * Note that callers may pass a pair of pointers such that `start >= end`.
     * In that case, `None` will always be returned.
     */
    public open fun findRaw(start: ConstPtr, end: ConstPtr): ConstPtr? {
        if (((start).rawAddress.toULong() >= (end).rawAddress.toULong())) {
            return null
        }
        val confirm: (UByte) -> Boolean = { b -> this.confirm(b) }
        val len = end.distance(start)
        if (len < USIZE_BYTES) {
            return fwdByteByByte(start, end, confirm)
        }
        // The start of the search may not be aligned to `* const Int`,
        // so we do an unaligned load here.
        val chunk = (PrimitiveLayouts.U32).readNative((ConstPtr((start).rawAddress)).rawAddress).toInt()
        if (this.hasNeedle(chunk)) {
            return fwdByteByByte(start, end, confirm)
        }
        // And now we start our search at a guaranteed aligned position.
        // The first iteration of the loop below will overlap with the
        // unaligned chunk above in cases where the search starts at an
        // unaligned offset, but that's okay as we're only here if that
        // above didn't find a match.
        var cur = ConstPtr((start).rawAddress + ((USIZE_BYTES - (start.asUsize() and USIZE_ALIGN)).toLong() * (PrimitiveLayouts.U8).strideBytes))
        check(((cur).rawAddress.toULong() > (start).rawAddress.toULong()))
        check(((ConstPtr((end).rawAddress - ((USIZE_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong() >= (start).rawAddress.toULong()))
        while (((cur).rawAddress.toULong() <= (ConstPtr((end).rawAddress - ((USIZE_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong())) {
            check(0 == (cur.asUsize() and USIZE_ALIGN))
            val chunk1 = (PrimitiveLayouts.U32).readNative((ConstPtr((cur).rawAddress)).rawAddress).toInt()
            if (this.hasNeedle(chunk1)) {
                break
            }
            cur = ConstPtr((cur).rawAddress + ((USIZE_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))
        }
        return fwdByteByByte(cur, end, confirm)
    }

    /**
     * Like `rfind`, but accepts and returns raw pointers.
     *
     * When a match is found, the pointer returned is guaranteed to be
     * `>= start` and `<end`.
     *
     * This routine is useful if you're already using raw pointers and would
     * like to avoid converting back to a slice before executing a search.
     *
     * # Safety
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
     *
     * Note that callers may pass a pair of pointers such that `start >= end`.
     * In that case, `None` will always be returned.
     */
    public open fun rfindRaw(start: ConstPtr, end: ConstPtr): ConstPtr? {
        if (((start).rawAddress.toULong() >= (end).rawAddress.toULong())) {
            return null
        }
        val confirm: (UByte) -> Boolean = { b -> this.confirm(b) }
        val len = end.distance(start)
        if (len < USIZE_BYTES) {
            return revByteByByte(start, end, confirm)
        }
        val chunk = (PrimitiveLayouts.U32).readNative((ConstPtr((ConstPtr((end).rawAddress - ((USIZE_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress)).rawAddress).toInt()
        if (this.hasNeedle(chunk)) {
            return revByteByByte(start, end, confirm)
        }
        var cur = ConstPtr((end).rawAddress - ((end.asUsize() and USIZE_ALIGN).toLong() * (PrimitiveLayouts.U8).strideBytes))
        check(((start).rawAddress.toULong() <= (cur).rawAddress.toULong()) && ((cur).rawAddress.toULong() <= (end).rawAddress.toULong()))
        while (((cur).rawAddress.toULong() >= (ConstPtr((start).rawAddress + ((USIZE_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong())) {
            check(0 == (cur.asUsize() and USIZE_ALIGN))
            val chunk1 = (PrimitiveLayouts.U32).readNative((ConstPtr((ConstPtr((cur).rawAddress - ((USIZE_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress)).rawAddress).toInt()
            if (this.hasNeedle(chunk1)) {
                break
            }
            cur = ConstPtr((cur).rawAddress - ((USIZE_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))
        }
        return revByteByByte(start, cur, confirm)
    }

    /**
     * Returns an iterator over all occurrences of one of the needle bytes in
     * the given haystack.
     *
     * The iterator returned implements `DoubleEndedIterator`. This means it
     * can also be used to find occurrences in reverse order.
     */
    public open fun iter(haystack: List<UByte>): TwoIter = TwoIter(searcher = this, it = Iter.new(haystack))

    public open fun hasNeedle(chunk: Int): Boolean = hasZeroByte(this.v1 xor chunk) || hasZeroByte(this.v2 xor chunk)

    public open fun confirm(haystackByte: UByte): Boolean = this.s1 == haystackByte || this.s2 == haystackByte

    public companion object {
        public fun typeLayout(): TypeLayout<Two> =
            object : TypeLayout<Two> {
                override val alignBytes: Long = 4L
                override val sizeBytes: Long = 12L
                override fun readNative(addr: Long): Two =
                    Two(
                        (PrimitiveLayouts.U8).readNative(addr),
                        (PrimitiveLayouts.U8).readNative(addr + 1L),
                        (PrimitiveLayouts.I32).readNative(addr + 4L),
                        (PrimitiveLayouts.I32).readNative(addr + 8L),
                    )
                override fun writeNative(addr: Long, value: Two) {
                    (PrimitiveLayouts.U8).writeNative(addr, value.s1)
                    (PrimitiveLayouts.U8).writeNative(addr + 1L, value.s2)
                    (PrimitiveLayouts.I32).writeNative(addr + 4L, value.v1)
                    (PrimitiveLayouts.I32).writeNative(addr + 8L, value.v2)
                }
                override fun readBytes(buf: ByteArray, offset: Int): Two =
                    Two(
                        (PrimitiveLayouts.U8).readBytes(buf, offset),
                        (PrimitiveLayouts.U8).readBytes(buf, offset + 1),
                        (PrimitiveLayouts.I32).readBytes(buf, offset + 4),
                        (PrimitiveLayouts.I32).readBytes(buf, offset + 8),
                    )
                override fun writeBytes(buf: ByteArray, offset: Int, value: Two) {
                    (PrimitiveLayouts.U8).writeBytes(buf, offset, value.s1)
                    (PrimitiveLayouts.U8).writeBytes(buf, offset + 1, value.s2)
                    (PrimitiveLayouts.I32).writeBytes(buf, offset + 4, value.v1)
                    (PrimitiveLayouts.I32).writeBytes(buf, offset + 8, value.v2)
                }
            }

        /**
         * Create a new searcher that finds occurrences of the two needle bytes
         * given.
         */
        public fun new(needle1: UByte, needle2: UByte): Two = Two(s1 = needle1, s2 = needle2, v1 = splat(needle1), v2 = splat(needle2))
    }
}

/**
 * An iterator over all occurrences of two possible bytes in a haystack.
 *
 * This iterator implements `DoubleEndedIterator`, which means it can also be
 * used to find occurrences in reverse order.
 *
 * This iterator is created by the [Two.iter] method.
 *
 * The scope parameters are as follows:
 *
 * * `a` refers to the scope of the underlying [Two] searcher.
 * * `h` refers to the scope of the haystack being searched.
 */
public open class TwoIter internal constructor(
    /**
     * The underlying memchr searcher.
     */
    internal var searcher: Two,
    /**
     * Generic iterator implementation.
     */
    internal var it: Iter,
) : Iterable<Int> {
    override fun iterator(): Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@TwoIter.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public open fun clone(): TwoIter = TwoIter(searcher, it)

    public open fun next(): Int? {
        // SAFETY: We rely on the generic iterator to provide valid start
        // and end pointers, but we guarantee that any pointer returned by
        // `findRaw` falls within the bounds of the start and end pointer.
        return this.it.next({ s, e -> this.searcher.findRaw(s, e) })
    }

    public open fun sizeHint(): SizeHint = this.it.sizeHint()

    public open fun nextBack(): Int? {
        // SAFETY: We rely on the generic iterator to provide valid start
        // and end pointers, but we guarantee that any pointer returned by
        // `rfindRaw` falls within the bounds of the start and end pointer.
        return this.it.nextBack({ s, e -> this.searcher.rfindRaw(s, e) })
    }

    public open fun rev(): TwoIterRev = TwoIterRev(this)
}

public open class TwoIterRev internal constructor(
    internal var inner: TwoIter,
) : Iterable<Int> {
    override fun iterator(): Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@TwoIterRev.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public open fun clone(): TwoIterRev = TwoIterRev(inner.clone())

    public open fun next(): Int? = this.inner.nextBack()

    public open fun nextBack(): Int? = this.inner.next()

    public open fun sizeHint(): SizeHint = this.inner.sizeHint()

    public open fun rev(): TwoIter = this.inner
}

/**
 * Finds all occurrences of three bytes in a haystack.
 *
 * That is, this reports matches of one of three possible bytes. For example,
 * searching for `a`, `b` or `o` in `afoobar` would report matches at offsets
 * `0`, `2`, `3`, `4` and `5`.
 */
public open class Three(
    public var s1: UByte,
    public var s2: UByte,
    public var s3: UByte,
    public var v1: Int,
    public var v2: Int,
    public var v3: Int,
) {
    public open fun clone(): Three = Three(s1, s2, s3, v1, v2, v3)

    /**
     * Return the first occurrence of one of the needle bytes in the given
     * haystack. If no such occurrence exists, then `None` is returned.
     *
     * The occurrence is reported as an offset into `haystack`. Its maximum
     * value for a non-empty haystack is `haystack.len() - 1`.
     */
    public open fun find(haystack: List<UByte>): Int? {
        // SAFETY: `findRaw` guarantees that if a pointer is returned, it
        // falls within the bounds of the start and end pointers.
        return searchSliceWithRaw(haystack.normalizeUByteList(), { s, e ->
            this.findRaw(s, e)
        })
    }

    /**
     * Return the last occurrence of one of the needle bytes in the given
     * haystack. If no such occurrence exists, then `None` is returned.
     *
     * The occurrence is reported as an offset into `haystack`. Its maximum
     * value for a non-empty haystack is `haystack.len() - 1`.
     */
    public open fun rfind(haystack: List<UByte>): Int? {
        // SAFETY: `findRaw` guarantees that if a pointer is returned, it
        // falls within the bounds of the start and end pointers.
        return searchSliceWithRaw(haystack.normalizeUByteList(), { s, e ->
            this.rfindRaw(s, e)
        })
    }

    /**
     * Like `find`, but accepts and returns raw pointers.
     *
     * When a match is found, the pointer returned is guaranteed to be
     * `>= start` and `<end`.
     *
     * This routine is useful if you're already using raw pointers and would
     * like to avoid converting back to a slice before executing a search.
     *
     * # Safety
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
     *
     * Note that callers may pass a pair of pointers such that `start >= end`.
     * In that case, `None` will always be returned.
     */
    public open fun findRaw(start: ConstPtr, end: ConstPtr): ConstPtr? {
        if (((start).rawAddress.toULong() >= (end).rawAddress.toULong())) {
            return null
        }
        val confirm: (UByte) -> Boolean = { b -> this.confirm(b) }
        val len = end.distance(start)
        if (len < USIZE_BYTES) {
            return fwdByteByByte(start, end, confirm)
        }
        // The start of the search may not be aligned to `* const Int`,
        // so we do an unaligned load here.
        val chunk = (PrimitiveLayouts.U32).readNative((ConstPtr((start).rawAddress)).rawAddress).toInt()
        if (this.hasNeedle(chunk)) {
            return fwdByteByByte(start, end, confirm)
        }
        // And now we start our search at a guaranteed aligned position.
        // The first iteration of the loop below will overlap with the
        // unaligned chunk above in cases where the search starts at an
        // unaligned offset, but that's okay as we're only here if that
        // above didn't find a match.
        var cur = ConstPtr((start).rawAddress + ((USIZE_BYTES - (start.asUsize() and USIZE_ALIGN)).toLong() * (PrimitiveLayouts.U8).strideBytes))
        check(((cur).rawAddress.toULong() > (start).rawAddress.toULong()))
        check(((ConstPtr((end).rawAddress - ((USIZE_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong() >= (start).rawAddress.toULong()))
        while (((cur).rawAddress.toULong() <= (ConstPtr((end).rawAddress - ((USIZE_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong())) {
            check(0 == (cur.asUsize() and USIZE_ALIGN))
            val chunk1 = (PrimitiveLayouts.U32).readNative((ConstPtr((cur).rawAddress)).rawAddress).toInt()
            if (this.hasNeedle(chunk1)) {
                break
            }
            cur = ConstPtr((cur).rawAddress + ((USIZE_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))
        }
        return fwdByteByByte(cur, end, confirm)
    }

    /**
     * Like `rfind`, but accepts and returns raw pointers.
     *
     * When a match is found, the pointer returned is guaranteed to be
     * `>= start` and `<end`.
     *
     * This routine is useful if you're already using raw pointers and would
     * like to avoid converting back to a slice before executing a search.
     *
     * # Safety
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
     *
     * Note that callers may pass a pair of pointers such that `start >= end`.
     * In that case, `None` will always be returned.
     */
    public open fun rfindRaw(start: ConstPtr, end: ConstPtr): ConstPtr? {
        if (((start).rawAddress.toULong() >= (end).rawAddress.toULong())) {
            return null
        }
        val confirm: (UByte) -> Boolean = { b -> this.confirm(b) }
        val len = end.distance(start)
        if (len < USIZE_BYTES) {
            return revByteByByte(start, end, confirm)
        }
        val chunk = (PrimitiveLayouts.U32).readNative((ConstPtr((ConstPtr((end).rawAddress - ((USIZE_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress)).rawAddress).toInt()
        if (this.hasNeedle(chunk)) {
            return revByteByByte(start, end, confirm)
        }
        var cur = ConstPtr((end).rawAddress - ((end.asUsize() and USIZE_ALIGN).toLong() * (PrimitiveLayouts.U8).strideBytes))
        check(((start).rawAddress.toULong() <= (cur).rawAddress.toULong()) && ((cur).rawAddress.toULong() <= (end).rawAddress.toULong()))
        while (((cur).rawAddress.toULong() >= (ConstPtr((start).rawAddress + ((USIZE_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong())) {
            check(0 == (cur.asUsize() and USIZE_ALIGN))
            val chunk1 = (PrimitiveLayouts.U32).readNative((ConstPtr((ConstPtr((cur).rawAddress - ((USIZE_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress)).rawAddress).toInt()
            if (this.hasNeedle(chunk1)) {
                break
            }
            cur = ConstPtr((cur).rawAddress - ((USIZE_BYTES).toLong() * (PrimitiveLayouts.U8).strideBytes))
        }
        return revByteByByte(start, cur, confirm)
    }

    /**
     * Returns an iterator over all occurrences of one of the needle bytes in
     * the given haystack.
     *
     * The iterator returned implements `DoubleEndedIterator`. This means it
     * can also be used to find occurrences in reverse order.
     */
    public open fun iter(haystack: List<UByte>): ThreeIter = ThreeIter(searcher = this, it = Iter.new(haystack))

    public open fun hasNeedle(chunk: Int): Boolean = hasZeroByte(this.v1 xor chunk) || hasZeroByte(this.v2 xor chunk) || hasZeroByte(this.v3 xor chunk)

    public open fun confirm(haystackByte: UByte): Boolean = this.s1 == haystackByte || this.s2 == haystackByte || this.s3 == haystackByte

    public companion object {
        public fun typeLayout(): TypeLayout<Three> =
            object : TypeLayout<Three> {
                override val alignBytes: Long = 4L
                override val sizeBytes: Long = 16L
                override fun readNative(addr: Long): Three =
                    Three(
                        (PrimitiveLayouts.U8).readNative(addr),
                        (PrimitiveLayouts.U8).readNative(addr + 1L),
                        (PrimitiveLayouts.U8).readNative(addr + 2L),
                        (PrimitiveLayouts.I32).readNative(addr + 4L),
                        (PrimitiveLayouts.I32).readNative(addr + 8L),
                        (PrimitiveLayouts.I32).readNative(addr + 12L),
                    )
                override fun writeNative(addr: Long, value: Three) {
                    (PrimitiveLayouts.U8).writeNative(addr, value.s1)
                    (PrimitiveLayouts.U8).writeNative(addr + 1L, value.s2)
                    (PrimitiveLayouts.U8).writeNative(addr + 2L, value.s3)
                    (PrimitiveLayouts.I32).writeNative(addr + 4L, value.v1)
                    (PrimitiveLayouts.I32).writeNative(addr + 8L, value.v2)
                    (PrimitiveLayouts.I32).writeNative(addr + 12L, value.v3)
                }
                override fun readBytes(buf: ByteArray, offset: Int): Three =
                    Three(
                        (PrimitiveLayouts.U8).readBytes(buf, offset),
                        (PrimitiveLayouts.U8).readBytes(buf, offset + 1),
                        (PrimitiveLayouts.U8).readBytes(buf, offset + 2),
                        (PrimitiveLayouts.I32).readBytes(buf, offset + 4),
                        (PrimitiveLayouts.I32).readBytes(buf, offset + 8),
                        (PrimitiveLayouts.I32).readBytes(buf, offset + 12),
                    )
                override fun writeBytes(buf: ByteArray, offset: Int, value: Three) {
                    (PrimitiveLayouts.U8).writeBytes(buf, offset, value.s1)
                    (PrimitiveLayouts.U8).writeBytes(buf, offset + 1, value.s2)
                    (PrimitiveLayouts.U8).writeBytes(buf, offset + 2, value.s3)
                    (PrimitiveLayouts.I32).writeBytes(buf, offset + 4, value.v1)
                    (PrimitiveLayouts.I32).writeBytes(buf, offset + 8, value.v2)
                    (PrimitiveLayouts.I32).writeBytes(buf, offset + 12, value.v3)
                }
            }

        /**
         * Create a new searcher that finds occurrences of the three needle bytes
         * given.
         */
        public fun new(needle1: UByte, needle2: UByte, needle3: UByte): Three = Three(s1 = needle1, s2 = needle2, s3 = needle3, v1 = splat(needle1), v2 = splat(needle2), v3 = splat(needle3))
    }
}

/**
 * An iterator over all occurrences of three possible bytes in a haystack.
 *
 * This iterator implements `DoubleEndedIterator`, which means it can also be
 * used to find occurrences in reverse order.
 *
 * This iterator is created by the [Three.iter] method.
 *
 * The scope parameters are as follows:
 *
 * * `a` refers to the scope of the underlying [Three] searcher.
 * * `h` refers to the scope of the haystack being searched.
 */
public open class ThreeIter internal constructor(
    /**
     * The underlying memchr searcher.
     */
    internal var searcher: Three,
    /**
     * Generic iterator implementation.
     */
    internal var it: Iter,
) : Iterable<Int> {
    override fun iterator(): Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@ThreeIter.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public open fun clone(): ThreeIter = ThreeIter(searcher, it)

    public open fun next(): Int? {
        // SAFETY: We rely on the generic iterator to provide valid start
        // and end pointers, but we guarantee that any pointer returned by
        // `findRaw` falls within the bounds of the start and end pointer.
        return this.it.next({ s, e -> this.searcher.findRaw(s, e) })
    }

    public open fun sizeHint(): SizeHint = this.it.sizeHint()

    public open fun nextBack(): Int? {
        // SAFETY: We rely on the generic iterator to provide valid start
        // and end pointers, but we guarantee that any pointer returned by
        // `rfindRaw` falls within the bounds of the start and end pointer.
        return this.it.nextBack({ s, e -> this.searcher.rfindRaw(s, e) })
    }

    public open fun rev(): ThreeIterRev = ThreeIterRev(this)
}

public open class ThreeIterRev internal constructor(
    internal var inner: ThreeIter,
) : Iterable<Int> {
    override fun iterator(): Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@ThreeIterRev.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public open fun clone(): ThreeIterRev = ThreeIterRev(inner.clone())

    public open fun next(): Int? = this.inner.nextBack()

    public open fun nextBack(): Int? = this.inner.next()

    public open fun sizeHint(): SizeHint = this.inner.sizeHint()

    public open fun rev(): ThreeIter = this.inner
}

/**
 * Return `true` if `x` contains any zero byte.
 *
 * That is, this routine treats `x` as a register of 8-bit lanes and returns
 * true when any of those lanes is `0`.
 *
 * From "Matters Computational" by J. Arndt.
 */
public fun hasZeroByte(x: Int): Boolean {
    // "The idea is to subtract one from each of the bytes and then look for
    // bytes where the borrow propagated all the way to the most significant
    // bit."
    val LO: Int = splat(0x01u)
    val HI: Int = splat(0x80u)
    return ((x - LO) and x.inv() and HI) != 0
}

/**
 * Repeat the given byte into a word size number. That is, every 8 bits
 * is equivalent to the given byte. For example, if `b` is `\x4E` or
 * `01001110` in binary, then the returned value on a 32-bit system would be:
 * `01001110_01001110_01001110_01001110`.
 */
public fun splat(b: UByte): Int {
    // Note: use `Int.from` once it can be used in const context.
    return ((b.toUInt()) * (UInt.MAX_VALUE / 255u)).toInt()
}
