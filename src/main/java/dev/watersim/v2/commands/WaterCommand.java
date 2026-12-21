package dev.watersim.v2.commands;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractCommandCollection;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.watersim.v2.physics.BoatWaveBuoyancySystem;
import dev.watersim.v2.physics.FloatingRigidBodySystem;
import dev.watersim.v2.state.PlayerWaterModeRegistry;
import dev.watersim.v2.state.VisualMode;
import dev.watersim.v2.visual.WaveCrestSpraySystem;
import dev.watersim.v2.wave.SeaState;
import dev.watersim.v2.wave.WaveField;
import dev.watersim.v2.wave.WaveSample;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Root /water command collection for inspecting and controlling WaterSimulationV2 live.
 */
public final class WaterCommand extends AbstractCommandCollection {

    public WaterCommand(
        @Nonnull WaveField waveField,
        @Nonnull PlayerWaterModeRegistry modeRegistry,
        @Nonnull WaveCrestSpraySystem spraySystem,
        @Nullable BoatWaveBuoyancySystem boatSystem,
        @Nullable FloatingRigidBodySystem rigidBodySystem
    ) {
        super("water", "Control Gerstner water simulation");
        addSubCommand(new StatusSubCommand(waveField, modeRegistry, spraySystem));
        addSubCommand(new PresetSubCommand(waveField));
        addSubCommand(new ModeSubCommand(modeRegistry));
        addSubCommand(new FxSubCommand(spraySystem));
        if (boatSystem != null) {
            addSubCommand(new SailSubCommand(boatSystem));
        }
        if (rigidBodySystem != null) {
            addSubCommand(new PrismSubCommand(rigidBodySystem));
            addSubCommand(new BowlSubCommand(rigidBodySystem));
            addSubCommand(new SloopSubCommand(rigidBodySystem));
            addSubCommand(new ClearPrismsSubCommand(rigidBodySystem));
        }
    }

    private static final class StatusSubCommand extends AbstractPlayerCommand {
        private final WaveField waveField;
        private final PlayerWaterModeRegistry modeRegistry;
        private final WaveCrestSpraySystem spraySystem;

        StatusSubCommand(WaveField waveField, PlayerWaterModeRegistry modeRegistry, WaveCrestSpraySystem spraySystem) {
            super("status", "Show current sea state, local wave telemetry, and your visual mode");
            this.waveField = waveField;
            this.modeRegistry = modeRegistry;
            this.spraySystem = spraySystem;
        }

        @Override
        protected void execute(
            @Nonnull CommandContext context,
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref,
            @Nonnull PlayerRef playerRef,
            @Nonnull World world
        ) {
            SeaState state = waveField.getSeaState();
            VisualMode mode = modeRegistry.getMode(playerRef.getUuid());
            double simTime = waveField.getSimulationTimeSeconds();

            TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
            String sampleText = "";
            if (transform != null) {
                Vector3d pos = transform.getPosition();
                WaveSample sample = waveField.sampleAtWorld(pos.x, pos.z, simTime);
                sampleText = String.format(
                    Locale.ROOT,
                    "\nLocal Wave @ (%.1f, %.1f): height=%+.2fm | normal=(%.2f, %.2f, %.2f) | foam=%.0f%%",
                    pos.x, pos.z, sample.heightOffset(),
                    sample.normalX(), sample.normalY(), sample.normalZ(),
                    sample.foamFactor() * 100.0
                );
            }

            context.sendMessage(Message.raw(String.format(
                Locale.ROOT,
                "[WaterSimV2] SeaState=%s (maxAmp=%.2fm) | Time=%.2fs | YourMode=%s | SprayFX=%s%s",
                state.name(), waveField.getMaxAmplitude(), simTime, mode.id,
                spraySystem.isFxEnabled() ? "ON" : "OFF", sampleText
            )));
        }
    }

    private static final class PresetSubCommand extends CommandBase {
        private final WaveField waveField;
        private final RequiredArg<String> presetArg = withRequiredArg(
            "preset", "Sea state: off, calm, moderate, choppy, storm", ArgTypes.STRING
        );

        PresetSubCommand(WaveField waveField) {
            super("preset", "Switch ocean sea-state preset live");
            this.waveField = waveField;
        }

        @Override
        protected void executeSync(@Nonnull CommandContext context) {
            String raw = presetArg.get(context);
            SeaState parsed = SeaState.parse(raw);
            if (parsed == null) {
                context.sendMessage(Message.raw(
                    "[WaterSimV2] Unknown preset '" + raw + "'. Valid: off, calm, moderate, choppy, storm"
                ));
                return;
            }
            waveField.setSeaState(parsed);
            context.sendMessage(Message.raw(String.format(
                Locale.ROOT,
                "[WaterSimV2] Sea state set to %s %s (maxAmp=%.2fm)",
                parsed.name(), parsed.description, waveField.getMaxAmplitude()
            )));
        }
    }

