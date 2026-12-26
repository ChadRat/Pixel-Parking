package com.example.ui.components

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DoubleState
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.IntState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Real-time AGSL Snell's Law Liquid Glass shader supporting arbitrary per-corner radii
 * (circles, capsules, squircles, and split-bar corners):
 * - When uGlassTintAlpha == 0: razor-sharp crystal clear lens (liquidglass.dev style).
 * - When uGlassTintAlpha > 0: silky 13-tap 2-ring frosted Gaussian + refractive Material 3
 *   Expressive tonal Liquid Glass matching the reference video.
 */
internal const val SNELL_LIQUID_GLASS_AGSL_SHADER = """
uniform shader content;
uniform float2 uSize;
uniform float4 uRadii; // topLeft, topRight, bottomRight, bottomLeft (px)
uniform float uDensity;
uniform float uIsDark;
uniform float uIsOled;
uniform float3 uAccentTint;
uniform float3 uHighlightTint;
uniform float3 uGlassTint;
uniform float uGlassTintAlpha;

float pickCornerRadius(float2 pos, float2 halfS, float4 r4) {
    float r = (pos.x > 0.0)
        ? ((pos.y < 0.0) ? r4.y : r4.z)
        : ((pos.y < 0.0) ? r4.x : r4.w);
    return clamp(r, 1.0, min(halfS.x, halfS.y));
}

float sdRoundedBox4(float2 pos, float2 halfS, float4 r4) {
    float r = pickCornerRadius(pos, halfS, r4);
    float2 boxHalf = max(halfS - float2(r), float2(0.0));
    float2 q = abs(pos) - boxHalf;
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

float3 sampleClamped(float2 coord) {
    float2 safe = clamp(coord, float2(0.5), max(uSize - float2(0.5), float2(0.5)));
    return content.eval(safe).rgb;
}

float3 sampleSilkyFrost(float2 center, float dens) {
    float r1 = 3.0 * dens;
    float r2 = 6.6 * dens;
    float3 acc = sampleClamped(center) * 0.22;
    // Inner ring (4 diagonal taps)
    acc += sampleClamped(center + float2( r1,  r1 * 0.72)) * 0.105;
    acc += sampleClamped(center + float2(-r1,  r1 * 0.72)) * 0.105;
    acc += sampleClamped(center + float2( r1 * 0.72, -r1)) * 0.105;
    acc += sampleClamped(center + float2(-r1 * 0.72, -r1)) * 0.105;
    // Outer ring (8 compass + diagonal taps for velvety blur)
    acc += sampleClamped(center + float2( r2,  0.0)) * 0.045;
    acc += sampleClamped(center + float2(-r2,  0.0)) * 0.045;
    acc += sampleClamped(center + float2( 0.0,  r2)) * 0.045;
    acc += sampleClamped(center + float2( 0.0, -r2)) * 0.045;
    acc += sampleClamped(center + float2( r2 * 0.72,  r2 * 0.72)) * 0.045;
    acc += sampleClamped(center + float2(-r2 * 0.72,  r2 * 0.72)) * 0.045;
    acc += sampleClamped(center + float2( r2 * 0.72, -r2 * 0.72)) * 0.045;
    acc += sampleClamped(center + float2(-r2 * 0.72, -r2 * 0.72)) * 0.045;
    return acc;
}

half4 main(float2 fragCoord) {
    float2 safeSize = max(uSize, float2(2.0));
    float2 halfSize = safeSize * 0.5;
    float2 p = fragCoord - halfSize;
    float minHalf = max(min(halfSize.x, halfSize.y), 1.0);
    float dens = max(uDensity, 1.0);

    float sdf = sdRoundedBox4(p, halfSize, uRadii);
    float distFromEdge = max(-sdf, 0.0);

    // Exact outward 2D unit normal via symmetric SDF gradient
    float eps = 0.75;
    float gx = sdRoundedBox4(p + float2(eps, 0.0), halfSize, uRadii)
             - sdRoundedBox4(p - float2(eps, 0.0), halfSize, uRadii);
    float gy = sdRoundedBox4(p + float2(0.0, eps), halfSize, uRadii)
             - sdRoundedBox4(p - float2(0.0, eps), halfSize, uRadii);
    float2 grad = float2(gx, gy);
    float gradLen = length(grad);
    float2 n = (gradLen > 0.0001) ? (grad / gradLen) : float2(0.0, -1.0);

    // Uniform convex squircle bezel width
    float minRef = min(4.0 * dens, minHalf);
    float refR = clamp(max(max(uRadii.x, uRadii.y), max(uRadii.z, uRadii.w)), minRef, minHalf);
    float bevelW = clamp(refR * 0.46, 6.0 * dens, 19.0 * dens);
    float x = clamp(distFromEdge / max(bevelW, 1.0), 0.0, 1.0);
    float u = 1.0 - x;
    float u2 = u * u;
    float u4 = u2 * u2;
    float oneMinusU4 = max(1.0 - u4, 0.0020);
    float h = pow(oneMinusU4, 0.25);
    float dhdx = (u2 * u) / pow(oneMinusU4, 0.75);
    float slope = dhdx * 0.96;
    float3 N = normalize(float3(n * slope, 1.0));

    // Physical Snell's Law refraction (crown glass IOR = 1.50) with subtle edge dispersion
    float3 viewRay = float3(0.0, 0.0, -1.0);
    float3 rayR = refract(viewRay, N, 1.0 / 1.475);
    float3 rayG = refract(viewRay, N, 1.0 / 1.500);
    float3 rayB = refract(viewRay, N, 1.0 / 1.530);

    float thickness = refR * (0.86 + 0.28 * h);
    float2 dispR = (rayR.xy / max(-rayR.z, 0.20)) * thickness;
    float2 dispG = (rayG.xy / max(-rayG.z, 0.20)) * thickness;
    float2 dispB = (rayB.xy / max(-rayB.z, 0.20)) * thickness;

    float maxDisp = refR * 0.84;
    float lenR = length(dispR);
    if (lenR > maxDisp) dispR *= (maxDisp / lenR);
    float lenG = length(dispG);
    if (lenG > maxDisp) dispG *= (maxDisp / lenG);
    float lenB = length(dispB);
    if (lenB > maxDisp) dispB *= (maxDisp / lenB);

    float3 refracted = float3(
        sampleClamped(fragCoord + dispR).r,
        sampleClamped(fragCoord + dispG).g,
        sampleClamped(fragCoord + dispB).b
    );

    if (uGlassTintAlpha > 0.001) {
        float3 silky = sampleSilkyFrost(fragCoord + dispG, dens);
        // Stronger frost across the flat body, slightly sharper refracted edge ring
        float edgeCrisp = (1.0 - x) * 0.24;
        refracted = mix(silky, refracted, edgeCrisp);
    }

    float luma = dot(refracted, float3(0.299, 0.587, 0.114));
    float3 col = clamp(mix(float3(luma), refracted, mix(1.08, 1.18, uIsDark)), float3(0.0), float3(1.0));

    // Whisper-light clear sheen OR luminous Material 3 Expressive pastel frosted glass wash
    float3 subtleTint = (uIsDark > 0.5)
        ? mix(mix(float3(0.90, 0.94, 1.0), uAccentTint, 0.12), float3(0.84, 0.90, 0.98), uIsOled * 0.5)
        : mix(float3(1.0, 1.0, 1.0), uHighlightTint, 0.08);
    float clearSheen = (uIsDark > 0.5) ? mix(0.032, 0.018, uIsOled) : 0.042;
    col = mix(col, subtleTint, clearSheen);
    if (uGlassTintAlpha > 0.001) {
        // Luminous tinted frost (subtle brightening toward top-left for airy video-like glass)
        float topGlow = clamp(0.5 - (p.y / max(safeSize.y, 2.0)), 0.0, 1.0);
        float3 tintLift = mix(uGlassTint, min(uGlassTint + float3(0.10), float3(1.0)), topGlow * 0.35);
        col = mix(col, tintLift, clamp(uGlassTintAlpha, 0.0, 0.82));
    }

    // Dual-lobe crisp white specular rim highlight (upper-left & lower-right)
    float fresnel = pow(max(1.0 - max(N.z, 0.0), 0.0001), 2.5);
    float2 light1 = normalize(float2(-0.66, -0.75));
    float2 light2 = normalize(float2(0.66, 0.75));
    float lobe1 = pow(max(dot(n, light1), 0.0001), 1.85);
    float lobe2 = pow(max(dot(n, light2), 0.0001), 2.25);
    float dirSpec = clamp(0.24 + 0.90 * lobe1 + 0.62 * lobe2, 0.0, 1.14);

    float rimCore = 1.0 - smoothstep(0.0, 0.70 * dens, distFromEdge);
    float rimSharp = 1.0 - smoothstep(0.0, 1.55 * dens, distFromEdge);
    float rimInnerLip = (1.0 - smoothstep(0.0, 3.6 * dens, distFromEdge)) * (1.0 - rimSharp);

    float3 rimColor = mix(float3(1.0, 1.0, 1.0), uHighlightTint, 0.06);
    float specAlpha = clamp(
        (rimCore * 0.44 + rimSharp * 0.54) * dirSpec +
        rimInnerLip * fresnel * (0.12 + 0.26 * lobe1 + 0.16 * lobe2),
        0.0,
        0.95
    );
    col = mix(col, rimColor, specAlpha * mix(0.88, 0.84, uIsDark));

    if (uIsDark < 0.5 && uGlassTintAlpha <= 0.001) {
        float outerEdge = 1.0 - smoothstep(0.0, 0.80 * dens, distFromEdge);
        float shadowSide = 0.40 + 0.60 * max(dot(n, light2), 0.0);
        col = mix(col, col * 0.74, outerEdge * shadowSide * 0.32);
    }

    col = clamp(col, float3(0.0), float3(1.0));
    return half4(col, 1.0);
}
"""

