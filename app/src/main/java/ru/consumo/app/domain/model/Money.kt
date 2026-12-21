package ru.consumo.app.domain.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Money {
    /**
     * Parses user input like "1 234,56" or "84.30" into minor units (cents).
     * Returns null for empty, malformed, zero or negative values.
     */
    fun parseToMinor(raw: String): Long? {
        val cleaned = raw.trim()
            .replace(" ", "")
            .replace("\u00A0", "")
            .replace(',', '.')
        if (cleaned.isEmpty()) return null
        if (!Regex("^\\d+(\\.\\d{1,2})?$").matches(cleaned)) return null
        val parts = cleaned.split('.')
        val whole = parts[0].toLongOrNull() ?: return null
        val fracRaw = parts.getOrNull(1) ?: ""
        val frac = fracRaw.padEnd(2, '0').toLongOrNull() ?: 0L
        val minor = whole * 100L + frac
        return if (minor > 0L) minor else null
    }

    fun format(minor: Long): String {
        val negative = minor < 0
        val abs = if (minor == Long.MIN_VALUE) Long.MAX_VALUE else kotlin.math.abs(minor)
        val whole = abs / 100L
        val frac = abs % 100L
        val grouped = whole.toString()
            .reversed()
            .chunked(3)
            .joinToString(" ")
            .reversed()
        val sign = if (negative) "-" else ""
        return sign + grouped + "." + frac.toString().padStart(2, '0')
    }

    fun formatSigned(kind: TransactionKind, minor: Long): String {
        val prefix = if (kind == TransactionKind.EXPENSE) "-" else "+"
        return prefix + format(minor)
    }
}

object DateFmt {
    fun dateTime(epochMillis: Long): String =
        SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(epochMillis))

    fun date(epochMillis: Long): String =
        SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date(epochMillis))
}
