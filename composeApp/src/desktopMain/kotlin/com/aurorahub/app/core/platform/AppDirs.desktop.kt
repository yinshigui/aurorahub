package com.aurorahub.app.core.platform

actual fun appDataDir(): String =
    System.getProperty("user.home") + "/.aurorahub"
