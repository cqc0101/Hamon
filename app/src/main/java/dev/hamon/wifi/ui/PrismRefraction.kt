package dev.hamon.wifi.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.layer.GraphicsLayer

/** Samples the bar through a rounded glass surface and lights its rim from above. */
@RequiresApi(33)
internal class PrismRefraction {
    private val shader = RuntimeShader("""
        uniform shader bar;
        uniform float2 center;
        uniform float2 halfSize;
        uniform float2 sampleBounds;
        uniform float radius;
        uniform float bevel;
        uniform float lift;

        half4 main(float2 point) {
            float2 local = point - center;
            float2 corner = abs(local) - halfSize + radius;
            float2 outside = max(corner, 0.0);
            float signedDistance = length(outside) + min(max(corner.x, corner.y), 0.0) - radius;
            float depth = max(-signedDistance, 0.0);
            float2 normal = length(outside) > 0.001
                ? sign(local) * normalize(outside)
                : (corner.x > corner.y ? float2(sign(local.x), 0.0) : float2(0.0, sign(local.y)));

            float rim = 1.0 - smoothstep(0.0, bevel, depth);
            float bend = rim * bevel * (0.15 + 1.12 * lift);
            float2 sampleAt = center + local * (1.0 - 0.13 * lift) - normal * bend;
            half4 pixel = bar.eval(clamp(sampleAt, float2(0.5), sampleBounds - 0.5));
            float angle = dot(normal, normalize(float2(-0.48, -1.0)));
            float highlight = exp(-depth / max(bevel * 0.10, 1.0));
            float rimOffset = (depth - bevel * 0.52) / max(bevel * 0.19, 1.0);
            float innerRim = exp(-rimOffset * rimOffset);
            pixel.rgb *= half(1.0 - innerRim * (0.035 + lift * 0.50) * (0.24 + 0.76 * abs(normal.y)));
            float glint = highlight * (0.045 + lift * (0.11 + 0.52 * max(angle, 0.0) + 0.32 * max(-angle, 0.0)));
            pixel.rgb = mix(pixel.rgb, half3(pixel.a), half(glint));
            return pixel;
        }
    """.trimIndent())

    fun apply(layer: GraphicsLayer, lens: RoundRect, width: Float, height: Float, lift: Float, bevel: Float) {
        shader.setFloatUniform("center", lens.left + lens.width / 2, lens.top + lens.height / 2)
        shader.setFloatUniform("halfSize", lens.width / 2, lens.height / 2)
        shader.setFloatUniform("sampleBounds", width, height)
        shader.setFloatUniform("radius", lens.topLeftCornerRadius.x)
        shader.setFloatUniform("lift", lift.coerceIn(0f, 1f))
        shader.setFloatUniform("bevel", bevel)
        layer.renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "bar").asComposeRenderEffect()
    }
}
