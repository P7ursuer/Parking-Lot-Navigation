package com.example.parkinglotnavigation

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.example.parkinglotnavigation.ui.AppViewModel
import com.example.parkinglotnavigation.ui.ParkingApp
import com.example.parkinglotnavigation.ui.theme.ParkingLotNavigationTheme

class MainActivity : ComponentActivity() {

    private val appViewModel: AppViewModel by viewModels()

    private val localNetworkPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* 拒绝后局域网请求会被系统拦截，登录页会提示无法连接后台管理系统 */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ensureLocalNetworkPermission()
        setContent {
            ParkingLotNavigationTheme {
                ParkingApp(appViewModel)
            }
        }
    }

    /**
     * Android 17（API 37）起，targetSdk ≥ 37 的应用默认禁止访问局域网，
     * 必须运行时申请 ACCESS_LOCAL_NETWORK，否则访问后台（如 192.168.x.x）会超时。
     */
    private fun ensureLocalNetworkPermission() {
        if (Build.VERSION.SDK_INT < 37) return
        val permission = "android.permission.ACCESS_LOCAL_NETWORK"
        if (checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) return
        localNetworkPermission.launch(permission)
    }
}
