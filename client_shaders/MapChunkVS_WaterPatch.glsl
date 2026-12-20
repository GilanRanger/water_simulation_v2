// ============================================================================
// WaterSimulationV2 — Mode D Patch for MapChunkVS.glsl
// Replaces lines 187-211 inside switch (effectID) under #if ALPHA_BLEND
// Add outputs at top of MapChunkVS.glsl:
//   out float fragWaveHeight;
//   out float fragWaveFoam;
//   out vec3  fragWaveNormalWS;
// And #include "GerstnerOcean_inc.glsl"
// ============================================================================

        case EFFECT_WATER:
        case EFFECT_WATERENVIRONMENTCOLOR:
        case EFFECT_WATERENVIRONMENTTRANSITION:
        {
            float distToCamera = length(positionWS.xyz);
            float maxDistanceForWaves = 220.0;
#if USE_OIT
            maxDistanceForWaves = IsCameraUnderwater > 0.0 ? 24.0 : 128.0;
#endif
            float waveFadeOut = 1.0 - smoothstep(maxDistanceForWaves * 0.55, maxDistanceForWaves, distToCamera);

            // Continuous world-space XZ coordinate across chunk boundaries
            vec2 worldXZ = positionWS.xz + CameraPosition.xz;

            // Default MODERATE preset (swap or bind uniforms for CALM / CHOPPY / STORM)
            GerstnerResult wave = evaluateGerstnerOcean(worldXZ, Time, 0.75, 0.65, 1.00);

            // effectParam == 1.0 on open top water faces, 0.0 on shorelines/adjacent solids
            float mask = effectParam * waveFadeOut;
            positionWS.xyz += wave.displacement * mask;

            fragWaveHeight = wave.displacement.y * mask;
            fragWaveFoam = wave.foamFactor * mask;
            fragWaveNormalWS = normalize(mix(normal, wave.normal, mask));
            break;
        }
