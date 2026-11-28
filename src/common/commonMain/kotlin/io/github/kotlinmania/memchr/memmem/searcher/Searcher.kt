// port-lint: source memmem/searcher.rs
package io.github.kotlinmania.memchr.memmem.searcher

import io.github.kotlinmania.memchr.arch.all.memchr.One
import io.github.kotlinmania.memchr.arch.all.packedpair.HeuristicFrequencyRank
import io.github.kotlinmania.memchr.arch.all.packedpair.Pair
import io.github.kotlinmania.memchr.arch.all.rabinkarp.Finder
import io.github.kotlinmania.memchr.arch.all.rabinkarp.FinderRev
import io.github.kotlinmania.memchr.arch.all.rabinkarp.isFast
import io.github.kotlinmania.memchr.memchr.memchr
import io.github.kotlinmania.memchr.memchr.memrchr
import io.github.kotlinmania.rustlang.core.mem.PrimitiveLayouts
import io.github.kotlinmania.rustlang.core.mem.TypeLayout
import io.github.kotlinmania.rustlang.core.num.rustSaturatingAdd
import io.github.kotlinmania.rustlang.core.num.rustSaturatingSub

internal fun interface FnCallback {
    public operator fun invoke(searcher: Searcher, prestate: PrefilterState, haystack: List<UByte>, needle: List<UByte>): Int?
}

internal fun interface FnCallback1 {
    public operator fun invoke(strat: Prefilter, haystack: List<UByte>): Int?
}

internal class DebugStruct(
    private val out: StringBuilder,
    private val name: String,
) {
    private val fields: MutableList<String> = mutableListOf()

    public fun field(name: String, value: Any?): DebugStruct =
        apply {
            fields.add("$name: $value")
        }

    public fun finish() {
        if (fields.isEmpty()) {
            out.append(name)
        } else {
            out.append("$name { ${fields.joinToString(", ")} }")
        }
    }

    public fun finishNonExhaustive() {
        fields.add("..")
        finish()
    }
}

/**
 * A "meta" substring searcher.
 *
 * To a first approximation, this chooses what it believes to be the "best"
 * substring search implemnetation based on the needle at construction time.
 * Then, every call to `find` will execute that particular implementation. To
 * a second approximation, multiple substring search algorithms may be used,
 * depending on the haystack. For example, for supremely short haystacks,
 * Rabin-Karp is typically used.
 *
 * See the documentation on `Prefilter` for an explanation of the dispatching
 * mechanism. The quick summary is that an enum has too much overhead and
 * we can't use dynamic dispatch via traits because we need to work in a
 * core-only environment. (Dynamic dispatch works in core-only, but you
 * need `dynamic Trait` and we really need a `Holder<dynamic Trait>` here. The latter
 * requires `alloc`.) So instead, we use a union and an appropriately paired
 * free function to read from the correct field on the union and execute the
 * chosen substring search implementation.
 */
