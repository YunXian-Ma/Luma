package com.luma.core.creation.provider

import android.graphics.Bitmap
import com.luma.core.common.LumaError
import com.luma.core.common.fail
import com.luma.core.creation.tools.AssetProcessingService
import com.luma.core.creation.tools.AssetSpec

/** Routes generated camera materials to the remote image model only while consent is enabled. */
class ConsentAwareAssetProcessingService(
    private val local: AssetProcessingService,
    private val remote: AssetProcessingService?,
    private val remoteConsentEnabled: () -> Boolean,
) : AssetProcessingService {
    override val adapterKey: String
        get() = if (remoteConsentEnabled()) remote?.adapterKey ?: local.adapterKey else local.adapterKey

    override suspend fun generate(spec: AssetSpec, prompt: String): Bitmap = when {
        !remoteConsentEnabled() -> local.generate(spec, prompt)
        remote != null -> remote.generate(spec, prompt)
        else -> fail(LumaError.AI_SERVICE_FAILED)
    }
}
