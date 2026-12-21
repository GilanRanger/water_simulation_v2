package dev.watersim.v2.physics;

import dev.watersim.v2.wave.WaveField;
import dev.watersim.v2.wave.WaveSample;

/**
 * Pure 6-DOF rigid-body boat hull physics solver (zero ECS dependencies).
 * Shared 1:1 between BoatWaveBuoyancySystem (in-game 30 TPS) and offline physics tests.
 *
 * Replaces kinematic Y-snapping with:
 * - True vertical velocity (vy) + gravity + capped Archimedes submergence buoyancy + water-velocity damping
 * - Full 2D horizontal velocity (vx, vz) with anisotropic keel drag (low forward drag, high lateral keel drag)
 * - Wave-slope gravity surfing/trough-sliding + bounded crest-surge push (non-circular, never spins!)
 * - Gentle wave yaw weathervaning (with 3-4x stronger pilot rudder authority when driven)
 * - 2nd-order damped spring pitch & roll with subtle sprint bow-lift and turn banking
 */
public final class BoatHullPhysics {

    // JONSWAP storm wave travel direction (-k for 28 deg wind, matches GPU spray & FFT)
    public static final double WAVE_DIR_X = -0.882948;
    public static final double WAVE_DIR_Z = -0.469472;

    public static final double GRAVITY = 9.81;
    public static final double HULL_AIR_GRAVITY = 16.5;      // Weighty drop off steep storm crests (no moon-gravity floating!)
    public static final double BUOYANCY_SPRING_K = 30.0;     // Crisp wooden-hull Archimedes restoring force
    public static final double MAX_NET_UP_ACCEL = 22.0;      // Smoothly caps upward acceleration on giant crests
    public static final double VERT_WATER_DAMPING = 10.5;    // Smoothly tracks local wave vertical velocity (zero bounce!)
    public static final double MAX_CREST_LAUNCH_VY = 1.6;    // Prevents sky-flinging when cresting off a wave peak!
    public static final double MAX_UP_VY = 14.5;             // Rides up head-on storm wave faces without burying the hull
    public static final double MAX_DOWN_VY = -16.0;
    public static final double MAX_VERT_ACCEL = 34.0;        // Comfort cap on vertical acceleration

    public static final double SLOPE_SLIDE_FWD_GAIN = 0.52;  // Downhill surfing & trough sliding
    public static final double SLOPE_SLIDE_LAT_GAIN = 0.36;  // Broadside wave shove
    public static final double CREST_SURGE_ACCEL = 2.6;      // Breaking crest forward shove (m/s^2)

    public static final double KEEL_FWD_DRAG_ACTIVE = 1.45;  // Low drag while rowing/drifting
    public static final double KEEL_FWD_DRAG_IDLE_PILOT = 2.35; // Clean stop when pilot releases W/S
    public static final double KEEL_LAT_DRAG = 4.60;         // Strong keel prevents hockey-puck sliding

    public static final double SAIL_MAX_SPEED = 9.5;
    public static final double SAIL_SPRINT_SPEED = 13.5;
    public static final double SAIL_REVERSE_SPEED = 3.8;
    public static final double SAIL_THRUST_ACCEL = 15.0;     // Authoritative rowing/sailing acceleration

    public static final double RUDDER_TURN_RATE = 1.85;      // rad/s target turn rate
    public static final double RUDDER_RESPONSE = 12.0;       // Stiff rudder tracking
    public static final double YAW_WATER_DAMPING = 3.2;

    public static final double PITCH_SPRING_K = 26.0;
    public static final double PITCH_DAMPING_C = 7.4;
    public static final double ROLL_SPRING_K = 24.0;
    public static final double ROLL_DAMPING_C = 6.4;

    public static final float MAX_PITCH_RAD = (float) Math.toRadians(28.0);
    public static final float MAX_ROLL_RAD = (float) Math.toRadians(32.0);

    public static final class HullState {
        public double vx, vy, vz;
        public double yawVel, pitchVel, rollVel;
        public double prevTargetSurfaceY;
        public boolean initialized;
    }

