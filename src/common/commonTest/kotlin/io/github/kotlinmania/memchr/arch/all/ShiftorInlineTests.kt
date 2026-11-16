// port-lint: tests arch/all/shiftor.rs
package io.github.kotlinmania.memchr.arch.all.shiftor

import io.github.kotlinmania.memchr.tests.substring.Runner
import io.github.kotlinmania.memchr.tests.substring.SearchOutcome

// An implementation of the [Shift-Or substring search algorithm][shiftor].

public class AllShiftorInlineTests {
    @kotlin.test.Test
    public fun forward() {
        Runner.new().fwd { h, n ->
            val finder = Finder.new(n) ?: return@fwd SearchOutcome.Skip
            SearchOutcome.Result(finder.find(h))
        }.run()
    }
}
