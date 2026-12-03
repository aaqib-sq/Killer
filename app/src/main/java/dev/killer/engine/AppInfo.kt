package dev.killer.engine

data class AppInfo(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
    val isRunning: Boolean = false,
    val isStopped: Boolean = false,
    val isActive: Boolean = isRunning,
)
