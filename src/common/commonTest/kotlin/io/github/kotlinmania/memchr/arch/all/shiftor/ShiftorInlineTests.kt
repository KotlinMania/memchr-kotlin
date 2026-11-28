// port-lint: tests arch/all/shiftor.rs
package io.github.kotlinmania.memchr.arch.all.shiftor

import io.github.kotlinmania.memchr.tests.substring.Runner
import io.github.kotlinmania.memchr.tests.substring.SearchAttempt

// An implementation of the [Shift-Or substring search algorithm][shiftor].
//
// [shiftor]: https://en.wikipedia.org/wiki/BitapAlgorithm

// Omitted quickcheck/rand property test items pending quickcheck-kotlin / rand-kotlin port (Hermes Kanban card 19971811).

public class ShiftorInlineTests {
    @kotlin.test.Test
    public fun forward() {
        Runner.new().fwd(closure@{ h, n -> Finder.new(n)?.let { SearchAttempt(it.find(h)) } }).run()
    }
}