internal open class Searcher(
    public var call: SearcherKindFn,
    public var kind: SearcherKind,
    public var rabinkarp: Finder,
) {
    public open fun clone(): Searcher = Searcher(call, kind, rabinkarp)

    /**
     * Searches the given haystack for the given needle. The needle given
     * should be the same as the needle that this finder was initialized
     * with.
     *
     * Inlining this can lead to big wins for latency, and @inline doesn't
     * seem to be enough in some cases.
     */
    public open fun find(prestate: PrefilterState, haystack: List<UByte>, needle: List<UByte>): Int? =
        if (haystack.size < needle.size) {
            null
        } else {
            // SAFETY: By construction, we've ensured that the function
            // in `self.call` is properly paired with the union used in
            // `self.kind`.
            (this.call)(this, prestate, haystack, needle)
        }

    public open fun fmt(f: StringBuilder) {
        DebugStruct(f, "Searcher")
            .field("call", "<searcher function>")
            .field("kind", "<searcher kind union>")
            .field("rabinkarp", this.rabinkarp)
            .finish()
    }

    public companion object {
        /**
         * Creates a new "meta" substring searcher that attempts to choose the
         * best algorithm based on the needle, heuristics and what the current
         * target supports.
         */
        public fun <R : HeuristicFrequencyRank> new(prefilter: PrefilterConfig, ranker: R, needle: List<UByte>): Searcher {
            val rabinkarp = Finder.new(needle)
            if (needle.size <= 1) {
                return if (needle.isEmpty()) {
                    Searcher(call = ::searcherKindEmpty, kind = SearcherKind(empty = Unit), rabinkarp = rabinkarp)
                } else {
                    check(1 == needle.size)
                    Searcher(call = ::searcherKindOneByte, kind = SearcherKind(oneByte = needle[0]), rabinkarp = rabinkarp)
                }
            }
            val pair1 =
                when (val matchVal = Pair.withRanker(needle, ranker)) {
                    null -> {
                        return Searcher.twoway(needle, rabinkarp, null)
                    }
                    else -> {
                        val pair = matchVal
                        pair
                    }
                }
            check(pair1.index1() != pair1.index2())
            return if (prefilter.isNone()) {
                Searcher.twoway(needle, rabinkarp, null)
            } else {
                val prestrat = Prefilter.fallback(ranker, pair1, needle)
                Searcher.twoway(needle, rabinkarp, prestrat)
            }
        }

        /**
         * Creates a new searcher that always uses the Two-Way algorithm. This is
         * typically used when vector algorithms are unavailable or inappropriate.
         * (For example, when the needle is "too long.")
         *
         * If a prefilter is given, then the searcher returned will be accelerated
         * by the prefilter.
         */
        public fun twoway(needle: List<UByte>, rabinkarp: Finder, prestrat: Prefilter?): Searcher {
            val finder =
                io.github.kotlinmania.memchr.arch.all.twoway.Finder
                    .new(needle)
            return when (prestrat) {
                null -> {
                    val kind = SearcherKind(twoWay = finder)
                    Searcher(call = ::searcherKindTwoWay, kind = kind, rabinkarp = rabinkarp)
                }
                else -> {
                    val prestrat1 = prestrat
                    val twoWayWithPrefilter = TwoWayWithPrefilter(finder = finder, prestrat = prestrat1)
                    val kind1 = SearcherKind(twoWayWithPrefilter = twoWayWithPrefilter)
                    Searcher(call = ::searcherKindTwoWayWithPrefilter, kind = kind1, rabinkarp = rabinkarp)
                }
            }
        }
    }
}

/**
 * A union indicating one of several possible substring search implementations
 * that are in active use.
 *
 * This union should only be read by one of the functions prefixed with
 * `searcher_kind_`. Namely, the correct function is meant to be paired with
 * the union by the caller, such that the function always reads from the
 * designated union field.
 */
internal open class SearcherKind(
    public var empty: Unit? = null,
    public var oneByte: UByte? = null,
    public var twoWay: io.github.kotlinmania.memchr.arch.all.twoway.Finder? = null,
    public var twoWayWithPrefilter: TwoWayWithPrefilter? = null,
)

/**
 * A two-way substring searcher with a prefilter.
 */
internal open class TwoWayWithPrefilter(
    public var finder: io.github.kotlinmania.memchr.arch.all.twoway.Finder,
    public var prestrat: Prefilter,
) {
    public open fun clone(): TwoWayWithPrefilter = TwoWayWithPrefilter(finder, prestrat)
}

/**
 * The type of a substring search function.
 *
 * # Safety
 *
 * When using a function of this type, callers must ensure that the correct
 * function is paired with the value populated in `SearcherKind` union.
 */
internal fun interface SearcherKindFn {
    public operator fun invoke(searcher: Searcher, prestate: PrefilterState, haystack: List<UByte>, needle: List<UByte>): Int?
}

/**
 * Reads from the `empty` field of `SearcherKind` to handle the case of
 * searching for the empty needle. Works on all platforms.
 *
 * # Safety
 *
 * Callers must ensure that the `searcher.kind.empty` union field is set.
 */
internal fun searcherKindEmpty(searcher: Searcher, prestate: PrefilterState, haystack: List<UByte>, needle: List<UByte>): Int? = 0

