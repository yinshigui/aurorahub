package com.aurorahub.app.core.platform

import okio.FileSystem

/** 应用私有数据目录（本地存储根目录），各端各自实现 */
expect fun appDataDir(): String

/** 平台文件系统：android/desktop/ios 用系统 FS，web 用 localStorage 模拟 */
expect fun appFileSystem(): FileSystem
