package dev.watersim.v2.visual;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.math.util.MathUtil;
import com.hypixel.hytale.server.core.asset.type.fluid.Fluid;
import com.hypixel.hytale.server.core.asset.type.fluidfx.config.FluidFX;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.watersim.v2.state.PlayerWaterModeRegistry;
import dev.watersim.v2.state.VisualMode;
import dev.watersim.v2.wave.SeaState;
import dev.watersim.v2.wave.WaveField;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Mode C (100% Vanilla Client) 3D Wave Surface Driver.
 *
 * Drives real 15-sublevel FluidSection waves ("Water_Wave", 1/15 = 6.7cm vertical steps)
 * in a tight, delta-budgeted radius around VANILLA_C players so they see actual 3D rolling
 * Hytale water (with full SSR, refraction, caustics, and per-block collision) without
 * overloading chunk remeshing or bandwidth.
 *
 * Automatically restores columns back to their exact original calm fluid when players move away,
 * switch to Mode D (/water mode shader), or set /water preset off.
 */
public final class FluidWaveSurfaceSystem extends EntityTickingSystem<EntityStore> {

    private static final String WAVE_FLUID_ID_NAME = "Water_Wave";
    private static final int WAVE_RADIUS = 18;           // 37x37 circular patch (~1,017 columns, 1-4 chunk sections)
    private static final int RESTORE_RADIUS_SQ = 24 * 24;
    private static final float UPDATE_INTERVAL_SEC = 0.14f; // ~7 Hz smooth rolling wave cadence
    private static final int MAX_WAVE_VERTICAL_DELTA = 3;

    private final WaveField waveField;
    private final PlayerWaterModeRegistry modeRegistry;
    private final ComponentType<EntityStore, TransformComponent> transformType;
    private final ComponentType<EntityStore, PlayerRef> playerRefType;
    private final Query<EntityStore> query;

    // Tracks mutated water columns keyed by packed (x, z) so we always know exact calm restY and can restore cleanly
    private final Long2ObjectOpenHashMap<ColumnState> activeColumns = new Long2ObjectOpenHashMap<>();
    private final List<Vector3d> vanillaPlayerPositions = new ArrayList<>();

    private float accumulator = 0.0f;
    private int cachedWaveFluidId = Integer.MIN_VALUE;
    private int cachedWaveMaxLevel = 15;

