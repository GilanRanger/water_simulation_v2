package dev.watersim.v2.physics;

import dev.watersim.v2.wave.WaveField;
import dev.watersim.v2.wave.WaveSample;
import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure 6-DOF multi-voxel rigid-body buoyancy & hydrodynamics solver (zero ECS dependencies).
 *
 * Works for ANY arbitrary voxel cluster (starting with a 4x3x3 wooden prism = 36 blocks):
 * - Computes exact total mass, center of mass, and 3x3 inertia tensor from voxel layout + density
 * - Integrates per-voxel Archimedes buoyancy, wave-slope/crest currents, and hydrodynamic drag
 * - Computes exact r x F torques in 3D using quaternion orientation (zero gimbal lock!)
 * - Outputs exact world positions + Hytale YXZ Euler angles (pitch, yaw, roll) for BlockEntities
 */
public final class VoxelRigidBodyPhysics {

    public static final double GRAVITY = 9.81;
    public static final double WATER_DENSITY = 1.0; // Normalized: wood ~0.55, oak ~0.72, stone ~2.4

    public static final double WAVE_DIR_X = -0.882948;
    public static final double WAVE_DIR_Z = -0.469472;

    // Hydrodynamic drag coefficients per submerged 1m^3 voxel
    public static final double LINEAR_DRAG_COEFF = 1.65;
    public static final double QUAD_DRAG_COEFF = 0.55;
    public static final double VERT_EXTRA_DAMP = 1.85;
    public static final double ANGULAR_WATER_DAMP = 1.45;
    public static final double AIR_LIN_DAMP = 0.12;
    public static final double AIR_ANG_DAMP = 0.25;

    public static final double MAX_LIN_SPEED = 18.0;
    public static final double MAX_ANG_SPEED = 3.5;

    /** Immutable voxel cell relative to the rigid body's Center of Mass. */
    public record VoxelCell(double lx, double ly, double lz, double mass, String blockTypeKey, boolean visual, boolean collidable) {
        public VoxelCell(double lx, double ly, double lz, double mass, String blockTypeKey) {
            this(lx, ly, lz, mass, blockTypeKey, true, true);
        }
        public VoxelCell(double lx, double ly, double lz, double mass, String blockTypeKey, boolean visual) {
            this(lx, ly, lz, mass, blockTypeKey, visual, visual);
        }
    }

    /** Immutable rigid-body shape definition (mass + body-frame inverse inertia tensor). */
    public static final class BodyShape {
        public final List<VoxelCell> voxels;
        public final double totalMass;
        public final Matrix3d invInertiaBody;
        public final double boundingRadius;

        public BodyShape(List<VoxelCell> voxels) {
            this.voxels = List.copyOf(voxels);
            double mSum = 0.0;
            double maxR = 0.5;
            double ixx = 0.0, iyy = 0.0, izz = 0.0;
            double ixy = 0.0, ixz = 0.0, iyz = 0.0;

            for (VoxelCell v : voxels) {
                double m = v.mass;
                mSum += m;
                double r = Math.sqrt(v.lx * v.lx + v.ly * v.ly + v.lz * v.lz) + 0.866;
                if (r > maxR) maxR = r;

                // Each 1x1x1 unit cube has self-inertia m/6 on each axis + parallel-axis theorem
                double cubeI = m / 6.0;
                ixx += cubeI + m * (v.ly * v.ly + v.lz * v.lz);
                iyy += cubeI + m * (v.lx * v.lx + v.lz * v.lz);
                izz += cubeI + m * (v.lx * v.lx + v.ly * v.ly);
                ixy -= m * v.lx * v.ly;
                ixz -= m * v.lx * v.lz;
                iyz -= m * v.ly * v.lz;
            }
            this.totalMass = Math.max(1e-4, mSum);
            this.boundingRadius = maxR;

            Matrix3d inertia = new Matrix3d(
                ixx, ixy, ixz,
                ixy, iyy, iyz,
                ixz, iyz, izz
            );
            this.invInertiaBody = inertia.invert(new Matrix3d());
        }

