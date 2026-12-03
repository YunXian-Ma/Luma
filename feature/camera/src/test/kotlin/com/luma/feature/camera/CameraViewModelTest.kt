package com.luma.feature.camera

import org.junit.Assert.assertEquals
import org.junit.Test

class CameraViewModelTest {
    @Test
    fun selectedIndexIsClampedWhenEnabledCameraCountShrinks() {
        assertEquals(1, clampCameraSelectionIndex(index = 2, cameraCount = 2))
    }

    @Test
    fun selectedIndexResetsToZeroWhenNoCamerasAreEnabled() {
        assertEquals(0, clampCameraSelectionIndex(index = 2, cameraCount = 0))
    }

    @Test
    fun aiCaptureRequiresSavedConsentWhenImageModelIsAvailable() {
        assertEquals(
            RemoteAiCaptureGate.CONSENT_REQUIRED,
            remoteAiCaptureGate(usesRemoteAi = true, imageModelAvailable = true, consentEnabled = false),
        )
    }

    @Test
    fun aiCaptureIsUnavailableWithoutImageModelEvenWhenConsentWasSaved() {
        assertEquals(
            RemoteAiCaptureGate.UNAVAILABLE,
            remoteAiCaptureGate(usesRemoteAi = true, imageModelAvailable = false, consentEnabled = true),
        )
    }

    @Test
    fun localCameraCaptureDoesNotRequireRemoteConsent() {
        assertEquals(
            RemoteAiCaptureGate.ALLOW,
            remoteAiCaptureGate(usesRemoteAi = false, imageModelAvailable = false, consentEnabled = false),
        )
    }

    @Test
    fun cutoutCameraDoesNotRequireRemoteModelOrConsent() {
        assertEquals(
            RemoteAiCaptureGate.ALLOW,
            remoteAiCaptureGate(usesRemoteAi = false, imageModelAvailable = false, consentEnabled = false),
        )
    }

    @Test
    fun localStickerCameraDoesNotRequireRemoteModelOrConsent() {
        assertEquals(
            RemoteAiCaptureGate.ALLOW,
            remoteAiCaptureGate(usesRemoteAi = false, imageModelAvailable = false, consentEnabled = false),
        )
    }

    @Test
    fun aiCaptureIsAllowedAfterConsent() {
        assertEquals(
            RemoteAiCaptureGate.ALLOW,
            remoteAiCaptureGate(usesRemoteAi = true, imageModelAvailable = true, consentEnabled = true),
        )
    }
}
