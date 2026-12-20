# WaterSimulationV2 — Mode D Client Shader Pack (GLSL)

These shaders mirror `dev.watersim.v2.wave.WaveField` on the GPU so that **Mode D** clients render true sweeping *Sea of Thieves*-style 3D Gerstner swells, backlit emerald subsurface scattering (SSS), and Jacobian crest foam directly on Hytale's existing 1m water vertex grid — with **0 chunk remeshing** and **~0 KB/s network overhead**.

## Files
- `GerstnerOcean_inc.glsl` — Exact 6-wave directional Gerstner math + analytical normal + Jacobian determinant.
- `MapChunkVS_WaterPatch.glsl` — Drop-in replacement for `MapChunkVS.glsl:187-211`.
- `MapChunkFS_WaterPatch.glsl` — Drop-in Sea of Thieves SSS + Jacobian whitecap foam shading for `MapChunkFS.glsl`.

## Using Mode D In-Game
1. Patch the client's embedded `HytaleClient.Graphics.Shaders.MapChunkVS.glsl` and `MapChunkFS.glsl` with the snippets above (keeping `Time` synced or matching your sea-state preset scale).
2. Join the server and run:
   ```
   /water mode shader
   ```
   This hides the Mode-C vanilla flat-water foam ripples for your client while keeping shared 3D breaking crest spray and full 30 TPS multi-point buoyancy.
