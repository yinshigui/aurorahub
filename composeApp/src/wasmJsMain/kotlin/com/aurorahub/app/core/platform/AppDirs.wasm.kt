package com.aurorahub.app.core.platform

import com.aurorahub.app.core.store.LocalStorageFileSystem
import okio.FileSystem

/** 浏览器无真实文件系统，数据目录仅作 localStorage 键前缀 */
actual fun appDataDir(): String = "/aurorahub"

/** localStorage 模拟文件系统（见 core/store/LocalStorageFileSystem.kt） */
actual fun appFileSystem(): FileSystem = LocalStorageFileSystem()
