package dev.watersim.v2.physics;

import com.hypixel.hytale.builtin.mounts.MountedByComponent;
import com.hypixel.hytale.builtin.mounts.MountedComponent;
import com.hypixel.hytale.builtin.mounts.interactions.SpawnBoatInteraction;
import com.hypixel.hytale.builtin.mounts.vehicle.BoatComponent;
import com.hypixel.hytale.builtin.mounts.vehicle.BoatConstants;
import com.hypixel.hytale.builtin.mounts.vehicle.BoatSystems;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.dependency.Dependency;
import com.hypixel.hytale.component.dependency.Order;
import com.hypixel.hytale.component.dependency.SystemDependency;
import com.hypixel.hytale.component.dependency.SystemGroupDependency;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.shape.Box;
import com.hypixel.hytale.math.util.MathUtil;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.server.core.entity.AnimationUtils;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.collision.CollisionModule;
import com.hypixel.hytale.server.core.modules.collision.CollisionResult;
import com.hypixel.hytale.server.core.modules.entity.component.BoundingBox;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityTrackerSystems;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.universe.world.accessor.SectionReader;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.watersim.v2.visual.ShorelineSdfSystem;
import dev.watersim.v2.wave.SeaState;
import dev.watersim.v2.wave.WaveField;
import dev.watersim.v2.wave.WaveSample;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 30 TPS multi-point hull buoyancy & server-authoritative wave-sailing system for boats.
 *
 * Works seamlessly for BOTH idle boats AND player-piloted boats (via BoatPilotInputSystem):
 * - 4-point bow/stern/port/starboard sampling on the exact phase-locked, 64-block-shoaled WaveField
 * - Smooth heave, pitch, roll, orbital drift, and wave-surfing sailing speed
 * - Full CollisionModule hard-block collision checks against beaches, docks, and cliffs
 */
public final class BoatWaveBuoyancySystem extends EntityTickingSystem<EntityStore> {

    private static final double HEAVE_SPRING_RATE = 10.5;
    private static final double ORBITAL_DRIFT_GAIN = 0.0; // Pure vertical heave + pitch/roll (no giant X/Z circular whipping!)
    private static final double ORIENTATION_SMOOTHING = 7.5;
    private static final float MAX_PITCH_RAD = (float) Math.toRadians(30.0);
    private static final float MAX_ROLL_RAD = (float) Math.toRadians(34.0);

    private static final double SAIL_MAX_SPEED = 9.5;
    private static final double SAIL_SPRINT_SPEED = 13.5;
    private static final double SAIL_REVERSE_SPEED = 3.8;
    private static final double SAIL_ACCEL = 11.5;
    private static final double WATER_LINEAR_DRAG = 2.6;
    private static final double RUDDER_TURN_RATE = 1.85; // rad/s (responsive WASD steering!)
    private static final double STEER_DEADZONE_RAD = Math.toRadians(12.0);

    // 0.0 = anchored/stopped, 0.35 = slow, 0.65 = half sails, 1.0 = full sails (controlled via /water sail)
    private volatile double sailThrottle = 0.0;

    private final Map<Ref<EntityStore>, Double> forwardSpeedMap = new ConcurrentHashMap<>();
    private final Map<Ref<EntityStore>, String> lastBoatAnimMap = new ConcurrentHashMap<>();
    private final Map<Ref<EntityStore>, Long> lastTelemetryByBoat = new ConcurrentHashMap<>();
    private boolean telemetryHeaderWritten = false;

    // Live WASD + Shift pilot keys synced from opengl32.dll (%APPDATA%\Hytale\ws2_pilot_keys.txt)
    private boolean keyW, keyA, keyS, keyD, keyShift;
    private long lastKeyPollMs = 0L;
    private Path pilotKeysPath = null;