/**
 * Per-control cache that reuses one compiled RuntimeShader per control and snapshots an immutable
 * RenderEffect only when quantized dimensions, corner radii, density, or tints change.
 */
internal class LiquidGlassEffectCache {
    private var lastW: Int = -1
    private var lastH: Int = -1
    private var lastRtlQ: Int = -1
    private var lastRtrQ: Int = -1
    private var lastRbrQ: Int = -1
    private var lastRblQ: Int = -1
    private var lastDensityKey: Int = -1
    private var lastDark: Boolean = false
    private var lastOled: Boolean = false
    private var lastAccentHash: Int = 0
    private var lastHighlightHash: Int = 0
    private var lastGlassTintHash: Int = 0
    private var lastGlassTintAlphaKey: Int = -1
    private var compiledShader: RuntimeShader? = null
    private var cachedEffect: ComposeRenderEffect? = null
    private var failedPermanently: Boolean = false

    val isFailed: Boolean get() = failedPermanently
    var hasActiveEffect: Boolean = false
        private set

    fun clearActive() {
        hasActiveEffect = false
    }

    fun getOrCreate(
        widthPx: Float,
        heightPx: Float,
        density: Float,
        isDark: Boolean,
        isOled: Boolean,
        accentTint: Color,
        highlightTint: Color,
        topLeftPx: Float = min(widthPx, heightPx) * 0.5f,
        topRightPx: Float = min(widthPx, heightPx) * 0.5f,
        bottomRightPx: Float = min(widthPx, heightPx) * 0.5f,
        bottomLeftPx: Float = min(widthPx, heightPx) * 0.5f,
        glassTint: Color = Color.Transparent,
        glassTintAlpha: Float = 0f
    ): ComposeRenderEffect? {
        if (failedPermanently || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            hasActiveEffect = false
            return null
        }
        if (!widthPx.isFinite() || !heightPx.isFinite() || widthPx < 12f || heightPx < 12f) {
            hasActiveEffect = false
            return null
        }
        val wInt = widthPx.roundToInt().coerceIn(12, 4096)
        val hInt = heightPx.roundToInt().coerceIn(12, 4096)
        val maxR = min(wInt, hInt) * 0.5f
        val safeDensity = if (density.isFinite()) density.coerceIn(1f, 6f) else 3f
        val densityKey = (safeDensity * 100f).roundToInt()

        val rtlQ = (topLeftPx.takeIf { it.isFinite() } ?: maxR).coerceIn(1f, maxR).roundToInt()
        val rtrQ = (topRightPx.takeIf { it.isFinite() } ?: maxR).coerceIn(1f, maxR).roundToInt()
        val rbrQ = (bottomRightPx.takeIf { it.isFinite() } ?: maxR).coerceIn(1f, maxR).roundToInt()
        val rblQ = (bottomLeftPx.takeIf { it.isFinite() } ?: maxR).coerceIn(1f, maxR).roundToInt()
        val safeTintAlpha = if (glassTintAlpha.isFinite()) glassTintAlpha.coerceIn(0f, 0.85f) else 0f
        val glassTintAlphaKey = (safeTintAlpha * 100f).roundToInt()

        val accentHash = accentTint.hashCode()
        val highlightHash = highlightTint.hashCode()
        val glassTintHash = glassTint.hashCode()
        if (wInt == lastW &&
            hInt == lastH &&
            rtlQ == lastRtlQ &&
            rtrQ == lastRtrQ &&
            rbrQ == lastRbrQ &&
            rblQ == lastRblQ &&
            densityKey == lastDensityKey &&
            isDark == lastDark &&
            isOled == lastOled &&
            accentHash == lastAccentHash &&
            highlightHash == lastHighlightHash &&
            glassTintHash == lastGlassTintHash &&
            glassTintAlphaKey == lastGlassTintAlphaKey
        ) {
            hasActiveEffect = cachedEffect != null
            return cachedEffect
        }

        val created = try {
            val shader = (compiledShader ?: RuntimeShader(SNELL_LIQUID_GLASS_AGSL_SHADER).also {
                compiledShader = it
            }).apply {
                setFloatUniform("uSize", wInt.toFloat(), hInt.toFloat())
                setFloatUniform(
                    "uRadii",
                    rtlQ.toFloat().coerceAtLeast(1f),
                    rtrQ.toFloat().coerceAtLeast(1f),
                    rbrQ.toFloat().coerceAtLeast(1f),
                    rblQ.toFloat().coerceAtLeast(1f)
                )
                setFloatUniform("uDensity", safeDensity)
                setFloatUniform("uIsDark", if (isDark) 1.0f else 0.0f)
                setFloatUniform("uIsOled", if (isOled) 1.0f else 0.0f)
                setFloatUniform(
                    "uAccentTint",
                    accentTint.red.coerceIn(0f, 1f),
                    accentTint.green.coerceIn(0f, 1f),
                    accentTint.blue.coerceIn(0f, 1f)
                )
                setFloatUniform(
                    "uHighlightTint",
                    highlightTint.red.coerceIn(0f, 1f),
                    highlightTint.green.coerceIn(0f, 1f),
                    highlightTint.blue.coerceIn(0f, 1f)
                )
                setFloatUniform(
                    "uGlassTint",
                    glassTint.red.coerceIn(0f, 1f),
                    glassTint.green.coerceIn(0f, 1f),
                    glassTint.blue.coerceIn(0f, 1f)
                )
                setFloatUniform("uGlassTintAlpha", safeTintAlpha)
            }
            AndroidRenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        } catch (_: Throwable) {
            failedPermanently = true
            compiledShader = null
            null
        }
        lastW = wInt
        lastH = hInt
        lastRtlQ = rtlQ
        lastRtrQ = rtrQ
        lastRbrQ = rbrQ
        lastRblQ = rblQ
        lastDensityKey = densityKey
        lastDark = isDark
        lastOled = isOled
        lastAccentHash = accentHash
        lastHighlightHash = highlightHash
        lastGlassTintHash = glassTintHash
        lastGlassTintAlphaKey = glassTintAlphaKey
        cachedEffect = created
        hasActiveEffect = created != null
        return created
    }
}

