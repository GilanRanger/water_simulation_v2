// ============================================================================
// WaterSimulationV2 — Mode D 3-Cascade JONSWAP FFT Sea of Thieves Shader (GLSL 410)
// - Real 3-Cascade JONSWAP Tessendorf FFT analytical normals & exact Jacobian foam
// - 4-octave flow-warped, wind-anisotropic micro-ripples (zero repeating ellipses!)
// - Studio-tuned Storm palette + backlit jade-emerald SSS + web-like foam
// - Anti-aliased boat/entity silhouettes (zero bright edge pixels!)
// ============================================================================

in float vWs2WaveHeight;
in float vWs2WaveFoam;
in float vWs2WaveMask;
in float vWs2ShoreNorm;
in vec2  vWs2WorldXZ;

#ifndef WS2_UNIFORMS_DECLARED
#define WS2_UNIFORMS_DECLARED
uniform float uWs2AmpScale   = 1.15;
uniform float uWs2SteepScale = 0.82;
uniform float uWs2SpeedScale = 1.25;
uniform float uWs2Time       = 0.0;
uniform float uWs2SeaLevelY  = -9999.0;
uniform sampler2D uWs2ShoreSdf;
uniform vec3 uWs2ShoreOriginSize = vec3(0.0, 0.0, 0.0);
uniform sampler2DArray uWs2FftDisp;
uniform sampler2DArray uWs2FftGrad;
uniform sampler2DArray uWs2FftFoam;
#endif

// --- True 2D Simplex Noise with Exact Analytical Derivatives ---
vec2 ws2Grad2(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    float h = fract((p3.x + p3.y) * p3.z);
    float a = h * 6.28318530718;
    return vec2(cos(a), sin(a));
}

vec3 ws2SimplexD(vec2 p) {
    const float K1 = 0.366025404;
    const float K2 = 0.211324865;

    vec2 i = floor(p + (p.x + p.y) * K1);
    vec2 a = p - i + (i.x + i.y) * K2;
    float m = step(a.y, a.x);
    vec2 o = vec2(m, 1.0 - m);
    vec2 b = a - o + K2;
    vec2 c = a - 1.0 + 2.0 * K2;

    vec3 h = max(0.5 - vec3(dot(a, a), dot(b, b), dot(c, c)), 0.0);
    vec3 h2 = h * h;
    vec3 h4 = h2 * h2;

    vec2 ga = ws2Grad2(i);
    vec2 gb = ws2Grad2(i + o);
    vec2 gc = ws2Grad2(i + 1.0);

    vec3 proj = vec3(dot(a, ga), dot(b, gb), dot(c, gc));
    float val = dot(h4, proj) * 70.0;

    vec2 d = (h4.x * ga + h4.y * gb + h4.z * gc
             - 8.0 * (h2.x * h.x * proj.x * a + h2.y * h.y * proj.y * b + h2.z * h.z * proj.z * c)) * 70.0;
    return vec3(val, d);
}

vec2 ws2Hash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}

// Reoriented Normal Mapping (RNM) in Y-up space
vec3 ws2BlendRNM(vec3 n1, vec3 n2) {
    vec3 t = vec3(n1.x, n1.z, n1.y + 1.0);
    vec3 u = vec3(-n2.x, -n2.z, n2.y);
    vec3 r = t * dot(t, u) - u * t.z;
    return normalize(vec3(r.x, max(0.08, r.z), r.y));
}

