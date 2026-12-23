package neron;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.text.Text;

import java.time.LocalTime;

class Menu extends Screen {
    private static final String[] BUTTONS = {"Одиночная игра", "Сетевая игра", "Настройки", "Выход"};
    private final float[] hover = new float[4];

    Menu() { super(Text.literal("NeronVisuals")); }

    private int by(int i) { return height / 2 - 10 + i * 26; }

    private boolean over(double x, double y, int i) {
        return x >= width / 2 - 80 && x < width / 2 + 80 && y >= by(i) && y < by(i) + 22;
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        long now = System.currentTimeMillis();
        ctx.fillGradient(0, 0, width, height, 0xFF05040C, 0xFF1B0F38);
        for (int i = 0; i < 70; i++) {
            double seed = i * 97.13;
            int x = (int) ((seed * 13 + Math.sin(now / 2000.0 + i) * 20) % width);
            int y = (int) (height - ((now / (40.0 + i % 30) + seed * 7) % height));
            NeronVisuals.round(ctx, x - 2, y - 2, 6, 6, 3, 0x209B5CFF);
            ctx.fill(x, y, x + 2, y + 2, 0xB0D9C2FF);
        }
        LocalTime time = LocalTime.now();
        String clock = String.format("%02d:%02d", time.getHour(), time.getMinute());
        ctx.getMatrices().push();
        ctx.getMatrices().translate(width / 2f, height / 2f - 75, 0);
        ctx.getMatrices().scale(3, 3, 1);
        NeronVisuals.txt(ctx, clock, -NeronVisuals.tw(clock) / 2, 0, 0xFFFFFFFF);
        ctx.getMatrices().pop();
        String title = "NeronVisuals";
        NeronVisuals.txt(ctx, title, width / 2 - NeronVisuals.tw(title) / 2, height / 2 - 36, 0xFF9B5CFF);
        for (int i = 0; i < 4; i++) {
            hover[i] += ((over(mx, my, i) ? 1 : 0) - hover[i]) * Math.min(1, delta * 0.4f);
            int grow = Math.round(hover[i] * 5);
            NeronVisuals.round(ctx, width / 2 - 80 - grow, by(i), 160 + grow * 2, 22, 9, ((int) (0x50 + hover[i] * 0x90) << 24) | 0x9B5CFF);
            NeronVisuals.round(ctx, width / 2 - 79 - grow, by(i) + 1, 158 + grow * 2, 20, 8, 0xE00F0E17);
            NeronVisuals.txt(ctx, BUTTONS[i], width / 2 - NeronVisuals.tw(BUTTONS[i]) / 2, by(i) + 6, 0xFFFFFFFF);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < 4; i++) {
            if (!over(mx, my, i)) continue;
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
    public boolean shouldCloseOnEsc() { return false; }
}
