package it.airbagstudio.ticare.utils

/**
 * Converte in numero una quantità che il server manda già formattata come testo
 * (es. `ShiftsDrugAdministration.quantity` del foglio terapie, AFAG-165).
 *
 * `String.toDouble()` accetta solo `1500` o `1500.5`: con le migliaia formattate
 * (`1'500`, `1.500,00`) lancia `NumberFormatException`. Qui invece:
 *
 * - spazi e apostrofi (separatori svizzeri delle migliaia) vengono tolti;
 * - con punto **e** virgola, il separatore che compare per ultimo è quello dei
 *   decimali e l'altro è quello delle migliaia (`1.500,25`, `1,500.25`);
 * - lo stesso separatore ripetuto è quello delle migliaia (`1.000.000`);
 * - una sola virgola è il separatore decimale (`2,5`);
 * - un solo punto è il separatore decimale (`2.5`), come già prima.
 *   Attenzione: `1.500` resta quindi 1,5 e non 1500, perché da solo il testo
 *   non permette di distinguere i due casi.
 *
 * Restituisce `null` per tutto ciò che non è una quantità (testo vuoto, lettere,
 * `NaN`, notazione esponenziale), così chi chiama decide cosa mostrare invece di
 * andare in crash.
 */
fun String.toQuantityDoubleOrNull(): Double? {
    val cleaned = filterNot { it.isWhitespace() || it in THOUSANDS_MARKS }
    if (cleaned.isEmpty()) return null

    val lastDot = cleaned.lastIndexOf('.')
    val lastComma = cleaned.lastIndexOf(',')
    val normalized = when {
        lastDot >= 0 && lastComma >= 0 ->
            if (lastComma > lastDot) cleaned.replace(".", "").replace(',', '.')
            else cleaned.replace(",", "")
        lastComma >= 0 ->
            if (cleaned.count { it == ',' } > 1) cleaned.replace(",", "")
            else cleaned.replace(',', '.')
        lastDot >= 0 ->
            if (cleaned.count { it == '.' } > 1) cleaned.replace(".", "")
            else cleaned
        else -> cleaned
    }

    if (!PLAIN_NUMBER.matches(normalized)) return null
    return normalized.toDoubleOrNull()
}

/** Apostrofo dritto, apostrofo tipografico e spazi stretti usati come separatori delle migliaia. */
private val THOUSANDS_MARKS = setOf('\'', '’', ' ', ' ')

private val PLAIN_NUMBER = Regex("""-?(\d+(\.\d+)?|\.\d+)""")
