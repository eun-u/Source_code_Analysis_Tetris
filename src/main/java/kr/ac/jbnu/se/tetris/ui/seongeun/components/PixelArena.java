package kr.ac.jbnu.se.tetris.ui.seongeun.components;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.imageio.ImageIO;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import kr.ac.jbnu.se.tetris.story.MonsterTier;
import static kr.ac.jbnu.se.tetris.ui.seongeun.components.ArenaMotion.*;
import static kr.ac.jbnu.se.tetris.ui.seongeun.components.ArenaPalette.*;

/*
 - 보드 옆 전투 무대. PvE에서는 몬스터, PvP에서는 양쪽 플레이어를 보여 주고
 - 근접 돌진·피격 경직·화면 흔들림·데미지 숫자·지연 HP 바로 전투 상태를 보여 준다.
 - 피해와 승패는 계산하지 않고 전달받은 상태만 연출한다.
 */
public final class PixelArena extends JComponent {
    // 화면에 표시하는 기본 이름
    private static final String PLAYER_LABEL = "PLAYER";
    private static final String MONSTER_LABEL = "MONSTER";

    public enum Effect {
        ATTACK(ArenaVisual.Effect.ATTACK), MONSTER_ATTACK(ArenaVisual.Effect.MONSTER_ATTACK),
        DAMAGE(ArenaVisual.Effect.DAMAGE), HEAL(ArenaVisual.Effect.HEAL),
        ITEM_ACQUIRE(ArenaVisual.Effect.ITEM_ACQUIRE), ITEM_USE(ArenaVisual.Effect.ITEM_USE),
        LINE_CLEAR(ArenaVisual.Effect.LINE_CLEAR), FEVER(ArenaVisual.Effect.FEVER),
        VICTORY(ArenaVisual.Effect.VICTORY), DEFEAT(ArenaVisual.Effect.DEFEAT);

        private final ArenaVisual.Effect visualEffect;

        Effect(ArenaVisual.Effect visualEffect) { this.visualEffect = visualEffect; }
    }

