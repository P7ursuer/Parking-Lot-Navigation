package com.example.parkinglotnavigation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.parkinglotnavigation.ui.AppViewModel
import com.example.parkinglotnavigation.ui.ParkingApp
import com.example.parkinglotnavigation.ui.theme.ParkingLotNavigationTheme

class MainActivity : ComponentActivity() {

    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ParkingLotNavigationTheme {
                ParkingApp(appViewModel)
            }
        }
    }
}
