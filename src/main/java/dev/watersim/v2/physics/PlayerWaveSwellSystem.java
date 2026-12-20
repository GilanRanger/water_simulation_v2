package dev.watersim.v2.physics;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.util.MathUtil;
import com.hypixel.hytale.protocol.ChangeVelocityType;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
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
 * True visual-wave-surface buoyancy for swimming players.
 *
 * Uses the exact Unix-clock-synced WaveField + 64-block ShorelineSdfSystem to compute
 * the exact 3D visual wave surface Y at the player's position, and applies smooth
 * spring-damper buoyancy + air-gravity compensation so players ride ON the 3D wave
 * crests instead of sinking down to the underlying water blocks.
 */
public final class PlayerWaveSwellSystem extends EntityTickingSystem<EntityStore> {

    // Player floats with feet ~1.12m below the visual wave surface (water at chest/shoulders, eyes clear!)
    private static final double SWIM_DRAFT_METERS = 1.12;
    private static final double BUOYANCY_GAIN = 5.8;
    private static final double WAVE_VEL_COUPLING = 0.85;
    private static final double ORBITAL_SURGE_GAIN = 0.22;
    // Compensates one 30Hz tick of Hytale's air gravity (~30 m/s^2) when lifted above base water blocks
    private static final double AIR_GRAVITY_LEAD = 0.95;

    private final WaveField waveField;
    private final ShorelineSdfSystem shorelineSdf;
    private final ComponentType<EntityStore, TransformComponent> transformType;
    private final ComponentType<EntityStore, Velocity> velocityType;
    private final ComponentType<EntityStore, MovementStatesComponent> movementStatesType;
    private final ComponentType<EntityStore, HeadRotation> headRotationType;
    private final Query<EntityStore> query;

