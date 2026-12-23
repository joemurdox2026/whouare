package com.whouare.app.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.whouare.app.R
import com.whouare.app.ml.BarcodeProductClient
import com.whouare.app.ml.BarcodeProductInfo
import com.whouare.app.ml.BuildingAnalysisResult
import com.whouare.app.ml.BuildingLookupClient
import com.whouare.app.ml.CaptureMode
import com.whouare.app.ml.CodeAnalysisResult
import com.whouare.app.ml.CodeAnalyzerClient
import com.whouare.app.ml.FaceAnalysisResult
import com.whouare.app.ml.FaceAnalyzer
import com.whouare.app.ml.GeminiVisionClient
import com.whouare.app.ml.LocationHelper
import com.whouare.app.ml.ObjectAnalysisResult
import com.whouare.app.ml.ObjectSearchClient
import com.whouare.app.ml.ObjectSearchResponse
import com.whouare.app.ml.ProductCapturePayload
import com.whouare.app.ml.QrisAiAnalysis
import com.whouare.app.ml.QrisInfo
import com.whouare.app.ml.QrisParser
import com.whouare.app.ml.QrisSafetyLevel
import com.whouare.app.ml.QrisSecurityAiClient
import com.whouare.app.ml.ResultStabilizer
import com.whouare.app.ml.ScanMode
import com.whouare.app.ml.SecureKeyStore
import com.whouare.app.ui.components.BuildingResultSheet
import com.whouare.app.ui.components.CodeResultSheet
import com.whouare.app.ui.components.FaceOverlay
import com.whouare.app.ui.components.LensChatMessage
import com.whouare.app.ui.components.LensResultSheet
import com.whouare.app.ui.components.ResultCard
import com.whouare.app.ui.theme.AccentCyan
import com.whouare.app.ui.theme.AccentEmerald
import com.whouare.app.ui.theme.BgDark
import com.whouare.app.ui.theme.DangerRed
import com.whouare.app.ui.theme.SurfaceDark
import com.whouare.app.ui.theme.TextPrimary
import com.whouare.app.ui.theme.TextSecondary
import com.whouare.app.ui.theme.WarningAmber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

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

    // Default: mode Produk (Google Lens) + kamera belakang
    var captureMode by remember { mutableStateOf(CaptureMode.PRODUCT) }
    var useFrontCamera by remember { mutableStateOf(false) }
    var isTorchOn by remember { mutableStateOf(false) }
    var activeCamera by remember { mutableStateOf<Camera?>(null) }

    var geminiApiKey by remember { mutableStateOf(SecureKeyStore.loadApiKey(context)) }
    var geminiModel by remember { mutableStateOf(SecureKeyStore.loadModel(context)) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    // State untuk mode QRIS & Wajah
    var isScanning by remember { mutableStateOf(false) }
    var analysisResult by remember { mutableStateOf(FaceAnalysisResult()) }

    // State untuk mode Produk, Kode (SQL/Code), & Gedung (GPS + OpenStreetMap + AI)
    var showLensSheet by remember { mutableStateOf(false) }
    var showCodeSheet by remember { mutableStateOf(false) }
    var showBuildingSheet by remember { mutableStateOf(false) }
    var isLensAnalyzing by remember { mutableStateOf(false) }
    var lensPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var lensJpegBytes by remember { mutableStateOf<ByteArray?>(null) }
    var lensObjectResult by remember { mutableStateOf<ObjectAnalysisResult?>(null) }
    var lensBarcodeInfo by remember { mutableStateOf<BarcodeProductInfo?>(null) }
    var lensWikiResponse by remember { mutableStateOf<ObjectSearchResponse?>(null) }
    var isLoadingWiki by remember { mutableStateOf(false) }
    var codeResult by remember { mutableStateOf<CodeAnalysisResult?>(null) }
    var codeError by remember { mutableStateOf<String?>(null) }
    var buildingResult by remember { mutableStateOf<BuildingAnalysisResult?>(null) }
    var lensChatMessages by remember { mutableStateOf<List<LensChatMessage>>(emptyList()) }
    var isAskingAi by remember { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        // Izin diproses; pengguna dapat langsung mengetuk tombol jepret Gedung
    }

    val stabilizer = remember { ResultStabilizer() }
    val currentCaptureMode by rememberUpdatedState(captureMode)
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

    fun clearLensSnapshot() {
        lensPreviewBitmap?.let { if (!it.isRecycled) it.recycle() }
        lensPreviewBitmap = null
        lensJpegBytes = null
        lensObjectResult = null
        lensBarcodeInfo = null
        lensWikiResponse = null
        codeResult = null
        codeError = null
        buildingResult = null
        isLoadingWiki = false
        lensChatMessages = emptyList()
        isAskingAi = false
        isLensAnalyzing = false
        showLensSheet = false
        showCodeSheet = false
        showBuildingSheet = false
    }

    fun loadWikiSummary(query: String) {
        if (query.isBlank()) return
        isLoadingWiki = true
        coroutineScope.launch {
            val res = withContext(Dispatchers.IO) {
                ObjectSearchClient.searchObject(query)
            }
            lensWikiResponse = res
            isLoadingWiki = false
        }
    }

    fun runDeepQrisSecurityCheck(initial: QrisInfo) {
        val shouldResolve = !initial.isQris && QrisParser.isShortenerUrl(initial.rawPayload)
        val key = currentApiKey.trim()
        if (!shouldResolve && key.isEmpty()) return

        if (key.isNotEmpty()) {
            analysisResult = analysisResult.copy(
                qrisInfo = initial.copy(
                    aiAnalysis = QrisAiAnalysis(
                        level = initial.safetyLevel,
                        score = initial.riskScore,
                        summary = "",
                        isLoading = true
                    )
                )
            )
        }

        coroutineScope.launch {
            var enriched = initial

            // 1. Jika short URL, buka tujuan aslinya via HTTP HEAD tanpa mengikuti redirect / download body
            if (shouldResolve) {
                val resolved = withContext(Dispatchers.IO) {
                    QrisSecurityAiClient.resolveShortUrl(initial.rawPayload)
                }
                if (!resolved.isNullOrBlank()) {
                    val destCheck = QrisParser.parse(resolved)
                    val combinedScore = maxOf(initial.riskScore, destCheck.riskScore)
                    val combinedLevel = when {
                        combinedScore >= 60 -> QrisSafetyLevel.DANGEROUS
                        combinedScore >= 25 -> QrisSafetyLevel.CAUTION
                        else -> initial.safetyLevel
                    }
                    val combinedReasons = (initial.safetyReasons + destCheck.safetyReasons).distinct()
                    enriched = initial.copy(
                        safetyLevel = combinedLevel,
                        riskScore = combinedScore,
                        safetyReasons = combinedReasons,
                        recommendations = if (destCheck.riskScore > initial.riskScore) {
                            destCheck.recommendations
                        } else initial.recommendations,
                        resolvedUrl = resolved
                    )
                    analysisResult = analysisResult.copy(
                        qrisInfo = enriched.copy(
                            aiAnalysis = if (key.isNotEmpty()) {
                                QrisAiAnalysis(
                                    level = enriched.safetyLevel,
                                    score = enriched.riskScore,
                                    summary = "",
                                    isLoading = true
                                )
                            } else null
                        )
                    )
                }
            }

            // 2. Audit keamanan AI untuk payload teks QR/QRIS (tidak pernah mengirim foto)
            if (key.isNotEmpty()) {
                val aiResult = withContext(Dispatchers.IO) {
                    QrisSecurityAiClient.analyzeQrSecurity(enriched, key, currentModel)
                }
                val finalAi = aiResult.getOrNull()
                val finalLevel = if (finalAi != null && finalAi.level == QrisSafetyLevel.DANGEROUS) {
                    QrisSafetyLevel.DANGEROUS
                } else {
                    enriched.safetyLevel
                }
                val finalScore = if (finalAi != null) {
                    maxOf(enriched.riskScore, finalAi.score)
                } else {
                    enriched.riskScore
                }
                analysisResult = analysisResult.copy(
                    qrisInfo = enriched.copy(
                        safetyLevel = finalLevel,
                        riskScore = finalScore,
                        aiAnalysis = finalAi
                    )
                )
            }
        }
    }

    fun processProductCapture(payload: ProductCapturePayload) {
        // Cabang khusus untuk mode Gedung / Landmark (GPS + OpenStreetMap + Vision AI)
        if (currentCaptureMode == CaptureMode.BUILDING) {
            lensPreviewBitmap?.let { if (!it.isRecycled) it.recycle() }
            lensPreviewBitmap = payload.previewBitmap
            lensJpegBytes = payload.jpegBytes
            buildingResult = null
            lensChatMessages = emptyList()
            showBuildingSheet = true
            isLensAnalyzing = true

            val loc = LocationHelper.getBestLastKnownLocation(context)
            coroutineScope.launch {
                val result = withContext(Dispatchers.IO) {
                    BuildingLookupClient.analyzeBuilding(
                        jpegBytes = payload.jpegBytes,
                        latitude = loc?.latitude,
                        longitude = loc?.longitude,
                        apiKey = currentApiKey,
                        model = currentModel
                    )
                }
                buildingResult = result
                isLensAnalyzing = false
            }
            return
        }

        // Cabang khusus untuk mode Kode / SQL Debugger
        if (currentCaptureMode == CaptureMode.CODE) {
            lensPreviewBitmap?.let { if (!it.isRecycled) it.recycle() }
            lensPreviewBitmap = payload.previewBitmap
            lensJpegBytes = payload.jpegBytes
            codeResult = null
            codeError = null
            lensChatMessages = emptyList()
            showCodeSheet = true
            isLensAnalyzing = true

            coroutineScope.launch {
                val key = currentApiKey.trim()
                val jpeg = payload.jpegBytes
                if (key.isNotEmpty() && jpeg != null) {
                    val aiRes = withContext(Dispatchers.IO) {
                        CodeAnalyzerClient.analyzeCodeImage(jpeg, key, currentModel)
                    }
                    aiRes.fold(
                        onSuccess = { codeResult = it },
                        onFailure = {
                            codeError = it.message
                            codeResult = CodeAnalyzerClient.buildOfflineFallback(
                                payload.offlineFallback?.detectedTextLines.orEmpty()
                            )
                        }
                    )
                } else {
                    codeResult = CodeAnalyzerClient.buildOfflineFallback(
                        payload.offlineFallback?.detectedTextLines.orEmpty()
                    )
                }
                isLensAnalyzing = false
            }
            return
        }

        // Jika QRIS terdeteksi saat di mode Produk, langsung alihkan ke tampilan QRIS offline
        if (payload.detectedQrPayload != null) {
            payload.previewBitmap?.let { if (!it.isRecycled) it.recycle() }
            val qrisInfo = QrisParser.parse(payload.detectedQrPayload)
            captureMode = CaptureMode.QRIS
            analysisResult = FaceAnalysisResult(
                mode = ScanMode.QRIS,
                qrisInfo = qrisInfo,
                isLocked = true,
                stabilityProgress = 1f
            )
            isScanning = false
            isLensAnalyzing = false
            runDeepQrisSecurityCheck(qrisInfo)
            return
        }

        lensPreviewBitmap?.let { if (!it.isRecycled) it.recycle() }
        lensPreviewBitmap = payload.previewBitmap
        lensJpegBytes = payload.jpegBytes
        lensObjectResult = null
        lensBarcodeInfo = null
        lensWikiResponse = null
        lensChatMessages = emptyList()
        showLensSheet = true
        isLensAnalyzing = true

        coroutineScope.launch {
            // 1. Jika ada barcode produk (EAN/UPC/ISBN), lookup Open Food Facts / Open Library (gratis!)
            if (payload.detectedBarcode != null) {
                val info = withContext(Dispatchers.IO) {
                    BarcodeProductClient.lookup(
                        payload.detectedBarcode,
                        payload.detectedBarcodeFormat ?: "Barcode"
                    )
                }
                lensBarcodeInfo = info
                if (!info.productName.isNullOrBlank()) {
                    isLensAnalyzing = false
                    return@launch
                }
            }

            // 2. Google Lens Vision AI jika Gemini API Key sudah diatur
            val key = currentApiKey.trim()
            val jpeg = payload.jpegBytes
            if (key.isNotEmpty() && jpeg != null) {
                when (
                    val aiResult = withContext(Dispatchers.IO) {
                        GeminiVisionClient.analyzeObjectImage(jpeg, key, currentModel)
                    }
                ) {
                    is GeminiVisionClient.VisionResult.Success -> {
                        lensObjectResult = aiResult.objectResult
                        isLensAnalyzing = false
                        return@launch
                    }
                    is GeminiVisionClient.VisionResult.Error -> {
                        Toast.makeText(context, aiResult.message, Toast.LENGTH_LONG).show()
                    }
                }
            }

            // 3. Fallback offline ML Kit + OCR + auto-lookup Wikipedia in-app
            val fallback = payload.offlineFallback
            lensObjectResult = fallback
            isLensAnalyzing = false
            fallback?.let {
                val query = buildObjectSearchQuery(it)
                if (query.isNotBlank() && query != "Tidak Dikenali") {
                    loadWikiSummary(query)
                }
            }
        }
    }

    val faceAnalyzer = remember {
        FaceAnalyzer(
            context = context,
            captureModeProvider = { currentCaptureMode },
            isFrontCameraProvider = { currentFrontCamera },
            isScanningProvider = { currentScanning },
            onProductCaptured = { payload ->
                mainExecutor.execute {
                    processProductCapture(payload)
                }
            },
            onResult = { rawResult ->
                mainExecutor.execute {
                    if (!currentScanning) return@execute
                    val updated = stabilizer.update(rawResult)
                    analysisResult = updated
                    if (updated.isLocked) {
                        isScanning = false
                        if (updated.mode == ScanMode.QRIS && updated.qrisInfo != null) {
                            runDeepQrisSecurityCheck(updated.qrisInfo)
                        }
                    }
                }
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            activeCamera?.cameraControl?.enableTorch(false)
            clearLensSnapshot()
            stabilizer.reset()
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
            boundingBox = if (captureMode == CaptureMode.FACE && analysisResult.faceDetected) {
                analysisResult.boundingBox
            } else null,
            captureMode = captureMode,
            isScanning = isScanning || isLensAnalyzing,
            isLocked = (captureMode != CaptureMode.PRODUCT && captureMode != CaptureMode.CODE && captureMode != CaptureMode.BUILDING && analysisResult.isLocked) ||
                ((showLensSheet || showCodeSheet || showBuildingSheet) && !isLensAnalyzing),
            color = if (analysisResult.isLocked) AccentEmerald else AccentCyan
        )

        // Top Bar (hanya judul whouare bersih tanpa subtitle yang bertumpuk + ikon aksi)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.app_name),
                color = TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )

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

        // Bottom Area: BuildingResultSheet / CodeResultSheet / LensResultSheet ATAU Kontrol Kamera & Kartu QRIS/Wajah
        if (showBuildingSheet) {
            BuildingResultSheet(
                snapshotBitmap = lensPreviewBitmap,
                isAnalyzing = isLensAnalyzing,
                buildingResult = buildingResult,
                hasApiKey = geminiApiKey.isNotBlank(),
                chatMessages = lensChatMessages,
                isAskingAi = isAskingAi,
                onCopy = {
                    val b = buildingResult ?: return@BuildingResultSheet
                    val text = buildString {
                        appendLine("Gedung: ${b.buildingName}")
                        b.buildingType?.let { appendLine("Jenis: $it") }
                        b.address?.let { appendLine("Alamat: $it") }
                        if (b.latitude != null && b.longitude != null) {
                            appendLine("Koordinat: ${b.latitude}, ${b.longitude}")
                        }
                        b.description?.let { appendLine("Deskripsi: $it") }
                    }.trim()
                    copyToClipboard(context, "Lokasi Gedung", text)
                },
                onAskQuestion = { question ->
                    val jpeg = lensJpegBytes
                    val key = currentApiKey.trim()
                    if (jpeg == null || key.isEmpty()) return@BuildingResultSheet
                    isAskingAi = true
                    coroutineScope.launch {
                        val res = withContext(Dispatchers.IO) {
                            GeminiVisionClient.askFollowUpAboutImage(jpeg, question, key, currentModel)
                        }
                        val msg = res.fold(
                            onSuccess = { LensChatMessage(question, it, isError = false) },
                            onFailure = { LensChatMessage(question, "Gagal: ${it.message}", isError = true) }
                        )
                        lensChatMessages = lensChatMessages + msg
                        isAskingAi = false
                    }
                },
                onDismiss = { clearLensSnapshot() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
            )
        } else if (showCodeSheet) {
            CodeResultSheet(
                snapshotBitmap = lensPreviewBitmap,
                isAnalyzing = isLensAnalyzing,
                codeResult = codeResult,
                errorMessage = codeError,
                hasApiKey = geminiApiKey.isNotBlank(),
                chatMessages = lensChatMessages,
                isAskingAi = isAskingAi,
                onCopyText = { text ->
                    copyToClipboard(context, "Kode whouare", text)
                },
                onAskQuestion = { question ->
                    val jpeg = lensJpegBytes
                    val key = currentApiKey.trim()
                    if (jpeg == null || key.isEmpty()) return@CodeResultSheet
                    isAskingAi = true
                    coroutineScope.launch {
                        val res = withContext(Dispatchers.IO) {
                            GeminiVisionClient.askFollowUpAboutImage(jpeg, question, key, currentModel)
                        }
                        val msg = res.fold(
                            onSuccess = { LensChatMessage(question, it, isError = false) },
                            onFailure = { LensChatMessage(question, "Gagal: ${it.message}", isError = true) }
                        )
                        lensChatMessages = lensChatMessages + msg
                        isAskingAi = false
                    }
                },
                onDismiss = { clearLensSnapshot() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
            )
        } else if (showLensSheet) {
            LensResultSheet(
                snapshotBitmap = lensPreviewBitmap,
                isAnalyzing = isLensAnalyzing,
                objectResult = lensObjectResult,
                barcodeInfo = lensBarcodeInfo,
                wikiResponse = lensWikiResponse,
                isLoadingWiki = isLoadingWiki,
                hasApiKey = geminiApiKey.isNotBlank(),
                chatMessages = lensChatMessages,
                isAskingAi = isAskingAi,
                onCopy = {
                    val text = buildString {
                        lensBarcodeInfo?.let { appendLine(formatBarcodeCopyText(it)) }
                        lensObjectResult?.let { appendLine(formatObjectCopyText(it)) }
                    }.trim()
                    if (text.isNotBlank()) copyToClipboard(context, "Hasil whouare", text)
                },
                onSearchMore = {
                    val query = when {
                        !lensBarcodeInfo?.productName.isNullOrBlank() ->
                            listOfNotNull(lensBarcodeInfo?.brand, lensBarcodeInfo?.productName).joinToString(" ")
                        lensObjectResult != null -> buildObjectSearchQuery(lensObjectResult!!)
                        else -> ""
                    }
                    loadWikiSummary(query)
                },
                onTopicClick = { topic ->
                    isLoadingWiki = true
                    val remaining = lensWikiResponse?.relatedTopics?.filterNot { it.title == topic.title }.orEmpty()
                    coroutineScope.launch {
                        val detail = withContext(Dispatchers.IO) {
                            ObjectSearchClient.fetchTopicDetail(topic)
                        }
                        lensWikiResponse = detail.copy(relatedTopics = remaining)
                        isLoadingWiki = false
                    }
                },
                onAskQuestion = { question ->
                    val jpeg = lensJpegBytes
                    val key = currentApiKey.trim()
                    if (jpeg == null || key.isEmpty()) return@LensResultSheet
                    isAskingAi = true
                    coroutineScope.launch {
                        val res = withContext(Dispatchers.IO) {
                            GeminiVisionClient.askFollowUpAboutImage(jpeg, question, key, currentModel)
                        }
                        val msg = res.fold(
                            onSuccess = { LensChatMessage(question, it, isError = false) },
                            onFailure = { LensChatMessage(question, "Gagal: ${it.message}", isError = true) }
                        )
                        lensChatMessages = lensChatMessages + msg
                        isAskingAi = false
                    }
                },
                onOpenSettings = { showSettingsDialog = true },
                onDismiss = { clearLensSnapshot() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Tampilkan ResultCard hanya untuk mode QRIS / Wajah
                if (captureMode == CaptureMode.QRIS || captureMode == CaptureMode.FACE) {
                    ResultCard(
                        result = analysisResult,
                        isScanning = isScanning
                    )
                }

                // Selector Mode ala Google Lens (scrollable): Produk | QRIS | Wajah | Kode | Gedung
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(SurfaceDark.copy(alpha = 0.85f))
                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(50))
                        .horizontalScroll(rememberScrollState())
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    CaptureMode.entries.forEach { mode ->
                        val selected = mode == captureMode
                        val icon = when (mode) {
                            CaptureMode.PRODUCT -> Icons.Rounded.Search
                            CaptureMode.QRIS -> Icons.Rounded.QrCodeScanner
                            CaptureMode.FACE -> Icons.Rounded.Face
                            CaptureMode.CODE -> Icons.Rounded.Code
                            CaptureMode.BUILDING -> Icons.Rounded.Apartment
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) AccentCyan else Color.Transparent)
                                .clickable {
                                    captureMode = mode
                                    isScanning = false
                                    stabilizer.reset()
                                    analysisResult = FaceAnalysisResult()
                                    clearLensSnapshot()
                                    if (mode == CaptureMode.BUILDING && !LocationHelper.hasLocationPermission(context)) {
                                        locationPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    }
                                }
                                .padding(horizontal = 11.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = mode.label,
                                tint = if (selected) BgDark else TextPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = mode.label,
                                color = if (selected) BgDark else TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                // Tombol utama: Shutter bundar (Produk / Kode / Gedung) atau Start/Stop (QRIS / Wajah)
                val isShutterMode = captureMode == CaptureMode.PRODUCT ||
                    captureMode == CaptureMode.CODE ||
                    captureMode == CaptureMode.BUILDING

                if (isShutterMode) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(74.dp)
                            .clip(CircleShape)
                            .border(4.dp, Color.White, CircleShape)
                            .padding(6.dp)
                            .clip(CircleShape)
                            .background(if (isLensAnalyzing) AccentEmerald else AccentCyan)
                            .clickable(enabled = !isLensAnalyzing) {
                                isLensAnalyzing = true
                                faceAnalyzer.requestProductCapture()
                            }
                    ) {
                        if (isLensAnalyzing) {
                            CircularProgressIndicator(
                                color = BgDark,
                                modifier = Modifier.size(26.dp),
                                strokeWidth = 3.dp
                            )
                        } else {
                            Icon(
                                imageVector = when (captureMode) {
                                    CaptureMode.CODE -> Icons.Rounded.Code
                                    CaptureMode.BUILDING -> Icons.Rounded.Apartment
                                    else -> Icons.Rounded.Search
                                },
                                contentDescription = when (captureMode) {
                                    CaptureMode.CODE -> "Jepret & Analisis Kode"
                                    CaptureMode.BUILDING -> "Jepret & Identifikasi Gedung"
                                    else -> "Jepret & Cari Produk"
                                },
                                tint = BgDark,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                } else {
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
                                    analysisResult = FaceAnalysisResult()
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

                        if (analysisResult.isLocked && analysisResult.mode == ScanMode.QRIS) {
                            IconButton(
                                onClick = {
                                    analysisResult.qrisInfo?.let {
                                        copyToClipboard(context, "Hasil QRIS", formatQrisCopyText(it))
                                    }
                                },
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(SurfaceDark.copy(alpha = 0.9f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Salin Hasil QRIS",
                                    tint = AccentCyan
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialog pengaturan Gemini Vision AI (terenkripsi Android Keystore AES-256-GCM)
    if (showSettingsDialog) {
        var keyDraft by remember(showSettingsDialog) { mutableStateOf(geminiApiKey) }
        var modelDraft by remember(showSettingsDialog) { mutableStateOf(geminiModel) }

        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            containerColor = SurfaceDark,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = {
                Text("Pengaturan Vision AI (Google Lens)", fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Masukkan Gemini API Key dari Google AI Studio agar mode Produk bisa mengenali benda secara akurat dan menjawab pertanyaan lanjutan seperti Google Lens.",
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
                        text = "Privasi: API Key dienkripsi dengan Android Keystore (AES-256-GCM) di HP ini. Foto wajah manusia TIDAK PERNAH dikirim ke cloud.",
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
                        SecureKeyStore.saveApiKey(context, trimmedKey)
                        SecureKeyStore.saveModel(context, trimmedModel)
                        showSettingsDialog = false
                        Toast.makeText(
                            context,
                            if (trimmedKey.isNotBlank()) "Vision AI diaktifkan (key terenkripsi)" else "Vision AI dinonaktifkan",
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
