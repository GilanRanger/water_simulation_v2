package dev.watersim.v2.wave;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Sea-state presets inspired by Sea of Thieves' dynamic ocean weather spectrum.
 * Each preset scales a deterministic 6-wave directional Gerstner spectrum.
 */
public enum SeaState {
    OFF(0.0, 0.0, 0.0, "OFF (simulation disabled)"),
    CALM(0.45, 0.65, 0.85, "Calm (~1.4m)"),
    MODERATE(1.15, 0.82, 1.25, "Stormy SoT JONSWAP (~4.8m)"),
    CHOPPY(1.30, 0.88, 1.32, "Heavy Gale (~5.5m)"),
    STORM(1.50, 0.92, 1.40, "Extreme Storm (~6.5m)");

    public final double amplitudeScale;
    public final double steepnessScale;
    public final double speedScale;
    public final String description;

    SeaState(double amplitudeScale, double steepnessScale, double speedScale, String description) {
        this.amplitudeScale = amplitudeScale;
        this.steepnessScale = steepnessScale;
        this.speedScale = speedScale;
        this.description = description;
    }

    @Nullable
    public static SeaState parse(@Nonnull String input) {
        return switch (input.trim().toLowerCase(Locale.ROOT)) {
            case "off", "flat", "none" -> OFF;
            case "calm", "gentle" -> CALM;
            case "moderate", "normal", "default" -> MODERATE;
            case "choppy", "rough" -> CHOPPY;
            case "storm", "heavy", "gale" -> STORM;
            default -> null;
        };
    }
}
