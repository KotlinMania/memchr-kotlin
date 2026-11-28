// port-lint: source arch/all/twoway.rs
package io.github.kotlinmania.memchr.arch.all.twoway

import io.github.kotlinmania.memchr.arch.all.isPrefix
import io.github.kotlinmania.memchr.arch.all.isSuffix
import io.github.kotlinmania.memchr.arch.all.twoway.SuffixOrdering.*
import io.github.kotlinmania.memchr.memmem.searcher.Pre
import io.github.kotlinmania.memchr.normalizeUByteList
import io.github.kotlinmania.rustlang.core.mem.PrimitiveLayouts
import io.github.kotlinmania.rustlang.core.mem.TypeLayout
import kotlin.math.max

// An implementation of the [Two-Way substring search algorithm][two-way].
//
// [Finder] can be built for forward searches, while [FinderRev] can be built
// for reverse searches.
//
// Two-Way makes for a nice general purpose substring search algorithm because of
// its time and space complexity properties. It also performs well in practice.
// Namely, with `m = len(needle)` and `n = len(haystack)`, Two-Way takes `O(m)`
// time to create a finder, `O(1)` space and `O(n)` search time. In other words,
// the preprocessing step is quick, doesn't require any heap memory and the worst
// case search time is guaranteed to be linear in the haystack regardless of the
// size of the needle.
//
// While vector algorithms will usually beat Two-Way handedly, vector algorithms
// also usually have pathological or edge cases that are better handled by Two-Way.
// Moreover, not all targets support vector algorithms or implementations for them
// simply may not exist yet.
//
// Two-Way can be found in the `memmem` implementations in at least [GNU libc] and
// [musl].
//
// [two-way]: https://en.wikipedia.org/wiki/Two-wayString-matchingAlgorithm
// [GNU libc]: https://www.gnu.org/software/libc/
// [musl]: https://www.musl-libc.org/

/**
 * A forward substring searcher that uses the Two-Way algorithm.
 */
