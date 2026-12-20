// ============================================================================
// WaterSimulationV2 — Mode D Shared Gerstner Ocean Include (GLSL 330)
// Exact mathematical mirror of dev.watersim.v2.wave.WaveField (Java Server)
// ============================================================================

struct GerstnerResult {
    vec3 displacement;   // (dx, dy, dz) in world blocks
    vec3 normal;         // Analytical unit surface normal
    float jacobianDet;   // Horizontal compression determinant (< 0.76 -> whitecap foam)
    float foamFactor;    // Normalized [0..1] crest foam mask
};

// Base 6-wave directional spectrum: (dirX, dirZ, wavelength, amplitude)
const vec4 WS2_WAVE_GEOM[6] = vec4[6](
    vec4( 0.852803,  0.522233, 46.0, 0.62),
    vec4( 0.419085,  0.907947, 31.0, 0.42),
    vec4(-0.681533,  0.731787, 21.5, 0.26),
    vec4( 0.960000, -0.280000, 15.0, 0.17),
    vec4(-0.249615, -0.968345,  9.7, 0.10),
    vec4( 0.600000, -0.800000,  6.3, 0.06)
);

// (normalizedSteepness, phaseOffset) — sum of steepness = 0.82 (< 1.0, zero looping)
const vec2 WS2_WAVE_PARAMS[6] = vec2[6](
    vec2(0.17, 0.00),
    vec2(0.15, 1.37),
    vec2(0.14, 2.71),
    vec2(0.13, 4.19),
    vec2(0.12, 0.83),
    vec2(0.11, 5.42)
);

const float WS2_TWO_PI = 6.28318530718;
const float WS2_GRAVITY = 9.81;

// Preset scales (match dev.watersim.v2.wave.SeaState):
//   CALM:     amp=0.30, steep=0.35, speed=0.85
//   MODERATE: amp=0.75, steep=0.65, speed=1.00
//   CHOPPY:   amp=1.15, steep=0.85, speed=1.10
//   STORM:    amp=1.75, steep=1.00, speed=1.25
GerstnerResult evaluateGerstnerOcean(
    vec2 worldXZ,
    float simTime,
    float ampScale,
    float steepScale,
    float speedScale
) {
    float t = simTime * speedScale;
    vec3 disp = vec3(0.0);
    vec3 n = vec3(0.0, 1.0, 0.0);
    float jxx = 1.0;
    float jzz = 1.0;
    float jxz = 0.0;

    for (int i = 0; i < 6; i++) {
        vec2 dir = WS2_WAVE_GEOM[i].xy;
        float wavelength = WS2_WAVE_GEOM[i].z;
        float amp = WS2_WAVE_GEOM[i].w * ampScale;
        float qKAmp = clamp(WS2_WAVE_PARAMS[i].x * steepScale, 0.0, 0.45);
        float phase = WS2_WAVE_PARAMS[i].y;

        float k = WS2_TWO_PI / wavelength;
        float omega = sqrt(WS2_GRAVITY * k);
        float qAmp = qKAmp / k;
        float kAmp = k * amp;

        float theta = k * dot(dir, worldXZ) - omega * t + phase;
        float s = sin(theta);
        float c = cos(theta);

        disp.x += qAmp * dir.x * c;
        disp.y += amp * s;
        disp.z += qAmp * dir.y * c;

        n.x -= dir.x * kAmp * c;
        n.z -= dir.y * kAmp * c;
        n.y -= qKAmp * s;

        float qks = qKAmp * s;
        jxx -= dir.x * dir.x * qks;
        jzz -= dir.y * dir.y * qks;
        jxz -= dir.x * dir.y * qks;
    }

    GerstnerResult res;
    res.displacement = disp;
    res.normal = normalize(n);
    res.jacobianDet = jxx * jzz - jxz * jxz;
    res.foamFactor = clamp((0.76 - res.jacobianDet) * 2.5, 0.0, 1.0);
    return res;
}
