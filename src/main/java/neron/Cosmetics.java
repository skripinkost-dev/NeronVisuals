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
        // боковые грани с градиентом: снизу темнее, сверху светлее — модель выглядит объёмнее
        side(v(x1, y1, z2), v(x2, y1, z2), v(x2, y2, z2), v(x1, y2, z2), rgb, 1.0);
        side(v(x1, y1, z1), v(x2, y1, z1), v(x2, y2, z1), v(x1, y2, z1), rgb, 0.9);
        side(v(x1, y1, z1), v(x1, y1, z2), v(x1, y2, z2), v(x1, y2, z1), rgb, 0.74);
        side(v(x2, y1, z1), v(x2, y1, z2), v(x2, y2, z2), v(x2, y2, z1), rgb, 0.8);
    }

    private void side(Vec3d low1, Vec3d low2, Vec3d high2, Vec3d high1, int rgb, double light) {
        VertexConsumer buf = out.getBuffer(RenderLayer.getDebugQuads());
        var matrix = m.peek().getPositionMatrix();
        int dark = shade(rgb, light * 0.78), bright = shade(rgb, light * 1.14);
        for (Vec3d p : new Vec3d[]{low1, low2}) buf.vertex(matrix, (float) p.x, (float) p.y, (float) p.z).color(dark);
        for (Vec3d p : new Vec3d[]{high2, high1}) buf.vertex(matrix, (float) p.x, (float) p.y, (float) p.z).color(bright);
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

    /** бочка с крыльями и курицей-пилотом */
    void barrel(long now) {
        int wood = 0x9A6A3A, hoop = 0x4A4A50, plank = 0xC09A64;
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI / 5, b = (i + 1) * Math.PI / 5;
            double x1 = Math.cos(a) * 0.38, y1 = Math.sin(a) * 0.38, x2 = Math.cos(b) * 0.38, y2 = Math.sin(b) * 0.38;
            int color = shade(wood, 0.75 + 0.45 * Math.max(0, Math.sin(a)));
            quad(v(x1, y1, -0.65), v(x2, y2, -0.65), v(x2, y2, 0.65), v(x1, y1, 0.65), color);
            quad(v(0, 0, 0.65), v(x1, y1, 0.65), v(x2, y2, 0.65), v(0, 0, 0.65), shade(hoop, 1.4));
            for (double z : new double[]{-0.5, 0.42}) {
                quad(v(x1 * 1.04, y1 * 1.04, z), v(x2 * 1.04, y2 * 1.04, z), v(x2 * 1.04, y2 * 1.04, z + 0.09),
                        v(x1 * 1.04, y1 * 1.04, z + 0.09), shade(hoop, 1));
            }
        }
        box(-1.25, 0.3, -0.15, 1.25, 0.36, 0.2, plank);
        double spin = now / 40.0;
        for (int i = 0; i < 3; i++) {
            double a = spin + i * Math.PI * 2 / 3;
            quad(v(0, 0, 0.72), v(Math.cos(a - 0.12) * 0.6, Math.sin(a - 0.12) * 0.6, 0.72),
                    v(Math.cos(a + 0.12) * 0.6, Math.sin(a + 0.12) * 0.6, 0.72), v(0, 0, 0.72), shade(hoop, 0.7));
        }
        box(-0.16, 0.34, -0.3, 0.16, 0.68, 0.02, 0xF2F2F2);
        box(-0.12, 0.66, -0.1, 0.12, 0.94, 0.14, 0xFFFFFF);
        box(-0.09, 0.72, 0.14, 0.09, 0.8, 0.26, 0xF0A020);
        box(-0.03, 0.94, -0.04, 0.03, 1.02, 0.1, 0xD02828);
        box(-0.125, 0.82, 0.04, -0.12, 0.88, 0.1, 0x101010);
        box(0.12, 0.82, 0.04, 0.125, 0.88, 0.1, 0x101010);
    }

    /** своё 3D-тело: робот, сыр или звезда; step — фаза шага */
    void body(String type, double step, double walk) {
        double swing = Math.sin(step) * 0.22 * walk;
        boolean cheese = type.equals("Сыр"), star = type.equals("Звезда");
        int main = cheese ? 0xF5C542 : star ? 0xFF8FB8 : 0x9AA7B8;
        int dark = cheese ? 0x5A3B14 : star ? 0x6A2443 : 0x2E3540;
        for (int s = -1; s <= 1; s += 2) {
            double k = swing * s;
            box(s * 0.08, 0.3, -0.07 + k * 0.5, s * 0.22, 0.7, 0.07 + k * 0.5, dark);
            box(s * 0.07, 0, -0.08 + k, s * 0.24, 0.3, 0.12 + k, dark);
            box(s * 0.34, 0.9, -0.07 - k, s * 0.48, 1.3, 0.07 - k, main);
            box(s * 0.35, 0.74, -0.06 - k * 1.4, s * 0.47, 0.9, 0.06 - k * 1.4, dark);
        }
        if (star) {
            box(-0.2, 0.7, -0.14, 0.2, 1.35, 0.14, main);
            quad(v(-0.2, 1.35, 0), v(0, 1.95, 0), v(0, 1.95, 0), v(0.2, 1.35, 0), shade(main, 1.15));
            for (int s = -1; s <= 1; s += 2) {
                quad(v(s * 0.2, 1.3, 0), v(s * 0.72, 1.3, 0), v(s * 0.72, 1.3, 0), v(s * 0.2, 1.02, 0), shade(main, 0.95));
                quad(v(s * 0.2, 1.02, 0), v(s * 0.45, 0.55, 0), v(s * 0.45, 0.55, 0), v(0, 0.75, 0), shade(main, 0.85));
            }
        } else {
            box(-0.32, 0.7, -0.16, 0.32, cheese ? 1.75 : 1.35, 0.16, main);
        }
        if (cheese) {
            double[][] holes = {{-0.24, 0.8}, {0.14, 0.9}, {-0.05, 1.05}, {0.18, 1.62}, {-0.26, 1.58}};
            for (double[] h : holes) box(h[0], h[1], 0.155, h[0] + 0.1, h[1] + 0.09, 0.165, 0xC9921F);
        } else if (!star) {
            box(-0.25, 1.38, -0.22, 0.25, 1.8, 0.22, main);
            box(-0.02, 1.8, -0.02, 0.02, 2.0, 0.02, dark);
            box(-0.06, 1.98, -0.06, 0.06, 2.1, 0.06, 0xFF4050);
            box(-0.18, 0.9, 0.16, 0.18, 1.15, 0.17, 0x35C8FF);
        }
        double face = star ? 0.145 : cheese ? 0.166 : 0.225, eye = cheese ? 1.4 : star ? 1.18 : 1.57;
        for (int s = -1; s <= 1; s += 2) {
            box(s * 0.04, eye, face, s * 0.16, eye + 0.12, face + 0.005, 0xFFFFFF);
            box(s * 0.07, eye + 0.03, face + 0.005, s * 0.13, eye + 0.09, face + 0.01, 0x15151A);
        }
        box(-0.1, eye - 0.13, face, 0.1, eye - 0.09, face + 0.006, dark);
    }

    void headwear(String type, double top) {
        int gold = 0xF5C542;
        if (type.equals("Корона")) {
            box(-0.27, top, -0.27, 0.27, top + 0.09, 0.27, gold);
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    if (x == 0 && z == 0) continue;
                    box(x * 0.22 - 0.045, top + 0.09, z * 0.22 - 0.045, x * 0.22 + 0.045, top + 0.22, z * 0.22 + 0.045, gold);
                }
            }
            box(-0.05, top + 0.01, 0.27, 0.05, top + 0.08, 0.29, 0xE0304A);
        } else if (type.equals("Рожки")) {
            for (int s = -1; s <= 1; s += 2) {
                box(s * 0.12, top - 0.03, 0.05, s * 0.23, top + 0.1, 0.16, 0x8A1F2D);
                box(s * 0.17, top + 0.1, 0.07, s * 0.26, top + 0.22, 0.14, 0xB8293B);
                box(s * 0.23, top + 0.22, 0.09, s * 0.29, top + 0.32, 0.13, 0xE8E0D8);
            }
        } else if (type.equals("Уши кота")) {
            for (int s = -1; s <= 1; s += 2) {
                box(s * 0.09, top - 0.02, -0.04, s * 0.26, top + 0.08, 0.05, 0x2B2430);
                box(s * 0.13, top + 0.08, -0.03, s * 0.25, top + 0.15, 0.04, 0x2B2430);
                box(s * 0.17, top + 0.15, -0.02, s * 0.23, top + 0.21, 0.03, 0x2B2430);
                box(s * 0.14, top + 0.02, 0.05, s * 0.22, top + 0.12, 0.056, 0xFF8FB8);
            }
        } else if (type.equals("Колпак ведьмы")) {
            box(-0.42, top, -0.42, 0.42, top + 0.04, 0.42, 0x2A1844);
            for (int i = 0; i < 6; i++) {
                double w = 0.25 - i * 0.04, y = top + 0.04 + i * 0.1, z = -i * i * 0.006;
                box(-w, y, z - w, w, y + 0.1, z + w, 0x3A2060);
            }
            box(-0.26, top + 0.04, -0.26, 0.26, top + 0.11, 0.26, 0xF5A524);
        } else if (type.equals("Наушники")) {
            box(-0.3, top - 0.02, -0.04, 0.3, top + 0.04, 0.04, 0x222028);
            for (int s = -1; s <= 1; s += 2) {
                box(s * 0.26, top - 0.26, -0.04, s * 0.31, top, 0.04, 0x222028);
                box(s * 0.26, top - 0.37, -0.1, s * 0.35, top - 0.15, 0.1, 0x9B5CFF);
                box(s * 0.35, top - 0.32, -0.05, s * 0.37, top - 0.2, 0.05, 0x35F0FF);
            }
        } else {
            box(-0.36, top, -0.36, 0.36, top + 0.05, 0.36, 0x17151C);
            box(-0.22, top + 0.05, -0.22, 0.22, top + 0.45, 0.22, 0x17151C);
            box(-0.23, top + 0.08, -0.23, 0.23, top + 0.15, 0.23, 0x9B5CFF);
        }
    }

    /** меч наискосок за спиной */
    void backSword(double y, int rgb) {
        for (int i = 0; i < 14; i++) {
            double x = -0.42 + i * 0.062, h = y - 0.8 + i * 0.062;
            int color = i < 3 ? 0x5A3B22 : rgb;
            box(x, h, -0.24, x + 0.09, h + 0.09, -0.18, color);
            if (i == 3) {
                box(x - 0.09, h + 0.06, -0.25, x + 0.01, h + 0.16, -0.17, 0xF5C542);
                box(x + 0.07, h - 0.08, -0.25, x + 0.17, h + 0.02, -0.17, 0xF5C542);
            }
        }
    }

    /** маленький дракон */
    void dragon(long now) {
        int body = 0x6A3FB5, belly = 0xC9A6FF;
        double flap = Math.sin(now / 110.0) * 0.18;
        box(-0.09, -0.08, -0.17, 0.09, 0.09, 0.17, body);
        box(-0.07, -0.1, -0.12, 0.07, -0.07, 0.14, belly);
        box(-0.09, 0.04, 0.16, 0.09, 0.2, 0.33, body);
        box(-0.06, 0.04, 0.33, 0.06, 0.11, 0.42, belly);
        for (int s = -1; s <= 1; s += 2) {
            box(s * 0.03, 0.2, 0.18, s * 0.06, 0.28, 0.22, 0xF5C542);
            box(s * 0.04, 0.12, 0.331, s * 0.075, 0.16, 0.34, 0xFFE24A);
            quad(v(s * 0.09, 0.05, 0.1), v(s * 0.55, 0.12 + flap, 0.02), v(s * 0.42, 0.0 + flap * 0.6, -0.22), v(s * 0.09, 0.02, -0.1), shade(belly, s > 0 ? 1 : 0.85));
        }
        for (int i = 0; i < 4; i++) {
            double w = 0.05 - i * 0.01, z = -0.17 - i * 0.09, x = Math.sin(now / 200.0 + i) * 0.03 * i;
            box(x - w, -w, z - 0.09, x + w, w, z, body);
        }
    }

    /** пятна гепарда поверх питомца */
    void spots() {
        double[][] at = {{0.16, -0.3}, {0.3, -0.18}, {0.19, -0.05}, {0.31, 0.06}, {0.2, 0.18}};
        for (double[] p : at) {
            box(-0.136, p[0], p[1], -0.13, p[0] + 0.05, p[1] + 0.06, 0x3A2410);
            box(0.13, p[0], p[1], 0.136, p[0] + 0.05, p[1] + 0.06, 0x3A2410);
            box(-0.05, 0.381, p[1], 0.01, 0.386, p[1] + 0.05, 0x3A2410);
        }
    }

    /** питомец на плече */
    void shoulder(String type, double y, long now) {
        double bob = Math.sin(now / 300.0) * 0.012, x = -0.36;
        if (type.equals("Слайм")) {
            double squash = Math.max(0, Math.sin(now / 250.0)) * 0.05;
            box(x - 0.11 - squash / 2, y, -0.11, x + 0.11 + squash / 2, y + 0.2 - squash, 0.11, 0x6FD65A);
            for (int s = -1; s <= 1; s += 2) box(x + s * 0.035 - 0.02, y + 0.09 - squash, 0.11, x + s * 0.035 + 0.02, y + 0.13 - squash, 0.116, 0x14300F);
        } else if (type.equals("Котик")) {
            box(x - 0.08, y, -0.12, x + 0.08, y + 0.11, 0.08, 0xE8A04A);
            box(x - 0.085, y + 0.08 + bob, 0.02, x + 0.085, y + 0.22 + bob, 0.15, 0xF0AE58);
            for (int s = -1; s <= 1; s += 2) {
                box(x + s * 0.05 - 0.025, y + 0.22 + bob, 0.05, x + s * 0.05 + 0.025, y + 0.28 + bob, 0.08, 0xC87E30);
                box(x + s * 0.035 - 0.015, y + 0.15 + bob, 0.15, x + s * 0.035 + 0.015, y + 0.18 + bob, 0.155, 0x1F2A10);
            }
            box(x - 0.02, y + 0.03, -0.22, x + 0.02, y + 0.07, -0.12, 0xC87E30);
            box(x - 0.02 + bob * 3, y + 0.07, -0.24, x + 0.02 + bob * 3, y + 0.2, -0.2, 0xC87E30);
        } else {
            box(x - 0.07, y + 0.03, -0.07, x + 0.07, y + 0.19, 0.07, 0xE0342C);
            box(x - 0.065, y + 0.17 + bob, -0.05, x + 0.065, y + 0.29 + bob, 0.09, 0xF04A38);
            box(x - 0.025, y + 0.19 + bob, 0.09, x + 0.025, y + 0.24 + bob, 0.14, 0xF5C542);
            for (int s = -1; s <= 1; s += 2) {
                box(x + s * 0.07, y + 0.05, -0.06, x + s * 0.095, y + 0.16, 0.05, 0x2F6FE0);
                box(x + s * 0.066, y + 0.23 + bob, 0.03, x + s * 0.07, y + 0.26 + bob, 0.06, 0x101010);
            }
            box(x - 0.035, y - 0.06, -0.15, x + 0.035, y + 0.06, -0.06, 0x2FB85A);
        }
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
