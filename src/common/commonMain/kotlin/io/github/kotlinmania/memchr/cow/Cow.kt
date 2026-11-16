// port-lint: source cow.rs
package io.github.kotlinmania.memchr.cow

import io.github.kotlinmania.memchr.arch.all.normalizeUByteList

/**
 * A specialized copy-on-write byte string.
 *
 * The purpose of this type is to permit usage of a "borrowed or owned
 * byte string" in a way that keeps std/no-std compatibility. That is, in
 * no-std/alloc mode, this type devolves into a simple &[u8] with no owned
 * variant available. We can't just use a plain Cow because Cow is not in
 * core.
 */
public class CowBytes(
    public var value: Imp,
) {
    public fun deref(): List<UByte> = this.asSlice()

    /**
     * Return a borrowed byte string, regardless of whether this is an owned
     * or borrowed byte string internally.
     */
    internal fun asSlice(): List<UByte> = this.value.asSlice()

    /**
     * Return an owned version of this copy-on-write byte string.
     *
     * If this is already an owned byte string internally, then this is a
     * no-op. Otherwise, the internal byte string is copied.
     */
    internal fun intoOwned(): CowBytes =
        when (val matchVal = this.value) {
            is Imp.Borrowed -> CowBytes.newOwned(matchVal.value.toList())
            is Imp.Owned -> CowBytes.newOwned(matchVal.value)
        }

    public companion object {
        /**
         * Create a new borrowed CowBytes.
         */
        internal fun new(bytes: List<UByte>): CowBytes = CowBytes(Imp.new(bytes.normalizeUByteList()))

        /**
         * Create a new owned CowBytes.
         */
        internal fun newOwned(bytes: List<UByte>): CowBytes = CowBytes(Imp.Owned(bytes.normalizeUByteList()))
    }
}

// N.B. We don't use alloc.borrow.Cow here since we can get away with a
// Holder<[u8]> for our use case, which is 1/3 smaller than the Vec<u8> that
// a Cow<[u8]> would use.
public sealed class Imp {
    public data class Borrowed(public var value: List<UByte>) : Imp()
    public data class Owned(public var value: List<UByte>) : Imp()

    public fun asSlice(): List<UByte> =
        when (this) {
            is Imp.Owned -> {
                val (x) = this
                x
            }
            is Imp.Borrowed -> {
                val (x1) = this
                x1
            }
        }

    public companion object {
        public fun new(bytes: List<UByte>): Imp = Imp.Borrowed(bytes.normalizeUByteList())
    }
}
