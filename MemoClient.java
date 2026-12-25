package hf.ledger.memo;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

public final class MemoClient implements ClientModInitializer {
    static KeyMapping openKey, centerKey, searchKey;
    static MemoStore store;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("hyperfarm_ledger", "main"));
        openKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.hyperfarm_ledger.memo_open", Keys.code("KEY_H", 11), category));
        centerKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.hyperfarm_ledger.memo_center", Keys.code("KEY_J", 13), category));
        searchKey = registerForScreen(
                new KeyMapping("key.hyperfarm_ledger.memo_search", Keys.code("KEY_F", 9), category));
        store = MemoStore.load(FabricLoader.getInstance().getConfigDir()
                .resolve("hyperfarm-ledger").resolve("memo.properties"));
        ClientTickEvents.END_CLIENT_TICK.register(MemoClient::tick);
    }

    /** 검색 키는 화면 안에서만 쓰므로 F(손 바꾸기)와 충돌 표시가 나지 않게 등록한다. */
    private static KeyMapping registerForScreen(KeyMapping key) {
        try {
            return KeyMappingHelper.registerKeyMapping(key, KeyMappingContext.IN_SCREEN);
        } catch (LinkageError olderFabricApi) {
            return KeyMappingHelper.registerKeyMapping(key);
        }
    }

    private static void tick(Minecraft mc) {
        boolean open = false, center = false;
        while (openKey.consumeClick()) open = true;
        while (centerKey.consumeClick()) center = true;
        if (!(open || center) || mc.player == null || mc.gui.screen() != null) return;
        if (center) store.center();
        try {
            mc.gui.setScreen(new MemoScreen());
        } catch (RuntimeException | LinkageError e) {
            System.err.println("[HyperFarm Ledger] 메모장을 열지 못했습니다");
            e.printStackTrace();
        }
    }
}
