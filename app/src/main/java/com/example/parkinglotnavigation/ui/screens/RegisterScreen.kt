@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.parkinglotnavigation.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.parkinglotnavigation.data.CaptchaChallenge
import com.example.parkinglotnavigation.ui.components.AppIcons
import com.example.parkinglotnavigation.ui.components.AppTopBar
import com.example.parkinglotnavigation.ui.theme.Teal700

/** 账号：4-20 位，字母开头，可含数字与下划线 */
private val ACCOUNT_REGEX = Regex("^[A-Za-z][A-Za-z0-9_]{3,19}$")

/** 密码：8-16 位，至少同时包含字母与数字 */
private val PASSWORD_REGEX = Regex("^(?=.*[A-Za-z])(?=.*\\d).{8,16}$")

@Composable
fun RegisterScreen(
    captcha: CaptchaChallenge?,
    captchaLoading: Boolean,
    registerBusy: Boolean,
    registerError: String?,
    onRefreshCaptcha: () -> Unit,
    onBack: () -> Unit,
    onRegister: (username: String, password: String, captchaCode: String, agreed: Boolean) -> Unit
) {
    var account by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var captchaCode by rememberSaveable { mutableStateOf("") }
    var agreed by rememberSaveable { mutableStateOf(false) }
    var attempted by remember { mutableStateOf(false) }

    // 实时校验：输入后立即提示，未输入时不提前报错
    val accountError = when {
        account.isEmpty() -> if (attempted) "请输入账号" else null
        !ACCOUNT_REGEX.matches(account) -> "账号需为 4-20 位，字母开头，可含数字或下划线"
        else -> null
    }
    val passwordError = when {
        password.isEmpty() -> if (attempted) "请输入密码" else null
        !PASSWORD_REGEX.matches(password) -> "密码需为 8-16 位，且同时包含字母和数字"
        else -> null
    }
    val captchaError = if (attempted && captchaCode.length != 4) "请输入 4 位图形验证码" else null
    val passwordStrength = when {
        password.isEmpty() -> "建议 8-16 位，需同时包含字母与数字"
        PASSWORD_REGEX.matches(password) -> "密码强度符合要求"
        else -> "密码强度不足：需 8-16 位且同时包含字母和数字"
    }

    val captchaBitmap = remember(captcha?.image) {
        captcha?.image?.let { raw ->
            val bytes = runCatching {
                Base64.decode(raw.substringAfter("base64,"), Base64.DEFAULT)
            }.getOrNull()
            bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
        }
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar(title = "注册账号", subtitle = "账号密码注册", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp)
        ) {
            Text(
                text = "创建泊车通账号",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "注册后可直接登录，账号与密码请妥善保管",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(Modifier.padding(20.dp)) {
                    OutlinedTextField(
                        value = account,
                        onValueChange = {
                            account = it.trim().take(20)
                            attempted = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("账号") },
                        placeholder = { Text("4-20 位，字母开头") },
                        leadingIcon = { Icon(AppIcons.Person, contentDescription = null) },
                        isError = accountError != null,
                        supportingText = {
                            Text(accountError ?: "可含数字与下划线，注册后不可修改")
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it.take(16)
                            attempted = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("密码") },
                        leadingIcon = { Icon(AppIcons.Lock, contentDescription = null) },
                        isError = passwordError != null,
                        supportingText = {
                            Text(
                                text = passwordError ?: passwordStrength,
                                color = when {
                                    passwordError != null -> MaterialTheme.colorScheme.error
                                    PASSWORD_REGEX.matches(password) -> Teal700
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = captchaCode,
                            onValueChange = {
                                captchaCode = it.filter(Char::isLetterOrDigit).uppercase().take(4)
                                attempted = false
                            },
                            modifier = Modifier.weight(1f),
                            label = { Text("图形验证码") },
                            isError = captchaError != null,
                            supportingText = captchaError?.let { { Text(it) } },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Surface(
                            modifier = Modifier
                                .width(120.dp)
                                .height(52.dp)
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable(enabled = !captchaLoading) { onRefreshCaptcha() },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (captchaLoading || captchaBitmap == null) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Image(
                                        bitmap = captchaBitmap,
                                        contentDescription = "图形验证码，点击刷新",
                                        modifier = Modifier.fillMaxSize().padding(4.dp),
                                        contentScale = ContentScale.Fit
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        enabled = !captchaLoading,
                        onClick = onRefreshCaptcha,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("看不清？换一张")
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { agreed = !agreed },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = agreed,
                            onCheckedChange = { agreed = it }
                        )
                        Text(
                            text = "我已阅读并同意《用户协议》与《隐私政策》",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (!agreed) {
                        Text(
                            text = "请勾选协议后注册",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    val message = registerError
                    if (message != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            attempted = true
                            val invalid = !ACCOUNT_REGEX.matches(account) ||
                                !PASSWORD_REGEX.matches(password) ||
                                captchaCode.length != 4
                            if (invalid) return@Button
                            onRegister(account, password, captchaCode, agreed)
                        },
                        // 防抖：提交中置灰；未勾选协议不可注册
                        enabled = !registerBusy && agreed,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (registerBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.size(10.dp))
                        }
                        Text("注册")
                    }

                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "已有账号？",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onBack) {
                            Text("返回登录")
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
