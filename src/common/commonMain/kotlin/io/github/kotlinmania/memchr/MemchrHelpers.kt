@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.kotlinmania.memchr

import io.github.kotlinmania.rustlang.core.intrinsics.kmDealloc
import io.github.kotlinmania.rustlang.core.mem.PrimitiveLayouts
import io.github.kotlinmania.rustlang.core.ptr.ConstPtr
import io.github.kotlinmania.rustlang.core.slice.asPtr

/**
 * Normalizes Swift `[UInt8]` arrays bridged via Obj-C `NSArray<NSNumber *>` into true `UByte` elements.
 */
internal fun List<UByte>.normalizeUByteList(): List<UByte> {
    if (isEmpty()) return this
    val raw: List<*> = this
    var needsNormalization = false
    for (i in 0 until raw.size) {
        if (raw[i] !is UByte) {
            needsNormalization = true
            break
        }
    }
    if (!needsNormalization) return this
    return List(raw.size) { i ->
        when (val elem = raw[i]) {
            is UByte -> elem
            is Byte -> elem.toUByte()
            is Number -> elem.toInt().toUByte()
            else -> (elem as UByte)
        }
    }
}

internal fun List<UByte>.toSinglePtrRange(): Pair<ConstPtr, ConstPtr> {
    val normalized = normalizeUByteList()
    val start = normalized.asPtr()
    val end = ConstPtr(start.rawAddress + (normalized.size.toLong() * PrimitiveLayouts.U8.strideBytes))
    return Pair(start, end)
}

internal inline fun <R> List<UByte>.withSlicePtrRange(block: (ConstPtr, ConstPtr) -> R): R {
    val normalized = normalizeUByteList()
    if (normalized.isEmpty()) {
        val emptyPtr = ConstPtr(16L, 0L)
        return block(emptyPtr, emptyPtr)
    }
    val byteLen = normalized.size.toLong() * PrimitiveLayouts.U8.strideBytes
    val start = normalized.asPtr()
    val end = ConstPtr(start.rawAddress + byteLen)
    val result = block(start, end)
    kmDealloc(start.rawAddress, byteLen, 1L)
    return result
}

internal fun ConstPtr.add(offset: Int): ConstPtr =
    ConstPtr(rawAddress + (offset.toLong() * PrimitiveLayouts.U8.strideBytes))
