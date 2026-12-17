package com.tunez.medkit

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ComposeFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun waitFor(label: String) {
        rule.waitUntil(10000) { rule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun createMedicationAndPackage() {
        waitFor("Пропустить")
        rule.onNodeWithText("Пропустить").performClick()
        waitFor("Ближайший приём")
        rule.onNodeWithText("Аптечка").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Добавить лекарство").performClick()
        rule.onNodeWithText("Название").performTextInput("Sample")
        rule.onNodeWithText("Форма выпуска").performTextInput("Form")
        rule.onNodeWithText("Подтвердить").performClick()
        waitFor("Добавить упаковку")
        rule.onNodeWithText("Добавить упаковку").performScrollTo().performClick()
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("2,5")
        rule.onAllNodes(hasSetTextAction())[1].performTextInput("2099-12")
        rule.onNodeWithText("Подтвердить").performClick()
        waitFor("2,5 / 2,5 шт.")
        rule.onNodeWithText("← Назад").performScrollTo().performClick()
        waitFor("Приём")
        rule.onNodeWithText("Приём").performClick()
        waitFor("Приём вне расписания")
        rule.onNodeWithText("Приём вне расписания").performClick()
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("0,5")
        rule.waitForIdle()
        rule.onNodeWithText("Подтвердить").performClick()
        rule.waitForIdle()
        rule.waitUntil(10000) {
            rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty()
        }
        rule.waitUntil(10000) {
            rule.onNode(hasScrollToIndexAction()).performScrollToIndex(5)
            rule.onAllNodesWithText("Отменить запись").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Отменить запись"))
        rule.onNodeWithText("Отменить запись").performScrollTo().performClick()
        rule.onNodeWithText("Подтвердить").performClick()
        waitFor("Отменено")
        rule.onNodeWithText("Покупки").performClick()
        waitFor("Добавить покупку")
        rule.onNodeWithText("Ещё").performClick()
        waitFor("Семейные профили")
        rule.onNodeWithText("Резервная копия").performScrollTo().performClick()
        waitFor("Экспорт")
        rule.onNodeWithText("Экспорт").performScrollTo().performClick()
        rule.onNodeWithText("Пароль").assertExists()
        rule.onNodeWithText("Подтвердить").assertIsNotEnabled()
        rule.onNodeWithText("Пароль").performTextInput("examplepass")
        rule.onNodeWithText("Подтвердить").assertIsEnabled()
    }
}
