package dev.watersim.v2.wave;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Locale;

/**
 * 8-level Beaufort-inspired sea-state presets (plus OFF), smoothly spanning glassy harbor
 * ripples through rolling ocean swells up to Sea of Thieves-scale heavy gales and storms.
 */
public enum SeaState {
    OFF(     0.00, 0.00, 0.00, "OFF (simulation disabled)"),
    GLASS(   0.15, 0.35, 0.60, "Glassy Ripples (~0.5m)"),
    CALM(    0.32, 0.50, 0.78, "Calm Swell (~1.1m)"),
    GENTLE(  0.52, 0.62, 0.92, "Gentle Sea (~1.9m)"),
    BREEZE(  0.75, 0.70, 1.05, "Fresh Breeze (~2.9m)"),
    SWELL(   0.95, 0.76, 1.16, "Rolling Swell (~3.8m)"),
    MODERATE(1.15, 0.82, 1.25, "Rough Sea / SoT Default (~4.8m)"),
    CHOPPY(  1.30, 0.88, 1.32, "Heavy Gale (~5.5m)"),
    STORM(   1.50, 0.92, 1.40, "Extreme Storm (~6.5m)");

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
            case "off", "flat", "none", "0" -> OFF;
            case "glass", "glassy", "harbor", "1" -> GLASS;
            case "calm", "2" -> CALM;
            case "gentle", "light", "3" -> GENTLE;
            case "breeze", "fresh", "4" -> BREEZE;
            case "swell", "rolling", "5" -> SWELL;
            case "moderate", "normal", "default", "6" -> MODERATE;
            case "choppy", "rough", "gale", "7" -> CHOPPY;
            case "storm", "heavy", "extreme", "8" -> STORM;
            default -> null;
        };
    }
}
