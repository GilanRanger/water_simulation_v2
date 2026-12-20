package dev.watersim.v2.physics;

import com.hypixel.hytale.builtin.mounts.vehicle.BoatComponent;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.shape.Box;
import com.hypixel.hytale.math.util.MathUtil;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.BoundingBox;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.item.ItemComponent;
import com.hypixel.hytale.server.core.modules.physics.component.PhysicsValues;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.universe.world.accessor.SectionReader;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.watersim.v2.visual.ShorelineSdfSystem;
import dev.watersim.v2.wave.SeaState;
import dev.watersim.v2.wave.WaveField;
import dev.watersim.v2.wave.WaveSample;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Unified 30 TPS wave buoyancy system for ALL non-player, non-item, non-boat entities:
 * creatures, NPCs, wildlife, projectiles, and physics objects.
 *
 * Uses each entity's BoundingBox height & PhysicsValues (mass/drag) to compute realistic
 * waterline draft, air-gravity compensation when lifted on 3D wave crests above water blocks,
 * and orbital wave surge — while skipping flying/gliding creatures.
 */
public final class EntityWaveBuoyancySystem extends EntityTickingSystem<EntityStore> {

    private static final double HYTALE_GRAVITY = 32.0;
    private static final double BUOYANCY_STIFFNESS = 34.0;
    private static final double VERTICAL_DAMPING = 7.0;
    private static final double HORIZONTAL_DRAG = 2.6;
    private static final double ORBITAL_DRIFT_COUPLING = 0.42;

    private final WaveField waveField;
    private final ShorelineSdfSystem shorelineSdf;
    private final ComponentType<EntityStore, TransformComponent> transformType;
    private final ComponentType<EntityStore, Velocity> velocityType;
    private final ComponentType<EntityStore, BoundingBox> boundingBoxType;
    private final ComponentType<EntityStore, PhysicsValues> physicsValuesType;
    private final ComponentType<EntityStore, MovementStatesComponent> movementStatesType;
    private final Query<EntityStore> query;

    public EntityWaveBuoyancySystem(
        @Nonnull WaveField waveField,
        @Nonnull ShorelineSdfSystem shorelineSdf,
        @Nonnull ComponentType<EntityStore, TransformComponent> transformType,
        @Nonnull ComponentType<EntityStore, Velocity> velocityType,
        @Nonnull ComponentType<EntityStore, BoundingBox> boundingBoxType,
        @Nonnull ComponentType<EntityStore, PhysicsValues> physicsValuesType,
        @Nonnull ComponentType<EntityStore, MovementStatesComponent> movementStatesType,
        @Nonnull ComponentType<EntityStore, Player> playerType,
        @Nonnull ComponentType<EntityStore, ItemComponent> itemType,
        @Nullable ComponentType<EntityStore, BoatComponent> boatType
    ) {
        this.waveField = waveField;
        this.shorelineSdf = shorelineSdf;
        this.transformType = transformType;
        this.velocityType = velocityType;
        this.boundingBoxType = boundingBoxType;
        this.physicsValuesType = physicsValuesType;
        this.movementStatesType = movementStatesType;

        if (boatType != null) {
            this.query = Query.and(
                transformType, velocityType, boundingBoxType,
                Query.not(playerType),
                Query.not(itemType),
                Query.not(boatType)
            );
        } else {
            this.query = Query.and(
                transformType, velocityType, boundingBoxType,
                Query.not(playerType),
                Query.not(itemType)
            );
        }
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
        if (waveField.getSeaState() == SeaState.OFF || dt <= 0.0f) {
            return;
        }

        MovementStatesComponent moveComp = archetypeChunk.getComponent(index, movementStatesType);
        if (moveComp != null) {
            MovementStates states = moveComp.getMovementStates();
            // Never pull flying/gliding/mounted creatures into the ocean
            if (states != null && (states.flying || states.gliding || states.mounting || states.passenger)) {
                return;
            }
        }

        TransformComponent transform = archetypeChunk.getComponent(index, transformType);
        Velocity velocity = archetypeChunk.getComponent(index, velocityType);
        BoundingBox boundingBox = archetypeChunk.getComponent(index, boundingBoxType);
        if (transform == null || velocity == null || boundingBox == null) {
            return;
        }

        Vector3d pos = transform.getPosition();
        Box box = boundingBox.getBoundingBox();
        double hullHeight = Math.max(0.25, box.max.y - box.min.y);
        double bottomY = pos.y + box.min.y;

        SectionReader reader = new SectionReader(store.getExternalData().getWorld().getChunkStore());
        FluidSurfaceProbe.SurfaceInfo surface = FluidSurfaceProbe.findSurface(
            reader, MathUtil.floor(pos.x), MathUtil.floor(bottomY), MathUtil.floor(pos.z)
        );
        if (!surface.found()) {
            return;
        }

        double shoreNorm = shorelineSdf.sampleShoreNorm(pos.x, pos.z);
        double simTime = waveField.getSimulationTimeSeconds();
        WaveSample sample = waveField.sampleAtWorld(pos.x, pos.z, simTime, shoreNorm);
        double visualSurfaceY = surface.baseSurfaceY() + sample.heightOffset();

        // Natural waterline draft: entities float with ~55% of their height submerged
        double draft = Math.clamp(hullHeight * 0.55, 0.20, 1.35);
        double targetBottomY = visualSurfaceY - draft;
        double submersion = targetBottomY - bottomY;

        // Above the wave surface (in air) or deep underwater on seabed -> let normal physics run
        if (submersion < -0.45 || bottomY < surface.baseSurfaceY() - 3.0) {
            return;
        }

        PhysicsValues pv = archetypeChunk.getComponent(index, physicsValuesType);
        double massFactor = (pv != null && pv.getMass() > 0.1) ? Math.clamp(1.0 / Math.sqrt(pv.getMass()), 0.45, 1.35) : 1.0;

        // Compute submersion fraction [0..1] for smooth air-gravity compensation on wave crests
        double subFrac = Math.clamp((visualSurfaceY - bottomY) / Math.max(0.35, draft), 0.0, 1.0);
        double gravityComp = (bottomY >= surface.baseSurfaceY() - 0.15) ? (HYTALE_GRAVITY * subFrac) : (HYTALE_GRAVITY * 0.35 * subFrac);

        double springAccel = Math.clamp(submersion * BUOYANCY_STIFFNESS * massFactor, -22.0, 48.0);
        double targetWaveVy = sample.velocityY() * 0.75 * subFrac;
        double dampingAccel = (targetWaveVy - velocity.getY()) * VERTICAL_DAMPING;

        double vy = Math.clamp(velocity.getY() + (gravityComp + springAccel + dampingAccel) * dt, -8.0, 11.0);

        // Gentle orbital wave drift + wave-slope push
        double targetVx = (sample.velocityX() * ORBITAL_DRIFT_COUPLING + sample.normalX() * 1.8) * subFrac;
        double targetVz = (sample.velocityZ() * ORBITAL_DRIFT_COUPLING + sample.normalZ() * 1.8) * subFrac;
        double blend = Math.min(1.0, HORIZONTAL_DRAG * subFrac * dt);
        double vx = velocity.getX() + (targetVx - velocity.getX()) * blend;
        double vz = velocity.getZ() + (targetVz - velocity.getZ()) * blend;

        velocity.set(vx, vy, vz);
    }
}