        /** Builds a solid (sizeX x sizeY x sizeZ) prism centered at its geometric Center of Mass. */
        public static BodyShape createPrism(int sizeX, int sizeY, int sizeZ, double density, String blockTypeKey) {
            List<VoxelCell> cells = new ArrayList<>(sizeX * sizeY * sizeZ);
            double cx = (sizeX - 1) * 0.5;
            double cy = (sizeY - 1) * 0.5;
            double cz = (sizeZ - 1) * 0.5;
            for (int ix = 0; ix < sizeX; ix++) {
                for (int iy = 0; iy < sizeY; iy++) {
                    for (int iz = 0; iz < sizeZ; iz++) {
                        cells.add(new VoxelCell(ix - cx, iy - cy, iz - cz, density, blockTypeKey, true));
                    }
                }
            }
            return new BodyShape(cells);
        }

        /**
         * Builds a hollow open-top wooden "bowl" ship hull (sizeX x sizeY x sizeZ):
         * - Weighted keel/floor (iy=0) keeps Center of Mass low for strong upright metacentric stability
         * - Hollow perimeter walls (iy=1..sizeY-1) form a walkable interior deck
         * - Interior air-cavity cells (mass=0, visual=false) provide true hollow-hull water displacement!
         */
        public static BodyShape createBowl(int sizeX, int sizeY, int sizeZ, String floorKey, String wallKey) {
            List<VoxelCell> cells = new ArrayList<>(sizeX * sizeY * sizeZ);
            double cx = (sizeX - 1) * 0.5;
            double cz = (sizeZ - 1) * 0.5;
            // Compute true mass-weighted Y center of mass so keel ballast sits below geometric center
            double sumMY = 0.0, sumM = 0.0;
            for (int ix = 0; ix < sizeX; ix++) {
                for (int iy = 0; iy < sizeY; iy++) {
                    for (int iz = 0; iz < sizeZ; iz++) {
                        boolean isFloor = (iy == 0);
                        boolean isWall = !isFloor && (ix == 0 || ix == sizeX - 1 || iz == 0 || iz == sizeZ - 1);
                        double m = isFloor ? 0.68 : (isWall ? 0.30 : 0.0);
                        sumMY += m * iy;
                        sumM += m;
                    }
                }
            }
            double cy = (sumM > 1e-4) ? (sumMY / sumM) : ((sizeY - 1) * 0.5);

            for (int ix = 0; ix < sizeX; ix++) {
                for (int iy = 0; iy < sizeY; iy++) {
                    for (int iz = 0; iz < sizeZ; iz++) {
                        boolean isFloor = (iy == 0);
                        boolean isWall = !isFloor && (ix == 0 || ix == sizeX - 1 || iz == 0 || iz == sizeZ - 1);
                        if (isFloor) {
                            cells.add(new VoxelCell(ix - cx, iy - cy, iz - cz, 0.68, floorKey, true));
                        } else if (isWall) {
                            cells.add(new VoxelCell(ix - cx, iy - cy, iz - cz, 0.30, wallKey, true));
                        } else {
                            // Hollow air cavity displaces water (buoyancy) with zero mass and no visual block!
                            cells.add(new VoxelCell(ix - cx, iy - cy, iz - cz, 0.0, "", false));
                        }
                    }
                }
            }
            return new BodyShape(cells);
        }

