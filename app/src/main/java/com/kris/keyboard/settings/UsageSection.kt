package com.kris.keyboard.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kris.keyboard.usage.Pricing
import com.kris.keyboard.usage.UsageStore
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

fun formatBaht(v: Double): String = "฿" + String.format(Locale.US, "%,.2f", v)
fun formatTokens(v: Long): String = String.format(Locale.US, "%,d", v)
fun formatAudio(ms: Long): String = if (ms < 60_000) "${ms / 1000} s" else "${ms / 60_000} min"

private fun monthName(key: String, style: TextStyle) =
    YearMonth.parse(key).month.getDisplayName(style, Locale.ENGLISH)

/** The Usage card: this month's Gemini use and estimated cost in baht, worked out on the phone. */
@Composable
fun UsageCard(store: UsageStore, refresh: Int, today: LocalDate = LocalDate.now(), onOpenStudio: () -> Unit) {
    var version by remember { mutableIntStateOf(0) }
    val key = refresh to version
    val pricing = remember(key) { store.pricing }
    val month = remember(key) { store.month(today) }
    val six = remember(key) { store.lastMonths(6, today) }
    val all = remember(key) { store.allTime() }
    var askReset by remember { mutableStateOf(false) }
    var editPrices by remember { mutableStateOf(false) }
    val ym = YearMonth.from(today)

    Text("${ym.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${ym.year}", fontWeight = FontWeight.SemiBold)
    UsageRow(
        "Dictation",
        "${month.clips} ${if (month.clips == 1) "clip" else "clips"} · ${formatAudio(month.audioMs)} · " +
            "${formatTokens(month.dictIn + month.dictOut)} tokens",
        pricing.dictationBaht(month),
    )
    UsageRow(
        "✨ แก้",
        "${month.fixes} ${if (month.fixes == 1) "fix" else "fixes"} · ${formatTokens(month.fixIn + month.fixOut)} tokens",
        pricing.fixBaht(month),
    )
    HorizontalDivider()
    UsageRow("This month", "${formatTokens(month.tokens)} tokens", pricing.totalBaht(month), bold = true)

    MonthBars(six.map { (k, m) -> k to pricing.totalBaht(m) })
    Text("All time: ${formatTokens(all.tokens)} tokens · ≈ ${formatBaht(pricing.totalBaht(all))}", fontSize = 13.sp)
    Text(
        "Estimate from the tokens Gemini reports to this keyboard, counted on this phone. " +
            "It doesn't include other apps using the same key; Google's bill is the final word.",
        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(onClick = { editPrices = !editPrices }) { Text(if (editPrices) "Hide prices" else "Edit prices") }
        TextButton(onClick = onOpenStudio) { Text("Google AI Studio") }
        TextButton(onClick = { askReset = true }) { Text("Reset counts") }
    }
    if (editPrices) PriceFields(pricing) { store.setPricing(it); version++ }

    if (askReset) AlertDialog(
        onDismissRequest = { askReset = false },
        title = { Text("Reset usage counts?") },
        text = { Text("This clears all months of counts on this phone. Your prices stay.") },
        confirmButton = { TextButton(onClick = { store.reset(); version++; askReset = false }) { Text("Reset") } },
        dismissButton = { TextButton(onClick = { askReset = false }) { Text("Cancel") } },
    )
}

@Composable
private fun UsageRow(title: String, detail: String, baht: Double, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal)
            Text(detail, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("≈ ${formatBaht(baht)}", fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun MonthBars(months: List<Pair<String, Double>>) {
    val max = months.maxOf { it.second }.coerceAtLeast(0.01)
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        months.forEachIndexed { i, (k, baht) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (baht > 0) String.format(Locale.US, "%.0f", baht) else "", fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(Modifier.fillMaxWidth().height((4 + 48 * baht / max).dp)
                    .background(
                        if (i == months.lastIndex) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                        RoundedCornerShape(4.dp),
                    ))
                Text(monthName(k, TextStyle.SHORT), fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun PriceFields(p: Pricing, onChange: (Pricing) -> Unit) {
    Text("US dollars per million tokens", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    NumberField("Dictation · audio in", p.dictIn) { onChange(p.copy(dictIn = it)) }
    NumberField("Dictation · text out", p.dictOut) { onChange(p.copy(dictOut = it)) }
    NumberField("✨ แก้ · in", p.fixIn) { onChange(p.copy(fixIn = it)) }
    NumberField("✨ แก้ · out", p.fixOut) { onChange(p.copy(fixOut = it)) }
    NumberField("Baht per US dollar", p.thbPerUsd) { onChange(p.copy(thbPerUsd = it)) }
}

@Composable
private fun NumberField(label: String, value: Double, onValue: (Double) -> Unit) {
    var text by remember { mutableStateOf(value.toString().removeSuffix(".0").let { if ('.' in value.toString() && value % 1 != 0.0) value.toString() else it }) }
    OutlinedTextField(
        value = text,
        onValueChange = { t -> text = t; t.toDoubleOrNull()?.takeIf { it >= 0 }?.let(onValue) },
        label = { Text(label) },
        singleLine = true,
        isError = text.toDoubleOrNull() == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
}
