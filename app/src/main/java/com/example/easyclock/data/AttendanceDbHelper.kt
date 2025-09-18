package com.example.easyclock.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

// Make sure you have this data class defined, for example, in the same file or a new one.
//data class AttendanceLog(val id: Long, val action: String, val timestamp: Long)

class AttendanceDbHelper(context: Context) :
    SQLiteOpenHelper(context, "attendance.db", null, 1) {

    companion object {
        const val TABLE_NAME = "attendance_logs"
        const val COL_ID = "id"
        const val COL_ACTION = "action_type"
        const val COL_TIMESTAMP = "timestamp"
    }

    override fun onCreate(db: SQLiteDatabase) {
        val createTable = """
            CREATE TABLE $TABLE_NAME (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_ACTION TEXT NOT NULL,
                $COL_TIMESTAMP INTEGER NOT NULL
            )
        """.trimIndent()
        db.execSQL(createTable)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // NOTE: This approach is simple for development but destructive for production apps.
        // A real-world migration would use ALTER TABLE to preserve user data.
        db.execSQL("DROP TABLE IF EXISTS $TABLE_NAME")
        onCreate(db)
    }

    fun insertLog(action: String, timestamp: Long): Long {
        val db = this.writableDatabase
        val values = ContentValues().apply {
            put(COL_ACTION, action)
            put(COL_TIMESTAMP, timestamp)
        }
        return db.insert(TABLE_NAME, null, values)
    }

    fun getAllLogs(): List<AttendanceLog> {
        val logs = mutableListOf<AttendanceLog>()
        val db = this.readableDatabase
        val query = "SELECT * FROM $TABLE_NAME ORDER BY $COL_TIMESTAMP DESC"

        // Using the 'use' block ensures the cursor is always closed automatically.
        db.rawQuery(query, null).use { cursor ->
            if (cursor.moveToFirst()) {
                do {
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID))
                    val action = cursor.getString(cursor.getColumnIndexOrThrow(COL_ACTION))
                    val timestamp = cursor.getLong(cursor.getColumnIndexOrThrow(COL_TIMESTAMP))
                    logs.add(AttendanceLog(id, action, timestamp))
                } while (cursor.moveToNext())
            }
        }
        return logs
    }

    // This function is also needed by your DashboardScreen
    fun getLastLog(): AttendanceLog? {
        val db = readableDatabase
        val query = "SELECT * FROM $TABLE_NAME ORDER BY $COL_TIMESTAMP DESC LIMIT 1"
        var log: AttendanceLog? = null

        db.rawQuery(query, null).use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID))
                val action = cursor.getString(cursor.getColumnIndexOrThrow(COL_ACTION))
                val timestamp = cursor.getLong(cursor.getColumnIndexOrThrow(COL_TIMESTAMP))
                log = AttendanceLog(id, action, timestamp)
            }
        }
        return log
    }
}