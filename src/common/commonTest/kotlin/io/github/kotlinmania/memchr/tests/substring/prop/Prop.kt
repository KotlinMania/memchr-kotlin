// port-lint: source tests/substring/prop.rs
package io.github.kotlinmania.memchr.tests.substring.prop

import io.github.kotlinmania.memchr.tests.substring.naive.find
import io.github.kotlinmania.memchr.tests.substring.naive.rfind
import io.github.kotlinmania.rustlang.core.num.rustSaturatingSub

// This module defines a few quickcheck properties for substring search.
//
// It also provides a forward and reverse macro for conveniently defining
// quickcheck tests that run these properties over any substring search
// implementation.

// Omitted quickcheck/rand property test items pending quickcheck-kotlin / rand-kotlin port (Hermes Kanban card 19971811).

/**
 * Check that every prefix of the given byte string is a substring.
 */
public fun prefixIsSubstring(bs: List<UByte>, search: (List<UByte>, List<UByte>) -> Int?): Boolean {
    for (i in 0 until rustSaturatingSub(bs.size, 1)) {
        val prefix = bs.subList(0, i)
        if (search(bs, prefix) == null) {
            return false
        }
    }
    return true
}

/**
 * Check that every suffix of the given byte string is a substring.
 */
public fun suffixIsSubstring(bs: List<UByte>, search: (List<UByte>, List<UByte>) -> Int?): Boolean {
    for (i in 0 until rustSaturatingSub(bs.size, 1)) {
        val suffix = bs.subList(i, bs.size)
        if (search(bs, suffix) == null) {
            return false
        }
    }
    return true
}

/**
 * Check that naive substring search matches the result of the given search
 * algorithm.
 */
public fun sameAsNaive(reverse: Boolean, haystack: List<UByte>, needle: List<UByte>, search: (List<UByte>, List<UByte>) -> Int?): Boolean {
    val result1 = search(haystack, needle) ?: return true
    return if (reverse) {
        result1 == rfind(haystack, needle)
    } else {
        result1 == find(haystack, needle)
    }
}