/**
 * Reads from the `oneByte` field of `SearcherKind` to handle the case of
 * searching for a single byte needle. Works on all platforms.
 *
 * # Safety
 *
 * Callers must ensure that the `searcher.kind.oneByte` union field is set.
 */
internal fun searcherKindOneByte(searcher: Searcher, prestate: PrefilterState, haystack: List<UByte>, needle: List<UByte>): Int? {
    val needleByte = checkNotNull(searcher.kind.oneByte)
    return memchr(needleByte, haystack)
}

/**
 * Reads from the `twoWay` field of `SearcherKind` to handle the case of
 * searching for an arbitrary needle without prefilter acceleration. Works on
 * all platforms.
 *
 * # Safety
 *
 * Callers must ensure that the `searcher.kind.twoWay` union field is set.
 */
internal fun searcherKindTwoWay(searcher: Searcher, prestate: PrefilterState, haystack: List<UByte>, needle: List<UByte>): Int? =
    if (isFast(haystack, needle)) {
        searcher.rabinkarp.find(haystack, needle)
    } else {
        checkNotNull(searcher.kind.twoWay).find(haystack, needle)
    }

/**
 * Reads from the `twoWayWithPrefilter` field of `SearcherKind` to handle
 * the case of searching for an arbitrary needle with prefilter acceleration.
 * Works on all platforms.
 *
 * # Safety
 *
 * Callers must ensure that the `searcher.kind.twoWayWithPrefilter` union
 * field is set.
 */
internal fun searcherKindTwoWayWithPrefilter(searcher: Searcher, prestate: PrefilterState, haystack: List<UByte>, needle: List<UByte>): Int? =
    if (isFast(haystack, needle)) {
        searcher.rabinkarp.find(haystack, needle)
    } else {
        val structVal = checkNotNull(searcher.kind.twoWayWithPrefilter)
        val finder = structVal.finder
        val prestrat = structVal.prestrat
        val pre = Pre(prestate = prestate, prestrat = prestrat)
        finder.findWithPrefilter(pre, haystack, needle)
    }

/**
 * A reverse substring searcher.
 */
internal open class SearcherRev(
    public var kind: SearcherRevKind,
    public var rabinkarp: FinderRev,
) {
    public open fun clone(): SearcherRev = SearcherRev(kind, rabinkarp)

    /**
     * Searches the given haystack for the last occurrence of the given
     * needle. The needle given should be the same as the needle that this
     * finder was initialized with.
     */
    public open fun rfind(haystack: List<UByte>, needle: List<UByte>): Int? {
        if (haystack.size < needle.size) {
            return null
        }
        return when (val matchVal = this.kind) {
            SearcherRevKind.Empty -> haystack.size
            is SearcherRevKind.OneByte -> {
                val needle1 = matchVal.needle
                memrchr(needle1, haystack)
            }
            is SearcherRevKind.TwoWay -> {
                val finder = matchVal.finder
                if (isFast(haystack, needle)) {
                    this.rabinkarp.rfind(haystack, needle)
                } else {
                    finder.rfind(haystack, needle)
                }
            }
        }
    }

    public companion object {
        /**
         * Creates a new searcher for finding occurrences of the given needle in
         * reverse. That is, it reports the last (instead of the first) occurrence
         * of a needle in a haystack.
         */
        public fun new(needle: List<UByte>): SearcherRev {
            val kind =
                if (needle.size <= 1) {
                    if (needle.isEmpty()) {
                        SearcherRevKind.Empty
                    } else {
                        check(1 == needle.size)
                        SearcherRevKind.OneByte(needle = needle[0])
                    }
                } else {
                    val finder =
                        io.github.kotlinmania.memchr.arch.all.twoway.FinderRev
                            .new(needle)
                    SearcherRevKind.TwoWay(finder = finder)
                }
            val rabinkarp = FinderRev.new(needle)
            return SearcherRev(kind = kind, rabinkarp = rabinkarp)
        }
    }
}