// 4-Octave Flow-Warped, Wind-Anisotropic Ripples (studio: simplexScale=0.95, rippleWarp=0.85 -> zero repeating ellipses!)
vec3 ws2SimplexOceanNormal(vec2 worldXZ, float t, float distFade, float strength) {
    const mat2 rot1  = mat2( 0.80, -0.60,  0.60,  0.80);
    const mat2 rot1T = mat2( 0.80,  0.60, -0.60,  0.80);
    const mat2 rot2  = mat2(-0.55, -0.83,  0.83, -0.55);
    const mat2 rot2T = mat2(-0.55,  0.83, -0.83, -0.55);
    const mat2 rot3  = mat2( 0.31, -0.95,  0.95,  0.31);
    const mat2 rot3T = mat2( 0.31,  0.95, -0.95,  0.31);

    vec2 p = worldXZ * 0.95;
    vec2 wDir  = vec2( 0.8829, 0.4695); // 28 deg wind
    vec2 wPerp = vec2(-0.4695, 0.8829);
    vec2 pAniso = vec2(dot(p, wDir) * 1.25, dot(p, wPerp) * 0.72);

    vec3 flowA = ws2SimplexD(p * 0.14 + vec2(t * 0.08, -t * 0.06));
    vec3 flowB = ws2SimplexD(p * 0.23 + vec2(-t * 0.07, t * 0.11));
    vec2 warp = vec2(flowA.x, flowB.x) * (0.95 * 0.85);

    vec3 s1 = ws2SimplexD((pAniso + warp) * 0.44 + vec2(t * 0.24, -t * 0.15));
    vec3 s2 = ws2SimplexD(rot1 * (pAniso * 0.92 + warp * 0.70 + s1.yz * 0.10) + vec2(-t * 0.34, t * 0.28));
    vec3 s3 = ws2SimplexD(rot2 * (p * 1.78 + warp * 0.45 + s2.yz * 0.06) + vec2(t * 0.48, t * 0.36));
    vec3 s4 = ws2SimplexD(rot3 * (p * 3.25 + s3.yz * 0.03) + vec2(-t * 0.62, -t * 0.50));

    vec2 g1 = wDir * (s1.y * 1.25) + wPerp * (s1.z * 0.72);
    vec2 g2raw = rot1T * s2.yz;
    vec2 g2 = wDir * (g2raw.x * 1.25) + wPerp * (g2raw.y * 0.72);
    vec2 g3 = rot2T * s3.yz;
    vec2 g4 = rot3T * s4.yz;

    vec2 grad = g1 * 0.022
              + g2 * (0.024 * distFade)
              + g3 * (0.020 * distFade * distFade)
              + g4 * (0.013 * distFade * distFade);
    grad *= strength;
    return normalize(vec3(-grad.x, 1.0, -grad.y));
}

struct Ws2SurfaceData {
    vec3 macroNormal;
    vec3 diffuseNormal;
    vec3 specularNormal;
    vec2 dispXZ;
    float chopCrest;
    float persistFoam;
    float freshBreak;
};

