package io.github.kotlinmania.memchr.memmem

import io.github.kotlinmania.memchr.normalizeUByteList

/**
 * Returns an iterator over all non-overlapping occurrences of a substring in
 * a haystack.
 *
 * # Complexity
 *
 * This routine is guaranteed to have worst case linear time complexity
 * with respect to both the needle and the haystack. That is, this runs
 * in `O(needle.len() + haystack.len())` time.
 *
 * This routine is also guaranteed to have worst case constant space
 * complexity.
 *
 * # Examples
 *
 * Basic usage:
 *
 * ```kotlin
 * import memchr.memmem
 *
 * val haystack = "foo bar foo baz foo".encodeToByteArray()
 * var it = memmem.findIter(haystack, "foo".encodeToByteArray())
 * check(0 == it.next())
 * check(8 == it.next())
 * check(16 == it.next())
 * check(null == it.next())
 * ```
 */
public fun findIter(haystack: List<UByte>, needle: List<UByte>): FindIter = FindIter.new(haystack.normalizeUByteList(), Finder.new(needle.normalizeUByteList()))

/**
 * Returns a reverse iterator over all non-overlapping occurrences of a
 * substring in a haystack.
 *
 * # Complexity
 *
 * This routine is guaranteed to have worst case linear time complexity
 * with respect to both the needle and the haystack. That is, this runs
 * in `O(needle.len() + haystack.len())` time.
 *
 * This routine is also guaranteed to have worst case constant space
 * complexity.
 *
 * # Examples
 *
 * Basic usage:
 *
 * ```kotlin
 * import memchr.memmem
 *
 * val haystack = "foo bar foo baz foo".encodeToByteArray()
 * var it = memmem.rfindIter(haystack, "foo".encodeToByteArray())
 * check(16 == it.next())
 * check(8 == it.next())
 * check(0 == it.next())
 * check(null == it.next())
 * ```
 */
public fun rfindIter(haystack: List<UByte>, needle: List<UByte>): FindRevIter = FindRevIter.new(haystack.normalizeUByteList(), FinderRev.new(needle.normalizeUByteList()))

/**
 * Returns the index of the first occurrence of the given needle.
 *
 * Note that if you're are searching for the same needle in many different
 * small haystacks, it may be faster to initialize a [Finder] once,
 * and reuse it for each search.
 *
 * # Complexity
 *
 * This routine is guaranteed to have worst case linear time complexity
 * with respect to both the needle and the haystack. That is, this runs
 * in `O(needle.len() + haystack.len())` time.
 *
 * This routine is also guaranteed to have worst case constant space
 * complexity.
 *
 * # Examples
 *
 * Basic usage:
 *
 * ```kotlin
 * import memchr.memmem
 *
 * val haystack = "foo bar baz".encodeToByteArray()
 * check(0 == memmem.find(haystack, "foo".encodeToByteArray()))
 * check(4 == memmem.find(haystack, "bar".encodeToByteArray()))
 * check(null == memmem.find(haystack, "quux".encodeToByteArray()))
 * ```
 */
public fun find(haystack: List<UByte>, needle: List<UByte>): Int? {
    val h = haystack.normalizeUByteList()
    val n = needle.normalizeUByteList()
    return if (h.size < 64) {
        io.github.kotlinmania.memchr.arch.all.rabinkarp.Finder
            .new(n)
            .find(h, n)
    } else {
        Finder.new(n).find(h)
    }
}

/**
 * Returns the index of the last occurrence of the given needle.
 *
 * Note that if you're are searching for the same needle in many different
 * small haystacks, it may be faster to initialize a [FinderRev] once,
 * and reuse it for each search.
 *
 * # Complexity
 *
 * This routine is guaranteed to have worst case linear time complexity
 * with respect to both the needle and the haystack. That is, this runs
 * in `O(needle.len() + haystack.len())` time.
 *
 * This routine is also guaranteed to have worst case constant space
 * complexity.
 *
 * # Examples
 *
 * Basic usage:
 *
 * ```kotlin
 * import memchr.memmem
 *
 * val haystack = "foo bar baz".encodeToByteArray()
 * check(0 == memmem.rfind(haystack, "foo".encodeToByteArray()))
 * check(4 == memmem.rfind(haystack, "bar".encodeToByteArray()))
 * check(8 == memmem.rfind(haystack, "ba".encodeToByteArray()))
 * check(null == memmem.rfind(haystack, "quux".encodeToByteArray()))
 * ```
 */
public fun rfind(haystack: List<UByte>, needle: List<UByte>): Int? {
    val h = haystack.normalizeUByteList()
    val n = needle.normalizeUByteList()
    return if (h.size < 64) {
        io.github.kotlinmania.memchr.arch.all.rabinkarp.FinderRev
            .new(n)
            .rfind(h, n)
    } else {
        FinderRev.new(n).rfind(h)
    }
}
