package com.sportstech.mvp

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Bundle
import android.os.SystemClock
import android.util.Size
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.google.common.util.concurrent.ListenableFuture
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.sportstech.mvp.databinding.ActivityMainBinding
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.max

class MainActivity : ComponentActivity() {
    private lateinit var ui: ActivityMainBinding
    private lateinit var store: SessionStore
    private lateinit var overlay: PoseOverlay
    private val executor = Executors.newSingleThreadExecutor()
    private var cameraProvider: ProcessCameraProvider? = null
    private var landmarker: PoseLandmarker? = null // sólo en executor
    private var failedToLoadModel = false
    private var isFront = false
    private var recordingUi = false

    // Variables de sesión sólo se modifican en executor, en orden serial.
    private var recording = false
    private var counter = SquatCounter()
    private var goal = 6
    private var side = "Auto"
    private var frames = 0
    private var visibleFrames = 0
    private var firstFrameMs = 0L
    private var lastFrameMs = 0L
    private var lastInferenceMs = 0L

    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) startCamera() else showStatus("Sin permiso para cámara. Concédelo en Ajustes > Aplicaciones.")
    }
    private val exportDocument = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@registerForActivityResult
        executor.execute {
            try {
                val csv = store.exportCsv()
                contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                    ?: error("No se pudo abrir el archivo de destino.")
                runOnUiThread { toast("CSV exportado. Incluye todos los participantes.") }
            } catch (e: Exception) { runOnUiThread { showStatus("Error exportando: ${e.message}") } }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ActivityMainBinding.inflate(layoutInflater)
        setContentView(ui.root)
        store = SessionStore(this)
        ui.cameraPreview.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        ui.cameraPreview.scaleType = PreviewView.ScaleType.FIT_CENTER
        overlay = PoseOverlay(this)
        ui.cameraContainer.addView(overlay, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        ui.sideSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("Auto", "Izquierdo", "Derecho"))
        ui.startButton.isEnabled = false
        ui.startButton.setOnClickListener { beginSession() }
        ui.stopButton.setOnClickListener { endSession() }
        ui.switchButton.setOnClickListener {
            if (recordingUi) { toast("Finaliza la sesión antes de cambiar cámara."); return@setOnClickListener }
            isFront = !isFront; startCamera()
        }
        ui.historyButton.setOnClickListener { showHistory() }
        ui.exportButton.setOnClickListener { exportDocument.launch("sportstech_sesiones.csv") }
        ui.stopButton.isEnabled = false
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else cameraPermission.launch(Manifest.permission.CAMERA)
    }

    private fun startCamera() {
        showStatus("Iniciando cámara...")
        val providerFuture: ListenableFuture<ProcessCameraProvider> = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                cameraProvider = provider
                val requested = if (isFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                val selector = if (provider.hasCamera(requested)) requested else {
                    isFront = !isFront
                    if (isFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                }
                if (!provider.hasCamera(selector)) throw IllegalStateException("No se encontró cámara disponible")
                val preview = Preview.Builder().setTargetAspectRatio(androidx.camera.core.AspectRatio.RATIO_4_3).build()
                preview.setSurfaceProvider(ui.cameraPreview.surfaceProvider)
                val analysis = ImageAnalysis.Builder()
                    .setTargetAspectRatio(androidx.camera.core.AspectRatio.RATIO_4_3)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                analysis.setAnalyzer(executor) { proxy -> analyzeFrame(proxy) }
                provider.unbindAll()
                provider.bindToLifecycle(this, selector, preview, analysis)
                ui.switchButton.text = if (isFront) "Cámara: frontal" else "Cámara: trasera"
                showStatus("Encuadra tu cuerpo completo de perfil.")
            } catch (e: Exception) { showStatus("Error de cámara: ${e.message}") }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun ensureModel(): Boolean {
        if (landmarker != null) return true
        if (failedToLoadModel) return false
        return try {
            val options = PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath("pose_landmarker_lite.task").build())
                .setRunningMode(RunningMode.VIDEO)
                .setNumPoses(1)
                .setMinPoseDetectionConfidence(0.5f)
                .setMinPosePresenceConfidence(0.5f)
                .setMinTrackingConfidence(0.5f)
                .build()
            landmarker = PoseLandmarker.createFromOptions(this, options)
            runOnUiThread { ui.startButton.isEnabled = !recordingUi; showStatus("Modelo listo. Ponte de perfil.") }
            true
        } catch (e: Exception) {
            failedToLoadModel = true
            runOnUiThread { showStatus("No se pudo cargar MediaPipe: ${e.message}") }
            false
        }
    }

    private fun analyzeFrame(proxy: ImageProxy) {
        try {
            if (!ensureModel()) return
            val now = SystemClock.elapsedRealtime()
            if (now - lastInferenceMs < 125L) return // 8 FPS aprox. para menor consumo
            lastInferenceMs = now
            val raw = Bitmap.createBitmap(proxy.width, proxy.height, Bitmap.Config.ARGB_8888)
            proxy.planes[0].buffer.rewind()
            raw.copyPixelsFromBuffer(proxy.planes[0].buffer)
            val matrix = Matrix().apply { postRotate(proxy.imageInfo.rotationDegrees.toFloat()) }
            val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (rotated !== raw) raw.recycle()
            try {
                val result = landmarker!!.detectForVideo(BitmapImageBuilder(rotated).build(), now)
                val points = result.landmarks().firstOrNull()?.map {
                    JointPoint(it.x().toDouble(), it.y().toDouble(), it.visibility().orElse(0f).toDouble())
                } ?: emptyList()
                val current = SquatMath.measure(points, side)
                val seconds = now / 1000.0
                var counted = false
                if (recording) {
                    frames++
                    if (firstFrameMs == 0L) firstFrameMs = now
                    lastFrameMs = now
                    if (current != null) visibleFrames++
                    counted = counter.update(current?.angleDeg, seconds)
                }
                val countedTotal = counter.count
                val hint = if (recording) counter.message else if (current == null) "Acércate al encuadre lateral." else "Pose detectada: listo para iniciar."
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    overlay.show(points, rotated.width, rotated.height, isFront)
                    ui.angleText.text = "Rodilla: ${current?.angleDeg?.let { fmt(it) } ?: "--"}° · Lado: ${current?.side ?: "--"}"
                    ui.repsText.text = "$countedTotal / $goal repeticiones"
                    ui.captureText.text = if (recording && frames > 0) "Captura válida: ${fmt(visibleFrames * 100.0 / frames)}%" else "Análisis local · sin grabación"
                    if (counted) ui.repsText.announceForAccessibility("$countedTotal repeticiones")
                    showStatus(hint)
                }
            } finally { rotated.recycle() }
        } catch (e: Exception) {
            runOnUiThread { if (!isDestroyed) showStatus("Fallo analizando fotograma: ${e.message}") }
        } finally { proxy.close() }
    }

    private fun beginSession() {
        val name = ui.userInput.text.toString().trim()
        val requestedGoal = ui.goalInput.text.toString().toIntOrNull()
        if (name.isEmpty() || requestedGoal == null || requestedGoal !in 1..500) {
            toast("Escribe un participante y una meta entre 1 y 500."); return
        }
        if (recordingUi) return
        val requestedSide = ui.sideSpinner.selectedItem.toString()
        recordingUi = true
        ui.startButton.isEnabled = false; ui.stopButton.isEnabled = true
        ui.switchButton.isEnabled = false; ui.userInput.isEnabled = false
        ui.goalInput.isEnabled = false; ui.sideSpinner.isEnabled = false
        executor.execute {
            counter = SquatCounter(); goal = requestedGoal; side = requestedSide
            frames = 0; visibleFrames = 0; firstFrameMs = 0L; lastFrameMs = 0L
            recording = true
            runOnUiThread { showStatus("Sesión iniciada para $name. Comienza de pie.") }
        }
    }

    private fun endSession() {
        if (!recordingUi) return
        recordingUi = false
        val username = ui.userInput.text.toString().trim()
        val manual = ui.manualInput.text.toString().trim().toIntOrNull()?.takeIf { it >= 0 }
        val reference = ui.referenceInput.text.toString().trim().toDoubleOrNull()?.takeIf { it in 0.0..180.0 }
        ui.stopButton.isEnabled = false; ui.switchButton.isEnabled = true
        ui.userInput.isEnabled = true; ui.goalInput.isEnabled = true; ui.sideSpinner.isEnabled = true
        executor.execute {
            recording = false
            val seconds = max(0.001, (lastFrameMs - firstFrameMs) / 1000.0)
            val fps = if (frames > 1 && firstFrameMs > 0) (frames - 1) / seconds else 0.0
            val s = SessionAnalysis.summarize(counter, goal, frames, visibleFrames, fps)
            try {
                val previous = store.latest(username)
                val a = SessionAnalysis.advise(s, previous)
                val id = store.save(username, s, a, manual, reference)
                runOnUiThread {
                    ui.startButton.isEnabled = landmarker != null
                    ui.captureText.text = "Captura válida: ${fmt(s.visibilityPct)}% · FPS: ${fmt(s.fps)}"
                    showStatus("Sesión #$id guardada localmente.")
                    showSummary(s, a, manual, reference)
                }
            } catch (e: Exception) { runOnUiThread { ui.startButton.isEnabled = true; showStatus("No se pudo guardar: ${e.message}") } }
        }
    }

    private fun showSummary(s: Summary, a: Advice, manual: Int?, reference: Double?) {
        val text = """Repeticiones: ${s.reps} / ${s.goal}
Amplitud angular media (2D): ${s.meanRom?.let { fmt(it) } ?: "--"}°
Ángulo mínimo medio de rodilla: ${s.meanMinKnee?.let { fmt(it) } ?: "--"}°
Consistencia de amplitud: ${s.consistency?.let { fmt(it) } ?: "--"}%
Fotogramas con pose válida: ${fmt(s.visibilityPct)}%
Fotogramas analizados/segundo: ${fmt(s.fps)}
Conteo manual: ${manual ?: "Sin referencia"}
Error absoluto de conteo: ${manual?.let { kotlin.math.abs(s.reps-it) } ?: "--"}
Referencia angular: ${reference?.let { fmt(it) } ?: "Sin referencia"}
Error angular absoluto: ${reference?.let { r -> s.meanMinKnee?.let { fmt(kotlin.math.abs(r - it)) } } ?: "--"}

${a.title}
${a.explanation}

Resultados experimentales orientativos, sin validez clínica.""".trimIndent()
        android.app.AlertDialog.Builder(this).setTitle("Resumen del entrenamiento").setMessage(text)
            .setPositiveButton("Cerrar", null).show()
    }

    private fun showHistory() {
        val name = ui.userInput.text.toString().trim()
        executor.execute {
            val items = store.history(if (name.isBlank()) null else name, 50)
            runOnUiThread {
                if (items.isEmpty()) { toast("No hay sesiones para ese participante."); return@runOnUiThread }
                val titles = items.map { "${it.createdAt.take(16)} · ${it.username} · ${it.summary.reps}/${it.summary.goal}" }.toTypedArray()
                android.app.AlertDialog.Builder(this).setTitle("Historial: ${if (name.isBlank()) "todos" else name}")
                    .setItems(titles) { _, which ->
                        val item = items[which]
                        showSummary(item.summary, item.advice, item.manualReps, item.referenceMinKnee)
                    }.setNegativeButton("Cerrar", null).show()
            }
        }
    }

    private fun showStatus(message: String) { ui.statusText.text = message }
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    private fun fmt(value: Double): String = String.format(Locale.US, "%.1f", value)

    override fun onDestroy() {
        cameraProvider?.unbindAll()
        executor.execute { landmarker?.close(); landmarker = null; store.close() }
        executor.shutdown()
        super.onDestroy()
    }
}