@Immutable
internal data class ExpressiveLiquidGlassHost(
    val isEnabled: Boolean,
    val mapGraphicsLayer: GraphicsLayer?,
    val mapCanvasRootOffset: Offset,
    val centerLatState: DoubleState,
    val centerLngState: DoubleState,
    val zoomState: FloatState,
    val tileLoadGenerationState: IntState,
    val isDark: Boolean,
    val isOled: Boolean,
    val accentTint: Color,
    val highlightTint: Color,
    val mapCenterYState: FloatState? = null
)

internal val LocalExpressiveLiquidGlassHost = compositionLocalOf<ExpressiveLiquidGlassHost?> { null }

/**
 * Draws real-time AGSL Snell Liquid Glass refraction behind any Material 3 Expressive control
 * using the live map GraphicsLayer when available, with a crisp tonal liquid glass fallback.
 */
@Composable
internal fun BoxScope.ExpressiveLiquidGlassBackdrop(
    glassHost: ExpressiveLiquidGlassHost?,
    topStart: Dp,
    topEnd: Dp,
    bottomEnd: Dp,
    bottomStart: Dp,
    glassTint: Color,
    fallbackColor: Color,
    borderBrush: Brush,
    liveTintAlpha: Float = 0.42f,
    layerAlpha: Float = 1f
) {
    if (layerAlpha <= 0.005f) return
    val density = LocalDensity.current
    val screenDensity = density.density
    val safeTopStart = topStart.coerceAtLeast(0.dp)
    val safeTopEnd = topEnd.coerceAtLeast(0.dp)
    val safeBottomEnd = bottomEnd.coerceAtLeast(0.dp)
    val safeBottomStart = bottomStart.coerceAtLeast(0.dp)
    val topStartPx = with(density) { safeTopStart.toPx() }
    val topEndPx = with(density) { safeTopEnd.toPx() }
    val bottomEndPx = with(density) { safeBottomEnd.toPx() }
    val bottomStartPx = with(density) { safeBottomStart.toPx() }
    val btnRootPosState = remember { mutableStateOf(Offset.Zero) }
    val hasPositionedState = remember { mutableStateOf(false) }
    val effectCache = remember { LiquidGlassEffectCache() }
    val fallbackPath = remember { Path() }
    val liveLayer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        glassHost != null &&
        glassHost.isEnabled &&
        !effectCache.isFailed
    ) {
        glassHost.mapGraphicsLayer
    } else {
        null
    }
    val shape = RoundedCornerShape(
        topStart = safeTopStart,
        topEnd = safeTopEnd,
        bottomEnd = safeBottomEnd,
        bottomStart = safeBottomStart
    )

    Canvas(
        modifier = Modifier
            .matchParentSize()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    val pos = coords.positionInRoot()
                    if (pos.x.isFinite() && pos.y.isFinite()) {
                        btnRootPosState.value = pos
                        hasPositionedState.value = true
                    }
                }
            }
            .graphicsLayer {
                alpha = layerAlpha.coerceIn(0f, 1f)
                clip = true
                this.shape = shape
                val bw = size.width
                val bh = size.height
                renderEffect = if (liveLayer != null && glassHost != null && bw >= 12f && bh >= 12f && bw.isFinite() && bh.isFinite()) {
                    effectCache.getOrCreate(
                        widthPx = bw,
                        heightPx = bh,
                        density = screenDensity,
                        isDark = glassHost.isDark,
                        isOled = glassHost.isOled,
                        accentTint = glassHost.accentTint,
                        highlightTint = glassHost.highlightTint,
                        topLeftPx = topStartPx,
                        topRightPx = topEndPx,
                        bottomRightPx = bottomEndPx,
                        bottomLeftPx = bottomStartPx,
                        glassTint = glassTint,
                        glassTintAlpha = liveTintAlpha
                    )
                } else {
                    effectCache.clearActive()
                    null
                }
            }
    ) {
        val w = size.width
        val h = size.height
        if (!w.isFinite() || !h.isFinite() || w <= 1f || h <= 1f) return@Canvas

        if (liveLayer != null && glassHost != null && effectCache.hasActiveEffect) {
            val drawLat = glassHost.centerLatState.doubleValue
            val drawLng = glassHost.centerLngState.doubleValue
            val drawZoom = glassHost.zoomState.floatValue
            val drawGen = glassHost.tileLoadGenerationState.intValue
            val drawCenterY = glassHost.mapCenterYState?.floatValue ?: 0f
            val positioned = hasPositionedState.value
            val btnPos = btnRootPosState.value
            if (positioned &&
                !liveLayer.isReleased &&
                liveLayer.size.width > 0 &&
                liveLayer.size.height > 0 &&
                drawLat.isFinite() && drawLng.isFinite() && drawZoom.isFinite() && drawCenterY.isFinite() && drawGen >= 0
            ) {
                val dx = glassHost.mapCanvasRootOffset.x - btnPos.x
                val dy = glassHost.mapCanvasRootOffset.y - btnPos.y
                if (dx.isFinite() && dy.isFinite()) {
                    var drewLive = false
                    try {
                        clipRect(left = 0f, top = 0f, right = w, bottom = h) {
                            drawRect(color = if (glassHost.isDark) Color(0xFF0A0D12) else Color(0xFFF2F5F9))
                            translate(left = dx, top = dy) {
                                drawLayer(liveLayer)
                            }
                        }
                        drewLive = true
                    } catch (_: Throwable) {
                        drewLive = false
                    }
                    if (drewLive) return@Canvas
                }
            }
        }

        fallbackPath.reset()
        fallbackPath.addRoundRect(
            RoundRect(
                left = 0f,
                top = 0f,
                right = w,
                bottom = h,
                topLeftCornerRadius = CornerRadius(topStartPx, topStartPx),
                topRightCornerRadius = CornerRadius(topEndPx, topEndPx),
                bottomRightCornerRadius = CornerRadius(bottomEndPx, bottomEndPx),
                bottomLeftCornerRadius = CornerRadius(bottomStartPx, bottomStartPx)
            )
        )
        drawPath(path = fallbackPath, color = fallbackColor, style = Fill)
        drawPath(path = fallbackPath, brush = borderBrush, style = Stroke(width = 1.15.dp.toPx()))
    }
}

