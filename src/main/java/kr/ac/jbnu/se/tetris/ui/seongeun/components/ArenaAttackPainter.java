package kr.ac.jbnu.se.tetris.ui.seongeun.components;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Stroke;
import kr.ac.jbnu.se.tetris.story.MonsterTier;
import static kr.ac.jbnu.se.tetris.ui.seongeun.components.ArenaMotion.*;
import static kr.ac.jbnu.se.tetris.ui.seongeun.components.ArenaPalette.*;

/** Draws melee approach, contact, and chapter-specific boss projectiles. */
final class ArenaAttackPainter {
    private final boolean widePve;
    private final boolean online;
    private final boolean feverActive;
    private final String chapter;
    private final kr.ac.jbnu.se.tetris.story.MonsterTier pattern;

    ArenaAttackPainter(boolean widePve, boolean online, boolean feverActive, String chapter,
                       kr.ac.jbnu.se.tetris.story.MonsterTier pattern) {
        this.widePve = widePve;
        this.online = online;
        this.feverActive = feverActive;
        this.chapter = chapter;
        this.pattern = pattern;
    }

    // 일반 공격은 캐릭터가 직접 들이받고 되돌아오는 근접 타격이다. 
    void paintPlayerAttack(Graphics2D g, ArenaStage s, long age, int seed) {
        paintHumanAttack(g, s, age, seed, false);
    }

    // PvP의 두 선수는 동일한 직접 타격 프레임을 좌우 반전해 쓴다. 
    private void paintHumanAttack(
        Graphics2D g, ArenaStage s, long age, int seed, boolean rival) {

        int direction = widePve == rival ? -1 : 1;
        Color color = rival ? CORAL : CYAN;
        if (!rival && feverActive) color = PINK;

        if (age < IMPACT_MS) {
            paintHumanApproach(g, s, age, seed, rival, direction, color);
        } else {
            paintHumanImpact(g, s, age, seed, rival, direction, color);
        }
    }

    // 공격 준비 및 돌진 연출
    private void paintHumanApproach(
        Graphics2D g, ArenaStage s, long age, int seed,
        boolean rival, int direction, Color color) {

        int actorX = rival ? s.monsterX : s.playerCenterX();
        int actorY = rival ? s.monsterCenterY() : s.playerCenterY();
        int actorSize = rival ? s.monsterSize : s.portraitW;

        // 공격 준비 단계
        if (age < 105) {
            paintCharge(
                    g,
                    actorX - direction * actorSize / 4,
                    actorY,
                    Math.max(0f, age / 105f),
                    color,
                    seed,
                    Math.max(16, actorSize / 4));
            return;
        }

        // 돌진 단계
        int foot = rival || online
                ? s.monsterFoot
                : s.portraitY + s.portraitH;

        int travelled = Math.round(
                attackPose(age) * attackAdvance(s, rival));

        float travel = Math.max(
                0f, Math.min(1f, (age - 105) / 175f));

        int trailX = actorX + direction * travelled;

        paintDashTrail(
                g, actorX, trailX,
                actorY + actorSize / 6,
                foot, color, travel, direction);

        // 타격 직전 근접 공격 궤적
        if (age >= 275) {
            int targetX = rival ? s.playerCenterX() : s.monsterX;
            int targetY = rival ? s.playerCenterY() : s.monsterCenterY();
            int targetSize = rival ? s.portraitW : s.monsterSize;

            int contactX = targetX
                    - direction * Math.max(8, targetSize / 5);

            paintMeleeArc(
                    g, contactX, targetY,
                    Math.max(22, targetSize * 2 / 3),
                    (age - 275) / 85f,
                    color, direction);
        }
    }

