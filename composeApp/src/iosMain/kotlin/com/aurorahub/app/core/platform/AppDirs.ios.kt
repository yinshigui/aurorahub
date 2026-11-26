package com.aurorahub.app.core.platform

import platform.Foundation.NSHomeDirectory

actual fun appDataDir(): String = NSHomeDirectory() + "/Documents"
