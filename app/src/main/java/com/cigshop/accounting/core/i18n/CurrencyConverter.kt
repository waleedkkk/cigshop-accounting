package com.cigshop.accounting.core.i18n

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

data class CurrencyInfo(
    val code: String,
    val symbol: String,
    val nameAr: String
)

/**
 * Pure JVM currency conversion and formatting helper.
 * Shop books remain in the configured base currency; foreign entries store original metadata.
 */
object CurrencyConverter {

    val supportedCurrencies: List<CurrencyInfo> = listOf(
        CurrencyInfo("ILS", "₪", "شيكل"),
        CurrencyInfo("USD", "$", "دولار"),
        CurrencyInfo("JOD", "د.أ", "دينار"),
        CurrencyInfo("EUR", "€", "يورو")
    )

    // Anchor values expressed in ILS for deriving realistic defaults for any base currency.
    private val ilsAnchor: Map<String, BigDecimal> = mapOf(
        "ILS" to BigDecimal.ONE,
        "USD" to BigDecimal("3.65"),
        "JOD" to BigDecimal("5.15"),
        "EUR" to BigDecimal("3.95")
    )

    fun normalizeCode(code: String?): String {
        val c = code?.trim()?.uppercase(Locale.US).orEmpty()
        return if (supportedCurrencies.any { it.code == c }) c else ""
    }

    fun symbolFor(code: String): String =
        supportedCurrencies.firstOrNull { it.code == code.trim().uppercase(Locale.US) }?.symbol ?: "₪"

    fun nameFor(code: String): String =
        supportedCurrencies.firstOrNull { it.code == code.trim().uppercase(Locale.US) }?.nameAr ?: "شيكل"

    fun defaultRatesForBase(baseCode: String): Map<String, BigDecimal> {
        val normalizedBase = normalizeCode(baseCode).ifBlank { "ILS" }
        val baseInIls = ilsAnchor[normalizedBase] ?: BigDecimal.ONE
        return supportedCurrencies.associate { info ->
            val rate = if (info.code == normalizedBase) {
                BigDecimal.ONE
            } else {
                val otherInIls = ilsAnchor[info.code] ?: BigDecimal.ONE
                otherInIls.divide(baseInIls, 4, RoundingMode.HALF_UP).stripTrailingZeros()
                    .let { if (it.scale() < 0) it.setScale(0) else it }
            }
            info.code to rate
        }
    }

    fun rateToBase(
        currencyCode: String,
        baseCode: String,
        customRates: Map<String, BigDecimal>
    ): BigDecimal {
        val normCurrency = normalizeCode(currencyCode)
        val normBase = normalizeCode(baseCode).ifBlank { "ILS" }
        if (normCurrency.isBlank() || normCurrency == normBase) return BigDecimal.ONE
        val custom = customRates[normCurrency]
        if (custom != null && custom > BigDecimal.ZERO) return custom
        return defaultRatesForBase(normBase)[normCurrency] ?: BigDecimal.ONE
    }

    fun toBase(amount: BigDecimal, exchangeRate: BigDecimal): BigDecimal {
        val safeRate = if (exchangeRate > BigDecimal.ZERO) exchangeRate else BigDecimal.ONE
        return amount.multiply(safeRate).setScale(2, RoundingMode.HALF_UP)
    }

    fun fromBase(baseAmount: BigDecimal, exchangeRate: BigDecimal): BigDecimal {
        if (exchangeRate <= BigDecimal.ZERO) return BigDecimal.ZERO
        return baseAmount.divide(exchangeRate, 2, RoundingMode.HALF_UP)
    }

    fun formatAmount(amount: BigDecimal, currencyCode: String, numberFormat: String = "1,234.50"): String {
        val symbols = DecimalFormatSymbols(Locale.US).apply {
            when (numberFormat) {
                "1.234,50" -> { groupingSeparator = '.'; decimalSeparator = ',' }
                "1 234.50" -> { groupingSeparator = ' '; decimalSeparator = '.' }
                else -> { groupingSeparator = ','; decimalSeparator = '.' }
            }
        }
        val hasDecimals = amount.stripTrailingZeros().scale() > 0
        val pattern = if (hasDecimals) "#,##0.00" else "#,##0"
        return "${symbolFor(currencyCode)} ${DecimalFormat(pattern, symbols).format(amount)}"
    }

    fun parseRatesJson(json: String): Map<String, BigDecimal> {
        if (json.isBlank()) return emptyMap()
        val result = mutableMapOf<String, BigDecimal>()
        val pairRegex = Regex("\"([A-Za-z]{3})\"\\s*:\\s*\"?([0-9]+(?:\\.[0-9]+)?)\"?")
        pairRegex.findAll(json).forEach { match ->
            val code = normalizeCode(match.groupValues[1])
            val value = try { BigDecimal(match.groupValues[2]) } catch (_: Exception) { null }
            if (code.isNotBlank() && value != null && value > BigDecimal.ZERO) {
                result[code] = value
            }
        }
        return result
    }

    fun toRatesJson(rates: Map<String, BigDecimal>): String {
        val clean = rates.entries
            .mapNotNull { (k, v) ->
                val code = normalizeCode(k)
                if (code.isNotBlank() && v > BigDecimal.ZERO) {
                    "\"$code\":\"${v.stripTrailingZeros().toPlainString()}\""
                } else null
            }
            .sorted()
        return "{${clean.joinToString(",")}}"
    }
}
