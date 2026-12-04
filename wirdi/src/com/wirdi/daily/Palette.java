package com.wirdi.daily;

/** ألوان الواجهة (فاتح/داكن). */
public class Palette {
    public final boolean dark;
    public final int bg, bgAlt, card, textPri, textSec, border, primary, primaryDeep,
            primarySoft, accent, success, warning, danger, inputBg, navBg;

    private Palette(boolean dark, int bg, int bgAlt, int card, int textPri, int textSec, int border,
                    int primary, int primaryDeep, int primarySoft, int accent, int success,
                    int warning, int danger, int inputBg, int navBg) {
        this.dark = dark;
        this.bg = bg; this.bgAlt = bgAlt; this.card = card;
        this.textPri = textPri; this.textSec = textSec; this.border = border;
        this.primary = primary; this.primaryDeep = primaryDeep; this.primarySoft = primarySoft;
        this.accent = accent; this.success = success; this.warning = warning; this.danger = danger;
        this.inputBg = inputBg; this.navBg = navBg;
    }

    public static Palette of(boolean dark) {
        if (dark) {
            return new Palette(true,
                    0xFF0F1714, 0xFF16211D, 0xFF1B2723,
                    0xFFF1F5F2, 0xFF9BAAA2, 0xFF2C3A34,
                    0xFF1B8756, 0xFF11603A, 0x2234C97F,
                    0xFFE9C25B, 0xFF35C77E, 0xFFE0A24A, 0xFFE06B6B,
                    0xFF131D19, 0xFF15201C);
        }
        return new Palette(false,
                0xFFFBF6E9, 0xFFF6EEDB, 0xFFFFFFFF,
                0xFF17251F, 0xFF6B7A72, 0xFFE9E0C9,
                0xFF1A7D4D, 0xFF11603A, 0x1A1A7D4D,
                0xFFD9A72E, 0xFF12925A, 0xFFD9822B, 0xFFD64545,
                0xFFF7F3E7, 0xFFFFFFFF);
    }
}