    private static final class ModeSubCommand extends AbstractPlayerCommand {
        private final PlayerWaterModeRegistry modeRegistry;
        private final RequiredArg<String> modeArg = withRequiredArg(
            "mode", "Visual mode: vanilla (Mode C) or shader (Mode D)", ArgTypes.STRING
        );

        ModeSubCommand(PlayerWaterModeRegistry modeRegistry) {
            super("mode", "Switch your client visual mode between Mode C (vanilla) and Mode D (shader)");
            this.modeRegistry = modeRegistry;
        }

        @Override
        protected void execute(
            @Nonnull CommandContext context,
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref,
            @Nonnull PlayerRef playerRef,
            @Nonnull World world
        ) {
            String raw = modeArg.get(context);
            VisualMode parsed = VisualMode.parse(raw);
            if (parsed == null) {
                context.sendMessage(Message.raw(
                    "[WaterSimV2] Unknown mode '" + raw + "'. Valid: vanilla, shader"
                ));
                return;
            }
            modeRegistry.setMode(playerRef.getUuid(), parsed);
            context.sendMessage(Message.raw("[WaterSimV2] Visual mode set to: " + parsed.description));
        }
    }

    private static final class FxSubCommand extends CommandBase {
        private final WaveCrestSpraySystem spraySystem;
        private final RequiredArg<String> toggleArg = withRequiredArg(
            "state", "on or off", ArgTypes.STRING
        );

        FxSubCommand(WaveCrestSpraySystem spraySystem) {
            super("fx", "Toggle wave crest spray and Mode C foam ripple particles");
            this.spraySystem = spraySystem;
        }

        @Override
        protected void executeSync(@Nonnull CommandContext context) {
            String raw = toggleArg.get(context).trim().toLowerCase(Locale.ROOT);
            if (raw.equals("on") || raw.equals("true") || raw.equals("1")) {
                spraySystem.setFxEnabled(true);
                context.sendMessage(Message.raw("[WaterSimV2] Wave crest spray & foam FX: ON"));
            } else if (raw.equals("off") || raw.equals("false") || raw.equals("0")) {
                spraySystem.setFxEnabled(false);
                context.sendMessage(Message.raw("[WaterSimV2] Wave crest spray & foam FX: OFF"));
            } else {
                context.sendMessage(Message.raw("[WaterSimV2] Usage: /water fx <on|off>"));
            }
        }
    }

    private static final class SailSubCommand extends CommandBase {
        private final BoatWaveBuoyancySystem boatSystem;
        private final RequiredArg<String> speedArg = withRequiredArg(
            "speed", "stop, slow, half, full, or reverse", ArgTypes.STRING
        );

        SailSubCommand(BoatWaveBuoyancySystem boatSystem) {
            super("sail", "Raise or lower boat sails (steer by looking left/right while sails are down)");
            this.boatSystem = boatSystem;
        }

        @Override
        protected void executeSync(@Nonnull CommandContext context) {
            String raw = speedArg.get(context).trim().toLowerCase(Locale.ROOT);
            switch (raw) {
                case "stop", "anchor", "0", "off" -> {
                    boatSystem.setSailThrottle(0.0);
                    context.sendMessage(Message.raw("[WaterSimV2] Sails RAISED (anchored — bobbing on waves)."));
                }
                case "slow", "1" -> {
                    boatSystem.setSailThrottle(0.35);
                    context.sendMessage(Message.raw("[WaterSimV2] Sails: SLOW (35%). Look left/right to steer."));
                }
                case "half", "2" -> {
                    boatSystem.setSailThrottle(0.65);
                    context.sendMessage(Message.raw("[WaterSimV2] Sails: HALF (65%). Look left/right to steer."));
                }
                case "full", "3", "fast" -> {
                    boatSystem.setSailThrottle(1.0);
                    context.sendMessage(Message.raw("[WaterSimV2] Sails: FULL (100%). Look left/right to steer."));
                }
                case "reverse", "back", "-1" -> {
                    boatSystem.setSailThrottle(-0.35);
                    context.sendMessage(Message.raw("[WaterSimV2] Sails: REVERSE."));
                }
                default -> context.sendMessage(Message.raw("[WaterSimV2] Usage: /water sail <stop|slow|half|full|reverse>"));
            }
        }
    }

    private static final class PrismSubCommand extends AbstractPlayerCommand {
        private final FloatingRigidBodySystem rigidBodySystem;

        PrismSubCommand(FloatingRigidBodySystem rigidBodySystem) {
            super("prism", "Spawn a 4x3x3 floating wooden prism physics object ahead of you");
            this.rigidBodySystem = rigidBodySystem;
        }

