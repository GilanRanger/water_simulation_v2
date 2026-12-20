package dev.watersim.v2.visual;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.ParticleUtil;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.watersim.v2.state.PlayerWaterModeRegistry;
import dev.watersim.v2.wave.SeaState;
import dev.watersim.v2.wave.WaveField;
import dev.watersim.v2.wave.WaveSample;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Phase-locked Path A Sea of Thieves breaking-crest sea spray!
 * Samples the exact 1:1 JONSWAP FFT WaveField + ShorelineSdfSystem to spawn short,
 * one-shot wind-whipped mist & droplet bursts (WS2_Crest_Spray) right on sharp breaking peaks.
 */
public final class WaveCrestSpraySystem extends EntityTickingSystem<EntityStore> {

    private static final String PARTICLE_CREST_SPRAY = "WS2_Crest_Spray";
    private static final float SPRAY_EMITTER_DURATION_SEC = 0.25f; // Short one-shot burst (never loops!)

    private static final int CANDIDATE_SAMPLES = 36;
    private static final double MIN_RADIUS = 8.0;
    private static final double MAX_RADIUS = 56.0;
    private static final float PULSE_INTERVAL_SEC = 0.22f;

    private final WaveField waveField;
    private final ShorelineSdfSystem shorelineSdf;
    private final AtomicBoolean fxEnabled = new AtomicBoolean(false);

    private final ComponentType<EntityStore, TransformComponent> transformType;
    private final ComponentType<EntityStore, PlayerRef> playerRefType;
    private final Query<EntityStore> query;

    private float accumulator = 0.0f;

    public WaveCrestSpraySystem(
        @Nonnull WaveField waveField,
        @Nonnull ShorelineSdfSystem shorelineSdf,
        @Nonnull PlayerWaterModeRegistry modeRegistry,
        @Nonnull ComponentType<EntityStore, Player> playerType,
        @Nonnull ComponentType<EntityStore, TransformComponent> transformType,
        @Nonnull ComponentType<EntityStore, PlayerRef> playerRefType
    ) {
        this.waveField = waveField;
        this.shorelineSdf = shorelineSdf;
        this.transformType = transformType;
        this.playerRefType = playerRefType;
        this.query = Query.and(playerType, transformType, playerRefType);
    }

    public boolean isFxEnabled() {
        return fxEnabled.get();
    }

    public void setFxEnabled(boolean enabled) {
        fxEnabled.set(enabled);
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
        SeaState state = waveField.getSeaState();
        if (!fxEnabled.get() || state == SeaState.OFF || state == SeaState.CALM || dt <= 0.0f) {
            return;
        }

        double seaY = waveField.getSeaLevelSurfaceY();
        if (seaY < -9000.0) {
            return;
        }

        if (index == 0) {
            accumulator += dt;
            if (accumulator < PULSE_INTERVAL_SEC) {
                return;
            }
            accumulator -= PULSE_INTERVAL_SEC;
        } else {
            return;
        }

        double simTime = waveField.getSimulationTimeSeconds();
        ThreadLocalRandom rng = ThreadLocalRandom.current();

        // Thresholds tuned to JONSWAP FFT breaking crests (foamFactor > 0.25 & steep slope)
        double foamThreshold = (state == SeaState.STORM) ? 0.24 : (state == SeaState.CHOPPY ? 0.30 : 0.36);
        int maxBursts = (state == SeaState.STORM) ? 5 : (state == SeaState.CHOPPY ? 4 : 3);

        int count = archetypeChunk.size();
        for (int p = 0; p < count; p++) {
            TransformComponent transform = archetypeChunk.getComponent(p, transformType);
            PlayerRef playerRef = archetypeChunk.getComponent(p, playerRefType);
            if (transform == null || playerRef == null) continue;

            Vector3d playerPos = transform.getPosition();
            // Skip if player is high in the sky or deep underground
            if (Math.abs(playerPos.y - seaY) > 65.0) continue;

            int spawned = 0;

            for (int i = 0; i < CANDIDATE_SAMPLES && spawned < maxBursts; i++) {
                double angle = rng.nextDouble(0.0, Math.PI * 2.0);
                double radius = MIN_RADIUS + rng.nextDouble() * (MAX_RADIUS - MIN_RADIUS);
                double wx = playerPos.x + Math.cos(angle) * radius;
                double wz = playerPos.z + Math.sin(angle) * radius;

                // Exact 128-block coastal SDF check (only spawn on open/mid-ocean waves, never on land!)
                double shoreNorm = shorelineSdf.sampleShoreNorm(wx, wz);
                if (shoreNorm < 0.20) {
                    continue;
                }

                WaveSample sample = waveField.sampleAtWorld(wx, wz, simTime, shoreNorm);
                // Require genuinely steep, compressed breaking crest (not a flat trough or gentle swell)
                if (sample.foamFactor() < foamThreshold || sample.normalY() > 0.955 || sample.heightOffset() < 1.2) {
                    continue;
                }

                // Exact rendered surface Y = seaLevelSurfaceY + FFT heightOffset (100% phase-locked!)
                double spawnY = seaY + sample.heightOffset() + 0.08;
                float scale = (float) Math.clamp(0.75 + sample.foamFactor() * 0.65, 0.75, 1.45);
                ParticleUtil.spawnParticleEffect(
                    PARTICLE_CREST_SPRAY,
                    new Vector3d(wx, spawnY, wz),
                    (float) rng.nextDouble(0.0, Math.PI * 2.0),
                    0.0f,
                    0.0f,
                    scale,
                    SPRAY_EMITTER_DURATION_SEC,
                    commandBuffer
                );
                spawned++;
            }
        }
    }
}
