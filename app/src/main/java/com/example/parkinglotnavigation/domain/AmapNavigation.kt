package com.example.parkinglotnavigation.domain

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.parkinglotnavigation.data.ParkingLot

/**
 * 室外导航（第一段导航）。
 *
 * 正式接入高德地图 SDK 时，在此处替换为 AMapNavi 的路线规划与语音播报；
 * 当前版本采用“调起高德地图 App”的方式完成室外驾车导航，
 * 导航终点固定为停车场入口坐标（而非停车场中心点）。
 */
object AmapNavigation {

    fun openOutdoorNavigation(context: Context, lot: ParkingLot): Boolean {
        val name = Uri.encode(lot.entranceName)
        val appUri = Uri.parse(
            "androidamap://navi?sourceApplication=ParkingLotNavigation" +
                "&poiname=$name&lat=${lot.latitude}&lon=${lot.longitude}&dev=0&style=2"
        )
        return try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, appUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        } catch (e: ActivityNotFoundException) {
            openWebNavigation(context, lot)
        } catch (e: SecurityException) {
            openWebNavigation(context, lot)
        }
    }

    private fun openWebNavigation(context: Context, lot: ParkingLot): Boolean {
        val name = Uri.encode(lot.entranceName)
        val webUri = Uri.parse(
            "https://uri.amap.com/navigation?to=${lot.longitude},${lot.latitude},$name" +
                "&mode=car&policy=1&src=parkinglotnavigation&coordinate=gaode&callnative=0"
        )
        return try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, webUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "未找到可用的地图应用", Toast.LENGTH_SHORT).show()
            false
        }
    }
}
