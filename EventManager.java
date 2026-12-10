package dev.diamondstrength;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.Random;

/**
 * Random, server-wide timed events. Only one runs at a time.
 * Durations and the random-trigger window are plain constants below - change them freely.
 */
public final class EventManager {
    private EventManager() {}

    public enum EventType {
        FORTUNE("Fortune Rush", "all mined ores drop bonus items (acts like Fortune II - no enchant is added to your pickaxe)", 15),
        DOUBLE_STRENGTH("Double Strength", "player kills give DOUBLE strength while you're not maxed", 10),
        DOUBLE_HEARTS("Double Hearts", "player kills give 2 Diamond Hearts instead of 1", 10),
        DOUBLE_DIAMONDS("Double Diamonds", "diamond ore drops 2 diamonds instead of 1", 10),
        SPEED("Speed Rush", "everyone online gets Speed II", 10);

        public final String displayName, description;
        public final int defaultMinutes;
        EventType(String displayName, String description, int defaultMinutes) {
            this.displayName = displayName; this.description = description; this.defaultMinutes = defaultMinutes;
        }
    }

    // random event triggers every 20-30 minutes (in-game, real time)
    private static final int MIN_GAP_MINUTES = 20;
    private static final int MAX_GAP_MINUTES = 30;

    // Flip this off to stop random events from ever starting on their own.
    // /dcevent start still works either way. /dcevent toggle flips this at runtime.
    private static volatile boolean randomEnabled = true;

    public static boolean isRandomEnabled() { return randomEnabled; }
    public static void setRandomEnabled(boolean enabled) { randomEnabled = enabled; }

    private static final Random RANDOM = new Random();
    private static volatile EventType current;
    private static long endTick = -1;
    private static long nextRandomTick = -1;
    private static String startedBy = "the server";

    public static boolean isActive(EventType type) { return current == type; }
    public static EventType current() { return current; }
    public static long ticksLeft(MinecraftServer server) { return current == null ? 0 : Math.max(0, endTick - server.getTicks()); }

    public static void onServerStarted(MinecraftServer server) {
        current = null;
        endTick = -1;
        nextRandomTick = server.getTicks() + randomGapTicks();
    }

    public static void onServerStopped() {
        current = null;
        endTick = -1;
        nextRandomTick = -1;
    }

    private static long randomGapTicks() {
        int minutes = MIN_GAP_MINUTES + RANDOM.nextInt(MAX_GAP_MINUTES - MIN_GAP_MINUTES + 1);
        return minutes * 60L * 20L;
    }

    /** Call once per server tick. */
    public static void tick(MinecraftServer server) {
        long now = server.getTicks();
        if (current != null && now >= endTick) {
            end(server, "The " + current.displayName + " event has ended.");
        }
        if (randomEnabled && current == null && nextRandomTick >= 0 && now >= nextRandomTick) {
            EventType type = EventType.values()[RANDOM.nextInt(EventType.values().length)];
            start(server, type, type.defaultMinutes, "A random event");
        }
        // Speed needs re-applying periodically so it never runs out between ticks / covers players who just joined
        if (current == EventType.SPEED && now % 100 == 0) {
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(
                        net.minecraft.entity.effect.StatusEffects.SPEED, 140, 1, true, false));
            }
        }
    }

    public static boolean start(MinecraftServer server, EventType type, int minutes, String startedByName) {
        current = type;
        endTick = server.getTicks() + minutes * 60L * 20L;
        startedBy = startedByName;
        nextRandomTick = server.getTicks() + randomGapTicks(); // schedule the next random one from here
        broadcast(server, Text.literal("[Event] " + type.displayName + " started for " + minutes + " min - " + type.description)
                .formatted(Formatting.GOLD));
        return true;
    }

    public static void end(MinecraftServer server, String reasonMessage) {
        if (current == null) return;
        broadcast(server, Text.literal("[Event] " + reasonMessage).formatted(Formatting.GRAY));
        current = null;
        endTick = -1;
    }

    private static void broadcast(MinecraftServer server, Text text) {
        server.getPlayerManager().broadcast(text, false);
    }
}
