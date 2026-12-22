package com.set.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.set.app.domain.Calories

/**
 * Único ponto de acesso ao banco local. Métodos são síncronos de propósito:
 * as telas os chamam em Dispatchers.IO e os dados são pequenos.
 */
class SetRepository private constructor(context: Context) {

    private val helper = SetDbHelper(context.applicationContext)
    private val db: SQLiteDatabase get() = helper.writableDatabase

    // ---------------------------------------------------------------- perfil

    fun profile(): Profile {
        db.rawQuery("SELECT * FROM profile WHERE id = 1", null).use { c ->
            if (c.moveToFirst()) {
                return Profile(
                    name = c.str("name"),
                    age = c.intOrNull("age"),
                    sex = c.str("sex"),
                    heightCm = c.dblOrNull("height_cm"),
                    weightKg = c.dblOrNull("weight_kg"),
                    weightUpdatedAt = c.longOrNull("weight_updated_at")
                )
            }
        }
        return Profile()
    }

    fun saveProfile(profile: Profile) {
        val values = ContentValues().apply {
            put("id", 1)
            put("name", profile.name)
            put("age", profile.age)
            put("sex", profile.sex)
            put("height_cm", profile.heightCm)
            put("weight_kg", profile.weightKg)
            put("weight_updated_at", profile.weightUpdatedAt)
        }
        db.insertWithOnConflict("profile", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun weightLog(limit: Int = 200): List<WeightEntry> {
        val list = ArrayList<WeightEntry>()
        db.rawQuery("SELECT * FROM weight_log ORDER BY recorded_at DESC LIMIT $limit", null).use { c ->
            while (c.moveToNext()) list.add(c.toWeightEntry())
        }
        return list
    }

    fun addWeight(weightKg: Double, recordedAt: Long, note: String? = null): Long {
        val values = ContentValues().apply {
            put("weight_kg", weightKg)
            put("recorded_at", recordedAt)
            put("note", note)
        }
        return db.insert("weight_log", null, values)
    }

    fun updateWeight(entry: WeightEntry) {
        val values = ContentValues().apply {
            put("weight_kg", entry.weightKg)
            put("recorded_at", entry.recordedAt)
            put("note", entry.note)
        }
        db.update("weight_log", values, "id = ?", arrayOf(entry.id.toString()))
    }

    fun deleteWeight(id: Long) {
        db.delete("weight_log", "id = ?", arrayOf(id.toString()))
    }

    // --------------------------------------------------------------- treinos

    fun workouts(): List<Workout> {
        val list = ArrayList<Workout>()
        db.rawQuery("SELECT * FROM workouts WHERE archived = 0 ORDER BY position ASC, id ASC", null).use { c ->
            while (c.moveToNext()) list.add(c.toWorkout())
        }
        return list
    }

    fun workout(id: Long): Workout? {
        db.rawQuery("SELECT * FROM workouts WHERE id = ?", arrayOf(id.toString())).use { c ->
            if (c.moveToNext()) return c.toWorkout()
        }
        return null
    }

    fun workoutForDay(day: Int): Workout? {
        db.rawQuery(
            "SELECT * FROM workouts WHERE day_of_week = ? AND archived = 0 ORDER BY position ASC LIMIT 1",
            arrayOf(day.toString())
        ).use { c ->
            if (c.moveToNext()) return c.toWorkout()
        }
        return null
    }

    fun createWorkout(name: String, description: String?, dayOfWeek: Int?): Long {
        val position = db.rawQuery("SELECT COALESCE(MAX(position), -1) + 1 FROM workouts", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        val values = ContentValues().apply {
            put("name", name)
            put("description", description)
            put("day_of_week", dayOfWeek)
            put("position", position)
            put("created_at", System.currentTimeMillis())
        }
        return db.insert("workouts", null, values)
    }

    fun updateWorkout(workout: Workout) {
        val values = ContentValues().apply {
            put("name", workout.name)
            put("description", workout.description)
            put("day_of_week", workout.dayOfWeek)
            put("position", workout.position)
        }
        db.update("workouts", values, "id = ?", arrayOf(workout.id.toString()))
    }

    fun deleteWorkout(id: Long) {
        db.delete("workouts", "id = ?", arrayOf(id.toString()))
    }

    fun duplicateWorkout(id: Long): Long {
        val source = workout(id) ?: return -1
        val sourceExercises = exercises(id)
        return tx {
            val newId = createWorkout("${source.name} (cópia)", source.description, null)
            sourceExercises.forEach {
                createExercise(newId, it.name, it.sets, it.reps, it.weight)
            }
            newId
        }
    }

    fun exercises(workoutId: Long): List<Exercise> {
        val list = ArrayList<Exercise>()
        db.rawQuery(
            "SELECT * FROM exercises WHERE workout_id = ? ORDER BY position ASC, id ASC",
            arrayOf(workoutId.toString())
        ).use { c ->
            while (c.moveToNext()) list.add(c.toExercise())
        }
        return list
    }

    fun exercise(id: Long): Exercise? {
        db.rawQuery("SELECT * FROM exercises WHERE id = ?", arrayOf(id.toString())).use { c ->
            if (c.moveToNext()) return c.toExercise()
        }
        return null
    }

    fun createExercise(workoutId: Long, name: String, sets: Int, reps: Int, weight: Double): Long {
        val position = db.rawQuery(
            "SELECT COALESCE(MAX(position), -1) + 1 FROM exercises WHERE workout_id = ?",
            arrayOf(workoutId.toString())
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        val values = ContentValues().apply {
            put("workout_id", workoutId)
            put("name", name)
            put("position", position)
            put("target_sets", sets)
            put("target_reps", reps)
            put("target_weight", weight)
        }
        return db.insert("exercises", null, values)
    }

    fun updateExercise(exercise: Exercise) {
        val values = ContentValues().apply {
            put("name", exercise.name)
            put("position", exercise.position)
            put("target_sets", exercise.sets)
            put("target_reps", exercise.reps)
            put("target_weight", exercise.weight)
        }
        db.update("exercises", values, "id = ?", arrayOf(exercise.id.toString()))
    }

    fun deleteExercise(id: Long) {
        db.delete("exercises", "id = ?", arrayOf(id.toString()))
    }

    fun moveExercise(id: Long, up: Boolean) {
        val exercise = exercise(id) ?: return
        val list = exercises(exercise.workoutId)
        val index = list.indexOfFirst { it.id == id }
        if (index < 0) return
        val target = if (up) index - 1 else index + 1
        if (target !in list.indices) return
        tx {
            val a = list[index]
            val b = list[target]
            updateExercisePosition(a.id, b.position)
            updateExercisePosition(b.id, a.position)
        }
    }

    fun saveExerciseOrder(orderedIds: List<Long>) {
        tx {
            orderedIds.forEachIndexed { index, id -> updateExercisePosition(id, index) }
        }
    }

    private fun updateExercisePosition(id: Long, position: Int) {
        val values = ContentValues().apply { put("position", position) }
        db.update("exercises", values, "id = ?", arrayOf(id.toString()))
    }

    // --------------------------------------------------------------- sessões

    fun createSession(
        workoutId: Long?,
        workoutName: String,
        startedAt: Long,
        finishedAt: Long,
        sets: List<NewSet>,
        notes: String?,
        bodyWeightKg: Double
    ): Long {
        val done = sets.filter { it.completed }
        val volume = done.sumOf { it.reps * it.weight }
        val minutes = ((finishedAt - startedAt) / 60000.0).coerceAtLeast(1.0)
        val kcal = Calories.strength(minutes, done.size, bodyWeightKg)
        return tx {
            val values = ContentValues().apply {
                put("workout_id", workoutId)
                put("workout_name", workoutName)
                put("started_at", startedAt)
                put("finished_at", finishedAt)
                put("total_volume", volume)
                put("total_sets", done.size)
                put("calories", kcal)
                put("notes", notes)
            }
            val sessionId = db.insert("sessions", null, values)
            sets.forEach { set ->
                val setValues = ContentValues().apply {
                    put("session_id", sessionId)
                    put("exercise_name", set.exerciseName)
                    put("exercise_position", set.exercisePosition)
                    put("set_index", set.setIndex)
                    put("reps", set.reps)
                    put("weight", set.weight)
                    put("completed", if (set.completed) 1 else 0)
                }
                db.insert("session_sets", null, setValues)
            }
            sessionId
        }
    }

    fun sessions(limit: Int = 100): List<Session> {
        val list = ArrayList<Session>()
        db.rawQuery("SELECT * FROM sessions ORDER BY finished_at DESC LIMIT $limit", null).use { c ->
            while (c.moveToNext()) list.add(c.toSession())
        }
        return list
    }

    fun sessionsBetween(from: Long, to: Long): List<Session> {
        val list = ArrayList<Session>()
        db.rawQuery(
            "SELECT * FROM sessions WHERE finished_at >= ? AND finished_at < ? ORDER BY finished_at DESC",
            arrayOf(from.toString(), to.toString())
        ).use { c ->
            while (c.moveToNext()) list.add(c.toSession())
        }
        return list
    }

    fun session(id: Long): Session? {
        db.rawQuery("SELECT * FROM sessions WHERE id = ?", arrayOf(id.toString())).use { c ->
            if (c.moveToNext()) return c.toSession()
        }
        return null
    }

    fun sessionSets(sessionId: Long): List<SessionSet> {
        val list = ArrayList<SessionSet>()
        db.rawQuery(
            "SELECT * FROM session_sets WHERE session_id = ? ORDER BY exercise_position ASC, set_index ASC",
            arrayOf(sessionId.toString())
        ).use { c ->
            while (c.moveToNext()) list.add(c.toSessionSet())
        }
        return list
    }

    fun deleteSession(id: Long) {
        db.delete("sessions", "id = ?", arrayOf(id.toString()))
    }

    fun lastSessionFor(workoutName: String, before: Long): Session? {
        db.rawQuery(
            "SELECT * FROM sessions WHERE workout_name = ? AND finished_at < ? ORDER BY finished_at DESC LIMIT 1",
            arrayOf(workoutName, before.toString())
        ).use { c ->
            if (c.moveToNext()) return c.toSession()
        }
        return null
    }

    /** Histórico completo de um exercício, série por série, em ordem cronológica. */
    fun exercisePoints(exerciseName: String): List<SetPoint> {
        val list = ArrayList<SetPoint>()
        db.rawQuery(
            """
            SELECT s.id AS sid, s.finished_at, s.workout_name, ss.reps, ss.weight
            FROM session_sets ss
            INNER JOIN sessions s ON s.id = ss.session_id
            WHERE ss.exercise_name = ? COLLATE NOCASE
            ORDER BY s.finished_at ASC, ss.set_index ASC
            """.trimIndent(),
            arrayOf(exerciseName)
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    SetPoint(
                        sessionId = c.getLong(0),
                        finishedAt = c.getLong(1),
                        workoutName = c.getString(2),
                        reps = c.getInt(3),
                        weight = c.getDouble(4)
                    )
                )
            }
        }
        return list
    }

    /** Nomes de exercícios disponíveis: histórico + rotinas atuais. */
    fun exerciseNames(): List<String> {
        val names = LinkedHashSet<String>()
        db.rawQuery(
            """
            SELECT exercise_name FROM session_sets
            UNION
            SELECT name FROM exercises
            ORDER BY 1 COLLATE NOCASE
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) names.add(c.getString(0))
        }
        return names.toList()
    }

    // ---------------------------------------------------------------- cardio

    fun cardioEntries(limit: Int = 300): List<CardioEntry> {
        val list = ArrayList<CardioEntry>()
        db.rawQuery("SELECT * FROM cardio ORDER BY performed_at DESC, id DESC LIMIT $limit", null).use { c ->
            while (c.moveToNext()) list.add(c.toCardio())
        }
        return list
    }

    fun cardioBetween(from: Long, to: Long): List<CardioEntry> {
        val list = ArrayList<CardioEntry>()
        db.rawQuery(
            "SELECT * FROM cardio WHERE performed_at >= ? AND performed_at < ? ORDER BY performed_at DESC",
            arrayOf(from.toString(), to.toString())
        ).use { c ->
            while (c.moveToNext()) list.add(c.toCardio())
        }
        return list
    }

    fun cardio(id: Long): CardioEntry? {
        db.rawQuery("SELECT * FROM cardio WHERE id = ?", arrayOf(id.toString())).use { c ->
            if (c.moveToNext()) return c.toCardio()
        }
        return null
    }

    fun createCardio(entry: CardioEntry): Long {
        val values = entry.toValues()
        values.put("created_at", System.currentTimeMillis())
        return db.insert("cardio", null, values)
    }

    fun updateCardio(entry: CardioEntry) {
        db.update("cardio", entry.toValues(), "id = ?", arrayOf(entry.id.toString()))
    }

    fun deleteCardio(id: Long) {
        db.delete("cardio", "id = ?", arrayOf(id.toString()))
    }

    // ------------------------------------------------------------ utilidades

    fun hasData(): Boolean {
        val workouts = db.rawQuery("SELECT COUNT(*) FROM workouts", null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        if (workouts > 0) return true
        val sessions = db.rawQuery("SELECT COUNT(*) FROM sessions", null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        return sessions > 0
    }

    fun clearAll() {
        tx {
            db.delete("session_sets", null, null)
            db.delete("sessions", null, null)
            db.delete("exercises", null, null)
            db.delete("workouts", null, null)
            db.delete("cardio", null, null)
            db.delete("weight_log", null, null)
            db.delete("profile", null, null)
        }
    }

    private fun <T> tx(block: () -> T): T {
        db.beginTransaction()
        try {
            val result = block()
            db.setTransactionSuccessful()
            return result
        } finally {
            db.endTransaction()
        }
    }

    // ------------------------------------------------- mapeamento de cursor

    private fun Cursor.str(column: String): String? {
        val index = getColumnIndexOrThrow(column)
        return if (isNull(index)) null else getString(index)
    }

    private fun Cursor.intOrNull(column: String): Int? {
        val index = getColumnIndexOrThrow(column)
        return if (isNull(index)) null else getInt(index)
    }

    private fun Cursor.dblOrNull(column: String): Double? {
        val index = getColumnIndexOrThrow(column)
        return if (isNull(index)) null else getDouble(index)
    }

    private fun Cursor.longOrNull(column: String): Long? {
        val index = getColumnIndexOrThrow(column)
        return if (isNull(index)) null else getLong(index)
    }

    private fun Cursor.toWorkout() = Workout(
        id = getLong(getColumnIndexOrThrow("id")),
        name = getString(getColumnIndexOrThrow("name")),
        description = str("description"),
        dayOfWeek = intOrNull("day_of_week"),
        position = getInt(getColumnIndexOrThrow("position")),
        createdAt = getLong(getColumnIndexOrThrow("created_at"))
    )

    private fun Cursor.toExercise() = Exercise(
        id = getLong(getColumnIndexOrThrow("id")),
        workoutId = getLong(getColumnIndexOrThrow("workout_id")),
        name = getString(getColumnIndexOrThrow("name")),
        position = getInt(getColumnIndexOrThrow("position")),
        sets = getInt(getColumnIndexOrThrow("target_sets")),
        reps = getInt(getColumnIndexOrThrow("target_reps")),
        weight = getDouble(getColumnIndexOrThrow("target_weight"))
    )

    private fun Cursor.toSession() = Session(
        id = getLong(getColumnIndexOrThrow("id")),
        workoutId = longOrNull("workout_id"),
        workoutName = getString(getColumnIndexOrThrow("workout_name")),
        startedAt = getLong(getColumnIndexOrThrow("started_at")),
        finishedAt = getLong(getColumnIndexOrThrow("finished_at")),
        totalVolume = getDouble(getColumnIndexOrThrow("total_volume")),
        totalSets = getInt(getColumnIndexOrThrow("total_sets")),
        calories = getDouble(getColumnIndexOrThrow("calories")),
        notes = str("notes")
    )

    private fun Cursor.toSessionSet() = SessionSet(
        id = getLong(getColumnIndexOrThrow("id")),
        sessionId = getLong(getColumnIndexOrThrow("session_id")),
        exerciseName = getString(getColumnIndexOrThrow("exercise_name")),
        exercisePosition = getInt(getColumnIndexOrThrow("exercise_position")),
        setIndex = getInt(getColumnIndexOrThrow("set_index")),
        reps = getInt(getColumnIndexOrThrow("reps")),
        weight = getDouble(getColumnIndexOrThrow("weight"))
    )

    private fun Cursor.toWeightEntry() = WeightEntry(
        id = getLong(getColumnIndexOrThrow("id")),
        weightKg = getDouble(getColumnIndexOrThrow("weight_kg")),
        recordedAt = getLong(getColumnIndexOrThrow("recorded_at")),
        note = str("note")
    )

    private fun Cursor.toCardio() = CardioEntry(
        id = getLong(getColumnIndexOrThrow("id")),
        type = getString(getColumnIndexOrThrow("type")),
        date = getLong(getColumnIndexOrThrow("performed_at")),
        durationMin = getDouble(getColumnIndexOrThrow("duration_min")),
        speedKmh = dblOrNull("speed_kmh"),
        inclinePct = dblOrNull("incline_pct"),
        distanceKm = dblOrNull("distance_km"),
        avgHr = intOrNull("avg_hr"),
        calories = getDouble(getColumnIndexOrThrow("calories")),
        notes = str("notes"),
        createdAt = getLong(getColumnIndexOrThrow("created_at"))
    )

    private fun CardioEntry.toValues() = ContentValues().apply {
        put("type", type)
        put("performed_at", date)
        put("duration_min", durationMin)
        put("speed_kmh", speedKmh)
        put("incline_pct", inclinePct)
        put("distance_km", distanceKm)
        put("avg_hr", avgHr)
        put("calories", calories)
        put("notes", notes)
        if (id > 0) put("id", id)
    }

    companion object {
        @Volatile
        private var instance: SetRepository? = null

        fun get(context: Context): SetRepository {
            return instance ?: synchronized(this) {
                instance ?: SetRepository(context).also { instance = it }
            }
        }
    }
}
