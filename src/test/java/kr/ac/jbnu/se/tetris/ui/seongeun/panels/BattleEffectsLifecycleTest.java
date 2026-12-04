package kr.ac.jbnu.se.tetris.ui.seongeun.panels;

import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import kr.ac.jbnu.se.tetris.battle.BattleEvent;
import kr.ac.jbnu.se.tetris.ui.seongeun.Board;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.BattleLog;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.PixelArena;

/** Delayed hits must not leak into a new encounter; deduplication resets only with the encounter. */
public final class BattleEffectsLifecycleTest {
    public static void main(String[] args) throws Exception {
        Fixture[] created = new Fixture[1];
        SwingUtilities.invokeAndWait(() -> created[0] = new Fixture());
        Fixture fixture = created[0];
        SwingUtilities.invokeAndWait(() -> {
            fixture.effects.applyEvents(Arrays.asList(damage(1), damage(1)), "local", false);
            check(fixture.player.attacks == 1 && fixture.feedbackCount == 1, "duplicate event ignored");
            check(fixture.log.texts().size() == 1, "duplicate notice ignored");
            fixture.effects.invalidatePendingEffects();
            fixture.effects.applyEvents(Arrays.asList(damage(1), damage(2)), "local", false);
            check(fixture.player.attacks == 2, "invalidation retains accepted event IDs");
        });
        awaitImpact();
        SwingUtilities.invokeAndWait(() -> {
            check(fixture.enemy.hits == 1, "only the current generation reaches its impact");
            fixture.effects.applyEvents(Arrays.asList(damage(3)), "local", false);
            fixture.effects.reset();
            fixture.effects.applyEvents(Arrays.asList(damage(1)), "local", false);
            check(fixture.player.attacks == 4, "reset permits IDs from the new encounter");
        });
        awaitImpact();
        SwingUtilities.invokeAndWait(() ->
                check(fixture.enemy.hits == 2, "reset cancels old impact and preserves new impact"));
        System.out.println("BattleEffectsLifecycleTest: PASS");
    }

    private static void awaitImpact() throws Exception {
        CountDownLatch elapsed = new CountDownLatch(1);
        SwingUtilities.invokeAndWait(() -> {
            Timer checkpoint = new Timer(PixelArena.IMPACT_MS + 150, event -> elapsed.countDown());
            checkpoint.setRepeats(false);
            checkpoint.start();
        });
        check(elapsed.await(5, TimeUnit.SECONDS), "EDT impact checkpoint completed");
    }

    private static BattleEvent damage(long id) {
        return BattleEvent.fromWire(BattleEvent.Type.DAMAGE, id, "local", "enemy", 7,
                null, null, -1, -1, -1);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static final class Fixture {
        final RecordingBoard player = new RecordingBoard();
        final RecordingBoard enemy = new RecordingBoard();
        final BattleLog log = new BattleLog();
        int feedbackCount;
        final BattleEffects effects = new BattleEffects(new PixelArena(), player, enemy, log,
                text -> feedbackCount++, event -> false, () -> "monster");
    }

    private static final class RecordingBoard extends Board {
        int attacks;
        int hits;
        RecordingBoard() { super(new JLabel(), false); }
        @Override public void showAttack() { attacks++; }
        @Override public void showHit() { hits++; }
    }
}
