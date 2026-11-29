package com.phantomvault.security

import android.app.admin.DeviceAdminReceiver

/**
 * Device Policy Controller receiver used only to request a user-approved Android
 * managed profile. It does not become device owner and cannot control the personal profile.
 */
class PrivateSpaceAdminReceiver : DeviceAdminReceiver()
