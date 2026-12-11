package it.airbagstudio.ticare.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * AFAG-165 — il foglio terapie restava vuoto con quantità dal migliaio in su,
 * perché `toDouble()` non legge le migliaia formattate.
 */
class QuantityParserTest {

    private fun assertQuantity(expected: Double, text: String) =
        assertEquals("'$text'", expected, text.toQuantityDoubleOrNull()!!, 0.0001)

    @Test
    fun `numeri semplici come prima`() {
        assertQuantity(1.0, "1")
        assertQuantity(2.5, "2.5")
        assertQuantity(0.5, ".5")
        assertQuantity(1500.0, "1500")
        assertQuantity(1500.0, "1500.00")
        assertQuantity(1.5, " 1.5 ")
    }

    @Test
    fun `virgola decimale`() {
        assertQuantity(2.5, "2,5")
        assertQuantity(0.25, "0,25")
    }

    @Test
    fun `migliaia con apostrofo svizzero`() {
        assertQuantity(1500.0, "1'500")
        assertQuantity(1250.5, "1'250.50")
        assertQuantity(1500.0, "1’500")
        assertQuantity(1000000.0, "1'000'000")
    }

    @Test
    fun `migliaia con punto e decimali con virgola`() {
        assertQuantity(1500.0, "1.500,00")
        assertQuantity(1250.25, "1.250,25")
        assertQuantity(1000000.0, "1.000.000")
    }

    @Test
    fun `migliaia con virgola e decimali con punto`() {
        assertQuantity(1500.25, "1,500.25")
        assertQuantity(1000000.0, "1,000,000")
    }

    @Test
    fun `migliaia con spazio`() {
        assertQuantity(1500.0, "1 500")
        assertQuantity(1500.0, "1 500,00")
        assertQuantity(1500.0, "1 500")
    }

    @Test
    fun `testo che non e una quantita`() {
        assertNull("".toQuantityDoubleOrNull())
        assertNull("   ".toQuantityDoubleOrNull())
        assertNull("abc".toQuantityDoubleOrNull())
        assertNull("1 pce".toQuantityDoubleOrNull())
        assertNull("NaN".toQuantityDoubleOrNull())
        assertNull("Infinity".toQuantityDoubleOrNull())
        assertNull("1e5".toQuantityDoubleOrNull())
        assertNull("1.2.3,4,5".toQuantityDoubleOrNull())
    }
}
