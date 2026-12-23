package neron;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import org.lwjgl.glfw.GLFW;
import neron.mixin.HandledScreenAccessor;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.option.Perspective;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.particle.ParticlesMode;
import net.minecraft.util.math.RotationAxis;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Style;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Properties;

public class NeronVisuals implements ClientModInitializer {
    static class Opt {
        final String name;
        final String[] values;
        int i;
        Opt(String name, String... values) { this.name = name; this.values = values; }
        String get() { return values[i]; }
        boolean yes() { return get().equals("Да"); }
        void cycle(int d) { i = Math.floorMod(i + d, values.length); }
    }

    static class Module {
        final String id, title, cat;
        final Opt[] opts;
        boolean on, open;
        Module(String id, String title, String cat, Opt... opts) {
            this.id = id; this.title = title; this.cat = cat; this.opts = opts;
            ALL.add(this);
        }
        String opt(int n) { return opts[n].get(); }
    }

    static class Hud {
        final Module m;
        int x, y, w, h;
        Hud(Module m, int x, int y) { this.m = m; this.x = x; this.y = y; HUDS.add(this); }
        float scale() { return Integer.parseInt(m.opt(0).replace("%", "")) / 100f; }
    }

    static final List<Module> ALL = new ArrayList<>();
    static final List<Hud> HUDS = new ArrayList<>();
    static final String[] CATS = {"Visuals", "HUD", "Player", "Helpers", "Косметика", "FPS", "Настройки"};

    static Opt color() { return new Opt("Цвет", "Фиолетовый", "Голубой", "Красный", "Зелёный", "Розовый", "Белый"); }
    static Opt size() { return new Opt("Размер", "100%", "125%", "150%", "75%"); }
    static Opt yes(String name) { return new Opt(name, "Да", "Нет"); }

    static int rgb(String c) {
        return switch (c) {
            case "Голубой" -> 0x35C8FF;
            case "Красный" -> 0xFF3B55;
            case "Зелёный" -> 0x45E67A;
            case "Розовый" -> 0xFF6AD5;
            case "Белый" -> 0xFFFFFF;
            default -> 0x9B5CFF;
        };
    }

    static final Module BRIGHT = new Module("bright", "Fullbright", "Visuals");
    static final Module HIT = new Module("hit", "Hit Particles", "Visuals",
            new Opt("Тип", "Бабблы", "Звёзды", "Кубики", "Шары"),
            new Opt("Количество", "10", "20", "40", "5"), color());
    static final Module SOUND = new Module("sound", "Hit Sound", "Visuals",
            new Opt("Тон", "1.0", "1.5", "2.0", "0.5"), new Opt("Громкость", "50%", "100%", "25%"));
    static final Module JUMP = new Module("jump", "Jump Circles", "Visuals", color(),
            new Opt("Радиус", "Средний", "Большой", "Маленький"));
    static final Module TRAILS = new Module("trails", "Trails", "Visuals", color(),
            new Opt("Высота", "Ноги", "Пояс"));
    static final Module HAT = new Module("hat", "China Hat", "Visuals", color(), yes("Только от 3 лица"));
    static final Module AMBIENT = new Module("ambient", "Ambient Particles", "Visuals",
            new Opt("Тип", "Шары", "Звёзды", "Кубики"), new Opt("Количество", "60", "120", "200", "30"), color());

    static final Module KILL = new Module("kill", "Kill Effect", "Visuals",
            new Opt("Анимация", "Рассыпание", "Души", "Молния", "Осколки", "Воронка",
                    "Фейерверк", "Заморозка", "Бабочки", "Бездна", "Луч"),
            color(), new Opt("Скорость", "1.0x", "1.5x", "2.0x", "0.5x"),
            yes("Игроки"), yes("Мобы"), yes("Звук"));
    static final Module PEARL = new Module("pearl", "Pearl Trajectory", "Visuals", color());
    static final Module CROSS = new Module("cross", "Прицел-кольцо", "Visuals", color(),
            new Opt("Радиус", "6", "8", "10", "4"));

    static class Fx {
        final double x, y, z, height;
        final long start = System.currentTimeMillis();
        Fx(LivingEntity e) { x = e.getX(); y = e.getY(); z = e.getZ(); height = e.getHeight(); }
    }

    private static final Map<LivingEntity, Long> ATTACKED = new HashMap<>();
    private static final List<Fx> EFFECTS = new ArrayList<>();

    static final Module MARK = new Module("mark", "Watermark", "HUD", size(), color(),
            yes("Название"), yes("Ник"), yes("IP сервера"), yes("Ping"), yes("TPS"), yes("FPS"));
    static final Module TARGET = new Module("target", "Target HUD", "HUD", size(), color(),
            new Opt("Форма", "Закруглённый", "Круглый", "Квадратный"));
    static final Module COORDS = new Module("coords", "Координаты", "HUD", size(), color());
    static final Module ARMOR = new Module("armor", "Броня", "HUD", size(), color(),
            new Opt("Расположение", "В столбик", "В строку"));

    static final Module SPRINT = new Module("sprint", "Sprint", "Player");
    static final Module RESPAWN = new Module("respawn", "Auto Respawn", "Player");

    static final Module CRYSTAL = new Module("crystal", "Crystal Optimizer", "Helpers");


    static final Module HALO = new Module("halo", "Нимб", "Visuals", color(), yes("Только от 3 лица"));
    static final Module BLOCK = new Module("block", "Block Highlight", "Visuals", color());
    static final Module BOXES = new Module("boxes", "Hitboxes", "Visuals", color(),
            new Opt("Стиль", "Полоски", "Уголки", "С заливкой"), new Opt("Кто", "Все", "Игроки", "Мобы"));
    static final Module RING = new Module("ring", "Target Render", "Visuals", color(),
            new Opt("Стиль", "Кольцо", "Спираль", "Корона", "Звёзды", "Кристаллы"));
    static final Module CRIT = new Module("crit", "Звук крита", "Visuals", new Opt("Тон", "1.0", "1.5", "2.0", "0.5"));
    static final Module GPS = new Module("gps", "GPS (точка на H)", "HUD", size(), color());
    static final Module LOG = new Module("log", "Лог предметов", "HUD", size(), color());
    static final Module STREAMER = new Module("streamer", "Streamer Mode", "HUD");
    static final Module EAT = new Module("eat", "Auto Eat", "Player");

    private static Vec3d point;
    private static boolean eating;
    private static final Map<String, Integer> ITEMS = new HashMap<>();
    private static final List<String> PICKED = new ArrayList<>();
    private static long pickedTime;

    static final Module TOTEM = new Module("totem", "Totem Tracker", "HUD", size(), color());
    static final Module COOL = new Module("cool", "Cooldowns", "HUD", size(), color());
    static final Module TOTEMFX = new Module("totemfx", "Totem Particles", "Visuals", color());
    static final Module THEME = new Module("theme", "Тема меню", "HUD", color());
    private static int lastTotems = -1;

    static final Module TIME = new Module("time", "Time Changer", "Visuals",
            new Opt("Время", "День", "Закат", "Ночь", "Рассвет"));
    static final Module WEATHER = new Module("weather", "Убрать дождь", "Visuals");
    static final Module PEARLFX = new Module("pearlfx", "Pearl Particles", "Visuals", color());

    static final Module EFFECTHUD = new Module("effects", "Зелья", "HUD", size(), color());
    static final Module SOUNDS = new Module("sounds", "Звуки меню", "HUD",
            new Opt("Звук", "Клик", "Колокольчик", "Опыт", "Пузырь"), new Opt("Громкость", "50%", "100%", "25%"),
            yes("При открытии"), yes("При закрытии"), yes("При включении"));
    static final Module FONT = new Module("font", "Красивый шрифт", "HUD");

    private static final List<double[]> RINGS = new ArrayList<>();
    private static final List<double[]> TRAIL = new ArrayList<>();
    private static final Style SLAB = Style.EMPTY.withFont(Identifier.of("neronvisuals", "slab"));

