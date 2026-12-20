package dev.watersim.v2.physics;

import com.hypixel.hytale.server.core.asset.type.fluid.Fluid;
import com.hypixel.hytale.server.core.asset.type.fluidfx.config.FluidFX;
import com.hypixel.hytale.server.core.universe.world.accessor.SectionReader;

import javax.annotation.Nonnull;

/**
 * Lightweight fluid column probe for finding the base ocean surface Y
 * and estimating shoreline proximity (waves naturally calm near solid shores).
 */
public final class FluidSurfaceProbe {

    private static final int MAX_VERTICAL_SCAN = 7;

    private FluidSurfaceProbe() {}

    public record SurfaceInfo(boolean found, double baseSurfaceY, double openWaterFactor) {
        public static final SurfaceInfo NONE = new SurfaceInfo(false, Double.NaN, 0.0);
    }

    /**
     * Searches vertically near (blockX, blockY, blockZ) for an open-top water column.
     */
    @Nonnull
    public static SurfaceInfo findSurface(@Nonnull SectionReader reader, int blockX, int blockY, int blockZ) {
        if (!reader.hasStorageInMemory(blockX, blockY, blockZ)) {
            return SurfaceInfo.NONE;
        }

        int probeY = blockY;
        if (!isWater(reader, blockX, probeY, blockZ)) {
            // Scan downward up to MAX_VERTICAL_SCAN blocks (e.g. cresting above base water level)
            boolean hit = false;
            for (int dy = 1; dy <= MAX_VERTICAL_SCAN; dy++) {
                int cy = blockY - dy;
                if (reader.hasStorageInMemory(blockX, cy, blockZ) && isWater(reader, blockX, cy, blockZ)) {
                    probeY = cy;
                    hit = true;
                    break;
                }
            }
            if (!hit) {
                return SurfaceInfo.NONE;
            }
        }

        // Climb to the top of the fluid column
        int topY = probeY;
        int climbed = 0;
        while (climbed < MAX_VERTICAL_SCAN
                && reader.hasStorageInMemory(blockX, topY + 1, blockZ)
                && isWater(reader, blockX, topY + 1, blockZ)) {
            topY++;
            climbed++;
        }

        double fillHeight = getFillHeight(reader, blockX, topY, blockZ);
        double baseSurfaceY = topY + fillHeight;

        // Estimate open-water factor from 4 cardinal neighbors at +/- 2 blocks (damps waves near shorelines)
        int waterNeighbors = 0;
        if (isWaterSafe(reader, blockX + 2, topY, blockZ)) waterNeighbors++;
        if (isWaterSafe(reader, blockX - 2, topY, blockZ)) waterNeighbors++;
        if (isWaterSafe(reader, blockX, topY, blockZ + 2)) waterNeighbors++;
        if (isWaterSafe(reader, blockX, topY, blockZ - 2)) waterNeighbors++;

        // Smooth ramp: 0 neighbors -> 0.15 (tiny puddle ripples), 4 neighbors -> 1.0 (full open swells)
        double openWaterFactor = 0.15 + 0.85 * (waterNeighbors / 4.0);
        return new SurfaceInfo(true, baseSurfaceY, openWaterFactor);
    }

    private static boolean isWaterSafe(@Nonnull SectionReader reader, int x, int y, int z) {
        return reader.hasStorageInMemory(x, y, z) && isWater(reader, x, y, z);
    }

    public static boolean isWater(@Nonnull SectionReader reader, int x, int y, int z) {
        int fluidId = reader.getFluidId(x, y, z);
        if (fluidId == Fluid.EMPTY_ID) {
            return false;
        }
        Fluid fluid = Fluid.getAssetMap().getAsset(fluidId);
        return fluid != null && fluid.getFluidFXIndex() != FluidFX.EMPTY_ID;
    }

    private static double getFillHeight(@Nonnull SectionReader reader, int x, int y, int z) {
        int fluidId = reader.getFluidId(x, y, z);
        Fluid fluid = Fluid.getAssetMap().getAsset(fluidId);
        if (fluid == null || fluid.getMaxFluidLevel() <= 0) {
            return 1.0;
        }
        return Math.clamp(reader.getFluidLevel(x, y, z) / (double) fluid.getMaxFluidLevel(), 0.0, 1.0);
    }
}
