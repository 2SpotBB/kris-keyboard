package com.kris.keyboard.suggest

import org.junit.Assert.assertEquals
import org.junit.Test

class FuzzyTest {
    private val d = Dictionary(sequenceOf("the" to 1, "ten" to 1, "autocorrect" to 1, "hello" to 1, "help" to 1, "please" to 1))

    @Test fun swapIsFoundEvenThoughHalfwayItLooksFar() = assertEquals(listOf("the" to 0.4), d.within("teh", 0.6))
    @Test fun twoMissingLetters() = assertEquals(listOf("autocorrect"), d.within("autocorrc", 2.0).map { it.first })
    @Test fun doubledLetterTypedOnceIsCheap() = assertEquals(0.4, d.within("helo", 1.0).toMap()["hello"]!!, 1e-9)
    @Test fun neighbourKeyIsHalf() = assertEquals(0.5, d.within("helo", 1.0).toMap()["help"]!!, 1e-9)
    @Test fun missingLetter() = assertEquals(1.0, d.within("pleae", 1.0).toMap()["please"]!!, 1e-9)

    @Test fun missingThaiMarkIsCheap() =
        assertEquals(0.3, Dictionary(sequenceOf("นั่ง" to 1)).within("น่ง", 0.6).toMap()["นั่ง"]!!, 1e-9)
}