    static final Module NOHURT = new Module("nohurt", "No Hurt Cam", "Visuals");
    static final Module SWING = new Module("swing", "Swing Animation", "Visuals",
            new Opt("Стиль", "Рубящий", "Тычок", "Вращение", "Плавный"), new Opt("Сила", "100%", "150%", "60%"));
    static final Module HOTBAR = new Module("hotbar", "Hotbar", "HUD", color());
    static final Module FREELOOK = new Module("freelook", "FreeLook (держи V)", "Player");
    static final Module SCROLLER = new Module("scroller", "Item Scroller", "Player");
    static final Module MAINMENU = new Module("mainmenu", "Главное меню", "Настройки");
    static final Module VIS = new Module("vis", "Стиль визуалов", "Настройки",
            new Opt("Свечение", "100%", "140%", "60%"), new Opt("Размер эффектов", "100%", "150%", "70%"),
            new Opt("Скорость эффектов", "100%", "150%", "60%"));

    public static boolean looking;
    public static float lookYaw, lookPitch;
    private static Perspective oldView;
    private static Module popup;
    private static int popupX, popupY;
    private static final List<double[]> HITS = new ArrayList<>();

    static float percent(Opt o) { return Integer.parseInt(o.get().replace("%", "")) / 100f; }

    public static boolean noHurtCam() { return NOHURT.on; }

