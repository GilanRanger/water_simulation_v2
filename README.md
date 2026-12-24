# Hytale Water Simulation v2 (Proof of Concept)

A *Sea of Thieves*-inspired **3-cascade JONSWAP FFT ocean simulation**, **stylized foam & GPU sea spray renderer**, and **6-DOF buoyant ship physics engine** for Hytale — complete with a drivable multi-voxel **Pirate Sloop**, 6-DOF vanilla boats, coastal shoaling, biome/weather color blending, and an interactive WebGL2 browser tuner (`water_studio.html`).

> **Proof of Concept Status:** This repository is a completed technical proof-of-concept demonstrating physically synchronized ocean waves and floating multi-voxel ships in Hytale.

---

## Showcase

<!-- Add screenshots or GIFs under docs/media/ and link them here -->
| Open Ocean & Stylized Foam | Drivable Pirate Sloop & Deck Riding | Interactive Water Studio (`water_studio.html`) |
| :---: | :---: | :---: |
| *Add screenshot* | *Add screenshot* | *Add screenshot* |

---

## Key Features

### Visual Ocean & Rendering (Client OpenGL Shader Hook)
- **3-Cascade JONSWAP Tessendorf FFT Ocean (`179m / 43m / 19m`):** Deterministic multi-scale swell, mid-wave, and chop displacement + Jacobian crest folding, phase-locked between GPU shaders and server physics.
- **Stylized *Sea of Thieves* Foam:** Persistent advected foam trails, crisp whitecaps, parallax submerged wash, and smooth coastline-hugging surf ribbons.
- **128-Block Coastal SDF & 16-Block Biome Blending:** Server-generated `512×512` `RGBA8` distance field smoothly dampens waves approaching shores and blends Hytale's live biome & weather water palettes across ~16 blocks.
- **Depth-Buffered GPU Sea Spray:** Procedural wind-whipped spray curtains and ballistic droplet flicks rendered into Hytale's pre-bloom `FBO 9` with full 3D depth occlusion, plus hull wave-slap and slamming splashes.
- **3D Oriented Hull Water Cutouts:** Per-layer exact hull SDF cutouts prevent ocean waves from clipping inside vanilla boats, hollow test hulls, and the Pirate Sloop's deck/bilge at any draft, pitch, or roll.

### 6-DOF Buoyancy & Ship Physics (Server Plugin)
- **Drivable Multi-Voxel Pirate Sloop (`/water sloop`):**
  - 315 face-connected `BlockEntity` voxels with weighted V-keel ballast, hollow bilge air displacement, walkable decks/quarterdeck, and native rotated hard hitbox collision (`WS2_ShipDeckCollision.json`).
  - **Native `[F]` Helm Mounting:** Walk up to the quarterdeck helm pedestal and press **`F`** (or run `/water helm`) to sail with **`W`/`S`** (sail/brake), **`A`/`D`** (rudder), **`Shift + W`** (full-wind boost), and **Crouch** to step off and walk the deck.
  - Streamlined keel anti-leeway drag, turn heeling, and waterline island/beach collision guards.
- **6-DOF Vanilla Boat Physics:** Multi-point hull buoyancy, anisotropic keel drag, bow-slam damping, 2nd-order pitch/roll, and wave-riding WASD sailing.
- **Unified Entity Buoyancy:** Synchronized wave buoyancy for swimming players, items, creatures/NPCs, and arbitrary multi-voxel rigid bodies (`/water prism`, `/water bowl`).
- **8-Level Sea-State Spectrum (`/water preset`):** Smoothly transitions live from `off` and `glass` through `calm`, `gentle`, `breeze`, `swell`, `moderate`, `choppy`, and `storm`.

### Browser Shader Lab (`water_studio.html`)
- Standalone zero-dependency WebGL2 ocean, foam, sea-spray, and floating-prism prototyping studio. Open `water_studio.html` directly in any modern browser to tune wave cascades, foam parameters, and spray particles interactively.

---

## Client-Side Requirements Disclaimer

Because Hytale does not currently expose custom server-sent water shaders, tessellation hooks, or raw client WASD input for custom-mounted ships, this proof-of-concept uses a **local Windows OpenGL proxy (`opengl32.dll`)** alongside the Java server plugin:

| Component | Pure Server Plugin (`WaterSimulationV2.jar`) | Client Hook (`opengl32.dll` + `ws2_shaders/`) |
| :--- | :---: | :---: |
| 6-DOF Buoyancy (Boats, Sloop, Entities, Items, Players) | Yes | — |
| Coastal SDF & Biome Tint Computation | Yes | Consumed as `RGBA8` texture |
| Native `[F]` Helm Mount & Rotated Deck Collision | Yes | — |
| 3-Cascade FFT Vertex Tessellation & Stylized Ocean/Foam Shader | — | **Required** |
| Depth-Buffered GPU Sea Spray & Hull Cutouts | — | **Required** |
| Raw `W/A/S/D + Shift` Polling While Mounted on Wave-Riding Ships | — | **Required** (fallback: `/water sail`) |

