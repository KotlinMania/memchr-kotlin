// port-lint: source memchr.rs
package io.github.kotlinmania.memchr.memchr

import io.github.kotlinmania.memchr.SizeHint
import io.github.kotlinmania.memchr.arch.all.memchr.One
import io.github.kotlinmania.memchr.arch.all.memchr.Three
import io.github.kotlinmania.memchr.arch.all.memchr.Two
import io.github.kotlinmania.memchr.arch.generic.memchr.Iter
import io.github.kotlinmania.memchr.arch.generic.memchr.searchSliceWithRaw
import io.github.kotlinmania.memchr.normalizeUByteList
import io.github.kotlinmania.rustlang.core.ptr.ConstPtr

/**
 * Search for the first occurrence of a byte in a slice.
 *
 * This returns the index corresponding to the first occurrence of `needle` in
 * `haystack`, or `None` if one is not found. If an index is returned, it is
 * guaranteed to be less than `haystack.len()`.
 *
 * While this is semantically the same as something like
 * `haystack.iter().position(| & b | b == needle)`, this routine will attempt to
 * use highly optimized vector operations that can be an order of magnitude
 * faster (or more).
 *
 * # Example
 *
 * This shows how to find the first position of a byte in a byte string.
 *
 * ```kotlin
 * import memchr.memchr
 *
 * val haystack = "the quick brown fox".encodeToByteArray()
 * check(memchr(107u, haystack) == 8)
 * ```
 */
public fun memchr(needle: UByte, haystack: List<UByte>): Int? {
    // SAFETY: memchrRaw, when a match is found, always returns a valid
    // pointer between start and end.
    return searchSliceWithRaw(haystack.normalizeUByteList(), { start, end ->
        memchrRaw(needle, start, end)
    })
}

/**
 * Search for the last occurrence of a byte in a slice.
 *
 * This returns the index corresponding to the last occurrence of `needle` in
 * `haystack`, or `None` if one is not found. If an index is returned, it is
 * guaranteed to be less than `haystack.len()`.
 *
 * While this is semantically the same as something like
 * `haystack.iter().rposition(| & b | b == needle)`, this routine will attempt to
 * use highly optimized vector operations that can be an order of magnitude
 * faster (or more).
 *
 * # Example
 *
 * This shows how to find the last position of a byte in a byte string.
 *
 * ```kotlin
 * import memchr.memrchr
 *
 * val haystack = "the quick brown fox".encodeToByteArray()
 * check(memrchr(111u, haystack) == 17)
 * ```
 */
public fun memrchr(needle: UByte, haystack: List<UByte>): Int? {
    // SAFETY: memrchrRaw, when a match is found, always returns a valid
    // pointer between start and end.
    return searchSliceWithRaw(haystack.normalizeUByteList(), { start, end ->
        memrchrRaw(needle, start, end)
    })
}

/**
 * Search for the first occurrence of two possible bytes in a haystack.
 *
 * This returns the index corresponding to the first occurrence of one of the
 * needle bytes in `haystack`, or `None` if one is not found. If an index is
 * returned, it is guaranteed to be less than `haystack.len()`.
 *
 * While this is semantically the same as something like
 * `haystack.iter().position(| & b | b == needle1 || b == needle2)`, this routine
 * will attempt to use highly optimized vector operations that can be an order
 * of magnitude faster (or more).
 *
 * # Example
 *
 * This shows how to find the first position of one of two possible bytes in a
 * haystack.
 *
 * ```kotlin
 * import memchr.memchr2
 *
 * val haystack = "the quick brown fox".encodeToByteArray()
 * check(memchr2(107u, 113u, haystack) == 4)
 * ```
 */
public fun memchr2(needle1: UByte, needle2: UByte, haystack: List<UByte>): Int? {
    // SAFETY: memchr2Raw, when a match is found, always returns a valid
    // pointer between start and end.
    return searchSliceWithRaw(haystack.normalizeUByteList(), { start, end ->
        memchr2Raw(needle1, needle2, start, end)
    })
}