/**
 * The kind of the reverse searcher.
 *
 * For the reverse case, we don't do any SIMD acceleration or prefilters.
 * There is no specific technical reason why we don't, but rather don't do it
 * because it's not clear it's worth the extra code to do so. If you have a
 * use case for it, please file an issue.
 *
 * We also don't do the union trick as we do with the forward case and
 * prefilters. Basically for the same reason we don't have prefilters or
 * vector algorithms for reverse searching: it's not clear it's worth doing.
 * Please file an issue if you have a compelling use case for fast reverse
 * substring search.
 */
internal sealed class SearcherRevKind {
    internal data object Empty : SearcherRevKind()
    internal data class OneByte(
        internal var needle: UByte,
    ) : SearcherRevKind()
    internal data class TwoWay(
        internal var finder: io.github.kotlinmania.memchr.arch.all.twoway.FinderRev,
    ) : SearcherRevKind()
}

/**
 * Prefilter controls whether heuristics are used to accelerate searching.
 *
 * A prefilter refers to the idea of detecting candidate matches very quickly,
 * and then confirming whether those candidates are full matches. This
 * idea can be quite effective since it's often the case that looking for
 * candidates can be a lot faster than running a complete substring search
 * over the entire input. Namely, looking for candidates can be done with
 * extremely fast vectorized code.
 *
 * The downside of a prefilter is that it assumes false positives (which are
 * candidates generated by a prefilter that aren't matches) are somewhat rare
 * relative to the frequency of full matches. That is, if a lot of false
 * positives are generated, then it's possible for search time to be worse
 * than if the prefilter wasn't enabled in the first place.
 *
 * Another downside of a prefilter is that it can result in highly variable
 * performance, where some cases are extraordinarily fast and others aren't.
 * Typically, variable performance isn't a problem, but it may be for your use
 * case.
 *
 * The use of prefilters in this implementation does use a heuristic to detect
 * when a prefilter might not be carrying its weight, and will dynamically
 * disable its use. Nevertheless, this configuration option gives callers
 * the ability to disable prefilters if you have knowledge that they won't be
 * useful.
 */
public sealed class PrefilterConfig {
    /**
     * Never used a prefilter in substring search.
     */
    public data object None : PrefilterConfig()

    /**
     * Automatically detect whether a heuristic prefilter should be used. If
     * it is used, then heuristics will be used to dynamically disable the
     * prefilter if it is believed to not be carrying its weight.
     */
    public data object Auto : PrefilterConfig()

    /**
     * Returns true when this prefilter is set to the `None` variant.
     */
    public open fun isNone(): Boolean =
        when (this) {
            PrefilterConfig.None -> true
            else -> false
        }

    public companion object {
        public fun default(): PrefilterConfig = PrefilterConfig.Auto
    }
}

/**
 * The implementation of a prefilter.
 *
 * This type encapsulates dispatch to one of several possible choices for a
 * prefilter. Generally speaking, all prefilters have the same approximate
 * algorithm: they choose a couple of bytes from the needle that are believed
 * to be rare, use a fast vector algorithm to look for those bytes and return
 * positions as candidates for some substring search algorithm (currently only
 * Two-Way) to confirm as a match or not.
 *
 * The differences between the algorithms are actually at the vector
 * implementation level. Namely, we need different routines based on both
 * which target architecture we're on and what CPU features are supported.
 *
 * The straight-forwardly obvious approach here is to use an enum, and make
 * `Prefilter.find` do case analysis to determine which algorithm was
 * selected and invoke it. However, I've observed that this leads to poor
 * codegen in some cases, especially in latency sensitive benchmarks. That is,
 * this approach comes with overhead that I wasn't able to eliminate.
 *
 * The second obvious approach is to use dynamic dispatch with traits. Doing
 * that in this context where `Prefilter` owns the selection generally
 * requires heap allocation, and this code is designed to run in core-only
 * environments.
 *
 * So we settle on using a union (that's `PrefilterKind`) and a function
 * pointer (that's `PrefilterKindFn`). We select the right function pointer
 * based on which field in the union we set, and that function in turn
 * knows which field of the union to access. The downside of this approach
 * is that it forces us to think about safety, but the upside is that
 * there are some nice latency improvements to benchmarks. (Especially the
 * `memmem / sliceslice / short` benchmark.)
 *
 * In cases where we've selected a vector algorithm and the haystack given
 * is too short, we fallback to the scalar version of `memchr` on the
 * `rarestByte`. (The scalar version of `memchr` is still better than a naive
 * byte-at-a-time loop because it will read in `Int`-sized chunks at a
 * time.)
 */