/**
 * Multi-shape (up to 4) Smooth-Union (sminPoly) AGSL Liquid Glass Metaball shader for fluid
 * horizontal bar mitosis (00:00–00:02), 3-dot pill cell division, and vertical FAB menu fluid
 * emergence/coalescence (00:07–00:12).
 */
internal const val METABALL_LIQUID_GLASS_AGSL_SHADER = """
uniform shader content;
uniform float2 uSize;
uniform float4 uRect0; // cx, cy, halfW, halfH
uniform float uRad0;
uniform float4 uRect1; // cx, cy, halfW, halfH (unused if halfW <= 0)
uniform float uRad1;
uniform float4 uRect2; // cx, cy, halfW, halfH (unused if halfW <= 0)
uniform float uRad2;
uniform float4 uRect3; // cx, cy, halfW, halfH (unused if halfW <= 0)
uniform float uRad3;
uniform float uSmoothK;
uniform float uDensity;
uniform float uIsDark;
uniform float3 uHighlightTint;
uniform float3 uGlassTint;
uniform float uGlassTintAlpha;

float sdRoundRect(float2 p, float2 c, float2 halfS, float r) {
    float cr = clamp(r, 1.0, max(min(halfS.x, halfS.y), 1.0));
    float2 q = abs(p - c) - max(halfS - float2(cr), float2(0.0));
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - cr;
}

float sminPoly(float a, float b, float k) {
    if (k <= 0.5) return min(a, b);
    float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0);
    return mix(b, a, h) - k * h * (1.0 - h);
}

float evalMetaballSdf(float2 p) {
    float d = sdRoundRect(p, uRect0.xy, uRect0.zw, uRad0);
    if (uRect1.z > 0.5 && uRect1.w > 0.5) {
        float d1 = sdRoundRect(p, uRect1.xy, uRect1.zw, uRad1);
        d = sminPoly(d, d1, uSmoothK);
    }
    if (uRect2.z > 0.5 && uRect2.w > 0.5) {
        float d2 = sdRoundRect(p, uRect2.xy, uRect2.zw, uRad2);
        d = sminPoly(d, d2, uSmoothK);
    }
    if (uRect3.z > 0.5 && uRect3.w > 0.5) {
        float d3 = sdRoundRect(p, uRect3.xy, uRect3.zw, uRad3);
        d = sminPoly(d, d3, uSmoothK);
    }
    return d;
}

float3 sampleClamped(float2 coord) {
    float2 safe = clamp(coord, float2(0.5), max(uSize - float2(0.5), float2(0.5)));
    return content.eval(safe).rgb;
}

float3 sampleSilkyFrost(float2 center, float dens) {
    float r1 = 3.0 * dens;
    float r2 = 6.4 * dens;
    float3 acc = sampleClamped(center) * 0.22;
    acc += sampleClamped(center + float2( r1,  r1 * 0.72)) * 0.105;
    acc += sampleClamped(center + float2(-r1,  r1 * 0.72)) * 0.105;
    acc += sampleClamped(center + float2( r1 * 0.72, -r1)) * 0.105;
    acc += sampleClamped(center + float2(-r1 * 0.72, -r1)) * 0.105;
    acc += sampleClamped(center + float2( r2,  0.0)) * 0.045;
    acc += sampleClamped(center + float2(-r2,  0.0)) * 0.045;
    acc += sampleClamped(center + float2( 0.0,  r2)) * 0.045;
    acc += sampleClamped(center + float2( 0.0, -r2)) * 0.045;
    acc += sampleClamped(center + float2( r2 * 0.72,  r2 * 0.72)) * 0.045;
    acc += sampleClamped(center + float2(-r2 * 0.72,  r2 * 0.72)) * 0.045;
    acc += sampleClamped(center + float2( r2 * 0.72, -r2 * 0.72)) * 0.045;
    acc += sampleClamped(center + float2(-r2 * 0.72, -r2 * 0.72)) * 0.045;
    return acc;
}

half4 main(float2 fragCoord) {
    float dens = max(uDensity, 1.0);
    float sdf = evalMetaballSdf(fragCoord);
    if (sdf > 1.5 * dens) {
        return half4(0.0);
    }
    float insideAlpha = 1.0 - smoothstep(-0.65 * dens, 0.85 * dens, sdf);
    if (insideAlpha <= 0.002) {
        return half4(0.0);
    }

    float distFromEdge = max(-sdf, 0.0);
    float eps = 0.85;
    float gx = evalMetaballSdf(fragCoord + float2(eps, 0.0)) - evalMetaballSdf(fragCoord - float2(eps, 0.0));
    float gy = evalMetaballSdf(fragCoord + float2(0.0, eps)) - evalMetaballSdf(fragCoord - float2(0.0, eps));
    float2 grad = float2(gx, gy);
    float gradLen = length(grad);
    float2 n = (gradLen > 0.0001) ? (grad / gradLen) : float2(0.0, -1.0);

    float refR = clamp(max(max(uRad0, uRad1), max(uRad2, uRad3)), 6.0 * dens, 28.0 * dens);
    float bevelW = clamp(refR * 0.48, 6.2 * dens, 20.0 * dens);
    float x = clamp(distFromEdge / max(bevelW, 1.0), 0.0, 1.0);
    float u = 1.0 - x;
    float u2 = u * u;
    float u4 = u2 * u2;
    float oneMinusU4 = max(1.0 - u4, 0.0020);
    float h = pow(oneMinusU4, 0.25);
    float dhdx = (u2 * u) / pow(oneMinusU4, 0.75);
    float3 N = normalize(float3(n * (dhdx * 0.98), 1.0));

    float3 viewRay = float3(0.0, 0.0, -1.0);
    float3 rayR = refract(viewRay, N, 1.0 / 1.475);
    float3 rayG = refract(viewRay, N, 1.0 / 1.500);
    float3 rayB = refract(viewRay, N, 1.0 / 1.530);

    float thickness = refR * (0.90 + 0.30 * h);
    float2 dispR = (rayR.xy / max(-rayR.z, 0.20)) * thickness;
    float2 dispG = (rayG.xy / max(-rayG.z, 0.20)) * thickness;
    float2 dispB = (rayB.xy / max(-rayB.z, 0.20)) * thickness;

    float maxDisp = refR * 0.86;
    float lenR = length(dispR);
    if (lenR > maxDisp) dispR *= (maxDisp / lenR);
    float lenG = length(dispG);
    if (lenG > maxDisp) dispG *= (maxDisp / lenG);
    float lenB = length(dispB);
    if (lenB > maxDisp) dispB *= (maxDisp / lenB);

    float3 refracted = float3(
        sampleClamped(fragCoord + dispR).r,
        sampleClamped(fragCoord + dispG).g,
        sampleClamped(fragCoord + dispB).b
    );
    if (uGlassTintAlpha > 0.001) {
        float3 silky = sampleSilkyFrost(fragCoord + dispG, dens);
        float edgeCrisp = (1.0 - x) * 0.24;
        refracted = mix(silky, refracted, edgeCrisp);
    }

    float luma = dot(refracted, float3(0.299, 0.587, 0.114));
    float3 col = clamp(mix(float3(luma), refracted, mix(1.08, 1.18, uIsDark)), float3(0.0), float3(1.0));
    if (uGlassTintAlpha > 0.001) {
        float topGlow = clamp(1.0 - (fragCoord.y / max(uSize.y, 2.0)), 0.0, 1.0);
        float3 tintLift = mix(uGlassTint, min(uGlassTint + float3(0.10), float3(1.0)), topGlow * 0.32);
        col = mix(col, tintLift, clamp(uGlassTintAlpha, 0.0, 0.82));
    } else {
        col = mix(col, float3(0.95, 0.97, 1.0), 0.035);
    }

    float fresnel = pow(max(1.0 - max(N.z, 0.0), 0.0001), 2.5);
    float2 light1 = normalize(float2(-0.66, -0.75));
    float2 light2 = normalize(float2(0.66, 0.75));
    float lobe1 = pow(max(dot(n, light1), 0.0001), 1.85);
    float lobe2 = pow(max(dot(n, light2), 0.0001), 2.25);
    float dirSpec = clamp(0.24 + 0.92 * lobe1 + 0.64 * lobe2, 0.0, 1.14);

    float rimCore = 1.0 - smoothstep(0.0, 0.70 * dens, distFromEdge);
    float rimSharp = 1.0 - smoothstep(0.0, 1.55 * dens, distFromEdge);
    float rimInnerLip = (1.0 - smoothstep(0.0, 3.6 * dens, distFromEdge)) * (1.0 - rimSharp);

    float3 rimColor = mix(float3(1.0, 1.0, 1.0), uHighlightTint, 0.06);
    float specAlpha = clamp(
        (rimCore * 0.44 + rimSharp * 0.54) * dirSpec +
        rimInnerLip * fresnel * (0.12 + 0.26 * lobe1 + 0.16 * lobe2),
        0.0,
        0.95
    );
    col = mix(col, rimColor, specAlpha * mix(0.90, 0.86, uIsDark));
    col = clamp(col, float3(0.0), float3(1.0));
    return half4(col * insideAlpha, insideAlpha);
}
"""