/**
 * Search for the last occurrence of two possible bytes in a haystack.
 *
 * This returns the index corresponding to the last occurrence of one of the
 * needle bytes in `haystack`, or `None` if one is not found. If an index is
 * returned, it is guaranteed to be less than `haystack.len()`.
 *
 * While this is semantically the same as something like
 * `haystack.iter().rposition(| & b | b == needle1 || b == needle2)`, this
 * routine will attempt to use highly optimized vector operations that can be
 * an order of magnitude faster (or more).
 *
 * # Example
 *
 * This shows how to find the last position of one of two possible bytes in a
 * haystack.
 *
 * ```kotlin
 * import memchr.memrchr2
 *
 * val haystack = "the quick brown fox".encodeToByteArray()
 * check(memrchr2(107u, 111u, haystack) == 17)
 * ```
 */
public fun memrchr2(needle1: UByte, needle2: UByte, haystack: List<UByte>): Int? {
    // SAFETY: memrchr2Raw, when a match is found, always returns a valid
    // pointer between start and end.
    return searchSliceWithRaw(haystack.normalizeUByteList(), { start, end ->
        memrchr2Raw(needle1, needle2, start, end)
    })
}

/**
 * Search for the first occurrence of three possible bytes in a haystack.
 *
 * This returns the index corresponding to the first occurrence of one of the
 * needle bytes in `haystack`, or `None` if one is not found. If an index is
 * returned, it is guaranteed to be less than `haystack.len()`.
 *
 * While this is semantically the same as something like
 * `haystack.iter().position(| & b | b == needle1 || b == needle2 || b == needle3)`,
 * this routine will attempt to use highly optimized vector operations that
 * can be an order of magnitude faster (or more).
 *
 * # Example
 *
 * This shows how to find the first position of one of three possible bytes in
 * a haystack.
 *
 * ```kotlin
 * import memchr.memchr3
 *
 * val haystack = "the quick brown fox".encodeToByteArray()
 * check(memchr3(107u, 113u, 117u, haystack) == 4)
 * ```
 */
public fun memchr3(needle1: UByte, needle2: UByte, needle3: UByte, haystack: List<UByte>): Int? {
    // SAFETY: memchr3Raw, when a match is found, always returns a valid
    // pointer between start and end.
    return searchSliceWithRaw(haystack.normalizeUByteList(), { start, end ->
        memchr3Raw(needle1, needle2, needle3, start, end)
    })
}

/**
 * Search for the last occurrence of three possible bytes in a haystack.
 *
 * This returns the index corresponding to the last occurrence of one of the
 * needle bytes in `haystack`, or `None` if one is not found. If an index is
 * returned, it is guaranteed to be less than `haystack.len()`.
 *
 * While this is semantically the same as something like
 * `haystack.iter().rposition(| & b | b == needle1 || b == needle2 || b == needle3)`,
 * this routine will attempt to use highly optimized vector operations that
 * can be an order of magnitude faster (or more).
 *
 * # Example
 *
 * This shows how to find the last position of one of three possible bytes in
 * a haystack.
 *
 * ```kotlin
 * import memchr.memrchr3
 *
 * val haystack = "the quick brown fox".encodeToByteArray()
 * check(memrchr3(107u, 111u, 110u, haystack) == 17)
 * ```
 */
public fun memrchr3(needle1: UByte, needle2: UByte, needle3: UByte, haystack: List<UByte>): Int? {
    // SAFETY: memrchr3Raw, when a match is found, always returns a valid
    // pointer between start and end.
    return searchSliceWithRaw(haystack.normalizeUByteList(), { start, end ->
        memrchr3Raw(needle1, needle2, needle3, start, end)
    })
}

/**
 * Returns an iterator over all occurrences of the needle in a haystack.
 *
 * The iterator returned implements `DoubleEndedIterator`. This means it
 * can also be used to find occurrences in reverse order.
 */
