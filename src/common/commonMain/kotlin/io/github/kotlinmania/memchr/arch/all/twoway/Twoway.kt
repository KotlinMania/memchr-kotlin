// port-lint: source arch/all/twoway.rs
package io.github.kotlinmania.memchr.arch.all.twoway

import io.github.kotlinmania.memchr.arch.all.isPrefix
import io.github.kotlinmania.memchr.arch.all.isSuffix
import io.github.kotlinmania.memchr.arch.all.normalizeUByteList
import io.github.kotlinmania.memchr.memmem.searcher.Pre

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
public class Finder(
    public var value: TwoWay,
) {
    internal fun clone(): Finder = Finder(value = value.clone())

    /**
     * Returns the first occurrence of `needle` in the given `haystack`, or
     * `null` if no such occurrence could be found.
     *
     * The `needle` given must be the same as the `needle` provided to
     * [Finder.new].
     *
     * An empty `needle` results in a match at every position in a haystack,
     * including at `haystack.size`.
     */
    public fun find(haystack: List<UByte>, needle: List<UByte>): Int? =
        this.findWithPrefilter(null, haystack.normalizeUByteList(), needle.normalizeUByteList())

    /**
     * This is like [Finder.find], but it accepts a prefilter for
     * accelerating searches.
     */
    internal fun findWithPrefilter(pre: Pre?, haystack: List<UByte>, needle: List<UByte>): Int? =
        when (val matchVal = this.value.shift) {
            is Shift.Small -> this.findSmallImp(pre, haystack, needle, matchVal.period)
            is Shift.Large -> this.findLargeImp(pre, haystack, needle, matchVal.shift)
        }

    internal fun findSmallImp(
        pre: Pre?,
        haystack: List<UByte>,
        needle: List<UByte>,
        period: Int,
    ): Int? {
        var pos = 0
        var shift = 0
        if (needle.isEmpty()) {
            return pos
        }
        val lastBytePos = needle.size - 1
        while (pos + needle.size <= haystack.size) {
            var i = maxOf(this.value.criticalPos, shift)
            if (pre != null && pre.isEffective()) {
                val skip = pre.find(haystack.subList(pos, haystack.size)) ?: return null
                pos += skip
                shift = 0
                i = this.value.criticalPos
                if (pos + needle.size > haystack.size) {
                    return null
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

    internal fun findLargeImp(
        pre: Pre?,
        haystack: List<UByte>,
        needle: List<UByte>,
        shift: Int,
    ): Int? {
        var pos = 0
        if (needle.isEmpty()) {
            return pos
        }
        val lastBytePos = needle.size - 1
        outer@ while (pos + needle.size <= haystack.size) {
            if (pre != null && pre.isEffective()) {
                val skip = pre.find(haystack.subList(pos, haystack.size)) ?: return null
                pos += skip
                if (pos + needle.size > haystack.size) {
                    return null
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
         * including at `haystack.size`.
         */
        public fun new(needle: List<UByte>): Finder {
            val n = needle.normalizeUByteList()
            val byteset = ApproximateByteSet.new(n)
            val minSuffix = Suffix.forward(n, SuffixKind.Minimal)
            val maxSuffix = Suffix.forward(n, SuffixKind.Maximal)
            val (periodLowerBound, criticalPos) =
                if (minSuffix.pos > maxSuffix.pos) {
                    kotlin.Pair(minSuffix.period, minSuffix.pos)
                } else {
                    kotlin.Pair(maxSuffix.period, maxSuffix.pos)
                }
            val shift = Shift.forward(n, periodLowerBound, criticalPos)
            return Finder(TwoWay(byteset = byteset, criticalPos = criticalPos, shift = shift))
        }
    }
}

/**
 * A reverse substring searcher that uses the Two-Way algorithm.
 */
public class FinderRev(
    public var value: TwoWay,
) {
    internal fun clone(): FinderRev = FinderRev(value = value.clone())

    /**
     * Returns the last occurrence of `needle` in the given `haystack`, or
     * `null` if no such occurrence could be found.
     *
     * The `needle` given must be the same as the `needle` provided to
     * [FinderRev.new].
     *
     * An empty `needle` results in a match at every position in a haystack,
     * including at `haystack.size`.
     */
    public fun rfind(haystack: List<UByte>, needle: List<UByte>): Int? {
        val h = haystack.normalizeUByteList()
        val n = needle.normalizeUByteList()
        return when (val matchVal = this.value.shift) {
            is Shift.Small -> this.rfindSmallImp(h, n, matchVal.period)
            is Shift.Large -> this.rfindLargeImp(h, n, matchVal.shift)
        }
    }

    internal fun rfindSmallImp(haystack: List<UByte>, needle: List<UByte>, period: Int): Int? {
        val nlen = needle.size
        var pos = haystack.size
        var shift = nlen
        val firstByte = needle.firstOrNull() ?: return pos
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
            if (i > 0 || firstByte != haystack[pos - nlen]) {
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

    internal fun rfindLargeImp(haystack: List<UByte>, needle: List<UByte>, shift: Int): Int? {
        val nlen = needle.size
        var pos = haystack.size
        val firstByte = needle.firstOrNull() ?: return pos
        while (pos >= nlen) {
            if (!this.value.byteset.contains(haystack[pos - nlen])) {
                pos -= nlen
                continue
            }
            var i = this.value.criticalPos
            while (i > 0 && needle[i - 1] == haystack[pos - nlen + i - 1]) {
                i -= 1
            }
            if (i > 0 || firstByte != haystack[pos - nlen]) {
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
         * including at `haystack.size`.
         */
        public fun new(needle: List<UByte>): FinderRev {
            val n = needle.normalizeUByteList()
            val byteset = ApproximateByteSet.new(n)
            val minSuffix = Suffix.reverse(n, SuffixKind.Minimal)
            val maxSuffix = Suffix.reverse(n, SuffixKind.Maximal)
            val (periodLowerBound, criticalPos) =
                if (minSuffix.pos < maxSuffix.pos) {
                    kotlin.Pair(minSuffix.period, minSuffix.pos)
                } else {
                    kotlin.Pair(maxSuffix.period, maxSuffix.pos)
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
 */
public class TwoWay(
    /**
     * A small bitset used as a quick prefilter.
     */
    public var byteset: ApproximateByteSet,
    /**
     * A critical position in needle.
     */
    public var criticalPos: Int,
    /**
     * The amount we shift by in the Two-Way search algorithm.
     */
    public var shift: Shift,
) {
    internal fun clone(): TwoWay =
        TwoWay(byteset = byteset.clone(), criticalPos = criticalPos, shift = shift)
}

/**
 * A representation of the amount we're allowed to shift by during Two-Way
 * search.
 */
public sealed class Shift {
    public data class Small(public var period: Int) : Shift()

    public data class Large(public var shift: Int) : Shift()

    public companion object {
        /**
         * Compute the shift for a given needle in the forward direction.
         */
        public fun forward(needle: List<UByte>, periodLowerBound: Int, criticalPos: Int): Shift {
            val large = maxOf(criticalPos, needle.size - criticalPos)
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
         */
        public fun reverse(needle: List<UByte>, periodLowerBound: Int, criticalPos: Int): Shift {
            val large = maxOf(criticalPos, needle.size - criticalPos)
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
public class Suffix(
    /**
     * The starting position of this suffix.
     */
    public var pos: Int,
    /**
     * The period of this suffix.
     */
    public var period: Int,
) {
    public companion object {
        public fun forward(needle: List<UByte>, kind: SuffixKind): Suffix {
            var suffix = Suffix(pos = 0, period = 1)
            var candidateStart = 1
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
            var suffix = Suffix(pos = needle.size, period = 1)
            if (needle.size <= 1) {
                return suffix
            }
            var candidateStart = needle.size - 1
            var offset = 0
            while (offset < candidateStart) {
                val current = needle[suffix.pos - offset - 1]
                val candidate = needle[candidateStart - offset - 1]
                when (kind.cmp(current, candidate)) {
                    SuffixOrdering.Accept -> {
                        suffix = Suffix(pos = candidateStart, period = 1)
                        candidateStart -= 1
                        offset = 0
                    }
                    SuffixOrdering.Skip -> {
                        candidateStart -= offset + 1
                        offset = 0
                        suffix.period = suffix.pos - candidateStart
                    }
                    SuffixOrdering.Push -> {
                        if (offset + 1 == suffix.period) {
                            candidateStart -= suffix.period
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
     */
    public data object Minimal : SuffixKind()

    /**
     * Extract the largest lexicographic suffix from a string.
     */
    public data object Maximal : SuffixKind()

    /**
     * Compares corresponding bytes between two suffixes.
     */
    public fun cmp(current: UByte, candidate: UByte): SuffixOrdering =
        when {
            this === Minimal && candidate < current -> SuffixOrdering.Accept
            this === Minimal && candidate > current -> SuffixOrdering.Skip
            this === Minimal -> SuffixOrdering.Push
            this === Maximal && candidate > current -> SuffixOrdering.Accept
            this === Maximal && candidate < current -> SuffixOrdering.Skip
            else -> SuffixOrdering.Push
        }
}

/**
 * The result of comparing corresponding bytes between two suffixes.
 */
public sealed class SuffixOrdering {
    public data object Accept : SuffixOrdering()

    public data object Skip : SuffixOrdering()

    public data object Push : SuffixOrdering()
}

/**
 * A bitset used to track whether a particular byte exists in a needle or not.
 */
public class ApproximateByteSet(
    public var value: ULong,
) {
    internal fun clone(): ApproximateByteSet = ApproximateByteSet(value = value)

    /**
     * Return true if and only if the given byte might be in this set. This
     * may return a false positive, but will never return a false negative.
     */
    public fun contains(byte: UByte): Boolean =
        (this.value and (1uL shl (byte % 64u).toInt())) != 0uL

    public companion object {
        /**
         * Create a new set from the given needle.
         */
        public fun new(needle: List<UByte>): ApproximateByteSet {
            var bits = 0uL
            for (b in needle) {
                bits = bits or (1uL shl (b % 64u).toInt())
            }
            return ApproximateByteSet(bits)
        }
    }
}
