package com.sportstech.mvp

import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sqrt

/** Algoritmo reproducible y sin dependencias de Android. No supone medición clínica. */
data class JointPoint(val x: Double, val y: Double, val visibility: Double = 1.0)
data class Repetition(val romDeg: Double, val minKneeDeg: Double, val durationS: Double)
data class Measurement(val angleDeg: Double, val side: String)
data class Summary(
    val goal: Int, val reps: Int, val meanRom: Double?, val meanMinKnee: Double?,
    val consistency: Double?, val visibilityPct: Double, val fps: Double,
    val repetitions: List<Repetition>
)
data class Advice(val title: String, val explanation: String)

object SquatMath {
    fun angle(a: JointPoint, b: JointPoint, c: JointPoint): Double? {
        val ux = a.x - b.x; val uy = a.y - b.y
        val vx = c.x - b.x; val vy = c.y - b.y
        val lu = hypot(ux, uy); val lv = hypot(vx, vy)
        if (min(lu, lv) < 1e-8) return null
        val dot = ((ux * vx + uy * vy) / (lu * lv)).coerceIn(-1.0, 1.0)
        return Math.toDegrees(acos(dot))
    }

    /** Auto escoge el lado con visibilidad mínima mayor. Landmark MediaPipe 33 puntos. */
    fun measure(points: List<JointPoint>, preferred: String = "Auto"): Measurement? {
        if (points.size < 29) return null
        val left = intArrayOf(11, 23, 25, 27)
        val right = intArrayOf(12, 24, 26, 28)
        fun quality(a: IntArray) = a.minOf { points[it].visibility }
        val (indices, side) = when (preferred) {
            "Izquierdo" -> left to "Izquierdo"
            "Derecho" -> right to "Derecho"
            else -> if (quality(left) >= quality(right)) left to "Izquierdo" else right to "Derecho"
        }
        if (quality(indices) < 0.55) return null
        val selected = indices.map { points[it] }
        if (selected.any { it.x !in -0.04..1.04 || it.y !in -0.04..1.04 }) return null
        return angle(selected[1], selected[2], selected[3])?.let { Measurement(it, side) }
    }

    fun rounded(x: Double, decimals: Int = 1): Double {
        val factor = 10.0.pow(decimals)
        return round(x * factor) / factor
    }
}

class SquatCounter(val topAngle: Double = 155.0, val bottomAngle: Double = 110.0) {
    init { require(bottomAngle <= topAngle - 20) }
    private enum class State { WAIT_TOP, TOP, BOTTOM }
    private var state = State.WAIT_TOP
    private var smoothed: Double? = null
    private var peak: Double? = null
    private var lowest: Double? = null
    private var startTime: Double? = null
    private var lastSeen: Double? = null
    private var topStreak = 0
    private var bottomStreak = 0
    val repetitions = mutableListOf<Repetition>()
    val count: Int get() = repetitions.size
    var message: String = "Colócate de perfil y muestra el cuerpo completo."
        private set

    private fun resetWaiting() {
        state = State.WAIT_TOP; smoothed = null; peak = null; lowest = null
        startTime = null; topStreak = 0; bottomStreak = 0
    }

