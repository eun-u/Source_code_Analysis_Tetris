package kr.ac.jbnu.se.tetris.ui.seongeun.components;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import kr.ac.jbnu.se.tetris.character.BackgroundSkin;
import kr.ac.jbnu.se.tetris.story.MonsterTier;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.ArenaVisual.Effect;

import static kr.ac.jbnu.se.tetris.ui.seongeun.components.ArenaPalette.*;

/**
 * PixelArena에서 분리한 painter들을 화면 없이 이미지에 그려 검증한다.
 * 픽셀 전체 비교가 아니라 "어디에, 어떤 색으로, 언제까지 그려지는가"를 확인한다.
 */
public final class ArenaPaintersTest {
    private static final int W = 420;
    private static final int H = 520;

    public static void main(String[] args) {
        verifyPopText();
        verifyDamageNumbers();
        verifyCallouts();
        verifyFeverAndHealing();
        verifyItemEffects();
        verifyAttackAdvanceStaysInsideStage();
        verifyPlayerAttackTimeline();
        verifyMonsterAttackVariants();
        verifyHitFractureWindow();
        verifyBackdrops();
        System.out.println("ArenaPaintersTest: PASS");
    }

    // ── ArenaFeedbackPainter ─────────────────────────────────────────────

    private static void verifyPopText() {
        BufferedImage hidden = canvas();
        draw(hidden, g -> ArenaFeedbackPainter.drawPop(g, "FIGHT!", 200, 200, 30, 1f, GOLD, 0));
        check(painted(hidden) == 0, "fully transparent text draws nothing");

        BufferedImage shown = canvas();
        draw(shown, g -> ArenaFeedbackPainter.drawPop(g, "FIGHT!", 200, 200, 30, 1f, GOLD, 255));
        Rectangle box = bounds(shown);
        check(has(shown, GOLD), "text uses the requested colour");
        check(has(shown, UniversityPixelTheme.BLACK), "text keeps its dark outline");
        check(Math.abs(box.x + box.width / 2 - 200) <= 6, "text is centred on cx, got " + box);

        BufferedImage scaled = canvas();
        draw(scaled, g -> ArenaFeedbackPainter.drawPop(g, "FIGHT!", 200, 200, 30, 1.8f, GOLD, 255));
        check(bounds(scaled).width > box.width, "pop scale enlarges the text");

        BufferedImage start = canvas();
        draw(start, g -> ArenaFeedbackPainter.paintFloating(g, 200, 300, 0f, "ITEM!", MINT, 16));
        BufferedImage late = canvas();
        draw(late, g -> ArenaFeedbackPainter.paintFloating(g, 200, 300, 0.7f, "ITEM!", MINT, 16));
        BufferedImage end = canvas();
        draw(end, g -> ArenaFeedbackPainter.paintFloating(g, 200, 300, 1f, "ITEM!", MINT, 16));
        check(bounds(late).y < bounds(start).y, "floating label rises over time");
        check(painted(end) == 0, "floating label is gone when the effect ends");
    }

    private static void verifyDamageNumbers() {
        ArenaStage stage = stage(false, false);
        ArenaVisual onMonster = visual(Effect.DAMAGE, 5, true, null, 0, false);
        ArenaVisual onPlayer = visual(Effect.DAMAGE, 5, false, null, 0, false);
        BufferedImage monster = canvas();
        draw(monster, g -> ArenaFeedbackPainter.paintNumber(g, stage, onMonster, 200, "-5", CORAL));
        BufferedImage player = canvas();
        draw(player, g -> ArenaFeedbackPainter.paintNumber(g, stage, onPlayer, 200, "-5", CORAL));
        check(centerX(monster) < centerX(player), "monster damage appears on the monster side");
        check(Math.abs(centerX(player) - stage.playerCenterX()) <= 12, "player damage sits over the player");

        ArenaVisual heavy = visual(Effect.DAMAGE, 12, true, null, 0, false);
        BufferedImage big = canvas();
        draw(big, g -> ArenaFeedbackPainter.paintNumber(g, stage, heavy, 200, "-12", CORAL));
        check(has(big, WHITE), "heavy hits add the white HIT! caption");
        check(!has(monster, WHITE), "small hits have no caption");

        ArenaVisual heavyHeal = visual(Effect.HEAL, 12, true, null, 0, false);
        BufferedImage heal = canvas();
        draw(heal, g -> ArenaFeedbackPainter.paintNumber(g, stage, heavyHeal, 200, "+12", MINT));
        check(!has(heal, WHITE), "caption is reserved for damage, not healing");

        BufferedImage expired = canvas();
        draw(expired, g -> ArenaFeedbackPainter.paintNumber(g, stage, heavy, 900, "-12", CORAL));
        check(painted(expired) == 0, "damage number fades out completely by 900ms");
    }