    // 타격 이후 충격 연출
    private void paintHumanImpact(
        Graphics2D g, ArenaStage s, long age, int seed,
        boolean rival, int direction, Color color) {

        int targetX = rival ? s.playerCenterX() : s.monsterX;
        int targetY = rival ? s.playerCenterY() : s.monsterCenterY();
        int targetSize = rival ? s.portraitW : s.monsterSize;

        int contactX = targetX
                - direction * Math.max(8, targetSize / 5);

        int contactY = targetY;

        float p = Math.min(
                1f, (age - IMPACT_MS) / 340f);

        // 타격 순간 근접 공격 궤적
        if (p < 0.21f) {
            paintMeleeArc(
                    g, contactX, contactY,
                    Math.max(24, targetSize * 3 / 4),
                    p / 0.21f,
                    WHITE, direction);
        }

        // 타격 이후 효과
        paintBurst(g, contactX, contactY, p, seed, color, 18);
        paintBlockDebris(g, contactX, contactY, p, seed);

        paintShockwave(
                g, contactX, contactY, p,
                Math.round(targetSize * 0.75f),
                color, seed);

        // 타격 직후 균열 효과
        if (p < 0.25f) {
            paintHitFracture(
                    g, targetX, targetY,
                    targetSize, Math.round(p * 340), color);
        }
    }

    // 두 몸체가 실제로 겹칠 만큼만 전진한다. 좁은 PvP 무대에서도 화면 밖으로 나가지 않는다. 
    static int attackAdvance(ArenaStage s, boolean rival) {
        int actor = rival ? s.monsterSize : s.portraitW;
        int target = rival ? s.portraitW : s.monsterSize;
        int gap = Math.abs(s.playerCenterX() - s.monsterX);
        return Math.max(12, Math.min(Math.round(s.w * 0.29f), gap - actor / 4 - target / 4));
    }

