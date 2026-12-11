package dev.diamondstrength;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeKeys;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * CHRISTMAS UPDATE - completely self-contained.
 * TO REMOVE IT: delete this file AND the line "Christmas.init();" in DiamondStrength.java.
 * (Or just set ENABLED = false below.)
 *
 * What it does:
 *  - REAL snow everywhere in the overworld: every biome (deserts, jungles, oceans...) turns cold, it keeps snowing
 *    (snow piles up, water freezes). Applied when the server starts, only while the event is active.
 *    With SNOW_ONLY_AT_NIGHT it snows at night only; in the morning a few snowflake particles still fall, but the
 *    snow on the ground stays. On MELT_FROM (Dec 31) it stops snowing and everything melts around players.
 *  - Melting runs from MELT_FROM for MELT_DAYS days: snow layers and surface ice around players slowly melt away
 *    (natural snowy biomes are left alone). Restart the server once after LAST_DAY so the biomes become normal again.
 *  - /christmas (also /xmas) opens the "Daily Rewards" calendar: 7 days per page, Next / Previous page buttons,
 *    one day = one mystery gift with a RANDOM reward (every 7th day is a Grand Prize with bigger, rarer rewards)
 *  - each date's gift can only be claimed ON that date. Skip a day and it is lost forever.
 *  - Day 1 = the day the server first starts with this update (or set START_DAY below); the calendar runs to LAST_DAY
 *  - progress is saved in config/christmas_claims.json (delete that file to reset everyone)
 */
final class Christmas {
    private Christmas() {}

    // ================= TWEAK THESE =================
    static final boolean ENABLED = true;                          // false = the whole update is off
    static final boolean REAL_SNOW = true;                        // true = the whole overworld really snows (all biomes become cold + endless snowfall)
                                                                  // false = no real snow. NOTE: snow layers / ice created by it stay in the world after the event
    static final boolean SNOW_ONLY_AT_NIGHT = true;               // true = real snow falls only at night; false = it snows all the time
    static final boolean MORNING_FLAKES = true;                   // true = in the morning a few snowflake particles still fall (looks like the snow is fading out) - nothing melts
    static final long MORNING_END = 3000;                         // in-game time when the morning flakes stop (the flakes run from NIGHT_END until then)
    static final LocalDate MELT_FROM = LAST_DAY;                  // the world keeps its snow until this date; from then on no new snow falls and everything melts
    static final long NIGHT_START = 13000;                        // in-game time (0-24000): dusk, the snow starts
    static final long NIGHT_END = 23000;                          // in-game time: dawn, the real snow stops
    static final int MELT_DAYS = 7;                               // after the event (and a server restart) the snow/ice melts around players for this many days
    static final boolean PARTICLE_SNOW = false;                   // true = also draw falling snowflake particles around players (normally not needed with real snow)
    static final LocalDate LAST_DAY = LocalDate.of(2026, 12, 31); // last day the event works (inclusive)
    static final String START_DAY = "";                           // "" = Day 1 is the first day the server runs this update. Or e.g. "2026-12-12"

    // Random rewards: weight = how common (higher = more common), rare = announced to the whole server.
    // Every day = 1 random reward from POOL. Every 7th day (Grand Prize) = a Diamond Heart + 2 random rewards from POOL.
    record Reward(int weight, boolean rare, Item item, String one, String many, int min, int max) {}
    static final List<Reward> POOL = new ArrayList<>();

    private static void add(List<Reward> l, int w, boolean rare, Item it, String one, String many, int min, int max) {
        l.add(new Reward(w, rare, it, one, many, min, max));
    }

