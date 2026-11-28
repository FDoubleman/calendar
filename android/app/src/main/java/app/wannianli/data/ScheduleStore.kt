package app.wannianli.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** 一条日程。 */
data class Schedule(
    val uid: String,
    val title: String,
    val date: String,          // yyyy-MM-dd
    val time: String,          // HH:mm，空表示全天
    val note: String = "",
    val remind: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
    val deleted: Boolean = false,
)

/**
 * 本地日程库（SQLite，不引入 Room）。
 *
 * 每次写入都会把 `updatedAt` 推给服务端；删除用软删除（deleted=1），保证同步能传播删除。
 */
class ScheduleStore(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, 1) {

    companion object {
        private const val DB_NAME = "wnl_schedule.db"
        private const val TABLE = "schedules"
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE $TABLE (
                uid TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                date TEXT NOT NULL,
                time TEXT NOT NULL DEFAULT '',
                note TEXT NOT NULL DEFAULT '',
                remind INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL,
                deleted INTEGER NOT NULL DEFAULT 0
            )""",
        )
        db.execSQL("CREATE INDEX idx_schedule_date ON $TABLE(date)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun upsert(s: Schedule) {
        val values = ContentValues().apply {
            put("uid", s.uid)
            put("title", s.title)
            put("date", s.date)
            put("time", s.time)
            put("note", s.note)
            put("remind", if (s.remind) 1 else 0)
            put("updated_at", s.updatedAt)
            put("deleted", if (s.deleted) 1 else 0)
        }
        writableDatabase.insertWithOnConflict(TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun loadAll(includeDeleted: Boolean = false): List<Schedule> {
        val sql = "SELECT uid,title,date,time,note,remind,updated_at,deleted FROM $TABLE" +
            (if (includeDeleted) "" else " WHERE deleted=0") +
            " ORDER BY date, time"
        val list = ArrayList<Schedule>()
        readableDatabase.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                list += Schedule(
                    uid = c.getString(0),
                    title = c.getString(1),
                    date = c.getString(2),
                    time = c.getString(3),
                    note = c.getString(4),
                    remind = c.getInt(5) == 1,
                    updatedAt = c.getLong(6),
                    deleted = c.getInt(7) == 1,
                )
            }
        }
        return list
    }

    fun loadByDate(date: String): List<Schedule> =
        loadAll().filter { it.date == date }

    fun softDelete(uid: String) {
        val values = ContentValues().apply {
            put("deleted", 1)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.update(TABLE, values, "uid=?", arrayOf(uid))
    }

    fun markSynced(uid: String, serverUpdatedAt: Long) {
        val values = ContentValues().apply { put("updated_at", serverUpdatedAt) }
        writableDatabase.update(TABLE, values, "uid=? AND updated_at<?", arrayOf(uid, serverUpdatedAt.toString()))
    }

    fun newUid(): String = UUID.randomUUID().toString()
}
