package com.luma.core.image.edit

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import com.luma.core.model.edit.PhotoEditParams

/**
 * 基于 Android [RenderEffect]（API 31+）和 AGSL [RuntimeShader]（API 33+）的硬件加速 GPU 预览工具。
 * 全分辨率导出与低版本系统则由 [PhotoEditRenderer] 执行完全一致的像素级数学运算。
 */
object GpuEditEffect {
    /** 当前系统是否支持 [RenderEffect]（Android 12 / API 31+）。 */
    fun supportsRenderEffect(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    /** 当前系统是否支持 AGSL [RuntimeShader]（Android 13 / API 33+）。 */
    fun supportsRuntimeShader(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** 在 API 31+ 上构建用于均匀模糊预览的 GPU [RenderEffect]。 */
    @RequiresApi(Build.VERSION_CODES.S)
    fun blurRenderEffect(radiusPx: Float): RenderEffect? {
        if (radiusPx < 0.5f) return null
        return RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
    }

    /**
     * 在 Android 13+（API 33+）上构建基于 AGSL [RuntimeShader] 的 [RenderEffect]，
     * 用于实时 GPU 曝光与色彩调节预览。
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
