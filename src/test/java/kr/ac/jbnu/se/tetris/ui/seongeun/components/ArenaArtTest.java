package kr.ac.jbnu.se.tetris.ui.seongeun.components;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.SwingUtilities;

/** 무대 그림의 읽기·자르기·축소 캐시·백그라운드 로딩을 검증한다. */
public final class ArenaArtTest {
    public static void main(String[] args) throws Exception {
        verifyRead();
        verifyTrim();
        verifyScaledFitsAndCaches();
        verifySilhouette();
        verifyBackgroundLoad();
        System.out.println("ArenaArtTest: PASS");
    }

    private static void verifyRead() {
        check(ArenaArt.read("/ui/campus-rpg/poses/player-idle.png") != null, "bundled art is readable");
        check(ArenaArt.read("/ui/does-not-exist.png") == null, "missing art is null, not an exception");
    }

    private static void verifyTrim() {
        BufferedImage source = new BufferedImage(60, 40, BufferedImage.TYPE_INT_ARGB);
        fill(source, 20, 10, 20, 12, Color.RED);
        BufferedImage trimmed = ArenaArt.trim(source);
        // 불투명 영역 20x12에 사방 2픽셀 여백. 2픽셀 간격으로 훑으므로 끝 좌표는 1픽셀 덜 잡힐 수 있다.
        check(trimmed.getWidth() >= 23 && trimmed.getWidth() <= 24, "trim keeps the opaque width plus margin, got " + trimmed.getWidth());
        check(trimmed.getHeight() >= 15 && trimmed.getHeight() <= 16, "trim keeps the opaque height plus margin, got " + trimmed.getHeight());
        check((trimmed.getRGB(2, 2) >>> 24) == 255, "content starts right after the margin");

        BufferedImage corner = new BufferedImage(30, 30, BufferedImage.TYPE_INT_ARGB);
        fill(corner, 0, 0, 30, 30, Color.BLUE);
        BufferedImage whole = ArenaArt.trim(corner);
        check(whole.getWidth() >= 29 && whole.getHeight() >= 29, "margin never extends past the image edge");

        BufferedImage empty = new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB);
        check(ArenaArt.trim(empty) == empty, "fully transparent art is returned unchanged");

        BufferedImage faint = new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB);
        fill(faint, 4, 4, 8, 8, new Color(255, 0, 0, 16));
        check(ArenaArt.trim(faint) == faint, "nearly transparent pixels do not count as content");
    }

    private static void verifyScaledFitsAndCaches() {
        BufferedImage wide = new BufferedImage(200, 100, BufferedImage.TYPE_INT_ARGB);
        fill(wide, 0, 0, 100, 100, Color.RED);
        fill(wide, 100, 0, 100, 100, Color.BLUE);

        BufferedImage box = ArenaArt.scaled(wide, 100, 100, false);
        check(box.getWidth() == 100 && box.getHeight() == 100, "result has the requested box size");
        check((box.getRGB(50, 10) >>> 24) == 0, "aspect ratio is kept, leaving the top empty");
        check((box.getRGB(10, 90) >>> 24) == 255, "the sprite stands on the bottom edge");
        check(isRed(box.getRGB(10, 90)) && isBlue(box.getRGB(90, 90)), "left stays left");

        BufferedImage mirrored = ArenaArt.scaled(wide, 100, 100, true);
        check(isBlue(mirrored.getRGB(10, 90)) && isRed(mirrored.getRGB(90, 90)), "mirroring swaps left and right");

        check(ArenaArt.scaled(wide, 100, 100, false) == box, "same request is served from the cache");
        check(ArenaArt.scaled(wide, 100, 100, true) == mirrored && mirrored != box, "mirrored copy is cached separately");
        check(ArenaArt.scaled(wide, 80, 100, false) != box, "another size is another entry");

        BufferedImage tiny = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        tiny.setRGB(0, 0, Color.RED.getRGB());
        check(ArenaArt.scaled(tiny, 40, 40, false).getWidth() == 40, "tiny art can be enlarged");

        // 캐시는 24칸이다. 넘치게 넣으면 가장 오래 안 쓴 것이 밀려나 다시 만들어진다.
        for (int size = 1; size <= 30; size++) ArenaArt.scaled(wide, 100 + size, 100, false);
        check(ArenaArt.scaled(wide, 100, 100, false) != box, "old entries are evicted once the cache is full");
    }

    private static void verifySilhouette() {
        BufferedImage source = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB);
        fill(source, 2, 2, 4, 4, Color.RED);
        source.setRGB(8, 8, new Color(0, 255, 0, 128).getRGB());
        BufferedImage white = ArenaArt.silhouette(source);
        check(white.getRGB(3, 3) == 0xFFFFFFFF, "opaque pixels become white");
        check(white.getRGB(8, 8) == 0x80FFFFFF, "translucent pixels keep their alpha");
        check(white.getRGB(0, 0) == 0, "transparent pixels stay transparent");
        check(ArenaArt.silhouette(source) == white, "silhouette is cached per source");
    }

    private static void verifyBackgroundLoad() throws Exception {
        ArenaArt.loadMonster(null, () -> { throw new AssertionError("null path must not load"); });
        check(ArenaArt.monster(null) == null, "no art for a null path");

        String path = "/ui/puzzle-rpg/__missing__.png";
        CountDownLatch missing = new CountDownLatch(1);
        ArenaArt.loadMonster(path, missing::countDown);
        check(missing.await(10, TimeUnit.SECONDS), "callback runs even when the art is missing");
        check(ArenaArt.monster(path) == null, "missing art leaves the cache empty");

        String sprite = "university:0";
        CountDownLatch loaded = new CountDownLatch(1);
        AtomicBoolean onEdt = new AtomicBoolean();
        AtomicInteger calls = new AtomicInteger();
        check(ArenaArt.monster(sprite) == null || calls.get() == 0, "cache starts without this sprite or was warmed earlier");
        boolean alreadyCached = ArenaArt.monster(sprite) != null;
        ArenaArt.loadMonster(sprite, () -> {
            onEdt.set(SwingUtilities.isEventDispatchThread());
            calls.incrementAndGet();
            loaded.countDown();
        });
        if (!alreadyCached) {
            check(loaded.await(20, TimeUnit.SECONDS), "sprite loads in the background");
            check(onEdt.get(), "the completion callback runs on the event dispatch thread");
        }
        check(ArenaArt.monster(sprite) != null, "loaded sprite is available afterwards");

        CountDownLatch again = new CountDownLatch(1);
        ArenaArt.loadMonster(sprite, again::countDown);
        check(!again.await(300, TimeUnit.MILLISECONDS), "a cached sprite is not loaded twice");
    }

    private static void fill(BufferedImage image, int x, int y, int w, int h, Color color) {
        Graphics2D g = image.createGraphics();
        try {
            g.setComposite(java.awt.AlphaComposite.Src);
            g.setColor(color);
            g.fillRect(x, y, w, h);
        } finally { g.dispose(); }
    }

    private static boolean isRed(int argb) { return (argb >> 16 & 255) > 200 && (argb & 255) < 60; }
    private static boolean isBlue(int argb) { return (argb & 255) > 200 && (argb >> 16 & 255) < 60; }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private ArenaArtTest() { }
}