internal open class Prefilter(
    public var call: PrefilterKindFn,
    public var kind: PrefilterKind,
    public var rarestByte: UByte,
    public var rarestOffset: UByte,
) {
    public open fun clone(): Prefilter = Prefilter(call, kind, rarestByte, rarestOffset)

    /**
     * Return a *candidate* position for a match.
     *
     * When this returns an offset, it implies that a match could begin at
     * that offset, but it may not. That is, it is possible for a false
     * positive to be returned.
     *
     * When `None` is returned, then it is guaranteed that there are no
     * matches for the needle in the given haystack. That is, it is impossible
     * for a false negative to be returned.
     *
     * The purpose of this routine is to look for candidate matching positions
     * as quickly as possible before running a (likely) slower confirmation
     * step.
     */
    public open fun find(haystack: List<UByte>): Int? {
        // SAFETY: By construction, we've ensured that the function in
        // `self.call` is properly paired with the union used in `self.kind`.
        return (this.call)(this, haystack)
    }

    /**
     * A "simple" prefilter that just looks for the occurrence of the rarest
     * byte from the needle. This is generally only used for very small
     * haystacks.
     */
    public open fun findSimple(haystack: List<UByte>): Int? {
        // We don't use memchr here because the haystack should be small
        // enough that memchr won't be able to use vector routines anyway. So
        // we just skip straight to the fallback implementation which is likely
        // faster. (A byte-at-a-time loop is only used when the haystack is
        // smaller than `sizeOf<Int>()`.)
        return One.new(this.rarestByte).find(haystack)?.let({ i -> rustSaturatingSub(i, this.rarestOffset.toInt()) })
    }

    public open fun fmt(f: StringBuilder) {
        DebugStruct(f, "Prefilter")
            .field("call", "<prefilter function>")
            .field("kind", "<prefilter kind union>")
            .field("rarest_byte", this.rarestByte)
            .field("rarest_offset", this.rarestOffset)
            .finish()
    }

    public companion object {
        /**
         * Return a "fallback" prefilter, but only if it is believed to be
         * effective.
         */
        public fun <R : HeuristicFrequencyRank> fallback(ranker: R, pair: Pair, needle: List<UByte>): Prefilter? {
            /**
             * The maximum frequency rank permitted for the fallback prefilter.
             * If the rarest byte in the needle has a frequency rank above this
             * value, then no prefilter is used if the fallback prefilter would
             * otherwise be selected.
             */
            val MAX_FALLBACK_RANK: UByte = 250u
            val rarestOffset = pair.index1()
            val rarestByte = needle[rarestOffset.toInt()]
            val rarestRank = ranker.rank(rarestByte)
            return if (rarestRank > MAX_FALLBACK_RANK) {
                null
            } else {
                val finder = (
                    io.github.kotlinmania.memchr.arch.all.packedpair.Finder
                        .withPair(needle, pair.clone()) ?: return null
                )
                val call = ::prefilterKindFallback
                val kind = PrefilterKind(fallback = finder)
                Prefilter(call = call, kind = kind, rarestByte = rarestByte, rarestOffset = rarestOffset)
            }
        }
    }
}

/**
 * A union indicating one of several possible prefilters that are in active
 * use.
 *
 * This union should only be read by one of the functions prefixed with
 * `prefilter_kind_`. Namely, the correct function is meant to be paired with
 * the union by the caller, such that the function always reads from the
 * designated union field.
 */
internal open class PrefilterKind(
    public var fallback: io.github.kotlinmania.memchr.arch.all.packedpair.Finder? = null,
)

/**
 * The type of a prefilter function.
 *
 * # Safety
 *
 * When using a function of this type, callers must ensure that the correct
 * function is paired with the value populated in `PrefilterKind` union.
 */
