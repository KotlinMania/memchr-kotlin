// port-lint: source tests/memchr/naive.rs
package io.github.kotlinmania.memchr.tests.memchr.naive

public fun memchr(n1: UByte, haystack: List<UByte>): Int? = haystack.indexOfFirst({ b -> b == n1 }).takeIf { it >= 0 }

public fun memchr2(n1: UByte, n2: UByte, haystack: List<UByte>): Int? = haystack.indexOfFirst({ b -> b == n1 || b == n2 }).takeIf { it >= 0 }

public fun memchr3(n1: UByte, n2: UByte, n3: UByte, haystack: List<UByte>): Int? = haystack.indexOfFirst({ b -> b == n1 || b == n2 || b == n3 }).takeIf { it >= 0 }

public fun memrchr(n1: UByte, haystack: List<UByte>): Int? = haystack.indexOfLast({ b -> b == n1 }).takeIf { it >= 0 }

public fun memrchr2(n1: UByte, n2: UByte, haystack: List<UByte>): Int? = haystack.indexOfLast({ b -> b == n1 || b == n2 }).takeIf { it >= 0 }

public fun memrchr3(n1: UByte, n2: UByte, n3: UByte, haystack: List<UByte>): Int? = haystack.indexOfLast({ b -> b == n1 || b == n2 || b == n3 }).takeIf { it >= 0 }
