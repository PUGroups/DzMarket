package com.dz.market.feature.calculator

import android.app.Application
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.dz.market.core.designsystem.DzTheme
import com.dz.market.domain.calculator.*
import com.dz.market.domain.model.AppCurrency
import com.dz.market.domain.model.ProductKind
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w411dp-h891dp")
class CalculatorFormTest {
    @get:Rule val rule = createComposeRule()
    private var saved: String? = null

    private fun show(kind: ProductKind, rates: RateTable = RateTable(emptyMap())) = rule.setContent {
        var form by remember { mutableStateOf(CalcForm(kind)) }
        DzTheme {
            CalculatorForm(form, CalcEvaluator.evaluate(form, rates), emptyList(), { form = it }, {}, { form = CalcForm(kind) }, { saved = it })
        }
    }
    private fun type(label: String, value: String) = rule.onNodeWithText(label).performScrollTo().performTextInput(value)

    @Test fun typingPricesShowsResultAndSaves() {
        show(ProductKind.PHYSICAL)
        rule.onNodeWithText("Save this calculation").performScrollTo().assertIsNotEnabled()
        type("Purchase price per unit", "3000"); type("Selling price", "5000"); type("Orders sent", "10")
        rule.onNodeWithText("20 000 DZD").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("40.0%").assertExists()
        rule.onNodeWithText("Save this calculation").performScrollTo().performClick()
        rule.onNodeWithText("Name").performTextInput("A15"); rule.onNodeWithText("Save").performClick()
        assertEquals("A15", saved)
    }

    @Test fun invalidPercentIsFlagged() {
        show(ProductKind.PHYSICAL)
        type("Returns % (of delivered orders)", "120")
        rule.onNodeWithText("0 to 100").assertExists()
        rule.onNodeWithText("Correct the highlighted fields.").assertExists()
    }

    @Test fun foreignCurrencyWithoutRateAsksForIt() {
        show(ProductKind.PHYSICAL)
        type("Purchase price per unit", "20"); type("Selling price", "5000")
        rule.onAllNodesWithText("DZD")[0].performScrollTo().performClick()
        rule.onAllNodesWithText("EUR").onLast().performClick()
        rule.onNodeWithText("Exchange rate missing: EUR (Official (bank)). Add it in the Exchange rates tab.").assertExists()
    }

    @Test fun digitalSubscription() {
        show(ProductKind.DIGITAL)
        type("Monthly subscription price", "1000"); type("Active subscribers", "10")
        rule.onNodeWithText("120 000 DZD").performScrollTo().assertIsDisplayed()
    }

    @Test @Config(qualifiers = "ar") fun arabicRenders() {
        show(ProductKind.PHYSICAL)
        type("سعر الشراء للوحدة", "5000"); type("سعر البيع", "3000")
        rule.onAllNodesWithText("-2 000 DZD").onFirst().performScrollTo().assertIsDisplayed()
    }

    @Test fun changingOutputKeepsTypedCurrency() {
        val f = CalcForm(ProductKind.PHYSICAL, mapOf(MoneyField.P_SELLING to MoneyInput("5", AppCurrency.EUR), MoneyField.P_ADS to MoneyInput("")))
            .withOutput(AppCurrency.USD)
        assertEquals(AppCurrency.EUR, f.money(MoneyField.P_SELLING).currency); assertEquals(AppCurrency.USD, f.money(MoneyField.P_ADS).currency)
    }
}
