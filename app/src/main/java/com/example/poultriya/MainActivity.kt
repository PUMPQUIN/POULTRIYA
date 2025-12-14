package com.example.poultriya

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Base64
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import android.content.Context
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import org.tensorflow.lite.Interpreter
import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import java.util.Properties
import java.util.Locale
import kotlinx.coroutines.*
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonArray
import com.google.gson.JsonPrimitive
import com.google.gson.annotations.SerializedName
import androidx.room.Room
import com.example.poultriya.data.AppDatabase
import com.example.poultriya.data.AnalysisEntity
import com.example.poultriya.ui.theme.PoultriyaTheme
import java.lang.reflect.Type
import java.util.concurrent.Executors
import java.io.IOException
import kotlinx.coroutines.launch
import android.os.Handler
import com.example.poultriya.ui.theme.ThemeMode
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.twotone.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.border
import androidx.compose.ui.res.painterResource
import com.example.poultriya.R
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.platform.LocalUriHandler

// Add these imports near the top of your file, after other imports
import androidx.lifecycle.Observer
import android.view.MotionEvent
import kotlin.math.sqrt
import androidx.camera.core.MeteringPoint
import androidx.camera.core.MeteringPointFactory
import androidx.camera.core.FocusMeteringAction
enum class ThemeMode(val label: String) {
    SYSTEM("System Default"),
    LIGHT("Light"),
    DARK("Dark")
}

// ============================================================================
// REGION 1: MAIN ACTIVITY CLASS & PROPERTIES
// ============================================================================

