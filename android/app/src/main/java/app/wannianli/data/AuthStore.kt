package app.wannianli.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/** 登录用户。 */
data class Account(val id: Long, val phone: String, val nickname: String)

/**
 * 账号与 token 持久化（SharedPreferences），并提供登录/注册/退出。
 *
 * token 30 天有效；这里不做自动刷新，过期后 401 会清空本地登录态并提示重新登录。
 */
object AuthStore {

    private const val PREF = "wnl_auth"
    private const val KEY_TOKEN = "token"
    private const val KEY_ID = "uid"
    private const val KEY_PHONE = "phone"
    private const val KEY_NAME = "nickname"

    private lateinit var prefs: android.content.SharedPreferences
    private val _account = MutableStateFlow<Account?>(null)
    val account: StateFlow<Account?> = _account.asStateFlow()

    private val _token = MutableStateFlow<String?>(null)
    val token: StateFlow<String?> = _token.asStateFlow()

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val token = prefs.getString(KEY_TOKEN, null)
        if (!token.isNullOrBlank()) {
            _token.value = token
            _account.value = Account(
                id = prefs.getLong(KEY_ID, 0),
                phone = prefs.getString(KEY_PHONE, "").orEmpty(),
                nickname = prefs.getString(KEY_NAME, "").orEmpty(),
            )
        }
    }

    val isLoggedIn: Boolean get() = !_token.value.isNullOrBlank()

    suspend fun register(phone: String, password: String, nickname: String?): Account {
        val body = JSONObject().apply {
            put("phone", phone)
            put("password", password)
            if (!nickname.isNullOrBlank()) put("nickname", nickname)
        }
        return save(ApiClient.post("/api/v1/auth/register", body))
    }

    suspend fun login(phone: String, password: String): Account {
        val body = JSONObject().apply {
            put("phone", phone)
            put("password", password)
        }
        return save(ApiClient.post("/api/v1/auth/login", body))
    }

    /** 用本地 token 拉一次 /me，校验是否仍有效。 */
    suspend fun refresh(): Account? {
        val token = _token.value ?: return null
        return try {
            val data = ApiClient.get("/api/v1/auth/me", token)
            val account = Account(
                id = data.optLong("id"),
                phone = data.optString("phone"),
                nickname = data.optString("nickname"),
            )
            persist(account, token)
            account
        } catch (e: ApiException) {
            if (e.code == "token_expired" || e.code == "unauthorized") logout()
            null
        }
    }

    fun logout() {
        prefs.edit().clear().apply()
        _token.value = null
        _account.value = null
    }

    private fun save(data: JSONObject): Account {
        val token = data.optString("token")
        val user = data.optJSONObject("user") ?: JSONObject()
        val account = Account(
            id = user.optLong("id"),
            phone = user.optString("phone"),
            nickname = user.optString("nickname"),
        )
        persist(account, token)
        return account
    }

    private fun persist(account: Account, token: String) {
        prefs.edit()
            .putString(KEY_TOKEN, token)
            .putLong(KEY_ID, account.id)
            .putString(KEY_PHONE, account.phone)
            .putString(KEY_NAME, account.nickname)
            .apply()
        _token.value = token
        _account.value = account
    }
}
