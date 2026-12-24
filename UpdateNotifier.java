package dev.diamondstrength;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Util;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * "NEW UPDATE" POPUP (client side, like the Essential mod) - completely self-contained.
 *
 * When the game starts, the mod reads a small text file (latest.txt) from your GitHub repo in the background.
 * If the version in it is newer than the installed mod, a popup with "Update" and "Later" buttons appears on the title screen,
 * BEFORE the player joins any server. "Update" opens the download link in the browser. Nothing is downloaded or installed by the mod itself.
 *
 * SET IT UP: replace moayed9281 below with your GitHub user name (the repo must be public).
 *
 * FOR EACH NEW UPDATE:
 *   1. gradle.properties: raise mod_version (for example 1.2.0)
 *   2. latest.txt in the repo: put the same version on line 1, the download link on line 2, then the "what's new" lines
 * Players who already have the new version see nothing.
 *
 * TO REMOVE IT: delete this file AND the line "UpdateNotifier.init();" in DiamondStrengthClient.java (or set ENABLED = false).
 */
final class UpdateNotifier {
    private UpdateNotifier() {}

    // ================= SET THESE =================
    static final boolean ENABLED = true;
    static final String CHECK_URL = "https://raw.githubusercontent.com/moayed9281/DiamondCraft-/main/latest.txt";
    static final String FALLBACK_LINK = "https://github.com/moayed9281/DiamondCraft-/releases/latest";
    // =============================================

    private static volatile String latestVersion = null;   // set when a newer version was found
    private static volatile String link = FALLBACK_LINK;
    private static volatile List<String> notes = new ArrayList<>();
    private static boolean shown = false;

    static void init() {
        if (!ENABLED || CHECK_URL.contains("moayed9281")) return;   // not set up yet -> do nothing
        Thread t = new Thread(UpdateNotifier::check, "DiamondCraft-update-check");
        t.setDaemon(true);
        t.start();
        ClientTickEvents.END_CLIENT_TICK.register(UpdateNotifier::tick);
    }

    static String installedVersion() {
        return FabricLoader.getInstance().getModContainer(DiamondStrength.MOD_ID)
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("0");
    }

    /** latest.txt: line 1 = version, line 2 = download link (optional), the other lines = what's new. */
    private static void check() {
        try {
            HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
            HttpRequest req = HttpRequest.newBuilder(URI.create(CHECK_URL)).timeout(Duration.ofSeconds(8)).GET().build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) return;

            List<String> lines = new ArrayList<>();
            for (String l : res.body().split("\\R")) if (!l.isBlank()) lines.add(l.trim());
            if (lines.isEmpty()) return;

            String version = lines.get(0);
            if (!isNewer(version, installedVersion())) return;

            List<String> n = new ArrayList<>();
            String dl = FALLBACK_LINK;
            for (int i = 1; i < lines.size(); i++) {
                String l = lines.get(i);
                if (i == 1 && l.startsWith("http")) dl = l;
                else n.add(l);
            }
            link = dl;
            notes = n;
            latestVersion = version;
        } catch (Exception ignored) {
            // no internet / GitHub not reachable: just stay silent
        }
    }

    /** true if a is a higher version than b (compares the numbers, e.g. 1.10.0 > 1.9.0). */
    static boolean isNewer(String a, String b) {
        String[] x = a.split("[^0-9]+");
        String[] y = b.split("[^0-9]+");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? num(x[i]) : 0;
            int q = i < y.length ? num(y[i]) : 0;
            if (p != q) return p > q;
        }
        return false;
    }

    private static int num(String s) {
        try { return s.isEmpty() ? 0 : Integer.parseInt(s); } catch (Exception e) { return 0; }
    }

    private static void tick(MinecraftClient client) {
        if (shown || latestVersion == null) return;
        if (client.currentScreen instanceof TitleScreen title) {   // only on the title screen = before joining any server
            shown = true;
            show(client, title);
        }
    }

    private static void show(MinecraftClient client, Screen parent) {
        StringBuilder sb = new StringBuilder();
        sb.append("You have version ").append(installedVersion()).append(", the newest is ").append(latestVersion).append(".");
        if (!notes.isEmpty()) {
            sb.append("\n\nWhat's new:");
            int shownLines = 0;
            for (String n : notes) {
                if (shownLines++ >= 5) break;
                sb.append("\n- ").append(n);
            }
        }
        final String target = link;
        client.setScreen(new ConfirmScreen(
                yes -> {
                    if (yes) {
                        try { Util.getOperatingSystem().open(URI.create(target)); } catch (Exception ignored) {}
                    }
                    client.setScreen(parent);
                },
                Text.literal("DiamondCraft update available!").formatted(Formatting.GOLD, Formatting.BOLD),
                Text.literal(sb.toString()),
                Text.literal("Update"),
                Text.literal("Later")));
    }
}