public open class Finder(
    public var value: TwoWay,
) {
    public var field0: TwoWay
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): Finder = Finder(value)

    /**
     * Returns the first occurrence of `needle` in the given `haystack`, or
     * `None` if no such occurrence could be found.
     *
     * The `needle` given must be the same as the `needle` provided to
     * [Finder.new].
     *
     * An empty `needle` results in a match at every position in a haystack,
     * including at `haystack.len()`.
     */
    public open fun find(haystack: List<UByte>, needle: List<UByte>): Int? = this.findWithPrefilter(null, haystack.normalizeUByteList(), needle.normalizeUByteList())

    /**
     * This is like [Finder.find], but it accepts a prefilter for
     * accelerating searches.
     *
     * Currently this is not exposed in the public API because, at the time
     * of writing, I didn't want to spend time thinking about how to expose
     * the prefilter infrastructure (if at all). If you have a compelling use
     * case for exposing this routine, please create an issue. Do *not* open
     * a PR that just exposes `Pre` and friends. Exporting this routine will
     * require API design.
     */
    internal open fun findWithPrefilter(pre: Pre?, haystack: List<UByte>, needle: List<UByte>): Int? {
        val h = haystack.normalizeUByteList()
        val n = needle.normalizeUByteList()
        return when (val matchVal = this.value.shift) {
            is Shift.Small -> {
                val period = matchVal.period
                this.findSmallImp(pre, h, n, period)
            }
            is Shift.Large -> {
                val shift = matchVal.shift
                this.findLargeImp(pre, h, n, shift)
            }
        }
    }

    // Each of the two search implementations below can be accelerated by a
    // prefilter, but it is not always enabled. To avoid its overhead when
    // its disabled, we explicitly inline each search implementation based on
    // whether a prefilter will be used or not. The decision on which to use
    // is made in the parent meta searcher.
    internal open fun findSmallImp(pre: Pre?, haystack: List<UByte>, needle: List<UByte>, period: Int): Int? {
        var pos = 0
        var shift = 0
        val lastBytePos =
            if (needle.isEmpty()) {
                return pos
            } else {
                needle.size - 1
            }
        while (pos + needle.size <= haystack.size) {
            var i = max(this.value.criticalPos, shift)
            when (val matchVal1 = pre) {
                null -> {}
                else -> {
                    val pre1 = matchVal1
                    if (pre1.isEffective()) {
                        pos += (pre1.find(haystack.subList(pos, haystack.size)) ?: return null)
                        shift = 0
                        i = this.value.criticalPos
                        if (pos + needle.size > haystack.size) {
                            return null
                        }
                    }
                }
            }
            if (!this.value.byteset.contains(haystack[pos + lastBytePos])) {
                pos += needle.size
                shift = 0
                continue
            }
            while (i < needle.size && needle[i] == haystack[pos + i]) {
                i += 1
            }
            if (i < needle.size) {
                pos += i - this.value.criticalPos + 1
                shift = 0
            } else {
                var j = this.value.criticalPos
                while (j > shift && needle[j] == haystack[pos + j]) {
                    j -= 1
                }
                if (j <= shift && needle[shift] == haystack[pos + shift]) {
                    return pos
                }
                pos += period
                shift = needle.size - period
            }
        }
        return null
    }

    internal open fun findLargeImp(pre: Pre?, haystack: List<UByte>, needle: List<UByte>, shift: Int): Int? {
        var pos = 0
        val lastBytePos =
            if (needle.isEmpty()) {
                return pos
            } else {
                needle.size - 1
            }
        outer@ while (pos + needle.size <= haystack.size) {
            when (val matchVal1 = pre) {
                null -> {}
                else -> {
                    val pre1 = matchVal1
                    if (pre1.isEffective()) {
                        pos += (pre1.find(haystack.subList(pos, haystack.size)) ?: return null)
                        if (pos + needle.size > haystack.size) {
                            return null
                        }
                    }
                }
            }
            if (!this.value.byteset.contains(haystack[pos + lastBytePos])) {
                pos += needle.size
                continue
            }
            var i = this.value.criticalPos
            while (i < needle.size && needle[i] == haystack[pos + i]) {
                i += 1
            }
            if (i < needle.size) {
                pos += i - this.value.criticalPos + 1
            } else {
                for (j in (this.value.criticalPos - 1) downTo 0) {
                    if (needle[j] != haystack[pos + j]) {
                        pos += shift
                        continue@outer
                    }
                }
                return pos
            }
        }
        return null
    }

    public companion object {
        /**
         * Create a searcher that finds occurrences of the given `needle`.
         *
         * An empty `needle` results in a match at every position in a haystack,
         * including at `haystack.len()`.
         */
        public fun new(needle: List<UByte>): Finder {
            val n = needle.normalizeUByteList()
            val byteset = ApproximateByteSet.new(n)
            val minSuffix = Suffix.forward(n, SuffixKind.Minimal)
            val maxSuffix = Suffix.forward(n, SuffixKind.Maximal)
            val (periodLowerBound, criticalPos) =
                if (minSuffix.pos > maxSuffix.pos) {
                    Pair(minSuffix.period, minSuffix.pos)
                } else {
                    Pair(maxSuffix.period, maxSuffix.pos)
                }
            val shift = Shift.forward(n, periodLowerBound, criticalPos)
            return Finder(TwoWay(byteset = byteset, criticalPos = criticalPos, shift = shift))
        }
    }
}

/**
 * A reverse substring searcher that uses the Two-Way algorithm.
 */
