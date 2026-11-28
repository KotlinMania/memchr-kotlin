// port-lint: source arch/generic/memchr.rs
package io.github.kotlinmania.memchr.arch.generic.memchr

import io.github.kotlinmania.memchr.SizeHint
import io.github.kotlinmania.memchr.add
import io.github.kotlinmania.memchr.ext.asUsize
import io.github.kotlinmania.memchr.ext.distance
import io.github.kotlinmania.memchr.toSinglePtrRange
import io.github.kotlinmania.memchr.vector.MoveMask
import io.github.kotlinmania.memchr.vector.Vector
import io.github.kotlinmania.memchr.vector.VectorSpec
import io.github.kotlinmania.rustlang.core.mem.PrimitiveLayouts
import io.github.kotlinmania.rustlang.core.mem.TypeLayout
import io.github.kotlinmania.rustlang.core.mem.alignUpBytes
import io.github.kotlinmania.rustlang.core.ptr.ConstPtr

// Generic crate-internal routines for the `memchr` family of functions.

/**
 * Finds all occurrences of a single byte in a haystack.
 */
internal open class One<V : Vector<V, M>, M : MoveMask<M>>(
    public var s1: UByte,
    public var v1: V,
) {
    public open fun clone(): One<V, M> = One(s1, v1)

    /**
     * Returns the needle given to `One.new`.
     */
    public open fun needle1(): UByte = this.s1

    /**
     * Return a pointer to the first occurrence of the needle in the given
     * haystack. If no such occurrence exists, then `None` is returned.
     *
     * When a match is found, the pointer returned is guaranteed to be
     * `>= start` and `<end`.
     *
     * # Safety
     *
     * * It must be the case that `start<end` and that the distance between
     * them is at least equal to `V.BYTES`. That is, it must always be valid
     * to do at least an unaligned load of `V` at `start`.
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
     */
    public open fun findRaw(vector: VectorSpec<V, M>, start: ConstPtr, end: ConstPtr): ConstPtr? {
        // If we want to support vectors bigger than 256 bits, we probably
        // need to move up to using a u64 for the masks used below. Currently
        // they are 32 bits, which means we're SOL for vectors that need masks
        // bigger than 32 bits. Overall unclear until there's a use case.
        check(vector.bytes <= 32) { "vector cannot be bigger than 32 bytes" }
        val topos: (M) -> Int = { m -> m.firstOffset() }
        val len = end.distance(start)
        check(len >= vector.bytes) { "haystack has length $len, but must be at least ${vector.bytes}" }
        // Search a possibly unaligned chunk at `start`. This covers any part
        // of the haystack prior to where aligned loads can start.
        when (val matchVal = this.searchChunk(vector, start, topos)) {
            null -> {}
            else -> {
                val cur = matchVal
                return cur
            }
        }
        // Set `cur` to the first V-aligned pointer greater than `start`.
        var cur1 = ConstPtr((start).rawAddress + ((vector.bytes - (start.asUsize() and vector.align)).toLong() * (PrimitiveLayouts.U8).strideBytes))
        check(((cur1).rawAddress.toULong() > (start).rawAddress.toULong()) && ((ConstPtr((end).rawAddress - ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong() >= (start).rawAddress.toULong()))
        val loopSize = One.loopSize(vector)
        if (len >= loopSize) {
            while (((cur1).rawAddress.toULong() <= (ConstPtr((end).rawAddress - ((loopSize).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong())) {
                check(0 == (cur1.asUsize() and vector.align))
                val a = vector.loadAligned(cur1)
                val b = vector.loadAligned(ConstPtr((cur1).rawAddress + ((1 * vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes)))
                val c = vector.loadAligned(ConstPtr((cur1).rawAddress + ((2 * vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes)))
                val d = vector.loadAligned(ConstPtr((cur1).rawAddress + ((3 * vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes)))
                val eqa = this.v1.cmpeq(a)
                val eqb = this.v1.cmpeq(b)
                val eqc = this.v1.cmpeq(c)
                val eqd = this.v1.cmpeq(d)
                val or1 = eqa.or(eqb)
                val or2 = eqc.or(eqd)
                val or3 = or1.or(or2)
                if (or3.movemaskWillHaveNonZero()) {
                    val mask = eqa.movemask()
                    if (mask.hasNonZero()) {
                        return ConstPtr((cur1).rawAddress + ((topos(mask)).toLong() * (PrimitiveLayouts.U8).strideBytes))
                    }
                    val mask1 = eqb.movemask()
                    if (mask1.hasNonZero()) {
                        return ConstPtr((ConstPtr((cur1).rawAddress + ((1 * vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress + ((topos(mask1)).toLong() * (PrimitiveLayouts.U8).strideBytes))
                    }
                    val mask2 = eqc.movemask()
                    if (mask2.hasNonZero()) {
                        return ConstPtr((ConstPtr((cur1).rawAddress + ((2 * vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress + ((topos(mask2)).toLong() * (PrimitiveLayouts.U8).strideBytes))
                    }
                    val mask3 = eqd.movemask()
                    check(mask3.hasNonZero())
                    return ConstPtr((ConstPtr((cur1).rawAddress + ((3 * vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress + ((topos(mask3)).toLong() * (PrimitiveLayouts.U8).strideBytes))
                }
                cur1 = ConstPtr((cur1).rawAddress + ((loopSize).toLong() * (PrimitiveLayouts.U8).strideBytes))
            }
        }
        // Handle any leftovers after the aligned loop above. We use unaligned
        // loads here, but I believe we are guaranteed that they are aligned
        // since `cur` is aligned.
        while (((cur1).rawAddress.toULong() <= (ConstPtr((end).rawAddress - ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong())) {
            check(end.distance(cur1) >= vector.bytes)
            when (val matchVal1 = this.searchChunk(vector, cur1, topos)) {
                null -> {}
                else -> {
                    val cur2 = matchVal1
                    return cur2
                }
            }
            cur1 = ConstPtr((cur1).rawAddress + ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))
        }
        // Finally handle any remaining bytes less than the size of V. In this
        // case, our pointer may indeed be unaligned and the load may overlap
        // with the previous one. But that's okay since we know the previous
        // load didn't lead to a match (otherwise we wouldn't be here).
        if (((cur1).rawAddress.toULong() < (end).rawAddress.toULong())) {
            check(end.distance(cur1) < vector.bytes)
            cur1 = ConstPtr((cur1).rawAddress - ((vector.bytes - end.distance(cur1)).toLong() * (PrimitiveLayouts.U8).strideBytes))
            check(end.distance(cur1) == vector.bytes)
            return this.searchChunk(vector, cur1, topos)
        }
        return null
    }

    /**
     * Return a pointer to the last occurrence of the needle in the given
     * haystack. If no such occurrence exists, then `None` is returned.
     *
     * When a match is found, the pointer returned is guaranteed to be
     * `>= start` and `<end`.
     *
     * # Safety
     *
     * * It must be the case that `start<end` and that the distance between
     * them is at least equal to `V.BYTES`. That is, it must always be valid
     * to do at least an unaligned load of `V` at `start`.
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
     */
    public open fun rfindRaw(vector: VectorSpec<V, M>, start: ConstPtr, end: ConstPtr): ConstPtr? {
        // If we want to support vectors bigger than 256 bits, we probably
        // need to move up to using a u64 for the masks used below. Currently
        // they are 32 bits, which means we're SOL for vectors that need masks
        // bigger than 32 bits. Overall unclear until there's a use case.
        check(vector.bytes <= 32) { "vector cannot be bigger than 32 bytes" }
        val topos: (M) -> Int = { m -> m.lastOffset() }
        val len = end.distance(start)
        check(len >= vector.bytes) { "haystack has length $len, but must be at least ${vector.bytes}" }
        when (val matchVal = this.searchChunk(vector, ConstPtr((end).rawAddress - ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes)), topos)) {
            null -> {}
            else -> {
                val cur = matchVal
                return cur
            }
        }
        var cur1 = ConstPtr((end).rawAddress - ((end.asUsize() and vector.align).toLong() * (PrimitiveLayouts.U8).strideBytes))
        check(((start).rawAddress.toULong() <= (cur1).rawAddress.toULong()) && ((cur1).rawAddress.toULong() <= (end).rawAddress.toULong()))
        val loopSize = One.loopSize(vector)
        if (len >= loopSize) {
            while (((cur1).rawAddress.toULong() >= (ConstPtr((start).rawAddress + ((loopSize).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong())) {
                check(0 == (cur1.asUsize() and vector.align))
                cur1 = ConstPtr((cur1).rawAddress - ((loopSize).toLong() * (PrimitiveLayouts.U8).strideBytes))
                val a = vector.loadAligned(cur1)
                val b = vector.loadAligned(ConstPtr((cur1).rawAddress + ((1 * vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes)))
                val c = vector.loadAligned(ConstPtr((cur1).rawAddress + ((2 * vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes)))
                val d = vector.loadAligned(ConstPtr((cur1).rawAddress + ((3 * vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes)))
                val eqa = this.v1.cmpeq(a)
                val eqb = this.v1.cmpeq(b)
                val eqc = this.v1.cmpeq(c)
                val eqd = this.v1.cmpeq(d)
                val or1 = eqa.or(eqb)
                val or2 = eqc.or(eqd)
                val or3 = or1.or(or2)
                if (or3.movemaskWillHaveNonZero()) {
                    val mask = eqd.movemask()
                    if (mask.hasNonZero()) {
                        return ConstPtr((ConstPtr((cur1).rawAddress + ((3 * vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress + ((topos(mask)).toLong() * (PrimitiveLayouts.U8).strideBytes))
                    }
                    val mask1 = eqc.movemask()
                    if (mask1.hasNonZero()) {
                        return ConstPtr((ConstPtr((cur1).rawAddress + ((2 * vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress + ((topos(mask1)).toLong() * (PrimitiveLayouts.U8).strideBytes))
                    }
                    val mask2 = eqb.movemask()
                    if (mask2.hasNonZero()) {
                        return ConstPtr((ConstPtr((cur1).rawAddress + ((1 * vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress + ((topos(mask2)).toLong() * (PrimitiveLayouts.U8).strideBytes))
                    }
                    val mask3 = eqa.movemask()
                    check(mask3.hasNonZero())
                    return ConstPtr((cur1).rawAddress + ((topos(mask3)).toLong() * (PrimitiveLayouts.U8).strideBytes))
                }
            }
        }
        while (((cur1).rawAddress.toULong() >= (ConstPtr((start).rawAddress + ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong())) {
            check(cur1.distance(start) >= vector.bytes)
            cur1 = ConstPtr((cur1).rawAddress - ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))
            when (val matchVal1 = this.searchChunk(vector, cur1, topos)) {
                null -> {}
                else -> {
                    val cur2 = matchVal1
                    return cur2
                }
            }
        }
        if (((cur1).rawAddress.toULong() > (start).rawAddress.toULong())) {
            check(cur1.distance(start) < vector.bytes)
            return this.searchChunk(vector, start, topos)
        }
        return null
    }

    /**
     * Return a count of all matching bytes in the given haystack.
     *
     * # Safety
     *
     * * It must be the case that `start<end` and that the distance between
     * them is at least equal to `V.BYTES`. That is, it must always be valid
     * to do at least an unaligned load of `V` at `start`.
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
     */
    public open fun countRaw(vector: VectorSpec<V, M>, start: ConstPtr, end: ConstPtr): Int {
        check(vector.bytes <= 32) { "vector cannot be bigger than 32 bytes" }
        val confirm: (UByte) -> Boolean = { b -> b == this.needle1() }
        val len = end.distance(start)
        check(len >= vector.bytes) { "haystack has length $len, but must be at least ${vector.bytes}" }
        // Set `cur` to the first V-aligned pointer greater than `start`.
        var cur = ConstPtr((start).rawAddress + ((vector.bytes - (start.asUsize() and vector.align)).toLong() * (PrimitiveLayouts.U8).strideBytes))
        // Count any matching bytes before we start our aligned loop.
        var count = countByteByByte(start, cur, confirm)
        check(((cur).rawAddress.toULong() > (start).rawAddress.toULong()) && ((ConstPtr((end).rawAddress - ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong() >= (start).rawAddress.toULong()))
        val loopSize = One.loopSize(vector)
        if (len >= loopSize) {
            while (((cur).rawAddress.toULong() <= (ConstPtr((end).rawAddress - ((loopSize).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong())) {
                check(0 == (cur.asUsize() and vector.align))
                val a = vector.loadAligned(cur)
                val b = vector.loadAligned(ConstPtr((cur).rawAddress + ((1 * vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes)))
                val c = vector.loadAligned(ConstPtr((cur).rawAddress + ((2 * vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes)))
                val d = vector.loadAligned(ConstPtr((cur).rawAddress + ((3 * vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes)))
                val eqa = this.v1.cmpeq(a)
                val eqb = this.v1.cmpeq(b)
                val eqc = this.v1.cmpeq(c)
                val eqd = this.v1.cmpeq(d)
                count += eqa.movemask().countOnes()
                count += eqb.movemask().countOnes()
                count += eqc.movemask().countOnes()
                count += eqd.movemask().countOnes()
                cur = ConstPtr((cur).rawAddress + ((loopSize).toLong() * (PrimitiveLayouts.U8).strideBytes))
            }
        }
        // Handle any leftovers after the aligned loop above. We use unaligned
        // loads here, but I believe we are guaranteed that they are aligned
        // since `cur` is aligned.
        while (((cur).rawAddress.toULong() <= (ConstPtr((end).rawAddress - ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong())) {
            check(end.distance(cur) >= vector.bytes)
            val chunk = vector.loadUnaligned(cur)
            count += this.v1.cmpeq(chunk).movemask().countOnes()
            cur = ConstPtr((cur).rawAddress + ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))
        }
        // And finally count any leftovers that weren't caught above.
        count += countByteByByte(cur, end, confirm)
        return count
    }

    /**
     * Search `V.BYTES` starting at `cur` via an unaligned load.
     *
     * `maskToOffset` should be a function that converts a `movemask` to
     * an offset such that `cur.add(offset)` corresponds to a pointer to the
     * match location if one is found. Generally it is expected to use either
     * `maskToFirstOffset` or `maskToLastOffset`, depending on whether
     * one is implementing a forward or reverse search, respectively.
     *
     * # Safety
     *
     * `cur` must be a valid pointer and it must be valid to do an unaligned
     * load of size `V.BYTES` at `cur`.
     */
    public open fun searchChunk(vector: VectorSpec<V, M>, cur: ConstPtr, maskToOffset: (M) -> Int): ConstPtr? {
        val chunk = vector.loadUnaligned(cur)
        val mask = this.v1.cmpeq(chunk).movemask()
        return if (mask.hasNonZero()) {
            ConstPtr((cur).rawAddress + ((maskToOffset(mask)).toLong() * (PrimitiveLayouts.U8).strideBytes))
        } else {
            null
        }
    }

    public companion object {
        public fun <V : Vector<V, M>, M : MoveMask<M>> typeLayout(typeLayoutV: TypeLayout<V>): TypeLayout<One<V, M>> =
            object : TypeLayout<One<V, M>> {
                override val alignBytes: Long = listOf(1L, typeLayoutV.alignBytes).max()
                private val off1: Long = alignUpBytes(1L, typeLayoutV.alignBytes)
                override val sizeBytes: Long = alignUpBytes((off1 + typeLayoutV.sizeBytes), alignBytes)
                override fun readNative(addr: Long): One<V, M> =
                    One(
                        (PrimitiveLayouts.U8).readNative(addr),
                        (typeLayoutV).readNative(addr + off1),
                    )
                override fun writeNative(addr: Long, value: One<V, M>) {
                    (PrimitiveLayouts.U8).writeNative(addr, value.s1)
                    (typeLayoutV).writeNative(addr + off1, value.v1)
                }
                override fun readBytes(buf: ByteArray, offset: Int): One<V, M> =
                    One(
                        (PrimitiveLayouts.U8).readBytes(buf, offset),
                        (typeLayoutV).readBytes(buf, offset + off1.toInt()),
                    )
                override fun writeBytes(buf: ByteArray, offset: Int, value: One<V, M>) {
                    (PrimitiveLayouts.U8).writeBytes(buf, offset, value.s1)
                    (typeLayoutV).writeBytes(buf, offset + off1.toInt(), value.v1)
                }
            }

        /**
         * The number of bytes we examine per each iteration of our search loop.
         */
        public fun <V : Vector<V, M>, M : MoveMask<M>> loopSize(vector: VectorSpec<V, M>): Int = 4 * vector.bytes

        /**
         * Create a new searcher that finds occurrences of the byte given.
         */
        public fun <V : Vector<V, M>, M : MoveMask<M>> new(vector: VectorSpec<V, M>, needle: UByte): One<V, M> =
            One(s1 = needle, v1 = vector.splat(needle))
    }
}

/**
 * Finds all occurrences of two bytes in a haystack.
 *
 * That is, this reports matches of one of two possible bytes. For example,
 * searching for `a` or `b` in `afoobar` would report matches at offsets `0`,
 * `4` and `5`.
 */
internal open class Two<V : Vector<V, M>, M : MoveMask<M>>(
    public var s1: UByte,
    public var s2: UByte,
    public var v1: V,
    public var v2: V,
) {
    public open fun clone(): Two<V, M> = Two(s1, s2, v1, v2)

    /**
     * Returns the first needle given to `Two.new`.
     */
    public open fun needle1(): UByte = this.s1

    /**
     * Returns the second needle given to `Two.new`.
     */
    public open fun needle2(): UByte = this.s2

    /**
     * Return a pointer to the first occurrence of one of the needles in the
     * given haystack. If no such occurrence exists, then `None` is returned.
     *
     * When a match is found, the pointer returned is guaranteed to be
     * `>= start` and `<end`.
     *
     * # Safety
     *
     * * It must be the case that `start<end` and that the distance between
     * them is at least equal to `V.BYTES`. That is, it must always be valid
     * to do at least an unaligned load of `V` at `start`.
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
     */
    public open fun findRaw(vector: VectorSpec<V, M>, start: ConstPtr, end: ConstPtr): ConstPtr? {
        // If we want to support vectors bigger than 256 bits, we probably
        // need to move up to using a u64 for the masks used below. Currently
        // they are 32 bits, which means we're SOL for vectors that need masks
        // bigger than 32 bits. Overall unclear until there's a use case.
        check(vector.bytes <= 32) { "vector cannot be bigger than 32 bytes" }
        val topos: (M) -> Int = { m -> m.firstOffset() }
        val len = end.distance(start)
        check(len >= vector.bytes) { "haystack has length $len, but must be at least ${vector.bytes}" }
        // Search a possibly unaligned chunk at `start`. This covers any part
        // of the haystack prior to where aligned loads can start.
        when (val matchVal = this.searchChunk(vector, start, topos)) {
            null -> {}
            else -> {
                val cur = matchVal
                return cur
            }
        }
        // Set `cur` to the first V-aligned pointer greater than `start`.
        var cur1 = ConstPtr((start).rawAddress + ((vector.bytes - (start.asUsize() and vector.align)).toLong() * (PrimitiveLayouts.U8).strideBytes))
        check(((cur1).rawAddress.toULong() > (start).rawAddress.toULong()) && ((ConstPtr((end).rawAddress - ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong() >= (start).rawAddress.toULong()))
        val loopSize = Two.loopSize(vector)
        if (len >= loopSize) {
            while (((cur1).rawAddress.toULong() <= (ConstPtr((end).rawAddress - ((loopSize).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong())) {
                check(0 == (cur1.asUsize() and vector.align))
                val a = vector.loadAligned(cur1)
                val b = vector.loadAligned(ConstPtr((cur1).rawAddress + ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes)))
                val eqa1 = this.v1.cmpeq(a)
                val eqb1 = this.v1.cmpeq(b)
                val eqa2 = this.v2.cmpeq(a)
                val eqb2 = this.v2.cmpeq(b)
                val or1 = eqa1.or(eqb1)
                val or2 = eqa2.or(eqb2)
                val or3 = or1.or(or2)
                if (or3.movemaskWillHaveNonZero()) {
                    val mask = eqa1.movemask().or(eqa2.movemask())
                    if (mask.hasNonZero()) {
                        return ConstPtr((cur1).rawAddress + ((topos(mask)).toLong() * (PrimitiveLayouts.U8).strideBytes))
                    }
                    val mask1 = eqb1.movemask().or(eqb2.movemask())
                    check(mask1.hasNonZero())
                    return ConstPtr((ConstPtr((cur1).rawAddress + ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress + ((topos(mask1)).toLong() * (PrimitiveLayouts.U8).strideBytes))
                }
                cur1 = ConstPtr((cur1).rawAddress + ((loopSize).toLong() * (PrimitiveLayouts.U8).strideBytes))
            }
        }
        // Handle any leftovers after the aligned loop above. We use unaligned
        // loads here, but I believe we are guaranteed that they are aligned
        // since `cur` is aligned.
        while (((cur1).rawAddress.toULong() <= (ConstPtr((end).rawAddress - ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong())) {
            check(end.distance(cur1) >= vector.bytes)
            when (val matchVal1 = this.searchChunk(vector, cur1, topos)) {
                null -> {}
                else -> {
                    val cur2 = matchVal1
                    return cur2
                }
            }
            cur1 = ConstPtr((cur1).rawAddress + ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))
        }
        // Finally handle any remaining bytes less than the size of V. In this
        // case, our pointer may indeed be unaligned and the load may overlap
        // with the previous one. But that's okay since we know the previous
        // load didn't lead to a match (otherwise we wouldn't be here).
        if (((cur1).rawAddress.toULong() < (end).rawAddress.toULong())) {
            check(end.distance(cur1) < vector.bytes)
            cur1 = ConstPtr((cur1).rawAddress - ((vector.bytes - end.distance(cur1)).toLong() * (PrimitiveLayouts.U8).strideBytes))
            check(end.distance(cur1) == vector.bytes)
            return this.searchChunk(vector, cur1, topos)
        }
        return null
    }

    /**
     * Return a pointer to the last occurrence of the needle in the given
     * haystack. If no such occurrence exists, then `None` is returned.
     *
     * When a match is found, the pointer returned is guaranteed to be
     * `>= start` and `<end`.
     *
     * # Safety
     *
     * * It must be the case that `start<end` and that the distance between
     * them is at least equal to `V.BYTES`. That is, it must always be valid
     * to do at least an unaligned load of `V` at `start`.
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
     */
    public open fun rfindRaw(vector: VectorSpec<V, M>, start: ConstPtr, end: ConstPtr): ConstPtr? {
        // If we want to support vectors bigger than 256 bits, we probably
        // need to move up to using a u64 for the masks used below. Currently
        // they are 32 bits, which means we're SOL for vectors that need masks
        // bigger than 32 bits. Overall unclear until there's a use case.
        check(vector.bytes <= 32) { "vector cannot be bigger than 32 bytes" }
        val topos: (M) -> Int = { m -> m.lastOffset() }
        val len = end.distance(start)
        check(len >= vector.bytes) { "haystack has length $len, but must be at least ${vector.bytes}" }
        when (val matchVal = this.searchChunk(vector, ConstPtr((end).rawAddress - ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes)), topos)) {
            null -> {}
            else -> {
                val cur = matchVal
                return cur
            }
        }
        var cur1 = ConstPtr((end).rawAddress - ((end.asUsize() and vector.align).toLong() * (PrimitiveLayouts.U8).strideBytes))
        check(((start).rawAddress.toULong() <= (cur1).rawAddress.toULong()) && ((cur1).rawAddress.toULong() <= (end).rawAddress.toULong()))
        val loopSize = Two.loopSize(vector)
        if (len >= loopSize) {
            while (((cur1).rawAddress.toULong() >= (ConstPtr((start).rawAddress + ((loopSize).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong())) {
                check(0 == (cur1.asUsize() and vector.align))
                cur1 = ConstPtr((cur1).rawAddress - ((loopSize).toLong() * (PrimitiveLayouts.U8).strideBytes))
                val a = vector.loadAligned(cur1)
                val b = vector.loadAligned(ConstPtr((cur1).rawAddress + ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes)))
                val eqa1 = this.v1.cmpeq(a)
                val eqb1 = this.v1.cmpeq(b)
                val eqa2 = this.v2.cmpeq(a)
                val eqb2 = this.v2.cmpeq(b)
                val or1 = eqa1.or(eqb1)
                val or2 = eqa2.or(eqb2)
                val or3 = or1.or(or2)
                if (or3.movemaskWillHaveNonZero()) {
                    val mask = eqb1.movemask().or(eqb2.movemask())
                    if (mask.hasNonZero()) {
                        return ConstPtr((ConstPtr((cur1).rawAddress + ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress + ((topos(mask)).toLong() * (PrimitiveLayouts.U8).strideBytes))
                    }
                    val mask1 = eqa1.movemask().or(eqa2.movemask())
                    check(mask1.hasNonZero())
                    return ConstPtr((cur1).rawAddress + ((topos(mask1)).toLong() * (PrimitiveLayouts.U8).strideBytes))
                }
            }
        }
        while (((cur1).rawAddress.toULong() >= (ConstPtr((start).rawAddress + ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong())) {
            check(cur1.distance(start) >= vector.bytes)
            cur1 = ConstPtr((cur1).rawAddress - ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))
            when (val matchVal1 = this.searchChunk(vector, cur1, topos)) {
                null -> {}
                else -> {
                    val cur2 = matchVal1
                    return cur2
                }
            }
        }
        if (((cur1).rawAddress.toULong() > (start).rawAddress.toULong())) {
            check(cur1.distance(start) < vector.bytes)
            return this.searchChunk(vector, start, topos)
        }
        return null
    }

    /**
     * Search `V.BYTES` starting at `cur` via an unaligned load.
     *
     * `maskToOffset` should be a function that converts a `movemask` to
     * an offset such that `cur.add(offset)` corresponds to a pointer to the
     * match location if one is found. Generally it is expected to use either
     * `maskToFirstOffset` or `maskToLastOffset`, depending on whether
     * one is implementing a forward or reverse search, respectively.
     *
     * # Safety
     *
     * `cur` must be a valid pointer and it must be valid to do an unaligned
     * load of size `V.BYTES` at `cur`.
     */
    public open fun searchChunk(vector: VectorSpec<V, M>, cur: ConstPtr, maskToOffset: (M) -> Int): ConstPtr? {
        val chunk = vector.loadUnaligned(cur)
        val eq1 = this.v1.cmpeq(chunk)
        val eq2 = this.v2.cmpeq(chunk)
        val mask = eq1.or(eq2).movemask()
        return if (mask.hasNonZero()) {
            val mask1 = eq1.movemask()
            val mask2 = eq2.movemask()
            ConstPtr((cur).rawAddress + ((maskToOffset(mask1.or(mask2))).toLong() * (PrimitiveLayouts.U8).strideBytes))
        } else {
            null
        }
    }

    public companion object {
        public fun <V : Vector<V, M>, M : MoveMask<M>> typeLayout(typeLayoutV: TypeLayout<V>): TypeLayout<Two<V, M>> =
            object : TypeLayout<Two<V, M>> {
                override val alignBytes: Long = listOf(1L, typeLayoutV.alignBytes).max()
                private val off2: Long = alignUpBytes(2L, typeLayoutV.alignBytes)
                private val off3: Long = alignUpBytes((off2 + typeLayoutV.sizeBytes), typeLayoutV.alignBytes)
                override val sizeBytes: Long = alignUpBytes((off3 + typeLayoutV.sizeBytes), alignBytes)
                override fun readNative(addr: Long): Two<V, M> =
                    Two(
                        (PrimitiveLayouts.U8).readNative(addr),
                        (PrimitiveLayouts.U8).readNative(addr + 1L),
                        (typeLayoutV).readNative(addr + off2),
                        (typeLayoutV).readNative(addr + off3),
                    )
                override fun writeNative(addr: Long, value: Two<V, M>) {
                    (PrimitiveLayouts.U8).writeNative(addr, value.s1)
                    (PrimitiveLayouts.U8).writeNative(addr + 1L, value.s2)
                    (typeLayoutV).writeNative(addr + off2, value.v1)
                    (typeLayoutV).writeNative(addr + off3, value.v2)
                }
                override fun readBytes(buf: ByteArray, offset: Int): Two<V, M> =
                    Two(
                        (PrimitiveLayouts.U8).readBytes(buf, offset),
                        (PrimitiveLayouts.U8).readBytes(buf, offset + 1),
                        (typeLayoutV).readBytes(buf, offset + off2.toInt()),
                        (typeLayoutV).readBytes(buf, offset + off3.toInt()),
                    )
                override fun writeBytes(buf: ByteArray, offset: Int, value: Two<V, M>) {
                    (PrimitiveLayouts.U8).writeBytes(buf, offset, value.s1)
                    (PrimitiveLayouts.U8).writeBytes(buf, offset + 1, value.s2)
                    (typeLayoutV).writeBytes(buf, offset + off2.toInt(), value.v1)
                    (typeLayoutV).writeBytes(buf, offset + off3.toInt(), value.v2)
                }
            }

        /**
         * The number of bytes we examine per each iteration of our search loop.
         */
        public fun <V : Vector<V, M>, M : MoveMask<M>> loopSize(vector: VectorSpec<V, M>): Int = 2 * vector.bytes

        /**
         * Create a new searcher that finds occurrences of the byte given.
         */
        public fun <V : Vector<V, M>, M : MoveMask<M>> new(vector: VectorSpec<V, M>, needle1: UByte, needle2: UByte): Two<V, M> =
            Two(s1 = needle1, s2 = needle2, v1 = vector.splat(needle1), v2 = vector.splat(needle2))
    }
}

/**
 * Finds all occurrences of two bytes in a haystack.
 *
 * That is, this reports matches of one of two possible bytes. For example,
 * searching for `a` or `b` in `afoobar` would report matches at offsets `0`,
 * `4` and `5`.
 */
internal open class Three<V : Vector<V, M>, M : MoveMask<M>>(
    public var s1: UByte,
    public var s2: UByte,
    public var s3: UByte,
    public var v1: V,
    public var v2: V,
    public var v3: V,
) {
    public open fun clone(): Three<V, M> = Three(s1, s2, s3, v1, v2, v3)

    /**
     * Returns the first needle given to `Three.new`.
     */
    public open fun needle1(): UByte = this.s1

    /**
     * Returns the second needle given to `Three.new`.
     */
    public open fun needle2(): UByte = this.s2

    /**
     * Returns the third needle given to `Three.new`.
     */
    public open fun needle3(): UByte = this.s3

    /**
     * Return a pointer to the first occurrence of one of the needles in the
     * given haystack. If no such occurrence exists, then `None` is returned.
     *
     * When a match is found, the pointer returned is guaranteed to be
     * `>= start` and `<end`.
     *
     * # Safety
     *
     * * It must be the case that `start<end` and that the distance between
     * them is at least equal to `V.BYTES`. That is, it must always be valid
     * to do at least an unaligned load of `V` at `start`.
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
     */
    public open fun findRaw(vector: VectorSpec<V, M>, start: ConstPtr, end: ConstPtr): ConstPtr? {
        // If we want to support vectors bigger than 256 bits, we probably
        // need to move up to using a u64 for the masks used below. Currently
        // they are 32 bits, which means we're SOL for vectors that need masks
        // bigger than 32 bits. Overall unclear until there's a use case.
        check(vector.bytes <= 32) { "vector cannot be bigger than 32 bytes" }
        val topos: (M) -> Int = { m -> m.firstOffset() }
        val len = end.distance(start)
        check(len >= vector.bytes) { "haystack has length $len, but must be at least ${vector.bytes}" }
        // Search a possibly unaligned chunk at `start`. This covers any part
        // of the haystack prior to where aligned loads can start.
        when (val matchVal = this.searchChunk(vector, start, topos)) {
            null -> {}
            else -> {
                val cur = matchVal
                return cur
            }
        }
        // Set `cur` to the first V-aligned pointer greater than `start`.
        var cur1 = ConstPtr((start).rawAddress + ((vector.bytes - (start.asUsize() and vector.align)).toLong() * (PrimitiveLayouts.U8).strideBytes))
        check(((cur1).rawAddress.toULong() > (start).rawAddress.toULong()) && ((ConstPtr((end).rawAddress - ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong() >= (start).rawAddress.toULong()))
        val loopSize = Three.loopSize(vector)
        if (len >= loopSize) {
            while (((cur1).rawAddress.toULong() <= (ConstPtr((end).rawAddress - ((loopSize).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong())) {
                check(0 == (cur1.asUsize() and vector.align))
                val a = vector.loadAligned(cur1)
                val b = vector.loadAligned(ConstPtr((cur1).rawAddress + ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes)))
                val eqa1 = this.v1.cmpeq(a)
                val eqb1 = this.v1.cmpeq(b)
                val eqa2 = this.v2.cmpeq(a)
                val eqb2 = this.v2.cmpeq(b)
                val eqa3 = this.v3.cmpeq(a)
                val eqb3 = this.v3.cmpeq(b)
                val or1 = eqa1.or(eqb1)
                val or2 = eqa2.or(eqb2)
                val or3 = eqa3.or(eqb3)
                val or4 = or1.or(or2)
                val or5 = or3.or(or4)
                if (or5.movemaskWillHaveNonZero()) {
                    val mask = eqa1.movemask().or(eqa2.movemask()).or(eqa3.movemask())
                    if (mask.hasNonZero()) {
                        return ConstPtr((cur1).rawAddress + ((topos(mask)).toLong() * (PrimitiveLayouts.U8).strideBytes))
                    }
                    val mask1 = eqb1.movemask().or(eqb2.movemask()).or(eqb3.movemask())
                    check(mask1.hasNonZero())
                    return ConstPtr((ConstPtr((cur1).rawAddress + ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress + ((topos(mask1)).toLong() * (PrimitiveLayouts.U8).strideBytes))
                }
                cur1 = ConstPtr((cur1).rawAddress + ((loopSize).toLong() * (PrimitiveLayouts.U8).strideBytes))
            }
        }
        // Handle any leftovers after the aligned loop above. We use unaligned
        // loads here, but I believe we are guaranteed that they are aligned
        // since `cur` is aligned.
        while (((cur1).rawAddress.toULong() <= (ConstPtr((end).rawAddress - ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong())) {
            check(end.distance(cur1) >= vector.bytes)
            when (val matchVal1 = this.searchChunk(vector, cur1, topos)) {
                null -> {}
                else -> {
                    val cur2 = matchVal1
                    return cur2
                }
            }
            cur1 = ConstPtr((cur1).rawAddress + ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))
        }
        // Finally handle any remaining bytes less than the size of V. In this
        // case, our pointer may indeed be unaligned and the load may overlap
        // with the previous one. But that's okay since we know the previous
        // load didn't lead to a match (otherwise we wouldn't be here).
        if (((cur1).rawAddress.toULong() < (end).rawAddress.toULong())) {
            check(end.distance(cur1) < vector.bytes)
            cur1 = ConstPtr((cur1).rawAddress - ((vector.bytes - end.distance(cur1)).toLong() * (PrimitiveLayouts.U8).strideBytes))
            check(end.distance(cur1) == vector.bytes)
            return this.searchChunk(vector, cur1, topos)
        }
        return null
    }

    /**
     * Return a pointer to the last occurrence of the needle in the given
     * haystack. If no such occurrence exists, then `None` is returned.
     *
     * When a match is found, the pointer returned is guaranteed to be
     * `>= start` and `<end`.
     *
     * # Safety
     *
     * * It must be the case that `start<end` and that the distance between
     * them is at least equal to `V.BYTES`. That is, it must always be valid
     * to do at least an unaligned load of `V` at `start`.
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
     */
    public open fun rfindRaw(vector: VectorSpec<V, M>, start: ConstPtr, end: ConstPtr): ConstPtr? {
        // If we want to support vectors bigger than 256 bits, we probably
        // need to move up to using a u64 for the masks used below. Currently
        // they are 32 bits, which means we're SOL for vectors that need masks
        // bigger than 32 bits. Overall unclear until there's a use case.
        check(vector.bytes <= 32) { "vector cannot be bigger than 32 bytes" }
        val topos: (M) -> Int = { m -> m.lastOffset() }
        val len = end.distance(start)
        check(len >= vector.bytes) { "haystack has length $len, but must be at least ${vector.bytes}" }
        when (val matchVal = this.searchChunk(vector, ConstPtr((end).rawAddress - ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes)), topos)) {
            null -> {}
            else -> {
                val cur = matchVal
                return cur
            }
        }
        var cur1 = ConstPtr((end).rawAddress - ((end.asUsize() and vector.align).toLong() * (PrimitiveLayouts.U8).strideBytes))
        check(((start).rawAddress.toULong() <= (cur1).rawAddress.toULong()) && ((cur1).rawAddress.toULong() <= (end).rawAddress.toULong()))
        val loopSize = Three.loopSize(vector)
        if (len >= loopSize) {
            while (((cur1).rawAddress.toULong() >= (ConstPtr((start).rawAddress + ((loopSize).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong())) {
                check(0 == (cur1.asUsize() and vector.align))
                cur1 = ConstPtr((cur1).rawAddress - ((loopSize).toLong() * (PrimitiveLayouts.U8).strideBytes))
                val a = vector.loadAligned(cur1)
                val b = vector.loadAligned(ConstPtr((cur1).rawAddress + ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes)))
                val eqa1 = this.v1.cmpeq(a)
                val eqb1 = this.v1.cmpeq(b)
                val eqa2 = this.v2.cmpeq(a)
                val eqb2 = this.v2.cmpeq(b)
                val eqa3 = this.v3.cmpeq(a)
                val eqb3 = this.v3.cmpeq(b)
                val or1 = eqa1.or(eqb1)
                val or2 = eqa2.or(eqb2)
                val or3 = eqa3.or(eqb3)
                val or4 = or1.or(or2)
                val or5 = or3.or(or4)
                if (or5.movemaskWillHaveNonZero()) {
                    val mask = eqb1.movemask().or(eqb2.movemask()).or(eqb3.movemask())
                    if (mask.hasNonZero()) {
                        return ConstPtr((ConstPtr((cur1).rawAddress + ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress + ((topos(mask)).toLong() * (PrimitiveLayouts.U8).strideBytes))
                    }
                    val mask1 = eqa1.movemask().or(eqa2.movemask()).or(eqa3.movemask())
                    check(mask1.hasNonZero())
                    return ConstPtr((cur1).rawAddress + ((topos(mask1)).toLong() * (PrimitiveLayouts.U8).strideBytes))
                }
            }
        }
        while (((cur1).rawAddress.toULong() >= (ConstPtr((start).rawAddress + ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))).rawAddress.toULong())) {
            check(cur1.distance(start) >= vector.bytes)
            cur1 = ConstPtr((cur1).rawAddress - ((vector.bytes).toLong() * (PrimitiveLayouts.U8).strideBytes))
            when (val matchVal1 = this.searchChunk(vector, cur1, topos)) {
                null -> {}
                else -> {
                    val cur2 = matchVal1
                    return cur2
                }
            }
        }
        if (((cur1).rawAddress.toULong() > (start).rawAddress.toULong())) {
            check(cur1.distance(start) < vector.bytes)
            return this.searchChunk(vector, start, topos)
        }
        return null
    }

    /**
     * Search `V.BYTES` starting at `cur` via an unaligned load.
     *
     * `maskToOffset` should be a function that converts a `movemask` to
     * an offset such that `cur.add(offset)` corresponds to a pointer to the
     * match location if one is found. Generally it is expected to use either
     * `maskToFirstOffset` or `maskToLastOffset`, depending on whether
     * one is implementing a forward or reverse search, respectively.
     *
     * # Safety
     *
     * `cur` must be a valid pointer and it must be valid to do an unaligned
     * load of size `V.BYTES` at `cur`.
     */
    public open fun searchChunk(vector: VectorSpec<V, M>, cur: ConstPtr, maskToOffset: (M) -> Int): ConstPtr? {
        val chunk = vector.loadUnaligned(cur)
        val eq1 = this.v1.cmpeq(chunk)
        val eq2 = this.v2.cmpeq(chunk)
        val eq3 = this.v3.cmpeq(chunk)
        val mask = eq1.or(eq2).or(eq3).movemask()
        return if (mask.hasNonZero()) {
            val mask1 = eq1.movemask()
            val mask2 = eq2.movemask()
            val mask3 = eq3.movemask()
            ConstPtr((cur).rawAddress + ((maskToOffset(mask1.or(mask2).or(mask3))).toLong() * (PrimitiveLayouts.U8).strideBytes))
        } else {
            null
        }
    }

    public companion object {
        public fun <V : Vector<V, M>, M : MoveMask<M>> typeLayout(typeLayoutV: TypeLayout<V>): TypeLayout<Three<V, M>> =
            object : TypeLayout<Three<V, M>> {
                override val alignBytes: Long = listOf(1L, typeLayoutV.alignBytes).max()
                private val off3: Long = alignUpBytes(3L, typeLayoutV.alignBytes)
                private val off4: Long = alignUpBytes((off3 + typeLayoutV.sizeBytes), typeLayoutV.alignBytes)
                private val off5: Long = alignUpBytes((off4 + typeLayoutV.sizeBytes), typeLayoutV.alignBytes)
                override val sizeBytes: Long = alignUpBytes((off5 + typeLayoutV.sizeBytes), alignBytes)
                override fun readNative(addr: Long): Three<V, M> =
                    Three(
                        (PrimitiveLayouts.U8).readNative(addr),
                        (PrimitiveLayouts.U8).readNative(addr + 1L),
                        (PrimitiveLayouts.U8).readNative(addr + 2L),
                        (typeLayoutV).readNative(addr + off3),
                        (typeLayoutV).readNative(addr + off4),
                        (typeLayoutV).readNative(addr + off5),
                    )
                override fun writeNative(addr: Long, value: Three<V, M>) {
                    (PrimitiveLayouts.U8).writeNative(addr, value.s1)
                    (PrimitiveLayouts.U8).writeNative(addr + 1L, value.s2)
                    (PrimitiveLayouts.U8).writeNative(addr + 2L, value.s3)
                    (typeLayoutV).writeNative(addr + off3, value.v1)
                    (typeLayoutV).writeNative(addr + off4, value.v2)
                    (typeLayoutV).writeNative(addr + off5, value.v3)
                }
                override fun readBytes(buf: ByteArray, offset: Int): Three<V, M> =
                    Three(
                        (PrimitiveLayouts.U8).readBytes(buf, offset),
                        (PrimitiveLayouts.U8).readBytes(buf, offset + 1),
                        (PrimitiveLayouts.U8).readBytes(buf, offset + 2),
                        (typeLayoutV).readBytes(buf, offset + off3.toInt()),
                        (typeLayoutV).readBytes(buf, offset + off4.toInt()),
                        (typeLayoutV).readBytes(buf, offset + off5.toInt()),
                    )
                override fun writeBytes(buf: ByteArray, offset: Int, value: Three<V, M>) {
                    (PrimitiveLayouts.U8).writeBytes(buf, offset, value.s1)
                    (PrimitiveLayouts.U8).writeBytes(buf, offset + 1, value.s2)
                    (PrimitiveLayouts.U8).writeBytes(buf, offset + 2, value.s3)
                    (typeLayoutV).writeBytes(buf, offset + off3.toInt(), value.v1)
                    (typeLayoutV).writeBytes(buf, offset + off4.toInt(), value.v2)
                    (typeLayoutV).writeBytes(buf, offset + off5.toInt(), value.v3)
                }
            }

        /**
         * The number of bytes we examine per each iteration of our search loop.
         */
        public fun <V : Vector<V, M>, M : MoveMask<M>> loopSize(vector: VectorSpec<V, M>): Int = 2 * vector.bytes

        /**
         * Create a new searcher that finds occurrences of the byte given.
         */
        public fun <V : Vector<V, M>, M : MoveMask<M>> new(vector: VectorSpec<V, M>, needle1: UByte, needle2: UByte, needle3: UByte): Three<V, M> =
            Three(s1 = needle1, s2 = needle2, s3 = needle3, v1 = vector.splat(needle1), v2 = vector.splat(needle2), v3 = vector.splat(needle3))
    }
}

/**
 * An iterator over all occurrences of a set of bytes in a haystack.
 *
 * This iterator implements the routines necessary to provide a
 * `DoubleEndedIterator` impl, which means it can also be used to find
 * occurrences in reverse order.
 *
 * The scope parameters are as follows:
 *
 * * `h` refers to the scope of the haystack being searched.
 *
 * This type is intended to be used to implement all iterators for the
 * `memchr` family of functions. It handles a tiny bit of marginally tricky
 * raw pointer math, but otherwise expects the caller to provide `findRaw`
 * and `rfindRaw` routines for each call of `next` and `nextBack`,
 * respectively.
 */
internal open class Iter internal constructor(
    originalStartCtorArg: ConstPtr,
    startCtorArg: ConstPtr,
    endCtorArg: ConstPtr,
    /**
     * A marker for tracking the scope of the start/curStart/curEnd
     * pointers above, which all point into the haystack.
     */
    public var haystack: Unit,
) {
    /**
     * The original starting point into the haystack. We use this to convert
     * pointers to offsets.
     */
    public var originalStart: ConstPtr = originalStartCtorArg
        internal set

    /**
     * The current starting point into the haystack. That is, where the next
     * search will begin.
     */
    public var start: ConstPtr = startCtorArg
        internal set

    /**
     * The current ending point into the haystack. That is, where the next
     * reverse search will begin.
     */
    public var end: ConstPtr = endCtorArg
        internal set

    public open fun clone(): Iter = Iter(originalStart, start, end, haystack)

    // SAFETY: Iter contains no shared references to anything that performs any
    // interior mutations. Also, the scope guarantees that Iter will not outlive
    // the haystack.

    // SAFETY: Iter perform no interior mutations, therefore no explicit
    // synchronization is necessary. Also, the scope guarantees that Iter will
    // not outlive the haystack.

    /**
     * Returns the next occurrence in the forward direction.
     *
     * # Safety
     *
     * Callers must ensure that if a pointer is returned from the closure
     * provided, then it must be greater than or equal to the start pointer
     * and less than the end pointer.
     */
    public open fun next(findRaw: (ConstPtr, ConstPtr) -> ConstPtr?): Int? {
        // SAFETY: Pointers are derived directly from the same &[u8] haystack.
        // We only ever modify start/end corresponding to a matching offset
        // found between start and end. Thus all changes to start/end maintain
        // our safety requirements.
        //
        // The only other assumption we rely on is that the pointer returned
        // by `findRaw` satisfies `self.start <= found<self.end`, and that
        // safety contract is forwarded to the caller.
        val found = (findRaw(this.start, this.end) ?: return null)
        val result = found.distance(this.originalStart)
        this.start = found.add(1)
        return result
    }

    /**
     * Returns the number of remaining elements in this iterator.
     */
    public open fun count(countRaw: (ConstPtr, ConstPtr) -> Int): Int {
        // SAFETY: Pointers are derived directly from the same &[u8] haystack.
        // We only ever modify start/end corresponding to a matching offset
        // found between start and end. Thus all changes to start/end maintain
        // our safety requirements.
        return countRaw(this.start, this.end)
    }

    /**
     * Returns the next occurrence in reverse.
     *
     * # Safety
     *
     * Callers must ensure that if a pointer is returned from the closure
     * provided, then it must be greater than or equal to the start pointer
     * and less than the end pointer.
     */
    public open fun nextBack(rfindRaw: (ConstPtr, ConstPtr) -> ConstPtr?): Int? {
        // SAFETY: Pointers are derived directly from the same &[u8] haystack.
        // We only ever modify start/end corresponding to a matching offset
        // found between start and end. Thus all changes to start/end maintain
        // our safety requirements.
        //
        // The only other assumption we rely on is that the pointer returned
        // by `rfindRaw` satisfies `self.start <= found<self.end`, and that
        // safety contract is forwarded to the caller.
        val found = (rfindRaw(this.start, this.end) ?: return null)
        val result = found.distance(this.originalStart)
        this.end = found
        return result
    }

    /**
     * Provides an implementation of `Iterator.sizeHint`.
     */
    internal open fun sizeHint(): SizeHint {
        val remaining = (this.end.rawAddress - this.start.rawAddress).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
        return SizeHint(0, remaining)
    }

    public companion object {
        public operator fun invoke(
            originalStart: ConstPtr,
            start: ConstPtr,
            end: ConstPtr,
            haystack: Unit,
        ): Iter = Iter(
            originalStartCtorArg = originalStart,
            startCtorArg = start,
            endCtorArg = end,
            haystack = haystack,
        )

        /**
         * Create a new generic memchr iterator.
         */
        public fun new(haystack: List<UByte>): Iter {
            val (start, end) = haystack.toSinglePtrRange()
            return Iter(originalStart = start, start = start, end = end, haystack = Unit)
        }
    }
}

/**
 * Search a slice using a function that operates on raw pointers.
 *
 * Given a function to search a contiguous sequence of memory for the location
 * of a non-empty set of bytes, this will execute that search on a slice of
 * bytes. The pointer returned by the given function will be converted to an
 * offset relative to the starting point of the given slice. That is, if a
 * match is found, the offset returned by this routine is guaranteed to be a
 * valid index into `haystack`.
 *
 * Callers may use this for a forward or reverse search.
 *
 * # Safety
 *
 * Callers must ensure that if a pointer is returned by `findRaw`, then the
 * pointer must be greater than or equal to the starting pointer and less than
 * the end pointer.
 */
internal fun searchSliceWithRaw(haystack: List<UByte>, findRaw: (ConstPtr, ConstPtr) -> ConstPtr?): Int? {
    // SAFETY: We rely on `findRaw` to return a correct and valid pointer, but
    // otherwise, `start` and `end` are valid due to the guarantees provided by
    // a &[u8].
    val (start, end) = haystack.toSinglePtrRange()
    val found = (findRaw(start, end) ?: return null)
    return found.distance(start)
}

/**
 * Performs a forward byte-at-a-time loop until either `ptr >= endPtr` or
 * until `confirm(* ptr)` returns `true`. If the former occurs, then `None` is
 * returned. If the latter occurs, then the pointer at which `confirm` returns
 * `true` is returned.
 *
 * # Safety
 *
 * Callers must provide valid pointers and they must satisfy `startPtr <=
 * ptr`and`ptr <= endPtr`.
 */
internal fun fwdByteByByte(start: ConstPtr, end: ConstPtr, confirm: (UByte) -> Boolean): ConstPtr? {
    check(((start).rawAddress.toULong() <= (end).rawAddress.toULong()))
    var ptr = start
    while (((ptr).rawAddress.toULong() < (end).rawAddress.toULong())) {
        if (confirm((PrimitiveLayouts.U8).readNative((ptr).rawAddress))) {
            return ptr
        }
        ptr = ConstPtr((ptr).rawAddress + ((1).toLong() * (PrimitiveLayouts.U8).strideBytes))
    }
    return null
}

/**
 * Performs a reverse byte-at-a-time loop until either `ptr<startPtr` or
 * until `confirm(* ptr)` returns `true`. If the former occurs, then `None` is
 * returned. If the latter occurs, then the pointer at which `confirm` returns
 * `true` is returned.
 *
 * # Safety
 *
 * Callers must provide valid pointers and they must satisfy `startPtr <=
 * ptr`and`ptr <= endPtr`.
 */
internal fun revByteByByte(start: ConstPtr, end: ConstPtr, confirm: (UByte) -> Boolean): ConstPtr? {
    check(((start).rawAddress.toULong() <= (end).rawAddress.toULong()))
    var ptr = end
    while (((ptr).rawAddress.toULong() > (start).rawAddress.toULong())) {
        ptr = ConstPtr((ptr).rawAddress + ((-1).toLong() * (PrimitiveLayouts.U8).strideBytes))
        if (confirm((PrimitiveLayouts.U8).readNative((ptr).rawAddress))) {
            return ptr
        }
    }
    return null
}

/**
 * Performs a forward byte-at-a-time loop until `ptr >= endPtr` and returns
 * the number of times `confirm(* ptr)` returns `true`.
 *
 * # Safety
 *
 * Callers must provide valid pointers and they must satisfy `startPtr <=
 * ptr`and`ptr <= endPtr`.
 */
internal fun countByteByByte(start: ConstPtr, end: ConstPtr, confirm: (UByte) -> Boolean): Int {
    check(((start).rawAddress.toULong() <= (end).rawAddress.toULong()))
    var ptr = start
    var count = 0
    while (((ptr).rawAddress.toULong() < (end).rawAddress.toULong())) {
        if (confirm((PrimitiveLayouts.U8).readNative((ptr).rawAddress))) {
            count += 1
        }
        ptr = ConstPtr((ptr).rawAddress + ((1).toLong() * (PrimitiveLayouts.U8).strideBytes))
    }
    return count
}
