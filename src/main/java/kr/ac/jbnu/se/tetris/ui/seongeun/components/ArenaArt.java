package kr.ac.jbnu.se.tetris.ui.seongeun.components;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/**
 * 무대 그림의 읽기·가공·캐시. 몬스터 그림은 백그라운드 스레드에서 읽으므로,
 * 여러 스레드가 만지는 상태는 이 클래스에만 두고 PixelArena는 화면 스레드 전용으로 남긴다.
 */
final class ArenaArt {
    private static final Map<String, BufferedImage> ART_CACHE = new ConcurrentHashMap<>();
    private static final Set<String> ART_LOADING = ConcurrentHashMap.newKeySet();
    private static final Map<String, BufferedImage> SCALED = new LinkedHashMap<String, BufferedImage>(16, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> eldest) { return size() > 24; }
    };

    private ArenaArt() { }

    /** 이미 읽어 둔 몬스터 그림. 아직 읽는 중이거나 없는 그림이면 null이다. */
    static BufferedImage monster(String resourcePath) {
        return resourcePath == null ? null : ART_CACHE.get(resourcePath);
    }

    /**
     * 몬스터 그림을 한 번만 백그라운드에서 읽는다. 읽기가 끝나면 화면 스레드에서 whenLoaded를 부른다.
     * 상대 아틀라스 키(예: university:0) 또는 /ui/puzzle-rpg/ 경로를 받는다.
     */
    static void loadMonster(String resourcePath, Runnable whenLoaded) {
        if (resourcePath == null || ART_CACHE.containsKey(resourcePath) || !ART_LOADING.add(resourcePath)) return;
        Thread loader = new Thread(() -> {
            BufferedImage image = resourcePath.startsWith("/ui/puzzle-rpg/")
                    ? read(resourcePath) : GameArt.sprite(resourcePath);
            if (image != null) ART_CACHE.put(resourcePath, trim(image));
            ART_LOADING.remove(resourcePath);
            SwingUtilities.invokeLater(whenLoaded);
        }, "tetris-arena-art");
        loader.setDaemon(true);
        loader.start();
    }

    /** 크기·좌우 반전별로 축소한 그림을 보관해 매 프레임 큰 원본을 다시 줄이지 않는다. */
    static BufferedImage scaled(BufferedImage source, int width, int height, boolean mirrored) {
        String key = System.identityHashCode(source) + ":" + width + "x" + height + (mirrored ? "m" : "");
        synchronized (SCALED) {
            BufferedImage cached = SCALED.get(key);
            if (cached != null) return cached;
        }
        // 원본 비율을 지키며 상자 안에 맞춘다.
        double ratio = Math.min(width / (double) source.getWidth(), height / (double) source.getHeight());
        int sw = Math.max(1, (int) Math.round(source.getWidth() * ratio));
        int sh = Math.max(1, (int) Math.round(source.getHeight() * ratio));
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = result.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, ratio < 0.5
                ? RenderingHints.VALUE_INTERPOLATION_BILINEAR : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        int x = (width - sw) / 2;
        int y = height - sh;
        if (mirrored) g.drawImage(source, x + sw, y, -sw, sh, null);
        else g.drawImage(source, x, y, sw, sh, null);
        g.dispose();
        synchronized (SCALED) { SCALED.put(key, result); }
        return result;
    }

    /** 피격 섬광용 흰 실루엣. */
    static BufferedImage silhouette(BufferedImage source) {
        String key = System.identityHashCode(source) + ":white";
        synchronized (SCALED) {
            BufferedImage cached = SCALED.get(key);
            if (cached != null) return cached;
        }
        BufferedImage result = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < source.getHeight(); y++) for (int x = 0; x < source.getWidth(); x++) {
            int alpha = source.getRGB(x, y) >>> 24;
            if (alpha > 0) result.setRGB(x, y, (alpha << 24) | 0xFFFFFF);
        }
        synchronized (SCALED) { SCALED.put(key, result); }
        return result;
    }

    // 투명 여백을 잘라 몬스터가 상자 크기를 꽉 채우게 한다. 
    static BufferedImage trim(BufferedImage source) {
        int[] bounds = findOpaqueBounds(source);

        int minX = bounds[0];
        int minY = bounds[1];
        int maxX = bounds[2];
        int maxY = bounds[3];

        if (maxX < minX || maxY < minY) {
            return source;
        }

        minX = Math.max(0, minX - 2);
        minY = Math.max(0, minY - 2);
        maxX = Math.min(source.getWidth() - 1, maxX + 2);
        maxY = Math.min(source.getHeight() - 1, maxY + 2);

        return source.getSubimage(
                minX, minY,
                maxX - minX + 1,
                maxY - minY + 1);
    }
    private static int[] findOpaqueBounds(BufferedImage source) {
        int minX = source.getWidth();
        int minY = source.getHeight();
        int maxX = -1;
        int maxY = -1;

        for (int y = 0; y < source.getHeight(); y += 2) {
            for (int x = 0; x < source.getWidth(); x += 2) {
                if ((source.getRGB(x, y) >>> 24) > 16) {
                    minX = Math.min(minX, x);
                    minY = Math.min(minY, y);
                    maxX = Math.max(maxX, x);
                    maxY = Math.max(maxY, y);
                }
            }
        }

        return new int[] { minX, minY, maxX, maxY };
    }

    /** 클래스패스의 그림 한 장. 없거나 읽지 못하면 null이다. */
    static BufferedImage read(String path) {
        try (InputStream stream = ArenaArt.class.getResourceAsStream(path)) {
            return stream == null ? null : ImageIO.read(stream);
        } catch (IOException exception) { return null; }
    }
}
