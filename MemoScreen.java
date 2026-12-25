package hf.ledger.memo;

import hf.ledger.ui.Buttons;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** 게임 화면 위에 떠 있는 메모 창. */
final class MemoScreen extends Screen {
    private static final int TITLE_H = 18, TAB_W = 44, LINE_H = 9, BODY_Y = 36;

    private final MemoStore store = MemoClient.store;
    private final List<AbstractWidget> parts = new ArrayList<>();
    private final List<int[]> offsets = new ArrayList<>();
    private final List<Button> tabs = new ArrayList<>();
    private final List<int[]> hits = new ArrayList<>(); // {페이지, 글자 위치}
    private MultiLineEditBox body;
    private EditBox searchBox;
    private Button deleteButton, previousTabs, nextTabs;
    private int left, top, panelW, panelH, boxW, boxH, tabOffset, hit = -1;
    private long deleteArmedAt;
    private double grabX, grabY;
    private boolean searching, focusSearch, unfocus, dragging, moved, followCurrentTab = true;
    private String query = "";

    MemoScreen() {
        super(Component.literal("메모장"));
    }

    @Override
    protected void init() {
        parts.clear();
        offsets.clear();
        tabs.clear();
        unfocus = true;
        panelW = Math.min(260, width - 8);
        panelH = Math.min(190, height - 8);
        left = clamp(store.placed ? store.x : (width - panelW) / 2, width - panelW);
        top = clamp(store.placed ? store.y : (height - panelH) / 2, height - panelH);

        addButton("X", b -> onClose(), panelW - 18, 2, 16);
        addButton("설정", b -> openSettings(), panelW - 50, 2, 30);
        addButton("검색", b -> toggleSearch(), panelW - 82, 2, 30);

        int visible = Math.min(Math.max(1, (panelW - 82) / TAB_W), store.pages.size());
        previousTabs = addButton("<", b -> scrollTabs(-1), 2, TITLE_H + 1, 12);
        for (int i = 0; i < visible; i++) {
            int slot = i;
            tabs.add(addButton("", b -> select(tabOffset + slot), 16 + i * TAB_W, TITLE_H + 1, TAB_W - 2));
        }
        nextTabs = addButton(">", b -> scrollTabs(1), 16 + visible * TAB_W, TITLE_H + 1, 12);
        addButton("+", b -> addPage(), panelW - 50, TITLE_H + 1, 16).active = store.pages.size() < MemoStore.MAX_PAGES;
        deleteButton = addButton("삭제", b -> deletePage(), panelW - 32, TITLE_H + 1, 30);
        deleteArmedAt = 0;

        boxW = panelW - 14;
        boxH = panelH - BODY_Y - (searching ? 22 : 4);
        body = MultiLineEditBox.builder()
                .setX(left + 4).setY(top + BODY_Y)
                .setShowBackground(false)
                .setPlaceholder(Component.literal("여기를 클릭해 메모하세요"))
                .build(font(), boxW, boxH, Component.literal("메모 내용"));
        body.setValue(store.page().text);
        body.setScrollAmount(store.page().scroll);
        body.setValueListener(this::edited);
        track(body, 4, BODY_Y);

        searchBox = null;
        if (searching) {
            searchBox = new EditBox(font(), left + 4, top + panelH - 18, panelW - 96, 14, Component.literal("메모 검색"));
            searchBox.setMaxLength(50);
            searchBox.setHint(Component.literal("검색어"));
            searchBox.setValue(query);
            searchBox.setResponder(this::searchFor);
            track(searchBox, 4, panelH - 18);
            addButton("<", b -> step(-1), panelW - 36, panelH - 18, 16);
            addButton(">", b -> step(1), panelW - 19, panelH - 18, 16);
        }
        refreshTabs();
    }

    private Button addButton(String label, Button.OnPress press, int dx, int dy, int width) {
        return track(Buttons.create(label, press, left + dx, top + dy, width, 14), dx, dy);
    }

    private <T extends AbstractWidget> T track(T widget, int dx, int dy) {
        addRenderableWidget(widget);
        parts.add(widget);
        offsets.add(new int[] {dx, dy});
        return widget;
    }

    // ---- 페이지 ----

    private void edited(String text) {
        store.page().text = text;
        store.save(); // 타이머 없이 내용이 바뀔 때마다 저장
        refreshTabs();
        if (searching) findAll();
    }

    private void select(int index) {
        if (index < 0 || index >= store.pages.size()) return;
        followCurrentTab = true;
        if (index != store.current) {
            rememberScroll();
            store.current = index;
            double scroll = store.page().scroll;
            body.setValue(store.page().text);
            body.setScrollAmount(scroll);
            store.save();
        }
        refreshTabs();
    }

