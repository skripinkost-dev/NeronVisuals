package neron;

import neron.NeronVisuals.Module;
import neron.NeronVisuals.Opt;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

import static neron.NeronVisuals.round;
import static neron.NeronVisuals.tw;
import static neron.NeronVisuals.txt;

class Gui extends Screen {
    private static final int W = 440, H = 260;
    private static String cat = "Utility";
    private String query = "";
    private Module settings, binding;
    private Opt keyOpt;
    private String newName = "";
    private boolean naming;
    private int scroll, setScroll;
    private boolean opened;
    private long openTime;

    Gui() { super(Text.literal("NeronVisuals")); }

    private int left() { return width / 2 - W / 2; }
    private int top() { return height / 2 - H / 2; }

    private static int tabY(int i) { return i < 3 ? 52 + i * 22 : 134 + (i - 3) * 22; }

    private List<Module> shown() {
        List<Module> list = new ArrayList<>();
        for (Module m : NeronVisuals.ALL) {
            boolean match = query.isEmpty() ? m.cat.equals(cat)
                    : (m.title + " " + NeronVisuals.about(m)).toLowerCase().contains(query.toLowerCase());
            if (match) list.add(m);
        }
        return list;
    }

    private int columns() { return settings == null ? 2 : 1; }

    private int maxScroll() { return Math.max(0, (shown().size() + columns() - 1) / columns() * 62 - 214); }

    private static int rowHeight(Opt o) { return o.slider ? 30 : 23; }

    private int maxSetScroll() {
        int total = 0;
        for (Opt o : settings.opts) total += rowHeight(o) + 3;
        return Math.max(0, total - (H - 56));
    }

    private static void box(DrawContext ctx, int x, int y, int w, int h, int r, int border, int fill) {
        round(ctx, x, y, w, h, r, border);
        round(ctx, x + 1, y + 1, w - 2, h - 2, r - 1, fill);
    }

    private static void toggleSwitch(DrawContext ctx, int x, int y, boolean on) {
        box(ctx, x, y, 24, 12, 6, 0x60FFFFFF, on ? 0xFFB48CFF : 0x60101118);
        round(ctx, x + (on ? 13 : 3), y + 2, 8, 8, 4, on ? 0xFFFFFFFF : 0xFF9B98A8);
    }

    private static void slidersIcon(DrawContext ctx, int x, int y, int c) {
        for (int i = 0; i < 3; i++) {
            ctx.fill(x, y + 1 + i * 3, x + 9, y + 2 + i * 3, c);
            int k = x + (i == 1 ? 5 : 2);
            ctx.fill(k, y + i * 3, k + 2, y + 3 + i * 3, c);
        }
    }

    private static void gearIcon(DrawContext ctx, int x, int y, int c) {
        ctx.fill(x + 3, y, x + 6, y + 9, c);
        ctx.fill(x, y + 3, x + 9, y + 6, c);
        round(ctx, x + 1, y + 1, 7, 7, 3, c);
        ctx.fill(x + 3, y + 3, x + 6, y + 6, 0xFF17151E);
    }