public open class FinderRev(
    public var value: TwoWay,
) {
    public var field0: TwoWay
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): FinderRev = FinderRev(value)

    /**
     * Returns the last occurrence of `needle` in the given `haystack`, or
     * `None` if no such occurrence could be found.
     *
     * The `needle` given must be the same as the `needle` provided to
     * [FinderRev.new].
     *
     * An empty `needle` results in a match at every position in a haystack,
     * including at `haystack.len()`.
     */
    public open fun rfind(haystack: List<UByte>, needle: List<UByte>): Int? {
        val h = haystack.normalizeUByteList()
        val n = needle.normalizeUByteList()
        // For the reverse case, we don't use a prefilter. It's plausible that
        // perhaps we should, but it's a lot of additional code to do it, and
        // it's not clear that it's actually worth it. If you have a really
        // compelling use case for this, please file an issue.
        return when (val matchVal = this.value.shift) {
            is Shift.Small -> {
                val period = matchVal.period
                this.rfindSmallImp(h, n, period)
            }
            is Shift.Large -> {
                val shift = matchVal.shift
                this.rfindLargeImp(h, n, shift)
            }
        }
    }

    public open fun rfindSmallImp(haystack: List<UByte>, needle: List<UByte>, period: Int): Int? {
        val nlen = needle.size
        var pos = haystack.size
        var shift = nlen
        val firstByte1 =
            when (val matchVal = needle.firstOrNull()) {
                null -> {
                    return pos
                }
                else -> {
                    val firstByte = matchVal
                    firstByte
                }
            }
        while (pos >= nlen) {
            if (!this.value.byteset.contains(haystack[pos - nlen])) {
                pos -= nlen
                shift = nlen
                continue
            }
            var i = minOf(this.value.criticalPos, shift)
            while (i > 0 && needle[i - 1] == haystack[pos - nlen + i - 1]) {
                i -= 1
            }
            if (i > 0 || firstByte1 != haystack[pos - nlen]) {
                pos -= this.value.criticalPos - i + 1
                shift = nlen
            } else {
                var j = this.value.criticalPos
                while (j < shift && needle[j] == haystack[pos - nlen + j]) {
                    j += 1
                }
                if (j >= shift) {
                    return pos - nlen
                }
                pos -= period
                shift = period
            }
        }
        return null
    }

    public open fun rfindLargeImp(haystack: List<UByte>, needle: List<UByte>, shift: Int): Int? {
        val nlen = needle.size
        var pos = haystack.size
        val firstByte1 =
            when (val matchVal = needle.firstOrNull()) {
                null -> {
                    return pos
                }
                else -> {
                    val firstByte = matchVal
                    firstByte
                }
            }
        while (pos >= nlen) {
            if (!this.value.byteset.contains(haystack[pos - nlen])) {
                pos -= nlen
                continue
            }
            var i = this.value.criticalPos
            while (i > 0 && needle[i - 1] == haystack[pos - nlen + i - 1]) {
                i -= 1
            }
            if (i > 0 || firstByte1 != haystack[pos - nlen]) {
                pos -= this.value.criticalPos - i + 1
            } else {
                var j = this.value.criticalPos
                while (j < nlen && needle[j] == haystack[pos - nlen + j]) {
                    j += 1
                }
                if (j == nlen) {
                    return pos - nlen
                }
                pos -= shift
            }
        }
        return null
    }

    public companion object {
        /**
         * Create a searcher that finds occurrences of the given `needle`.
         *
         * An empty `needle` results in a match at every position in a haystack,
         * including at `haystack.len()`.
         */
        public fun new(needle: List<UByte>): FinderRev {
            val n = needle.normalizeUByteList()
            val byteset = ApproximateByteSet.new(n)
            val minSuffix = Suffix.reverse(n, SuffixKind.Minimal)
            val maxSuffix = Suffix.reverse(n, SuffixKind.Maximal)
            val (periodLowerBound, criticalPos) =
                if (minSuffix.pos < maxSuffix.pos) {
                    Pair(minSuffix.period, minSuffix.pos)
                } else {
                    Pair(maxSuffix.period, maxSuffix.pos)
                }
            val shift = Shift.reverse(n, periodLowerBound, criticalPos)
            return FinderRev(TwoWay(byteset = byteset, criticalPos = criticalPos, shift = shift))
        }
    }
}

