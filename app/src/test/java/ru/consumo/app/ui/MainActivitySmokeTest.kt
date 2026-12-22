package ru.consumo.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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

    @org.junit.After
    fun resetDatabase() {
        ru.consumo.app.data.db.AppDatabase.resetInstance()
    }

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

    @Test
    fun categoriesHasNoBackupButtonsAndDrawerOpensBackupModal() {
        rule.waitUntil(10_000) {
            rule.onAllNodes(androidx.compose.ui.test.hasText("− РАСХОД")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("КАТЕГОРИИ").performClick()
        rule.waitUntil(5_000) {
            rule.onAllNodes(androidx.compose.ui.test.hasText("+ ДОБАВИТЬ")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onAllNodesWithText("ВЫГРУЗИТЬ БЭКАП").assertCountEquals(0)
        rule.onAllNodesWithText("ЗАГРУЗИТЬ БЭКАП").assertCountEquals(0)

        rule.onNodeWithText("☰").performClick()
        rule.onNodeWithText("Резервное копирование").performClick()
        rule.waitUntil(5_000) {
            rule.onAllNodes(androidx.compose.ui.test.hasText("Что забэкапить")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("Что забэкапить").assertIsDisplayed()
        rule.onNodeWithText("Только категории").assertIsDisplayed()
        rule.onNodeWithText("Только журнал").assertIsDisplayed()
        rule.onNodeWithText("Категории + журнал").assertIsDisplayed()
    }
}
