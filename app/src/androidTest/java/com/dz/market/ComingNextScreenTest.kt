package com.dz.market

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dz.market.core.designsystem.ComingNextScreen
import com.dz.market.core.navigation.Dest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ComingNextScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun showsScreenTitle() {
        rule.setContent { ComingNextScreen(Dest.Calculator) }
        rule.onNodeWithText("Profit calculator").assertExists()
    }
}
