// port-lint: tests tests/substring/naive.rs
package io.github.kotlinmania.memchr.tests.substring.naive

import io.github.kotlinmania.memchr.tests.substring.Runner

// This module defines "naive" implementations of substring search.
//
// These are sometimes useful to compare with "real" substring implementations.
// The idea is that they are so simple that they are unlikely to be incorrect.

public class NaiveInlineTests {
    @kotlin.test.Test
    public fun forward() {
        Runner.new().fwd({ h, n -> find(h, n) }).run()
    }

    @kotlin.test.Test
    public fun reverse() {
        Runner.new().rev({ h, n -> rfind(h, n) }).run()
    }
}
