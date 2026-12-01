package com.luma.feature.camera

import com.luma.core.model.camera.BuiltInCameraKey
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
            remoteAiCaptureGate(BuiltInCameraKey.AI_SUMMER_CARTOON, imageModelAvailable = true, consentEnabled = false),
        )
    }

    @Test
    fun aiCaptureIsUnavailableWithoutImageModelEvenWhenConsentWasSaved() {
        assertEquals(
            RemoteAiCaptureGate.UNAVAILABLE,
            remoteAiCaptureGate(BuiltInCameraKey.AI_SAKURA_CITY, imageModelAvailable = false, consentEnabled = true),
        )
    }

    @Test
    fun localCameraCaptureDoesNotRequireRemoteConsent() {
        assertEquals(
            RemoteAiCaptureGate.ALLOW,
            remoteAiCaptureGate(BuiltInCameraKey.NATIVE, imageModelAvailable = false, consentEnabled = false),
        )
    }

    @Test
    fun cutoutCameraDoesNotRequireRemoteModelOrConsent() {
        assertEquals(
            RemoteAiCaptureGate.ALLOW,
            remoteAiCaptureGate(BuiltInCameraKey.CUTOUT, imageModelAvailable = false, consentEnabled = false),
        )
    }

    @Test
    fun localStickerCameraDoesNotRequireRemoteModelOrConsent() {
        assertEquals(
            RemoteAiCaptureGate.ALLOW,
            remoteAiCaptureGate(BuiltInCameraKey.STICKER_SUMMER_SKY, imageModelAvailable = false, consentEnabled = false),
        )
    }

    @Test
    fun aiCaptureIsAllowedAfterConsent() {
        assertEquals(
            RemoteAiCaptureGate.ALLOW,
            remoteAiCaptureGate(BuiltInCameraKey.AI_TROPICAL_ISLAND, imageModelAvailable = true, consentEnabled = true),
        )
    }
}