    private final WaveField waveField;
    private final ShorelineSdfSystem shorelineSdf;
    private final BoatPilotInputSystem pilotInputSystem;
    private final ComponentType<EntityStore, TransformComponent> transformType;
    private final ComponentType<EntityStore, Velocity> velocityType;
    private final ComponentType<EntityStore, BoundingBox> boundingBoxType;
    private final ComponentType<EntityStore, HeadRotation> headRotationType;
    private final ComponentType<EntityStore, MovementStatesComponent> movementStatesType;
    private final ComponentType<EntityStore, MountedByComponent> mountedByType;
    private final ComponentType<EntityStore, MountedComponent> mountedType;
    private final Query<EntityStore> query;
    private final Set<Dependency<EntityStore>> dependencies;

    public BoatWaveBuoyancySystem(
        @Nonnull WaveField waveField,
        @Nonnull ShorelineSdfSystem shorelineSdf,
        @Nonnull BoatPilotInputSystem pilotInputSystem,
        @Nonnull ComponentType<EntityStore, BoatComponent> boatType,
        @Nonnull ComponentType<EntityStore, TransformComponent> transformType,
        @Nonnull ComponentType<EntityStore, Velocity> velocityType,
        @Nonnull ComponentType<EntityStore, BoundingBox> boundingBoxType,
        @Nonnull ComponentType<EntityStore, HeadRotation> headRotationType,
        @Nonnull ComponentType<EntityStore, MovementStatesComponent> movementStatesType,
        @Nonnull ComponentType<EntityStore, MountedByComponent> mountedByType,
        @Nonnull ComponentType<EntityStore, MountedComponent> mountedType
    ) {
        this.waveField = waveField;
        this.shorelineSdf = shorelineSdf;
        this.pilotInputSystem = pilotInputSystem;
        this.transformType = transformType;
        this.velocityType = velocityType;
        this.boundingBoxType = boundingBoxType;
        this.headRotationType = headRotationType;
        this.movementStatesType = movementStatesType;
        this.mountedByType = mountedByType;
        this.mountedType = mountedType;
        this.query = Query.and(boatType, transformType, velocityType, boundingBoxType);
        this.dependencies = Set.of(
            new SystemDependency<>(Order.AFTER, BoatSystems.IdlePhysics.class),
            new SystemGroupDependency<>(Order.BEFORE, EntityTrackerSystems.QUEUE_UPDATE_GROUP)
        );
        String appData = System.getenv("APPDATA");
        if (appData != null && !appData.isBlank()) {
            this.pilotKeysPath = Path.of(appData, "Hytale", "ws2_pilot_keys.txt");
        }
    }

    private void pollClientPilotKeys() {
        if (pilotKeysPath == null) return;
        long now = System.currentTimeMillis();
        if (now - lastKeyPollMs < 25L) return;
        lastKeyPollMs = now;
        try {
            if (!Files.exists(pilotKeysPath)) return;
            String s = Files.readString(pilotKeysPath, StandardCharsets.UTF_8).trim();
            String[] parts = s.split("\\s+");
            if (parts.length >= 5) {
                keyW = "1".equals(parts[0]);
                keyA = "1".equals(parts[1]);
                keyS = "1".equals(parts[2]);
                keyD = "1".equals(parts[3]);
                keyShift = "1".equals(parts[4]);
            }
        } catch (Throwable ignored) {}
    }

    public void setSailThrottle(double throttle) {
        this.sailThrottle = Math.clamp(throttle, -0.4, 1.25);
    }

    public double getSailThrottle() {
        return this.sailThrottle;
    }

