package com.set.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class SetDbHelper(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE profile (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                name TEXT,
                age INTEGER,
                sex TEXT,
                height_cm REAL,
                weight_kg REAL,
                weight_updated_at INTEGER,
                include_strength_calories INTEGER NOT NULL DEFAULT 1,
                avatar_path TEXT,
                banner_path TEXT
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE weight_log (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                weight_kg REAL NOT NULL,
                recorded_at INTEGER NOT NULL,
                note TEXT
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE workouts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                description TEXT,
                day_of_week INTEGER,
                position INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                archived INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE exercises (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                workout_id INTEGER NOT NULL REFERENCES workouts(id) ON DELETE CASCADE,
                name TEXT NOT NULL,
                position INTEGER NOT NULL DEFAULT 0,
                target_sets INTEGER NOT NULL DEFAULT 3,
                target_reps INTEGER NOT NULL DEFAULT 10,
                target_weight REAL NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE sessions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                workout_id INTEGER,
                workout_name TEXT NOT NULL,
                started_at INTEGER NOT NULL,
                finished_at INTEGER NOT NULL,
                total_volume REAL NOT NULL DEFAULT 0,
                total_sets INTEGER NOT NULL DEFAULT 0,
                calories REAL NOT NULL DEFAULT 0,
                notes TEXT
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE session_sets (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                session_id INTEGER NOT NULL REFERENCES sessions(id) ON DELETE CASCADE,
                exercise_name TEXT NOT NULL,
                exercise_position INTEGER NOT NULL DEFAULT 0,
                set_index INTEGER NOT NULL,
                reps INTEGER NOT NULL,
                weight REAL NOT NULL,
                completed INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE cardio (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                type TEXT NOT NULL,
                performed_at INTEGER NOT NULL,
                duration_min REAL NOT NULL,
                speed_kmh REAL,
                incline_pct REAL,
                distance_km REAL,
                avg_hr INTEGER,
                calories REAL NOT NULL,
                notes TEXT,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_sets_session ON session_sets(session_id)")
        db.execSQL("CREATE INDEX idx_sets_name ON session_sets(exercise_name)")
        db.execSQL("CREATE INDEX idx_sessions_finished ON sessions(finished_at)")
        db.execSQL("CREATE INDEX idx_cardio_date ON cardio(performed_at)")
        db.execSQL("CREATE INDEX idx_weight_date ON weight_log(recorded_at)")
        createActiveSessionTables(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE profile ADD COLUMN include_strength_calories INTEGER NOT NULL DEFAULT 1")
            createActiveSessionTables(db)
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE profile ADD COLUMN avatar_path TEXT")
            db.execSQL("ALTER TABLE profile ADD COLUMN banner_path TEXT")
        }
    }

    /** Tabelas do treino ativo persistido (mantido até concluir ou descartar). */
    private fun createActiveSessionTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS active_session (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                workout_id INTEGER NOT NULL,
                workout_name TEXT NOT NULL,
                started_at INTEGER NOT NULL,
                body_weight REAL NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS active_session_sets (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                exercise_name TEXT NOT NULL,
                exercise_position INTEGER NOT NULL DEFAULT 0,
                set_index INTEGER NOT NULL,
                reps INTEGER NOT NULL,
                weight REAL NOT NULL,
                done INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_active_sets_pos ON active_session_sets(exercise_position)")
    }

    companion object {
        const val DB_NAME = "set.db"
        const val DB_VERSION = 3
    }
}
