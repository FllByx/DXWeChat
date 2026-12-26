package com.example.dx.service

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import java.io.File

class DxHubBridgeProvider : ContentProvider() {

    companion object {
        const val AUTHORITY = "com.example.dx.opensource.hub_bridge"
        const val METHOD_ACK = "ack"
        const val METHOD_READ_PENDING = "read_pending"
        const val METHOD_STATUS = "status"
        const val METHOD_SCAN_SMS = "scan_sms"
        const val KEY_JSON = "json"
        const val KEY_SEQ = "seq"
    }

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val ctx = context ?: return Bundle.EMPTY
        val out = Bundle()
        when (method) {
            METHOD_READ_PENDING -> {

                DxPickupNotificationService.requestRebindIfGranted(ctx)
                DxPickupNotificationService.scanActiveNotificationsNow()
                DxPickupSmsHelper.scanRecentSmsInbox(ctx, lookbackDays = 5, force = false)

                val (seq, json) = DxHubBridgeStorage.readPendingSyncQueue(ctx)
                out.putLong(KEY_SEQ, seq)
                out.putString(KEY_JSON, json)
            }
            METHOD_SCAN_SMS -> {
                DxPickupNotificationService.requestRebindIfGranted(ctx)
                val notifAdded = DxPickupNotificationService.scanActiveNotificationsNow()
                val smsAdded = DxPickupSmsHelper.scanRecentSmsInbox(ctx, lookbackDays = 7, force = true)
                val (seq, json) = DxHubBridgeStorage.readPendingSyncQueue(ctx)
                out.putInt("added", smsAdded + notifAdded)
                out.putInt("smsAdded", smsAdded)
                out.putInt("notifAdded", notifAdded)
                out.putLong(KEY_SEQ, seq)
                out.putString(KEY_JSON, json)
            }
            METHOD_STATUS -> {
                DxPickupNotificationService.requestRebindIfGranted(ctx)
                out.putBoolean("smsGranted", DxPickupSmsHelper.hasReadSmsPermission(ctx))
                out.putBoolean("smsReceiveGranted", DxPickupSmsHelper.hasReceiveSmsPermission(ctx))
                out.putBoolean("smsEnabled", DxPickupSmsHelper.isUserEnabled(ctx))
                out.putBoolean("notifGranted", DxPickupNotificationService.isPermissionGranted(ctx))
                out.putBoolean("notifConnected", DxPickupNotificationService.isEffectivelyConnected())
                out.putBoolean("notifEnabled", DxPickupNotificationService.isUserEnabled(ctx))
                out.putBoolean("sensitiveBlocked", DxPickupNotificationService.isSensitiveNotificationsBlocked(ctx))
                out.putInt("pendingCount", DxHubBridgeStorage.countPendingPickups(ctx))
            }
            METHOD_ACK -> {
                val ackSeq = extras?.getLong(KEY_SEQ, 0L) ?: arg?.toLongOrNull() ?: 0L
                DxHubBridgeStorage.ackPendingSyncQueue(ctx, ackSeq)
                out.putBoolean("ok", true)
            }
        }
        return out
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val ctx = context ?: return null
        val f = File(File(ctx.filesDir, "dx_hub_bridge"), "pending_sync.json")
        if (!f.isFile) return null
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String = "application/json"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