/**
 * An implementation of the TwoWay substring search algorithm.
 *
 * This searcher supports forward and reverse search, although not
 * simultaneously. It runs in `O(n + m)` time and `O(1)` space, where
 * `n ~ len(needle)` and `m ~ len(haystack)`.
 *
 * The implementation here roughly matches that which was developed by
 * Crochemore and Perrin in their 1991 paper "Two-way string-matching." The
 * changes in this implementation are 1) the use of zero-based indices, 2) a
 * heuristic skip table based on the last byte (borrowed from Rust's standard
 * library) and 3) the addition of heuristics for a fast skip loop. For (3),
 * callers can pass any kind of prefilter they want, but usually it's one
 * based on a heuristic that uses an approximate background frequency of bytes
 * to choose rare bytes to quickly look for candidate match positions. Note
 * though that currently, this prefilter functionality is not exposed directly
 * in the public API. (File an issue if you want it and provide a use case
 * please.)
 *
 * The heuristic for fast skipping is automatically shut off if it's
 * detected to be ineffective at search time. Generally, this only occurs in
 * pathological cases. But this is generally necessary in order to preserve
 * a `O(n + m)` time bound.
 *
 * The code below is fairly complex and not obviously correct at all. It's
 * likely necessary to read the Two-Way paper cited above in order to fully
 * grok this code. The essence of it is:
 *
 * 1. Do something to detect a "critical" position in the needle.
 * 2. For the current position in the haystack, look if `needle[critical ..]`
 * matches at that position.
 * 3. If so, look if `needle[.. critical]` matches.
 * 4. If a mismatch occurs, shift the search by some amount based on the
 * critical position and a pre-computed shift.
 *
 * This type is wrapped in the forward and reverse finders that expose
 * consistent forward or reverse APIs.
 */
public open class TwoWay(
    /**
     * A small bitset used as a quick prefilter (in addition to any prefilter
     * given by the caller). Namely, a bit `i` is set if and only if `b % 64 == i`
     * for any `b == needle[i]`.
     *
     * When used as a prefilter, if the last byte at the current candidate
     * position is NOT in this set, then we can skip that entire candidate
     * position (the length of the needle). This is essentially the shift
     * trick found in Boyer-Moore, but only applied to bytes that don't appear
     * in the needle.
     *
     * N.B. This trick was inspired by something similar in std's
     * implementation of Two-Way.
     */
    public var byteset: ApproximateByteSet,
    /**
     * A critical position in needle. Specifically, this position corresponds
     * to beginning of either the minimal or maximal suffix in needle. (N.B.
     * See SuffixType below for why "minimal" isn't quite the correct word
     * here.)
     *
     * This is the position at which every search begins. Namely, search
     * starts by scanning text to the right of this position, and only if
     * there's a match does the text to the left of this position get scanned.
     */
    public var criticalPos: Int,
    /**
     * The amount we shift by in the Two-Way search algorithm. This
     * corresponds to the "small period" and "large period" cases.
     */
    public var shift: Shift,
) {
    public open fun clone(): TwoWay = TwoWay(byteset, criticalPos, shift)
}

