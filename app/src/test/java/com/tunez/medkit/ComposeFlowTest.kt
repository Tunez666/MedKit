package com.tunez.medkit

import androidx.activity.compose.setContent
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

    private fun keyboard(height: Int) {
        rule.runOnUiThread {
            val type = androidx.core.view.WindowInsetsCompat.Type.ime()
            val insets =
                androidx.core.view.WindowInsetsCompat.Builder()
                    .setInsets(type, androidx.core.graphics.Insets.of(0, 0, 0, height))
                    .setVisible(type, height > 0)
                    .build()
            androidx.core.view.ViewCompat.dispatchApplyWindowInsets(
                rule.activity.window.decorView,
                insets,
            )
        }
        rule.waitForIdle()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-port-mdpi")
    fun createMedicationAndPackage() {
        rule.runOnUiThread {
            androidx.lifecycle
                .ViewModelProvider(rule.activity)[MainModel::class.java]
                .tutorial(true)
        }
        val model =
            rule.runOnIdle {
                androidx.lifecycle.ViewModelProvider(rule.activity)[MainModel::class.java]
            }
        kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            model.repo.write {
                medication(
                    com.tunez.medkit.data.Medication(
                        name = "Alpha",
                        dosageForm = "Form",
                        stockUnit = "u",
                        lowStockThreshold = 0,
                        createdAt = stamp,
                    )
                )
            }
        }
        waitFor("Пропустить")
        rule.onNodeWithText("Пропустить").performClick()
        waitFor("Ближайший приём")
        rule.onNodeWithText("Аптечка").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Добавить лекарство").performClick()
        waitFor("Название *")
        rule.onNodeWithText("Название *").performTextInput("Sample")
        val footer = rule.onNode(hasText("Добавить лекарство") and hasClickAction())
        val bottom = footer.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.bottom
        keyboard(180)
        Assert.assertTrue(
            footer.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.bottom < bottom - 100
        )
        keyboard(0)
        rule
            .onNodeWithText("Текущий остаток", substring = true)
            .performScrollTo()
            .performTextInput("30")
        rule.onNodeWithText("Месяц").performScrollTo().performClick()
        rule.onNodeWithText("декабрь").performScrollTo().performClick()
        rule.onNodeWithText("Новая категория").performScrollTo().performClick()
        rule.onAllNodesWithText("Название *").onLast().performTextInput("Group")
        rule
            .onNodeWithText("Сохранить")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        // The sheet changes its submit label while saving. Its editable text also
        // contains Group, so wait specifically for the selected menu value.
        rule.waitUntil(10000) {
            rule.onAllNodesWithText("Название *").fetchSemanticsNodes().size == 1 &&
                rule
                    .onAllNodes(hasText("Group") and hasClickAction() and !hasSetTextAction())
                    .fetchSemanticsNodes()
                    .size == 1
        }
        rule.onNodeWithText("Sample").assertExists()
        rule
            .onNode(hasText("Добавить лекарство") and hasClickAction())
            .assertIsDisplayed()
            .performClick()
        waitFor("30 / 30 табл.")
        rule.onNodeWithText("В наличии: 30 табл.").assertExists()
        rule.onNodeWithText("Group", substring = true).assertExists()
        rule.onNodeWithText("Создать напоминание").performScrollTo().performClick()
        waitFor("Даты и время")
        rule.onNodeWithText("Sample").assertExists()
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("1")
        rule.onNodeWithText("Добавить время").performScrollTo().performClick()
        rule.onNodeWithText("Выбрать").performClick()
        rule.onNodeWithText("Создать расписание").performClick()
        waitFor("Каждый день")
        rule.onNodeWithText("Отметить приём").performScrollTo().performClick()
        waitFor("Сохранить")
        rule.onNodeWithText("Sample").assertExists()
        rule.onNodeWithText("Дата приёма", substring = true).assertExists()
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("1")
        rule.onNodeWithText("Сохранить").performClick()
        waitFor("В наличии: 29 табл.")
        rule.onNodeWithText("← Назад").performScrollTo().performClick()
        waitFor("Приём")
        rule.onNodeWithText("Приём").performClick()
        waitFor("Вся история")
        rule.onNodeWithText("Вся история").performClick()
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h860dp-port-mdpi")
class PickerTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun calendarAndTime() {
        rule.runOnUiThread {
            rule.activity.setContent {
                MedTheme(false) {
                    androidx.compose.foundation.layout.Column {
                        dateField("Start", java.time.LocalDate.of(2028, 2, 29))
                        timesField(emptyList())
                    }
                }
            }
        }
        rule.onNodeWithText("Start · 29.02.2028").performClick()
        rule.onNodeWithText("Выбрать").performClick()
        rule.onNodeWithText("Start · 29.02.2028").assertExists()
        rule.onNodeWithText("Добавить время").performClick()
        rule.onNodeWithText("Выбрать").performClick()
        rule.onNodeWithText("Удалить время").performClick()
        rule.onNodeWithText("Удалить время").assertDoesNotExist()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h860dp-port-mdpi")
class PermissionFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun continueWithBothPermissionsDenied() {
        rule.runOnUiThread {
            androidx.lifecycle
                .ViewModelProvider(rule.activity)[MainModel::class.java]
                .tutorial(true)
        }
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        org.robolectric.Shadows.shadowOf(app)
            .denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(false)
        rule.waitUntil(15000) {
            rule.onAllNodesWithText("Далее").fetchSemanticsNodes().isNotEmpty()
        }
        repeat(3) { rule.onNodeWithText("Далее").performScrollTo().performClick() }
        rule.onNodeWithText("Разрешить уведомления").assertExists()
        rule.onNodeWithText("Не сейчас").performScrollTo().performClick()
        rule.onNodeWithText("Открыть настройки будильников").assertExists()
        rule.onNodeWithText("Не сейчас").performScrollTo().performClick()
        rule.waitUntil(15000) {
            rule.onAllNodesWithText("Ближайший приём").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("Ещё").performClick()
        rule.onNodeWithText("Работа напоминаний").performScrollTo().performClick()
        rule.onNodeWithText("Фоновый тест через 60 секунд").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Последний вызов получателя").assertDoesNotExist()
        rule
            .onNodeWithText("Технические сведения", substring = true)
            .performScrollTo()
            .performClick()
        rule.onNodeWithText("Последний вызов получателя").assertExists()
    }
}