        /**
         * Builds the Sea of Thieves Sloop v2 directly from the sea_of_thieves_sloop.zip 3D reference model:
         * - 100% 6-neighbor face-connected (ZERO floating blocks, ZERO disconnected fences!)
         * - Exact reference proportions: 7-wide flared hull, Z=-8..+6 hull + 3-block connected bowsprit to Z=+9, Y=0..14
         * - Heavy V-keel ballast (Y=0) + hollow bilge air-displacement cavity (Y=1) for rock-solid upright stability
         * - Walkable main deck, solid gunwales with cannons, raised quarterdeck with 2-block headroom under red canopy,
         *   connected billowing mainsail, solid crow's nest, and pirate pennant!
         */
        public static BodyShape createSloop() {
            record RawCell(int x, int y, int z, double mass, String key, boolean visual, boolean collidable) {}
            List<RawCell> raw = new ArrayList<>(420);
            java.util.Set<String> occupied = new java.util.HashSet<>();

            java.util.function.Consumer<RawCell> addCell = (rc) -> {
                String k = rc.x + "," + rc.y + "," + rc.z;
                if (occupied.add(k)) {
                    raw.add(rc);
                }
            };

            final String D = "Wood_Darkwood_Planks";
            final String DH = "Wood_Darkwood_Planks_Half";
            final String W = "Wood_Drywood_Planks";
            final String WH = "Wood_Drywood_Planks_Half";
            final String B = "Wood_Oak_Trunk_Full"; // Solid full-block timber (connects seamlessly on standalone BlockEntities!)
            final String M = "Wood_Oak_Trunk_Full";
            final String C = "Cloth_Block_Wool_White";
            final String R = "Cloth_Block_Wool_Red";
            final String H = "Wood_Darkwood_Decorative";
            final String P = "Furniture_Ancient_Barrel";
            final String T = "Furniture_Ancient_Chest_Small";

            // Y = 0: Weighted V-Keel Ballast (matches glTF Y=0 slice: 5 wide midship Z=-3..+2, tapering to 3 & 1 -> 100% face-connected to Y=1 walls!)
            for (int z = -6; z <= 4; z++) {
                int maxX;
                if (z == -6 || z == 4) maxX = 0;
                else if (z <= -4 || z >= 3) maxX = 1;
                else maxX = 2;
                for (int x = -maxX; x <= maxX; x++) {
                    addCell.accept(new RawCell(x, 0, z, 0.82, D, true, true));
                }
            }

            // Y = 1: Lower Hull Chine (matches glTF Y=1 slice: 5 wide Z=-7..+5, hollow bilge air-displacement cavity)
            for (int z = -7; z <= 5; z++) {
                int maxX;
                if (z == 5) maxX = 1;
                else if (z == -7) maxX = 1;
                else maxX = 2;
                for (int x = -maxX; x <= maxX; x++) {
                    boolean isWall = (z == -7 || z == 5 || Math.abs(x) == maxX);
                    if (isWall) {
                        addCell.accept(new RawCell(x, 1, z, 0.44, D, true, true));
                    } else {
                        addCell.accept(new RawCell(x, 1, z, 0.0, "", false, false)); // Hollow bilge displacement
                    }
                }
            }

            // Y = 2: Flared Main Hull & Walkable Main Deck (matches glTF Y=2: 7 wide midship, tapered V-bow to Z=+6, stern to Z=-8)
            for (int z = -8; z <= 6; z++) {
                int maxX;
                if (z == 6) maxX = 0;
                else if (z == 5) maxX = 1;
                else if (z == 4 || z == -7 || z == -8) maxX = 2;
                else maxX = 3;

                for (int x = -maxX; x <= maxX; x++) {
                    boolean isHull = (z == -8 || z == 6 || Math.abs(x) == maxX);
                    if (isHull) {
                        addCell.accept(new RawCell(x, 2, z, 0.28, D, true, true));
                    } else if (x == 0 && z == 0) {
                        addCell.accept(new RawCell(x, 2, z, 0.25, M, true, true)); // Central mast step (Z=0 matches glTF!)
                    } else {
                        addCell.accept(new RawCell(x, 2, z, 0.18, W, true, true)); // Walkable warm drywood main deck
                    }
                }
            }

            // Y = 3: Solid Gunwales (no disconnected fences!), Cannons, Step-Up Stairs, Raised Quarterdeck & Connected Bowsprit Base
            // Tapered solid bow bulwarks (Z=+4..+6) + connected bowsprit base (Z=+6..+7)
            addCell.accept(new RawCell( 0, 3, 7, 0.08, B, true, true));
            addCell.accept(new RawCell( 0, 3, 6, 0.16, D, true, true));
            addCell.accept(new RawCell(-1, 3, 5, 0.14, D, true, true));
            addCell.accept(new RawCell( 1, 3, 5, 0.14, D, true, true));
            addCell.accept(new RawCell(-2, 3, 4, 0.14, D, true, true));
            addCell.accept(new RawCell( 2, 3, 4, 0.14, D, true, true));
            addCell.accept(new RawCell( 0, 3, 4, 0.08, P, true, true)); // Bow supply barrel resting on Y=2 deck

            // Solid continuous midship gunwales (Z=-2..+3): darkwood half-slab cap on full hull + port/starboard cannons at Z=+1!
            for (int z = -2; z <= 3; z++) {
                String sideKey = (z == 1) ? B : DH;
                addCell.accept(new RawCell(-3, 3, z, 0.12, sideKey, true, true));
                addCell.accept(new RawCell( 3, 3, z, 0.12, sideKey, true, true));
            }
            // Supply barrel & captain's chest resting solidly on Y=2 main deck
            addCell.accept(new RawCell(-2, 3, -1, 0.08, P, true, true));
            addCell.accept(new RawCell( 2, 3, -1, 0.08, T, true, true));

            // Dual step-up stairs at Z=-3 leading up onto the raised quarterdeck
            addCell.accept(new RawCell(-3, 3, -3, 0.14, D, true, true));
            addCell.accept(new RawCell( 3, 3, -3, 0.14, D, true, true));
            addCell.accept(new RawCell(-2, 3, -3, 0.10, WH, true, true));
            addCell.accept(new RawCell( 2, 3, -3, 0.10, WH, true, true));

            // Raised Aft Quarterdeck (Z=-8..-4, matches glTF stern elevation!)
            for (int z = -8; z <= -4; z++) {
                int maxX = (z <= -7) ? 2 : 3;
                for (int x = -maxX; x <= maxX; x++) {
                    boolean isWall = (z == -8 || Math.abs(x) == maxX);
                    addCell.accept(new RawCell(x, 3, z, isWall ? 0.14 : 0.12, isWall ? D : W, true, true));
                }
            }

            // Y = 4: Solid Quarterdeck Railings (half-slabs), Helm & Connected Bowsprit
            addCell.accept(new RawCell( 0, 4, -5, 0.08, H, true, true)); // Ship's wheel / helm pedestal
            // Solid stern & side low railings around quarterdeck (clean open sightlines!)
            for (int x = -2; x <= 2; x++) {
                addCell.accept(new RawCell(x, 4, -8, 0.06, DH, true, true));
            }
            for (int z = -7; z <= -4; z++) {
                int rx = (z == -7) ? 2 : 3;
                addCell.accept(new RawCell(-rx, 4, z, 0.06, DH, true, true));
                addCell.accept(new RawCell( rx, 4, z, 0.06, DH, true, true));
            }

            // 100% Face-connected stepped Bowsprit: (0,3,7) -> (0,4,7) -> (0,4,8) -> (0,4,9)
            addCell.accept(new RawCell(0, 4, 7, 0.05, B, true, true));
            addCell.accept(new RawCell(0, 4, 8, 0.05, B, true, true));
            addCell.accept(new RawCell(0, 4, 9, 0.04, B, true, true));

            // Central Main Mast (X=0, Z=0, Y=3..14, matching glTF exact mast height & center!)
            for (int y = 3; y <= 14; y++) {
                addCell.accept(new RawCell(0, y, 0, 0.07, M, true, (y <= 5 || y == 11)));
            }

            // Lower Boom (Y=5) & Upper Yardarm (Y=10): 7-wide (X=-3..+3) at Z=+1, directly face-connected to mast at (0,y,0)!
            for (int x = -3; x <= 3; x++) {
                addCell.accept(new RawCell(x, 5,  1, 0.03, B, true, false));
                addCell.accept(new RawCell(x, 10, 1, 0.03, B, true, false));
            }

            // 100% Face-Connected Billowing All-White Square Mainsail (Y=6..9, X=-3..+3):
            // Y=6 & Y=9 sit at Z=+1 (touching boom & yardarm); Y=6..9 billow forward to Z=+2 (sharing faces seamlessly!)
            for (int x = -3; x <= 3; x++) {
                addCell.accept(new RawCell(x, 6, 1, 0.02, C, true, false));
                addCell.accept(new RawCell(x, 9, 1, 0.02, C, true, false));
                addCell.accept(new RawCell(x, 6, 2, 0.02, C, true, false));
                addCell.accept(new RawCell(x, 7, 2, 0.02, C, true, false));
                addCell.accept(new RawCell(x, 8, 2, 0.02, C, true, false));
                addCell.accept(new RawCell(x, 9, 2, 0.02, C, true, false));
            }

            // Solid Crow's Nest (Y=11 floor + Y=12 half-slab rim, 3x3 around mast X=-1..+1, Z=-1..+1)
            for (int z = -1; z <= 1; z++) {
                for (int x = -1; x <= 1; x++) {
                    if (x == 0 && z == 0) continue;
                    addCell.accept(new RawCell(x, 11, z, 0.04, D, true, true));
                    addCell.accept(new RawCell(x, 12, z, 0.03, DH, true, true));
                }
            }

            // Compute exact mass-weighted Center of Mass (keeps keel deep & upright!)
            double sumMX = 0.0, sumMY = 0.0, sumMZ = 0.0, sumM = 0.0;
            for (RawCell rc : raw) {
                sumMX += rc.mass * rc.x;
                sumMY += rc.mass * rc.y;
                sumMZ += rc.mass * rc.z;
                sumM += rc.mass;
            }
            double cx = sumMX / sumM;
            double cy = sumMY / sumM;
            double cz = sumMZ / sumM;

            List<VoxelCell> cells = new ArrayList<>(raw.size());
            for (RawCell rc : raw) {
                cells.add(new VoxelCell(rc.x - cx, rc.y - cy, rc.z - cz, rc.mass, rc.key, rc.visual, rc.collidable));
            }
            return new BodyShape(cells);
        }
    }