/**
 * A representation of the amount we're allowed to shift by during Two-Way
 * search.
 *
 * When computing a critical factorization of the needle, we find the position
 * of the critical factorization by finding the needle's maximal (or minimal)
 * suffix, along with the period of that suffix. It turns out that the period
 * of that suffix is a lower bound on the period of the needle itself.
 *
 * This lower bound is equivalent to the actual period of the needle in
 * some cases. To describe that case, we denote the needle as `x` where
 * `x = uv` and `v` is the lexicographic maximal suffix of `v`. The lower
 * bound given here is always the period of `v`, which is `<= period(x)`. The
 * case where `period(v) == period(x)` occurs when `len(u)<(len(x) / 2)` and
 * where `u` is a suffix of `v[0 .. period(v)]`.
 *
 * This case is important because the search algorithm for when the
 * periods are equivalent is slightly different than the search algorithm
 * for when the periods are not equivalent. In particular, when they aren't
 * equivalent, we know that the period of the needle is no less than half its
 * length. In this case, we shift by an amount less than or equal to the
 * period of the needle (determined by the maximum length of the components
 * of the critical factorization of `x`, i.e., `max(len(u), len(v))`)..
 *
 * The above two cases are represented by the variants below. Each entails
 * a different instantiation of the Two-Way search algorithm.
 *
 * N.B. If we could find a way to compute the exact period in all cases,
 * then we could collapse this case analysis and simplify the algorithm. The
 * Two-Way paper suggests this is possible, but more reading is required to
 * grok why the authors didn't pursue that path.
 */
public sealed class Shift {
    public data class Small(
        public var period: Int,
    ) : Shift()
    public data class Large(
        public var shift: Int,
    ) : Shift()

    public companion object {
        /**
         * Compute the shift for a given needle in the forward direction.
         *
         * This requires a lower bound on the period and a critical position.
         * These can be computed by extracting both the minimal and maximal
         * lexicographic suffixes, and choosing the right-most starting position.
         * The lower bound on the period is then the period of the chosen suffix.
         */
        public fun forward(needle: List<UByte>, periodLowerBound: Int, criticalPos: Int): Shift {
            val large = max(criticalPos, needle.size - criticalPos)
            if (criticalPos * 2 >= needle.size) {
                return Shift.Large(shift = large)
            }
            val u = needle.subList(0, criticalPos)
            val v = needle.subList(criticalPos, needle.size)
            if (!isSuffix(v.subList(0, periodLowerBound), u)) {
                return Shift.Large(shift = large)
            }
            return Shift.Small(period = periodLowerBound)
        }

        /**
         * Compute the shift for a given needle in the reverse direction.
         *
         * This requires a lower bound on the period and a critical position.
         * These can be computed by extracting both the minimal and maximal
         * lexicographic suffixes, and choosing the left-most starting position.
         * The lower bound on the period is then the period of the chosen suffix.
         */
        public fun reverse(needle: List<UByte>, periodLowerBound: Int, criticalPos: Int): Shift {
            val large = max(criticalPos, needle.size - criticalPos)
            if ((needle.size - criticalPos) * 2 >= needle.size) {
                return Shift.Large(shift = large)
            }
            val v = needle.subList(0, criticalPos)
            val u = needle.subList(criticalPos, needle.size)
            if (!isPrefix(v.subList(v.size - periodLowerBound, v.size), u)) {
                return Shift.Large(shift = large)
            }
            return Shift.Small(period = periodLowerBound)
        }
    }
}

/**
 * A suffix extracted from a needle along with its period.
 */