    @Nonnull
    @Override
    public Set<Dependency<EntityStore>> getDependencies() {
        return dependencies;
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
        BoundingBox boundingBox = archetypeChunk.getComponent(index, boundingBoxType);
        if (transform == null || velocity == null || boundingBox == null) {
            return;
        }

        Ref<EntityStore> boatRef = archetypeChunk.getReferenceTo(index);
        Vector3d pos = transform.getPosition();
        Box hull = boundingBox.getBoundingBox();
        double halfLength = Math.max(0.85, (hull.max.z - hull.min.z) * 0.45);
        double halfBeam = Math.max(0.60, (hull.max.x - hull.min.x) * 0.45);
        double bottomY = pos.y + hull.min.y;

        SectionReader reader = new SectionReader(store.getExternalData().getWorld().getChunkStore());
        FluidSurfaceProbe.SurfaceInfo surface = FluidSurfaceProbe.findSurface(
            reader, MathUtil.floor(pos.x), MathUtil.floor(bottomY), MathUtil.floor(pos.z)
        );
        if (!surface.found()) {
            forwardSpeedMap.remove(boatRef);
            return;
        }

        var rot = transform.getRotation();
        float yaw = rot.yaw();

        // 1. Read seated pilot controls (if a player is piloting seat 0 in Passenger wave-ride mode)
        BoatPilotInputSystem.PilotControl pilot = pilotInputSystem.getPilotControl(boatRef);
        double fwdSpeed = forwardSpeedMap.getOrDefault(boatRef, 0.0);

        // Exact Hytale yaw -> forward/right basis (matches HeadRotation.getAxisDirection: x=-sin(yaw), z=-cos(yaw)!)
        double fwdX = -Math.sin(yaw);
        double fwdZ = -Math.cos(yaw);
        double rightX = Math.cos(yaw);
        double rightZ = -Math.sin(yaw);

        boolean animTurnLeft = false;
        boolean animTurnRight = false;
        boolean animSprint = false;

        if (pilot != null) {
            pollClientPilotKeys();
            // Live WASD + Shift from opengl32.dll (with /water sail fallback!)
            double throttle = sailThrottle;
            double steer = 0.0;

            boolean hasWasd = keyW || keyA || keyS || keyD;
            if (hasWasd) {
                throttle = (keyW ? 1.0 : 0.0) - (keyS ? 1.0 : 0.0);
                steer = (keyD ? 1.0 : 0.0) - (keyA ? 1.0 : 0.0); // +1 = right, -1 = left
                animTurnLeft = keyA && !keyD;
                animTurnRight = keyD && !keyA;
                animSprint = keyShift && keyW;
            } else if (Math.abs(throttle) > 0.05) {
                // Smooth look-to-steer with a 12-degree deadzone when /water sail is active
                double yawDiff = wrapAngle(pilot.headYaw() - yaw);
                if (Math.abs(yawDiff) > STEER_DEADZONE_RAD) {
                    double excess = Math.signum(yawDiff) * (Math.abs(yawDiff) - STEER_DEADZONE_RAD);
                    steer = -Math.clamp(excess * 1.1, -1.0, 1.0);
                    animTurnLeft = steer < -0.15;
                    animTurnRight = steer > 0.15;
                }
            }

            if (Math.abs(steer) > 0.01) {
                yaw = (float) wrapAngle(yaw - steer * RUDDER_TURN_RATE * dt);
                rot.setYaw(yaw);
                fwdX = -Math.sin(yaw);
                fwdZ = -Math.cos(yaw);
                rightX = Math.cos(yaw);
                rightZ = -Math.sin(yaw);
            }

            double maxSpd = animSprint ? SAIL_SPRINT_SPEED : SAIL_MAX_SPEED;
            double targetSpd = (throttle >= 0.0) ? (throttle * maxSpd) : (throttle * SAIL_REVERSE_SPEED);
            if (Math.abs(throttle) > 0.05) {
                fwdSpeed += Math.clamp(targetSpd - fwdSpeed, -SAIL_ACCEL * dt, SAIL_ACCEL * dt);
            } else {
                fwdSpeed *= Math.exp(-WATER_LINEAR_DRAG * dt);
            }
        } else {
            fwdSpeed *= Math.exp(-WATER_LINEAR_DRAG * dt);
        }
        if (Math.abs(fwdSpeed) < 0.01) fwdSpeed = 0.0;
        forwardSpeedMap.put(boatRef, fwdSpeed);

        // Drive the boat's exact paddle/rowing AnimationSets from Server/Models/Vehicles/Boat.json!
        boolean movingFwd = fwdSpeed > 0.35;
        boolean movingBack = fwdSpeed < -0.25;
        String targetAnim;
        if (pilot == null) {
            targetAnim = "FloatIdle";
        } else if (movingFwd) {
            if (animSprint) {
                targetAnim = animTurnLeft ? "RowForwardFastTurnLeft" : (animTurnRight ? "RowForwardFastTurnRight" : "RowForwardFast");
            } else {
                targetAnim = animTurnLeft ? "RowForwardTurnLeft" : (animTurnRight ? "RowForwardTurnRight" : "RowForward");
            }
        } else if (movingBack) {
            targetAnim = animTurnLeft ? "RowBackwardTurnLeft" : (animTurnRight ? "RowBackwardTurnRight" : "RowBackward");
        } else if (animTurnLeft) {
            targetAnim = "RowTurnLeft";
        } else if (animTurnRight) {
            targetAnim = "RowTurnRight";
        } else {
            targetAnim = "RowIdle";
        }

        String prevAnim = lastBoatAnimMap.get(boatRef);
        if (!targetAnim.equals(prevAnim)) {
            lastBoatAnimMap.put(boatRef, targetAnim);
            if (pilot == null) {
                AnimationUtils.stopAnimation(boatRef, AnimationSlot.ServerAction, true, commandBuffer);
            } else {
                // AnimationSlot.ServerAction is Hytale's dedicated server overlay slot (never clobbered by MovementStates!)
                AnimationUtils.playAnimation(boatRef, AnimationSlot.ServerAction, targetAnim, true, commandBuffer);
            }
        }

        MovementStatesComponent boatMsc = archetypeChunk.getComponent(index, movementStatesType);
        if (boatMsc != null) {
            MovementStates bs = new MovementStates();
            boolean active = movingFwd || movingBack || animTurnLeft || animTurnRight;
            bs.inFluid = true;
            bs.onGround = false;
            bs.swimming = false;
            bs.running = movingFwd && !animSprint;
            bs.sprinting = movingFwd && animSprint;
            bs.walking = movingBack;
            bs.turningLeft = animTurnLeft;
            bs.turningRight = animTurnRight;
            bs.idle = !active;
            bs.horizontalIdle = !active;
            boatMsc.setMovementStates(bs);
        }

        // 2. 4-point hull sampling on the exact phase-locked, 64-block-shoaled WaveField
        double simTime = waveField.getSimulationTimeSeconds();
        double shoreNorm = shorelineSdf.sampleShoreNorm(pos.x, pos.z);

        double hBow = waveField.sampleHeightOnly(pos.x + fwdX * halfLength, pos.z + fwdZ * halfLength, simTime, shoreNorm);
        double hStern = waveField.sampleHeightOnly(pos.x - fwdX * halfLength, pos.z - fwdZ * halfLength, simTime, shoreNorm);
        double hStarboard = waveField.sampleHeightOnly(pos.x + rightX * halfBeam, pos.z + rightZ * halfBeam, simTime, shoreNorm);
        double hPort = waveField.sampleHeightOnly(pos.x - rightX * halfBeam, pos.z - rightZ * halfBeam, simTime, shoreNorm);

        double avgWaveOffset = 0.25 * (hBow + hStern + hStarboard + hPort);
        double targetSurfaceY = surface.baseSurfaceY() + avgWaveOffset;
        double targetPosY = (targetSurfaceY - BoatConstants.DRAFT) - hull.min.y;

        // 3. Smooth Sea-of-Thieves hull pitch & roll
        float targetPitch = (float) Math.clamp(
            Math.atan2(hBow - hStern, 2.0 * halfLength),
            -MAX_PITCH_RAD, MAX_PITCH_RAD
        );
        // Rotation3f(0, 0, +roll).transform(+1, 0, 0) raises starboard (+y), so +roll = starboard higher than port
        float targetRoll = (float) Math.clamp(
            Math.atan2(hStarboard - hPort, 2.0 * halfBeam),
            -MAX_ROLL_RAD, MAX_ROLL_RAD
        );

        float rotAlpha = 1.0f - (float) Math.exp(-ORIENTATION_SMOOTHING * dt);
        rot.setPitch(rot.pitch() + (targetPitch - rot.pitch()) * rotAlpha);
        rot.setRoll(rot.roll() + (targetRoll - rot.roll()) * rotAlpha);

        HeadRotation boatHead = archetypeChunk.getComponent(index, headRotationType);
        if (boatHead != null) {
            boatHead.setRotation(rot);
        }

        // 4. Combine wave heave + orbital drift + sailing thrust (with wave-slope surfing bonus!)
        double yAlpha = 1.0 - Math.exp(-HEAVE_SPRING_RATE * dt);
        double desiredDeltaY = (targetPosY - pos.y) * yAlpha;

        double slopeSurf = Math.clamp((hStern - hBow) * 0.85, -1.6, 2.4);
        double effectiveSpeed = fwdSpeed + (Math.abs(fwdSpeed) > 0.5 ? slopeSurf * 0.35 : 0.0);

        double desiredDeltaX = (fwdX * effectiveSpeed) * dt;
        double desiredDeltaZ = (fwdZ * effectiveSpeed) * dt;

        // Collision-check vertical and horizontal motion separately so boats slide cleanly along beaches/docks
        double yFrac = computeSafeMoveFraction(hull, yaw, pos, new Vector3d(0.0, desiredDeltaY, 0.0), commandBuffer);
        double actualDy = desiredDeltaY * yFrac;
        pos.y += actualDy;

        double xzFrac = computeSafeMoveFraction(hull, yaw, pos, new Vector3d(desiredDeltaX, 0.0, desiredDeltaZ), commandBuffer);
        double actualDx = desiredDeltaX * xzFrac;
        double actualDz = desiredDeltaZ * xzFrac;
        pos.x += actualDx;
        pos.z += actualDz;
        if (xzFrac < 0.25) {
            forwardSpeedMap.put(boatRef, fwdSpeed * 0.2);
        }

        double safeVx = (dt > 1e-4f) ? (actualDx / dt) : 0.0;
        double safeVy = (dt > 1e-4f) ? (actualDy / dt) : 0.0;
        double safeVz = (dt > 1e-4f) ? (actualDz / dt) : 0.0;
        velocity.set(safeVx, safeVy, safeVz);

        // Keep seated passengers' server positions synced with the sailing boat (so ShorelineSdf & chunks follow!)
        MountedByComponent mountedBy = archetypeChunk.getComponent(index, mountedByType);
        int passengerCount = 0;
        if (mountedBy != null) {
            for (Ref<EntityStore> passenger : mountedBy.getPassengers()) {
                if (!passenger.isValid()) continue;
                passengerCount++;
                TransformComponent riderTf = commandBuffer.getComponent(passenger, transformType);
                if (riderTf != null) {
                    riderTf.getPosition().set(pos.x, pos.y + 0.5, pos.z);
                }
            }
        }

        // Write 4Hz per-boat telemetry snapshot to %APPDATA%\Hytale\ws2_boat_debug.log (prioritize piloted boats!)
        long nowMs = System.currentTimeMillis();
        long prevMs = lastTelemetryByBoat.getOrDefault(boatRef, 0L);
        if (nowMs - prevMs >= (passengerCount > 0 ? 200L : 1000L)) {
            lastTelemetryByBoat.put(boatRef, nowMs);
            writeBoatTelemetry(
                boatRef.getIndex(), simTime, passengerCount, pilot,
                pos, surface.baseSurfaceY(), avgWaveOffset, targetPosY, shoreNorm,
                rot.yaw(), rot.pitch(), rot.roll(),
                fwdX, fwdZ, fwdSpeed, actualDx, actualDy, actualDz, xzFrac, yFrac,
                targetAnim
            );
        }
    }