public fun memchrIter(needle: UByte, haystack: List<UByte>): Memchr = Memchr.new(needle, haystack)

/**
 * Returns an iterator over all occurrences of the needle in a haystack, in
 * reverse.
 */
public fun memrchrIter(needle: UByte, haystack: List<UByte>): MemchrRev = Memchr.new(needle, haystack).rev()

/**
 * Returns an iterator over all occurrences of the needles in a haystack.
 *
 * The iterator returned implements `DoubleEndedIterator`. This means it
 * can also be used to find occurrences in reverse order.
 */
public fun memchr2Iter(needle1: UByte, needle2: UByte, haystack: List<UByte>): Memchr2 = Memchr2.new(needle1, needle2, haystack)

/**
 * Returns an iterator over all occurrences of the needles in a haystack, in
 * reverse.
 */
public fun memrchr2Iter(needle1: UByte, needle2: UByte, haystack: List<UByte>): Memchr2Rev = Memchr2.new(needle1, needle2, haystack).rev()

/**
 * Returns an iterator over all occurrences of the needles in a haystack.
 *
 * The iterator returned implements `DoubleEndedIterator`. This means it
 * can also be used to find occurrences in reverse order.
 */
public fun memchr3Iter(needle1: UByte, needle2: UByte, needle3: UByte, haystack: List<UByte>): Memchr3 = Memchr3.new(needle1, needle2, needle3, haystack)

/**
 * Returns an iterator over all occurrences of the needles in a haystack, in
 * reverse.
 */
public fun memrchr3Iter(needle1: UByte, needle2: UByte, needle3: UByte, haystack: List<UByte>): Memchr3Rev = Memchr3.new(needle1, needle2, needle3, haystack).rev()

/**
 * An iterator over all occurrences of a single byte in a haystack.
 *
 * This iterator implements `DoubleEndedIterator`, which means it can also be
 * used to find occurrences in reverse order.
 *
 * This iterator is created by the [memchrIter] or `[memrchrIter`]
 * functions. It can also be created with the [Memchr.new] method.
 *
 * The scope parameter `h` refers to the scope of the haystack being
 * searched.
 */
public open class Memchr internal constructor(
    internal var needle1: UByte,
    internal var it: Iter,
) : Iterable<Int> {
    override fun iterator(): Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@Memchr.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public open fun clone(): Memchr = Memchr(needle1, it)

    public open fun next(): Int? {
        // SAFETY: All of our implementations of memchr ensure that any
        // pointers returns will fall within the start and end bounds, and this
        // upholds the safety contract of `self.it.next`.
        return this.it.next({ s, e -> memchrRaw(this.needle1, s, e) })
    }

    public open fun count(): Int =
        this.it.count({ s, e ->
            // SAFETY: We rely on our generic iterator to return valid start
            // and end pointers.
            countRaw(this.needle1, s, e)
        })

    public open fun sizeHint(): SizeHint = this.it.sizeHint()

    public open fun nextBack(): Int? {
        // SAFETY: All of our implementations of memchr ensure that any
        // pointers returns will fall within the start and end bounds, and this
        // upholds the safety contract of `self.it.nextBack`.
        return this.it.nextBack({ s, e -> memrchrRaw(this.needle1, s, e) })
    }

    public open fun rev(): MemchrRev = MemchrRev(this)

    public companion object {
        /**
         * Returns an iterator over all occurrences of the needle byte in the
         * given haystack.
         *
         * The iterator returned implements `DoubleEndedIterator`. This means it
         * can also be used to find occurrences in reverse order.
         */
        public fun new(needle1: UByte, haystack: List<UByte>): Memchr = Memchr(needle1 = needle1, it = Iter.new(haystack.normalizeUByteList()))
    }
}