class MainActivity : ComponentActivity() {
    // Properties
    private var tflite: Interpreter? = null
    private val modelFileName = "model.tflite"
    private val TAG = "MainPoultriyaActivity"
    private var textToSpeech: TextToSpeech? = null
    private lateinit var db: AppDatabase
    private var isFilipinoVoiceAvailable = false
    private var isFemaleVoiceSelected = false
    private var isForceFilipinoMode = true // FORCE FILIPINO MODE
    private val LABELS = arrayOf(
        "COCCIDIOSIS",
        "SALMONELLA",
        "NEWCASTLE DISEASE",
        "NORMAL",
        "PULLORUM DISEASE",
        "AVIAN INFLUENZA",
        "NO FECES"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize Database
        db = Room.databaseBuilder(
            applicationContext,
            AppDatabase::class.java,
            "poultriya_db"
        ).fallbackToDestructiveMigration().build()

        // Initialize TTS with FORCED FILIPINO WOMAN VOICE
        initializeTextToSpeech()

        // Load TensorFlow Lite Model
        try {
            tflite = Interpreter(loadModelFile(this, modelFileName))
        } catch (e: Exception) {
            val error = "Model loading failed: ${e.message}"
            Log.e(TAG, error, e)
            Toast.makeText(this, error, Toast.LENGTH_LONG).show()
            setContent { ErrorScreen(error) }
            return
        }

        // Set Compose UI
        setContent {
            var currentThemeMode by remember { mutableStateOf(ThemeMode.SYSTEM) }
            PoultriyaTheme(themeMode = currentThemeMode) {
                PoultriyaApp(
                    currentThemeMode = currentThemeMode,
                    onThemeChange = { mode -> currentThemeMode = mode }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Clean up resources
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        tflite?.close()
        tflite = null
        textToSpeech = null
    }

    // ============================================================================
    // REGION 2: TTS METHODS - FORCED FILIPINO WOMAN VOICE (FIXED)
    // ============================================================================

    private fun initializeTextToSpeech() {
        textToSpeech = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                Log.d(TAG, "TTS initialized successfully")

                // GIVE TTS TIME TO INITIALIZE VOICES
                Handler(mainLooper).postDelayed({
                    // FORCE FILIPINO WOMAN VOICE WITH STRONGER SETTINGS
                    forceFilipinoWomanVoice()
                    // Test the voice
                    testTTSVoice()
                }, 500)
            } else {
                Log.e(TAG, "TTS initialization failed")
                Toast.makeText(this, "Text-to-speech failed to initialize", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun forceFilipinoWomanVoice() {
        textToSpeech?.let { tts ->
            try {
                // FIRST: SET FILIPINO LOCALE (MOST IMPORTANT)
                setFilipinoLocale()

                // THEN: EXTREME FEMALE VOICE SETTINGS
                tts.setPitch(1.35f)       // VERY HIGH PITCH for woman voice
                tts.setSpeechRate(0.68f)  // SLOWER for clear woman voice

                // CRITICAL: FORCE FEMALE VOICE SELECTION
                forceFemaleVoiceSelection()

            } catch (e: Exception) {
                Log.e(TAG, "Error forcing Filipino woman voice: ${e.message}")
                // Apply basic woman settings as fallback
                tts.setPitch(1.3f)
                tts.setSpeechRate(0.7f)
            }
        }
    }

    private fun setFilipinoLocale(): Boolean {
        textToSpeech?.let { tts ->
            // PRIORITY ORDER for Filipino/Tagalog locales
            val localesToTry = listOf(
                Locale("fil", "PH"),  // Filipino Philippines (HIGHEST PRIORITY)
                Locale("tl", "PH"),   // Tagalog Philippines
                Locale("en", "PH"),   // English Philippines
                Locale.US             // English US as last resort
            )

            for (locale in localesToTry) {
                val result = tts.setLanguage(locale)
                if (result != TextToSpeech.LANG_MISSING_DATA &&
                    result != TextToSpeech.LANG_NOT_SUPPORTED) {
                    Log.d(TAG, "✅ FILIPINO LOCALE SET: ${locale.displayName} (${locale.language}-${locale.country})")
                    isFilipinoVoiceAvailable = true
                    return true
                } else {
                    Log.d(TAG, "⚠️ Locale not available: ${locale.language}-${locale.country}")
                }
            }

            Log.w(TAG, "No Filipino locale found, using default")
            isFilipinoVoiceAvailable = false
        }
        return false
    }

    private fun forceFemaleVoiceSelection() {
        textToSpeech?.let { tts ->
            try {
                // Get all available voices
                val voices = tts.voices
                Log.d(TAG, "Total voices available: ${voices.size}")

                // PRIORITY 1: Look for Filipino/Tagalog female voice (HIGHEST PRIORITY)
                var selectedVoice = voices.firstOrNull { voice ->
                    (voice.name.contains("female", ignoreCase = true) ||
                            voice.name.contains("woman", ignoreCase = true) ||
                            voice.name.contains("wmn", ignoreCase = true) ||
                            voice.name.contains("lady", ignoreCase = true) ||
                            voice.name.contains("girl", ignoreCase = true)) &&
                            (voice.locale.language.startsWith("fil") ||
                                    voice.locale.language.startsWith("tl") ||
                                    voice.locale.country == "PH")
                }

                // PRIORITY 2: Look for any Filipino/Tagalog voice
                if (selectedVoice == null) {
                    selectedVoice = voices.firstOrNull { voice ->
                        voice.locale.language.startsWith("fil") ||
                                voice.locale.language.startsWith("tl") ||
                                voice.locale.country == "PH"
                    }
                    if (selectedVoice != null) {
                        Log.d(TAG, "Found Filipino voice (not necessarily female): ${selectedVoice.name}")
                    }
                }

                // PRIORITY 3: Look for ANY female voice
                if (selectedVoice == null) {
                    selectedVoice = voices.firstOrNull { voice ->
                        voice.name.contains("female", ignoreCase = true) ||
                                voice.name.contains("woman", ignoreCase = true) ||
                                voice.name.contains("samantha", ignoreCase = true) ||
                                voice.name.contains("karen", ignoreCase = true) ||
                                voice.name.contains("zira", ignoreCase = true)
                    }
                }

                // Apply the selected voice
                selectedVoice?.let { voice ->
                    val setResult = tts.setVoice(voice)
                    if (setResult == TextToSpeech.SUCCESS) {
                        Log.d(TAG, "✅ VOICE SELECTED: ${voice.name}")
                        Log.d(TAG, "✅ VOICE LOCALE: ${voice.locale}")

                        // Apply female settings for this voice
                        if (voice.name.contains("female", ignoreCase = true) ||
                            voice.name.contains("woman", ignoreCase = true)) {
                            tts.setPitch(1.4f)  // Very high pitch for female
                            tts.setSpeechRate(0.65f)
                            isFemaleVoiceSelected = true
                            Log.d(TAG, "✅ FEMALE VOICE DETECTED AND SET")
                        } else {
                            // Still apply female-like settings
                            tts.setPitch(1.35f)
                            tts.setSpeechRate(0.68f)
                            isFemaleVoiceSelected = false
                            Log.d(TAG, "⚠️ Non-female voice selected, applying female settings")
                        }
                    } else {
                        Log.w(TAG, "Failed to set voice")
                        applyFilipinoWomanSettings()
                    }
                } ?: run {
                    Log.w(TAG, "No suitable voice found, using default with Filipino woman settings")
                    applyFilipinoWomanSettings()
                }

            } catch (e: Exception) {
                Log.e(TAG, "Error in voice selection: ${e.message}")
                applyFilipinoWomanSettings()
            }
        }
    }

    private fun applyFilipinoWomanSettings() {
        textToSpeech?.apply {
            // First, ensure Filipino locale is set
            setFilipinoLocale()

            // Apply extreme female settings
            setPitch(1.35f)       // High pitch for woman voice
            setSpeechRate(0.68f)  // Slow, clear speech

            Log.d(TAG, "✅ APPLIED FILIPINO WOMAN SETTINGS")
        }
    }

    // ENHANCED SPEAK TEXT - ENSURES FILIPINO LOCALE EVERY TIME
    private fun speakText(rawText: String, useTagalog: Boolean = true) {
        if (textToSpeech == null) {
            Log.w(TAG, "TTS not initialized")
            return
        }

        // CRITICAL: RE-SET FILIPINO LOCALE EVERY TIME BEFORE SPEAKING
        val localeSet = setFilipinoLocale()

        if (!localeSet) {
            Log.w(TAG, "⚠️ Could not set Filipino locale, using default")
        }

        // RE-APPLY FILIPINO WOMAN VOICE SETTINGS
        textToSpeech?.apply {
            setPitch(1.35f)
            setSpeechRate(0.68f)
        }

        // Process text with enhanced Filipino woman pronunciation
        var text = rawText

        // Only translate to Filipino if locale is available AND useTagalog is true
        if (isFilipinoVoiceAvailable && useTagalog) {
            text = translateTextToFilipino(rawText)
        }

        // Add woman speech patterns
        text = addWomanSpeechPatterns(text)

        Log.d(TAG, "🔊 SPEAKING (Filipino: $isFilipinoVoiceAvailable): ${text.take(50)}...")

        // Speak with parameters
        textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "filipino_woman")
    }

    // SIMPLIFIED TRANSLATION FUNCTION
    private fun translateTextToFilipino(englishText: String): String {
        var text = englishText

        // Basic translations for common terms
        val translations = mapOf(
            "Coccidiosis" to "Kok-sid-yo-sis",
            "Salmonella" to "Sal-mo-nel-ya",
            "Newcastle" to "New-cas-tel",
            "Normal" to "Normal o Malusog",
            "Pullorum" to "Pull-or-um",
            "Avian Influenza" to "Avian In-flu-en-za",
            "No Feces" to "Walang Dumi",
            "Disease" to "Sakit",
            "Healthy" to "Malusog",
            "Chicken" to "Manok",
            "Poultry" to "Manukan",
            "Treatment" to "Gamot",
            "Symptoms" to "Sintomas",
            "Risk" to "Panganib",
            "High" to "Mataas",
            "Medium" to "Katamtaman",
            "Low" to "Mababa"
        )

        translations.forEach { (en, fil) ->
            text = text.replace(en, fil, ignoreCase = true)
        }

        // Add Filipino greetings if not present
        if (!text.contains("po") && !text.contains("salamat")) {
            text = "Kamusta po! $text. Salamat po!"
        }

        return text
    }

    private fun addWomanSpeechPatterns(text: String): String {
        var result = text

        // Add soft pauses for woman-like speech
        result = result.replace(". ", ". \n")
            .replace("! ", "! \n")
            .replace("? ", "? \n")

        // Add woman expressions
        if (result.contains("sakit", ignoreCase = true) ||
            result.contains("Kok-sid", ignoreCase = true) ||
            result.contains("Sal-mo", ignoreCase = true) ||
            result.contains("New-cas", ignoreCase = true) ||
            result.contains("Pull-or", ignoreCase = true) ||
            result.contains("Avian", ignoreCase = true)) {
            result = "Ate, paalala lang po: $result"
        } else if (result.contains("malusog", ignoreCase = true) || result.contains("normal", ignoreCase = true)) {
            result = "Mabuti naman po! $result"
        }

        return result
    }

    // Enhanced test with clear Filipino woman voice
    private fun testTTSVoice() {
        Handler(mainLooper).postDelayed({
            val testText = if (isFilipinoVoiceAvailable) {
                """
                Kamusta po! Ako po si Ate Poultriya.
                Ang aking boses ay Filipino.
                Nandito po ako para tumulong sa inyong manukan.
                Salamat po!
            """.trimIndent()
            } else {
                """
                Hello! I am Poultriya assistant.
                My voice is set to Filipino woman style.
                I am here to help with your poultry.
                Thank you!
            """.trimIndent()
            }

            Log.d(TAG, "Testing TTS - Filipino voice available: $isFilipinoVoiceAvailable")
            speakText(testText, useTagalog = isFilipinoVoiceAvailable)

        }, 800)
    }

    private fun translateToFilipinoWoman(response: GeminiResponse): String {
        val builder = StringBuilder()

        // Woman-style introduction
        builder.append("Kamusta po! Narito po ang resulta. ")

        // Main prediction with woman tone
        builder.append("Ang hula po: ${translateLineWoman(response.healthStatus)}. ")

        // Risk level
        if (response.riskLevel.isNotBlank() && response.riskLevel != "N/A") {
            builder.append("Ang antas ng panganib po: ${translateLineWoman(response.riskLevel)}. ")
        }

        // Symptoms
        if (response.symptoms.isNotBlank() && response.symptoms != "N/A") {
            builder.append("Ang mga sintomas po: ${translateLineWoman(response.symptoms)}. ")
        }

        // Treatment plan with woman phrasing
        if (response.treatmentPlan.immediateAction.isNotEmpty()) {
            builder.append("Ang agad na gawin po: ")
            builder.append(response.treatmentPlan.immediateAction.joinToString(". ") {
                "• ${translateLineWoman(it)}"
            })
            builder.append(". ")
        }

        // Management
        if (response.treatmentPlan.shortTermManagement.isNotBlank() &&
            response.treatmentPlan.shortTermManagement != "N/A") {
            builder.append("Ang pamamahala po: ${translateLineWoman(response.treatmentPlan.shortTermManagement)}. ")
        }

        // Prevention
        if (response.treatmentPlan.preventionStrategies.isNotBlank() &&
            response.treatmentPlan.preventionStrategies != "N/A") {
            builder.append("Ang paraan ng pag-iwas po: ${translateLineWoman(response.treatmentPlan.preventionStrategies)}. ")
        }

        // Recovery monitoring
        if (response.treatmentPlan.recoveryMonitoring.isNotBlank() &&
            response.treatmentPlan.recoveryMonitoring != "N/A") {
            builder.append("Ang pagsubaybay po: ${translateLineWoman(response.treatmentPlan.recoveryMonitoring)}. ")
        }

        // Woman-style closing
        builder.append("Ingat po sa inyong manukan at magandang araw po.")

        return builder.toString()
    }

    private fun translateSectionWoman(title: String, content: String): String {
        val translatedContent = content.split("\n").joinToString("\n") { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("•") || trimmed.startsWith("-")) {
                "• ${translateLineWoman(trimmed.removePrefix("•").removePrefix("-").trim())}"
            } else {
                translateLineWoman(trimmed)
            }
        }

        return translatedContent
    }

    private fun translateLineWoman(english: String): String {
        var translated = english

        // Use the existing filipinoWomanTranslations map
        filipinoWomanTranslations.forEach { (en, tl) ->
            translated = translated.replace(en, tl, ignoreCase = true)
        }

        // Additional woman-specific improvements
        return translated
            .replace(Regex("\\bshould\\b", RegexOption.IGNORE_CASE), "dapat po")
            .replace(Regex("\\bmust\\b", RegexOption.IGNORE_CASE), "kailangan po")
            .replace(Regex("\\bneed to\\b", RegexOption.IGNORE_CASE), "kailangan pong")
            .replace(Regex("\\brecommended\\b", RegexOption.IGNORE_CASE), "inirerekomenda po")
            .replace(Regex("\\bimportant\\b", RegexOption.IGNORE_CASE), "mahalaga po")
            .replace(Regex("\\bnecessary\\b", RegexOption.IGNORE_CASE), "kailangan po")
            .replace(Regex("\\bimmediately\\b", RegexOption.IGNORE_CASE), "agad po")
            .replace(Regex("\\badvice\\b", RegexOption.IGNORE_CASE), "payo po")
            .replace(Regex("\\bcare\\b", RegexOption.IGNORE_CASE), "alaga po")
            .replace(Regex("\\bclean\\b", RegexOption.IGNORE_CASE), "malinis po")
            .replace(Regex("\\bwater\\b", RegexOption.IGNORE_CASE), "tubig po")
            .replace(Regex("\\bfood\\b", RegexOption.IGNORE_CASE), "pagkain po")
            .replace(Regex("\\bcheck\\b", RegexOption.IGNORE_CASE), "suriin po")
            .replace(Regex("\\bmonitor\\b", RegexOption.IGNORE_CASE), "subaybayan po")
    }

    // FILIPINO TRANSLATIONS MAP - UPDATED WITH NEW LABELS
    private val filipinoWomanTranslations = mapOf(
        // Diseases with woman pronunciation - UPDATED
        "COCCIDIOSIS" to "Kok-sid-yo-sis",
        "SALMONELLA" to "Sal-mo-nel-la",
        "NEWCASTLE DISEASE" to "Sakit na New-cas-tel",
        "NORMAL" to "Normal o Malusog",
        "PULLORUM DISEASE" to "Sakit na Pull-or-um",
        "AVIAN INFLUENZA" to "Avian In-flu-en-za",
        "NO FECES" to "Walang Dumi",
        "HEALTHY" to "Ma-lu-sog",

        // Titles with woman tone
        "Prediction" to "Hula",
        "Health Status" to "Kalagayan ng Kalusugan",
        "Risk Level" to "Antas ng Panganib",
        "Symptoms" to "Mga Sintomas",
        "Immediate Action" to "Agad na Gawin",
        "Short-Term Management" to "Pamamahala sa Maikling Panahon",
        "Prevention Strategies" to "Mga Paraan ng Pag-iwas",
        "Recovery Monitoring" to "Pagsubaybay sa Paggaling",
        "Disclaimer" to "Paalala",
        "Other Predictions" to "Iba pang Hula",

        // Descriptions - UPDATED
        "Coccidiosis detected" to "Mayroong Kok-sid-yo-sis",
        "Salmonella detected" to "Mayroong Sal-mo-nel-la",
        "Newcastle Disease detected" to "Mayroong Sakit na New-cas-tel",
        "Normal condition" to "Normal na kalagayan",
        "Pullorum Disease detected" to "Mayroong Sakit na Pull-or-um",
        "Avian Influenza detected" to "Mayroong Avian In-flu-en-za",
        "No feces detected" to "Walang duming nakita",
        "Poultry healthy" to "Malusog ang mga manok",
        "Unknown condition" to "Hindi kilalang sakit",

        // Risk Levels
        "High Risk" to "Mataas na Panganib",
        "Medium Risk" to "Katamtamang Panganib",
        "Low Risk" to "Mababang Panganib",

        // Actions with woman tone
        "Treatment" to "Paggamot",
        "Isolate" to "Ihiwalay",
        "Vaccinate" to "Bakunahan",
        "Sanitize" to "Linisin",
        "Consult" to "Kumonsulta",
        "Veterinarian" to "Beternaryo",

        // Additional woman phrases
        "Please" to "Pakiusap",
        "Important" to "Mahalaga",
        "Warning" to "Babala",
        "Advice" to "Payo",
        "Care" to "Alaga",
        "Clean" to "Malinis",
        "Water" to "Tubig",
        "Food" to "Pagkain",
        "Feces" to "Dumi",
        "Droppings" to "Mga dumi",
        "Normal" to "Normal"
    )

    // ============================================================================
    // REGION 3: MAIN COMPOSABLE FUNCTIONS (FIXED VERSION)
    // ============================================================================

    @Composable
    fun PoultriyaApp(
        currentThemeMode: ThemeMode,
        onThemeChange: (ThemeMode) -> Unit
    ) {
        // State Variables
        var selectedBitmap by remember { mutableStateOf<Bitmap?>(null) }
        var resultObj by remember { mutableStateOf<GeminiResponse?>(null) }
        var baseResultText by remember { mutableStateOf("Pumili ng larawan para suriin") }
        var isLoading by remember { mutableStateOf(false) }
        var isOfflineMode by remember { mutableStateOf(false) }
        var primaryLabel by remember { mutableStateOf("") }
        var primaryConfidence by remember { mutableStateOf(0f) }
        var alternatives by remember { mutableStateOf<List<Pair<String, Float>>>(emptyList()) }
        var showHistory by remember { mutableStateOf(false) }
        var showAboutDialog by remember { mutableStateOf(false) }
        var showCamera by remember { mutableStateOf(false) }
        val context = LocalContext.current
        val coroutineScope = rememberCoroutineScope()

        // Permissions and Image Pickers
        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { isGranted ->
            if (isGranted) showCamera = true
            else Toast.makeText(context, "Hindi pinayagan ang camera", Toast.LENGTH_SHORT).show()
        }

        val imagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            uri?.let {
                runCatching {
                    contentResolver.openInputStream(it)?.use { inputStream ->
                        selectedBitmap = BitmapFactory.decodeStream(inputStream)
                    }
                }.onFailure { e ->
                    Log.e(TAG, "Error loading image: ${e.message}", e)
                    Toast.makeText(this@MainActivity, "Hindi ma-load ang larawan", Toast.LENGTH_SHORT).show()
                }
            }
        }

        // Navigation Logic
        if (showHistory) {
            HistoryScreen(db = db, onBack = { showHistory = false })
            return
        }
        if (showAboutDialog) {
            AboutUsDialog(onDismiss = { showAboutDialog = false })
        }
        if (showCamera) {
            CameraPreviewScreen(
                tflite = tflite,
                onBack = { showCamera = false },
                onCapture = { bitmap, label, confidence, desc, alts ->
                    selectedBitmap = bitmap
                    primaryLabel = label
                    primaryConfidence = confidence
                    alternatives = alts
                    baseResultText = "$label (${confidence.toInt()}%)\n$desc"
                    showCamera = false
                },
                isOfflineMode = isOfflineMode
            )
            return
        }

        // Main UI Layout - FIXED: Removed parent verticalScroll
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // App Bar with Circular Icon
            AppBarSection(
                currentThemeMode = currentThemeMode,
                isOfflineMode = isOfflineMode,
                onThemeChange = onThemeChange,
                onOfflineModeChange = { isOfflineMode = it },
                onShowAbout = { showAboutDialog = true }
            )

            // Scrollable Content Area
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Main Content with proper padding
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    // Image Selection Area
                    ImageSelectionArea(selectedBitmap = selectedBitmap, isLoading = isLoading) {
                        imagePickerLauncher.launch("image/*")
                    }

                    // Action Buttons
                    ActionButtons(
                        isLoading = isLoading,
                        selectedBitmap = selectedBitmap,
                        context = context,
                        permissionLauncher = { permissionLauncher.launch(it) },
                        onCameraClick = { showCamera = true },
                        onAnalyzeClick = {
                            performImageAnalysis(
                                selectedBitmap = selectedBitmap!!,
                                isOfflineMode = isOfflineMode,
                                onLoading = { isLoading = it },
                                onResultUpdate = { label, confidence, desc, alts ->
                                    primaryLabel = label
                                    primaryConfidence = confidence
                                    alternatives = alts
                                    baseResultText = "$label (${confidence.toInt()}%)\n$desc"
                                },
                                onResultObjUpdate = { resultObj = it }
                            )
                        }
                    )

                    // Secondary Buttons
                    SecondaryButtons(
                        isLoading = isLoading,
                        selectedBitmap = selectedBitmap,
                        primaryLabel = primaryLabel,
                        resultObj = resultObj,
                        onSaveClick = {
                            if (selectedBitmap != null && primaryLabel.isNotEmpty()) {
                                val aiJsonToSave = resultObj?.let { Gson().toJson(it) } ?: ""
                                saveAnalysisToHistory(primaryLabel, primaryConfidence, aiJsonToSave, selectedBitmap, true)
                            } else {
                                Toast.makeText(this@MainActivity, "Walang analysis na mai-save", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onHistoryClick = { showHistory = true }
                    )

                    // Result Display - FIXED: Always show result section
                    if (isLoading) {
                        LoadingBox()
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Show title for results
                            if (resultObj != null || baseResultText != "Pumili ng larawan para suriin") {
                                Text(
                                    "ANALYSIS RESULTS",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    textAlign = TextAlign.Center
                                )
                            }

                            if (resultObj != null) {
                                // Add debug logging
                                LaunchedEffect(Unit) {
                                    Log.d(TAG, "Displaying Result Section")
                                    Log.d(TAG, "Primary Label: $primaryLabel")
                                    Log.d(TAG, "Health Status: ${resultObj!!.healthStatus}")
                                }

                                ResultSection(
                                    response = resultObj!!,
                                    primaryLabel = primaryLabel,
                                    primaryConfidence = primaryConfidence.toInt(),
                                    alternatives = alternatives.map { Pair(it.first, it.second.toInt()) }
                                )
                            } else {
                                DefaultResultBox(baseResultText)
                            }
                        }
                    }

                    // Add bottom padding
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }
    }

    @Composable
    fun AppBarSection(
        currentThemeMode: ThemeMode,
        isOfflineMode: Boolean,
        onThemeChange: (ThemeMode) -> Unit,
        onOfflineModeChange: (Boolean) -> Unit,
        onShowAbout: () -> Unit
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(0.dp, 0.dp, 24.dp, 24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Circular App Icon - MAKE IT CLICKABLE
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primary,
                                            MaterialTheme.colorScheme.secondary
                                        )
                                    ),
                                    CircleShape
                                )
                                .border(
                                    2.dp,
                                    MaterialTheme.colorScheme.onPrimaryContainer,
                                    CircleShape
                                )
                                .clip(CircleShape)
                                .padding(4.dp)
                                .clickable { onShowAbout() },  // Add clickable here
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.poultriya),
                                contentDescription = "Poultriya Icon - Tap for About",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                            )
                        }

                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "Poultriya",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                "Poultry Health Assistant",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }

                    SettingsMenu(
                        currentTheme = currentThemeMode,
                        isOfflineMode = isOfflineMode,
                        onThemeChange = onThemeChange,
                        onOfflineModeChange = { onOfflineModeChange(it) },
                        onShowAbout = { onShowAbout() }
                    )
                }

                // Status Indicator Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Voice Status
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                                    CircleShape
                                )
                        )
                        Text(
                            "🔊 Filipino Voice",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                            fontWeight = FontWeight.Medium
                        )
                    }

                    // Offline/Online Status
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(
                                    if (isOfflineMode) Color(0xFF4CAF50) else Color(0xFF2196F3),
                                    CircleShape
                                )
                        )
                        Text(
                            if (isOfflineMode) "Offline Mode" else "Online Mode",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }

    @Composable
    fun ResultSection(
        response: GeminiResponse,
        primaryLabel: String,
        primaryConfidence: Int,
        alternatives: List<Pair<String, Int>>
    ) {
        var showTagalog by remember { mutableStateOf(true) }

        // Add debug logging
        LaunchedEffect(response) {
            Log.d(TAG, "ResultSection called with response:")
            Log.d(TAG, "HealthStatus: ${response.healthStatus}")
            Log.d(TAG, "RiskLevel: ${response.riskLevel}")
            Log.d(TAG, "Symptoms: ${response.symptoms}")
            Log.d(TAG, "ImmediateAction count: ${response.treatmentPlan.immediateAction.size}")
            Log.d(TAG, "ShortTermManagement: ${response.treatmentPlan.shortTermManagement}")
            Log.d(TAG, "PreventionStrategies: ${response.treatmentPlan.preventionStrategies}")
            Log.d(TAG, "RecoveryMonitoring: ${response.treatmentPlan.recoveryMonitoring}")
        }

        // Format content - FIXED: Always show sections with fallback content
        val immediateActionText = response.treatmentPlan.immediateAction
            .filter { it.isNotBlank() && it != "N/A" }
            .joinToString("\n") { "• ${it.trim()}" }

        val shortTermManagementFormatted = formatAsBulletedList(
            if (response.treatmentPlan.shortTermManagement.isBlank() || response.treatmentPlan.shortTermManagement == "N/A")
                "No short-term management specified"
            else response.treatmentPlan.shortTermManagement
        )

        val preventionStrategiesFormatted = formatAsBulletedList(
            if (response.treatmentPlan.preventionStrategies.isBlank() || response.treatmentPlan.preventionStrategies == "N/A")
                "No prevention strategies specified"
            else response.treatmentPlan.preventionStrategies
        )

        val recoveryMonitoringFormatted = formatAsBulletedList(
            if (response.treatmentPlan.recoveryMonitoring.isBlank() || response.treatmentPlan.recoveryMonitoring == "N/A")
                "No recovery monitoring specified"
            else response.treatmentPlan.recoveryMonitoring
        )

        // Create sections - FIXED: Always include all sections
        val sections = listOf(
            "Prediction" to "$primaryLabel ($primaryConfidence%)",
            "Health Status" to (if (response.healthStatus.isBlank() || response.healthStatus == "N/A")
                "No health status available" else response.healthStatus),
            "Risk Level" to (if (response.riskLevel.isBlank() || response.riskLevel == "N/A")
                "Not specified" else response.riskLevel),
            "Symptoms" to (if (response.symptoms.isBlank() || response.symptoms == "N/A")
                "No symptoms listed" else response.symptoms),
            "Immediate Action" to (if (immediateActionText.isBlank())
                "• No immediate actions specified" else immediateActionText),
            "Short-Term Management" to shortTermManagementFormatted,
            "Prevention Strategies" to preventionStrategiesFormatted,
            "Recovery Monitoring" to recoveryMonitoringFormatted,
            "Disclaimer" to (if (response.disclaimer.isBlank())
                "Consult a veterinarian for accurate diagnosis and treatment." else response.disclaimer)
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Language Toggle Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.VolumeUp,
                                contentDescription = "Voice Assistant",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "Voice Assistant",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Hear results in Filipino/English",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Language Toggle Button
                    Button(
                        onClick = {
                            showTagalog = !showTagalog
                            val textToSpeak = if (showTagalog) {
                                translateToFilipinoWoman(response)
                            } else {
                                "$primaryLabel detected. ${response.healthStatus}"
                            }
                            speakText(textToSpeak, useTagalog = showTagalog)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (showTagalog)
                                MaterialTheme.colorScheme.primary
                            else
                                MaterialTheme.colorScheme.secondary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(40.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                if (showTagalog) Icons.Default.Translate else Icons.Default.Language,
                                contentDescription = "Language Toggle",
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                if (showTagalog) "ENGLISH" else "FILIPINO",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Display all sections - FIXED: Always show cards
            sections.forEach { (title, content) ->
                if (content.isNotBlank()) {
                    ResultCard(
                        title = if (showTagalog) filipinoWomanTranslations[title] ?: title else title,
                        isPrediction = title == "Prediction",
                        primaryLabel = primaryLabel,
                        primaryConfidence = primaryConfidence,
                        content = if (showTagalog) translateSectionWoman(title, content) else content,
                        showTagalog = showTagalog
                    )
                }
            }

            // Alternative Predictions - Always show if data exists
            if (alternatives.isNotEmpty() && alternatives.any { it.second > 0 }) {
                AlternativePredictionsCard(alternatives = alternatives, showTagalog = showTagalog)
            }
        }
    }

    @Composable
    fun ResultCard(
        title: String,
        isPrediction: Boolean,
        primaryLabel: String,
        primaryConfidence: Int,
        content: String,
        showTagalog: Boolean
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isPrediction)
                    MaterialTheme.colorScheme.primaryContainer
                else
                    MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            border = if (!isPrediction) BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)
            ) else null
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Title with icon
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(
                                if (isPrediction)
                                    MaterialTheme.colorScheme.primary
                                else
                                    MaterialTheme.colorScheme.secondary,
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = getIconForTitle(title),
                            contentDescription = title,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        title.uppercase(),
                        color = if (isPrediction)
                            MaterialTheme.colorScheme.onPrimaryContainer
                        else
                            MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                }

                if (isPrediction) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        // Disease name
                        Text(
                            if (showTagalog) translateLineWoman(primaryLabel) else primaryLabel,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 24.sp
                        )

                        // Confidence indicator
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LinearProgressIndicator(
                                progress = (primaryConfidence / 100f).coerceIn(0f, 1f),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(6.dp))
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "CONFIDENCE LEVEL",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "$primaryConfidence%",
                                    fontSize = 18.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                } else {
                    // Content for non-prediction cards
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Divider(
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
                            thickness = 1.dp
                        )
                        Text(
                            content,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        }
    }

    @Composable
    fun AlternativePredictionsCard(alternatives: List<Pair<String, Int>>, showTagalog: Boolean) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(
                                MaterialTheme.colorScheme.tertiary,
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Analytics,
                            contentDescription = "Alternative Predictions",
                            tint = MaterialTheme.colorScheme.onTertiary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        if (showTagalog) "IBA PANG HULA" else "ALTERNATIVE PREDICTIONS",
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                }

                // Alternative predictions list
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    alternatives.filter { it.second > 0 }.forEach { (label, confidence) ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (showTagalog) translateLineWoman(label) else label,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "$confidence%",
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            LinearProgressIndicator(
                                progress = (confidence / 100f).coerceIn(0f, 1f),
                                color = MaterialTheme.colorScheme.tertiary,
                                trackColor = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.2f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }
            }
        }
    }

    // Helper function to get appropriate icon
    private fun getIconForTitle(title: String): ImageVector {
        return when {
            title.contains("Prediction", ignoreCase = true) -> Icons.Default.Insights
            title.contains("Health", ignoreCase = true) -> Icons.Default.MedicalServices
            title.contains("Risk", ignoreCase = true) -> Icons.Default.Warning
            title.contains("Symptoms", ignoreCase = true) -> Icons.Default.MedicalInformation
            title.contains("Action", ignoreCase = true) -> Icons.Default.Emergency
            title.contains("Management", ignoreCase = true) -> Icons.Default.ManageAccounts
            title.contains("Prevention", ignoreCase = true) -> Icons.Default.Shield
            title.contains("Recovery", ignoreCase = true) -> Icons.Default.MonitorHeart
            title.contains("Disclaimer", ignoreCase = true) -> Icons.Default.Info
            else -> Icons.Default.Info
        }
    }

    @Composable
    fun ErrorScreen(error: String) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.errorContainer)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Error,
                contentDescription = "Error",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(64.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "Error Loading Application",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                error,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                textAlign = TextAlign.Center
            )
        }
    }


    // ============================================================================
