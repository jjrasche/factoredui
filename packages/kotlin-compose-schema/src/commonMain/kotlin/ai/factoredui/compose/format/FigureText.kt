package ai.factoredui.compose.format

import kotlin.math.abs
import kotlin.math.pow

private const val POUNDS_PER_KILOGRAM = 2.2046226218
private const val WHOLE_POUNDS_FROM = 100.0
private const val PERCENT = 100

private fun Double?.finiteOrNull(): Double? = this?.takeIf { it.isFinite() }

private fun groupedThousands(whole: Long): String = whole.toString().reversed().chunked(3).joinToString(",").reversed()

/** en-US toLocaleString with a fixed number of fraction digits, rounding halves away from zero as Intl does. */
private fun localeNumber(value: Double, fractionDigits: Int): String {
    val divisor = (1..fractionDigits).fold(1L) { power, _ -> power * 10 }
    val scaled = roundHalfUp(abs(value) * divisor)
    val sign = if (value < 0 && scaled != 0L) "-" else ""
    val whole = groupedThousands(scaled / divisor)
    if (fractionDigits == 0) return "$sign$whole"
    val fraction = (scaled % divisor).toString().padStart(fractionDigits, '0')
    return "$sign$whole.$fraction"
}

private const val LARGEST_EXACT_SCALED = 9.0e15

fun canDrawExactly(value: Double, fractionDigits: Int): Boolean = abs(value) * 10.0.pow(fractionDigits) < LARGEST_EXACT_SCALED

fun groupedFigureText(value: Double, fractionDigits: Int): String = localeNumber(value, fractionDigits)

private fun signedDollars(figure: Double, fractionDigits: Int): String {
    val digits = localeNumber(figure, fractionDigits)
    return if (digits.startsWith("-")) "-$" + digits.drop(1) else "$" + digits
}

fun dollarsText(dollars: Double?): String {
    val figure = dollars.finiteOrNull() ?: return MISSING_FIGURE
    val hasCents = roundHalfUp(figure * 100) % 100 != 0L
    return signedDollars(figure, if (hasCents) 2 else 0)
}

fun wholeDollarsText(dollars: Double?): String {
    val figure = dollars.finiteOrNull() ?: return MISSING_FIGURE
    return signedDollars(figure, 0)
}

fun poundsText(kilograms: Double?): String {
    val figure = kilograms.finiteOrNull() ?: return MISSING_FIGURE
    val pounds = figure * POUNDS_PER_KILOGRAM
    return "${localeNumber(pounds, if (pounds >= WHOLE_POUNDS_FROM) 0 else 1)} lb"
}

fun percentText(share: Double): String = "${roundHalfUp(share * PERCENT)}%"

private const val COMPACT_FIGURES = 3

private val COMPACT_MARKS = listOf(1.0e9 to "B", 1.0e6 to "M", 1.0e3 to "k", 1.0 to "")

private fun threeFigures(value: Double): Double {
    val decimals = (COMPACT_FIGURES - value.toLong().toString().length).coerceAtLeast(0)
    val scale = 10.0.pow(decimals)
    return roundHalfUp(value * scale) / scale
}

private fun trimmedFigure(value: Double): String = if (value % 1.0 == 0.0) value.toLong().toString() else value.toString().trimEnd('0').trimEnd('.')

/** Dollars cut to three significant figures with k, M or B: "$1.25M", "-$700k", "$950". */
fun compactDollarsText(dollars: Double): String {
    val sign = if (dollars < 0 && threeFigures(abs(dollars)) != 0.0) "-" else ""
    val size = abs(dollars)
    val markIndex = COMPACT_MARKS.indexOfFirst { (divisor, _) -> size >= divisor }.takeIf { it >= 0 } ?: COMPACT_MARKS.lastIndex
    val (divisor, mark) = COMPACT_MARKS[markIndex]
    val shown = threeFigures(size / divisor)
    val promoted = markIndex > 0 && shown >= 1000.0
    return if (promoted) "$sign$" + trimmedFigure(threeFigures(size / COMPACT_MARKS[markIndex - 1].first)) + COMPACT_MARKS[markIndex - 1].second else "$sign$" + trimmedFigure(shown) + mark
}