    private void addPage() {
        if (store.pages.size() >= MemoStore.MAX_PAGES) return;
        rememberScroll();
        store.pages.add(new MemoStore.Page("", 0));
        store.current = store.pages.size() - 1;
        store.save();
        followCurrentTab = true;
        rebuildWidgets();
    }

    /** 첫 클릭은 확인 대기, 3초 안에 다시 누르면 삭제. */
    private void deletePage() {
        long now = System.currentTimeMillis();
        if (now - deleteArmedAt > 3000) {
            deleteArmedAt = now;
            deleteButton.setMessage(Component.literal("확인?"));
            return;
        }
        if (store.pages.size() > 1) {
            store.pages.remove(store.current);
            store.current = Math.min(store.current, store.pages.size() - 1);
        } else {
            store.pages.set(0, new MemoStore.Page("", 0));
        }
        store.save();
        hit = -1;
        followCurrentTab = true;
        rebuildWidgets();
        if (searching) findAll();
    }

    private void scrollTabs(int direction) {
        tabOffset += direction;
        refreshTabs();
    }

    private void refreshTabs() {
        int slots = tabs.size();
        if (followCurrentTab) {
            if (store.current < tabOffset) tabOffset = store.current;
            if (store.current >= tabOffset + slots) tabOffset = store.current - slots + 1;
            followCurrentTab = false;
        }
        tabOffset = clamp(tabOffset, store.pages.size() - slots);
        for (int i = 0; i < slots; i++) {
            String first = store.pages.get(tabOffset + i).text.strip().split("\n", 2)[0];
            String label = first.isEmpty() ? "메모 " + (tabOffset + i + 1) : first;
            int end = Math.min(label.length(), 20);
            while (end > 0 && font().width(label.substring(0, end)) > TAB_W - 8) end--;
            tabs.get(i).setMessage(Component.literal(label.substring(0, end)));
        }
        previousTabs.active = tabOffset > 0;
        nextTabs.active = tabOffset + slots < store.pages.size();
    }

    private void rememberScroll() {
        if (body != null) store.page().scroll = body.scrollAmount();
    }

    // ---- 검색 ----

    private void toggleSearch() {
        rememberScroll();
        searching = !searching;
        focusSearch = searching;
        hits.clear();
        hit = -1;
        rebuildWidgets();
        if (searching) findAll();
    }

    private void searchFor(String text) {
        query = text;
        hit = -1;
        findAll();
        for (int i = 0; i < hits.size() && hit < 0; i++) {
            if (hits.get(i)[0] >= store.current) hit = i;
        }
        if (hit < 0 && !hits.isEmpty()) hit = 0;
        showHit();
    }

    private void findAll() {
        hits.clear();
        if (!query.isEmpty()) {
            for (int p = 0; p < store.pages.size(); p++) {
                String text = store.pages.get(p).text;
                for (int i = 0; i + query.length() <= text.length() && hits.size() < 500; i++) {
                    if (text.regionMatches(true, i, query, 0, query.length())) hits.add(new int[] {p, i});
                }
            }
        }
        if (hit >= hits.size()) hit = hits.size() - 1;
    }

    private void step(int direction) {
        if (hits.isEmpty()) return;
        hit = hit < 0 ? (direction > 0 ? 0 : hits.size() - 1) : Math.floorMod(hit + direction, hits.size());
        showHit();
    }

    private void showHit() {
        if (hit < 0 || hit >= hits.size()) return;
        int[] target = hits.get(hit);
        select(target[0]);
        body.setScrollAmount(Math.max(0, locate(target[1])[0] * LINE_H - boxH / 3));
    }

