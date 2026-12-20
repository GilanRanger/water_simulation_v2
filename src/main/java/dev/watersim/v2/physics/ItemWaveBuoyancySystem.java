package dev.watersim.v2.physics;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.util.MathUtil;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.item.ItemComponent;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.universe.world.accessor.SectionReader;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.watersim.v2.visual.ShorelineSdfSystem;
import dev.watersim.v2.wave.SeaState;
import dev.watersim.v2.wave.WaveField;
import dev.watersim.v2.wave.WaveSample;
import org.joml.Vector3d;

import javax.annotation.Nonnull;

/**
 * 30 TPS ECS system giving dropped items realistic wave buoyancy, water drag,
 * and orbital swell drift (filling Hytale's missing item fluid-density physics).
 */
public final class ItemWaveBuoyancySystem extends EntityTickingSystem<EntityStore> {

    private static final double HYTALE_GRAVITY = 32.0;
    private static final double BUOYANCY_STIFFNESS = 42.0;
    private static final double VERTICAL_DAMPING = 8.0;
    private static final double HORIZONTAL_DRAG = 3.2;
    private static final double ORBITAL_DRIFT_COUPLING = 0.50;
    private static final double ITEM_DRAFT = 0.14;
    private static final double MAX_BUOYANCY_ACCEL = 55.0;

    private final WaveField waveField;
    private final ShorelineSdfSystem shorelineSdf;
    private final ComponentType<EntityStore, TransformComponent> transformType;
    private final ComponentType<EntityStore, Velocity> velocityType;
    private final Query<EntityStore> query;

    public ItemWaveBuoyancySystem(
        @Nonnull WaveField waveField,
        @Nonnull ShorelineSdfSystem shorelineSdf,
        @Nonnull ComponentType<EntityStore, ItemComponent> itemType,
        @Nonnull ComponentType<EntityStore, TransformComponent> transformType,
        @Nonnull ComponentType<EntityStore, Velocity> velocityType
    ) {
        this.waveField = waveField;
        this.shorelineSdf = shorelineSdf;
        this.transformType = transformType;
        this.velocityType = velocityType;
        this.query = Query.and(itemType, transformType, velocityType);
    }

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        return query;
    }

    @Override
    public boolean isParallel(int archetypeChunkSize, int taskCount) {
        return EntityTickingSystem.maybeUseParallel(archetypeChunkSize, taskCount);
    }

    @Override
    public void tick(
        float dt,
        int index,
        @Nonnull ArchetypeChunk<EntityStore> archetypeChunk,
        @Nonnull Store<EntityStore> store,
        @Nonnull CommandBuffer<EntityStore> commandBuffer
    ) {
        if (waveField.getSeaState() == SeaState.OFF || dt <= 0.0f) {
            return;
        }

        TransformComponent transform = archetypeChunk.getComponent(index, transformType);
        Velocity velocity = archetypeChunk.getComponent(index, velocityType);
        if (transform == null || velocity == null) {
            return;
        }

        Vector3d pos = transform.getPosition();
        int bx = MathUtil.floor(pos.x);
        int by = MathUtil.floor(pos.y);
        int bz = MathUtil.floor(pos.z);

        SectionReader reader = new SectionReader(store.getExternalData().getWorld().getChunkStore());
        FluidSurfaceProbe.SurfaceInfo surface = FluidSurfaceProbe.findSurface(reader, bx, by, bz);
        if (!surface.found()) {
            return;
        }

        double simTime = waveField.getSimulationTimeSeconds();
        double shoreNorm = shorelineSdf.sampleShoreNorm(pos.x, pos.z);
        WaveSample sample = waveField.sampleAtWorld(pos.x, pos.z, simTime, shoreNorm);
        double waveSurfaceY = surface.baseSurfaceY() + sample.heightOffset();

        // Submersion depth relative to dynamic 3D visual wave crest/trough
        double submersion = (waveSurfaceY - ITEM_DRAFT) - pos.y;
        if (submersion <= -0.35) {
            // Item is well above the wave surface (in air)
            return;
        }

        // Smooth air-gravity compensation (+32 m/s^2) when lifted on a wave crest above base water blocks!
        double subFrac = Math.clamp((waveSurfaceY - pos.y) / 0.28, 0.0, 1.0);
        double gravityComp = HYTALE_GRAVITY * subFrac;

        // Spring-damper vertical buoyancy + wave vertical velocity tracking
        double clampedSub = Math.clamp(submersion, -0.35, 1.8);
        double springAccel = Math.clamp(clampedSub * BUOYANCY_STIFFNESS, -18.0, MAX_BUOYANCY_ACCEL);
        double dampingAccel = (sample.velocityY() * 0.85 * subFrac - velocity.getY()) * VERTICAL_DAMPING;
        double vy = Math.clamp(velocity.getY() + (gravityComp + springAccel + dampingAccel) * dt, -7.0, 10.5);

        // Horizontal drag toward the wave's orbital surface velocity + slope push
        double targetVx = (sample.velocityX() * ORBITAL_DRIFT_COUPLING + sample.normalX() * 2.2) * subFrac;
        double targetVz = (sample.velocityZ() * ORBITAL_DRIFT_COUPLING + sample.normalZ() * 2.2) * subFrac;
        double blend = Math.min(1.0, HORIZONTAL_DRAG * subFrac * dt);
        double vx = velocity.getX() + (targetVx - velocity.getX()) * blend;
        double vz = velocity.getZ() + (targetVz - velocity.getZ()) * blend;

        velocity.set(vx, vy, vz);
    }
}