    private static void keyIcon(DrawContext ctx, int x, int y, int c) {
        box(ctx, x, y, 13, 9, 2, c, 0xFF17151E);
        for (int i = 0; i < 4; i++) ctx.fill(x + 2 + i * 3, y + 2, x + 3 + i * 3, y + 3, c);
        ctx.fill(x + 3, y + 6, x + 10, y + 7, c);
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        int x = left(), y = top();
        renderBackground(ctx, mx, my, delta);
        // плавное появление: окно вырастает и поднимается снизу
        double time = Math.min(1, (System.currentTimeMillis() - openTime) / 320.0);
        float ease = (float) (1 - Math.pow(1 - time, 3));
        ctx.getMatrices().push();
        ctx.getMatrices().translate(width / 2f, height / 2f + (1 - ease) * 26, 0);
        ctx.getMatrices().scale(0.88f + 0.12f * ease, 0.88f + 0.12f * ease, 1);
        ctx.getMatrices().translate(-width / 2f, -height / 2f, 0);
        box(ctx, x, y, W, H, 12, 0x30FFFFFF, 0x9A23242E);
        // боковая панель
        box(ctx, x + 8, y + 7, 22, 22, 7, 0x50FFFFFF, 0xFF1B1924);
        txt(ctx, "§lN", x + 19 - tw("§lN") / 2, y + 14, 0xFFFFFFFF);
        txt(ctx, "NeronVisuals", x + 34, y + 9, 0xFFFFFFFF);
        txt(ctx, "v1.0", x + 34, y + 19, 0xFF77738C);
        ctx.fill(x + 1, y + 34, x + 109, y + 35, 0x20FFFFFF);
        ctx.fill(x + 109, y + 1, x + 110, y + H - 1, 0x20FFFFFF);
        txt(ctx, "§lMODULES", x + 12, y + 40, 0xFF6F6B85);
        txt(ctx, "§lCLIENT", x + 12, y + 122, 0xFF6F6B85);
        for (int i = 0; i < NeronVisuals.CATS.length; i++) {
            boolean sel = query.isEmpty() && NeronVisuals.CATS[i].equals(cat);
            int ty = y + tabY(i);
            if (sel) {
                box(ctx, x + 8, ty, 94, 19, 7, 0x30B48CFF, 0x50685890);
                round(ctx, x + 11, ty + 5, 2, 9, 1, 0xFFFFFFFF);
            }
            int icon = sel ? 0xFFFFFFFF : 0xFF9B98A8;
            for (int k = 0; k < 4; k++) round(ctx, x + 18 + (k % 2) * 5, ty + 5 + (k / 2) * 5, 4, 4, i % 3, icon);
            txt(ctx, NeronVisuals.CATS[i], x + 34, ty + 6, icon);
            String tab = NeronVisuals.CATS[i];
            long count = NeronVisuals.ALL.stream().filter(m -> m.cat.equals(tab)).count();
            if (count > 0) txt(ctx, "" + count, x + 98 - tw("" + count), ty + 6, 0xFF8A87A0);
        }
        // цвет темы кружками, как палитра
        for (int i = 0; i < 6; i++) {
            int dot = x + 11 + i * 16;
            if (NeronVisuals.THEME.opts[0].i == i) round(ctx, dot - 2, y + H - 50, 12, 12, 6, 0xC0FFFFFF);
            round(ctx, dot, y + H - 48, 8, 8, 4, 0xFF000000 | NeronVisuals.rgb(NeronVisuals.THEME.opts[0].values[i]));
        }
        ctx.fill(x + 1, y + H - 34, x + 109, y + H - 33, 0x20FFFFFF);
        if (client.player != null) PlayerSkinDrawer.draw(ctx, client.player.getSkinTextures(), x + 9, y + H - 27, 20);
        txt(ctx, textRenderer.trimToWidth(client.getSession().getUsername(), 70), x + 34, y + H - 26, 0xFFFFFFFF);
        txt(ctx, "Active", x + 34, y + H - 16, 0xFF77738C);

        box(ctx, x + 118, y + 8, W - 126, 20, 8, 0x25FFFFFF, 0x55101118);
        boolean blink = System.currentTimeMillis() / 500 % 2 == 0;
        txt(ctx, binding != null ? "Нажми клавишу для «" + binding.title + "» (Delete: убрать)"
                        : query.isEmpty() ? "Поиск функции..." : query + (blink ? "_" : ""),
                x + 128, y + 14, binding != null ? 0xFFFFD28A : query.isEmpty() ? 0xFF6F6B85 : 0xFFFFFFFF);

        ctx.enableScissor(x + 112, y + 36, x + W - 4, y + H - 6);
        if (query.isEmpty() && cat.equals("Configs")) {
            box(ctx, x + 118, y + 38, W - 190, 20, 8, naming ? 0x90FFFFFF : 0x25FFFFFF, 0xFF17151E);
            txt(ctx, newName.isEmpty() ? "Название нового конфига..." : newName + (naming ? "_" : ""), x + 126, y + 44,
                    newName.isEmpty() ? 0xFF6F6B85 : 0xFFFFFFFF);
            button(ctx, x + W - 68, y + 38, 60, "+ Создать");
            round(ctx, x + 120, y + 66, 4, 4, 2, 0xFF4ADE80);
            txt(ctx, "Активный: " + NeronVisuals.activeConfig + ", сохраняется сам", x + 128, y + 64, 0xFFB9B6C8);
            button(ctx, x + W - 58, y + 61, 50, "Папка");
            ctx.enableScissor(x + 112, y + 82, x + W - 4, y + H - 6);
            List<String> names = NeronVisuals.configs();
            scroll = Math.min(scroll, Math.max(0, names.size() * 36 - (H - 88)));
            for (int i = 0; i < names.size(); i++) {
                String name = names.get(i);
                int cy = y + 82 + i * 36 - scroll;
                boolean active = name.equals(NeronVisuals.activeConfig);
                box(ctx, x + 118, cy, W - 126, 32, 9, active ? 0x70B48CFF : 0x18FFFFFF, active ? 0x60484058 : 0x55101118);
                txt(ctx, textRenderer.trimToWidth(name, 130), x + 126, cy + 6, 0xFFFFFFFF);
                txt(ctx, active ? "• Активен" : "Нажми «Выбрать»", x + 126, cy + 19, active ? 0xFF4ADE80 : 0xFF77738C);
                if (!active) button(ctx, x + W - 148, cy + 6, 54, "Выбрать");
                button(ctx, x + W - 90, cy + 6, 60, "Сохранить");
                if (!name.equals(NeronVisuals.DEFAULT_CONFIG)) button(ctx, x + W - 26, cy + 6, 14, "✕");
            }
            ctx.disableScissor();
        } else {
            scroll = Math.min(scroll, maxScroll());
            List<Module> list = shown();
            for (int i = 0; i < list.size(); i++) {
                Module m = list.get(i);
                int cx = x + 118 + (i % columns()) * 160, cy = y + 36 + i / columns() * 62 - scroll;
                box(ctx, cx, cy, 154, 58, 10, m == settings ? 0xB0B48CFF : 0x18FFFFFF, 0x55101118);
                round(ctx, cx + 8, cy + 10, 3, 3, 1, m.on ? 0xFFFFFFFF : 0xFF77738C);
                txt(ctx, textRenderer.trimToWidth(m.title, 130), cx + 15, cy + 6, m.on ? 0xFFFFFFFF : 0xFFC9C6D6);
                txt(ctx, textRenderer.trimToWidth("ⓘ " + NeronVisuals.about(m), 140), cx + 8, cy + 20, 0xFF77738C);
                ctx.fill(cx + 1, cy + 34, cx + 153, cy + 35, 0x20FFFFFF);
                slidersIcon(ctx, cx + 9, cy + 41, 0xFFC9C6D6);
                gearIcon(ctx, cx + 24, cy + 41, 0xFFC9C6D6);
                keyIcon(ctx, cx + 100, cy + 41, m.key != 0 ? 0xFFFFFFFF : 0xFF77738C);
                if (m.key != 0) {
                    String name = InputUtil.Type.KEYSYM.createFromCode(m.key).getLocalizedText().getString();
                    txt(ctx, textRenderer.trimToWidth(name, 50), cx + 96 - Math.min(50, tw(name)), cy + 42, 0xFF9B98A8);
                }
                toggleSwitch(ctx, cx + 122, cy + 40, m.on);
            }
        }
        ctx.disableScissor();
        if (settings != null) renderSettings(ctx, x + 278, y + 36);
        ctx.getMatrices().pop();
    }

