package kr.ac.jbnu.se.tetris.ui.seongeun.components;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Stroke;
import java.awt.geom.AffineTransform;
import static kr.ac.jbnu.se.tetris.ui.seongeun.components.ArenaAttackPainter.paintBurst;
import static kr.ac.jbnu.se.tetris.ui.seongeun.components.ArenaAttackPainter.paintBlockDebris;
import static kr.ac.jbnu.se.tetris.ui.seongeun.components.ArenaPalette.*;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.ArenaVisual.Effect;

/** Draws damage, healing, callouts, item use, and FEVER feedback. */
final class ArenaFeedbackPainter {
    private ArenaFeedbackPainter() { }

    static void paintNumber(Graphics2D g, ArenaStage s, ArenaVisual visual, long age, String text, Color color) {
        int x = visual.targetMonster ? s.monsterX + s.monsterSize / 5 : s.playerCenterX();
        int y = visual.targetMonster ? s.monsterCenterY() - s.monsterSize / 6 : s.portraitY + 10;
        float pop = age < 120 ? 1.9f - 0.9f * (age / 120f) : 1f;
        float rise = Math.max(0, age - 300) / 600f;
        int alpha = age < 650 ? 255 : (int) Math.max(0, 255 * (1 - (age - 650) / 250f));
        boolean big = visual.amount >= 10;
        int size = Math.max(18, Math.min(40, (visual.targetMonster ? 28 : 24) + visual.amount / 2));
        drawPop(g, text, x, y - Math.round(rise * 28), size, pop, color, alpha);
        if (big && visual.effect == Effect.DAMAGE)
            drawPop(g, visual.targetMonster ? "HIT!" : "OUCH!", x, y - Math.round(rise * 28) - size,
                    12, pop, WHITE, alpha);
    }

    static void paintCallout(Graphics2D g, ArenaStage s, ArenaVisual visual, long age) {
        boolean enemy = visual.targetMonster;

        String text = calloutText(visual);
        Color color = calloutColor(visual);

        int base = calloutBaseSize(s, visual);
        float pop = calloutPop(age);

        int alpha = age < 750
                ? 255
                : (int) Math.max(0, 255 * (1 - (age - 750) / 250f));

        int y = enemy ? s.top + 28 : s.calloutY();

        int x = enemy
                ? 14 + textWidth(g, text, base) / 2
                : s.w / 2;

        paintCalloutBand(g, s, visual, age, y, base, color);

        drawPop(g, text, x, y, base, pop, color, alpha);

        if (visual.combo > 0) {
            drawPop(
                    g,
                    visual.combo + " COMBO",
                    x,
                    y + Math.round(base * 0.75f),
                    Math.max(12, base / 2),
                    pop,
                    WHITE,
                    alpha);
        }
    }

    // 표시 문구 결정
    private static String calloutText(ArenaVisual visual) {
        if (visual.perfect) {
            return "PERFECT!";
        }

        if (visual.amount >= 4) {
            return "TETRIS!";
        }

        if (visual.amount == 3) {
            return "TRIPLE";
        }

        if (visual.amount == 2) {
            return "DOUBLE";
        }

        return "SINGLE";
    }

    // 문구 색상 결정
    private static Color calloutColor(ArenaVisual visual) {
        if (visual.perfect) {
            return PINK;
        }

        if (visual.targetMonster) {
            return CORAL;
        }

        if (visual.amount >= 4) {
            return GOLD;
        }

        return MINT;
    }

    // 문구 크기 계산
    private static int calloutBaseSize(ArenaStage s, ArenaVisual visual) {
        int base;

        if (visual.targetMonster) {
            base = 18;
        } else if (visual.amount >= 4 || visual.perfect) {
            base = 40;
        } else {
            base = 30 + visual.amount * 2;
        }

        return Math.min(base, Math.max(16, s.w / 7));
    }

    // 등장 애니메이션 배율 계산
    private static float calloutPop(long age) {
        if (age < 140) {
            return 0.4f + 0.85f * (age / 140f);
        }

        if (age < 220) {
            return 1.25f - 0.25f * ((age - 140) / 80f);
        }

        return 1f;
    }

