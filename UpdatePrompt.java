package hf.ledger.update;

import hf.ledger.LedgerClient;
import hf.ledger.Updater;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

/** 기존 Updater를 그대로 써서, 새 버전이 있으면 어느 서버에서든 알림 창을 한 번 띄운다. */
public final class UpdatePrompt implements ClientModInitializer {
    static boolean startedHere, reported;
    private Updater updater;
    private boolean offered;
    private int ticks;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft mc) {
        if (mc.player == null || ++ticks % 40 != 0) return;
        if (updater == null) {
            updater = findUpdater();
            if (updater == null) return;
            readRepository(updater);
        }
        updater.check(); // Updater 안에서 5분에 한 번으로 제한된다
        if (mc.gui.screen() != null) return;
        boolean offer = !offered && updater.release != null && !updater.ready && !updater.busy;
        boolean finished = !reported && startedHere && updater.ready;
        if (offer || finished) {
            offered = true;
            try {
                mc.gui.setScreen(new UpdateScreen(updater));
            } catch (RuntimeException | LinkageError e) {
                System.err.println("[HyperFarm Ledger] 업데이트 창을 열지 못했습니다");
                e.printStackTrace();
            }
        }
    }

    private static Updater findUpdater() {
        try {
            Field instance = LedgerClient.class.getDeclaredField("instance");
            Field field = LedgerClient.class.getDeclaredField("updater");
            instance.setAccessible(true);
            field.setAccessible(true);
            Object client = instance.get(null);
            return client == null ? null : (Updater) field.get(client);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    /** 저장소 파일에 전체 주소나 BOM(메모장 저장)이 있어도 읽히게 한다. */
    private static void readRepository(Updater updater) {
        try (InputStream in = Updater.class.getResourceAsStream("/hyperfarm-update-repo.txt")) {
            Field field = Updater.class.getDeclaredField("repo");
            field.setAccessible(true);
            if (in == null || field.get(updater) != null) return;
            String repository = normalize(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            if (repository != null) field.set(updater, repository);
        } catch (IOException | ReflectiveOperationException e) {
            System.err.println("[HyperFarm Ledger] 업데이트 저장소 주소를 읽지 못했습니다: " + e);
        }
    }

    static String normalize(String text) {
        String value = text.replace("\uFEFF", "").strip()
                .replaceFirst("^(https?://)?(www\\.)?github\\.com/", "");
        String[] parts = value.split("/");
        if (parts.length >= 2) value = parts[0] + "/" + parts[1].replaceFirst("\\.git$", "");
        return value.matches("[A-Za-z0-9-]+/[A-Za-z0-9._-]+") ? value : null;
    }
}
