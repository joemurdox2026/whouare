package com.whouare.app.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.whouare.app.R
import com.whouare.app.ml.BarcodeProductClient
import com.whouare.app.ml.BarcodeProductInfo
import com.whouare.app.ml.FaceAnalysisResult
import com.whouare.app.ml.FaceAnalyzer
import com.whouare.app.ml.GeminiVisionClient
import com.whouare.app.ml.ObjectAnalysisResult
import com.whouare.app.ml.ObjectSearchClient
import com.whouare.app.ml.ObjectSearchResponse
import com.whouare.app.ml.QrisInfo
import com.whouare.app.ml.ResultStabilizer
import com.whouare.app.ml.ScanMode
import com.whouare.app.ui.components.FaceOverlay
import com.whouare.app.ui.components.ResultCard
import com.whouare.app.ui.theme.AccentCyan
import com.whouare.app.ui.theme.AccentEmerald
import com.whouare.app.ui.theme.BgDark
import com.whouare.app.ui.theme.DangerRed
import com.whouare.app.ui.theme.SurfaceDark
import com.whouare.app.ui.theme.SurfaceElevated
import com.whouare.app.ui.theme.TextPrimary
import com.whouare.app.ui.theme.TextSecondary
import com.whouare.app.ui.theme.WarningAmber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

private const val PREFS_NAME = "whouare_ai_settings"
private const val KEY_GEMINI_API_KEY = "gemini_api_key"
private const val KEY_GEMINI_MODEL = "gemini_model"

@Composable
fun CameraScanScreen() {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (hasCameraPermission) {
        ActiveCameraContent()
    } else {
        PermissionRequestView(
            onRequestPermission = {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            }
        )
    }
}

