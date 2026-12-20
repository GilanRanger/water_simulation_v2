package dev.watersim.v2.physics;

import com.hypixel.hytale.builtin.mounts.MountSystems;
import com.hypixel.hytale.builtin.mounts.MountedComponent;
import com.hypixel.hytale.builtin.mounts.vehicle.BoatComponent;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.dependency.Dependency;
import com.hypixel.hytale.component.dependency.Order;
import com.hypixel.hytale.component.dependency.SystemDependency;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.protocol.MovementControllerType;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerInput;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3f;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Intercepts player mounting on boats BEFORE MountSystems.PlayerMount:
 * 1. Switches MovementControllerType.Boat -> MovementControllerType.Passenger (same seat 0 & offset)
 *    so Hytale's client doesn't lock the boat down onto flat vanilla water blocks!
 * 2. Captures the seated pilot's live WishMovement, MovementStates, and HeadRotation every tick
 *    before PlayerMount clears the input queue, feeding BoatWaveBuoyancySystem for smooth
 *    server-authoritative wave-riding sailing!
 */
public final class BoatPilotInputSystem extends EntityTickingSystem<EntityStore> {

    public record PilotControl(
        double wishX,
        double wishZ,
        boolean hasWish,
        boolean sprinting,
        boolean turningLeft,
        boolean turningRight,
        boolean forwardKey,
        float headYaw,
        boolean rawIdle,
        boolean rawHIdle,
        boolean rawWalk,
        boolean rawRun,
        String controllerTypeName,
        long timestampMs
    ) {}

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private final Map<Ref<EntityStore>, PilotControl> activePilotControls = new ConcurrentHashMap<>();
    private long lastDebugLogMs = 0L;

    private final ComponentType<EntityStore, MountedComponent> mountedType;
    private final ComponentType<EntityStore, PlayerInput> playerInputType;
    private final ComponentType<EntityStore, MovementStatesComponent> movementStatesType;
    private final ComponentType<EntityStore, HeadRotation> headRotationType;
    private final ComponentType<EntityStore, BoatComponent> boatType;
    private final Query<EntityStore> query;
    private final Set<Dependency<EntityStore>> dependencies;

