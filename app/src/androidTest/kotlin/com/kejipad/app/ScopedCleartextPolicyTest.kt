package com.kejipad.app

import android.security.NetworkSecurityPolicy
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kejipad.app.ai.OfflineModelArchive
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScopedCleartextPolicyTest {
    @Test fun onlyTheExactFixedModelMirrorHasAnOsCleartextException() {
        val mirror = OfflineModelArchive.MAINLAND_SENSEVOICE_URL.toHttpUrl().host
        val policy = NetworkSecurityPolicy.getInstance()
        assertFalse(policy.isCleartextTrafficPermitted)
        assertTrue(policy.isCleartextTrafficPermitted(mirror))
        assertFalse(policy.isCleartextTrafficPermitted("prefix.$mirror"))
        assertFalse(policy.isCleartextTrafficPermitted("portal.example.invalid"))
        assertFalse(policy.isCleartextTrafficPermitted("192.168.10.5"))
    }
}
