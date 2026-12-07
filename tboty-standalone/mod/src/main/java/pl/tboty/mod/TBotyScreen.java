package pl.tboty.mod;

import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.MemoryUtil;

import java.nio.IntBuffer;

/** Menu botów w oknie gry: obraz okna TBoty (rysowany przez program) + przekazywanie myszy i klawiatury. */
public final class TBotyScreen extends Screen {
    private static final Identifier TEX = Identifier.of("tboty", "menu");
    private final Screen parent;
    private NativeImageBackedTexture tex;
    private int texW, texH, shown = -1;
    private IntBuffer buf;
    private boolean opened;

    public TBotyScreen(Screen parent) {
        super(Text.literal("TBoty"));
        this.parent = parent;
    }

    private double scale() {
        return MinecraftClient.getInstance().getWindow().getScaleFactor();
    }

    private int px(double gui) {
        return (int) Math.round(gui * this.scale());
    }

    @Override
    protected void init() {
        try {
            var win = MinecraftClient.getInstance().getWindow();
            if (Bridge.ok()) {
                Bridge.open(win.getFramebufferWidth(), win.getFramebufferHeight());
                this.opened = true;
            }
        } catch (Throwable t) {
            TBotyMod.LOG("init: " + t);
        }
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        try {
            this.render0(ctx);
        } catch (Throwable t) { // nigdy nie wywalaj gry: pokaż błąd, Esc wraca
            if (Bridge.error == null) {
                Bridge.error = String.valueOf(t);
            }
            TBotyMod.LOG("render: " + t);
            this.message(ctx);
        }
    }

    private void message(DrawContext ctx) {
        ctx.fill(0, 0, this.width, this.height, 0xff0f1218);
        String err = Bridge.error;
        if (err != null) {
            ctx.drawCenteredTextWithShadow(this.textRenderer, Text.literal("TBoty nie działa: " + err), this.width / 2, this.height / 2 - 10, 0xff6b6b);
            ctx.drawCenteredTextWithShadow(this.textRenderer, Text.literal("Esc - powrót (szczegóły w logu gry)"), this.width / 2, this.height / 2 + 4, 0xaaaaaa);
        } else {
            ctx.drawCenteredTextWithShadow(this.textRenderer, Text.literal("TBoty się uruchamia..."), this.width / 2, this.height / 2 - 4, 0xffffff);
        }
    }

    private void render0(DrawContext ctx) {
        if (!this.opened) {
            this.message(ctx);
            if (Bridge.error == null) {
                this.init();
            }
            return;
        }
        if (Bridge.wantClose()) {
            this.close();
            return;
        }
        int v = Bridge.version();
        if (v != this.shown) {
            int[] wh = new int[2];
            int[] px = Bridge.frame(wh);
            if (px != null && wh[0] > 0 && wh[1] > 0 && px.length >= wh[0] * wh[1]) {
                this.upload(px, wh[0], wh[1]);
                this.shown = v;
            }
        }
        if (this.tex == null) {
            ctx.fill(0, 0, this.width, this.height, 0xff0f1218);
            return;
        }
        ctx.drawTexture(RenderLayer::getGuiTextured, TEX, 0, 0, 0f, 0f, this.width, this.height, this.texW, this.texH, this.texW, this.texH);
    }

