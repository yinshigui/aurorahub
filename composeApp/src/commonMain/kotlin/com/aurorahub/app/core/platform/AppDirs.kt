package com.aurorahub.app.core.platform

/** 应用私有数据目录（本地存储根目录），三端各自实现 */
expect fun appDataDir(): String
