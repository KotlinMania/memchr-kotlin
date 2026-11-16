// port-lint: tests tests/substring/naive.rs
package io.github.kotlinmania.memchr.tests.substring.naive

import io.github.kotlinmania.memchr.tests.substring.Runner

// This module defines "naive" implementations of substring search.

/**
 * Naively search forwards for the given needle in the given haystack.
 */
internal fun find(haystack: List<UByte>, needle: List<UByte>): Int? {
    val end = if (haystack.size >= needle.size) haystack.size - needle.size + 1 else 0
    for (i in 0 until end) {
        if (needle == haystack.subList(i, i + needle.size)) {
            return i
        }
    }
    return null
}

/**
 * Naively search in reverse for the given needle in the given haystack.
 */
internal fun rfind(haystack: List<UByte>, needle: List<UByte>): Int? {
    val end = if (haystack.size >= needle.size) haystack.size - needle.size + 1 else 0
    for (i in (end - 1) downTo 0) {
        if (needle == haystack.subList(i, i + needle.size)) {
            return i
        }
    }
    return null
}

public class NaiveSubstringTests {
    @kotlin.test.Test
    public fun forward() {
        Runner.new().fwdAll(::find).run()
    }

    @kotlin.test.Test
    public fun reverse() {
        Runner.new().revAll(::rfind).run()
    }
}