    private void upload(int[] px, int w, int h) {
        if (this.tex == null || this.texW != w || this.texH != h) {
            if (this.tex != null) {
                MinecraftClient.getInstance().getTextureManager().destroyTexture(TEX);
            }
            this.tex = new NativeImageBackedTexture(w, h, false);
            this.tex.setFilter(true, false);
            MinecraftClient.getInstance().getTextureManager().registerTexture(TEX, this.tex);
            this.texW = w;
            this.texH = h;
            if (this.buf != null) {
                MemoryUtil.memFree(this.buf);
            }
            this.buf = MemoryUtil.memAllocInt(w * h);
        }
        this.buf.clear();
        this.buf.put(px, 0, w * h).flip();
        GlStateManager._bindTexture(this.tex.getGlId());
        GlStateManager._pixelStore(0x0CF2, 0); // UNPACK_ROW_LENGTH
        GlStateManager._pixelStore(0x0CF3, 0); // UNPACK_SKIP_ROWS
        GlStateManager._pixelStore(0x0CF4, 0); // UNPACK_SKIP_PIXELS
        GlStateManager._pixelStore(0x0CF5, 4); // UNPACK_ALIGNMENT
        // int ARGB = GL_BGRA + GL_UNSIGNED_INT_8_8_8_8_REV
        GlStateManager._texSubImage2D(0x0DE1, 0, 0, 0, w, h, 0x80E1, 0x8367, MemoryUtil.memAddress(this.buf));
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void resize(MinecraftClient client, int width, int height) {
        super.resize(client, width, height);
        this.safe(() -> {
            var win = client.getWindow();
            Bridge.resize(win.getFramebufferWidth(), win.getFramebufferHeight());
        });
    }

    // ------------------------------------------------------------------ wejście

    private static int awtButton(int b) {
        return b == 1 ? 3 : b == 2 ? 2 : 1;
    }

    private static int mods() {
        long h = MinecraftClient.getInstance().getWindow().getHandle();
        int m = 0;
        if (GLFW.glfwGetKey(h, GLFW.GLFW_KEY_LEFT_SHIFT) == 1 || GLFW.glfwGetKey(h, GLFW.GLFW_KEY_RIGHT_SHIFT) == 1) {
            m |= 1;
        }
        if (GLFW.glfwGetKey(h, GLFW.GLFW_KEY_LEFT_CONTROL) == 1 || GLFW.glfwGetKey(h, GLFW.GLFW_KEY_RIGHT_CONTROL) == 1) {
            m |= 2;
        }
        if (GLFW.glfwGetKey(h, GLFW.GLFW_KEY_LEFT_ALT) == 1) {
            m |= 4;
        }
        return m;
    }

    /** Wejście tylko gdy program działa; każdy błąd tylko do logu. */
    private boolean safe(Runnable r) {
        if (!this.opened) {
            return true;
        }
        try {
            r.run();
        } catch (Throwable t) {
            TBotyMod.LOG("wejście: " + t);
        }
        return true;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        return this.safe(() -> Bridge.mouse(0, this.px(x), this.px(y), awtButton(button), mods()));
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        return this.safe(() -> Bridge.mouse(1, this.px(x), this.px(y), awtButton(button), mods()));
    }

    @Override
    public void mouseMoved(double x, double y) {
        this.safe(() -> Bridge.mouse(2, this.px(x), this.px(y), 0, 0));
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return this.safe(() -> Bridge.mouse(3, this.px(x), this.px(y), awtButton(button), mods()));
    }

    @Override
    public boolean mouseScrolled(double x, double y, double h, double v) {
        return this.safe(() -> Bridge.wheel(this.px(x), this.px(y), -v, mods()));
    }

    @Override
    public boolean keyPressed(int key, int scancode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            boolean used = false;
            try {
                used = this.opened && Bridge.escape();
            } catch (Throwable t) {
                TBotyMod.LOG("esc: " + t);
            }
            if (!used) {
                this.close();
            }
            return true;
        }
        return this.safe(() -> {
            int vk = Keys.vk(key);
            if (vk != 0) {
                Bridge.key(vk, modifiers, true);
            }
        });
    }

    @Override
    public boolean keyReleased(int key, int scancode, int modifiers) {
        return this.safe(() -> {
            int vk = Keys.vk(key);
            if (vk != 0) {
                Bridge.key(vk, modifiers, false);
            }
        });
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        return this.safe(() -> Bridge.typed(chr, modifiers));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        MinecraftClient.getInstance().setScreen(this.parent);
    }

    @Override
    public void removed() {
        try {
            if (this.opened) {
                Bridge.close();
            }
        } catch (Throwable t) {
            TBotyMod.LOG("zamknięcie: " + t);
        }
        if (this.tex != null) {
            MinecraftClient.getInstance().getTextureManager().destroyTexture(TEX);
            this.tex = null;
        }
        if (this.buf != null) {
            MemoryUtil.memFree(this.buf);
            this.buf = null;
        }
    }
}
