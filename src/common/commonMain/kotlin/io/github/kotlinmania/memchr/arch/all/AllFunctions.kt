package io.github.kotlinmania.memchr.arch.all

/**
 * Returns true if and only if `needle` is a prefix of `haystack`.
 *
 * This uses a latency optimized variant of `memcmp` internally which *might*
 * make this faster for very short strings.
 */
public fun isPrefix(haystack: List<UByte>, needle: List<UByte>): Boolean =
    needle.size <= haystack.size && isEqual(haystack.subList(0, needle.size), needle)

/**
 * Returns true if and only if `needle` is a suffix of `haystack`.
 *
 * This uses a latency optimized variant of `memcmp` internally which *might*
 * make this faster for very short strings.
 */
public fun isSuffix(haystack: List<UByte>, needle: List<UByte>): Boolean =
    needle.size <= haystack.size &&
        isEqual(haystack.subList(haystack.size - needle.size, haystack.size), needle)

/**
 * Compare corresponding bytes in `x` and `y` for equality.
 *
 * That is, this returns true if and only if `x.size == y.size` and
 * `x[i] == y[i]` for all `0 <= i < x.size`.
 */
public fun isEqual(x: List<UByte>, y: List<UByte>): Boolean {
    if (x.size != y.size) {
        return false
    }
    var i = 0
    val len = x.size
    while (i < len) {
        if (x[i] != y[i]) {
            return false
        }
        i += 1
    }
    return true
}
