// port-lint: tests arch/all/memchr.rs
package io.github.kotlinmania.memchr.arch.all.memchr

import io.github.kotlinmania.memchr.tests.memchr.Runner

public class AllMemchrInlineTests {
    @kotlin.test.Test
    public fun forwardOne() {
        Runner.new(1).forwardIter { haystack, needles ->
            One.new(needles[0]).iter(haystack).toList()
        }
    }

    @kotlin.test.Test
    public fun reverseOne() {
        Runner.new(1).reverseIter { haystack, needles ->
            One.new(needles[0]).iter(haystack).rev().toList()
        }
    }

    @kotlin.test.Test
    public fun countOne() {
        Runner.new(1).countIter { haystack, needles ->
            One.new(needles[0]).iter(haystack).count()
        }
    }

    @kotlin.test.Test
    public fun forwardTwo() {
        Runner.new(2).forwardIter { haystack, needles ->
            val n1 = needles.getOrNull(0) ?: return@forwardIter null
            val n2 = needles.getOrNull(1) ?: return@forwardIter null
            Two.new(n1, n2).iter(haystack).toList()
        }
    }

    @kotlin.test.Test
    public fun reverseTwo() {
        Runner.new(2).reverseIter { haystack, needles ->
            val n1 = needles.getOrNull(0) ?: return@reverseIter null
            val n2 = needles.getOrNull(1) ?: return@reverseIter null
            Two.new(n1, n2).iter(haystack).rev().toList()
        }
    }

    @kotlin.test.Test
    public fun forwardThree() {
        Runner.new(3).forwardIter { haystack, needles ->
            val n1 = needles.getOrNull(0) ?: return@forwardIter null
            val n2 = needles.getOrNull(1) ?: return@forwardIter null
            val n3 = needles.getOrNull(2) ?: return@forwardIter null
            Three.new(n1, n2, n3).iter(haystack).toList()
        }
    }

    @kotlin.test.Test
    public fun reverseThree() {
        Runner.new(3).reverseIter { haystack, needles ->
            val n1 = needles.getOrNull(0) ?: return@reverseIter null
            val n2 = needles.getOrNull(1) ?: return@reverseIter null
            val n3 = needles.getOrNull(2) ?: return@reverseIter null
            Three.new(n1, n2, n3).iter(haystack).rev().toList()
        }
    }

    // This was found by quickcheck in the course of refactoring this crate
    // after memchr 2.5.0.
    @kotlin.test.Test
    public fun regressionDoubleEndedIterator() {
        val finder = One.new(97u)
        val haystack = "a"
        val it = finder.iter(haystack.encodeToByteArray().map { it.toUByte() })
        check(0 == it.next())
        check(null == it.nextBack())
    }

    // This regression test was caught by ripgrep's test suite on i686 when
    // upgrading to memchr 2.6.
    @kotlin.test.Test
    public fun regressionCountNewLines() {
        val haystack = "01234567\u000b\n\u000b\n\u000b\n\u000b\nx"
        val count = One.new(10u).count(haystack.encodeToByteArray().map { it.toUByte() })
        check(4 == count)
    }

    // See: https://github.com/BurntSushi/memchr/issues/152
    @kotlin.test.Test
    public fun regressionBigEndian1() {
        check(One.new(58u).find("1:23".encodeToByteArray().map { it.toUByte() }) == 1)
    }

    @kotlin.test.Test
    public fun regressionBigEndian2() {
        val data: List<UByte> = listOf(0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u)
        check(One.new(0u).find(data) == 0)
    }
}
