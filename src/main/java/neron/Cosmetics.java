package neron;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;

/** Крылья, плащ и такса-питомец из цветных граней. */
class Cosmetics {
    private final VertexConsumerProvider out;
    private final MatrixStack m;
    private Vec3d origin, right, forward;

    Cosmetics(VertexConsumerProvider out, MatrixStack m) {
        this.out = out;
        this.m = m;
    }

    void at(Vec3d origin, float yaw) {
        double a = Math.toRadians(yaw);
        this.origin = origin;
        forward = new Vec3d(-Math.sin(a), 0, Math.cos(a));
        right = new Vec3d(-Math.cos(a), 0, -Math.sin(a));
    }

    private Vec3d v(double x, double y, double z) {
        return origin.add(right.multiply(x)).add(0, y, 0).add(forward.multiply(z));
    }

    private void quad(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int color) {
        VertexConsumer buf = out.getBuffer(RenderLayer.getDebugQuads());
        var matrix = m.peek().getPositionMatrix();
        for (Vec3d p : new Vec3d[]{a, b, c, d}) buf.vertex(matrix, (float) p.x, (float) p.y, (float) p.z).color(color);
    }

    private static int shade(int rgb, double k) {
        int r = (int) Math.min(255, ((rgb >> 16) & 255) * k);
        int g = (int) Math.min(255, ((rgb >> 8) & 255) * k);
        int b = (int) Math.min(255, (rgb & 255) * k);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private void box(double x1, double y1, double z1, double x2, double y2, double z2, int rgb) {
        quad(v(x1, y2, z1), v(x2, y2, z1), v(x2, y2, z2), v(x1, y2, z2), shade(rgb, 1.25));
        quad(v(x1, y1, z1), v(x2, y1, z1), v(x2, y1, z2), v(x1, y1, z2), shade(rgb, 0.55));
        quad(v(x1, y1, z2), v(x2, y1, z2), v(x2, y2, z2), v(x1, y2, z2), shade(rgb, 1.0));
        quad(v(x1, y1, z1), v(x2, y1, z1), v(x2, y2, z1), v(x1, y2, z1), shade(rgb, 0.9));
        quad(v(x1, y1, z1), v(x1, y1, z2), v(x1, y2, z2), v(x1, y2, z1), shade(rgb, 0.75));
        quad(v(x2, y1, z1), v(x2, y1, z2), v(x2, y2, z2), v(x2, y2, z1), shade(rgb, 0.75));
    }

    /** дрон-камикадзе: треугольное крыло, носом по +Z */
    void drone() {
        int body = 0x8A8F86, dark = 0x3E423C;
        box(-0.09, -0.09, -0.7, 0.09, 0.09, 0.8, body);
        box(-0.05, -0.05, 0.8, 0.05, 0.05, 0.98, dark);
        for (int s = -1; s <= 1; s += 2) {
            quad(v(0, 0, 0.55), v(s * 1.1, 0, -0.55), v(s * 1.1, 0, -0.75), v(0, 0, -0.6), shade(body, s > 0 ? 1.1 : 0.9));
            box(s * 1.08, -0.16, -0.78, s * 1.12, 0.16, -0.52, dark);
        }
        box(-0.22, -0.02, -0.76, 0.22, 0.02, -0.72, dark);
    }

    void chunk(double s, int rgb) { box(-s, -s, -s, s, s, s, rgb); }

    void smoke(Vec3d p, Vec3d side, Vec3d up, double r, int alpha) {
        Vec3d[] ring = new Vec3d[9];
        for (int i = 0; i < 9; i++) {
            double a = i * Math.PI / 4;
            ring[i] = p.add(side.multiply(Math.cos(a) * r)).add(up.multiply(Math.sin(a) * r));
        }
        int color = Math.max(0, Math.min(255, alpha)) << 24 | 0x1E1B1A;
        for (int i = 0; i < 8; i++) quad(p, p, ring[i + 1], ring[i], color);
    }

    /** перья веером от спины; y — высота плеч */
    void wings(double y, double flap, int rgb, double size) {
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 9; i++) {
                double t = i / 8.0;
                double angle = 0.95 - t * 1.75 + flap * 0.25;
                double len = (1.25 - Math.abs(t - 0.2) * 0.75) * size;
                double back = 0.45 + flap * 0.3;
                Vec3d root = v(side * 0.1, y - t * 0.35, -0.18);
                Vec3d tip = v(side * (0.1 + Math.cos(angle) * len), y - t * 0.35 + Math.sin(angle) * len, -0.18 - back * len * 0.6);
                Vec3d mid = root.add(tip.subtract(root).multiply(0.6));
                int color = shade(rgb, 1.25 - t * 0.5);
                quad(root, mid.add(0, 0.09 * size, 0), tip, mid.add(0, -0.11 * size, 0), (color & 0xFFFFFF) | 0xE0000000);
                quad(root, mid.add(0, 0.02, 0), tip, mid.add(0, -0.02, 0), 0xFFFFFFFF);
            }
        }
    }

    /** плащ: полоски, которые колышутся и поднимаются при беге */
    void cape(double y, double speed, long now, int rgb) {
        double lift = Math.min(1.1, speed * 4);
        Vec3d left = v(-0.3, y, -0.16), rightTop = v(0.3, y, -0.16);
        for (int i = 1; i <= 12; i++) {
            double t = i / 12.0;
            double wave = Math.sin(now / 220.0 - t * 4) * 0.05 * t;
            double drop = Math.cos(lift) * t * 1.0, back = 0.16 + Math.sin(lift) * t * 1.0 + t * 0.12 + wave;
            Vec3d l = v(-0.3 - t * 0.04, y - drop, -back), r = v(0.3 + t * 0.04, y - drop, -back);
            quad(left, rightTop, r, l, shade(rgb, 1.1 - t * 0.4));
            left = l;
            rightTop = r;
        }
    }

    /** такса: длинное тело, уши, виляющий хвост; step — фаза шага */
    void dog(double step, double walk, long now, int body) {
        int tan = 0xC8813A, dark = 0x17120F;
        double bob = Math.abs(Math.sin(step)) * 0.03 * walk;
        box(-0.13, 0.14 + bob, -0.38, 0.13, 0.38 + bob, 0.3, body);
        box(-0.135, 0.13 + bob, 0.12, 0.135, 0.22 + bob, 0.305, tan);
        for (int i = 0; i < 4; i++) {
            double x = i % 2 == 0 ? -0.13 : 0.05, z = i < 2 ? 0.17 : -0.35;
            double swing = Math.sin(step + (i == 0 || i == 3 ? 0 : Math.PI)) * 0.07 * walk;
            box(x, 0.02, z + swing, x + 0.08, 0.16, z + 0.09 + swing, body);
            box(x, 0, z + swing, x + 0.08, 0.04, z + 0.11 + swing, tan);
        }
        box(-0.12, 0.3 + bob, 0.24, 0.12, 0.54 + bob, 0.46, body);
        box(-0.07, 0.31 + bob, 0.46, 0.07, 0.41 + bob, 0.6, tan);
        box(-0.03, 0.39 + bob, 0.58, 0.03, 0.43 + bob, 0.62, dark);
        for (int s = -1; s <= 1; s += 2) {
            box(s * 0.12, 0.28 + bob, 0.27, s * 0.17, 0.52 + bob, 0.39, 0x3A241A);
            box(s * 0.04, 0.45 + bob, 0.461, s * 0.08, 0.49 + bob, 0.47, 0xFFFFFF);
            box(s * 0.045, 0.45 + bob, 0.47, s * 0.07, 0.48 + bob, 0.475, dark);
        }
        double wag = Math.sin(now / 110.0) * 0.08;
        for (int i = 0; i < 4; i++) {
            double x = wag * i / 3.0, y = 0.33 + bob + i * 0.045, z = -0.38 - i * 0.06;
            box(x - 0.025, y, z - 0.07, x + 0.025, y + 0.05, z, body);
        }
    }
}
