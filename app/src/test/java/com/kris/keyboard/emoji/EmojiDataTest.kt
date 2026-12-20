package com.kris.keyboard.emoji

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiDataTest {
    private val sample = listOf(
        "0\t😀\t\tgrinning face|happy|smile\tหน้ายิ้ม|ยิ้ม",
        "0\t❤️\t\tred heart|heart|love\tหัวใจสีแดง|หัวใจ|รัก",
        "0\t💔\t\tbroken heart|break|broken\tหัวใจสลาย|หัวใจ",
        "0\t🫶\t\theart hands|love\tมือรูปหัวใจ|หัวใจ",
        "1\t👋\t👋🏻,👋🏼,👋🏽,👋🏾,👋🏿\twaving hand|hello|wave\tโบกมือ|สวัสดี",
        "3\t🐰\t\trabbit face|bunny\tหน้ากระต่าย|กระต่าย",
        "9\t🇹🇭\t\tflag: Thailand|flag\tธง: ไทย|ธง",
        "2\t🏻\t\tlight skin tone\tโทนผิวขาว",
    )
    private fun data(canDraw: (String) -> Boolean = { true }) = EmojiData.parse(sample.asSequence(), canDraw)

    @Test fun peopleMergeIntoSmileysAndComponentsAreSkipped() {
        val d = data()
        assertEquals(listOf("😀", "❤️", "💔", "🫶", "👋"), d.byCategory(EmojiCategory.SMILEYS_PEOPLE).map { it.char })
        assertEquals(listOf("🐰"), d.byCategory(EmojiCategory.ANIMALS).map { it.char })
        assertEquals(listOf("🇹🇭"), d.byCategory(EmojiCategory.FLAGS).map { it.char })
        assertTrue(d.all.none { it.char == "🏻" })
    }

    @Test fun tonesAreParsed() {
        assertEquals(5, data().all.first { it.char == "👋" }.tones.size)
        assertTrue(data().all.first { it.char == "😀" }.tones.isEmpty())
    }

    @Test fun emojiThePhoneCannotDrawAreHidden() {
        val d = data { it != "🫶" }
        assertFalse(d.all.any { it.char == "🫶" })
        assertFalse(d.search("heart").contains("🫶"))
    }

    @Test fun searchWorksInEnglishAndThai() {
        assertTrue("❤️" in data().search("heart"))
        assertTrue("❤️" in data().search("หัวใจ"))
        assertTrue("👋" in data().search("สวัสดี"))
        assertTrue("🐰" in data().search("Bunny"))
    }

    @Test fun startsWithBeatsContains() {
        // "heart" starts ❤️/💔 keywords; 🫶's label "heart hands" also starts with it; "art" only contains.
        assertEquals(listOf("❤️", "💔", "🫶"), data().search("heart"))
        assertEquals(listOf("❤️", "💔", "🫶"), data().search("art"))
        assertEquals(listOf("🇹🇭"), data().search("thai"))
    }

    @Test fun limitAndBlankQuery() {
        assertEquals(2, data().search("heart", limit = 2).size)
        assertTrue(data().search("  ").isEmpty())
    }

    @Test fun realAssetLoadsQuickly() {
        val lines = File("src/main/assets/emoji/emoji.tsv").readLines()
        // Best of three: the first run on a cold, shared build machine says more about the machine than the parser.
        var d = EmojiData.parse(lines.asSequence()) { true }
        var ms = Long.MAX_VALUE
        repeat(3) {
            val t = System.nanoTime()
            d = EmojiData.parse(lines.asSequence()) { true }
            ms = minOf(ms, (System.nanoTime() - t) / 1_000_000)
        }
        assertTrue("took $ms ms", ms < 200)
        assertTrue(d.all.size >= 1_800)
        assertTrue("🙏" in d.search("ขอบคุณ"))
        assertTrue("👍" in d.search("thumbs"))
    }

    @Test fun emojiNamedByTheQueryComeFirst() {
        val d = EmojiData.parse(sequenceOf(
            "0\t🥰\t\tsmiling face with hearts|love\tหน้ายิ้มล้อมรอบด้วยหัวใจ|หัวใจ",
            "8\t❤️\t\tred heart|heart\tหัวใจสีแดง|หัวใจ",
        )) { true }
        assertEquals("❤️", d.search("heart").first())
        assertEquals("❤️", d.search("หัวใจ").first())
    }
}
