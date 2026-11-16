// port-lint: tests tests/memchr/naive.rs
package io.github.kotlinmania.memchr.tests.memchr.naive

internal fun memchr(n1: UByte, haystack: List<UByte>): Int? =
    haystack.indexOfFirst { b -> b == n1 }.takeIf { it >= 0 }

internal fun memchr2(n1: UByte, n2: UByte, haystack: List<UByte>): Int? =
    haystack.indexOfFirst { b -> b == n1 || b == n2 }.takeIf { it >= 0 }

internal fun memchr3(n1: UByte, n2: UByte, n3: UByte, haystack: List<UByte>): Int? =
    haystack.indexOfFirst { b -> b == n1 || b == n2 || b == n3 }.takeIf { it >= 0 }

internal fun memrchr(n1: UByte, haystack: List<UByte>): Int? =
    haystack.indexOfLast { b -> b == n1 }.takeIf { it >= 0 }

internal fun memrchr2(n1: UByte, n2: UByte, haystack: List<UByte>): Int? =
    haystack.indexOfLast { b -> b == n1 || b == n2 }.takeIf { it >= 0 }

internal fun memrchr3(n1: UByte, n2: UByte, n3: UByte, haystack: List<UByte>): Int? =
    haystack.indexOfLast { b -> b == n1 || b == n2 || b == n3 }.takeIf { it >= 0 }
