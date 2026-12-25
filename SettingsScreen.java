package autoholder;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

class SettingsScreen extends Screen {
    private static final List<String> ACTIONS = List.of("none", "key.jump", "key.attack", "key.use", "key.drop",
            "key.sneak", "key.swapOffhand", "key.hotbar.1", "key.hotbar.2", "key.hotbar.3", "key.hotbar.4",
            "key.hotbar.5", "key.hotbar.6", "key.hotbar.7", "key.hotbar.8", "key.hotbar.9");
    private static final List<String> HOLDS = List.of("off", "key.attack", "key.use");
    private static final int ROWS = 4;

    private final AutoHolder mod;
    private final AutoHolder.Config cfg;
    private final String[] actions = new String[ROWS];
    private final EditBox[][] rows = new EditBox[ROWS][3];
    private String hold;
    private EditBox restart, pause, delay, hudX, hudY;

    SettingsScreen(AutoHolder mod, AutoHolder.Config cfg) {
        super(Component.literal("Auto Holder"));
        this.mod = mod;
        this.cfg = cfg;
    }

    @Override
    protected void init() {
        int left = width / 2 - 155;
        hold = cfg.hold ? cfg.button : "off";
        label(left, 6, 310, "Auto Holder settings");
        cycle(left, 22, 310, "Hold: ", HOLDS, hold, v -> hold = v);
        label(left, 46, 100, "Restart (min)");
        label(left + 105, 46, 100, "Pause (s)");
        label(left + 210, 46, 100, "Start delay (s)");
        restart = box(left, 58, 100, cfg.restartMinutes);
        pause = box(left + 105, 58, 100, cfg.pauseSeconds);
        delay = box(left + 210, 58, 100, cfg.delaySeconds);
        label(left, 82, 145, "Action");
        label(left + 150, 82, 50, "Every");
        label(left + 205, 82, 50, "Hold");
        label(left + 260, 82, 50, "Random");
        for (int i = 0; i < ROWS; i++) {
            AutoHolder.Timer t = i < cfg.timers.size() ? cfg.timers.get(i) : null;
            int y = 94 + i * 24, row = i;
            actions[i] = t == null ? "none" : t.action;
            cycle(left, y, 145, "", ACTIONS, actions[i], v -> actions[row] = v);
            rows[i][0] = box(left + 150, y, 50, t == null ? 5 : t.every);
            rows[i][1] = box(left + 205, y, 50, t == null ? 0.1 : t.hold);
            rows[i][2] = box(left + 260, y, 50, t == null ? 0 : t.random);
        }
        label(left, 196, 100, "Widget X / Y");
        hudX = box(left + 105, 192, 100, cfg.hudX);
        hudY = box(left + 210, 192, 100, cfg.hudY);
        addRenderableWidget(Button.builder(Component.literal("Save"), b -> apply())
                .bounds(left, 218, 150, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose())
                .bounds(left + 160, 218, 150, 20).build());
    }

    private void label(int x, int y, int w, String text) {
        addRenderableWidget(new StringWidget(x, y, w, 10, Component.literal(text), font));
    }

    private EditBox box(int x, int y, int w, double value) {
        EditBox e = new EditBox(font, x, y, w, 20, Component.literal("value"));
        e.setValue(value == (long) value ? String.valueOf((long) value) : String.valueOf(value));
        return addRenderableWidget(e);
    }

    private void cycle(int x, int y, int w, String prefix, List<String> values, String start,
                       java.util.function.Consumer<String> changed) {
        int[] index = {Math.max(0, values.indexOf(start))};
        addRenderableWidget(Button.builder(Component.literal(prefix + start.replace("key.", "")), b -> {
            index[0] = (index[0] + 1) % values.size();
            String v = values.get(index[0]);
            b.setMessage(Component.literal(prefix + v.replace("key.", "")));
            changed.accept(v);
        }).bounds(x, y, w, 20).build());
    }

    private static double num(EditBox e, double fallback, double min) {
        try {
            double v = Double.parseDouble(e.getValue().trim().replace(',', '.'));
            return Double.isFinite(v) ? Math.max(min, v) : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private void apply() {
        List<AutoHolder.Timer> timers = new ArrayList<>();
        for (int i = 0; i < ROWS; i++) {
            if (actions[i].equals("none")) continue;
            AutoHolder.Timer t = new AutoHolder.Timer(actions[i], num(rows[i][0], 5, 0.1), num(rows[i][1], 0.1, 0));
            t.random = num(rows[i][2], 0, 0);
            timers.add(t);
        }
        mod.save(); // stops first, so the old keys are released
        cfg.hold = !hold.equals("off");
        if (cfg.hold) cfg.button = hold;
        cfg.restartMinutes = num(restart, 5, 0);
        cfg.pauseSeconds = num(pause, 1, 0);
        cfg.delaySeconds = num(delay, 3, 0);
        cfg.hudX = (int) num(hudX, 6, 0);
        cfg.hudY = (int) num(hudY, 6, 0);
        cfg.timers = timers;
        mod.save();
        onClose();
    }
}
