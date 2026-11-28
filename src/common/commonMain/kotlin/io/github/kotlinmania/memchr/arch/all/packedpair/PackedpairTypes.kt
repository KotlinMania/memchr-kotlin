package io.github.kotlinmania.memchr.arch.all.packedpair

/**
 * This trait allows the user to customize the heuristic used to determine the
 * relative frequency of a given byte in the dataset being searched.
 *
 * The use of this trait can have a dramatic impact on performance depending
 * on the type of data being searched. The details of why are explained in the
 * docs of [memmem.Prefilter]. To summarize, the core algorithm uses
 * a prefilter to quickly identify candidate matches that are later verified
 * more slowly. This prefilter is implemented in terms of trying to find
 * `rare` bytes at specific offsets that will occur less frequently in the
 * dataset. While the concept of a `rare` byte is similar for most datasets,
 * there are some specific datasets (like binary executables) that have
 * dramatically different byte distributions. For these datasets customizing
 * the byte frequency heuristic can have a massive impact on performance, and
 * might even need to be done at runtime.
 *
 * The default implementation of `HeuristicFrequencyRank` reads from the
 * static frequency table defined in `src / memmem / byteFrequencies.rs`. This
 * is optimal for most inputs, so if you are unsure of the impact of using a
 * custom `HeuristicFrequencyRank` you should probably just use the default.
 *
 * # Example
 *
 * ```kotlin
 * @file:OptIn(ExperimentalUnsignedTypes.cls)
 *
 * import memchr.memmem.FinderBuilder
 *
 * public fun doctestEntry() {
 *     / **
 *      * A byte-frequency table that is good for scanning binary executables.
 *      * /
 *     open class Binary : HeuristicFrequencyRank {
 *         public override fun rank(byte: UByte): UByte {
 *             val TABLE: UByteArray = ubyteArrayOf(255u, 128u, 61u, 43u, 50u, 41u, 27u, 28u, 57u, 15u, 21u, 13u, 24u, 17u, 17u, 89u, 58u, 16u, 11u, 7u, 14u, 23u, 7u, 6u, 24u, 9u, 6u, 5u, 9u, 4u, 7u, 16u, 68u, 11u, 9u, 6u, 88u, 7u, 4u, 4u, 23u, 9u, 4u, 8u, 8u, 5u, 10u, 4u, 30u, 11u, 9u, 24u, 11u, 5u, 5u, 5u, 19u, 11u, 6u, 17u, 9u, 9u, 6u, 8u, 48u, 58u, 11u, 14u, 53u, 40u, 9u, 9u, 254u, 35u, 3u, 6u, 52u, 23u, 6u, 6u, 27u, 4u, 7u, 11u, 14u, 13u, 10u, 11u, 11u, 5u, 2u, 10u, 16u, 12u, 6u, 19u, 19u, 20u, 5u, 14u, 16u, 31u, 19u, 7u, 14u, 20u, 4u, 4u, 19u, 8u, 18u, 20u, 24u, 1u, 25u, 19u, 58u, 29u, 10u, 5u, 15u, 20u, 2u, 2u, 9u, 4u, 3u, 5u, 51u, 11u, 4u, 53u, 23u, 39u, 6u, 4u, 13u, 81u, 4u, 186u, 5u, 67u, 3u, 2u, 15u, 0u, 0u, 1u, 3u, 2u, 0u, 0u, 5u, 0u, 0u, 0u, 2u, 0u, 0u, 0u, 12u, 2u, 1u, 1u, 3u, 1u, 1u, 1u, 6u, 1u, 2u, 1u, 3u, 1u, 1u, 2u, 9u, 1u, 1u, 0u, 2u, 2u, 4u, 4u, 11u, 6u, 7u, 3u, 6u, 9u, 4u, 5u, 46u, 18u, 8u, 18u, 17u, 3u, 8u, 20u, 16u, 10u, 3u, 7u, 175u, 4u, 6u, 7u, 13u, 3u, 7u, 3u, 3u, 1u, 3u, 3u, 10u, 3u, 1u, 5u, 2u, 0u, 1u, 2u, 16u, 3u, 5u, 1u, 6u, 1u, 1u, 2u, 58u, 20u, 3u, 14u, 12u, 2u, 1u, 3u, 16u, 3u, 5u, 8u, 3u, 1u, 8u, 6u, 17u, 6u, 5u, 3u, 8u, 6u, 13u, 175u)
 *             return TABLE[byte.toInt()]
 *         }
 *     }
 *     // Create a new finder with the custom heuristic.
 *     val finder = FinderBuilder.new().buildForwardWithRanker(Binary(), "\u0000\u0000ÝÝ".encodeToByteArray())
 *     // Find needle with custom heuristic.
 *     check(finder.indexOf("\u0000\u0000\u0000ÝÝ".encodeToByteArray()).takeIf { it >= 0 } != null)
 * }
 * ```
 */
public interface HeuristicFrequencyRank {
    /**
     * Return the heuristic frequency rank of the given byte. A lower rank
     * means the byte is believed to occur less frequently in the haystack.
     *
     * Some uses of this heuristic may treat arbitrary absolute rank values as
     * significant. For example, an implementation detail in this crate may
     * determine that heuristic prefilters are inappropriate if every byte in
     * the needle has a "high" rank.
     */
    public fun rank(byte: UByte): UByte
}
