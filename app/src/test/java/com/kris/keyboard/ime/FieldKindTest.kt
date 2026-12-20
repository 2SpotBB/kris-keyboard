package com.kris.keyboard.ime

import android.text.InputType.*
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class FieldKindTest {
    @Test fun number() = assertEquals(FieldKind.NUMBER, fieldKindOf(TYPE_CLASS_NUMBER))
    @Test fun decimalNumber() = assertEquals(FieldKind.NUMBER, fieldKindOf(TYPE_CLASS_NUMBER or TYPE_NUMBER_FLAG_DECIMAL))
    @Test fun phone() = assertEquals(FieldKind.PHONE, fieldKindOf(TYPE_CLASS_PHONE))
    @Test fun pin() = assertEquals(FieldKind.PIN, fieldKindOf(TYPE_CLASS_NUMBER or TYPE_NUMBER_VARIATION_PASSWORD))
    @Test fun password() = assertEquals(FieldKind.PASSWORD, fieldKindOf(TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_PASSWORD))
    @Test fun visiblePassword() = assertEquals(FieldKind.PASSWORD, fieldKindOf(TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_VISIBLE_PASSWORD))
    @Test fun email() = assertEquals(FieldKind.EMAIL, fieldKindOf(TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_EMAIL_ADDRESS))
    @Test fun url() = assertEquals(FieldKind.URL, fieldKindOf(TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_URI))
    @Test fun incognitoFieldAsksForNoLearning() = assertEquals(false, learningAllowed(EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING))
    @Test fun ordinaryFieldAllowsLearning() = assertEquals(true, learningAllowed(EditorInfo.IME_ACTION_SEARCH))
    @Test fun text() = assertEquals(FieldKind.TEXT, fieldKindOf(TYPE_CLASS_TEXT))
}
