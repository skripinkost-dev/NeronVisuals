package neron;

import neron.mixin.SessionAccessor;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.session.Session;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;

class Menu extends Screen {
    private static final String[] THEMES = {"Сумерки", "Ночь", "Рассвет"};
    // небо сверху, небо у горизонта, свечение
    private static final int[][] SKY = {
            {0xFF151B28, 0xFF4A4F63, 0xD89A6A}, {0xFF05070F, 0xFF1C2544, 0x6D7BD8}, {0xFF2A2440, 0xFFB0708A, 0xFFC27A}};
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("neronvisuals-menu.properties");
    private static final List<String> NICKS = new ArrayList<>();
    private static Session original;
    private static java.util.concurrent.CompletableFuture<com.mojang.authlib.yggdrasil.ProfileResult> originalProfile;
    private static int theme;
    private static boolean snow = true, loaded;

    private boolean accounts;
    private String input = "";

    Menu() {
        super(Text.literal("NeronVisuals"));
        load();
    }

    private static void load() {
        if (loaded) return;
        loaded = true;
        original = MinecraftClient.getInstance().getSession();
        originalProfile = ((SessionAccessor) MinecraftClient.getInstance()).neron$profile();
        if (!Files.exists(FILE)) return;
        Properties p = new Properties();
        try (Reader in = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
            p.load(in);
            theme = Math.floorMod(Integer.parseInt(p.getProperty("theme", "0")), THEMES.length);
            snow = Boolean.parseBoolean(p.getProperty("snow", "true"));
            for (String n : p.getProperty("nicks", "").split(",")) if (!n.isEmpty()) NICKS.add(n);
            String current = p.getProperty("current", "");
            if (NICKS.contains(current)) use(current);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void save() {
        Properties p = new Properties();
        p.setProperty("theme", String.valueOf(theme));
        p.setProperty("snow", String.valueOf(snow));
        p.setProperty("nicks", String.join(",", NICKS));
        String name = MinecraftClient.getInstance().getSession().getUsername();
        p.setProperty("current", NICKS.contains(name) ? name : "");
        try (Writer out = Files.newBufferedWriter(FILE, StandardCharsets.UTF_8)) {
            p.store(out, "NeronVisuals menu");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /** офлайн-ник: работает в одиночной игре и на серверах без проверки лицензии */
    private static void use(String nick) {
        UUID uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + nick).getBytes(StandardCharsets.UTF_8));
        set(new Session(nick, uuid, "0", Optional.empty(), Optional.empty(), Session.AccountType.LEGACY));
    }

    private static void set(Session session) {
        SessionAccessor client = (SessionAccessor) MinecraftClient.getInstance();
        client.neron$setSession(session);
        client.neron$setProfile(session == original ? originalProfile
                : java.util.concurrent.CompletableFuture.completedFuture(null));
    }

    // ---------- рисование ----------
    private void box(DrawContext ctx, int x, int y, int w, int h, int r, int color) {
        NeronVisuals.round(ctx, x, y, w, h, r, color);
    }

    private void center(DrawContext ctx, String s, int x, int y, int color) {
        NeronVisuals.txt(ctx, s, x - NeronVisuals.tw(s) / 2, y, color);
    }

    private static void line(DrawContext ctx, double x1, double y1, double x2, double y2, int color) {
        int steps = (int) Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1)) * 2 + 1;
        ctx.getMatrices().push();
        ctx.getMatrices().scale(0.5f, 0.5f, 1);
        for (int i = 0; i <= steps; i++) {
            int x = (int) Math.round((x1 + (x2 - x1) * i / steps) * 2), y = (int) Math.round((y1 + (y2 - y1) * i / steps) * 2);
            ctx.fill(x, y, x + 1, y + 1, color);
        }
        ctx.getMatrices().pop();
    }

    private void mountains(DrawContext ctx, int base, int size, double shift, int color) {
        for (int x = 0; x < width; x += 2) {
            double t = x / (double) width;
            double peak = Math.abs(Math.sin(t * 5.3 + shift)) * 0.65 + Math.abs(Math.sin(t * 13.1 + shift * 2)) * 0.25
                    + Math.sin(t * 47 + shift) * 0.04;
            // в середине долина, чтобы было видно закат
            double valley = 0.35 + 0.65 * Math.min(1, Math.abs(t - 0.55) * 3);
            ctx.fill(x, base - (int) (peak * valley * size), x + 2, base, color);
        }
    }

