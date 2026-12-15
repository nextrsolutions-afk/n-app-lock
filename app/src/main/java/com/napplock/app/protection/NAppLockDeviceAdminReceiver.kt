package com.napplock.app.protection

import android.app.admin.DeviceAdminReceiver

/**
 * Receiver used only when N APP LOCK is provisioned as a managed device owner.
 * Ordinary device-admin activation alone does not grant device-owner policies.
 */
class NAppLockDeviceAdminReceiver : DeviceAdminReceiver()
