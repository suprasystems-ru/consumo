package ru.consumo.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ru.consumo.app.MainActivity

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MainActivitySmokeTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun launchesAndOpensNewCategorySheet() {
        rule.waitUntil(10_000) {
            rule.onAllNodes(androidx.compose.ui.test.hasText("− РАСХОД")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("− РАСХОД").assertIsDisplayed()
        rule.onNodeWithText("+ ДОХОД").assertIsDisplayed()
        rule.onNodeWithText("КАТЕГОРИИ").performClick()
        rule.waitUntil(5_000) {
            rule.onAllNodes(androidx.compose.ui.test.hasText("+ ДОБАВИТЬ")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("+ ДОБАВИТЬ").performClick()
        rule.onNodeWithText("НОВАЯ КАТЕГОРИЯ / ГРУППА").assertIsDisplayed()
    }
}