    // 테트리스 퍼펙트 배너 출력
    private static void paintCalloutBand(
        Graphics2D g, ArenaStage s, ArenaVisual visual,
        long age, int y, int base, Color color) {

        if (visual.targetMonster
                || (visual.amount < 4 && !visual.perfect)
                || age >= 500) {
            return;
        }

        float band = age / 500f;

        g.setColor(new Color(
                color.getRed(),
                color.getGreen(),
                color.getBlue(),
                (int) (90 * (1 - band))));

        g.fillRect(0, y - base, s.w, base + 14);
    }

    static void paintFeverBurst(Graphics2D g, ArenaStage s, float p) {
        int cx = s.w / 2;
        int cy = s.calloutY();
        Stroke prior = g.getStroke();
        g.setStroke(new BasicStroke(3f));
        for (int i = 0; i < 16; i++) {
            double angle = i * Math.PI / 8 + p * 1.5;
            int inner = Math.round(20 + 40 * p);
            int outer = Math.round(inner + 60 * (1 - p) + 20);
            g.setColor(new Color(255, 146, 226, (int) (200 * (1 - p))));
            g.drawLine(cx + (int) (Math.cos(angle) * inner), cy + (int) (Math.sin(angle) * inner),
                    cx + (int) (Math.cos(angle) * outer), cy + (int) (Math.sin(angle) * outer));
        }
        g.setStroke(prior);
        float pop = p < 0.12f ? 0.5f + p / 0.12f * 0.7f : 1.2f - Math.min(0.2f, (p - 0.12f));
        drawPop(g, "FEVER!!", cx, cy, Math.min(42, s.w / 6), pop, PINK, (int) (255 * Math.min(1f, (1 - p) * 3)));
    }

    static void paintHealing(Graphics2D g, int x, int y, float p) {
        for (int i = 0; i < 6; i++) {
            int crossX = x - 30 + i * 12;
            int crossY = y + 30 - Math.round(70 * p) - (i % 2) * 14;
            g.setColor(new Color(78, 227, 154, (int) (255 * (1 - p))));
            g.fillRect(crossX + 3, crossY, 4, 14);
            g.fillRect(crossX - 2, crossY + 5, 14, 4);
        }
    }

