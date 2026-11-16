package io.github.kotlinmania.memchr.arch.all.packedpair

import io.github.kotlinmania.memchr.tests.packedpair.PackedPairOutcome
import io.github.kotlinmania.memchr.tests.packedpair.Runner

// Provides an architecture independent implementation of the "packed pair"
// algorithm.

public class PackedpairModInlineTests {
    @kotlin.test.Test
    public fun forwardPackedpair() {
        fun find(
            haystack: List<UByte>,
            needle: List<UByte>,
            @Suppress("UNUSED_PARAMETER") index1: UByte,
            @Suppress("UNUSED_PARAMETER") index2: UByte,
        ): PackedPairOutcome {
            val f = Finder.new(needle) ?: return PackedPairOutcome.Skip
            return PackedPairOutcome.Result(f.findPrefilter(haystack))
        }
        Runner.new().fwd(::find).run()
    }
}