public open class Suffix(
    /**
     * The starting position of this suffix.
     *
     * If this is a forward suffix, then `bytes[pos ..]` can be used. If this
     * is a reverse suffix, then `bytes[.. pos]` can be used. That is, for
     * forward suffixes, this is an inclusive starting position, where as for
     * reverse suffixes, this is an exclusive ending position.
     */
    public var pos: Int,
    /**
     * The period of this suffix.
     *
     * Note that this is NOT necessarily the period of the string from which
     * this suffix comes from. (It is always less than or equal to the period
     * of the original string.)
     */
    public var period: Int,
) {
    public companion object {
        public fun typeLayout(): TypeLayout<Suffix> =
            object : TypeLayout<Suffix> {
                override val alignBytes: Long = 8L
                override val sizeBytes: Long = 16L
                override fun readNative(addr: Long): Suffix =
                    Suffix(
                        (PrimitiveLayouts.USIZE64).readNative(addr),
                        (PrimitiveLayouts.USIZE64).readNative(addr + 8L),
                    )
                override fun writeNative(addr: Long, value: Suffix) {
                    (PrimitiveLayouts.USIZE64).writeNative(addr, value.pos)
                    (PrimitiveLayouts.USIZE64).writeNative(addr + 8L, value.period)
                }
                override fun readBytes(buf: ByteArray, offset: Int): Suffix =
                    Suffix(
                        (PrimitiveLayouts.USIZE64).readBytes(buf, offset),
                        (PrimitiveLayouts.USIZE64).readBytes(buf, offset + 8),
                    )
                override fun writeBytes(buf: ByteArray, offset: Int, value: Suffix) {
                    (PrimitiveLayouts.USIZE64).writeBytes(buf, offset, value.pos)
                    (PrimitiveLayouts.USIZE64).writeBytes(buf, offset + 8, value.period)
                }
            }

        public fun forward(needle: List<UByte>, kind: SuffixKind): Suffix {
            // suffix represents our maximal (or minimal) suffix, along with
            // its period.
            var suffix = Suffix(pos = 0, period = 1)
            // The start of a suffix in `needle` that we are considering as a
            // more maximal (or minimal) suffix than what's in `suffix`.
            var candidateStart = 1
            // The current offset of our suffixes that we're comparing.
            //
            // When the characters at this offset are the same, then we mush on
            // to the next position since no decision is possible. When the
            // candidate's character is greater (or lesser) than the corresponding
            // character than our current maximal (or minimal) suffix, then the
            // current suffix is changed over to the candidate and we restart our
            // search. Otherwise, the candidate suffix is no good and we restart
            // our search on the next candidate.
            //
            // The three cases above correspond to the three cases in the loop
            // below.
            var offset = 0
            while (candidateStart + offset < needle.size) {
                val current = needle[suffix.pos + offset]
                val candidate = needle[candidateStart + offset]
                when (kind.cmp(current, candidate)) {
                    SuffixOrdering.Accept -> {
                        suffix = Suffix(pos = candidateStart, period = 1)
                        candidateStart += 1
                        offset = 0
                    }
                    SuffixOrdering.Skip -> {
                        candidateStart += offset + 1
                        offset = 0
                        suffix.period = candidateStart - suffix.pos
                    }
                    SuffixOrdering.Push -> {
                        if (offset + 1 == suffix.period) {
                            candidateStart += suffix.period
                            offset = 0
                        } else {
                            offset += 1
                        }
                    }
                }
            }
            return suffix
        }

        public fun reverse(needle: List<UByte>, kind: SuffixKind): Suffix {
            // See the comments in `forward` for how this works.
            var suffix = Suffix(pos = needle.size, period = 1)
            if (needle.size <= 1) {
                return suffix
            }
            var candidateStart1 = needle.size - 1
            var offset = 0
            while (offset < candidateStart1) {
                val current = needle[suffix.pos - offset - 1]
                val candidate = needle[candidateStart1 - offset - 1]
                when (kind.cmp(current, candidate)) {
                    SuffixOrdering.Accept -> {
                        suffix = Suffix(pos = candidateStart1, period = 1)
                        candidateStart1 -= 1
                        offset = 0
                    }
                    SuffixOrdering.Skip -> {
                        candidateStart1 -= offset + 1
                        offset = 0
                        suffix.period = suffix.pos - candidateStart1
                    }
                    SuffixOrdering.Push -> {
                        if (offset + 1 == suffix.period) {
                            candidateStart1 -= suffix.period
                            offset = 0
                        } else {
                            offset += 1
                        }
                    }
                }
            }
            return suffix
        }
    }
}

/**
 * The kind of suffix to extract.
 */
public sealed class SuffixKind {
    /**
     * Extract the smallest lexicographic suffix from a string.
     *
     * Technically, this doesn't actually pick the smallest lexicographic
     * suffix. e.g., Given the choice between `a` and `aa`, this will choose
     * the latter over the former, even though `a<aa`. The reasoning for
     * this isn't clear from the paper, but it still smells like a minimal
     * suffix.
     */
    public data object Minimal : SuffixKind()

