package io.github.kotlinmania.memchr.arch.all

public class AllModInlineTests {
    private fun ubytes(s: String): List<UByte> = s.encodeToByteArray().map { it.toUByte() }

    @kotlin.test.Test
    public fun equalsDifferentLengths() {
        check(!isEqual(ubytes(""), ubytes("a")))
        check(!isEqual(ubytes("a"), ubytes("")))
        check(!isEqual(ubytes("ab"), ubytes("a")))
        check(!isEqual(ubytes("a"), ubytes("ab")))
    }

    @kotlin.test.Test
    public fun equalsMismatch() {
        val oneMismatch =
            listOf(
                Pair(ubytes("a"), ubytes("x")),
                Pair(ubytes("ab"), ubytes("ax")),
                Pair(ubytes("abc"), ubytes("abx")),
                Pair(ubytes("abcd"), ubytes("abcx")),
                Pair(ubytes("abcde"), ubytes("abcdx")),
                Pair(ubytes("abcdef"), ubytes("abcdex")),
                Pair(ubytes("abcdefg"), ubytes("abcdefx")),
                Pair(ubytes("abcdefgh"), ubytes("abcdefgx")),
                Pair(ubytes("abcdefghi"), ubytes("abcdefghx")),
                Pair(ubytes("abcdefghij"), ubytes("abcdefghix")),
                Pair(ubytes("abcdefghijk"), ubytes("abcdefghijx")),
                Pair(ubytes("abcdefghijkl"), ubytes("abcdefghijkx")),
                Pair(ubytes("abcdefghijklm"), ubytes("abcdefghijklx")),
                Pair(ubytes("abcdefghijklmn"), ubytes("abcdefghijklmx")),
            )
        for ((x, y) in oneMismatch) {
            check(x.size == y.size)
            check(!isEqual(x, y))
            check(!isEqual(y, x))
        }
    }

    @kotlin.test.Test
    public fun equalsYes() {
        check(isEqual(ubytes(""), ubytes("")))
        check(isEqual(ubytes("a"), ubytes("a")))
        check(isEqual(ubytes("ab"), ubytes("ab")))
        check(isEqual(ubytes("abc"), ubytes("abc")))
        check(isEqual(ubytes("abcd"), ubytes("abcd")))
        check(isEqual(ubytes("abcde"), ubytes("abcde")))
        check(isEqual(ubytes("abcdef"), ubytes("abcdef")))
        check(isEqual(ubytes("abcdefg"), ubytes("abcdefg")))
        check(isEqual(ubytes("abcdefgh"), ubytes("abcdefgh")))
        check(isEqual(ubytes("abcdefghi"), ubytes("abcdefghi")))
    }

    @kotlin.test.Test
    public fun prefix() {
        check(isPrefix(ubytes(""), ubytes("")))
        check(isPrefix(ubytes("a"), ubytes("")))
        check(isPrefix(ubytes("ab"), ubytes("")))
        check(isPrefix(ubytes("foo"), ubytes("foo")))
        check(isPrefix(ubytes("foobar"), ubytes("foo")))
        check(!isPrefix(ubytes("foo"), ubytes("fob")))
        check(!isPrefix(ubytes("foobar"), ubytes("fob")))
    }

    @kotlin.test.Test
    public fun suffix() {
        check(isSuffix(ubytes(""), ubytes("")))
        check(isSuffix(ubytes("a"), ubytes("")))
        check(isSuffix(ubytes("ab"), ubytes("")))
        check(isSuffix(ubytes("foo"), ubytes("foo")))
        check(isSuffix(ubytes("foobar"), ubytes("bar")))
        check(!isSuffix(ubytes("foo"), ubytes("goo")))
        check(!isSuffix(ubytes("foobar"), ubytes("gar")))
    }
}
