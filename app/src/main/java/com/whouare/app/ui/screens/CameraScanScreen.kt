package com.whouare.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.whouare.app.R
import com.whouare.app.ml.FaceAnalysisResult
import com.whouare.app.ml.FaceAnalyzer
import com.whouare.app.ml.ObjectAnalysisResult
import com.whouare.app.ml.ObjectSearchClient
import com.whouare.app.ml.ObjectSearchResponse
import com.whouare.app.ml.ResultStabilizer
import com.whouare.app.ml.ScanMode
import com.whouare.app.ui.components.FaceOverlay
import com.whouare.app.ui.components.ResultCard
import com.whouare.app.ui.theme.AccentCyan
import com.whouare.app.ui.theme.AccentEmerald
import com.whouare.app.ui.theme.BgDark
import com.whouare.app.ui.theme.SurfaceDark
import com.whouare.app.ui.theme.TextPrimary
import com.whouare.app.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder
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

    var useFrontCamera by remember { mutableStateOf(false) }
    var isScanning by remember { mutableStateOf(false) }
    var analysisResult by remember { mutableStateOf(FaceAnalysisResult()) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var isSearching by remember { mutableStateOf(false) }
    var searchResponse by remember { mutableStateOf<ObjectSearchResponse?>(null) }

    val stabilizer = remember { ResultStabilizer() }
    val currentFrontCamera by rememberUpdatedState(useFrontCamera)
    val currentScanning by rememberUpdatedState(isScanning)

    val mainExecutor = remember { ContextCompat.getMainExecutor(context) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    val faceAnalyzer = remember {
        FaceAnalyzer(
            context = context,
            isFrontCameraProvider = { currentFrontCamera },
            isScanningProvider = { currentScanning },
            onResult = { rawResult ->
                mainExecutor.execute {
                    if (!currentScanning) return@execute
                    val updated = stabilizer.update(rawResult)
                    analysisResult = updated
                    // Jika informasi sudah terkunci/diperoleh, hentikan pemindaian otomatis sampai Start ditekan lagi
                    if (updated.isLocked) {
                        isScanning = false
                    }
                }
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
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
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    imageAnalysis
                )
            }
        }

        cameraProviderFuture.addListener(listener, mainExecutor)

        onDispose {
            runCatching {
                cameraProviderFuture.get().unbindAll()
            }
        }
    }

    // Fitur Search HANYA berlaku untuk objek bukan manusia (ScanMode.OBJECT yang sudah terkunci)
    val canSearchObject = analysisResult.mode == ScanMode.OBJECT &&
        analysisResult.isLocked &&
        analysisResult.objectResult != null &&
        analysisResult.objectResult?.primaryName != "Tidak Dikenali"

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
            color = if (analysisResult.isLocked) AccentEmerald else AccentCyan
        )

        // Header bar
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
                        text = stringResource(R.string.privacy_badge),
                        color = AccentEmerald,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            IconButton(
                onClick = {
                    useFrontCamera = !useFrontCamera
                },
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

        // Bottom result card + tombol Start & Search
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                        stabilizer.reset()
                        analysisResult = FaceAnalysisResult()
                        searchResponse = null
                        showSearchDialog = false
                        isScanning = true
                    },
                    enabled = !isScanning,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentCyan,
                        contentColor = BgDark,
                        disabledContainerColor = SurfaceDark.copy(alpha = 0.85f),
                        disabledContentColor = TextSecondary
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isScanning) "Memindai..." else "Start",
                        fontWeight = FontWeight.Bold
                    )
                }

                // Tombol Search hanya aktif untuk objek bukan manusia
                if (canSearchObject) {
                    Button(
                        onClick = {
                            val query = buildObjectSearchQuery(analysisResult.objectResult!!)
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
            }
        }
    }

    if (showSearchDialog) {
        val currentQuery = analysisResult.objectResult?.let(::buildObjectSearchQuery).orEmpty()
        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            containerColor = SurfaceDark,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = {
                Text(
                    text = searchResponse?.title ?: currentQuery.ifBlank { "Info Objek" },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                when {
                    isSearching -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                color = AccentCyan,
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp
                            )
                            Text("Mencari informasi detail untuk \"$currentQuery\"...")
                        }
                    }
                    searchResponse != null -> {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = searchResponse?.summary ?: searchResponse?.errorMessage.orEmpty(),
                                color = TextPrimary,
                                fontSize = 14.sp,
                                lineHeight = 20.sp
                            )
                            searchResponse?.sourceName?.let { src ->
                                Text(
                                    text = "Sumber: $src (hanya teks nama objek yang dikirim)",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                OutlinedButton(
                    onClick = {
                        val targetUrl = searchResponse?.pageUrl ?: run {
                            val encoded = URLEncoder.encode(currentQuery, "UTF-8")
                            "https://www.google.com/search?q=$encoded"
                        }
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInBrowser,
                        contentDescription = null,
                        tint = AccentCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Buka di Browser", color = AccentCyan)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSearchDialog = false }) {
                    Text("Tutup", color = TextSecondary)
                }
            }
        )
    }
}

private fun buildObjectSearchQuery(objectResult: ObjectAnalysisResult): String {
    return when {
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
