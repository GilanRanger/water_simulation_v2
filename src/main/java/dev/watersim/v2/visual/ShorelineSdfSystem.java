package dev.watersim.v2.visual;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.util.MathUtil;
import com.hypixel.hytale.protocol.Color;
import com.hypixel.hytale.server.core.asset.type.environment.config.Environment;
import com.hypixel.hytale.server.core.asset.type.fluid.Fluid;
import com.hypixel.hytale.server.core.asset.type.fluidfx.config.FluidFX;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.accessor.SectionReader;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.watersim.v2.wave.WaveField;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Computes a fast 256x256 2D Shoreline Signed Distance Field (SDF) around the player
 * using a 2-pass Chamfer Distance Transform (< 1ms) and writes it atomically to
 * %APPDATA%\Hytale\ws2_shore_sdf.bin for Mode D's OpenGL TES & FS shaders.
 *
 * Encodes distance to nearest solid land in [0..24] blocks -> uint8 [0..255]:
 *  - 0   = land / shoreline
 *  - 255 = >= 24 blocks from land (full open-ocean swells)
 */
public final class ShorelineSdfSystem extends EntityTickingSystem<EntityStore> {

    public static final int GRID_SIZE = 512;
    public static final int HALF_SIZE = GRID_SIZE / 2;
    public static final float MAX_SHORE_DIST_BLOCKS = 128.0f; // Wide 128-block coastal shoaling shelf!
    private static final double RECOMPUTE_MOVE_DIST_SQ = 12.0 * 12.0;
    private static final float MIN_INTERVAL_SEC = 0.50f;
    private static final float PERIODIC_REFRESH_SEC = 3.0f; // Re-scan as distant chunks stream in

    private final WaveField waveField;
    private final ComponentType<EntityStore, TransformComponent> transformType;
    private final Query<EntityStore> query;

    private final float[] distGrid = new float[GRID_SIZE * GRID_SIZE];
    private final float[] tintR = new float[GRID_SIZE * GRID_SIZE];
    private final float[] tintG = new float[GRID_SIZE * GRID_SIZE];
    private final float[] tintB = new float[GRID_SIZE * GRID_SIZE];
    private final float[] blurTmp = new float[GRID_SIZE * GRID_SIZE];
    private final byte[] encodedBytes = new byte[12 + GRID_SIZE * GRID_SIZE * 4];

    // Lock-free published snapshot for physics systems (PlayerWaveSwellSystem, BoatWaveBuoyancySystem, etc.)
    private record SdfSnapshot(int originX, int originZ, float[] dists) {}
    private volatile SdfSnapshot latestSnapshot = null;

    private int lastOriginX = Integer.MIN_VALUE;
    private int lastOriginZ = Integer.MIN_VALUE;
    private int lastSeaLevelY = Integer.MIN_VALUE;
    private float timer = MIN_INTERVAL_SEC; // Trigger immediately on first tick

    public ShorelineSdfSystem(
        @Nonnull WaveField waveField,
        @Nonnull ComponentType<EntityStore, Player> playerType,
        @Nonnull ComponentType<EntityStore, TransformComponent> transformType,
        @Nonnull ComponentType<EntityStore, PlayerRef> playerRefType
    ) {
        this.waveField = waveField;
        this.transformType = transformType;
        this.query = Query.and(playerType, transformType, playerRefType);
    }