    private static void verifyCallouts() {
        ArenaStage stage = stage(false, false);
        check(calloutHas(stage, visual(Effect.LINE_CLEAR, 1, false, null, 0, true), 300, PINK), "perfect clear is pink");
        check(calloutHas(stage, visual(Effect.LINE_CLEAR, 4, false, null, 0, false), 300, GOLD), "tetris is gold");
        check(calloutHas(stage, visual(Effect.LINE_CLEAR, 2, false, null, 0, false), 300, MINT), "double is mint");
        check(calloutHas(stage, visual(Effect.LINE_CLEAR, 4, true, null, 0, false), 300, CORAL), "enemy clear is coral");

        BufferedImage single = callout(stage, visual(Effect.LINE_CLEAR, 1, false, null, 0, false), 300);
        BufferedImage triple = callout(stage, visual(Effect.LINE_CLEAR, 3, false, null, 0, false), 300);
        check(bounds(triple).height > bounds(single).height, "bigger clears use bigger text");

        BufferedImage tetris = callout(stage, visual(Effect.LINE_CLEAR, 4, false, null, 0, false), 100);
        check(bounds(tetris).x == 0 && bounds(tetris).width == W, "tetris flashes a full-width band at first");
        BufferedImage afterBand = callout(stage, visual(Effect.LINE_CLEAR, 4, false, null, 0, false), 600);
        check(bounds(afterBand).width < W, "the band is gone after 500ms");
        BufferedImage enemyTetris = callout(stage, visual(Effect.LINE_CLEAR, 4, true, null, 0, false), 100);
        check(bounds(enemyTetris).width < W, "enemy clears never flash the band");
        check(centerX(enemyTetris) < W / 2, "enemy callout stays in the left corner");

        BufferedImage plain = callout(stage, visual(Effect.LINE_CLEAR, 2, false, null, 0, false), 300);
        BufferedImage combo = callout(stage, visual(Effect.LINE_CLEAR, 2, false, null, 3, false), 300);
        check(painted(combo) > painted(plain) && has(combo, WHITE), "combo count is added under the callout");

        BufferedImage gone = callout(stage, visual(Effect.LINE_CLEAR, 2, false, null, 3, false), 1000);
        check(painted(gone) == 0, "callout disappears by 1000ms");

        ArenaStage narrow = new ArenaStage(120, H, false, false, 0, true);
        BufferedImage small = canvas();
        draw(small, g -> ArenaFeedbackPainter.paintCallout(g, narrow, visual(Effect.LINE_CLEAR, 4, false, null, 0, false), 600));
        check(bounds(small).height < bounds(afterBand).height, "narrow stages shrink the callout");
    }

    private static void verifyFeverAndHealing() {
        ArenaStage stage = stage(false, false);
        BufferedImage early = canvas();
        draw(early, g -> ArenaFeedbackPainter.paintFeverBurst(g, stage, 0.1f));
        check(has(early, PINK), "fever burst is pink");
        check(Math.abs(centerX(early) - W / 2) <= 12, "fever burst is centred");
        BufferedImage done = canvas();
        draw(done, g -> ArenaFeedbackPainter.paintFeverBurst(g, stage, 1f));
        check(painted(done) == 0, "fever burst leaves nothing behind");

        BufferedImage low = canvas();
        draw(low, g -> ArenaFeedbackPainter.paintHealing(g, 200, 300, 0.2f));
        BufferedImage high = canvas();
        draw(high, g -> ArenaFeedbackPainter.paintHealing(g, 200, 300, 0.7f));
        BufferedImage over = canvas();
        draw(over, g -> ArenaFeedbackPainter.paintHealing(g, 200, 300, 1f));
        check(bounds(high).y < bounds(low).y, "healing crosses rise");
        check(painted(over) == 0, "healing crosses fade out");
    }