    public PlayerWaveSwellSystem(
        @Nonnull WaveField waveField,
        @Nonnull ShorelineSdfSystem shorelineSdf,
        @Nonnull ComponentType<EntityStore, Player> playerType,
        @Nonnull ComponentType<EntityStore, TransformComponent> transformType,
        @Nonnull ComponentType<EntityStore, Velocity> velocityType,
        @Nonnull ComponentType<EntityStore, MovementStatesComponent> movementStatesType,
        @Nonnull ComponentType<EntityStore, HeadRotation> headRotationType
    ) {
        this.waveField = waveField;
        this.shorelineSdf = shorelineSdf;
        this.transformType = transformType;
        this.velocityType = velocityType;
        this.movementStatesType = movementStatesType;
        this.headRotationType = headRotationType;
        this.query = Query.and(playerType, transformType, velocityType, movementStatesType, headRotationType);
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

        TransformComponent transform = archetypeChunk.getComponent(index, transformType);
        Velocity velocity = archetypeChunk.getComponent(index, velocityType);
        MovementStatesComponent moveComp = archetypeChunk.getComponent(index, movementStatesType);
        HeadRotation headRot = archetypeChunk.getComponent(index, headRotationType);
        if (transform == null || velocity == null) {
            return;
        }

        MovementStates states = (moveComp != null) ? moveComp.getMovementStates() : null;
        // Never interfere with creative flight, gliding, climbing, or mounted players
        if (states != null && (states.flying || states.gliding || states.climbing || states.mounting || states.passenger)) {
            return;
        }

        Vector3d pos = transform.getPosition();
        SectionReader reader = new SectionReader(store.getExternalData().getWorld().getChunkStore());
        FluidSurfaceProbe.SurfaceInfo surface = FluidSurfaceProbe.findSurface(
            reader, MathUtil.floor(pos.x), MathUtil.floor(pos.y), MathUtil.floor(pos.z)
        );
        if (!surface.found() || surface.openWaterFactor() < 0.25) {
            return;
        }

        double shoreNorm = shorelineSdf.sampleShoreNorm(pos.x, pos.z);
        double simTime = waveField.getSimulationTimeSeconds();
        WaveSample sample = waveField.sampleAtWorld(pos.x, pos.z, simTime, shoreNorm);
        double visualSurfaceY = surface.baseSurfaceY() + sample.heightOffset();

        // Only engage when player is within the visual wave column (not high in the sky, not deep on the seabed)
        double feetSubmergence = visualSurfaceY - pos.y;
        if (feetSubmergence < 0.05 || pos.y < surface.baseSurfaceY() - 2.6) {
            return;
        }

        // If player is standing on solid ground at the beach (shallow wading), don't float them off the sand
        if (states != null && states.onGround && sample.heightOffset() < 0.35) {
            return;
        }

        Vector3d clientVel = velocity.getClientVelocity();
        boolean isCrouching = (states != null && (states.crouching || states.forcedCrouching));
        boolean isJumping = (states != null && (states.jumping || states.swimJumping));
        boolean inFluidBlocks = (states != null && (states.inFluid || states.swimming));
        double lookY = (headRot != null) ? headRot.getDirection().y : 0.0;
        boolean isMoving = (states != null && (!states.horizontalIdle || states.swimming || states.walking || states.running));

        // Detect diving in ALL ways a Hytale player swims down:
        // 1) Pressing Crouch/Dive, 2) Looking down (>18 deg) while swimming/moving, 3) Actively swimming downward in water
        boolean isDiving = isCrouching
            || (lookY < -0.30 && isMoving)
            || (inFluidBlocks && clientVel.y < -0.75);

        // Preserve player's WASD horizontal steering + add gentle orbital swell drift
        double surgeX = sample.velocityX() * ORBITAL_SURGE_GAIN * dt;
        double surgeZ = sample.velocityZ() * ORBITAL_SURGE_GAIN * dt;
        double nextVx = clientVel.x + surgeX;
        double nextVz = clientVel.z + surgeZ;

        // If diving, let the player plunge cleanly down through the wave crest & swim freely underwater!
        if (isDiving) {
            if (!inFluidBlocks && pos.y > surface.baseSurfaceY() - 0.15) {
                double diveVy = Math.clamp(Math.min(clientVel.y, -2.6), -4.5, -1.6);
                velocity.addInstruction(new Vector3d(nextVx, diveVy, nextVz), null, ChangeVelocityType.Set);
            }
            return;
        }

        // If already submerged deeper than ~0.85m below the base water blocks, don't magnetize back up
        // unless the player is actively swimming upward (looking up or jumping)!
        if (inFluidBlocks && pos.y < surface.baseSurfaceY() - 0.85 && !isJumping && lookY < 0.25) {
            return;
        }

        // Target floating feet height right on the 3D visual wave surface
        double targetFeetY = visualSurfaceY - SWIM_DRAFT_METERS;
        double errorY = targetFeetY - pos.y;

        // If player presses jump near the wave surface, allow a clean leap out of the wave!
        if (isJumping && errorY < 0.45) {
            double jumpVy = Math.max(clientVel.y, 7.2);
            velocity.addInstruction(new Vector3d(nextVx, jumpVy, nextVz), null, ChangeVelocityType.Set);
            return;
        }

        double desiredVy = Math.clamp(errorY * BUOYANCY_GAIN + sample.velocityY() * WAVE_VEL_COUPLING, -5.5, 9.5);

        if (!inFluidBlocks || pos.y >= surface.baseSurfaceY() - 0.15) {
            // Player is lifted ABOVE the base water blocks (client thinks they are in air -> applies gravity!).
            // Counter air gravity smoothly so the player rides seamlessly on the 3D visual wave surface!
            double compensatedVy = Math.clamp(desiredVy + AIR_GRAVITY_LEAD, -4.5, 10.5);
            velocity.addInstruction(new Vector3d(nextVx, compensatedVy, nextVz), null, ChangeVelocityType.Set);
        } else if (errorY > 0.06) {
            // Player is inside the water blocks while a wave crest is rising above them -> lift up to the crest!
            double liftVy = Math.max(clientVel.y, desiredVy);
            velocity.addInstruction(new Vector3d(nextVx, liftVy, nextVz), null, ChangeVelocityType.Set);
        } else if (Math.abs(surgeX) + Math.abs(surgeZ) > 0.004) {
            // Inside water blocks and already at surface height -> apply subtle orbital surge only
            velocity.addInstruction(new Vector3d(surgeX, 0.0, surgeZ), null, ChangeVelocityType.Add);
        }
    }
}
