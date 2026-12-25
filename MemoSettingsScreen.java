package hf.ledger.memo;

import hf.ledger.ui.Buttons;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** 투명도는 이 설정 창에서만 바꾼다. */
final class MemoSettingsScreen extends Screen {
    private static final int W = 230, H = 92;
    private final MemoStore store = MemoClient.store;

    MemoSettingsScreen() {
        super(Component.literal("메모장 설정"));
    }

    @Override
    protected void init() {
        int x = (width - W) / 2, y = (height - H) / 2;
        addRenderableWidget(new TransparencySlider(x + 10, y + 28, 130, 20));
        addRenderableWidget(Buttons.create("완료", b -> onClose(), x + (W - 100) / 2, y + H - 28, 100, 20));
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(new MemoScreen());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int x = (width - W) / 2, y = (height - H) / 2;
        int alpha = (100 - store.transparency) * 255 / 100;
        Font font = Minecraft.getInstance().font;
        g.fill(x, y, x + W, y + H, alpha << 24 | 0x15171E);
        g.fill(x, y, x + W, y + 18, alpha << 24 | 0x2B3040);
        g.text(font, "메모장 설정", x + 6, y + 5, 0xFFFFFFFF, true);
        g.text(font, "투명도 " + store.transparency + "%", x + 148, y + 34, 0xFFFFFFFF, true);
        super.extractRenderState(g);
    }

    static final class TransparencySlider extends AbstractSliderButton {
        TransparencySlider(int x, int y, int width, int height) {
            super(x, y, width, height, Component.literal(""), MemoClient.store.transparency / 100.0);
        }

        @Override
        protected void updateMessage() {
        }

        @Override
        protected void applyValue() {
            int percent = (int) Math.round(value * 100);
            if (percent != MemoClient.store.transparency) {
                MemoClient.store.transparency = percent;
                MemoClient.store.save();
            }
        }
    }
}
