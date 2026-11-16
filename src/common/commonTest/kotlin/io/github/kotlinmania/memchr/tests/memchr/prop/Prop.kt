// port-lint: tests tests/memchr/prop.rs
package io.github.kotlinmania.memchr.tests.memchr.prop

import io.github.kotlinmania.memchr.arch.all.memchr.One
import io.github.kotlinmania.memchr.arch.all.memchr.Three
import io.github.kotlinmania.memchr.arch.all.memchr.Two
import io.github.kotlinmania.memchr.memchr.Memchr
import io.github.kotlinmania.memchr.memchr.Memchr2
import io.github.kotlinmania.memchr.memchr.Memchr3
import io.github.kotlinmania.memchr.memchr.memchr
import io.github.kotlinmania.memchr.memchr.memchr2
import io.github.kotlinmania.memchr.memchr.memchr3
import io.github.kotlinmania.memchr.memchr.memrchr
import io.github.kotlinmania.memchr.memchr.memrchr2
import io.github.kotlinmania.memchr.memchr.memrchr3
import io.github.kotlinmania.memchr.tests.memchr.naive
import kotlin.random.Random
import kotlin.test.Test

internal fun doubleEndedTake(
    nextFn: () -> Int?,
    nextBackFn: () -> Int?,
    takeSide: List<Boolean>,
): List<Int> {
    val foundFront = mutableListOf<Int>()
    val foundBack = mutableListOf<Int>()
    var idx = 0
    while (true) {
        val takeFront = takeSide[idx % takeSide.size]
        idx += 1
        if (takeFront) {
            val pos = nextFn() ?: break
            foundFront.add(pos)
        } else {
            val pos = nextBackFn() ?: break
            foundBack.add(pos)
        }
    }
    val allFound = foundFront.toMutableList()
    allFound.addAll(foundBack.reversed())
    return allFound
}

internal fun naive1Iter(n1: UByte, haystack: List<UByte>): List<Int> =
    haystack.indices.filter { haystack[it] == n1 }

internal fun naive2Iter(n1: UByte, n2: UByte, haystack: List<UByte>): List<Int> =
    haystack.indices.filter { haystack[it] == n1 || haystack[it] == n2 }

internal fun naive3Iter(n1: UByte, n2: UByte, n3: UByte, haystack: List<UByte>): List<Int> =
    haystack.indices.filter { haystack[it] == n1 || haystack[it] == n2 || haystack[it] == n3 }

public class MemchrPropTests {
    @Test
    public fun quickcheckMemchrProperties() {
        val rng = Random(0x4D45_4D43_4852L)
        val bytes = listOf<UByte>(0u, 1u, 2u, 3u, 10u, 97u, 122u, 255u)

        for (iter in 0 until 200) {
            val len = rng.nextInt(0, 130)
            val corpus = List(len) { bytes[rng.nextInt(bytes.size)] }
            val n1 = bytes[rng.nextInt(bytes.size)]
            val n2 = bytes[rng.nextInt(bytes.size)]
            val n3 = bytes[rng.nextInt(bytes.size)]

            check(memchr(n1, corpus) == naive.memchr(n1, corpus))
            check(memrchr(n1, corpus) == naive.memrchr(n1, corpus))
            check(memchr2(n1, n2, corpus) == naive.memchr2(n1, n2, corpus))
            check(memrchr2(n1, n2, corpus) == naive.memrchr2(n1, n2, corpus))
            check(memchr3(n1, n2, n3, corpus) == naive.memchr3(n1, n2, n3, corpus))
            check(memrchr3(n1, n2, n3, corpus) == naive.memrchr3(n1, n2, n3, corpus))

            check(One.new(n1).find(corpus) == naive.memchr(n1, corpus))
            check(One.new(n1).rfind(corpus) == naive.memrchr(n1, corpus))
            check(Two.new(n1, n2).find(corpus) == naive.memchr2(n1, n2, corpus))
            check(Two.new(n1, n2).rfind(corpus) == naive.memrchr2(n1, n2, corpus))
            check(Three.new(n1, n2, n3).find(corpus) == naive.memchr3(n1, n2, n3, corpus))
            check(Three.new(n1, n2, n3).rfind(corpus) == naive.memrchr3(n1, n2, n3, corpus))

            val takeSide = List(rng.nextInt(1, 16)) { rng.nextBoolean() }

            val oneIt = One.new(n1).iter(corpus)
            check(doubleEndedTake(oneIt::next, oneIt::nextBack, takeSide) == naive1Iter(n1, corpus))
            val twoIt = Two.new(n1, n2).iter(corpus)
            check(doubleEndedTake(twoIt::next, twoIt::nextBack, takeSide) == naive2Iter(n1, n2, corpus))
            val threeIt = Three.new(n1, n2, n3).iter(corpus)
            check(
                doubleEndedTake(threeIt::next, threeIt::nextBack, takeSide) ==
                    naive3Iter(n1, n2, n3, corpus),
            )

            val m1 = Memchr.new(n1, corpus)
            check(doubleEndedTake(m1::next, m1::nextBack, takeSide) == naive1Iter(n1, corpus))
            val m2 = Memchr2.new(n1, n2, corpus)
            check(doubleEndedTake(m2::next, m2::nextBack, takeSide) == naive2Iter(n1, n2, corpus))
            val m3 = Memchr3.new(n1, n2, n3, corpus)
            check(doubleEndedTake(m3::next, m3::nextBack, takeSide) == naive3Iter(n1, n2, n3, corpus))

            check(One.new(0u).iter(corpus).toList() == naive1Iter(0u, corpus))
            check(One.new(0u).iter(corpus).rev().toList() == naive1Iter(0u, corpus).reversed())
            check(Two.new(0u, 1u).iter(corpus).toList() == naive2Iter(0u, 1u, corpus))
            check(Two.new(0u, 1u).iter(corpus).rev().toList() == naive2Iter(0u, 1u, corpus).reversed())
            check(Three.new(0u, 1u, 2u).iter(corpus).toList() == naive3Iter(0u, 1u, 2u, corpus))
            check(
                Three.new(0u, 1u, 2u).iter(corpus).rev().toList() ==
                    naive3Iter(0u, 1u, 2u, corpus).reversed(),
            )
            check(One.new(0u).count(corpus) == naive1Iter(0u, corpus).size)

            if (iter % 10 == 0) {
                val hintIt = One.new(0u).iter(corpus)
                var realCount = corpus.count { it == 0u.toUByte() }
                while (true) {
                    val index = hintIt.next() ?: break
                    realCount -= 1
                    val (lower, upper) = hintIt.sizeHint()
                    check(lower <= realCount)
                    check(upper!! >= realCount)
                    check(upper <= corpus.size - index)
                }
            }
        }
    }
}