@Composable
private fun ActiveCameraContent() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }

    // Default kamera aktif: kamera belakang
    var useFrontCamera by remember { mutableStateOf(false) }
    var isTorchOn by remember { mutableStateOf(false) }
    var activeCamera by remember { mutableStateOf<Camera?>(null) }

    var geminiApiKey by remember { mutableStateOf(prefs.getString(KEY_GEMINI_API_KEY, "").orEmpty()) }
    var geminiModel by remember {
        mutableStateOf(
            prefs.getString(KEY_GEMINI_MODEL, GeminiVisionClient.DEFAULT_MODEL)
                .orEmpty()
                .ifBlank { GeminiVisionClient.DEFAULT_MODEL }
        )
    }
    var showSettingsDialog by remember { mutableStateOf(false) }

    var isScanning by remember { mutableStateOf(false) }
    var isAiAnalyzing by remember { mutableStateOf(false) }
    var analysisResult by remember { mutableStateOf(FaceAnalysisResult()) }
    var lastObjectJpeg by remember { mutableStateOf<ByteArray?>(null) }

    var showSearchDialog by remember { mutableStateOf(false) }
    var isSearching by remember { mutableStateOf(false) }
    var searchResponse by remember { mutableStateOf<ObjectSearchResponse?>(null) }

    val stabilizer = remember { ResultStabilizer() }
    val currentFrontCamera by rememberUpdatedState(useFrontCamera)
    val currentScanning by rememberUpdatedState(isScanning)
    val currentApiKey by rememberUpdatedState(geminiApiKey)
    val currentModel by rememberUpdatedState(geminiModel)

    val mainExecutor = remember { ContextCompat.getMainExecutor(context) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    fun runVisionAiForLockedObject(jpegBytes: ByteArray) {
        val key = currentApiKey.trim()
        if (key.isEmpty()) return
        isAiAnalyzing = true
        coroutineScope.launch {
            val aiResult = withContext(Dispatchers.IO) {
                GeminiVisionClient.analyzeObjectImage(
                    jpegBytes = jpegBytes,
                    apiKey = key,
                    model = currentModel
                )
            }
            isAiAnalyzing = false
            when (aiResult) {
                is GeminiVisionClient.VisionResult.Success -> {
                    analysisResult = analysisResult.copy(
                        mode = ScanMode.OBJECT,
                        objectResult = aiResult.objectResult,
                        isLocked = true,
                        stabilityProgress = 1f
                    )
                }
                is GeminiVisionClient.VisionResult.Error -> {
                    Toast.makeText(context, aiResult.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val faceAnalyzer = remember {
        FaceAnalyzer(
            context = context,
            isFrontCameraProvider = { currentFrontCamera },
            isScanningProvider = { currentScanning },
            onObjectFocusJpeg = { jpeg ->
                lastObjectJpeg = jpeg
            },
            onResult = { rawResult ->
                mainExecutor.execute {
                    if (!currentScanning) return@execute
                    val updated = stabilizer.update(rawResult)
                    analysisResult = updated

                    if (updated.isLocked) {
                        isScanning = false
                        // 1. Jika barcode produk (EAN/UPC/ISBN) -> otomatis lookup database gratis
                        if (updated.mode == ScanMode.BARCODE && updated.barcodeInfo != null) {
                            val code = updated.barcodeInfo.barcode
                            val fmt = updated.barcodeInfo.formatLabel
                            coroutineScope.launch {
                                val lookedUp = withContext(Dispatchers.IO) {
                                    BarcodeProductClient.lookup(code, fmt)
                                }
                                analysisResult = analysisResult.copy(
                                    mode = ScanMode.BARCODE,
                                    barcodeInfo = lookedUp,
                                    isLocked = true
                                )
                            }
                        }
                        // 2. Jika objek non-manusia & Gemini API Key tersedia -> analisis visual gaya Google Lens
                        else if (updated.mode == ScanMode.OBJECT && currentApiKey.isNotBlank()) {
                            lastObjectJpeg?.let(::runVisionAiForLockedObject)
                        }
                    }
                }
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            activeCamera?.cameraControl?.enableTorch(false)
            stabilizer.reset()
            lastObjectJpeg = null
            analysisResult = FaceAnalysisResult()
            faceAnalyzer.close()
            analysisExecutor.shutdown()
        }
    }

    DisposableEffect(lifecycleOwner, useFrontCamera) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            val imageAnalysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also {
                    it.setAnalyzer(analysisExecutor, faceAnalyzer)
                }

            val selector = if (useFrontCamera) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }

            runCatching {
                cameraProvider.unbindAll()
                val boundCamera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    imageAnalysis
                )
                activeCamera = boundCamera
                if (useFrontCamera) {
                    isTorchOn = false
                } else {
                    boundCamera.cameraControl.enableTorch(isTorchOn)
                }
            }
        }

        cameraProviderFuture.addListener(listener, mainExecutor)

        onDispose {
            runCatching {
                cameraProviderFuture.get().unbindAll()
            }
        }
    }

    val canSearchObject = analysisResult.mode == ScanMode.OBJECT &&
        analysisResult.isLocked &&
        analysisResult.objectResult != null &&
        analysisResult.objectResult?.primaryName != "Tidak Dikenali"

    val canCopyResult = analysisResult.isLocked && (
        analysisResult.mode == ScanMode.QRIS ||
            analysisResult.mode == ScanMode.BARCODE ||
            analysisResult.mode == ScanMode.OBJECT
        )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        FaceOverlay(
            boundingBox = if (analysisResult.faceDetected) analysisResult.boundingBox else null,
            isScanning = isScanning || isAiAnalyzing,
            isLocked = analysisResult.isLocked && !isAiAnalyzing,
            color = if (analysisResult.isLocked && !isAiAnalyzing) AccentEmerald else AccentCyan
        )

        // Header bar (Judul + Settings AI + Flash + Ganti Kamera)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = AccentEmerald,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (geminiApiKey.isNotBlank()) {
                            "AI Lens Aktif • Wajah Tetap Offline"
                        } else {
                            "Mode Dasar • Atur AI di ⚙️"
                        },
                        color = if (geminiApiKey.isNotBlank()) AccentEmerald else WarningAmber,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = { showSettingsDialog = true },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(SurfaceDark.copy(alpha = 0.78f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Pengaturan Vision AI",
                        tint = if (geminiApiKey.isNotBlank()) AccentEmerald else WarningAmber
                    )
                }

                if (!useFrontCamera) {
                    IconButton(
                        onClick = {
                            val next = !isTorchOn
                            isTorchOn = next
                            activeCamera?.cameraControl?.enableTorch(next)
                        },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (isTorchOn) WarningAmber.copy(alpha = 0.9f)
                                else SurfaceDark.copy(alpha = 0.78f)
                            )
                    ) {
                        Icon(
                            imageVector = if (isTorchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                            contentDescription = "Lampu Flash",
                            tint = if (isTorchOn) BgDark else TextPrimary
                        )
                    }
                }

                IconButton(
                    onClick = { useFrontCamera = !useFrontCamera },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(SurfaceDark.copy(alpha = 0.78f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cameraswitch,
                        contentDescription = "Ganti Kamera",
                        tint = TextPrimary
                    )
                }
            }
        }

        // Bottom result card + tombol Start/Stop, Search, dan Copy
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isAiAnalyzing) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SurfaceDark.copy(alpha = 0.92f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        color = AccentCyan,
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = "Menganalisis gambar dengan Vision AI (gaya Google Lens)...",
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            ResultCard(
                result = analysisResult,
                isScanning = isScanning
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        if (isScanning) {
                            isScanning = false
                        } else {
                            stabilizer.reset()
                            lastObjectJpeg = null
                            analysisResult = FaceAnalysisResult()
                            searchResponse = null
                            showSearchDialog = false
                            isAiAnalyzing = false
                            isScanning = true
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isScanning) DangerRed else AccentCyan,
                        contentColor = if (isScanning) TextPrimary else BgDark
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Icon(
                        imageVector = if (isScanning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isScanning) "Stop" else "Start",
                        fontWeight = FontWeight.Bold
                    )
                }

                if (canSearchObject) {
                    Button(
                        onClick = {
                            val obj = analysisResult.objectResult!!
                            val query = buildObjectSearchQuery(obj)
                            showSearchDialog = true
                            isSearching = true
                            searchResponse = null
                            coroutineScope.launch {
                                val response = withContext(Dispatchers.IO) {
                                    ObjectSearchClient.searchObject(query)
                                }
                                searchResponse = response
                                isSearching = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentEmerald,
                            contentColor = BgDark
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Search",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (canCopyResult) {
                    IconButton(
                        onClick = {
                            val textToCopy = when (analysisResult.mode) {
                                ScanMode.QRIS -> analysisResult.qrisInfo?.let(::formatQrisCopyText).orEmpty()
                                ScanMode.BARCODE -> analysisResult.barcodeInfo?.let(::formatBarcodeCopyText).orEmpty()
                                ScanMode.OBJECT -> analysisResult.objectResult?.let(::formatObjectCopyText).orEmpty()
                                else -> ""
                            }
                            if (textToCopy.isNotBlank()) {
                                copyToClipboard(context, "Hasil whouare", textToCopy)
                            }
                        },
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(SurfaceDark.copy(alpha = 0.9f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Salin Hasil",
                            tint = AccentCyan
                        )
                    }
                }
            }
        }
    }

    // Dialog pengaturan Gemini Vision AI (disimpan lokal di HP pengguna)
    if (showSettingsDialog) {
        var keyDraft by remember(showSettingsDialog) { mutableStateOf(geminiApiKey) }
        var modelDraft by remember(showSettingsDialog) { mutableStateOf(geminiModel) }

        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            containerColor = SurfaceDark,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = {
                Text("Pengaturan Vision AI", fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Masukkan Gemini API Key dari Google AI Studio agar pemindaian produk & benda non-manusia langsung mengenali gambar secara akurat seperti Google Lens.",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = keyDraft,
                        onValueChange = { keyDraft = it },
                        label = { Text("Gemini API Key") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = modelDraft,
                        onValueChange = { modelDraft = it },
                        label = { Text("Model Gemini") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Privasi: API Key disimpan lokal di HP ini. Foto wajah manusia TIDAK PERNAH dikirim ke cloud.",
                        fontSize = 11.sp,
                        color = AccentEmerald,
                        lineHeight = 15.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmedKey = keyDraft.trim()
                        val trimmedModel = modelDraft.trim().ifBlank { GeminiVisionClient.DEFAULT_MODEL }
                        geminiApiKey = trimmedKey
                        geminiModel = trimmedModel
                        prefs.edit()
                            .putString(KEY_GEMINI_API_KEY, trimmedKey)
                            .putString(KEY_GEMINI_MODEL, trimmedModel)
                            .apply()
                        showSettingsDialog = false
                        Toast.makeText(
                            context,
                            if (trimmedKey.isNotBlank()) "Vision AI diaktifkan" else "Vision AI dinonaktifkan",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentCyan, contentColor = BgDark)
                ) {
                    Text("Simpan", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSettingsDialog = false }) {
                    Text("Batal", color = TextSecondary)
                }
            }
        )
    }

    // Dialog detail Search tetap di dalam aplikasi (tanpa membuka browser)
    if (showSearchDialog) {
        val currentQuery = analysisResult.objectResult?.let(::buildObjectSearchQuery).orEmpty()
        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            containerColor = SurfaceDark,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = {
                Column {
                    Text(
                        text = searchResponse?.title ?: currentQuery.ifBlank { "Info Detail Produk" },
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    searchResponse?.description?.let { desc ->
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = desc,
                            color = AccentCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            },
            text = {
                when {
                    isSearching -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(
                                color = AccentCyan,
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp
                            )
                            Text("Mengambil informasi detail untuk \"$currentQuery\"...")
                        }
                    }
                    searchResponse != null -> {
                        val response = searchResponse!!
                        Column(
                            modifier = Modifier
                                .heightIn(max = 360.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = response.summary ?: response.errorMessage.orEmpty(),
                                color = TextPrimary,
                                fontSize = 14.sp,
                                lineHeight = 20.sp
                            )

                            response.sourceName?.let { src ->
                                Text(
                                    text = "Sumber: $src • Ditampilkan langsung di dalam app",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }

                            if (geminiApiKey.isBlank()) {
                                Text(
                                    text = "Tip: Buka ikon ⚙️ dan masukkan Gemini API Key agar hasil scan produk mengenali gambar langsung seperti Google Lens.",
                                    color = WarningAmber,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp
                                )
                            }

                            if (response.relatedTopics.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Topik Terkait:",
                                    color = AccentCyan,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                response.relatedTopics.forEach { topic ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(SurfaceElevated)
                                            .clickable {
                                                isSearching = true
                                                coroutineScope.launch {
                                                    val detail = withContext(Dispatchers.IO) {
                                                        ObjectSearchClient.fetchTopicDetail(topic)
                                                    }
                                                    searchResponse = detail.copy(
                                                        relatedTopics = response.relatedTopics.filterNot {
                                                            it.title == topic.title
                                                        }
                                                    )
                                                    isSearching = false
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = topic.title,
                                            color = TextPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (topic.snippet.isNotBlank()) {
                                            Text(
                                                text = topic.snippet,
                                                color = TextSecondary,
                                                fontSize = 11.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSearchDialog = false }) {
                    Text("Tutup", color = AccentCyan, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                val summary = searchResponse?.summary
                if (!summary.isNullOrBlank() && !isSearching) {
                    OutlinedButton(
                        onClick = {
                            copyToClipboard(
                                context,
                                searchResponse?.title ?: "Info Objek",
                                "${searchResponse?.title.orEmpty()}\n\n$summary"
                            )
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            tint = AccentEmerald,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Salin", color = AccentEmerald)
                    }
                }
            }
        )
    }
}

private fun buildObjectSearchQuery(objectResult: ObjectAnalysisResult): String {
    return when {
        !objectResult.productInfo?.suggestedSearchQuery.isNullOrBlank() ->
            objectResult.productInfo!!.suggestedSearchQuery!!
        !objectResult.bookInfo?.title.isNullOrBlank() -> {
            val parts = listOfNotNull(
                objectResult.bookInfo?.title,
                objectResult.bookInfo?.author
            )
            parts.joinToString(" ")
        }
        !objectResult.matchedBrandModel.isNullOrBlank() -> objectResult.matchedBrandModel
        else -> objectResult.primaryName
    }.trim()
}

private fun formatQrisCopyText(qris: QrisInfo): String {
    return buildString {
        appendLine("Klasifikasi: ${qris.safetyLevel.label}")
        qris.merchantName?.let { appendLine("Merchant: $it") }
        qris.merchantCity?.let { appendLine("Kota: $it") }
        qris.nmid?.let { appendLine("NMID: $it") }
        qris.qrType?.let { appendLine("Tipe: $it") }
        qris.amount?.let { appendLine("Nominal: ${qris.currency ?: "IDR"} $it") }
        append("Payload: ${qris.rawPayload}")
    }
}

private fun formatBarcodeCopyText(info: BarcodeProductInfo): String {
    return buildString {
        appendLine("Barcode (${info.formatLabel}): ${info.barcode}")
        info.productName?.let { appendLine("Produk: $it") }
        info.brand?.let { appendLine("Merek: $it") }
        info.quantity?.let { appendLine("Isi/Berat: $it") }
        info.manufacturer?.let { appendLine("Produsen/Asal: $it") }
        info.ingredients?.let { appendLine("Kandungan: $it") }
    }.trim()
}

private fun formatObjectCopyText(obj: ObjectAnalysisResult): String {
    return buildString {
        appendLine("Objek: ${obj.primaryName}")
        obj.productInfo?.let { p ->
            p.brand?.let { appendLine("Merek: $it") }
            p.volume?.let { appendLine("Volume: $it") }
            p.producer?.let { appendLine("Diproduksi: $it") }
            p.ingredients?.let { appendLine("Kandungan: $it") }
            p.bpomCode?.let { appendLine("BPOM: $it") }
            p.description?.let { appendLine("Deskripsi: $it") }
        }
        obj.bookInfo?.title?.let { appendLine("Judul: $it") }
        obj.bookInfo?.author?.let { appendLine("Penulis: $it") }
        obj.bookInfo?.publisher?.let { appendLine("Penerbit: $it") }
        obj.matchedBrandModel?.let { appendLine("Merek/Model: $it") }
        if (obj.detectedTextLines.isNotEmpty()) {
            appendLine("Teks OCR: ${obj.detectedTextLines.joinToString(" | ")}")
        }
    }.trim()
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "Disalin ke clipboard", Toast.LENGTH_SHORT).show()
}

@Composable
private fun PermissionRequestView(
    onRequestPermission: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.CameraAlt,
            contentDescription = null,
            tint = AccentCyan,
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.camera_permission_title),
            color = TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.camera_permission_desc),
            color = TextSecondary,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(28.dp))
        Button(
            onClick = onRequestPermission,
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentCyan,
                contentColor = BgDark
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.height(48.dp)
        ) {
            Text(
                text = stringResource(R.string.grant_permission),
                fontWeight = FontWeight.Bold
            )
        }
    }
}
