package dev.watersim.v2.state;

import javax.annotation.Nonnull;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks each connected player's chosen visual mode (Mode C Vanilla vs Mode D Shader).
 */
public final class PlayerWaterModeRegistry {

    private final ConcurrentHashMap<UUID, VisualMode> modes = new ConcurrentHashMap<>();

    @Nonnull
    public VisualMode getMode(@Nonnull UUID playerUuid) {
        return modes.getOrDefault(playerUuid, VisualMode.SHADER_D);
    }

    public void setMode(@Nonnull UUID playerUuid, @Nonnull VisualMode mode) {
        modes.put(playerUuid, mode);
    }

    public void remove(@Nonnull UUID playerUuid) {
        modes.remove(playerUuid);
    }
}