    static {
        add(POOL, 10, false, Items.DIAMOND, "Diamond", "Diamonds", 8, 8);
        add(POOL, 6, false, Items.DIAMOND, "Diamond", "Diamonds", 16, 16);
        add(POOL, 2, true, Items.DIAMOND, "Diamond", "Diamonds", 32, 32);
        add(POOL, 7, false, DiamondStrength.STRENGTH_BOTTLE, "Strength Bottle", "Strength Bottles", 1, 1);
        add(POOL, 2, true, DiamondStrength.STRENGTH_BOTTLE, "Strength Bottle", "Strength Bottles", 3, 3);
        add(POOL, 3, true, DiamondStrength.DIAMOND_HEART, "Diamond Heart", "Diamond Hearts", 1, 1);
        add(POOL, 8, false, Items.GOLDEN_APPLE, "Golden Apple", "Golden Apples", 4, 4);
        add(POOL, 1, true, Items.ENCHANTED_GOLDEN_APPLE, "Enchanted Golden Apple", "Enchanted Golden Apples", 1, 1);
        add(POOL, 10, false, Items.COOKED_BEEF, "Cooked Beef", "Cooked Beef", 32, 32);
        add(POOL, 9, false, Items.COOKIE, "Cookie", "Cookies", 16, 16);
        add(POOL, 6, false, Items.CAKE, "Cake", "Cakes", 1, 1);
        add(POOL, 7, false, Items.PUMPKIN_PIE, "Pumpkin Pie", "Pumpkin Pies", 8, 8);
        add(POOL, 7, false, Items.GOLDEN_CARROT, "Golden Carrot", "Golden Carrots", 16, 16);
        add(POOL, 5, false, Items.COOKED_SALMON, "Cooked Salmon", "Cooked Salmon", 32, 32);
        add(POOL, 8, false, Items.EMERALD, "Emerald", "Emeralds", 16, 16);
        add(POOL, 8, false, Items.GOLD_INGOT, "Gold Ingot", "Gold Ingots", 16, 16);
        add(POOL, 8, false, Items.IRON_INGOT, "Iron Ingot", "Iron Ingots", 32, 32);
        add(POOL, 3, false, Items.ANCIENT_DEBRIS, "Ancient Debris", "Ancient Debris", 2, 2);
        add(POOL, 2, true, Items.NETHERITE_INGOT, "Netherite Ingot", "Netherite Ingots", 1, 1);
        add(POOL, 8, false, Items.EXPERIENCE_BOTTLE, "Bottle o' Enchanting", "Bottles o' Enchanting", 16, 16);
        add(POOL, 1, true, Items.TOTEM_OF_UNDYING, "Totem of Undying", "Totems of Undying", 1, 1);
        add(POOL, 7, false, Items.FIREWORK_ROCKET, "Firework Rocket", "Firework Rockets", 32, 32);
        add(POOL, 9, false, Items.SNOWBALL, "Snowball", "Snowballs", 16, 16);
        add(POOL, 6, false, Items.SNOW_BLOCK, "Snow Block", "Snow Blocks", 16, 16);
        add(POOL, 5, false, Items.ENDER_PEARL, "Ender Pearl", "Ender Pearls", 8, 8);
        add(POOL, 5, false, Items.NAME_TAG, "Name Tag", "Name Tags", 2, 2);
    }

    static Reward roll(ServerPlayerEntity p, List<Reward> list) {
        int total = 0;
        for (Reward r : list) total += r.weight();
        int n = p.getRandom().nextInt(total);
        for (Reward r : list) {
            n -= r.weight();
            if (n < 0) return r;
        }
        return list.get(0);
    }
    // ===============================================

    // menu layout (9 x 4 chest)
    static final int ROWS = 4;
    static final int SIZE = ROWS * 9;
    static final int DAY_SLOT0 = 10;      // Day 1..7 = slots 10..16
    static final int INFO_SLOT = 20;
    static final int CLAIM_FIRST = 23;    // claim button = slots 23, 24, 25
    static final int CLAIM_LAST = 25;
    static final int PREV_SLOT = 29;
    static final int PAGE_SLOT = 31;
    static final int NEXT_SLOT = 33;
    static final int CLOSE_SLOT = 35;
    static final Item[] MYSTERY = {Items.RED_SHULKER_BOX, Items.GREEN_SHULKER_BOX, Items.WHITE_SHULKER_BOX,
            Items.BLUE_SHULKER_BOX, Items.YELLOW_SHULKER_BOX, Items.PURPLE_SHULKER_BOX};

    // ---------------- saved progress ----------------
    static class Claim {
        long mask = 0;      // bit N = reward of event day N was claimed
        int total = 0;      // rewards received
        Map<String, String> got = new HashMap<>();   // event day -> what the player received
    }

    static class Save {
        String start = "";
        Map<String, Claim> players = new HashMap<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Save data = new Save();

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("christmas_claims.json");
    }

