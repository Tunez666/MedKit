package com.tunez.medkit

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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
}
