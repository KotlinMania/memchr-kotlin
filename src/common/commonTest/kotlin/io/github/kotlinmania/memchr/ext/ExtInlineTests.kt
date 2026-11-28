// port-lint: tests ext.rs
package io.github.kotlinmania.memchr.ext

/**
 * A trait for adding some helper routines to raw bytes.
 */
internal interface Byte {
    /**
     * Converts this byte to a `char` if it's ASCII. Otherwise panics.
     */
    public fun toChar(): Char
}

internal fun UByte.toChar(): Char {
    check(this <= 0x7Fu)
    return this.toInt().toChar()
}
