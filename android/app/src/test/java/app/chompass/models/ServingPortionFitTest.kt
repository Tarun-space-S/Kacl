package app.chompass.models

import app.chompass.services.ai.FoodAnalysis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ServingPortionFitTest {
    private fun meal(options: List<ServingUnitOption>, unit: String?, qty: Double?, grams: Double? = 750.0) =
        FoodAnalysis(
            name = "Chicken masala meal",
            calories = 850,
            protein = 65.0,
            carbs = 95.0,
            fat = 35.0,
            servingSizeGrams = grams,
            servingUnitOptions = options,
            selectedServingUnit = unit,
            selectedServingQuantity = qty,
        )

    @Test
    fun itemUnitForWholeMeal_becomesOneServing() {
        val options = listOf(
            ServingUnitOption("chapati", 70.0, 2.0),
            ServingUnitOption("cup", 150.0, 1.0),
        )
        val fitted = meal(options, "chapati", 2.0).withPortionFit()
        assertEquals("serving", fitted.selectedServingUnit)
        assertEquals(1.0, fitted.selectedServingQuantity!!, 1e-9)
        assertEquals(listOf(ServingUnitOption("serving", 750.0, 1.0)), fitted.servingUnitOptions)
    }

    @Test
    fun matchingUnit_isKept() {
        val a = meal(listOf(ServingUnitOption("bowl", 750.0, 1.0)), "bowl", 1.0)
        assertSame(a, a.withPortionFit())
    }

    @Test
    fun editedQuantity_matchingTotal_isKept() {
        // A saved 1.5-burrito entry whose option still carries the AI's 1.0.
        val a = meal(listOf(ServingUnitOption("burrito", 350.0, 1.0)), "burrito", 1.5, grams = 525.0)
        assertSame(a, a.withPortionFit())
    }

    @Test
    fun fitToPortion_keepsOptionsThatCoverTheTotal() {
        val options = listOf(
            ServingUnitOption("slice", 45.0, 8.0),
            ServingUnitOption("piece", 50.0, 2.0),
        )
        assertEquals(listOf(options[0]), ServingUnitOption.fitToPortion(options, 360.0))
    }

    @Test
    fun noGrams_orNoOptions_unchanged() {
        val options = listOf(ServingUnitOption("piece", 50.0, 2.0))
        assertEquals(options, ServingUnitOption.fitToPortion(options, null))
        assertEquals(emptyList<ServingUnitOption>(), ServingUnitOption.fitToPortion(emptyList(), 500.0))
    }
}
