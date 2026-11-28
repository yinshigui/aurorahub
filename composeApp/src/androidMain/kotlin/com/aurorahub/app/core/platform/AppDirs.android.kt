package com.aurorahub.app.core.platform

import com.aurorahub.app.platform.AndroidPlatform
import okio.FileSystem

actual fun appDataDir(): String = AndroidPlatform.requireAppDataDir()

actual fun appFileSystem(): FileSystem = FileSystem.SYSTEM
