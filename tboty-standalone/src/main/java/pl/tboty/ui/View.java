package pl.tboty.ui;

import java.awt.AWTEvent;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.KeyboardFocusManager;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.io.InputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DocumentFilter;
import javax.swing.text.JTextComponent;

import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import pl.tboty.AfkHook;
import pl.tboty.Bots;
import pl.tboty.NameGen;
import pl.tboty.bot.Bot;
import pl.tboty.bot.Text;
import pl.tboty.panel.PanelServer;
import pl.tboty.proxy.ProxyEntry;
import pl.tboty.proxy.Proxies;

/**
 * Okno bota - przeniesione 1:1 z BotScreen moda (te same wymiary w "pikselach GUI", kolory i czcionka),
 * rysowane w Java2D. Bez przeglądarki i bez serwera www.
 */
final class View extends JPanel {
    // ===================== kolory z moda (Theme, ARGB) =====================
    static final int PANEL = -233827559, PANEL_SOLID = -15657959, HEAD_TOP = -14933455, HEAD_BOTTOM = -15591904, SUB = -15986924, FIELD = -16250354,
            ROW_HOVER = -15196630, ROW_SEL = -15063754, OUTLINE = -14275269, OUTLINE_HOVER = -12892839, ACCENT = -13643391, ACCENT_DARK = -14910899,
            GOLD = -865972, RED = -1090725, ORANGE = -878004, TEXT = -1512205, DIM = -7629657, FAINT = -10919566, OFF = -13288632, INK = -16379124,
            AFK = -11751600, ROLL = -7709450, WINDOW_MARK = -10696449, SELECTION = -1439868002, BG = -15329253;
    private static final float FS = 9f / 1.4f; // jak w MC: size 9 = wysokość linii (ascent-descent) Poppins
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss ").withZone(ZoneId.systemDefault());
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "TBoty-UI-akcje");
        t.setDaemon(true);
        return t;
    });
    private static final String[] TABS = {"Konsola", "GUI bota", "Proxy"};

    private final Map<Integer, Color> colors = new HashMap<>();
    private final Map<String, Float> widths = new HashMap<>();
    private final FontRenderContext frc = new FontRenderContext(null, true, true);
    private Font font;
    private Font bold;
    private Font fieldFont;

    double sc = 2;
    private int W;
    private int H;
    private Graphics2D g;
    private final Deque<Graphics2D> stack = new ArrayDeque<>();

    // stan okna (jak pola statyczne BotScreen)
    int tab;
    int sel;
    private boolean lastAll = true; // Enter = ostatnio użyty przycisk
    private boolean pickTarget; // "Do wybranego": czeka na kliknięcie kafelka bota
    private String pickText;
    private int scroll;
    private int mainScroll;
    private int tileScroll;
    private int proxyScroll;
    private int[] selA;
    private int[] selB;
    private boolean selecting;
    private long lastConsoleClick;
    private long copiedAt;
    private final List<String> history = new ArrayList<>();
    private int historyPos;
    private int lastSlot = -1;
    private long lastSlotClick;
    private int hoveredSlot = -1;
    private ItemStack hoverStack;
    private String pmsg;
    private int pmsgColor = ACCENT;
    private long pmsgAt;
    private long clearArmedAt;
    private long proxyReloadAt;
    private float mx = -1;
    private float my = -1;
    private Object tooltip;

    private record Hit(float x, float y, float w, float h, boolean on, Consumer<InputEvent> action) {
        boolean in(float px, float py) {
            return px >= this.x && px < this.x + this.w && py >= this.y && py < this.y + this.h;
        }
    }

    private record Hot(float x, float y, float w, float h, int slot, int kind) {
        boolean in(float px, float py) {
            return px >= this.x && px < this.x + this.w && py >= this.y && py < this.y + this.h;
        }
    }

    private record Tile(int x, int y, int w, int h, float s) {
        boolean in(float px, float py) {
            return px >= this.x && px < this.x + this.w && py >= this.y && py < this.y + this.h;
        }
    }

    private record Seg(String t, int c) {
    }

    private static final class WLine {
        final List<Seg> segs;
        final boolean start;
        final String plain;
        float[] off;

        WLine(List<Seg> segs, boolean start) {
            this.segs = segs;
            this.start = start;
            StringBuilder b = new StringBuilder();
            for (Seg s : segs) {
                b.append(s.t);
            }
            this.plain = b.toString();
        }
    }

    private static final class Cache {
        Bot bot;
        int version = -2;
        int width;
        List<WLine> lines = List.of();
    }

    private final List<Hit> hits = new ArrayList<>();
    private final List<Hot> hots = new ArrayList<>();
    private final Map<Integer, Cache> caches = new HashMap<>();
    private List<WLine> mainLines = List.of();
    private long mainSig = Long.MIN_VALUE;
    private int mainWidth;

    // bieżący układ
    private int ax, ay, aw, ah, tabsY;
    private List<Tile> tiles = List.of();
    private boolean tilesActive;
    private int tilesContent;
    private int tax, tay, taw, tah;
    private Tile main;
    private float[] con; // bx,by,bw,bh,sc,start,end,y0
    private List<WLine> conLines;
    private int[] proxyList; // left,right,listY,rows

    // pola tekstowe (class_342)
    private final Field fAddr;
    private final PwField fPw;
    private final Field fCount;
    private final Field fInput;
    private final Field fDelay;
    private final Map<Integer, Field> nickFields = new HashMap<>();

    View() {
        super(null);
        this.setBackground(new Color(BG, true));
        this.setFocusable(true);
        try (InputStream in = View.class.getResourceAsStream("/panel/poppins.ttf")) {
            Font base = Font.createFont(Font.TRUETYPE_FONT, in);
            this.font = base.deriveFont(FS);
            this.bold = base.deriveFont(Font.BOLD, FS);
        } catch (Exception e) {
            this.font = new Font(Font.SANS_SERIF, Font.PLAIN, 1).deriveFont(FS);
            this.bold = this.font.deriveFont(Font.BOLD);
        }
        this.fAddr = new Field("Adres serwera, np. localhost:25565", 128, null, debounce(v -> act("addr", "v", v), 400));
        this.fPw = new PwField(debounce(v -> act("settings", "password", v), 500));
        this.fPw.setToolTipText("Hasło do /register i /login (zapisywane w dane/easybot.txt)");
        this.fCount = new Field("", 3, Pattern.compile("\\d*"), debounce(v -> {
            if (!v.isEmpty()) {
                act("count", "n", String.valueOf(Math.max(1, Math.min(500, Integer.parseInt(v)))));
            }
        }, 400));
        this.fCount.setToolTipText("Ile botów ma wejść (1-500)");
        this.fDelay = new Field("", 3, Pattern.compile("\\d*"), debounce(v -> {
            if (!v.isEmpty()) {
                act("chatDelay", "v", v);
            }
        }, 400));
        this.fDelay.setToolTipText("Przerwa w sekundach między botami przy wysyłaniu \"Do wszystkich\" (0-600)");
        this.fInput = new Field("", 256, null, null);
        this.fInput.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    sendChat();
                    e.consume();
                } else if (e.getKeyCode() == KeyEvent.VK_UP) {
                    if (!history.isEmpty() && historyPos > 0) {
                        historyPos--;
                        fInput.setText(history.get(historyPos));
                    }
                    e.consume();
                } else if (e.getKeyCode() == KeyEvent.VK_DOWN) {
                    if (historyPos < history.size()) {
                        historyPos++;
                        fInput.setText(historyPos < history.size() ? history.get(historyPos) : "");
                    }
                    e.consume();
                }
            }
        });
        for (JTextField f : new JTextField[]{this.fAddr, this.fPw, this.fCount, this.fInput, this.fDelay}) {
            this.add(f);
        }
        MouseAdapter m = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                press(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                selecting = false;
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                move(e);
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                move(e);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                mx = my = -1;
                repaint();
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                wheel(e);
            }
        };
        this.addMouseListener(m);
        this.addMouseMotionListener(m);
        this.addMouseWheelListener(m);
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(this::key);
        new Timer(150, e -> {
            this.sync();
            this.repaint();
        }).start();
    }

    // ================================================================= pola tekstowe

    /** Fokus pola: w oknie Swing zwykły, w Minecrafcie (Embed) wirtualny. */
    void focusTo(Component c) {
        c.requestFocusInWindow();
        if (Embed.on) {
            Embed.focus(c);
        }
    }

    /** Zmiany czekające na zapis (debounce) - przy zamykaniu okna zapisujemy je od razu. */
    private final List<Runnable> pendingFlush = new ArrayList<>();

    private Consumer<String> debounce(Consumer<String> f, int ms) {
        String[] last = {null};
        Timer t = new Timer(ms, e -> f.accept(last[0]));
        t.setRepeats(false);
        this.pendingFlush.add(() -> {
            if (t.isRunning()) {
                t.stop();
                f.accept(last[0]);
            }
        });
        return v -> {
            last[0] = v;
            t.restart();
        };
    }

    /** Zapisz wszystko teraz (zamykanie okna / programu): wpisane zmiany + stan okna. */
    void flushAndSave() {
        for (Runnable r : this.pendingFlush) {
            r.run();
        }
        try {
            EXEC.submit(() -> {
            }).get(3, java.util.concurrent.TimeUnit.SECONDS); // poczekaj aż zmiany trafią do configu
        } catch (Exception ignored) {
        }
        Bots.save();
        this.saveUi();
    }

    private static java.nio.file.Path uiFile() {
        return pl.tboty.Paths.file("okno.txt");
    }

    /** Stan okna: zakładka, wybrany bot, historia komend (strzałki góra/dół), niewysłany tekst. */
    private void saveUi() {
        List<String> l = new ArrayList<>();
        l.add("tab=" + this.tab);
        l.add("sel=" + this.sel);
        l.add("all=" + (this.lastAll ? 1 : 0));
        l.add("input=" + this.fInput.getText().replace('\n', ' '));
        java.awt.Window w = SwingUtilities.getWindowAncestor(this);
        if (w instanceof java.awt.Frame f && (f.getExtendedState() & java.awt.Frame.MAXIMIZED_BOTH) == 0) {
            l.add("bounds=" + w.getX() + "," + w.getY() + "," + w.getWidth() + "," + w.getHeight());
        } else if (w instanceof java.awt.Frame) {
            l.add("maximized=1");
        }
        for (String h : this.history.subList(Math.max(0, this.history.size() - 100), this.history.size())) {
            l.add("h=" + h.replace('\n', ' '));
        }
        try {
            java.nio.file.Files.write(uiFile(), l, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    /** Wczytuje okno.txt; zwraca zapisane położenie okna (x,y,w,h) albo null, -1 = zmaksymalizowane. */
    int[] loadUi() {
        int[] bounds = null;
        try {
            java.nio.file.Path f = uiFile();
            if (!java.nio.file.Files.exists(f)) {
                return null;
            }
            for (String line : java.nio.file.Files.readAllLines(f, java.nio.charset.StandardCharsets.UTF_8)) {
                int eq = line.indexOf('=');
                if (eq < 0) {
                    continue;
                }
                String k = line.substring(0, eq), v = line.substring(eq + 1);
                try {
                    switch (k) {
                        case "tab" -> this.tab = Math.max(0, Math.min(2, Integer.parseInt(v)));
                        case "sel" -> this.sel = Math.max(0, Integer.parseInt(v));
                        case "all" -> this.lastAll = !v.equals("0");
                        case "input" -> this.fInput.setText(v);
                        case "h" -> this.history.add(v);
                        case "maximized" -> bounds = new int[]{-1};
                        case "bounds" -> {
                            String[] b = v.split(",");
                            bounds = new int[]{Integer.parseInt(b[0]), Integer.parseInt(b[1]), Integer.parseInt(b[2]), Integer.parseInt(b[3])};
                        }
                        default -> {
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
        this.historyPos = this.history.size();
        if (this.sel >= Math.max(1, Bots.count)) {
            this.sel = 0;
        }
        return bounds;
    }

    private final class Field extends JTextField {
        String placeholder;
        boolean syncing;

        Field(String placeholder, int max, Pattern allowed, Consumer<String> onChange) {
            this.placeholder = placeholder;
            View.this.style(this);
            ((AbstractDocument) this.getDocument()).setDocumentFilter(new Filter(max, allowed));
            if (onChange != null) {
                this.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
                    public void insertUpdate(javax.swing.event.DocumentEvent e) {
                        changed();
                    }

                    public void removeUpdate(javax.swing.event.DocumentEvent e) {
                        changed();
                    }

                    public void changedUpdate(javax.swing.event.DocumentEvent e) {
                    }

                    private void changed() {
                        if (!syncing) {
                            onChange.accept(getText());
                        }
                    }
                });
            }
        }

        void set(String v) {
            if (!this.getText().equals(v)) {
                this.syncing = true;
                this.setText(v);
                this.syncing = false;
            }
        }

        @Override
        protected void paintComponent(Graphics gr) {
            super.paintComponent(gr);
            View.this.placeholder(this, gr, this.placeholder, this.getText().isEmpty());
        }
    }

    private final class PwField extends JPasswordField {
        String placeholder = "hasło";
        boolean syncing;

        PwField(Consumer<String> onChange) {
            View.this.style(this);
            ((AbstractDocument) this.getDocument()).setDocumentFilter(new Filter(64, null));
            this.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
                public void insertUpdate(javax.swing.event.DocumentEvent e) {
                    changed();
                }

                public void removeUpdate(javax.swing.event.DocumentEvent e) {
                    changed();
                }

                public void changedUpdate(javax.swing.event.DocumentEvent e) {
                }

                private void changed() {
                    if (!syncing) {
                        onChange.accept(new String(getPassword()));
                    }
                }
            });
        }

        @Override
        protected void paintComponent(Graphics gr) {
            super.paintComponent(gr);
            View.this.placeholder(this, gr, this.placeholder, this.getPassword().length == 0);
        }
    }

    private static final class Filter extends DocumentFilter {
        private final int max;
        private final Pattern allowed;

        Filter(int max, Pattern allowed) {
            this.max = max;
            this.allowed = allowed;
        }

        private boolean ok(FilterBypass fb, int off, int len, String text) throws BadLocationException {
            String cur = fb.getDocument().getText(0, fb.getDocument().getLength());
            String next = cur.substring(0, off) + (text == null ? "" : text) + cur.substring(off + len);
            return next.length() <= this.max && (this.allowed == null || this.allowed.matcher(next).matches());
        }

        @Override
        public void insertString(FilterBypass fb, int off, String text, AttributeSet a) throws BadLocationException {
            if (this.ok(fb, off, 0, text)) {
                super.insertString(fb, off, text, a);
            } else {
                Toolkit.getDefaultToolkit().beep();
            }
        }

        @Override
        public void replace(FilterBypass fb, int off, int len, String text, AttributeSet a) throws BadLocationException {
            if (this.ok(fb, off, len, text)) {
                super.replace(fb, off, len, text, a);
            }
        }
    }

    private void style(JTextField f) {
        f.setOpaque(false);
        f.setBorder(null);
        f.setForeground(this.col(TEXT));
        f.setCaretColor(this.col(TEXT));
        f.setSelectionColor(this.col(SELECTION));
        f.setSelectedTextColor(Color.WHITE);
        f.setVisible(false);
        f.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                repaint();
            }

            @Override
            public void focusLost(FocusEvent e) {
                repaint();
            }
        });
    }

    private void placeholder(JTextComponent f, Graphics gr, String text, boolean empty) {
        if (!empty || text == null || text.isEmpty()) {
            return;
        }
        Graphics2D g2 = (Graphics2D) gr.create();
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setFont(f.getFont());
        g2.setColor(this.col(FAINT));
        java.awt.FontMetrics fm = g2.getFontMetrics();
        int y = (f.getHeight() - fm.getHeight()) / 2 + fm.getAscent();
        g2.drawString(text, 0, y);
        g2.dispose();
    }

    private void place(JTextField f, float x, float y, float w, boolean show) {
        if (!show) {
            if (f.isVisible()) {
                f.setVisible(false);
            }
            return;
        }
        if (f.getFont() != this.fieldFont) {
            f.setFont(this.fieldFont);
        }
        int bx = (int) Math.round(x * this.sc), by = (int) Math.round((y - 1) * this.sc);
        int bw = (int) Math.round(w * this.sc), bh = (int) Math.round(11 * this.sc);
        if (f.getX() != bx || f.getY() != by || f.getWidth() != bw || f.getHeight() != bh) {
            f.setBounds(bx, by, bw, bh);
        }
        if (!f.isVisible()) {
            f.setVisible(true);
        }
    }

    private Field nickField(int i) {
        return this.nickFields.computeIfAbsent(i, k -> {
            Field f = new Field("", 16, Pattern.compile("[A-Za-z0-9_]*"), debounce(v -> act("nick", "slot", String.valueOf(k), "v", v), 350));
            f.addFocusListener(new FocusAdapter() {
                @Override
                public void focusGained(FocusEvent e) {
                    selectBot(k);
                }
            });
            this.add(f);
            return f;
        });
    }

    /** Wartości z configu do pól, które nie są właśnie edytowane. */
    private void sync() {
        if (!this.fAddr.hasFocus()) {
            this.fAddr.set(Bots.address);
        }
        if (!this.fDelay.hasFocus()) {
            this.fDelay.set(String.valueOf(Bots.chatDelay));
        }
        if (!this.fCount.hasFocus()) {
            this.fCount.set(String.valueOf(Bots.count));
        }
        boolean hasPw = Bots.password != null && !Bots.password.isBlank();
        if (!this.fPw.hasFocus() && this.fPw.getPassword().length == 0) {
            this.fPw.placeholder = hasPw ? "••••••" : "hasło";
        }
        for (Map.Entry<Integer, Field> e : this.nickFields.entrySet()) {
            int i = e.getKey();
            if (i < Bots.count && !e.getValue().hasFocus()) {
                e.getValue().set(Bots.nicks[i] == null ? "" : Bots.nicks[i]);
            }
        }
    }

    // ================================================================= akcje

    private void act(String name, String... kv) {
        this.act(null, name, kv);
    }

    private void act(Consumer<String> done, String name, String... kv) {
        Map<String, String> p = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            p.put(kv[i], kv[i + 1]);
        }
        EXEC.execute(() -> {
            String m = PanelServer.act(name, p);
            SwingUtilities.invokeLater(() -> {
                if (done != null && m != null) {
                    done.accept(m);
                }
                this.repaint();
            });
        });
    }

    private static int count() {
        return Math.max(1, Math.min(Bots.count, Bots.MAX_BOTS));
    }

    private static Bot bot(int i) {
        return i >= 0 && i < Bots.MAX_BOTS ? Bots.bots[i] : null;
    }

    private static boolean online(int i) {
        Bot b = bot(i);
        return b != null && b.state() == Bot.State.PLAY;
    }

    private static boolean anyOnline() {
        return Bots.online() > 0;
    }

    private static boolean anyBusy() {
        for (int i = 0; i < count(); i++) {
            if (Bots.busy(i)) {
                return true;
            }
        }
        return false;
    }

    private static int stateColor(int i) {
        if (Bots.queued(i)) {
            return GOLD;
        }
        Bot b = bot(i);
        if (b == null) {
            return OFF;
        }
        return switch (b.state()) {
            case CONNECTING, LOGIN -> GOLD;
            case CONFIG -> ORANGE;
            case PLAY -> ACCENT;
            case OFFLINE -> RED;
        };
    }

    void selectBot(int i) {
        if (i != this.sel) {
            this.sel = i;
            this.scroll = 0;
            this.selA = this.selB = null;
            this.selecting = false;
        }
        this.repaint();
    }

    private void pick(int d) {
        this.selectBot(Math.floorMod(this.sel + d, count()));
    }

    private void launch() {
        this.act("launch");
        this.scroll = 0;
        this.selA = this.selB = null;
        this.focusTo(this.fInput);
    }

    /** Enter w polu czatu: jak ostatnio użyty przycisk. */
    private void sendChat() {
        if (count() > 1 && !this.lastAll) {
            this.sendPick();
        } else {
            this.sendAll();
        }
    }

    private void remember(String t) {
        if (this.history.isEmpty() || !this.history.get(this.history.size() - 1).equals(t)) {
            this.history.add(t);
        }
        this.historyPos = this.history.size();
        this.fInput.setText("");
        this.scroll = 0;
    }

    /** Do wszystkich: każdy bot online po kolei, co ustaloną przerwę. */
    private void sendAll() {
        String t = this.fInput.getText();
        if (t.isBlank()) {
            return;
        }
        this.pickTarget = false;
        this.lastAll = true;
        if (count() == 1) {
            if (!online(0)) {
                return;
            }
            this.act("say", "text", t, "all", "0", "slot", "0");
        } else {
            if (!anyOnline()) {
                return;
            }
            this.act("say", "text", t, "all", "1", "slot", String.valueOf(this.sel), "from", String.valueOf(this.sel));
        }
        this.remember(t);
    }

    /** Do wybranego: po kliknięciu czekamy na kliknięcie kafelka bota. */
    private void sendPick() {
        String t = this.fInput.getText();
        if (t.isBlank()) {
            return;
        }
        this.lastAll = false;
        this.pickTarget = !this.pickTarget;
        this.pickText = t;
        this.repaint();
    }

    private void sendTo(int i) {
        String t = this.pickText != null ? this.pickText : this.fInput.getText();
        this.pickTarget = false;
        this.pickText = null;
        if (t == null || t.isBlank()) {
            return;
        }
        if (!online(i)) {
            this.say("Ten bot nie jest online - nic nie wysłano", ORANGE);
            return;
        }
        this.act("say", "text", t, "all", "0", "slot", String.valueOf(i));
        if (this.fInput.getText().equals(t)) {
            this.remember(t);
        }
    }

    void setTab(int i) {
        this.tab = i;
        this.selA = this.selB = null;
        this.repaint();
    }

    private void say(String m, int c) {
        this.pmsg = m;
        this.pmsgColor = c;
        this.pmsgAt = System.currentTimeMillis();
        this.repaint();
    }

    private void proxyAct(String name, String... kv) {
        this.act(m -> {
            if (m.startsWith("!")) {
                this.say(m.substring(1), RED);
            } else if (m.startsWith("~")) {
                this.say(m.substring(1), ORANGE);
            } else if (!m.isEmpty()) {
                this.say(m, name.equals("proxyOpen") ? DIM : ACCENT);
            }
        }, name, kv);
    }

    // ================================================================= rysowanie - prymitywy (Draw z moda)

    private Color col(int v) {
        return this.colors.computeIfAbsent(v, k -> new Color(k, true));
    }

    float tw(String s) {
        Float v = this.widths.get(s);
        if (v == null) {
            v = (float) this.font.getStringBounds(s, this.frc).getWidth();
            if (this.widths.size() > 20000) {
                this.widths.clear();
            }
            this.widths.put(s, v);
        }
        return v;
    }

    private void fill(float x1, float y1, float x2, float y2, int c) {
        this.g.setColor(this.col(c));
        this.g.fill(new Rectangle2D.Float(x1, y1, x2 - x1, y2 - y1));
    }

    private void rect(float x, float y, float w, float h, int c) {
        this.fill(x + 1, y, x + w - 1, y + h, c);
        this.fill(x, y + 1, x + 1, y + h - 1, c);
        this.fill(x + w - 1, y + 1, x + w, y + h - 1, c);
    }

    private void box(float x, float y, float w, float h, int f, int o) {
        this.rect(x, y, w, h, o);
        this.fill(x + 1, y + 1, x + w - 1, y + h - 1, f);
    }

    private void shadow(float x, float y, float w, float h) {
        this.rect(x - 3, y - 3, w + 6, h + 6, 402653184);
        this.rect(x - 2, y - 2, w + 4, h + 4, 671088640);
        this.rect(x - 1, y - 1, w + 2, h + 2, 1073741824);
    }

    private void text(String s, float x, float y, int c) {
        this.text(s, x, y, c, false);
    }

    private void text(String s, float x, float y, int c, boolean b) {
        this.g.setFont(b ? this.bold : this.font);
        this.g.setColor(this.col(c));
        this.g.drawString(s, x, y + 7.75f);
    }

    private String trim(String s, float w) {
        if (w <= 0) {
            return "";
        }
        if (this.tw(s) <= w) {
            return s;
        }
        float e = this.tw("…");
        int lo = 0, hi = s.length();
        while (lo < hi) {
            int m = (lo + hi + 1) >> 1;
            if (this.tw(s.substring(0, m)) <= w - e) {
                lo = m;
            } else {
                hi = m - 1;
            }
        }
        return s.substring(0, lo) + "…";
    }

    private void center(String a, String b, float x, float y, float w, float h) {
        this.text(a, x + (w - this.tw(a)) / 2, y + h / 2 - 10, DIM);
        this.text(b, x + (w - this.tw(b)) / 2, y + h / 2 + 2, FAINT);
    }

    private void push() {
        this.stack.push(this.g);
        this.g = (Graphics2D) this.g.create();
    }

    private void pop() {
        this.g.dispose();
        this.g = this.stack.pop();
    }

    private void clip(float x, float y, float w, float h) {
        this.push();
        this.g.clip(new Rectangle2D.Float(x, y, w, h));
    }

    private static int lighten(int c) {
        return Icons.mix(c, -1, .2);
    }

    private boolean over(float x, float y, float w, float h) {
        return this.mx >= x && this.mx < x + w && this.my >= y && this.my < y + h;
    }

    /** PillButton z moda. */
    private void button(float x, float y, float w, float h, String label, int color, boolean filled, boolean enabled, Consumer<InputEvent> action, String tip) {
        boolean hover = enabled && this.over(x, y, w, h);
        if (enabled) {
            if (filled) {
                this.box(x, y, w, h, hover ? lighten(color) : color, hover ? lighten(color) : color);
            } else {
                this.box(x, y, w, h, hover ? Icons.mix(SUB, color, .18) : SUB, hover ? color : Icons.mix(OUTLINE, color, .45));
            }
            this.text(label, x + (w - this.tw(label)) / 2, y + (h - 8) / 2, filled ? INK : hover ? lighten(color) : color);
        } else {
            this.box(x, y, w, h, PANEL_SOLID, OUTLINE);
            this.text(label, x + (w - this.tw(label)) / 2, y + (h - 8) / 2, FAINT);
        }
        this.hits.add(new Hit(x, y, w, h, enabled, action));
        if (tip != null && this.over(x, y, w, h)) {
            this.tooltip = tip;
        }
    }

    private void button(float x, float y, float w, float h, String label, int color, boolean filled, boolean enabled, Runnable action) {
        this.button(x, y, w, h, label, color, filled, enabled, e -> action.run(), null);
    }

    // ================================================================= rysowanie - okno

    @Override
    protected void paintComponent(Graphics gr) {
        super.paintComponent(gr);
        double s = Math.max(1, Math.min(5, Math.min(this.getWidth() / 520.0, this.getHeight() / 330.0)));
        if (s != this.sc || this.fieldFont == null) {
            this.sc = s;
            this.fieldFont = this.font.deriveFont((float) (FS * s));
        }
        this.W = (int) (this.getWidth() / this.sc);
        this.H = (int) (this.getHeight() / this.sc);
        this.g = (Graphics2D) gr.create();
        try {
            this.g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            this.g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            this.g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            this.g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            this.g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            this.g.scale(this.sc, this.sc);
            this.render();
        } catch (Throwable t) {
            t.printStackTrace();
        } finally {
            this.g.dispose();
            this.stack.clear();
        }
    }

    private void render() {
        this.hits.clear();
        this.tooltip = null;
        this.hoveredSlot = -1;
        this.hoverStack = null;
        if (this.sel >= count()) {
            this.sel = 0;
        }
        this.fill(0, 0, this.W + 1, this.H + 1, BG);
        int pw = this.W - 16, ph = this.H - 16, px = 8, py = 8;
        int rowY = py + 38;
        this.tabsY = rowY + 26;
        this.ax = px + 8;
        this.ay = this.tabsY + 16;
        this.aw = pw - 16;
        this.ah = py + ph - 8 - this.ay;
        this.shadow(px, py, pw, ph);
        this.box(px, py, pw, ph, PANEL, OUTLINE);
        this.g.setPaint(new GradientPaint(0, py + 1, this.col(HEAD_TOP), 0, py + 30, this.col(HEAD_BOTTOM)));
        this.g.fill(new Rectangle2D.Float(px + 1, py + 1, pw - 2, 29));
        this.fill(px + 1, py + 30, px + pw - 1, py + 31, OUTLINE);
        this.text("TBoty", px + 10, py + 11, TEXT, true);
        float titleEnd = px + 10 + (float) this.bold.getStringBounds("TBoty", this.frc).getWidth() + 6;
        this.button(px + pw - 8 - 16, py + 8, 16, 14, "×", RED, false, true, e -> this.quit(), "Zakończ TBoty (rozłącza wszystkie boty)");
        float statusX = this.status(px + pw - 8 - 16 - 6, py);
        String addr = Bots.address == null ? "" : Bots.address;
        this.text(this.trim("· " + (addr.isBlank() ? "brak adresu" : addr), statusX - 16 - titleEnd), titleEnd, py + 11, DIM);

        // rząd: adres | hasło | losuj | boty | afk | wyślij | rozłącz | wyczyść  (Layout.compute + pole hasła)
        int left = px + 8, right = px + pw - 8, gap = 6, losW = 72, pwW = 96;
        String losLabel = "Losuj nazwy";
        int wClear = 44, wDisc = 46, wSend = 52, afkW = 32;
        if (pw - 16 < wClear + wDisc + wSend + afkW + 60 + losW + pwW + 7 * gap + 80) {
            gap = 3;
            losW = 38;
            losLabel = "Losuj";
            pwW = 70;
        }
        int x2 = right - wClear, x3 = x2 - gap - wDisc, x4 = x3 - gap - wSend, afkX = x4 - gap - afkW, countX = afkX - gap - 60;
        int losX = countX - gap - losW, pwX = losX - gap - pwW, addrW = Math.max(14, pwX - gap - left);
        this.box(left, rowY, addrW, 20, FIELD, this.fAddr.hasFocus() ? ACCENT_DARK : OUTLINE);
        this.place(this.fAddr, px + 14, rowY + 6, addrW - 12, true);
        boolean hasPw = Bots.password != null && !Bots.password.isBlank();
        this.box(pwX, rowY, pwW, 20, FIELD, this.fPw.hasFocus() ? ACCENT_DARK : hasPw ? OUTLINE : Icons.mix(OUTLINE, ORANGE, .5));
        this.text("Hasło:", pwX + 6, rowY + 6, DIM);
        float pwl = this.tw("Hasło:") + 10;
        this.place(this.fPw, pwX + pwl, rowY + 6, pwW - pwl - 5, true);
        this.button(losX, rowY + 2, losW, 16, losLabel, ROLL, true, NameGen.canRoll(), () -> this.act("rollNicks"));
        this.box(countX, rowY, 60, 20, FIELD, this.fCount.hasFocus() ? ACCENT_DARK : OUTLINE);
        this.text("Boty:", countX + 6, rowY + 6, DIM);
        this.place(this.fCount, countX + 34, rowY + 6, 22, true);
        boolean afk = AfkHook.on();
        this.button(afkX, rowY + 2, afkW, 16, "AFK", AFK, afk, true, e -> this.act("afk"),
                (afk ? "Auto AFK: WŁĄCZONE" : "Auto AFK: wyłączone") + "\nKażdy bot po wejściu na serwer wpisze /afk i kliknie gwiazdę Netheru.\nKliknij, żeby "
                        + (afk ? "wyłączyć." : "włączyć."));
        this.button(x4, rowY + 2, wSend, 16, "Wyślij", ACCENT, true, Bots.canLaunch(), this::launch);
        this.button(x3, rowY + 2, wDisc, 16, "Rozłącz", RED, true, anyBusy(), () -> this.act("stopAll"));
        this.button(x2, rowY + 2, wClear, 16, "Wyczyść", DIM, false, this.tab == 0, () -> {
            this.act("clearAll");
            this.scroll = 0;
            this.selA = this.selB = null;
        });
        this.tabs();
        this.con = null;
        if (this.tab == 0) {
            this.consoleTab(px, py, pw, ph);
        } else {
            this.place(this.fInput, 0, 0, 0, false);
            this.place(this.fDelay, 0, 0, 0, false);
            this.pickTarget = false;
            this.tiles = List.of();
            this.main = null;
            for (Field f : this.nickFields.values()) {
                this.place(f, 0, 0, 0, false);
            }
            if (this.tab == 1) {
                this.guiTab();
            } else {
                this.proxyTab();
            }
        }
        if (this.tooltip != null) {
            this.drawTooltip();
        }
    }

    private float status(float right, int py) {
        int c = count();
        Bot bot = bot(this.sel);
        Bot.State st = bot == null ? Bot.State.OFFLINE : bot.state();
        String label = bot == null ? (Bots.queued(this.sel) ? "W kolejce" : "Brak bota") : st.label;
        if (bot != null && st == Bot.State.PLAY) {
            long s = bot.onlineMillis() / 1000L;
            label += String.format(Locale.ROOT, " · %d:%02d", s / 60L, s % 60L);
            String pos = bot.position();
            if (pos != null) {
                label += " · " + pos;
            }
        }
        if (c > 1) {
            label = "Online " + Bots.online() + "/" + c + " · " + (this.sel + 1) + ": " + label;
        }
        float x = right - this.tw(label);
        this.text(label, x, py + 11, st == Bot.State.OFFLINE ? DIM : TEXT);
        this.rect(x - 10, py + 11, 6, 7, stateColor(this.sel));
        return x - 10;
    }

    private float tabX(int i) {
        if (i == 2) {
            return this.tabX(1) + this.tw(TABS[1]) + 16;
        }
        return i == 0 ? this.ax : this.ax + this.tw("Konsola") + 16;
    }

    private boolean inTab(int i, float x, float y) {
        float t = this.tabX(i);
        return x >= t - 2 && x < t + this.tw(TABS[i]) + 12 && y >= this.tabsY && y < this.tabsY + 14;
    }

    private void tabs() {
        Bot b = bot(this.sel);
        boolean windowOpen = b != null && b.state() == Bot.State.PLAY && b.inventory().window() != null;
        for (int i = 0; i < 3; i++) {
            float x = this.tabX(i);
            boolean on = this.tab == i, hover = this.inTab(i, this.mx, this.my);
            this.text(TABS[i], x, this.tabsY + 3, on ? TEXT : hover ? lighten(DIM) : DIM);
            float w = this.tw(TABS[i]);
            if (i == 1 && windowOpen) {
                this.rect(x + w + 4, this.tabsY + 4, 5, 6, WINDOW_MARK);
            }
            if (on) {
                this.fill(x, this.tabsY + 13, x + w, this.tabsY + 15, ACCENT);
            }
        }
        this.fill(this.ax, this.tabsY + 15, this.ax + this.aw, this.tabsY + 16, OUTLINE);
        float leftEnd = this.tabX(2) + this.tw("Proxy") + 12;
        int c = count();
        if (c > 1) {
            float pX = this.tabX(2) + this.tw("Proxy") + 24;
            this.button(pX, this.tabsY, 14, 12, "<", DIM, false, true, () -> this.pick(-1));
            this.button(pX + 18 + 96, this.tabsY, 14, 12, ">", DIM, false, true, () -> this.pick(1));
            String nk = Bots.nicks[this.sel] != null && !Bots.nicks[this.sel].isEmpty() ? Bots.nicks[this.sel] : "Bot " + (this.sel + 1);
            String n = this.trim((this.sel + 1) + ". " + nk, 90);
            this.text(n, pX + 18 + (92 - this.tw(n)) / 2, this.tabsY + 2, TEXT);
            leftEnd = pX + 18 + 96 + 14 + 10;
        }
        String right = null;
        int color = FAINT;
        String problem = Bots.problem();
        boolean typed = Bots.nicks[0] != null && !Bots.nicks[0].isEmpty() || c > 1;
        int waiting = pl.tboty.panel.PanelServer.chatWaiting();
        if (this.pickTarget && this.tab == 0) {
            right = "Kliknij kafelek bota · Esc - anuluj";
            color = ORANGE;
        } else if (waiting > 0 && this.tab == 0) {
            right = "W kolejce: " + waiting + " (co " + Bots.chatDelay + " s) · !stop anuluje";
            color = GOLD;
        } else if (problem != null && typed && Bots.hasIdle()) {
            right = problem;
            color = ORANGE;
        } else if (System.currentTimeMillis() - this.copiedAt < 1500L) {
            right = "Skopiowano do schowka";
            color = ACCENT;
        } else if (this.tab == 0 && this.hasSelection()) {
            right = "Ctrl+C lub PPM - kopiuj";
        } else if (this.tab == 1 && online(this.sel)) {
            right = "Shift - szybkie przenoszenie · 1-9 - zamiana · Q - wyrzuć";
        } else if (this.tab == 0 && c > 1) {
            right = "Kliknij konsolę, żeby wybrać bota";
        }
        float rightEnd = this.ax + this.aw;
        if (this.tab == 0) {
            float iw = this.tw("Nicki z moda") + 14;
            rightEnd -= iw + 8;
            this.button(this.ax + this.aw - iw, this.tabsY, iw, 12, "Nicki z moda", ROLL, false, true, e -> this.modImport(),
                    "Przenieś nicki z moda (.minecraft\\config\\easybot.txt) do TBoty.\nHasło, adres i proxy zostają bez zmian.");
        }
        if (right != null) {
            right = this.trim(right, rightEnd - leftEnd);
            this.text(right, rightEnd - this.tw(right), this.tabsY + 3, color);
        }
    }

    /** Import nicków z moda: sam szuka configu, a jak nie znajdzie - okno wyboru pliku. */
    private void modImport() {
        EXEC.execute(() -> {
            java.nio.file.Path cfg = pl.tboty.ModImport.findAuto();
            SwingUtilities.invokeLater(() -> {
                java.nio.file.Path f = cfg;
                if (f == null) {
                    javax.swing.JFileChooser ch = new javax.swing.JFileChooser();
                    String appdata = System.getenv("APPDATA");
                    java.io.File start = new java.io.File(appdata == null ? System.getProperty("user.home") : appdata + "\\.minecraft\\config");
                    if (start.isDirectory()) {
                        ch.setCurrentDirectory(start);
                    }
                    ch.setDialogTitle("Nie znalazłem configu moda - wskaż plik easybot.txt (folder .minecraft\\config)");
                    if (ch.showOpenDialog(this) != javax.swing.JFileChooser.APPROVE_OPTION) {
                        return;
                    }
                    f = ch.getSelectedFile().toPath();
                    if (java.nio.file.Files.isDirectory(f)) {
                        f = f.resolve("easybot.txt");
                    }
                }
                java.nio.file.Path use = f;
                EXEC.execute(() -> {
                    String msg;
                    try {
                        msg = "Plik moda: " + use + "\n\n" + String.join("\n", pl.tboty.ModImport.run(use));
                    } catch (Throwable t) {
                        msg = "Błąd importu: " + t;
                    }
                    String m = msg;
                    SwingUtilities.invokeLater(() -> {
                        JOptionPane.showMessageDialog(this, m, "TBoty - nicki z moda", JOptionPane.INFORMATION_MESSAGE);
                        this.repaint();
                    });
                });
            });
        });
    }

    // ----------------------------------------------------------------- Konsola

    private static int bestCols(int n, int w, int h) {
        int best = 1;
        double score = -1;
        for (int c = 1; c <= n; c++) {
            int r = (n + c - 1) / c;
            double cw = (double) (w - (c - 1) * 4) / c, ch = (double) (h - (r - 1) * 4) / r;
            double s = Math.min(cw, ch * 2.6);
            if (s > score) {
                score = s;
                best = c;
            }
        }
        return best;
    }

    private void layoutTiles(int x, int y, int w, int h) {
        int n = count();
        List<Tile> out = new ArrayList<>(n);
        this.tax = x;
        this.tay = y;
        this.taw = w;
        this.tah = h;
        if (n <= 4) {
            this.tilesActive = false;
            this.tileScroll = 0;
            int cols = bestCols(n, w, h), rows = Math.max(1, (n + cols - 1) / cols);
            int tw = (w - (cols - 1) * 4) / cols, th = (h - (rows - 1) * 4) / rows;
            float s = tw >= 200 && th >= 70 ? 1f : .5f;
            for (int i = 0; i < n; i++) {
                out.add(new Tile(x + i % cols * (tw + 4), y + i / cols * (th + 4), tw, th, s));
            }
        } else {
            this.tilesActive = true;
            int w2 = w - 5, cols = bestCols(12, w2, h), rows = (12 + cols - 1) / cols;
            int tw = (w2 - (cols - 1) * 4) / cols, th = (h - (rows - 1) * 4) / rows;
            int tr = (n + cols - 1) / cols;
            this.tilesContent = tr * th + (tr - 1) * 4;
            this.tileScroll = Math.max(0, Math.min(this.tileScroll, Math.max(0, this.tilesContent - h)));
            float s = tw >= 200 && th >= 70 ? 1f : .5f;
            for (int i = 0; i < n; i++) {
                out.add(new Tile(x + i % cols * (tw + 4), y - this.tileScroll + i / cols * (th + 4), tw, th, s));
            }
        }
        this.tiles = out;
    }

    private boolean inArea(float x, float y) {
        return x >= this.tax && x < this.tax + this.taw && y >= this.tay && y < this.tay + this.tah;
    }

    private int tileAt(float x, float y) {
        if (this.tilesActive && !this.inArea(x, y)) {
            return -1;
        }
        for (int i = 0; i < this.tiles.size(); i++) {
            if (this.tiles.get(i).in(x, y)) {
                return i;
            }
        }
        return -1;
    }

    private void consoleTab(int px, int py, int pw, int ph) {
        int n = count();
        int inputY = py + ph - 8 - 20, allW = 78, pickW = 70, delayW = 76;
        int inputW = n > 1 ? this.aw - (delayW + allW + pickW + 3 * 6) - 6 : this.aw - 80;
        int area = this.ah - 26;
        this.main = null;
        if (n > 1) {
            int mh = Math.max(60, Math.min(130, (int) (area * .38)));
            area -= mh + 4;
            this.main = new Tile(this.ax, this.ay + area + 4, this.aw, mh, mh >= 90 ? 1f : .5f);
        }
        this.layoutTiles(this.ax, this.ay, this.aw, area);
        for (int i = 0; i < this.tiles.size(); i++) {
            this.drawTile(i);
        }
        for (Map.Entry<Integer, Field> e : this.nickFields.entrySet()) {
            if (e.getKey() >= n) {
                this.place(e.getValue(), 0, 0, 0, false);
            }
        }
        if (this.tilesActive && this.tilesContent > this.tah) {
            int sx = this.tax + this.taw - 3;
            this.fill(sx, this.tay, sx + 3, this.tay + this.tah, 1090519039);
            float th = Math.max(16, (float) this.tah * this.tah / this.tilesContent);
            float ty = this.tay + (int) ((this.tah - th) * this.tileScroll / Math.max(1, this.tilesContent - this.tah));
            this.fill(sx, ty, sx + 3, ty + th, -1056964609);
        }
        if (this.main != null) {
            this.mainWindow();
        }
        this.box(px + 8, inputY, inputW, 20, FIELD, this.fInput.hasFocus() ? ACCENT_DARK : OUTLINE);
        this.fInput.placeholder = n > 1 ? "Komenda lub wiadomość" : "Napisz jako bot albo wpisz /komendę i Enter";
        this.place(this.fInput, px + 14, inputY + 6, inputW - 12, true);
        boolean typed = !this.fInput.getText().isBlank();
        if (n > 1) {
            float x = this.ax + inputW + 6;
            this.box(x, inputY, delayW, 20, FIELD, this.fDelay.hasFocus() ? ACCENT_DARK : OUTLINE);
            this.text("Przerwa:", x + 5, inputY + 6, DIM);
            float dl = this.tw("Przerwa:") + 8;
            this.place(this.fDelay, x + dl, inputY + 6, delayW - dl - 12, true);
            this.text("s", x + delayW - 9, inputY + 6, DIM);
            x += delayW + 6;
            this.button(x, inputY, allW, 20, "Do wszystkich", GOLD, true, typed && anyOnline(), e -> this.sendAll(),
                    "Wysyła do wszystkich botów online po kolei, zaczynając od zaznaczonego\n(zielonego) bota " + (this.sel + 1) + ", co " + Bots.chatDelay + " s (pole Przerwa). !stop anuluje.");
            x += allW + 6;
            this.button(x, inputY, pickW, 20, this.pickTarget ? "Kliknij bota" : "Do wybranego", ORANGE, this.pickTarget, typed || this.pickTarget, e -> this.sendPick(),
                    "Kliknij, a potem kliknij kafelek bota,\nktóry ma wysłać tę wiadomość / komendę.");
        } else {
            this.place(this.fDelay, 0, 0, 0, false);
            this.button(px + pw - 8 - 74, inputY, 74, 20, "Wyślij", ACCENT, true, typed && online(0), e -> this.sendAll(), null);
        }

    }

    private void drawTile(int i) {
        Tile t = this.tiles.get(i);
        boolean visible = !this.tilesActive || t.y + t.h > this.tay && t.y < this.tay + this.tah;
        Field field = this.nickField(i);
        int fy = t.y + 4;
        boolean showField = !this.tilesActive || fy >= this.tay && fy + 10 <= this.tay + this.tah;
        this.place(field, t.x + 5, fy, Math.max(8, t.w - 22), visible && showField);
        if (!visible) {
            return;
        }
        Bot bot = bot(i);
        boolean isSel = i == this.sel;
        boolean hover = (!this.tilesActive || this.inArea(this.mx, this.my)) && t.in(this.mx, this.my);
        if (this.tilesActive) {
            this.clip(this.tax, this.tay, this.taw, this.tah);
        }
        this.box(t.x, t.y, t.w, t.h, FIELD, this.pickTarget && hover ? ORANGE : isSel && count() > 1 ? ACCENT_DARK : field.hasFocus() ? ACCENT_DARK : hover ? OUTLINE_HOVER : OUTLINE);
        this.fill(t.x + 1, t.y + 15, t.x + t.w - 1, t.y + 16, OUTLINE);
        this.rect(t.x + t.w - 12, t.y + 5, 6, 7, stateColor(i));
        field.placeholder = count() > 1 ? "Nick " + (i + 1) : "Nick bota";
        int bx = t.x + 1, by = t.y + 16, bw = t.w - 2, bh = t.h - 16 - 1;
        if (bot == null) {
            if (count() == 1) {
                String a = Bots.address == null || Bots.address.isBlank() ? "podany serwer" : Bots.address;
                this.center("Wpisz nick i kliknij „Wyślij bota”.", "Bot wejdzie na " + a + ", a tutaj zobaczysz wszystko, co się z nim dzieje.", bx, by, bw, bh);
            } else {
                this.push();
                this.g.translate(bx + 4, by + 4);
                this.g.scale(t.s, t.s);
                this.text(Bots.queued(i) ? "W kolejce..." : "Nie wysłany", 0, 0, FAINT);
                this.pop();
            }
        } else {
            float s = t.s;
            int innerW = (int) ((t.w - 2) / s) - (s < 1 ? 8 : 14);
            List<WLine> lines = this.tileLines(i, bot, innerW, isSel);
            int lw = (int) (bw / s), lh = (int) (bh / s), pad = s < 1 ? 3 : 4, vis = Math.max(1, (lh - pad * 2) / 10);
            if (isSel) {
                this.scroll = Math.max(0, Math.min(this.scroll, Math.max(0, lines.size() - vis)));
            }
            int off = isSel ? Math.min(this.scroll, Math.max(0, lines.size() - vis)) : 0;
            int end = lines.size() - off, start = Math.max(0, end - vis);
            this.clip(bx, by, bw, bh);
            this.g.translate(bx, by);
            this.g.scale(s, s);
            this.g.translate(-bx, -by);
            float y = by + pad + (vis - (end - start)) * 10;
            if (isSel) {
                this.con = new float[]{bx, by, bw, bh, s, start, end, y};
                this.conLines = lines;
            }
            int[] a = null, b = null;
            if (isSel && this.hasSelection()) {
                boolean sw = this.selA[0] > this.selB[0] || this.selA[0] == this.selB[0] && this.selA[1] > this.selB[1];
                a = sw ? this.selB : this.selA;
                b = sw ? this.selA : this.selB;
            }
            for (int k = start; k < end; k++) {
                WLine l = lines.get(k);
                if (a != null && k >= a[0] && k <= b[0]) {
                    float[] o = this.offsets(l);
                    int from = k == a[0] ? a[1] : 0, to = k == b[0] ? b[1] : o.length - 1;
                    float x0 = bx + 4 + o[Math.min(from, o.length - 1)], x1 = bx + 4 + o[Math.min(to, o.length - 1)] + (k < b[0] ? 3 : 0);
                    if (x1 > x0) {
                        this.fill(x0, y - 1, x1, y + 9, SELECTION);
                    }
                }
                this.drawLine(l, bx + 4, y);
                y += 10;
            }
            if (lines.size() > vis) {
                float trackH = lh - 4, thumbH = Math.max(12, trackH * vis / lines.size());
                int max = Math.max(1, lines.size() - vis);
                float ty = by + 2 + (trackH - thumbH) * (max - off) / max;
                this.fill(bx + lw - 4, ty, bx + lw - 2, ty + thumbH, off > 0 ? DIM : OUTLINE_HOVER);
            }
            this.pop();
        }
        if (this.tilesActive) {
            this.pop();
        }
    }

    private void drawLine(WLine l, float x, float y) {
        float cx = x;
        for (Seg s : l.segs) {
            this.text(s.t, cx, y, s.c);
            cx += this.tw(s.t);
        }
    }

    private float[] offsets(WLine l) {
        if (l.off == null) {
            int[] cps = l.plain.codePoints().toArray();
            float[] o = new float[cps.length + 1];
            StringBuilder acc = new StringBuilder();
            for (int i = 0; i < cps.length; i++) {
                acc.appendCodePoint(cps[i]);
                o[i + 1] = this.tw(acc.toString());
            }
            l.off = o;
        }
        return l.off;
    }

    private List<WLine> tileLines(int i, Bot bot, int innerW, boolean isSel) {
        Cache c = this.caches.computeIfAbsent(i, k -> new Cache());
        if (bot != c.bot || bot.version() != c.version || innerW != c.width) {
            int before = c.lines.size();
            if (isSel && (bot != c.bot || innerW != c.width)) {
                this.selA = this.selB = null;
            }
            c.bot = bot;
            c.version = bot.version();
            c.width = innerW;
            List<WLine> out = new ArrayList<>();
            List<Bot.Line> lines = bot.lines();
            for (int j = isSel ? 0 : Math.max(0, lines.size() - 80); j < lines.size(); j++) {
                Bot.Line l = lines.get(j);
                for (String part : l.text().split("\n", -1)) {
                    out.addAll(this.wrap(List.of(new Seg(TIME.format(Instant.ofEpochMilli(l.time())), FAINT), new Seg(part, TEXT)), Math.max(20, innerW)));
                }
            }
            c.lines = out;
            if (isSel) {
                if (out.size() < before) {
                    this.selA = this.selB = null;
                }
                if (this.scroll > 0 && !this.selecting) {
                    this.scroll = Math.max(0, this.scroll + out.size() - before);
                }
            }
        } else if (isSel && c.lines.size() < Math.min(c.bot.lines().size(), 1000) && c.version == bot.version()) {
            // kafelek stał się zaznaczony - potrzebna pełna historia
            c.version = -2;
            return this.tileLines(i, bot, innerW, true);
        }
        return c.lines;
    }

    private static final Pattern WORDS = Pattern.compile("(?<=\\s)(?=\\S)|(?<=\\S)(?=\\s)");

    private List<WLine> wrap(List<Seg> segs, float maxW) {
        List<WLine> out = new ArrayList<>();
        List<Seg> cur = new ArrayList<>();
        float curW = 0;
        boolean first = true;
        for (Seg sg : segs) {
            for (String w : WORDS.split(sg.t)) {
                if (w.isEmpty()) {
                    continue;
                }
                float ww = this.tw(w);
                boolean space = w.isBlank();
                if (curW + ww <= maxW || curW == 0 && space) {
                    cur.add(new Seg(w, sg.c));
                    curW += ww;
                    continue;
                }
                if (space) {
                    out.add(new WLine(merge(cur), first));
                    first = false;
                    cur = new ArrayList<>();
                    curW = 0;
                    continue;
                }
                if (ww <= maxW) {
                    out.add(new WLine(merge(cur), first));
                    first = false;
                    cur = new ArrayList<>();
                    cur.add(new Seg(w, sg.c));
                    curW = ww;
                    continue;
                }
                for (int cp : w.codePoints().toArray()) {
                    String ch = new String(Character.toChars(cp));
                    float cw = this.tw(ch);
                    if (curW + cw > maxW && curW > 0) {
                        out.add(new WLine(merge(cur), first));
                        first = false;
                        cur = new ArrayList<>();
                        curW = 0;
                    }
                    cur.add(new Seg(ch, sg.c));
                    curW += cw;
                }
            }
        }
        if (!cur.isEmpty() || first) {
            out.add(new WLine(merge(cur), first));
        }
        return out;
    }

    private static List<Seg> merge(List<Seg> segs) {
        List<Seg> m = new ArrayList<>();
        for (Seg s : segs) {
            if (!m.isEmpty() && m.get(m.size() - 1).c == s.c) {
                Seg last = m.remove(m.size() - 1);
                m.add(new Seg(last.t + s.t, s.c));
            } else {
                m.add(s);
            }
        }
        return m;
    }

    private void mainWindow() {
        Tile t = this.main;
        int n = count();
        this.box(t.x, t.y, t.w, t.h, FIELD, t.in(this.mx, this.my) ? OUTLINE_HOVER : OUTLINE);
        this.fill(t.x + 1, t.y + 15, t.x + t.w - 1, t.y + 16, OUTLINE);
        this.text(this.trim("GŁÓWNE OKNO · wszystkie boty (" + Bots.online() + "/" + n + " online)", t.w - 140), t.x + 5, t.y + 4, FAINT);
        this.button(t.x + t.w - 4 - 124, t.y + 2, 124, 12, "Wyrzuć eq wszystkim", RED, false, anyOnline(), e -> this.act("throwAllBots"),
                "Każdy bot na serwerze wyrzuca cały ekwipunek, zbroję i drugą rękę");
        float s = t.s;
        int innerW = (int) ((t.w - 2) / s) - 14;
        long sig = n;
        for (int i = 0; i < n; i++) {
            Bot b = bot(i);
            sig = sig * 31L + (b == null ? 0 : System.identityHashCode(b) + b.version());
        }
        if (sig != this.mainSig || innerW != this.mainWidth) {
            int before = this.mainLines.size();
            this.mainSig = sig;
            this.mainWidth = innerW;
            this.mainLines = this.merged(innerW);
            if (this.mainScroll > 0) {
                this.mainScroll = Math.max(0, this.mainScroll + this.mainLines.size() - before);
            }
        }
        int bx = t.x + 1, by = t.y + 16, bw = t.w - 2, bh = t.h - 16 - 1, lh = (int) (bh / s), vis = Math.max(1, (lh - 6) / 10);
        List<WLine> lines = this.mainLines;
        this.mainScroll = Math.max(0, Math.min(this.mainScroll, Math.max(0, lines.size() - vis)));
        if (lines.isEmpty()) {
            this.center("Tu widać, co dzieje się ze wszystkimi botami naraz.", "Pole niżej wysyła wiadomość albo /komendę od wszystkich botów.", bx, by, bw, bh);
            return;
        }
        int end = lines.size() - this.mainScroll, start = Math.max(0, end - vis);
        float y = by + 3 + (vis - (end - start)) * 10;
        this.clip(bx, by, bw, bh);
        this.g.translate(bx, by);
        this.g.scale(s, s);
        this.g.translate(-bx, -by);
        for (int k = start; k < end; k++) {
            this.drawLine(lines.get(k), bx + 4, y);
            y += 10;
        }
        int lw = (int) (bw / s);
        if (lines.size() > vis) {
            float trackH = lh - 4, thumbH = Math.max(12, trackH * vis / lines.size());
            int max = Math.max(1, lines.size() - vis);
            float ty = by + 2 + (trackH - thumbH) * (max - this.mainScroll) / max;
            this.fill(bx + lw - 4, ty, bx + lw - 2, ty + thumbH, this.mainScroll > 0 ? DIM : OUTLINE_HOVER);
        }
        this.pop();
    }

    private List<WLine> merged(int innerW) {
        record E(long time, String name, String text) {
        }
        List<E> all = new ArrayList<>();
        for (int i = 0; i < count(); i++) {
            Bot b = bot(i);
            if (b != null) {
                List<Bot.Line> lines = b.lines();
                for (int j = Math.max(0, lines.size() - 400); j < lines.size(); j++) {
                    all.add(new E(lines.get(j).time(), b.name, lines.get(j).text()));
                }
            }
        }
        all.sort((p, q) -> Long.compare(p.time, q.time));
        List<WLine> out = new ArrayList<>();
        for (E e : all.subList(Math.max(0, all.size() - 400), all.size())) {
            out.addAll(this.wrap(List.of(new Seg(TIME.format(Instant.ofEpochMilli(e.time)), FAINT), new Seg(e.name + " » ", ACCENT),
                    new Seg(e.text.replace('\n', ' '), TEXT)), Math.max(20, innerW)));
        }
        return out;
    }

    // ----------------------------------------------------------------- GUI bota

    private boolean canAct() {
        return online(this.sel);
    }

    private void guiTab() {
        this.hots.clear();
        int leftX = this.ax + 4, rightX = this.ax + this.aw - 4 - 162, midX = leftX + 162 + 10, midW = rightX - 10 - midX;
        boolean middle = midW >= 84;
        Bot bot = bot(this.sel);
        boolean on = online(this.sel);
        Bot.Inventory inv = on ? bot.inventory() : null;
        this.box(this.ax, this.ay, this.aw, this.ah, FIELD, OUTLINE);
        String slot = String.valueOf(this.sel);
        this.button(leftX + 162 - 64, this.ay + 1, 64, 14, "Zamknij GUI", RED, false, on && inv.window() != null, () -> this.act("closeGui", "slot", slot));
        int bh = 18;
        List<float[]> spots = new ArrayList<>();
        if (middle) {
            float bw = Math.min(110, midW), bx = midX + (midW - bw) / 2, by = this.ay + 66;
            for (int i = 0; i < 5; i++) {
                spots.add(new float[]{bx, by + i * (bh + 4), bw});
            }
        } else {
            int bw = 38, by = this.ay + 120;
            for (int i = 0; i < 4; i++) {
                spots.add(new float[]{rightX + i * (bw + 3), by, bw});
            }
            spots.add(new float[]{rightX, by + bh + 4, 162});
        }
        boolean using = on && inv.using();
        float[] p0 = spots.get(0), p1 = spots.get(1), p2 = spots.get(2), p3 = spots.get(3), p4 = spots.get(4);
        this.button(p0[0], p0[1], p0[2], bh, "LPM", ACCENT, false, on, e -> this.act("swing", "slot", slot), "Bot macha ręką / klika lewym przyciskiem trzymając przedmiot");
        this.button(p1[0], p1[1], p1[2], bh, "PPM", ACCENT, false, on, e -> this.act("use", "slot", slot), "Bot klika prawym przyciskiem trzymanym przedmiotem (np. otwiera menu z itemu)");
        this.button(p2[0], p2[1], p2[2], bh, using ? (middle ? "Puść PPM" : "Puść") : (middle ? "Trzymaj PPM" : "Trzymaj"), GOLD, false, on,
                e -> this.act("hold", "slot", slot), "Przytrzymuje prawy przycisk (jedzenie, łuk, tarcza) aż klikniesz ponownie");
        this.button(p3[0], p3[1], p3[2], bh, middle ? "Wyrzuć (Q)" : "Q", RED, false, on,
                e -> this.act("dropHeld", "slot", slot, "all", e != null && e.isControlDown() ? "1" : "0"), "Wyrzuca 1 sztukę trzymanego przedmiotu, z Ctrl cały stack");
        this.button(p4[0], p4[1], p4[2], bh, "Wyrzuć całe eq", RED, true, on, e -> this.act("throwAll", "slot", slot),
                "Wyrzuca po kolei wszystkie przedmioty z ekwipunku, zbroję i drugą rękę");
        if (!on) {
            this.center("Bot nie jest na serwerze.", "Wyślij bota, a tutaj zobaczysz jego ekwipunek i otwarte GUI.", this.ax, this.ay, this.aw, this.ah);
            return;
        }
        this.clip(this.ax + 1, this.ay + 1, this.aw - 2, this.ah - 2);
        Bot.Window w = inv.window();
        this.text(w != null ? "OTWARTE GUI" : "BRAK OTWARTEGO GUI", leftX + 1, this.ay + 4, FAINT);
        ItemStack[] shown = w != null && w.slots() != null ? w.slots() : inv.player();
        int playerBase = w != null && w.slots() != null ? w.slots().length - 36 : 9;
        if (w != null) {
            String title = w.title() == null ? "" : Text.strip(Text.plain(w.title()));
            if (title.isBlank()) {
                this.text("(bez tytułu)", leftX + 1, this.ay + 17, DIM);
            } else {
                this.text(this.trim(title, 162), leftX + 1, this.ay + 17, TEXT);
            }
            if (w.type() != null) {
                this.text(w.type().name().toLowerCase(Locale.ROOT), leftX + 1, this.ay + 28, FAINT);
            }
            if (w.slots() == null) {
                this.text("Wczytywanie zawartości...", leftX + 1, this.ay + 44, DIM);
            } else {
                int n = Math.max(0, w.slots().length - 36), cols = n % 9 == 0 ? 9 : Math.min(n, 9);
                for (int i = 0; i < n; i++) {
                    this.slot(leftX + i % cols * 18, this.ay + 40 + i / cols * 18, i, w.slots()[i], false);
                }
            }
        } else {
            this.text("Bot nie ma otwartego okna.", leftX + 1, this.ay + 17, DIM);
            this.text("Zbroja i druga ręka", leftX + 1, this.ay + 34, FAINT);
            for (int i = 0; i < 4; i++) {
                this.slot(leftX + i * 18, this.ay + 45, 5 + i, inv.player()[5 + i], false);
            }
            this.slot(leftX + 72 + 8, this.ay + 45, 45, inv.player()[45], false);
            this.text("Craftowanie 2x2", leftX + 1, this.ay + 70, FAINT);
            for (int i = 0; i < 4; i++) {
                this.slot(leftX + i % 2 * 18, this.ay + 81 + i / 2 * 18, 1 + i, inv.player()[1 + i], false);
            }
            this.text(">", leftX + 36 + 8, this.ay + 81 + 13, DIM);
            this.slot(leftX + 36 + 20, this.ay + 81 + 9, 0, inv.player()[0], false);
        }
        this.text("EKWIPUNEK BOTA", rightX + 1, this.ay + 4, FAINT);
        for (int i = 0; i < 27; i++) {
            this.slot(rightX + i % 9 * 18, this.ay + 16 + i / 9 * 18, playerBase + i, shown[playerBase + i], false);
        }
        int hotY = this.ay + 16 + 54 + 4;
        for (int i = 0; i < 9; i++) {
            this.slot(rightX + i * 18, hotY, playerBase + 27 + i, shown[playerBase + 27 + i], i == inv.selected());
        }
        int selY = hotY + 18 + 2;
        for (int i = 0; i < 9; i++) {
            int x = rightX + i * 18 + 1;
            boolean onSel = i == inv.selected(), hover = this.over(x, selY, 16, 10);
            this.box(x, selY, 16, 10, onSel ? ACCENT : hover ? ROW_HOVER : SUB, onSel ? ACCENT : OUTLINE);
            String d = String.valueOf(i + 1);
            this.text(d, x + (16 - this.tw(d)) / 2, selY + 1, onSel ? INK : DIM);
            this.hots.add(new Hot(x, selY, 16, 10, i, 1));
        }
        ItemStack held = inv.player()[36 + inv.selected()];
        boolean empty = Bot.empty(held);
        if (middle) {
            this.text("W RĘCE", midX + (midW - this.tw("W RĘCE")) / 2, this.ay + 4, FAINT);
            float bx = midX + (midW - 36) / 2f;
            this.box(bx, this.ay + 16, 36, 36, SUB, inv.using() ? GOLD : OUTLINE);
            if (!empty) {
                this.push();
                this.g.translate(bx + 2, this.ay + 18);
                this.g.scale(2, 2);
                this.item(held, 0, 0);
                this.pop();
            }
            String name = this.trim(empty ? "pusta ręka" : name(held), midW);
            this.text(name, midX + (midW - this.tw(name)) / 2, this.ay + 55, empty ? FAINT : TEXT);
        } else {
            this.text(this.trim("W ręce: " + (empty ? "nic" : name(held)), 162), rightX + 1, selY + 13, DIM);
        }
        if (!Bot.empty(inv.cursor())) {
            this.text(this.trim("Na kursorze: " + name(inv.cursor()) + " (kliknij obok, by wyrzucić)", this.aw - 12), this.ax + 5, this.ay + this.ah - 12, GOLD);
        }
        this.pop();
        if (this.hoverStack != null) {
            this.tooltip = this.hoverStack;
        }
    }

    private static String name(ItemStack s) {
        return Text.strip(Bot.itemName(s, null));
    }

    private void slot(float x, float y, int index, ItemStack stack, boolean selected) {
        boolean hover = this.over(x, y, 18, 18);
        this.box(x, y, 18, 18, hover ? ROW_HOVER : SUB, selected ? ACCENT : OUTLINE);
        if (!Bot.empty(stack)) {
            this.item(stack, x + 1, y + 1);
        }
        if (hover) {
            this.hoveredSlot = index;
            this.hoverStack = Bot.empty(stack) ? null : stack;
        }
        this.hots.add(new Hot(x, y, 18, 18, index, 0));
    }

    private static Pack.Look look(ItemStack st) {
        var p = st.getDataComponentsPatch();
        if (p == null) {
            return Pack.Look.NONE;
        }
        var model = p.get(DataComponentTypes.ITEM_MODEL);
        var cmd = p.get(DataComponentTypes.CUSTOM_MODEL_DATA);
        if (model == null && cmd == null) {
            return Pack.Look.NONE;
        }
        return new Pack.Look(model == null ? null : model.asString(),
                cmd == null || cmd.floats() == null ? List.of() : cmd.floats(),
                cmd == null || cmd.flags() == null ? List.of() : cmd.flags(),
                cmd == null || cmd.strings() == null ? List.of() : cmd.strings(),
                cmd == null || cmd.colors() == null ? List.of() : cmd.colors());
    }

    private void item(ItemStack st, float x, float y) {
        String id = Bot.itemId(st);
        boolean block = id != null && !Text.base().containsKey("item.minecraft." + id);
        boolean glint = st.getDataComponentsPatch() != null && st.getDataComponentsPatch().get(DataComponentTypes.ENCHANTMENTS) != null;
        this.g.drawImage(Icons.get(id, block, glint, look(st)), new AffineTransform(16.0 / Icons.N, 0, 0, 16.0 / Icons.N, x, y), null);
        if (st.getAmount() > 1) {
            String s = String.valueOf(st.getAmount());
            float w = this.tw(s);
            this.g.setFont(this.font);
            this.g.setColor(new Color(0x3f3f3f));
            this.g.drawString(s, x + 18 - w, y + 16.5f);
            this.g.setColor(Color.WHITE);
            this.g.drawString(s, x + 17 - w, y + 15.5f);
        }
    }

    // ----------------------------------------------------------------- Proxy (ProxyTab)

    private void proxyTab() {
        long now = System.currentTimeMillis();
        if (now - this.proxyReloadAt > 1000L) {
            this.proxyReloadAt = now;
            Proxies.reload();
        }
        int x = this.ax, y = this.ay, w = this.aw, h = this.ah;
        int left = x + 4, right = x + w - 4;
        float[] cur = {left, y + 6};
        record B(float x, float y, float w, float h, String label, int color, boolean filled, Runnable action) {
        }
        List<B> btns = new ArrayList<>();
        Consumer<Object[]> add = a -> {
            String label = (String) a[0];
            float bw = this.tw(label) + 14;
            if (cur[0] > left && cur[0] + bw > right) {
                cur[0] = left;
                cur[1] += 20;
            }
            btns.add(new B(cur[0], cur[1], bw, 16, label, (Integer) a[1], (Boolean) a[2], (Runnable) a[3]));
            cur[0] += bw + 4;
        };
        add.accept(new Object[]{"Wklej ze schowka", ACCENT, true, (Runnable) () -> this.proxyAct("proxyPaste", "replace", "1")});
        add.accept(new Object[]{"Dodaj ze schowka", ACCENT, false, (Runnable) () -> this.proxyAct("proxyPaste", "replace", "0")});
        add.accept(new Object[]{"Otwórz plik", DIM, false, (Runnable) () -> this.proxyAct("proxyOpen")});
        add.accept(new Object[]{"Przeładuj", DIM, false, (Runnable) () -> this.proxyAct("proxyReload")});
        boolean armed = now - this.clearArmedAt < 2500L;
        add.accept(new Object[]{armed ? "Na pewno?" : "Wyczyść", RED, armed, (Runnable) () -> {
            if (System.currentTimeMillis() - this.clearArmedAt < 2500L) {
                this.clearArmedAt = 0;
                this.act(m -> this.say("Lista proxy wyczyszczona", ORANGE), "proxyClear");
            } else {
                this.clearArmedAt = System.currentTimeMillis();
            }
        }});
        int per;
        boolean require;
        int listSize, bad;
        boolean any;
        String type;
        synchronized (Proxies.class) {
            per = Proxies.perProxy;
            require = Proxies.requireProxy;
            listSize = Proxies.list.size();
            bad = Proxies.badLines;
            type = Proxies.type.name().toLowerCase(Locale.ROOT);
        }
        any = Proxies.anyConfigured();
        String lab = "Boty na IP:", val = String.valueOf(per);
        float lw = this.tw(lab) + 6, vw = Math.max(18, this.tw(val) + 8);
        String req = require ? "Bez proxy: blokuj" : "Bez proxy: nie blokuj";
        if (cur[0] + lw + 16 + vw + 16 > right) {
            cur[0] = left;
            cur[1] += 20;
        }
        float bx = cur[0], cy = cur[1];
        this.text(lab, bx, cy + 4, DIM);
        bx += lw;
        btns.add(new B(bx, cy, 16, 16, "-", DIM, false, () -> this.act("perProxy", "d", "-1")));
        bx += 16;
        this.box(bx, cy, vw, 16, FIELD, OUTLINE);
        this.text(val, bx + (vw - this.tw(val)) / 2, cy + 4, TEXT);
        bx += vw;
        btns.add(new B(bx, cy, 16, 16, "+", DIM, false, () -> this.act("perProxy", "d", "1")));
        cur[0] = bx + 16 + 8;
        add.accept(new Object[]{req, require ? ACCENT : ORANGE, false, (Runnable) () -> this.act("proxyRequire")});
        for (B b : btns) {
            this.button(b.x, b.y, b.w, b.h, b.label, b.color, b.filled, true, b.action);
        }
        float yy = cur[1] + 22;
        int bots = count(), slots = listSize * per;
        this.text(this.trim("Proxy: " + listSize + "   Miejsca: " + slots + " bot" + (slots == 1 ? "" : "ów") + "   Boty: " + bots + "   Typ domyślny: " + type, w - 8), left, yy, DIM);
        if (bad > 0) {
            String s = "Złe linie: " + bad;
            this.text(s, right - this.tw(s), yy, RED);
        }
        yy += 12;
        String m;
        int mc;
        if (this.pmsg != null && now - this.pmsgAt < 4000L) {
            m = this.pmsg;
            mc = this.pmsgColor;
        } else if (listSize == 0) {
            m = "Skopiuj listę proxy od dostawcy i kliknij \"Wklej ze schowka\" (albo Ctrl+V)";
            mc = GOLD;
        } else if (bots > slots && require) {
            m = "Za mało proxy: " + (bots - slots) + " bot(ów) nie wejdzie. Dodaj proxy albo zwiększ boty na IP.";
            mc = ORANGE;
        } else {
            m = "Bot nr 1-" + per + " = proxy 1, kolejne " + per + " = proxy 2 itd. Zmiany działają przy następnym wejściu bota.";
            mc = FAINT;
        }
        this.text(this.trim(m, w - 8), left, yy, mc);
        yy += 14;
        float c1 = left + 4, c2 = left + 28, c3 = left + 130, c4 = right - 140;
        this.rect(left, yy, right - left, 14, SUB);
        this.text("#", c1, yy + 3, DIM);
        this.text("Nick", c2, yy + 3, DIM);
        this.text("Proxy", c3, yy + 3, DIM);
        this.text("Status", c4, yy + 3, DIM);
        yy += 15;
        int listY = (int) yy, listH = y + h - 4 - listY, rows = Math.max(1, listH / 12);
        this.proxyList = new int[]{left, right, listY, rows};
        this.proxyScroll = Math.max(0, Math.min(this.proxyScroll, Math.max(bots, 1) - rows));
        for (int r = 0; r < rows && this.proxyScroll + r < bots; r++) {
            int i = this.proxyScroll + r;
            float ry = listY + r * 12;
            boolean hover = this.mx >= left && this.mx < right && this.my >= ry && this.my < ry + 12;
            if (i == this.sel) {
                this.rect(left, ry, right - left, 12, ROW_SEL);
            } else if (hover) {
                this.rect(left, ry, right - left, 12, ROW_HOVER);
            }
            Bot b = bot(i);
            String nick = b != null && b.name != null && !b.name.isEmpty() ? b.name : Bots.nicks[i] != null && !Bots.nicks[i].isEmpty() ? Bots.nicks[i] : null;
            ProxyEntry pe = Proxies.pick(i, nick);
            this.text(String.valueOf(i + 1), c1, ry + 2, FAINT);
            this.text(this.trim(nick == null ? "-" : nick, c3 - c2 - 6), c2, ry + 2, TEXT);
            String ps;
            int pc;
            if (pe != null) {
                ps = pe.toString();
                pc = TEXT;
            } else if (any && require) {
                ps = "brak wolnego proxy";
                pc = RED;
            } else {
                ps = "bez proxy (twoje IP)";
                pc = ORANGE;
            }
            this.text(this.trim(ps, c4 - c3 - 6), c3, ry + 2, pc);
            String st = Proxies.status.get(i);
            boolean ok = Boolean.TRUE.equals(Proxies.statusOk.get(i));
            if (st == null) {
                st = b != null ? "online" : "-";
            }
            this.text(this.trim(st, right - c4 - 4), c4, ry + 2, st.equals("-") ? FAINT : ok ? ACCENT : RED);
        }
        if (bots > rows) {
            float th = Math.max(10, (float) listH * rows / bots), ty = listY + (listH - th) * this.proxyScroll / Math.max(1, bots - rows);
            this.rect(right - 2, ty, 2, th, OUTLINE);
        }
    }

    // ----------------------------------------------------------------- dymek jak w grze

    private void drawTooltip() {
        List<String> lines = new ArrayList<>();
        List<Integer> cols = new ArrayList<>();
        if (this.tooltip instanceof ItemStack st) {
            lines.add(name(st));
            cols.add(TEXT);
            lines.add("minecraft:" + Bot.itemId(st));
            cols.add(FAINT);
        } else {
            for (String l : String.valueOf(this.tooltip).split("\n")) {
                lines.add(l);
                cols.add(TEXT);
            }
        }
        float w = 0;
        for (String l : lines) {
            w = Math.max(w, this.tw(l));
        }
        float h = lines.size() * 10 - 2, x = this.mx + 12, y = this.my - 12;
        if (x + w + 4 > this.W) {
            x = Math.max(4, this.mx - 16 - w);
        }
        if (y + h + 4 > this.H) {
            y = this.H - h - 4;
        }
        if (y < 4) {
            y = 4;
        }
        // pola tekstowe (Swing) rysują się nad dymkiem - przesuń dymek nad pole, które by zasłaniał
        for (java.awt.Component c : this.getComponents()) {
            if (!c.isVisible()) {
                continue;
            }
            float cx = (float) (c.getX() / this.sc), cy = (float) (c.getY() / this.sc), cw = (float) (c.getWidth() / this.sc), ch = (float) (c.getHeight() / this.sc);
            if (x - 3 < cx + cw && x + w + 3 > cx && y - 4 < cy + ch && y + h + 4 > cy) {
                y = Math.max(4, cy - h - 10);
            }
        }
        int bg = -267386864;
        this.fill(x - 3, y - 4, x + w + 3, y - 3, bg);
        this.fill(x - 3, y + h + 3, x + w + 3, y + h + 4, bg);
        this.fill(x - 3, y - 3, x + w + 3, y + h + 3, bg);
        this.fill(x - 4, y - 3, x - 3, y + h + 3, bg);
        this.fill(x + w + 3, y - 3, x + w + 4, y + h + 3, bg);
        this.g.setPaint(new GradientPaint(0, y - 3, new Color(80, 0, 255, 80), 0, y + h + 3, new Color(40, 0, 127, 80)));
        this.g.fill(new Rectangle2D.Float(x - 3, y - 2, 1, h + 4));
        this.g.fill(new Rectangle2D.Float(x + w + 2, y - 2, 1, h + 4));
        this.fill(x - 3, y - 3, x + w + 3, y - 2, 1347420415);
        this.fill(x - 3, y + h + 2, x + w + 3, y + h + 3, 1344798847);
        for (int i = 0; i < lines.size(); i++) {
            this.text(lines.get(i), x, y + i * 10, cols.get(i));
        }
    }

    // ================================================================= mysz / klawiatura

    private boolean hasSelection() {
        return this.selA != null && this.selB != null && (this.selA[0] != this.selB[0] || this.selA[1] != this.selB[1]);
    }

    private int[] hit(float x, float y) {
        float[] c = this.con;
        if (c == null || this.conLines == null) {
            return new int[]{0, 0};
        }
        float lx = (x - c[0]) / c[4] + c[0], ly = (y - c[1]) / c[4] + c[1];
        int start = (int) c[5], end = (int) c[6];
        int k = start + (int) Math.floor((ly - c[7] + 1) / 10);
        k = Math.max(start, Math.min(end - 1, k));
        if (k < 0 || k >= this.conLines.size()) {
            return new int[]{0, 0};
        }
        float[] o = this.offsets(this.conLines.get(k));
        float rx = lx - (c[0] + 4);
        int ch = 0;
        while (ch < o.length - 1 && (o[ch] + o[ch + 1]) / 2 < rx) {
            ch++;
        }
        return new int[]{k, ch};
    }

    private void copySelection() {
        if (this.conLines == null || !this.hasSelection()) {
            return;
        }
        boolean sw = this.selA[0] > this.selB[0] || this.selA[0] == this.selB[0] && this.selA[1] > this.selB[1];
        int[] a = sw ? this.selB : this.selA, b = sw ? this.selA : this.selB;
        StringBuilder sb = new StringBuilder();
        for (int i = a[0]; i <= b[0] && i < this.conLines.size(); i++) {
            int[] cps = this.conLines.get(i).plain.codePoints().toArray();
            int from = i == a[0] ? a[1] : 0, to = i == b[0] ? Math.min(b[1], cps.length) : cps.length;
            if (from < to) {
                sb.append(new String(cps, from, to - from));
            }
            if (i < b[0] && i + 1 < this.conLines.size()) {
                sb.append(this.conLines.get(i + 1).start ? "\n" : " ");
            }
        }
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(sb.toString()), null);
            this.copiedAt = System.currentTimeMillis();
        } catch (Exception ignored) {
        }
        this.repaint();
    }

    private void selectWord(int[] h) {
        int[] p = this.conLines.get(h[0]).plain.codePoints().toArray();
        int a = h[1], b = h[1];
        while (a > 0 && !Character.isWhitespace(p[a - 1])) {
            a--;
        }
        while (b < p.length && !Character.isWhitespace(p[b])) {
            b++;
        }
        this.selA = new int[]{h[0], a};
        this.selB = new int[]{h[0], b};
    }

    private static int mcButton(MouseEvent e) {
        return SwingUtilities.isRightMouseButton(e) ? 1 : SwingUtilities.isMiddleMouseButton(e) ? 2 : 0;
    }

    private void slotClick(int slotIdx, int btn, MouseEvent e) {
        long now = System.currentTimeMillis();
        boolean dbl = btn == 0 && slotIdx == this.lastSlot && now - this.lastSlotClick < 250L;
        this.lastSlot = slotIdx;
        this.lastSlotClick = now;
        String s = String.valueOf(this.sel), n = String.valueOf(slotIdx);
        Bot b = bot(this.sel);
        if (btn == 2) {
            this.act("slotClick", "slot", s, "n", n, "b", "2", "m", "3");
        } else if (e.isShiftDown()) {
            this.act("slotClick", "slot", s, "n", n, "b", String.valueOf(btn), "m", "1");
        } else if (dbl && b != null && !Bot.empty(b.inventory().cursor())) {
            this.act("slotClick", "slot", s, "n", n, "b", "0", "m", "6");
        } else {
            this.act("slotClick", "slot", s, "n", n, "b", String.valueOf(btn), "m", "0");
        }
    }

    private void press(MouseEvent e) {
        float x = (float) (e.getX() / this.sc), y = (float) (e.getY() / this.sc);
        int btn = mcButton(e);
        this.mx = x;
        this.my = y;
        Component focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        if (focus instanceof JTextComponent) {
            this.focusTo(this);
        }
        this.repaint();
        if (btn == 0) {
            for (Hit h : new ArrayList<>(this.hits)) {
                if (h.in(x, y)) {
                    if (h.on) {
                        h.action.accept(e);
                    }
                    return;
                }
            }
            for (int i = 0; i < 3; i++) {
                if (this.inTab(i, x, y)) {
                    this.setTab(i);
                    return;
                }
            }
        }
        if (this.tab == 2) {
            if (btn == 0 && this.proxyList != null) {
                int[] p = this.proxyList;
                if (x >= p[0] && x < p[1] && y >= p[2]) {
                    int r = (int) ((y - p[2]) / 12);
                    if (r < p[3] && this.proxyScroll + r < count()) {
                        this.selectBot(this.proxyScroll + r);
                    }
                }
            }
            return;
        }
        if (this.tab == 0) {
            if (this.pickTarget && btn == 0) {
                int t = this.tileAt(x, y);
                if (t >= 0) {
                    this.selectBot(t);
                    this.sendTo(t);
                    return;
                }
            }
            int t = this.tileAt(x, y);
            if (t >= 0) {
                boolean was = t == this.sel;
                this.selectBot(t);
                Tile tile = this.tiles.get(t);
                if (y >= tile.y + 16) {
                    if (btn == 1 && this.hasSelection()) {
                        this.copySelection();
                        return;
                    }
                    if (btn == 0 && was && this.con != null) {
                        int[] h = this.hit(x, y);
                        long now = System.currentTimeMillis();
                        if (now - this.lastConsoleClick < 250L && this.selA != null && h[0] == this.selA[0]) {
                            this.selectWord(h);
                            this.selecting = false;
                        } else {
                            this.selA = h;
                            this.selB = h;
                            this.selecting = true;
                        }
                        this.lastConsoleClick = now;
                    }
                } else {
                    Field f = this.nickFields.get(t);
                    if (f != null) {
                        this.focusTo(f);
                    }
                }
            }
            return;
        }
        if (this.tab == 1 && online(this.sel)) {
            for (Hot h : new ArrayList<>(this.hots)) {
                if (h.in(x, y)) {
                    if (h.kind == 1) {
                        this.act("select", "slot", String.valueOf(this.sel), "n", String.valueOf(h.slot));
                    } else {
                        this.slotClick(h.slot, btn, e);
                    }
                    return;
                }
            }
            Bot b = bot(this.sel);
            if (x >= this.ax && x < this.ax + this.aw && y >= this.ay && y < this.ay + this.ah && b != null && !Bot.empty(b.inventory().cursor()) && btn <= 1) {
                this.act("slotClick", "slot", String.valueOf(this.sel), "n", "-999", "b", String.valueOf(btn), "m", "0");
            }
        }
    }

    private void move(MouseEvent e) {
        this.mx = (float) (e.getX() / this.sc);
        this.my = (float) (e.getY() / this.sc);
        if (this.selecting && this.tab == 0 && this.con != null) {
            if (this.my < this.con[1]) {
                this.scroll++;
            } else if (this.my > this.con[1] + this.con[3]) {
                this.scroll = Math.max(0, this.scroll - 1);
            }
            this.selB = this.hit(this.mx, this.my);
        }
        boolean hand = false;
        for (Hit h : this.hits) {
            if (h.on && h.in(this.mx, this.my)) {
                hand = true;
                break;
            }
        }
        if (!hand && this.tab == 1) {
            for (Hot h : this.hots) {
                if (h.in(this.mx, this.my)) {
                    hand = true;
                    break;
                }
            }
        }
        this.setCursor(Cursor.getPredefinedCursor(hand ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
        this.repaint();
    }

    private void wheel(MouseWheelEvent e) {
        float x = (float) (e.getX() / this.sc), y = (float) (e.getY() / this.sc);
        int v = -(int) Math.signum(e.getPreciseWheelRotation());
        if (v == 0) {
            return;
        }
        this.repaint();
        if (this.tab == 2) {
            this.proxyScroll = Math.max(0, this.proxyScroll - v * 3);
            return;
        }
        if (this.tab == 0 && this.tilesActive && this.inArea(x, y) && !e.isShiftDown()) {
            this.tileScroll = Math.max(0, Math.min(Math.max(0, this.tilesContent - this.tah), this.tileScroll - v * 30));
            return;
        }
        if (this.tab == 0 && this.main != null && this.main.in(x, y)) {
            this.mainScroll = Math.max(0, this.mainScroll + v * 3);
            return;
        }
        if (this.tab == 0) {
            int t = this.tileAt(x, y);
            if (t >= 0 && y >= this.tiles.get(t).y + 16) {
                this.selectBot(t);
                this.scroll = Math.max(0, this.scroll + v * 3);
                return;
            }
        }
        if (this.tab == 1 && online(this.sel)) {
            int rightX = this.ax + this.aw - 4 - 162;
            if (x >= rightX && x < rightX + 162 && y >= this.ay && y < this.ay + this.ah) {
                int cur = bot(this.sel).inventory().selected();
                this.act("select", "slot", String.valueOf(this.sel), "n", String.valueOf(Math.floorMod(cur - v, 9)));
            }
        }
    }

    boolean key(KeyEvent e) {
        if (!Embed.on && !this.isShowing() || e.getComponent() == null || SwingUtilities.getWindowAncestor(e.getComponent()) != SwingUtilities.getWindowAncestor(this)) {
            return false;
        }
        boolean typing = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner() instanceof JTextComponent;
        if (e.getID() == KeyEvent.KEY_TYPED) {
            char ch = e.getKeyChar();
            if (this.tab == 0 && !typing && !e.isControlDown() && !e.isAltDown() && ch >= 32 && ch != 127 && online(this.sel)) {
                this.focusTo(this.fInput);
                this.fInput.setText(this.fInput.getText() + ch);
                return true;
            }
            return false;
        }
        if (e.getID() != KeyEvent.KEY_PRESSED) {
            return false;
        }
        int k = e.getKeyCode();
        if (k == KeyEvent.VK_ESCAPE && this.pickTarget) {
            this.pickTarget = false;
            this.pickText = null;
            this.repaint();
            return true;
        }
        if (this.tab == 0 && !typing && e.isControlDown() && k == KeyEvent.VK_C && this.hasSelection()) {
            this.copySelection();
            return true;
        }
        if (this.tab == 2 && !typing && e.isControlDown() && k == KeyEvent.VK_V) {
            this.proxyAct("proxyPaste", "replace", "0");
            return true;
        }
        if (this.tab == 1 && !typing && online(this.sel)) {
            int digit = k >= KeyEvent.VK_1 && k <= KeyEvent.VK_9 ? k - KeyEvent.VK_1 : -1;
            String s = String.valueOf(this.sel);
            if (this.hoveredSlot >= 0) {
                String n = String.valueOf(this.hoveredSlot);
                if (digit >= 0) {
                    this.act("slotClick", "slot", s, "n", n, "b", String.valueOf(digit), "m", "2");
                    return true;
                }
                if (k == KeyEvent.VK_F) {
                    this.act("slotClick", "slot", s, "n", n, "b", "40", "m", "2");
                    return true;
                }
                if (k == KeyEvent.VK_Q) {
                    this.act("slotClick", "slot", s, "n", n, "b", e.isControlDown() ? "1" : "0", "m", "4");
                    return true;
                }
            } else if (digit >= 0) {
                this.act("select", "slot", s, "n", String.valueOf(digit));
                return true;
            }
        }
        return false;
    }

    private void quit() {
        if (Embed.on) { // w Minecrafcie "×" zamyka menu botów (boty działają dalej, jak w modzie)
            this.flushAndSave();
            Embed.requestClose();
            return;
        }
        int r = JOptionPane.showConfirmDialog(this, pl.tboty.Main.MOD ? "Rozłączyć wszystkie boty i schować okno TBoty?\n(Minecraft działa dalej.)"
                : "Zamknąć TBoty? Wszystkie boty zostaną rozłączone.", "TBoty", JOptionPane.YES_NO_OPTION);
        if (r == JOptionPane.YES_OPTION) {
            this.flushAndSave();
            this.act("quit");
        }
    }

    // nieużywane importy kompilatora nie bolą, ale BasicStroke/AWTEvent zostawiam dla czytelności
    @SuppressWarnings("unused")
    private static final Object[] UNUSED = {BasicStroke.class, AWTEvent.class, NameGen.class};
}
