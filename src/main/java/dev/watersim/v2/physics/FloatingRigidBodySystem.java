package dev.watersim.v2.physics;

import com.hypixel.hytale.builtin.mounts.MountedByComponent;
import com.hypixel.hytale.builtin.mounts.MountedComponent;
import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.dependency.Dependency;
import com.hypixel.hytale.component.dependency.Order;
import com.hypixel.hytale.component.dependency.SystemGroupDependency;
import com.hypixel.hytale.component.system.tick.TickingSystem;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.math.shape.Box;
import com.hypixel.hytale.math.util.MathUtil;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.protocol.MovementControllerType;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.BlockEntity;
import com.hypixel.hytale.server.core.modules.entity.component.BoundingBox;
import com.hypixel.hytale.server.core.modules.entity.component.Interactable;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.hitboxcollision.HitboxCollision;
import com.hypixel.hytale.server.core.modules.entity.hitboxcollision.HitboxCollisionConfig;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityTrackerSystems;
import com.hypixel.hytale.server.core.modules.interaction.Interactions;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.universe.world.accessor.SectionReader;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.watersim.v2.visual.ShorelineSdfSystem;
import dev.watersim.v2.wave.SeaState;
import dev.watersim.v2.wave.WaveField;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3f;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Manages live 6-DOF multi-voxel floating rigid bodies (rendered as synchronized BlockEntity clusters)
 * driven by VoxelRigidBodyPhysics on the exact phase-locked JONSWAP WaveField.
 *
 * BlockEntities are spawned WITHOUT Velocity so BlockEntitySystems.Ticking never overrides them,
 * while BlockEntityTrackerSystem automatically syncs every block's 3D position & YXZ rotation to clients!
 */
public final class FloatingRigidBodySystem extends TickingSystem<EntityStore> {

    private static final class ActiveBody {
        final VoxelRigidBodyPhysics.BodyShape shape;
        final VoxelRigidBodyPhysics.BodyState state;
        final List<VoxelRigidBodyPhysics.VoxelCell> visualCells;
        final List<Ref<EntityStore>> blockRefs;
        final double halfX, halfY, halfZ;
        final double geomCenterOffsetY; // Offset from CoM to hull cutout center along local +Y
        final double geomCenterOffsetZ; // Offset from CoM to hull cutout center along local +Z
        final double cutoutMode;        // 0=none (solid prism), 1=rectangular hollow bowl, 2=tapered V-bow sloop!
        @Nullable final Ref<EntityStore> helmBlockRef;
        @Nullable Ref<EntityStore> pilotRef;
        final Vector3d prevPos = new Vector3d();
        final Quaterniond prevRot = new Quaterniond();
        float lastPitch, lastYaw, lastRoll;
        double prevSubFrac;
        double impactEnergy;

        ActiveBody(
            VoxelRigidBodyPhysics.BodyShape shape,
            VoxelRigidBodyPhysics.BodyState state,
            List<VoxelRigidBodyPhysics.VoxelCell> visualCells,
            List<Ref<EntityStore>> blockRefs,
            double halfX, double halfY, double halfZ,
            double geomCenterOffsetY,
            double geomCenterOffsetZ,
            double cutoutMode,
            @Nullable Ref<EntityStore> helmBlockRef
        ) {
            this.shape = shape;
            this.state = state;
            this.visualCells = visualCells;
            this.blockRefs = blockRefs;
            this.halfX = halfX;
            this.halfY = halfY;
            this.halfZ = halfZ;
            this.geomCenterOffsetY = geomCenterOffsetY;
            this.geomCenterOffsetZ = geomCenterOffsetZ;
            this.cutoutMode = cutoutMode;
            this.helmBlockRef = helmBlockRef;
            this.prevPos.set(state.pos);
            this.prevRot.set(state.rot);
        }
    }

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private long lastBodySyncMs = 0L;
    private Path bodiesPosePath = null;
    private Path pilotKeysPath = null;
    private long lastKeyPollMs = 0L;
    private boolean keyW, keyA, keyS, keyD, keyShift;

