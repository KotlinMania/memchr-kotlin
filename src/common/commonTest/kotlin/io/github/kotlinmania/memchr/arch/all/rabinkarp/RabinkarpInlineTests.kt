// port-lint: tests arch/all/rabinkarp.rs
package io.github.kotlinmania.memchr.arch.all.rabinkarp

import io.github.kotlinmania.memchr.tests.substring.Runner
import io.github.kotlinmania.memchr.tests.substring.SearchAttempt

// An implementation of the [Rabin-Karp substring search algorithm][rabinkarp].
//
// Rabin-Karp works by creating a hash of the needle provided and then computing
// a rolling hash for each needle sized window in the haystack. When the rolling
// hash matches the hash of the needle, a byte-wise comparison is done to check
// if a match exists. The worst case time complexity of Rabin-Karp is `O(m *
// n)`where`m ~ len(needle)`and`n ~ len(haystack)`. Its worst case space
// complexity is constant.
//
// The main utility of Rabin-Karp is that the searcher can be constructed very
// quickly with very little memory. This makes it especially useful when searching
// for small needles in small haystacks, as it might finish its search before a
// beefier algorithm (like Two-Way) even starts.
//
// [rabinkarp]: https://en.wikipedia.org/wiki/Rabin%E2%80%93KarpAlgorithm

// Omitted quickcheck/rand property test items pending quickcheck-kotlin / rand-kotlin port (Hermes Kanban card 19971811).

public class RabinkarpInlineTests {
    @kotlin.test.Test
    public fun forward() {
        Runner.new().fwd({ h, n -> SearchAttempt(Finder.new(n).find(h, n)) }).run()
    }

    @kotlin.test.Test
    public fun reverse() {
        Runner.new().rev({ h, n -> SearchAttempt(FinderRev.new(n).rfind(h, n)) }).run()
    }
}
