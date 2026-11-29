package com.phantomvault.appmanager

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.graphics.drawable.toBitmap

data class InstalledApp(
    val label: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val icon: ImageBitmap?,
    val isSystem: Boolean,
    val launchable: Boolean
)

object InstalledApps {
    @Suppress("DEPRECATION")
    fun load(ctx: Context, includeSystem: Boolean): List<InstalledApp> {
        val pm = ctx.packageManager
        val packages = if (Build.VERSION.SDK_INT >= 33) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
        } else pm.getInstalledPackages(0)
        return packages.mapNotNull { pi ->
            val ai = pi.applicationInfo ?: return@mapNotNull null
            val system = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            if (system && !includeSystem) return@mapNotNull null
            InstalledApp(
                label = runCatching { ai.loadLabel(pm).toString() }.getOrDefault(pi.packageName),
                packageName = pi.packageName,
                versionName = pi.versionName ?: "",
                versionCode = PackageInfoCompat.getLongVersionCode(pi),
                icon = runCatching { ai.loadIcon(pm).toBitmap(96, 96).asImageBitmap() }.getOrNull(),
                isSystem = system,
                launchable = pm.getLaunchIntentForPackage(pi.packageName) != null
            )
        }.sortedBy { it.label.lowercase() }
    }
}
