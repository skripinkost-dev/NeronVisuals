package neron;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

/** 3D-ножи вместо меча: профиль из полосок с толщиной. */
class Knife {
    private final VertexConsumerProvider out;
    private final MatrixStack m;

    private Knife(VertexConsumerProvider out, MatrixStack m) {
        this.out = out;
        this.m = m;
    }

    static void draw(VertexConsumerProvider out, MatrixStack m, String type, int rgb, int side) {
        m.push();
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -28));
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-28));
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * 8));
        Knife k = new Knife(out, m);
        switch (type) {
            case "Керамбит" -> k.karambit(rgb);
            case "Кинжал" -> k.dagger(rgb);
            case "Тесак" -> k.cleaver(rgb);
            default -> k.butterfly(rgb, System.currentTimeMillis());
        }
        m.pop();
    }

    private static int shade(int rgb, double f) {
        int r = (int) Math.min(255, ((rgb >> 16) & 255) * f), g = (int) Math.min(255, ((rgb >> 8) & 255) * f);
        int b = (int) Math.min(255, (rgb & 255) * f);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private void quad(float[] a, float[] b, float[] c, float[] d, int color) {
        VertexConsumer buf = out.getBuffer(RenderLayer.getDebugQuads());
        var matrix = m.peek().getPositionMatrix();
        for (float[] p : new float[][]{a, b, c, d}) buf.vertex(matrix, p[0], p[1], p[2]).color(color);
    }

    private static float[] p(double x, double y, double z) {
        return new float[]{(float) x, (float) y, (float) z};
    }

    /** кусок от высоты y1 до y2: края по z (a..b), толщина t */
    private void seg(double y1, double a1, double b1, double y2, double a2, double b2, double t, int rgb) {
        for (int s = -1; s <= 1; s += 2) {
            double x = s * t;
            double m1 = (a1 + b1) / 2, m2 = (a2 + b2) / 2;
            // середина с ребром жёсткости, поэтому грани разного оттенка
            quad(p(x * 0.3, y1, a1), p(x, y1, m1), p(x, y2, m2), p(x * 0.3, y2, a2), shade(rgb, s > 0 ? 1.45 : 1.25));
            quad(p(x, y1, m1), p(x * 0.3, y1, b1), p(x * 0.3, y2, b2), p(x, y2, m2), shade(rgb, s > 0 ? 0.95 : 0.8));
        }
        quad(p(-t * 0.3, y1, a1), p(t * 0.3, y1, a1), p(t * 0.3, y2, a2), p(-t * 0.3, y2, a2), 0xFFF4F8FF);
        quad(p(-t * 0.3, y1, b1), p(t * 0.3, y1, b1), p(t * 0.3, y2, b2), p(-t * 0.3, y2, b2), shade(rgb, 0.55));
    }

    private void grip(double y1, double y2, double a, double b, double t) {
        seg(y1, a, b, y2, a, b, t, 0x2A2730);
        for (double y = y1 + 0.03; y < y2 - 0.02; y += 0.06) seg(y, a - 0.006, b + 0.006, y + 0.022, a - 0.006, b + 0.006, t * 1.1, 0x4A4656);
    }

    private void karambit(int rgb) {
        grip(-0.14, 0.14, -0.045, 0.045, 0.025);
        double prevY = 0.14, prevA = 0.07, prevB = -0.06;
        for (int i = 1; i <= 14; i++) {
            double k = i / 14.0, y = 0.14 + Math.sin(k * 1.9) * 0.36, curve = k * k * 0.34;
            double half = 0.065 * (1 - k * k);
            seg(prevY, prevA, prevB, y, half - curve, -half - curve, 0.014, rgb);
            prevY = y;
            prevA = half - curve;
            prevB = -half - curve;
        }
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8, b = (i + 1) * Math.PI / 8;
            quad(p(0.02, -0.2 + Math.sin(a) * 0.065, Math.cos(a) * 0.065), p(0.02, -0.2 + Math.sin(b) * 0.065, Math.cos(b) * 0.065),
                    p(0.02, -0.2 + Math.sin(b) * 0.04, Math.cos(b) * 0.04), p(0.02, -0.2 + Math.sin(a) * 0.04, Math.cos(a) * 0.04), shade(rgb, 1.1));
        }
    }

    private void dagger(int rgb) {
        grip(-0.2, 0.08, -0.035, 0.035, 0.024);
        seg(-0.25, -0.05, 0.05, -0.2, -0.05, 0.05, 0.035, rgb);
        seg(0.08, -0.14, 0.14, 0.13, -0.11, 0.11, 0.035, 0xD8A83C);
        seg(0.13, -0.06, 0.06, 0.45, -0.05, 0.05, 0.016, rgb);
        seg(0.45, -0.05, 0.05, 0.66, 0, 0, 0.016, rgb);
    }

    private void cleaver(int rgb) {
        grip(-0.2, 0.1, -0.04, 0.04, 0.028);
        seg(0.1, -0.06, 0.06, 0.18, -0.19, 0.07, 0.02, rgb);
        seg(0.18, -0.19, 0.07, 0.48, -0.2, 0.07, 0.02, rgb);
        seg(0.48, -0.2, 0.07, 0.54, -0.12, 0.07, 0.02, rgb);
    }

    /** нож-бабочка: половинки рукояти чуть раскрываются и закрываются */
    private void butterfly(int rgb, long now) {
        double open = Math.pow(Math.max(0, Math.sin(now / 700.0)), 6) * 40;
        for (int s = -1; s <= 1; s += 2) {
            m.push();
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees((float) (s * open)));
            seg(-0.3, s * 0.012, s * 0.05, 0.05, s * 0.012, s * 0.05, 0.022, 0x3A3644);
            for (double y = -0.26; y < 0; y += 0.07) seg(y, s * 0.022, s * 0.04, y + 0.035, s * 0.022, s * 0.04, 0.025, rgb);
            m.pop();
        }
        seg(0.04, -0.04, 0.04, 0.4, -0.04, 0.035, 0.013, rgb);
        seg(0.4, -0.04, 0.035, 0.56, 0.035, 0.035, 0.013, rgb);
    }
}
