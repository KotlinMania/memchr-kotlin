// port-lint: source tests/substring/naive.rs
package io.github.kotlinmania.memchr.tests.substring.naive

// This module defines "naive" implementations of substring search.
//
// These are sometimes useful to compare with "real" substring implementations.
// The idea is that they are so simple that they are unlikely to be incorrect.

/**
 * Naively search forwards for the given needle in the given haystack.
 */
public fun find(haystack: List<UByte>, needle: List<UByte>): Int? {
    val end = ((((haystack.size).toLong() - (needle.size).toLong()).takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt())?.let({ i -> i + 1 }) ?: 0)
    for (i in 0 until end) {
        if (needle == ((haystack).subList(i, i + needle.size))) {
            return i
        }
    }
    return null
}

/**
 * Naively search in reverse for the given needle in the given haystack.
 */
public fun rfind(haystack: List<UByte>, needle: List<UByte>): Int? {
    val end = ((((haystack.size).toLong() - (needle.size).toLong()).takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt())?.let({ i -> i + 1 }) ?: 0)
    for (i in (end - 1) downTo 0) {
        if (needle == ((haystack).subList(i, i + needle.size))) {
            return i
        }
    }
    return null
}
