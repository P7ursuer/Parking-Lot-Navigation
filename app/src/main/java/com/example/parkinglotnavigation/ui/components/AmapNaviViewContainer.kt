package com.example.parkinglotnavigation.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.amap.api.navi.AMapNaviView
import com.amap.api.navi.AMapNaviViewListener

/**
 * 在 Compose 中承载高德导航视图（AMapNaviView），并把其生命周期
 * 绑定到当前 LifecycleOwner 的 onResume / onPause，销毁时调用 onDestroy。
 */
@Composable
fun AmapNaviViewContainer(
    viewListener: AMapNaviViewListener,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val naviView = remember {
        AMapNaviView(context).apply {
            onCreate(null)
            setAMapNaviViewListener(viewListener)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> naviView.onResume()
                Lifecycle.Event.ON_PAUSE -> naviView.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            naviView.onResume()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            naviView.onDestroy()
        }
    }

    AndroidView(factory = { naviView }, modifier = modifier)
}
