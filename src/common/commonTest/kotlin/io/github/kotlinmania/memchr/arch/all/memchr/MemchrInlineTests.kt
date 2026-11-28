// port-lint: tests arch/all/memchr.rs
package io.github.kotlinmania.memchr.arch.all.memchr

import io.github.kotlinmania.memchr.tests.memchr.Runner

// Provides architecture independent implementations of `memchr` and friends.
//
// The main types in this module are [One], [Two] and [Three]. They are for
// searching for one, two or three distinct bytes, respectively, in a haystack.
// Each type also has corresponding double ended iterators. These searchers
// are typically slower than hand-coded vector routines accomplishing the same
// task, but are also typically faster than naive scalar code. These routines
// effectively work by treating a `Int` as a vector of 8-bit lanes, and thus
// achieves some level of data parallelism even without explicit vector support.
//
// The `One` searcher also provides a [One.count] routine for efficiently
// counting the number of times a single byte occurs in a haystack. This is
// useful, for example, for counting the number of lines in a haystack. This
// routine exists because it is usually faster, especially with a high match
// count, than using [One.find] repeatedly. ([OneIter] specializes its
// `Iterator.count` implementation to use this routine.)
//
// Only one, two and three bytes are supported because three bytes is about
// the point where one sees diminishing returns. Beyond this point and it's
// probably (but not necessarily) better to just use a simple `[Boolean; 256]` array
// or similar. However, it depends mightily on the specific work-load and the
// expected match frequency.

// Omitted quickcheck/rand property test items pending quickcheck-kotlin / rand-kotlin port (Hermes Kanban card 19971811).

public class MemchrInlineTests {
    @kotlin.test.Test
    public fun forwardOne() {
        Runner.new(1).forwardIter({ haystack, needles ->
            One.new(needles[0]).iter(haystack).toList()
        })
    }

    @kotlin.test.Test
    public fun reverseOne() {
        Runner.new(1).reverseIter({ haystack, needles ->
            val revIter = One.new(needles[0]).iter(haystack).rev()
            revIter.toList()
        })
    }

    @kotlin.test.Test
    public fun countOne() {
        Runner.new(1).countIter({ haystack, needles ->
            One.new(needles[0]).iter(haystack).count()
        })
    }

    @kotlin.test.Test
    public fun forwardTwo() {
        Runner.new(2).forwardIter(
            closure@{ haystack, needles ->
                val n1 = needles.getOrNull(0) ?: return@closure null
                val n2 = needles.getOrNull(1) ?: return@closure null
                Two.new(n1, n2).iter(haystack).toList()
            },
        )
    }

    @kotlin.test.Test
    public fun reverseTwo() {
        Runner.new(2).reverseIter(
            closure1@{ haystack, needles ->
                val n1 = needles.getOrNull(0) ?: return@closure1 null
                val n2 = needles.getOrNull(1) ?: return@closure1 null
                val revIter = Two.new(n1, n2).iter(haystack).rev()
                revIter.toList()
            },
        )
    }

    @kotlin.test.Test
    public fun forwardThree() {
        Runner.new(3).forwardIter(
            closure2@{ haystack, needles ->
                val n1 = needles.getOrNull(0) ?: return@closure2 null
                val n2 = needles.getOrNull(1) ?: return@closure2 null
                val n3 = needles.getOrNull(2) ?: return@closure2 null
                Three.new(n1, n2, n3).iter(haystack).toList()
            },
        )
    }

    @kotlin.test.Test
    public fun reverseThree() {
        Runner.new(3).reverseIter(
            closure3@{ haystack, needles ->
                val n1 = needles.getOrNull(0) ?: return@closure3 null
                val n2 = needles.getOrNull(1) ?: return@closure3 null
                val n3 = needles.getOrNull(2) ?: return@closure3 null
                val revIter = Three.new(n1, n2, n3).iter(haystack).rev()
                revIter.toList()
            },
        )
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
    // upgrading to memchr 2.6. Namely, something about the \x0B bytes here
    // screws with the SWAR counting approach I was using. This regression test
    // prompted me to remove the SWAR counting approach and just replace it
    // with a byte-at-a-time loop.
    @kotlin.test.Test
    public fun regressionCountNewLines() {
        val haystack = "01234567\u000b\n\u000b\n\u000b\n\u000b\nx"
        val count = One.new(10u).count(haystack.encodeToByteArray().map { it.toUByte() })
        check(4 == count)
    }

    // A test[1] that failed on some big endian targets after a perf
    // improvement was merged[2].
    //
    // At first it seemed like the test suite somehow missed the regression,
    // but in actuality, CI was not running tests with `cross` but instead with
    // `cargo` specifically. This is because those steps were using `cargo`
    // instead of `$(env.CARGO)`. So adding this regression test doesn't
    // really help catch that class of failure, but we add it anyway for good
    // measure.
    //
    // [1]: https://github.com/BurntSushi/memchr/issues/152
    // [2]: https://github.com/BurntSushi/memchr/pull/151
    @kotlin.test.Test
    public fun regressionBigEndian1() {
        check(One.new(58u).find("1:23".encodeToByteArray().map { it.toUByte() }) == 1)
    }

    // Interestingly, I couldn't get `regressionBigEndian1` to fail for me
    // on the `powerpc64 - unknown - linux - gnu` target. But I found another case
    // through quickcheck that does.
    @kotlin.test.Test
    public fun regressionBigEndian2() {
        val data = listOf<UByte>(0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u)
        check(One.new(0u).find(data) == 0)
    }
}