public open class MemchrRev internal constructor(
    internal var inner: Memchr,
) : Iterable<Int> {
    override fun iterator(): Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@MemchrRev.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public open fun clone(): MemchrRev = MemchrRev(inner.clone())

    public open fun next(): Int? = this.inner.nextBack()

    public open fun nextBack(): Int? = this.inner.next()

    public open fun sizeHint(): SizeHint = this.inner.sizeHint()

    public open fun rev(): Memchr = this.inner
}

/**
 * An iterator over all occurrences of two possible bytes in a haystack.
 *
 * This iterator implements `DoubleEndedIterator`, which means it can also be
 * used to find occurrences in reverse order.
 *
 * This iterator is created by the [memchr2Iter] or `[memrchr2Iter`]
 * functions. It can also be created with the [Memchr2.new] method.
 *
 * The scope parameter `h` refers to the scope of the haystack being
 * searched.
 */
public open class Memchr2 internal constructor(
    internal var needle1: UByte,
    internal var needle2: UByte,
    internal var it: Iter,
) : Iterable<Int> {
    override fun iterator(): Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@Memchr2.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public open fun clone(): Memchr2 = Memchr2(needle1, needle2, it)

    public open fun next(): Int? {
        // SAFETY: All of our implementations of memchr ensure that any
        // pointers returns will fall within the start and end bounds, and this
        // upholds the safety contract of `self.it.next`.
        return this.it.next({ s, e -> memchr2Raw(this.needle1, this.needle2, s, e) })
    }

    public open fun sizeHint(): SizeHint = this.it.sizeHint()

    public open fun nextBack(): Int? {
        // SAFETY: All of our implementations of memchr ensure that any
        // pointers returns will fall within the start and end bounds, and this
        // upholds the safety contract of `self.it.nextBack`.
        return this.it.nextBack({ s, e ->
            memrchr2Raw(this.needle1, this.needle2, s, e)
        })
    }

    public open fun rev(): Memchr2Rev = Memchr2Rev(this)

    public companion object {
        /**
         * Returns an iterator over all occurrences of the needle bytes in the
         * given haystack.
         *
         * The iterator returned implements `DoubleEndedIterator`. This means it
         * can also be used to find occurrences in reverse order.
         */
        public fun new(needle1: UByte, needle2: UByte, haystack: List<UByte>): Memchr2 = Memchr2(needle1 = needle1, needle2 = needle2, it = Iter.new(haystack.normalizeUByteList()))
    }
}

public open class Memchr2Rev internal constructor(
    internal var inner: Memchr2,
) : Iterable<Int> {
    override fun iterator(): Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@Memchr2Rev.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public open fun clone(): Memchr2Rev = Memchr2Rev(inner.clone())

    public open fun next(): Int? = this.inner.nextBack()

    public open fun nextBack(): Int? = this.inner.next()

    public open fun sizeHint(): SizeHint = this.inner.sizeHint()

    public open fun rev(): Memchr2 = this.inner
}

/**
 * An iterator over all occurrences of three possible bytes in a haystack.
 *
 * This iterator implements `DoubleEndedIterator`, which means it can also be
 * used to find occurrences in reverse order.
 *
 * This iterator is created by the [memchr2Iter] or `[memrchr2Iter`]
 * functions. It can also be created with the [Memchr3.new] method.
 *
 * The scope parameter `h` refers to the scope of the haystack being
 * searched.
 */
