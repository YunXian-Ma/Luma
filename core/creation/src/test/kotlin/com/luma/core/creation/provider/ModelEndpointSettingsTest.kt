package com.luma.core.creation.provider

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelEndpointSettingsTest {
    @Test
    fun httpAndHttpsEndpointsWithHostAndCredentialsAreConfigured() {
        assertTrue(ModelEndpointSettings("https://images.example/v1", "key", "model").isConfigured)
        assertFalse(ModelEndpointSettings("https://", "key", "model").isConfigured)
        assertTrue(ModelEndpointSettings("http://192.168.1.10:8080/v1", "key", "model").isConfigured)
        assertFalse(ModelEndpointSettings("https://images.example/v1", "", "model").isConfigured)
        assertFalse(ModelEndpointSettings("https://images.example/v1", "key", " ").isConfigured)
    }
}