    private static void button(DrawContext ctx, int x, int y, int w, String label) {
        box(ctx, x, y, w, 20, 7, 0x40FFFFFF, 0xFF24222D);
        txt(ctx, label, x + w / 2 - tw(label) / 2, y + 6, 0xFFFFFFFF);
    }

    private void create() {
        NeronVisuals.createConfig(newName);
        newName = "";
        naming = false;
    }

    private void renderSettings(DrawContext ctx, int px, int py) {
        box(ctx, px, py, 156, H - 42, 10, 0x30FFFFFF, 0xB0191A22);
        txt(ctx, textRenderer.trimToWidth(settings.title, 120), px + 8, py + 7, 0xFFFFFFFF);
        txt(ctx, "✕", px + 142, py + 7, 0xFF9B98A8);
        ctx.enableScissor(px + 2, py + 20, px + 154, py + H - 46);
        setScroll = Math.min(setScroll, maxSetScroll());
        int row = py + 21 - setScroll;
        if (settings.opts.length == 0) txt(ctx, "Нет настроек", px + 10, row + 6, 0xFF77738C);
        for (Opt o : settings.opts) {
            int h = rowHeight(o);
            boolean bool = o.values.length == 2 && o.values[0].equals("Да");
            box(ctx, px + 4, row, 148, h, 8, bool && o.yes() ? 0x50FFFFFF : 0x20FFFFFF, bool && o.yes() ? 0x60484058 : 0x50101118);
            txt(ctx, textRenderer.trimToWidth(o.name, bool ? 108 : 90), px + 11, row + 7, 0xFFE2DFEE);
            if (bool) {
                toggleSwitch(ctx, px + 122, row + 5, o.yes());
            } else {
                String value = o == keyOpt ? "..." : o.slider || o.bind ? o.get().trim() : "‹ " + o.get() + " ›";
                int vw = tw(value) + 10;
                box(ctx, px + 147 - vw, row + 4, vw, 14, 5, 0x25FFFFFF, 0xFF201E28);
                txt(ctx, value, px + 152 - vw, row + 7, 0xFFB9B6C8);
                if (o.slider) {
                    int fill = (int) (134 * (o.i / (double) Math.max(1, o.values.length - 1)));
                    round(ctx, px + 11, row + 22, 134, 3, 1, 0xFF34313F);
                    round(ctx, px + 11, row + 22, Math.max(3, fill), 3, 1, 0xFFC9C6D6);
                    round(ctx, px + 10 + fill, row + 20, 3, 7, 1, 0xFFFFFFFF);
                }
            }
            row += h + 3;
        }
        ctx.disableScissor();
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void open(Module m) {
        settings = m;
        setScroll = 0;
        scroll = 0;
        // карточка выбранной функции должна остаться на виду
        int index = shown().indexOf(m);
        scroll = Math.max(0, Math.min(maxScroll(), index * 62 - 62));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int x = left(), y = top();
        if (keyOpt != null) {
            keyOpt.i = -(button + 1);
            keyOpt = null;
            NeronVisuals.save();
            return true;
        }
        binding = null;
        for (int i = 0; i < 6; i++) {
            if (in(mx, my, x + 9 + i * 16, y + H - 50, 12, 12)) {
                NeronVisuals.THEME.opts[0].i = i;
                NeronVisuals.save();
                return true;
            }
        }
        for (int i = 0; i < NeronVisuals.CATS.length; i++) {
            if (in(mx, my, x + 8, y + tabY(i), 94, 19)) {
                cat = NeronVisuals.CATS[i];
                naming = false;
                query = "";
                settings = null;
                scroll = 0;
                return true;
            }
        }
        if (settings != null && in(mx, my, x + 278, y + 36, 156, H - 42)) {
            if (my < y + 56) {
                if (mx >= x + 414) settings = null;
                return true;
            }
            int row = y + 57 - setScroll;
            for (Opt o : settings.opts) {
                int h = rowHeight(o);
                if (my >= row && my < row + h) {
                    if (o.bind) {
                        keyOpt = o;
                    } else if (o.slider) {
                        NeronVisuals.held = o;
                        NeronVisuals.heldX = x + 283;
                        NeronVisuals.heldW = 146;
                        NeronVisuals.slide(mx);
                    } else {
                        o.cycle(button == 1 ? -1 : 1);
                        NeronVisuals.save();
                    }
                    return true;
                }
                row += h + 3;
            }
            return true;
        }
        if (!in(mx, my, x + 112, y + 36, W - 116, H - 42)) return false;
        if (query.isEmpty() && cat.equals("Configs")) {
            naming = in(mx, my, x + 118, y + 38, W - 190, 20);
            if (in(mx, my, x + W - 68, y + 38, 60, 20)) create();
            if (in(mx, my, x + W - 58, y + 61, 50, 20)) {
                NeronVisuals.configDir().toFile().mkdirs();
                Util.getOperatingSystem().open(NeronVisuals.configDir().toFile());
            }
            if (my < y + 82) return true;
            List<String> names = NeronVisuals.configs();
            for (int i = 0; i < names.size(); i++) {
                String name = names.get(i);
                int cy = y + 82 + i * 36 - scroll;
                if (!name.equals(NeronVisuals.activeConfig) && in(mx, my, x + W - 148, cy + 6, 54, 20)) {
                    NeronVisuals.selectConfig(name);
                } else if (in(mx, my, x + W - 90, cy + 6, 60, 20)) {
                    NeronVisuals.saveConfig(name);
                } else if (in(mx, my, x + W - 26, cy + 6, 14, 20)) {
                    NeronVisuals.deleteConfig(name);
                }
            }
            return true;
        }
        List<Module> list = shown();
        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            int cx = x + 118 + (i % columns()) * 160, cy = y + 36 + i / columns() * 62 - scroll;
            if (!in(mx, my, cx, cy, 154, 58)) continue;
            if (button == 1 || in(mx, my, cx + 6, cy + 37, 32, 18)) open(m);
            else if (in(mx, my, cx + 96, cy + 37, 20, 18)) binding = m;
            else NeronVisuals.toggle(m);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (NeronVisuals.held == null) return false;
        NeronVisuals.slide(mx);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (NeronVisuals.held != null) NeronVisuals.save();
        NeronVisuals.held = null;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (settings != null && mx >= left() + 278) {
            setScroll = Math.max(0, Math.min(maxSetScroll(), setScroll - (int) (vertical * 26)));
        } else {
            scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) (vertical * 31)));
        }
        return true;
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (naming) {
            if (newName.length() < 16 && (Character.isLetterOrDigit(chr) || chr == '_' || chr == '-')) newName += chr;
            return true;
        }
        if (binding == null && keyOpt == null && query.length() < 24) {
            query += chr;
            settings = null;
            scroll = 0;
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (keyOpt != null) {
            if (key != GLFW.GLFW_KEY_ESCAPE) {
                keyOpt.i = key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE ? 0 : key;
                NeronVisuals.save();
            }
            keyOpt = null;
            return true;
        }
        if (naming) {
            if (key == GLFW.GLFW_KEY_BACKSPACE && !newName.isEmpty()) newName = newName.substring(0, newName.length() - 1);
            if (key == GLFW.GLFW_KEY_ENTER) create();
            if (key == GLFW.GLFW_KEY_ESCAPE) naming = false;
            return true;
        }
        if (binding != null) {
            if (key != GLFW.GLFW_KEY_ESCAPE) {
                binding.key = key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE ? 0 : key;
                // чтобы функция не переключилась сразу после назначения
                binding.down = true;
                NeronVisuals.save();
            }
            binding = null;
            return true;
        }
        if (key == GLFW.GLFW_KEY_BACKSPACE && !query.isEmpty()) {
            query = query.substring(0, query.length() - 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && settings != null) {
            settings = null;
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    protected void init() {
        if (!opened) {
            openTime = System.currentTimeMillis();
            NeronVisuals.whoosh();
        }
        opened = true;
    }

    @Override
    public void removed() {
        NeronVisuals.held = null;
        NeronVisuals.save();
        NeronVisuals.menuSound(3);
    }

    @Override
    public boolean shouldPause() { return false; }
}