    public FluidWaveSurfaceSystem(
        @Nonnull WaveField waveField,
        @Nonnull PlayerWaterModeRegistry modeRegistry,
        @Nonnull ComponentType<EntityStore, Player> playerType,
        @Nonnull ComponentType<EntityStore, TransformComponent> transformType,
        @Nonnull ComponentType<EntityStore, PlayerRef> playerRefType
    ) {
        this.waveField = waveField;
        this.modeRegistry = modeRegistry;
        this.transformType = transformType;
        this.playerRefType = playerRefType;
        this.query = Query.and(playerType, transformType, playerRefType);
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
        if (dt <= 0.0f) return;

        // Collect all VANILLA_C players on index == 0 pulse, then apply wave surface updates once per pulse
        if (index == 0) {
            accumulator += dt;
            if (accumulator < UPDATE_INTERVAL_SEC) {
                return;
            }
            accumulator -= UPDATE_INTERVAL_SEC;
            vanillaPlayerPositions.clear();
        } else {
            // Only index 0 drives the pulse for the world's current chunk
            return;
        }

        // Gather all players in this archetype chunk who are in VANILLA_C mode
        int count = archetypeChunk.size();
        for (int i = 0; i < count; i++) {
            PlayerRef pRef = archetypeChunk.getComponent(i, playerRefType);
            TransformComponent tc = archetypeChunk.getComponent(i, transformType);
            if (pRef == null || tc == null) continue;
            if (modeRegistry.getMode(pRef.getUuid()) == VisualMode.VANILLA_C) {
                vanillaPlayerPositions.add(new Vector3d(tc.getPosition()));
            }
        }

        World world = store.getExternalData().getWorld();
        ChunkStore chunkStore = world.getChunkStore();
        Store<ChunkStore> csStore = chunkStore.getStore();

        // If sea state is OFF or no vanilla players present, restore all mutated columns back to calm water
        if (waveField.getSeaState() == SeaState.OFF || vanillaPlayerPositions.isEmpty()) {
            if (!activeColumns.isEmpty()) {
                restoreAllColumns(chunkStore, csStore);
            }
            return;
        }

        resolveWaveFluidAsset();
        if (cachedWaveFluidId == Fluid.EMPTY_ID) {
            return;
        }

        // 1. Restore columns that are now far away from all VANILLA_C players
        if (!activeColumns.isEmpty()) {
            LongIterator it = activeColumns.keySet().iterator();
            while (it.hasNext()) {
                long key = it.nextLong();
                int cx = unpackX(key);
                int cz = unpackZ(key);
                if (!isNearAnyPlayer(cx, cz, RESTORE_RADIUS_SQ)) {
                    ColumnState col = activeColumns.get(key);
                    restoreColumn(chunkStore, csStore, cx, cz, col);
                    it.remove();
                }
            }
        }

        // 2. Update local wave columns around each VANILLA_C player
        double simTime = waveField.getSimulationTimeSeconds();
        int radiusSq = WAVE_RADIUS * WAVE_RADIUS;

        // Per-tick cache of section references to avoid repeated ChunkStore lookups
        Long2ObjectOpenHashMap<SectionPair> sectionCache = new Long2ObjectOpenHashMap<>();

        for (Vector3d pPos : vanillaPlayerPositions) {
            int centerX = MathUtil.floor(pPos.x);
            int centerY = MathUtil.floor(pPos.y);
            int centerZ = MathUtil.floor(pPos.z);

            for (int dz = -WAVE_RADIUS; dz <= WAVE_RADIUS; dz++) {
                int wz = centerZ + dz;
                int dzSq = dz * dz;
                for (int dx = -WAVE_RADIUS; dx <= WAVE_RADIUS; dx++) {
                    if (dx * dx + dzSq > radiusSq) continue;
                    int wx = centerX + dx;
                    long colKey = packXZ(wx, wz);

                    ColumnState col = activeColumns.get(colKey);
                    if (col == null) {
                        col = discoverWaterColumn(chunkStore, csStore, sectionCache, wx, centerY, wz);
                        if (col == null) continue;
                        activeColumns.put(colKey, col);
                    }

                    // Shoreline damping: smoothly taper wave amplitude to 0 at edges of radius & near shores
                    double distRatio = Math.sqrt(dx * dx + dzSq) / WAVE_RADIUS;
                    double edgeFade = 1.0 - Math.clamp((distRatio - 0.65) / 0.35, 0.0, 1.0);
                    double waveOffset = waveField.sampleHeightOnly(wx + 0.5, wz + 0.5, simTime)
                        * col.openWaterFactor * edgeFade;

                    // Target surface height in world blocks (restSurface = restY + restLevel/restMax)
                    double restSurfaceY = col.restY + col.restFillRatio;
                    double targetSurfaceY = restSurfaceY + waveOffset;

                    // Clamp vertical excursion so we never dig into the seabed or climb wildly
                    double minAllowed = col.restY - 1.0 + (1.0 / cachedWaveMaxLevel);
                    double maxAllowed = col.restY + MAX_WAVE_VERTICAL_DELTA;
                    targetSurfaceY = Math.clamp(targetSurfaceY, minAllowed, maxAllowed);

                    // Quantize targetSurfaceY into (topBlockY, level 1..15)
                    int targetTopY = MathUtil.floor(targetSurfaceY - 1e-4);
                    double frac = targetSurfaceY - targetTopY;
                    byte targetLevel = (byte) Math.clamp(Math.round(frac * cachedWaveMaxLevel), 1, cachedWaveMaxLevel);

                    // Delta check: skip all ChunkStore writes if quantized level hasn't changed!
                    if (col.appliedTopY == targetTopY && col.appliedLevel == targetLevel) {
                        continue;
                    }

                    applyColumnHeight(chunkStore, csStore, sectionCache, wx, wz, col, targetTopY, targetLevel);
                }
            }
        }
    }

