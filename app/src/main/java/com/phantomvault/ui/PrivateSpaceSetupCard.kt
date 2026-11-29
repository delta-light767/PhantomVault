package com.phantomvault.ui

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.UserManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.phantomvault.security.PrivateSpaceAdminReceiver

@Composable
fun PrivateSpaceSetupCard() {
    val context = LocalContext.current
    var status by remember {
        mutableStateOf("Creates a separate Android work profile with its own app installations and app data. Android will show its own setup and consent screens.")
    }
    val provisioner = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        status = if (result.resultCode == android.app.Activity.RESULT_OK) {
            "Android accepted the setup request. Check Android Settings for the work profile; completion is controlled by Android."
        } else {
            "Setup was cancelled or could not be completed. No profile was created by this request."
        }
    }

    GlassCard {
        SectionTitle("Private app space")
        Text(
            "Secure Folder-style separation using Android's managed-profile feature. Apps installed in that profile get separate data from their personal-profile copies. This is an Android work profile, not a Samsung Knox container or an in-app emulator.",
            color = TextPrimary,
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(8.dp))
        Button(onClick = {
            val pm = context.packageManager
            val dpm = context.getSystemService(DevicePolicyManager::class.java)
            val supported = pm.hasSystemFeature(PackageManager.FEATURE_MANAGED_USERS)
            val allowed = runCatching {
                dpm?.isProvisioningAllowed(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE) == true
            }.getOrDefault(false)
            if (!supported) {
                status = "This phone's Android build does not support managed profiles."
            } else if (!allowed) {
                status = "Android currently does not allow a new managed profile on this device. Check whether a work profile already exists or whether device policy restricts setup."
            } else {
                val admin = ComponentName(context, PrivateSpaceAdminReceiver::class.java)
                val intent = Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE).apply {
                    putExtra(
                        DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME,
                        admin.flattenToString()
                    )
                    putExtra(
                        DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_PACKAGE_NAME,
                        context.packageName
                    )
                    putExtra(
                        DevicePolicyManager.EXTRA_PROVISIONING_LOGO_URI,
                        android.net.Uri.parse("android.resource://" + context.packageName + "/mipmap/ic_launcher")
                    )
                }
                if (intent.resolveActivity(pm) == null) {
                    status = "Android does not provide a managed-profile setup handler on this device."
                } else {
                    runCatching { provisioner.launch(intent) }
                        .onFailure { status = "Could not start Android profile setup: ${it.message}" }
                }
            }
        }) {
            Text("Set up Android private profile")
        }
        Spacer(Modifier.height(6.dp))
        Text(status, color = TextMuted, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(4.dp))
        Text(
            "Important: Android may display work-profile apps in a separate launcher section with a work badge. This app cannot hide system-managed app entries or silently install APKs into the profile. Install apps through the work-profile app store or Android's own profile installer.",
            color = TextMuted,
            style = MaterialTheme.typography.bodySmall
        )
    }
}
