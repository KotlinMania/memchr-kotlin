// port-lint: tests memchr.rs
package io.github.kotlinmania.memchr.memchr

import io.github.kotlinmania.memchr.tests.memchr.Runner

public class MemchrInlineTests {
    @kotlin.test.Test
    public fun forward1Iter() {
        Runner.new(1).forwardIter({ haystack, needles ->
            memchrIter(needles[0], haystack).toList()
        })
    }

    @kotlin.test.Test
    public fun forward1Oneshot() {
        Runner.new(1).forwardOneshot({ haystack, needles -> memchr(needles[0], haystack) })
    }

    @kotlin.test.Test
    public fun reverse1Iter() {
        Runner.new(1).reverseIter({ haystack, needles ->
            memrchrIter(needles[0], haystack).toList()
        })
    }

    @kotlin.test.Test
    public fun reverse1Oneshot() {
        Runner.new(1).reverseOneshot({ haystack, needles -> memrchr(needles[0], haystack) })
    }

    @kotlin.test.Test
    public fun count1Iter() {
        Runner.new(1).countIter({ haystack, needles ->
            memchrIter(needles[0], haystack).count()
        })
    }

    @kotlin.test.Test
    public fun forward2Iter() {
        Runner.new(2).forwardIter(
            closure@{ haystack, needles ->
                val n1 = needles.getOrNull(0) ?: return@closure null
                val n2 = needles.getOrNull(1) ?: return@closure null
                memchr2Iter(n1, n2, haystack).toList()
            },
        )
    }

    @kotlin.test.Test
    public fun forward2Oneshot() {
        Runner.new(2).forwardOneshot(
            closure1@{ haystack, needles ->
                val n1 = needles.getOrNull(0) ?: return@closure1 null
                val n2 = needles.getOrNull(1) ?: return@closure1 null
                memchr2(n1, n2, haystack)
            },
        )
    }

    @kotlin.test.Test
    public fun reverse2Iter() {
        Runner.new(2).reverseIter(
            closure2@{ haystack, needles ->
                val n1 = needles.getOrNull(0) ?: return@closure2 null
                val n2 = needles.getOrNull(1) ?: return@closure2 null
                memrchr2Iter(n1, n2, haystack).toList()
            },
        )
    }

    @kotlin.test.Test
    public fun reverse2Oneshot() {
        Runner.new(2).reverseOneshot(
            closure3@{ haystack, needles ->
                val n1 = needles.getOrNull(0) ?: return@closure3 null
                val n2 = needles.getOrNull(1) ?: return@closure3 null
                memrchr2(n1, n2, haystack)
            },
        )
    }

    @kotlin.test.Test
    public fun forward3Iter() {
        Runner.new(3).forwardIter(
            closure4@{ haystack, needles ->
                val n1 = needles.getOrNull(0) ?: return@closure4 null
                val n2 = needles.getOrNull(1) ?: return@closure4 null
                val n3 = needles.getOrNull(2) ?: return@closure4 null
                memchr3Iter(n1, n2, n3, haystack).toList()
            },
        )
    }

    @kotlin.test.Test
    public fun forward3Oneshot() {
        Runner.new(3).forwardOneshot(
            closure5@{ haystack, needles ->
                val n1 = needles.getOrNull(0) ?: return@closure5 null
                val n2 = needles.getOrNull(1) ?: return@closure5 null
                val n3 = needles.getOrNull(2) ?: return@closure5 null
                memchr3(n1, n2, n3, haystack)
            },
        )
    }

    @kotlin.test.Test
    public fun reverse3Iter() {
        Runner.new(3).reverseIter(
            closure6@{ haystack, needles ->
                val n1 = needles.getOrNull(0) ?: return@closure6 null
                val n2 = needles.getOrNull(1) ?: return@closure6 null
                val n3 = needles.getOrNull(2) ?: return@closure6 null
                memrchr3Iter(n1, n2, n3, haystack).toList()
            },
        )
    }

    @kotlin.test.Test
    public fun reverse3Oneshot() {
        Runner.new(3).reverseOneshot(
            closure7@{ haystack, needles ->
                val n1 = needles.getOrNull(0) ?: return@closure7 null
                val n2 = needles.getOrNull(1) ?: return@closure7 null
                val n3 = needles.getOrNull(2) ?: return@closure7 null
                memrchr3(n1, n2, n3, haystack)
            },
        )
    }

    // Prior to memchr 2.6, the memchr iterators both implemented Send and
    // Sync. But in memchr 2.6, the iterator changed to use raw pointers
    // internally and I didn't add explicit Send/Sync impls. This ended up
    // regressing the API. This test ensures we don't do that again.
    //
    // See: https://github.com/BurntSushi/memchr/issues/133
    @kotlin.test.Test
    public fun syncRegression() {
        fun <T> assertSendSync() {}
        assertSendSync<Memchr>()
        assertSendSync<Memchr2>()
        assertSendSync<Memchr3>()
    }
}