    public static boolean swing(MatrixStack m, Arm arm, float progress) {
        if (!SWING.on) return false;
        int side = arm == Arm.RIGHT ? 1 : -1;
        float k = percent(SWING.opts[1]);
        float wave = (float) Math.sin(Math.sqrt(progress) * Math.PI) * k;
        switch (SWING.opt(0)) {
            case "Тычок" -> m.translate(0, 0, -0.6f * wave);
            case "Вращение" -> m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-360 * progress));
            case "Плавный" -> {
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * -30 * wave));
                m.translate(0, -0.15f * wave, 0);
            }
            default -> {
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 45));
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * -20 * wave));
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-80 * wave));
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -45));
            }
        }
        return true;
    }

    public static boolean hotbar(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!HOTBAR.on || mc.player == null || mc.player.isSpectator()) return false;
        int accent = rgb(HOTBAR.opt(0));
        int x = ctx.getScaledWindowWidth() / 2 - 91, y = ctx.getScaledWindowHeight() - 24;
        round(ctx, x - 2, y - 2, 186, 25, 9, 0x60000000 | accent);
        round(ctx, x - 1, y - 1, 184, 23, 8, 0xE00F0E17);
        var inv = mc.player.getInventory();
        round(ctx, x + 1 + inv.selectedSlot * 20, y + 1, 20, 19, 6, 0x90000000 | accent);
        for (int i = 0; i < 9; i++) {
            ItemStack st = inv.getStack(i);
            ctx.drawItem(st, x + 3 + i * 20, y + 2);
            ctx.drawStackOverlay(mc.textRenderer, st, x + 3 + i * 20, y + 2);
        }
        ItemStack off = mc.player.getOffHandStack();
        if (!off.isEmpty()) {
            round(ctx, x - 29, y - 2, 24, 25, 8, 0xE00F0E17);
            ctx.drawItem(off, x - 25, y + 2);
            ctx.drawStackOverlay(mc.textRenderer, off, x - 25, y + 2);
        }
        return true;
    }

    static String about(Module m) {
        return switch (m.id) {
            case "bright" -> "Убирает темноту";
            case "hit" -> "Светящиеся эффекты при ударе";
            case "kill" -> "Анимация при убийстве";
            case "ring" -> "Подсвечивает цель атаки";
            case "swing" -> "Меняет анимацию удара";
            case "nohurt" -> "Убирает тряску камеры";
            case "hotbar" -> "Кастомный хотбар";
            case "freelook" -> "Осмотр без поворота игрока";
            case "scroller" -> "Колёсико перекладывает предметы";
            case "boxes" -> "Линии вокруг игроков и мобов";
            case "mainmenu" -> "Своё главное меню игры";
            case "vis" -> "Общие настройки эффектов";
            case "dog" -> "Питомец бегает за тобой";
            case "wings" -> "Крылья из перьев";
            case "cape" -> "Развевается при беге";
            case "sky" -> "Небо, облака и туман";
            case "optim" -> "Настройки игры для FPS";
            default -> "ПКМ: настройки";
        };
    }

    static final Module DOG = new Module("dog", "Такса", "Косметика",
            new Opt("Окрас", "Чёрный", "Рыжий", "Шоколадный", "Белый"), new Opt("Размер", "100%", "140%", "70%"));
    static final Module WINGS = new Module("wings", "Крылья", "Косметика", color(),
            new Opt("Размер", "100%", "130%", "75%"), yes("Только от 3 лица"));
    static final Module CAPE = new Module("cape", "Плащ", "Косметика", color(), yes("Только от 3 лица"));
    static final Module SKY = new Module("sky", "Цвет неба", "Visuals",
            new Opt("Небо", "Фиолетовое", "Розовое", "Закат", "Синее", "Мятное", "Красное", "Чёрное"));

    private static Vec3d dogPos;
    private static float dogYaw;
    private static double dogStep, dogWalk;
    private static long dogTime;

    public static int skyColor() {
        if (!SKY.on) return -1;
        return switch (SKY.opt(0)) {
            case "Розовое" -> 0xE88BD0;
            case "Закат" -> 0xF2955A;
            case "Синее" -> 0x2E4A9E;
            case "Мятное" -> 0x6FD6C0;
            case "Красное" -> 0x8C2233;
            case "Чёрное" -> 0x07060D;
            default -> 0x7B5BC9;
        };
    }

    private static void cosmetics(VertexConsumerProvider out, MatrixStack matrices, float delta, long now) {
        MinecraftClient mc = MinecraftClient.getInstance();
        var p = mc.player;
        if (p.isInvisible() || p.isSpectator()) return;
        Cosmetics c = new Cosmetics(out, matrices);
        Vec3d me = p.getLerpedPos(delta);
        float yaw = MathHelper.lerpAngleDegrees(delta, p.prevBodyYaw, p.bodyYaw);
        boolean first = mc.options.getPerspective().isFirstPerson();
        double shoulders = p.isSneaking() ? 1.15 : 1.4;
        double speed = Math.hypot(p.getX() - p.prevX, p.getZ() - p.prevZ);
        boolean upright = !p.isSwimming() && !p.isGliding() && !p.isSleeping();

        c.at(me, yaw);
        if (WINGS.on && upright && !(WINGS.opts[2].yes() && first)) {
            c.wings(shoulders, Math.sin(now / (p.isOnGround() ? 500.0 : 120.0)), rgb(WINGS.opt(0)), percent(WINGS.opts[1]));
        }
        if (CAPE.on && upright && !(CAPE.opts[1].yes() && first)) c.cape(shoulders, speed, now, rgb(CAPE.opt(0)));

        if (!DOG.on) {
            dogPos = null;
            return;
        }
        // такса бежит за игроком и останавливается чуть сбоку
        double a = Math.toRadians(yaw);
        Vec3d home = me.add(Math.sin(a) * 0.9 + Math.cos(a) * 0.9, 0, -Math.cos(a) * 0.9 + Math.sin(a) * 0.9);
        if (dogPos == null || dogPos.distanceTo(me) > 12) {
            dogPos = home;
            dogYaw = yaw;
        }
        double passed = Math.min(0.1, (now - dogTime) / 1000.0);
        dogTime = now;
        Vec3d to = home.subtract(dogPos);
        double flat = Math.hypot(to.x, to.z), move = flat * Math.min(1, passed * 4);
        if (flat > 0.15) {
            float want = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
            dogYaw = MathHelper.lerpAngleDegrees((float) Math.min(1, passed * 10), dogYaw, want);
        }
        dogPos = dogPos.add(to.multiply(Math.min(1, passed * 4)));
        dogWalk = Math.min(1, move / Math.max(0.001, passed) / 1.5);
        dogStep += move * 12;
        float scale = percent(DOG.opts[1]);
        int body = switch (DOG.opt(0)) {
            case "Рыжий" -> 0xA8561F;
            case "Шоколадный" -> 0x54301D;
            case "Белый" -> 0xE8E2D8;
            default -> 0x221C1A;
        };
        matrices.push();
        matrices.translate(dogPos.x, dogPos.y, dogPos.z);
        matrices.scale(scale, scale, scale);
        c.at(Vec3d.ZERO, dogYaw);
        c.dog(dogStep, dogWalk, now, body);
        matrices.pop();
    }

    static final Module OPTIM = new Module("optim", "Оптимизация игры", "FPS",
            new Opt("Прорисовка", "Не менять", "4", "6", "8", "12", "16"),
            new Opt("Симуляция", "Не менять", "5", "8", "12"),
            new Opt("Частицы", "Не менять", "Минимум", "Меньше", "Все"),
            new Opt("Облака", "Не менять", "Выкл", "Быстрые", "Красивые"),
            new Opt("Тени существ", "Не менять", "Выкл", "Вкл"),
            new Opt("Дальность существ", "Не менять", "50%", "75%", "100%"),
            new Opt("Смешивание биомов", "Не менять", "0", "1", "2"),
            new Opt("Макс. FPS", "Не менять", "60", "120", "240", "260"),
            new Opt("Верт. синхронизация", "Не менять", "Выкл", "Вкл"));

    // меняет обычные настройки игры; «Не менять» оставляет как есть
    private static void optimize() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!OPTIM.on || mc.options == null) return;
        var o = mc.options;
        Opt[] v = OPTIM.opts;
        if (v[0].i > 0) o.getViewDistance().setValue(Integer.parseInt(v[0].get()));
        if (v[1].i > 0) o.getSimulationDistance().setValue(Integer.parseInt(v[1].get()));
        if (v[2].i > 0) o.getParticles().setValue(v[2].i == 1 ? ParticlesMode.MINIMAL
                : v[2].i == 2 ? ParticlesMode.DECREASED : ParticlesMode.ALL);
        if (v[3].i > 0) o.getCloudRenderMode().setValue(v[3].i == 1 ? CloudRenderMode.OFF
                : v[3].i == 2 ? CloudRenderMode.FAST : CloudRenderMode.FANCY);
        if (v[4].i > 0) o.getEntityShadows().setValue(v[4].i == 2);
        if (v[5].i > 0) o.getEntityDistanceScaling().setValue((double) percent(v[5]));
        if (v[6].i > 0) o.getBiomeBlendRadius().setValue(Integer.parseInt(v[6].get()));
        if (v[7].i > 0) o.getMaxFps().setValue(Integer.parseInt(v[7].get()));
        if (v[8].i > 0) o.getEnableVsync().setValue(v[8].i == 2);
        o.write();
    }

    static {
        new Hud(EFFECTHUD, 6, 240);
        new Hud(TOTEM, 6, 190);
        new Hud(COOL, 6, 215);
        new Hud(GPS, 6, 140);
        new Hud(LOG, 6, 165);
        new Hud(MARK, 6, 6);
        new Hud(COORDS, 6, 30);
        new Hud(ARMOR, 6, 52);
        new Hud(TARGET, 240, 150);
    }

    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("neronvisuals.properties");
    private static boolean wasOnGround;
    private static Hud drag;
    private static int dragX, dragY;
    private static LivingEntity target;
    private static long targetTime, tpsStart, tpsWorldTime;
    private static Object tpsWorld;
    private static String tps = "...";

    @Override
    public void onInitializeClient() {
        FONT.on = true;
        MAINMENU.on = true;
        SOUNDS.on = true;
        load();
        WorldRenderEvents.AFTER_ENTITIES.register(NeronVisuals::renderWorld);
        KeyBinding menu = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "NeronVisuals меню", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "NeronVisuals"));

        KeyBinding gpsKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "GPS: поставить точку", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, "NeronVisuals"));

        KeyBinding lookKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "FreeLook (держать)", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, "NeronVisuals"));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (MAINMENU.on && mc.currentScreen instanceof TitleScreen) mc.setScreen(new Menu());
            boolean hold = FREELOOK.on && lookKey.isPressed() && mc.player != null && mc.currentScreen == null;
            if (hold && !looking) {
                lookYaw = mc.player.getYaw();
                lookPitch = mc.player.getPitch();
                oldView = mc.options.getPerspective();
                mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
            } else if (!hold && looking) {
                mc.options.setPerspective(oldView);
            }
            looking = hold;
            while (gpsKey.wasPressed()) if (GPS.on && mc.player != null) point = mc.player.getPos();
            while (menu.wasPressed()) mc.setScreen(new Gui());
            if (mc.player == null || mc.world == null || mc.isPaused()) return;
            tick(mc);
        });

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (!world.isClient) return ActionResult.PASS;
            MinecraftClient mc = MinecraftClient.getInstance();
            // кристалл пропадает у тебя сразу, не дожидаясь ответа сервера
            if (CRYSTAL.on && entity instanceof EndCrystalEntity && !player.isSpectator()
                    && !player.hasStatusEffect(StatusEffects.WEAKNESS)) entity.discard();
            if (entity instanceof LivingEntity living) ATTACKED.put(living, System.currentTimeMillis());
            if (HIT.on) {
                HITS.add(new double[]{entity.getX(), entity.getY() + entity.getHeight() * 0.65, entity.getZ(),
                        System.currentTimeMillis(), world.random.nextInt(100000)});
            }
            if (CRIT.on && player.fallDistance > 0 && !player.isOnGround() && !player.isTouchingWater()
                    && !player.isClimbing()) {
                player.playSound(SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1f, Float.parseFloat(CRIT.opt(0)));
            }
            if (SOUND.on) {
                float volume = Integer.parseInt(SOUND.opt(1).replace("%", "")) / 100f;
                player.playSound(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, volume, Float.parseFloat(SOUND.opt(0)));
            }
            return ActionResult.PASS;
        });

        HudRenderCallback.EVENT.register((ctx, counter) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player == null || mc.options.hudHidden) return;
            boolean editing = mc.currentScreen instanceof ChatScreen;
            for (Hud hud : HUDS) if (hud.m.on) draw(ctx, mc, hud, editing);
            if (CROSS.on && mc.options.getPerspective().isFirstPerson()) {
                int radius = Integer.parseInt(CROSS.opt(1));
                for (int i = 0; i < 48; i++) {
                    double a = i * Math.PI / 24;
                    int x = ctx.getScaledWindowWidth() / 2 + (int) Math.round(Math.cos(a) * radius);
                    int y = ctx.getScaledWindowHeight() / 2 + (int) Math.round(Math.sin(a) * radius);
                    ctx.fill(x, y, x + 1, y + 1, 0xFF000000 | rgb(CROSS.opt(0)));
                }
            }
        });

        // редактор HUD, когда открыт чат
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof HandledScreen<?> handled) {
                ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, horizontal, vertical) -> {
                    var slot = ((HandledScreenAccessor) handled).neron$focusedSlot();
                    if (!SCROLLER.on || slot == null || !slot.hasStack()) return true;
                    client.interactionManager.clickSlot(handled.getScreenHandler().syncId, slot.id, 0,
                            SlotActionType.QUICK_MOVE, client.player);
                    return false;
                });
            }
            if (!(screen instanceof ChatScreen)) return;
            drag = null;
            popup = null;
            ScreenMouseEvents.allowMouseClick(screen).register((s, mx, my, button) -> {
                if (popup != null) {
                    int row = (int) Math.floor((my - popupY - 20) / 16);
                    if (mx >= popupX && mx < popupX + 170 && my >= popupY && my < popupY + 24 + popup.opts.length * 16) {
                        if (my >= popupY + 20 && row < popup.opts.length) {
                            popup.opts[row].cycle(button == 1 ? -1 : 1);
                            save();
                        }
                        return false;
                    }
                    popup = null;
                }
                Hud hud = at(mx, my);
                if (hud == null) return true;
                if (button == 1) {
                    popup = hud.m;
                    popupX = (int) Math.min(mx, s.width - 174);
                    popupY = (int) Math.max(2, Math.min(my, s.height - 28 - popup.opts.length * 16));
                } else {
                    drag = hud;
                    dragX = (int) mx - hud.x;
                    dragY = (int) my - hud.y;
                }
                return false;
            });
            ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, horizontal, vertical) -> {
                Hud hud = at(mx, my);
                if (hud == null) return true;
                String[] order = {"75%", "100%", "125%", "150%"};
                int n = java.util.Arrays.asList(order).indexOf(hud.m.opt(0));
                n = Math.max(0, Math.min(3, n + (vertical > 0 ? 1 : -1)));
                hud.m.opts[0].i = java.util.Arrays.asList(hud.m.opts[0].values).indexOf(order[n]);
                save();
                return false;
            });
            ScreenMouseEvents.afterMouseRelease(screen).register((s, mx, my, button) -> {
                if (drag != null) save();
                drag = null;
            });
            ScreenEvents.afterRender(screen).register((s, ctx, mx, my, delta) -> {
                if (drag != null) {
                    drag.x = Math.max(0, Math.min(s.width - drag.w, mx - dragX));
                    drag.y = Math.max(0, Math.min(s.height - drag.h, my - dragY));
                }
                if (popup == null) return;
                ctx.getMatrices().push();
                ctx.getMatrices().translate(0, 0, 400);
                round(ctx, popupX, popupY, 170, 24 + popup.opts.length * 16, 9, 0xF5121019);
                txt(ctx, popup.title, popupX + 8, popupY + 6, 0xFF000000 | rgb(THEME.opt(0)));
                for (int i = 0; i < popup.opts.length; i++) {
                    int y = popupY + 20 + i * 16;
                    Opt o = popup.opts[i];
                    round(ctx, popupX + 4, y, 162, 15, 5, 0xFF1D1B29);
                    txt(ctx, o.name, popupX + 9, y + 3, 0xFFBDB8D6);
                    txt(ctx, o.get(), popupX + 161 - tw(o.get()), y + 3, 0xFFB894FF);
                }
                ctx.getMatrices().pop();
            });
        });
    }

    static Hud at(double mx, double my) {
        for (Hud h : HUDS) {
            if (h.m.on && mx >= h.x && mx < h.x + h.w && my >= h.y && my < h.y + h.h) return h;
        }
        return null;
    }

    static ParticleEffect particle(String type, String color) {
        return switch (type) {
            case "Сердечки" -> ParticleTypes.HEART;
            case "Снежинки" -> ParticleTypes.SNOWFLAKE;
            case "Крит" -> ParticleTypes.CRIT;
            case "Пузыри" -> ParticleTypes.BUBBLE_POP;
            case "Цветная пыль" -> new DustParticleEffect(rgb(color), 1f);
            default -> ParticleTypes.END_ROD;
        };
    }

    // напрямую через particleManager, чтобы настройка «Частицы: минимум» не скрывала эффекты
    static void spawn(MinecraftClient mc, ParticleEffect fx, double x, double y, double z, double vx, double vy, double vz) {
        mc.particleManager.addParticle(fx, x, y, z, vx, vy, vz);
    }

    private static void tick(MinecraftClient mc) {
        var p = mc.player;
        var r = mc.world.random;
        if (BRIGHT.on) p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 400, 0, false, false, false));
        if (SPRINT.on && p.input.movementForward > 0 && !p.isSneaking() && !p.horizontalCollision
                && !p.isUsingItem() && p.getHungerManager().getFoodLevel() > 6) p.setSprinting(true);
        if (RESPAWN.on && mc.currentScreen instanceof DeathScreen) {
            p.requestRespawn();
            mc.setScreen(null);
        }
        if (JUMP.on && wasOnGround && !p.isOnGround() && p.getVelocity().y > 0) {
            RINGS.add(new double[]{p.getX(), p.getY() + 0.03, p.getZ(), System.currentTimeMillis()});
        }
        wasOnGround = p.isOnGround();
        double dx = p.getX() - p.prevX, dz = p.getZ() - p.prevZ;
        if (TRAILS.on && dx * dx + dz * dz > 0.001) {
            TRAIL.add(new double[]{p.getX(), p.getY(), p.getZ(), System.currentTimeMillis()});
        }
        kills(mc);
        if (TIME.on) {
            long day = switch (TIME.opt(0)) { case "Закат" -> 12500L; case "Ночь" -> 18000L; case "Рассвет" -> 23200L; default -> 6000L; };
            mc.world.getLevelProperties().setTimeOfDay(day);
        }
        if (WEATHER.on) {
            mc.world.setRainGradient(0f);
            mc.world.setThunderGradient(0f);
        }
        if (PEARLFX.on) {
            var fx = new DustParticleEffect(rgb(PEARLFX.opt(0)), 1f);
            for (var e : mc.world.getEntities()) {
                if (e instanceof EnderPearlEntity) spawn(mc, fx, e.getX(), e.getY(), e.getZ(), 0, 0, 0);
            }
        }
        int totems = totems(mc);
        if (TOTEMFX.on && lastTotems > totems && mc.currentScreen == null && p.hurtTime > 0) {
            var fx = new DustParticleEffect(rgb(TOTEMFX.opt(0)), 1.3f);
            for (int i = 0; i < 80; i++) {
                spawn(mc, fx, p.getX() + r.nextGaussian(), p.getY() + r.nextDouble() * 2.5, p.getZ() + r.nextGaussian(), 0, 0, 0);
            }
        }
        lastTotems = totems;
        extras(mc);
        if (mc.targetedEntity instanceof LivingEntity e) {
            target = e;
            targetTime = System.currentTimeMillis();
        }
        long now = System.nanoTime(), time = mc.world.getTime();
        if (tpsWorld != mc.world) {
            tps = "...";
        } else if (now - tpsStart < 10_000_000_000L) {
            return;
        } else {
            tps = String.format("%.1f", Math.max(0, Math.min(20, (time - tpsWorldTime) / ((now - tpsStart) / 1e9))));
        }
        tpsWorld = mc.world;
        tpsStart = now;
        tpsWorldTime = time;
    }

    private static void kills(MinecraftClient mc) {
        var it = ATTACKED.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            LivingEntity e = entry.getKey();
            if (e.getWorld() != mc.world || System.currentTimeMillis() - entry.getValue() > 6000) {
                it.remove();
            } else if (e.isDead()) {
                it.remove();
                boolean wanted = e instanceof PlayerEntity ? KILL.opts[3].yes() : KILL.opts[4].yes();
                if (!KILL.on || !wanted) continue;
                EFFECTS.add(new Fx(e));
                if (KILL.opts[5].yes()) {
                    var sound = switch (KILL.opt(0)) {
                        case "Молния" -> SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER;
                        case "Фейерверк" -> SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST;
                        case "Осколки", "Заморозка" -> SoundEvents.BLOCK_GLASS_BREAK;
                        default -> SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP;
                    };
                    mc.player.playSound(sound, 1f, 1f);
                }
            }
        }
        float speed = Float.parseFloat(KILL.opt(2).replace("x", "")) * percent(VIS.opts[2]);
        EFFECTS.removeIf(fx -> !KILL.on || (System.currentTimeMillis() - fx.start) * speed > 1800);
    }

    private static void extras(MinecraftClient mc) {
        var p = mc.player;
        boolean hungry = EAT.on && mc.currentScreen == null && p.getHungerManager().getFoodLevel() <= 14
                && p.getMainHandStack().contains(DataComponentTypes.FOOD);
        if (hungry) {
            mc.options.useKey.setPressed(true);
            eating = true;
        } else if (eating) {
            mc.options.useKey.setPressed(false);
            eating = false;
        }
        if (mc.currentScreen == null) {
            Map<String, Integer> now = new HashMap<>();
            for (int i = 0; i < p.getInventory().size(); i++) {
                ItemStack st = p.getInventory().getStack(i);
                if (!st.isEmpty()) now.merge(st.getName().getString(), st.getCount(), Integer::sum);
            }
            if (LOG.on && !ITEMS.isEmpty()) {
                for (var entry : now.entrySet()) {
                    int added = entry.getValue() - ITEMS.getOrDefault(entry.getKey(), 0);
                    if (added <= 0) continue;
                    PICKED.add("+" + added + " " + entry.getKey());
                    if (PICKED.size() > 5) PICKED.remove(0);
                    pickedTime = System.currentTimeMillis();
                }
            }
            ITEMS.clear();
            ITEMS.putAll(now);
        }
        if (System.currentTimeMillis() - pickedTime > 5000) PICKED.clear();
    }

    private static void circle(MinecraftClient mc, int rgb, double x, double y, double z, double radius, int points) {
        var fx = new DustParticleEffect(rgb, 0.7f);
        for (int i = 0; i < points; i++) {
            double a = i * Math.PI * 2 / points;
            spawn(mc, fx, x + Math.cos(a) * radius, y, z + Math.sin(a) * radius, 0, 0, 0);
        }
    }

    private static int totems(MinecraftClient mc) {
        int count = 0;
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            ItemStack st = mc.player.getInventory().getStack(i);
            if (st.isOf(Items.TOTEM_OF_UNDYING)) count += st.getCount();
        }
        return count;
    }

    static Text styled(String s) {
        return FONT.on ? Text.literal(s).setStyle(SLAB) : Text.literal(s);
    }

    static void txt(DrawContext ctx, String s, int x, int y, int color) {
        ctx.drawTextWithShadow(MinecraftClient.getInstance().textRenderer, styled(s), x, y, color);
    }

    static int tw(String s) {
        return MinecraftClient.getInstance().textRenderer.getWidth(styled(s));
    }

    static void panel(DrawContext ctx, int w, int h, int r, int accent) {
        round(ctx, 0, 0, w, h, r, (accent & 0xFFFFFF) | 0x60000000);
        round(ctx, 1, 1, w - 2, h - 2, Math.max(0, r - 1), 0xE00F0E17);
    }

    static void menuSound(int which) {
        if (!SOUNDS.on || !SOUNDS.opts[which].yes()) return;
        var sound = switch (SOUNDS.opt(0)) {
            case "Колокольчик" -> SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME;
            case "Опыт" -> SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP;
            case "Пузырь" -> SoundEvents.BLOCK_BUBBLE_COLUMN_BUBBLE_POP;
            default -> SoundEvents.BLOCK_LEVER_CLICK;
        };
        float volume = Integer.parseInt(SOUNDS.opt(1).replace("%", "")) / 100f;
        float pitch = which == 3 ? 0.8f : 1.2f;
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(sound, pitch, volume));
    }

    // ---------- рендер в мире ----------
    private static void renderWorld(WorldRenderContext context) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null || context.consumers() == null) return;
        var p = mc.player;
        float delta = context.tickCounter().getTickDelta(false);
        long now = System.currentTimeMillis();
        MatrixStack matrices = context.matrixStack();
        Vec3d cam = context.camera().getPos();
        matrices.push();
        matrices.translate(-cam.x, -cam.y, -cam.z);
        var out = context.consumers();
        Vec3d me = p.getLerpedPos(delta);
        boolean first = mc.options.getPerspective().isFirstPerson();

        RINGS.removeIf(r -> !JUMP.on || now - r[3] > 900);
        for (double[] r : RINGS) {
            float t = (now - (long) r[3]) / 900f;
            double max = switch (JUMP.opt(1)) { case "Большой" -> 2.2; case "Маленький" -> 0.9; default -> 1.5; };
            double radius = 0.2 + max * Math.sin(t * Math.PI / 2);
            int alpha = (int) (220 * (1 - t));
            int c = rgb(JUMP.opt(0));
            band(out, matrices, r[0], r[1], r[2], radius * 0.7, radius, c, 0, alpha);
            new Glow(out, matrices, context.camera(), percent(VIS.opts[0])).ring(new Vec3d(r[0], r[1] + 0.01, r[2]), radius, 0.14, c, alpha);
        }

        TRAIL.removeIf(q -> !TRAILS.on || now - q[3] > 600);
        double base = TRAILS.opt(1).equals("Пояс") ? 0.7 : 0.05;
        for (int i = 1; i < TRAIL.size(); i++) {
            double[] a = TRAIL.get(i - 1), b = TRAIL.get(i);
            if (b[3] - a[3] > 150) continue;
            int alpha = (int) (170 * (1 - (now - b[3]) / 600.0));
            int c = (Math.max(0, alpha) << 24) | rgb(TRAILS.opt(0));
            quad(out, matrices, c, c,
                    new Vec3d(a[0], a[1] + base, a[2]), new Vec3d(b[0], b[1] + base, b[2]),
                    new Vec3d(b[0], b[1] + base + 0.5, b[2]), new Vec3d(a[0], a[1] + base + 0.5, a[2]));
        }

        if (HAT.on && !(HAT.opts[1].yes() && first)) {
            double top = me.y + p.getHeight() + 0.3, rim = top - 0.28;
            int c = rgb(HAT.opt(0));
            Vec3d tip = new Vec3d(me.x, top, me.z);
            for (int i = 0; i < 48; i++) {
                Vec3d a = around(me.x, rim, me.z, 0.6, i, 48), b = around(me.x, rim, me.z, 0.6, i + 1, 48);
                quad(out, matrices, 0xC0000000 | c, 0x70000000 | c, tip, tip, b, a);
                line(out, matrices, a, b, 0xFF000000 | c);
            }
        }
        if (HALO.on && !(HALO.opts[1].yes() && first)) {
            double y = me.y + p.getHeight() + 0.3 + Math.sin(now / 300.0) * 0.04;
            int c = rgb(HALO.opt(0));
            band(out, matrices, me.x, y, me.z, 0.24, 0.34, c, 255, 255);
            band(out, matrices, me.x, y, me.z, 0.34, 0.48, c, 140, 0);
        }
        renderGlow(context, out, matrices, delta, now);
        cosmetics(out, matrices, delta, now);
        if (BLOCK.on && mc.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            Box box = new Box(hit.getBlockPos()).expand(0.003);
            int c = rgb(BLOCK.opt(0));
            fillBox(out, matrices, box, 0x40000000 | c);
            edges(out, matrices, box, 0xFF000000 | c, 1);
        }
        if (BOXES.on) {
            int c = rgb(BOXES.opt(0));
            for (var e : mc.world.getEntities()) {
                if (e == p || !(e instanceof LivingEntity) || e.isInvisible() || e.squaredDistanceTo(p) > 1024) continue;
                boolean player = e instanceof PlayerEntity;
                if ((BOXES.opt(2).equals("Игроки") && !player) || (BOXES.opt(2).equals("Мобы") && player)) continue;
                Box box = e.getBoundingBox().offset(e.getLerpedPos(delta).subtract(e.getPos()));
                if (BOXES.opt(1).equals("С заливкой")) fillBox(out, matrices, box, 0x35000000 | c);
                edges(out, matrices, box, 0xFF000000 | c, BOXES.opt(1).equals("Уголки") ? 0.22 : 1);
            }
        }
        if (PEARL.on && (p.getMainHandStack().isOf(Items.ENDER_PEARL) || p.getOffHandStack().isOf(Items.ENDER_PEARL))) {
            Vec3d pos = p.getCameraPosVec(delta).add(0, -0.1, 0);
            Vec3d speed = p.getRotationVec(delta).multiply(1.5);
            for (int i = 0; i < 100; i++) {
                Vec3d next = pos.add(speed);
                speed = speed.multiply(0.99).add(0, -0.03, 0);
                if (i > 0) line(out, matrices, pos, next, 0xFF000000 | rgb(PEARL.opt(0)));
                pos = next;
                if (!mc.world.getBlockState(BlockPos.ofFloored(pos)).isAir()) {
                    band(out, matrices, pos.x, Math.floor(pos.y) + 1.02, pos.z, 0.25, 0.4, rgb(PEARL.opt(0)), 220, 220);
                    break;
                }
            }
        }
        matrices.pop();
    }

    private static void renderGlow(WorldRenderContext context, VertexConsumerProvider out, MatrixStack matrices,
                                   float delta, long now) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Glow glow = new Glow(out, matrices, context.camera(), percent(VIS.opts[0]));
        double size = percent(VIS.opts[1]);
        float speed = percent(VIS.opts[2]);

        HITS.removeIf(h -> !HIT.on || (now - h[3]) * speed > 900);
        for (double[] h : HITS) {
            double t = (now - h[3]) * speed / 900, alpha = 255 * (1 - t);
            var random = new java.util.Random((long) h[4]);
            int c = rgb(HIT.opt(2));
            Vec3d at = new Vec3d(h[0], h[1], h[2]);
            glow.bubble(at, (0.15 + t * 0.9) * size, c, alpha);
            for (int i = 0; i < Integer.parseInt(HIT.opt(1)); i++) {
                Vec3d dir = new Vec3d(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
                Vec3d pos = at.add(dir.multiply((1 - (1 - t) * (1 - t)) * (0.5 + random.nextDouble()))).add(0, -t * t * 0.5, 0);
                switch (HIT.opt(0)) {
                    case "Звёзды" -> glow.star(pos, 0.16 * size, t * 5, c, alpha);
                    case "Кубики" -> glow.cube(pos, 0.06 * size, t * 7 + i, c, alpha);
                    case "Шары" -> glow.orb(pos, 0.16 * size, c, alpha);
                    default -> {
                        glow.bubble(pos, 0.1 * size, c, alpha);
                        glow.orb(pos, 0.07 * size, c, alpha * 0.5);
                    }
                }
            }
        }

        for (Fx fx : EFFECTS) {
            double speedKill = Float.parseFloat(KILL.opt(2).replace("x", "")) * speed;
            double t = Math.min(1, (now - fx.start) * speedKill / 1800);
            glow.kill(KILL.opt(0), new Vec3d(fx.x, fx.y, fx.z), fx.height, t, rgb(KILL.opt(1)), fx.start);
        }

        if (AMBIENT.on) {
            Vec3d center = mc.player.getLerpedPos(delta);
            int c = rgb(AMBIENT.opt(2));
            for (int i = 0; i < Integer.parseInt(AMBIENT.opt(1)); i++) {
                // точки закреплены в мире и повторяются каждые 24 блока
                double x = wrap(i * 7.31 + Math.sin(now / 3000.0 + i), center.x);
                double z = wrap(i * 13.77 + Math.cos(now / 3500.0 + i), center.z);
                double rise = (i * 0.37 + now * speed / 9000.0) % 1;
                Vec3d pos = new Vec3d(x, center.y - 2 + rise * 9, z);
                double alpha = 200 * Math.sin(rise * Math.PI);
                switch (AMBIENT.opt(0)) {
                    case "Звёзды" -> glow.star(pos, 0.12 * size, now / 900.0 + i, c, alpha);
                    case "Кубики" -> glow.cube(pos, 0.05 * size, now / 700.0 + i, c, alpha);
                    default -> glow.orb(pos, 0.14 * size, c, alpha);
                }
            }
        }

        if (RING.on && target != null && !target.isRemoved() && now - targetTime < 2000) {
            Vec3d at = target.getLerpedPos(delta);
            double height = target.getHeight();
            int c = rgb(RING.opt(0));
            double turn = now * speed / 350.0;
            switch (RING.opt(1)) {
                case "Спираль" -> {
                    for (int k = 0; k < 3; k++) {
                        for (int i = 0; i < 16; i++) {
                            double a = turn + k * 2.09 - i * 0.14;
                            double y = height / 2 + Math.sin(turn * 0.6 + k * 2.09 - i * 0.1) * height / 2;
                            glow.orb(at.add(Math.cos(a) * 0.7, y, Math.sin(a) * 0.7), 0.17 * size * (1 - i / 18.0), c, 230 * (1 - i / 16.0));
                        }
                    }
                }
                case "Корона" -> {
                    for (int i = 0; i < 8; i++) {
                        double a = turn * 0.4 + i * 0.785;
                        Vec3d pos = at.add(Math.cos(a) * 0.5, height + 0.35, Math.sin(a) * 0.5);
                        glow.beam(pos, pos.add(0, 0.3, 0), 0.08 * size, c, 230);
                        glow.ring(at.add(0, height + 0.35, 0), 0.5, 0.05, c, 40);
                    }
                }
                case "Звёзды" -> {
                    for (int i = 0; i < 12; i++) {
                        double a = turn * 0.5 + i * 0.52;
                        double y = height * ((i * 0.31 + turn * 0.08) % 1);
                        glow.star(at.add(Math.cos(a) * 0.8, y, Math.sin(a) * 0.8), 0.22 * size, turn + i, c, 230);
                    }
                }
                case "Кристаллы" -> {
                    for (int i = 0; i < 6; i++) {
                        double a = turn * 0.4 + i * 1.047;
                        Vec3d pos = at.add(Math.cos(a) * 0.85, height / 2 + Math.sin(turn + i) * 0.3, Math.sin(a) * 0.85);
                        glow.cube(pos, 0.09 * size, turn + i, c, 220);
                        glow.orb(pos, 0.3 * size, c, 90);
                    }
                }
                default -> {
                    double y = (Math.sin(turn) + 1) / 2 * height;
                    glow.ring(at.add(0, y, 0), 0.75, 0.08, c, 255);
                    for (int i = 0; i < 48; i++) {
                        double a = i * Math.PI / 24, b = (i + 1) * Math.PI / 24, tail = -Math.cos(turn) * 0.45;
                        Vec3d p1 = at.add(Math.cos(a) * 0.75, y, Math.sin(a) * 0.75), p2 = at.add(Math.cos(b) * 0.75, y, Math.sin(b) * 0.75);
                        glow.quad(p1, p2, p2.add(0, tail, 0), p1.add(0, tail, 0), c, 170, 0);
                    }
                }
            }
        }
    }

    private static double wrap(double point, double center) {
        return center + Math.floorMod((long) ((point - center) * 1000), 24000L) / 1000.0 - 12;
    }

    private static Vec3d around(double x, double y, double z, double radius, int i, int n) {
        double a = i * Math.PI * 2 / n;
        return new Vec3d(x + Math.cos(a) * radius, y, z + Math.sin(a) * radius);
    }

    private static void band(VertexConsumerProvider out, MatrixStack m, double x, double y, double z,
                             double inner, double outer, int rgb, int innerAlpha, int outerAlpha) {
        for (int i = 0; i < 48; i++) {
            quad(out, m, (innerAlpha << 24) | rgb, (outerAlpha << 24) | rgb,
                    around(x, y, z, inner, i, 48), around(x, y, z, inner, i + 1, 48),
                    around(x, y, z, outer, i + 1, 48), around(x, y, z, outer, i, 48));
        }
    }

    // первые две точки получают цвет c1, последние две — c2
    private static void quad(VertexConsumerProvider out, MatrixStack m, int c1, int c2, Vec3d a, Vec3d b, Vec3d c, Vec3d d) {
        VertexConsumer buffer = out.getBuffer(RenderLayer.getDebugQuads());
        var matrix = m.peek().getPositionMatrix();
        buffer.vertex(matrix, (float) a.x, (float) a.y, (float) a.z).color(c1);
        buffer.vertex(matrix, (float) b.x, (float) b.y, (float) b.z).color(c1);
        buffer.vertex(matrix, (float) c.x, (float) c.y, (float) c.z).color(c2);
        buffer.vertex(matrix, (float) d.x, (float) d.y, (float) d.z).color(c2);
    }

    private static void line(VertexConsumerProvider out, MatrixStack m, Vec3d a, Vec3d b, int color) {
        VertexConsumer buffer = out.getBuffer(RenderLayer.getLines());
        var entry = m.peek();
        Vec3d n = b.subtract(a).normalize();
        buffer.vertex(entry, (float) a.x, (float) a.y, (float) a.z).color(color).normal(entry, (float) n.x, (float) n.y, (float) n.z);
        buffer.vertex(entry, (float) b.x, (float) b.y, (float) b.z).color(color).normal(entry, (float) n.x, (float) n.y, (float) n.z);
    }

    // part = 1: полные рёбра, меньше: только уголки
    private static void edges(VertexConsumerProvider out, MatrixStack m, Box b, int color, double part) {
        Vec3d[] v = corners(b);
        int[][] pairs = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        for (int[] e : pairs) {
            Vec3d from = v[e[0]], to = v[e[1]], step = to.subtract(from).multiply(part);
            if (part >= 1) line(out, m, from, to, color);
            else {
                line(out, m, from, from.add(step), color);
                line(out, m, to, to.subtract(step), color);
            }
        }
    }

    private static void fillBox(VertexConsumerProvider out, MatrixStack m, Box b, int color) {
        Vec3d[] v = corners(b);
        int[][] faces = {{0, 1, 2, 3}, {4, 5, 6, 7}, {0, 1, 5, 4}, {1, 2, 6, 5}, {2, 3, 7, 6}, {3, 0, 4, 7}};
        for (int[] f : faces) quad(out, m, color, color, v[f[0]], v[f[1]], v[f[2]], v[f[3]]);
    }

    private static Vec3d[] corners(Box b) {
        return new Vec3d[]{
                new Vec3d(b.minX, b.minY, b.minZ), new Vec3d(b.maxX, b.minY, b.minZ),
                new Vec3d(b.maxX, b.minY, b.maxZ), new Vec3d(b.minX, b.minY, b.maxZ),
                new Vec3d(b.minX, b.maxY, b.minZ), new Vec3d(b.maxX, b.maxY, b.minZ),
                new Vec3d(b.maxX, b.maxY, b.maxZ), new Vec3d(b.minX, b.maxY, b.maxZ)};
    }

    static void round(DrawContext ctx, int x, int y, int w, int h, int r, int color) {
        r = Math.min(r, Math.min(w, h) / 2);
        ctx.fill(x, y + r, x + w, y + h - r, color);
        for (int i = 0; i < r; i++) {
            double d = r - i - 0.5;
            int in = r - (int) Math.round(Math.sqrt(r * r - d * d));
            ctx.fill(x + in, y + i, x + w - in, y + i + 1, color);
            ctx.fill(x + in, y + h - i - 1, x + w - in, y + h - i, color);
        }
    }

    private static void draw(DrawContext ctx, MinecraftClient mc, Hud hud, boolean editing) {
        Module m = hud.m;
        var font = mc.textRenderer;
        int accent = 0xFF000000 | rgb(m.opt(1));
        float scale = hud.scale();
        LivingEntity t = target != null && !target.isRemoved() && System.currentTimeMillis() - targetTime < 2000 ? target : null;
        if (m == TARGET && t == null) {
            if (!editing) return;
            t = mc.player;
        }
        ctx.getMatrices().push();
        ctx.getMatrices().translate(hud.x, hud.y, 0);
        ctx.getMatrices().scale(scale, scale, 1);
        int w = 0, h = 0;
        if (m == MARK) {
            List<String> parts = new ArrayList<>();
            if (m.opts[2].yes()) parts.add("NeronVisuals");
            if (m.opts[3].yes()) parts.add(STREAMER.on ? "Игрок" : mc.getSession().getUsername());
            if (m.opts[4].yes()) {
                var server = mc.getCurrentServerEntry();
                parts.add(STREAMER.on ? "Сервер скрыт" : server == null ? "Singleplayer" : server.address);
            }
            if (m.opts[5].yes()) {
                var net = mc.getNetworkHandler();
                var entry = net == null ? null : net.getPlayerListEntry(mc.player.getUuid());
                parts.add((entry == null ? 0 : entry.getLatency()) + " ms");
            }
            if (m.opts[6].yes()) parts.add(tps + " TPS");
            if (m.opts[7].yes()) parts.add(mc.getCurrentFps() + " FPS");
            h = 18;
            for (int i = 0; i < parts.size(); i++) {
                int pw = tw(parts.get(i)) + 14;
                round(ctx, w, 0, pw, h, 8, 0x60000000 | rgb(m.opt(1)));
                round(ctx, w + 1, 1, pw - 2, h - 2, 7, 0xE00F0E17);
                txt(ctx, parts.get(i), w + 7, 4, i == 0 ? accent : 0xFFFFFFFF);
                w += pw + 4;
            }
            w = Math.max(0, w - 4);
        } else if (m == COORDS) {
            String text = "XYZ " + mc.player.getBlockX() + " " + mc.player.getBlockY() + " " + mc.player.getBlockZ();
            w = tw(text) + 14;
            h = 18;
            panel(ctx, w, h, 8, accent);
            txt(ctx, text, 7, 5, accent);
        } else if (m == ARMOR) {
            boolean row = m.opt(2).equals("В строку");
            w = row ? 80 : 24;
            h = row ? 24 : 80;
            panel(ctx, w, h, 8, accent);
            EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            for (int i = 0; i < 4; i++) {
                ItemStack stack = mc.player.getEquippedStack(slots[i]);
                int x = row ? 4 + i * 18 : 4, y = row ? 4 : 4 + i * 18;
                ctx.drawItem(stack, x, y);
                ctx.drawStackOverlay(font, stack, x, y);
            }
        } else if (m == GPS) {
            String text = "GPS: нажми H";
            if (point != null) {
                double dx = point.x - mc.player.getX(), dz = point.z - mc.player.getZ();
                double angle = Math.toDegrees(Math.atan2(-dx, dz)) - mc.player.getYaw();
                String[] arrows = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
                text = arrows[Math.floorMod((int) Math.round(angle / 45), 8)] + " " + (int) Math.sqrt(dx * dx + dz * dz) + " м";
            }
            w = tw(text) + 14;
            h = 18;
            panel(ctx, w, h, 8, accent);
            txt(ctx, text, 7, 5, accent);
        } else if (m == LOG) {
            if (PICKED.isEmpty() && !editing) {
                ctx.getMatrices().pop();
                return;
            }
            w = 110;
            h = 8 + Math.max(1, PICKED.size()) * 11;
            for (String line : PICKED) w = Math.max(w, tw(line) + 14);
            panel(ctx, w, h, 8, accent);
            if (PICKED.isEmpty()) txt(ctx, "Лог предметов", 7, 5, accent);
            for (int i = 0; i < PICKED.size(); i++) txt(ctx, PICKED.get(i), 7, 5 + i * 11, accent);
        } else if (m == TOTEM) {
            w = 46;
            h = 24;
            panel(ctx, w, h, 8, accent);
            ctx.drawItem(new ItemStack(Items.TOTEM_OF_UNDYING), 4, 4);
            txt(ctx, "x" + totems(mc), 24, 8, accent);
        } else if (m == COOL) {
            List<ItemStack> active = new ArrayList<>();
            for (int i = 0; i < mc.player.getInventory().size() && active.size() < 6; i++) {
                ItemStack st = mc.player.getInventory().getStack(i);
                if (st.isEmpty() || mc.player.getItemCooldownManager().getCooldownProgress(st, 0f) <= 0) continue;
                if (active.stream().noneMatch(a -> a.isOf(st.getItem()))) active.add(st);
            }
            if (active.isEmpty() && !editing) {
                ctx.getMatrices().pop();
                return;
            }
            w = Math.max(70, 8 + active.size() * 30);
            h = 34;
            panel(ctx, w, h, 8, accent);
            if (active.isEmpty()) txt(ctx, "Cooldowns", 8, 13, accent);
            for (int i = 0; i < active.size(); i++) {
                float left = mc.player.getItemCooldownManager().getCooldownProgress(active.get(i), 0f);
                ctx.drawItem(active.get(i), 11 + i * 30, 4);
                txt(ctx, (int) Math.ceil(left * 100) + "%", 8 + i * 30, 23, accent);
            }
        } else if (m == EFFECTHUD) {
            List<String> lines = new ArrayList<>();
            for (var effect : mc.player.getStatusEffects()) {
                if (!effect.shouldShowIcon()) continue;
                int sec = effect.getDuration() / 20;
                String time = effect.isInfinite() ? "∞" : String.format("%d:%02d", sec / 60, sec % 60);
                lines.add(effect.getEffectType().value().getName().getString() + "  " + time);
            }
            if (lines.isEmpty() && !editing) {
                ctx.getMatrices().pop();
                return;
            }
            if (lines.isEmpty()) lines.add("Зелья");
            w = 70;
            for (String line : lines) w = Math.max(w, tw(line) + 16);
            h = 8 + lines.size() * 12;
            panel(ctx, w, h, 8, accent);
            for (int i = 0; i < lines.size(); i++) txt(ctx, lines.get(i), 8, 5 + i * 12, 0xFFFFFFFF);
        } else {
            boolean circle = m.opt(2).equals("Круглый");
            w = circle ? 90 : 130;
            h = circle ? 90 : 42;
            int radius = circle ? 45 : m.opt(2).equals("Квадратный") ? 0 : 10;
            panel(ctx, w, h, radius, accent);
            String name = font.trimToWidth(t.getName().getString(), circle ? 70 : 118);
            String hp = String.format("%.1f HP", t.getHealth());
            float part = Math.max(0, Math.min(1, t.getHealth() / t.getMaxHealth()));
            int left = circle ? (w - tw(name)) / 2 : 6;
            txt(ctx, name, left, circle ? 24 : 6, 0xFFFFFFFF);
            txt(ctx, hp, circle ? (w - tw(hp)) / 2 : 6, circle ? 38 : 18, accent);
            int barX = circle ? 15 : 6, barY = circle ? 54 : 31, barW = w - barX * 2;
            round(ctx, barX, barY, barW, 5, 2, 0xFF2C2940);
            round(ctx, barX, barY, (int) (barW * part), 5, 2, accent);
        }
        ctx.getMatrices().pop();
        hud.w = (int) (w * scale);
        hud.h = (int) (h * scale);
        if (editing) ctx.drawBorder(hud.x - 1, hud.y - 1, hud.w + 2, hud.h + 2, 0x80FFFFFF);
    }

    static class Gui extends Screen {
        private String cat;
        private int scroll;
        private boolean opened;

        Gui() { this("Visuals"); }
        Gui(String cat) { super(Text.literal("NeronVisuals")); this.cat = cat; }

        private int left() { return width / 2 - 160; }
        private int top() { return height / 2 - 100; }

        @Override
        public void render(DrawContext ctx, int mx, int my, float delta) {
            int x = left(), y = top();
            ctx.fill(0, 0, width, height, 0x80000000);
            round(ctx, x, y, 320, 200, 12, 0xF50D0C13);
            txt(ctx, "§lNeronVisuals", x + 12, y + 10, 0xFF000000 | rgb(THEME.opt(0)));
            for (int i = 0; i < CATS.length; i++) {
                if (CATS[i].equals(cat)) round(ctx, x + 8, y + 30 + i * 22, 76, 18, 6, 0x80000000 | rgb(THEME.opt(0)));
                txt(ctx, CATS[i], x + 18, y + 35 + i * 22, 0xFFFFFFFF);
            }
            txt(ctx, "§7ЛКМ вкл, ПКМ настройки", x + 160, y + 10, 0xFFFFFFFF);
            ctx.enableScissor(x + 92, y + 28, x + 312, y + 192);
            int row = y + 28 - scroll;
            for (Module m : ALL) {
                if (!m.cat.equals(cat)) continue;
                round(ctx, x + 92, row, 220, 28, 8, 0xFF1C1A27);
                txt(ctx, m.title, x + 100, row + 4, m.on ? 0xFFFFFFFF : 0xFFBDB8D6);
                txt(ctx, about(m), x + 100, row + 16, 0xFF6F6B85);
                round(ctx, x + 282, row + 9, 22, 10, 5, m.on ? 0xFF9B5CFF : 0xFF454158);
                round(ctx, x + (m.on ? 295 : 283), row + 10, 8, 8, 4, 0xFFFFFFFF);
                row += 31;
                if (!m.open) continue;
                for (Opt o : m.opts) {
                    round(ctx, x + 102, row, 210, 16, 5, 0xFF1B1928);
                    txt(ctx, o.name, x + 110, row + 4, 0xFFBDB8D6);
                    String v = "‹ " + o.get() + " ›";
                    txt(ctx, v, x + 304 - tw(v), row + 4, 0xFFB894FF);
                    row += 18;
                }
            }
            ctx.disableScissor();
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            int x = left(), y = top();
            for (int i = 0; i < CATS.length; i++) {
                if (mx >= x + 8 && mx < x + 84 && my >= y + 30 + i * 22 && my < y + 48 + i * 22) {
                    cat = CATS[i];
                    scroll = 0;
                    return true;
                }
            }
            if (mx < x + 92 || mx > x + 312 || my < y + 28 || my > y + 192) return false;
            int row = y + 28 - scroll;
            for (Module m : ALL) {
                if (!m.cat.equals(cat)) continue;
                if (my >= row && my < row + 28) {
                    if (button == 1) m.open = !m.open;
                    else toggle(m);
                    return true;
                }
                row += 31;
                if (!m.open) continue;
                for (Opt o : m.opts) {
                    if (my >= row && my < row + 16) {
                        o.cycle(button == 1 ? -1 : 1);
                        save();
                        return true;
                    }
                    row += 18;
                }
            }
            return false;
        }

        @Override
        public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
            int total = 0;
            for (Module m : ALL) {
                if (m.cat.equals(cat)) total += 31 + (m.open ? m.opts.length * 18 : 0);
            }
            scroll = Math.max(0, Math.min(Math.max(0, total - 164), scroll - (int) (vertical * 18)));
            return true;
        }

        @Override
        protected void init() {
            if (!opened) menuSound(2);
            opened = true;
        }

        @Override
        public void removed() { menuSound(3); }

        @Override
        public boolean shouldPause() { return false; }
    }

    private static void toggle(Module m) {
        m.on = !m.on;
        menuSound(4);
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!m.on && m == BRIGHT && mc.player != null) mc.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
        save();
    }

    private static void load() {
        if (!Files.exists(CONFIG)) return;
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(CONFIG)) {
            p.load(in);
            for (Module m : ALL) {
                m.on = Boolean.parseBoolean(p.getProperty(m.id, String.valueOf(m.on)));
                for (int i = 0; i < m.opts.length; i++) {
                    m.opts[i].i = Math.floorMod(Integer.parseInt(p.getProperty(m.id + "." + i, "0")), m.opts[i].values.length);
                }
            }
            for (Hud h : HUDS) {
                h.x = Integer.parseInt(p.getProperty(h.m.id + ".x", "" + h.x));
                h.y = Integer.parseInt(p.getProperty(h.m.id + ".y", "" + h.y));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void save() {
        optimize();
        Properties p = new Properties();
        for (Module m : ALL) {
            p.setProperty(m.id, String.valueOf(m.on));
            for (int i = 0; i < m.opts.length; i++) p.setProperty(m.id + "." + i, String.valueOf(m.opts[i].i));
        }
        for (Hud h : HUDS) {
            p.setProperty(h.m.id + ".x", String.valueOf(h.x));
            p.setProperty(h.m.id + ".y", String.valueOf(h.y));
        }
        try (OutputStream out = Files.newOutputStream(CONFIG)) {
            p.store(out, "NeronVisuals");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
