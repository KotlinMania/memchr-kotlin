// port-lint: source vector.rs
package io.github.kotlinmania.memchr.vector

import io.github.kotlinmania.rustlang.core.mem.PrimitiveLayouts
import io.github.kotlinmania.rustlang.core.mem.TypeLayout
import io.github.kotlinmania.rustlang.core.num.rustLeadingZeros
import io.github.kotlinmania.rustlang.core.num.rustTrailingZeros
import io.github.kotlinmania.rustlang.core.ptr.ConstPtr

/**
 * A trait for describing vector operations used by vectorized searchers.
 *
 * The trait is highly constrained to low level vector operations needed.
 * In general, it was invented mostly to be generic over x86's __m128i and
 * __m256i types. At time of writing, it also supports wasm and aarch64
 * 128-bit vector types as well.
 *
 * # Safety
 *
 * All methods are not safe since they are intended to be implemented using
 * vendor intrinsics, which are also not safe. Callers must ensure that the
 * appropriate target features are enabled in the calling function, and that
 * the current CPU supports them. All implementations should avoid marking the
 * routines with @targetFeature and instead mark them as @inline(always)
 * to ensure they get appropriately inlined. (inline(always) cannot be used
 * with targetFeature.)
 */
internal interface Vector<T, out Mask : MoveMask<*>> {
    /**
     * The number of bytes in the vector. That is, this is the size of the
     * vector in memory.
     */
    public val BYTES: Int

    /**
     * The bits that must be zero in order for a `* const UByte` pointer to be
     * correctly aligned to read vector values.
     */
    public val ALIGN: Int

    /**
     * Create a vector with 8-bit lanes with the given byte repeated into each
     * lane.
     */
    public fun splat(byte: UByte): T

    /**
     * Read a vector-size number of bytes from the given pointer. The pointer
     * must be aligned to the size of the vector.
     *
     * # Safety
     *
     * Callers must guarantee that at least `BYTES` bytes are readable from
     * `data` and that `data` is aligned to a `BYTES` boundary.
     */
    public fun loadAligned(data: ConstPtr): T

    /**
     * Read a vector-size number of bytes from the given pointer. The pointer
     * does not need to be aligned.
     *
     * # Safety
     *
     * Callers must guarantee that at least `BYTES` bytes are readable from
     * `data`.
     */
    public fun loadUnaligned(data: ConstPtr): T

    /**
     * _mm_movemask_epi8 or _mm256_movemask_epi8
     */
    public fun movemask(): Mask

    /**
     * _mm_cmpeq_epi8 or _mm256_cmpeq_epi8
     */
    public fun cmpeq(vector2: T): T

    /**
     * _mm_and_si128 or _mm256_and_si256
     */
    public fun and(vector2: T): T

    /**
     * _mm_or or _mm256_or_si256
     */
    public fun or(vector2: T): T

    /**
     * Returns true if and only if `Self.movemask` would return a mask that
     * contains at least one non-zero bit.
     */
    public fun movemaskWillHaveNonZero(): Boolean = this.movemask().hasNonZero()
}

internal interface VectorSpec<V : Vector<V, M>, M : MoveMask<M>> {
    val bytes: Int
    val align: Int
    fun splat(byte: UByte): V
    fun loadAligned(data: ConstPtr): V
    fun loadUnaligned(data: ConstPtr): V
    fun maskAllZerosExceptLeastSignificant(n: Int): M
}

/**
 * A trait that abstracts over a vector-to-scalar operation called
 * "move mask."
 *
 * On x86-64, this is `_mm_movemask_epi8` for SSE2 and `_mm256_movemask_epi8`
 * for AVX2. It takes a vector of `UByte` lanes and returns a scalar where the
 * `i`th bit is set if and only if the most significant bit in the `i`th lane
 * of the vector is set. The simd128 ISA for wasm32 also supports this
 * exact same operation natively.
 *
 * ... But aarch64 doesn't. So we have to fake it with more instructions and
 * a slightly different representation. We could do extra work to unify the
 * representations, but then would require additional costs in the hot path
 * for `memchr` and `packedpair`. So instead, we abstraction over the specific
 * representation with this trait and define the operations we actually need.
 */
internal interface MoveMask<T> {
    /**
     * Return a mask that is all zeros except for the least significant `n`
     * lanes in a corresponding vector.
     */
    public fun allZerosExceptLeastSignificant(n: Int): T

    /**
     * Returns true if and only if this mask has a a non-zero bit anywhere.
     */
    public fun hasNonZero(): Boolean

