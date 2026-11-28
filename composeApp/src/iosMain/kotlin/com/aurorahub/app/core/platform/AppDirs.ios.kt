package com.aurorahub.app.core.platform

import okio.FileSystem
import platform.Foundation.NSHomeDirectory

actual fun appDataDir(): String = NSHomeDirectory() + "/Documents"

actual fun appFileSystem(): FileSystem = FileSystem.SYSTEM
