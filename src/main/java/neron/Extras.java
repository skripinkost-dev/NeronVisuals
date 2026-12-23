package neron;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** FakePlayer и сугробы. */
class Extras {
    static OtherClientPlayerEntity fake;
    static final List<Vec3d> DRIFTS = new ArrayList<>();
    private static int ticks;

    static void tickFake(MinecraftClient mc, boolean on) {
        if (fake != null && (!on || fake.getWorld() != mc.world)) {
            if (fake.getWorld() == mc.world) mc.world.removeEntity(fake.getId(), Entity.RemovalReason.DISCARDED);
            fake = null;
        }
        if (!on) return;
        if (fake == null) {
            fake = new OtherClientPlayerEntity(mc.world, new GameProfile(UUID.randomUUID(), "FakePlayer"));
            fake.setId(-133742);
            Vec3d ahead = mc.player.getPos().add(mc.player.getRotationVec(1f).multiply(2, 0, 2));
            fake.refreshPositionAndAngles(ahead.x, mc.player.getY(), ahead.z, mc.player.getYaw() + 180, 0);
            fake.setHeadYaw(mc.player.getYaw() + 180);
            fake.setBodyYaw(mc.player.getYaw() + 180);
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                fake.equipStack(slot, mc.player.getEquippedStack(slot).copy());
            }
            mc.world.addEntity(fake);
        }
        if (mc.currentScreen != null) return;
        long window = mc.getWindow().getHandle();
        double dx = 0, dz = 0;
        if (InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_UP)) dz -= 0.15;
        if (InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_DOWN)) dz += 0.15;
        if (InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_LEFT)) dx -= 0.15;
        if (InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_RIGHT)) dx += 0.15;
        if (dx != 0 || dz != 0) {
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            fake.setPosition(fake.getX() + dx, fake.getY(), fake.getZ() + dz);
            fake.setYaw(yaw);
            fake.setHeadYaw(yaw);
            fake.setBodyYaw(yaw);
        }
    }

    /** раз в секунду ищет верх блоков вокруг игрока */
    static void tickDrifts(MinecraftClient mc, boolean on, int radius, int density) {
        if (!on) {
            DRIFTS.clear();
            return;
        }
        if (ticks++ % 20 != 0) return;
        DRIFTS.clear();
        BlockPos me = mc.player.getBlockPos();
        for (int x = me.getX() - radius; x <= me.getX() + radius; x++) {
            for (int z = me.getZ() - radius; z <= me.getZ() + radius; z++) {
                int hash = Math.floorMod(x * 73428767 ^ z * 912931, 1000);
                if (hash >= density * 3) continue;
                int y = mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z);
                if (Math.abs(y - me.getY()) > 12) continue;
                DRIFTS.add(new Vec3d(x + 0.2 + (hash % 7) * 0.1, y, z + 0.2 + (hash % 5) * 0.12));
            }
        }
    }
}
