package com.tunez.medkit

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.tunez.medkit.data.*
import java.io.File
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class LayoutTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun waitFor(label: String) {
        rule.waitUntil(15000) { rule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun capture(name: String) {
        rule.waitForIdle()
        rule.runOnIdle {
            val view = rule.activity.window.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(image))
            val file = File("build/reports/screens/$name.png")
            file.parentFile?.mkdirs()
            file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            image.recycle()
        }
    }

    private fun journey(name: String) {
        rule.waitUntil(15000) {
            rule
                .onAllNodes(hasText("Пропустить") or hasText("Ближайший приём"))
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        if (rule.onAllNodesWithText("Пропустить").fetchSemanticsNodes().isNotEmpty())
            rule.onNodeWithText("Пропустить").performScrollTo().performClick()
        waitFor("Ближайший приём")
        capture(name + "-home")
        rule.onNodeWithText("Добавить лекарство").performScrollTo().performClick()
        waitFor("Название *")
        rule.onNode(hasText("Добавить лекарство") and hasClickAction()).assertIsDisplayed()
        capture(name + "-editor")
        rule.onNodeWithContentDescription("Отмена").performClick()
        waitFor("Ближайший приём")
        listOf("Аптечка", "Приём", "Покупки", "Ещё").forEachIndexed { i, title ->
            rule.onNodeWithText(title).performClick()
            rule.waitForIdle()
            capture(name + "-" + i)
        }
        rule.onNodeWithText("Резервная копия").performScrollTo().performClick()
        waitFor("Экспорт")
        rule.onNodeWithText("Восстановить").assertExists()
        rule.onNodeWithText("Пароль").assertDoesNotExist()
        capture(name + "-backup")
    }

    @Test @Config(qualifiers = "w360dp-h800dp-port-notnight-mdpi") fun phone() = journey("phone")

    @Test @Config(qualifiers = "w412dp-h900dp-port-night-mdpi") fun dark() = journey("dark")

    @Test @Config(qualifiers = "w1024dp-h768dp-land-night-mdpi") fun tablet() = journey("tablet")

    @Test
    @Config(qualifiers = "w640dp-h320dp-land-notnight-mdpi")
    fun landscape() = journey("landscape")

    @Test
    @Config(qualifiers = "w320dp-h640dp-port-notnight-mdpi")
    fun largeText() {
        rule.runOnUiThread {
            rule.activity.setContent {
                val density = androidx.compose.ui.platform.LocalDensity.current
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalDensity provides
                        androidx.compose.ui.unit.Density(density.density, 1.6f)
                ) {
                    Root(androidx.lifecycle.viewmodel.compose.viewModel())
                }
            }
        }
        journey("large")
    }

    @Test
    @Config(qualifiers = "w411dp-h900dp-port-notnight-mdpi")
    fun dailyUse() {
        val model =
            rule.runOnIdle {
                androidx.lifecycle.ViewModelProvider(rule.activity)[MainModel::class.java]
            }
        val app = model.app
        Shadows.shadowOf(app).denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(false)
        rule.runOnUiThread { model.tutorial(true) }
        waitFor("Далее")
        repeat(3) { rule.onNodeWithText("Далее").performScrollTo().performClick() }
        capture("permissions")
        rule.onNodeWithText("Не сейчас").performScrollTo().performClick()
        capture("alarms")
        rule.onNodeWithText("Пропустить").performScrollTo().performClick()
        waitFor("Ближайший приём")
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        rule.runOnUiThread { model.tutorial(true) }
        waitFor("Далее")
        repeat(3) { rule.onNodeWithText("Далее").performClick() }
        rule.onNodeWithText("Разрешить уведомления").assertDoesNotExist()
        rule.onNodeWithText("Далее").performClick()
        rule.onNodeWithText("Открыть настройки будильников").assertDoesNotExist()
        rule.onNodeWithText("Начать").performClick()
        waitFor("Ближайший приём")
        val m =
            Medication(
                name = "Витамин C",
                dosageForm = "Таблетки",
                stockUnit = "табл.",
                lowStockThreshold = 2000,
                createdAt = 1,
            )
        kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            model.repo.write {
                createMedication(
                    m,
                    MedicationPackage(
                        medicationId = m.id,
                        initialQuantity = 10000,
                        remainingQuantity = 10000,
                        status = "SEALED",
                        expirationDate = "2035-09",
                        expirationPrecision = "MONTH",
                        createdAt = stamp,
                    ),
                )
            }
            model.repo.write {
                for ((type, config) in
                    listOf("DAILY" to "", "WEEK" to "5,1,3", "INTERVAL" to "3", "PRN" to "")) {
                    schedule(
                        MedicationSchedule(
                            medicationId = m.id,
                            profileId = state.profile.first().id,
                            quantity = 1000,
                            unit = m.stockUnit,
                            recurrenceType = type,
                            configuration = config,
                            startDate = now.toLocalDate().toString(),
                            active = true,
                            notifyUser = false,
                            createdAt = stamp,
                        ),
                        if (type == "PRN") emptyList() else listOf("09:00"),
                    )
                }
            }
        }
        waitFor(m.name)
        capture("home-active")
        rule.onNodeWithText("Приём").performClick()
        rule.onNodeWithContentDescription("Следующий день").performClick()
        rule.onNodeWithText("Сегодня").assertDoesNotExist()
        capture("calendar")
        rule.onAllNodesWithText(m.name).onFirst().performScrollTo().performTouchInput { longClick() }
        waitFor("Изменить расписание")
        rule.onNodeWithText("Сохранить").assertIsDisplayed()
        rule.onNodeWithContentDescription("Отмена").performClick()
        waitFor("Вернуться к сегодняшнему дню")
        rule.onNodeWithText("Вернуться к сегодняшнему дню").performClick()
        rule.onNodeWithText("Сегодня").assertExists()
        rule.onNodeWithText("Расписания").performClick()
        for ((i, label) in
            listOf("Каждый день", "По дням недели: Пн, Ср, Пт", "Каждые 3 дня", "По необходимости")
                .withIndex()) {
            rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label))
            rule.onNodeWithText(label).assertIsDisplayed()
            if (i == 1) capture("plans")
        }
        rule.onNodeWithText("Аптечка").performClick()
        rule.onNodeWithText(m.name).performScrollTo().performClick()
        waitFor("Создать напоминание")
        capture("detail")
        rule.onAllNodesWithText("Отметить приём").onFirst().performClick()
        waitFor("Сохранить")
        capture("manual")
    }
}
