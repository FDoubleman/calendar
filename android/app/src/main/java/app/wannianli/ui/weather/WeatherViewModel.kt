package app.wannianli.ui.weather

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewModelScope
import app.wannianli.BuildConfig
import app.wannianli.weather.City
import app.wannianli.weather.QWeatherClient
import app.wannianli.weather.WeatherRepository
import app.wannianli.weather.WeatherSnapshot
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException

/** 天气页 UI 状态。 */
data class WeatherUiState(
    val loading: Boolean = false,
    val snapshot: WeatherSnapshot? = null,
    val error: String? = null,
    val city: City = City.BEIJING,
    val cities: List<City> = emptyList(),
    val locating: Boolean = false,
    val searching: Boolean = false,
    val searchResults: List<City> = emptyList(),
    val searchError: String? = null,
)

/**
 * 天气页 ViewModel：持有仓库、当前城市、UI 状态；城市选择持久化到 SharedPreferences。
 *
 * key 与 API Host 来自 `BuildConfig`（见 `app/build.gradle.kts`），支持
 * `./gradlew :app:assembleRelease -Pqweather.key=xxx -Pqweather.host=https://xxx.qweatherapi.com` 覆盖。
 */
class WeatherViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("weather", Application.MODE_PRIVATE)

    private val repository = WeatherRepository(
        QWeatherClient(
            key = BuildConfig.QWEATHER_KEY,
            baseUrl = BuildConfig.QWEATHER_HOST,
        ),
    )

    private val _state = MutableStateFlow(
        WeatherUiState(city = loadCity(), cities = loadCities()),
    )
    val state: StateFlow<WeatherUiState> = _state.asStateFlow()

    /** 输入防抖 + 丢弃过期响应用的搜索任务。 */
    private var searchJob: Job? = null

    fun refresh(force: Boolean = true) {
        val city = _state.value.city
        // 已有内容时不显示整页 loading，避免每次切回 Tab 闪一下
        val showLoading = _state.value.snapshot == null
        _state.value = _state.value.copy(loading = showLoading, error = null)
        viewModelScope.launch {
            try {
                val snapshot = repository.load(city, force = force)
                _state.value = _state.value.copy(loading = false, snapshot = snapshot, error = null)
            } catch (e: Exception) {
                val message = when (e) {
                    is IOException -> friendlyMessage(e.message)
                    else -> e.message ?: "天气加载失败"
                }
                _state.value = _state.value.copy(loading = false, error = message)
            }
        }
    }

    fun selectCity(city: City) {
        if (city.id == _state.value.city.id) {
            _state.value = _state.value.copy(searchResults = emptyList(), searching = false)
            return
        }
        saveCity(city)
        _state.value = _state.value.copy(
            city = city,
            snapshot = null,
            searchResults = emptyList(),
            searching = false,
        )
        refresh()
    }

    fun search(keyword: String) {
        searchJob?.cancel()
        if (keyword.isBlank()) {
            _state.value = _state.value.copy(searchResults = emptyList(), searching = false, searchError = null)
            return
        }
        _state.value = _state.value.copy(searching = true, searchError = null)
        val query = keyword.trim()
        searchJob = viewModelScope.launch {
            // 300ms 防抖：避免逐字输入时打出一串必然失败的前缀请求
            delay(300)
            try {
                val results = repository.searchCity(query)
                _state.value = _state.value.copy(searching = false, searchResults = results, searchError = null)
            } catch (e: Exception) {
                // 输入过程中的无效前缀（如单个字母）直接当成「无结果」，不弹错误
                val noResult = query.length < 2 || e.message?.contains("400") == true
                _state.value = _state.value.copy(
                    searching = false,
                    searchResults = emptyList(),
                    searchError = if (noResult) null else friendlyMessage(e.message),
                )
            }
        }
    }

    fun clearSearch() {
        _state.value = _state.value.copy(searchResults = emptyList(), searching = false, searchError = null)
    }

    // ------------------------------------------------------------- 城市持久化

    // ------------------------------------------------------------------ 多城市

    /** 已保存的城市列表（第一个为当前城市）。 */
    private fun loadCities(): List<City> {
        val raw = prefs.getString(KEY_CITIES, null) ?: return listOf(loadCity())
        val list = raw.split(";;").mapNotNull { item ->
            val p = item.split("|")
            if (p.size < 4 || p[0].isBlank()) null
            else City(p[0], p[1], p[2], p[3])
        }
        return if (list.isEmpty()) listOf(loadCity()) else list
    }

    private fun saveCities(cities: List<City>) {
        prefs.edit()
            .putString(KEY_CITIES, cities.joinToString(";;") { "${it.id}|${it.name}|${it.adm1}|${it.adm2}" })
            .apply()
        _state.value = _state.value.copy(cities = cities)
    }

    /** 收藏当前城市（去重，最多 6 个）。 */
    fun addCity(city: City) {
        val list = _state.value.cities.toMutableList()
        if (list.none { it.id == city.id }) {
            list.add(city)
            if (list.size > 6) list.removeAt(1)
            saveCities(list)
        }
    }

    fun removeCity(city: City) {
        val list = _state.value.cities.filterNot { it.id == city.id }
        if (list.isEmpty()) return
        saveCities(list)
        if (city.id == _state.value.city.id) selectCity(list.first())
    }

    /**
     * 定位：取系统最后已知位置（或请求一次单次定位），再用和风 GeoAPI 的 `lon,lat` 反查城市。
     *
     * 没有定位权限或拿不到位置时通过 [onError] 回传提示文案。
     */
    @SuppressLint("MissingPermission")
    fun locate(onError: (String) -> Unit) {
        val context = getApplication<Application>()
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            onError("没有定位权限")
            return
        }
        _state.value = _state.value.copy(locating = true)
        val manager = context.getSystemService(LocationManager::class.java)
            ?: run { _state.value = _state.value.copy(locating = false); onError("设备不支持定位"); return }

        fun resolve(lat: Double, lon: Double) {
            viewModelScope.launch {
                try {
                    val found = repository.searchCity("%.6f,%.6f".format(lon, lat)).firstOrNull()
                    _state.value = _state.value.copy(locating = false)
                    if (found == null) {
                        onError("没有找到当前位置对应的城市")
                    } else {
                        addCity(found)
                        selectCity(found)
                    }
                } catch (e: Exception) {
                    _state.value = _state.value.copy(locating = false)
                    onError(e.message ?: "定位失败")
                }
            }
        }

        val last = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        if (last != null) {
            resolve(last.latitude, last.longitude)
            return
        }

        // 没有历史位置 → 请求一次单次定位，10 秒超时
        val provider = when {
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> null
        }
        if (provider == null) {
            _state.value = _state.value.copy(locating = false)
            onError("请先打开系统定位开关")
            return
        }
        val handler = Handler(Looper.getMainLooper())
        val timeout = Runnable {
            _state.value = _state.value.copy(locating = false)
            onError("定位超时，请稍后重试或手动搜索城市")
        }
        handler.postDelayed(timeout, 10_000)
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                manager.getCurrentLocation(provider, CancellationSignal(), context.mainExecutor) { location ->
                    handler.removeCallbacks(timeout)
                    if (location != null) {
                        resolve(location.latitude, location.longitude)
                    } else {
                        _state.value = _state.value.copy(locating = false)
                        onError("定位失败，请手动搜索城市")
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                manager.requestSingleUpdate(
                    provider,
                    object : android.location.LocationListener {
                        override fun onLocationChanged(location: android.location.Location) {
                            handler.removeCallbacks(timeout)
                            resolve(location.latitude, location.longitude)
                        }

                        override fun onProviderDisabled(p: String) = Unit
                        override fun onProviderEnabled(p: String) = Unit

                        @Deprecated("Deprecated in Java")
                        override fun onStatusChanged(p: String?, status: Int, extras: android.os.Bundle?) = Unit
                    },
                    Looper.getMainLooper(),
                )
            }
        }.onFailure {
            handler.removeCallbacks(timeout)
            _state.value = _state.value.copy(locating = false)
            onError("定位不可用：${it.message}")
        }
    }

    private fun loadCity(): City {
        val id = prefs.getString(KEY_ID, null) ?: return City.BEIJING
        return City(
            id = id,
            name = prefs.getString(KEY_NAME, null) ?: "北京",
            adm1 = prefs.getString(KEY_ADM1, null).orEmpty(),
            adm2 = prefs.getString(KEY_ADM2, null).orEmpty(),
        )
    }

    private fun saveCity(city: City) {
        prefs.edit()
            .putString(KEY_ID, city.id)
            .putString(KEY_NAME, city.name)
            .putString(KEY_ADM1, city.adm1)
            .putString(KEY_ADM2, city.adm2)
            .apply()
    }

    private fun friendlyMessage(raw: String?): String = when {
        raw == null -> "网络异常，请稍后重试"
        raw.contains("401") -> "天气服务认证失败（key 与 API Host 不匹配）"
        raw.contains("402") -> "天气接口调用次数已用完"
        raw.contains("403") -> "当前天气套餐不支持该数据"
        raw.contains("404") -> "该城市暂无天气数据"
        raw.contains("429") -> "请求过于频繁，请稍后再试"
        else -> "天气加载失败：$raw"
    }

    private companion object {
        const val KEY_CITIES = "cities"
        const val KEY_ID = "city_id"
        const val KEY_NAME = "city_name"
        const val KEY_ADM1 = "city_adm1"
        const val KEY_ADM2 = "city_adm2"
    }
}