    private static void paintDashTrail(Graphics2D g, int originX, int headX, int bodyY, int foot,
                                       Color color, float progress, int direction) {
        int tail = originX - direction * 9;
        int alpha = Math.round(170 * (0.45f + progress * 0.55f));
        g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha / 3));
        g.fillPolygon(new int[] { tail, headX, headX - direction * 8, tail },
                new int[] { bodyY - 12, bodyY - 5, bodyY + 9, bodyY + 14 }, 4);
        g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha));
        g.fillRect(Math.min(tail, headX), foot - 7, Math.max(2, Math.abs(headX - tail)), 3);
        g.setColor(new Color(255, 247, 232, Math.max(0, alpha - 45)));
        g.fillRect(headX - direction * 8, bodyY + 3, 8, 3);
    }

    /** 무기/주먹의 짧은 궤적. 타격 범위에만 그려 원거리 탄환으로 보이지 않게 한다. */
    private static void paintMeleeArc(Graphics2D g, int x, int y, int radius, float p,
                                      Color color, int direction) {
        float grow = smooth(p);
        int alpha = Math.max(0, Math.round(245 * (1f - grow * 0.8f)));
        int reach = Math.max(10, Math.round(radius * (0.30f + grow * 0.70f)));
        Stroke previous = g.getStroke();
        g.setStroke(new BasicStroke(Math.max(3f, radius / 10f), BasicStroke.CAP_SQUARE,
                BasicStroke.JOIN_BEVEL));
        g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha));
        g.drawLine(x - direction * reach / 2, y - reach, x + direction * reach / 2, y + reach);
        g.setStroke(new BasicStroke(2f));
        g.setColor(new Color(255, 247, 232, alpha));
        g.drawLine(x - direction * reach / 2 - direction * 3, y - reach,
                x + direction * reach / 2 - direction * 3, y + reach);
        g.setStroke(previous);
    }

    /** 피격체 표면의 금과 밝은 접촉점. 실제 피해를 받은 순간부터만 보인다. */
    static void paintHitFracture(Graphics2D g, int x, int y, int size, long hitAge, Color color) {
        if (hitAge < 0 || hitAge >= 180) return;
        float fade = 1f - hitAge / 180f;
        int reach = Math.max(10, Math.round(size * (0.21f + hitAge / 700f)));
        g.setColor(new Color(255, 247, 232, Math.round(210 * fade)));
        g.fillRect(x - 5, y - 5, 10, 10);
        g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), Math.round(240 * fade)));
        g.drawLine(x - reach, y - reach / 2, x - 4, y - 2);
        g.drawLine(x + 4, y + 2, x + reach, y + reach / 2);
        g.drawLine(x - reach / 2, y + reach, x - 2, y + 4);
        g.drawLine(x + 2, y - 4, x + reach / 2, y - reach);
    }

    /** PvE 일반/엘리트는 직접 공격하고 보스만 원거리 기술을 쓴다. */
    void paintMonsterAttack(Graphics2D g, ArenaStage s, long age, int seed) {
        if (online) {
            paintHumanAttack(g, s, age, seed, true);
            return;
        }
        if (pattern != MonsterTier.BOSS) {
            paintHumanAttack(g, s, age, seed, true);
            return;
        }
        paintBossProjectile(g, s, age, seed);
    }

    private void paintBossProjectile(Graphics2D g, ArenaStage s, long age, int seed) {
        Color motif = GOLD;
        if (CHAPTER_GRADUATION.equals(chapter)) motif = PINK;
        else if (CHAPTER_EMPLOYMENT.equals(chapter)) motif = CYAN;
        boolean boss = pattern == MonsterTier.BOSS;
        int fromX = s.monsterX + s.monsterSize / 4;
        int fromY = s.monsterCenterY();
        int toX = s.playerCenterX();
        int toY = s.playerCenterY();
        if (age < 140) paintCharge(g, fromX, fromY, age / 140f, motif, seed, boss ? 32 : 27);
        paintArcStreak(g, fromX, fromY, toX, toY, age, 140, seed, motif, -30);
        if (age >= 80 && age < IMPACT_MS) {
            float t = (age - 80) / (float) (IMPACT_MS - 80);
            float ease = t * t;
            int x = Math.round(fromX + (toX - fromX) * ease);
            int y = Math.round(fromY + (toY - fromY) * ease - (float) Math.sin(t * Math.PI) * 30);
            paintBossProjectileTrail(g, fromX, fromY, toX, toY, t, motif);
            int orb = clampSize(s.w / 14, 16, 28);
            g.setColor(new Color(motif.getRed(), motif.getGreen(), motif.getBlue(), 70));
            g.fillOval(x - orb, y - orb, orb * 2, orb * 2);
            paintMonsterProjectile(g, x, y, orb, motif, boss);
        }
        if (age >= IMPACT_MS) {
            float p = Math.min(1f, (age - IMPACT_MS) / 360f);
            paintShockwave(g, toX, toY, p, Math.round(s.portraitW * (boss ? 1.32f : 1.15f)), motif, seed);
            paintSlash(g, toX, toY, Math.round(s.portraitW * 0.75f), p, motif,
                    CHAPTER_UNIVERSITY.equals(chapter));
            paintBurst(g, toX, toY, p, seed, motif, boss ? 20 : 12);
            if (CHAPTER_GRADUATION.equals(chapter)) paintBlockDebris(g, toX, toY, p, seed);
        }
    }
    private static void paintBossProjectileTrail(
        Graphics2D g, int fromX, int fromY,
        int toX, int toY, float t, Color motif) {

        for (int trail = 5; trail >= 0; trail--) {
            float tt = Math.max(0, t - trail * 0.05f);
            float te = tt * tt;

            int tx = Math.round(fromX + (toX - fromX) * te);
            int ty = Math.round(fromY + (toY - fromY) * te
                    - (float) Math.sin(tt * Math.PI) * 30);

            int size = 20 - trail * 3;

            g.setColor(new Color(
                    motif.getRed(),
                    motif.getGreen(),
                    motif.getBlue(),
                    200 - trail * 30));

            g.fillRect(tx - size / 2, ty - size / 2, size, size);
        }
    }
    
    private void paintMonsterProjectile(Graphics2D g, int x, int y, int size, Color motif, boolean boss) {
        int half = size / 2;
        if (CHAPTER_GRADUATION.equals(chapter)) {
            // 논문/재수강 F를 상징하는 접힌 문서.
            g.setColor(WHITE);
            g.fillRect(x - half, y - half, size, size);
            g.setColor(motif);
            g.drawRect(x - half, y - half, size, size);
            g.fillRect(x - half + 4, y - half + 4, size / 2, 3);
            g.fillRect(x - half + 4, y - half + 8, 3, size / 2);
        } else if (CHAPTER_EMPLOYMENT.equals(chapter)) {
            // 코딩 테스트/면접의 꺾쇠 기호.
            g.setColor(new Color(6, 16, 39));
            g.fillRect(x - half, y - half, size, size);
            g.setColor(motif);
            g.drawRect(x - half, y - half, size, size);
            g.drawLine(x - 3, y - 7, x - 9, y);
            g.drawLine(x - 9, y, x - 3, y + 7);
            g.drawLine(x + 3, y - 7, x + 9, y);
            g.drawLine(x + 9, y, x + 3, y + 7);
        } else {
            // 교정 분필과 강의 보드의 가장 짧은 형태.
            g.setColor(new Color(27, 20, 48));
            g.fillRect(x - half, y - half, size, size);
            g.setColor(motif);
            g.drawRect(x - half, y - half, size, size);
            g.setColor(WHITE);
            g.fillRect(x - half + 3, y - 3, size - 6, 6);
        }
        if (boss) {
            g.setColor(CORAL);
            drawDiamond(g, x, y, half + 7);
        }
    }

    /** 공격 시작점의 픽셀 링과 안쪽으로 모이는 불꽃. 공격 중에만 그린다. */
    private static void paintCharge(Graphics2D g, int x, int y, float p, Color color, int seed, int radius) {
        int alpha = Math.round(185 * p);
        int outer = Math.round(radius * (1f - 0.42f * p));
        g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha));
        g.drawRect(x - outer, y - outer, outer * 2, outer * 2);
        g.drawRect(x - outer + 3, y - outer + 3, (outer - 3) * 2, (outer - 3) * 2);
        for (int i = 0; i < 8; i++) {
            double angle = (i + seed % 8) * Math.PI / 4;
            int distance = Math.round(radius * (1.5f - p));
            int px = x + (int) Math.round(Math.cos(angle) * distance);
            int py = y + (int) Math.round(Math.sin(angle) * distance);
            g.fillRect(px - 2, py - 2, 5, 5);
        }
        int core = Math.round(5 + 14 * p);
        g.setColor(new Color(255, 247, 232, Math.round(230 * p)));
        g.fillRect(x - core / 2, y - core / 2, core, core);
    }

    /** 여러 조각의 이동을 묶어 주는 짧은 발광 궤적. 착탄 뒤에는 남지 않는다. */
    private static void paintArcStreak(Graphics2D g, int fromX, int fromY, int toX, int toY,
                                       long age, int startMs, int seed, Color color, int arc) {
        if (age < startMs || age >= IMPACT_MS) return;
        float t = (age - startMs) / (float) (IMPACT_MS - startMs);
        float head = t * t * (3f - 2f * t);
        float tail = Math.max(0f, head - 0.25f);
        int hx = Math.round(fromX + (toX - fromX) * head);
        int hy = Math.round(fromY + (toY - fromY) * head - (float) Math.sin(head * Math.PI) * arc);
        int tx = Math.round(fromX + (toX - fromX) * tail);
        int ty = Math.round(fromY + (toY - fromY) * tail - (float) Math.sin(tail * Math.PI) * arc);
        Stroke prior = g.getStroke();
        g.setStroke(new BasicStroke(11f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 65));
        g.drawLine(tx, ty, hx, hy);
        g.setStroke(new BasicStroke(4f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 205));
        g.drawLine(tx, ty, hx, hy);
        g.setStroke(prior);
        g.setColor(WHITE);
        g.fillRect(hx - 4, hy - 4, 8, 8);
        // 빛줄기 양옆의 점은 매 프레임 같은 좌표를 써서 불규칙하게 깜박이지 않는다.
        int offset = seed % 2 == 0 ? 9 : -9;
        g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 180));
        g.fillRect(hx - 2, hy + offset - 2, 4, 4);
    }

    /** 착탄 순간 두 겹의 각진 파문과 방사형 파편을 만든다. */
    private static void paintShockwave(Graphics2D g, int x, int y, float p, int radius, Color color, int seed) {
        if (p >= 0.8f) return;
        float fade = 1f - p / 0.8f;
        int outer = Math.round(radius * (0.18f + p));
        int inner = Math.max(3, Math.round(outer * 0.64f));
        Stroke prior = g.getStroke();
        g.setStroke(new BasicStroke(4f));
        g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), Math.round(190 * fade)));
        drawDiamond(g, x, y, outer);
        g.setStroke(new BasicStroke(2f));
        g.setColor(new Color(255, 247, 232, Math.round(225 * fade)));
        drawDiamond(g, x, y, inner);
        g.setStroke(prior);
        g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), Math.round(220 * fade)));
        for (int i = 0; i < 8; i++) {
            double angle = (i + (seed % 3) * 0.2) * Math.PI / 4;
            int near = outer + 4;
            int far = outer + Math.round(14 * fade);
            g.drawLine(x + (int) (Math.cos(angle) * near), y + (int) (Math.sin(angle) * near),
                    x + (int) (Math.cos(angle) * far), y + (int) (Math.sin(angle) * far));
        }
    }

    private static void drawDiamond(Graphics2D g, int x, int y, int radius) {
        g.drawLine(x, y - radius, x + radius, y);
        g.drawLine(x + radius, y, x, y + radius);
        g.drawLine(x, y + radius, x - radius, y);
        g.drawLine(x - radius, y, x, y - radius);
    }

    private static int clampSize(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }

    static void paintBlockDebris(Graphics2D g, int x, int y, float p, int seed) {
        for (int i = 0; i < 10; i++) {
            double angle = -Math.PI / 2 + (i - 4.5) * 0.32 + seed * 0.1;
            float speed = 60 + (i % 3) * 25;
            int px = x + (int) (Math.cos(angle) * speed * p);
            int py = y + (int) (Math.sin(angle) * speed * p + 120 * p * p);
            Color color = SHARDS[Math.floorMod(i + seed, SHARDS.length)];
            g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), Math.max(0, (int) (255 * (1 - p)))));
            g.fillRect(px - 3, py - 3, 7, 7);
        }
    }

    private static void paintSlash(Graphics2D g, int x, int y, int length, float p, Color color, boolean claws) {
        if (p > 0.85f) return;
        Stroke prior = g.getStroke();
        float grow = Math.min(1f, p * 4f);
        int alpha = (int) (255 * (1f - p / 0.85f));
        int lines = claws ? 3 : 2;
        for (int i = 0; i < lines; i++) {
            int offset = (i - (lines - 1) / 2) * 14;
            int sx = x - length / 2 + offset;
            int sy = y - length / 2;
            int ex = Math.round(sx + length * grow);
            int ey = Math.round(sy + length * grow);
            if (!claws && i == 1) { sx = x + length / 2; ex = Math.round(sx - length * grow); }
            g.setStroke(new BasicStroke(claws ? 5f : 6f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
            g.setColor(new Color(0, 0, 0, alpha / 2));
            g.drawLine(sx + 2, sy + 2, ex + 2, ey + 2);
            g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha));
            g.drawLine(sx, sy, ex, ey);
            g.setStroke(new BasicStroke(2f));
            g.setColor(new Color(255, 255, 255, alpha));
            g.drawLine(sx, sy, ex, ey);
        }
        g.setStroke(prior);
    }

    static void paintBurst(Graphics2D g, int x, int y, float progress,
                                   int serial, Color color, int count) {
        int opacity = Math.max(0, Math.round(255 * (1f - progress)));
        g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), opacity));
        for (int index = 0; index < count; index++) {
            double angle = (index * 2 * Math.PI / count) + serial * .27;
            int distance = 8 + Math.round(60 * progress * (0.64f + (index % 4) * .13f));
            int px = x + (int) (Math.cos(angle) * distance);
            int py = y + (int) (Math.sin(angle) * distance);
            int size = Math.max(2, 7 - Math.round(progress * 5));
            g.fillRect(px, py, size, size);
        }
        if (progress < .4f) {
            int radius = 10 + Math.round(progress * 90);
            Stroke prior = g.getStroke();
            g.setStroke(new BasicStroke(3f));
            g.drawOval(x - radius, y - radius, radius * 2, radius * 2);
            g.setStroke(prior);
        }
    }

}