    /**
     * Extract the largest lexicographic suffix from a string.
     *
     * Unlike `Minimal`, this really does pick the maximum suffix. e.g., Given
     * the choice between `z` and `zz`, this will choose the latter over the
     * former.
     */
    public data object Maximal : SuffixKind()

    /**
     * Returns true if and only if the given candidate byte indicates that
     * it should replace the current suffix as the maximal (or minimal)
     * suffix.
     */
    public open fun cmp(current: UByte, candidate: UByte): SuffixOrdering =
        when {
            this == SuffixKind.Minimal && candidate < current -> Accept
            this == SuffixKind.Minimal && candidate > current -> Skip
            this == SuffixKind.Minimal -> Push
            this == SuffixKind.Maximal && candidate > current -> Accept
            this == SuffixKind.Maximal && candidate < current -> Skip
            else -> Push
        }
}

/**
 * The result of comparing corresponding bytes between two suffixes.
 */
public sealed class SuffixOrdering {
    /**
     * This occurs when the given candidate byte indicates that the candidate
     * suffix is better than the current maximal (or minimal) suffix. That is,
     * the current candidate suffix should supplant the current maximal (or
     * minimal) suffix.
     */
    public data object Accept : SuffixOrdering()

    /**
     * This occurs when the given candidate byte excludes the candidate suffix
     * from being better than the current maximal (or minimal) suffix. That
     * is, the current candidate suffix should be dropped and the next one
     * should be considered.
     */
    public data object Skip : SuffixOrdering()

    /**
     * This occurs when no decision to accept or skip the candidate suffix
     * can be made, e.g., when corresponding bytes are equivalent. In this
     * case, the next corresponding bytes should be compared.
     */
    public data object Push : SuffixOrdering()
}

/**
 * A bitset used to track whether a particular byte exists in a needle or not.
 *
 * Namely, bit `i` is set if and only if byte%64==i for any byte in the
 * needle. If a particular byte in the haystack is NOT in this set, then one
 * can conclude that it is also not in the needle, and thus, one can advance
 * in the haystack by needle.len() bytes.
 */
public open class ApproximateByteSet(
    public var value: ULong,
) {
    public var field0: ULong
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): ApproximateByteSet = ApproximateByteSet(value)

    /**
     * Return true if and only if the given byte might be in this set. This
     * may return a false positive, but will never return a false negative.
     */
    public open fun contains(byte: UByte): Boolean = (this.value and (1uL shl (byte.toInt() % 64))) != 0uL

    public companion object {
        public fun typeLayout(): TypeLayout<ApproximateByteSet> =
            object : TypeLayout<ApproximateByteSet> {
                override val alignBytes: Long = 8L
                override val sizeBytes: Long = 8L
                override fun readNative(addr: Long): ApproximateByteSet =
                    ApproximateByteSet(
                        (PrimitiveLayouts.U64).readNative(addr),
                    )
                override fun writeNative(addr: Long, value: ApproximateByteSet) {
                    (PrimitiveLayouts.U64).writeNative(addr, value.value)
                }
                override fun readBytes(buf: ByteArray, offset: Int): ApproximateByteSet =
                    ApproximateByteSet(
                        (PrimitiveLayouts.U64).readBytes(buf, offset),
                    )
                override fun writeBytes(buf: ByteArray, offset: Int, value: ApproximateByteSet) {
                    (PrimitiveLayouts.U64).writeBytes(buf, offset, value.value)
                }
            }

        /**
         * Create a new set from the given needle.
         */
        public fun new(needle: List<UByte>): ApproximateByteSet {
            var bits = 0uL
            for (b in needle) {
                bits = bits or (1uL shl (b.toInt() % 64))
            }
            return ApproximateByteSet(bits)
        }
    }
}
