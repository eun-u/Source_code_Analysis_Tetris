package kr.ac.jbnu.se.tetris.ui.seongeun.components;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import static kr.ac.jbnu.se.tetris.ui.seongeun.components.ArenaPalette.*;

/** Owns chapter backgrounds, fallback scenery, and the backdrop crop cache. */
final class ArenaBackdropPainter {
    private static final BufferedImage UNIVERSITY_BATTLE_BG = readArt("/ui/campus-rpg/university-battle-bg.png");
    private static final BufferedImage UNIVERSITY_BG = UNIVERSITY_BATTLE_BG != null ? UNIVERSITY_BATTLE_BG
            : readArt("/ui/campus-rpg/university-bg.png");
    private static final BufferedImage GRADUATION_BG = readArt("/ui/campus-rpg/graduation-bg.png");
    private static final BufferedImage EMPLOYMENT_BG = readArt("/ui/campus-rpg/employment-bg.png");
    private static final Map<String, BufferedImage> BACKDROP_CACHE = new LinkedHashMap<String, BufferedImage>(8, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> eldest) { return size() > 12; }
    };
    private final String chapter;
    private final kr.ac.jbnu.se.tetris.character.BackgroundSkin backgroundSkin;
    private final boolean online;

    ArenaBackdropPainter(String chapter, kr.ac.jbnu.se.tetris.character.BackgroundSkin backgroundSkin, boolean online) {
        this.chapter = chapter;
        this.backgroundSkin = backgroundSkin;
        this.online = online;
    }

    void paint(Graphics2D g, ArenaStage s) {
        Color skyTop;
        Color skyBottom;
        if (CHAPTER_GRADUATION.equals(chapter)) { skyTop = new Color(0x646C6B); skyBottom = new Color(0xA09B8D); }
        else if (CHAPTER_EMPLOYMENT.equals(chapter)) { skyTop = new Color(0x657875); skyBottom = new Color(0xA8A897); }
        else { skyTop = new Color(0x76847D); skyBottom = new Color(0xB2AA98); }
        BufferedImage winterBackdrop = online ? null : BackgroundSkinAssets.image(backgroundSkin, chapter);
        BufferedImage backdrop = winterBackdrop;
        if (backdrop == null) {
            if (CHAPTER_GRADUATION.equals(chapter)) backdrop = GRADUATION_BG;
            else if (CHAPTER_EMPLOYMENT.equals(chapter)) backdrop = EMPLOYMENT_BG;
            else backdrop = UNIVERSITY_BG;
        }
        paintBackdropSurface(g, s, backdrop, skyTop, skyBottom);
    }

    private void paintBackdropSurface(
        Graphics2D g, ArenaStage s, BufferedImage backdrop,
        Color skyTop, Color skyBottom) {

        int w = s.w;
        int h = s.h;

        if (backdrop != null) {
            g.drawImage(backdrop(backdrop, w, h), 0, 0, null);

            g.setColor(new Color(242, 227, 199, 13));
            g.fillRect(0, 0, w, h);
            return;
        }

        // 배경 이미지가 없는 경우 기존 그라디언트 사용
        g.setPaint(new GradientPaint(
                0, 0, skyTop, 0, s.horizon, skyBottom));
        g.fillRect(-20, -20, w + 40, s.horizon + 20);

        // 챕터별 실루엣
        paintSilhouette(g, s);

        // 대체 배경의 바닥
        g.setPaint(new GradientPaint(
                0, s.horizon, new Color(0xA39D90),
                0, h, new Color(0x606965)));

        g.fillRect(-20, s.horizon, w + 40, h - s.horizon + 20);

        g.setColor(new Color(233, 228, 210, 38));

        for (int i = -2; i <= 2; i++) {
            g.drawLine(
                    w / 2 + i * 24, s.horizon,
                    w / 2 + i * w / 3, h);
        }

        for (int i = 1; i < 4; i++) {
            float t = i / 4f;
            int y = s.horizon
                    + Math.round((h - s.horizon) * t * t);

            g.drawLine(-20, y, w + 20, y);
        }
    }

    // 큰 배경 원본은 화면 크기마다 한 번만 중앙 크롭해 Swing 프레임 그리기 비용을 줄인다.
    private static BufferedImage backdrop(BufferedImage source, int width, int height) {
        String key = System.identityHashCode(source) + ":" + width + "x" + height;
        synchronized (BACKDROP_CACHE) {
            BufferedImage cached = BACKDROP_CACHE.get(key);
            if (cached != null) return cached;
        }
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D canvas = result.createGraphics();
        try {
            canvas.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            double ratio = Math.max(width / (double) source.getWidth(), height / (double) source.getHeight());
            int scaledW = Math.max(width, (int) Math.ceil(source.getWidth() * ratio));
            int scaledH = Math.max(height, (int) Math.ceil(source.getHeight() * ratio));
            int imageX = (width - scaledW) / 2;
            if (source == UNIVERSITY_BATTLE_BG)
                imageX = Math.round((width - scaledW) * 0.34f);
            canvas.drawImage(source, imageX, (height - scaledH) / 2, scaledW, scaledH, null);
        } finally { canvas.dispose(); }
        synchronized (BACKDROP_CACHE) { BACKDROP_CACHE.put(key, result); }
        return result;
    }

    private void paintSilhouette(Graphics2D g, ArenaStage s) {
        int w = s.w;
        int base = s.horizon;

        g.setColor(new Color(0x0A0726));

        if (CHAPTER_EMPLOYMENT.equals(chapter)) {
            paintEmploymentSilhouette(g, w, base);
        } else if (CHAPTER_GRADUATION.equals(chapter)) {
            paintGraduationSilhouette(g, w, base);
        } else {
            paintUniversitySilhouette(g, w, base);
        }
    }

    // 취업 챕터
    private static void paintEmploymentSilhouette(Graphics2D g, int w, int base) {
        for (int x = -10, i = 0; x < w + 10; x += 34, i++) {
            int height = 40 + Math.floorMod(i * 37, 70);

            g.setColor(new Color(0x0A1430));
            g.fillRect(x, base - height, 30, height);

            g.setColor(new Color(255, 209, 102, 70));

            for (int y = base - height + 6; y < base - 6; y += 10) {
                for (int wx = x + 5; wx < x + 26; wx += 8) {
                    if (Math.floorMod(wx * 7 + y * 3 + i, 5) == 0) {
                        g.fillRect(wx, y, 3, 4);
                    }
                }
            }
        }
    }

    // 졸업 챕터
    private static void paintGraduationSilhouette(Graphics2D g, int w, int base) {
        int hallW = Math.min(w - 40, 260);
        int hx = (w - hallW) / 2;

        g.fillPolygon(
                new int[] { hx - 10, w / 2, hx + hallW + 10 },
                new int[] { base - 70, base - 104, base - 70 },
                3);

        g.fillRect(hx, base - 70, hallW, 70);

        g.setColor(new Color(0x2A1B48));

        for (int x = hx + 12; x < hx + hallW - 10; x += 30) {
            g.fillRect(x, base - 62, 10, 62);
        }
    }

    // 대학교 챕터
    private static void paintUniversitySilhouette(Graphics2D g, int w, int base) {
        g.fillRect(0, base - 34, w, 34);

        int towerX = Math.round(w * 0.20f);

        g.fillRect(towerX, base - 96, 34, 96);

        g.fillPolygon(
                new int[] { towerX - 4, towerX + 17, towerX + 38 },
                new int[] { base - 96, base - 124, base - 96 },
                3);

        g.setColor(new Color(255, 209, 102, 150));
        g.fillOval(towerX + 8, base - 86, 18, 18);

        g.setColor(new Color(0x0A0726));

        for (int x = towerX + 50; x < w; x += 46) {
            g.fillRect(x, base - 52 - Math.floorMod(x, 18), 38, 52);
        }

        g.setColor(new Color(255, 209, 102, 60));

        for (int x = 6; x < w; x += 14) {
            if (Math.floorMod(x * 13, 3) == 0) {
                g.fillRect(x, base - 24, 4, 5);
            }
        }
    }

    private static BufferedImage readArt(String path) {
        try (InputStream stream = ArenaBackdropPainter.class.getResourceAsStream(path)) {
            return stream == null ? null : ImageIO.read(stream);
        } catch (IOException exception) { return null; }
    }
}
