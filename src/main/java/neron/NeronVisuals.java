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
    static final String[] CATS = {"Visuals", "HUD", "Player", "Helpers"};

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
            new Opt("Тип", "Сердечки", "Искры", "Снежинки", "Крит", "Цветная пыль", "Пузыри"),
            new Opt("Количество", "10", "20", "40", "5"), color());
    static final Module SOUND = new Module("sound", "Hit Sound", "Visuals",
            new Opt("Тон", "1.0", "1.5", "2.0", "0.5"), new Opt("Громкость", "50%", "100%", "25%"));
    static final Module JUMP = new Module("jump", "Jump Circles", "Visuals", color(),
            new Opt("Радиус", "Средний", "Большой", "Маленький"));
    static final Module TRAILS = new Module("trails", "Trails", "Visuals", color(),
            new Opt("Высота", "Ноги", "Пояс"));
    static final Module HAT = new Module("hat", "China Hat", "Visuals", color(), yes("Только от 3 лица"));
    static final Module AMBIENT = new Module("ambient", "Ambient Particles", "Visuals",
            new Opt("Тип", "Искры", "Снежинки", "Цветная пыль"), new Opt("Количество", "2", "5", "10", "1"), color());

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
        float age;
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
            new Opt("Стиль", "Кольцо", "Спираль", "Корона"));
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
        SOUNDS.on = true;
        load();
        WorldRenderEvents.AFTER_ENTITIES.register(NeronVisuals::renderWorld);
        KeyBinding menu = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "NeronVisuals меню", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "NeronVisuals"));

        KeyBinding gpsKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "GPS: поставить точку", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, "NeronVisuals"));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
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
                ParticleEffect fx = particle(HIT.opt(0), HIT.opt(2));
                for (int i = 0; i < Integer.parseInt(HIT.opt(1)); i++) {
                    spawn(mc, fx,
                            entity.getX() + world.random.nextDouble() - 0.5,
                            entity.getY() + world.random.nextDouble() * entity.getHeight(),
                            entity.getZ() + world.random.nextDouble() - 0.5, 0, 0.05, 0);
                }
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
            if (!(screen instanceof ChatScreen)) return;
            drag = null;
            ScreenMouseEvents.allowMouseClick(screen).register((s, mx, my, button) -> {
                Hud hud = at(mx, my);
                if (hud == null) return true;
                if (button == 1) {
                    hud.m.open = true;
                    client.setScreen(new Gui("HUD"));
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
        if (AMBIENT.on) {
            var fx = particle(AMBIENT.opt(0), AMBIENT.opt(2));
            for (int i = 0; i < Integer.parseInt(AMBIENT.opt(1)); i++) {
                spawn(mc, fx, p.getX() + r.nextDouble() * 16 - 8, p.getY() + r.nextDouble() * 5,
                        p.getZ() + r.nextDouble() * 16 - 8, 0, 0.01, 0);
            }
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
        float speed = Float.parseFloat(KILL.opt(2).replace("x", ""));
        var effects = EFFECTS.iterator();
        while (effects.hasNext()) {
            Fx fx = effects.next();
            fx.age += speed;
            if (fx.age > 30 || !KILL.on) effects.remove();
            else animate(mc, fx);
        }
    }

    private static void animate(MinecraftClient mc, Fx f) {
        var r = mc.world.random;
        var dust = new DustParticleEffect(rgb(KILL.opt(1)), 1.2f);
        double t = f.age / 30.0;
        switch (KILL.opt(0)) {
            case "Души" -> {
                for (int i = 0; i < 3; i++) {
                    double a = f.age * 0.4 + i * 2.1;
                    spawn(mc, ParticleTypes.SOUL, f.x + Math.cos(a) * 0.6, f.y + t * 2.5, f.z + Math.sin(a) * 0.6, 0, 0.05, 0);
                }
            }
            case "Молния" -> {
                if (f.age > 8) return;
                for (double h = 0; h < 10; h += 0.25) {
                    spawn(mc, ParticleTypes.END_ROD, f.x + r.nextDouble() * 0.5 - 0.25, f.y + h,
                            f.z + r.nextDouble() * 0.5 - 0.25, 0, 0, 0);
                }
            }
            case "Осколки", "Фейерверк" -> {
                if (f.age > 4) return;
                ParticleEffect fx = KILL.opt(0).equals("Фейерверк") ? ParticleTypes.FIREWORK : ParticleTypes.END_ROD;
                for (int i = 0; i < 30; i++) {
                    spawn(mc, fx, f.x, f.y + f.height / 2, f.z,
                            r.nextGaussian() * 0.15, r.nextGaussian() * 0.15, r.nextGaussian() * 0.15);
                }
            }
            case "Воронка" -> {
                for (int i = 0; i < 6; i++) {
                    double a = f.age * 0.5 + i * Math.PI / 3, rad = 1.5 * (1 - t);
                    spawn(mc, dust, f.x + Math.cos(a) * rad, f.y + t * f.height, f.z + Math.sin(a) * rad, 0, 0, 0);
                }
            }
            case "Заморозка" -> {
                for (int i = 0; i < 8; i++) {
                    spawn(mc, ParticleTypes.SNOWFLAKE, f.x + r.nextDouble() * 0.8 - 0.4, f.y + r.nextDouble() * f.height,
                            f.z + r.nextDouble() * 0.8 - 0.4, 0, 0, 0);
                }
            }
            case "Бабочки" -> {
                for (int i = 0; i < 6; i++) {
                    double a = f.age * 0.25 + i * Math.PI / 3, rad = 0.5 + t;
                    double x = f.x + Math.cos(a) * rad, z = f.z + Math.sin(a) * rad;
                    double y = f.y + 0.5 + t * 2 + Math.sin(f.age * 0.6 + i) * 0.3;
                    double wing = 0.1 + 0.1 * Math.abs(Math.sin(f.age));
                    spawn(mc, dust, x - Math.sin(a) * wing, y, z + Math.cos(a) * wing, 0, 0, 0);
                    spawn(mc, dust, x + Math.sin(a) * wing, y, z - Math.cos(a) * wing, 0, 0, 0);
                }
            }
            case "Бездна" -> {
                for (int i = 0; i < 20; i++) {
                    spawn(mc, ParticleTypes.REVERSE_PORTAL, f.x, f.y + f.height / 2, f.z,
                            r.nextGaussian() * 0.08, r.nextGaussian() * 0.08, r.nextGaussian() * 0.08);
                }
            }
            case "Луч" -> {
                for (double h = 0; h < 6; h += 0.4) spawn(mc, dust, f.x, f.y + h, f.z, 0, 0, 0);
                for (int i = 0; i < 24; i++) {
                    double a = i * Math.PI / 12, rad = 0.3 + t * 2;
                    spawn(mc, dust, f.x + Math.cos(a) * rad, f.y + 0.05, f.z + Math.sin(a) * rad, 0, 0, 0);
                }
            }
            default -> {
                for (int i = 0; i < (int) (30 * (1 - t)) + 1; i++) {
                    spawn(mc, dust, f.x + r.nextGaussian() * (0.2 + t), f.y + r.nextDouble() * f.height * (1 - t),
                            f.z + r.nextGaussian() * (0.2 + t), 0, 0, 0);
                }
            }
        }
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
            band(out, matrices, r[0], r[1], r[2], radius, radius + 0.06, c, alpha, alpha);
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
        if (RING.on && target != null && !target.isRemoved() && now - targetTime < 2000) {
            Vec3d at = target.getLerpedPos(delta);
            int c = rgb(RING.opt(0));
            double wave = (Math.sin(now / 350.0) + 1) / 2 * target.getHeight();
            switch (RING.opt(1)) {
                case "Спираль" -> {
                    for (int i = 0; i < 60; i++) {
                        double a1 = i * 0.25 + now / 250.0, a2 = a1 + 0.25, h = target.getHeight() / 60;
                        line(out, matrices, at.add(Math.cos(a1) * 0.7, i * h, Math.sin(a1) * 0.7),
                                at.add(Math.cos(a2) * 0.7, (i + 1) * h, Math.sin(a2) * 0.7), 0xFF000000 | c);
                    }
                }
                case "Корона" -> {
                    double y = at.y + target.getHeight() + 0.25;
                    for (int i = 0; i < 8; i++) {
                        Vec3d a = around(at.x, y, at.z, 0.45, i, 8), b = around(at.x, y, at.z, 0.45, i + 1, 8);
                        Vec3d tip = around(at.x, y + 0.3, at.z, 0.45, i * 2 + 1, 16);
                        quad(out, matrices, 0xD0000000 | c, 0xD0000000 | c, a, b, tip, tip);
                    }
                }
                default -> {
                    double tail = Math.cos(now / 350.0) * -0.35;
                    for (int i = 0; i < 48; i++) {
                        Vec3d a = around(at.x, at.y + wave, at.z, 0.75, i, 48), b = around(at.x, at.y + wave, at.z, 0.75, i + 1, 48);
                        quad(out, matrices, 0xB0000000 | c, c, a, b, b.add(0, tail, 0), a.add(0, tail, 0));
                        line(out, matrices, a, b, 0xFF000000 | c);
                    }
                }
            }
        }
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
            round(ctx, x, y, 320, 200, 12, 0xF0141220);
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
                round(ctx, x + 92, row, 220, 20, 7, 0xFF221F33);
                txt(ctx, m.title, x + 100, row + 6, m.on ? 0xFFFFFFFF : 0xFF9A96AD);
                round(ctx, x + 282, row + 5, 22, 10, 5, m.on ? 0xFF9B5CFF : 0xFF454158);
                round(ctx, x + (m.on ? 295 : 283), row + 6, 8, 8, 4, 0xFFFFFFFF);
                row += 23;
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
                if (my >= row && my < row + 20) {
                    if (button == 1) m.open = !m.open;
                    else toggle(m);
                    return true;
                }
                row += 23;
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
                if (m.cat.equals(cat)) total += 23 + (m.open ? m.opts.length * 18 : 0);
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