    static void load() {
        try {
            Path f = file();
            if (Files.exists(f)) {
                Save s = GSON.fromJson(Files.readString(f), Save.class);
                if (s != null) data = s;
            }
        } catch (Exception e) {
            System.err.println("[Christmas] could not read save: " + e);
        }
        if (data.players == null) data.players = new HashMap<>();
        if (data.start == null) data.start = "";
        if (data.start.isEmpty()) {
            data.start = START_DAY.isEmpty() ? LocalDate.now().toString() : START_DAY;
            save();
        }
    }

    static void save() {
        try {
            Files.writeString(file(), GSON.toJson(data));
        } catch (Exception e) {
            System.err.println("[Christmas] could not save: " + e);
        }
    }

    static LocalDate startDay() {
        try {
            if (!START_DAY.isEmpty()) return LocalDate.parse(START_DAY);
            if (!data.start.isEmpty()) return LocalDate.parse(data.start);
        } catch (Exception ignored) {}
        return LocalDate.now();
    }

    /** 0 = first day of the event, 1 = second day, ... (negative = not started yet) */
    static int dayIndex() {
        return (int) ChronoUnit.DAYS.between(startDay(), LocalDate.now());
    }

    static Claim get(ServerPlayerEntity p) {
        Claim c = data.players.computeIfAbsent(p.getUuidAsString(), k -> new Claim());
        if (c.got == null) c.got = new HashMap<>();
        return c;
    }

    static boolean has(Claim c, int idx) {
        return idx >= 0 && idx < 63 && (c.mask & (1L << idx)) != 0;
    }

    /** How many pages of 7 days the calendar has (from Day 1 to LAST_DAY). */
    static int pages() {
        int days = (int) ChronoUnit.DAYS.between(startDay(), LAST_DAY) + 1;
        return Math.max(1, (days + 6) / 7);
    }

    // ---------------- setup ----------------
    static boolean active() {
        return ENABLED && !LocalDate.now().isAfter(LAST_DAY);
    }

