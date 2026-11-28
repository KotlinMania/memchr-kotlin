// port-lint: source ext.rs
package io.github.kotlinmania.memchr.ext

import io.github.kotlinmania.rustlang.core.mem.PrimitiveLayouts
import io.github.kotlinmania.rustlang.core.mem.TypeLayout
import io.github.kotlinmania.rustlang.core.ptr.ConstPtr
import io.github.kotlinmania.rustlang.core.ptr.MutPtr

/**
 * A trait for adding some helper routines to pointers.
 */
internal interface Pointer<T> {
    /**
     * Returns the distance, in units of `T`, between `self` and `origin`.
     *
     * # Safety
     *
     * Same as `ptr.offsetFrom` in addition to `self >= origin`.
     */
    fun distance(origin: T): Int

    /**
     * Casts this pointer to `Int`.
     *
     * Callers should not convert the `Int` back to a pointer if at all
     * possible. (And if you believe it's necessary, open an issue to discuss
     * why. Otherwise, it has the potential to violate pointer provenance.)
     * The purpose of this function is just to be able to do arithmetic, i.e.,
     * computing offsets or alignments.
     */
    fun asUsize(): Int
}

internal fun ConstPtr.distance(origin: ConstPtr, typeLayoutT: TypeLayout<*> = PrimitiveLayouts.U8): Int {
    // Note: Replace with `ptr.subPtr` once stabilized.
    return (((this).rawAddress - (origin).rawAddress) / (typeLayoutT).strideBytes).toInt()
}

internal fun ConstPtr.asUsize(): Int = this.rawAddress.toInt()

internal fun MutPtr.distance(origin: MutPtr): Int = (ConstPtr(this.rawAddress, this.rawMeta)).distance(ConstPtr(origin.rawAddress, origin.rawMeta))

internal fun MutPtr.asUsize(): Int = (ConstPtr(this.rawAddress, this.rawMeta)).asUsize()
