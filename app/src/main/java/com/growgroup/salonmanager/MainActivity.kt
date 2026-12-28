package com.growgroup.salonmanager

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val GrowBlue = Color(0xFF123A63)
private val GrowOrange = Color(0xFFF36B21)

private data class Entry(
    val id: Long, val timestamp: Long, val kind: String, val amount: Long,
    val category: String, val staff: String, val payment: String, val note: String
)

private const val PREFS = "grow_salon_data"
private const val KEY_ENTRIES = "entries"

private fun loadEntries(context: android.content.Context): List<Entry> = runCatching {
    val array = JSONArray(context.getSharedPreferences(PREFS, 0).getString(KEY_ENTRIES, "[]") ?: "[]")
    (0 until array.length()).map { i ->
        val o = array.getJSONObject(i)
        Entry(o.getLong("id"), o.getLong("timestamp"), o.getString("kind"), o.getLong("amount"),
            o.optString("category"), o.optString("staff"), o.optString("payment"), o.optString("note"))
    }.sortedByDescending { it.timestamp }
}.getOrDefault(emptyList())

private fun saveEntries(context: android.content.Context, entries: List<Entry>) {
    val array = JSONArray()
    entries.forEach { e ->
        array.put(JSONObject().put("id", e.id).put("timestamp", e.timestamp).put("kind", e.kind)
            .put("amount", e.amount).put("category", e.category).put("staff", e.staff)
            .put("payment", e.payment).put("note", e.note))
    }
    context.getSharedPreferences(PREFS, 0).edit().putString(KEY_ENTRIES, array.toString()).apply()
}

