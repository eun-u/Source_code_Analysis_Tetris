package kr.ac.jbnu.se.tetris.ui.seongeun.panels;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javax.swing.Timer;
import kr.ac.jbnu.se.tetris.audio.AudioService;
import kr.ac.jbnu.se.tetris.battle.BattleEvent;
import kr.ac.jbnu.se.tetris.battle.ParticipantState;
import kr.ac.jbnu.se.tetris.core.BoardState;
import kr.ac.jbnu.se.tetris.core.GameEvent;
import kr.ac.jbnu.se.tetris.ui.seongeun.Board;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.BattleLog;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.PixelArena;

/** Owns event deduplication, snapshot transitions and delayed combat feedback on the EDT. */
final class BattleEffects {
    private final PixelArena arena;
    private final Board playerBoard;
    private final Board enemyBoard;
    private final BattleLog battleLog;
    private final Consumer<String> feedback;
    private final Predicate<BattleEvent> oreFlight;
    private final Supplier<String> enemyLabel;
    private AudioService audio;
    private long lastEventId;
    private ParticipantState previousLocal;
    private ParticipantState previousEnemy;
    private int feedbackGeneration;

    BattleEffects(PixelArena arena, Board playerBoard, Board enemyBoard, BattleLog battleLog,
                  Consumer<String> feedback, Predicate<BattleEvent> oreFlight, Supplier<String> enemyLabel) {
        this.arena = arena;
        this.playerBoard = playerBoard;
        this.enemyBoard = enemyBoard;
        this.battleLog = battleLog;
        this.feedback = feedback;
        this.oreFlight = oreFlight;
        this.enemyLabel = enemyLabel;
    }

    void setAudio(AudioService service) { audio = service; }

    void invalidatePendingEffects() { feedbackGeneration++; }

    void reset() {
        invalidatePendingEffects();
        previousLocal = previousEnemy = null;
        lastEventId = 0;
    }

    void update(ParticipantState local, ParticipantState enemy, boolean online) {
        playStateChangeEffects(local, enemy, online);
        previousLocal = local;
        previousEnemy = enemy;
    }

    private void sound(AudioService.Event event) { if (audio != null) audio.play(event); }

    private void soundAtImpact(AudioService.Event event) {
        if (audio == null) return;
        final int generation = feedbackGeneration;
        Timer timer = new Timer(PixelArena.IMPACT_MS, action -> {
            if (generation == feedbackGeneration) sound(event);
        });
        timer.setRepeats(false);
        timer.start();
    }

    private void showHitAtImpact(Board target) {
        final int generation = feedbackGeneration;
        Timer timer = new Timer(PixelArena.IMPACT_MS, action -> {
            if (generation == feedbackGeneration) target.showHit();
        });
        timer.setRepeats(false);
        timer.start();
    }

    void applyEvents(List<BattleEvent> events, String localId, boolean online) {
        if (events == null || events.isEmpty()) return;
        // Reject repeated wire events before updating either visuals or combat notices.
        List<BattleEvent> accepted = new ArrayList<BattleEvent>();
        for (BattleEvent event : events) {
            if (event.getEventId() <= lastEventId) continue;
            lastEventId = event.getEventId();
            if (!online) accepted.add(event);
            applyEvent(event, localId);
        }
        // Render completed notices only once all related events in this engine update are known.
        if (!online) recordBattleNotices(accepted, localId);
    }

    private void applyEvent(BattleEvent event, String localId) {
        boolean local = localId != null && localId.equals(event.getActorId());
        Board board = local ? playerBoard : enemyBoard;
        if (event.getType() == BattleEvent.Type.DAMAGE) {
            showDamageEvent(event, local);
        } else if (event.getType() == BattleEvent.Type.GARBAGE_RECEIVED) {
            board.showGarbage();
        } else if (event.getType() == BattleEvent.Type.ITEM_ACQUIRED) {
            showItemAcquired(event, local);
        } else if (event.getType() == BattleEvent.Type.ITEM_USED) {
            showItemUsed(event, localId);
        } else if (event.getType() == BattleEvent.Type.ITEM_REMOVED) {
            if (localId != null && localId.equals(event.getTargetId())) feedback.accept("아이템이 무효화됨 · " + ItemLabels.name(event.getReason()));
        } else if (event.getType() == BattleEvent.Type.CORE_EVENT && event.getCoreEvent() != null) {
            showCoreEvent(event.getCoreEvent(), board, local);
        }
    }