    @Nullable
    private ColumnState discoverWaterColumn(
        ChunkStore chunkStore,
        Store<ChunkStore> csStore,
        Long2ObjectOpenHashMap<SectionPair> cache,
        int wx,
        int refY,
        int wz
    ) {
        // Scan around player Y for an open-top water block
        int foundY = Integer.MIN_VALUE;
        for (int dy = 2; dy >= -10; dy--) {
            int cy = refY + dy;
            SectionPair sp = getSection(chunkStore, csStore, cache, wx, cy, wz);
            if (sp == null) continue;
            int fid = sp.fluid.getFluidId(wx, cy, wz);
            if (isWaterFluid(fid)) {
                // Must have air (no solid block, no fluid) directly above to be the ocean surface
                SectionPair above = getSection(chunkStore, csStore, cache, wx, cy + 1, wz);
                if (above != null && above.fluid.getFluidId(wx, cy + 1, wz) == Fluid.EMPTY_ID
                        && above.block.get(wx, cy + 1, wz) == 0) {
                    foundY = cy;
                    break;
                }
            }
        }
        if (foundY == Integer.MIN_VALUE) {
            return null;
        }

        // Require at least 1 block of water depth below so we don't excavate 1-block shallow puddles
        SectionPair below = getSection(chunkStore, csStore, cache, wx, foundY - 1, wz);
        if (below == null || !isWaterFluid(below.fluid.getFluidId(wx, foundY - 1, wz))) {
            return null;
        }

        // Shoreline proximity check (2 blocks in 4 cardinal directions)
        int waterNeighbors = 0;
        if (hasWaterAt(chunkStore, csStore, cache, wx + 2, foundY, wz)) waterNeighbors++;
        if (hasWaterAt(chunkStore, csStore, cache, wx - 2, foundY, wz)) waterNeighbors++;
        if (hasWaterAt(chunkStore, csStore, cache, wx, foundY, wz + 2)) waterNeighbors++;
        if (hasWaterAt(chunkStore, csStore, cache, wx, foundY, wz - 2)) waterNeighbors++;
        if (waterNeighbors < 2) {
            // Too close to shore/dock — keep shoreline blocks untouched!
            return null;
        }

        SectionPair topSp = getSection(chunkStore, csStore, cache, wx, foundY, wz);
        if (topSp == null) return null;
        int origId = topSp.fluid.getFluidId(wx, foundY, wz);
        byte origLevel = topSp.fluid.getFluidLevel(wx, foundY, wz);
        Fluid f = Fluid.getAssetMap().getAsset(origId);
        double fillRatio = (f != null && f.getMaxFluidLevel() > 0)
            ? Math.clamp(origLevel / (double) f.getMaxFluidLevel(), 0.0, 1.0)
            : 1.0;

        double openFactor = (waterNeighbors == 4) ? 1.0 : (waterNeighbors == 3 ? 0.65 : 0.35);
        return new ColumnState(foundY, origId, origLevel, fillRatio, openFactor);
    }

    private void applyColumnHeight(
        ChunkStore chunkStore,
        Store<ChunkStore> csStore,
        Long2ObjectOpenHashMap<SectionPair> cache,
        int wx,
        int wz,
        ColumnState col,
        int targetTopY,
        byte targetLevel
    ) {
        int prevTop = (col.appliedTopY == Integer.MIN_VALUE) ? col.restY : col.appliedTopY;
        int minY = Math.min(col.restY - 1, Math.min(prevTop, targetTopY));
        int maxY = Math.max(prevTop, targetTopY);

        // Fill from minY up to targetTopY, clear above targetTopY up to maxY
        int actualTopY = targetTopY;
        byte actualLevel = targetLevel;

        for (int y = minY; y <= maxY; y++) {
            SectionPair sp = getSection(chunkStore, csStore, cache, wx, y, wz);
            if (sp == null) continue;

            // Never overwrite solid blocks!
            if (sp.block.get(wx, y, wz) != 0) {
                if (y <= targetTopY) {
                    actualTopY = y - 1;
                    actualLevel = (byte) cachedWaveMaxLevel;
                }
                continue;
            }

            if (y < targetTopY) {
                sp.fluid.setFluid(wx, y, wz, cachedWaveFluidId, (byte) cachedWaveMaxLevel);
            } else if (y == targetTopY) {
                sp.fluid.setFluid(wx, y, wz, cachedWaveFluidId, targetLevel);
            } else {
                // Clear old wave crest above new surface
                if (sp.fluid.getFluidId(wx, y, wz) == cachedWaveFluidId) {
                    sp.fluid.setFluid(wx, y, wz, Fluid.EMPTY_ID, (byte) 0);
                }
            }
        }

        col.appliedTopY = actualTopY;
        col.appliedLevel = actualLevel;
    }

    private void restoreAllColumns(ChunkStore chunkStore, Store<ChunkStore> csStore) {
        for (var entry : activeColumns.long2ObjectEntrySet()) {
            long key = entry.getLongKey();
            restoreColumn(chunkStore, csStore, unpackX(key), unpackZ(key), entry.getValue());
        }
        activeColumns.clear();
    }

    private void restoreColumn(ChunkStore chunkStore, Store<ChunkStore> csStore, int wx, int wz, ColumnState col) {
        int top = Math.max(col.restY, col.appliedTopY);
        for (int y = col.restY - 1; y <= top; y++) {
            Ref<ChunkStore> secRef = chunkStore.getChunkSectionReferenceAtBlock(wx, y, wz);
            if (secRef == null || !secRef.isValid()) continue;
            FluidSection fs = csStore.getComponent(secRef, FluidSection.getComponentType());
            if (fs == null) continue;

            if (y <= col.restY) {
                fs.setFluid(wx, y, wz, col.origFluidId, col.origLevel);
            } else if (fs.getFluidId(wx, y, wz) == cachedWaveFluidId) {
                fs.setFluid(wx, y, wz, Fluid.EMPTY_ID, (byte) 0);
            }
        }
    }

