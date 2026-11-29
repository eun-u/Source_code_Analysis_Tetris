package kr.ac.jbnu.se.tetris.app;

import java.util.ArrayList;
import java.util.List;
import kr.ac.jbnu.se.tetris.ai.AIPlan;
import kr.ac.jbnu.se.tetris.ai.HeuristicStrategy;
import kr.ac.jbnu.se.tetris.ai.HeuristicWeights;
import kr.ac.jbnu.se.tetris.battle.BattleEvent;
import kr.ac.jbnu.se.tetris.battle.BattleResult;
import kr.ac.jbnu.se.tetris.core.GameAction;
import kr.ac.jbnu.se.tetris.core.GameEvent;

/** DF-01 회귀: 몬스터가 한 턴에 배치 후 아이템을 써도 그 턴의 배치 이벤트가 결과에서 사라지지 않아야 한다 */
public final class MonsterTurnResultTest {
    private static final long TURN_NANOS = 1_000_000_000L;
    private static final int MAX_SEED = 30;
    private static final int MIN_ITEM_TURNS = 5;

    public static void main(String[] args) throws Exception {
        int itemTurns = 0;
        List<String> lost = new ArrayList<String>();
        for (int seed = 1; seed <= MAX_SEED && itemTurns < MIN_ITEM_TURNS; seed++) {
            MonsterSession session = new MonsterSession(seed);
            HeuristicStrategy player = new HeuristicStrategy(HeuristicWeights.TETRIS);
            long now = TURN_NANOS;
            try {
                for (int turn = 0; turn < 200 && !session.isFinished(); turn++) {
                    spawnIfNeeded(session);
                    if (session.isFinished()) break;
                    AIPlan previous = session.getLastPlan();
                    long deadline = System.nanoTime() + 5_000_000_000L;
                    while (session.getLastPlan() == previous && !session.isFinished() && System.nanoTime() < deadline) {
                        session.pulse(now);
                        Thread.sleep(2);
                    }
                    now += TURN_NANOS;
                    if (session.getLastPlan() == previous) continue;
                    BattleResult result = session.getLastBattleResult();
                    if (contains(result, BattleEvent.Type.ITEM_USED)) {
                        itemTurns++;
                        if (!hasMonsterPlacement(result)) lost.add("seed=" + seed + " turn=" + turn);
                    }
                    playerTurn(session, player);
                }
            } finally {
                session.close();
            }
        }
        check(itemTurns > 0, "Scenario must include a monster turn that uses an item");
        check(lost.isEmpty(), "Monster placement events lost after item use: " + lost);
    }

    private static void playerTurn(MonsterSession session, HeuristicStrategy player) {
        spawnIfNeeded(session);
        if (session.isFinished() || session.getPlayerState().getActivePiece() == null) return;
        for (GameAction.Type action : player.plan(session.getPlayerState()).getActions()) {
            session.submit(action);
            if (session.isFinished()) break;
        }
    }

    private static void spawnIfNeeded(MonsterSession session) {
        if (!session.isFinished() && (session.getPlayerState().isAwaitingSpawn()
                || session.getOpponentState().isAwaitingSpawn())) session.tick();
    }

    private static boolean contains(BattleResult result, BattleEvent.Type type) {
        for (BattleEvent event : result.getEvents()) if (event.getType() == type) return true;
        return false;
    }

    private static boolean hasMonsterPlacement(BattleResult result) {
        for (BattleEvent event : result.getEvents()) {
            if (event.getType() == BattleEvent.Type.CORE_EVENT
                    && MonsterSession.MONSTER_ID.equals(event.getActorId())
                    && event.getCoreEvent().getType() == GameEvent.Type.PIECE_PLACED) return true;
        }
        return false;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
