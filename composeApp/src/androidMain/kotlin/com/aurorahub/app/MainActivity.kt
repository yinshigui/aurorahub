package com.aurorahub.app

import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.aurorahub.app.core.log.Log
import com.aurorahub.app.platform.AndroidPlatform

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Debug 输出全部级别，Release 仅保留 WARNING 及以上，避免敏感信息进入 logcat
        Log.install(debug = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0)
        // R10/D13：显式注入应用 Context，appDataDir() 从私有只读状态派生
        AndroidPlatform.init(applicationContext)
        setContent {
            App()
        }
    }
}