public open class Memchr3 internal constructor(
    internal var needle1: UByte,
    internal var needle2: UByte,
    internal var needle3: UByte,
    internal var it: Iter,
) : Iterable<Int> {
    override fun iterator(): Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@Memchr3.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public open fun clone(): Memchr3 = Memchr3(needle1, needle2, needle3, it)

    public open fun next(): Int? {
        // SAFETY: All of our implementations of memchr ensure that any
        // pointers returns will fall within the start and end bounds, and this
        // upholds the safety contract of `self.it.next`.
        return this.it.next({ s, e ->
            memchr3Raw(this.needle1, this.needle2, this.needle3, s, e)
        })
    }

    public open fun sizeHint(): SizeHint = this.it.sizeHint()

    public open fun nextBack(): Int? {
        // SAFETY: All of our implementations of memchr ensure that any
        // pointers returns will fall within the start and end bounds, and this
        // upholds the safety contract of `self.it.nextBack`.
        return this.it.nextBack({ s, e ->
            memrchr3Raw(this.needle1, this.needle2, this.needle3, s, e)
        })
    }

    public open fun rev(): Memchr3Rev = Memchr3Rev(this)

    public companion object {
        /**
         * Returns an iterator over all occurrences of the needle bytes in the
         * given haystack.
         *
         * The iterator returned implements `DoubleEndedIterator`. This means it
         * can also be used to find occurrences in reverse order.
         */
        public fun new(needle1: UByte, needle2: UByte, needle3: UByte, haystack: List<UByte>): Memchr3 = Memchr3(needle1 = needle1, needle2 = needle2, needle3 = needle3, it = Iter.new(haystack.normalizeUByteList()))
    }
}

public open class Memchr3Rev internal constructor(
    internal var inner: Memchr3,
) : Iterable<Int> {
    override fun iterator(): Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@Memchr3Rev.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public open fun clone(): Memchr3Rev = Memchr3Rev(inner.clone())

    public open fun next(): Int? = this.inner.nextBack()

    public open fun nextBack(): Int? = this.inner.next()

    public open fun sizeHint(): SizeHint = this.inner.sizeHint()

    public open fun rev(): Memchr3 = this.inner
}

/**
 * memchr, but using raw pointers to represent the haystack.
 *
 * # Safety
 *
 * Pointers must be valid. See `One.findRaw`.
 */
public fun memchrRaw(needle: UByte, start: ConstPtr, end: ConstPtr): ConstPtr? = One.new(needle).findRaw(start, end)

/**
 * memrchr, but using raw pointers to represent the haystack.
 *
 * # Safety
 *
 * Pointers must be valid. See `One.rfindRaw`.
 */
public fun memrchrRaw(needle: UByte, start: ConstPtr, end: ConstPtr): ConstPtr? = One.new(needle).rfindRaw(start, end)

/**
 * memchr2, but using raw pointers to represent the haystack.
 *
 * # Safety
 *
 * Pointers must be valid. See `Two.findRaw`.
 */
public fun memchr2Raw(needle1: UByte, needle2: UByte, start: ConstPtr, end: ConstPtr): ConstPtr? = Two.new(needle1, needle2).findRaw(start, end)

/**
 * memrchr2, but using raw pointers to represent the haystack.
 *
 * # Safety
 *
 * Pointers must be valid. See `Two.rfindRaw`.
 */
public fun memrchr2Raw(needle1: UByte, needle2: UByte, start: ConstPtr, end: ConstPtr): ConstPtr? = Two.new(needle1, needle2).rfindRaw(start, end)

/**
 * memchr3, but using raw pointers to represent the haystack.
 *
 * # Safety
 *
 * Pointers must be valid. See `Three.findRaw`.
 */
public fun memchr3Raw(needle1: UByte, needle2: UByte, needle3: UByte, start: ConstPtr, end: ConstPtr): ConstPtr? = Three.new(needle1, needle2, needle3).findRaw(start, end)

/**
 * memrchr3, but using raw pointers to represent the haystack.
 *
 * # Safety
 *
 * Pointers must be valid. See `Three.rfindRaw`.
 */
public fun memrchr3Raw(needle1: UByte, needle2: UByte, needle3: UByte, start: ConstPtr, end: ConstPtr): ConstPtr? = Three.new(needle1, needle2, needle3).rfindRaw(start, end)

/**
 * Count all matching bytes, but using raw pointers to represent the haystack.
 *
 * # Safety
 *
 * Pointers must be valid. See `One.countRaw`.
 */
public fun countRaw(needle: UByte, start: ConstPtr, end: ConstPtr): Int = One.new(needle).countRaw(start, end)