        @Override
        protected void execute(
            @Nonnull CommandContext context,
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref,
            @Nonnull PlayerRef playerRef,
            @Nonnull World world
        ) {
            TransformComponent tc = store.getComponent(ref, TransformComponent.getComponentType());
            if (tc == null) return;
            Vector3d pos = tc.getPosition();
            float yaw = tc.getRotation().yaw();
            double fwdX = -Math.sin(yaw);
            double fwdZ = -Math.cos(yaw);
            double sx = pos.x + fwdX * 8.0;
            double sy = pos.y + 3.0;
            double sz = pos.z + fwdZ * 8.0;

            int spawned = rigidBodySystem.spawnWoodenPrism(store, sx, sy, sz);
            if (spawned > 0) {
                context.sendMessage(Message.raw(String.format(
                    Locale.ROOT,
                    "[WaterSimV2] Spawned 4x3x3 wooden prism (%d blocks) at (%.1f, %.1f, %.1f). Total active: %d",
                    spawned, sx, sy, sz, rigidBodySystem.getActiveBodyCount()
                )));
            } else {
                context.sendMessage(Message.raw("[WaterSimV2] Failed to spawn wooden prism."));
            }
        }
    }

    private static final class BowlSubCommand extends AbstractPlayerCommand {
        private final FloatingRigidBodySystem rigidBodySystem;

        BowlSubCommand(FloatingRigidBodySystem rigidBodySystem) {
            super("bowl", "Spawn a hollow 5x3x7 wooden ship bowl with dry interior cutout & walkable deck");
            this.rigidBodySystem = rigidBodySystem;
        }

        @Override
        protected void execute(
            @Nonnull CommandContext context,
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref,
            @Nonnull PlayerRef playerRef,
            @Nonnull World world
        ) {
            TransformComponent tc = store.getComponent(ref, TransformComponent.getComponentType());
            if (tc == null) return;
            Vector3d pos = tc.getPosition();
            float yaw = tc.getRotation().yaw();
            double fwdX = -Math.sin(yaw);
            double fwdZ = -Math.cos(yaw);
            double sx = pos.x + fwdX * 10.0;
            double sy = pos.y + 3.0;
            double sz = pos.z + fwdZ * 10.0;

            int spawned = rigidBodySystem.spawnWoodenBowl(store, sx, sy, sz);
            if (spawned > 0) {
                context.sendMessage(Message.raw(String.format(
                    Locale.ROOT,
                    "[WaterSimV2] Spawned 5x3x7 hollow wooden bowl (%d blocks) at (%.1f, %.1f, %.1f). Jump aboard to ride!",
                    spawned, sx, sy, sz
                )));
            } else {
                context.sendMessage(Message.raw("[WaterSimV2] Failed to spawn wooden bowl."));
            }
        }
    }

    private static final class SloopSubCommand extends AbstractPlayerCommand {
        private final FloatingRigidBodySystem rigidBodySystem;

        SloopSubCommand(FloatingRigidBodySystem rigidBodySystem) {
            super("sloop", "Spawn the Sea of Thieves-inspired Pirate Sloop with sails, quarterdeck, cutout & walkable deck");
            this.rigidBodySystem = rigidBodySystem;
        }

        @Override
        protected void execute(
            @Nonnull CommandContext context,
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref,
            @Nonnull PlayerRef playerRef,
            @Nonnull World world
        ) {
            TransformComponent tc = store.getComponent(ref, TransformComponent.getComponentType());
            if (tc == null) return;
            Vector3d pos = tc.getPosition();
            float yaw = tc.getRotation().yaw();
            double fwdX = -Math.sin(yaw);
            double fwdZ = -Math.cos(yaw);
            double sx = pos.x + fwdX * 14.0;
            double sy = pos.y + 3.0;
            double sz = pos.z + fwdZ * 14.0;

            int spawned = rigidBodySystem.spawnPirateSloop(store, sx, sy, sz);
            if (spawned > 0) {
                context.sendMessage(Message.raw(String.format(
                    Locale.ROOT,
                    "[WaterSimV2] Spawned Pirate Sloop (%d blocks) at (%.1f, %.1f, %.1f). Ahoy — jump aboard!",
                    spawned, sx, sy, sz
                )));
            } else {
                context.sendMessage(Message.raw("[WaterSimV2] Failed to spawn Pirate Sloop."));
            }
        }
    }

    private static final class ClearPrismsSubCommand extends AbstractPlayerCommand {
        private final FloatingRigidBodySystem rigidBodySystem;

        ClearPrismsSubCommand(FloatingRigidBodySystem rigidBodySystem) {
            super("clearprisms", "Remove all spawned floating physics prisms");
            this.rigidBodySystem = rigidBodySystem;
        }

        @Override
        protected void execute(
            @Nonnull CommandContext context,
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref,
            @Nonnull PlayerRef playerRef,
            @Nonnull World world
        ) {
            int removed = rigidBodySystem.clearAll(store);
            context.sendMessage(Message.raw("[WaterSimV2] Cleared " + removed + " floating prism(s)."));
        }
    }
}