internal class MetaballLiquidGlassEffectCache {
    private var lastKey: Long = Long.MIN_VALUE
    private var lastW: Int = -1
    private var lastH: Int = -1
    private var compiledShader: RuntimeShader? = null
    private var cachedEffect: ComposeRenderEffect? = null
    private var failedPermanently: Boolean = false

    val isFailed: Boolean get() = failedPermanently
    var hasActiveEffect: Boolean = false
        private set

    private fun safeQuantize(v: Float, fallback: Float = 0f): Float =
        if (v.isFinite()) v.roundToInt().toFloat() else fallback

    fun getOrCreate(
        widthPx: Float,
        heightPx: Float,
        density: Float,
        isDark: Boolean,
        highlightTint: Color,
        glassTint: Color,
        glassTintAlpha: Float,
        c0x: Float, c0y: Float, hw0: Float, hh0: Float, r0: Float,
        c1x: Float, c1y: Float, hw1: Float, hh1: Float, r1: Float,
        c2x: Float = 0f, c2y: Float = 0f, hw2: Float = 0f, hh2: Float = 0f, r2: Float = 0f,
        c3x: Float = 0f, c3y: Float = 0f, hw3: Float = 0f, hh3: Float = 0f, r3: Float = 0f,
        smoothK: Float
    ): ComposeRenderEffect? {
        if (failedPermanently || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            hasActiveEffect = false
            return null
        }
        if (!widthPx.isFinite() || !heightPx.isFinite() || widthPx < 12f || heightPx < 12f ||
            !c0x.isFinite() || !c0y.isFinite() || !hw0.isFinite() || !hh0.isFinite()
        ) {
            hasActiveEffect = false
            return null
        }
        val wInt = widthPx.roundToInt().coerceIn(12, 4096)
        val hInt = heightPx.roundToInt().coerceIn(12, 4096)
        val safeDens = if (density.isFinite()) density.coerceIn(1f, 6f) else 3f
        val safeDensKey = (safeDens * 100f).roundToInt()
        val safeTintAlpha = if (glassTintAlpha.isFinite()) glassTintAlpha.coerceIn(0f, 0.85f) else 0f
        val safeTintAlphaKey = (safeTintAlpha * 100f).roundToInt()

        val q0x = safeQuantize(c0x)
        val q0y = safeQuantize(c0y)
        val qhw0 = safeQuantize(hw0).coerceAtLeast(1f)
        val qhh0 = safeQuantize(hh0).coerceAtLeast(1f)
        val qr0 = safeQuantize(r0, 1f).coerceAtLeast(1f)
        val q1x = safeQuantize(c1x)
        val q1y = safeQuantize(c1y)
        val qhw1 = safeQuantize(hw1).coerceAtLeast(0f)
        val qhh1 = safeQuantize(hh1).coerceAtLeast(0f)
        val qr1 = safeQuantize(r1, 1f).coerceAtLeast(1f)
        val q2x = safeQuantize(c2x)
        val q2y = safeQuantize(c2y)
        val qhw2 = safeQuantize(hw2).coerceAtLeast(0f)
        val qhh2 = safeQuantize(hh2).coerceAtLeast(0f)
        val qr2 = safeQuantize(r2, 1f).coerceAtLeast(1f)
        val q3x = safeQuantize(c3x)
        val q3y = safeQuantize(c3y)
        val qhw3 = safeQuantize(hw3).coerceAtLeast(0f)
        val qhh3 = safeQuantize(hh3).coerceAtLeast(0f)
        val qr3 = safeQuantize(r3, 1f).coerceAtLeast(1f)
        val qK = safeQuantize(smoothK).coerceAtLeast(0f)

        var h = 17L
        h = h * 31L + q0x.toBits()
        h = h * 31L + q0y.toBits()
        h = h * 31L + qhw0.toBits()
        h = h * 31L + qhh0.toBits()
        h = h * 31L + qr0.toBits()
        h = h * 31L + q1x.toBits()
        h = h * 31L + q1y.toBits()
        h = h * 31L + qhw1.toBits()
        h = h * 31L + qhh1.toBits()
        h = h * 31L + qr1.toBits()
        h = h * 31L + q2x.toBits()
        h = h * 31L + q2y.toBits()
        h = h * 31L + qhw2.toBits()
        h = h * 31L + qhh2.toBits()
        h = h * 31L + qr2.toBits()
        h = h * 31L + q3x.toBits()
        h = h * 31L + q3y.toBits()
        h = h * 31L + qhw3.toBits()
        h = h * 31L + qhh3.toBits()
        h = h * 31L + qr3.toBits()
        h = h * 31L + qK.toBits()
        h = h * 31L + safeDensKey
        h = h * 31L + (if (isDark) 1L else 0L)
        h = h * 31L + highlightTint.hashCode()
        h = h * 31L + glassTint.hashCode()
        h = h * 31L + safeTintAlphaKey

        if (wInt == lastW && hInt == lastH && h == lastKey) {
            hasActiveEffect = cachedEffect != null
            return cachedEffect
        }

        val created = try {
            val shader = (compiledShader ?: RuntimeShader(METABALL_LIQUID_GLASS_AGSL_SHADER).also {
                compiledShader = it
            }).apply {
                setFloatUniform("uSize", wInt.toFloat(), hInt.toFloat())
                setFloatUniform("uRect0", q0x, q0y, qhw0, qhh0)
                setFloatUniform("uRad0", qr0)
                setFloatUniform("uRect1", q1x, q1y, qhw1, qhh1)
                setFloatUniform("uRad1", qr1)
                setFloatUniform("uRect2", q2x, q2y, qhw2, qhh2)
                setFloatUniform("uRad2", qr2)
                setFloatUniform("uRect3", q3x, q3y, qhw3, qhh3)
                setFloatUniform("uRad3", qr3)
                setFloatUniform("uSmoothK", qK)
                setFloatUniform("uDensity", safeDens)
                setFloatUniform("uIsDark", if (isDark) 1.0f else 0.0f)
                setFloatUniform(
                    "uHighlightTint",
                    highlightTint.red.coerceIn(0f, 1f),
                    highlightTint.green.coerceIn(0f, 1f),
                    highlightTint.blue.coerceIn(0f, 1f)
                )
                setFloatUniform(
                    "uGlassTint",
                    glassTint.red.coerceIn(0f, 1f),
                    glassTint.green.coerceIn(0f, 1f),
                    glassTint.blue.coerceIn(0f, 1f)
                )
                setFloatUniform("uGlassTintAlpha", safeTintAlpha)
            }
            AndroidRenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        } catch (_: Throwable) {
            failedPermanently = true
            compiledShader = null
            null
        }
        lastW = wInt
        lastH = hInt
        lastKey = h
        cachedEffect = created
        hasActiveEffect = created != null
        return created
    }
}

