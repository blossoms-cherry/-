package hf.ledger.memo;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** 메모 내용, 창 위치, 투명도, 마지막 페이지를 파일 하나에 저장한다. */
final class MemoStore {
    static final int MAX_PAGES = 20;

    static final class Page {
        String text;
        double scroll;

        Page(String text, double scroll) {
            this.text = text;
            this.scroll = scroll;
        }
    }

    private final Path file;
    private boolean blocked;
    final List<Page> pages = new ArrayList<>();
    int current;
    int transparency = 20;
    boolean placed;
    int x, y;
    String error = "";

    private MemoStore(Path file) {
        this.file = file;
    }

    static MemoStore load(Path file) {
        MemoStore store = new MemoStore(file);
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                Properties p = new Properties();
                p.load(reader);
                store.read(p);
            } catch (IOException | RuntimeException e) {
                store.keepBrokenFile();
            }
        }
        if (store.pages.isEmpty()) store.pages.add(new Page("", 0));
        store.current = Math.max(0, Math.min(store.current, store.pages.size() - 1));
        return store;
    }

    private void read(Properties p) {
        int count = Integer.parseInt(p.getProperty("pages", "0"));
        for (int i = 0; i < Math.min(count, 200); i++) {
            pages.add(new Page(p.getProperty("page." + i + ".text", ""),
                    Double.parseDouble(p.getProperty("page." + i + ".scroll", "0"))));
        }
        current = Integer.parseInt(p.getProperty("current", "0"));
        transparency = Math.max(0, Math.min(100, Integer.parseInt(p.getProperty("transparency", "20"))));
        placed = p.containsKey("x") && p.containsKey("y");
        if (placed) {
            x = Integer.parseInt(p.getProperty("x"));
            y = Integer.parseInt(p.getProperty("y"));
        }
    }

    /** 읽지 못한 파일은 덮어쓰지 않고 이름을 바꿔 남겨 둔다. */
    private void keepBrokenFile() {
        pages.clear();
        try {
            Files.move(file, file.resolveSibling(file.getFileName() + ".broken-" + System.currentTimeMillis()));
            error = "저장 파일이 손상되어 따로 보관했습니다";
        } catch (IOException e) {
            blocked = true;
            error = "저장 파일을 읽지 못해 저장을 멈췄습니다";
        }
    }

    Page page() {
        return pages.get(current);
    }

    void center() {
        placed = false;
        save();
    }

    void save() {
        if (blocked) return;
        Properties p = new Properties();
        p.setProperty("pages", Integer.toString(pages.size()));
        for (int i = 0; i < pages.size(); i++) {
            p.setProperty("page." + i + ".text", pages.get(i).text);
            p.setProperty("page." + i + ".scroll", Double.toString(pages.get(i).scroll));
        }
        p.setProperty("current", Integer.toString(current));
        p.setProperty("transparency", Integer.toString(transparency));
        if (placed) {
            p.setProperty("x", Integer.toString(x));
            p.setProperty("y", Integer.toString(y));
        }
        try {
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                p.store(writer, "HyperFarm Ledger memo");
            }
            try {
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            error = "";
        } catch (IOException e) {
            error = "메모 저장 실패";
            System.err.println("[HyperFarm Ledger] 메모 저장 실패: " + e);
        }
    }
}
