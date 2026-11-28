package io.github.kotlinmania.memchr.arch.all

import io.github.kotlinmania.memchr.normalizeUByteList
import io.github.kotlinmania.rustlang.core.mem.PrimitiveLayouts
import io.github.kotlinmania.rustlang.core.ptr.ConstPtr
import io.github.kotlinmania.rustlang.core.slice.asPtr

/**
 * Returns true if and only if `needle` is a prefix of `haystack`.
 *
 * This uses a latency optimized variant of `memcmp` internally which *might*
 * make this faster for very short strings.
 *
 * # Inlining
 *
 * This routine is marked `inline(always)`. If you want to call this function
 * in a way that is not always inlined, you'll need to wrap a call to it in
 * another function that is marked as `inline(never)` or just `inline`.
 */
public fun isPrefix(haystack: List<UByte>, needle: List<UByte>): Boolean {
    val h = haystack.normalizeUByteList()
    val n = needle.normalizeUByteList()
    return n.size <= h.size && isEqual(h.subList(0, n.size), n)
}

/**
 * Returns true if and only if `needle` is a suffix of `haystack`.
 *
 * This uses a latency optimized variant of `memcmp` internally which *might*
 * make this faster for very short strings.
 *
 * # Inlining
 *
 * This routine is marked `inline(always)`. If you want to call this function
 * in a way that is not always inlined, you'll need to wrap a call to it in
 * another function that is marked as `inline(never)` or just `inline`.
 */
public fun isSuffix(haystack: List<UByte>, needle: List<UByte>): Boolean {
    val h = haystack.normalizeUByteList()
    val n = needle.normalizeUByteList()
    return n.size <= h.size && isEqual(h.subList(h.size - n.size, h.size), n)
}

/**
 * Compare corresponding bytes in `x` and `y` for equality.
 *
 * That is, this returns true if and only if `x.len() == y.len()` and
 * `x[i] == y[i]` for all `0 <= i<x.len()`.
 *
 * # Inlining
 *
 * This routine is marked `inline(always)`. If you want to call this function
 * in a way that is not always inlined, you'll need to wrap a call to it in
 * another function that is marked as `inline(never)` or just `inline`.
 *
 * # Motivation
 *
 * Why not use slice equality instead? Well, slice equality usually results in
 * a call out to the current platform's `libc` which might not be inlineable
 * or have other overhead. This routine isn't guaranteed to be a win, but it
 * might be in some cases.
 */
public fun isEqual(x: List<UByte>, y: List<UByte>): Boolean {
    val nx = x.normalizeUByteList()
    val ny = y.normalizeUByteList()
    if (nx.size != ny.size) {
        return false
    }
    // SAFETY: Our pointers are derived directly from borrowed slices which
    // uphold all of our safety guarantees except for length. We account for
    // length with the check above.
    return isEqualRaw(nx.asPtr(), ny.asPtr(), nx.size)
}

/**
 * Compare `n` bytes at the given pointers for equality.
 *
 * This returns true if and only if `* x.add(i) == * y.add(i)` for all
 * `0 <= i<n`.
 *
 * # Inlining
 *
 * This routine is marked `inline(always)`. If you want to call this function
 * in a way that is not always inlined, you'll need to wrap a call to it in
 * another function that is marked as `inline(never)` or just `inline`.
 *
 * # Motivation
 *
 * Why not use slice equality instead? Well, slice equality usually results in
 * a call out to the current platform's `libc` which might not be inlineable
 * or have other overhead. This routine isn't guaranteed to be a win, but it
 * might be in some cases.
 *
 * # Safety
 *
 * * Both `x` and `y` must be valid for reads of up to `n` bytes.
 * * Both `x` and `y` must point to an initialized value.
 * * Both `x` and `y` must each point to an allocated object and
 * must either be in bounds or at most one byte past the end of the
 * allocated object. `x` and `y` do not need to point to the same allocated
 * object, but they may.
 * * Both `x` and `y` must be _derived from_ a pointer to their respective
 * allocated objects.
 * * The distance between `x` and `x + n` must not overflow `Long`. Similarly
 * for `y` and `y + n`.
 * * The distance being in bounds must not rely on "wrapping around" the
 * address space.
 */
public fun isEqualRaw(x: ConstPtr, y: ConstPtr, n: Int): Boolean {
    var x1 = x
    var y1 = y
    var n1 = n
    // When we have 4 or more bytes to compare, then proceed in chunks of 4 at
    // a time using unaligned loads.
    //
    // Also, why do 4 byte loads instead of, say, 8 byte loads? The reason is
    // that this particular version of memcmp is likely to be called with tiny
    // needles. That means that if we do 8 byte loads, then a higher proportion
    // of memcmp calls will use the slower variant above. With that said, this
    // is a hypothesis and is only loosely supported by benchmarks. There's
    // likely some improvement that could be made here. The main thing here
    // though is to optimize for latency, not throughput.
    // SAFETY: The caller is responsible for ensuring the pointers we get are
    // valid and readable for at least `n` bytes. We also do unaligned loads,
    // so there's no need to ensure we're aligned. (This is justified by this
    // routine being specifically for short strings.)
    while (n1 >= 4) {
        val vx = (PrimitiveLayouts.U32).readNative((ConstPtr((x1).rawAddress)).rawAddress)
        val vy = (PrimitiveLayouts.U32).readNative((ConstPtr((y1).rawAddress)).rawAddress)
        if (vx != vy) {
            return false
        }
        x1 = ConstPtr((x1).rawAddress + ((4).toLong() * (PrimitiveLayouts.U8).strideBytes))
        y1 = ConstPtr((y1).rawAddress + ((4).toLong() * (PrimitiveLayouts.U8).strideBytes))
        n1 -= 4
    }
    // If we don't have enough bytes to do 4-byte at a time loads, then
    // do partial loads. Note that I used to have a byte-at-a-time
    // loop here and that turned out to be quite a bit slower for the
    // memmem/pathological/defeat-simple-vector-alphabet benchmark.
    if (n1 >= 2) {
        val vx1 = (PrimitiveLayouts.U16).readNative((ConstPtr((x1).rawAddress)).rawAddress)
        val vy1 = (PrimitiveLayouts.U16).readNative((ConstPtr((y1).rawAddress)).rawAddress)
        if (vx1 != vy1) {
            return false
        }
        x1 = ConstPtr((x1).rawAddress + ((2).toLong() * (PrimitiveLayouts.U8).strideBytes))
        y1 = ConstPtr((y1).rawAddress + ((2).toLong() * (PrimitiveLayouts.U8).strideBytes))
        n1 -= 2
    }
    if (n1 > 0) {
        if ((PrimitiveLayouts.U8).readNative((x1).rawAddress) != (PrimitiveLayouts.U8).readNative((y1).rawAddress)) {
            return false
        }
    }
    return true
}
