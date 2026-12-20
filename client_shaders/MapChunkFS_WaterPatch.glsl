// ============================================================================
// WaterSimulationV2 — Mode D Patch for MapChunkFS.glsl
// Add inputs at top of MapChunkFS.glsl:
//   in float fragWaveHeight;
//   in float fragWaveFoam;
//   in vec3  fragWaveNormalWS;
// Insert after Hytale's existing refraction + depth coloring + shoreline rim
// (around MapChunkFS.glsl:594) to layer Sea of Thieves SSS + Jacobian foam!
// ============================================================================

vec3 applySeaOfThievesShading(
    vec3 hytaleWaterColor,
    vec3 fragPosWS,
    vec3 detailNormal,
    float waterDepthDeltaZ
) {
    vec3 viewDir = normalize(-fragPosWS);
    vec3 sunDir = normalize(SunPositionWS);
    vec3 waveN = normalize(mix(fragWaveNormalWS, detailNormal, 0.35));

    // 1. Stylized depth tint (turquoise shallows -> deep navy ocean troughs)
    float depthT = clamp(waterDepthDeltaZ * 0.08, 0.0, 1.0);
    vec3 shallowCol = vec3(0.05, 0.62, 0.66);
    vec3 deepCol    = vec3(0.02, 0.10, 0.22);
    vec3 palette = mix(shallowCol, deepCol, depthT);
    vec3 color = mix(hytaleWaterColor, palette, 0.38);

    // 2. Backlit Subsurface Scattering (glowing turquoise-emerald thin crests)
    vec3 backLightDir = normalize(sunDir + waveN * 0.45);
    float sssAngle = pow(clamp(dot(viewDir, -backLightDir), 0.0, 1.0), 3.0);
    float crestMask = clamp((fragWaveHeight + 0.25) * 0.75, 0.0, 1.0);
    float sssIntensity = (0.25 + 0.75 * sssAngle) * crestMask * clamp(fragStaticLight.a, 0.0, 1.0);
    color += vec3(0.06, 0.52, 0.44) * sssIntensity * 0.85;

    // 3. Jacobian whitecap crest foam (stylized crisp whitecaps)
    float stylizedFoam = smoothstep(0.18, 0.68, fragWaveFoam);
    vec3 foamColor = vec3(0.92, 0.97, 1.0) * (0.45 + 0.55 * clamp(SunLightColor.r, 0.2, 1.0));
    color = mix(color, foamColor, stylizedFoam * 0.88);

    return color;
}
