package kr.ac.jbnu.se.tetris.ui.seongeun.components;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.JPanel;

/** Slim gameplay guide and live match statistics at the bottom of the illustrated PvP scene. */
public final class OnlineBattleGuideBar extends JPanel {
    private static final Color WOOD = new Color(0x493128);
    private static final Color PAPER = new Color(0xF4F0E5);
    private static final Color INK = new Color(0x38516A);
    private int lines;
    private int combo;
    private int garbage;

    public OnlineBattleGuideBar() {
        setOpaque(false);
        setFocusable(false);
        setToolTipText("이동: 좌우 방향키, 회전: 위 방향키, 낙하: 스페이스, HOLD: C, 아이템: 1~4");
    }

    public void setStats(int clearedLines, int currentCombo, int pendingGarbage) {
        lines = Math.max(0, clearedLines);
        combo = Math.max(0, currentCombo);
        garbage = Math.max(0, pendingGarbage);
        repaint();
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        int w = getWidth();
        int h = getHeight();
        if (w < 100 || h < 30) return;
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(new Color(0, 0, 0, 58));
            g.fillRoundRect(3, 6, w - 6, h - 6, 17, 17);
            g.setColor(WOOD);
            g.fillRoundRect(0, 0, w, h - 4, 17, 17);
            g.setColor(PAPER);
            g.fillRoundRect(3, 3, w - 6, h - 10, 13, 13);
            g.setColor(new Color(0xC5B8A2));
            g.setStroke(new BasicStroke(1.2f));
            g.drawRoundRect(6, 6, w - 12, h - 16, 11, 11);

            int baseline = (h - 4) / 2 + 5;
            int textSize = w < 1000 ? 11 : 13;
            g.setFont(UniversityPixelTheme.font(textSize, Font.BOLD));
            int x = Math.max(16, w / 25);
            int maxHintsX = Math.round(w * 0.68f);
            x = hint(g, x, baseline, "← →", "이동", maxHintsX);
            x = hint(g, x, baseline, "↑", "회전", maxHintsX);
            x = hint(g, x, baseline, "SPACE", "낙하", maxHintsX);
            x = hint(g, x, baseline, "C", "HOLD", maxHintsX);
            hint(g, x, baseline, "1-4", "아이템", maxHintsX);

            int separator = Math.round(w * 0.71f);
            g.setColor(new Color(0xA59B91));
            g.drawLine(separator, 13, separator, h - 16);
            g.setColor(INK);
            g.drawString("가비지 " + garbage, separator + 17, baseline);
            int statsX = Math.round(w * 0.82f);
            g.drawLine(statsX - 13, 13, statsX - 13, h - 16);
            g.drawString("LINES " + lines + " / COMBO " + combo, statsX, baseline);
        } finally {
            g.dispose();
        }
    }

    private static int hint(Graphics2D g, int x, int baseline, String key, String description, int limit) {
        FontMetrics metrics = g.getFontMetrics();
        int keyWidth = metrics.stringWidth(key) + 13;
        int totalWidth = keyWidth + metrics.stringWidth(description) + 20;
        if (x + totalWidth > limit) return x;
        g.setColor(Color.WHITE);
        g.fillRoundRect(x, baseline - 19, keyWidth, 25, 6, 6);
        g.setColor(new Color(0xA8A6A0));
        g.drawRoundRect(x, baseline - 19, keyWidth, 25, 6, 6);
        g.setColor(WOOD);
        g.drawString(key, x + 6, baseline - 2);
        g.setColor(INK);
        g.drawString(description, x + keyWidth + 5, baseline - 2);
        return x + totalWidth + 5;
    }
}