private fun money(paisa: Long) = "MVR " + String.format(Locale.US, "%,.2f", paisa / 100.0)
private fun dateText(ms: Long) = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(ms))
private fun startOfDay(): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis
private fun startOfMonth(): Long = Calendar.getInstance().apply {
    set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { GrowSalonApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GrowSalonApp() {
    val context = LocalContext.current
    val entries = remember { mutableStateListOf<Entry>().apply { addAll(loadEntries(context)) } }
    var kind by remember { mutableStateOf("INCOME") }
    var amount by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var staff by remember { mutableStateOf("") }
    var payment by remember { mutableStateOf("Cash") }
    var note by remember { mutableStateOf("") }
    var showAll by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    val today = entries.filter { it.timestamp >= startOfDay() }
    val month = entries.filter { it.timestamp >= startOfMonth() }
    val todayIncome = today.filter { it.kind == "INCOME" }.sumOf { it.amount }
    val todayExpense = today.filter { it.kind == "EXPENSE" }.sumOf { it.amount }
    val monthIncome = month.filter { it.kind == "INCOME" }.sumOf { it.amount }
    val monthExpense = month.filter { it.kind == "EXPENSE" }.sumOf { it.amount }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) runCatching {
            val reportRows = if (showAll) entries.toList() else today
            val pdf = PdfDocument()
            val pageHeight = 842
            val pageWidth = 595
            val titlePaint = Paint().apply { color = android.graphics.Color.rgb(18, 58, 99); textSize = 18f; isFakeBoldText = true }
            val bodyPaint = Paint().apply { color = android.graphics.Color.DKGRAY; textSize = 10f }
            val boldPaint = Paint().apply { color = android.graphics.Color.BLACK; textSize = 11f; isFakeBoldText = true }
            val pages = reportRows.chunked(32).ifEmpty { listOf(emptyList()) }
            pages.forEachIndexed { index, batch ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, index + 1).create())
                val c = page.canvas
                c.drawText("GROW GROUP OF COMPANIES", 36f, 42f, titlePaint)
                c.drawText("SALON INCOME & EXPENSE REPORT", 36f, 65f, boldPaint)
                c.drawText("Generated: ${dateText(System.currentTimeMillis())}", 36f, 84f, bodyPaint)
                c.drawText(if (showAll) "All recorded transactions" else "Today's transactions", 36f, 103f, bodyPaint)
                c.drawText("DATE / TIME", 36f, 133f, boldPaint)
                c.drawText("TYPE", 155f, 133f, boldPaint)
                c.drawText("DETAIL / STAFF", 220f, 133f, boldPaint)
                c.drawText("PAYMENT", 390f, 133f, boldPaint)
                c.drawText("MVR", 490f, 133f, boldPaint)
                var y = 153f
                batch.forEach { e ->
                    c.drawText(dateText(e.timestamp).take(18), 36f, y, bodyPaint)
                    c.drawText(e.kind, 155f, y, bodyPaint)
                    c.drawText((e.category + " / " + e.staff).take(27), 220f, y, bodyPaint)
                    c.drawText(e.payment.take(12), 390f, y, bodyPaint)
                    c.drawText(String.format(Locale.US, "%.2f", e.amount / 100.0), 490f, y, bodyPaint)
                    y += 19f
                }
                if (index == pages.lastIndex) {
                    val inc = reportRows.filter { it.kind == "INCOME" }.sumOf { it.amount }
                    val exp = reportRows.filter { it.kind == "EXPENSE" }.sumOf { it.amount }
                    c.drawText("TOTAL INCOME: ${money(inc)}", 36f, 790f, boldPaint)
                    c.drawText("TOTAL EXPENSE: ${money(exp)}", 230f, 790f, boldPaint)
                    c.drawText("NET PROFIT: ${money(inc - exp)}", 410f, 790f, boldPaint)
                }
                pdf.finishPage(page)
            }
            context.contentResolver.openOutputStream(uri)?.use { pdf.writeTo(it) }
            pdf.close()
            message = "PDF report saved successfully."
        }.onFailure { message = "Could not create PDF: ${it.message}" }
    }

    MaterialTheme(colorScheme = lightColorScheme(primary = GrowBlue, secondary = GrowOrange, background = Color(0xFFF4F7FB))) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Column {
                        Text("GROW Salon Manager", fontWeight = FontWeight.Bold)
                        Text("GROUP OF COMPANIES", style = MaterialTheme.typography.labelSmall, color = GrowOrange)
                    } },
                    actions = {
                        IconButton(onClick = { pdfLauncher.launch("GROW-Salon-Report-${System.currentTimeMillis()}.pdf") }) {
                            Icon(Icons.Default.Download, contentDescription = "Download PDF")
                        }
                    }
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text("TODAY'S OVERVIEW", style = MaterialTheme.typography.titleSmall, color = GrowBlue, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SummaryTile("Income", money(todayIncome), Color(0xFFE7F5EC), Modifier.weight(1f))
                        SummaryTile("Expenses", money(todayExpense), Color(0xFFFFEFEB), Modifier.weight(1f))
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = GrowBlue), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text("TODAY'S NET PROFIT", color = Color.White.copy(alpha = .8f), style = MaterialTheme.typography.labelMedium)
                            Text(money(todayIncome - todayExpense), color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                item {
                    Text("THIS MONTH", style = MaterialTheme.typography.titleSmall, color = GrowBlue, fontWeight = FontWeight.Bold)
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column { Text("Income", color = Color.Gray); Text(money(monthIncome), fontWeight = FontWeight.Bold, color = Color(0xFF16834A)) }
                            Column { Text("Expense", color = Color.Gray); Text(money(monthExpense), fontWeight = FontWeight.Bold, color = Color(0xFFC54B32)) }
                            Column { Text("Profit", color = Color.Gray); Text(money(monthIncome - monthExpense), fontWeight = FontWeight.Bold, color = GrowBlue) }
                        }
                    }
                }
                item {
                    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Daily Entry", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = kind == "INCOME", onClick = { kind = "INCOME" }, label = { Text("Income") }, leadingIcon = { Icon(Icons.Default.TrendingUp, null) })
                                FilterChip(selected = kind == "EXPENSE", onClick = { kind = "EXPENSE" }, label = { Text("Expense") }, leadingIcon = { Icon(Icons.Default.TrendingDown, null) })
                            }
                            OutlinedTextField(amount, { amount = it.filter { ch -> ch.isDigit() || ch == '.' } }, label = { Text("Amount (MVR) *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(category, { category = it }, label = { Text(if (kind == "INCOME") "Service (Haircut, Beard, Colour...)" else "Expense (Products, Rent, Salary...)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(staff, { staff = it }, label = { Text("Barber / Staff name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            var paymentExpanded by remember { mutableStateOf(false) }
                            ExposedDropdownMenuBox(expanded = paymentExpanded, onExpandedChange = { paymentExpanded = !paymentExpanded }) {
                                OutlinedTextField(payment, {}, readOnly = true, label = { Text("Payment method") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = paymentExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
                                ExposedDropdownMenu(expanded = paymentExpanded, onDismissRequest = { paymentExpanded = false }) {
                                    listOf("Cash", "Card", "Bank Transfer", "Other").forEach { option ->
                                        DropdownMenuItem(text = { Text(option) }, onClick = { payment = option; paymentExpanded = false })
                                    }
                                }
                            }
                            OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth(), minLines = 1, maxLines = 2)
                            Button(
                                onClick = {
                                    val cents = amount.toBigDecimalOrNull()?.movePointRight(2)?.toLong()
                                    if (cents != null && cents > 0) {
                                        val entry = Entry(System.currentTimeMillis(), System.currentTimeMillis(), kind, cents,
                                            category.ifBlank { if (kind == "INCOME") "Salon service" else "General expense" },
                                            staff, payment, note)
                                        entries.add(0, entry)
                                        saveEntries(context, entries)
                                        amount = ""; category = ""; staff = ""; note = ""; payment = "Cash"
                                        message = "Entry saved."
                                    }
                                },
                                enabled = (amount.toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO) > java.math.BigDecimal.ZERO,
                                modifier = Modifier.fillMaxWidth()
                            ) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("SAVE DAILY ENTRY") }
                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Transaction History", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { showAll = !showAll }) { Text(if (showAll) "Today only" else "View all") }
                    }
                }
                val history = if (showAll) entries.toList() else today
                if (history.isEmpty()) {
                    item { Card(Modifier.fillMaxWidth()) { Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.ReceiptLong, null, tint = Color.Gray, modifier = Modifier.size(34.dp))
                        Text("No entries yet. Add your first salon transaction above.", color = Color.Gray)
                    } } }
                } else {
                    items(history, key = { it.id }) { e ->
                        Card(Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(e.category, fontWeight = FontWeight.SemiBold)
                                    Text("${e.staff.ifBlank { "Staff not specified" }} • ${e.payment}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                    Text(dateText(e.timestamp), style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                                    if (e.note.isNotBlank()) Text(e.note, style = MaterialTheme.typography.bodySmall)
                                }
                                Text((if (e.kind == "INCOME") "+" else "-") + money(e.amount), color = if (e.kind == "INCOME") Color(0xFF16834A) else Color(0xFFC54B32), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                item { Text("Data is stored on this phone. Export PDF regularly and keep a backup of your device.", style = MaterialTheme.typography.bodySmall, color = Color.Gray) }
            }
        }
    }
    if (message.isNotBlank()) {
        LaunchedEffect(message) { kotlinx.coroutines.delay(2500); message = "" }
        // Snackbar-like status is rendered in the app content area by the message state.
    }
}

@Composable
private fun SummaryTile(title: String, value: String, tint: Color, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = tint)) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = Color.DarkGray)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = GrowBlue)
        }
    }
}