    /**
     * Returns the number of bits set to 1 in this mask.
     */
    public fun countOnes(): Int

    /**
     * Does a bitwise `and` operation between `self` and `other`.
     */
    public fun and(other: T): T

    /**
     * Does a bitwise `or` operation between `self` and `other`.
     */
    public fun or(other: T): T

    /**
     * Returns a mask that is equivalent to `self` but with the least
     * significant 1-bit set to 0.
     */
    public fun clearLeastSignificantBit(): T

    /**
     * Returns the offset of the first non-zero lane this mask represents.
     */
    public fun firstOffset(): Int

    /**
     * Returns the offset of the last non-zero lane this mask represents.
     */
    public fun lastOffset(): Int

    public companion object {
        public fun allZerosExceptLeastSignificant(n: Int): SensibleMoveMask = SensibleMoveMask.allZerosExceptLeastSignificant(n)
    }
}

/**
 * This is a "sensible" movemask implementation where each bit represents
 * whether the most significant bit is set in each corresponding lane of a
 * vector. This is used on x86-64 and wasm, but such a mask is more expensive
 * to get on aarch64 so we use something a little different.
 *
 * We call this "sensible" because this is what we get using native sse/avx
 * movemask instructions. But neon has no such native equivalent.
 */
internal open class SensibleMoveMask(
    public var value: UInt,
) : MoveMask<SensibleMoveMask> {
    public var field0: UInt
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): SensibleMoveMask = SensibleMoveMask(value)

    /**
     * Get the mask in a form suitable for computing offsets.
     *
     * Basically, this normalizes to little endian. On big endian, this swaps
     * the bytes.
     */
    public open fun getForOffset(): UInt = this.value

    public override fun allZerosExceptLeastSignificant(n: Int): SensibleMoveMask =
        Companion.allZerosExceptLeastSignificant(n)

    public override fun hasNonZero(): Boolean = this.value != 0u

    public override fun countOnes(): Int = this.value.countOneBits()

    public override fun and(other: SensibleMoveMask): SensibleMoveMask = SensibleMoveMask(this.value and other.value)

    public override fun or(other: SensibleMoveMask): SensibleMoveMask = SensibleMoveMask(this.value or other.value)

    public override fun clearLeastSignificantBit(): SensibleMoveMask = SensibleMoveMask(this.value and (this.value - 1u))

    public override fun firstOffset(): Int {
        // We are dealing with little endian here (and if we aren't, we swap
        // the bytes so we are in practice), where the most significant byte
        // is at a higher address. That means the least significant bit that
        // is set corresponds to the position of our first matching byte.
        // That position corresponds to the number of zeros after the least
        // significant bit.
        return rustTrailingZeros(this.getForOffset()).toInt()
    }

    public override fun lastOffset(): Int {
        // We are dealing with little endian here (and if we aren't, we swap
        // the bytes so we are in practice), where the most significant byte is
        // at a higher address. That means the most significant bit that is set
        // corresponds to the position of our last matching byte. The position
        // from the end of the mask is therefore the number of leading zeros
        // in a 32 bit integer, and the position from the start of the mask is
        // therefore 32 - (leading zeros) - 1.
        return 32 - rustLeadingZeros(this.getForOffset()).toInt() - 1
    }

    public companion object {
        public fun typeLayout(): TypeLayout<SensibleMoveMask> =
            object : TypeLayout<SensibleMoveMask> {
                override val alignBytes: Long = 4L
                override val sizeBytes: Long = 4L
                override fun readNative(addr: Long): SensibleMoveMask =
                    SensibleMoveMask(
                        (PrimitiveLayouts.U32).readNative(addr),
                    )
                override fun writeNative(addr: Long, value: SensibleMoveMask) {
                    (PrimitiveLayouts.U32).writeNative(addr, value.value)
                }
                override fun readBytes(buf: ByteArray, offset: Int): SensibleMoveMask =
                    SensibleMoveMask(
                        (PrimitiveLayouts.U32).readBytes(buf, offset),
                    )
                override fun writeBytes(buf: ByteArray, offset: Int, value: SensibleMoveMask) {
                    (PrimitiveLayouts.U32).writeBytes(buf, offset, value.value)
                }
            }

        public fun allZerosExceptLeastSignificant(n: Int): SensibleMoveMask {
            check(n < 32)
            return SensibleMoveMask(((1u shl n) - 1u).inv())
        }
    }
}
