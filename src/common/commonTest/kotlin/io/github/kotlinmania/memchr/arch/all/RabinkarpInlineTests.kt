// port-lint: tests arch/all/rabinkarp.rs
package io.github.kotlinmania.memchr.arch.all.rabinkarp

import io.github.kotlinmania.memchr.tests.substring.Runner

// An implementation of the [Rabin-Karp substring search algorithm][rabinkarp].

public class AllRabinkarpInlineTests {
    @kotlin.test.Test
    public fun forward() {
        Runner.new().fwdAll { h, n -> Finder.new(n).find(h, n) }.run()
    }

    @kotlin.test.Test
    public fun reverse() {
        Runner.new().revAll { h, n -> FinderRev.new(n).rfind(h, n) }.run()
    }
}
