// port-lint: tests memmem/mod.rs
package io.github.kotlinmania.memchr.memmem

import io.github.kotlinmania.memchr.tests.substring.Runner

public class MemmemModInlineTests {
    @kotlin.test.Test
    public fun forward() {
        Runner.new().fwdAll { h, n -> Finder.new(n).find(h) }.run()
    }

    @kotlin.test.Test
    public fun reverse() {
        Runner.new().revAll { h, n -> FinderRev.new(n).rfind(h) }.run()
    }

    @kotlin.test.Test
    public fun findIterAndRfindIter() {
        val haystack = "foo bar foo baz foo".encodeToByteArray().map { it.toUByte() }
        val needle = "foo".encodeToByteArray().map { it.toUByte() }
        check(findIter(haystack, needle).toList() == listOf(0, 8, 16))
        check(rfindIter(haystack, needle).toList() == listOf(16, 8, 0))
        check(findIter("ab".encodeToByteArray().map { it.toUByte() }, emptyList()).toList() == listOf(0, 1, 2))
        check(rfindIter("ab".encodeToByteArray().map { it.toUByte() }, emptyList()).toList() == listOf(2, 1, 0))
    }
}
