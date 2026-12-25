package hf.ledger.ui;

import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** 26.4에서 Button.Builder가 제네릭으로 바뀌어, 반환 타입에 의존하지 않도록 이름으로 호출한다. */
public final class Buttons {
    public static Button create(String label, Button.OnPress press, int x, int y, int width, int height) {
        try {
            Object builder = Button.class.getMethod("builder", Component.class, Button.OnPress.class)
                    .invoke(null, Component.literal(label), press);
            Button.Builder.class.getMethod("bounds", int.class, int.class, int.class, int.class)
                    .invoke(builder, x, y, width, height);
            return (Button) Button.Builder.class.getMethod("build").invoke(builder);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("버튼 생성 실패", e);
        }
    }
}
