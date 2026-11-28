package io.github.kotlinmania.memchr.arch.all

// Contains architecture independent routines.
//
// These routines are often used as a "fallback" implementation when the more
// specialized architecture dependent routines are unavailable.

public class AllInlineTests {
    @kotlin.test.Test
    public fun equalsDifferentLengths() {
        check(!isEqual("".encodeToByteArray().map { it.toUByte() }, "a".encodeToByteArray().map { it.toUByte() }))
        check(!isEqual("a".encodeToByteArray().map { it.toUByte() }, "".encodeToByteArray().map { it.toUByte() }))
        check(!isEqual("ab".encodeToByteArray().map { it.toUByte() }, "a".encodeToByteArray().map { it.toUByte() }))
        check(!isEqual("a".encodeToByteArray().map { it.toUByte() }, "ab".encodeToByteArray().map { it.toUByte() }))
    }

    @kotlin.test.Test
    public fun equalsMismatch() {
        val oneMismatch = listOf(Pair("a".encodeToByteArray(), "x".encodeToByteArray()), Pair("ab".encodeToByteArray(), "ax".encodeToByteArray()), Pair("abc".encodeToByteArray(), "abx".encodeToByteArray()), Pair("abcd".encodeToByteArray(), "abcx".encodeToByteArray()), Pair("abcde".encodeToByteArray(), "abcdx".encodeToByteArray()), Pair("abcdef".encodeToByteArray(), "abcdex".encodeToByteArray()), Pair("abcdefg".encodeToByteArray(), "abcdefx".encodeToByteArray()), Pair("abcdefgh".encodeToByteArray(), "abcdefgx".encodeToByteArray()), Pair("abcdefghi".encodeToByteArray(), "abcdefghx".encodeToByteArray()), Pair("abcdefghij".encodeToByteArray(), "abcdefghix".encodeToByteArray()), Pair("abcdefghijk".encodeToByteArray(), "abcdefghijx".encodeToByteArray()), Pair("abcdefghijkl".encodeToByteArray(), "abcdefghijkx".encodeToByteArray()), Pair("abcdefghijklm".encodeToByteArray(), "abcdefghijklx".encodeToByteArray()), Pair("abcdefghijklmn".encodeToByteArray(), "abcdefghijklmx".encodeToByteArray()))
        for ((x, y) in oneMismatch) {
            val xb = x.map { it.toUByte() }
            val yb = y.map { it.toUByte() }
            check(xb.size == yb.size)
            check(!isEqual(xb, yb))
            check(!isEqual(yb, xb))
        }
    }

    @kotlin.test.Test
    public fun equalsYes() {
        check(isEqual("".encodeToByteArray().map { it.toUByte() }, "".encodeToByteArray().map { it.toUByte() }))
        check(isEqual("a".encodeToByteArray().map { it.toUByte() }, "a".encodeToByteArray().map { it.toUByte() }))
        check(isEqual("ab".encodeToByteArray().map { it.toUByte() }, "ab".encodeToByteArray().map { it.toUByte() }))
        check(isEqual("abc".encodeToByteArray().map { it.toUByte() }, "abc".encodeToByteArray().map { it.toUByte() }))
        check(isEqual("abcd".encodeToByteArray().map { it.toUByte() }, "abcd".encodeToByteArray().map { it.toUByte() }))
        check(isEqual("abcde".encodeToByteArray().map { it.toUByte() }, "abcde".encodeToByteArray().map { it.toUByte() }))
        check(isEqual("abcdef".encodeToByteArray().map { it.toUByte() }, "abcdef".encodeToByteArray().map { it.toUByte() }))
        check(isEqual("abcdefg".encodeToByteArray().map { it.toUByte() }, "abcdefg".encodeToByteArray().map { it.toUByte() }))
        check(isEqual("abcdefgh".encodeToByteArray().map { it.toUByte() }, "abcdefgh".encodeToByteArray().map { it.toUByte() }))
        check(isEqual("abcdefghi".encodeToByteArray().map { it.toUByte() }, "abcdefghi".encodeToByteArray().map { it.toUByte() }))
    }

    @kotlin.test.Test
    public fun prefix() {
        check(isPrefix("".encodeToByteArray().map { it.toUByte() }, "".encodeToByteArray().map { it.toUByte() }))
        check(isPrefix("a".encodeToByteArray().map { it.toUByte() }, "".encodeToByteArray().map { it.toUByte() }))
        check(isPrefix("ab".encodeToByteArray().map { it.toUByte() }, "".encodeToByteArray().map { it.toUByte() }))
        check(isPrefix("foo".encodeToByteArray().map { it.toUByte() }, "foo".encodeToByteArray().map { it.toUByte() }))
        check(isPrefix("foobar".encodeToByteArray().map { it.toUByte() }, "foo".encodeToByteArray().map { it.toUByte() }))
        check(!isPrefix("foo".encodeToByteArray().map { it.toUByte() }, "fob".encodeToByteArray().map { it.toUByte() }))
        check(!isPrefix("foobar".encodeToByteArray().map { it.toUByte() }, "fob".encodeToByteArray().map { it.toUByte() }))
    }

    @kotlin.test.Test
    public fun suffix() {
        check(isSuffix("".encodeToByteArray().map { it.toUByte() }, "".encodeToByteArray().map { it.toUByte() }))
        check(isSuffix("a".encodeToByteArray().map { it.toUByte() }, "".encodeToByteArray().map { it.toUByte() }))
        check(isSuffix("ab".encodeToByteArray().map { it.toUByte() }, "".encodeToByteArray().map { it.toUByte() }))
        check(isSuffix("foo".encodeToByteArray().map { it.toUByte() }, "foo".encodeToByteArray().map { it.toUByte() }))
        check(isSuffix("foobar".encodeToByteArray().map { it.toUByte() }, "bar".encodeToByteArray().map { it.toUByte() }))
        check(!isSuffix("foo".encodeToByteArray().map { it.toUByte() }, "goo".encodeToByteArray().map { it.toUByte() }))
        check(!isSuffix("foobar".encodeToByteArray().map { it.toUByte() }, "gar".encodeToByteArray().map { it.toUByte() }))
    }
}
