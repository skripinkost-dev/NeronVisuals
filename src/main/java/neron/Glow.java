package neron;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;

import java.util.Random;

/** Светящиеся фигуры: аддитивный слой, мягкие края. */
class Glow {
    final VertexConsumerProvider out;
    final MatrixStack m;
    final Vec3d right, up;
    final float power;

    Glow(VertexConsumerProvider out, MatrixStack m, Camera camera, float power) {
        this.out = out;
        this.m = m;
        this.power = power;
        double yaw = Math.toRadians(camera.getYaw()), pitch = Math.toRadians(camera.getPitch());
        right = new Vec3d(-Math.cos(yaw), 0, -Math.sin(yaw));
        up = new Vec3d(-Math.sin(yaw) * Math.sin(pitch), Math.cos(pitch), Math.cos(yaw) * Math.sin(pitch));
    }

    private int argb(int rgb, double alpha) {
        return ((int) Math.max(0, Math.min(255, alpha * power)) << 24) | rgb;
    }

    private void put(VertexConsumer b, Vec3d v, int color) {
        b.vertex(m.peek().getPositionMatrix(), (float) v.x, (float) v.y, (float) v.z).color(color);
    }

    void quad(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int rgb, double first, double last) {
        VertexConsumer buf = out.getBuffer(RenderLayer.getLightning());
        int c1 = argb(rgb, first), c2 = argb(rgb, last);
        put(buf, a, c1); put(buf, b, c1); put(buf, c, c2); put(buf, d, c2);
        put(buf, d, c2); put(buf, c, c2); put(buf, b, c1); put(buf, a, c1);
    }

    private Vec3d at(Vec3d p, double angle, double r) {
        return p.add(right.multiply(Math.cos(angle) * r)).add(up.multiply(Math.sin(angle) * r));
    }