    public BoatPilotInputSystem(
        @Nonnull ComponentType<EntityStore, MountedComponent> mountedType,
        @Nonnull ComponentType<EntityStore, PlayerInput> playerInputType,
        @Nonnull ComponentType<EntityStore, MovementStatesComponent> movementStatesType,
        @Nonnull ComponentType<EntityStore, HeadRotation> headRotationType,
        @Nonnull ComponentType<EntityStore, BoatComponent> boatType
    ) {
        this.mountedType = mountedType;
        this.playerInputType = playerInputType;
        this.movementStatesType = movementStatesType;
        this.headRotationType = headRotationType;
        this.boatType = boatType;
        this.query = Query.and(mountedType, playerInputType);
        this.dependencies = Set.of(new SystemDependency<>(Order.BEFORE, MountSystems.PlayerMount.class));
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

    @Nullable
    public PilotControl getPilotControl(@Nonnull Ref<EntityStore> boatRef) {
        PilotControl pc = activePilotControls.get(boatRef);
        if (pc == null) return null;
        if (System.currentTimeMillis() - pc.timestampMs > 350L) {
            activePilotControls.remove(boatRef);
            return null;
        }
        return pc;
    }

    @Override
    public void tick(
        float dt,
        int index,
        @Nonnull ArchetypeChunk<EntityStore> archetypeChunk,
        @Nonnull Store<EntityStore> store,
        @Nonnull CommandBuffer<EntityStore> commandBuffer
    ) {
        MountedComponent mounted = archetypeChunk.getComponent(index, mountedType);
        PlayerInput playerInput = archetypeChunk.getComponent(index, playerInputType);
        if (mounted == null || playerInput == null || mounted.isBlockMount()) {
            return;
        }

        Ref<EntityStore> boatRef = mounted.getMountedToEntity();
        if (boatRef == null || !boatRef.isValid()) {
            return;
        }

        // Only handle boats
        if (commandBuffer.getComponent(boatRef, boatType) == null) {
            return;
        }

        // Only the driver seat (seat 0) pilots the boat
        if (mounted.getSeatIndex() != MountedComponent.DRIVER_SEAT_INDEX) {
            return;
        }

        // Seamlessly switch MovementControllerType.Boat -> Passenger so the client smoothly interpolates
        // our 3D wave-riding boat position, pitch, and roll instead of clamping it to flat water blocks!
        if (mounted.getMovementControllerType() == MovementControllerType.Boat) {
            Ref<EntityStore> riderRef = archetypeChunk.getReferenceTo(index);
            MountedComponent waveDriverMount = MountedComponent.forEntity(
                boatRef,
                mounted.getSeatIndex(),
                mounted.getAnchorNodeName(),
                new Vector3f(mounted.getAttachmentOffset()),
                MovementControllerType.Passenger
            );
            commandBuffer.putComponent(riderRef, mountedType, waveDriverMount);
        }

        // Read WishMovement & MovementStates from the input queue BEFORE MountSystems.PlayerMount clears it
        double wishX = 0.0;
        double wishZ = 0.0;
        boolean rawHasWish = false;
        MovementStates latestStates = null;

        List<PlayerInput.InputUpdate> queue = playerInput.getMovementUpdateQueue();
        for (int i = 0; i < queue.size(); i++) {
            PlayerInput.InputUpdate upd = queue.get(i);
            if (upd instanceof PlayerInput.WishMovement wm) {
                wishX = wm.getX();
                wishZ = wm.getZ();
                double wishLen = Math.hypot(wishX, wishZ);
                // Guard against WishMovement carrying an absolute world position (> 2.5) instead of a unit wish vector!
                rawHasWish = (wishLen > 0.05 && wishLen <= 2.5);
            } else if (upd instanceof PlayerInput.SetRiderMovementStates s) {
                latestStates = s.movementStates();
            } else if (upd instanceof PlayerInput.SetMovementStates s) {
                latestStates = s.movementStates();
            }
        }

        if (latestStates == null) {
            MovementStatesComponent msc = archetypeChunk.getComponent(index, movementStatesType);
            if (msc != null) latestStates = msc.getMovementStates();
        }

        HeadRotation headRot = archetypeChunk.getComponent(index, headRotationType);
        float headYaw = (headRot != null) ? headRot.getRotation().yaw() : 0.0f;

        boolean isIdle = (latestStates == null || latestStates.idle || latestStates.horizontalIdle);
        boolean hasWish = !isIdle && rawHasWish;
        boolean sprinting = !isIdle && latestStates.sprinting;
        boolean turningLeft = !isIdle && latestStates.turningLeft;
        boolean turningRight = !isIdle && latestStates.turningRight;
        boolean forwardKey = !isIdle && (latestStates.walking || latestStates.running || latestStates.sprinting);

        long nowMs = System.currentTimeMillis();
        if (nowMs - lastDebugLogMs >= 2000L) {
            lastDebugLogMs = nowMs;
            LOGGER.at(Level.INFO).log(
                "[WaterSimV2-BoatPilot] rawWish=(%.2f,%.2f) hasWish=%s idle=%s hIdle=%s walk=%s run=%s sprint=%s turnL=%s turnR=%s",
                wishX, wishZ, hasWish,
                latestStates != null && latestStates.idle,
                latestStates != null && latestStates.horizontalIdle,
                latestStates != null && latestStates.walking,
                latestStates != null && latestStates.running,
                sprinting, turningLeft, turningRight
            );
        }

        activePilotControls.put(boatRef, new PilotControl(
            wishX, wishZ, hasWish, sprinting, turningLeft, turningRight, forwardKey, headYaw,
            latestStates != null && latestStates.idle,
            latestStates != null && latestStates.horizontalIdle,
            latestStates != null && latestStates.walking,
            latestStates != null && latestStates.running,
            mounted.getMovementControllerType().name(),
            nowMs
        ));
    }
}