    private void tree(DrawContext ctx, int x, int base, int h) {
        int w = h / 3;
        ctx.fill(x - 1, base - h / 6, x + 2, base, 0xFF0C0F12);
        for (int i = 0; i < 7; i++) {
            int top = base - h + i * h / 8, half = 2 + w * (i + 1) / 14;
            ctx.fill(x - half, top + h / 14, x + half + 1, top + h / 8 + 2, 0xFF111A1D);
            ctx.fill(x - half + 1, top + h / 14, x + half / 2, top + h / 14 + 2, 0xFF39464F);
        }
    }

    private void scene(DrawContext ctx, long now) {
        int[] c = SKY[theme];
        int water = height * 72 / 100;
        ctx.fillGradient(0, 0, width, water, c[0], c[1]);
        for (int i = 6; i > 0; i--) {
            int rx = i * width / 24, ry = i * height / 40;
            box(ctx, width * 55 / 100 - rx, water - height / 7 - ry, rx * 2, ry * 2, ry, 0x14000000 | c[2]);
        }
        mountains(ctx, water, height * 42 / 100, 1.3, 0xB0303A4A);
        mountains(ctx, water, height * 26 / 100, 4.1, 0xE01C2430);
        ctx.fillGradient(0, water - height / 10, width, water, 0x00808A9A, 0x50808A9A);
        ctx.fillGradient(0, water, width, height, 0xFF2A3344, 0xFF07090E);
        for (int i = 0; i < 26; i++) {
            int x = (int) ((i * 131L + now / 90) % width), y = water + 4 + (i * 17) % Math.max(1, height - water - 6);
            ctx.fill(x, y, x + 10 + i % 14, y + 1, 0x18FFFFFF);
        }
        for (int i = 0; i < 16; i++) tree(ctx, i * width / 15 + (i * 37) % 11, water + 2, 16 + (i * 29) % 18);
        // домик на берегу
        int hx = width * 66 / 100, hy = water + 8;
        ctx.fill(hx - 8, hy + 2, hx + 52, hy + 6, 0xFFC9D2DE);
        ctx.fill(hx, hy - 18, hx + 44, hy + 2, 0xFF2B1E17);
        for (int i = 0; i < 16; i++) ctx.fill(hx - 4 + i * 3 / 2, hy - 18 - i, hx + 48 - i * 3 / 2, hy - 17 - i, i < 2 ? 0xFF8E9AAA : 0xFF1C1410);
        for (int i = 0; i < 3; i++) {
            box(ctx, hx + 5 + i * 13, hy - 14, 8, 8, 3, 0x30FFB055);
            ctx.fill(hx + 7 + i * 13, hy - 12, hx + 11 + i * 13, hy - 8, 0xFFFFB055);
        }
        for (int side = 0; side < 2; side++) {
            for (int i = 0; i < 4; i++) {
                int x = side == 0 ? i * width / 22 - 6 : width + 6 - i * width / 22;
                tree(ctx, x, height + 6 - i * height / 16, height * (78 - i * 14) / 100);
            }
        }
        if (!snow) return;
        for (int i = 0; i < 110; i++) {
            double speed = 45 + i % 35;
            int x = (int) Math.floorMod((long) (i * 97 + Math.sin(now / 1400.0 + i) * 14), (long) width);
            int y = (int) ((now / speed + i * 61) % height);
            int s = i % 9 == 0 ? 2 : 1;
            ctx.fill(x, y, x + s, y + s, i % 3 == 0 ? 0xE0FFFFFF : 0x80FFFFFF);
        }
    }

