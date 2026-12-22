package com.example.parkinglotnavigation.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.parkinglotnavigation.BuildConfig
import com.example.parkinglotnavigation.data.ApiClient
import com.example.parkinglotnavigation.data.AppSettings
import com.example.parkinglotnavigation.data.DataSourceType
import com.example.parkinglotnavigation.data.DistanceUnit
import com.example.parkinglotnavigation.data.LoginMethod
import com.example.parkinglotnavigation.data.ParkingDataSource
import com.example.parkinglotnavigation.data.ParkingRepository
import com.example.parkinglotnavigation.data.ParkingState
import com.example.parkinglotnavigation.data.RemoteParkingDataSource
import com.example.parkinglotnavigation.data.ReserveResult
import com.example.parkinglotnavigation.data.SyncStatus
import com.example.parkinglotnavigation.data.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

sealed interface AppScreen {
    data object Login : AppScreen
    data object Main : AppScreen
    data class ParkingDetail(val lotId: String) : AppScreen
    data class SpotMap(val lotId: String) : AppScreen
    data class OutdoorNavigation(val lotId: String, val reservationId: String) : AppScreen
    data class IndoorNavigation(val lotId: String, val reservationId: String) : AppScreen
    data object History : AppScreen
    data object Settings : AppScreen
}

enum class MainTab { HOME, FAVORITES, PROFILE }

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = UserPreferences(application)

    /** 当前数据源（本地演示 / 后端接口），可在设置页切换 */
    private val sourceFlow = MutableStateFlow(createSource(preferences.settings().dataSource))

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<ParkingState> = sourceFlow
        .flatMapLatest { it.state }
        .stateIn(viewModelScope, SharingStarted.Eagerly, sourceFlow.value.state.value)

    @OptIn(ExperimentalCoroutinesApi::class)
    val syncStatus: StateFlow<SyncStatus> = sourceFlow
        .flatMapLatest { it.syncStatus }
        .stateIn(viewModelScope, SharingStarted.Eagerly, sourceFlow.value.syncStatus.value)

    var dataSourceType by mutableStateOf(sourceFlow.value.kind)
        private set

    var loginBusy by mutableStateOf(false)
        private set

    var loginError by mutableStateOf<String?>(null)
        private set

    /** 后端地址（来自 BuildConfig.API_BASE_URL，可在 gradle 用 -PAPI_BASE_URL 覆盖） */
    val serverUrl: String get() = BuildConfig.API_BASE_URL

    private val source: ParkingDataSource get() = sourceFlow.value

    private val stack = mutableStateListOf<AppScreen>()

    var activeTab by mutableStateOf(MainTab.HOME)
        private set

    init {
        stack += if (source.state.value.user == null) AppScreen.Login else AppScreen.Main
        // 后端返回 401（令牌失效）时自动回到登录页
        viewModelScope.launch {
            state.collect { snapshot ->
                if (snapshot.user == null && currentScreen != AppScreen.Login) {
                    stack.clear()
                    stack += AppScreen.Login
                }
            }
        }
    }

    val currentScreen: AppScreen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    fun navigate(screen: AppScreen) {
        when (screen) {
            AppScreen.Main, AppScreen.Login -> {
                stack.clear()
                stack += screen
            }

            else -> stack += screen
        }
    }

    fun back() {
        if (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
        }
    }

    fun replaceTop(screen: AppScreen) {
        if (stack.isEmpty()) {
            stack += screen
        } else {
            stack[stack.lastIndex] = screen
        }
    }

    fun switchTab(tab: MainTab) {
        activeTab = tab
        if (currentScreen != AppScreen.Main) {
            stack.clear()
            stack += AppScreen.Main
        }
    }

    // ---------------------------------------------------------------- 数据源

    fun switchDataSource(type: DataSourceType) {
        if (type == source.kind) return
        preferences.saveSettings(preferences.settings().copy(dataSource = type))
        source.close()
        val next = createSource(type)
        sourceFlow.value = next
        dataSourceType = type
        loginError = null
        loginBusy = false
        activeTab = MainTab.HOME
        stack.clear()
        stack += AppScreen.Login
    }

    private fun createSource(type: DataSourceType): ParkingDataSource = when (type) {
        DataSourceType.LOCAL -> ParkingRepository(getApplication())
        DataSourceType.REMOTE -> RemoteParkingDataSource(getApplication(), preferences, BuildConfig.API_BASE_URL)
    }

    // ---------------------------------------------------------------- 账号

    fun loginWithPhone(phone: String, code: String) = login(phone, code, LoginMethod.PHONE)

    fun loginWithWechat() = login("13800001234", DEMO_SMS_CODE, LoginMethod.WECHAT)

    private fun login(phone: String, code: String, method: LoginMethod) {
        if (loginBusy) return
        viewModelScope.launch {
            loginBusy = true
            loginError = null
            val result = source.login(phone, code, method)
            loginBusy = false
            result.onSuccess { enterHome() }
            result.onFailure { loginError = it.message ?: "登录失败，请稍后重试" }
        }
    }

    /** 请求短信验证码：仅后台模式需要调用接口（本地演示模式验证码固定） */
    fun requestSmsCode(phone: String) {
        if (source.kind != DataSourceType.REMOTE) return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    ApiClient(serverUrl).post("/api/app/auth/sms-code", JSONObject().put("phone", phone))
                }
            }
        }
    }

    private fun enterHome() {
        activeTab = MainTab.HOME
        stack.clear()
        stack += AppScreen.Main
    }

    fun logout() {
        viewModelScope.launch {
            source.logout()
            loginError = null
            stack.clear()
            stack += AppScreen.Login
        }
    }

    // ---------------------------------------------------------------- 预约

    suspend fun reserve(lotId: String, floorId: String, spotId: String): ReserveResult =
        source.reserve(lotId, floorId, spotId)

    fun cancelReservation(reservationId: String) {
        viewModelScope.launch { source.cancelReservation(reservationId) }
    }

    fun markArrived(reservationId: String) {
        viewModelScope.launch {
            source.markArrived(reservationId)
            activeTab = MainTab.PROFILE
            stack.clear()
            stack += AppScreen.Main
        }
    }

    // ---------------------------------------------------------------- 偏好

    fun toggleFavorite(lotId: String) = source.toggleFavorite(lotId)

    fun setVoiceGuidance(enabled: Boolean) = source.setVoiceGuidance(enabled)

    fun setDistanceUnit(unit: DistanceUnit) = source.setDistanceUnit(unit)

    fun setNotifications(enabled: Boolean) = source.setNotifications(enabled)

    fun settings(): AppSettings = state.value.settings

    override fun onCleared() {
        source.close()
        super.onCleared()
    }

    private companion object {
        const val DEMO_SMS_CODE = "123456"
    }
}