    private static void verifyItemEffects() {
        String[] ids = { "heal", "shield", ITEM_DAMAGE_BOOST, ITEM_GARBAGE_BOMB, "line_cleaner",
            ITEM_FEVER_CHARGE, ITEM_TIME_WARP, ITEM_NULLIFY, "unknown_item" };
        for (String id : ids) {
            BufferedImage image = canvas();
            ArenaVisual use = visual(Effect.ITEM_USE, 0, false, id, 0, false);
            draw(image, g -> ArenaFeedbackPainter.paintItemEffect(g, W, 200, 260, 0.3f, use, GOLD));
            check(painted(image) > 0, id + " draws an effect");
        }

        BufferedImage shield = itemEffect("shield", 0.5f);
        Rectangle ring = bounds(shield);
        check(Math.abs(ring.width - ring.height) <= 2 && Math.abs(ring.x + ring.width / 2 - 200) <= 2,
                "shield is a ring around the target, got " + ring);
        check(alpha(shield, 200, 260) == 0, "shield ring is hollow");

        BufferedImage sweepEarly = itemEffect("line_cleaner", 0.2f);
        BufferedImage sweepLate = itemEffect("line_cleaner", 0.8f);
        check(bounds(sweepEarly).x == 0, "line cleaner sweeps from the left edge");
        check(bounds(sweepLate).width > bounds(sweepEarly).width, "line cleaner sweep advances");

        check(alpha(itemEffect(ITEM_NULLIFY, 0.5f), 200, 260) > 0, "nullify crosses through the target");
        check(alpha(itemEffect(ITEM_TIME_WARP, 0.5f), 200, 260) > 0, "time warp hand starts at the centre");
        check(bounds(itemEffect(ITEM_DAMAGE_BOOST, 0.8f)).y < bounds(itemEffect(ITEM_DAMAGE_BOOST, 0.1f)).y,
                "damage boost arrows rise");

        ArenaStage stage = stage(false, false);
        BufferedImage onPlayer = canvas();
        draw(onPlayer, g -> ArenaFeedbackPainter.paintItemUseVisual(g, stage,
                visual(Effect.ITEM_USE, 0, false, ITEM_TIME_WARP, 0, false), 0.3f));
        BufferedImage onMonster = canvas();
        draw(onMonster, g -> ArenaFeedbackPainter.paintItemUseVisual(g, stage,
                visual(Effect.ITEM_USE, 0, true, ITEM_TIME_WARP, 0, false), 0.3f));
        check(has(onPlayer, new Color(0x7BBEFF)), "time warp uses its own blue");
        check(centerX(onMonster) < centerX(onPlayer), "item effect follows its target");

        check(itemUseHas(stage, ITEM_GARBAGE_BOMB, CORAL), "garbage bomb is coral");
        check(itemUseHas(stage, ITEM_NULLIFY, new Color(0xAD85EC)), "nullify is purple");
        check(itemUseHas(stage, ITEM_FEVER_CHARGE, PINK), "fever charge is pink");
        check(itemUseHas(stage, ITEM_DAMAGE_BOOST, GOLD), "damage boost is gold");
        check(itemUseHas(stage, "heal", MINT) && itemUseHas(stage, "shield", MINT)
                && itemUseHas(stage, "line_cleaner", MINT) && itemUseHas(stage, "mystery", MINT),
                "remaining items fall back to mint");
    }

    // ── ArenaAttackPainter ───────────────────────────────────────────────

    private static void verifyAttackAdvanceStaysInsideStage() {
        int[] widths = { 120, 260, 420, 900 };
        for (int width : widths) {
            for (int mode = 0; mode < 3; mode++) {
                ArenaStage stage = new ArenaStage(width, H, mode == 1, mode == 2, 0, true);
                for (boolean rival : new boolean[] { false, true }) {
                    int advance = ArenaAttackPainter.attackAdvance(stage, rival);
                    check(advance >= 12 && advance <= Math.max(12, Math.round(width * 0.29f)),
                            "advance " + advance + " out of range for width " + width + " mode " + mode);
                }
            }
        }
    }