    /** 본문의 자동 줄바꿈을 따라 계산해 글자 위치의 {줄 번호, 가로 픽셀}을 구한다. */
    private int[] locate(int index) {
        String text = store.page().text;
        int max = boxW - 8, start = 0, space = -1;
        List<Integer> starts = new ArrayList<>(List.of(0));
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n') {
                starts.add(start = i + 1);
                space = -1;
            } else if (c == ' ') {
                space = i;
            } else if (i > start && font().width(text.substring(start, i + 1)) > max) {
                starts.add(start = space >= start ? space + 1 : i);
                space = -1;
            }
        }
        int line = 0;
        while (line + 1 < starts.size() && starts.get(line + 1) <= index) line++;
        return new int[] {line, font().width(text.substring(starts.get(line), index))};
    }

    // ---- 창 위치와 입력 ----

    private void openSettings() {
        rememberScroll();
        Minecraft.getInstance().gui.setScreen(new MemoSettingsScreen());
    }

    private void moveTo(int x, int y) {
        left = clamp(x, width - panelW);
        top = clamp(y, height - panelH);
        for (int i = 0; i < parts.size(); i++) {
            parts.get(i).setX(left + offsets.get(i)[0]);
            parts.get(i).setY(top + offsets.get(i)[1]);
        }
    }

    private void savePosition() {
        store.placed = true;
        store.x = left;
        store.y = top;
        store.save();
        moved = false;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        if (event.button() == Keys.LEFT_BUTTON && mx >= left && mx < left + panelW - 84
                && my >= top && my < top + TITLE_H) {
            dragging = true;
            moved = false;
            grabX = mx - left;
            grabY = my - top;
            setFocused(null);
            return true;
        }
        if (super.mouseClicked(event, doubleClick)) return true;
        setFocused(null);
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!dragging) return super.mouseDragged(event, dx, dy);
        int oldLeft = left, oldTop = top;
        moveTo((int) (event.x() - grabX), (int) (event.y() - grabY));
        moved |= left != oldLeft || top != oldTop;
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (!dragging) return super.mouseReleased(event);
        dragging = false;
        if (moved) savePosition(); // 옮기자마자 저장
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        GuiEventListener focused = getFocused();
        boolean inBody = focused == body;
        boolean inSearch = searching && focused == searchBox;
        int key = event.key();
        if (searching && key == Keys.ESCAPE) {
            toggleSearch();
            return true;
        }
        if (inSearch && (key == Keys.ENTER || key == Keys.NUMPAD_ENTER)) {
            step(1);
            return true;
        }
        if (!inBody && !inSearch) { // 글을 쓰는 중에는 글자 키를 가로채지 않는다
            if (MemoClient.searchKey.matches(event)) {
                if (searching) focusSearch = true;
                else toggleSearch();
                return true;
            }
            if (MemoClient.centerKey.matches(event)) {
                store.center();
                moveTo((width - panelW) / 2, (height - panelH) / 2);
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public void removed() {
        if (dragging && moved) savePosition();
        dragging = false;
        rememberScroll();
        store.save();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- 그리기 ----

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        // 게임 화면을 흐리게 하지 않는다
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        if (unfocus) {
            unfocus = false;
            setFocused(null);
        }
        // 검색 키 글자가 검색칸에 입력되지 않도록 다음 프레임에 포커스를 준다
        if (focusSearch && searchBox != null) {
            focusSearch = false;
            setFocused(searchBox);
        }
        rememberScroll();
        if (deleteArmedAt != 0 && System.currentTimeMillis() - deleteArmedAt > 3000) {
            deleteArmedAt = 0;
            deleteButton.setMessage(Component.literal("삭제"));
        }

        int alpha = (100 - store.transparency) * 255 / 100;
        g.fill(left, top, left + panelW, top + panelH, alpha << 24 | 0x15171E);
        g.fill(left, top, left + panelW, top + TITLE_H, alpha << 24 | 0x2B3040);
        g.fill(left + 2, top + BODY_Y - 1, left + panelW - 2, top + BODY_Y + boxH, alpha << 24);
        g.text(font(), "메모장  " + (store.current + 1) + "/" + store.pages.size(), left + 6, top + 5, 0xFFFFFFFF, true);
        super.extractRenderState(g);

        int slot = store.current - tabOffset;
        if (slot >= 0 && slot < tabs.size()) {
            int x = left + 16 + slot * TAB_W;
            g.fill(x, top + 33, x + TAB_W - 2, top + 35, 0xFFFFD75F);
        }
        if (searching) {
            String count = query.isEmpty() ? "" : hits.isEmpty() ? "결과 없음" : (hit + 1) + "/" + hits.size();
            g.text(font(), count, left + panelW - 88, top + panelH - 15, 0xFFFFD75F, true);
            highlightHit(g);
        }
        if (!store.error.isEmpty()) {
            g.text(font(), store.error, left + 6, top + BODY_Y + boxH - 10, 0xFFFF6B6B, true);
        }
    }

    private void highlightHit(GuiGraphicsExtractor g) {
        if (hit < 0 || hit >= hits.size() || hits.get(hit)[0] != store.current) return;
        int index = hits.get(hit)[1];
        String text = store.page().text;
        int end = Math.min(text.length(), index + query.length());
        if (index >= end) return;
        int[] at = locate(index);
        int y = top + BODY_Y + 4 + at[0] * LINE_H - (int) body.scrollAmount();
        if (y < top + BODY_Y || y + LINE_H > top + BODY_Y + boxH) return;
        int x = left + 8 + at[1];
        int right = Math.min(x + font().width(text.substring(index, end)) + 1, left + 4 + boxW);
        g.fill(x - 1, y - 1, right, y + LINE_H, 0x66FFD700);
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    private static int clamp(int value, int max) {
        return Math.max(0, Math.min(value, max));
    }
}
