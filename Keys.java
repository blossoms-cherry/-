package hf.ledger.memo;

/** 키 번호는 게임의 InputConstants에서 읽는다. 읽지 못하면 SDL 번호를 쓴다(26.3부터 SDL 체계). */
final class Keys {
    static final int ENTER = code("KEY_RETURN", 40);
    static final int NUMPAD_ENTER = code("KEY_NUMPADENTER", 88);
    static final int ESCAPE = code("KEY_ESCAPE", 41);
    static final int LEFT_BUTTON = code("MOUSE_BUTTON_LEFT", 1);

    static int code(String name, int fallback) {
        try {
            return Class.forName("com.mojang.blaze3d.platform.InputConstants").getField(name).getInt(null);
        } catch (ReflectiveOperationException e) {
            return fallback;
        }
    }
}