    private static void verifyPlayerAttackTimeline() {
        ArenaStage stage = stage(false, false);
        ArenaAttackPainter normal = new ArenaAttackPainter(false, false, false, CHAPTER_UNIVERSITY, MonsterTier.NORMAL);
        ArenaAttackPainter fever = new ArenaAttackPainter(false, false, true, CHAPTER_UNIVERSITY, MonsterTier.NORMAL);

        BufferedImage charge = playerAttack(normal, stage, 60);
        check(tinted(charge, CYAN) && !tinted(charge, PINK), "normal attack charges in cyan");
        check(Math.abs(centerX(charge) - stage.playerCenterX()) < stage.portraitW, "charge starts at the attacker");
        check(tinted(playerAttack(fever, stage, 60), PINK), "fever attack charges in pink");

        BufferedImage dashEarly = playerAttack(normal, stage, 150);
        BufferedImage dashLate = playerAttack(normal, stage, 260);
        check(bounds(dashLate).width > bounds(dashEarly).width, "dash trail stretches toward the target");

        BufferedImage impact = playerAttack(normal, stage, 380);
        check(Math.abs(centerX(impact) - stage.monsterX) < stage.monsterSize, "impact lands on the monster");
        check(maxAlpha(impact) > maxAlpha(playerAttack(normal, stage, 680)), "impact fades with time");
        check(painted(playerAttack(normal, stage, 720)) == 0, "attack leaves no residue after it ends");

        ArenaStage wide = stage(true, false);
        ArenaAttackPainter widePainter = new ArenaAttackPainter(true, false, false, CHAPTER_UNIVERSITY, MonsterTier.NORMAL);
        BufferedImage wideImpact = canvas();
        draw(wideImpact, g -> widePainter.paintPlayerAttack(g, wide, 380, 3));
        check(centerX(wideImpact) > W / 2, "wide PvE stage puts the monster on the right");
    }

    private static void verifyMonsterAttackVariants() {
        ArenaStage stage = stage(false, false);
        ArenaAttackPainter melee = new ArenaAttackPainter(false, false, false, CHAPTER_UNIVERSITY, MonsterTier.ELITE);
        BufferedImage meleeHit = monsterAttack(melee, stage, 380);
        check(has(meleeHit, CORAL), "monster melee uses the rival colour");
        check(Math.abs(centerX(meleeHit) - stage.playerCenterX()) < stage.portraitW * 2, "monster melee lands on the player");

        ArenaStage duel = stage(false, true);
        ArenaAttackPainter onlineBoss = new ArenaAttackPainter(false, true, false, CHAPTER_UNIVERSITY, MonsterTier.BOSS);
        BufferedImage duelHit = canvas();
        draw(duelHit, g -> onlineBoss.paintMonsterAttack(g, duel, 200, 1));
        check(tinted(duelHit, CORAL) && !tinted(duelHit, GOLD), "online rivals never use boss projectiles");

        Object[][] chapters = { { CHAPTER_UNIVERSITY, GOLD }, { CHAPTER_GRADUATION, PINK }, { CHAPTER_EMPLOYMENT, CYAN } };
        for (Object[] row : chapters) {
            String chapter = (String) row[0];
            Color motif = (Color) row[1];
            ArenaAttackPainter boss = new ArenaAttackPainter(false, false, false, chapter, MonsterTier.BOSS);
            BufferedImage charge = monsterAttack(boss, stage, 60);
            check(tinted(charge, motif), chapter + " boss charges in the chapter colour");
            BufferedImage flight = monsterAttack(boss, stage, 250);
            check(has(flight, motif), chapter + " boss projectile uses the chapter colour");
            check(has(flight, CORAL), chapter + " boss projectile carries the boss diamond");
            int flightX = centerX(flight);
            check(flightX > Math.min(stage.monsterX, stage.playerCenterX()) - 40
                    && flightX < Math.max(stage.monsterX, stage.playerCenterX()) + 40,
                    chapter + " projectile travels between the fighters");
            BufferedImage impact = monsterAttack(boss, stage, 400);
            check(Math.abs(centerX(impact) - stage.playerCenterX()) < stage.portraitW * 2,
                    chapter + " boss impact lands on the player");
            check(painted(monsterAttack(boss, stage, 760)) == 0, chapter + " boss attack leaves no residue");
        }
        ArenaAttackPainter graduation = new ArenaAttackPainter(false, false, false, CHAPTER_GRADUATION, MonsterTier.BOSS);
        ArenaAttackPainter employment = new ArenaAttackPainter(false, false, false, CHAPTER_EMPLOYMENT, MonsterTier.BOSS);
        check(painted(monsterAttack(graduation, stage, 450)) > painted(monsterAttack(employment, stage, 450)),
                "graduation boss adds falling debris on impact");
    }