    private void showDamageEvent(BattleEvent event, boolean local) {
        if (local) { playerBoard.showAttack(); showHitAtImpact(enemyBoard); }
        else { enemyBoard.showAttack(); showHitAtImpact(playerBoard); }
        showAttackFeedback(local, event.getAmount());
    }

    private void showAttackFeedback(boolean targetMonster, int damage) {
        arena.showEffect(targetMonster ? PixelArena.Effect.ATTACK : PixelArena.Effect.MONSTER_ATTACK,
                damage, targetMonster);
        soundAtImpact(targetMonster ? AudioService.Event.ATTACK : AudioService.Event.HIT);
        feedback.accept((targetMonster ? "공격 적중  " : "피격  ") + damage + " DAMAGE");
    }

    private void showItemAcquired(BattleEvent event, boolean local) {
        boolean mined = local && oreFlight.test(event);
        if (!mined) arena.showEffect(PixelArena.Effect.ITEM_ACQUIRE, event.getAmount(), !local);
        if (local) {
            sound(AudioService.Event.ITEM_ACQUIRE);
            feedback.accept((mined ? "광석 채굴 · " : "아이템 획득 · ") + ItemLabels.name(event.getReason()));
        }
    }

    private void showItemUsed(BattleEvent event, String localId) {
        boolean local = localId != null && localId.equals(event.getActorId());
        boolean targetMonster = localId != null && !localId.equals(event.getTargetId());
        arena.showItemEffect(event.getReason(), targetMonster); sound(AudioService.Event.ITEM_USE);
        if (local) feedback.accept("아이템 사용 · " + ItemLabels.name(event.getReason()));
    }

    private void showCoreEvent(GameEvent core, Board board, boolean local) {
        if (core.getType() == GameEvent.Type.PIECE_PLACED) {
            board.showPlacement(core.getPiece(), core.getX(), core.getY());
            arena.showPlacement(!local);
            if (local) sound(AudioService.Event.DROP);
        } else if (core.getType() == GameEvent.Type.LINE_CLEAR) {
            board.showLineClear(core.getLineCount(), core.getCombo(), core.isPerfectClear());
            arena.showClear(core.getLineCount(), core.getCombo(), core.isPerfectClear(), !local);
            if (local) sound(AudioService.Event.LINE_CLEAR);
        } else if (local && core.getType() == GameEvent.Type.PIECE_ROTATED) {
            sound(AudioService.Event.ROTATE);
        }
    }

    private void recordBattleNotices(List<BattleEvent> events, String localId) {
        BattleNoticeBuilder builder = new BattleNoticeBuilder(enemyLabel.get());
        for (BattleEvent event : events) builder.add(event, localId);
        for (BattleNoticeBuilder.BattleNotice notice : builder.notices()) battleLog.push(notice.side(), notice.text());
    }

    private void playStateChangeEffects(ParticipantState local, ParticipantState enemy, boolean online) {
        if (previousLocal != null && local.getHp() > previousLocal.getHp()) sound(AudioService.Event.HEAL);
        if (previousEnemy != null && enemy.getHp() > previousEnemy.getHp()) sound(AudioService.Event.HEAL);
        if (online) {
            onlineEffects(previousLocal, local, playerBoard, false);
            onlineEffects(previousEnemy, enemy, enemyBoard, true);
        }
        if (previousLocal != null && !previousLocal.isFeverActive() && local.isFeverActive()) {
            arena.showEffect(PixelArena.Effect.FEVER, 0); sound(AudioService.Event.FEVER);
        }
    }

    private void onlineEffects(ParticipantState previous, ParticipantState current, Board board, boolean monster) {
        if (previous == null) return;
        int lines = current.getGameState().getLinesCleared() - previous.getGameState().getLinesCleared();
        BoardState before = previous.getGameState().getBoard();
        BoardState after = current.getGameState().getBoard();
        // 구 서버는 출처 ID를 보내지 않는다. 4칸 정착 또는 줄 삭제도 착지로 인정한다.
        if (BoardChanges.latestPlacedOrigin(after) > BoardChanges.latestPlacedOrigin(before) || lines > 0
                || BoardChanges.oldWirePlacement(before, after))
            arena.showPlacement(monster);
        if (lines > 0) {
            board.showLineClear(lines, current.getGameState().getCombo(), false);
            arena.showClear(lines, current.getGameState().getCombo(), false, monster);
            if (!monster) sound(AudioService.Event.LINE_CLEAR);
        }
        if (current.getHp() < previous.getHp()) {
            showHitAtImpact(board);
            (monster ? playerBoard : enemyBoard).showAttack();
            showAttackFeedback(monster, previous.getHp() - current.getHp());
        }
    }
}
