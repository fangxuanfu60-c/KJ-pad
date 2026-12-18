package com.kejipad.app

import com.kejipad.app.data.CredentialSlots
import com.kejipad.app.data.credentialLoadPlan
import com.kejipad.app.model.AppSettings
import com.kejipad.app.model.SavedModelProfile
import org.junit.Assert.*
import org.junit.Test

class CredentialVaultPolicyTest {
    @Test fun activeAndProfileSecretsAreIndependentAndRoundTrip() {
        val a = SavedModelProfile("mock-1", "Synthetic", "llm", "", "sample-1", "")
        val b = a.copy(targetType = "asr", apiKey = "sample-2", apiSecret = "sample-3")
        val settings = AppSettings(deepseekApiKey = "chat-example", asrApiKey = "asr-example",
            asrApiSecret = "secret-example", visionApiKey = "vision-example", tavilyApiKey = "search-example",
            remoteCameraPin = "1122", savedModelProfiles = listOf(a, b))
        val values = CredentialSlots.of(settings)
        val scrubbed = CredentialSlots.apply(settings, emptyMap())
        assertTrue(CredentialSlots.of(scrubbed).isEmpty())
        assertEquals(settings, CredentialSlots.apply(scrubbed, values))
        assertEquals(9, values.size)
        assertEquals("", CredentialSlots.apply(scrubbed, values).savedModelProfiles.first().apiSecret)
    }

    @Test fun migrationIsIdempotentAndDoesNotResurrectDeletedKeysFromLegacyBackup() {
        val legacy = mapOf("chat" to "synthetic-legacy")
        assertTrue(credentialLoadPlan(legacy, null, false).needsVerifiedWrite)
        assertEquals(legacy, credentialLoadPlan(legacy, null, false).active)
        val current = mapOf("vision" to "synthetic-current")
        assertFalse(credentialLoadPlan(legacy, current, true).needsVerifiedWrite)
        assertEquals(current, credentialLoadPlan(legacy, current, true).active)
        assertTrue(credentialLoadPlan(legacy, emptyMap(), true).active.isEmpty())
    }

    @Test fun interruptedEndpointSwitchRecoversOnlyItsMatchingCredentialGeneration() {
        val old = AppSettings(deepseekBaseUrl = "https://old.invalid/v1", deepseekApiKey = "old-synthetic",
            remoteCameraHost = "192.0.2.10", remoteCameraPin = "1111")
        val new = old.copy(deepseekBaseUrl = "https://new.invalid/v1", deepseekApiKey = "new-synthetic",
            remoteCameraHost = "192.0.2.11", remoteCameraPin = "2222")
        val disk = CredentialSlots.bind(CredentialSlots.bind(emptyMap(), old), new)
        assertEquals("old-synthetic", CredentialSlots.forConfig(disk, old)["chat"])
        assertEquals("new-synthetic", CredentialSlots.forConfig(disk, new)["chat"])
        assertEquals("1111", CredentialSlots.forConfig(disk, old)["camera-pin"])
        assertThrows(IllegalStateException::class.java) {
            CredentialSlots.forConfig(disk, old.copy(deepseekBaseUrl = "https://other.invalid/v1"))
        }
        val cleared = CredentialSlots.bind(disk, new.copy(deepseekApiKey = "", remoteCameraPin = ""))
        assertTrue(CredentialSlots.forConfig(cleared, new).isEmpty())
    }

    @Test fun markedSnapshotWithoutVaultFailsInsteadOfFallingBackToPlaintext() {
        assertThrows(IllegalStateException::class.java) {
            credentialLoadPlan(mapOf("chat" to "synthetic-legacy"), null, true)
        }
    }
}