    private static void verifyHitFractureWindow() {
        BufferedImage before = canvas();
        draw(before, g -> ArenaAttackPainter.paintHitFracture(g, 200, 260, 90, -1, CYAN));
        BufferedImage hit = canvas();
        draw(hit, g -> ArenaAttackPainter.paintHitFracture(g, 200, 260, 90, 0, CYAN));
        BufferedImage after = canvas();
        draw(after, g -> ArenaAttackPainter.paintHitFracture(g, 200, 260, 90, 180, CYAN));
        check(painted(before) == 0 && painted(after) == 0, "fracture exists only during the 180ms hit window");
        BufferedImage late = canvas();
        draw(late, g -> ArenaAttackPainter.paintHitFracture(g, 200, 260, 90, 250, CYAN));
        check(painted(late) == 0, "nothing is drawn well after the hit window, and no invalid colour is built");
        check(alpha(hit, 200, 260) > 0 && has(hit, CYAN), "fracture marks the contact point");

        BufferedImage burstStart = canvas();
        draw(burstStart, g -> ArenaAttackPainter.paintBurst(g, 200, 260, 0.1f, 2, GOLD, 12));
        BufferedImage burstLate = canvas();
        draw(burstLate, g -> ArenaAttackPainter.paintBurst(g, 200, 260, 0.8f, 2, GOLD, 12));
        check(bounds(burstLate).width > bounds(burstStart).width, "burst particles spread outward");
        BufferedImage debris = canvas();
        draw(debris, g -> ArenaAttackPainter.paintBlockDebris(g, 200, 260, 1f, 2));
        check(painted(debris) == 0, "debris is invisible at the end of its fall");
    }

    // ── ArenaBackdropPainter ─────────────────────────────────────────────

    private static void verifyBackdrops() {
        ArenaStage stage = stage(true, false);
        String[] chapters = { CHAPTER_UNIVERSITY, CHAPTER_GRADUATION, CHAPTER_EMPLOYMENT };
        BufferedImage[] plain = new BufferedImage[chapters.length];
        for (int i = 0; i < chapters.length; i++) {
            plain[i] = backdrop(chapters[i], BackgroundSkin.DEFAULT, false, stage);
            check(painted(plain[i]) == W * H, chapters[i] + " backdrop covers the whole stage");
            check(same(plain[i], backdrop(chapters[i], BackgroundSkin.DEFAULT, false, stage)),
                    chapters[i] + " backdrop is stable between frames");
        }
        check(!same(plain[0], plain[1]) && !same(plain[1], plain[2]) && !same(plain[0], plain[2]),
                "each chapter has its own scenery");

        ArenaStage resized = new ArenaStage(300, 360, true, false, 0, true);
        BufferedImage smaller = new BufferedImage(300, 360, BufferedImage.TYPE_INT_ARGB);
        draw(smaller, g -> new ArenaBackdropPainter(CHAPTER_UNIVERSITY, BackgroundSkin.DEFAULT, false).paint(g, resized));
        check(painted(smaller) == 300 * 360, "backdrop is re-cropped for a resized stage");

        if (BackgroundSkinAssets.isWinterPackReady()) {
            for (int i = 0; i < chapters.length; i++) {
                check(!same(plain[i], backdrop(chapters[i], BackgroundSkin.WINTER, false, stage)),
                        chapters[i] + " winter skin replaces the story backdrop");
                check(same(backdrop(chapters[i], BackgroundSkin.DEFAULT, true, stage),
                        backdrop(chapters[i], BackgroundSkin.WINTER, true, stage)),
                        chapters[i] + " online matches ignore the purchased skin");
            }
        }
        check(same(plain[0], backdrop("unknown-chapter", BackgroundSkin.DEFAULT, false, stage)),
                "unknown chapters fall back to the university backdrop");
    }

    // ── helpers ──────────────────────────────────────────────────────────

    private interface Painter { void paint(Graphics2D g); }

    private static ArenaStage stage(boolean widePve, boolean online) {
        return new ArenaStage(W, H, widePve, online, 0, true);
    }

    private static ArenaVisual visual(Effect effect, int amount, boolean targetMonster, String itemId, int combo, boolean perfect) {
        return new ArenaVisual(effect, amount, targetMonster, 0L, 2, itemId, combo, perfect);
    }

