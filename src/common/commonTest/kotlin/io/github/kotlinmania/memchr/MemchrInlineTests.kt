// port-lint: tests memchr.rs
package io.github.kotlinmania.memchr.memchr

import io.github.kotlinmania.memchr.tests.memchr.Runner

public class MemchrInlineTests {
    @kotlin.test.Test
    public fun forward1Iter() {
        Runner.new(1).forwardIter { haystack, needles ->
            memchrIter(needles[0], haystack).toList()
        }
    }

    @kotlin.test.Test
    public fun forward1Oneshot() {
        Runner.new(1).forwardOneshot { haystack, needles -> memchr(needles[0], haystack) }
    }

    @kotlin.test.Test
    public fun reverse1Iter() {
        Runner.new(1).reverseIter { haystack, needles ->
            memrchrIter(needles[0], haystack).toList()
        }
    }

    @kotlin.test.Test
    public fun reverse1Oneshot() {
        Runner.new(1).reverseOneshot { haystack, needles -> memrchr(needles[0], haystack) }
    }

    @kotlin.test.Test
    public fun count1Iter() {
        Runner.new(1).countIter { haystack, needles ->
            memchrIter(needles[0], haystack).count()
        }
    }

    @kotlin.test.Test
    public fun forward2Iter() {
        Runner.new(2).forwardIter { haystack, needles ->
            val n1 = needles.getOrNull(0) ?: return@forwardIter null
            val n2 = needles.getOrNull(1) ?: return@forwardIter null
            memchr2Iter(n1, n2, haystack).toList()
        }
    }

    @kotlin.test.Test
    public fun forward2Oneshot() {
        Runner.new(2).forwardOneshot { haystack, needles ->
            val n1 = needles.getOrNull(0) ?: return@forwardOneshot null
            val n2 = needles.getOrNull(1) ?: return@forwardOneshot null
            memchr2(n1, n2, haystack)
        }
    }

    @kotlin.test.Test
    public fun reverse2Iter() {
        Runner.new(2).reverseIter { haystack, needles ->
            val n1 = needles.getOrNull(0) ?: return@reverseIter null
            val n2 = needles.getOrNull(1) ?: return@reverseIter null
            memrchr2Iter(n1, n2, haystack).toList()
        }
    }

    @kotlin.test.Test
    public fun reverse2Oneshot() {
        Runner.new(2).reverseOneshot { haystack, needles ->
            val n1 = needles.getOrNull(0) ?: return@reverseOneshot null
            val n2 = needles.getOrNull(1) ?: return@reverseOneshot null
            memrchr2(n1, n2, haystack)
        }
    }

    @kotlin.test.Test
    public fun forward3Iter() {
        Runner.new(3).forwardIter { haystack, needles ->
            val n1 = needles.getOrNull(0) ?: return@forwardIter null
            val n2 = needles.getOrNull(1) ?: return@forwardIter null
            val n3 = needles.getOrNull(2) ?: return@forwardIter null
            memchr3Iter(n1, n2, n3, haystack).toList()
        }
    }

    @kotlin.test.Test
    public fun forward3Oneshot() {
        Runner.new(3).forwardOneshot { haystack, needles ->
            val n1 = needles.getOrNull(0) ?: return@forwardOneshot null
            val n2 = needles.getOrNull(1) ?: return@forwardOneshot null
            val n3 = needles.getOrNull(2) ?: return@forwardOneshot null
            memchr3(n1, n2, n3, haystack)
        }
    }

    @kotlin.test.Test
    public fun reverse3Iter() {
        Runner.new(3).reverseIter { haystack, needles ->
            val n1 = needles.getOrNull(0) ?: return@reverseIter null
            val n2 = needles.getOrNull(1) ?: return@reverseIter null
            val n3 = needles.getOrNull(2) ?: return@reverseIter null
            memrchr3Iter(n1, n2, n3, haystack).toList()
        }
    }

    @kotlin.test.Test
    public fun reverse3Oneshot() {
        Runner.new(3).reverseOneshot { haystack, needles ->
            val n1 = needles.getOrNull(0) ?: return@reverseOneshot null
            val n2 = needles.getOrNull(1) ?: return@reverseOneshot null
            val n3 = needles.getOrNull(2) ?: return@reverseOneshot null
            memrchr3(n1, n2, n3, haystack)
        }
    }

    @kotlin.test.Test
    public fun doubleEndedAndSizeHintRegression() {
        val haystack = "xyzaxyzbxyzc".encodeToByteArray().map { it.toUByte() }
        val it = memchr3Iter(97u, 98u, 99u, haystack).rev()
        check(it.next() == 11)
        check(it.next() == 7)
        check(it.next() == 3)
        check(it.next() == null)
    }
}
