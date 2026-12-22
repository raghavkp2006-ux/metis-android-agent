@file:Suppress("MagicNumber") // Animation and gradient parameters.

package dev.metis.agent.presentation.navigation

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.platform.LocalView
import kotlin.math.sin

@Composable
internal fun VoiceOrb(clock: FloatState, volume: State<Float>, modifier: Modifier) {
    if (Build.VERSION.SDK_INT >= 33 && LocalView.current.isHardwareAccelerated) {
        CloudOrb(clock, volume, modifier)
    } else {
        Canvas(modifier) {
            val t = clock.floatValue
            val v = volume.value
            val radius = size.minDimension * (0.46f + 0.01f * sin(t * 2f) + v * 0.03f)
            val shift = radius * (0.12f * sin(t) - 0.25f * v)
            val axis = Offset(radius * 0.42f, radius * 0.94f)
            drawCircle(Brush.linearGradient(
                0f to Color(0xFF00ABE4), 0.36f to Color(0xFF00BAF0),
                0.57f to Color(0xFFE2F6FF), 1f to Color(0xFF9FDBFA),
                start = center - axis + Offset(0f, shift), end = center + axis + Offset(0f, shift),
            ), radius)
        }
    }
}

@RequiresApi(33)
@Composable
private fun CloudOrb(clock: FloatState, volume: State<Float>, modifier: Modifier) {
    val shader = remember { RuntimeShader(CLOUDS) }
    val brush = remember(shader) { ShaderBrush(shader) }
    Canvas(modifier) {
        val t = clock.floatValue
        val v = volume.value
        val radius = size.minDimension * (0.46f + 0.01f * sin(t * 2f) + v * 0.03f)
        shader.setFloatUniform("origin", center.x, center.y)
        shader.setFloatUniform("radius", radius)
        shader.setFloatUniform("time", t)
        shader.setFloatUniform("speech", v)
        drawCircle(brush, radius)
    }
}

// A moving cloud band follows the curved surface, with small eddies along its upper edge.
private const val CLOUDS = """
uniform float2 origin;
uniform float radius;
uniform float time;
uniform float speech;
float randomAt(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}
float valueNoise(float2 p) {
    float2 i = floor(p);
    float2 u = fract(p);
    u = u * u * (3.0 - 2.0 * u);
    return mix(mix(randomAt(i), randomAt(i + float2(1,0)), u.x),
               mix(randomAt(i + float2(0,1)), randomAt(i + float2(1,1)), u.x), u.y);
}
half4 main(float2 xy) {
    float2 uv = (xy - origin) / radius;
    float depth = sqrt(max(0.0, 1.0 - dot(uv,uv)));
    float2 p = uv / (0.65 + 0.35 * depth);
    float t = time * 0.42;
    float band = uv.y + 0.44 * uv.x + 0.08 * sin(3.0 * uv.x + t)
                 + 0.11 * sin(2.6 * t) + speech * (0.20 + 0.13 * sin(6.0 * uv.x + 7.0 * t));
    float2 q = p * float2(3.0, 2.2) + float2(t * 0.55, sin(t) * 0.35);
    q += 0.5 * float2(valueNoise(q + t), valueNoise(q.yx - t));
    float cloud = 0.0;
    float amount = 0.52;
    for (int k = 0; k < 5; ++k) {
        cloud += amount * valueNoise(q);
        q = float2(q.x * 1.65 - q.y * 1.28, q.x * 1.28 + q.y * 1.65) + 4.3;
        amount *= 0.51;
    }
    float edge = band + (cloud - 0.5) * (0.4 + 0.5 * abs(uv.x) + speech * 0.35);
    float3 sky = mix(float3(0.0,0.65,0.89), float3(0.0,0.74,0.95), smoothstep(-1.1,0.15,band));
    float3 frost = mix(float3(0.90,0.975,1.0), float3(0.61,0.855,0.98), smoothstep(0.16,1.12,band));
    float haze = smoothstep(-0.23,0.28,band + (cloud-0.5)*0.22);
    float density = mix(haze, smoothstep(-0.04,0.22,edge), 0.36);
    return half4(mix(sky, frost, density), 1.0);
}
"""
