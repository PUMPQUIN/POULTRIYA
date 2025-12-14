package com.example.poultriya

import android.graphics.BitmapFactory
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.poultriya.data.AppDatabase
import com.example.poultriya.data.AnalysisEntity
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

//#region HistoryScreen Composable
@Composable
fun HistoryScreen(db: AppDatabase, onBack: () -> Unit) {
    var historyList by remember { mutableStateOf<List<AnalysisEntity>>(emptyList()) }
    val scope = rememberCoroutineScope()
    var selectedIds by remember { mutableStateOf(setOf<Int>()) }
    var showGraph by remember { mutableStateOf(false) }
    val isSelectionMode = selectedIds.isNotEmpty()

    val errorColor = MaterialTheme.colorScheme.error

    LaunchedEffect(Unit) {
        db.analysisDao().getAllHistory().collectLatest { list ->
            historyList = list
            selectedIds = selectedIds.filter { id -> list.any { it.id == id } }.toSet()
        }
    }

    val toggleSelection: (Int) -> Unit = { id ->
        selectedIds = if (selectedIds.contains(id)) selectedIds - id else selectedIds + id
    }

    val handleDeleteSelected: () -> Unit = {
        scope.launch {
            db.analysisDao().deleteByIds(selectedIds.toList())
            selectedIds = emptySet()
        }
    }

    val handleClearAll: () -> Unit = {
        scope.launch {
            db.analysisDao().deleteAll()
            selectedIds = emptySet()
        }
    }

    if (showGraph) {
        HistoryGraphDialog(
            historyList = historyList,
            onDismiss = { showGraph = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = if (isSelectionMode) { { selectedIds = emptySet() } } else onBack) {
                    Text(
                        text = if (isSelectionMode) "Cancel" else "Back",
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 14.sp
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isSelectionMode) "${selectedIds.size} Selected" else "History",
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 18.sp
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (historyList.isNotEmpty() && !isSelectionMode) {
                    IconButton(onClick = { showGraph = true }, modifier = Modifier.size(24.dp)) {
                        Icon(
                            imageVector = Icons.Default.BarChart,
                            contentDescription = "View Graph",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }

                if (historyList.isNotEmpty()) {
                    if (isSelectionMode) {
                        Button(
                            onClick = handleDeleteSelected,
                            enabled = selectedIds.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = errorColor,
                                disabledContainerColor = errorColor.copy(alpha = 0.5f),
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("Delete (${selectedIds.size})", fontSize = 12.sp)
                        }
                    } else {
                        Button(
                            onClick = handleClearAll,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = errorColor,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("Clear All", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        if (historyList.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("No history", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                    Text(
                        "Analyze some chickens to see data here!",
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        fontSize = 12.sp
                    )
                }
            }
            return@Column
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(historyList, key = { it.id }) { item ->
                HistoryCard(
                    item = item,
                    isSelected = selectedIds.contains(item.id),
                    onToggleSelection = toggleSelection,
                    isSelectionMode = isSelectionMode
                )
            }
        }
    }
}
//#endregion

//#region HistoryCard
@Composable
fun HistoryCard(
    item: AnalysisEntity,
    isSelected: Boolean,
    onToggleSelection: (Int) -> Unit,
    isSelectionMode: Boolean
) {
    val dateFormat = SimpleDateFormat("MMM dd, yyyy hh:mm a", Locale.getDefault())
    val formatted = dateFormat.format(Date(item.timestamp))

    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surfaceVariant
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant
    val secondaryColor = MaterialTheme.colorScheme.secondary

    val borderColor = if (isSelected) primaryColor else Color.Transparent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(surfaceColor, RoundedCornerShape(12.dp))
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable { onToggleSelection(item.id) }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val bmp = remember(item.imageBase64) {
            try {
                val bytes = android.util.Base64.decode(item.imageBase64, android.util.Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } catch (e: Exception) { null }
        }

        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "History image",
                modifier = Modifier.size(60.dp).background(secondaryColor, RoundedCornerShape(8.dp))
            )
        } else {
            Box(
                modifier = Modifier.size(60.dp)
                    .background(surfaceColor, RoundedCornerShape(8.dp))
                    .border(1.dp, onSurfaceVariantColor.copy(alpha = 0.2f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text("No Image", color = onSurfaceVariantColor, fontSize = 12.sp)
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(item.prediction, color = onSurfaceColor, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${item.confidence}%", color = onSurfaceVariantColor, fontSize = 12.sp)
                Box(
                    modifier = Modifier
                        .height(4.dp)
                        .width((item.confidence * 0.8).dp)
                        .background(
                            when {
                                item.confidence >= 80 -> Color(0xFF4CAF50)
                                item.confidence >= 60 -> Color(0xFFFFC107)
                                else -> Color(0xFFF44336)
                            },
                            RoundedCornerShape(2.dp)
                        )
                )
            }
            Text(formatted, color = onSurfaceVariantColor, fontSize = 12.sp)
        }

        if (isSelected) {
            Box(modifier = Modifier.size(20.dp).background(primaryColor, CircleShape), contentAlignment = Alignment.Center) {
                Text("✓", color = MaterialTheme.colorScheme.onPrimary, fontSize = 12.sp)
            }
        } else if (isSelectionMode) {
            Box(modifier = Modifier.size(20.dp).border(1.dp, onSurfaceVariantColor, CircleShape))
        }
    }
}
//#endregion

//#region HistoryGraphDialog - Now Scrollable
@Composable
fun HistoryGraphDialog(historyList: List<AnalysisEntity>, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            val scrollState = rememberScrollState()

            Column(modifier = Modifier.fillMaxSize()) {
                // Fixed header (title + close button)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Disease Detection History",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }

                // Scrollable content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(scrollState)
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (historyList.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                "No data to display",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 14.sp
                            )
                        }
                    } else {
                        val graphData = remember(historyList) { processHistoryDataForGraph(historyList) }

                        StatisticsSummary(graphData)
                        Spacer(modifier = Modifier.height(16.dp))
                        DiseaseBarGraph(graphData)
                        Spacer(modifier = Modifier.height(24.dp))
                        MinimalDailyDetectionGraph(graphData)
                    }
                }
            }
        }
    }
}

fun processHistoryDataForGraph(historyList: List<AnalysisEntity>): GraphData {
    val diseaseCounts = historyList.groupingBy { it.prediction }.eachCount()
    val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val dailyDetections = mutableMapOf<String, MutableMap<String, Int>>()

    historyList.forEach { item ->
        val dateKey = dateFormat.format(Date(item.timestamp))
        val dayMap = dailyDetections.getOrPut(dateKey) { mutableMapOf() }
        dayMap[item.prediction] = dayMap.getOrDefault(item.prediction, 0) + 1
    }

    val totalDetections = historyList.size
    val uniqueDiseases = diseaseCounts.size
    val mostCommonDisease = diseaseCounts.maxByOrNull { it.value }?.key ?: "None"
    val averageConfidence = if (historyList.isEmpty()) 0.0 else historyList.map { it.confidence }.average()

    return GraphData(diseaseCounts, dailyDetections, totalDetections, uniqueDiseases, mostCommonDisease, averageConfidence)
}

data class GraphData(
    val diseaseCounts: Map<String, Int>,
    val dailyDetections: Map<String, Map<String, Int>>,
    val totalDetections: Int,
    val uniqueDiseases: Int,
    val mostCommonDisease: String,
    val averageConfidence: Double
)

// ---------- Statistics Summary ----------
@Composable
fun StatisticsSummary(data: GraphData) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Statistics Summary", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StatItem("Total Scans", data.totalDetections.toString(), MaterialTheme.colorScheme.primary)
                StatItem("Diseases Found", data.uniqueDiseases.toString(), MaterialTheme.colorScheme.secondary)
                StatItem("Avg Confidence", "%.1f%%".format(data.averageConfidence), MaterialTheme.colorScheme.tertiary)
            }

            Text(
                "Most Common: ${data.mostCommonDisease}",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
fun StatItem(title: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = color)
        Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------- Disease Bar Graph ----------
@Composable
fun DiseaseBarGraph(data: GraphData) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Disease Frequency", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)

            val maxCount = data.diseaseCounts.values.maxOrNull() ?: 1

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                data.diseaseCounts.entries.sortedByDescending { it.value }.forEach { (disease, count) ->
                    BarGraphRow(disease, count, maxCount, getColorForDisease(disease))
                }
            }
        }
    }
}