/**
 * Renders a unified, real-time refracting & frosted Liquid Glass metaball across 2, 3, or 4
 * horizontally or vertically splitting/coalescing pills during reveal animations.
 */
@Composable
internal fun BoxScope.ExpressiveMetaballLiquidGlass(
    glassHost: ExpressiveLiquidGlassHost?,
    glassTint: Color,
    liveTintAlpha: Float,
    smoothK: Float,
    c0x: Float, c0y: Float, hw0: Float, hh0: Float, r0: Float,
    c1x: Float, c1y: Float, hw1: Float, hh1: Float, r1: Float,
    c2x: Float = 0f, c2y: Float = 0f, hw2: Float = 0f, hh2: Float = 0f, r2: Float = 0f,
    c3x: Float = 0f, c3y: Float = 0f, hw3: Float = 0f, hh3: Float = 0f, r3: Float = 0f,
    layerAlpha: Float = 1f
) {
    if (layerAlpha <= 0.005f) return
    val screenDensity = LocalDensity.current.density
    val rootPosState = remember { mutableStateOf(Offset.Zero) }
    val hasPosState = remember { mutableStateOf(false) }
    val metaballCache = remember { MetaballLiquidGlassEffectCache() }
    val liveLayer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        glassHost != null &&
        glassHost.isEnabled &&
        !metaballCache.isFailed
    ) {
        glassHost.mapGraphicsLayer
    } else {
        null
    }
    if (liveLayer == null || glassHost == null) return

    Canvas(
        modifier = Modifier
            .matchParentSize()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    val pos = coords.positionInRoot()
                    if (pos.x.isFinite() && pos.y.isFinite()) {
                        rootPosState.value = pos
                        hasPosState.value = true
                    }
                }
            }
            .graphicsLayer {
                alpha = layerAlpha.coerceIn(0f, 1f)
                val bw = size.width
                val bh = size.height
                renderEffect = metaballCache.getOrCreate(
                    widthPx = bw,
                    heightPx = bh,
                    density = screenDensity,
                    isDark = glassHost.isDark,
                    highlightTint = glassHost.highlightTint,
                    glassTint = glassTint,
                    glassTintAlpha = liveTintAlpha,
                    c0x = c0x, c0y = c0y, hw0 = hw0, hh0 = hh0, r0 = r0,
                    c1x = c1x, c1y = c1y, hw1 = hw1, hh1 = hh1, r1 = r1,
                    c2x = c2x, c2y = c2y, hw2 = hw2, hh2 = hh2, r2 = r2,
                    c3x = c3x, c3y = c3y, hw3 = hw3, hh3 = hh3, r3 = r3,
                    smoothK = smoothK
                )
            }
    ) {
        val w = size.width
        val h = size.height
        if (!metaballCache.hasActiveEffect || !w.isFinite() || !h.isFinite() || w < 12f || h < 12f) return@Canvas
        val drawLat = glassHost.centerLatState.doubleValue
        val drawLng = glassHost.centerLngState.doubleValue
        val drawZoom = glassHost.zoomState.floatValue
        val drawGen = glassHost.tileLoadGenerationState.intValue
        val drawCenterY = glassHost.mapCenterYState?.floatValue ?: 0f
        val positioned = hasPosState.value
        val myPos = rootPosState.value
        if (positioned &&
            !liveLayer.isReleased &&
            liveLayer.size.width > 0 &&
            liveLayer.size.height > 0 &&
            drawLat.isFinite() && drawLng.isFinite() && drawZoom.isFinite() && drawCenterY.isFinite() && drawGen >= 0
        ) {
            val dx = glassHost.mapCanvasRootOffset.x - myPos.x
            val dy = glassHost.mapCanvasRootOffset.y - myPos.y
            if (dx.isFinite() && dy.isFinite()) {
                try {
                    clipRect(left = 0f, top = 0f, right = w, bottom = h) {
                        drawRect(color = if (glassHost.isDark) Color(0xFF0A0D12) else Color(0xFFF2F5F9))
                        translate(left = dx, top = dy) {
                            drawLayer(liveLayer)
                        }
                    }
                } catch (_: Throwable) {
                }
            }
        }
    }
}

