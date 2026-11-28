package app.wannianli.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 日程仓库：**本地优先 + 登录后云同步**。
 *
 * - 未登录：只读写本地 SQLite；
 * - 已登录：写本地后尝试推送服务端；进入列表时做一次双向同步（拉取服务端全量、合并）。
 * - 冲突策略：以 `updatedAt` 大者为准（服务端同样实现）。
 */
object ScheduleRepository {

    private lateinit var store: ScheduleStore
    private var appContext: android.content.Context? = null
    private val _schedules = MutableStateFlow<List<Schedule>>(emptyList())
    val schedules: StateFlow<List<Schedule>> = _schedules.asStateFlow()

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    private val _lastSyncError = MutableStateFlow<String?>(null)
    val lastSyncError: StateFlow<String?> = _lastSyncError.asStateFlow()

    fun init(context: Context) {
        if (::store.isInitialized) return
        appContext = context.applicationContext
        store = ScheduleStore(context.applicationContext)
        reload()
    }

    fun reload() {
        _schedules.value = store.loadAll()
    }

    fun byDate(date: String): List<Schedule> = store.loadByDate(date)

    fun upcoming(limit: Int = 50): List<Schedule> =
        store.loadAll().filter { it.date >= java.time.LocalDate.now().toString() }.take(limit)

    suspend fun save(schedule: Schedule) {
        withContext(Dispatchers.IO) {
            store.upsert(schedule)
            reload()
            syncReminder(schedule)
            if (AuthStore.isLoggedIn) pushOne(schedule)
        }
    }

    suspend fun delete(uid: String) {
        withContext(Dispatchers.IO) {
            store.softDelete(uid)
            reload()
            appContext?.let { ctx ->
                store.loadAll(includeDeleted = true).firstOrNull { it.uid == uid }?.let {
                    app.wannianli.notify.ReminderScheduler.cancel(ctx, it)
                }
            }
            val token = AuthStore.token.value ?: return@withContext
            runCatching { ApiClient.delete("/api/v1/schedules/$uid", token) }
        }
    }

    /** 登录后（或手动刷新时）做一次双向同步。 */
    suspend fun sync(): Boolean = withContext(Dispatchers.IO) {
        val token = AuthStore.token.value ?: return@withContext false
        _syncing.value = true
        _lastSyncError.value = null
        try {
            val locals = store.loadAll(includeDeleted = true)
            val items = JSONArray()
            locals.forEach { s ->
                items.put(JSONObject().apply {
                    put("uid", s.uid)
                    put("title", s.title)
                    put("date", s.date)
                    put("time", s.time)
                    put("note", s.note)
                    put("remind", s.remind)
                    put("updatedAt", s.updatedAt)
                    if (s.deleted) put("deleted", true)
                })
            }
            val body = JSONObject().apply { put("items", items) }
            val data = ApiClient.post("/api/v1/schedules/sync", body, token)
            val remote = data.optJSONArray("items") ?: JSONArray()
            val merged = HashMap<String, Schedule>()
            locals.forEach { merged[it.uid] = it }
            for (i in 0 until remote.length()) {
                val o = remote.getJSONObject(i)
                val uid = o.optString("uid")
                val schedule = Schedule(
                    uid = uid,
                    title = o.optString("title"),
                    date = o.optString("date"),
                    time = o.optString("time"),
                    note = o.optString("note"),
                    remind = o.optBoolean("remind"),
                    updatedAt = o.optLong("updatedAt"),
                )
                val local = merged[uid]
                if (local == null || local.deleted || schedule.updatedAt >= local.updatedAt) {
                    merged[uid] = schedule
                }
            }
            merged.values.forEach { store.upsert(it) }
            reload()
            true
        } catch (e: ApiException) {
            _lastSyncError.value = e.message
            false
        } catch (e: Exception) {
            _lastSyncError.value = e.message ?: "同步失败"
            false
        } finally {
            _syncing.value = false
        }
    }

    private suspend fun pushOne(schedule: Schedule) {
        val token = AuthStore.token.value ?: return
        try {
            val body = JSONObject().apply {
                put("uid", schedule.uid)
                put("title", schedule.title)
                put("date", schedule.date)
                put("time", schedule.time)
                put("note", schedule.note)
                put("remind", schedule.remind)
                put("updatedAt", schedule.updatedAt)
            }
            val data = ApiClient.put("/api/v1/schedules/${schedule.uid}", body, token)
            if (data.optBoolean("conflict")) {
                // 服务端更新：把远端版本落回本地
                store.upsert(
                    Schedule(
                        uid = schedule.uid,
                        title = data.optString("title"),
                        date = data.optString("date"),
                        time = data.optString("time"),
                        note = data.optString("note"),
                        remind = data.optBoolean("remind"),
                        updatedAt = data.optLong("updatedAt"),
                    ),
                )
                reload()
            }
        } catch (e: ApiException) {
            // 401 已在 AuthStore.refresh 处理；其他错误静默，等下次 sync 重试
        } catch (_: Exception) {
        }
    }

    fun newUid(): String = store.newUid()

    /** 按「提醒」标记与总开关决定是否排闹钟。 */
    private fun syncReminder(schedule: Schedule) {
        val context = appContext ?: return
        val enabled = app.wannianli.data.SettingsStore.remindEnabled.value
        if (enabled && schedule.remind) {
            app.wannianli.notify.ReminderScheduler.schedule(context, schedule)
        } else {
            app.wannianli.notify.ReminderScheduler.cancel(context, schedule)
        }
    }
}
