package dev.watersim.v2;

import com.hypixel.hytale.builtin.mounts.MountPlugin;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.BoundingBox;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.item.ItemComponent;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerInput;
import com.hypixel.hytale.server.core.modules.physics.component.PhysicsValues;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import dev.watersim.v2.commands.WaterCommand;
import dev.watersim.v2.physics.BoatPilotInputSystem;
import dev.watersim.v2.physics.BoatWaveBuoyancySystem;
import dev.watersim.v2.physics.EntityWaveBuoyancySystem;
import dev.watersim.v2.physics.FloatingRigidBodySystem;
import dev.watersim.v2.physics.ItemWaveBuoyancySystem;
import dev.watersim.v2.physics.PlayerWaveSwellSystem;
import dev.watersim.v2.state.PlayerWaterModeRegistry;
import dev.watersim.v2.visual.ShorelineSdfSystem;
import dev.watersim.v2.visual.WaveCrestSpraySystem;
import dev.watersim.v2.wave.SeaState;
import dev.watersim.v2.wave.WaveField;

import javax.annotation.Nonnull;
import java.util.logging.Level;

/**
 * WaterSimulationV2 — Dual-Mode (C + D) Sea of Thieves-inspired ocean wave simulation for Hytale.
 *
 * Phase 1: Shared deterministic 6-octave Gerstner WaveField + 30 TPS multi-point buoyancy ECS
 *          (Items, Idle/Server Boats, Swimming Players) + /water command suite.
 */
public final class WaterSimulationV2Plugin extends JavaPlugin {

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();

    private final WaveField waveField = new WaveField(SeaState.MODERATE);
    private final PlayerWaterModeRegistry modeRegistry = new PlayerWaterModeRegistry();

    public WaterSimulationV2Plugin(@Nonnull JavaPluginInit init) {
        super(init);
    }

    @Nonnull
    public WaveField getWaveField() {
        return waveField;
    }

    @Nonnull
    public PlayerWaterModeRegistry getModeRegistry() {
        return modeRegistry;
    }

    @Override
    protected void setup() {
        var entityStoreRegistry = getEntityStoreRegistry();

        // 0. Server-computed 256x256 2D Shoreline Distance Field (SDF) shared by GPU shaders & physics
        ShorelineSdfSystem shorelineSdf = new ShorelineSdfSystem(
            waveField,
            Player.getComponentType(),
            TransformComponent.getComponentType(),
            PlayerRef.getComponentType()
        );
        entityStoreRegistry.registerSystem(shorelineSdf);

        // 1. Item wave buoyancy (phase-locked & shoaled with 3D visual waves)
        entityStoreRegistry.registerSystem(new ItemWaveBuoyancySystem(
            waveField,
            shorelineSdf,
            ItemComponent.getComponentType(),
            TransformComponent.getComponentType(),
            Velocity.getComponentType()
        ));

        // 2. Multi-point boat hull buoyancy + server-piloted wave sailing (works for BOTH empty & ridden boats!)
        BoatWaveBuoyancySystem boatBuoyancySystem = null;
        MountPlugin mountPlugin = MountPlugin.getInstance();
        if (mountPlugin != null && mountPlugin.getBoatComponentComponentType() != null) {
            BoatPilotInputSystem boatPilotInput = new BoatPilotInputSystem(
                mountPlugin.getMountedComponentType(),
                PlayerInput.getComponentType(),
                MovementStatesComponent.getComponentType(),
                HeadRotation.getComponentType(),
                mountPlugin.getBoatComponentComponentType()
            );
            entityStoreRegistry.registerSystem(boatPilotInput);

            boatBuoyancySystem = new BoatWaveBuoyancySystem(
                waveField,
                shorelineSdf,
                boatPilotInput,
                mountPlugin.getBoatComponentComponentType(),
                TransformComponent.getComponentType(),
                Velocity.getComponentType(),
                BoundingBox.getComponentType(),
                HeadRotation.getComponentType(),
                MovementStatesComponent.getComponentType(),
                mountPlugin.getMountedByComponentType(),
                mountPlugin.getMountedComponentType()
            );
            entityStoreRegistry.registerSystem(boatBuoyancySystem);
            LOGGER.at(Level.INFO).log("[WaterSimV2] Registered BoatPilotInputSystem + BoatWaveBuoyancySystem (4-point wave sailing).");
        } else {
            LOGGER.at(Level.WARNING).log("[WaterSimV2] MountPlugin not initialized yet; skipping BoatWaveBuoyancySystem.");
        }

        // 3. True visual-wave-surface swimming buoyancy for players
        entityStoreRegistry.registerSystem(new PlayerWaveSwellSystem(
            waveField,
            shorelineSdf,
            Player.getComponentType(),
            TransformComponent.getComponentType(),
            Velocity.getComponentType(),
            MovementStatesComponent.getComponentType(),
            HeadRotation.getComponentType()
        ));

        // 4. Unified buoyancy for ALL creatures, NPCs, wildlife, projectiles & physics objects
        entityStoreRegistry.registerSystem(new EntityWaveBuoyancySystem(
            waveField,
            shorelineSdf,
            TransformComponent.getComponentType(),
            Velocity.getComponentType(),
            BoundingBox.getComponentType(),
            PhysicsValues.getComponentType(),
            MovementStatesComponent.getComponentType(),
            Player.getComponentType(),
            ItemComponent.getComponentType(),
            (mountPlugin != null) ? mountPlugin.getBoatComponentComponentType() : null
        ));

        // 5. Phase-locked breaking-crest sea spray particles (Path A custom .particlesystem)
        WaveCrestSpraySystem spraySystem = new WaveCrestSpraySystem(
            waveField,
            shorelineSdf,
            modeRegistry,
            Player.getComponentType(),
            TransformComponent.getComponentType(),
            PlayerRef.getComponentType()
        );
        entityStoreRegistry.registerSystem(spraySystem);

        // 5b. Multi-voxel 6-DOF floating rigid-body physics objects (e.g. 4x3x3 wooden prism via /water prism)
        FloatingRigidBodySystem rigidBodySystem = new FloatingRigidBodySystem(
            waveField,
            shorelineSdf,
            TransformComponent.getComponentType()
        );
        entityStoreRegistry.registerSystem(rigidBodySystem);

        // 6. Register /water command suite (including /water sail & /water prism)
        getCommandRegistry().registerCommand(new WaterCommand(waveField, modeRegistry, spraySystem, boatBuoyancySystem, rigidBodySystem));

        LOGGER.at(Level.INFO).log(
            "[WaterSimV2] Initialized Mode D Server Sync (SeaState=%s, maxAmp=%.2fm). Use /water status|preset|mode|fx.",
            waveField.getSeaState().name(),
            waveField.getMaxAmplitude()
        );
    }
}
