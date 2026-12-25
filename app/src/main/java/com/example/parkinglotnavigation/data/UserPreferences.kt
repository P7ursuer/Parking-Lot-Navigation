package com.example.parkinglotnavigation.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 客户端本地偏好：导航设置、后台登录态、配置版本。
 *
 * 访问令牌使用 Android Keystore 的 AES/GCM 加密后落盘，不再以明文存储在 SharedPreferences。
 */
class UserPreferences(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun settings(): AppSettings = AppSettings(
        voiceGuidance = prefs.getBoolean(KEY_VOICE, true),
        distanceUnit = runCatching {
            DistanceUnit.valueOf(prefs.getString(KEY_UNIT, null) ?: DistanceUnit.METER.name)
        }.getOrDefault(DistanceUnit.METER),
        notifications = prefs.getBoolean(KEY_NOTIFY, true)
    )

    fun saveSettings(settings: AppSettings) {
        prefs.edit()
            .putBoolean(KEY_VOICE, settings.voiceGuidance)
            .putString(KEY_UNIT, settings.distanceUnit.name)
            .putBoolean(KEY_NOTIFY, settings.notifications)
            .apply()
    }

    fun token(): String? {
        val stored = prefs.getString(KEY_TOKEN, null) ?: return null
        if (!stored.startsWith(PREFIX_ENCRYPTED)) return stored
        return runCatching { decrypt(stored.removePrefix(PREFIX_ENCRYPTED)) }.getOrNull()
    }

    fun saveToken(token: String?) {
        prefs.edit().apply {
            if (token.isNullOrBlank()) {
                remove(KEY_TOKEN)
            } else {
                val encrypted = runCatching { PREFIX_ENCRYPTED + encrypt(token) }.getOrNull()
                putString(KEY_TOKEN, encrypted ?: token)
            }
        }.apply()
    }

    /** 已同步的配置包版本，用于 /api/app/bootstrap 的 rev 参数 */
    fun configRev(): Long? = prefs.getLong(KEY_CONFIG_REV, -1L).takeIf { it >= 0 }

    fun saveConfigRev(rev: Long) {
        prefs.edit().putLong(KEY_CONFIG_REV, rev).apply()
    }

    /** 缴费页上次查询的车牌，便于下次直接查询 */
    fun lastPlate(): String = prefs.getString(KEY_LAST_PLATE, "").orEmpty()

    fun saveLastPlate(plateNo: String) {
        prefs.edit().putString(KEY_LAST_PLATE, plateNo).apply()
    }

    fun user(): UserSession? {
        val phone = prefs.getString(KEY_USER_PHONE, null) ?: return null
        return UserSession(
            phone = phone,
            nickname = prefs.getString(KEY_USER_NAME, null) ?: "车主",
            method = runCatching { LoginMethod.valueOf(prefs.getString(KEY_USER_METHOD, null) ?: "") }
                .getOrDefault(LoginMethod.PHONE),
            loginAt = prefs.getLong(KEY_USER_LOGIN_AT, 0L),
            account = prefs.getString(KEY_USER_ACCOUNT, null).orEmpty()
        )
    }

    fun saveUser(user: UserSession?) {
        prefs.edit().apply {
            if (user == null) {
                remove(KEY_USER_PHONE)
                remove(KEY_USER_NAME)
                remove(KEY_USER_METHOD)
                remove(KEY_USER_LOGIN_AT)
                remove(KEY_USER_ACCOUNT)
            } else {
                putString(KEY_USER_PHONE, user.phone)
                putString(KEY_USER_NAME, user.nickname)
                putString(KEY_USER_METHOD, user.method.name)
                putLong(KEY_USER_LOGIN_AT, user.loginAt)
                putString(KEY_USER_ACCOUNT, user.account)
            }
        }.apply()
    }

    // ---------------------------------------------------------------- 令牌加解密

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val data = Base64.encodeToString(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        return "$iv:$data"
    }

    private fun decrypt(payload: String): String {
        val parts = payload.split(":")
        require(parts.size == 2) { "令牌格式不正确" }
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val data = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(data), Charsets.UTF_8)
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val PREFS = "parking_user_prefs"
        const val KEY_VOICE = "voice_guidance"
        const val KEY_UNIT = "distance_unit"
        const val KEY_NOTIFY = "notifications"
        const val KEY_TOKEN = "api_token_secure"
        const val KEY_CONFIG_REV = "config_rev"
        const val KEY_LAST_PLATE = "last_plate"
        const val KEY_USER_PHONE = "user_phone"
        const val KEY_USER_NAME = "user_name"
        const val KEY_USER_METHOD = "user_method"
        const val KEY_USER_LOGIN_AT = "user_login_at"
        const val KEY_USER_ACCOUNT = "user_account"
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "parking_token_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val PREFIX_ENCRYPTED = "enc:"
    }
}
