package com.luma.core.image.edit

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import com.luma.core.model.edit.PhotoEditParams

/**
 * Hardware-accelerated GPU preview helpers using Android [RenderEffect] (API 31+) and AGSL [RuntimeShader]
 * (API 33+). Full-resolution exports and older API levels use [PhotoEditRenderer] for identical pixel math.
 */
object GpuEditEffect {
    fun supportsRenderEffect(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    fun supportsRuntimeShader(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** Builds a GPU [RenderEffect] for uniform blur preview on API 31+. */
    @RequiresApi(Build.VERSION_CODES.S)
    fun blurRenderEffect(radiusPx: Float): RenderEffect? {
        if (radiusPx < 0.5f) return null
        return RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
    }

    /**
     * Builds an AGSL [RuntimeShader]-backed [RenderEffect] for real-time GPU exposure & color adjustments
     * on Android 13+ (API 33+).
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun colorAdjustRenderEffect(params: PhotoEditParams): RenderEffect {
        val shader = RuntimeShader(COLOR_GRADE_AGSL)
        shader.setFloatUniform("uBrightness", params.brightness)
        shader.setFloatUniform("uContrast", params.contrast)
        shader.setFloatUniform("uSaturation", params.saturation)
        shader.setFloatUniform("uTemperature", params.temperature)
        shader.setFloatUniform("uTint", params.tint)
        return RenderEffect.createRuntimeShaderEffect(shader, "uImage")
    }

    private const val COLOR_GRADE_AGSL = """
        uniform shader uImage;
        uniform float uBrightness;
        uniform float uContrast;
        uniform float uSaturation;
        uniform float uTemperature;
        uniform float uTint;

        half4 main(float2 coord) {
            half4 px = uImage.eval(coord);
            float3 rgb = float3(px.rgb);

            // Saturation
            float luma = dot(rgb, float3(0.299, 0.587, 0.114));
            rgb = mix(float3(luma), rgb, uSaturation);

            // Temperature & Tint
            rgb.r *= (1.0 + 0.18 * uTemperature + 0.10 * uTint);
            rgb.g *= (1.0 - 0.14 * uTint);
            rgb.b *= (1.0 - 0.22 * uTemperature + 0.10 * uTint);

            // Contrast & Brightness
            rgb = (rgb - 0.5) * uContrast + 0.5 + uBrightness;

            return half4(clamp(rgb, 0.0, 1.0), px.a);
        }
    """
}
