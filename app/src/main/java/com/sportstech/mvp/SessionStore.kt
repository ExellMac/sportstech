package com.sportstech.mvp

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Sólo se guardan métricas en el dispositivo, nunca fotos, audio ni video. */
data class SavedSession(
    val id: Long, val createdAt: String, val username: String,
    val summary: Summary, val advice: Advice, val manualReps: Int?,
    val countAbsError: Int?, val referenceMinKnee: Double?, val angleAbsError: Double?
)

class SessionStore(context: Context): SQLiteOpenHelper(context, "sportstech_v1.sqlite3", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE sessions (
            id INTEGER PRIMARY KEY AUTOINCREMENT, created_at TEXT NOT NULL, username TEXT NOT NULL,
            goal INTEGER NOT NULL, reps INTEGER NOT NULL, mean_rom REAL, mean_min_knee REAL,
            consistency REAL, visibility_pct REAL NOT NULL, fps REAL NOT NULL,
            decision TEXT NOT NULL, explanation TEXT NOT NULL,
            manual_reps INTEGER, count_abs_error INTEGER, reference_min_knee REAL, angle_abs_error REAL,
            repetitions_json TEXT NOT NULL
        )""")
        db.execSQL("CREATE INDEX idx_session_user ON sessions(username, id)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    @Synchronized
    fun save(user: String, s: Summary, a: Advice, manual: Int?, referenceAngle: Double?): Long {
        val reps = JSONArray()
        s.repetitions.forEach { reps.put(JSONObject().apply {
            put("rom_deg", it.romDeg); put("min_knee_deg", it.minKneeDeg); put("duration_s", it.durationS)
        }) }
        val v = ContentValues().apply {
            put("created_at", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(Date()))
            put("username", user); put("goal", s.goal); put("reps", s.reps)
            put("mean_rom", s.meanRom); put("mean_min_knee", s.meanMinKnee)
            put("consistency", s.consistency); put("visibility_pct", s.visibilityPct); put("fps", s.fps)
            put("decision", a.title); put("explanation", a.explanation)
            put("manual_reps", manual); put("count_abs_error", manual?.let { kotlin.math.abs(s.reps-it) })
            put("reference_min_knee", referenceAngle)
            put("angle_abs_error", referenceAngle?.let { r -> s.meanMinKnee?.let { kotlin.math.abs(it-r) } })
            put("repetitions_json", reps.toString())
        }
        return writableDatabase.insertOrThrow("sessions", null, v)
    }

    @Synchronized
    fun latest(user: String): Summary? = history(user, 1).firstOrNull()?.summary

    @Synchronized
    fun history(user: String? = null, limit: Int = 100): List<SavedSession> {
        val selection = if (user.isNullOrBlank()) null else "username=?"
        val args = if (selection == null) null else arrayOf(user)
        val rows = mutableListOf<SavedSession>()
        readableDatabase.query("sessions", null, selection, args, null, null, "id DESC", limit.toString()).use { c ->
            fun text(name: String) = c.getString(c.getColumnIndexOrThrow(name))
            fun number(name: String): Double? { val index = c.getColumnIndexOrThrow(name); return if (c.isNull(index)) null else c.getDouble(index) }
            fun integer(name: String): Int? { val index = c.getColumnIndexOrThrow(name); return if (c.isNull(index)) null else c.getInt(index) }
            while (c.moveToNext()) {
                val repList = mutableListOf<Repetition>()
                val array = JSONArray(text("repetitions_json"))
                for (i in 0 until array.length()) {
                    val rep = array.getJSONObject(i)
                    repList += Repetition(rep.getDouble("rom_deg"), rep.getDouble("min_knee_deg"), rep.getDouble("duration_s"))
                }
                val s = Summary(c.getInt(c.getColumnIndexOrThrow("goal")), c.getInt(c.getColumnIndexOrThrow("reps")),
                    number("mean_rom"), number("mean_min_knee"), number("consistency"),
                    number("visibility_pct") ?: 0.0, number("fps") ?: 0.0, repList)
                rows += SavedSession(c.getLong(c.getColumnIndexOrThrow("id")), text("created_at"),
                    text("username"), s, Advice(text("decision"), text("explanation")),
                    integer("manual_reps"), integer("count_abs_error"), number("reference_min_knee"), number("angle_abs_error"))
            }
        }
        return rows
    }

    fun exportCsv(user: String? = null): String {
        fun quote(s: Any?): String = "\"" + (s?.toString() ?: "").replace("\"", "\"\"").replace("\n", " ").replace("\r", " ") + "\""
        val lines = mutableListOf("id,created_at,username,goal,reps,mean_rom,mean_min_knee,consistency,visibility_pct,fps,decision,explanation,manual_reps,count_abs_error,reference_min_knee,angle_abs_error,repetitions_json")
        history(user, 100000).forEach { r ->
            val a = JSONArray()
            r.summary.repetitions.forEach { p -> a.put(JSONObject().put("rom_deg", p.romDeg).put("min_knee_deg", p.minKneeDeg).put("duration_s", p.durationS)) }
            lines += listOf(r.id,r.createdAt,r.username,r.summary.goal,r.summary.reps,r.summary.meanRom,r.summary.meanMinKnee,
                r.summary.consistency,r.summary.visibilityPct,r.summary.fps,r.advice.title,r.advice.explanation,
                r.manualReps,r.countAbsError,r.referenceMinKnee,r.angleAbsError,a.toString()).joinToString(",") { quote(it) }
        }
        return "\uFEFF" + lines.joinToString("\r\n") + "\r\n"
    }
}