    static void init() {
        if (!ENABLED) return;

        ServerLifecycleEvents.SERVER_STARTED.register(server -> load());
        ServerTickEvents.END_SERVER_TICK.register(Christmas::tick);

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (!active()) return;
            handler.getPlayer().sendMessage(Text.literal("Merry Christmas! Type /christmas to claim your daily reward (until "
                    + LAST_DAY + ").").formatted(Formatting.GREEN), false);
        });

        // Real snow: make every overworld biome cold and give it precipitation (applied when the server loads, only during the event)
        if (REAL_SNOW) {
            BiomeModifications.create(Identifier.of(DiamondStrength.MOD_ID, "christmas_snow"))
                    .add(ModificationPhase.POST_PROCESSING, BiomeSelectors.foundInOverworld(), ctx -> {
                        if (!active()) return;
                        snowApplied = true;
                        ctx.getWeather().setPrecipitation(true);
                        ctx.getWeather().setTemperature(-0.5f);
                    });
        }

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(CommandManager.literal("christmas").requires(src -> true)
                    .executes(ctx -> open(ctx.getSource().getPlayerOrThrow())));
            dispatcher.register(CommandManager.literal("xmas").requires(src -> true)
                    .executes(ctx -> open(ctx.getSource().getPlayerOrThrow())));
        });
    }

    // ---------------- snow ----------------
    /** True when the cold-biome change was applied at world load (so it stays cold until the next restart). */
    static boolean snowApplied = false;

    /** Biomes that are snowy in vanilla - their snow and ice is never melted. */
    private static final List<RegistryKey<Biome>> NATURAL_SNOW = List.of(
            BiomeKeys.SNOWY_PLAINS, BiomeKeys.ICE_SPIKES, BiomeKeys.SNOWY_TAIGA, BiomeKeys.SNOWY_BEACH,
            BiomeKeys.SNOWY_SLOPES, BiomeKeys.FROZEN_PEAKS, BiomeKeys.JAGGED_PEAKS, BiomeKeys.GROVE,
            BiomeKeys.FROZEN_RIVER, BiomeKeys.FROZEN_OCEAN, BiomeKeys.DEEP_FROZEN_OCEAN);

    private static void tick(MinecraftServer server) {
        ServerWorld ow = server.getOverworld();
        if (ow == null) return;
        boolean melting = meltOn();

        if (REAL_SNOW) {
            // while the event runs we manage the weather; after it only if the world is still cold (no restart yet)
            if ((active() || snowApplied) && server.getTicks() % 20 == 0) {
                boolean wantSnow = active() && !melting && (!SNOW_ONLY_AT_NIGHT || isNight(ow));
                if (wantSnow && !ow.isRaining()) {
                    server.getCommandManager().executeWithPrefix(server.getCommandSource(), "weather rain 1000000");
                } else if (!wantSnow && ow.isRaining()) {
                    server.getCommandManager().executeWithPrefix(server.getCommandSource(), "weather clear 1000000");
                }
            }
            if (melting) melt(server);
        }

        // flakes: always (PARTICLE_SNOW) or just in the morning while the real snow fades out
        if (!active() || melting || server.getTicks() % 5 != 0) return;
        if (!(PARTICLE_SNOW || (MORNING_FLAKES && isMorning(ow)))) return;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            ServerWorld w = DiamondStrength.world(p);
            if (w.getRegistryKey() != World.OVERWORLD) continue;
            if (!w.isSkyVisible(p.getBlockPos())) continue;   // no snow indoors / in caves
            w.spawnParticles(ParticleTypes.SNOWFLAKE, p.getX(), p.getY() + 6, p.getZ(), 12, 12, 4, 12, 0.01);
        }
    }

    private static boolean isNight(ServerWorld w) {
        long t = w.getTimeOfDay() % 24000L;
        return t >= NIGHT_START && t < NIGHT_END;
    }

    /** Dawn until MORNING_END (time wraps around 24000). */
    private static boolean isMorning(ServerWorld w) {
        long t = w.getTimeOfDay() % 24000L;
        return t >= NIGHT_END || t < MORNING_END;
    }

    /** Melting runs from MELT_FROM until MELT_DAYS days after the last day. */
    private static boolean meltOn() {
        LocalDate today = LocalDate.now();
        return REAL_SNOW && ENABLED && !today.isBefore(MELT_FROM)
                && today.isBefore(LAST_DAY.plusDays(MELT_DAYS + 1L));
    }

    /** Melts snow layers and surface ice (ice that sits on water) around every player, a little each tick. */
    private static void melt(MinecraftServer server) {
        if (server.getTicks() % 2 != 0) return;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            ServerWorld w = DiamondStrength.world(p);
            if (w.getRegistryKey() != World.OVERWORLD) continue;
            for (int i = 0; i < 60; i++) {
                int x = p.getBlockX() + p.getRandom().nextInt(161) - 80;
                int z = p.getBlockZ() + p.getRandom().nextInt(161) - 80;
                if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                int top = w.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z);
                for (int y = top; y >= top - 1; y--) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState st = w.getBlockState(pos);
                    boolean snow = st.isOf(Blocks.SNOW);
                    boolean ice = st.isOf(Blocks.ICE);
                    if (!snow && !ice) continue;
                    RegistryEntry<Biome> biome = w.getBiome(pos);
                    boolean natural = false;
                    for (RegistryKey<Biome> k : NATURAL_SNOW) {
                        if (biome.matchesKey(k)) { natural = true; break; }
                    }
                    if (natural) continue;
                    if (snow) {
                        w.setBlockState(pos, Blocks.AIR.getDefaultState());
                    } else if (w.getFluidState(pos.down()).isOf(Fluids.WATER)) {
                        w.setBlockState(pos, Blocks.WATER.getDefaultState());
                    }
                }
            }
        }
    }

    // ---------------- text + item helpers ----------------
    static MutableText tx(String s, Formatting color) {
        return Text.literal(s).setStyle(Style.EMPTY.withColor(color).withItalic(false));
    }

    static MutableText txb(String s, Formatting color) {
        return Text.literal(s).setStyle(Style.EMPTY.withColor(color).withBold(true).withItalic(false));
    }

    static ItemStack item(ItemStack s, Text name, Text... lore) {
        s.set(DataComponentTypes.CUSTOM_NAME, name);
        if (lore.length > 0) {
            List<Text> l = new ArrayList<>();
            for (Text t : lore) l.add(t);
            s.set(DataComponentTypes.LORE, new LoreComponent(l));
        }
        return s;
    }

    /** A paper item that is displayed with one of our custom models (assets: xmas_*.png in the mod). */
    static ItemStack model(String id) {
        ItemStack s = new ItemStack(Items.PAPER);
        s.set(DataComponentTypes.ITEM_MODEL, Identifier.of(DiamondStrength.MOD_ID, id));
        return s;
    }

    static final String[] GIFT_MODEL = {"xmas_gift_red", "xmas_gift_green", "xmas_gift_white",
            "xmas_gift_blue", "xmas_gift_gold", "xmas_gift_purple"};

    static ItemStack glint(ItemStack s) {
        s.set(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        return s;
    }

    /** Lore lines for a claimed day; a Grand Prize has several parts joined with " + ". */
    static List<Text> gotLines(String got) {
        List<Text> l = new ArrayList<>();
        if (got == null) {
            l.add(tx("Claimed", Formatting.AQUA));
            return l;
        }
        l.add(tx("You got:", Formatting.WHITE));
        for (String part : got.split(" \\+ ")) l.add(tx(part, Formatting.AQUA));
        return l;
    }

    static ItemStack itemL(ItemStack s, Text name, List<Text> lore) {
        s.set(DataComponentTypes.CUSTOM_NAME, name);
        s.set(DataComponentTypes.LORE, new LoreComponent(lore));
        return s;
    }

    // ---------------- the /christmas menu ----------------
    static int open(ServerPlayerEntity p) {
        if (!active()) {
            DiamondStrength.msg(p, "The Christmas event has ended. See you next year!", Formatting.RED);
            return 0;
        }
        int idx = dayIndex();
        if (idx < 0) {
            DiamondStrength.msg(p, "The Christmas rewards start on " + startDay() + ".", Formatting.YELLOW);
            return 0;
        }
        int page = Math.min(idx / 7, pages() - 1);
        SimpleInventory inv = new SimpleInventory(SIZE);
        refresh(p, inv, page);
        MutableText title = txb("Daily ", Formatting.DARK_GRAY).append(txb("Rewards", Formatting.DARK_PURPLE));
        p.openHandledScreen(new SimpleNamedScreenHandlerFactory(
                (syncId, pinv, pl) -> new Menu(syncId, pinv, inv, p, page), title));
        return 1;
    }

    static void refresh(ServerPlayerEntity p, SimpleInventory inv, int page) {
        Claim c = get(p);
        int idx = dayIndex();
        int pages = pages();
        boolean claimed = has(c, idx);
        boolean grandToday = idx % 7 == 6;
        LocalDate start = startDay();

        // background: dark / purple sparkle tiles
        for (int i = 0; i < SIZE; i++) {
            inv.setStack(i, item(model(i % 2 == 0 ? "xmas_bg_a" : "xmas_bg_b"), Text.literal(" ")));
        }

        // decorations: tree, snowflakes, candy canes, ornaments, Santa hat
        String[] top = {"xmas_tree", "xmas_snowflake", "xmas_candy", "xmas_ornament_red", "xmas_star",
                "xmas_ornament_gold", "xmas_candy", "xmas_snowflake", "xmas_santa_hat"};
        for (int i = 0; i < 9; i++) {
            if (i == 4) continue;
            inv.setStack(i, item(model(top[i]), txb("Merry Christmas!", Formatting.GOLD)));
        }
        inv.setStack(9, item(model("xmas_candy"), Text.literal(" ")));
        inv.setStack(17, item(model("xmas_candy"), Text.literal(" ")));
        inv.setStack(18, item(model("xmas_ornament_gold"), Text.literal(" ")));
        inv.setStack(26, item(model("xmas_ornament_red"), Text.literal(" ")));
        inv.setStack(27, item(model("xmas_snowflake"), Text.literal(" ")));
        inv.setStack(34, item(model("xmas_snowflake"), Text.literal(" ")));

        long daysLeft = ChronoUnit.DAYS.between(LocalDate.now(), LAST_DAY) + 1;
        inv.setStack(4, item(model("xmas_star"), txb("Daily Rewards", Formatting.LIGHT_PURPLE),
                tx("Log in daily to claim amazing rewards!", Formatting.WHITE),
                tx("Every gift is a random surprise.", Formatting.AQUA),
                tx("Skip a day and that day's gift is lost forever.", Formatting.GRAY),
                tx("Rewards claimed: " + c.total, Formatting.AQUA),
                tx("Days left: " + daysLeft, Formatting.GRAY)));

        // the 7 day cards of this page
        for (int k = 0; k < 7; k++) {
            int ci = page * 7 + k;
            LocalDate date = start.plusDays(ci);
            boolean big = k == 6;
            String name = "Day " + (ci + 1);
            String got = c.got.get(String.valueOf(ci));
            ItemStack s;
            if (date.isAfter(LAST_DAY)) {
                s = item(model("xmas_bg_a"), tx(name, Formatting.DARK_GRAY),
                        tx("The event is over by then.", Formatting.GRAY));
            } else if (ci < idx || (ci == idx && claimed)) {
                if (has(c, ci)) {
                    s = itemL(model("xmas_check"), txb(name + " - claimed", Formatting.GREEN), gotLines(got));
                } else {
                    s = item(model("xmas_cross"), txb(name + " - missed", Formatting.RED),
                            tx("This gift is lost forever.", Formatting.GRAY));
                }
            } else if (ci == idx) {
                s = item(model(big ? "xmas_crown" : "xmas_gift_today"), txb(name + " - today!", Formatting.GOLD),
                        tx(big ? "Grand prize: a Diamond Heart + 2 more rewards!" : "A random gift is waiting for you!", Formatting.WHITE),
                        tx("Click Claim to open it.", Formatting.GRAY));
            } else {
                s = item(model(big ? "xmas_crown" : GIFT_MODEL[k % GIFT_MODEL.length]),
                        big ? txb(name + " - grand prize", Formatting.GOLD) : tx(name, Formatting.GRAY),
                        tx(big ? "A Diamond Heart + 2 more rewards!" : "Mystery gift - random reward!", Formatting.AQUA),
                        tx("Unlocks on " + date, Formatting.GRAY));
            }
            inv.setStack(DAY_SLOT0 + k, s);
        }

        // info panel (always about today)
        String todayGot = c.got.get(String.valueOf(idx));
        if (claimed) {
            List<Text> lines = new ArrayList<>();
            lines.add(tx("You already claimed today's gift.", Formatting.GRAY));
            lines.addAll(gotLines(todayGot));
            lines.add(tx("Come back tomorrow!", Formatting.WHITE));
            inv.setStack(INFO_SLOT, itemL(model("xmas_star"),
                    txb("Day " + (idx + 1) + " Reward", Formatting.LIGHT_PURPLE), lines));
        } else {
            inv.setStack(INFO_SLOT, item(model(grandToday ? "xmas_crown" : "xmas_gift_today"),
                    txb("Day " + (idx + 1) + " Reward", Formatting.LIGHT_PURPLE),
                    tx("Claim your daily reward!", Formatting.WHITE),
                    tx(grandToday ? "Grand prize day: a Diamond Heart + 2 more rewards!" : "A random gift is waiting for you!", Formatting.AQUA)));
        }

        // claim button (3 slots wide)
        for (int s = CLAIM_FIRST; s <= CLAIM_LAST; s++) {
            if (claimed) {
                inv.setStack(s, item(model(s == 24 ? "xmas_done" : (s == 23 ? "xmas_bg_b" : "xmas_bg_a")),
                        txb("Claimed", Formatting.DARK_GRAY), tx("Come back tomorrow!", Formatting.GRAY)));
            } else {
                String m = s == 23 ? "xmas_claim_l" : (s == 25 ? "xmas_claim_r" : "xmas_claim");
                inv.setStack(s, item(model(m), txb("Claim", Formatting.GREEN),
                        tx("Click to open today's gift!", Formatting.WHITE)));
            }
        }

        // page buttons
        if (page > 0) {
            inv.setStack(PREV_SLOT, item(model("xmas_arrow_left"), txb("Previous page", Formatting.LIGHT_PURPLE),
                    tx("Days " + ((page - 1) * 7 + 1) + " to " + (page * 7), Formatting.GRAY)));
        }
        if (page < pages - 1) {
            inv.setStack(NEXT_SLOT, item(model("xmas_arrow_right"), txb("Next page", Formatting.LIGHT_PURPLE),
                    tx("Days " + ((page + 1) * 7 + 1) + " to " + ((page + 2) * 7), Formatting.GRAY)));
        }
        inv.setStack(PAGE_SLOT, item(model("xmas_page"), txb("Page " + (page + 1) + " of " + pages, Formatting.WHITE),
                tx("Days " + (page * 7 + 1) + " to " + ((page + 1) * 7), Formatting.GRAY),
                tx("Today is Day " + (idx + 1), Formatting.AQUA)));

        inv.setStack(CLOSE_SLOT, item(model("xmas_close"), txb("Close", Formatting.LIGHT_PURPLE)));
    }

    static void click(Menu m, int slot) {
        ServerPlayerEntity p = m.owner;
        if (!active()) {
            DiamondStrength.msg(p, "The Christmas event has ended. See you next year!", Formatting.RED);
            p.closeHandledScreen();
            return;
        }
        if (slot == CLOSE_SLOT) {
            p.closeHandledScreen();
            return;
        }
        if (slot == PREV_SLOT) {
            if (m.page > 0) { m.page--; refresh(p, m.inv, m.page); }
            return;
        }
        if (slot == NEXT_SLOT) {
            if (m.page < pages() - 1) { m.page++; refresh(p, m.inv, m.page); }
            return;
        }

        int idx = dayIndex();
        boolean claimButton = slot >= CLAIM_FIRST && slot <= CLAIM_LAST;
        boolean todayCard = m.page == idx / 7 && slot == DAY_SLOT0 + (idx % 7);
        if (!claimButton && !todayCard) {
            if (slot >= DAY_SLOT0 && slot < DAY_SLOT0 + 7) {
                DiamondStrength.msg(p, "You can only claim today's gift (Day " + (idx + 1) + ").", Formatting.YELLOW);
            }
            return;
        }

        Claim c = get(p);
        if (has(c, idx)) {
            DiamondStrength.msg(p, "You already claimed today's gift - come back tomorrow!", Formatting.YELLOW);
            return;
        }

        boolean grand = idx % 7 == 6;
        List<Reward> won = new ArrayList<>();
        if (grand) {
            won.add(new Reward(1, true, DiamondStrength.DIAMOND_HEART, "Diamond Heart", "Diamond Hearts", 1, 1));
            won.add(roll(p, POOL));
            won.add(roll(p, POOL));
        } else {
            won.add(roll(p, POOL));
        }
        List<String> labels = new ArrayList<>();
        boolean rare = grand;
        for (Reward r : won) {
            int count = r.min() + (r.max() > r.min() ? p.getRandom().nextInt(r.max() - r.min() + 1) : 0);
            labels.add(count + " " + (count == 1 ? r.one() : r.many()));
            DiamondStrength.give(p, new ItemStack(r.item(), count));
            if (r.rare()) rare = true;
        }
        String label = String.join(" + ", labels);

        c.mask |= (1L << idx);
        c.total++;
        c.got.put(String.valueOf(idx), label);
        save();

        DiamondStrength.msg(p, "Day " + (idx + 1) + " gift opened: you got " + label + "!", Formatting.GREEN);
        if (rare && DiamondStrength.SERVER != null) {
            DiamondStrength.SERVER.getPlayerManager().broadcast(
                    Text.literal(p.getName().getString() + " got " + label + " from the Daily Rewards!")
                            .formatted(Formatting.GOLD), false);
        }
        refresh(p, m.inv, m.page);
    }

    /** The menu itself: looks like a chest, but nothing can be taken out - clicks only press buttons. */
    static final class Menu extends GenericContainerScreenHandler {
        final ServerPlayerEntity owner;
        final SimpleInventory inv;
        int page;

        Menu(int syncId, PlayerInventory pinv, SimpleInventory inv, ServerPlayerEntity owner, int page) {
            super(ScreenHandlerType.GENERIC_9X4, syncId, pinv, inv, ROWS);
            this.owner = owner;
            this.inv = inv;
            this.page = page;
        }

        @Override
        public void onSlotClick(int slotIndex, int button, SlotActionType actionType, PlayerEntity player) {
            if (slotIndex >= 0 && slotIndex < SIZE) {          // a click inside the menu
                if (actionType == SlotActionType.PICKUP || actionType == SlotActionType.QUICK_MOVE) {
                    click(this, slotIndex);
                }
                return;                                         // never let the player move anything in the menu
            }
            if (actionType == SlotActionType.QUICK_MOVE || actionType == SlotActionType.PICKUP_ALL) {
                return;                                         // shift-click / double-click could pull items out of the menu
            }
            super.onSlotClick(slotIndex, button, actionType, player);
        }

        @Override
        public ItemStack quickMove(PlayerEntity player, int slot) {
            return ItemStack.EMPTY;
        }
    }
}
