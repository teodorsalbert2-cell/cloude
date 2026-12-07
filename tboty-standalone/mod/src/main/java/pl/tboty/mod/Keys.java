package pl.tboty.mod;

import org.lwjgl.glfw.GLFW;

/** Klawisze GLFW (gra) -> kody AWT (okno TBoty). Litery, cyfry i spacja mają te same kody. */
final class Keys {
    private Keys() {
    }

    static int vk(int k) {
        if (k >= GLFW.GLFW_KEY_A && k <= GLFW.GLFW_KEY_Z || k >= GLFW.GLFW_KEY_0 && k <= GLFW.GLFW_KEY_9 || k == GLFW.GLFW_KEY_SPACE) {
            return k;
        }
        if (k >= GLFW.GLFW_KEY_KP_0 && k <= GLFW.GLFW_KEY_KP_9) {
            return 0x60 + (k - GLFW.GLFW_KEY_KP_0);
        }
        if (k >= GLFW.GLFW_KEY_F1 && k <= GLFW.GLFW_KEY_F12) {
            return 0x70 + (k - GLFW.GLFW_KEY_F1);
        }
        return switch (k) {
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> 10;
            case GLFW.GLFW_KEY_TAB -> 9;
            case GLFW.GLFW_KEY_BACKSPACE -> 8;
            case GLFW.GLFW_KEY_INSERT -> 155;
            case GLFW.GLFW_KEY_DELETE -> 127;
            case GLFW.GLFW_KEY_RIGHT -> 39;
            case GLFW.GLFW_KEY_LEFT -> 37;
            case GLFW.GLFW_KEY_DOWN -> 40;
            case GLFW.GLFW_KEY_UP -> 38;
            case GLFW.GLFW_KEY_PAGE_UP -> 33;
            case GLFW.GLFW_KEY_PAGE_DOWN -> 34;
            case GLFW.GLFW_KEY_HOME -> 36;
            case GLFW.GLFW_KEY_END -> 35;
            case GLFW.GLFW_KEY_COMMA -> 44;
            case GLFW.GLFW_KEY_MINUS -> 45;
            case GLFW.GLFW_KEY_PERIOD -> 46;
            case GLFW.GLFW_KEY_SLASH -> 47;
            case GLFW.GLFW_KEY_SEMICOLON -> 59;
            case GLFW.GLFW_KEY_EQUAL -> 61;
            case GLFW.GLFW_KEY_LEFT_BRACKET -> 91;
            case GLFW.GLFW_KEY_BACKSLASH -> 92;
            case GLFW.GLFW_KEY_RIGHT_BRACKET -> 93;
            case GLFW.GLFW_KEY_GRAVE_ACCENT -> 192;
            case GLFW.GLFW_KEY_APOSTROPHE -> 222;
            case GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT -> 16;
            case GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL -> 17;
            case GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT -> 18;
            default -> 0;
        };
    }
}