    static void paintItemEffect(Graphics2D g, int w, int x, int y,
                                        float progress, ArenaVisual visual, Color color) {
        String id = visual.itemId;
        g.setColor(color);
        if ("heal".equals(id)) {
            paintHealing(g, x, y, progress);
        } else if ("shield".equals(id)) {
            int radius = 35 + Math.round(18 * progress);
            Stroke prior = g.getStroke();
            g.setStroke(new BasicStroke(3f));
            g.drawOval(x - radius, y - radius, radius * 2, radius * 2);
            g.drawOval(x - radius + 6, y - radius + 6, (radius - 6) * 2, (radius - 6) * 2);
            g.setStroke(prior);
        } else if (ITEM_DAMAGE_BOOST.equals(id)) {
            for (int i = 0; i < 4; i++) {
                int baseY = y + 30 - i * 16 - Math.round(progress * 30);
                g.fillPolygon(new int[] { x - 12, x, x + 12 }, new int[] { baseY, baseY - 12, baseY }, 3);
            }
        } else if (ITEM_GARBAGE_BOMB.equals(id)) {
            paintBurst(g, x, y, progress, visual.serial, color, 22);
            paintBlockDebris(g, x, y, progress, visual.serial);
        } else if ("line_cleaner".equals(id)) {
            int sweep = (int) ((w + 90) * progress) - 45;
            g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 90));
            g.fillRect(0, y - 8, sweep, 16);
            g.setColor(color);
            g.fillRect(sweep - 3, y - 20, 6, 40);
        } else if (ITEM_FEVER_CHARGE.equals(id)) {
            paintBurst(g, x, y, progress, visual.serial, color, 18);
        } else if (ITEM_TIME_WARP.equals(id)) {
            int radius = 30 + Math.round(progress * 16);
            Stroke prior = g.getStroke();
            g.setStroke(new BasicStroke(3f));
            g.drawOval(x - radius, y - radius, radius * 2, radius * 2);
            double hand = progress * Math.PI * 4;
            g.drawLine(x, y, x + (int) (Math.cos(hand) * (radius - 8)), y + (int) (Math.sin(hand) * (radius - 8)));
            g.setStroke(prior);
        } else if (ITEM_NULLIFY.equals(id)) {
            int radius = 18 + Math.round(34 * progress);
            Stroke prior = g.getStroke();
            g.setStroke(new BasicStroke(4f));
            g.drawLine(x - radius, y - radius, x + radius, y + radius);
            g.drawLine(x + radius, y - radius, x - radius, y + radius);
            g.setStroke(prior);
        } else {
            paintBurst(g, x, y, progress, visual.serial, color, 10);
        }
    }

    static void paintFloating(Graphics2D g, int x, int y, float p, String text, Color color, int size) {
        int alpha = p < 0.8f ? 255 : (int) (255 * (1 - (p - 0.8f) / 0.2f));
        drawPop(g, text, x, y - Math.round(24 * p), size, 1f, color, alpha);
    }

    /** 검은 외곽선을 두른 큰 글자. 가운데 정렬, scale은 팝업 효과용. */
    static void drawPop(Graphics2D g, String text, int cx, int baseline, int size, float scale, Color color, int alpha) {
        if (alpha <= 0) return;
        Graphics2D t = (Graphics2D) g.create();
        try {
            t.setFont(UniversityPixelTheme.font(size, Font.BOLD));
            FontMetrics m = t.getFontMetrics();
            int width = m.stringWidth(text);
            AffineTransform at = new AffineTransform();
            at.translate(cx, baseline - m.getAscent() / 3.0);
            at.scale(scale, scale);
            at.translate(-width / 2.0, m.getAscent() / 3.0);
            t.transform(at);
            t.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.min(1f, alpha / 255f)));
            t.setColor(UniversityPixelTheme.BLACK);
            int o = Math.max(2, size / 12);
            for (int dx = -o; dx <= o; dx += o) {
                for (int dy = -o; dy <= o; dy += o) {
                    if (dx != 0 || dy != 0) {
                        t.drawString(text, dx, dy);
                    }
                }
            }
                t.drawString(text, o, o + 1);
            t.setColor(color);
            t.drawString(text, 0, 0);
        } finally { t.dispose(); }
    }

    private static int textWidth(Graphics2D g, String text, int size) {
        return g.getFontMetrics(UniversityPixelTheme.font(size, Font.BOLD)).stringWidth(text);
    }

    private static String itemLabel(String id) {
        if ("heal".equals(id)) return "회복!";
        if ("shield".equals(id)) return "보호막!";
        if (ITEM_DAMAGE_BOOST.equals(id)) return "공격 증폭!";
        if (ITEM_GARBAGE_BOMB.equals(id)) return "가비지 폭탄!";
        if ("line_cleaner".equals(id)) return "줄 정리!";
        if (ITEM_FEVER_CHARGE.equals(id)) return "피버 충전!";
        if (ITEM_TIME_WARP.equals(id)) return "시간 왜곡!";
        if (ITEM_NULLIFY.equals(id)) return "무효화!";
        return "ITEM!";
    }

    private static Color itemColor(String id) {
        if (ITEM_GARBAGE_BOMB.equals(id)) return CORAL;
        if (ITEM_TIME_WARP.equals(id)) return new Color(0x7BBEFF);
        if (ITEM_NULLIFY.equals(id)) return new Color(0xAD85EC);
        if (ITEM_FEVER_CHARGE.equals(id)) return PINK;
        if (ITEM_DAMAGE_BOOST.equals(id)) return GOLD;
        return MINT;
    }

    // 아이템 효과 처리 메서드 추가
    static void paintItemUseVisual(
        Graphics2D g, ArenaStage s, ArenaVisual visual, float p) {

        int tx = visual.targetMonster
                ? s.monsterX : s.playerCenterX();

        int ty = visual.targetMonster
                ? s.monsterCenterY() : s.playerCenterY();

        Color color = itemColor(visual.itemId);

        paintItemEffect(
                g, s.w, tx, ty, p, visual, color);

        paintFloating(
                g, tx, ty - 30, p,
                itemLabel(visual.itemId), color, 16);
    }

}