// REGION 4: UI COMPONENTS
// ============================================================================



    @Composable
    fun SettingsMenu(
        currentTheme: ThemeMode,
        isOfflineMode: Boolean,
        onThemeChange: (ThemeMode) -> Unit,
        onOfflineModeChange: (Boolean) -> Unit,
        onShowAbout: () -> Unit
    ) {
        var expanded by remember { mutableStateOf(false) }

        Box {
            IconButton(
                onClick = { expanded = true },
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant,
                        CircleShape
                    )
            ) {
                Icon(
                    Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(MaterialTheme.colorScheme.surface)
            ) {
                // Theme Selection
                DropdownMenuItem(
                    text = { Text("Theme") },
                    onClick = { },
                    trailingIcon = {
                        Icon(
                            Icons.Default.Palette,
                            contentDescription = "Theme",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
                ThemeMode.values().forEach { theme ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                theme.label,
                                color = if (currentTheme == theme) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = {
                            onThemeChange(theme)
                            expanded = false
                        },
                        trailingIcon = {
                            if (currentTheme == theme) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    )
                }

                Divider()

                // Offline Mode
                DropdownMenuItem(
                    text = {
                        Text(
                            "Offline Mode",
                            color = if (isOfflineMode) Color(0xFF4CAF50)
                            else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    onClick = {
                        onOfflineModeChange(!isOfflineMode)
                        expanded = false
                    },
                    trailingIcon = {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .background(
                                    if (isOfflineMode) Color(0xFF4CAF50)
                                    else MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(4.dp)
                                )
                                .border(
                                    1.dp,
                                    if (isOfflineMode) Color(0xFF388E3C)
                                    else MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(4.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isOfflineMode) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = "Enabled",
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                )

                Divider()

                // About
                DropdownMenuItem(
                    text = { Text("About") },
                    onClick = {
                        onShowAbout()
                        expanded = false
                    },
                    trailingIcon = {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = "About",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
            }
        }
    }

    @Composable
    fun AboutUsDialog(onDismiss: () -> Unit) {
        val uriHandler = LocalUriHandler.current
        val scrollState = rememberScrollState()

        AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(
                                MaterialTheme.colorScheme.primary,
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.poultriya),
                            contentDescription = "Poultriya Icon",
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                        )
                    }
                    Text(
                        "About Poultriya",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 500.dp)
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Developer Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Person,
                                    contentDescription = "Developer",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    "Developer",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Francis Quintin Jr",
                                style = MaterialTheme.typography.bodyLarge,
                                fontSize = 18.sp
                            )
                            Text(
                                "Android & AI Developer",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // YouTube Card
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                try {
                                    uriHandler.openUri("https://www.youtube.com/@francisquintin5434")
                                } catch (e: Exception) {
                                    Log.e(TAG, "Failed to open YouTube", e)
                                }
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.PlayArrow,
                                    contentDescription = "YouTube",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    "YouTube Channel",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Watch tutorials and updates",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    textDecoration = TextDecoration.Underline
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 16.sp
                            )
                            Text(
                                "youtube.com/@francisquintin5434",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // GitHub Card
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                try {
                                    uriHandler.openUri("https://github.com/PUMPQUIN?tab=repositories")
                                } catch (e: Exception) {
                                    Log.e(TAG, "Failed to open GitHub", e)
                                }
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Code,
                                    contentDescription = "GitHub",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    "GitHub Repository",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "View source code",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    textDecoration = TextDecoration.Underline
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 16.sp
                            )
                            Text(
                                "github.com/PUMPQUIN",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Version & Info Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Info,
                                    contentDescription = "Version Info",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    "App Information",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Poultriya v1.0.0",
                                style = MaterialTheme.typography.bodyLarge,
                                fontSize = 18.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "• Open Source (MIT License)",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    "• AI-Powered Poultry Health Assistant",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    "• Filipino Voice Support",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    "• Offline & Online Modes",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "Disclaimer: For educational purposes. Consult a veterinarian for professional diagnosis.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("CLOSE")
                }
            },
            modifier = Modifier.fillMaxWidth(0.9f)
        )
    }

    @Composable
    fun HeaderSection(
        currentThemeMode: ThemeMode,
        isOfflineMode: Boolean,
        onThemeChange: (ThemeMode) -> Unit,
        onOfflineModeChange: (Boolean) -> Unit,
        onShowAbout: () -> Unit
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // App Title with Icon
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .background(
                                    MaterialTheme.colorScheme.primary,
                                    RoundedCornerShape(8.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "P",
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column {
                            Text(
                                "Poultriya",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "Poultry Health Assistant",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Status Indicators
                    Row(
                        modifier = Modifier.padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Voice Status
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(
                                        MaterialTheme.colorScheme.primary,
                                        CircleShape
                                    )
                            )
                            Text(
                                "Filipino Voice",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Offline Mode Status
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(
                                        if (isOfflineMode) Color(0xFF4CAF50) else Color(0xFF2196F3),
                                        CircleShape
                                    )
                            )
                            Text(
                                if (isOfflineMode) "Offline" else "Online",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                SettingsMenu(
                    currentTheme = currentThemeMode,
                    isOfflineMode = isOfflineMode,
                    onThemeChange = onThemeChange,
                    onOfflineModeChange = { onOfflineModeChange(it) },
                    onShowAbout = { onShowAbout() }
                )
            }
        }
    }

    @Composable
    fun ImageSelectionArea(selectedBitmap: Bitmap?, isLoading: Boolean, onClick: () -> Unit) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .clickable(enabled = !isLoading, onClick = onClick)
                .padding(horizontal = 4.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                if (selectedBitmap != null) {
                    Image(
                        bitmap = selectedBitmap.asImageBitmap(),
                        contentDescription = "Selected Image",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    // Overlay gradient for better visibility
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.1f)
                                    ),
                                    startY = 0f,
                                    endY = 100f
                                )
                            )
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .background(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = "Add Photo",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "Pumili ng Larawan",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "I-click upang mag-upload ng larawan\nng iyong manok para sa pagsusuri",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Floating action button for quick actions
                if (selectedBitmap != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentAlignment = Alignment.BottomEnd
                    ) {
                        FloatingActionButton(
                            onClick = onClick,
                            modifier = Modifier.size(48.dp),
                            containerColor = MaterialTheme.colorScheme.primary,
                            shape = CircleShape
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Change Image",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    fun ActionButtons(
        isLoading: Boolean,
        selectedBitmap: Bitmap?,
        context: Context,
        permissionLauncher: (String) -> Unit,
        onCameraClick: () -> Unit,
        onAnalyzeClick: () -> Unit
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Quick Actions",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Camera Button
                    Button(
                        onClick = {
                            when (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)) {
                                PackageManager.PERMISSION_GRANTED -> onCameraClick()
                                else -> permissionLauncher(Manifest.permission.CAMERA)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp),
                        enabled = !isLoading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        shape = RoundedCornerShape(14.dp),
                        elevation = ButtonDefaults.buttonElevation(
                            defaultElevation = 2.dp,
                            pressedElevation = 4.dp
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = "Camera",
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Camera",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    // Analyze Button
                    Button(
                        onClick = onAnalyzeClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp),
                        enabled = !isLoading && selectedBitmap != null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(14.dp),
                        elevation = ButtonDefaults.buttonElevation(
                            defaultElevation = 3.dp,
                            pressedElevation = 6.dp
                        )
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "Analyze",
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    "Suriin",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Quick Tip
                if (selectedBitmap == null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Tip",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            "Kumuha ng larawan gamit ang camera o mag-upload mula sa gallery",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    @Composable
    fun SecondaryButtons(
        isLoading: Boolean,
        selectedBitmap: Bitmap?,
        primaryLabel: String,
        resultObj: GeminiResponse?,
        onSaveClick: () -> Unit,
        onHistoryClick: () -> Unit
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Save Button
            OutlinedButton(
                onClick = onSaveClick,
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp),
                enabled = selectedBitmap != null && primaryLabel.isNotEmpty() && !isLoading,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.primary
                ),
                border = BorderStroke(
                    1.dp,
                    if (selectedBitmap != null && primaryLabel.isNotEmpty())
                        MaterialTheme.colorScheme.primary
                    else
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Save,
                        contentDescription = "Save",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "I-save",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // History Button
            OutlinedButton(
                onClick = onHistoryClick,
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp),
                enabled = !isLoading,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.secondary
                ),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)
                )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = "History",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Kasaysayan",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }

    @Composable
    fun LoadingBox() {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Animated loading indicator
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(48.dp)
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Sinusuri ang Larawan",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "Ginagamit ang AI upang suriin ang kalusugan ng manok...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                // Loading stages
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("Preprocessing", "AI Analysis", "Generating Results").forEachIndexed { index, stage ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .background(
                                    if (index == 0)
                                        MaterialTheme.colorScheme.primary
                                    else
                                        MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(2.dp)
                                )
                        )
                    }
                }
            }
        }
    }

    @Composable
    fun DefaultResultBox(text: String) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                RoundedCornerShape(10.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Insights,
                            contentDescription = "Results",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            "Results Preview",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "Pumili ng larawan upang makita ang resulta ng pagsusuri",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Divider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
                    thickness = 1.dp
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.1f),
                            RoundedCornerShape(12.dp)
                        )
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text.replace(Regex("[*_#>~]+"), ""),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }

    // ============================================================================
// REGION 5: DATA PROCESSING, CAMERA & UTILITY METHODS - UPDATED
// ============================================================================

    @Composable
    fun CameraPreviewScreen(
        tflite: Interpreter?,
        onBack: () -> Unit,
        onCapture: (Bitmap, String, Float, String, List<Pair<String, Float>>) -> Unit,
        isOfflineMode: Boolean
    ) {
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        val coroutineScope = rememberCoroutineScope()
        val scrollState = rememberScrollState()

        // State Variables
        var analysisResult by remember { mutableStateOf<Quadruple<String, Float, String, List<Pair<String, Float>>>?>(null) }
        var latestBitmap by remember { mutableStateOf<Bitmap?>(null) }
        var isLoading by remember { mutableStateOf(false) }
        var baseResultText by remember { mutableStateOf("Sinusuri...") }
        var resultObj by remember { mutableStateOf<GeminiResponse?>(null) }
        var isAnalyzing by remember { mutableStateOf(true) }
        var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
        var imageAnalyzer by remember { mutableStateOf<ImageAnalysis?>(null) }
        var camera by remember { mutableStateOf<androidx.camera.core.Camera?>(null) }

        // Camera Control States
        var zoomState by remember { mutableStateOf(1.0f) }
        var isFlashEnabled by remember { mutableStateOf(false) }
        var focusPoint by remember { mutableStateOf<android.graphics.PointF?>(null) }
        var showFocusIndicator by remember { mutableStateOf(false) }
        var currentLensFacing by remember { mutableStateOf(CameraSelector.LENS_FACING_BACK) }

        // Helper functions for touch gestures
        fun getFingerSpacing(event: MotionEvent): Float {
            val x = event.getX(0) - event.getX(1)
            val y = event.getY(0) - event.getY(1)
            return sqrt(x * x + y * y)
        }

        fun getMidpoint(event: MotionEvent): android.graphics.PointF {
            val x = (event.getX(0) + event.getX(1)) / 2
            val y = (event.getY(0) + event.getY(1)) / 2
            return android.graphics.PointF(x, y)
        }

        fun createMeteringPoint(point: android.graphics.PointF, previewView: PreviewView): MeteringPoint {
            return previewView.meteringPointFactory.createPoint(point.x, point.y)
        }

        // Define stopCameraAnalysis function first
        fun stopCameraAnalysis() {
            cameraProvider?.unbind(imageAnalyzer)
            camera = null
            isAnalyzing = false
            analysisResult = null
            latestBitmap = null
        }

        // Toggle flash function
        fun toggleFlash() {
            camera?.let { cam ->
                if (cam.cameraInfo.hasFlashUnit()) {
                    isFlashEnabled = !isFlashEnabled
                    cam.cameraControl.enableTorch(isFlashEnabled)
                }
            }
        }

        // Toggle camera function
        fun toggleCamera() {
            currentLensFacing = if (currentLensFacing == CameraSelector.LENS_FACING_BACK) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }
            stopCameraAnalysis()
            isAnalyzing = true
        }

        // Camera Setup with enhanced controls
        fun startCameraAnalysis(previewView: PreviewView) {
            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
            cameraProviderFuture.addListener({
                val provider = cameraProviderFuture.get()
                cameraProvider = provider
                val preview = Preview.Builder()
                    .setTargetRotation(previewView.display.rotation)
                    .build()
                    .also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }

                val analyzer = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setTargetRotation(previewView.display.rotation)
                    .build()
                    .also { analysis ->
                        analysis.setAnalyzer(Executors.newSingleThreadExecutor()) { imageProxy ->
                            if (isAnalyzing) {
                                val bitmap = imageProxy.toBitmap()
                                if (tflite != null) {
                                    try {
                                        val result = analyzeImage(bitmap)
                                        analysisResult = result
                                        latestBitmap = bitmap
                                    } catch (e: Exception) {
                                        Log.e(TAG, "Real-time analysis failed: ${e.message}", e)
                                    }
                                }
                            }
                            imageProxy.close()
                        }
                    }
                imageAnalyzer = analyzer

                // Camera selector with ability to switch
                val cameraSelector = CameraSelector.Builder()
                    .requireLensFacing(currentLensFacing)
                    .build()

                try {
                    provider.unbindAll()
                    camera = provider.bindToLifecycle(
                        lifecycleOwner,
                        cameraSelector,
                        preview,
                        analyzer
                    )

                    // Setup camera controls
                    camera?.let { cam ->
                        // Setup zoom observer
                        cam.cameraInfo.zoomState.observe(lifecycleOwner, Observer { zoomStateObj ->
                            zoomStateObj?.zoomRatio?.let { zoom ->
                                zoomState = zoom
                            }
                        })

                        // Setup flash
                        if (cam.cameraInfo.hasFlashUnit()) {
                            cam.cameraControl.enableTorch(isFlashEnabled)
                        }

                        // Setup touch listener for zoom and focus
                        previewView.setOnTouchListener { _, event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_POINTER_DOWN -> {
                                    if (event.pointerCount == 2) {
                                        // Multi-touch for zoom
                                        val distance = getFingerSpacing(event)
                                        val midpoint = getMidpoint(event)
                                        focusPoint = midpoint
                                        showFocusIndicator = true

                                        // Auto-hide focus indicator
                                        coroutineScope.launch {
                                            delay(1000)
                                            showFocusIndicator = false
                                        }
                                    }
                                }
                                MotionEvent.ACTION_MOVE -> {
                                    if (event.pointerCount == 2) {
                                        val newDist = getFingerSpacing(event)
                                        if (newDist > 10f) {
                                            val scale = newDist / getFingerSpacing(event)
                                            val newZoom = (zoomState * scale).coerceIn(
                                                1.0f,
                                                cam.cameraInfo.zoomState.value?.maxZoomRatio ?: 5.0f
                                            )
                                            cam.cameraControl.setZoomRatio(newZoom)
                                        }
                                    } else if (event.pointerCount == 1 && event.action == MotionEvent.ACTION_MOVE) {
                                        // Single touch move for focus
                                        focusPoint = android.graphics.PointF(event.x, event.y)
                                        showFocusIndicator = true

                                        coroutineScope.launch {
                                            delay(1000)
                                            showFocusIndicator = false
                                        }
                                    }
                                }
                                MotionEvent.ACTION_UP -> {
                                    // Single tap for focus
                                    if (event.pointerCount == 1) {
                                        focusPoint = android.graphics.PointF(event.x, event.y)
                                        showFocusIndicator = true

                                        // Perform focus
                                        val meteringPoint = createMeteringPoint(focusPoint!!, previewView)
                                        val focusAction = FocusMeteringAction.Builder(
                                            meteringPoint,
                                            FocusMeteringAction.FLAG_AF
                                        ).build()

                                        cam.cameraControl.startFocusAndMetering(focusAction)

                                        // Auto-hide indicator
                                        coroutineScope.launch {
                                            delay(1000)
                                            showFocusIndicator = false
                                        }
                                    }
                                }
                            }
                            true
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Camera binding failed: ${e.message}", e)
                }
            }, ContextCompat.getMainExecutor(context))
        }

        // UI Layout with Scrollable Content
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Camera Preview with Controls Overlay - FIXED HEIGHT
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(450.dp) // Fixed height for camera preview
                    .background(Color.Black, RoundedCornerShape(16.dp))
                    .padding(8.dp)
            ) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }
                    },
                    update = { previewView ->
                        if (isAnalyzing) startCameraAnalysis(previewView)
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Overlay for analysis result
                analysisResult?.let { result ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Text(
                            text = "${translateLineWoman(result.first)} (${result.second.toInt()}%)",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .background(
                                    Color.Black.copy(alpha = 0.7f),
                                    RoundedCornerShape(10.dp)
                                )
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Focus indicator
                if (showFocusIndicator && focusPoint != null) {
                    Box(
                        modifier = Modifier
                            .offset(
                                x = (focusPoint!!.x - 25).dp,
                                y = (focusPoint!!.y - 25).dp
                            )
                            .size(50.dp)
                            .border(
                                2.dp,
                                Color.Yellow.copy(alpha = 0.8f),
                                CircleShape
                            )
                            .background(Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(Color.Yellow, CircleShape)
                        )
                    }
                }

                // Camera Controls Overlay
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Top Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Back Button
                        IconButton(
                            onClick = {
                                stopCameraAnalysis()
                                onBack()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .background(
                                    Color.Black.copy(alpha = 0.5f),
                                    CircleShape
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        // Flash Control
                        if (camera?.cameraInfo?.hasFlashUnit() == true) {
                            IconButton(
                                onClick = { toggleFlash() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(
                                        Color.Black.copy(alpha = 0.5f),
                                        CircleShape
                                    )
                            ) {
                                Icon(
                                    imageVector = if (isFlashEnabled)
                                        Icons.Default.FlashOn
                                    else
                                        Icons.Default.FlashOff,
                                    contentDescription = "Flash",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }

                    // Bottom Controls
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Zoom Controls
                        Card(
                            modifier = Modifier
                                .fillMaxWidth(0.8f)
                                .height(56.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = Color.Black.copy(alpha = 0.5f)
                            ),
                            shape = RoundedCornerShape(28.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                // Zoom Out
                                IconButton(
                                    onClick = {
                                        camera?.let { cam ->
                                            val newZoom = (zoomState - 0.5f).coerceAtLeast(1.0f)
                                            cam.cameraControl.setZoomRatio(newZoom)
                                        }
                                    },
                                    enabled = zoomState > 1.0f,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Remove,
                                        contentDescription = "Zoom Out",
                                        tint = if (zoomState > 1.0f) Color.White else Color.Gray
                                    )
                                }

                                // Zoom Level Display
                                Text(
                                    text = "${zoomState.toInt()}x",
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                // Zoom In
                                IconButton(
                                    onClick = {
                                        camera?.let { cam ->
                                            val maxZoom = cam.cameraInfo.zoomState.value?.maxZoomRatio ?: 5.0f
                                            val newZoom = (zoomState + 0.5f).coerceAtMost(maxZoom)
                                            cam.cameraControl.setZoomRatio(newZoom)
                                        }
                                    },
                                    enabled = camera?.cameraInfo?.zoomState?.value?.maxZoomRatio?.let {
                                        zoomState < it
                                    } ?: false,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Zoom In",
                                        tint = if (camera?.cameraInfo?.zoomState?.value?.maxZoomRatio?.let {
                                                zoomState < it
                                            } == true) Color.White else Color.Gray
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Flip Camera Button
                            IconButton(
                                onClick = { toggleCamera() },
                                modifier = Modifier
                                    .size(56.dp)
                                    .background(
                                        Color.Black.copy(alpha = 0.5f),
                                        CircleShape
                                    )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Cameraswitch,
                                    contentDescription = "Flip Camera",
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }

                            // Capture Button
                            Box(
                                modifier = Modifier
                                    .size(80.dp)
                                    .clickable {
                                        analysisResult?.let { result ->
                                            latestBitmap?.let { bitmap ->
                                                isLoading = true
                                                stopCameraAnalysis()

                                                coroutineScope.launch {
                                                    processCameraCapture(
                                                        result = result,
                                                        bitmap = bitmap,
                                                        isOfflineMode = isOfflineMode,
                                                        onLoading = { isLoading = it },
                                                        onResultUpdate = { updatedResultObj ->
                                                            resultObj = updatedResultObj
                                                        },
                                                        onResultTextUpdate = { text ->
                                                            baseResultText = text
                                                        }
                                                    )
                                                }
                                            } ?: Toast.makeText(
                                                context,
                                                "Wala pang nakuha na larawan",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } ?: Toast.makeText(
                                            context,
                                            "Wala pang resulta ng analysis",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    .background(
                                        Color.White,
                                        CircleShape
                                    )
                                    .border(
                                        4.dp,
                                        Color.White.copy(alpha = 0.3f),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .background(
                                            Color.White,
                                            CircleShape
                                        )
                                        .border(
                                            2.dp,
                                            Color.Black.copy(alpha = 0.1f),
                                            CircleShape
                                        )
                                )
                            }

                            // Empty space for symmetry
                            Box(
                                modifier = Modifier.size(56.dp)
                            )
                        }
                    }
                }
            }

            // Action Buttons Row (Below Camera Preview)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Save Analysis Button
                OutlinedButton(
                    onClick = {
                        if (analysisResult != null && latestBitmap != null) {
                            val aiJsonToSave = resultObj?.let { Gson().toJson(it) } ?: ""
                            saveAnalysisToHistory(
                                label = analysisResult!!.first,
                                confidence = analysisResult!!.second,
                                aiJson = aiJsonToSave,
                                bitmap = latestBitmap,
                                showToast = true
                            )
                            isAnalyzing = true
                            analysisResult = null
                            latestBitmap = null
                            baseResultText = "Sinusuri..."
                            resultObj = null
                        } else {
                            Toast.makeText(context, "Walang analysis na mai-save", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    enabled = analysisResult != null && latestBitmap != null && !isLoading,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Default.Save,
                            contentDescription = "Save",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("I-save ang Analysis", fontSize = 14.sp)
                    }
                }

                // Retake Button
                OutlinedButton(
                    onClick = {
                        if (!isAnalyzing) {
                            // Restart analysis
                            isAnalyzing = true
                            analysisResult = null
                            latestBitmap = null
                            baseResultText = "Sinusuri..."
                            resultObj = null
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    enabled = !isLoading,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Retake",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Muling Kumuha", fontSize = 14.sp)
                    }
                }
            }

            // Capture Instructions
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Instructions",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            "Mga Tagubilin sa Pagkuha",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InstructionItem(
                            icon = Icons.Default.TouchApp,
                            title = "Tap-to-Focus",
                            description = "Tapikin ang screen sa gustong pagtuunan"
                        )
                        InstructionItem(
                            icon = Icons.Default.ZoomIn,
                            title = "Pinch-to-Zoom",
                            description = "Gamitin ang daliri para lumapit o lumayo"
                        )
                        InstructionItem(
                            icon = Icons.Default.FlashOn,
                            title = "Flash",
                            description = "I-on ang flash sa madilim na lugar"
                        )
                        InstructionItem(
                            icon = Icons.Default.Camera,
                            title = "Tamang Distansya",
                            description = "5-10 cm ang layo mula sa dumi"
                        )
                    }
                }
            }

            // Live Analysis Status
            if (analysisResult != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(
                                        MaterialTheme.colorScheme.primary,
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Visibility,
                                    contentDescription = "Live Analysis",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    "Live Analysis",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    "Real-time detection active",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                )
                            }
                        }

                        analysisResult?.let { result ->
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "${translateLineWoman(result.first)}",
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                LinearProgressIndicator(
                                    progress = (result.second / 100f).coerceIn(0f, 1f),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "Confidence",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                    )
                                    Text(
                                        "${result.second.toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Result Display Area - This will be scrollable
            if (isLoading) {
                LoadingBox()
            } else {
                if (resultObj != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            "ANALYSIS RESULTS",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )

                        ResultSection(
                            response = resultObj!!,
                            primaryLabel = analysisResult?.first ?: "",
                            primaryConfidence = analysisResult?.second?.toInt() ?: 0,
                            alternatives = analysisResult?.fourth?.map {
                                Pair(it.first, it.second.toInt())
                            } ?: emptyList()
                        )
                    }
                } else {
                    DefaultResultBox(baseResultText)
                }
            }

            // Add bottom padding for better scrolling
            Spacer(modifier = Modifier.height(20.dp))
        }

        DisposableEffect(Unit) {
            onDispose {
                cameraProvider?.unbindAll()
                camera = null
            }
        }
    }

    @Composable
    fun InstructionItem(
        icon: ImageVector,
        title: String,
        description: String
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    description,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
    }

// ============================================================================
// UTILITY METHODS - UPDATED
// ============================================================================

    private fun performImageAnalysis(
        selectedBitmap: Bitmap,
        isOfflineMode: Boolean,
        onLoading: (Boolean) -> Unit,
        onResultUpdate: (String, Float, String, List<Pair<String, Float>>) -> Unit,
        onResultObjUpdate: (GeminiResponse?) -> Unit
    ) {
        onLoading(true)
        onResultObjUpdate(null)

        CoroutineScope(Dispatchers.IO).launch {
            val (label, confidenceFloat, desc, alternativesFromModel) = try {
                analyzeImage(selectedBitmap)
            } catch (e: Exception) {
                Log.e(TAG, "TFLite Analysis failed", e)
                Quadruple("Error", 0f, "Analysis failed", emptyList())
            }

            onResultUpdate(label, confidenceFloat, desc, alternativesFromModel)
            val confidenceInt = confidenceFloat.toInt()
            val baseResult = "$label ($confidenceInt%)\n$desc"

            // Speak with FORCED FILIPINO WOMAN VOICE - UPDATED FOR NO FECES
            withContext(Dispatchers.Main) {
                val filipinoDesc = when (label) {
                    "NO FECES" -> "Walang duming nakita. Mangyaring kumuha muli ng larawan na may dumi para sa tamang pagsusuri."
                    else -> translateLineWoman(desc)
                }
                speakText(filipinoDesc, useTagalog = true)
            }

            if (isOfflineMode) {
                handleOfflineAnalysis(label, confidenceFloat, selectedBitmap, baseResult, onResultObjUpdate, onLoading)
            } else {
                handleOnlineAnalysis(label, confidenceInt, desc, selectedBitmap, baseResult, onResultObjUpdate, onLoading)
            }
        }
    }

    private suspend fun handleOfflineAnalysis(
        label: String,
        confidence: Float,
        bitmap: Bitmap,
        baseResult: String,
        onResultObjUpdate: (GeminiResponse?) -> Unit,
        onLoading: (Boolean) -> Unit
    ) {
        val jsonResponse = loadVeterinaryAdviceFromJson(this@MainActivity, label, confidence)
        withContext(Dispatchers.Main) {
            if (jsonResponse != null) {
                try {
                    val gson = GsonBuilder()
                        .registerTypeAdapter(TreatmentPlan::class.java, TreatmentPlanDeserializer())
                        .create()
                    onResultObjUpdate(gson.fromJson(jsonResponse, GeminiResponse::class.java))
                    saveAnalysisToHistory(label, confidence, jsonResponse, bitmap)
                } catch (e: Exception) {
                    Log.e(TAG, "Error parsing offline JSON: ${e.message}")
                    // Provide default response for NO FECES
                    if (label == "NO FECES") {
                        onResultObjUpdate(createNoFecesDefaultResponse())
                    }
                }
            } else {
                // Provide default response for NO FECES when no JSON data
                if (label == "NO FECES") {
                    onResultObjUpdate(createNoFecesDefaultResponse())
                }
            }
            onLoading(false)
        }
    }

    private fun handleOnlineAnalysis(
        label: String,
        confidence: Int,
        desc: String,
        bitmap: Bitmap,
        baseResult: String,
        onResultObjUpdate: (GeminiResponse?) -> Unit,
        onLoading: (Boolean) -> Unit
    ) {
        val apiKey = loadApiKey(this)
        if (apiKey.isNotEmpty() && label != "Error") {
            // UPDATED PROMPT FOR NO FECES
            val detailedPrompt = """
            The image classification result is: $label with confidence $confidence%.
            Provide poultry veterinary advice in structured JSON with BULLET POINTS for better readability.
            Format all lists with bullet points (•) for formality and easier understanding.
            
            IMPORTANT SPECIAL CASE FOR 'NO FECES':
            If the result is 'NO FECES', provide guidance about:
            1. Why feces are important for analysis
            2. How to properly collect a sample
            3. When to retake the photo
            4. Monitoring tips while waiting to retake
            Do NOT provide medical treatment advice for 'NO FECES' as no disease can be diagnosed.
            
            If the result is 'NORMAL', provide general good health advice.
            
            The entire output MUST be a valid JSON object matching this structure:
            {
              "HealthStatus": "Brief health status summary with bullet points if needed",
              "RiskLevel": "Risk assessment with bullet points if multiple factors",
              "Symptoms": "List of symptoms with bullet points",
              "TreatmentPlan": {
                "ImmediateAction": ["• First immediate action", "• Second immediate action", "• Third immediate action"],
                "ShortTermManagement": "Short-term management with bullet points: • First point\n• Second point\n• Third point",
                "PreventionStrategies": "Prevention strategies with bullet points: • First strategy\n• Second strategy\n• Third strategy",
                "RecoveryMonitoring": "Recovery monitoring with bullet points: • First indicator\n• Second indicator\n• Third indicator"
              },
              "Disclaimer": "Standard veterinary disclaimer"
            }
            
            IMPORTANT FORMATTING RULES:
            1. Use bullet points (.) for all lists
            2. Keep each bullet point concise
            3. Use proper veterinary terminology
            4. Make it user-friendly for poultry farmers
            5. Ensure all arrays use bullet points
            6. Separate bullet points with newlines (\n)
            7. Don't use e.g or other words like this
            8. Use pure english
        """.trimIndent()

            GeminiClient.sendPrompt(detailedPrompt, apiKey) { rawResponse ->
                CoroutineScope(Dispatchers.Main).launch {
                    if (rawResponse.isNullOrEmpty()) {
                        // Handle empty response - provide default for NO FECES
                        if (label == "NO FECES") {
                            onResultObjUpdate(createNoFecesDefaultResponse())
                        }
                        onLoading(false)
                    } else {
                        try {
                            val clean = rawResponse
                                .replace(Regex("```json"), "")
                                .replace(Regex("```"), "")
                                .replace(Regex("[*_#>~]+"), "")
                                .trim()
                            val jsonMatch = Regex("\\{[\\s\\S]*\\}").find(clean)?.value ?: clean
                            val gson = GsonBuilder()
                                .registerTypeAdapter(TreatmentPlan::class.java, TreatmentPlanDeserializer())
                                .create()
                            onResultObjUpdate(gson.fromJson(jsonMatch, GeminiResponse::class.java))
                            saveAnalysisToHistory(label, confidence.toFloat(), jsonMatch, bitmap)
                        } catch (e: Exception) {
                            Log.e(TAG, "Error parsing online response: ${e.message}")
                            // Provide default response for NO FECES on error
                            if (label == "NO FECES") {
                                onResultObjUpdate(createNoFecesDefaultResponse())
                            }
                        } finally {
                            onLoading(false)
                        }
                    }
                }
            }
        } else {
            // If no API key or error, provide default response for NO FECES
            if (label == "NO FECES") {
                onResultObjUpdate(createNoFecesDefaultResponse())
            }
            saveAnalysisToHistory(label, confidence.toFloat(), "", bitmap)
            CoroutineScope(Dispatchers.Main).launch {
                onLoading(false)
            }
        }
    }

    private suspend fun processCameraCapture(
        result: Quadruple<String, Float, String, List<Pair<String, Float>>>,
        bitmap: Bitmap,
        isOfflineMode: Boolean,
        onLoading: (Boolean) -> Unit,
        onResultUpdate: (GeminiResponse?) -> Unit,
        onResultTextUpdate: (String) -> Unit
    ) {
        withContext(Dispatchers.Main) {
            val filipinoDesc = when (result.first) {
                "NO FECES" -> "Walang duming nakita. Mangyaring kumuha muli ng larawan na may dumi para sa tamang pagsusuri."
                else -> translateLineWoman(result.third)
            }
            speakText(filipinoDesc, useTagalog = true)
        }

        val confidenceInt = result.second.toInt()
        val baseResult = "${result.first} ($confidenceInt%)\n${result.third}"

        if (isOfflineMode) {
            handleOfflineAnalysis(result.first, result.second, bitmap, baseResult, onResultUpdate, onLoading)
        } else {
            handleOnlineAnalysis(result.first, confidenceInt, result.third, bitmap, baseResult, onResultUpdate, onLoading)
        }
    }

// ============================================================================
// DATA PROCESSING METHODS - UPDATED FOR 7 CLASSES
// ============================================================================

    private fun analyzeImage(bitmap: Bitmap): Quadruple<String, Float, String, List<Pair<String, Float>>> {
        val inputSize = 224
        val resized = Bitmap.createScaledBitmap(bitmap, inputSize, inputSize, true)

        // Prepare input buffer
        val byteBuffer = ByteBuffer.allocateDirect(inputSize * inputSize * 3 * 4).apply {
            order(ByteOrder.nativeOrder())
        }
        byteBuffer.rewind()

        // Extract RGB values and normalize
        for (y in 0 until inputSize) {
            for (x in 0 until inputSize) {
                val pixel = resized.getPixel(x, y)
                byteBuffer.putFloat(((pixel shr 16) and 0xFF) / 255f)  // R
                byteBuffer.putFloat(((pixel shr 8) and 0xFF) / 255f)   // G
                byteBuffer.putFloat((pixel and 0xFF) / 255f)           // B
            }
        }

        // Run inference - UPDATED: Now expects 7 output classes
        val output = Array(1) { FloatArray(7) }  // Changed from 4 to 7
        tflite?.run(byteBuffer, output)

        // Process results - UPDATED: Use all 7 labels
        val sorted = output[0].mapIndexed { i, v -> LABELS[i] to v * 100f }.sortedByDescending { it.second }
        val top = sorted[0]
        val alternatives = sorted.drop(1).take(3)

        // Generate description - UPDATED for new labels with retake message for NO FECES
        val desc = when (top.first) {
            "COCCIDIOSIS" -> "Coccidiosis detected"
            "SALMONELLA" -> "Salmonella detected"
            "NEWCASTLE DISEASE" -> "Newcastle Disease detected"
            "NORMAL" -> "Normal condition"
            "PULLORUM DISEASE" -> "Pullorum Disease detected"
            "AVIAN INFLUENZA" -> "Avian Influenza detected"
            "NO FECES" -> "No feces detected. Please retake photo with visible feces for proper analysis."
            else -> "Unknown condition"
        }

        return Quadruple(top.first, top.second, desc, alternatives)
    }

    // NEW FUNCTION: Create default response for NO FECES
    private fun createNoFecesDefaultResponse(): GeminiResponse {
        return GeminiResponse(
            healthStatus = "No feces detected in the image. Retake required for proper analysis.",
            riskLevel = "Unable to assess - No sample available",
            symptoms = "• No feces visible in image\n• Cannot assess health without fecal sample",
            treatmentPlan = TreatmentPlan(
                immediateAction = listOf(
                    "• Retake photo with fresh feces sample",
                    "• Ensure proper lighting and focus",
                    "• Collect sample within 30 minutes of excretion"
                ),
                shortTermManagement = "Short-term management:\n• Monitor poultry behavior\n• Check for normal feeding and drinking\n• Observe next bowel movement",
                preventionStrategies = "Proper sample collection:\n• Use clean container\n• Avoid contamination with bedding\n• Take photo immediately after collection",
                recoveryMonitoring = "When to retake:\n• Wait for next natural excretion\n• Collect morning sample if possible\n• Ensure sample is representative"
            ),
            disclaimer = "No disease can be diagnosed without proper fecal sample. Please retake photo with visible feces for accurate analysis."
        )
    }

    private fun loadVeterinaryAdviceFromJson(context: Context, label: String, confidence: Float): String? {
        return try {
            context.assets.open("veterinary_advice.json").use { inputStream ->
                val jsonString = inputStream.bufferedReader().use { it.readText() }
                val gson = Gson()
                val jsonObject = gson.fromJson(jsonString, com.google.gson.JsonObject::class.java)
                val diseaseObject = jsonObject.getAsJsonObject(label.uppercase(Locale.getDefault()))
                if (diseaseObject == null) return null

                // Determine confidence range
                val confidenceRange = when {
                    confidence <= 20f -> "1-20"
                    confidence <= 40f -> "21-40"
                    confidence <= 60f -> "41-60"
                    confidence <= 80f -> "61-80"
                    else -> "81-100"
                }

                diseaseObject.getAsJsonObject(confidenceRange)?.toString()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error loading JSON: ${e.message}", e)
            null
        }
    }

// ============================================================================
// FILE & DATABASE METHODS
// ============================================================================

    private fun loadModelFile(context: Context, modelPath: String): MappedByteBuffer {
        context.assets.openFd(modelPath).use { fd ->
            FileInputStream(fd.fileDescriptor).use { input ->
                val channel = input.channel
                return channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
            }
        }
    }

    private fun loadApiKey(context: Context): String {
        return try {
            val props = Properties()
            context.assets.open("local.properties").use { props.load(it) }
            props.getProperty("GEMINI_API_KEY", "").trim()
        } catch (e: Exception) { "" }
    }

    private fun saveAnalysisToHistory(
        label: String,
        confidence: Float,
        aiJson: String,
        bitmap: Bitmap?,
        showToast: Boolean = false
    ) {
        if (bitmap == null) return

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val imageBase64 = bitmapToBase64(bitmap)
                val entity = AnalysisEntity(
                    imageBase64 = imageBase64,
                    prediction = label,
                    confidence = confidence,
                    timestamp = System.currentTimeMillis(),
                    aiJson = aiJson
                )
                db.analysisDao().insert(entity)

                if (showToast) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@MainActivity, "Na-save", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                if (showToast) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@MainActivity, "Hindi na-save", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun bitmapToBase64(bitmap: Bitmap): String {
        return try {
            val maxDimension = 1024
            val scaledBitmap: Bitmap = if (bitmap.width > maxDimension || bitmap.height > maxDimension) {
                val ratio = bitmap.width.toFloat() / bitmap.height.toFloat()
                val (newW, newH) = if (ratio > 1f) {
                    Pair(maxDimension, (maxDimension / ratio).toInt())
                } else {
                    Pair((maxDimension * ratio).toInt(), maxDimension)
                }
                Bitmap.createScaledBitmap(bitmap, newW, newH, true)
            } else bitmap

            val baos = ByteArrayOutputStream()
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 60, baos)
            val bytes = baos.toByteArray()

            if (scaledBitmap !== bitmap) scaledBitmap.recycle()
            Base64.encodeToString(bytes, Base64.DEFAULT)
        } catch (e: Exception) { "" }
    }

// ============================================================================
// HELPER METHODS
// ============================================================================

    private fun formatAsBulletedList(text: String): String {
        val cleaned = text.replace(Regex("[*_#>~]+"), "").trim()
        if (cleaned.isBlank()) return ""

        return cleaned.split(Regex("(?<=[.!?;])\\s+|\\n"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .joinToString("\n") { if (it.startsWith("•") || it.startsWith("-")) it else "• $it" }
    }

// ============================================================================
// DATA CLASSES AND ENUMS
// ============================================================================

    data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    data class TreatmentPlan(
        @SerializedName("ImmediateAction") var immediateAction: List<String> = emptyList(),
        @SerializedName("ShortTermManagement") var shortTermManagement: String = "",
        @SerializedName("PreventionStrategies") var preventionStrategies: String = "",
        @SerializedName("RecoveryMonitoring") var recoveryMonitoring: String = ""
    )

    data class GeminiResponse(
        @SerializedName("HealthStatus") var healthStatus: String = "N/A",
        @SerializedName("RiskLevel") var riskLevel: String = "N/A",
        @SerializedName("Symptoms") var symptoms: String = "N/A",
        @SerializedName("TreatmentPlan") var treatmentPlan: TreatmentPlan = TreatmentPlan(),
        @SerializedName("Disclaimer") var disclaimer: String = ""
    )

    class TreatmentPlanDeserializer : JsonDeserializer<TreatmentPlan> {
        override fun deserialize(json: JsonElement, typeOfT: Type, context: JsonDeserializationContext): TreatmentPlan {
            val jsonObject = json.asJsonObject
            val immediateAction = when (val action = jsonObject.get("ImmediateAction")) {
                is JsonArray -> action.map { it.asString }
                is JsonPrimitive -> if (action.isString) listOf(action.asString) else emptyList()
                else -> emptyList()
            }
            return TreatmentPlan(
                immediateAction = immediateAction,
                shortTermManagement = jsonObject.get("ShortTermManagement")?.asString ?: "",
                preventionStrategies = jsonObject.get("PreventionStrategies")?.asString ?: "",
                recoveryMonitoring = jsonObject.get("RecoveryMonitoring")?.asString ?: ""
            )
        }
    }

// ============================================================================
// EXTENSION FUNCTIONS
// ============================================================================

    private fun androidx.camera.core.ImageProxy.toBitmap(): Bitmap {
        val yBuffer = planes[0].buffer
        val uBuffer = planes[1].buffer
        val vBuffer = planes[2].buffer
        val ySize = yBuffer.remaining()
        val uSize = uBuffer.remaining()
        val vSize = vBuffer.remaining()
        val data = ByteArray(ySize + uSize + vSize)
        yBuffer.get(data, 0, ySize)
        uBuffer.get(data, ySize, uSize)
        vBuffer.get(data, ySize + uSize, vSize)
        val yuvImage = android.graphics.YuvImage(data, android.graphics.ImageFormat.NV21, width, height, null)
        val out = ByteArrayOutputStream()
        yuvImage.compressToJpeg(android.graphics.Rect(0, 0, width, height), 100, out)
        val imageBytes = out.toByteArray()
        return BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
    }
}