    private boolean hasWaterAt(
        ChunkStore chunkStore,
        Store<ChunkStore> csStore,
        Long2ObjectOpenHashMap<SectionPair> cache,
        int wx,
        int wy,
        int wz
    ) {
        SectionPair sp = getSection(chunkStore, csStore, cache, wx, wy, wz);
        return sp != null && isWaterFluid(sp.fluid.getFluidId(wx, wy, wz));
    }

    @Nullable
    private SectionPair getSection(
        ChunkStore chunkStore,
        Store<ChunkStore> csStore,
        Long2ObjectOpenHashMap<SectionPair> cache,
        int wx,
        int wy,
        int wz
    ) {
        int sx = ChunkUtil.chunkCoordinate(wx);
        int sy = ChunkUtil.chunkCoordinate(wy);
        int sz = ChunkUtil.chunkCoordinate(wz);
        long sKey = packSection(sx, sy, sz);

        SectionPair cached = cache.get(sKey);
        if (cached != null) return cached;

        Ref<ChunkStore> ref = chunkStore.getChunkSectionReferenceAtBlock(wx, wy, wz);
        if (ref == null || !ref.isValid()) return null;
        FluidSection fs = csStore.getComponent(ref, FluidSection.getComponentType());
        BlockSection bs = csStore.getComponent(ref, BlockSection.getComponentType());
        if (fs == null || bs == null) return null;

        SectionPair pair = new SectionPair(fs, bs);
        cache.put(sKey, pair);
        return pair;
    }

    private void resolveWaveFluidAsset() {
        if (cachedWaveFluidId != Integer.MIN_VALUE) return;
        int idx = Fluid.getAssetMap().getIndex(WAVE_FLUID_ID_NAME);
        if (idx != Integer.MIN_VALUE && idx != Fluid.EMPTY_ID) {
            Fluid f = Fluid.getAssetMap().getAsset(idx);
            if (f != null) {
                cachedWaveFluidId = idx;
                cachedWaveMaxLevel = Math.max(1, f.getMaxFluidLevel());
                return;
            }
        }
        // Fallback to vanilla "Water" (8 levels) if Water_Wave asset didn't load
        int waterIdx = Fluid.getAssetMap().getIndex("Water");
        if (waterIdx != Integer.MIN_VALUE && waterIdx != Fluid.EMPTY_ID) {
            Fluid f = Fluid.getAssetMap().getAsset(waterIdx);
            cachedWaveFluidId = waterIdx;
            cachedWaveMaxLevel = (f != null && f.getMaxFluidLevel() > 0) ? f.getMaxFluidLevel() : 8;
        } else {
            cachedWaveFluidId = Fluid.EMPTY_ID;
        }
    }

    private boolean isWaterFluid(int fluidId) {
        if (fluidId == Fluid.EMPTY_ID) return false;
        if (fluidId == cachedWaveFluidId) return true;
        Fluid f = Fluid.getAssetMap().getAsset(fluidId);
        return f != null && f.getFluidFXIndex() != FluidFX.EMPTY_ID;
    }

    private boolean isNearAnyPlayer(int wx, int wz, int maxDistSq) {
        for (Vector3d p : vanillaPlayerPositions) {
            double dx = wx - p.x;
            double dz = wz - p.z;
            if (dx * dx + dz * dz <= maxDistSq) return true;
        }
        return false;
    }

    private static long packXZ(int x, int z) {
        return (((long) x) << 32) | (z & 0xFFFFFFFFL);
    }

    private static int unpackX(long key) {
        return (int) (key >> 32);
    }

    private static int unpackZ(long key) {
        return (int) key;
    }

    private static long packSection(int sx, int sy, int sz) {
        return (((long) (sx & 0x3FFFFF)) << 42) | (((long) (sz & 0x3FFFFF)) << 20) | (sy & 0xFFFFFL);
    }

    private record SectionPair(FluidSection fluid, BlockSection block) {}

    private static final class ColumnState {
        final int restY;
        final int origFluidId;
        final byte origLevel;
        final double restFillRatio;
        final double openWaterFactor;
        int appliedTopY = Integer.MIN_VALUE;
        byte appliedLevel = -1;

        ColumnState(int restY, int origFluidId, byte origLevel, double restFillRatio, double openWaterFactor) {
            this.restY = restY;
            this.origFluidId = origFluidId;
            this.origLevel = origLevel;
            this.restFillRatio = restFillRatio;
            this.openWaterFactor = openWaterFactor;
        }
    }
}
