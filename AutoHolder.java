package autoholder;

import com.google.gson.Gson;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;


public class AutoHolder implements ClientModInitializer {
    static class Timer {
        String action; double every, hold, random;
        transient long next, release;
        Timer(String action, double every, double hold) { this.action = action; this.every = every; this.hold = hold; }
    }

    static class Config {
        boolean hold = true;
        String button = "key.attack";
        double restartMinutes = 5, pauseSeconds = 1, delaySeconds = 3;
        int hudX = 6, hudY = 6;
        List<Timer> timers = new ArrayList<>();
    }

    private final Path file = FabricLoader.getInstance().getConfigDir().resolve("autoholder.json");
    private Config cfg = new Config();
    private boolean running;
    private long started, lastRun, restartAt, resumeAt;

    @Override
    public void onInitializeClient() {
        try {
            if (Files.exists(file)) cfg = new Gson().fromJson(Files.readString(file), Config.class);
        } catch (Exception e) {
            System.err.println("Auto Holder: could not read config: " + e);
        }

        KeyMapping toggle = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.autoholder.toggle", InputConstants.KEY_F6, KeyMapping.Category.MISC));

        KeyMapping menu = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.autoholder.menu", InputConstants.KEY_RSHIFT, KeyMapping.Category.MISC));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (toggle.consumeClick()) {
                if (running) stop(mc); else start();
            }
            while (menu.consumeClick()) mc.gui.setScreen(new SettingsScreen(this, cfg));
            if (running && mc.player != null) tick(mc);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> { if (running) stop(mc); });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("autoholder", "status"), (g, delta) -> {
            Minecraft mc = Minecraft.getInstance();
            long now = System.currentTimeMillis();
            long s = Math.max(0, running ? now - started : lastRun) / 1000;
            String time = String.format("%02d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
            String text = (running ? "RUNNING " : "STOPPED ") + time;
            if (running && cfg.restartMinutes > 0) text += "  restart in " + Math.max(0, restartAt - now) / 1000 + "s";
            g.fill(cfg.hudX - 3, cfg.hudY - 3, cfg.hudX + mc.font.width(text) + 3, cfg.hudY + 11, 0xC015171C);
            g.text(mc.font, text, cfg.hudX, cfg.hudY, running ? 0xFF3DDC84 : 0xFFFF5C6C);
        });

    }

    /** Called by the settings screen: stops the macro and saves. */
    void save() {
        if (running) stop(Minecraft.getInstance());
        try {
            Files.writeString(file, new Gson().toJson(cfg));
        } catch (Exception e) {
            System.err.println("Auto Holder: could not save config: " + e);
        }
    }

    private static KeyMapping find(Minecraft mc, String name) {
        for (KeyMapping k : mc.options.keyMappings) if (k.getName().equals(name)) return k;
        return null;
    }

    private void start() {
        running = true;
        started = System.currentTimeMillis();
        long delay = (long) (cfg.delaySeconds * 1000);
        started += delay;
        schedule(started);
    }

    private void schedule(long from) {
        resumeAt = from;
        restartAt = from + (long) (cfg.restartMinutes * 60000);
        for (Timer t : cfg.timers) { t.next = from + (long) (t.every * 1000); t.release = 0; }
    }

    private void release(Minecraft mc) {
        if (cfg.hold) find(mc, cfg.button).setDown(false);
        for (Timer t : cfg.timers) {
            KeyMapping k = find(mc, t.action);
            if (k != null && t.release != 0) k.setDown(false);
            t.release = 0;
        }
    }

    private void stop(Minecraft mc) {
        release(mc);
        running = false;
        lastRun = Math.max(0, System.currentTimeMillis() - started);
    }

    private void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (now < resumeAt) return;
        if (cfg.restartMinutes > 0 && now >= restartAt) {
            release(mc);
            schedule(now + (long) (cfg.pauseSeconds * 1000));
            return;
        }
        if (cfg.hold) find(mc, cfg.button).setDown(true);
        for (Timer t : cfg.timers) {
            KeyMapping k = find(mc, t.action);
            if (k == null) continue;
            if (t.release != 0 && now >= t.release) { k.setDown(false); t.release = 0; }
            if (now >= t.next) {
                KeyMapping.click(KeyMappingHelper.getBoundKeyOf(k));
                k.setDown(true);
                t.release = now + Math.max(50, (long) (t.hold * 1000));
                t.next = now + (long) (Math.max(0.1, t.every + (Math.random() * 2 - 1) * t.random) * 1000);
            }
        }
    }
}