Ws2SurfaceData ws2EvaluateSurface(vec2 worldXZ, float simTime, float mask, float dist, vec3 viewDir) {
    float activeTime = (uWs2Time > 0.0001) ? uWs2Time : simTime;
    float t = activeTime * uWs2SpeedScale;

    float macroShoal = pow(smoothstep(0.015625, 1.0, vWs2ShoreNorm), 1.35);
    float midShoal   = pow(smoothstep(0.011, 0.65, vWs2ShoreNorm), 1.15);
    float chopShoal  = smoothstep(0.00625, 0.34375, vWs2ShoreNorm);
    float pinchShoal = smoothstep(0.0234, 0.72, vWs2ShoreNorm);

    float midFade  = 1.0 - smoothstep(140.0, 300.0, dist);
    float chopFade = 1.0 - smoothstep(22.0, 68.0, dist);

    float w0 = macroShoal * mask;
    float w1 = midFade * midShoal * mask;
    float w2 = chopFade * chopShoal * 1.20 * mask;

    vec2 uv0 = worldXZ / 179.0;
    vec2 uv1 = worldXZ / 43.0;
    vec2 uv2 = worldXZ / 19.0;
    const mat2 chopRot = mat2(0.7986, -0.6018, 0.6018, 0.7986);
    vec2 uv2b = (chopRot * worldXZ) / 26.3 + vec2(0.37, 0.61);

    vec4 d0 = texture(uWs2FftDisp, vec3(uv0, 0.0));
    vec4 d1 = texture(uWs2FftDisp, vec3(uv1, 1.0));
    vec4 d2 = mix(texture(uWs2FftDisp, vec3(uv2, 2.0)), texture(uWs2FftDisp, vec3(uv2b, 2.0)), 0.35);

    vec4 g0 = texture(uWs2FftGrad, vec3(uv0, 0.0));
    vec4 g1 = texture(uWs2FftGrad, vec3(uv1, 1.0));
    vec4 g2a = texture(uWs2FftGrad, vec3(uv2, 2.0));
    vec4 g2b = texture(uWs2FftGrad, vec3(uv2b, 2.0));
    vec2 g2bSlope = transpose(chopRot) * g2b.xy;
    vec4 g2 = vec4(mix(g2a.xy, g2bSlope, 0.35), mix(g2a.zw, g2b.zw, 0.35));

    vec2 f0 = texture(uWs2FftFoam, vec3(uv0, 0.0)).rg;
    vec2 f1 = texture(uWs2FftFoam, vec3(uv1, 1.0)).rg;
    vec2 f2 = mix(texture(uWs2FftFoam, vec3(uv2, 2.0)).rg, texture(uWs2FftFoam, vec3(uv2b, 2.0)).rg, 0.35);

    float Sx = (g0.x * w0 + g1.x * w1 + g2.x * w2) * uWs2AmpScale;
    float Sz = (g0.y * w0 + g1.y * w1 + g2.y * w2) * uWs2AmpScale;
    float lam = uWs2SteepScale * uWs2AmpScale * pinchShoal;
    float w2J = w2 * 0.45;
    float jxx = 1.0 + lam * (g0.z * w0 + g1.z * w1 + g2.z * w2J);
    float jzz = 1.0 + lam * (g0.w * w0 + g1.w * w1 + g2.w * w2J);
    float jxz =       lam * (d0.w * w0 + d1.w * w1 + d2.w * w2J);

    vec3 T = vec3(max(0.15, jxx), Sx, jxz);
    vec3 B = vec3(jxz, Sz, max(0.15, jzz));
    vec3 macroN = normalize(cross(B, T));
    if (macroN.y < 0.05) macroN = normalize(vec3(macroN.x, 0.05, macroN.z));

    float jDet = jxx * jzz - jxz * jxz;
    float fragWaveFoam = clamp((0.24 + 0.48 - jDet) * 2.1, 0.0, 1.0);
    float chopCrest = clamp((d2.y * w2) / 0.16, -1.0, 1.0);

    float macroNdotV = clamp(dot(macroN, viewDir), 0.0, 1.0);
    float grazingAA = mix(1.0, smoothstep(0.06, 0.48, macroNdotV), 0.75);
    float distFade = (1.0 - smoothstep(14.0, 80.0, dist)) * (0.20 + 0.80 * grazingAA);
    float detailScale = clamp(0.45 + 0.35 * uWs2AmpScale, 0.35, 1.05) * 0.58;

    vec3 simDiffN = ws2SimplexOceanNormal(worldXZ, t, distFade, 0.72 * mask * detailScale);
    vec3 simSpecN = ws2SimplexOceanNormal(worldXZ, t, distFade, 1.05 * mask * detailScale);

    Ws2SurfaceData sd;
    sd.macroNormal    = macroN;
    sd.diffuseNormal  = ws2BlendRNM(macroN, simDiffN);
    vec3 rawSpecN     = ws2BlendRNM(macroN, simSpecN);
    float specFacing  = smoothstep(0.02, 0.22, dot(rawSpecN, viewDir));
    sd.specularNormal = normalize(mix(macroN, rawSpecN, specFacing));
    sd.dispXZ         = (d0.xz * w0 + d1.xz * w1 + d2.xz * w2) * lam;
    sd.chopCrest      = chopCrest;
    sd.persistFoam    = clamp(f0.r * w0 * 0.85 + f1.r * w1 * 1.05 + f2.r * w2J * 0.65, 0.0, 1.35);
    sd.freshBreak     = clamp(max(fragWaveFoam, f0.g * w0 + f1.g * w1), 0.0, 1.0);
    return sd;
}

vec3 ws2BendNormalForSSR(vec3 vanillaBentNormal, vec3 posWS, float isHorizontal) {
    if (isHorizontal < 0.5 || vWs2WaveMask <= 0.001) return vanillaBentNormal;
    float dist = length(posWS);
    vec3 viewDir = normalize(-posWS);
    Ws2SurfaceData sd = ws2EvaluateSurface(vWs2WorldXZ, Time, vWs2WaveMask, dist, viewDir);
    return normalize(mix(vanillaBentNormal, sd.diffuseNormal, 0.80));
}

