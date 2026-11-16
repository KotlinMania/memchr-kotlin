// port-lint: source memchr.rs
package io.github.kotlinmania.memchr.memchr

import io.github.kotlinmania.memchr.arch.all.memchr.One
import io.github.kotlinmania.memchr.arch.all.memchr.SliceIter
import io.github.kotlinmania.memchr.arch.all.memchr.Three
import io.github.kotlinmania.memchr.arch.all.memchr.Two

/**
 * Search for the first occurrence of a byte in a slice.
 *
 * This returns the index corresponding to the first occurrence of `needle` in
 * `haystack`, or `null` if one is not found. If an index is returned, it is
 * guaranteed to be less than `haystack.size`.
 */
public fun memchr(needle: UByte, haystack: List<UByte>): Int? =
    One.new(needle).find(haystack)

/**
 * Search for the last occurrence of a byte in a slice.
 *
 * This returns the index corresponding to the last occurrence of `needle` in
 * `haystack`, or `null` if one is not found. If an index is returned, it is
 * guaranteed to be less than `haystack.size`.
 */
public fun memrchr(needle: UByte, haystack: List<UByte>): Int? =
    One.new(needle).rfind(haystack)

/**
 * Search for the first occurrence of two possible bytes in a haystack.
 *
 * This returns the index corresponding to the first occurrence of one of the
 * needle bytes in `haystack`, or `null` if one is not found. If an index is
 * returned, it is guaranteed to be less than `haystack.size`.
 */
public fun memchr2(needle1: UByte, needle2: UByte, haystack: List<UByte>): Int? =
    Two.new(needle1, needle2).find(haystack)

/**
 * Search for the last occurrence of two possible bytes in a haystack.
 *
 * This returns the index corresponding to the last occurrence of one of the
 * needle bytes in `haystack`, or `null` if one is not found. If an index is
 * returned, it is guaranteed to be less than `haystack.size`.
 */
public fun memrchr2(needle1: UByte, needle2: UByte, haystack: List<UByte>): Int? =
    Two.new(needle1, needle2).rfind(haystack)

/**
 * Search for the first occurrence of three possible bytes in a haystack.
 *
 * This returns the index corresponding to the first occurrence of one of the
 * needle bytes in `haystack`, or `null` if one is not found. If an index is
 * returned, it is guaranteed to be less than `haystack.size`.
 */
public fun memchr3(needle1: UByte, needle2: UByte, needle3: UByte, haystack: List<UByte>): Int? =
    Three.new(needle1, needle2, needle3).find(haystack)

/**
 * Search for the last occurrence of three possible bytes in a haystack.
 *
 * This returns the index corresponding to the last occurrence of one of the
 * needle bytes in `haystack`, or `null` if one is not found. If an index is
 * returned, it is guaranteed to be less than `haystack.size`.
 */
public fun memrchr3(needle1: UByte, needle2: UByte, needle3: UByte, haystack: List<UByte>): Int? =
    Three.new(needle1, needle2, needle3).rfind(haystack)

/**
 * Returns an iterator over all occurrences of the needle in a haystack.
 *
 * The iterator returned supports double-ended traversal via [Memchr.next] and
 * [Memchr.nextBack], as well as [Memchr.rev].
 */
public fun memchrIter(needle: UByte, haystack: List<UByte>): Memchr =
    Memchr.new(needle, haystack)

/**
 * Returns an iterator over all occurrences of the needle in a haystack, in
 * reverse.
 */
public fun memrchrIter(needle: UByte, haystack: List<UByte>): MemchrRev =
    Memchr.new(needle, haystack).rev()

/**
 * Returns an iterator over all occurrences of the needles in a haystack.
 *
 * The iterator returned supports double-ended traversal via [Memchr2.next] and
 * [Memchr2.nextBack], as well as [Memchr2.rev].
 */
public fun memchr2Iter(needle1: UByte, needle2: UByte, haystack: List<UByte>): Memchr2 =
    Memchr2.new(needle1, needle2, haystack)

/**
 * Returns an iterator over all occurrences of the needles in a haystack, in
 * reverse.
 */
public fun memrchr2Iter(needle1: UByte, needle2: UByte, haystack: List<UByte>): Memchr2Rev =
    Memchr2.new(needle1, needle2, haystack).rev()

/**
 * Returns an iterator over all occurrences of the needles in a haystack.
 *
 * The iterator returned supports double-ended traversal via [Memchr3.next] and
 * [Memchr3.nextBack], as well as [Memchr3.rev].
 */
