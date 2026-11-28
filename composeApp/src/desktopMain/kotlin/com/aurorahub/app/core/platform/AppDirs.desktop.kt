package com.aurorahub.app.core.platform

import okio.FileSystem

actual fun appDataDir(): String =
    System.getProperty("user.home") + "/.aurorahub"

actual fun appFileSystem(): FileSystem = FileSystem.SYSTEM