// --- Painterly Sea of Thieves Multi-Frequency Foam (Rare SIGGRAPH: High-Freq Crest -> Low-Freq Web Trail) ---
float ws2WarpedCellWeb(vec2 p, float width) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    float d1 = 8.0;
    float d2 = 8.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 g = vec2(float(x), float(y));
            vec2 o = ws2Hash22(i + g);
            vec2 r = g + o - f;
            float d = dot(r, r);
            if (d < d1) { d2 = d1; d1 = d; }
            else if (d < d2) { d2 = d; }
        }
    }
    float edge = sqrt(d2) - sqrt(d1);
    return 1.0 - smoothstep(0.02, width, edge);
}

// Studio: foamScale=0.50, webWarp=0.42 -> returns vec3(broadWebTrail, tightCrestFroth, smoothWash)
vec3 ws2SeaOfThievesFoam(vec2 worldXZ, float t, float distFade) {
    vec2 p = worldXZ * 0.50;
    vec3 w1 = ws2SimplexD(p * 0.28 + vec2(-t * 0.12, t * 0.08));
    vec3 w2 = ws2SimplexD(p * 0.62 + vec2(t * 0.10, -t * 0.12));
    vec2 warp = (vec2(w1.x, w2.x) * 0.85 + vec2(w1.y, w2.z) * 0.15) * 0.42;

    vec2 windDir  = vec2( 0.8829, 0.4695);
    vec2 windPerp = vec2(-0.4695, 0.8829);
    vec2 stretched = vec2(dot(p + warp, windDir) * 0.36, dot(p + warp, windPerp) * 0.64);

    float webLarge = ws2WarpedCellWeb(stretched + vec2(-t * 0.14, t * 0.05), 0.30);
    float webMed   = ws2WarpedCellWeb(stretched * 1.65 + vec2(t * 0.10, -t * 0.11), 0.26) * distFade;
    float webTight = ws2WarpedCellWeb(stretched * 2.85 + vec2(-t * 0.20, t * 0.14), 0.36) * (0.35 + 0.65 * distFade);
    float tightFroth = clamp(max(webLarge * 0.75, max(webMed * 0.85, webTight * 0.92)), 0.0, 1.0);

    float wash = smoothstep(0.18, 0.82, (w1.x * 0.5 + 0.5) * 0.62 + (w2.x * 0.5 + 0.5) * 0.38);
    float webStrands = clamp(max(webLarge * 0.92, webMed * 0.62) * (0.45 + 0.55 * wash), 0.0, 1.0);
    return vec3(webStrands, tightFroth, wash);
}

float ws2GGX(float NdotH, float roughness) {
    float a = roughness * roughness;
    float a2 = a * a;
    float d = (NdotH * NdotH) * (a2 - 1.0) + 1.0;
    return a2 / (3.14159265 * d * d + 1e-5);
}

float ws2ReflectedClouds(vec3 reflDir, float t) {
    vec2 skyUV = reflDir.xz / (max(reflDir.y, 0.08) + 0.15);
    float c1 = ws2SimplexD(skyUV * 0.30 + vec2(t * 0.014, t * 0.008)).x * 0.5 + 0.5;
    float c2 = ws2SimplexD(skyUV * 0.72 - vec2(t * 0.010, t * 0.012)).x * 0.5 + 0.5;
    return smoothstep(0.45, 0.80, c1 * 0.65 + c2 * 0.35) * smoothstep(0.02, 0.26, reflDir.y);
}

// Organic Simplex-Warped Lapping Shoreline Alpha (shoreAlphaFeather = 0.25)
float ws2ComputeShoreAlpha(float deltaZ, vec2 worldXZ, float t) {
    if (deltaZ <= -0.05) return 0.985;
    float rawDepth = max(0.0, deltaZ);
    float lapNoise = ws2SimplexD(worldXZ * 0.55 + vec2(t * 0.22, -t * 0.16)).x;
    float lapWave  = sin(t * 2.1 + lapNoise * 2.6) * 0.06;
    float warpedDepth = max(0.0, rawDepth + lapNoise * 0.10 + lapWave);
    float feather = mix(0.22, 1.0, smoothstep(0.0, 0.25, warpedDepth));
    float deepAlpha = mix(0.78, 0.995, 1.0 - exp(-rawDepth * 0.95));
    return clamp(feather * deepAlpha, 0.22, 1.0);
}