public fun memchr3Iter(needle1: UByte, needle2: UByte, needle3: UByte, haystack: List<UByte>): Memchr3 =
    Memchr3.new(needle1, needle2, needle3, haystack)

/**
 * Returns an iterator over all occurrences of the needles in a haystack, in
 * reverse.
 */
public fun memrchr3Iter(needle1: UByte, needle2: UByte, needle3: UByte, haystack: List<UByte>): Memchr3Rev =
    Memchr3.new(needle1, needle2, needle3, haystack).rev()

/**
 * An iterator over all occurrences of a single byte in a haystack.
 */
public class Memchr internal constructor(
    public var needle1: UByte,
    internal var it: SliceIter,
) : Iterable<Int> {
    private val searcher: One = One.new(needle1)

    override fun iterator(): kotlin.collections.Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@Memchr.next()) {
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

    public fun rev(): MemchrRev = MemchrRev(this)

    public companion object {
        /**
         * Returns an iterator over all occurrences of the needle byte in the
         * given haystack.
         */
        public fun new(needle1: UByte, haystack: List<UByte>): Memchr =
            Memchr(needle1 = needle1, it = SliceIter(haystack))
    }
}

/**
 * A reverse iterator over all occurrences of a single byte in a haystack.
 */
public class MemchrRev internal constructor(
    private val inner: Memchr,
) : Iterable<Int> {
    override fun iterator(): kotlin.collections.Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@MemchrRev.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public fun next(): Int? = this.inner.nextBack()

    public fun nextBack(): Int? = this.inner.next()

    public fun count(): Int = this.inner.count()

    public fun rev(): Memchr = this.inner
}

/**
 * An iterator over all occurrences of two possible bytes in a haystack.
 */
public class Memchr2 internal constructor(
    public var needle1: UByte,
    public var needle2: UByte,
    internal var it: SliceIter,
) : Iterable<Int> {
    private val searcher: Two = Two.new(needle1, needle2)

    override fun iterator(): kotlin.collections.Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@Memchr2.next()) {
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

    public fun rev(): Memchr2Rev = Memchr2Rev(this)

    public companion object {
        /**
         * Returns an iterator over all occurrences of the needle bytes in the
         * given haystack.
         */
        public fun new(needle1: UByte, needle2: UByte, haystack: List<UByte>): Memchr2 =
            Memchr2(needle1 = needle1, needle2 = needle2, it = SliceIter(haystack))
    }
}

/**
 * A reverse iterator over all occurrences of two possible bytes in a haystack.
 */
public class Memchr2Rev internal constructor(
    private val inner: Memchr2,
) : Iterable<Int> {
    override fun iterator(): kotlin.collections.Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@Memchr2Rev.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public fun next(): Int? = this.inner.nextBack()

    public fun nextBack(): Int? = this.inner.next()

    public fun rev(): Memchr2 = this.inner
}

/**
 * An iterator over all occurrences of three possible bytes in a haystack.
 */
public class Memchr3 internal constructor(
    public var needle1: UByte,
    public var needle2: UByte,
    public var needle3: UByte,
    internal var it: SliceIter,
) : Iterable<Int> {
    private val searcher: Three = Three.new(needle1, needle2, needle3)

    override fun iterator(): kotlin.collections.Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@Memchr3.next()) {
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

    public fun rev(): Memchr3Rev = Memchr3Rev(this)

    public companion object {
        /**
         * Returns an iterator over all occurrences of the needle bytes in the
         * given haystack.
         */
        public fun new(needle1: UByte, needle2: UByte, needle3: UByte, haystack: List<UByte>): Memchr3 =
            Memchr3(needle1 = needle1, needle2 = needle2, needle3 = needle3, it = SliceIter(haystack))
    }
}

/**
 * A reverse iterator over all occurrences of three possible bytes in a haystack.
 */
public class Memchr3Rev internal constructor(
    private val inner: Memchr3,
) : Iterable<Int> {
    override fun iterator(): kotlin.collections.Iterator<Int> =
        object : AbstractIterator<Int>() {
            override fun computeNext() {
                when (val v = this@Memchr3Rev.next()) {
                    null -> done()
                    else -> setNext(v)
                }
            }
        }

    public fun next(): Int? = this.inner.nextBack()

    public fun nextBack(): Int? = this.inner.next()

    public fun rev(): Memchr3 = this.inner
}
