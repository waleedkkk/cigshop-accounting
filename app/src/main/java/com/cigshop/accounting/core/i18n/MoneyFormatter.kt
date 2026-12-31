package com.cigshop.accounting.core.i18n

import com.cigshop.accounting.feature.settings.SettingsStore
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object MoneyFormatter {
    val currencyCode: String
        get() = when {
            SettingsStore.currency.contains("ILS") -> "ILS"
            SettingsStore.currency.contains("USD") -> "USD"
            SettingsStore.currency.contains("EUR") -> "EUR"
            SettingsStore.currency.contains("JOD") -> "JOD"
            else -> "ILS"
        }

    val currencySymbol: String
        get() = when (currencyCode) {
            "USD" -> "$"
            "EUR" -> "€"
            "JOD" -> "د.أ"
            else -> "₪"
        }

    private fun buildFormatter(hasDecimals: Boolean): DecimalFormat {
        val symbols = DecimalFormatSymbols(Locale.US).apply {
            when (SettingsStore.numberFormat) {
                "1.234,50" -> {
                    groupingSeparator = '.'
                    decimalSeparator = ','
                }
                "1 234.50" -> {
                    groupingSeparator = ' '
                    decimalSeparator = '.'
                }
                else -> { // "1,234.50" default
                    groupingSeparator = ','
                    decimalSeparator = '.'
                }
            }
        }
        val pattern = if (hasDecimals) "#,##0.00" else "#,##0"
        return DecimalFormat(pattern, symbols)
    }

    fun format(amount: BigDecimal): String {
        val hasDecimals = amount.stripTrailingZeros().scale() > 0
        val formatted = buildFormatter(hasDecimals).format(amount)
        return "$currencySymbol $formatted"
    }

    fun formatInCurrency(amount: BigDecimal, code: String): String =
        CurrencyConverter.formatAmount(amount, code, SettingsStore.numberFormat)

    fun formatWithOriginal(
        baseAmount: BigDecimal,
        entryCurrencyCode: String,
        originalAmount: BigDecimal?
    ): String {
        val norm = CurrencyConverter.normalizeCode(entryCurrencyCode)
        return if (norm.isNotBlank() && norm != currencyCode && originalAmount != null && originalAmount > BigDecimal.ZERO) {
            "${format(baseAmount)} (${formatInCurrency(originalAmount, norm)})"
        } else {
            format(baseAmount)
        }
    }
}