    public record StepResult(
        double dx,
        double dy,
        double dz,
        float newYaw,
        float newPitch,
        float newRoll,
        double avgWaveOffset,
        double targetPosY,
        double submergence,
        double forwardSpeed,
        double lateralSpeed,
        double verticalAccel
    ) {}

    private BoatHullPhysics() {}

    public static StepResult step(
        HullState st,
        double posX,
        double posY,
        double posZ,
        float yaw,
        float pitch,
        float roll,
        double halfLength,
        double halfBeam,
        double draftOffset,
        double baseSurfaceY,
        double simTime,
        double shoreNorm,
        WaveField waveField,
        boolean piloted,
        double throttle,
        double steer,
        boolean sprint,
        double dt
    ) {
        double safeDt = Math.clamp(dt, 1e-4, 0.06);

        // Exact Hytale yaw -> forward/right basis (x = -sin(yaw), z = -cos(yaw))
        double fwdX = -Math.sin(yaw);
        double fwdZ = -Math.cos(yaw);
        double rightX = Math.cos(yaw);
        double rightZ = -Math.sin(yaw);

        // 1. 4-point hull sampling + center WaveSample for Jacobian crest surge
        double hBow = waveField.sampleHeightOnly(posX + fwdX * halfLength, posZ + fwdZ * halfLength, simTime, shoreNorm);
        double hStern = waveField.sampleHeightOnly(posX - fwdX * halfLength, posZ - fwdZ * halfLength, simTime, shoreNorm);
        double hStarboard = waveField.sampleHeightOnly(posX + rightX * halfBeam, posZ + rightZ * halfBeam, simTime, shoreNorm);
        double hPort = waveField.sampleHeightOnly(posX - rightX * halfBeam, posZ - rightZ * halfBeam, simTime, shoreNorm);
        WaveSample center = waveField.sampleAtWorld(posX, posZ, simTime, shoreNorm);

        double avgWaveOffset = 0.25 * (hBow + hStern + hStarboard + hPort);
        double targetSurfaceY = baseSurfaceY + avgWaveOffset;
        double targetPosY = targetSurfaceY - draftOffset;

        double waveVy = 0.0;
        if (st.initialized) {
            waveVy = Math.clamp((targetSurfaceY - st.prevTargetSurfaceY) / safeDt, -15.0, 15.0);
        } else {
            st.initialized = true;
            st.prevTargetSurfaceY = targetSurfaceY;
        }
        st.prevTargetSurfaceY = targetSurfaceY;

        // 2. Vertical Heave Dynamics (Wave-Following Buoyancy + Zero Crest Catapulting + Gravity Arc)
        // submergence > 0 = hull deeper than rest draft; submergence = 0 = exact equilibrium (inWater = 1.0)
        // submergence <= -0.85 = keel clears water (inWater = 0.0, pure ballistic gravity arc!)
        double submergence = targetPosY - posY;
        double inWater = Math.clamp((submergence + 1.15) / 1.15, 0.0, 1.0);

        // Crest rollover guard: as a wave peaks and starts dropping underneath the hull, water adhesion
        // prevents the boat from ski-jumping off the crest!
        if (submergence < 0.45 && st.vy > 0.0) {
            double maxCrestVy = Math.max(0.0, waveVy + 0.8);
            if (st.vy > maxCrestVy) {
                st.vy += (maxCrestVy - st.vy) * (1.0 - Math.exp(-22.0 * safeDt));
            }
        }

        double ay;
        if (inWater <= 0.001) {
            // Weighty hull gravity brings the boat cleanly back down onto the wave face after cresting
            ay = -HULL_AIR_GRAVITY;
            st.vy = (st.vy + ay * safeDt) * Math.exp(-0.20 * safeDt);
        } else {
            double rawSpring;
            if (submergence >= 0.0) {
                rawSpring = MAX_NET_UP_ACCEL * Math.tanh((BUOYANCY_SPRING_K * submergence) / MAX_NET_UP_ACCEL)
                          + Math.max(0.0, submergence - 0.75) * 18.0; // Reserve buoyancy keeps deck above wave face
            } else {
                // Smooth hydrodynamic wave-hugging pull near the crest so hull follows down-slope cleanly
                rawSpring = Math.max(-14.0, 16.0 * submergence);
            }
            double buoyancyNet = (GRAVITY + rawSpring) * inWater - GRAVITY;
            double relVy = st.vy - waveVy;
            double dampAy = -VERT_WATER_DAMPING * relVy * inWater;
            ay = Math.clamp(buoyancyNet + dampAy, -MAX_VERT_ACCEL, MAX_VERT_ACCEL);
            st.vy += ay * safeDt;
        }
        st.vy = Math.clamp(st.vy, MAX_DOWN_VY, MAX_UP_VY);

        // 3. Horizontal 2D Dynamics (Slope Surfing + Crest Surge + Pilot Thrust + Anisotropic Keel Drag)
        double slopeFwd = Math.clamp((hBow - hStern) / (2.0 * halfLength), -0.60, 0.60);
        double slopeRight = Math.clamp((hStarboard - hPort) / (2.0 * halfBeam), -0.60, 0.60);

        double aSlopeFwd = -GRAVITY * slopeFwd * SLOPE_SLIDE_FWD_GAIN;
        double aSlopeRight = -GRAVITY * slopeRight * SLOPE_SLIDE_LAT_GAIN;

        // Bounded crest surge in wave-travel direction (-k), gated by shoreNorm & inWater
        double steepMag = Math.hypot(slopeFwd, slopeRight);
        double surgeFactor = Math.clamp(center.foamFactor() * 0.75 + Math.max(0.0, steepMag - 0.12) * 1.1, 0.0, 1.0) * shoreNorm;
        double aSurgeWorldX = WAVE_DIR_X * CREST_SURGE_ACCEL * surgeFactor;
        double aSurgeWorldZ = WAVE_DIR_Z * CREST_SURGE_ACCEL * surgeFactor;
        double aSurgeFwd = aSurgeWorldX * fwdX + aSurgeWorldZ * fwdZ;
        double aSurgeRight = aSurgeWorldX * rightX + aSurgeWorldZ * rightZ;

        boolean activeThrottle = piloted && Math.abs(throttle) > 0.05;
        double waveHorizScale = (activeThrottle ? 0.68 : 1.0) * inWater;

        // Decompose current world velocity into boat-local (forward, starboard)
        double vFwd = st.vx * fwdX + st.vz * fwdZ;
        double vRight = st.vx * rightX + st.vz * rightZ;

        vFwd += (aSlopeFwd + aSurgeFwd) * waveHorizScale * safeDt;
        vRight += (aSlopeRight + aSurgeRight) * waveHorizScale * safeDt;

        // Pilot rowing/sailing thrust (oars only push water: gated by inWater!)
        if (activeThrottle && inWater > 0.05) {
            double maxSpd = sprint ? SAIL_SPRINT_SPEED : SAIL_MAX_SPEED;
            double targetSpd = (throttle >= 0.0) ? (throttle * maxSpd) : (throttle * SAIL_REVERSE_SPEED);
            double dragComp = targetSpd * KEEL_FWD_DRAG_ACTIVE;
            double speedErr = targetSpd - vFwd;
            double thrustAccel;
            if (throttle > 0.0 && vFwd > targetSpd) {
                // Allow natural downhill wave-surfing bonus above target speed!
                thrustAccel = dragComp + Math.clamp(speedErr * 1.2, -3.5, 0.0);
            } else {
                thrustAccel = dragComp + Math.clamp(speedErr * 4.0, -SAIL_THRUST_ACCEL, SAIL_THRUST_ACCEL);
            }
            vFwd += thrustAccel * inWater * safeDt;
        }

        // Bow-slam drag: plowing fast head-on into a steep wave face sheds speed realistically instead of ski-jumping
        if (slopeFwd > 0.14 && vFwd > 2.5 && inWater > 0.15) {
            double bowSlam = (slopeFwd - 0.14) * vFwd * 1.45 * inWater;
            vFwd -= bowSlam * safeDt;
        }

        // Anisotropic hydrodynamic keel drag
        double fwdDrag = (piloted && !activeThrottle) ? KEEL_FWD_DRAG_IDLE_PILOT : KEEL_FWD_DRAG_ACTIVE;
        double airFactor = 0.20 + 0.80 * inWater;
        vFwd *= Math.exp(-fwdDrag * airFactor * safeDt);
        vRight *= Math.exp(-KEEL_LAT_DRAG * airFactor * safeDt);

        if (Math.abs(vFwd) < 0.005 && !activeThrottle && surgeFactor < 0.05 && Math.abs(slopeFwd) < 0.02) vFwd = 0.0;
        if (Math.abs(vRight) < 0.005 && surgeFactor < 0.05 && Math.abs(slopeRight) < 0.02) vRight = 0.0;

        // 4. Yaw Dynamics (Authoritative Rudder + Gentle Wave Weathervaning)
        double crossWave = fwdX * WAVE_DIR_Z - fwdZ * WAVE_DIR_X;
        double waveYawAccel = (slopeRight * 0.95 - crossWave * surgeFactor * 0.45) * (piloted ? 0.22 : 0.78) * inWater;

        if (piloted && Math.abs(steer) > 0.01) {
            double targetYawVel = -steer * RUDDER_TURN_RATE;
            st.yawVel += (targetYawVel - st.yawVel) * (1.0 - Math.exp(-RUDDER_RESPONSE * safeDt));
            st.yawVel += waveYawAccel * 0.35 * safeDt;
        } else {
            st.yawVel += waveYawAccel * safeDt;
            st.yawVel *= Math.exp(-YAW_WATER_DAMPING * airFactor * safeDt);
        }
        st.yawVel = Math.clamp(st.yawVel, -2.5, 2.5);
        float newYaw = (float) wrapAngle(yaw + st.yawVel * safeDt);

        // Reconstruct world (vx, vz) using updated heading so turning smoothly redirects momentum
        double nFwdX = -Math.sin(newYaw);
        double nFwdZ = -Math.cos(newYaw);
        double nRightX = Math.cos(newYaw);
        double nRightZ = -Math.sin(newYaw);
        st.vx = nFwdX * vFwd + nRightX * vRight;
        st.vz = nFwdZ * vFwd + nRightZ * vRight;

        // 5. 2nd-Order Spring-Damper Pitch & Roll (Weighty Rocking + Sprint Bow-Lift + Turn Banking)
        double bowLift = activeThrottle ? Math.clamp(throttle * (sprint ? 0.09 : 0.05), -0.04, 0.09) : 0.0;
        double turnBank = piloted ? (-steer * Math.clamp(vFwd / 9.5, 0.0, 1.0) * 0.14) : 0.0;

        double targetPitch = Math.clamp(Math.atan2(hBow - hStern, 2.0 * halfLength) + bowLift, -MAX_PITCH_RAD, MAX_PITCH_RAD);
        double targetRoll = Math.clamp(Math.atan2(hStarboard - hPort, 2.0 * halfBeam) + turnBank, -MAX_ROLL_RAD, MAX_ROLL_RAD);

        double pitchAccel = PITCH_SPRING_K * (targetPitch - pitch) - PITCH_DAMPING_C * st.pitchVel;
        double rollAccel = ROLL_SPRING_K * (targetRoll - roll) - ROLL_DAMPING_C * st.rollVel;
        st.pitchVel = Math.clamp(st.pitchVel + pitchAccel * safeDt, -3.5, 3.5);
        st.rollVel = Math.clamp(st.rollVel + rollAccel * safeDt, -4.0, 4.0);

        float newPitch = (float) Math.clamp(pitch + st.pitchVel * safeDt, -MAX_PITCH_RAD, MAX_PITCH_RAD);
        float newRoll = (float) Math.clamp(roll + st.rollVel * safeDt, -MAX_ROLL_RAD, MAX_ROLL_RAD);

        return new StepResult(
            st.vx * safeDt,
            st.vy * safeDt,
            st.vz * safeDt,
            newYaw,
            newPitch,
            newRoll,
            avgWaveOffset,
            targetPosY,
            submergence,
            vFwd,
            vRight,
            ay
        );
    }

    public static double wrapAngle(double angle) {
        while (angle > Math.PI) angle -= Math.PI * 2.0;
        while (angle < -Math.PI) angle += Math.PI * 2.0;
        return angle;
    }
}