/**
 * Draws a translucent liquid-glass metaball bridge (neck) connecting two horizontally splitting
 * or merging buttons on pre-API 33 devices where AGSL shaders are unavailable.
 */
internal fun DrawScope.drawHorizontalLiquidSplitBridge(
    leftCenter: Offset,
    leftRadius: Float,
    rightCenter: Offset,
    rightRadius: Float,
    tintColor: Color,
    isDark: Boolean,
    strength: Float,
    outPath: Path,
    topEdgePath: Path,
    botEdgePath: Path
) {
    if (!strength.isFinite() || strength <= 0.02f ||
        !leftCenter.x.isFinite() || !leftCenter.y.isFinite() ||
        !rightCenter.x.isFinite() || !rightCenter.y.isFinite() ||
        !leftRadius.isFinite() || !rightRadius.isFinite() ||
        leftRadius <= 0f || rightRadius <= 0f
    ) return
    val dx = rightCenter.x - leftCenter.x
    val dy = rightCenter.y - leftCenter.y
    val dist = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
    val minReach = abs(leftRadius - rightRadius) + 2f
    val maxReach = (leftRadius + rightRadius) * 1.56f
    if (!dist.isFinite() || dist <= minReach || dist >= maxReach) return

    val sep = ((dist - minReach) / (maxReach - minReach)).coerceIn(0f, 1f)
    val bridgeStrength = ((1f - sep).toDouble().pow(1.28).toFloat() * strength.coerceIn(0f, 1f)).coerceIn(0f, 1f)
    if (bridgeStrength <= 0.02f) return

    val ux = dx / dist
    val uy = dy / dist
    val nx = -uy
    val ny = ux

    val waist = min(leftRadius, rightRadius) * bridgeStrength * 0.86f
    val midAlong = (dist + leftRadius - rightRadius) * 0.5f
    val midX = leftCenter.x + ux * midAlong
    val midY = leftCenter.y + uy * midAlong

    val p1TopX = leftCenter.x + ux * (leftRadius * 0.45f) + nx * (leftRadius * 0.82f)
    val p1TopY = leftCenter.y + uy * (leftRadius * 0.45f) + ny * (leftRadius * 0.82f)
    val p1BotX = leftCenter.x + ux * (leftRadius * 0.45f) - nx * (leftRadius * 0.82f)
    val p1BotY = leftCenter.y + uy * (leftRadius * 0.45f) - ny * (leftRadius * 0.82f)

    val p2TopX = rightCenter.x - ux * (rightRadius * 0.45f) + nx * (rightRadius * 0.82f)
    val p2TopY = rightCenter.y - uy * (rightRadius * 0.45f) + ny * (rightRadius * 0.82f)
    val p2BotX = rightCenter.x - ux * (rightRadius * 0.45f) - nx * (rightRadius * 0.82f)
    val p2BotY = rightCenter.y - uy * (rightRadius * 0.45f) - ny * (rightRadius * 0.82f)

    val ctrlTopX = midX + nx * waist
    val ctrlTopY = midY + ny * waist
    val ctrlBotX = midX - nx * waist
    val ctrlBotY = midY - ny * waist

    outPath.reset()
    outPath.moveTo(p1TopX, p1TopY)
    outPath.quadraticTo(ctrlTopX, ctrlTopY, p2TopX, p2TopY)
    outPath.lineTo(p2BotX, p2BotY)
    outPath.quadraticTo(ctrlBotX, ctrlBotY, p1BotX, p1BotY)
    outPath.close()

    drawPath(
        path = outPath,
        color = tintColor.copy(alpha = ((if (isDark) 0.42f else 0.56f) * bridgeStrength).coerceIn(0f, 1f)),
        style = Fill
    )

    topEdgePath.reset()
    topEdgePath.moveTo(p1TopX, p1TopY)
    topEdgePath.quadraticTo(ctrlTopX, ctrlTopY, p2TopX, p2TopY)

    botEdgePath.reset()
    botEdgePath.moveTo(p1BotX, p1BotY)
    botEdgePath.quadraticTo(ctrlBotX, ctrlBotY, p2BotX, p2BotY)

    val rimColor = Color.White.copy(alpha = ((if (isDark) 0.58f else 0.85f) * bridgeStrength).coerceIn(0f, 1f))
    val rimStroke = Stroke(width = 1.35.dp.toPx(), cap = StrokeCap.Round)
    drawPath(path = topEdgePath, color = rimColor, style = rimStroke)
    drawPath(path = botEdgePath, color = rimColor, style = rimStroke)
}