    private void logo(DrawContext ctx, int cx, int cy, long now) {
        double a = now / 1600.0;
        int h = 34, r = 24;
        double[] xs = new double[4], ys = new double[4];
        for (int i = 0; i < 4; i++) {
            xs[i] = cx + Math.cos(a + i * Math.PI / 2) * r;
            ys[i] = cy + Math.sin(a + i * Math.PI / 2) * 6;
        }
        for (int i = 6; i > 0; i--) box(ctx, cx - i * 7, cy - i * 7, i * 14, i * 14, i * 7, 0x06C8D2FF);
        for (int i = 0; i < 4; i++) {
            line(ctx, xs[i], ys[i], cx, cy - h, 0x90E6EAF5);
            line(ctx, xs[i], ys[i], cx, cy + h, 0x60E6EAF5);
            line(ctx, xs[i], ys[i], xs[(i + 1) % 4], ys[(i + 1) % 4], 0x50E6EAF5);
        }
        for (int i = 0; i < 40; i += 2) {
            double a1 = i * Math.PI / 20, a2 = (i + 1) * Math.PI / 20;
            line(ctx, cx + Math.cos(a1) * 40, cy + 6 + Math.sin(a1) * 11, cx + Math.cos(a2) * 40, cy + 6 + Math.sin(a2) * 11, 0x40FFFFFF);
        }
        box(ctx, (int) (cx + Math.cos(a * 2) * 40) - 1, (int) (cy + 6 + Math.sin(a * 2) * 11) - 1, 3, 3, 1, 0xFFFFFFFF);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(cx, cy - 11, 0);
        ctx.getMatrices().scale(2.8f, 2.8f, 1);
        center(ctx, "§lN", 0, 0, 0xFFF2F4FA);
        ctx.getMatrices().pop();
    }

