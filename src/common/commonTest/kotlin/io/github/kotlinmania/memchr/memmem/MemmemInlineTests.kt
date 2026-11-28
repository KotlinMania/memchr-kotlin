package io.github.kotlinmania.memchr.memmem

import io.github.kotlinmania.memchr.tests.substring.Runner
import io.github.kotlinmania.memchr.tests.substring.SearchAttempt

// This module provides forward and reverse substring search routines.
//
// Unlike the standard library's substring search routines, these work on
// arbitrary bytes. For all non-empty needles, these routines will report exactly
// the same values as the corresponding routines in the standard library. For
// the empty needle, the standard library reports matches only at valid UTF-8
// boundaries, where as these routines will report matches at every position.
//
// Other than being able to work on arbitrary bytes, the primary reason to prefer
// these routines over the standard library routines is that these will generally
// be faster. In some cases, significantly so.
//
// # Example: iterating over substring matches
//
// This example shows how to use [findIter] to find occurrences of a substring
// in a haystack.
//
// ```kotlin
// import memchr.memmem
//
// val haystack = "foo bar foo baz foo".encodeToByteArray()
// var it = memmem.findIter(haystack, "foo")
// check(0 == it.next())
// check(8 == it.next())
// check(16 == it.next())
// check(null == it.next())
// ```
//
// # Example: iterating over substring matches in reverse
//
// This example shows how to use [rfindIter] to find occurrences of a substring
// in a haystack starting from the end of the haystack.
//
// **NOTE:** This module does not implement double ended iterators, so reverse
// searches aren't done by calling `rev` on a forward iterator.
//
// ```kotlin
// import memchr.memmem
//
// val haystack = "foo bar foo baz foo".encodeToByteArray()
// var it = memmem.rfindIter(haystack, "foo")
// check(16 == it.next())
// check(8 == it.next())
// check(0 == it.next())
// check(null == it.next())
// ```
//
// # Example: repeating a search for the same needle
//
// It may be possible for the overhead of constructing a substring searcher to be
// measurable in some workloads. In cases where the same needle is used to search
// many haystacks, it is possible to do construction once and thus to avoid it for
// subsequent searches. This can be done with a [Finder] (or a [FinderRev] for
// reverse searches).
//
// ```kotlin
// import memchr.memmem
//
// val finder = memmem.Finder.new("foo")
// check(4 == finder.indexOf("baz foo quux".encodeToByteArray()).takeIf { it >= 0 })
// check(null == finder.indexOf("quux baz bar".encodeToByteArray()).takeIf { it >= 0 })
// ```

// Omitted quickcheck/rand property test items pending quickcheck-kotlin / rand-kotlin port (Hermes Kanban card 19971811).

public class MemmemInlineTests {
    @kotlin.test.Test
    public fun forward() {
        Runner.new().fwd({ h, n -> SearchAttempt(Finder.new(n).find(h)) }).run()
    }

    @kotlin.test.Test
    public fun reverse() {
        Runner.new().rev({ h, n -> SearchAttempt(FinderRev.new(n).rfind(h)) }).run()
    }
}
