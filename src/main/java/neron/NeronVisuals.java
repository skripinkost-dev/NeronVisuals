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
import net.minecraft.sound.SoundEvent;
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
import net.minecraft.util.Hand;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.item.CrossbowItem;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.SkinTextures;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.util.math.MathHelper;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.entity.ItemEntity;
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
        boolean slider, bind;
        Opt(String name, String... values) { this.name = name; this.values = values; }
        String get() { return bind ? keyName(i) : values[i]; }
        boolean yes() { return get().equals("Да"); }
        void cycle(int d) { if (!bind) i = Math.floorMod(i + d, values.length); }
    }

    static class Module {
        final String id, title;
        String cat;
        Opt[] opts;
        boolean on, open, down;
        int key;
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
    static final String[] CATS = {"Render", "Utility", "HUD", "Cosmetics", "Theme", "Configs"};

    static Opt color() { return new Opt("Цвет", "Фиолетовый", "Голубой", "Красный", "Зелёный", "Розовый", "Белый", "Золотой"); }
    static Opt size() { return slider("Размер", 50, 200, 5, 100, "%"); }

    static Opt slider(String name, int min, int max, int step, int def, String unit) {
        String[] v = new String[(max - min) / step + 1];
        for (int i = 0; i < v.length; i++) v[i] = (min + i * step) + unit;
        Opt o = new Opt(name, v);
        o.i = (def - min) / step;
        o.slider = true;
        return o;
    }

    static float num(Module m, String name) {
        for (Opt o : m.opts) if (o.name.equals(name)) return Float.parseFloat(o.get().replaceAll("[^0-9.\\-]", ""));
        return 100;
    }

    static void add(Module m, Opt... more) {
        Opt[] all = java.util.Arrays.copyOf(m.opts, m.opts.length + more.length);
        System.arraycopy(more, 0, all, m.opts.length, more.length);
        m.opts = all;
    }
    static Opt yes(String name) { return new Opt(name, "Да", "Нет"); }

    static int rgb(String c) {
        return switch (c) {
            case "Голубой" -> 0x35C8FF;
            case "Красный" -> 0xFF3B55;
            case "Зелёный" -> 0x45E67A;
            case "Розовый" -> 0xFF6AD5;
            case "Белый" -> 0xFFFFFF;
            case "Золотой" -> 0xFFC93C;
            default -> 0x9B5CFF;
        };
    }

    static final Module BRIGHT = new Module("bright", "Fullbright", "Visuals");
    static final Module HIT = new Module("hit", "Hit Particles", "Visuals",
            new Opt("Тип", "Бабблы", "Звёзды", "Кубики", "Шары", "Слэш"),
            slider("Количество", 4, 60, 2, 12, ""), color());
    static final Module SOUND = new Module("sound", "Hit Sound", "Visuals",
            new Opt("Тон", "1.0", "1.5", "2.0", "0.5"), slider("Громкость", 0, 100, 5, 50, "%"));
    static final Module JUMP = new Module("jump", "Jump Circles", "Visuals", color(),
            new Opt("Радиус", "Средний", "Большой", "Маленький"));
    static final Module TRAILS = new Module("trails", "Trails", "Visuals", color(),
            new Opt("Высота", "Ноги", "Пояс"));
    static final Module HAT = new Module("hat", "China Hat", "Visuals", color(), yes("Только от 3 лица"));
    static final Module AMBIENT = new Module("ambient", "Ambient Particles", "Visuals",
            new Opt("Тип", "Шары", "Звёзды", "Кубики", "Листья", "Дождь"), slider("Количество", 10, 300, 10, 80, ""), color());

    static final Module KILL = new Module("kill", "Kill Effect", "Visuals",
            new Opt("Анимация", "Рассыпание", "Души", "Молния", "Осколки", "Воронка",
                    "Фейерверк", "Заморозка", "Бабочки", "Бездна", "Луч", "Шахед", "Бочколёт", "Сакура", "Спектр"),
            color(), new Opt("Скорость", "1.0x", "1.5x", "2.0x", "0.5x"),
            yes("Игроки"), yes("Мобы"), yes("Звук"));
    static final Module PEARL = new Module("pearl", "Pearl Trajectory", "Visuals", color());
    static final Module CROSS = new Module("cross", "Crosshair", "Visuals", color(),
            slider("Радиус", 3, 20, 1, 6, ""));

    static class Fx {
        final double x, y, z, height;
        final long start = System.currentTimeMillis();
        boolean boomed;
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
    static final Module RING = new Module("ring", "Target ESP", "Visuals", color(),
            new Opt("Стиль", "Кристаллы", "Кольцо", "Спираль", "Корона", "Звёзды", "Лезвия", "Молнии"));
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
            new Opt("Звук", "Клик", "Колокольчик", "Опыт", "Пузырь", "Клип 2", "Клип 1"), slider("Громкость", 0, 100, 5, 50, "%"),
            yes("При открытии"), yes("При закрытии"), yes("При включении"));
    static final Module FONT = new Module("font", "Красивый шрифт", "HUD");

    private static final List<double[]> RINGS = new ArrayList<>();
    private static final List<double[]> TRAIL = new ArrayList<>();
    private static final Style SLAB = Style.EMPTY.withFont(Identifier.of("neronvisuals", "slab"));

    static final Module NOHURT = new Module("nohurt", "No Hurt Cam", "Visuals");
    static final Module SWING = new Module("swing", "Swing Animation", "Visuals",
            new Opt("Стиль", "Рубящий", "Тычок", "Вращение", "Плавный"), slider("Сила", 30, 200, 10, 100, "%"));
    static final Module HOTBAR = new Module("hotbar", "Hotbar", "HUD", color());
    static final Module FREELOOK = new Module("freelook", "FreeLook (держи V)", "Player");
    static final Module SCROLLER = new Module("scroller", "Item Scroller", "Player");
    static final Module MAINMENU = new Module("mainmenu", "Главное меню", "Настройки");
    static final Module VIS = new Module("vis", "Стиль визуалов", "Настройки",
            slider("Свечение", 20, 200, 5, 100, "%"), slider("Размер эффектов", 40, 250, 5, 100, "%"),
            slider("Скорость эффектов", 30, 200, 5, 100, "%"));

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
        shownSlot += (inv.selectedSlot - shownSlot) * ease(18);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(shownSlot * 20, 0, 0);
        round(ctx, x + 1, y + 1, 20, 19, 6, 0x90000000 | accent);
        ctx.getMatrices().pop();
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

    private static float shownSlot, shownHealth = 20, shownFood = 20, shownTarget, targetPop;
    private static long frameTime, frameStep = 16, lastTargetDraw;

    // доля пути за этот кадр: одинаково плавно при любом FPS
    private static float ease(float speed) {
        return (float) (1 - Math.exp(-speed * frameStep / 1000.0));
    }

    private static void bar(DrawContext ctx, int x, int y, int w, float part, int color) {
        round(ctx, x - 1, y - 1, w + 2, 9, 4, 0x45FFFFFF);
        round(ctx, x, y, w, 7, 3, 0xE8131219);
        int fill = Math.round(w * Math.max(0, Math.min(1, part)));
        if (fill > 3) round(ctx, x, y, fill, 7, 3, color);
    }

    public static boolean statusBars(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!HOTBAR.on || !flag(HOTBAR, "Полоски здоровья") || mc.player == null) return false;
        var p = mc.player;
        int x = ctx.getScaledWindowWidth() / 2 - 91, y = ctx.getScaledWindowHeight() - 39;
        shownHealth += (p.getHealth() - shownHealth) * ease(12);
        shownFood += (p.getHungerManager().getFoodLevel() - shownFood) * ease(12);
        bar(ctx, x, y, 86, shownHealth / p.getMaxHealth(), 0xFFE5484D);
        bar(ctx, x + 96, y, 86, shownFood / 20f, 0xFFF5A524);
        String health = String.format("%.0f", p.getHealth() + p.getAbsorptionAmount());
        txt(ctx, health, x + 43 - tw(health) / 2, y - 1, p.getAbsorptionAmount() > 0 ? 0xFFFFD84A : 0xFFFFFFFF);
        String food = "" + p.getHungerManager().getFoodLevel();
        txt(ctx, food, x + 139 - tw(food) / 2, y - 1, 0xFFFFFFFF);
        if (p.getArmor() > 0) bar(ctx, x, y - 11, 86, p.getArmor() / 20f, 0xFFB8C2D6);
        if (p.getAir() < p.getMaxAir()) bar(ctx, x + 96, y - 11, 86, p.getAir() / (float) p.getMaxAir(), 0xFF5BC8FF);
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
            case "cinematic" -> "Метель, туман и сугробики";
            case "fake" -> "Фейковый игрок, стрелки";
            case "skin" -> "PNG 64x64 из папки neronvisuals-skins";
            case "body3d" -> "Робот, сыр или звезда вместо тела";
            case "headwear" -> "Корона, рожки или цилиндр";
            case "backsword" -> "Меч за спиной";
            case "dragon" -> "Летает вокруг тебя";
            case "feet" -> "Светящийся круг вокруг тебя";
            case "shoulder" -> "Котик, попугай или слайм";
            case "knife" -> "3D-нож вместо меча";
            case "season" -> "Дождь, гроза, снег, Хэллоуин";
            case "pvp" -> "Помогает в PvP и на FunTime";
            case "fog" -> "Настройка тумана и дистанции";
            case "snowfall" -> "Красивые снежинки в мире";
            case "hitcircle" -> "Круг при ударе";
            case "hitwave" -> "Волна под целью";
            case "damage" -> "Частицы при уроне";
            case "smooth" -> "Плавная камера";
            case "health" -> "Полоска здоровья над головой";
            case "satur" -> "Голод и насыщение";
            case "cmdfix" -> ".рщьу превращает в /home";
            case "friends" -> "Система друзей";
            case "name" -> "Прячет ник в сообщениях чата";
            case "safe" -> "Блокирует выход во время боя";
            default -> "ПКМ: настройки";
        };
    }

    static final Module DOG = new Module("dog", "Такса", "Косметика",
            new Opt("Окрас", "Чёрный", "Рыжий", "Шоколадный", "Белый", "Гепард"), slider("Размер", 50, 250, 10, 100, "%"));
    static final Module WINGS = new Module("wings", "Крылья", "Косметика", color(),
            slider("Размер", 50, 200, 5, 100, "%"), yes("Только от 3 лица"));
    static final Module CAPE = new Module("cape", "Плащ", "Косметика", color(), yes("Только от 3 лица"));
    static final Module SKY = new Module("sky", "Цвет неба", "Visuals",
            new Opt("Небо", "Фиолетовое", "Розовое", "Закат", "Синее", "Мятное", "Красное", "Чёрное", "Осень"));

    private static Vec3d dogPos;
    private static float dogYaw;
    private static double dogStep, dogWalk;
    private static long dogTime;

    public static int skyColor() {
        if (SEASON.on) {
            if (season().equals("Гроза") && System.currentTimeMillis() - flashStart < 140) return 0xE8ECFF;
            return switch (season()) {
                case "Дождь" -> 0x5C6B80;
                case "Гроза" -> 0x1E2338;
                case "Снегопад" -> 0x9DB0C8;
                case "Хэллоуин" -> 0x5A1038;
                default -> 0xF28C28;
            };
        }
        if (!SKY.on) return -1;
        return switch (SKY.opt(0)) {
            case "Розовое" -> 0xE88BD0;
            case "Закат" -> 0xF2955A;
            case "Синее" -> 0x2E4A9E;
            case "Мятное" -> 0x6FD6C0;
            case "Осень" -> 0xF28C28;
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
        if (upright && !first) {
            if (HEADWEAR.on) c.headwear(HEADWEAR.opt(0), p.getHeight() + (p.isSneaking() ? -0.02 : 0.06));
            if (SWORD.on) c.backSword(shoulders, rgb(SWORD.opt(0)));
            if (SHOULDER.on) c.shoulder(SHOULDER.opt(0), shoulders + 0.02, now);
        }
        if (DRAGON.on && !first) {
            double turn = now / 900.0;
            matrices.push();
            matrices.translate(me.x + Math.cos(turn) * 1.1, me.y + 1.7 + Math.sin(now / 400.0) * 0.15, me.z + Math.sin(turn) * 1.1);
            c.at(Vec3d.ZERO, (float) Math.toDegrees(turn));
            c.dragon(now);
            matrices.pop();
            c.at(me, yaw);
        }
        if (replacesBody(p)) {
            bodyStep += Math.min(0.5, speed * 2.5);
            c.body(BODY3D.opt(0), bodyStep, Math.min(1, speed * 6));
        }
        if (WINGS.on && upright && !(WINGS.opts[2].yes() && first)) {
            c.wings(shoulders, Math.sin(now * num(WINGS, "Взмах") / 100 / (p.isOnGround() ? 500.0 : 120.0)), rgb(WINGS.opt(0)), percent(WINGS.opts[1]));
        }
        if (CAPE.on && upright && !(CAPE.opts[1].yes() && first)) c.cape(shoulders, speed, now, rgb(CAPE.opt(0)));

        if (!DOG.on) {
            dogPos = null;
            return;
        }
        // такса бежит за игроком и останавливается чуть сбоку
        double a = Math.toRadians(yaw);
        double far = 0.9 * num(DOG, "Дистанция") / 100;
        Vec3d home = me.add((Math.sin(a) + Math.cos(a)) * far, 0, (Math.sin(a) - Math.cos(a)) * far);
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
            case "Гепард" -> 0xE0A83C;
            default -> 0x221C1A;
        };
        matrices.push();
        matrices.translate(dogPos.x, dogPos.y, dogPos.z);
        matrices.scale(scale, scale, scale);
        c.at(Vec3d.ZERO, dogYaw);
        c.dog(dogStep, dogWalk, now, body);
        if (DOG.opt(0).equals("Гепард")) c.spots();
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

    static final Module ZOOM = new Module("zoom", "Zoom (держи C)", "Visuals", slider("Приближение", 2, 10, 1, 4, "x"));
    static final Module ASPECT = new Module("aspect", "Aspect Ratio", "Visuals",
            new Opt("Формат", "4:3", "16:10", "1:1", "21:9"));
    static final Module HAND = new Module("hand", "Custom Hand", "Visuals",
            slider("Вправо", -100, 100, 5, 0, ""), slider("Вверх", -100, 100, 5, 0, ""), slider("Вперёд", -100, 100, 5, 0, ""),
            slider("Размер", 40, 160, 5, 100, "%"));
    static final Module TWEAKS = new Module("tweaks", "Render Tweaks", "Visuals",
            yes("Убрать огонь"), yes("Убрать воду"));
    static final Module ITEMGLOW = new Module("itemglow", "Item Highlighter", "Visuals", color(),
            slider("Размер", 40, 250, 10, 100, "%"));
    static final Module KEYS = new Module("keys", "Keystrokes", "HUD", size(), color());
    static final Module DEATH = new Module("death", "Метка смерти", "HUD");
    static final Module LOCK = new Module("lock", "Lock Slot", "Utilities", slider("Слот", 1, 9, 1, 1, ""));
    static final Module LEAVE = new Module("leave", "Auto Leave", "Utilities", slider("Здоровье", 2, 18, 1, 6, " HP"));
    static final Module TAPE = new Module("tape", "Tape Mouse", "Utilities", new Opt("Кнопка", "Левая", "Правая"));

    private static boolean zooming, taping, wasDead;
    private static float zoomNow = 1;

    public static float zoomFactor() {
        zoomNow += ((zooming ? 1f / num(ZOOM, "Приближение") : 1f) - zoomNow) * 0.15f;
        return zoomNow;
    }

    public static float aspectFactor() {
        if (!ASPECT.on) return 1;
        MinecraftClient mc = MinecraftClient.getInstance();
        float real = mc.getWindow().getFramebufferWidth() / (float) Math.max(1, mc.getWindow().getFramebufferHeight());
        float want = switch (ASPECT.opt(0)) { case "4:3" -> 4f / 3; case "16:10" -> 1.6f; case "1:1" -> 1f; default -> 21f / 9; };
        return real / want;
    }

    public static void hand(MatrixStack m, Arm arm) {
        if (!HAND.on) return;
        int side = arm == Arm.RIGHT ? 1 : -1;
        m.translate(side * num(HAND, "Вправо") / 200f, num(HAND, "Вверх") / 200f, -num(HAND, "Вперёд") / 200f);
        float k = num(HAND, "Размер") / 100f;
        m.scale(k, k, k);
    }

    public static boolean hideFire() { return TWEAKS.on && flag(TWEAKS, "Убрать огонь"); }
    public static boolean hideWater() { return TWEAKS.on && flag(TWEAKS, "Убрать воду"); }

    public static boolean slotLocked() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return LOCK.on && mc.player != null && mc.player.getInventory().selectedSlot == (int) num(LOCK, "Слот") - 1;
    }

    private static void utilities(MinecraftClient mc) {
        var p = mc.player;
        if (DEATH.on && p.isDead() && !wasDead) {
            point = p.getPos();
            GPS.on = true;
        }
        wasDead = p.isDead();
        if (LEAVE.on && !p.isDead() && p.getHealth() <= num(LEAVE, "Здоровье") && mc.getNetworkHandler() != null
                && !mc.isInSingleplayer()) {
            LEAVE.on = false;
            save();
            mc.getNetworkHandler().getConnection().disconnect(Text.literal("NeronVisuals: Auto Leave (мало здоровья)"));
            return;
        }
        boolean want = TAPE.on && mc.currentScreen == null;
        var key = TAPE.opt(0).equals("Левая") ? mc.options.attackKey : mc.options.useKey;
        if (want) {
            key.setPressed(true);
            taping = true;
        } else if (taping) {
            mc.options.attackKey.setPressed(false);
            mc.options.useKey.setPressed(false);
            taping = false;
        }
    }

    static Opt held;
    static int heldX, heldW;
    private static float islandWidth = 120;
    private static final Map<Integer, List<Vec3d>> PEARLS = new HashMap<>();

    static final Module FOG = new Module("fog", "CustomFog", "Render",
            slider("Дистанция", 10, 200, 5, 60, " бл."), new Opt("Цвет", "Серый", "Фиолетовый", "Голубой", "Розовый", "Чёрный", "Оранжевый"));
    static final Module SNOWFALL = new Module("snowfall", "Snow", "Render",
            slider("Количество", 20, 400, 10, 100, ""), slider("Скорость", 20, 300, 10, 60, "%"));
    static final Module HITCIRCLE = new Module("hitcircle", "HitCircle", "Render", color(),
            slider("Размер", 30, 250, 10, 100, "%"));
    static final Module HITWAVE = new Module("hitwave", "HitWave", "Render", color(),
            slider("Размер", 30, 250, 10, 100, "%"));
    static final Module DAMAGE = new Module("damage", "DamageParticles", "Render",
            slider("Количество", 1, 20, 1, 6, ""));
    static final Module SMOOTH = new Module("smooth", "SmoothCamera", "Render");
    static final Module HEALTH = new Module("health", "HealthIndicator", "Utility",
            slider("Дальность", 4, 48, 2, 20, " бл."), new Opt("Кто", "Все", "Игроки"));
    static final Module SATUR = new Module("satur", "FoodSaturation", "HUD", size(), color());
    static final Module CMDFIX = new Module("cmdfix", "CommandFix", "Utility");
    static final Module FRIENDS = new Module("friends", "FriendHelper", "Utility", bind("Добавить / убрать", 0),
            yes("Не бить друзей"));
    static final Module NAME = new Module("name", "NameProtect", "Utility");
    static final Module SAFE = new Module("safe", "PVPSafe", "Utility", slider("Секунд после боя", 5, 60, 5, 15, ""));

    private static final java.util.Set<String> FRIEND_NAMES = new java.util.HashSet<>();
    private static final List<double[]> CIRCLES = new ArrayList<>();
    private static final Map<Integer, Float> HP = new HashMap<>();
    private static long combatTime;
    private static boolean friendDown, smoothed;

    static Path friendsFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("neronvisuals-friends.txt");
    }

    private static boolean isFriend(net.minecraft.entity.Entity e) {
        return FRIENDS.on && e instanceof PlayerEntity && FRIEND_NAMES.contains(e.getName().getString());
    }

    // раскладка: то, что набрано русскими буквами, переводится в латиницу
    static String fixLayout(String text) {
        String ru = "йцукенгшщзхъфывапролджэячсмитьбю";
        String en = "qwertyuiop[]asdfghjkl;'zxcvbnm,.";
        int space = text.indexOf(' ');
        String command = space < 0 ? text : text.substring(0, space);
        StringBuilder out = new StringBuilder();
        for (char c : command.toCharArray()) {
            int i = ru.indexOf(Character.toLowerCase(c));
            out.append(i < 0 ? c : en.charAt(i));
        }
        return out + (space < 0 ? "" : text.substring(space));
    }

    private static void moreFeatures(MinecraftClient mc) {
        var p = mc.player;
        long now = System.currentTimeMillis();
        if (SMOOTH.on) {
            mc.options.smoothCameraEnabled = true;
            smoothed = true;
        } else if (smoothed) {
            mc.options.smoothCameraEnabled = false;
            smoothed = false;
        }
        if (p.hurtTime > 0) combatTime = now;

        int code = FRIENDS.opts[0].i;
        boolean pressed = code != 0 && (code < 0
                ? GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), -code - 1) == GLFW.GLFW_PRESS
                : InputUtil.isKeyPressed(mc.getWindow().getHandle(), code));
        if (pressed && !friendDown && FRIENDS.on && mc.currentScreen == null
                && mc.targetedEntity instanceof PlayerEntity other) {
            String name = other.getName().getString();
            boolean added = FRIEND_NAMES.add(name);
            if (!added) FRIEND_NAMES.remove(name);
            p.sendMessage(Text.literal((added ? "Друг добавлен: " : "Друг убран: ") + name), true);
            try {
                Files.write(friendsFile(), FRIEND_NAMES);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        friendDown = pressed;

        if (DAMAGE.on) {
            java.util.Set<Integer> seen = new java.util.HashSet<>();
            for (var e : mc.world.getEntities()) {
                if (!(e instanceof LivingEntity living) || e == p || e.squaredDistanceTo(p) > 1024) continue;
                seen.add(e.getId());
                Float before = HP.put(e.getId(), living.getHealth());
                if (before == null || living.getHealth() >= before) continue;
                for (int i = 0; i < num(DAMAGE, "Количество"); i++) {
                    spawn(mc, ParticleTypes.DAMAGE_INDICATOR, e.getX(), e.getY() + e.getHeight() * 0.7, e.getZ(),
                            mc.world.random.nextGaussian() * 0.2, 0.2, mc.world.random.nextGaussian() * 0.2);
                }
            }
            HP.keySet().retainAll(seen);
        } else {
            HP.clear();
        }

    }

    private static void moreRender(WorldRenderContext context, VertexConsumerProvider out, MatrixStack matrices,
                                   float delta, long now) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Glow glow = new Glow(out, matrices, context.camera(), percent(VIS.opts[0]));
        seasonRender(glow, delta, now);
        CIRCLES.removeIf(c -> now - c[3] > 600);
        for (double[] c : CIRCLES) {
            double t = (now - c[3]) / 600.0;
            if (HITCIRCLE.on) {
                glow.bubble(new Vec3d(c[0], c[1], c[2]), (0.2 + t) * num(HITCIRCLE, "Размер") / 100,
                        rgb(HITCIRCLE.opt(0)), 255 * (1 - t));
            }
            if (HITWAVE.on) {
                glow.ring(new Vec3d(c[0], c[4] + 0.05, c[2]), t * 2.2 * num(HITWAVE, "Размер") / 100, 0.2,
                        rgb(HITWAVE.opt(0)), 255 * (1 - t));
            }
        }
        if (SNOWFALL.on) {
            Vec3d me = mc.player.getLerpedPos(delta);
            double speed = num(SNOWFALL, "Скорость") / 100;
            for (int i = 0; i < num(SNOWFALL, "Количество"); i++) {
                double x = wrap(i * 7.77 + Math.sin(now / 1200.0 + i) * 0.6, me.x);
                double z = wrap(i * 3.31 + Math.cos(now / 1500.0 + i) * 0.6, me.z);
                double fall = (i * 0.618 + now * speed / 8000.0) % 1;
                glow.star(new Vec3d(x, me.y + 9 - fall * 11, z), 0.07, i, 0xE8F4FF, 220);
            }
        }
        if (HEALTH.on) {
            double max = num(HEALTH, "Дальность");
            for (var e : mc.world.getEntities()) {
                if (!(e instanceof LivingEntity living) || e == mc.player || e.isInvisible()
                        || e.squaredDistanceTo(mc.player) > max * max) continue;
                if (HEALTH.opt(1).equals("Игроки") && !(e instanceof PlayerEntity)) continue;
                double part = Math.max(0, Math.min(1, living.getHealth() / living.getMaxHealth()));
                Vec3d left = e.getLerpedPos(delta).add(0, e.getHeight() + 0.25, 0).subtract(glow.right.multiply(0.4));
                Vec3d up = glow.up.multiply(0.07);
                Vec3d full = left.add(glow.right.multiply(0.8)), now2 = left.add(glow.right.multiply(0.8 * part));
                int color = part > 0.5 ? 0xFF4ADE80 : part > 0.25 ? 0xFFFACC15 : 0xFFEF4444;
                quad(out, matrices, color, color, left, now2, now2.add(up), left.add(up));
                quad(out, matrices, 0x90101014, 0x90101014, now2, full, full.add(up), now2.add(up));
            }
        }
    }

    static boolean flies() {
        return KILL.opt(0).equals("Шахед") || KILL.opt(0).equals("Бочколёт");
    }

    // ---------- свои скины из папки ----------
    private static Module skinModule;
    private static final Map<String, Identifier> SKINS = new HashMap<>();

    private static Path skinDir() {
        return FabricLoader.getInstance().getConfigDir().resolve("neronvisuals-skins");
    }

    private static void findSkins() {
        List<String> names = new ArrayList<>();
        try {
            Files.createDirectories(skinDir());
            try (var files = Files.list(skinDir())) {
                files.map(f -> f.getFileName().toString()).filter(n -> n.toLowerCase().endsWith(".png"))
                        .sorted().forEach(names::add);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        if (names.isEmpty()) names.add("Нет файлов");
        skinModule = new Module("skin", "Свой скин", "Cosmetics",
                new Opt("Файл", names.toArray(new String[0])), new Opt("Руки", "Обычные", "Тонкие"));
    }

    public static SkinTextures skin(Object player, SkinTextures original) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (skinModule == null || !skinModule.on || player != mc.player) return null;
        String file = skinModule.opt(0);
        if (!SKINS.containsKey(file)) {
            Identifier id = null;
            try (InputStream in = Files.newInputStream(skinDir().resolve(file))) {
                var image = NativeImage.read(in);
                if (image.getWidth() == 64 && image.getHeight() == 64) {
                    id = Identifier.of("neronvisuals", "skin/" + SKINS.size());
                    mc.getTextureManager().registerTexture(id, new NativeImageBackedTexture(image));
                } else {
                    image.close();
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
            SKINS.put(file, id);
        }
        Identifier id = SKINS.get(file);
        if (id == null) return null;
        var model = skinModule.opt(1).equals("Тонкие") ? SkinTextures.Model.SLIM : SkinTextures.Model.WIDE;
        return new SkinTextures(id, null, original.capeTexture(), original.elytraTexture(), model, original.secure());
    }

    static final Module BODY3D = new Module("body3d", "3D-тело", "Cosmetics", new Opt("Вид", "Робот", "Сыр", "Звезда"));
    private static double bodyStep;

    public static boolean replacesBody(net.minecraft.entity.Entity entity) {
        MinecraftClient mc = MinecraftClient.getInstance();
        return BODY3D.on && entity == mc.player && !mc.player.isSpectator() && !mc.player.isInvisible()
                && !mc.options.getPerspective().isFirstPerson();
    }

    static void clip(int n) {
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(
                SoundEvent.of(Identifier.of("neronvisuals", "clip" + n)), 1f, 1f));
    }

    // траектория стрелы из лука или арбалета
    private static void arrows(MinecraftClient mc, VertexConsumerProvider out, MatrixStack matrices, float delta) {
        var p = mc.player;
        ItemStack stack = p.getMainHandStack();
        double power;
        int shots = 1;
        if (p.isUsingItem() && p.getActiveItem().isOf(Items.BOW)) {
            double f = p.getItemUseTime() / 20.0;
            power = Math.min(1, (f * f + f * 2) / 3) * 3;
        } else if (stack.isOf(Items.CROSSBOW) && CrossbowItem.isCharged(stack)) {
            power = 3.15;
            var loaded = stack.get(DataComponentTypes.CHARGED_PROJECTILES);
            if (loaded != null && loaded.getProjectiles().size() > 1) shots = 3;
        } else {
            return;
        }
        if (power < 0.3) return;
        for (int n = 0; n < shots; n++) {
            double turn = Math.toRadians(shots == 1 ? 0 : (n - 1) * 10);
            Vec3d speed = p.getRotationVec(delta).rotateY((float) turn).multiply(power);
            Vec3d pos = p.getCameraPosVec(delta).add(0, -0.1, 0);
            for (int i = 0; i < 80; i++) {
                Vec3d next = pos.add(speed);
                speed = speed.multiply(0.99).add(0, -0.05, 0);
                if (i > 0) line(out, matrices, pos, next, 0xFF000000 | rgb(PEARL.opt(0)));
                pos = next;
                if (!mc.world.getBlockState(BlockPos.ofFloored(pos)).isAir()) break;
            }
        }
    }

    static final Module HEADWEAR = new Module("headwear", "3D-шапка", "Cosmetics", new Opt("Вид", "Корона", "Рожки", "Цилиндр", "Уши кота", "Колпак ведьмы", "Наушники"));
    static final Module SWORD = new Module("backsword", "3D-меч на спине", "Cosmetics", color());
    static final Module DRAGON = new Module("dragon", "3D-дракончик", "Cosmetics");

    static final Module FEET = new Module("feet", "Кольцо под ногами", "Render", color());


    static final Module SHOULDER = new Module("shoulder", "3D-питомец на плече", "Cosmetics", new Opt("Кто", "Котик", "Попугай", "Слайм"));
    static final Module KNIFE = new Module("knife", "3D-нож", "Cosmetics",
            new Opt("Вид", "Бабочка", "Керамбит", "Кинжал", "Тесак"), color());

    public static boolean knife(LivingEntity entity, ItemStack stack, MatrixStack matrices, VertexConsumerProvider out,
                                boolean left) {
        if (!KNIFE.on || entity != MinecraftClient.getInstance().player || !stack.isIn(ItemTags.SWORDS)) return false;
        Knife.draw(out, matrices, KNIFE.opt(0), rgb(KNIFE.opt(1)), left ? -1 : 1);
        return true;
    }

    static void whoosh() {
        if (!SOUNDS.on || !SOUNDS.opts[2].yes()) return;
        play("whoosh", Integer.parseInt(SOUNDS.opt(1).replace("%", "")) / 100f);
    }

    static void play(String id, float volume) {
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(
                SoundEvent.of(Identifier.of("neronvisuals", id)), 1f, volume));
    }

    // ---------- погодные пресеты ----------
    static final Module SEASON = new Module("season", "Погода: пресеты", "Render",
            new Opt("Погода", "Дождь", "Гроза", "Снегопад", "Хэллоуин", "Осень"),
            slider("Сила осадков", 10, 100, 5, 60, "%"), slider("Ветер", 0, 100, 5, 30, "%"),
            slider("Плотность дымки", 0, 100, 5, 40, "%"), yes("Звуки"), yes("Менять время"));
    private static long nextRain, nextWind, flashStart, nextFlash;

    private static String season() { return SEASON.on ? SEASON.opt(0) : ""; }

    private static void seasonTick(MinecraftClient mc) {
        if (!SEASON.on) return;
        String kind = season();
        long now = System.currentTimeMillis();
        mc.world.setRainGradient(0f);
        if (flag(SEASON, "Менять время")) {
            mc.world.getLevelProperties().setTimeOfDay(switch (kind) {
                case "Хэллоуин" -> 13000L;
                case "Осень" -> 11500L;
                case "Гроза" -> 14000L;
                default -> 6000L;
            });
        }
        if (kind.equals("Гроза") && now > nextFlash) {
            nextFlash = now + 5000 + mc.world.random.nextInt(8000);
            flashStart = now;
            if (flag(SEASON, "Звуки")) mc.player.playSound(SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 0.7f, 0.9f);
        }
        if (!flag(SEASON, "Звуки")) return;
        float power = num(SEASON, "Сила осадков") / 100;
        if ((kind.equals("Дождь") || kind.equals("Гроза")) && now > nextRain) {
            nextRain = now + 350;
            mc.player.playSound(SoundEvent.of(Identifier.ofVanilla("weather.rain")), 0.15f + power * 0.35f, 1f);
        }
        if (!kind.equals("Дождь") && num(SEASON, "Ветер") > 0 && now > nextWind) {
            nextWind = now + 6000;
            mc.player.playSound(SoundEvent.of(Identifier.ofVanilla("item.elytra.flying")), num(SEASON, "Ветер") / 500, 0.7f);
        }
    }

    private static void seasonRender(Glow glow, float delta, long now) {
        if (!SEASON.on) return;
        String kind = season();
        Vec3d me = MinecraftClient.getInstance().player.getLerpedPos(delta);
        double power = num(SEASON, "Сила осадков") / 100, wind = num(SEASON, "Ветер") / 100;
        boolean rain = kind.equals("Дождь") || kind.equals("Гроза");
        int count = (int) (power * (rain ? 500 : kind.equals("Снегопад") ? 450 : 180));
        double slowness = rain ? 900 : kind.equals("Снегопад") ? 6000 : 9000;
        for (int i = 0; i < count; i++) {
            double drift = wind * now / (rain ? 500.0 : 700.0);
            double x = wrap(i * 5.17 + drift + (rain ? 0 : Math.sin(now / 900.0 + i) * 0.5), me.x);
            double z = wrap(i * 11.93 + Math.cos(now / 1300.0 + i) * (rain ? 0 : 0.5), me.z);
            double fall = (i * 0.618 + now / slowness) % 1;
            Vec3d at = new Vec3d(x, me.y + 9 - fall * 10, z);
            switch (kind) {
                case "Дождь", "Гроза" -> glow.beam(at, at.add(-wind * 0.35, 0.7, 0), 0.011, 0x9FC4FF, 120);
                case "Снегопад" -> glow.orb(at, 0.035 + (i % 4) * 0.01, 0xF2F8FF, 230);
                case "Осень" -> glow.cube(at, 0.04, now / 350.0 + i,
                        i % 3 == 0 ? 0xFFB52E : i % 3 == 1 ? 0xF26B1D : 0xC93A1A, 255);
                default -> {
                    if (i % 9 == 0) {
                        // летучие мыши
                        double turn = now / 1400.0 + i;
                        Vec3d bat = me.add(Math.cos(turn) * (4 + i % 5), 3.5 + Math.sin(turn * 3 + i) * 0.6, Math.sin(turn) * (4 + i % 5));
                        double flap = Math.sin(now / 70.0 + i) * 0.18;
                        for (int s = -1; s <= 1; s += 2) {
                            Vec3d tip = bat.add(glow.right.multiply(s * 0.38)).add(0, flap, 0);
                            glow.quad(bat.add(0, 0.07, 0), tip, tip, bat.add(0, -0.07, 0), 0xA050FF, 200, 90);
                        }
                        glow.orb(bat, 0.07, 0xFF7A1A, 220);
                    } else {
                        // светлячки над землёй
                        Vec3d fly = new Vec3d(x, me.y + 0.3 + (i % 7) * 0.3 + Math.sin(now / 600.0 + i) * 0.3, z);
                        glow.orb(fly, 0.08, i % 2 == 0 ? 0x8CFF5A : 0xFF8C1A, 130 + Math.sin(now / 250.0 + i) * 110);
                    }
                }
            }
        }
    }

    static final Module CINEMATIC = new Module("cinematic", "Cinematic", "Visuals",
            yes("Туман метели"), slider("Густота тумана", 0, 100, 5, 40, "%"), yes("Метель"),
            slider("Снежинки метели", 20, 400, 10, 120, ""), slider("Скорость метели", 20, 300, 10, 90, "%"),
            yes("Сугробики на блоках"), slider("Радиус сугробиков", 4, 32, 2, 16, ""),
            slider("Плотность сугробиков", 10, 100, 5, 60, "%"));
    static final Module FAKE = new Module("fake", "FakePlayer", "Utilities");

    /** {начало, конец, r, g, b} или null, если туман обычный */
    public static float[] fog(float viewDistance) {
        float haze = SEASON.on ? num(SEASON, "Плотность дымки") / 100 : 0;
        if (haze > 0) {
            int sky = skyColor();
            float far = Math.max(16, viewDistance * (1 - haze * 0.85f));
            return new float[]{far * 0.1f, far, ((sky >> 16) & 255) / 255f, ((sky >> 8) & 255) / 255f, (sky & 255) / 255f};
        }
        float blizzard = blizzardFog();
        if (blizzard > 0) {
            float end = Math.max(12, viewDistance * (1 - blizzard * 0.9f));
            return new float[]{end * 0.1f, end, 0.75f, 0.79f, 0.85f};
        }
        if (!FOG.on) return null;
        int c = switch (FOG.opts[1].get()) {
            case "Фиолетовый" -> 0x8B6FC9;
            case "Голубой" -> 0x8FC7F0;
            case "Розовый" -> 0xE8A0CE;
            case "Чёрный" -> 0x0A0A10;
            case "Оранжевый" -> 0xE8902E;
            default -> 0xA8AEB8;
        };
        float end = num(FOG, "Дистанция");
        return new float[]{end * 0.15f, end, ((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f};
    }

    public static float blizzardFog() {
        return CINEMATIC.on && flag(CINEMATIC, "Туман метели") ? num(CINEMATIC, "Густота тумана") / 100 : 0;
    }

    static final String DEFAULT_CONFIG = "autocfg";
    static String activeConfig = DEFAULT_CONFIG;

    static Path configDir() {
        return FabricLoader.getInstance().getConfigDir().resolve("neronvisuals-configs");
    }

    static Path configPath(String name) { return configDir().resolve(name + ".properties"); }

    private static Path activeFile() { return configDir().resolve("active.txt"); }

    static List<String> configs() {
        List<String> names = new ArrayList<>();
        names.add(DEFAULT_CONFIG);
        try (var files = Files.list(configDir())) {
            files.map(f -> f.getFileName().toString()).filter(n -> n.endsWith(".properties"))
                    .map(n -> n.substring(0, n.length() - 11)).filter(n -> !n.equals(DEFAULT_CONFIG))
                    .sorted().forEach(names::add);
        } catch (Exception ignored) {
        }
        return names;
    }

    static void saveConfig(String name) {
        save();
        copy(CONFIG, configPath(name));
    }

    // новый конфиг сразу становится активным
    static void createConfig(String name) {
        if (name.isEmpty() || configs().contains(name)) return;
        activeConfig = name;
        save();
        writeActive();
    }

    static void selectConfig(String name) {
        save();
        activeConfig = name;
        writeActive();
        if (Files.exists(configPath(name))) {
            copy(configPath(name), CONFIG);
            load();
        }
        save();
    }

    static void deleteConfig(String name) {
        if (name.equals(DEFAULT_CONFIG)) return;
        if (name.equals(activeConfig)) selectConfig(DEFAULT_CONFIG);
        try {
            Files.deleteIfExists(configPath(name));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void copy(Path from, Path to) {
        try {
            Files.createDirectories(configDir());
            Files.copy(from, to, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void writeActive() {
        try {
            Files.createDirectories(configDir());
            Files.writeString(activeFile(), activeConfig);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    static Opt bind(String name, int code) {
        Opt o = new Opt(name, "");
        o.bind = true;
        o.i = code;
        return o;
    }

    static String keyName(int code) {
        if (code == 0) return "Нет";
        if (code < 0) return "M" + (-code);
        return InputUtil.Type.KEYSYM.createFromCode(code).getLocalizedText().getString();
    }

    // PvPHelper: берёт предмет из хотбара, использует и возвращает прежний слот
    static final Module PVP = new Module("pvp", "PvPHelper", "Utility",
            bind("Пёрл", -3), bind("Трапка", 0), bind("Пласт", 0));
    private static final boolean[] PVP_DOWN = new boolean[5];
    private static int returnSlot = -1, returnTicks;

    private static void pvpHelper(MinecraftClient mc) {
        var inventory = mc.player.getInventory();
        if (returnSlot >= 0 && --returnTicks <= 0) {
            inventory.selectedSlot = returnSlot;
            returnSlot = -1;
        }
        long window = mc.getWindow().getHandle();
        for (int n = 0; n < 5; n++) {
            int code = PVP.opts[n].i;
            boolean pressed = code != 0 && (code < 0
                    ? GLFW.glfwGetMouseButton(window, -code - 1) == GLFW.GLFW_PRESS
                    : InputUtil.isKeyPressed(window, code));
            boolean clicked = pressed && !PVP_DOWN[n];
            PVP_DOWN[n] = pressed;
            if (!clicked || !PVP.on || mc.currentScreen != null || returnSlot >= 0) continue;
            for (int slot = 0; slot < 9; slot++) {
                if (!pvpItem(n, inventory.getStack(slot))) continue;
                returnSlot = inventory.selectedSlot;
                returnTicks = 3;
                inventory.selectedSlot = slot;
                mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                mc.player.swingHand(Hand.MAIN_HAND);
                break;
            }
        }
    }

    private static boolean pvpItem(int which, ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (which == 0) return stack.isOf(Items.ENDER_PEARL);
        String name = stack.getName().getString().toLowerCase();
        if (which == 3) return name.contains("дезориент") || stack.isOf(Items.ENDER_EYE);
        if (which == 4) return name.contains("явная пыль") || stack.isOf(Items.SUGAR);
        return which == 1 ? name.contains("трапка") || stack.isOf(Items.NETHERITE_SCRAP)
                : name.contains("пласт") || stack.isOf(Items.DRIED_KELP);
    }

    // переключение функций по назначенным клавишам
    private static void binds(MinecraftClient mc) {
        for (Module m : ALL) {
            if (m.key == 0) continue;
            boolean pressed = InputUtil.isKeyPressed(mc.getWindow().getHandle(), m.key);
            if (pressed && !m.down && mc.currentScreen == null) toggle(m);
            m.down = pressed;
        }
    }

    static {
        for (Module m : ALL) {
            if (m.cat.equals("Косметика")) m.cat = "Visuals";
            if (m.cat.equals("Player") || m.cat.equals("Helpers")) m.cat = "Utilities";
        }
        new Hud(KEYS, 6, 260);
        new Hud(SATUR, 6, 320);
        add(CROSS, new Opt("Вид", "Кольцо", "Крест", "Точка"));
        add(PVP, bind("Дезориентация", 0), bind("Явная пыль", 0));
        add(SOUND, new Opt("Звук", "Опыт", "Клип 1", "Клип 3"));
        add(CRIT, new Opt("Звук", "Обычный", "Видео 1", "Видео 2", "Видео 3", "Видео 4"));
        add(HOTBAR, yes("Полоски здоровья"));
        add(HIT, slider("Разлёт", 30, 250, 10, 100, "%"), slider("Размер частиц", 40, 250, 10, 100, "%"));
        add(JUMP, slider("Длительность", 300, 2000, 100, 900, " мс"), slider("Толщина", 30, 300, 10, 100, "%"));
        add(TRAILS, slider("Длина", 200, 2000, 100, 600, " мс"), slider("Ширина", 10, 150, 5, 50, "%"),
                slider("Прозрачность", 10, 100, 5, 65, "%"));
        add(HAT, slider("Ширина", 50, 180, 5, 100, "%"), slider("Высота", 30, 200, 10, 100, "%"));
        add(HALO, slider("Размер", 50, 200, 5, 100, "%"), slider("Высота", 0, 80, 5, 30, ""));
        add(BOXES, slider("Заливка", 5, 60, 5, 20, "%"), slider("Дальность", 8, 64, 4, 32, " бл."));
        add(BLOCK, slider("Заливка", 0, 70, 5, 25, "%"));
        add(RING, slider("Размер", 40, 220, 10, 100, "%"), slider("Скорость", 20, 300, 10, 100, "%"),
                slider("Количество", 3, 16, 1, 6, ""), slider("Радиус", 40, 180, 5, 85, "%"));
        add(AMBIENT, slider("Размер", 30, 300, 10, 100, "%"), slider("Высота", 3, 20, 1, 9, " бл."));
        add(PEARLFX, new Opt("Стиль", "Комета", "Спираль", "Звёзды"), slider("Размер", 40, 250, 10, 100, "%"),
                slider("Длина", 10, 80, 5, 30, ""));
        add(KILL, slider("Длительность", 800, 4000, 200, 1800, " мс"));
        add(KILL, new Opt("Звук убийства", "Стандартный", "Клип"));
        add(WINGS, slider("Взмах", 20, 300, 10, 100, "%"));
        add(DOG, slider("Дистанция", 50, 300, 10, 100, "%"));
        add(MARK, yes("По центру"), slider("Прозрачность", 30, 100, 5, 92, "%"), slider("Скругление", 0, 12, 1, 12, ""),
                yes("Время"));
        add(MARK, yes("Координаты и BPS"));
        OPTIM.cat = "Utilities";
        for (Module m : List.of(VIS, THEME, FONT, SOUNDS, SOUND, CRIT)) m.cat = "Настройки";
        for (Module m : ALL) {
            m.cat = switch (m.cat) {
                case "Visuals" -> "Render";
                case "Utilities", "Helpers", "Player" -> "Utility";
                case "Настройки" -> "Theme";
                default -> m.cat;
            };
        }
        for (Module m : List.of(DOG, WINGS, CAPE, HAT, HALO)) m.cat = "Cosmetics";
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
        findSkins();
        load();
        try {
            if (Files.exists(friendsFile())) FRIEND_NAMES.addAll(Files.readAllLines(friendsFile()));
        } catch (Exception e) {
            e.printStackTrace();
        }
        ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
            // «.рщьу» вместо «/home»
            var mc = MinecraftClient.getInstance();
            if (!CMDFIX.on || !message.startsWith(".") || message.length() < 2 || mc.getNetworkHandler() == null
                    || "йцукенгшщзхфывапролджэячсмитьбю".indexOf(Character.toLowerCase(message.charAt(1))) < 0) return true;
            mc.getNetworkHandler().sendChatCommand(fixLayout(message.substring(1)));
            return false;
        });
        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
            var mc = MinecraftClient.getInstance();
            String me = mc.getSession().getUsername();
            if (!NAME.on || !message.getString().contains(me)) return message;
            return Text.literal(message.getString().replace(me, "Protected"));
        });
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof GameMenuScreen)) return;
            ScreenEvents.afterRender(screen).register((s, ctx, mx, my, d) -> {
                long left = (long) (num(SAFE, "Секунд после боя") * 1000) - (System.currentTimeMillis() - combatTime);
                for (var button : Screens.getButtons(s)) {
                    String label = button.getMessage().getString();
                    if (label.equals(Text.translatable("menu.disconnect").getString())
                            || label.equals(Text.translatable("menu.returnToMenu").getString())) {
                        button.active = !SAFE.on || left <= 0;
                    }
                }
                if (SAFE.on && left > 0) txt(ctx, "PVPSafe: выход через " + (left / 1000 + 1) + " с", 8, 8, 0xFFFF8080);
            });
        });
        try {
            if (Files.exists(activeFile())) activeConfig = Files.readString(activeFile()).trim();
        } catch (Exception e) {
            e.printStackTrace();
        }
        WorldRenderEvents.AFTER_ENTITIES.register(NeronVisuals::renderWorld);
        WorldRenderEvents.START.register(context -> {
            var world = MinecraftClient.getInstance().world;
            if (world == null) return;
            if (SEASON.on && flag(SEASON, "Менять время")) {
                world.getLevelProperties().setTimeOfDay(switch (season()) {
                    case "Хэллоуин" -> 13000L;
                    case "Осень" -> 11500L;
                    case "Гроза" -> 14000L;
                    default -> 6000L;
                });
            } else if (TIME.on) {
                world.getLevelProperties().setTimeOfDay(switch (TIME.opt(0)) {
                    case "Закат" -> 12500L;
                    case "Ночь" -> 18000L;
                    case "Рассвет" -> 23200L;
                    default -> 6000L;
                });
            }
        });
        KeyBinding menu = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "NeronVisuals меню", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "NeronVisuals"));

        KeyBinding gpsKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "GPS: поставить точку", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, "NeronVisuals"));

        KeyBinding lookKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "FreeLook (держать)", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, "NeronVisuals"));

        KeyBinding zoomKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "Zoom (держать)", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_C, "NeronVisuals"));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            zooming = ZOOM.on && zoomKey.isPressed() && mc.currentScreen == null;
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
            if (isFriend(entity) && flag(FRIENDS, "Не бить друзей")) return ActionResult.FAIL;
            combatTime = System.currentTimeMillis();
            if (HITCIRCLE.on || HITWAVE.on) {
                CIRCLES.add(new double[]{entity.getX(), entity.getY() + entity.getHeight() * 0.6, entity.getZ(),
                        System.currentTimeMillis(), entity.getY()});
            }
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
                String kind = CRIT.opts[CRIT.opts.length - 1].get();
                if (kind.equals("Обычный")) player.playSound(SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1f, Float.parseFloat(CRIT.opt(0)));
                else play("crit" + kind.substring(kind.length() - 1), 1f);
            }
            if (SOUND.on) {
                float volume = Integer.parseInt(SOUND.opt(1).replace("%", "")) / 100f;
                String pick = SOUND.opts[SOUND.opts.length - 1].get();
                if (pick.equals("Опыт")) player.playSound(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, volume, Float.parseFloat(SOUND.opt(0)));
                else clip(pick.equals("Клип 1") ? 1 : 3);
            }
            return entity == Extras.fake ? ActionResult.FAIL : ActionResult.PASS;
        });

        HudRenderCallback.EVENT.register((ctx, counter) -> {
            long frame = System.currentTimeMillis();
            frameStep = Math.min(100, Math.max(1, frame - frameTime));
            frameTime = frame;
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player == null || mc.options.hudHidden) return;
            boolean editing = mc.currentScreen instanceof ChatScreen;
            for (Hud hud : HUDS) if (hud.m.on) draw(ctx, mc, hud, editing);
            if (CROSS.on && mc.options.getPerspective().isFirstPerson()) {
                int radius = Integer.parseInt(CROSS.opt(1));
                String view = "Кольцо";
                for (Opt o : CROSS.opts) if (o.name.equals("Вид")) view = o.get();
                int cx = ctx.getScaledWindowWidth() / 2, cy = ctx.getScaledWindowHeight() / 2, col = 0xFF000000 | rgb(CROSS.opt(0));
                if (view.equals("Крест")) {
                    ctx.fill(cx - radius, cy, cx - 2, cy + 1, col);
                    ctx.fill(cx + 3, cy, cx + radius + 1, cy + 1, col);
                    ctx.fill(cx, cy - radius, cx + 1, cy - 2, col);
                    ctx.fill(cx, cy + 3, cx + 1, cy + radius + 1, col);
                } else if (view.equals("Точка")) {
                    round(ctx, cx - 2, cy - 2, 4, 4, 2, col);
                } else for (int i = 0; i < 48; i++) {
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
            held = null;
            ScreenMouseEvents.allowMouseClick(screen).register((s, mx, my, button) -> {
                if (popup != null) {
                    int row = (int) Math.floor((my - popupY - 20) / 16);
                    if (mx >= popupX && mx < popupX + 170 && my >= popupY && my < popupY + 24 + popup.opts.length * 16) {
                        if (my >= popupY + 20 && row < popup.opts.length) {
                            Opt o = popup.opts[row];
                            if (o.slider) {
                                held = o;
                                heldX = popupX + 4;
                                heldW = 162;
                                slide(mx);
                            } else {
                                o.cycle(button == 1 ? -1 : 1);
                                save();
                            }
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
                Opt size = hud.m.opts[0];
                size.i = Math.max(0, Math.min(size.values.length - 1, size.i + (vertical > 0 ? 1 : -1)));
                save();
                return false;
            });
            ScreenMouseEvents.afterMouseRelease(screen).register((s, mx, my, button) -> {
                if (drag != null || held != null) save();
                drag = null;
                held = null;
            });
            ScreenEvents.afterRender(screen).register((s, ctx, mx, my, delta) -> {
                if (drag != null) {
                    if (drag.m == MARK) for (Opt o : MARK.opts) if (o.name.equals("По центру")) o.i = 1;
                    drag.x = Math.max(0, Math.min(s.width - drag.w, mx - dragX));
                    drag.y = Math.max(0, Math.min(s.height - drag.h, my - dragY));
                }
                if (popup == null) return;
                if (held != null) slide(mx);
                ctx.getMatrices().push();
                ctx.getMatrices().translate(0, 0, 400);
                round(ctx, popupX, popupY, 170, 24 + popup.opts.length * 16, 9, 0xF5121019);
                txt(ctx, popup.title, popupX + 8, popupY + 6, 0xFF000000 | rgb(THEME.opt(0)));
                for (int i = 0; i < popup.opts.length; i++) {
                    int y = popupY + 20 + i * 16;
                    Opt o = popup.opts[i];
                    drawOpt(ctx, o, popupX + 4, y, 162);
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
        }
        kills(mc);
        binds(mc);
        seasonTick(mc);
        moreFeatures(mc);
        pvpHelper(mc);
        Extras.tickFake(mc, FAKE.on);
        Extras.tickDrifts(mc, CINEMATIC.on && flag(CINEMATIC, "Сугробики на блоках"),
                (int) num(CINEMATIC, "Радиус сугробиков"), (int) num(CINEMATIC, "Плотность сугробиков"));
        utilities(mc);
        if (mc.player == null || mc.world == null) return;
        if (TIME.on) {
            long day = switch (TIME.opt(0)) { case "Закат" -> 12500L; case "Ночь" -> 18000L; case "Рассвет" -> 23200L; default -> 6000L; };
            mc.world.getLevelProperties().setTimeOfDay(day);
        }
        if (WEATHER.on) {
            mc.world.setRainGradient(0f);
            mc.world.setThunderGradient(0f);
        }
        if (PEARLFX.on) {
            java.util.Set<Integer> alive = new java.util.HashSet<>();
            for (var e : mc.world.getEntities()) {
                if (!(e instanceof EnderPearlEntity)) continue;
                alive.add(e.getId());
                List<Vec3d> path = PEARLS.computeIfAbsent(e.getId(), k -> new ArrayList<>());
                path.add(e.getPos());
                while (path.size() > num(PEARLFX, "Длина")) path.remove(0);
            }
            PEARLS.keySet().retainAll(alive);
        } else {
            PEARLS.clear();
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
                if (KILL.opts[5].yes() && !flies()) {
                    var sound = switch (KILL.opt(0)) {
                        case "Молния" -> SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER;
                        case "Фейерверк" -> SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST;
                        case "Осколки", "Заморозка" -> SoundEvents.BLOCK_GLASS_BREAK;
                        default -> SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP;
                    };
                    if (KILL.opts[KILL.opts.length - 1].get().equals("Клип")) clip(4);
                    else mc.player.playSound(sound, 1f, 1f);
                }
            }
        }
        float speed = Float.parseFloat(KILL.opt(2).replace("x", "")) * percent(VIS.opts[2]);
        EFFECTS.removeIf(fx -> !KILL.on || (System.currentTimeMillis() - fx.start) * speed > (flies() ? 3500 : num(KILL, "Длительность")));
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
        round(ctx, 0, 0, w, h, r, 0x45FFFFFF);
        round(ctx, 1, 1, w - 2, h - 2, Math.max(0, r - 1), 0xE8131219);
        round(ctx, 4, h / 2 - 1, 2, 2, 1, accent);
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
        if (SOUNDS.opt(0).startsWith("Клип")) {
            clip(SOUNDS.opt(0).equals("Клип 2") ? 2 : 1);
            return;
        }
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

        RINGS.removeIf(r -> !JUMP.on || now - r[3] > num(JUMP, "Длительность"));
        for (double[] r : RINGS) {
            float t = Math.min(1f, (now - (long) r[3]) / num(JUMP, "Длительность"));
            double max = switch (JUMP.opt(1)) { case "Большой" -> 2.2; case "Маленький" -> 0.9; default -> 1.5; };
            double radius = 0.2 + max * Math.sin(t * Math.PI / 2);
            int alpha = (int) (220 * (1 - t));
            int c = rgb(JUMP.opt(0));
            band(out, matrices, r[0], r[1], r[2], radius * 0.7, radius, c, 0, alpha);
            new Glow(out, matrices, context.camera(), percent(VIS.opts[0])).ring(new Vec3d(r[0], r[1] + 0.01, r[2]), radius, 0.14 * num(JUMP, "Толщина") / 100, c, alpha);
        }

        if (TRAILS.on) {
            double[] last = TRAIL.isEmpty() ? null : TRAIL.get(TRAIL.size() - 1);
            if (last == null || Math.hypot(me.x - last[0], me.z - last[2]) > 0.04) {
                TRAIL.add(new double[]{me.x, me.y, me.z, now});
            }
        }
        TRAIL.removeIf(q -> !TRAILS.on || now - q[3] > num(TRAILS, "Длина"));
        double base = TRAILS.opt(1).equals("Пояс") ? 0.7 : 0.05;
        for (int i = 1; i < TRAIL.size(); i++) {
            double[] a = TRAIL.get(i - 1), b = TRAIL.get(i);
            if (b[3] - a[3] > 150) continue;
            int alpha = (int) (2.55 * num(TRAILS, "Прозрачность") * (1 - (now - b[3]) / num(TRAILS, "Длина")));
            int c = (Math.max(0, alpha) << 24) | rgb(TRAILS.opt(0));
            quad(out, matrices, c, c,
                    new Vec3d(a[0], a[1] + base, a[2]), new Vec3d(b[0], b[1] + base, b[2]),
                    new Vec3d(b[0], b[1] + base + num(TRAILS, "Ширина") / 100, b[2]), new Vec3d(a[0], a[1] + base + num(TRAILS, "Ширина") / 100, a[2]));
        }

        if (HAT.on && !(HAT.opts[1].yes() && first)) {
            double top = me.y + p.getHeight() + 0.3, rim = top - 0.28 * num(HAT, "Высота") / 100, wide = 0.6 * num(HAT, "Ширина") / 100;
            int c = rgb(HAT.opt(0));
            Vec3d tip = new Vec3d(me.x, top, me.z);
            for (int i = 0; i < 48; i++) {
                Vec3d a = around(me.x, rim, me.z, wide, i, 48), b = around(me.x, rim, me.z, wide, i + 1, 48);
                quad(out, matrices, 0xC0000000 | c, 0x70000000 | c, tip, tip, b, a);
                line(out, matrices, a, b, 0xFF000000 | c);
            }
        }
        if (FEET.on) {
            Glow floor = new Glow(out, matrices, context.camera(), percent(VIS.opts[0]));
            double pulse = 0.55 + Math.sin(now / 350.0) * 0.04;
            floor.ring(me.add(0, 0.04, 0), pulse, 0.09, rgb(FEET.opt(0)), 230);
            floor.ring(me.add(0, 0.04, 0), pulse + 0.22, 0.03, rgb(FEET.opt(0)), 140);
        }
        if (HALO.on && !(HALO.opts[1].yes() && first)) {
            double y = me.y + p.getHeight() + num(HALO, "Высота") / 100 + Math.sin(now / 300.0) * 0.04;
            double k = num(HALO, "Размер") / 100;
            int c = rgb(HALO.opt(0));
            band(out, matrices, me.x, y, me.z, 0.24 * k, 0.34 * k, c, 255, 255);
            band(out, matrices, me.x, y, me.z, 0.34 * k, 0.48 * k, c, 140, 0);
        }
        renderGlow(context, out, matrices, delta, now);
        if (PEARL.on) arrows(mc, out, matrices, delta);
        moreRender(context, out, matrices, delta, now);
        if (CINEMATIC.on) cinematic(context, out, matrices, delta, now);
        cosmetics(out, matrices, delta, now);
        if (BLOCK.on && mc.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            Box box = new Box(hit.getBlockPos()).expand(0.003);
            int c = rgb(BLOCK.opt(0));
            fillBox(out, matrices, box, ((int) (num(BLOCK, "Заливка") * 2.55f) << 24) | c);
            edges(out, matrices, box, 0xFF000000 | c, 1);
        }
        if (BOXES.on) {
            int c = rgb(BOXES.opt(0));
            for (var e : mc.world.getEntities()) {
                if (e == p || !(e instanceof LivingEntity) || e.isInvisible() || e.squaredDistanceTo(p) > num(BOXES, "Дальность") * num(BOXES, "Дальность")) continue;
                boolean player = e instanceof PlayerEntity;
                if ((BOXES.opt(2).equals("Игроки") && !player) || (BOXES.opt(2).equals("Мобы") && player)) continue;
                Box box = e.getBoundingBox().offset(e.getLerpedPos(delta).subtract(e.getPos()));
                if (isFriend(e)) c = 0x45E67A;
                else c = rgb(BOXES.opt(0));
                if (BOXES.opt(1).equals("С заливкой")) fillBox(out, matrices, box, ((int) (num(BOXES, "Заливка") * 2.55f) << 24) | c);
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

    private static void cinematic(WorldRenderContext context, VertexConsumerProvider out, MatrixStack matrices,
                                  float delta, long now) {
        for (Vec3d d : Extras.DRIFTS) {
            Vec3d tip = d.add(0, 0.14, 0);
            for (int i = 0; i < 8; i++) {
                Vec3d a = around(d.x, d.y + 0.005, d.z, 0.38, i, 8), b = around(d.x, d.y + 0.005, d.z, 0.38, i + 1, 8);
                quad(out, matrices, 0xFFD4DCE8, 0xFFFFFFFF, a, b, tip, tip);
            }
        }
        if (!flag(CINEMATIC, "Метель")) return;
        Glow glow = new Glow(out, matrices, context.camera(), 1f);
        Vec3d me = MinecraftClient.getInstance().player.getLerpedPos(delta);
        double speed = num(CINEMATIC, "Скорость метели") / 100;
        for (int i = 0; i < num(CINEMATIC, "Снежинки метели"); i++) {
            double x = wrap(i * 5.17 + now * speed / 400.0 + Math.sin(now / 900.0 + i), me.x);
            double z = wrap(i * 11.93 + now * speed / 900.0, me.z);
            double fall = (i * 0.618 + now * speed / 4000.0) % 1;
            Vec3d p = new Vec3d(x, me.y + 9 - fall * 11, z);
            Vec3d right = glow.right.multiply(0.035), up = glow.up.multiply(0.035);
            glow.quad(p.subtract(right), p.add(up), p.add(right), p.subtract(up), 0xFFFFFF, 210, 210);
        }
    }

    private static void renderGlow(WorldRenderContext context, VertexConsumerProvider out, MatrixStack matrices,
                                   float delta, long now) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Glow glow = new Glow(out, matrices, context.camera(), percent(VIS.opts[0]));
        double size = percent(VIS.opts[1]);
        float speed = percent(VIS.opts[2]);

        HITS.removeIf(h -> !HIT.on || (now - h[3]) * speed > 900);
        double spread = num(HIT, "Разлёт") / 100, dot = size * num(HIT, "Размер частиц") / 100;
        for (double[] h : HITS) {
            double t = (now - h[3]) * speed / 900, alpha = 255 * (1 - t);
            var random = new java.util.Random((long) h[4]);
            int c = rgb(HIT.opt(2));
            Vec3d at = new Vec3d(h[0], h[1], h[2]);
            glow.bubble(at, (0.15 + t * 0.9) * size, c, alpha);
            for (int i = 0; i < Integer.parseInt(HIT.opt(1)); i++) {
                Vec3d dir = new Vec3d(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
                Vec3d pos = at.add(dir.multiply((1 - (1 - t) * (1 - t)) * (0.5 + random.nextDouble()) * spread)).add(0, -t * t * 0.5, 0);
                switch (HIT.opt(0)) {
                    case "Звёзды" -> glow.star(pos, 0.16 * dot, t * 5, c, alpha);
                    case "Кубики" -> glow.cube(pos, 0.06 * dot, t * 7 + i, c, alpha);
                    case "Слэш" -> {
                        if (i < 3) glow.slash(at, (0.55 + i * 0.18 + t * 0.4) * dot, h[4] % 6.28 + i * 2.2 + t * 4, i - 1, alpha, c);
                        else glow.star(pos, 0.14 * dot, t * 4 + i, i % 2 == 0 ? 0xFFD84A : 0x7CF06A, alpha);
                    }
                    case "Шары" -> glow.orb(pos, 0.16 * dot, c, alpha);
                    default -> {
                        glow.bubble(pos, 0.1 * dot, c, alpha);
                        glow.orb(pos, 0.07 * dot, c, alpha * 0.5);
                    }
                }
            }
        }

        if (ITEMGLOW.on) {
            double k = num(ITEMGLOW, "Размер") / 100;
            for (var e : mc.world.getEntities()) {
                if (!(e instanceof ItemEntity) || e.squaredDistanceTo(mc.player) > 1024) continue;
                Vec3d pos = e.getLerpedPos(delta).add(0, 0.3, 0);
                glow.orb(pos, 0.35 * k, rgb(ITEMGLOW.opt(0)), 110);
                glow.star(pos.add(0, 0.3, 0), 0.14 * k, now / 500.0 + e.getId(), rgb(ITEMGLOW.opt(0)), 220);
            }
        }

        for (Fx fx : EFFECTS) {
            if (flies()) {
                shahed(mc, glow, out, matrices, fx, (now - fx.start) * speed / 3500.0);
                continue;
            }
            double speedKill = Float.parseFloat(KILL.opt(2).replace("x", "")) * speed;
            double t = Math.min(1, (now - fx.start) * speedKill / num(KILL, "Длительность"));
            Vec3d where = new Vec3d(fx.x, fx.y, fx.z);
            if (KILL.opt(0).equals("Сакура")) glow.sakura(where, t, fx.start);
            else if (KILL.opt(0).equals("Спектр")) glow.spectre(where, fx.height, t, rgb(KILL.opt(1)));
            else glow.kill(KILL.opt(0), where, fx.height, t, rgb(KILL.opt(1)), fx.start);
        }

        if (AMBIENT.on) {
            Vec3d center = mc.player.getLerpedPos(delta);
            int c = rgb(AMBIENT.opt(2));
            for (int i = 0; i < Integer.parseInt(AMBIENT.opt(1)); i++) {
                // точки закреплены в мире и повторяются каждые 24 блока
                double x = wrap(i * 7.31 + Math.sin(now / 3000.0 + i), center.x);
                double z = wrap(i * 13.77 + Math.cos(now / 3500.0 + i), center.z);
                double rise = (i * 0.37 + now * speed / 9000.0) % 1;
                Vec3d pos = new Vec3d(x, center.y - 2 + rise * num(AMBIENT, "Высота"), z);
                double alpha = 200 * Math.sin(rise * Math.PI);
                switch (AMBIENT.opt(0)) {
                    case "Звёзды" -> glow.star(pos, 0.12 * size * num(AMBIENT, "Размер") / 100, now / 900.0 + i, c, alpha);
                    case "Кубики" -> glow.cube(pos, 0.05 * size * num(AMBIENT, "Размер") / 100, now / 700.0 + i, c, alpha);
                    case "Дождь" -> {
                        double fast = (i * 0.37 + now * speed / 1100.0) % 1;
                        Vec3d drop = new Vec3d(x, center.y + num(AMBIENT, "Высота") - 1 - fast * (num(AMBIENT, "Высота") + 1), z);
                        glow.beam(drop, drop.add(0, 0.55 * num(AMBIENT, "Размер") / 100, 0), 0.012, c, 130);
                    }
                    case "Листья" -> {
                        // листья и звёзды падают вниз
                        Vec3d leaf = new Vec3d(x + Math.sin(rise * 9 + i) * 0.4, center.y + num(AMBIENT, "Высота") - 2 - rise * num(AMBIENT, "Высота"), z);
                        if (i % 5 == 0) glow.star(leaf, 0.16 * size, now / 600.0 + i, 0xFFD84A, alpha);
                        else glow.cube(leaf, 0.045 * size, now / 400.0 + i, i % 2 == 0 ? 0xFF8A1E : 0xE8501E, alpha);
                    }
                    default -> glow.orb(pos, 0.14 * size * num(AMBIENT, "Размер") / 100, c, alpha);
                }
            }
        }

        for (List<Vec3d> path : PEARLS.values()) {
            int c = rgb(PEARLFX.opt(0));
            double ps = num(PEARLFX, "Размер") / 100 * size;
            String style = PEARLFX.opts[1].get();
            for (int i = 1; i < path.size(); i++) {
                double k = i / (double) path.size();
                Vec3d a = path.get(i - 1), b = path.get(i);
                glow.beam(a, b, 0.14 * ps * k, c, 220 * k);
                double turn = i * 0.8 + now / 150.0;
                if (style.equals("Спираль")) {
                    for (int side = 0; side < 2; side++) {
                        double t = turn + side * Math.PI;
                        glow.orb(b.add(Math.cos(t) * 0.35 * ps, Math.sin(t) * 0.35 * ps, Math.sin(t) * 0.2), 0.1 * ps * k, c, 230 * k);
                    }
                } else if (style.equals("Звёзды") && i % 2 == 0) {
                    glow.star(b.add(Math.sin(turn) * 0.25, Math.cos(turn * 1.3) * 0.25, Math.cos(turn) * 0.25), 0.22 * ps * k, turn, c, 230 * k);
                }
            }
            if (!path.isEmpty()) {
                Vec3d head = path.get(path.size() - 1);
                glow.orb(head, 0.55 * ps, c, 230);
                glow.star(head, 0.6 * ps, now / 200.0, c, 200);
            }
        }

        if (RING.on && target != null && !target.isRemoved() && now - targetTime < 2000) {
            Vec3d at = target.getLerpedPos(delta);
            double height = target.getHeight();
            int c = rgb(RING.opt(0));
            double turn = now * speed / 350.0 * num(RING, "Скорость") / 100;
            double esp = num(RING, "Размер") / 100 * size, radius = num(RING, "Радиус") / 100;
            int count = (int) num(RING, "Количество");
            switch (RING.opt(1)) {
                case "Спираль" -> {
                    for (int k = 0; k < 3; k++) {
                        for (int i = 0; i < 16; i++) {
                            double a = turn + k * 2.09 - i * 0.14;
                            double y = height / 2 + Math.sin(turn * 0.6 + k * 2.09 - i * 0.1) * height / 2;
                            glow.orb(at.add(Math.cos(a) * radius, y, Math.sin(a) * radius), 0.17 * esp * (1 - i / 18.0), c, 230 * (1 - i / 16.0));
                        }
                    }
                }
                case "Корона" -> {
                    glow.ring(at.add(0, height + 0.35, 0), radius * 0.6, 0.05, c, 200);
                    for (int i = 0; i < count; i++) {
                        double a = turn * 0.6 + i * Math.PI * 2 / count;
                        Vec3d pos = at.add(Math.cos(a) * radius * 0.6, height + 0.5, Math.sin(a) * radius * 0.6);
                        glow.crystal(pos, 0.09 * esp, turn * 3 + i, c, 240);
                    }
                }
                case "Звёзды" -> {
                    for (int i = 0; i < count * 2; i++) {
                        double a = turn * 0.5 + i * Math.PI / count;
                        double y = height * ((i * 0.31 + turn * 0.08) % 1);
                        glow.star(at.add(Math.cos(a) * radius, y, Math.sin(a) * radius), 0.22 * esp, turn * 2 + i, c, 230);
                    }
                }
                case "Лезвия" -> {
                    Vec3d mid = at.add(0, height / 2, 0);
                    for (int k = 0; k < 2; k++) {
                        Vec3d prev = null;
                        for (int i = 0; i <= 24; i++) {
                            double p = i / 24.0, a = turn * 1.4 + k * Math.PI + p * 2.6;
                            Vec3d point = mid.add(Math.cos(a) * radius, Math.sin(a + turn * 0.3) * 0.45 * (k == 0 ? 1 : -1), Math.sin(a) * radius);
                            if (prev != null) {
                                double w = Math.sin(p * Math.PI) * 0.22 * esp;
                                glow.quad(prev, point, point.add(0, w, 0), prev.add(0, w, 0), c, 240 * p, 90 * p);
                                glow.quad(prev, point, point.add(0, -w * 0.3, 0), prev.add(0, -w * 0.3, 0), 0xFFFFFF, 220 * p, 0);
                            }
                            prev = point;
                        }
                    }
                }
                case "Молнии" -> {
                    // электрические дуги вокруг цели с яркими точками на концах
                    var random = new java.util.Random(now / 90);
                    for (int k = 0; k < 3; k++) {
                        Vec3d prev = null;
                        for (int i = 0; i <= 10; i++) {
                            double a = turn * 1.2 + k * 2.09 + i * 0.22;
                            double y = height * (0.3 + 0.2 * k) + Math.sin(turn + k) * 0.25 + (random.nextDouble() - 0.5) * 0.16;
                            Vec3d point = at.add(Math.cos(a) * radius, y, Math.sin(a) * radius);
                            if (prev != null) glow.beam(prev, point, 0.04 * esp, c, 240);
                            if (i == 0 || i == 10) glow.orb(point, 0.14 * esp, c, 255);
                            prev = point;
                        }
                    }
                }
                case "Кристаллы" -> {
                    for (int i = 0; i < count; i++) {
                        double a = turn * 0.7 + i * Math.PI * 2 / count;
                        double y = height * (i % 3 + 1) / 4 + Math.sin(turn + i) * 0.15;
                        Vec3d pos = at.add(Math.cos(a) * radius, y, Math.sin(a) * radius);
                        glow.crystal(pos, 0.14 * esp, turn * 3 + i, c, 240);
                        glow.orb(pos, 0.35 * esp, c, 80);
                    }
                }
                default -> {
                    double y = (Math.sin(turn) + 1) / 2 * height;
                    glow.ring(at.add(0, y, 0), radius, 0.08 * esp, c, 255);
                    for (int i = 0; i < 48; i++) {
                        double a = i * Math.PI / 24, b = (i + 1) * Math.PI / 24, tail = -Math.cos(turn) * 0.45;
                        Vec3d p1 = at.add(Math.cos(a) * radius, y, Math.sin(a) * radius), p2 = at.add(Math.cos(b) * radius, y, Math.sin(b) * radius);
                        glow.quad(p1, p2, p2.add(0, tail, 0), p1.add(0, tail, 0), c, 170, 0);
                    }
                }
            }
        }
    }

    private static void shahed(MinecraftClient mc, Glow glow, VertexConsumerProvider out, MatrixStack matrices, Fx fx, double t) {
        Vec3d hit = new Vec3d(fx.x, fx.y + 0.4, fx.z);
        Cosmetics model = new Cosmetics(out, matrices);
        double impact = 0.55;
        if (t < impact) {
            double k = t / impact;
            Vec3d start = hit.add(-14, 13, -9);
            Vec3d pos = start.lerp(hit, k * (0.5 + 0.5 * k));
            Vec3d dir = hit.subtract(start);
            matrices.push();
            matrices.translate(pos.x, pos.y, pos.z);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotation((float) Math.atan2(dir.x, dir.z)));
            matrices.multiply(RotationAxis.POSITIVE_X.rotation((float) Math.atan2(-dir.y, Math.hypot(dir.x, dir.z))));
            model.at(Vec3d.ZERO, 0);
            if (KILL.opt(0).equals("Бочколёт")) model.barrel(System.currentTimeMillis());
            else model.drone();
            matrices.pop();
            glow.orb(pos.subtract(dir.normalize().multiply(0.9)), 0.3, 0xFFA030, 180);
            return;
        }
        double k = Math.min(1, (t - impact) / (1 - impact));
        if (!fx.boomed) {
            fx.boomed = true;
            if (KILL.opts[5].yes()) {
                mc.player.playSound(SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1f, 0.5f);
                mc.player.playSound(SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, 1f, 0.6f);
            }
        }
        java.util.Random r = new java.util.Random(fx.start);
        double grow = 1 - Math.pow(1 - k, 3), heat = 255 * Math.max(0, 1 - k * 1.8);
        glow.orb(hit.add(0, grow, 0), 0.5 + grow * 3, 0xFF7A18, heat);
        glow.orb(hit.add(0, grow * 0.7, 0), 0.3 + grow * 1.6, 0xFFE28A, heat);
        glow.ring(hit.subtract(0, 0.35, 0), grow * 5, 0.4, 0xFFB060, heat);
        for (int i = 0; i < 45; i++) {
            Vec3d dir = new Vec3d(r.nextGaussian(), Math.abs(r.nextGaussian()), r.nextGaussian()).normalize();
            Vec3d pos = hit.add(dir.multiply(grow * (1.5 + r.nextDouble() * 3))).add(0, -k * k * 3, 0);
            if (i % 2 == 0) glow.orb(pos, 0.12 * (1 - k), 0xFF8C20, 255 * (1 - k));
            else {
                model.at(pos, (float) (k * 700 + i * 40));
                model.chunk(0.07, 0x2A2420);
            }
        }
        for (int i = 0; i < 28; i++) {
            Vec3d pos = hit.add(r.nextGaussian() * 0.8 * grow, r.nextDouble() * 3.5 * grow + k, r.nextGaussian() * 0.8 * grow);
            model.smoke(pos, glow.right, glow.up, 0.3 + r.nextDouble() * 0.6 * grow, (int) (170 * (1 - k)));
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

    private static boolean icon(String part) {
        return part.endsWith("FPS") || part.endsWith(" ms") || part.endsWith("TPS");
    }

    static void round(DrawContext ctx, int x, int y, int w, int h, int r, int color) {
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y, 0);
        ctx.getMatrices().scale(0.25f, 0.25f, 1);
        w *= 4;
        h *= 4;
        r = Math.min(r * 4, Math.min(w, h) / 2);
        ctx.fill(0, r, w, h - r, color);
        for (int i = 0; i < r; i++) {
            double d = r - i - 0.5;
            int in = r - (int) Math.round(Math.sqrt((double) r * r - d * d));
            ctx.fill(in, i, w - in, i + 1, color);
            ctx.fill(in, h - i - 1, w - in, h - i, color);
        }
        ctx.getMatrices().pop();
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
        if (m == MARK && flag(m, "По центру")) hud.x = (ctx.getScaledWindowWidth() - hud.w) / 2;
        if (m == TARGET) {
            long frame = System.currentTimeMillis();
            if (frame - lastTargetDraw > 200) {
                targetPop = 0;
                shownTarget = t.getHealth();
            }
            lastTargetDraw = frame;
            targetPop += (1 - targetPop) * ease(14);
            shownTarget += (t.getHealth() - shownTarget) * ease(9);
        }
        ctx.getMatrices().push();
        ctx.getMatrices().translate(hud.x, hud.y, 0);
        if (m == TARGET) {
            ctx.getMatrices().translate(0, (1 - targetPop) * 14, 0);
        }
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
            if (flag(m, "Координаты и BPS")) {
                double bps = Math.hypot(mc.player.getX() - mc.player.prevX, mc.player.getZ() - mc.player.prevZ) * 20;
                parts.add(mc.player.getBlockX() + " " + mc.player.getBlockY() + " " + mc.player.getBlockZ());
                parts.add(String.format("%.1f BPS", bps));
            }
            if (num(m, "Прозрачность") >= 0 && flag(m, "Время")) {
                var time = java.time.LocalTime.now();
                parts.add(String.format("%02d:%02d", time.getHour(), time.getMinute()));
            }
            int total = 16;
            for (String part : parts) total += tw(part) + 16 + (icon(part) ? 11 : 0);
            islandWidth += (total - islandWidth) * 0.2f;
            w = Math.round(islandWidth);
            h = 24;
            int r = (int) num(m, "Скругление"), alpha = (int) (num(m, "Прозрачность") * 2.55f);
            round(ctx, -2, -1, w + 4, h + 4, r + 2, 0x30000000);
            round(ctx, 0, 0, w, h, r, (alpha << 24) | 0x0B0A11);
            round(ctx, 4, 4, 16, 16, Math.min(r, 8), 0xFF000000 | accent);
            txt(ctx, "N", 12 - tw("N") / 2, 7, 0xFFFFFFFF);
            int cx = 28;
            for (int i = 0; i < parts.size(); i++) {
                if (i > 0) {
                    round(ctx, cx - 9, 11, 3, 3, 1, 0x90000000 | (accent & 0xFFFFFF));
                }
                if (icon(parts.get(i))) {
                    int color = 0xFF000000 | (accent & 0xFFFFFF);
                    if (parts.get(i).endsWith("FPS")) {
                        for (int b = 0; b < 3; b++) ctx.fill(cx + b * 3, 14 - b * 3, cx + b * 3 + 2, 16, color);
                    } else if (parts.get(i).endsWith(" ms")) {
                        for (int b = 0; b < 4; b++) ctx.fill(cx + b * 2, 14 - b * 2, cx + b * 2 + 1, 16, color);
                    } else {
                        round(ctx, cx, 8, 8, 8, 4, color);
                        ctx.fill(cx + 3, 10, cx + 4, 13, 0xFF15131C);
                        ctx.fill(cx + 3, 12, cx + 6, 13, 0xFF15131C);
                    }
                    cx += 11;
                }
                txt(ctx, parts.get(i), cx, 7, i == 0 ? 0xFFFFFFFF : 0xFFD6D2EA);
                cx += tw(parts.get(i)) + 14;
            }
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
        } else if (m == KEYS) {
            var o = mc.options;
            KeyBinding[] keys = {o.forwardKey, o.leftKey, o.backKey, o.rightKey, o.attackKey, o.useKey, o.jumpKey};
            String[] names = {"W", "A", "S", "D", "ЛКМ", "ПКМ", "—"};
            int[][] box = {{22, 0, 20, 20}, {0, 22, 20, 20}, {22, 22, 20, 20}, {44, 22, 20, 20},
                    {0, 44, 31, 18}, {33, 44, 31, 18}, {0, 64, 64, 14}};
            w = 64;
            h = 78;
            for (int i = 0; i < 7; i++) {
                int[] b = box[i];
                round(ctx, b[0], b[1], b[2], b[3], 5, keys[i].isPressed() ? (accent & 0xFFFFFF) | 0xE0000000 : 0xC00F0E17);
                txt(ctx, names[i], b[0] + (b[2] - tw(names[i])) / 2, b[1] + (b[3] - 8) / 2, 0xFFFFFFFF);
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
        } else if (m == SATUR) {
            var hunger = mc.player.getHungerManager();
            String text = String.format("Еда %d  •  насыщение %.1f", hunger.getFoodLevel(), hunger.getSaturationLevel());
            w = tw(text) + 18;
            h = 18;
            panel(ctx, w, h, 8, accent);
            txt(ctx, text, 11, 4, 0xFFFFFFFF);
        } else {
            boolean circle = m.opt(2).equals("Круглый");
            w = circle ? 90 : 130;
            h = circle ? 90 : 42;
            int radius = circle ? 45 : m.opt(2).equals("Квадратный") ? 0 : 10;
            panel(ctx, w, h, radius, accent);
            String name = font.trimToWidth(t.getName().getString(), circle ? 70 : 118);
            String hp = String.format("%.1f HP", t.getHealth());
            float part = Math.max(0, Math.min(1, shownTarget / t.getMaxHealth()));
            // у игроков слева голова скина
            boolean head = !circle && t instanceof AbstractClientPlayerEntity;
            if (head) PlayerSkinDrawer.draw(ctx, ((AbstractClientPlayerEntity) t).getSkinTextures(), 7, 6, 22);
            int left = circle ? (w - tw(name)) / 2 : head ? 35 : 9;
            txt(ctx, name, left, circle ? 24 : 6, 0xFFFFFFFF);
            txt(ctx, hp, circle ? (w - tw(hp)) / 2 : left, circle ? 38 : 18, accent);
            int barX = circle ? 15 : 6, barY = circle ? 54 : 31, barW = w - barX * 2;
            round(ctx, barX, barY, barW, 5, 2, 0xFF2C2940);
            round(ctx, barX, barY, (int) (barW * part), 5, 2, accent);
        }
        ctx.getMatrices().pop();
        hud.w = (int) (w * scale);
        hud.h = (int) (h * scale);
        if (editing) ctx.drawBorder(hud.x - 1, hud.y - 1, hud.w + 2, hud.h + 2, 0x80FFFFFF);
    }

    static boolean flag(Module m, String name) {
        for (Opt o : m.opts) if (o.name.equals(name)) return o.yes();
        return false;
    }

    static void slide(double mx) {
        double t = Math.max(0, Math.min(1, (mx - heldX - 6) / (heldW - 12)));
        held.i = (int) Math.round(t * (held.values.length - 1));
    }

    static void drawOpt(DrawContext ctx, Opt o, int x, int y, int w) {
        round(ctx, x, y, w, 15, 5, 0xFF1B1928);
        int accent = 0xFF000000 | rgb(THEME.opt(0));
        if (o.slider) {
            int fill = (int) ((w - 4) * (o.i / (double) Math.max(1, o.values.length - 1)));
            round(ctx, x + 2, y + 2, Math.max(8, fill), 11, 4, (accent & 0xFFFFFF) | 0x70000000);
            round(ctx, x + 2 + Math.max(0, Math.min(w - 8, fill - 2)), y + 2, 4, 11, 2, 0xFFFFFFFF);
        }
        txt(ctx, o.name, x + 8, y + 3, 0xFFE2DEF5);
        String v = o.slider ? o.get() : "‹ " + o.get() + " ›";
        txt(ctx, v, x + w - 8 - tw(v), y + 3, 0xFFD2B8FF);
    }

    static void toggle(Module m) {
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
                m.key = Integer.parseInt(p.getProperty(m.id + ".key", "0"));
                for (int i = 0; i < m.opts.length; i++) {
                    int saved = Integer.parseInt(p.getProperty(m.id + "#" + i, String.valueOf(m.opts[i].i)));
                    m.opts[i].i = m.opts[i].bind ? saved : Math.floorMod(saved, m.opts[i].values.length);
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

    static void save() {
        optimize();
        Properties p = new Properties();
        for (Module m : ALL) {
            p.setProperty(m.id, String.valueOf(m.on));
            p.setProperty(m.id + ".key", String.valueOf(m.key));
            for (int i = 0; i < m.opts.length; i++) p.setProperty(m.id + "#" + i, String.valueOf(m.opts[i].i));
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
        copy(CONFIG, configPath(activeConfig));
    }
}