internal fun interface PrefilterKindFn {
    public operator fun invoke(strat: Prefilter, haystack: List<UByte>): Int?
}

/**
 * Reads from the `fallback` field of `PrefilterKind` to execute the fallback
 * prefilter. Works on all platforms.
 *
 * # Safety
 *
 * Callers must ensure that the `strat.kind.fallback` union field is set.
 */
internal fun prefilterKindFallback(strat: Prefilter, haystack: List<UByte>): Int? =
    checkNotNull(strat.kind.fallback).findPrefilter(haystack)

/**
 * PrefilterState tracks state associated with the effectiveness of a
 * prefilter. It is used to track how many bytes, on average, are skipped by
 * the prefilter. If this average dips below a certain threshold over time,
 * then the state renders the prefilter inert and stops using it.
 *
 * A prefilter state should be created for each search. (Where creating an
 * iterator is treated as a single search.) A prefilter state should only be
 * created from a `Freqy`. e.g., An inert `Freqy` will produce an inert
 * `PrefilterState`.
 */
internal open class PrefilterState(
    /**
     * The number of skips that has been executed. This is always 1 greater
     * than the actual number of skips. The special sentinel value of 0
     * indicates that the prefilter is inert. This is useful to avoid
     * additional checks to determine whether the prefilter is still
     * "effective." Once a prefilter becomes inert, it should no longer be
     * used (according to our heuristics).
     */
    public var skips: UInt,
    /**
     * The total number of bytes that have been skipped.
     */
    public var skipped: UInt,
) {
    public open fun clone(): PrefilterState = PrefilterState(skips, skipped)

    /**
     * Update this state with the number of bytes skipped on the last
     * invocation of the prefilter.
     */
    public open fun update(skipped: Int) {
        this.skips = rustSaturatingAdd(this.skips, 1u)
        // We need to do this dance since it's technically possible for
        // `skipped` to overflow a `UInt`. (And we use a `UInt` to reduce the
        // size of a prefilter state.)
        this.skipped =
            run {
                val skipped1 = skipped.takeIf { it >= 0 }?.toUInt()
                if (skipped1 != null) {
                    rustSaturatingAdd(this.skipped, skipped1)
                } else {
                    UInt.MAX_VALUE
                }
            }
    }

    /**
     * Return true if and only if this state indicates that a prefilter is
     * still effective.
     */
    public open fun isEffective(): Boolean {
        if (this.isInert()) {
            return false
        }
        if (this.skips() < PrefilterState.MIN_SKIPS) {
            return true
        }
        if (this.skipped >= PrefilterState.MIN_SKIP_BYTES * this.skips()) {
            return true
        }
        // We're inert.
        this.skips = 0u
        return false
    }

    /**
     * Returns true if the prefilter this state represents should no longer
     * be used.
     */
    public open fun isInert(): Boolean = this.skips == 0u

    /**
     * Returns the total number of times the prefilter has been used.
     */
    public open fun skips(): UInt {
        // Remember, `0` is a sentinel value indicating inertness, so we
        // always need to subtract `1` to get our actual number of skips.
        return rustSaturatingSub(this.skips, 1u)
    }

    public companion object {
        public fun typeLayout(): TypeLayout<PrefilterState> =
            object : TypeLayout<PrefilterState> {
                override val alignBytes: Long = 4L
                override val sizeBytes: Long = 8L
                override fun readNative(addr: Long): PrefilterState =
                    PrefilterState(
                        (PrimitiveLayouts.U32).readNative(addr),
                        (PrimitiveLayouts.U32).readNative(addr + 4L),
                    )
                override fun writeNative(addr: Long, value: PrefilterState) {
                    (PrimitiveLayouts.U32).writeNative(addr, value.skips)
                    (PrimitiveLayouts.U32).writeNative(addr + 4L, value.skipped)
                }
                override fun readBytes(buf: ByteArray, offset: Int): PrefilterState =
                    PrefilterState(
                        (PrimitiveLayouts.U32).readBytes(buf, offset),
                        (PrimitiveLayouts.U32).readBytes(buf, offset + 4),
                    )
                override fun writeBytes(buf: ByteArray, offset: Int, value: PrefilterState) {
                    (PrimitiveLayouts.U32).writeBytes(buf, offset, value.skips)
                    (PrimitiveLayouts.U32).writeBytes(buf, offset + 4, value.skipped)
                }
            }

        /**
         * The minimum number of skip attempts to try before considering whether
         * a prefilter is effective or not.
         */
        public val MIN_SKIPS: UInt = 50u

        /**
         * The minimum amount of bytes that skipping must average.
         *
         * This value was chosen based on varying it and checking
         * the microbenchmarks. In particular, this can impact the
         * pathological/repeated-(huge,small) benchmarks quite a bit if it's set
         * too low.
         */
        public val MIN_SKIP_BYTES: UInt = 8u

        /**
         * Create a fresh prefilter state.
         */
        public fun new(): PrefilterState = PrefilterState(skips = 1u, skipped = 0u)
    }
}

