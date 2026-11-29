package com.phantomvault.appmanager

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.graphics.drawable.toBitmap
import com.phantomvault.vault.ApkMeta
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

class ParsedApk(val meta: ApkMeta, val icon: ByteArray?)

data class Validation(
    val ok: Boolean,
    val errors: List<String>,
    val warnings: List<String>,
    val meta: ApkMeta?
)

object ApkManager {
    fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    fun sha256(file: File): String {
        val d = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { ins ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val r = ins.read(buf)
                if (r < 0) break
                d.update(buf, 0, r)
            }
        }
        return hex(d.digest())
    }

    @Suppress("DEPRECATION")
    private fun signingFlag(): Int =
        if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    @Suppress("DEPRECATION")
    private fun signerDigests(info: PackageInfo): Set<String> {
        val sigs: Array<Signature>? =
            if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
        return sigs?.map { hex(MessageDigest.getInstance("SHA-256").digest(it.toByteArray())) }?.toSet() ?: emptySet()
    }

    private fun iconPng(d: Drawable): ByteArray {
        val bmp = d.toBitmap(128, 128, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private fun archiveInfo(ctx: Context, file: File): PackageInfo? {
        val pm = ctx.packageManager
        val info = pm.getPackageArchiveInfo(file.absolutePath, signingFlag()) ?: return null
        info.applicationInfo?.let { it.sourceDir = file.absolutePath; it.publicSourceDir = file.absolutePath }
        return info
    }

    /** Reads package name, version, label and icon from an APK file. Returns null if it is not a valid APK. */
    fun parse(ctx: Context, file: File): ParsedApk? {
        val pm = ctx.packageManager
        val info = runCatching { archiveInfo(ctx, file) }.getOrNull() ?: return null
        val ai = info.applicationInfo ?: return null
        val label = runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault(info.packageName)
        val icon = runCatching { iconPng(ai.loadIcon(pm)) }.getOrNull()
        return ParsedApk(
            ApkMeta(info.packageName, info.versionName ?: "", PackageInfoCompat.getLongVersionCode(info), label, ""),
            icon
        )
    }

    /** Validates a decrypted APK before it is handed to Android's installer. */
    fun validate(ctx: Context, file: File, expected: ApkMeta?): Validation {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val pm = ctx.packageManager

        val sha = sha256(file)
        if (expected != null && expected.sha256.isNotEmpty() && sha != expected.sha256) {
            errors += "Integrity check failed: the decrypted APK differs from the file that was imported."
        }
        val info = runCatching { archiveInfo(ctx, file) }.getOrNull()
        val ai = info?.applicationInfo
        if (info == null || ai == null) {
            errors += "The file is not a valid Android package or is corrupted."
            return Validation(false, errors, warnings, null)
        }
        val meta = ApkMeta(
            info.packageName, info.versionName ?: "", PackageInfoCompat.getLongVersionCode(info),
            runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault(info.packageName), sha
        )
        if (expected != null && expected.packageName != meta.packageName) {
            errors += "Package name does not match the imported record."
        }
        val newSigners = signerDigests(info)
        if (newSigners.isEmpty()) errors += "The APK is not signed, so Android will refuse to install it."
        if (ai.minSdkVersion > Build.VERSION.SDK_INT) {
            errors += "This app requires Android API ${ai.minSdkVersion} or newer (this device runs API ${Build.VERSION.SDK_INT})."
        }
        if (meta.packageName == ctx.packageName) warnings += "This package is Phantom Vault itself."

        val installed = runCatching { pm.getPackageInfo(meta.packageName, signingFlag()) }.getOrNull()
        if (installed != null) {
            val installedCode = PackageInfoCompat.getLongVersionCode(installed)
            val oldSigners = signerDigests(installed)
            if (oldSigners.isNotEmpty() && newSigners.isNotEmpty() && oldSigners != newSigners) {
                errors += "Signed with a different certificate than the installed version; Android would reject the update. Uninstall the existing app first."
            }
            when {
                meta.versionCode < installedCode -> warnings += "Older than the installed version (${installed.versionName}). Android may block the downgrade."
                meta.versionCode == installedCode -> warnings += "The same version is already installed."
                else -> warnings += "This will update the installed version ${installed.versionName}."
            }
        }
        return Validation(errors.isEmpty(), errors, warnings, meta)
    }
}