    private static BufferedImage canvas() { return new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB); }

    private static void draw(BufferedImage image, Painter painter) {
        Graphics2D g = image.createGraphics();
        try { painter.paint(g); } finally { g.dispose(); }
    }

    private static BufferedImage callout(ArenaStage stage, ArenaVisual visual, long age) {
        BufferedImage image = canvas();
        draw(image, g -> ArenaFeedbackPainter.paintCallout(g, stage, visual, age));
        return image;
    }

    private static boolean calloutHas(ArenaStage stage, ArenaVisual visual, long age, Color color) {
        return has(callout(stage, visual, age), color);
    }

    private static BufferedImage itemEffect(String id, float progress) {
        BufferedImage image = canvas();
        ArenaVisual use = visual(Effect.ITEM_USE, 0, false, id, 0, false);
        draw(image, g -> ArenaFeedbackPainter.paintItemEffect(g, W, 200, 260, progress, use, GOLD));
        return image;
    }

    private static boolean itemUseHas(ArenaStage stage, String id, Color color) {
        BufferedImage image = canvas();
        draw(image, g -> ArenaFeedbackPainter.paintItemUseVisual(g, stage,
                visual(Effect.ITEM_USE, 0, false, id, 0, false), 0.3f));
        return has(image, color);
    }

    private static BufferedImage playerAttack(ArenaAttackPainter painter, ArenaStage stage, long age) {
        BufferedImage image = canvas();
        draw(image, g -> painter.paintPlayerAttack(g, stage, age, 3));
        return image;
    }

    private static BufferedImage monsterAttack(ArenaAttackPainter painter, ArenaStage stage, long age) {
        BufferedImage image = canvas();
        draw(image, g -> painter.paintMonsterAttack(g, stage, age, 3));
        return image;
    }

    private static BufferedImage backdrop(String chapter, BackgroundSkin skin, boolean online, ArenaStage stage) {
        BufferedImage image = canvas();
        draw(image, g -> new ArenaBackdropPainter(chapter, skin, online).paint(g, stage));
        return image;
    }

    private static int alpha(BufferedImage image, int x, int y) { return image.getRGB(x, y) >>> 24; }

    private static int maxAlpha(BufferedImage image) {
        int max = 0;
        for (int y = 0; y < image.getHeight(); y++)
            for (int x = 0; x < image.getWidth(); x++)
                max = Math.max(max, alpha(image, x, y));
        return max;
    }

    private static int painted(BufferedImage image) {
        int count = 0;
        for (int y = 0; y < image.getHeight(); y++)
            for (int x = 0; x < image.getWidth(); x++)
                if (alpha(image, x, y) != 0) count++;
        return count;
    }

    private static Rectangle bounds(BufferedImage image) {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = -1, maxY = -1;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (alpha(image, x, y) == 0) continue;
                minX = Math.min(minX, x); maxX = Math.max(maxX, x);
                minY = Math.min(minY, y); maxY = Math.max(maxY, y);
            }
        }
        if (maxX < 0) throw new AssertionError("nothing was painted");
        return new Rectangle(minX, minY, maxX - minX + 1, maxY - minY + 1);
    }

    private static int centerX(BufferedImage image) {
        Rectangle box = bounds(image);
        return box.x + box.width / 2;
    }

    /** 반투명 합성과 무관하게, 불투명하게 찍힌 요청 색 픽셀이 하나라도 있는지 본다. */
    private static boolean has(BufferedImage image, Color color) {
        int target = color.getRGB() & 0xFFFFFF;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int argb = image.getRGB(x, y);
                if ((argb >>> 24) >= 200 && near(argb & 0xFFFFFF, target)) return true;
            }
        }
        return false;
    }

    /** 반투명으로 그린 효과까지 포함해 요청 색이 쓰였는지 본다. */
    private static boolean tinted(BufferedImage image, Color color) {
        int target = color.getRGB() & 0xFFFFFF;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int argb = image.getRGB(x, y);
                if ((argb >>> 24) >= 40 && near(argb & 0xFFFFFF, target)) return true;
            }
        }
        return false;
    }

    private static boolean near(int rgb, int target) {
        return Math.abs((rgb >> 16 & 255) - (target >> 16 & 255)) <= 3
                && Math.abs((rgb >> 8 & 255) - (target >> 8 & 255)) <= 3
                && Math.abs((rgb & 255) - (target & 255)) <= 3;
    }

    private static boolean same(BufferedImage a, BufferedImage b) {
        if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) return false;
        for (int y = 0; y < a.getHeight(); y++)
            for (int x = 0; x < a.getWidth(); x++)
                if (a.getRGB(x, y) != b.getRGB(x, y)) return false;
        return true;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private ArenaPaintersTest() { }
}