/**
 * A combination of prefilter effectiveness state and the prefilter itself.
 */
internal open class Pre(
    /**
     * State that tracks the effectiveness of a prefilter.
     */
    public var prestate: PrefilterState,
    /**
     * The actual prefilter.
     */
    public var prestrat: Prefilter,
) {
    /**
     * Call this prefilter on the given haystack with the given needle.
     */
    public open fun find(haystack: List<UByte>): Int? {
        val result = this.prestrat.find(haystack)
        this.prestate.update((result ?: haystack.size))
        return result
    }

    /**
     * Return true if and only if this prefilter should be used.
     */
    public open fun isEffective(): Boolean = this.prestate.isEffective()
}

/**
 * Returns true if the needle has the right characteristics for a vector
 * algorithm to handle the entirety of substring search.
 *
 * Vector algorithms can be used for prefilters for other substring search
 * algorithms (like Two-Way), but they can also be used for substring search
 * on their own. When used for substring search, vector algorithms will
 * quickly identify candidate match positions (just like in the prefilter
 * case), but instead of returning the candidate position they will try to
 * confirm the match themselves. Confirmation happens via `memcmp`. This
 * works well for short needles, but can break down when many false candidate
 * positions are generated for large needles. Thus, we only permit vector
 * algorithms to own substring search when the needle is of a certain length.
 */
internal fun doPackedSearch(needle: List<UByte>): Boolean {
    /**
     * The minimum length of a needle required for this algorithm. The minimum
     * is 2 since a length of 1 should just use memchr and a length of 0 isn't
     * a case handled by this searcher.
     */
    val MIN_LEN: Int = 2

    /**
     * The maximum length of a needle required for this algorithm.
     *
     * In reality, there is no hard max here. The code below can handle any
     * length needle. (Perhaps that suggests there are missing optimizations.)
     * Instead, this is a heuristic and a bound guaranteeing our linear time
     * complexity.
     *
     * It is a heuristic because when a candidate match is found, memcmp is
     * run. For very large needles with lots of false positives, memcmp can
     * make the code run quite slow.
     *
     * It is a bound because the worst case behavior with memcmp is
     * multiplicative in the size of the needle and haystack, and we want
     * to keep that additive. This bound ensures we still meet that bound
     * theoretically, since it's just a constant. We aren't acting in bad
     * faith here, memcmp on tiny needles is so fast that even in pathological
     * cases (see pathological vector benchmarks), this is still just as fast
     * or faster in practice.
     *
     * This specific number was chosen by tweaking a bit and running
     * benchmarks. The rare-medium-needle, for example, gets about 5% faster
     * by using this algorithm instead of a prefilter-accelerated Two-Way.
     * There's also a theoretical desire to keep this number reasonably
     * low, to mitigate the impact of pathological cases. I did try 64, and
     * some benchmarks got a little better, and others (particularly the
     * pathological ones), got a lot worse. So... 32 it is?
     */
    val MAX_LEN: Int = 32
    return MIN_LEN <= needle.size && needle.size <= MAX_LEN
}
