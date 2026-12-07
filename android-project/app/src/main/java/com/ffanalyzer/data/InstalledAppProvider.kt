package com.ffanalyzer.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InstalledAppProvider(private val context: Context) {

    private val knownFreeFirePackages = setOf(
        "com.dts.freefireth",
        "com.dts.freefiremax",
        "com.dts.freefireadv"
    )

    suspend fun getInstalledLaunchableApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledApplications(0)
        }

        packages
            .filter { appInfo ->
                // Include user-installed apps and any known Free Fire variants
                val isUserApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) == 0
                val isSelf = appInfo.packageName == context.packageName
                (isUserApp || knownFreeFirePackages.contains(appInfo.packageName)) && !isSelf
            }
            .mapNotNull { appInfo ->
                try {
                    val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getPackageInfo(
                            appInfo.packageName,
                            PackageManager.PackageInfoFlags.of(0L)
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getPackageInfo(appInfo.packageName, 0)
                    }
                    val label = pm.getApplicationLabel(appInfo).toString()
                    val isFf = knownFreeFirePackages.contains(appInfo.packageName) ||
                        label.contains("Free Fire", ignoreCase = true)

                    InstalledAppInfo(
                        appName = label,
                        packageName = appInfo.packageName,
                        uid = appInfo.uid,
                        versionName = pkgInfo.versionName ?: "1.0",
                        icon = pm.getApplicationIcon(appInfo),
                        isKnownFreeFireVariant = isFf
                    )
                } catch (_: PackageManager.NameNotFoundException) {
                    null
                }
            }
            .sortedWith(
                compareByDescending<InstalledAppInfo> { it.isKnownFreeFireVariant }
                    .thenBy { it.appName.lowercase() }
            )
    }

    fun isAppInstalled(packageName: String): Boolean {
        if (packageName.isBlank()) return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getApplicationInfo(
                    packageName,
                    PackageManager.ApplicationInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getApplicationInfo(packageName, 0)
            }
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun getUidForPackage(packageName: String): Int? {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getApplicationInfo(
                    packageName,
                    PackageManager.ApplicationInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getApplicationInfo(packageName, 0)
            }
            info.uid
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }
}