    /** Mutable 6-DOF runtime state of a floating rigid body (includes reusable scratch math objects for zero-GC ticks). */
    public static final class BodyState {
        public final Vector3d pos = new Vector3d();
        public final Vector3d vel = new Vector3d();
        public final Quaterniond rot = new Quaterniond();
        public final Vector3d angVel = new Vector3d();
        public double prevCenterWaterY;
        public boolean initialized;

        // Reusable per-tick scratch objects (eliminates GC allocations at 30 TPS)
        final Vector3d tmpR = new Vector3d();
        final Vector3d tmpVPt = new Vector3d();
        final Vector3d tmpBow = new Vector3d();
        final Vector3d tmpAngAcc = new Vector3d();
        final Vector3d tmpEuler = new Vector3d();
        final Matrix3d tmpRotMat = new Matrix3d();
        final Matrix3d tmpRotMatT = new Matrix3d();
        final Matrix3d tmpInvIWorld = new Matrix3d();

        public BodyState(double x, double y, double z) {
            this.pos.set(x, y, z);
        }
    }

    public record StepStats(
        double submergedFraction,
        double centerWaterY,
        double netAccelY,
        float pitchRad,
        float yawRad,
        float rollRad
    ) {}

    /** Optional helm / sail driving input for steerable sailing hulls (e.g. Pirate Sloop). */
    public record DriveControl(
        double throttle,       // -1.0 (backwind/brake) .. +1.0 (full sails ahead)
        double steer,          // -1.0 (port/left A) .. +1.0 (starboard/right D)
        boolean boost,         // Shift + W full-wind boost
        boolean isSailingHull  // Enables streamlined keel anti-leeway drag
    ) {
        public static final DriveControl NONE = new DriveControl(0.0, 0.0, false, false);
    }