    /**
     * Thread-safe bilinear sample of the 64-block coastal SDF in [0..1] (0=shore/land, 1=open ocean).
     */
    public double sampleShoreNorm(double worldX, double worldZ) {
        SdfSnapshot snap = this.latestSnapshot;
        if (snap == null) return 1.0;
        double fx = worldX - snap.originX - 0.5;
        double fz = worldZ - snap.originZ - 0.5;
        int x0 = (int) Math.floor(fx);
        int z0 = (int) Math.floor(fz);
        if (x0 < 1 || z0 < 1 || x0 >= GRID_SIZE - 2 || z0 >= GRID_SIZE - 2) {
            return 1.0;
        }
        double tx = fx - x0;
        double tz = fz - z0;
        float[] g = snap.dists;
        float d00 = g[z0 * GRID_SIZE + x0];
        float d10 = g[z0 * GRID_SIZE + (x0 + 1)];
        float d01 = g[(z0 + 1) * GRID_SIZE + x0];
        float d11 = g[(z0 + 1) * GRID_SIZE + (x0 + 1)];
        double d0 = d00 + (d10 - d00) * tx;
        double d1 = d01 + (d11 - d01) * tx;
        double distBlocks = d0 + (d1 - d0) * tz;
        return Math.clamp(distBlocks / MAX_SHORE_DIST_BLOCKS, 0.0, 1.0);
    }

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        return query;
    }

    @Override
    public void tick(
        float dt,
        int index,
        @Nonnull ArchetypeChunk<EntityStore> archetypeChunk,
        @Nonnull Store<EntityStore> store,
        @Nonnull CommandBuffer<EntityStore> commandBuffer
    ) {
        if (index != 0 || dt <= 0.0f) return;

        TransformComponent tc = archetypeChunk.getComponent(0, transformType);
        if (tc == null) return;

        Vector3d pos = tc.getPosition();
        // Keep GPU underwater hook updated with player's live coastal shore proximity (0=land/cave, 1=open ocean)
        if (this.latestSnapshot != null) {
            waveField.setPlayerShoreNorm(sampleShoreNorm(pos.x, pos.z));
        }

        timer += dt;
        if (timer < MIN_INTERVAL_SEC) return;
        int px = MathUtil.floor(pos.x);
        int py = MathUtil.floor(pos.y);
        int pz = MathUtil.floor(pos.z);

        int originX = px - HALF_SIZE;
        int originZ = pz - HALF_SIZE;

        if (lastOriginX != Integer.MIN_VALUE && timer < PERIODIC_REFRESH_SEC) {
            double dx = originX - lastOriginX;
            double dz = originZ - lastOriginZ;
            if (dx * dx + dz * dz < RECOMPUTE_MOVE_DIST_SQ) {
                return;
            }
        }
        timer = 0.0f;

        SectionReader reader = new SectionReader(store.getExternalData().getWorld().getChunkStore());
        int seaY = detectSeaLevelNear(reader, px, py, pz);
        if (seaY == Integer.MIN_VALUE) {
            if (lastSeaLevelY == Integer.MIN_VALUE) return;
            seaY = lastSeaLevelY;
        } else {
            lastSeaLevelY = seaY;
            // Publish exact ocean rest surface Y (Hytale full water block top face is ~seaY + 0.875)
            // to WaveField -> ws2_live_state.txt so client GPU underwater detection matches exactly!
            waveField.setSeaLevelSurfaceY(seaY + 0.875);
        }

        // 1. Classify each (x, z) cell as open water or solid land AND sample per-block Environment WaterTint
        var envMap = Environment.getAssetMap();
        int cachedEnvId = Integer.MIN_VALUE;
        float cachedR = 25.0f, cachedG = 131.0f, cachedB = 217.0f; // Default Zone 1 #1983d9

        for (int gz = 0; gz < GRID_SIZE; gz++) {
            int wz = originZ + gz;
            int rowOff = gz * GRID_SIZE;
            for (int gx = 0; gx < GRID_SIZE; gx++) {
                int wx = originX + gx;
                int idx = rowOff + gx;
                if (!reader.hasStorageInMemory(wx, seaY, wz)) {
                    // Assume open water beyond loaded radius so distant horizon swells don't artificially flatten
                    distGrid[idx] = MAX_SHORE_DIST_BLOCKS;
                    tintR[idx] = 25.0f;
                    tintG[idx] = 131.0f;
                    tintB[idx] = 217.0f;
                } else {
                    if (isWaterAt(reader, wx, seaY, wz) && !isWaterAt(reader, wx, seaY + 1, wz)) {
                        distGrid[idx] = MAX_SHORE_DIST_BLOCKS;
                    } else if (isWaterAt(reader, wx, seaY - 1, wz) && !isWaterAt(reader, wx, seaY, wz) && isAirFluidAt(reader, wx, seaY, wz)) {
                        // Slight 1-block lower water surface still counts as water
                        distGrid[idx] = MAX_SHORE_DIST_BLOCKS;
                    } else {
                        distGrid[idx] = 0.0f;
                    }

                    int envId = reader.getEnvironment(wx, seaY, wz);
                    if (envId != cachedEnvId) {
                        cachedEnvId = envId;
                        Environment env = envMap.getAsset(envId);
                        Color wt = (env != null) ? env.getWaterTint() : null;
                        if (wt != null) {
                            cachedR = wt.red & 0xFF;
                            cachedG = wt.green & 0xFF;
                            cachedB = wt.blue & 0xFF;
                        } else {
                            cachedR = 25.0f;
                            cachedG = 131.0f;
                            cachedB = 217.0f;
                        }
                    }
                    tintR[idx] = cachedR;
                    tintG[idx] = cachedG;
                    tintB[idx] = cachedB;
                }
            }
        }

        // 2. Fast 2-pass Chamfer Distance Transform (orthogonal = 1.0, diagonal = 1.4142)
        runChamferDistanceTransform(distGrid, GRID_SIZE);

        // 2b. Fast 2-iteration separable box blur (radius 8 + radius 6 -> smooth ~16-block Gaussian biome gradient!)
        separableBoxBlur(tintR, blurTmp, GRID_SIZE, 8);
        separableBoxBlur(tintR, blurTmp, GRID_SIZE, 6);
        separableBoxBlur(tintG, blurTmp, GRID_SIZE, 8);
        separableBoxBlur(tintG, blurTmp, GRID_SIZE, 6);
        separableBoxBlur(tintB, blurTmp, GRID_SIZE, 8);
        separableBoxBlur(tintB, blurTmp, GRID_SIZE, 6);

        // 3. Pack 12-byte little-endian header (originX, originZ, GRID_SIZE) + 512x512 RGBA8 map
        //    R = shore SDF [0..255], G/B/A = smoothly 16-block blended Biome WaterTint RGB [0..255]
        ByteBuffer hdr = ByteBuffer.wrap(encodedBytes, 0, 12).order(ByteOrder.LITTLE_ENDIAN);
        hdr.putInt(originX);
        hdr.putInt(originZ);
        hdr.putInt(GRID_SIZE);

        float invMax = 255.0f / MAX_SHORE_DIST_BLOCKS;
        for (int i = 0; i < GRID_SIZE * GRID_SIZE; i++) {
            int o = 12 + i * 4;
            encodedBytes[o]     = (byte) Math.clamp(Math.round(distGrid[i] * invMax), 0, 255);
            encodedBytes[o + 1] = (byte) Math.clamp(Math.round(tintR[i]), 0, 255);
            encodedBytes[o + 2] = (byte) Math.clamp(Math.round(tintG[i]), 0, 255);
            encodedBytes[o + 3] = (byte) Math.clamp(Math.round(tintB[i]), 0, 255);
        }

        // Publish lock-free snapshot for physics buoyancy systems
        this.latestSnapshot = new SdfSnapshot(originX, originZ, distGrid.clone());

        writeAtomicSdfFile(encodedBytes);
        lastOriginX = originX;
        lastOriginZ = originZ;
    }

    /** O(1)-per-pixel separable sliding-window box blur (in-place on grid using scratch tmp). */
    public static void separableBoxBlur(float[] grid, float[] tmp, int size, int radius) {
        float invWin = 1.0f / (2 * radius + 1);
        // Horizontal pass: grid -> tmp
        for (int z = 0; z < size; z++) {
            int row = z * size;
            float sum = grid[row] * (radius + 1);
            for (int k = 1; k <= radius; k++) {
                sum += grid[row + Math.min(k, size - 1)];
            }
            for (int x = 0; x < size; x++) {
                tmp[row + x] = sum * invWin;
                int addIdx = Math.min(x + radius + 1, size - 1);
                int remIdx = Math.max(x - radius, 0);
                sum += grid[row + addIdx] - grid[row + remIdx];
            }
        }
        // Vertical pass: tmp -> grid
        for (int x = 0; x < size; x++) {
            float sum = tmp[x] * (radius + 1);
            for (int k = 1; k <= radius; k++) {
                sum += tmp[Math.min(k, size - 1) * size + x];
            }
            for (int z = 0; z < size; z++) {
                grid[z * size + x] = sum * invWin;
                int addIdx = Math.min(z + radius + 1, size - 1);
                int remIdx = Math.max(z - radius, 0);
                sum += tmp[addIdx * size + x] - tmp[remIdx * size + x];
            }
        }
    }

    public static void runChamferDistanceTransform(float[] grid, int size) {
        final float DIAG = 1.41421356f;
        // Forward pass (top-left -> bottom-right)
        for (int z = 0; z < size; z++) {
            int row = z * size;
            int prevRow = (z - 1) * size;
            for (int x = 0; x < size; x++) {
                float d = grid[row + x];
                if (d <= 0.0f) continue;
                if (x > 0) d = Math.min(d, grid[row + x - 1] + 1.0f);
                if (z > 0) {
                    d = Math.min(d, grid[prevRow + x] + 1.0f);
                    if (x > 0) d = Math.min(d, grid[prevRow + x - 1] + DIAG);
                    if (x + 1 < size) d = Math.min(d, grid[prevRow + x + 1] + DIAG);
                }
                grid[row + x] = d;
            }
        }
        // Backward pass (bottom-right -> top-left)
        for (int z = size - 1; z >= 0; z--) {
            int row = z * size;
            int nextRow = (z + 1) * size;
            for (int x = size - 1; x >= 0; x--) {
                float d = grid[row + x];
                if (d <= 0.0f) continue;
                if (x + 1 < size) d = Math.min(d, grid[row + x + 1] + 1.0f);
                if (z + 1 < size) {
                    d = Math.min(d, grid[nextRow + x] + 1.0f);
                    if (x + 1 < size) d = Math.min(d, grid[nextRow + x + 1] + DIAG);
                    if (x > 0) d = Math.min(d, grid[nextRow + x - 1] + DIAG);
                }
                grid[row + x] = d;
            }
        }
    }

    private static int detectSeaLevelNear(SectionReader reader, int px, int py, int pz) {
        // Sample a small spiral around player to find the dominant open water top Y
        for (int r = 0; r <= 24; r += 4) {
            int[][] offsets = (r == 0)
                ? new int[][]{{0, 0}}
                : new int[][]{{r, 0}, {-r, 0}, {0, r}, {0, -r}, {r, r}, {-r, -r}};
            for (int[] off : offsets) {
                int wx = px + off[0];
                int wz = pz + off[1];
                for (int dy = 4; dy >= -18; dy--) {
                    int cy = py + dy;
                    if (!reader.hasStorageInMemory(wx, cy, wz)) continue;
                    if (isWaterAt(reader, wx, cy, wz) && !isWaterAt(reader, wx, cy + 1, wz)) {
                        return cy;
                    }
                }
            }
        }
        return Integer.MIN_VALUE;
    }

    private static boolean isAirFluidAt(SectionReader reader, int x, int y, int z) {
        return reader.hasStorageInMemory(x, y, z) && reader.getFluidId(x, y, z) == Fluid.EMPTY_ID;
    }

    private static boolean isWaterAt(SectionReader reader, int x, int y, int z) {
        if (!reader.hasStorageInMemory(x, y, z)) return false;
        int fid = reader.getFluidId(x, y, z);
        if (fid == Fluid.EMPTY_ID) return false;
        Fluid f = Fluid.getAssetMap().getAsset(fid);
        return f != null && f.getFluidFXIndex() != FluidFX.EMPTY_ID;
    }

    private static void writeAtomicSdfFile(byte[] data) {
        try {
            String appData = System.getenv("APPDATA");
            if (appData == null || appData.isBlank()) return;
            Path dir = Path.of(appData, "Hytale");
            if (!Files.exists(dir)) return;
            Path tmp = dir.resolve("ws2_shore_sdf.tmp");
            Path dst = dir.resolve("ws2_shore_sdf.bin");
            Files.write(tmp, data);
            Files.move(tmp, dst, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Throwable ignored) {
            // Fallback non-atomic move if filesystem rejects ATOMIC_MOVE
            try {
                String appData = System.getenv("APPDATA");
                if (appData != null && !appData.isBlank()) {
                    Path dir = Path.of(appData, "Hytale");
                    Files.move(dir.resolve("ws2_shore_sdf.tmp"), dir.resolve("ws2_shore_sdf.bin"), StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (Throwable ignored2) {}
        }
    }
}
