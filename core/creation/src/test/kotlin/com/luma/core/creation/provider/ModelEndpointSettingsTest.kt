package com.luma.core.creation.provider

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelEndpointSettingsTest {
    @Test
    fun onlyHttpsEndpointsWithHostAndCredentialsAreConfigured() {
        assertTrue(ModelEndpointSettings("https://images.example/v1", "key", "model").isConfigured)
        assertFalse(ModelEndpointSettings("https://", "key", "model").isConfigured)
        assertFalse(ModelEndpointSettings("http://images.example/v1", "key", "model").isConfigured)
        assertFalse(ModelEndpointSettings("https://images.example/v1", "", "model").isConfigured)
        assertFalse(ModelEndpointSettings("https://images.example/v1", "key", " ").isConfigured)
    }
}