- **Platform:** Windows x64 (`HytaleClient.exe` OpenGL renderer).
- **Reversible:** Run `uninstall_mode_d.bat` (or `client_hook/install_client_shaders.ps1 -Uninstall`) at any time to remove `opengl32.dll`, `ws2_shaders/`, the singleplayer JAR, and local IPC files, returning Hytale to 100% vanilla.
- **Debug Logging:** Silent by default. Set environment variable `WS2_DEBUG=1` before launching Hytale to enable `ws2_hook.log` and patched shader dumps (`last_patched_vs/fs.glsl`).

---

## Architecture

```mermaid
flowchart LR
    subgraph Server["Hytale Server Plugin (Java 25)"]
        WF["WaveField<br/>3-Cascade JONSWAP"]
        SDF["ShorelineSdfSystem<br/>512x512 RGBA8 SDF + Biome Blur"]
        BP["BoatHullPhysics &<br/>BoatWaveBuoyancySystem"]
        RB["VoxelRigidBodyPhysics &<br/>FloatingRigidBodySystem"]
        WF --> BP
        WF --> RB
        SDF --> BP
        SDF --> RB
    end

    subgraph IPC["Local IPC (%APPDATA%/Hytale)"]
        F1["ws2_live_state.txt<br/>ws2_shore_sdf.bin"]
        F2["ws2_boats.txt<br/>ws2_bodies.txt"]
        F3["ws2_pilot_keys.txt"]
    end

    subgraph Client["Hytale Client Hook (C++17 opengl32.dll + GLSL)"]
        FFT["GPU/CPU 3-Cascade FFT<br/>Disp / Grad / Foam"]
        SH["ws2_ocean_vs.glsl &<br/>ws2_ocean_fs.glsl"]
        SP["FBO 9 GPU Sea Spray &<br/>Hull Impact Splashes"]
        FFT --> SH
        FFT --> SP
    end

    SDF --> F1 --> Client
    BP --> F2 --> Client
    RB --> F2
    Client --> F3 --> BP
    F3 --> RB
```

---

## In-Game Commands

| Command | Description |
| :--- | :--- |
| `/water status` | Show current sea state, simulation time, and local wave height/normal/foam |
| `/water preset <name\|0-8>` | Switch sea state live: `0` `off`, `1` `glass`, `2` `calm`, `3` `gentle`, `4` `breeze`, `5` `swell`, `6` `moderate`, `7` `choppy`, `8` `storm` |
| `/water sloop` | Spawn the drivable 315-block Pirate Sloop ahead of you (press **`F`** on the helm pedestal to sail!) |
| `/water helm` | Take or release the wheel of the nearest Pirate Sloop (within 35 blocks) |
| `/water bowl` | Spawn a hollow 5×3×7 wooden ship test hull with interior water cutout |
| `/water prism` | Spawn a 4×3×3 floating wooden rigid-body prism |
| `/water clearprisms` | Remove all spawned floating physics objects |
| `/water sail <stop\|slow\|half\|full\|reverse>` | Toggle hands-free sail throttle for vanilla boats (steer by looking left/right) |

---

## Building & Installing

### Prerequisites
- **Windows x64** with Hytale installed (`%APPDATA%\Hytale\install\...`)
- **JDK 25+** (auto-detected via `JAVA_HOME`, `PATH`, or `C:\Program Files\Java\jdk-*`)
- **Visual Studio 2022+ C++ x64 Build Tools** (`ml64` + `cl`, auto-detected via `vswhere.exe`) — only needed if rebuilding `opengl32.dll`

### 1. Build Server Plugin JAR
```powershell
powershell -ExecutionPolicy Bypass -File build.ps1
```
Outputs `target/WaterSimulationV2.jar`. You can also pass `-ServerJar <path>` or set `HYTALE_SERVER_JAR` if your `HytaleServer.jar` is in a custom location.

### 2. Build Client OpenGL Hook DLL
```powershell
powershell -ExecutionPolicy Bypass -File client_hook\build_hook.ps1
```
Outputs `client_hook/build/opengl32.dll`.

### 3. Install into Hytale Client & Singleplayer
Close Hytale, then run:
```bat
install_mode_d.bat
```
This installs `opengl32.dll` + `ws2_shaders/` into your Hytale client directory and copies `WaterSimulationV2.jar` into `%APPDATA%\Hytale\UserData\Mods\`. Enable **WaterSimulationV2** on your singleplayer world (or run `launch_server.bat` for a local dedicated server on `127.0.0.1`).

To uninstall everything (client hook, singleplayer JAR, and IPC files) and revert to vanilla:
```bat
uninstall_mode_d.bat
```

---

## Offline Test Suites

Both 6-DOF physics engines include headless 30 TPS offline test suites (no game client required):

```powershell
# Multi-voxel rigid-body & Pirate Sloop suite (12 scenarios + per-tick timing benchmark)
java -cp "target\WaterSimulationV2.jar;<path-to-HytaleServer.jar>" dev.watersim.v2.tools.VoxelRigidBodyTestHarness

# 6-DOF Vanilla Boat Hull physics suite (7 storm/steering/shore scenarios)
java -cp "target\WaterSimulationV2.jar;<path-to-HytaleServer.jar>" dev.watersim.v2.tools.BoatPhysicsTestHarness
```

---

## License

Released under the [MIT License](LICENSE).
