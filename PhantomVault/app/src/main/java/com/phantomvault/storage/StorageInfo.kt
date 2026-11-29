package com.phantomvault.storage

data class StorageInfo(
    val vaultBytes: Long = 0,
    val freeBytes: Long = 0,
    val totalBytes: Long = 0,
    val tempBytes: Long = 0
)
