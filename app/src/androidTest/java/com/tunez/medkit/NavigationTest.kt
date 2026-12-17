package com.tunez.medkit

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.*

class NavigationTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun skipAndNavigate() {
        rule.waitUntil(10000) {
            rule.onAllNodesWithText("Пропустить").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("Пропустить").performClick()
        rule.waitUntil(10000) {
            rule.onAllNodesWithText("Главная").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("Аптечка").performClick()
        rule.onNodeWithText("Добавить лекарство").assertExists()
    }
}