    // нижняя панель: x и ширина кнопок
    private int[] button(int i) {
        int[] widths = {96, 96, 96, 28};
        int x = width / 2 - 171;
        for (int j = 0; j < i; j++) x += widths[j] + 8;
        return new int[]{x, height - 46, widths[i], 28};
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private boolean in(double mx, double my, int[] r) { return in(mx, my, r[0], r[1], r[2], r[3]); }

    private void panel(DrawContext ctx, int x, int y, int w, int h) {
        box(ctx, x - 1, y - 1, w + 2, h + 2, 11, 0x22FFFFFF);
        box(ctx, x, y, w, h, 10, 0xE0101219);
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        long now = System.currentTimeMillis();
        scene(ctx, now);
        int cy = height * 30 / 100;
        logo(ctx, width / 2, cy, now);
        String title = "NERONVISUALS";
        int total = 0;
        for (char ch : title.toCharArray()) total += NeronVisuals.tw("§l" + ch) + 5;
        int x = width / 2 - total / 2;
        for (char ch : title.toCharArray()) {
            NeronVisuals.txt(ctx, "§l" + ch, x, cy + 52, 0xFFFFFFFF);
            x += NeronVisuals.tw("§l" + ch) + 5;
        }
        center(ctx, "v0.9  •  Minecraft 1.21.4", width / 2, cy + 66, 0xFF9AA0B0);

        panel(ctx, 10, 10, 196, 22);
        center(ctx, THEMES[theme], 46, 17, 0xFFE6E9F2);
        center(ctx, snow ? "❄ Снег" : "Без снега", 112, 17, snow ? 0xFFE6E9F2 : 0xFF808696);
        center(ctx, "Ванилла", 174, 17, 0xFF9AA0B0);
        ctx.fill(80, 14, 81, 28, 0x30FFFFFF);
        ctx.fill(144, 14, 145, 28, 0x30FFFFFF);

        panel(ctx, width / 2 - 179, height - 54, 358, 44);
        String[] names = {"Одиночная", "Сетевая игра", "Настройки", "✕"};
        for (int i = 0; i < 4; i++) {
            int[] r = button(i);
            boolean over = !accounts && in(mx, my, r);
            box(ctx, r[0], r[1], r[2], r[3], 9, over ? (i == 3 ? 0xFF9C3040 : 0xFFD6DCEA) : i == 3 ? 0x60702030 : 0x20FFFFFF);
            center(ctx, names[i], r[0] + r[2] / 2, r[1] + 10, over && i != 3 ? 0xFF11131A : 0xFFE6E9F2);
        }
        NeronVisuals.txt(ctx, "NeronVisuals • 1.21.4", 10, height - 14, 0xFF6F7688);
        accountSwitcher(ctx, mx, my, now);
    }

    private void accountSwitcher(DrawContext ctx, int mx, int my, long now) {
        String name = client.getSession().getUsername();
        int x = width - 140;
        panel(ctx, x, 10, 130, 24);
        box(ctx, x + 4, 13, 18, 18, 6, 0x30FFFFFF);
        center(ctx, name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(), x + 13, 18, 0xFFFFFFFF);
        box(ctx, x + 18, 27, 5, 5, 2, 0xFF4ADE80);
        NeronVisuals.txt(ctx, textRenderer.trimToWidth(name, 84), x + 28, 18, 0xFFE6E9F2);
        NeronVisuals.txt(ctx, accounts ? "▴" : "▾", x + 118, 18, 0xFF808696);
        if (!accounts) return;
        int rows = NICKS.size() + 1, h = rows * 18 + 40;
        panel(ctx, x, 40, 130, h);
        for (int i = 0; i < rows; i++) {
            int y = 45 + i * 18;
            String nick = i == 0 ? original.getUsername() : NICKS.get(i - 1);
            boolean active = nick.equals(name);
            box(ctx, x + 4, y, 122, 16, 6, active ? 0x50FFFFFF : in(mx, my, x + 4, y, 122, 16) ? 0x28FFFFFF : 0x10FFFFFF);
            NeronVisuals.txt(ctx, textRenderer.trimToWidth(nick, i == 0 ? 70 : 96), x + 10, y + 4, 0xFFE6E9F2);
            NeronVisuals.txt(ctx, i == 0 ? "§7осн." : "§c✕", x + (i == 0 ? 100 : 113), y + 4, 0xFFFFFFFF);
        }
        int y = 45 + rows * 18 + 4;
        box(ctx, x + 4, y, 100, 18, 6, 0xFF1C1F2A);
        String shown = input.isEmpty() ? "§8Новый ник..." : input + (now / 500 % 2 == 0 ? "_" : "");
        NeronVisuals.txt(ctx, shown, x + 10, y + 5, 0xFFFFFFFF);
        box(ctx, x + 108, y, 18, 18, 6, input.length() >= 3 ? 0xFFD6DCEA : 0x20FFFFFF);
        center(ctx, "+", x + 117, y + 5, input.length() >= 3 ? 0xFF11131A : 0xFF808696);
    }

    // ---------- ввод ----------
    private void add() {
        if (input.length() < 3) return;
        if (!NICKS.contains(input) && NICKS.size() < 6) NICKS.add(input);
        if (NICKS.contains(input)) use(input);
        input = "";
        save();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int x = width - 140;
        if (in(mx, my, x, 10, 130, 24)) {
            accounts = !accounts;
            return true;
        }
        if (accounts) {
            int rows = NICKS.size() + 1;
            for (int i = 0; i < rows; i++) {
                if (!in(mx, my, x + 4, 45 + i * 18, 122, 16)) continue;
                if (i == 0) set(original);
                else if (mx >= x + 108) {
                    String gone = NICKS.remove(i - 1);
                    if (gone.equals(client.getSession().getUsername())) set(original);
                } else use(NICKS.get(i - 1));
                save();
                return true;
            }
            if (in(mx, my, x + 108, 45 + rows * 18 + 4, 18, 18)) add();
            else if (!in(mx, my, x, 40, 130, rows * 18 + 40)) accounts = false;
            return true;
        }
        if (in(mx, my, 10, 10, 70, 22)) {
            theme = (theme + 1) % THEMES.length;
            save();
            return true;
        }
        if (in(mx, my, 80, 10, 64, 22)) {
            snow = !snow;
            save();
            return true;
        }
        if (in(mx, my, 144, 10, 62, 22)) {
            NeronVisuals.toggle(NeronVisuals.MAINMENU);
            client.setScreen(new TitleScreen());
            return true;
        }
        for (int i = 0; i < 4; i++) {
            if (!in(mx, my, button(i))) continue;
            NeronVisuals.menuSound(4);
            switch (i) {
                case 0 -> client.setScreen(new SelectWorldScreen(this));
                case 1 -> client.setScreen(new MultiplayerScreen(this));
                case 2 -> client.setScreen(new OptionsScreen(this, client.options));
                default -> client.scheduleStop();
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean charTyped(char ch, int modifiers) {
        boolean ok = ch == '_' || (ch >= '0' && ch <= '9') || (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z');
        if (accounts && ok && input.length() < 16) input += ch;
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (accounts) {
            if (key == GLFW.GLFW_KEY_BACKSPACE && !input.isEmpty()) input = input.substring(0, input.length() - 1);
            if (key == GLFW.GLFW_KEY_ENTER) add();
            if (key == GLFW.GLFW_KEY_ESCAPE) accounts = false;
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean shouldCloseOnEsc() { return false; }
}
