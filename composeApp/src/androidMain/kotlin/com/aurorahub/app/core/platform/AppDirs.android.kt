package com.aurorahub.app.core.platform

import com.aurorahub.app.platform.AndroidPlatform

actual fun appDataDir(): String = AndroidPlatform.filesDir