    private void writeBoatTelemetry(
        int boatIdx, double simTime, int passengers, BoatPilotInputSystem.PilotControl p,
        Vector3d pos, double baseY, double waveOff, double targetY, double shoreNorm,
        float yaw, float pitch, float roll,
        double fwdX, double fwdZ, double fwdSpeed, double dx, double dy, double dz, double xzFrac, double yFrac,
        String anim
    ) {
        try {
            String appData = System.getenv("APPDATA");
            if (appData == null || appData.isBlank()) return;
            Path dir = Path.of(appData, "Hytale");
            if (!Files.exists(dir)) return;
            Path logFile = dir.resolve("ws2_boat_debug.log");
            if (!telemetryHeaderWritten) {
                telemetryHeaderWritten = true;
                Files.writeString(
                    logFile,
                    "=== WaterSimV2 Boat Telemetry ===\n",
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING
                );
            }
            String keysStr = (keyW ? "W" : "-") + (keyA ? "A" : "-") + (keyS ? "S" : "-") + (keyD ? "D" : "-") + (keyShift ? "Sh" : "--");
            String pilotStr = (p == null)
                ? "EMPTY"
                : String.format(
                    Locale.ROOT,
                    "PILOT[%s keys=%s anim=%s hYaw=%.1f]",
                    p.controllerTypeName(), keysStr, anim, Math.toDegrees(p.headYaw())
                );
            String line = String.format(
                Locale.ROOT,
                "boat#%d t=%.2f pax=%d pos=(%.2f,%.2f,%.2f) wave=+%.2f rot=(y=%.1f,p=%.1f,r=%.1f) fwd=(%.2f,%.2f) spd=%.2f d=(%.3f,%.3f,%.3f) col=(xz=%.2f,y=%.2f) %s%n",
                boatIdx, simTime, passengers, pos.x, pos.y, pos.z, waveOff,
                Math.toDegrees(yaw), Math.toDegrees(pitch), Math.toDegrees(roll),
                fwdX, fwdZ, fwdSpeed, dx, dy, dz, xzFrac, yFrac, pilotStr
            );
            Files.writeString(logFile, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Throwable ignored) {}
    }

    private static double wrapAngle(double angle) {
        while (angle > Math.PI) angle -= Math.PI * 2.0;
        while (angle < -Math.PI) angle += Math.PI * 2.0;
        return angle;
    }

    private static double computeSafeMoveFraction(
        @Nonnull Box hull,
        double yaw,
        @Nonnull Vector3d pos,
        @Nonnull Vector3d move,
        @Nonnull CommandBuffer<EntityStore> commandBuffer
    ) {
        if (move.lengthSquared() < 1e-8) return 1.0;
        CollisionResult result = new CollisionResult();
        result.getConfig().setCollideWithDamageBlocks(false);
        result.getMovingBoxBoxCollision().setComputeOverlaps(move.y < 0.0);

        double moveFraction = 1.0;
        for (Box box : SpawnBoatInteraction.getHullCollisionBoxes(hull, (float) yaw)) {
            result.getConfig().extraBlockCollisionFilter = config -> SpawnBoatInteraction.isHardBlock(config.blockType);
            CollisionModule.findCollisions(box, pos, move, true, result, commandBuffer);
            var collision = result.getFirstBlockCollision();
            if (collision != null) {
                moveFraction = Math.min(moveFraction, collision.collisionStart);
            }
        }
        return Math.clamp(moveFraction, 0.0, 1.0);
    }
}
