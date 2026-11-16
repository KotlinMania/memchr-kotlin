package io.github.kotlinmania.memchr

import io.github.kotlinmania.memchr.memchr.memchr
import io.github.kotlinmania.memchr.memchr.memchr3Iter
import io.github.kotlinmania.memchr.memmem.Finder
import io.github.kotlinmania.memchr.memmem.findIter
import kotlin.test.Test

public class LibInlineTests {
    @Test
    public fun libDocExamples() {
        val haystack1 = "foo bar baz quuz".encodeToByteArray().map { it.toUByte() }
        check(10 == memchr(122u, haystack1))

        val haystack2 = "xyzaxyzbxyzc".encodeToByteArray().map { it.toUByte() }
        val it2 = memchr3Iter(97u, 98u, 99u, haystack2).rev()
        check(11 == it2.next())
        check(7 == it2.next())
        check(3 == it2.next())
        check(null == it2.next())

        val haystack3 = "foo bar foo baz foo".encodeToByteArray().map { it.toUByte() }
        val foo = "foo".encodeToByteArray().map { it.toUByte() }
        val it3 = findIter(haystack3, foo)
        check(0 == it3.next())
        check(8 == it3.next())
        check(16 == it3.next())
        check(null == it3.next())

        val finder = Finder.new(foo)
        check(4 == finder.find("baz foo quux".encodeToByteArray().map { it.toUByte() }))
        check(null == finder.find("quux baz bar".encodeToByteArray().map { it.toUByte() }))
    }
}