    /** Devuelve true si se completó una nueva repetición. timestamp en segundos monotónicos. */
    fun update(angle: Double?, timestamp: Double): Boolean {
        if (angle == null || angle !in 0.0..180.0 || !angle.isFinite()) {
            if (lastSeen != null && timestamp - lastSeen!! > 1.0) resetWaiting()
            message = "Sin pose confiable: muestra cadera, rodilla y tobillo."
            return false
        }
        if (lastSeen != null && timestamp - lastSeen!! > 1.0) resetWaiting()
        lastSeen = timestamp
        val x = if (smoothed == null) angle else 0.45 * angle + 0.55 * smoothed!!
        smoothed = x
        when (state) {
            State.WAIT_TOP -> {
                topStreak = if (x >= topAngle) topStreak + 1 else 0
                message = "Extiende para iniciar, sin forzar."
                if (topStreak >= 2) {
                    state = State.TOP; peak = x; startTime = null
                    message = "Preparado: flexiona en un rango cómodo."
                }
            }
            State.TOP -> {
                peak = max(peak ?: x, x)
                if (startTime == null && x < topAngle - 10) startTime = timestamp
                bottomStreak = if (x <= bottomAngle) bottomStreak + 1 else 0
                message = "Bajando: no fuerces la profundidad."
                if (bottomStreak >= 2) {
                    state = State.BOTTOM; lowest = x; topStreak = 0
                    if (startTime == null) startTime = timestamp
                    message = "Umbral inferior alcanzado; vuelve a subir."
                }
            }
            State.BOTTOM -> {
                lowest = min(lowest ?: x, x)
                topStreak = if (x >= topAngle) topStreak + 1 else 0
                message = "Subiendo: termina el retorno a posición de pie."
                if (topStreak >= 2) {
                    val rom = max(0.0, max(peak ?: x, x) - (lowest ?: x))
                    val duration = timestamp - (startTime ?: timestamp)
                    val valid = rom >= topAngle - bottomAngle - 8 && duration in 0.35..15.0
                    if (valid) repetitions += Repetition(
                        SquatMath.rounded(rom), SquatMath.rounded(lowest ?: x),
                        SquatMath.rounded(duration, 2)
                    )
                    state = State.TOP; peak = x; lowest = null; startTime = null
                    bottomStreak = 0; topStreak = 0
                    message = if (valid) "Repetición $count registrada." else "Movimiento no contado (rango o duración)."
                    return valid
                }
            }
        }
        return false
    }
}

object SessionAnalysis {
    fun summarize(counter: SquatCounter, goal: Int, frames: Int, validFrames: Int, fps: Double): Summary {
        val reps = counter.repetitions.toList()
        val roms = reps.map { it.romDeg }
        val meanRom = roms.takeIf { it.isNotEmpty() }?.average()
        val consistency = if (roms.size >= 2 && meanRom != null && meanRom > 0) {
            val variance = roms.sumOf { (it - meanRom) * (it - meanRom) } / roms.size
            SquatMath.rounded(max(0.0, 100.0 * (1.0 - sqrt(variance) / meanRom)))
        } else null
        return Summary(
            goal, reps.size, meanRom?.let { SquatMath.rounded(it) },
            reps.takeIf { it.isNotEmpty() }?.map { it.minKneeDeg }?.average()?.let { SquatMath.rounded(it) },
            consistency, if (frames > 0) SquatMath.rounded(validFrames * 100.0 / frames) else 0.0,
            SquatMath.rounded(fps), reps
        )
    }

    /** Reglas idénticas al MVP de PC: NO son recomendaciones clínicas. */
    fun advise(s: Summary, previous: Summary?): Advice {
        if (s.reps < 2 || s.visibilityPct < 60) return Advice(
            "Datos insuficientes", "Realiza al menos 2 repeticiones y mejora el encuadre o la iluminación."
        )
        val rom = s.meanRom ?: return Advice("Datos insuficientes", "Aún faltan amplitudes comparables.")
        val consistency = s.consistency ?: return Advice("Datos insuficientes", "Falta consistencia entre repeticiones.")
        if (rom < 38 || consistency < 70 || s.reps < max(2, s.goal / 2)) return Advice(
            "Reducir exigencia (orientativo)", "Prueba una meta sencilla, una variante con apoyo o mejor encuadre. No fuerces el rango."
        )
        val good = s.reps >= s.goal && rom >= 45 && consistency >= 80
        val previousGood = previous != null && previous.reps >= previous.goal &&
            (previous.meanRom ?: 0.0) >= 45 && (previous.consistency ?: 0.0) >= 80 &&
            previous.visibilityPct >= 60
        return if (good && previousGood) Advice(
            "Progresión gradual (orientativa)",
            "Dos sesiones alcanzaron la meta. Si es cómodo, considera una repetición adicional; no autoriza aumentar cargas."
        ) else Advice(
            "Mantener dificultad", "Repite la meta y busca amplitudes consistentes durante dos sesiones comparables."
        )
    }
}