    private final WaveField waveField;
    private final ShorelineSdfSystem shorelineSdf;
    private final ComponentType<EntityStore, TransformComponent> transformType;
    @Nullable private final ComponentType<EntityStore, MountedComponent> mountedType;
    @Nullable private final ComponentType<EntityStore, MountedByComponent> mountedByType;
    private final Set<Dependency<EntityStore>> dependencies;
    private final List<ActiveBody> activeBodies = new CopyOnWriteArrayList<>();

    public FloatingRigidBodySystem(
        @Nonnull WaveField waveField,
        @Nonnull ShorelineSdfSystem shorelineSdf,
        @Nonnull ComponentType<EntityStore, TransformComponent> transformType,
        @Nullable ComponentType<EntityStore, MountedComponent> mountedType,
        @Nullable ComponentType<EntityStore, MountedByComponent> mountedByType
    ) {
        this.waveField = waveField;
        this.shorelineSdf = shorelineSdf;
        this.transformType = transformType;
        this.mountedType = mountedType;
        this.mountedByType = mountedByType;
        this.dependencies = Set.of(
            new SystemGroupDependency<>(Order.BEFORE, EntityTrackerSystems.QUEUE_UPDATE_GROUP)
        );
        String appData = System.getenv("APPDATA");
        if (appData != null && !appData.isBlank()) {
            this.bodiesPosePath = Path.of(appData, "Hytale", "ws2_bodies.txt");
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

    /**
     * Toggles taking or releasing the wheel of the nearest Pirate Sloop.
     */
    public String toggleHelm(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> playerRef) {
        if (mountedType == null) {
            return "[WaterSimV2] MountPlugin is not available; cannot take the helm.";
        }
        // If already piloting a sloop, release the helm cleanly
        MountedComponent existing = store.getComponent(playerRef, mountedType);
        for (ActiveBody b : activeBodies) {
            if (playerRef.equals(b.pilotRef) || (existing != null && b.helmBlockRef != null && b.helmBlockRef.equals(existing.getMountedToEntity()))) {
                b.pilotRef = null;
                if (existing != null) {
                    store.removeComponent(playerRef, mountedType);
                }
                return "[WaterSimV2] Released the Pirate Sloop helm.";
            }
        }

        TransformComponent playerTc = store.getComponent(playerRef, transformType);
        if (playerTc == null) return "[WaterSimV2] Could not locate player position.";
        Vector3d pPos = playerTc.getPosition();

        ActiveBody nearest = null;
        double bestDistSq = 35.0 * 35.0;
        for (ActiveBody b : activeBodies) {
            if (b.cutoutMode < 1.5 || b.helmBlockRef == null || !b.helmBlockRef.isValid()) continue;
            double dSq = b.state.pos.distanceSquared(pPos);
            if (dSq < bestDistSq) {
                bestDistSq = dSq;
                nearest = b;
            }
        }

        if (nearest == null) {
            return "[WaterSimV2] No Pirate Sloop nearby (within 35 blocks). Spawn one with /water sloop first!";
        }

        // Mount player behind the helm pedestal (0, 4, -5) facing the bow (+Z), camera raised half a block over the helm
        MountedComponent helmMount = MountedComponent.forEntity(
            nearest.helmBlockRef,
            0,
            null,
            new Vector3f(0.0f, 0.08f, -1.05f),
            MovementControllerType.Passenger
        );
        store.putComponent(playerRef, mountedType, helmMount);
        nearest.pilotRef = playerRef;
        return "[WaterSimV2] Taken the Pirate Sloop helm! W/S = Sail/Brake, A/D = Rudder, Shift+W = Boost. Press Crouch or /water helm to step off.";
    }

    @Nonnull
    @Override
    public Set<Dependency<EntityStore>> getDependencies() {
        return dependencies;
    }

    /**
     * Spawns a 4x3x3 wooden prism (36 synchronized BlockEntities, density 0.55) centered at (x, y, z).
     */
    public int spawnWoodenPrism(@Nonnull Store<EntityStore> store, double x, double y, double z) {
        VoxelRigidBodyPhysics.BodyShape shape =
            VoxelRigidBodyPhysics.BodyShape.createPrism(4, 3, 3, 0.55, "Wood_Drywood_Planks");
        return spawnShape(store, shape, x, y, z, 2.0, 1.5, 1.5, 0.0, 0.0, 0.0, true);
    }

    /**
     * Spawns a hollow 5x3x7 wooden "bowl" ship test hull (75 visual BlockEntities + 30 hollow displacement cells)
     * with low-CoM keel ballast, interior water cutout, and walkable pitching/rolling deck!
     */
    public int spawnWoodenBowl(@Nonnull Store<EntityStore> store, double x, double y, double z) {
        VoxelRigidBodyPhysics.BodyShape shape =
            VoxelRigidBodyPhysics.BodyShape.createBowl(5, 3, 7, "Wood_Darkwood_Planks", "Wood_Drywood_Planks");
        return spawnShape(store, shape, x, y, z, 2.5, 1.5, 3.5, 0.0, 0.0, 1.0, true);
    }

    /**
     * Spawns the Sea of Thieves-inspired Pirate Sloop (7x13 hull + bowsprit, mast, billowing sail, crow's nest,
     * weighted V-keel, tapered V-bow water cutout, and walkable decks/quarterdeck!).
     */
    public int spawnPirateSloop(@Nonnull Store<EntityStore> store, double x, double y, double z) {
        VoxelRigidBodyPhysics.BodyShape shape = VoxelRigidBodyPhysics.BodyShape.createSloop();
        // Hull sits at grid Y=0..3 (center Y=1.5) and Z=-8..+6 (center Z=-1.0); compute exact offset from CoM!
        double minLy = Double.POSITIVE_INFINITY, minLz = Double.POSITIVE_INFINITY;
        for (VoxelRigidBodyPhysics.VoxelCell c : shape.voxels) {
            minLy = Math.min(minLy, c.ly());
            minLz = Math.min(minLz, c.lz());
        }
        double hullCenterY = minLy + 1.5;
        double hullCenterZ = minLz + 7.0; // minLz corresponds to Z=-8 -> center Z=-1 is minLz + 7
        return spawnShape(store, shape, x, y, z, 3.5, 1.6, 7.0, hullCenterY, hullCenterZ, 2.0, false);
    }

    private int spawnShape(
        @Nonnull Store<EntityStore> store,
        @Nonnull VoxelRigidBodyPhysics.BodyShape shape,
        double x, double y, double z,
        double halfX, double halfY, double halfZ,
        double explicitOffsetY, double explicitOffsetZ,
        double cutoutMode,
        boolean autoCenterY
    ) {
        VoxelRigidBodyPhysics.BodyState state = new VoxelRigidBodyPhysics.BodyState(x, y, z);

        double minLy = Double.POSITIVE_INFINITY, maxLy = Double.NEGATIVE_INFINITY;
        List<VoxelRigidBodyPhysics.VoxelCell> visuals = new ArrayList<>();
        for (VoxelRigidBodyPhysics.VoxelCell cell : shape.voxels) {
            minLy = Math.min(minLy, cell.ly());
            maxLy = Math.max(maxLy, cell.ly());
            if (cell.visual()) visuals.add(cell);
        }
        double geomCenterOffsetY = autoCenterY ? (0.5 * (minLy + maxLy)) : explicitOffsetY;

        HitboxCollisionConfig deckCollisionCfg = HitboxCollisionConfig.getAssetMap().getAsset("WS2_ShipDeckCollision");
        if (deckCollisionCfg == null) {
            deckCollisionCfg = HitboxCollisionConfig.getAssetMap().getAsset("HardCollision");
        }
        LOGGER.at(java.util.logging.Level.INFO).log(
            "[WaterSimV2-Body] Spawning %d visual blocks with HitboxCollision=%s (cutoutMode=%.0f)",
            visuals.size(), deckCollisionCfg != null ? deckCollisionCfg.getId() : "NONE", cutoutMode
        );

        List<Ref<EntityStore>> refs = new ArrayList<>(visuals.size());
        Ref<EntityStore> helmRef = null;
        for (VoxelRigidBodyPhysics.VoxelCell cell : visuals) {
            Holder<EntityStore> holder = EntityStore.REGISTRY.newHolder();
            holder.addComponent(BlockEntity.getComponentType(), new BlockEntity(cell.blockTypeKey()));
            holder.addComponent(
                TransformComponent.getComponentType(),
                new TransformComponent(new Vector3d(x + cell.lx(), y + cell.ly(), z + cell.lz()), Rotation3f.IDENTITY)
            );
            if (deckCollisionCfg != null && cell.collidable()) {
                // Native Hytale client-side Hard rotated hitbox collision + entity anchoring + yaw tracking!
                holder.addComponent(HitboxCollision.getComponentType(), new HitboxCollision(deckCollisionCfg));
            }
            boolean isHelm = "Wood_Darkwood_Decorative".equals(cell.blockTypeKey());
            if (isHelm) {
                // Make the sloop helm block natively mountable with [F] just like vanilla boats!
                holder.addComponent(BoundingBox.getComponentType(), new BoundingBox(new Box(-0.55, -0.55, -0.55, 0.55, 0.55, 0.55)));
                holder.ensureComponent(Interactable.getComponentType());
                holder.addComponent(Interactions.getComponentType(), new Interactions(Map.of(InteractionType.Use, "WS2_Sloop_Helm_Mount")));
            }
            holder.ensureComponent(UUIDComponent.getComponentType());
            holder.ensureComponent(EntityStore.REGISTRY.getNonSerializedComponentType());
            Ref<EntityStore> ref = store.addEntity(holder, AddReason.SPAWN);
            if (ref != null && ref.isValid()) {
                refs.add(ref);
                if (isHelm) {
                    helmRef = ref;
                }
            }
        }

        if (refs.size() == visuals.size()) {
            activeBodies.add(new ActiveBody(shape, state, visuals, refs, halfX, halfY, halfZ, geomCenterOffsetY, explicitOffsetZ, cutoutMode, helmRef));
            syncBodiesFile();
            return refs.size();
        }
        for (Ref<EntityStore> r : refs) {
            if (r.isValid()) store.removeEntity(r, RemoveReason.REMOVE);
        }
        return 0;
    }

    public int clearAll(@Nonnull Store<EntityStore> store) {
        int removedBodies = 0;
        for (ActiveBody body : activeBodies) {
            for (Ref<EntityStore> ref : body.blockRefs) {
                if (ref.isValid()) {
                    store.removeEntity(ref, RemoveReason.REMOVE);
                }
            }
            removedBodies++;
        }
        activeBodies.clear();

        // Also sweep any orphaned serialized prism BlockEntities left on disk from before NonSerialized was added
        // (vanilla Hytale BlockEntities always have Velocity; only our managed prism blocks omit Velocity!)
        Query<EntityStore> orphanQuery = Query.and(
            BlockEntity.getComponentType(),
            Query.not(Velocity.getComponentType())
        );
        List<Ref<EntityStore>> orphans = new ArrayList<>();
        store.forEachChunk(orphanQuery, (chunk, cmd) -> {
            for (int i = 0; i < chunk.size(); i++) {
                Ref<EntityStore> r = chunk.getReferenceTo(i);
                if (r.isValid()) orphans.add(r);
            }
        });
        for (Ref<EntityStore> r : orphans) {
            if (r.isValid()) store.removeEntity(r, RemoveReason.REMOVE);
        }
        if (!orphans.isEmpty()) {
            removedBodies += Math.max(1, orphans.size() / 36);
        }

        syncBodiesFile();
        return removedBodies;
    }

    private void syncBodiesFile() {
        if (bodiesPosePath == null) return;
        try {
            StringBuilder sb = new StringBuilder(384);
            int count = 0;
            for (ActiveBody b : activeBodies) {
                if (count >= 8) break;
                // Send exact geometric hull center in world space so shader contact foam & hollow cutout align 1:1!
                Vector3d gOff = new Vector3d(0.0, b.geomCenterOffsetY, b.geomCenterOffsetZ);
                b.state.rot.transform(gOff);
                double gx = b.state.pos.x + gOff.x;
                double gy = b.state.pos.y + gOff.y;
                double gz = b.state.pos.z + gOff.z;
                Vector3d v = b.state.vel;
                sb.append(String.format(
                    Locale.ROOT,
                    "%.3f %.3f %.3f %.5f %.5f %.5f %.3f %.3f %.3f %.3f %.3f %.3f %.3f %.1f%n",
                    gx, gy, gz, b.lastYaw, b.lastPitch, b.lastRoll,
                    b.halfX, b.halfY, b.halfZ,
                    v.x, v.y, v.z, b.impactEnergy,
                    b.cutoutMode
                ));
                count++;
            }
            Files.writeString(
                bodiesPosePath,
                sb.toString(),
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING
            );
        } catch (Throwable ignored) {}
    }

    public int getActiveBodyCount() {
        return activeBodies.size();
    }

    @Override
    public void tick(float dt, int systemIndex, @Nonnull Store<EntityStore> store) {
        if (activeBodies.isEmpty() || dt <= 0.0f) return;

        double simTime = waveField.getSimulationTimeSeconds();
        SectionReader reader = new SectionReader(store.getExternalData().getWorld().getChunkStore());
        double globalSeaY = waveField.getSeaLevelSurfaceY();
        Vector3d tmpOffset = new Vector3d();

        Iterator<ActiveBody> it = activeBodies.iterator();
        while (it.hasNext()) {
            ActiveBody body = it.next();
            boolean anyValid = false;
            for (Ref<EntityStore> r : body.blockRefs) {
                if (r.isValid()) { anyValid = true; break; }
            }
            if (!anyValid) {
                activeBodies.remove(body);
                continue;
            }

            Vector3d com = body.state.pos;
            FluidSurfaceProbe.SurfaceInfo surface = FluidSurfaceProbe.findSurface(
                reader, MathUtil.floor(com.x), MathUtil.floor(com.y), MathUtil.floor(com.z)
            );
            double baseY;
            if (surface.found()) {
                baseY = surface.baseSurfaceY();
            } else if (globalSeaY > -9000.0) {
                baseY = globalSeaY;
            } else {
                // Still simulate pure gravity in air even if far above/away from detected ocean!
                baseY = -9999.0;
            }

            double shoreNorm = (waveField.getSeaState() == SeaState.OFF || baseY < -9000.0)
                ? 0.0
                : shorelineSdf.sampleShoreNorm(com.x, com.z);

            body.prevPos.set(body.state.pos);
            body.prevRot.set(body.state.rot);

            // Check live helm pilot (via native [F] MountInteraction OR /water helm) & WASD sailing controls
            VoxelRigidBodyPhysics.DriveControl driveCtrl = VoxelRigidBodyPhysics.DriveControl.NONE;
            if (body.cutoutMode > 1.5) {
                boolean piloted = false;
                if (body.helmBlockRef != null && body.helmBlockRef.isValid() && mountedByType != null) {
                    MountedByComponent mountedBy = store.getComponent(body.helmBlockRef, mountedByType);
                    if (mountedBy != null && !mountedBy.getPassengers().isEmpty()) {
                        piloted = true;
                        body.pilotRef = mountedBy.getPassengers().get(0);
                    }
                }
                if (!piloted && body.pilotRef != null && mountedType != null) {
                    if (body.pilotRef.isValid() && body.helmBlockRef != null && body.helmBlockRef.isValid()) {
                        MountedComponent mc = store.getComponent(body.pilotRef, mountedType);
                        if (mc != null && body.helmBlockRef.equals(mc.getMountedToEntity())) {
                            piloted = true;
                        } else {
                            body.pilotRef = null;
                        }
                    } else {
                        body.pilotRef = null;
                    }
                }
                if (piloted) {
                    pollClientPilotKeys();
                    double throttle = (keyW ? 1.0 : 0.0) - (keyS ? 1.0 : 0.0);
                    double steer = (keyD ? 1.0 : 0.0) - (keyA ? 1.0 : 0.0);
                    driveCtrl = new VoxelRigidBodyPhysics.DriveControl(throttle, steer, keyShift && keyW, true);
                } else {
                    driveCtrl = new VoxelRigidBodyPhysics.DriveControl(0.0, 0.0, false, true);
                }
            }

            VoxelRigidBodyPhysics.StepStats stats = VoxelRigidBodyPhysics.step(
                body.shape, body.state, baseY, simTime, shoreNorm, waveField, dt, driveCtrl
            );
            body.lastPitch = stats.pitchRad();
            body.lastYaw = stats.yawRad();
            body.lastRoll = stats.rollRad();

            // Horizontal terrain / beach collision guard for sailing hulls so the sloop bounces off islands
            if (body.cutoutMode > 1.5) {
                Vector3d bowDir = new Vector3d(0.0, 0.0, 1.0);
                body.state.rot.transform(bowDir);
                double bLen = Math.hypot(bowDir.x, bowDir.z);
                double fx = (bLen > 1e-4) ? (bowDir.x / bLen) : 0.0;
                double fz = (bLen > 1e-4) ? (bowDir.z / bLen) : 1.0;
                double rx = -fz, rz = fx;
                double[][] probes = {
                    { fx * 6.5, fz * 6.5 },
                    { fx * 3.5 + rx * 2.8, fz * 3.5 + rz * 2.8 },
                    { fx * 3.5 - rx * 2.8, fz * 3.5 - rz * 2.8 },
                    { -fx * 6.5, -fz * 6.5 }
                };
                int probeY = MathUtil.floor(com.y + 0.2);
                for (double[] pr : probes) {
                    int px = MathUtil.floor(com.x + pr[0]);
                    int pz = MathUtil.floor(com.z + pr[1]);
                    if (reader.hasStorageInMemory(px, probeY, pz) && reader.getBlock(px, probeY, pz) != 0) {
                        double pLen = Math.hypot(pr[0], pr[1]);
                        double nx = -pr[0] / pLen;
                        double nz = -pr[1] / pLen;
                        com.x = body.prevPos.x + nx * 0.15;
                        com.z = body.prevPos.z + nz * 0.15;
                        double vn = body.state.vel.x * nx + body.state.vel.z * nz;
                        if (vn < 0.0) {
                            body.state.vel.x -= 1.35 * vn * nx;
                            body.state.vel.z -= 1.35 * vn * nz;
                        }
                        break;
                    }
                }
            }

            // Compute bucking / wave-slam / splashdown impact energy [0..1] for GPU foam & splashes
            double sub = stats.submergedFraction();
            double subRate = Math.max(0.0, (sub - body.prevSubFrac) / Math.max(dt, 0.01f));
            body.prevSubFrac = sub;
            double plungeImpact = (sub > 0.04) ? Math.max(0.0, -body.state.vel.y - 0.65) * 0.30 : 0.0;
            double slapImpact = (sub > 0.05 && sub < 0.92)
                ? (subRate * 0.55 + body.state.angVel.length() * body.shape.boundingRadius * 0.16)
                : 0.0;
            double instantImpact = Math.clamp(plungeImpact + slapImpact, 0.0, 1.0);
            body.impactEnergy = Math.max(instantImpact, body.impactEnergy * Math.exp(-2.8 * dt));

            // Prevent falling through solid ground / seafloor
            int bx = MathUtil.floor(com.x);
            int bz = MathUtil.floor(com.z);
            int floorCheckY = MathUtil.floor(com.y - 1.5);
            boolean hitFloor = false;
            if (reader.hasStorageInMemory(bx, floorCheckY, bz) && reader.getBlock(bx, floorCheckY, bz) != 0) {
                double minY = floorCheckY + 2.5;
                if (com.y < minY) {
                    com.y = minY;
                    if (body.state.vel.y < 0.0) body.state.vel.y = 0.0;
                    body.state.vel.x *= 0.85;
                    body.state.vel.z *= 0.85;
                    hitFloor = true;
                }
            }

            // Sync all visual BlockEntities to exact world positions + Hytale YXZ rotation
            int count = body.visualCells.size();
            for (int i = 0; i < count; i++) {
                Ref<EntityStore> ref = body.blockRefs.get(i);
                if (!ref.isValid()) continue;
                TransformComponent tc = store.getComponent(ref, transformType);
                if (tc == null) continue;

                VoxelRigidBodyPhysics.VoxelCell cell = body.visualCells.get(i);
                tmpOffset.set(cell.lx(), cell.ly(), cell.lz());
                body.state.rot.transform(tmpOffset);

                tc.getPosition().set(com.x + tmpOffset.x, com.y + tmpOffset.y, com.z + tmpOffset.z);
                tc.getRotation().set(stats.pitchRad(), stats.yawRad(), stats.rollRad());
            }
        }

        long syncNow = System.currentTimeMillis();
        if (syncNow - lastBodySyncMs >= 25L) {
            lastBodySyncMs = syncNow;
            syncBodiesFile();
        }
    }
}
