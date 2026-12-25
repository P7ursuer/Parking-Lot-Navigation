@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.parkinglotnavigation.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.parkinglotnavigation.BuildConfig
import com.example.parkinglotnavigation.ui.components.AppIcons
import com.example.parkinglotnavigation.ui.theme.Teal700
import kotlinx.coroutines.delay

@Composable
fun LoginScreen(
    onPhoneLogin: (phone: String, code: String) -> Unit,
    onAccountLogin: (username: String, password: String) -> Unit,
    onRequestCode: (phone: String) -> Unit,
    onOpenRegister: () -> Unit,
    loginBusy: Boolean,
    loginError: String?,
    smsHint: String?,
    smsSending: Boolean
) {
    var accountMode by rememberSaveable { mutableStateOf(true) }
    var account by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var countdown by rememberSaveable { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(countdown) {
        if (countdown > 0) {
            delay(1_000)
            countdown -= 1
        }
    }

    LaunchedEffect(smsHint) {
        if (smsHint != null) {
            snackbarHostState.showSnackbar("验证码已发送")
        }
    }

    fun validate(): Boolean {
        error = if (accountMode) {
            when {
                account.isBlank() -> "请输入账号"
                password.isBlank() -> "请输入密码"
                else -> null
            }
        } else {
            when {
                !phone.matches(Regex("^1\\d{10}$")) -> "请输入正确的 11 位手机号"
                code.length != 6 -> "请输入 6 位验证码"
                else -> null
            }
        }
        return error == null
    }

    val message = error ?: loginError

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
        ) {
            Spacer(Modifier.height(56.dp))
            Surface(
                modifier = Modifier.size(64.dp),
                shape = RoundedCornerShape(20.dp),
                color = Teal700
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "P",
                        color = Color.White,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = "泊车通",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "室内级导航 · 车位预约 · 一键进场",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(32.dp))
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text(
                        text = "登录",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = accountMode,
                            onClick = {
                                accountMode = true
                                error = null
                            },
                            label = { Text("账号密码") }
                        )
                        FilterChip(
                            selected = !accountMode,
                            onClick = {
                                accountMode = false
                                error = null
                            },
                            label = { Text("手机验证码") }
                        )
                    }
                    Spacer(Modifier.height(12.dp))

                    if (accountMode) {
                        OutlinedTextField(
                            value = account,
                            onValueChange = {
                                account = it.trim().take(20)
                                error = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("账号") },
                            leadingIcon = { Icon(AppIcons.Person, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it.take(16)
                                error = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("密码") },
                            leadingIcon = { Icon(AppIcons.Lock, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                    } else {
                        OutlinedTextField(
                            value = phone,
                            onValueChange = {
                                phone = it.filter(Char::isDigit).take(11)
                                error = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("手机号") },
                            leadingIcon = { Icon(AppIcons.Phone, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = code,
                            onValueChange = {
                                code = it.filter(Char::isDigit).take(6)
                                error = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("验证码") },
                            leadingIcon = { Icon(AppIcons.Lock, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            trailingIcon = {
                                TextButton(
                                    enabled = countdown == 0 && phone.length == 11 && !smsSending,
                                    onClick = {
                                        countdown = 60
                                        onRequestCode(phone)
                                    }
                                ) {
                                    Text(
                                        if (countdown > 0) "${countdown}s"
                                        else if (smsSending) "发送中" else "获取验证码"
                                    )
                                }
                            }
                        )
                        if (smsHint != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "开发环境验证码：$smsHint",
                                color = Teal700,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    if (message != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = {
                            if (!validate()) return@Button
                            if (accountMode) onAccountLogin(account, password)
                            else onPhoneLogin(phone, code)
                        },
                        enabled = !loginBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (loginBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.size(10.dp))
                        }
                        Text("登录")
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "还没有账号？",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onOpenRegister) {
                            Text("立即注册")
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = Teal700.copy(alpha = 0.06f)
            ) {
                Text(
                    text = "车场与室内导航数据由后台管理系统统一下发，请确认服务已启动" +
                        "（当前地址 ${BuildConfig.API_BASE_URL}，手机与电脑需在同一局域网）。" +
                        "首次进入时客户端会自动同步配置包。",
                    modifier = Modifier.padding(14.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(24.dp))
            Text(
                text = "登录即表示同意《用户协议》与《隐私政策》。我们仅在室外导航与停车场地理围栏判断时使用您的位置信息，并加密传输。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(32.dp))
        }
    }
}