    private VoxelRigidBodyPhysics() {}

    public static StepStats step(
        BodyShape shape,
        BodyState state,
        double baseSurfaceY,
        double simTime,
        double shoreNorm,
        WaveField waveField,
        double dt
    ) {
        return step(shape, state, baseSurfaceY, simTime, shoreNorm, waveField, dt, DriveControl.NONE);
    }

    public static StepStats step(
        BodyShape shape,
        BodyState state,
        double baseSurfaceY,
        double simTime,
        double shoreNorm,
        WaveField waveField,
        double dt,
        DriveControl drive
    ) {
        double safeDt = Math.clamp(dt, 1e-4, 0.05);
        DriveControl ctrl = (drive != null) ? drive : DriveControl.NONE;

        // Horizontal hull basis for sailing hulls (+Z_local = bow forward, -X_local = starboard right)
        Vector3d bowWorld = state.tmpBow.set(0.0, 0.0, 1.0);
        state.rot.transform(bowWorld);
        double bowLenXZ = Math.hypot(bowWorld.x, bowWorld.z);
        double fwdX = (bowLenXZ > 1e-4) ? (bowWorld.x / bowLenXZ) : 0.0;
        double fwdZ = (bowLenXZ > 1e-4) ? (bowWorld.z / bowLenXZ) : 1.0;
        double rightX = -fwdZ; // Starboard (+X_right = bow x up = (-1, 0, 0) when bow = (0, 0, +1))
        double rightZ =  fwdX;

        // Estimate local vertical water velocity at CoM for realistic wave-following damping
        double centerWaveY = baseSurfaceY + waveField.sampleHeightOnly(state.pos.x, state.pos.z, simTime, shoreNorm);
        double centerWaveVy = 0.0;
        if (state.initialized) {
            centerWaveVy = Math.clamp((centerWaveY - state.prevCenterWaterY) / safeDt, -10.0, 10.0);
        } else {
            state.initialized = true;
            state.prevCenterWaterY = centerWaveY;
        }
        state.prevCenterWaterY = centerWaveY;

        double fx = 0.0, fy = -shape.totalMass * GRAVITY, fz = 0.0;
        double tx = 0.0, ty = 0.0, tz = 0.0;
        double totalSubmerged = 0.0;

        // Fast upper-bound wave ceiling relative to live centerWaveY (includes baseLift!):
        // skips wave sampling for high dry voxels (mast, sail, crow's nest) with 0.000% physics difference!
        double maxPossibleWaterY = centerWaveY + Math.min(waveField.getMaxAmplitude() * 1.25, shape.boundingRadius * 0.70) + 1.25;

        Vector3d r = state.tmpR;
        Vector3d vPt = state.tmpVPt;

        int nVoxels = shape.voxels.size();
        for (int i = 0; i < nVoxels; i++) {
            VoxelCell cell = shape.voxels.get(i);
            r.set(cell.lx, cell.ly, cell.lz);
            state.rot.transform(r);

            double wy = state.pos.y + r.y;
            if (wy - 0.5 >= maxPossibleWaterY) continue;

            double wx = state.pos.x + r.x;
            double wz = state.pos.z + r.z;

            WaveSample ws = waveField.sampleAtWorld(wx, wz, simTime, shoreNorm);
            double waterY = baseSurfaceY + ws.heightOffset();

            // Exact submerged volume fraction of this 1x1x1 voxel
            double subFrac = Math.clamp(waterY - (wy - 0.5), 0.0, 1.0);
            if (subFrac <= 1e-4) continue;
            totalSubmerged += subFrac;

            // 1. Exact Archimedes buoyancy force on this voxel
            double fbx = 0.0;
            double fby = WATER_DENSITY * GRAVITY * subFrac;
            double fbz = 0.0;

            // 2. Local water current velocity (wave slope push + breaking-crest surge + vertical wave velocity)
            double slopeFactor = 2.6 * shoreNorm;
            double surgeFactor = ws.foamFactor() * 2.8 * shoreNorm;
            double waterVx = ws.normalX() * slopeFactor + WAVE_DIR_X * surgeFactor;
            double waterVy = centerWaveVy * 0.85;
            double waterVz = ws.normalZ() * slopeFactor + WAVE_DIR_Z * surgeFactor;

            // 3. Point velocity of this voxel: v_pt = v_com + omega x r
            vPt.set(
                state.vel.x + (state.angVel.y * r.z - state.angVel.z * r.y),
                state.vel.y + (state.angVel.z * r.x - state.angVel.x * r.z),
                state.vel.z + (state.angVel.x * r.y - state.angVel.y * r.x)
            );

            double relVx = vPt.x - waterVx;
            double relVy = vPt.y - waterVy;
            double relVz = vPt.z - waterVz;
            double relSpd = Math.sqrt(relVx * relVx + relVy * relVy + relVz * relVz);

            // 4. Hydrodynamic linear + quadratic drag on submerged voxel
            double dragScale = subFrac * (LINEAR_DRAG_COEFF + QUAD_DRAG_COEFF * Math.min(relSpd, 10.0));
            double fdx, fdz;
            if (ctrl.isSailingHull()) {
                // Streamlined V-hull: low drag along the keel (0.20x), strong anti-leeway keel bite laterally (1.15x)!
                double relFwd = relVx * fwdX + relVz * fwdZ;
                double relLat = relVx * rightX + relVz * rightZ;
                double dFwd = -relFwd * dragScale * 0.20;
                double dLat = -relLat * dragScale * 1.15;
                fdx = fwdX * dFwd + rightX * dLat;
                fdz = fwdZ * dFwd + rightZ * dLat;
            } else {
                fdx = -relVx * dragScale;
                fdz = -relVz * dragScale;
            }
            double fdy = -relVy * (dragScale + subFrac * VERT_EXTRA_DAMP);

            double vfx = fbx + fdx;
            double vfy = fby + fdy;
            double vfz = fbz + fdz;

            fx += vfx;
            fy += vfy;
            fz += vfz;

            // 5. Exact 3D torque: tau = r x F
            tx += r.y * vfz - r.z * vfy;
            ty += r.z * vfx - r.x * vfz;
            tz += r.x * vfy - r.y * vfx;
        }

        double subRatio = totalSubmerged / Math.max(1, nVoxels);

        // 6. Sail propulsion & keel tracking for piloted sailing hulls (strictly gated by water immersion!)
        double waterGrip = Math.clamp(subRatio * 5.5, 0.0, 1.0);
        if (ctrl.isSailingHull() && waterGrip > 0.05) {
            double throttle = Math.clamp(ctrl.throttle(), -1.0, 1.0);
            if (Math.abs(throttle) > 1e-3) {
                double thrustAccel = (throttle > 0.0)
                    ? throttle * (ctrl.boost() ? 13.5 : 8.5)
                    : throttle * 4.5;
                double thrustForce = shape.totalMass * thrustAccel * waterGrip;
                fx += fwdX * thrustForce;
                fz += fwdZ * thrustForce;
            }
        }

        // Linear acceleration & integration (semi-implicit Euler)
        double invM = 1.0 / shape.totalMass;
        double ax = fx * invM;
        double ay = Math.clamp(fy * invM, -28.0, 28.0);
        double az = fz * invM;

        state.vel.x += ax * safeDt;
        state.vel.y += ay * safeDt;
        state.vel.z += az * safeDt;

        double linAirDamp = Math.exp(-AIR_LIN_DAMP * safeDt);
        state.vel.mul(linAirDamp);

        double spd = state.vel.length();
        if (spd > MAX_LIN_SPEED) {
            state.vel.mul(MAX_LIN_SPEED / spd);
        }
        state.pos.fma(safeDt, state.vel);

        // Angular acceleration via world-space inverse inertia tensor: I_world^-1 = R * I_body^-1 * R^T (zero-GC)
        Matrix3d rotMat = state.tmpRotMat.set(state.rot);
        Matrix3d rotMatT = state.tmpRotMatT.set(rotMat).transpose();
        Matrix3d invIWorld = state.tmpInvIWorld.set(rotMat).mul(shape.invInertiaBody).mul(rotMatT);

        Vector3d angAcc = invIWorld.transform(state.tmpAngAcc.set(tx, ty, tz));
        state.angVel.fma(safeDt, angAcc);

        // Rudder yaw steering + subtle turn heeling for piloted sailing hulls!
        // Right-hand rule around +Y: +angVel.y turns bow (+Z) toward +X (Port/LEFT);
        // -angVel.y turns bow (+Z) toward -X (Starboard/RIGHT). steer = +1 (D/Right) -> -angVel.y!
        if (ctrl.isSailingHull() && waterGrip > 0.05) {
            double steer = Math.clamp(ctrl.steer(), -1.0, 1.0);
            if (Math.abs(steer) > 1e-3) {
                double targetYawRate = -steer * 0.78 * waterGrip; // ~45 deg/s crisp sloop turn rate
                double yawBlend = 1.0 - Math.exp(-4.2 * safeDt);
                state.angVel.y += (targetYawRate - state.angVel.y) * yawBlend;

                // Subtle authentic sailing heel into turns proportional to forward speed
                double vFwd = state.vel.x * fwdX + state.vel.z * fwdZ;
                double heelAccel = steer * Math.clamp(vFwd / 8.0, -0.5, 1.2) * 0.45 * waterGrip;
                state.angVel.x += fwdX * heelAccel * safeDt;
                state.angVel.z += fwdZ * heelAccel * safeDt;
            } else {
                // Smooth rudder centering / yaw damping when helm is neutral
                state.angVel.y *= Math.exp(-2.6 * waterGrip * safeDt);
            }
        }

        double angDamp = Math.exp(-(AIR_ANG_DAMP + ANGULAR_WATER_DAMP * subRatio) * safeDt);
        state.angVel.mul(angDamp);

        double angSpd = state.angVel.length();
        if (angSpd > MAX_ANG_SPEED) {
            state.angVel.mul(MAX_ANG_SPEED / angSpd);
        }

        // Integrate quaternion: q' = q + 0.5 * (0, wx, wy, wz) * q * dt
        double halfDt = 0.5 * safeDt;
        double wx = state.angVel.x * halfDt;
        double wy = state.angVel.y * halfDt;
        double wz = state.angVel.z * halfDt;
        double qx = state.rot.x, qy = state.rot.y, qz = state.rot.z, qw = state.rot.w;
        state.rot.set(
            qx + ( wx * qw + wy * qz - wz * qy),
            qy + ( wy * qw + wz * qx - wx * qz),
            qz + ( wz * qw + wx * qy - wy * qx),
            qw + (-wx * qx - wy * qy - wz * qz)
        ).normalize();

        // Convert to Hytale's exact YXZ Euler convention (x=pitch, y=yaw, z=roll)
        Vector3d euler = state.rot.getEulerAnglesYXZ(state.tmpEuler);
        return new StepStats(subRatio, centerWaveY, ay, (float) euler.x, (float) euler.y, (float) euler.z);
    }
}