@Composable
fun BarGraphRow(label: String, count: Int, maxCount: Int, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.width(120.dp))

            Box(
                modifier = Modifier
                    .height(20.dp)
                    .weight(1f)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f), RoundedCornerShape(4.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth((count.toFloat() / maxCount).coerceAtLeast(0.01f).coerceAtMost(1f))
                        .background(color, RoundedCornerShape(4.dp))
                )
            }

            Text(count.toString(), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.width(30.dp))
        }
    }
}

// ---------- Minimal Daily Detection (Horizontally Scrollable Tags) ----------
@Composable
fun MinimalDailyDetectionGraph(data: GraphData) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                "Daily Detection Summary",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )

            val sortedDays = data.dailyDetections.keys.sortedDescending() // Most recent first

            if (sortedDays.isEmpty()) {
                Text("No daily data available", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    sortedDays.forEach { date ->
                        MinimalDailySummary(date = date, dayData = data.dailyDetections[date] ?: emptyMap())
                    }
                }
            }
        }
    }
}

@Composable
fun MinimalDailySummary(date: String, dayData: Map<String, Int>) {
    val inputFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val outputFormat = SimpleDateFormat("EEE, MMM dd", Locale.getDefault())
    val formattedDate = try {
        outputFormat.format(inputFormat.parse(date)!!)
    } catch (e: Exception) { date }

    val totalForDay = dayData.values.sum()
    val sortedEntries = dayData.entries.sortedByDescending { it.value }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = formattedDate,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$totalForDay scan${if (totalForDay != 1) "s" else ""}",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary
            )
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(sortedEntries) { (disease, count) ->
                val percentage = if (totalForDay > 0) (count.toFloat() / totalForDay * 100).toInt() else 0

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = getColorForDisease(disease).copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, getColorForDisease(disease).copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = disease,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "$count ($percentage%)",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

fun getColorForDisease(disease: String): Color {
    return when (disease.lowercase()) {
        "healthy" -> Color(0xFF4CAF50)
        "newcastle" -> Color(0xFFF44336)
        "coccidiosis" -> Color(0xFFFF9800)
        "salmonella" -> Color(0xFF9C27B0)
        "infectious bronchitis" -> Color(0xFF2196F3)
        "avian influenza" -> Color(0xFFFF5722)
        else -> {
            val hash = disease.hashCode()
            Color(
                red = (hash and 0xFF) / 255f,
                green = ((hash shr 8) and 0xFF) / 255f,
                blue = ((hash shr 16) and 0xFF) / 255f
            )
        }
    }
}
//#endregion