float ws2SampleShoreDistBlocks(vec2 worldXZ) {
    if (uWs2ShoreOriginSize.z <= 1.0) return 128.0;
    vec2 uv = (worldXZ - uWs2ShoreOriginSize.xy) / uWs2ShoreOriginSize.z;
    if (uv.x < 0.01 || uv.x > 0.99 || uv.y < 0.01 || uv.y > 0.99) return 128.0;
    return texture(uWs2ShoreSdf, uv).r * 128.0;
}

vec3 ws2ApplySeaOfThievesWater(
    vec3 hytaleFinalColor,
    vec3 hytaleSSRColor,
    vec3 hytaleUnderWaterColor,
    vec3 posWS,
    vec3 detailNormal,
    float waterDepthDeltaZ,
    float skyLight,
    sampler2D lowResDepthTex,
    vec2 screenUV,
    float fragPosVSZ
) {
    float dist = length(posWS);
    vec3 viewDir = normalize(-posWS);
    vec3 sunDir = normalize(SunPositionWS);

    float sunElev = clamp(sunDir.y * 2.8 + 0.35, 0.18, 1.0);
    float caveMask = smoothstep(0.02, 0.35, skyLight);
    float lightMask = mix(0.22, sunElev, caveMask);

    // 1. Exact Per-Pixel 3-Cascade JONSWAP FFT + Anti-Ellipse Ripple Normals
    Ws2SurfaceData sd = ws2EvaluateSurface(vWs2WorldXZ, Time, vWs2WaveMask, dist, viewDir);
    vec3 diffN = sd.diffuseNormal;
    vec3 specN = sd.specularNormal;
    float macroShoalFS = pow(smoothstep(0.015625, 1.0, vWs2ShoreNorm), 1.35);
    float chopWeight = 0.16 * macroShoalFS + 0.06;
    float combinedCrest = clamp(vWs2WaveHeight * 0.78 + sd.chopCrest * chopWeight, -1.0, 1.0);

    // 2. Studio-Tuned Storm 4-Stop Palette + Coastal Trough Lift + Boat Silhouette Anti-Aliasing
    float depth = max(0.0, waterDepthDeltaZ);
    float depthGrad = fwidth(depth);
    float silhouetteSafe = 1.0 - smoothstep(0.15, 0.65, depthGrad);
    vec3 beerTransmission = exp(-vec3(0.48, 0.16, 0.08) * depth);
    float sdfDistBlocks = ws2SampleShoreDistBlocks(vWs2WorldXZ);
    float coastalShallow = 1.0 - smoothstep(3.0, 14.0, sdfDistBlocks);

    vec3 deepTroughCol = vec3(0.0118, 0.0706, 0.1216); // #03121f
    vec3 midSlopeCol   = vec3(0.0314, 0.2000, 0.2784); // #083347
    vec3 upperWaveCol  = vec3(0.0510, 0.3569, 0.3804); // #0d5b61
    vec3 shallowAqua   = vec3(0.1020, 0.5451, 0.5294); // #1a8b87

    float coastalProx = 1.0 - smoothstep(2.0, 83.2, sdfDistBlocks);
    vec3 effDeepTrough = mix(deepTroughCol, mix(midSlopeCol, shallowAqua, 0.45), coastalProx * 0.72);
    vec3 effMidSlope   = mix(midSlopeCol, upperWaveCol, coastalProx * 0.72 * 0.55);

    float crestT = smoothstep(-1.154, 1.154, combinedCrest);
    vec3 swellGrad = mix(effDeepTrough, effMidSlope, smoothstep(0.0, 0.55, crestT));
    swellGrad = mix(swellGrad, upperWaveCol, smoothstep(0.45, 1.0, crestT));

    float deepT = 1.0 - exp(-depth * 0.34);
    float shallowBlend = (1.0 - deepT) * coastalShallow;
    vec3 waterBody = mix(swellGrad, shallowAqua, shallowBlend);

    float NdotL = clamp(dot(diffN, sunDir), 0.0, 1.0);
    float wrapLight = clamp(dot(diffN, sunDir) * 0.5 + 0.5, 0.0, 1.0);
    waterBody *= mix(0.792, 1.208, wrapLight);

    vec3 refractedSeafloor = min(hytaleUnderWaterColor, vec3(0.88)) * beerTransmission;
    float refractWeight = clamp(beerTransmission.g * 0.55, 0.0, 0.55) * (1.0 - smoothstep(0.5, 3.2, depth)) * coastalShallow;
    vec3 col = mix(waterBody * lightMask, refractedSeafloor, refractWeight);

    // 3. Backlit Jade-Emerald Subsurface Scattering (studio: sssIntensity=0.88, sssBackPower=2.6)
    vec3 backLightDir = normalize(sunDir + diffN * 0.45);
    float viewThrough = pow(clamp(dot(viewDir, -backLightDir), 0.0, 1.0), 2.6);
    float sunBackWrap = pow(clamp(dot(sunDir, -diffN) * 0.5 + 0.5, 0.0, 1.0), 2.0);
    float slopeThinness = smoothstep(0.98, 0.35, diffN.y);
    float sssMask = smoothstep(-0.15, 0.85, combinedCrest) * (0.35 + 0.65 * slopeThinness) * vWs2WaveMask;
    float sssIntensity = (0.32 + 0.92 * viewThrough + 0.36 * sunBackWrap) * sssMask * 0.88 * lightMask;

    vec3 sssEmerald = vec3(0.0314, 0.5882, 0.4549); // #089674
    vec3 sssMint    = vec3(0.2510, 0.9412, 0.7608); // #40f0c2
    vec3 sssColor = mix(sssEmerald, sssMint, smoothstep(0.15, 0.95, combinedCrest));
    col += sssColor * sssIntensity * 0.85;

    // Particle-stretched foam coordinates + Parallax Submerged Turquoise Wash (studio: subBubbleDepth=0.35, milkyTrail=0.85)
    float foamDistAA = 1.0 - smoothstep(35.0, 120.0, dist);
    vec2 foamXZ = vWs2WorldXZ - sd.dispXZ * 0.48;
    vec3 foamData = ws2SeaOfThievesFoam(foamXZ, Time, foamDistAA);
    float webStrands = foamData.x;
    float tightFroth = foamData.y;
    float frothBody  = foamData.z;

    vec2 parallaxOff = (viewDir.xz / max(viewDir.y + 0.40, 0.40)) * 0.35;
    vec3 subData = ws2SeaOfThievesFoam(foamXZ - parallaxOff, Time * 0.85, foamDistAA);
    float subVeilMask = clamp(smoothstep(0.06, 0.65, sd.persistFoam) * (0.40 + 0.60 * subData.z), 0.0, 1.0) * vWs2WaveMask;
    vec3 subBubbleCol = mix(sssEmerald, vec3(0.26, 0.90, 0.84), 0.68) * lightMask;
    col = mix(col, subBubbleCol, subVeilMask * 0.58 * 0.85);

    // 4. Stormy Sky, Cloud & Solar Disc Reflections (suppressed where matte painted foam sits!)
    float NdotV = max(dot(specN, viewDir), 0.12);
    float fresnel = 0.02 + 0.98 * pow(1.0 - NdotV, 4.8);
    float waveTopSheen = smoothstep(0.0, 0.90, combinedCrest) * pow(1.0 - NdotV, 3.2) * 0.10;

    vec3 reflDir = reflect(-viewDir, specN);
    float RdotS = max(dot(reflDir, sunDir), 0.0);

    float horizonT = pow(clamp(1.0 - max(reflDir.y, 0.0) * 1.9, 0.0, 1.0), 1.6);
    vec3 cleanSkyTop = mix(clamp(FogTopColor.rgb, vec3(0.10), vec3(0.85)), vec3(0.2196, 0.3373, 0.4196), 0.65);
    vec3 cleanSkyHor = mix(clamp(FogFrontColor.rgb, vec3(0.20), vec3(0.95)), vec3(0.4314, 0.5373, 0.6000), 0.45);
    vec3 skyRefl = mix(cleanSkyTop, cleanSkyHor, horizonT);

    vec3 warmSunCol = mix(vec3(1.0000, 0.9451, 0.8000), clamp(SunLightColor.rgb * 1.25, vec3(0.7, 0.65, 0.5), vec3(1.4)), 0.40);
    float sunHalo = pow(RdotS, 14.0) * 0.50;
    float sunDisc = pow(RdotS, 140.0) * 2.00;
    skyRefl += warmSunCol * (sunHalo + sunDisc) * lightMask;

    float clouds = ws2ReflectedClouds(reflDir, Time);
    vec3 cloudCol = mix(vec3(0.92, 0.97, 0.99), warmSunCol, 0.30);
    skyRefl = mix(skyRefl, cloudCol, clouds * 0.32 * lightMask);

    // 5. Golden Sun-Path Ribbon + Dancing Sparkles (studio: sunPath=0.85, sparkle=0.95)
    vec3 halfVec = normalize(sunDir + viewDir);
    float NdotH = clamp(dot(specN, halfVec), 0.0, 1.0);
    float sparkleNoise = ws2SimplexD(vWs2WorldXZ * 6.5 + vec2(Time * 1.4, -Time * 1.1)).x * 0.5 + 0.5;
    float sparkleGate = smoothstep(0.38, 0.80, sparkleNoise);

    float sunPathRibbon = (pow(RdotS, 24.0) * 0.65 + ws2GGX(NdotH, 0.24) * 0.085) * 0.85;
    float dancingGlints = (pow(RdotS, 220.0) * 2.40 * (0.45 + 1.15 * sparkleGate)
                        + ws2GGX(NdotH, 0.04) * 0.030 * (0.40 + 1.35 * sparkleGate)) * 0.95;
    vec3 specContrib = warmSunCol * clamp(sunPathRibbon + dancingGlints, 0.0, 2.40) * (0.35 + 0.65 * fresnel) * lightMask;

    // 6. Unified Sea of Thieves Multi-Frequency Persistent Foam + Whitecaps
    // Studio: whitecapAmt=0.90, whitecapThresh=0.24, crestFoamAmt=1.35, foamErosion=0.24, foamThickness=2.35
    float peakSteep = smoothstep(0.985, 0.78, sd.macroNormal.y);
    float crestBoost = smoothstep(0.10, 0.68, combinedCrest)
                     * (0.40 + 0.75 * peakSteep)
                     * smoothstep(0.05, 0.25, sdfDistBlocks / 12.0);
    float whitecapEnergy = clamp((sd.freshBreak * 0.65 + crestBoost * 0.55) * 0.90, 0.0, 1.35)
                         * (0.35 + 0.65 * smoothstep(0.02, 0.35, sd.persistFoam + sd.freshBreak))
                         * vWs2WaveMask;

    float hiFreqMix = smoothstep(0.15, 0.78, whitecapEnergy);
    float laceHeight = mix(
        clamp(webStrands * 0.85 + frothBody * 0.20, 0.0, 1.0),
        clamp(tightFroth * 0.82 + frothBody * 0.32, 0.0, 1.0),
        hiFreqMix
    );

    float foamField = clamp(max(sd.persistFoam * 1.35, whitecapEnergy * 0.88), 0.0, 1.35) * vWs2WaveMask;
    float softEdge = 0.24 + (1.0 - foamDistAA) * 0.16;
    float erodeThresh = clamp(0.96 - foamField * 0.90, 0.08, 0.96);

    float crestFoam = smoothstep(erodeThresh - softEdge, erodeThresh + softEdge, laceHeight) * smoothstep(0.05, 0.22, foamField);
    float crestCap = clamp(crestFoam * smoothstep(0.22, 0.80, whitecapEnergy) * (0.45 + 0.55 * tightFroth), 0.0, 1.0);

    // Smooth coastline-hugging surf ribbons (pure painted ribbons following the beach contour, no web noise!)
    float shoreWarp = ws2SimplexD(vWs2WorldXZ * 0.28 + vec2(Time * 0.12, -Time * 0.09)).x * 0.42;
    float warpedSdfDist = max(0.0, sdfDistBlocks + shoreWarp);

    float sdfProx = clamp(1.0 - warpedSdfDist / 5.5, 0.0, 1.0);
    float surfLine = smoothstep(0.56, 0.90, 0.5 + 0.5 * sin(warpedSdfDist * 2.8 - Time * 2.2));
    float sdfBeachFoam = surfLine * sdfProx * 0.92;

    // 4-tap radial terrain cliff foam (gated by terrain SDF & silhouetteSafe -> zero boat edge artifacts!)
    float terrainCliffGate = (1.0 - smoothstep(1.5, 4.5, sdfDistBlocks)) * silhouetteSafe;
    float cliffSlapFoam = 0.0;
    if (terrainCliffGate > 0.01) {
        vec2 tapStep = InvViewportSize * 3.0;
        float dL = fragPosVSZ + texture(lowResDepthTex, clamp(screenUV + vec2(-tapStep.x, 0.0), 0.001, 0.999)).r * FarClipPlane;
        float dR = fragPosVSZ + texture(lowResDepthTex, clamp(screenUV + vec2( tapStep.x, 0.0), 0.001, 0.999)).r * FarClipPlane;
        float dU = fragPosVSZ + texture(lowResDepthTex, clamp(screenUV + vec2(0.0,  tapStep.y), 0.001, 0.999)).r * FarClipPlane;
        float dD = fragPosVSZ + texture(lowResDepthTex, clamp(screenUV + vec2(0.0, -tapStep.y), 0.001, 0.999)).r * FarClipPlane;
        float vL = (dL > 0.02) ? dL : 99.0;
        float vR = (dR > 0.02) ? dR : 99.0;
        float vU = (dU > 0.02) ? dU : 99.0;
        float vD = (dD > 0.02) ? dD : 99.0;
        float minNeighborDepth = min(min(vL, vR), min(vU, vD));
        float cliffProx = clamp(1.0 - minNeighborDepth / 0.55, 0.0, 1.0);
        cliffSlapFoam = smoothstep(0.32, 0.76, cliffProx) * 0.72 * terrainCliffGate;
    }

    // Smooth contact foam hugging terrain shorelines (suppressed on boat silhouettes via coastalShallow * edgeAntiAlias)
    float shoreProx = clamp(1.0 - depth / 0.55, 0.0, 1.0);
    float edgeAntiAlias = smoothstep(0.01, 0.09, depth) * silhouetteSafe;
    float contactFoam = smoothstep(0.24, 0.72, shoreProx) * shoreProx * 0.88 * coastalShallow * edgeAntiAlias;

    float combinedShoreFoam = clamp(max(max(sdfBeachFoam, cliffSlapFoam), contactFoam), 0.0, 0.92);
    float totalFoam = clamp(max(crestFoam, combinedShoreFoam), 0.0, 0.95);

    // Matte painted foam suppresses mirror water reflections & sparkles cleanly
    float wetMask = 1.0 - totalFoam * 0.85;
    col = mix(col, skyRefl, clamp((fresnel * 0.56 + waveTopSheen) * wetMask, 0.0, 0.72) * lightMask);
    col += specContrib * wetMask;

    // Painterly 3-stop Sea of Thieves foam color ramp + crisp creamy whitecaps
    float sunFace = clamp(dot(diffN, sunDir) * 0.55 + 0.45, 0.0, 1.0);
    float coreThick = clamp(smoothstep(0.18, 0.88, totalFoam) * (0.65 + 0.35 * crestCap) * 1.35, 0.0, 1.0);
    vec3 rimAquaCol  = mix(shallowAqua * 1.25, vec3(0.52, 0.92, 0.88), 0.55);
    vec3 coolFoamCol = mix(vec3(0.70, 0.86, 0.90), rimAquaCol, 0.35);
    vec3 warmFoamCol = mix(vec3(0.96, 0.985, 0.995), warmSunCol, 0.14);
    vec3 foamLit = mix(coolFoamCol, warmFoamCol, sunFace);
    foamLit = mix(rimAquaCol, foamLit, smoothstep(0.05, 0.65, coreThick));
    vec3 whitecapCol = mix(vec3(0.95, 0.98, 1.0), warmSunCol, 0.12) * (0.88 + 0.16 * sunFace);
    foamLit = mix(foamLit, whitecapCol, clamp(crestCap * 1.15, 0.0, 1.0)) * lightMask;
    col = mix(col, foamLit, totalFoam);

    // 7. Horizon Aerial Perspective + Gentle Tone Curve
    float horizonHaze = smoothstep(85.0, 210.0, dist);
    vec3 horizonFog = clamp(FogFrontColor.rgb, vec3(0.15), vec3(1.10));
    col = mix(col, horizonFog, horizonHaze * 0.55);

    vec3 tone = col / (1.0 + col * 0.14);
    return clamp(tone * 1.14, vec3(0.0), vec3(2.20));
}
