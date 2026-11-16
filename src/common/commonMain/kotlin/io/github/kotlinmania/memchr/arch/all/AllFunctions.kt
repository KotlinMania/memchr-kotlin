package io.github.kotlinmania.memchr.arch.all

/**
 * Returns true if and only if `needle` is a prefix of `haystack`.
 *
 * This uses a latency optimized variant of `memcmp` internally which *might*
 * make this faster for very short strings.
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
 */
public fun isSuffix(haystack: List<UByte>, needle: List<UByte>): Boolean {
    val h = haystack.normalizeUByteList()
    val n = needle.normalizeUByteList()
    return n.size <= h.size && isEqual(h.subList(h.size - n.size, h.size), n)
}

/**
 * Compare corresponding bytes in `x` and `y` for equality.
 *
 * That is, this returns true if and only if `x.size == y.size` and
 * `x[i] == y[i]` for all `0 <= i < x.size`.
 */
public fun isEqual(x: List<UByte>, y: List<UByte>): Boolean {
    val xs = x.normalizeUByteList()
    val ys = y.normalizeUByteList()
    if (xs.size != ys.size) {
        return false
    }
    var i = 0
    val len = xs.size
    while (i < len) {
        if (xs[i] != ys[i]) {
            return false
        }
        i += 1
    }
    return true
}

internal fun List<UByte>.normalizeUByteList(): List<UByte> {
    if (this.isEmpty()) return this
    val raw: List<Any?> = this
    if (raw[0] is UByte) return this
    return List(raw.size) { i ->
        when (val elem = raw[i]) {
            is UByte -> elem
            is Number -> elem.toByte().toUByte()
            else -> throw IllegalArgumentException("Expected UByte or Number byte element, got $elem")
        }
    }
}
