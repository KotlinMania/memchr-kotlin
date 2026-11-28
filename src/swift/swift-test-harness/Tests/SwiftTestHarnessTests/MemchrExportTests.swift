import Testing
import Memchr

@Suite("Memchr Swift Export Suite")
struct MemchrExportTests {
    @Test("Byte searches memchr and memrchr locate expected offsets")
    func byteSearchesWork() {
        let haystack: [UInt8] = Array("foo bar baz quuz".utf8)
        #expect(io.github.kotlinmania.memchr.memchr.memchr(needle: 122, haystack: haystack) == 10)
        #expect(io.github.kotlinmania.memchr.memchr.memrchr(needle: 111, haystack: Array("the quick brown fox".utf8)) == 17)
        #expect(io.github.kotlinmania.memchr.memchr.memchr2(needle1: 107, needle2: 113, haystack: Array("the quick brown fox".utf8)) == 4)
        #expect(io.github.kotlinmania.memchr.memchr.memchr3(needle1: 107, needle2: 113, needle3: 117, haystack: Array("the quick brown fox".utf8)) == 4)
        #expect(io.github.kotlinmania.memchr.memchr.memchr(needle: 120, haystack: haystack) == nil)

        let iter = io.github.kotlinmania.memchr.memchr.memchrIter(needle: 111, haystack: haystack)
        let hint = iter.sizeHint()
        #expect(hint.lower == 0)
        #expect(hint.upper == 16)
        #expect(iter.next() == 1)
    }

    @Test("Substring searches Finder and FinderRev find forward and reverse matches")
    func substringSearchesWork() {
        let haystack: [UInt8] = Array("foo bar foo baz foo".utf8)
        let needle: [UInt8] = Array("foo".utf8)

        #expect(io.github.kotlinmania.memchr.memmem.find(haystack: haystack, needle: needle) == 0)
        #expect(io.github.kotlinmania.memchr.memmem.rfind(haystack: haystack, needle: needle) == 16)

        let finder = io.github.kotlinmania.memchr.memmem.Finder.Companion.shared.new(needle: needle)
        #expect(finder.find(haystack: haystack) == 0)

        let revFinder = io.github.kotlinmania.memchr.memmem.FinderRev.Companion.shared.new(needle: needle)
        #expect(revFinder.rfind(haystack: haystack) == 16)
    }
}