    private static final BufferedImage PLAYER_IDLE = readArt("/ui/campus-rpg/poses/player-idle.png");
    private static final BufferedImage PLAYER_ART = PLAYER_IDLE != null ? PLAYER_IDLE
            : readArt("/ui/university/avatar_player.png");
    private static final BufferedImage FALLBACK_MONSTER = readArt("/ui/university/avatar_professor.png");
    // 포즈 그림이 아직 없거나 일부만 있을 때는 원본 전투원 그림으로 자연스럽게 돌아간다.
    private static final BufferedImage PLAYER_WINDUP = readArt("/ui/campus-rpg/poses/player-windup.png");
    private static final BufferedImage PLAYER_STRIKE = readArt("/ui/campus-rpg/poses/player-strike.png");
    private static final BufferedImage PLAYER_HURT = readArt("/ui/campus-rpg/poses/player-hurt.png");
    private static final BufferedImage PROFESSOR_WINDUP = readArt("/ui/campus-rpg/poses/professor-windup.png");
    private static final BufferedImage PROFESSOR_STRIKE = readArt("/ui/campus-rpg/poses/professor-strike.png");
    private static final BufferedImage PROFESSOR_HURT = readArt("/ui/campus-rpg/poses/professor-hurt.png");
    private static final Map<String, BufferedImage> ART_CACHE = new ConcurrentHashMap<>();
    private static final Set<String> ART_LOADING = ConcurrentHashMap.newKeySet();
    private static final Map<String, BufferedImage> SCALED = new LinkedHashMap<String, BufferedImage>(16, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> eldest) { return size() > 24; }
    };
    private static final int EFFECT_LIMIT = 24;
    /** 직접 타격이 맞는 시각. 피해 숫자와 HP 감소도 이때 보인다. */
    public static final int IMPACT_MS = ArenaPalette.IMPACT_MS;

    private final ArrayDeque<ArenaVisual> visuals = new ArrayDeque<>();
    private final Timer animation;
    private int playerHp = 100;
    private int playerMax = 100;
    private int monsterHp = 100;
    private int monsterMax = 100;
    private int playerTrailFrom = 100;
    private int monsterTrailFrom = 100;
    private long playerTrailAt;
    private long monsterTrailAt;
    private String playerName = PLAYER_LABEL;
    private String monsterName = MONSTER_LABEL;
    private String monsterArtPath;
    private String chapter = CHAPTER_UNIVERSITY;
    private kr.ac.jbnu.se.tetris.character.BackgroundSkin backgroundSkin =
            kr.ac.jbnu.se.tetris.character.BackgroundSkin.DEFAULT;

    public void setBackgroundSkin(kr.ac.jbnu.se.tetris.character.BackgroundSkin skin) {
        backgroundSkin = skin == null ? kr.ac.jbnu.se.tetris.character.BackgroundSkin.DEFAULT : skin;
        repaint();
    }
    private boolean online;
    private boolean widePve;
    // Safe lanes are measured in arena-local coordinates and updated by BattlePanel layout.
    // They keep character sprites and dialogue out of the HOLD/NEXT and live board regions.
    private int storyLeftLaneEnd = -1;
    private int storyRightLaneStart = -1;
    private MonsterTier pattern = MonsterTier.NORMAL;
    private long playerHitAt = -1;
    private long monsterHitAt = -1;
    private long playerAttackAt = -1;
    private long monsterAttackAt = -1;
    private long playerPlacementAt = -1;
    private long monsterPlacementAt = -1;
    private long shakeAt = -1;
    private int shakePower;
    private boolean feverActive;
    private long finishedAt = -1;
    private long introAt = -1;
    private boolean won;
    private boolean effectsEnabled = true;
    private boolean initialized;
    private int serial;
    // Story-only speech is visual UI state; it never modifies HP, controls or battle rules.
    public enum DialogueSpeaker { PLAYER, MONSTER }
    private DialogueSpeaker dialogueSpeaker;
    private String dialogueText;
    private long dialogueUntil;
    private final Timer dialogueTimer = new Timer(5000, event -> clearDialogue());
    private final ArenaSpeechPainter speechPainter = new ArenaSpeechPainter();
    private final ArenaCombatPose combatPose = new ArenaCombatPose();


    public PixelArena() {
        setPreferredSize(new Dimension(380, 520));
        setMinimumSize(new Dimension(200, 300));
        animation = new Timer(33, event -> {
            expireVisuals();
            repaint();
        });
        animation.setCoalesce(true);
        dialogueTimer.setRepeats(false);
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                if (effectsEnabled && isShowing()) animation.start();
                else animation.stop();
            }
        });
    }

    @Override public void addNotify() {
        super.addNotify();
        if (effectsEnabled && isShowing()) animation.start();
    }

    @Override public void removeNotify() {
        animation.stop();
        super.removeNotify();
    }

    /** Show a speech bubble beside the actor. Only story PvE callers should invoke this. */
    public void showDialogue(DialogueSpeaker speaker, String text) {
        if (speaker == null || text == null || text.trim().isEmpty()) {
            clearDialogue();
            return;
        }
        dialogueSpeaker = speaker;
        dialogueText = text.trim();
        dialogueUntil = System.currentTimeMillis() + 5000;
        dialogueTimer.restart();
        repaint();
    }

    public void clearDialogue() {
        dialogueTimer.stop();
        dialogueSpeaker = null;
        dialogueText = null;
        dialogueUntil = 0;
        repaint();
    }

    /** 몬스터의 등급에 맞춰 무대 조명과 오라 색을 바꾼다. */
    public void setMonsterPattern(MonsterTier pattern) {
        this.pattern = pattern == null ? MonsterTier.NORMAL : pattern;
        repaint();
    }

    /** 상대 아틀라스 키(예: university:0) 또는 /ui/puzzle-rpg/ 경로. */
    public void setMonsterArt(String resourcePath) {
        monsterArtPath = resourcePath;
        if (resourcePath != null && !ART_CACHE.containsKey(resourcePath)
                && ART_LOADING.add(resourcePath)) {
            Thread loader = new Thread(() -> {
                BufferedImage image = resourcePath.startsWith("/ui/puzzle-rpg/")
                        ? readArt(resourcePath) : GameArt.sprite(resourcePath);
                if (image != null) ART_CACHE.put(resourcePath, trim(image));
                ART_LOADING.remove(resourcePath);
                SwingUtilities.invokeLater(this::repaint);
            }, "tetris-arena-art");
            loader.setDaemon(true);
            loader.start();
        }
        repaint();
    }

    public void setOnline(boolean online) {
        this.online = online;
        repaint();
    }

    /** PvE에서 플레이어와 몬스터를 중앙 보드 양옆에 그리는 투명 오버레이 모드. */
    public void setWidePve(boolean enabled) {
        if (widePve == enabled) return;
        widePve = enabled;
        repaint();
    }

    /** Reserved space beside the live boards, used in both story and illustrated PvP. */
    public void setStorySafeLanes(int leftEnd, int rightStart) {
        int left = Math.max(0, leftEnd);
        int right = Math.max(left, rightStart);
        if (storyLeftLaneEnd == left && storyRightLaneStart == right) return;
        storyLeftLaneEnd = left;
        storyRightLaneStart = right;
        speechPainter.setLanes(left, right);
        repaint();
    }

    /** university, graduation, employment에 맞춰 배경 무대를 바꾼다. */
    public void setChapter(String chapter) {
        if (CHAPTER_GRADUATION.equals(chapter) || CHAPTER_EMPLOYMENT.equals(chapter))
            this.chapter = chapter;
        else this.chapter = CHAPTER_UNIVERSITY;
        repaint();
    }

    /** 피버 중에는 무대 테두리가 분홍빛으로 맥동한다. */
    public void setFever(boolean active) {
        if (feverActive != active) { feverActive = active; repaint(); }
    }

    /** 새 전투의 첫 스냅샷을 기준점으로 삼아 이전 상대의 피격 연출을 남기지 않는다. */
    public void resetForEncounter() {
        visuals.clear();
        clearDialogue();
        initialized = false;
        playerName = PLAYER_LABEL;
        monsterName = MONSTER_LABEL;
        playerHp = playerMax = monsterHp = monsterMax = 100;
        playerTrailFrom = monsterTrailFrom = 100;
        playerTrailAt = monsterTrailAt = 0;
        playerHitAt = monsterHitAt = playerAttackAt = monsterAttackAt = shakeAt = -1;
        playerPlacementAt = monsterPlacementAt = -1;
        finishedAt = -1;
        feverActive = false;
        introAt = effectsEnabled ? System.currentTimeMillis() : -1;
        if (isShowing()) animation.start();
        repaint();
    }

    /** 저사양 환경에서 움직임을 멈추고 현재 상태만 그린다. */
    public void setEffectsEnabled(boolean enabled) {
        effectsEnabled = enabled;
        if (enabled && isShowing()) animation.start();
        else {
            animation.stop();
            visuals.clear();
            playerAttackAt = monsterAttackAt = playerHitAt = monsterHitAt = shakeAt = -1;
            playerPlacementAt = monsterPlacementAt = -1;
        }
        repaint();
    }

    public void showEffect(Effect effect, int amount) {
        showEffect(effect, amount, false);
    }

    /** 피스가 놓일 때마다 발판과 자세가 잠깐 반응한다. 실제 공격 판정은 만들지 않는다. */
    public void showPlacement(boolean opponent) {
        if (!effectsEnabled || finishedAt >= 0) return;
        if (opponent) monsterPlacementAt = System.currentTimeMillis();
        else playerPlacementAt = System.currentTimeMillis();
        repaint();
    }

    /** targetMonster는 효과를 받는 쪽이 몬스터(상대)인지 나타낸다. */
    public void showEffect(Effect effect, int amount, boolean targetMonster) {
        if (effect == null) return;
        long now = System.currentTimeMillis();
        if (effect == Effect.VICTORY || effect == Effect.DEFEAT) {
            finishedAt = now;
            won = effect == Effect.VICTORY;
            shake(won ? 10 : 14, now);
        }
        if (!effectsEnabled) { repaint(); return; }
        long start = now;
        if (effect == Effect.ATTACK) playerAttackAt = now;
        if (effect == Effect.MONSTER_ATTACK) monsterAttackAt = now;
        if (effect == Effect.DAMAGE) {
            start = prepareDamageImpact(amount, targetMonster, now);
        }
        add(new ArenaVisual(effect.visualEffect, Math.max(0, amount), targetMonster,
                start, serial++, null, 0, false));
    }

    /* 피해 연출의 착탄 시점과 화면 흔들림을 설정한다. + 피해량과 전투 판정은 변경하지 않는다. */
    private long prepareDamageImpact(
            int amount, boolean targetMonster, long now) {

        // 기존 피해 표시 시점 유지
        long impactAt = now + IMPACT_MS;

        if (targetMonster) {
            monsterHitAt = impactAt;
        } else {
            playerHitAt = impactAt;
        }

        // 기존 화면 흔들림 강도 계산 방식 유지
        int power;

        if (online) {
            power = 6 + Math.min(9, amount / 3);
        } else if (targetMonster) {
            power = 5 + Math.min(8, amount / 3);
        } else {
            power = 8 + Math.min(10, amount / 2);
        }

        shake(power, impactAt);

        return impactAt;
    }

    /* 줄 삭제 문구. 콤보와 퍼펙트 클리어를 함께 크게 띄운다. */
    public void showClear(int lines, int combo, boolean perfect, boolean enemySide) {
        if (!effectsEnabled || lines <= 0) return;
        add(new ArenaVisual(ArenaVisual.Effect.LINE_CLEAR, lines, enemySide, System.currentTimeMillis(), serial++,
                null, Math.max(0, combo), perfect));
    }

    public void showItemEffect(String itemId) { showItemEffect(itemId, false); }

    /* 아이템마다 식별 가능한 연출을 준다. targetMonster는 효과를 받는 쪽이다. */
    public void showItemEffect(String itemId, boolean targetMonster) {
        if (itemId == null || !effectsEnabled) return;
        add(new ArenaVisual(ArenaVisual.Effect.ITEM_USE, 0, targetMonster,
                System.currentTimeMillis(), serial++, itemId, 0, false));
    }

    private void add(ArenaVisual visual) {
        if (visuals.size() >= EFFECT_LIMIT) visuals.removeFirst();
        visuals.addLast(visual);
        if (isShowing()) animation.start();
        repaint();
    }

    private void shake(int power, long at) {
        if (!effectsEnabled) return;
        long now = System.currentTimeMillis();
        boolean active = shakeAt >= 0 && now - shakeAt < 320;
        if (!active || power >= shakePower) { shakePower = power; shakeAt = at; }
    }

    public void update(String player, int hp, int maxHp, String monster, int enemyHp, int enemyMax) {
        String nextPlayer = player == null ? PLAYER_LABEL : player;
        String nextMonster = monster == null ? MONSTER_LABEL : monster;
        long now = System.currentTimeMillis();
        updatePlayerHpEffect(nextPlayer, hp, now);
        updateMonsterHpEffect(nextMonster, enemyHp, now);   
        if (!initialized || !playerName.equals(nextPlayer)) { playerTrailFrom = hp; playerTrailAt = 0; }
        if (!initialized || !monsterName.equals(nextMonster)) { monsterTrailFrom = enemyHp; monsterTrailAt = 0; }
        playerName = nextPlayer;
        monsterName = nextMonster;
        playerHp = Math.max(0, hp);
        playerMax = Math.max(1, maxHp);
        monsterHp = Math.max(0, enemyHp);
        monsterMax = Math.max(1, enemyMax);
        initialized = true;
        repaint();
    }
    private void updatePlayerHpEffect(String nextPlayer, int hp, long now) {
        if (!initialized || !playerName.equals(nextPlayer) || hp == playerHp) {
            return;
        }

        playerTrailFrom = shownTrail(playerTrailFrom, playerHp, playerTrailAt, now);
        playerTrailAt = now;

        if (hp < playerHp) {
            if (effectsEnabled && now - monsterAttackAt > 500) {
                monsterAttackAt = now;
            }
            showEffect(Effect.DAMAGE, playerHp - hp, false);
        } else {
            showEffect(Effect.HEAL, hp - playerHp, false);
        }
    }

    private void updateMonsterHpEffect(String nextMonster, int enemyHp, long now) {
        if (!initialized || !monsterName.equals(nextMonster) || enemyHp == monsterHp) {
            return;
        }

        monsterTrailFrom = shownTrail(monsterTrailFrom, monsterHp, monsterTrailAt, now);
        monsterTrailAt = now;

        if (enemyHp < monsterHp) {
            if (effectsEnabled && now - playerAttackAt > 500) {
                playerAttackAt = now;
            }
            showEffect(Effect.DAMAGE, monsterHp - enemyHp, true);
        } else {
            showEffect(Effect.HEAL, enemyHp - monsterHp, true);
        }
    }

    /* 흰색 '깎인 HP' 조각은 착탄 뒤 잠시 머물렀다가 실제 값으로 줄어든다. */
    private static int shownTrail(int from, int to, long at, long now) {
        if (at <= 0) return to;
        long age = now - at;
        if (age < IMPACT_MS + 350) return from;
        float progress = Math.min(1f, (age - IMPACT_MS - 350) / 450f);
        return Math.round(from + (to - from) * progress);
    }

    private static int shownMain(int from, int to, long at, long now) {
        return at > 0 && now - at < IMPACT_MS ? from : to;
    }

    // ───────────────────────────── 그리기 ─────────────────────────────

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            long now = System.currentTimeMillis();
            ArenaStage stage = new ArenaStage(w, h, widePve, online, storyRightLaneStart, PLAYER_IDLE != null);

            if (!widePve) {
                g.setColor(UniversityPixelTheme.BLACK);
                g.fillRect(0, 0, w, h);
            }
            Graphics2D world = (Graphics2D) g.create();
            int[] shake = shakeOffset(now);
            world.translate(shake[0], shake[1]);
            if (!widePve) paintBackdrop(world, stage, now);
            combatPose.update(effectsEnabled, finishedAt, playerPlacementAt, monsterPlacementAt);
            paintMonster(world, stage, now);
            paintPlayer(world, stage, now);
            paintVisuals(world, stage, now);
            world.dispose();

            paintHitFlash(g, w, h, now);
            paintDanger(g, w, h, now);
            paintPlates(g, stage, now);
            if (!online && widePve && dialogueSpeaker != null && dialogueText != null
                    && now < dialogueUntil) {
                speechPainter.paint(g, stage, dialogueSpeaker == DialogueSpeaker.PLAYER, dialogueText);
            }
            paintIntro(g, stage, now);
            paintFinish(g, stage, now);
            if (!widePve) paintFrame(g, w, h, now);
        } finally { g.dispose(); }
    }

    private int[] shakeOffset(long now) {
        if (shakeAt < 0) return new int[] { 0, 0 };
        long age = now - shakeAt;
        if (age < 0 || age > 300) return new int[] { 0, 0 };
        float fade = 1f - age / 300f;
        int amp = Math.round(shakePower * fade);
        return new int[] { (int) Math.round(Math.sin(age / 14.0) * amp),
                (int) Math.round(Math.cos(age / 11.0) * amp * 0.6) };
    }

    private void paintBackdrop(Graphics2D g, ArenaStage s, long now) {
        int w = s.w;
        int h = s.h;
        Color accent = tierColor();
        new ArenaBackdropPainter(chapter, backgroundSkin, online).paint(g, s);
        // PvE는 몬스터 조명을 키우고, PvP는 양쪽 선수에게 같은 크기의 조명을 준다.
        paintSpotlight(g, s.monsterX, s.monsterFoot, s.monsterSize, s.top, accent);
        if (online) {
            paintSpotlight(g, s.playerCenterX(), s.monsterFoot, s.portraitW, s.top, MINT);
            g.setColor(new Color(255, 247, 232, 85));
            g.fillRect(w / 2 - 1, s.top + 18, 2, s.horizon - s.top - 26);
        }
        paintFighterMark(g, s.monsterX, s.monsterFoot, s.monsterSize, accent, now, monsterPlacementAt);
        paintFighterMark(g, s.playerCenterX(), s.portraitY + s.portraitH,
                s.portraitW, MINT, now, playerPlacementAt);
        // 풍경 위의 상시 입자는 줄이고 실제 공격 때만 큰 광원을 쓴다.
        if (effectsEnabled) {
            for (int i = 0; i < 6; i++) {
                long cycle = 5200 + i * 310;
                float t = ((now + i * 777) % cycle) / (float) cycle;
                int x = Math.floorMod(i * 61 + 7, Math.max(1, w)) + (int) (Math.sin(t * 2 * Math.PI + i) * 10);
                int y = h - Math.round((h - s.top) * t);
                g.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), (int) (55 * Math.sin(t * Math.PI))));
                g.fillRect(x, y, 2, 2);
            }
        }
    }

    private static void paintSpotlight(Graphics2D g, int centerX, int foot, int size, int top, Color color) {
        g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 23));
        g.fillPolygon(new int[] { centerX - 18, centerX + 18, centerX + size / 2 + 20,
                centerX - size / 2 - 20 },
                new int[] { top - 10, top - 10, foot + 8, foot + 8 }, 4);
    }

    /** 입력이 느린 구간에도 두 전투원이 무대에 살아 있음을 보여 주는 낮은 대비의 발판. */
    private void paintFighterMark(Graphics2D g, int x, int foot, int size, Color color,
                                  long now, long placementAt) {
        int half = Math.max(22, size * 2 / 5);
        int glow = effectsEnabled && finishedAt < 0
                ? Math.round(18 + 12 * (1f + (float) Math.sin(now / 680.0)) / 2f) : 18;
        g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), glow));
        g.fillOval(x - half, foot - 8, half * 2, 19);
        g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 100));
        g.drawLine(x - half, foot, x - half / 2, foot);
        g.drawLine(x + half / 2, foot, x + half, foot);
        long age = now - placementAt;
        if (effectsEnabled && placementAt >= 0 && age >= 0 && age < 220) {
            float progress = age / 220f;
            int spread = half + Math.round(12 * progress);
            g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(),
                    Math.round(140 * (1f - progress))));
            g.drawLine(x - spread, foot + 2, x - spread / 2, foot + 2);
            g.drawLine(x + spread / 2, foot + 2, x + spread, foot + 2);
        }
    }

    private Color tierColor() {
        if (online) return CORAL;
        return pattern == MonsterTier.BOSS ? CORAL : GOLD;
    }

    private void paintMonster(Graphics2D g, ArenaStage s, long now) {
        long attackAge = now - monsterAttackAt;
        long hitAge = now - monsterHitAt;

        float bob = effectsEnabled && (attackAge < 0 || attackAge >= 720)
                ? (float) Math.sin(now / 380.0) : 0f;

        int[] position = monsterPosition(s, now, attackAge, hitAge, bob);

        float fall = 0f;
        if (finishedAt >= 0 && won) {
            fall = Math.min(1f, (now - finishedAt) / 900f);
        }
        if (monsterHp <= 0 && finishedAt < 0) {
            fall = 0f;
        }

        paintMonsterShadowAndAura(g, s, now, bob, position, fall);
        paintMonsterSprite(g, s, now, attackAge, hitAge, position, fall);
    }

    // 몬스터 위치 계산 
    private int[] monsterPosition(
        ArenaStage s, long now, long attackAge, long hitAge, float bob) {

        int size = s.monsterSize;
        int x = s.monsterX - size / 2;
        int y = s.monsterFoot - size + Math.round(bob * 4);

        float pose = effectsEnabled ? attackPose(attackAge) : 0f;
        int advance = ArenaAttackPainter.attackAdvance(s, true);

        if (!online && pattern == MonsterTier.BOSS) {
            advance = Math.max(7, advance / 3);
        }

        x += (widePve ? -1 : 1)
                * Math.round(pose * advance);
        y -= attackLift(attackAge, size);

        if (monsterHitAt >= 0 && hitAge >= 0 && hitAge < 300) {
            x -= hitRecoil(hitAge, Math.max(12, size / 9));
            x += (int) Math.round(
                    Math.sin(hitAge / 15.0) * 3
                            * (1f - hitAge / 300f));
            y += hitRecoil(hitAge, Math.max(4, size / 25)) / 2;
        }

        if (introAt >= 0 && now - introAt < 520) {
            float t = (now - introAt) / 520f;
            x -= Math.round(
                    (1 - (1 - (1 - t) * (1 - t))) * s.w * 0.8f);
        }

        return new int[] { x, y };
    }

    // 몬스터 이미지 선택
    private BufferedImage monsterPoseArt(long attackAge, long hitAge) {
        BufferedImage art = online ? PLAYER_ART : null;
        if (!online && monsterArtPath != null) art = ART_CACHE.get(monsterArtPath);

        if (art == null) {
            art = FALLBACK_MONSTER;
        }

        boolean professor = !online
                && (monsterArtPath == null
                        || "university:2".equals(monsterArtPath)
                        || monsterArtPath.endsWith("avatar_professor.png"));

        if (professor) {
            return poseArt(
                    art, PROFESSOR_WINDUP, PROFESSOR_STRIKE,
                    PROFESSOR_HURT, attackAge, hitAge);
        }

        if (online) {
            return poseArt(
                    art, PLAYER_WINDUP, PLAYER_STRIKE,
                    PLAYER_HURT, attackAge, hitAge);
        }

        return art;
    }

    // 몬스터 그림자 및 보스 오라
    private void paintMonsterShadowAndAura(
        Graphics2D g, ArenaStage s, long now,
        float bob, int[] position, float fall) {

        int x = position[0];
        int y = position[1];
        int size = s.monsterSize;

        g.setColor(new Color(0, 0, 0, 110));

        int shadowW = Math.round(size * (0.62f - bob * 0.03f));

        g.fillOval(
                x + size / 2 - shadowW / 2,
                s.monsterFoot - 8, shadowW, 16);

        if (!online && pattern != MonsterTier.NORMAL && fall < 1f) {
            Color aura = tierColor();

            int pulse = effectsEnabled
                    ? (int) (20 * (1 + Math.sin(now / 220.0)))
                    : 20;

            for (int ring = 0; ring < 3; ring++) {
                g.setColor(new Color(
                        aura.getRed(), aura.getGreen(), aura.getBlue(),
                        Math.max(0, 40 - ring * 12 + pulse / 3)));

                int pad = 10 + ring * 12 + pulse / 4;

                g.fillOval(
                        x - pad + size / 10,
                        y - pad + size / 10,
                        size - size / 5 + pad * 2,
                        size - size / 5 + pad * 2);
            }
        }
    }
    // 몬스터 스프라이트 및 피격 연출
    private void paintMonsterSprite(
        Graphics2D g, ArenaStage s, long now,
        long attackAge, long hitAge,
        int[] position, float fall) {

        int x = position[0];
        int y = position[1];
        int size = s.monsterSize;

        BufferedImage art = monsterPoseArt(attackAge, hitAge);

        Composite prior = g.getComposite();

        if (fall > 0) {
            g.setComposite(AlphaComposite.getInstance(
                    AlphaComposite.SRC_OVER,
                    Math.max(0.30f, 1f - fall * 0.70f)));
        }

        boolean mirrored = (online && widePve) || (!online && !widePve);
        BufferedImage sprite = scaled(art, size, size, mirrored);

        if (attackAge >= 130 && attackAge < IMPACT_MS) {
            paintAfterimages(
                    g, sprite, x, y, -1,
                    (attackAge - 130) / (float) (IMPACT_MS - 130));
        }

        combatPose.paintCombatPose(
                g, sprite, x, y, size, size, now,
                attackAge, hitAge, fall, 1,
                finishedAt >= 0 && !won, CORAL);

        g.setComposite(prior);

        if (monsterHitAt >= 0 && hitAge >= 0 && hitAge < 300) {
            float flash = 1f - hitAge / 300f;

            g.setComposite(AlphaComposite.getInstance(
                    AlphaComposite.SRC_OVER, 0.85f * flash));

            combatPose.paintCombatPose(
                    g, silhouette(sprite), x, y,
                    size, size, now, attackAge, hitAge,
                    fall, 1, false, WHITE);

            g.setComposite(prior);

            ArenaAttackPainter.paintHitFracture(
                    g, x + size / 2, y + size / 2,
                    size, hitAge, CORAL);
        }
    }

    private void paintPlayer(Graphics2D g, ArenaStage s, long now) {
        int pw = s.portraitW;
        int ph = s.portraitH;

        long attackAge = now - playerAttackAt;
        long hitAge = now - playerHitAt;

        int[] position = playerPosition(s, now, attackAge, hitAge);
        int x = position[0];
        int y = position[1];

        boolean hit = playerHitAt >= 0 && hitAge >= 0 && hitAge < 300;

        float fall = finishedAt >= 0 && !won
                ? Math.min(1f, (now - finishedAt) / 900f)
                : 0f;

        Color trim = feverActive ? PINK : MINT;

        BufferedImage playerArt = poseArt(
                PLAYER_ART, PLAYER_WINDUP, PLAYER_STRIKE,
                PLAYER_HURT, attackAge, hitAge);

        BufferedImage sprite = playerArt == null
                ? null
                : scaled(playerArt, pw, ph, !widePve);

        if (sprite != null && attackAge >= 130 && attackAge < IMPACT_MS) {
            paintAfterimages(
                    g, sprite, x, y, 1,
                    (attackAge - 130) / (float) (IMPACT_MS - 130));
        }

        // 플레이어 그림자
        g.setColor(new Color(0, 0, 0, 100));
        g.fillOval(x + pw / 8, s.portraitY + ph - 4, pw * 3 / 4, 11);

        paintPlayerPortraitFrame(g, x, y, pw, ph, trim);

        Composite prior = g.getComposite();

        if (fall > 0) {
            g.setComposite(AlphaComposite.getInstance(
                    AlphaComposite.SRC_OVER,
                    Math.max(0.30f, 1f - fall * 0.70f)));
        }

        combatPose.paintCombatPose(
                g, sprite, x, y, pw, ph, now,
                attackAge, hitAge, fall, -1,
                finishedAt >= 0 && won, MINT);

        g.setComposite(prior);

        if (hit) {
            ArenaAttackPainter.paintHitFracture(
                    g, x + pw / 2, y + ph / 2,
                    Math.min(pw, ph), hitAge, CORAL);
        }

        paintPlayerNameplate(g, x, y, ph, trim);
    }
    // 플레이어 위치 계산
    private int[] playerPosition(
        ArenaStage s, long now, long attackAge, long hitAge) {

        int x = s.portraitX;
        int y = s.portraitY;
        int pw = s.portraitW;
        int ph = s.portraitH;

        float pose = effectsEnabled ? attackPose(attackAge) : 0f;
        int advance = ArenaAttackPainter.attackAdvance(s, false);

        x += (widePve ? 1 : -1)
                * Math.round(pose * advance);

        y -= attackLift(attackAge, ph);

        if (effectsEnabled && (attackAge < 0 || attackAge >= 720)) {
            y += Math.round(
                    Math.sin(now / (online ? 380.0 : 430.0))
                            * (online ? 4 : 2));
        }

        if (playerHitAt >= 0 && hitAge >= 0 && hitAge < 300) {
            x += hitRecoil(
                    hitAge,
                    online ? Math.max(12, pw / 9) : Math.max(12, pw / 5));

            x += (int) Math.round(
                    Math.sin(hitAge / 14.0) * 3
                            * (1f - hitAge / 300f));

            y += hitRecoil(hitAge, Math.max(5, ph / 9)) / 2;
        }

        return new int[] { x, y };
    }

    // 플레이어 초상화 테두리
    private static void paintPlayerPortraitFrame(
        Graphics2D g, int x, int y,
        int pw, int ph, Color trim) {

        if (PLAYER_IDLE != null) {
            return;
        }

        // 이전 초상화 이미지의 액자 테두리 유지
        g.setColor(UniversityPixelTheme.BLACK);
        g.fillRect(x + 4, y + 4, pw + 4, ph + 4);

        g.setColor(trim);
        g.fillRect(x - 3, y - 3, pw + 6, ph + 6);

        g.setColor(UniversityPixelTheme.BLACK);
        g.fillRect(x - 1, y - 1, pw + 2, ph + 2);
    }

    // 플레이어 이름표
    private void paintPlayerNameplate(
        Graphics2D g, int x, int y, int ph, Color trim) {

        g.setFont(UniversityPixelTheme.font(11, Font.BOLD));

        String label = online ? "YOU" : PLAYER_LABEL;
        FontMetrics metrics = g.getFontMetrics();

        g.setColor(trim);
        g.fillRect(
                x - 3, y + ph + 3,
                metrics.stringWidth(label) + 10, 15);

        g.setColor(UniversityPixelTheme.BLACK);
        g.drawString(label, x + 2, y + ph + 14);
    }

    private void paintVisuals(Graphics2D g, ArenaStage s, long now) {
        ArenaAttackPainter attackPainter = new ArenaAttackPainter(widePve, online, feverActive, chapter, pattern);
        for (ArenaVisual visual : visuals) {
            long age = now - visual.started;
            int duration = duration(visual.effect);

            if (age < 0 || age > duration) {
                continue;
            }

            float p = age / (float) duration;

            paintVisualEffect(g, s, visual, age, p, attackPainter);
        }
    }

    private void paintVisualEffect(
        Graphics2D g, ArenaStage s, ArenaVisual visual,
        long age, float p, ArenaAttackPainter attackPainter) {

        switch (visual.effect) {
            case ATTACK:
                attackPainter.paintPlayerAttack(g, s, age, visual.serial);
                break;

            case MONSTER_ATTACK:
                attackPainter.paintMonsterAttack(g, s, age, visual.serial);
                break;

            case DAMAGE:
                ArenaFeedbackPainter.paintNumber(
                        g, s, visual, age,
                        "-" + visual.amount,
                        visual.targetMonster ? CYAN : CORAL);
                break;

            case HEAL:
                ArenaFeedbackPainter.paintHealing(
                        g,
                        visual.targetMonster
                                ? s.monsterX : s.playerCenterX(),
                        visual.targetMonster
                                ? s.monsterCenterY() : s.playerCenterY(),
                        p);

                ArenaFeedbackPainter.paintNumber(
                        g, s, visual, age,
                        "+" + visual.amount, MINT);
                break;

            case LINE_CLEAR:
                ArenaFeedbackPainter.paintCallout(g, s, visual, age);
                break;

            case ITEM_ACQUIRE:
                paintItemAcquisition(g, s, visual, p);
                break;

            case ITEM_USE:
                ArenaFeedbackPainter.paintItemUseVisual(g, s, visual, p);
                break;

            case FEVER:
                ArenaFeedbackPainter.paintFeverBurst(g, s, p);
                break;

            default:
                break;
        }
    }

    private static void paintItemAcquisition(Graphics2D g, ArenaStage s, ArenaVisual visual, float p) {
        int x = visual.targetMonster ? s.monsterX : s.playerCenterX();
        int y = visual.targetMonster ? s.monsterCenterY() : s.portraitY;
        ArenaAttackPainter.paintBurst(g, x, y, p, visual.serial, GOLD, 12);
        ArenaFeedbackPainter.paintFloating(g, x + (visual.targetMonster ? 0 : 20),
                y - 10, p, "ITEM GET!", GOLD, 14);
    }

    private static BufferedImage poseArt(BufferedImage base, BufferedImage windup, BufferedImage strike,
                                         BufferedImage hurt, long attackAge, long hitAge) {
        if (hitAge >= 0 && hitAge < 300 && hurt != null) return hurt;
        if (attackAge >= 0 && attackAge < 130 && windup != null) return windup;
        if (attackAge >= 130 && attackAge < 425 && strike != null) return strike;
        return base;
    }

    private void paintHitFlash(Graphics2D g, int w, int h, long now) {
        if (playerHitAt >= 0 && now - playerHitAt >= 0 && now - playerHitAt < 260) {
            float t = 1f - (now - playerHitAt) / 260f;
            g.setColor(new Color(243, 116, 94, (int) (112 * t)));
            g.fillRect(online ? w / 2 : 0, 0, online ? w - w / 2 : w, h);
            g.setColor(new Color(255, 207, 172, (int) (220 * t)));
            g.fillRect(online ? w / 2 : w - 5, 0, 5, h);
        }
        if (monsterHitAt >= 0 && now - monsterHitAt >= 0 && now - monsterHitAt < 240) {
            float t = 1f - (now - monsterHitAt) / 240f;
            g.setColor(new Color(255, 240, 184, Math.max(0, (int) (105 * t))));
            g.fillRect(0, 0, online ? w / 2 : w, h);
            g.setColor(new Color(255, 231, 156, (int) (210 * t)));
            g.fillRect(0, 0, 5, h);
        }
    }

    /** HP가 30% 이하이면 화면 가장자리에 붉은 맥박을 준다. */
    private void paintDanger(Graphics2D g, int w, int h, long now) {
        if (!initialized || playerHp <= 0 || playerHp * 10 > playerMax * 3 || finishedAt >= 0) return;
        int alpha = effectsEnabled ? (int) (70 + 60 * Math.sin(now / 160.0)) : 90;
        for (int i = 0; i < 4; i++) {
            g.setColor(new Color(230, 119, 99, Math.max(0, alpha - i * 22)));
            g.fillRect(i * 4, 0, 4, h);
            g.fillRect(w - (i + 1) * 4, 0, 4, h);
            g.fillRect(0, i * 4, w, 4);
            g.fillRect(0, h - (i + 1) * 4, w, 4);
        }
    }

    private void paintPlates(Graphics2D g, ArenaStage s, long now) {
        if (widePve) {
            int playerMain = shownMain(playerTrailFrom, playerHp, playerTrailAt, now);
            int playerTrail = shownTrail(playerTrailFrom, playerHp, playerTrailAt, now);
            int monsterMain = shownMain(monsterTrailFrom, monsterHp, monsterTrailAt, now);
            int monsterTrail = shownTrail(monsterTrailFrom, monsterHp, monsterTrailAt, now);

            int hpWidth = Math.min(150, Math.max(110, s.w / 8));
            int playerX = Math.max(6, Math.min(s.w - hpWidth - 6, s.playerCenterX() - hpWidth / 2));
            int monsterX = Math.max(6, Math.min(s.w - hpWidth - 6, s.monsterX - hpWidth / 2));
            int playerY = Math.max(48, s.portraitY - 42);
            int monsterY = Math.max(48, s.monsterFoot - s.monsterSize - 42);

            paintReferenceHpBar(g, playerX, playerY, hpWidth, playerMain, playerTrail, playerHp, playerMax, false);
            paintReferenceHpBar(g, monsterX, monsterY, hpWidth, monsterMain, monsterTrail, monsterHp, monsterMax, true);
            if (online) {
                paintOnlineNameBadge(g, playerX, playerY - 35, hpWidth, playerName);
                paintOnlineNameBadge(g, monsterX, monsterY - 35, hpWidth, monsterName);
            }
            return;
        }
        int monsterMain = shownMain(monsterTrailFrom, monsterHp, monsterTrailAt, now);
        int monsterTrail = shownTrail(monsterTrailFrom, monsterHp, monsterTrailAt, now);
        String tier = MONSTER_LABEL;
        if (online) tier = "RIVAL";
        else if (pattern == MonsterTier.BOSS) tier = "BOSS";
        else if (pattern == MonsterTier.ELITE) tier = "ELITE";
        paintHpPlate(g, 8, 8, s.w - 16, 46, monsterName, tier, monsterMain, monsterTrail, monsterMax,
                CORAL, now - monsterHitAt >= 0 && now - monsterHitAt < 200 && monsterHitAt >= 0);
        int playerMain = shownMain(playerTrailFrom, playerHp, playerTrailAt, now);
        int playerTrail = shownTrail(playerTrailFrom, playerHp, playerTrailAt, now);
        String playerTier = "HP";
        if (feverActive) playerTier = "FEVER";
        else if (online) playerTier = "YOU";
        paintHpPlate(g, 8, s.h - 52, s.w - 16, 44, playerName, playerTier, playerMain, playerTrail,
                playerMax, feverActive ? PINK : MINT,
                now - playerHitAt >= 0 && now - playerHitAt < 200 && playerHitAt >= 0);
    }

    /** A compact paper nameplate sits over each PvP HP bar, outside the playable board. */
    private static void paintOnlineNameBadge(Graphics2D graphics, int x, int y, int width, String name) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(0x422B22));
            g.fillRoundRect(x, y, width, 31, 19, 19);
            g.setColor(new Color(0xF6D7A5));
            g.fillRoundRect(x + 3, y + 3, width - 6, 25, 15, 15);
            g.setFont(UniversityPixelTheme.font(13, Font.BOLD));
            FontMetrics metrics = g.getFontMetrics();
            String display = name == null ? "" : name;
            while (!display.isEmpty() && metrics.stringWidth(display) > width - 15)
                display = display.substring(0, display.length() - 1);
            g.setColor(new Color(0x422B22));
            g.drawString(display, x + Math.max(6, (width - metrics.stringWidth(display)) / 2), y + 21);
        } finally {
            g.dispose();
        }
    }

    /** PvE HP: 흰색 테두리 숫자 + 도톰한 녹색/빨간색 캡슐 게이지. */
    private static void paintReferenceHpBar(Graphics2D graphics, int x, int y, int width,
                                            int main, int trail, int hp, int max, boolean enemy) {
        if (width <= 18) return;
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int maxHp = Math.max(1, max);
            String numbers = Math.max(0, hp) + "/" + maxHp;
            g.setFont(UniversityPixelTheme.font(15, Font.BOLD));
            FontMetrics fm = g.getFontMetrics();
            int textX = x + (width - fm.stringWidth(numbers)) / 2;
            int textY = y + fm.getAscent();
            g.setColor(new Color(0x1F1D1B));
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (dx != 0 || dy != 0) g.drawString(numbers, textX + dx, textY + dy);
                }
            }
            g.setColor(Color.WHITE);
            g.drawString(numbers, textX, textY);

            int bx = x + 1;
            int barY = y + 21;
            int bw = width - 2;
            int barH = 20;
            int innerX = bx + 3;
            int innerY = barY + 3;
            int innerW = bw - 6;
            int innerH = barH - 6;
            g.setColor(new Color(0x101818));
            g.fillRoundRect(bx, barY, bw, barH, 18, 18);
            g.setColor(new Color(0x3B4142));
            g.fillRoundRect(innerX, innerY, innerW, innerH, 13, 13);

            java.awt.Shape oldClip = g.getClip();
            g.clip(new java.awt.geom.RoundRectangle2D.Float(innerX, innerY, innerW, innerH, 13, 13));
            int trailW = (int) Math.round(innerW * Math.max(0, Math.min(maxHp, trail)) / (double) maxHp);
            int mainW = (int) Math.round(innerW * Math.max(0, Math.min(maxHp, main)) / (double) maxHp);
            g.setColor(new Color(0xF1E8C9));
            g.fillRect(innerX, innerY, trailW, innerH);
            g.setColor(enemy ? new Color(0xF35B50) : new Color(0x87E765));
            g.fillRect(innerX, innerY, mainW, innerH);
            g.setColor(new Color(255, 255, 255, 78));
            g.fillRect(innerX, innerY + 1, mainW, Math.max(2, innerH / 3));
            g.setClip(oldClip);
        } finally {
            g.dispose();
        }
    }

    private static void paintHpPlate(Graphics2D g, int x, int y, int width, int height, String name, String tag,
                                     int main, int trail, int max, Color fill, boolean flash) {
        g.setColor(UniversityPixelTheme.BLACK);
        g.fillRect(x, y, width, height);
        g.setColor(flash ? new Color(0xF4D6CB) : UniversityPixelTheme.PANEL);
        g.fillRect(x + 2, y + 2, width - 4, height - 4);
        g.setFont(UniversityPixelTheme.font(10, Font.BOLD));
        FontMetrics tagMetrics = g.getFontMetrics();
        int tagWidth = tagMetrics.stringWidth(tag) + 10;
        g.setColor(fill);
        g.fillRect(x + 6, y + 6, tagWidth, 14);
        g.setColor(UniversityPixelTheme.readableOn(fill));
        g.drawString(tag, x + 11, y + 17);
        boolean compact = width < 200;
        g.setFont(UniversityPixelTheme.font(compact ? 11 : 13, Font.BOLD));
        FontMetrics metrics = g.getFontMetrics();
        String numbers = compact ? main + "/" + max : main + " / " + max;
        int numbersWidth = metrics.stringWidth(numbers);
        int numbersX = x + width - numbersWidth - 8;
        int nameX = x + tagWidth + 12;
        if (!compact && numbersX > nameX) {
            String fittedName = fit(name, metrics, numbersX - nameX - 5);
            if (!fittedName.isEmpty()) {
                g.setColor(UniversityPixelTheme.TEXT);
                g.drawString(fittedName, nameX, y + 18);
            }
        }
        g.setColor(main * 10 <= max * 3 ? CORAL : UniversityPixelTheme.TEXT_SUB);
        g.drawString(numbers, numbersX, y + 18);
        int barX = x + 6;
        int barY = y + 24;
        int barW = width - 12;
        int barH = height - 30;
        g.setColor(UniversityPixelTheme.BLACK);
        g.fillRect(barX, barY, barW, barH);
        g.setColor(UniversityPixelTheme.PANEL_LIGHT);
        g.fillRect(barX + 2, barY + 2, barW - 4, barH - 4);
        int inner = barW - 4;
        int trailW = (int) ((long) inner * Math.max(0, trail) / max);
        int mainW = (int) ((long) inner * Math.max(0, main) / max);
        g.setColor(WHITE);
        g.fillRect(barX + 2, barY + 2, trailW, barH - 4);
        Color barColor = main * 10 <= max * 3 ? CORAL : fill;
        g.setColor(barColor);
        g.fillRect(barX + 2, barY + 2, mainW, barH - 4);
        g.setColor(new Color(255, 255, 255, 80));
        g.fillRect(barX + 2, barY + 2, mainW, Math.max(1, (barH - 4) / 3));
        g.setColor(new Color(0, 0, 0, 90));
        for (int tick = barX + 2 + inner / 10; tick < barX + barW - 2; tick += Math.max(4, inner / 10))
            g.fillRect(tick, barY + 2, 1, barH - 4);
    }

    /** 전투 시작 안내: 상대 이름과 READY → FIGHT! */
    private void paintIntro(Graphics2D g, ArenaStage s, long now) {
        // PvE는 중앙 보드가 무대 위에 놓여 READY/FIGHT 배너가 뒤에 가려진다.
        // 진행을 가리는 중복 연출을 제거하고 온라인 대전의 시작 연출만 유지한다.
        if (widePve && !online) return;
        if (introAt < 0 || finishedAt >= 0) return;
        long age = now - introAt;
        if (age > 1500) { introAt = -1; return; }
        int y = s.calloutY() + 10;
        int bandH = Math.min(64, s.w / 4);
        float open = Math.min(1f, age / 180f);
        float close = age > 1250 ? (age - 1250) / 250f : 0f;
        int bandW = Math.round(s.w * open * (1 - close));
        g.setColor(new Color(3, 3, 13, 220));
        g.fillRect((s.w - bandW) / 2, y - bandH + 12, bandW, bandH);
        g.setColor(GOLD);
        g.fillRect((s.w - bandW) / 2, y - bandH + 12, bandW, 3);
        g.fillRect((s.w - bandW) / 2, y + 9, bandW, 3);
        if (close > 0) return;
        if (age < 700) {
            ArenaFeedbackPainter.drawPop(g, "VS  " + monsterName, s.w / 2, y - bandH + 30, 13, 1f, UniversityPixelTheme.TEXT_ON_DARK, Math.min(255, (int) (age * 2)));
            ArenaFeedbackPainter.drawPop(g, "READY?", s.w / 2, y, Math.min(40, s.w / 6), age < 140 ? 0.6f + age / 350f : 1f, WHITE, 255);
        } else {
            long fight = age - 700;
            float pop = fight < 120 ? 2.2f - 1.2f * (fight / 120f) : 1f;
            ArenaFeedbackPainter.drawPop(g, "FIGHT!", s.w / 2, y, Math.min(46, s.w / 5), pop, GOLD, 255);
        }
    }

    private void paintFinish(Graphics2D g, ArenaStage s, long now) {
        if (finishedAt < 0) return;
        long age = now - finishedAt;
        if (!effectsEnabled) age = 2000;
        float p = Math.min(1f, age / 500f);
        g.setColor(new Color(5, 4, 20, Math.round(120 * p)));
        g.fillRect(0, s.top - 4, s.w, s.bottom - s.top + 8);
        String text = "DEFEAT";
        if (won) text = online ? "WIN!" : "K.O.!";
        Color color = won ? GOLD : CORAL;
        int y = s.calloutY() + 10;
        float band = Math.min(1f, age / 220f);
        g.setColor(UniversityPixelTheme.BLACK);
        int bandH = Math.min(70, s.w / 4);
        g.fillRect(0, y - bandH + 12, Math.round(s.w * band), bandH);
        g.setColor(color);
        g.fillRect(0, y - bandH + 12, Math.round(s.w * band), 3);
        g.fillRect(s.w - Math.round(s.w * band), y + 9, Math.round(s.w * band), 3);
        float pop = age < 160 ? 2f - age / 160f : 1f;
        ArenaFeedbackPainter.drawPop(g, text, s.w / 2, y, Math.min(48, s.w / 5), pop, color, 255);
        if (won && age < 1200) ArenaAttackPainter.paintBurst(g, s.w / 2, y - 14, Math.min(1f, age / 1200f), 3, GOLD, 24);
    }

    private void paintFrame(Graphics2D g, int w, int h, long now) {
        Color frame = feverActive && effectsEnabled
                ? Color.getHSBColor((now % 1500) / 1500f, 0.55f, 1f) : UniversityPixelTheme.LINE;
        g.setColor(UniversityPixelTheme.BLACK);
        g.drawRect(0, 0, w - 1, h - 1);
        g.setColor(frame);
        g.drawRect(1, 1, w - 3, h - 3);
        if (feverActive) g.drawRect(2, 2, w - 5, h - 5);
    }

    private static int duration(ArenaVisual.Effect effect) {
        switch (effect) {
            case ATTACK: case MONSTER_ATTACK: return IMPACT_MS + 380;
            case DAMAGE: case HEAL: return 900;
            case LINE_CLEAR: return 1000;
            case FEVER: return 1200;
            case VICTORY: case DEFEAT: return 0;
            default: return 900;
        }
    }

    /** 돌진 중 원래 자리에 남는 잔상. 좌우 방향은 대상의 이동 반대편이다. */
    private static void paintAfterimages(Graphics2D g, BufferedImage sprite, int x, int y, int direction, float phase) {
        Composite prior = g.getComposite();
        float fade = 1f - Math.abs(phase - 0.55f) * 1.3f;
        for (int i = 3; i >= 1; i--) {
            float opacity = Math.max(0.03f, (0.16f - i * 0.025f) * fade);
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, opacity));
            g.drawImage(sprite, x + direction * i * 12, y + i * 3, null);
        }
        g.setComposite(prior);
    }

    private void expireVisuals() {
        long now = System.currentTimeMillis();
        visuals.removeIf(visual -> now - visual.started > duration(visual.effect) && now >= visual.started);
    }

    private static String fit(String text, FontMetrics metrics, int maxWidth) {
        if (maxWidth <= 0) return "";
        String value = text == null ? "" : text;
        if (metrics.stringWidth(value) <= maxWidth) return value;
        while (!value.isEmpty() && metrics.stringWidth(value + "…") > maxWidth)
            value = value.substring(0, value.length() - 1);
        return value.isEmpty() ? "" : value + "…";
    }

    /** 크기·좌우 반전별로 축소한 그림을 보관해 매 프레임 큰 원본을 다시 줄이지 않는다. */
    private static BufferedImage scaled(BufferedImage source, int width, int height, boolean mirrored) {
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
    private static BufferedImage silhouette(BufferedImage source) {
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
    private static BufferedImage trim(BufferedImage source) {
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

    private static BufferedImage readArt(String path) {
        try (InputStream stream = PixelArena.class.getResourceAsStream(path)) {
            return stream == null ? null : ImageIO.read(stream);
        } catch (IOException exception) { return null; }
    }

}
