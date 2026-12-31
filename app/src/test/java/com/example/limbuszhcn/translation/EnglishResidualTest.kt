package com.example.limbuszhcn.translation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnglishResidualTest {
    @Test fun englishNamesButtonsAndAnnouncementsNeedReview() {
        for (text in listOf("Test Operator", "CONFIRM", "Extraction", "Good morning, manager.", "<color=#fff>Test Operator</color>")) {
            assertTrue(text, TranslationFields.hasResidualLanguage(text))
        }
    }

    @Test fun chineseAndRetainedAbbreviationsAreNotEnglishLeaks() {
        for (text in listOf("HP", "SP", "E.G.O", "HP +10", "E.G.O 技能", "<style=English>确认</style>", "{name} 确认")) {
            assertFalse(text, TranslationFields.hasResidualLanguage(text))
        }
    }

    @Test fun unchangedEnglishTranslationIsStillReviewable() {
        val field = TranslationField("test", "Test Operator", "Personality/name", true, "Test Operator", {}, {})
        assertTrue(field.needsReview)
        assertTrue(AiTextSelection.review(field, emptyMap()))
    }
}
