package io.github.kotlinmania.memchr

/**
 * Bounds on the remaining length of a `memchr` or `memmem` iterator,
 * corresponding to Rust's `(usize, Option<usize>)` `Iterator::size_hint()` return value.
 */
public data class SizeHint(
    public val lower: Int,
    public val upper: Int?,
)
