package hf.ledger.update;

import hf.ledger.Updater;
import hf.ledger.ui.Buttons;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class UpdateScreen extends Screen {
    private static final int W = 240, H = 128;
    private final Updater updater;
    private final String installed;
    private Button action;
    private boolean builtReady, cannotStart;

    UpdateScreen(Updater updater) {
        super(Component.literal("버전을 업데이트 하세요"));
        this.updater = updater;
        installed = FabricLoader.getInstance().getModContainer("hyperfarm_ledger")
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("?");
    }

    @Override
    protected void init() {
        int x = (width - W) / 2, y = (height - H) / 2;
        builtReady = updater.ready;
        action = addRenderableWidget(Buttons.create(builtReady ? "확인" : "다운로드", b -> press(),
                builtReady ? x + 60 : x + 10, y + H - 28, builtReady ? 120 : 108, 20));
        if (!builtReady) {
            addRenderableWidget(Buttons.create("나중에", b -> onClose(), x + 122, y + H - 28, 108, 20));
        }
    }

    private void press() {
        if (updater.ready) {
            onClose();
            return;
        }
        UpdatePrompt.startedHere = true;
        updater.start();
        cannotStart = !updater.busy && !updater.ready;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        if (updater.ready != builtReady) rebuildWidgets();
        int x = (width - W) / 2, y = (height - H) / 2;
        g.fill(x, y, x + W, y + H, 0xF0151720);
        g.fill(x, y, x + W, y + 2, 0xFFFFD75F);
        if (updater.ready) {
            UpdatePrompt.reported = true;
            line(g, "다운이 끝났습니다. 게임을 껐다 켜주세요", y + 46, 0xFF7CE38B);
        } else {
            line(g, "버전을 업데이트 하세요", y + 12, 0xFFFFD75F);
            Updater.Release release = updater.release;
            if (release != null) {
                line(g, "현재 " + installed + "  →  새 버전 " + release.version(), y + 28, 0xFFFFFFFF);
            }
            String status = String.valueOf(updater.status);
            boolean failed = status.contains("실패");
            if (updater.downloading) {
                g.fill(x + 20, y + 58, x + W - 20, y + 66, 0xFF343A46);
                g.fill(x + 20, y + 58, x + 20 + (W - 40) * updater.progress / 100, y + 66, 0xFF7CE38B);
                line(g, "다운로드 중 " + updater.progress + "%", y + 74, 0xFFCCCCCC);
            } else if (cannotStart) {
                line(g, "자동 다운로드를 시작할 수 없습니다", y + 58, 0xFFFF6B6B);
            } else if (failed) {
                line(g, status, y + 58, 0xFFFF6B6B);
            } else {
                line(g, "다운로드를 눌러 새 버전을 받으세요", y + 58, 0xFFCCCCCC);
            }
            action.active = !updater.busy;
            action.setMessage(Component.literal(failed ? "다시 시도" : "다운로드"));
        }
        super.extractRenderState(g);
    }

    private void line(GuiGraphicsExtractor g, String text, int y, int color) {
        Font font = Minecraft.getInstance().font;
        g.text(font, text, (width - font.width(text)) / 2, y, color, true);
    }
}
