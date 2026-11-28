// port-lint: source cow.rs
package io.github.kotlinmania.memchr.cow

/**
 * A specialized copy-on-write byte string.
 *
 * The purpose of this type is to permit usage of a "borrowed or owned
 * byte string" in a way that keeps std/no-std compatibility. That is, in
 * no-std/alloc mode, this type devolves into a simple &[u8] with no owned
 * variant available. We can't just use a plain Cow because Cow is not in
 * core.
 */
internal open class CowBytes(
    internal var value: Imp,
) {
    internal var field0: Imp
        get() = value
        set(v) {
            value = v
        }

    internal open fun clone(): CowBytes = CowBytes(value)

    internal open fun deref(): List<UByte> = this.asSlice()

    /**
     * Return a borrowed byte string, regardless of whether this is an owned
     * or borrowed byte string internally.
     */
    internal open fun asSlice(): List<UByte> = this.value.asSlice()

    /**
     * Return an owned version of this copy-on-write byte string.
     *
     * If this is already an owned byte string internally, then this is a
     * no-op. Otherwise, the internal byte string is copied.
     */
    internal open fun intoOwned(): CowBytes =
        when (val matchVal = this.value) {
            is Imp.Borrowed -> {
                val (b) = matchVal
                CowBytes.newOwned(b.toList())
            }
            is Imp.Owned -> {
                val (b1) = matchVal
                CowBytes.newOwned(b1.toList())
            }
        }

    internal companion object {
        /**
         * Create a new borrowed CowBytes.
         */
        internal fun new(bytes: List<UByte>): CowBytes = CowBytes(Imp.new(bytes))

        /**
         * Create a new owned CowBytes.
         */
        internal fun newOwned(bytes: List<UByte>): CowBytes = CowBytes(Imp.Owned(bytes))
    }
}

// N.B. We don't use alloc.borrow.Cow here since we can get away with a
// Holder<[u8]> for our use case, which is 1/3 smaller than the Vec<u8> that
// a Cow<[u8]> would use.
internal sealed class Imp {
    internal data class Borrowed(
        internal var value: List<UByte>,
    ) : Imp()
    internal data class Owned(
        internal var value: List<UByte>,
    ) : Imp()

    internal open fun asSlice(): List<UByte> =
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

    internal companion object {
        internal fun new(bytes: List<UByte>): Imp = Imp.Borrowed(bytes)
    }
}