    /** мягкий светящийся шар с белым ядром */
    void orb(Vec3d p, double size, int rgb, double alpha) {
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI / 5, b = (i + 1) * Math.PI / 5;
            quad(p, p, at(p, b, size), at(p, a, size), rgb, alpha, 0);
            quad(p, p, at(p, b, size * 0.25), at(p, a, size * 0.25), 0xFFFFFF, alpha, 0);
        }
    }

    /** четырёхлучевая звезда */
    void star(Vec3d p, double size, double spin, int rgb, double alpha) {
        for (int i = 0; i < 4; i++) {
            double a = spin + i * Math.PI / 2;
            quad(p, at(p, a - 0.7, size * 0.18), at(p, a, size), at(p, a + 0.7, size * 0.18), rgb, alpha, alpha * 0.2);
        }
        orb(p, size * 0.5, rgb, alpha * 0.6);
    }

    /** кольцо лицом к камере */
    void bubble(Vec3d p, double r, int rgb, double alpha) {
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12, b = (i + 1) * Math.PI / 12;
            quad(at(p, a, r * 0.65), at(p, b, r * 0.65), at(p, b, r), at(p, a, r), rgb, 0, alpha);
        }
    }

    /** плоское кольцо на земле */
    void ring(Vec3d p, double r, double width, int rgb, double alpha) {
        for (int i = 0; i < 48; i++) {
            double a = i * Math.PI / 24, b = (i + 1) * Math.PI / 24;
            Vec3d ia = p.add(Math.cos(a) * r, 0, Math.sin(a) * r), ib = p.add(Math.cos(b) * r, 0, Math.sin(b) * r);
            Vec3d oa = p.add(Math.cos(a) * (r + width), 0, Math.sin(a) * (r + width));
            Vec3d ob = p.add(Math.cos(b) * (r + width), 0, Math.sin(b) * (r + width));
            Vec3d na = p.add(Math.cos(a) * (r - width), 0, Math.sin(a) * (r - width));
            Vec3d nb = p.add(Math.cos(b) * (r - width), 0, Math.sin(b) * (r - width));
            quad(ia, ib, ob, oa, rgb, alpha, 0);
            quad(ia, ib, nb, na, rgb, alpha, 0);
        }
    }

    /** светящаяся полоса между двумя точками */
    void beam(Vec3d a, Vec3d b, double width, int rgb, double alpha) {
        Vec3d side = right.multiply(width);
        quad(a, b, b.add(side), a.add(side), rgb, alpha, 0);
        quad(a, b, b.subtract(side), a.subtract(side), rgb, alpha, 0);
        Vec3d core = right.multiply(width * 0.2);
        quad(a.subtract(core), b.subtract(core), b.add(core), a.add(core), 0xFFFFFF, alpha, alpha);
    }

    /** вращающийся кубик */
    void cube(Vec3d p, double s, double spin, int rgb, double alpha) {
        Vec3d x = new Vec3d(Math.cos(spin) * s, 0, Math.sin(spin) * s);
        Vec3d z = new Vec3d(-x.z, 0, x.x);
        Vec3d y = new Vec3d(0, s, 0);
        Vec3d[] v = {
                p.subtract(x).subtract(y).subtract(z), p.add(x).subtract(y).subtract(z),
                p.add(x).subtract(y).add(z), p.subtract(x).subtract(y).add(z),
                p.subtract(x).add(y).subtract(z), p.add(x).add(y).subtract(z),
                p.add(x).add(y).add(z), p.subtract(x).add(y).add(z)};
        int[][] faces = {{0, 1, 2, 3}, {4, 5, 6, 7}, {0, 1, 5, 4}, {1, 2, 6, 5}, {2, 3, 7, 6}, {3, 0, 4, 7}};
        for (int[] f : faces) quad(v[f[0]], v[f[1]], v[f[2]], v[f[3]], rgb, alpha * 0.6, alpha * 0.3);
    }

    /** гранёный кристалл, крутится вокруг своей оси */
    void crystal(Vec3d p, double size, double spin, int rgb, double alpha) {
        Vec3d top = p.add(0, size * 2, 0), bottom = p.subtract(0, size * 2, 0);
        for (int i = 0; i < 4; i++) {
            double a = spin + i * Math.PI / 2, b = a + Math.PI / 2;
            Vec3d v1 = p.add(Math.cos(a) * size, 0, Math.sin(a) * size);
            Vec3d v2 = p.add(Math.cos(b) * size, 0, Math.sin(b) * size);
            double facet = 0.35 + 0.65 * Math.abs(Math.cos(a));
            quad(v1, v2, top, top, rgb, alpha * facet, alpha * facet);
            quad(v1, v2, bottom, bottom, rgb, alpha * facet * 0.6, alpha * facet * 0.6);
            beam(v1, top, size * 0.08, rgb, alpha);
            beam(v1, bottom, size * 0.08, rgb, alpha * 0.7);
        }
    }

    /** белая дуга удара: тонкая на концах, широкая в середине */
    void slash(Vec3d center, double radius, double start, double tilt, double alpha, int rgb) {
        Vec3d prevA = null, prevB = null;
        for (int i = 0; i <= 20; i++) {
            double k = i / 20.0, a = start + k * 3.6, w = Math.sin(k * Math.PI) * radius * 0.22;
            Vec3d dir = right.multiply(Math.cos(a)).add(up.multiply(Math.sin(a) * Math.cos(tilt)))
                    .add(0, Math.sin(a) * Math.sin(tilt) * 0.5, 0);
            Vec3d outer = center.add(dir.multiply(radius)), inner = center.add(dir.multiply(radius - w));
            if (prevA != null) {
                quad(prevA, outer, inner, prevB, 0xFFFFFF, alpha * k, alpha * k * 0.5);
                quad(prevA, outer, outer.add(dir.multiply(0.12)), prevA.add(dir.multiply(0.12)), rgb, alpha * k * 0.6, 0);
            }
            prevA = outer;
            prevB = inner;
        }
    }

    /** дерево сакуры вырастает и роняет лепестки */
    void sakura(Vec3d base, double t, long seed) {
        Random r = new Random(seed);
        double grow = Math.min(1, t * 2.5), fade = 255 * (t < 0.75 ? 1 : (1 - t) * 4);
        Vec3d top = base.add(0, 2.4 * grow, 0);
        beam(base, top, 0.18, 0x8A4A5A, fade);
        for (int i = 0; i < 6; i++) beam(base.add(0, 1.4 * grow, 0), top.add(Math.cos(i) * grow, Math.sin(i * 2) * 0.4, Math.sin(i) * grow), 0.07, 0x8A4A5A, fade);
        for (int i = 0; i < 90; i++) {
            Vec3d p = top.add(r.nextGaussian() * 0.65 * grow, r.nextGaussian() * 0.35 * grow + 0.2, r.nextGaussian() * 0.65 * grow);
            orb(p, 0.17 * grow, i % 4 == 0 ? 0xFFD6E8 : 0xFF5FA8, fade * 0.65);
        }
        for (int i = 0; i < 30; i++) {
            double fall = (t * 1.5 + r.nextDouble()) % 1;
            star(top.add(r.nextGaussian() + Math.sin(fall * 8 + i) * 0.3, -fall * 2.4, r.nextGaussian()), 0.09, fall * 9, 0xFF8AC0, fade * grow);
        }
    }

    /** клетка из наклонных вращающихся колец */
    void spectre(Vec3d base, double height, double t, int rgb) {
        double fade = 255 * (1 - t * t), r = 1.1 - t * 0.5;
        Vec3d mid = base.add(0, height / 2, 0);
        for (int k = 0; k < 4; k++) {
            double turn = t * 12 + k * Math.PI / 4;
            Vec3d u = new Vec3d(Math.cos(turn), 0, Math.sin(turn)), prev = null;
            for (int i = 0; i <= 32; i++) {
                double a = i * Math.PI / 16;
                Vec3d p = mid.add(u.multiply(Math.cos(a) * r)).add(0, Math.sin(a) * r * 1.2, 0);
                if (prev != null) beam(prev, p, 0.05, rgb, fade);
                prev = p;
            }
        }
        ring(base.add(0, 0.05, 0), r, 0.2, rgb, fade);
        orb(mid, 0.7, rgb, fade * 0.7);
    }

    /** килл-эффект, t от 0 до 1 */
    void kill(String type, Vec3d base, double height, double t, int rgb, long seed) {
        Random r = new Random(seed);
        double fade = 255 * (1 - t * t);
        Vec3d mid = base.add(0, height / 2, 0);
        switch (type) {
            case "Души" -> {
                for (int i = 0; i < 5; i++) {
                    for (int k = 0; k < 12; k++) {
                        double s = Math.max(0, t - k * 0.015);
                        double a = i * 1.26 + s * 9;
                        orb(base.add(Math.cos(a) * (0.4 + s * 0.6), s * 3, Math.sin(a) * (0.4 + s * 0.6)),
                                0.2 - k * 0.013, rgb, fade * (1 - k / 12.0));
                    }
                }
            }
            case "Молния" -> {
                Vec3d prev = base.add(0, 12, 0);
                Random bolt = new Random(seed + (long) (t * 14));
                for (int i = 11; i >= 0; i--) {
                    Vec3d next = i == 0 ? base : base.add(bolt.nextDouble() - 0.5, i, bolt.nextDouble() - 0.5);
                    beam(prev, next, 0.35, rgb, fade);
                    prev = next;
                }
                ring(base.add(0, 0.05, 0), 0.3 + t * 3, 0.3, rgb, fade);
                orb(mid, 1.6 * (1 - t), rgb, fade);
            }
            case "Осколки", "Заморозка" -> {
                boolean ice = type.equals("Заморозка");
                int c = ice ? 0x8FE3FF : rgb;
                for (int i = 0; i < 40; i++) {
                    Vec3d dir = new Vec3d(r.nextGaussian(), Math.abs(r.nextGaussian()), r.nextGaussian()).normalize();
                    double dist = (1 - Math.pow(1 - t, 3)) * (0.8 + r.nextDouble() * 1.6);
                    Vec3d p = mid.add(dir.multiply(dist)).add(0, ice ? 0 : -t * t * 1.5, 0);
                    Vec3d tip = p.add(dir.multiply(ice ? 0.45 : 0.25));
                    quad(p.add(right.multiply(0.07)), p.subtract(right.multiply(0.07)), tip, tip, c, fade, fade * 0.3);
                }
                orb(mid, 1.2 * (1 - t), c, fade);
            }
            case "Воронка" -> {
                for (int i = 0; i < 90; i++) {
                    double h = i / 90.0, a = i * 0.35 + t * 14, rad = (0.2 + h * 1.4) * (1 - t);
                    orb(base.add(Math.cos(a) * rad, h * height * 1.4 + t, Math.sin(a) * rad), 0.12, rgb, fade);
                }
            }
            case "Фейерверк" -> {
                for (int i = 0; i < 60; i++) {
                    Vec3d dir = new Vec3d(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
                    double d = 2.8 * (1 - Math.pow(1 - t, 3));
                    Vec3d p = base.add(0, height + 1, 0).add(dir.multiply(d)).add(0, -t * t * 1.2, 0);
                    int c = i % 3 == 0 ? 0xFFD45C : rgb;
                    beam(p.subtract(dir.multiply(0.35 * (1 - t))), p, 0.05, c, fade);
                    star(p, 0.14, t * 6, c, fade);
                }
            }
            case "Бабочки" -> {
                for (int i = 0; i < 14; i++) {
                    double a = i * 0.9 + t * 5, rad = 0.3 + t * (0.8 + r.nextDouble());
                    Vec3d p = base.add(Math.cos(a) * rad, 0.4 + t * (1.5 + r.nextDouble() * 2), Math.sin(a) * rad);
                    double flap = 0.15 + 0.85 * Math.abs(Math.sin(t * 40 + i));
                    for (int side = -1; side <= 1; side += 2) {
                        Vec3d wing = right.multiply(side * 0.22 * flap);
                        quad(p, p, p.add(wing).add(up.multiply(0.2)), p.add(wing.multiply(0.6)).subtract(up.multiply(0.02)), rgb, fade, fade * 0.4);
                        quad(p, p, p.add(wing.multiply(0.75)).subtract(up.multiply(0.02)), p.add(wing.multiply(0.5)).subtract(up.multiply(0.14)), rgb, fade, fade * 0.4);
                    }
                    orb(p, 0.12, rgb, fade * 0.5);
                }
            }
            case "Бездна" -> {
                double size = Math.sin(Math.min(1, t * 1.2) * Math.PI);
                for (int k = 0; k < 3; k++) bubble(mid, size * (0.7 + k * 0.35), rgb, fade);
                for (int i = 0; i < 50; i++) {
                    Vec3d dir = new Vec3d(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
                    double d = 2.2 * (1 - ((t * 2 + r.nextDouble()) % 1));
                    beam(mid.add(dir.multiply(d)), mid.add(dir.multiply(d + 0.3)), 0.04, rgb, fade);
                }
            }
            case "Луч" -> {
                double w = 0.7 * Math.sin(Math.min(1, t * 1.1) * Math.PI);
                beam(base, base.add(0, 14, 0), w, rgb, fade);
                for (int k = 0; k < 3; k++) ring(base.add(0, 0.05, 0), ((t * 2 + k / 3.0) % 1) * 2.5, 0.12, rgb, fade);
                for (int i = 0; i < 30; i++) {
                    double a = r.nextDouble() * 6.28, d = 0.3 + r.nextDouble();
                    star(base.add(Math.cos(a) * d, ((t + r.nextDouble()) % 1) * 4, Math.sin(a) * d), 0.12, t * 8, rgb, fade);
                }
            }
            default -> {
                for (int i = 0; i < 110; i++) {
                    Vec3d p = base.add(r.nextDouble() * 0.6 - 0.3, r.nextDouble() * height, r.nextDouble() * 0.6 - 0.3);
                    double go = Math.max(0, t * 1.6 - (1 - (p.y - base.y) / height) * 0.6);
                    p = p.add(r.nextGaussian() * go * 0.5, go * go * (1 + r.nextDouble()), r.nextGaussian() * go * 0.5);
                    cube(p, 0.055, go * 6, rgb, fade);
                }
            }
        }
    }
}
