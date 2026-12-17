package com.example.parkinglotnavigation.data

import android.content.Context

/**
 * 客户端本地偏好（与数据源无关）：导航设置、收藏、数据源选择、后端登录态。
 * 本地演示数据源与后端数据源共用同一份偏好，切换数据源不会丢失设置。
 */
class UserPreferences(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun settings(): AppSettings = AppSettings(
        voiceGuidance = prefs.getBoolean(KEY_VOICE, true),
        distanceUnit = runCatching {
            DistanceUnit.valueOf(prefs.getString(KEY_UNIT, null) ?: DistanceUnit.METER.name)
        }.getOrDefault(DistanceUnit.METER),
        notifications = prefs.getBoolean(KEY_NOTIFY, true),
        dataSource = runCatching {
            DataSourceType.valueOf(prefs.getString(KEY_SOURCE, null) ?: DataSourceType.LOCAL.name)
        }.getOrDefault(DataSourceType.LOCAL)
    )

    fun saveSettings(settings: AppSettings) {
        prefs.edit()
            .putBoolean(KEY_VOICE, settings.voiceGuidance)
            .putString(KEY_UNIT, settings.distanceUnit.name)
            .putBoolean(KEY_NOTIFY, settings.notifications)
            .putString(KEY_SOURCE, settings.dataSource.name)
            .apply()
    }

    fun favorites(): Set<String> = prefs.getStringSet(KEY_FAVORITES, null)?.toSet() ?: emptySet()

    fun saveFavorites(favorites: Set<String>) {
        prefs.edit().putStringSet(KEY_FAVORITES, favorites).apply()
    }

    fun token(): String? = prefs.getString(KEY_TOKEN, null)

    fun saveToken(token: String?) {
        prefs.edit().apply {
            if (token.isNullOrBlank()) remove(KEY_TOKEN) else putString(KEY_TOKEN, token)
        }.apply()
    }

    fun user(): UserSession? {
        val phone = prefs.getString(KEY_USER_PHONE, null) ?: return null
        return UserSession(
            phone = phone,
            nickname = prefs.getString(KEY_USER_NAME, null) ?: "车主",
            method = runCatching { LoginMethod.valueOf(prefs.getString(KEY_USER_METHOD, null) ?: "") }
                .getOrDefault(LoginMethod.PHONE),
            loginAt = prefs.getLong(KEY_USER_LOGIN_AT, 0L)
        )
    }

    fun saveUser(user: UserSession?) {
        prefs.edit().apply {
            if (user == null) {
                remove(KEY_USER_PHONE)
                remove(KEY_USER_NAME)
                remove(KEY_USER_METHOD)
                remove(KEY_USER_LOGIN_AT)
            } else {
                putString(KEY_USER_PHONE, user.phone)
                putString(KEY_USER_NAME, user.nickname)
                putString(KEY_USER_METHOD, user.method.name)
                putLong(KEY_USER_LOGIN_AT, user.loginAt)
            }
        }.apply()
    }

    private companion object {
        const val PREFS = "parking_user_prefs"
        const val KEY_VOICE = "voice_guidance"
        const val KEY_UNIT = "distance_unit"
        const val KEY_NOTIFY = "notifications"
        const val KEY_SOURCE = "data_source"
        const val KEY_FAVORITES = "favorites"
        const val KEY_TOKEN = "api_token"
        const val KEY_USER_PHONE = "user_phone"
        const val KEY_USER_NAME = "user_name"
        const val KEY_USER_METHOD = "user_method"
        const val KEY_USER_LOGIN_AT = "user_login_at"
    }
}
