package neron;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import org.lwjgl.glfw.GLFW;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public class NeronVisuals implements ClientModInitializer {
    enum Module {
        FULLBRIGHT("Fullbright"), SPRINT("Sprint"), RESPAWN("Auto Respawn"),
        FPS("HUD: FPS"), COORDS("HUD: Координаты"), ARMOR("HUD: Броня"),
        HEARTS("Частицы: сердечки"), SPARKS("Частицы: искры"), SNOW("Частицы: снежинки"),
        TARGET("Target HUD"), JUMP("Jump Circles"), TRAILS("Trails"),
        HAT("China Hat"), AMBIENT("Ambient Particles"),
        WATERMARK("Watermark");

        final String title;
        boolean on;
        Module(String title) { this.title = title; }
    }

    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("neronvisuals.properties");

    @Override
    public void onInitializeClient() {
        load();
        KeyBinding menu = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "NeronVisuals меню", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "NeronVisuals"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menu.wasPressed()) client.setScreen(new Menu());
            if (client.player == null || client.world == null) return;
            effects(client);
            updateTps(client);
            if (Module.FULLBRIGHT.on) {
                client.player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 400, 0, false, false, false));
            }
            if (Module.SPRINT.on) client.options.sprintKey.setPressed(true);
            if (Module.RESPAWN.on && client.currentScreen instanceof DeathScreen) {
                client.player.requestRespawn();
                client.setScreen(null);
            }
        });

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClient) {
                SimpleParticleType[] types = {ParticleTypes.HEART, ParticleTypes.END_ROD, ParticleTypes.SNOWFLAKE};
                Module[] mods = {Module.HEARTS, Module.SPARKS, Module.SNOW};
                for (int t = 0; t < types.length; t++) {
                    if (!mods[t].on) continue;
                    for (int i = 0; i < 8; i++) {
                        world.addParticle(types[t],
                                entity.getX() + world.random.nextDouble() - 0.5,
                                entity.getY() + world.random.nextDouble() * entity.getHeight(),
                                entity.getZ() + world.random.nextDouble() - 0.5,
                                0, 0.05, 0);
                    }
                }
            }
            return ActionResult.PASS;
        });

        HudRenderCallback.EVENT.register((ctx, tick) -> drawHud(ctx));
    }

    private static boolean wasOnGround;
    private static long tpsStart, tpsWorldTime;
    private static Object tpsWorld;
    private static String tps = "...";

    // примерный TPS: сколько тиков прошло в мире за 10 секунд
    private static void updateTps(MinecraftClient mc) {
        long now = System.nanoTime();
        long time = mc.world.getTime();
        if (tpsWorld != mc.world || mc.isPaused()) {
            tps = "...";
        } else if (now - tpsStart < 10_000_000_000L) {
            return;
        } else {
            double value = (time - tpsWorldTime) / ((now - tpsStart) / 1e9);
            tps = String.format("~%.1f", Math.max(0, Math.min(20, value)));
        }
        tpsWorld = mc.world;
        tpsStart = now;
        tpsWorldTime = time;
    }

    private static void effects(MinecraftClient mc) {
        if (mc.isPaused()) return;
        var p = mc.player;
        var w = mc.world;
        if (Module.JUMP.on && wasOnGround && !p.isOnGround() && p.getVelocity().y > 0) {
            for (int i = 0; i < 32; i++) {
                double a = i * Math.PI / 16;
                w.addParticle(ParticleTypes.END_ROD, p.getX(), p.getY() + 0.05, p.getZ(),
                        Math.cos(a) * 0.12, 0, Math.sin(a) * 0.12);
            }
        }
        wasOnGround = p.isOnGround();
        if (Module.TRAILS.on && p.getVelocity().horizontalLengthSquared() > 0.005) {
            w.addParticle(ParticleTypes.END_ROD, p.getX(), p.getY() + 0.2, p.getZ(), 0, 0, 0);
        }
        if (Module.HAT.on && !mc.options.getPerspective().isFirstPerson() && p.age % 2 == 0) {
            var dust = new DustParticleEffect(0xFF3355, 0.5f);
            for (int ring = 1; ring <= 3; ring++) {
                for (int i = 0; i < ring * 6; i++) {
                    double a = i * Math.PI / (ring * 3);
                    w.addParticle(dust, p.getX() + Math.cos(a) * ring * 0.18,
                            p.getY() + p.getHeight() + 0.45 - ring * 0.08,
                            p.getZ() + Math.sin(a) * ring * 0.18, 0, 0, 0);
                }
            }
        }
        if (Module.AMBIENT.on) {
            w.addParticle(ParticleTypes.END_ROD,
                    p.getX() + w.random.nextDouble() * 20 - 10,
                    p.getY() + w.random.nextDouble() * 6,
                    p.getZ() + w.random.nextDouble() * 20 - 10, 0, 0.01, 0);
        }
    }

    private static void drawHud(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden) return;
        if (Module.TARGET.on && mc.targetedEntity instanceof LivingEntity target) {
            int x = ctx.getScaledWindowWidth() / 2 + 20;
            int ty = ctx.getScaledWindowHeight() / 2 + 10;
            ctx.fill(x, ty, x + 120, ty + 44, 0x90000000);
            ctx.drawTextWithShadow(mc.textRenderer, target.getName(), x + 4, ty + 4, 0xFFFFFFFF);
            String hp = String.format("HP: %.1f / %.1f", target.getHealth(), target.getMaxHealth());
            ctx.drawTextWithShadow(mc.textRenderer, hp, x + 4, ty + 15, 0xFFFF5555);
            EquipmentSlot[] gear = {EquipmentSlot.MAINHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                    EquipmentSlot.LEGS, EquipmentSlot.FEET};
            for (int i = 0; i < gear.length; i++) {
                ctx.drawItem(target.getEquippedStack(gear[i]), x + 4 + i * 18, ty + 26);
            }
        }
        int y = 5;
        if (Module.WATERMARK.on) {
            var net = mc.getNetworkHandler();
            var entry = net == null ? null : net.getPlayerListEntry(mc.player.getUuid());
            var server = mc.getCurrentServerEntry();
            String text = "NeronVisuals | FPS " + mc.getCurrentFps()
                    + " | Ping " + (entry == null ? 0 : entry.getLatency())
                    + " | TPS " + tps
                    + " | " + (server == null ? "Singleplayer" : server.address);
            ctx.fill(3, 3, 9 + mc.textRenderer.getWidth(text), 16, 0x90000000);
            ctx.drawTextWithShadow(mc.textRenderer, text, 6, 6, 0xFFFFFFFF);
            y = 20;
        }
        if (Module.FPS.on) {
            ctx.drawTextWithShadow(mc.textRenderer, "FPS: " + mc.getCurrentFps(), 5, y, 0xFFFFFFFF);
            y += 11;
        }
        if (Module.COORDS.on) {
            String s = "XYZ: " + mc.player.getBlockX() + " " + mc.player.getBlockY() + " " + mc.player.getBlockZ();
            ctx.drawTextWithShadow(mc.textRenderer, s, 5, y, 0xFFFFFFFF);
            y += 11;
        }
        if (Module.ARMOR.on) {
            EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            for (EquipmentSlot slot : slots) {
                ItemStack stack = mc.player.getEquippedStack(slot);
                if (stack.isEmpty()) continue;
                ctx.drawItem(stack, 5, y);
                ctx.drawStackOverlay(mc.textRenderer, stack, 5, y);
                y += 18;
            }
        }
    }

    private static void toggle(Module m) {
        m.on = !m.on;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!m.on && mc.player != null) {
            if (m == Module.FULLBRIGHT) mc.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
            if (m == Module.SPRINT) mc.options.sprintKey.setPressed(false);
        }
        save();
    }

    private static void load() {
        if (!Files.exists(CONFIG)) return;
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(CONFIG)) {
            p.load(in);
            for (Module m : Module.values()) m.on = Boolean.parseBoolean(p.getProperty(m.name()));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void save() {
        Properties p = new Properties();
        for (Module m : Module.values()) p.setProperty(m.name(), String.valueOf(m.on));
        try (OutputStream out = Files.newOutputStream(CONFIG)) {
            p.store(out, "NeronVisuals");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    static class Menu extends Screen {
        Menu() { super(Text.literal("NeronVisuals")); }

        @Override
        protected void init() {
            int i = 0;
            for (Module m : Module.values()) {
                int x = width / 2 - 155 + (i % 2) * 160;
                int y = 32 + (i / 2) * 22;
                addDrawableChild(ButtonWidget.builder(label(m), b -> {
                    toggle(m);
                    b.setMessage(label(m));
                }).dimensions(x, y, 150, 20).build());
                i++;
            }
        }

        private static Text label(Module m) {
            return Text.literal((m.on ? "§a" : "§7") + m.title);
        }

        @Override
        public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
            super.render(ctx, mouseX, mouseY, delta);
            ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, 16, 0xFFFFFFFF);
        }

        @Override
        public boolean shouldPause() { return false; }
    }
}
