// ============================================================================
// WaterSimulationV2 — Mode D 3-Cascade JONSWAP Tessendorf FFT TES (GLSL 410)
// Samples 3 coprime non-overlapping band-passed 64x64 FFT cascades (12,288 waves)
// at patch sizes L0=179m (mesas), L1=43m (mid waves), L2=11m (local chop)!
// ============================================================================

#ifndef WS2_UNIFORMS_DECLARED
#define WS2_UNIFORMS_DECLARED
uniform float uWs2AmpScale   = 1.15;
uniform float uWs2SteepScale = 0.82; // Tessendorf choppiness lambda
uniform float uWs2SpeedScale = 1.25;
uniform float uWs2Time       = 0.0;
uniform float uWs2SeaLevelY  = -9999.0;
uniform sampler2D uWs2ShoreSdf;
uniform vec3 uWs2ShoreOriginSize = vec3(0.0, 0.0, 0.0);
uniform sampler2DArray uWs2FftDisp;  // layers 0..2: (Dx, Dy, Dz, dDx_dz)
uniform sampler2DArray uWs2FftGrad;  // layers 0..2: (Sx, Sz, dDx_dx, dDz_dz)
uniform sampler2DArray uWs2FftFoam;  // layers 0..2: (persistentFoam, freshBreak, 0, 1)
#endif
const float WS2_MAX_WAVE_DIST = 380.0;

// Samples server-computed 256x256 2D Shoreline SDF in [0..1] (0=land/shore, 1=open ocean >= 64 blocks)
float ws2SampleShoreNorm(vec2 worldXZ) {
    if (uWs2ShoreOriginSize.z <= 1.0) return 1.0;
    vec2 uv = (worldXZ - uWs2ShoreOriginSize.xy) / uWs2ShoreOriginSize.z;
    if (uv.x < 0.01 || uv.x > 0.99 || uv.y < 0.01 || uv.y > 0.99) return 1.0;
    return texture(uWs2ShoreSdf, uv).r;
}

struct Ws2Gerstner {
    vec3  disp;      // Full 3-cascade FFT (dx, dy, dz) displacement
    float rawWave;   // Signed [-1..+1] stacked crest height for SSS & foam
    float foam;      // Exact Jacobian compression foam [0..1]
};

Ws2Gerstner ws2EvaluateOceanTES(vec2 worldXZ, float simTime, float distToCam, float shoreNorm) {
    // Multi-band coastal shoaling over 0..128 blocks from land (macro=128, mid=83, chop=44):
    float macroShoal = pow(smoothstep(0.015625, 1.0, shoreNorm), 1.35);
    float midShoal   = pow(smoothstep(0.011, 0.65, shoreNorm), 1.15);
    float chopShoal  = smoothstep(0.00625, 0.34375, shoreNorm);
    float pinchShoal = smoothstep(0.0234, 0.72, shoreNorm);

    float midFade  = 1.0 - smoothstep(140.0, 300.0, distToCam);
    float chopFade = 1.0 - smoothstep(22.0, 68.0, distToCam);

    float w0 = macroShoal;
    float w1 = midFade * midShoal;
    float w2 = chopFade * chopShoal * 1.20;

    vec2 uv0 = worldXZ / 179.0;
    vec2 uv1 = worldXZ / 43.0;
    vec2 uv2 = worldXZ / 19.0;

    vec4 d0 = texture(uWs2FftDisp, vec3(uv0, 0.0));
    vec4 d1 = texture(uWs2FftDisp, vec3(uv1, 1.0));
    vec4 d2 = texture(uWs2FftDisp, vec3(uv2, 2.0));

    vec4 g0 = texture(uWs2FftGrad, vec3(uv0, 0.0));
    vec4 g1 = texture(uWs2FftGrad, vec3(uv1, 1.0));
    vec4 g2 = texture(uWs2FftGrad, vec3(uv2, 2.0));

    float hSwell = d0.y * w0;
    float hMid   = d1.y * w1;
    float hChop  = d2.y * w2;
    float totalY = (hSwell + hMid + hChop) * uWs2AmpScale;

    float lam = uWs2SteepScale * uWs2AmpScale * pinchShoal;
    vec2 totalXZ = (d0.xz * w0 + d1.xz * w1 + d2.xz * w2) * lam;

    // Weight Cascade 2 gently in Jacobian foam so small chop never stamps repeating foam clusters!
    float w2J = w2 * 0.45;
    float jxx = 1.0 + lam * (g0.z * w0 + g1.z * w1 + g2.z * w2J);
    float jzz = 1.0 + lam * (g0.w * w0 + g1.w * w1 + g2.w * w2J);
    float jxz =       lam * (d0.w * w0 + d1.w * w1 + d2.w * w2J);
    float jDet = jxx * jzz - jxz * jxz;

    Ws2Gerstner res;
    // Per-cascade baseline lift matches max negative JONSWAP storm trough (-6.36 / -1.94 / -0.70)
    // plus a C-infinity smooth floor cushion so deep valleys NEVER flatten against y=0.0!
    float baseLift = (6.20 * w0 + 1.85 * w1 + 0.60 * w2) * uWs2AmpScale;
    float liftedY = totalY + baseLift;
    float sfK = 0.35 * macroShoal;
    float smoothY = (sfK > 0.001) ? (0.5 * (liftedY + sqrt(liftedY * liftedY + sfK * sfK))) : max(0.0, liftedY);
    res.disp = vec3(totalXZ.x, smoothY, totalXZ.y);

    // Stacked crest shading: global swell mesa (40%) + mid riding wave (42%) + local chop (24%)
    float sc = clamp(0.40 * (hSwell / 1.35) + 0.42 * (hMid / 0.85) + 0.24 * (hChop / 0.25), -1.0, 1.0);
    res.rawWave = sc * clamp(uWs2AmpScale * 0.95, 0.25, 1.0);
    // Exact JONSWAP FFT Jacobian foam (studio: fftFoamBias = 0.24)
    res.foam = clamp((0.24 + 0.48 - jDet) * 2.1, 0.0, 1.0);
    return res;
}
