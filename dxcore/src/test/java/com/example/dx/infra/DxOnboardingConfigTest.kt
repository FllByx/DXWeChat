package com.example.dx.infra

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DxOnboardingConfigTest {

    @Test
    fun existingUserWithAcceptedDisclaimerStillTriggersOnboarding() {
        val cfg = DxConfig(InMemoryConfigStore())

        cfg.setDisclaimerAccepted(true)
        cfg.setFeatureEnabled("anti_revoke", true)

        assertTrue(cfg.isDisclaimerAccepted())
        assertEquals(0, cfg.getOnboardingCompletedVersion())
        assertFalse("Existing users must still walk through onboarding after upgrade", cfg.isOnboardingCompleted())

        cfg.setOnboardingCompleted(true)
        assertTrue(cfg.isOnboardingCompleted())
        assertEquals(DxConfig.CURRENT_ONBOARDING_VERSION, cfg.getOnboardingCompletedVersion())

        cfg.setOnboardingCompleted(false)
        assertFalse(cfg.isOnboardingCompleted())
    }
}
