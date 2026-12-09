package com.kejipad.companion

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class CaptureActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == RemoteCameraCoordinator.ACTION_REJECT_CAPTURE) {
            val reqId = intent.getStringExtra(RemoteCameraCoordinator.EXTRA_REQUEST_ID).orEmpty()
            if (reqId.isNotBlank()) {
                RemoteCameraCoordinator.attachAndGetStore(context)
                RemoteCameraCoordinator.rejectRequest(reqId)
            }
        }
    }
}
