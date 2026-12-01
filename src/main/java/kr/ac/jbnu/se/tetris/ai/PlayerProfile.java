package kr.ac.jbnu.se.tetris.ai;

import java.util.List;
import kr.ac.jbnu.se.tetris.core.BoardState;
import kr.ac.jbnu.se.tetris.core.GameAction;
import kr.ac.jbnu.se.tetris.core.GameEvent;
import kr.ac.jbnu.se.tetris.core.GameState;
import kr.ac.jbnu.se.tetris.core.PieceType;

/** 실제 플레이 이벤트의 누적 통계·최근 성향 보관 및 엔진 상태 유지 */
public final class PlayerProfile {
    // 최근 성향 이동 평균 계수 증가 시 새 배치에 빠른 반응과 관측 변동성 증가
    private static final double RECENT_ALPHA = 0.15;
    private long placements;
    private long lineClears;
    private long tetrisClears;
    private long combos;
    private long holds;
    private long hardDrops;
    private long attacks;
    private long dangerTicks;
    private long tSpins;
    private double totalHeight;
    private double totalHoles;
    private boolean pendingHold;
    private boolean hasRecentPlacement;
    private double recentTetris;
    private double recentCombo;
    private double recentHold;
    private double recentHardDrop;
    private double recentAttack;
    private double recentHeight;
    private double recentHoles;

    public synchronized void observe(GameState before, List<GameEvent> events) {
        observe(before, null, events);
    }

    public synchronized void observe(GameState before, GameAction.Type action, List<GameEvent> events) {
        if (before == null || events == null) throw new IllegalArgumentException("State and events are required");
        PieceOutcome outcome = new PieceOutcome();
        for (GameEvent event : events) {
            if (event != null && before.getActorId().equals(event.getActorId())) recordEvent(event, outcome);
        }
        if (outcome.placed) recordPlacement(before.getBoard(), action, outcome);
        // 실제 중력 틱 기준의 위험 지속 시간 계산 및 입력 횟수와 분리
        if (action == GameAction.Type.GRAVITY_TICK && outcome.acceptedEvent
                && before.getStatus() == GameState.Status.RUNNING
                && maximumHeight(before.getBoard()) >= 16) dangerTicks++;
    }

    /** 한 번의 입력이 만든 이벤트 중 현재 블록 성향 계산에 필요한 표시 */
    private static final class PieceOutcome {
        boolean placed;
        boolean acceptedEvent;
        boolean tetris;
        boolean combo;
        boolean attack;
    }

    private void recordEvent(GameEvent event, PieceOutcome outcome) {
        if (event.getType() != GameEvent.Type.ACTION_REJECTED) outcome.acceptedEvent = true;
        switch (event.getType()) {
            case GAME_STARTED: pendingHold = false; break;
            case PIECE_PLACED: placements++; outcome.placed = true; break;
            case LINE_CLEAR: recordLineClear(event.getLineCount(), outcome); break;
            case COMBO: combos++; outcome.combo = true; break;
            case PIECE_HELD: holds++; pendingHold = true; break;
            case T_SPIN: tSpins++; break;
            default: break;
        }
    }

    private void recordLineClear(int lineCount, PieceOutcome outcome) {
        lineClears += lineCount;
        if (lineCount == 4) { tetrisClears++; outcome.tetris = true; }
        if (lineCount >= 2) { attacks++; outcome.attack = true; }
    }

    /** 블록 고정 직전 보드로 누적 통계와 최근 성향 이동 평균을 갱신한다. */
    private void recordPlacement(BoardState board, GameAction.Type action, PieceOutcome outcome) {
        boolean hardDrop = action == GameAction.Type.HARD_DROP;
        if (hardDrop) hardDrops++;
        int height = aggregateHeight(board);
        int holeCount = holes(board);
        totalHeight += height;
        totalHoles += holeCount;
        double alpha = hasRecentPlacement ? RECENT_ALPHA : 1.0;
        recentTetris += alpha * (indicator(outcome.tetris) - recentTetris);
        recentCombo += alpha * (indicator(outcome.combo) - recentCombo);
        recentHold += alpha * (indicator(pendingHold) - recentHold);
        recentHardDrop += alpha * (indicator(hardDrop) - recentHardDrop);
        recentAttack += alpha * (indicator(outcome.attack) - recentAttack);
        recentHeight += alpha * (height - recentHeight);
        recentHoles += alpha * (holeCount - recentHoles);
        hasRecentPlacement = true;
        pendingHold = false;
    }

    private static int indicator(boolean value) { return value ? 1 : 0; }

    public synchronized Snapshot snapshot() {
        return new Snapshot(placements, lineClears, tetrisClears, combos, holds,
                hardDrops, attacks, dangerTicks, tSpins, totalHeight, totalHoles,
                recentTetris, recentCombo, recentHold, recentHardDrop,
                recentAttack, recentHeight, recentHoles);
    }

    static int aggregateHeight(BoardState board) {
        int sum = 0;
        for (int x = 0; x < board.getWidth(); x++) sum += BoardEvaluator.columnHeight(board, x);
        return sum;
    }

    static int maximumHeight(BoardState board) {
        int maximum = 0;
        for (int x = 0; x < board.getWidth(); x++) maximum = Math.max(maximum, BoardEvaluator.columnHeight(board, x));
        return maximum;
    }

    static int holes(BoardState board) {
        int holes = 0;
        for (int x = 0; x < board.getWidth(); x++) {
            int top = BoardEvaluator.columnHeight(board, x);
            for (int y = 0; y < top; y++) if (board.getCell(x, y) == PieceType.EMPTY) holes++;
        }
        return holes;
    }

    /** AI 작업 스레드용 불변 통계 사본 */
    public static final class Snapshot {
        private final long placements;
        private final long lineClears;
        private final long tetrisClears;
        private final long combos;
        private final long holds;
        private final long hardDrops;
        private final long attacks;
        private final long dangerTicks;
        private final long tSpins;
        private final double totalHeight;
        private final double totalHoles;
        private final double recentTetris;
        private final double recentCombo;
        private final double recentHold;
        private final double recentHardDrop;
        private final double recentAttack;
        private final double recentHeight;
        private final double recentHoles;

        private Snapshot(long placements, long lineClears, long tetrisClears, long combos,
                         long holds, long hardDrops, long attacks, long dangerTicks, long tSpins,
                         double totalHeight, double totalHoles, double recentTetris,
                         double recentCombo, double recentHold, double recentHardDrop,
                         double recentAttack, double recentHeight, double recentHoles) {
            this.placements = placements;
            this.lineClears = lineClears;
            this.tetrisClears = tetrisClears;
            this.combos = combos;
            this.holds = holds;
            this.hardDrops = hardDrops;
            this.attacks = attacks;
            this.dangerTicks = dangerTicks;
            this.tSpins = tSpins;
            this.totalHeight = totalHeight;
            this.totalHoles = totalHoles;
            this.recentTetris = recentTetris;
            this.recentCombo = recentCombo;
            this.recentHold = recentHold;
            this.recentHardDrop = recentHardDrop;
            this.recentAttack = recentAttack;
            this.recentHeight = recentHeight;
            this.recentHoles = recentHoles;
        }

        public long getPlacements() { return placements; }
        public long getLineClears() { return lineClears; }
        public long getTetrisClears() { return tetrisClears; }
        public long getCombos() { return combos; }
        public long getHolds() { return holds; }
        public long getHardDrops() { return hardDrops; }
        public long getAttacks() { return attacks; }
        public long getDangerTicks() { return dangerTicks; }
        public long getTSpins() { return tSpins; }
        private double perPlacement(double value) { return placements == 0 ? 0 : value / placements; }
        public double getAverageHeight() { return perPlacement(totalHeight); }
        public double getAverageHoles() { return perPlacement(totalHoles); }
        public double getTetrisRate() { return perPlacement((double) tetrisClears); }
        public double getComboRate() { return perPlacement((double) combos); }
        public double getHoldRate() { return perPlacement((double) holds); }
        public double getHardDropRate() { return perPlacement((double) hardDrops); }
        public double getAttackRate() { return perPlacement((double) attacks); }
        public double getRecentTetrisRate() { return recentTetris; }
        public double getRecentComboRate() { return recentCombo; }
        public double getRecentHoldRate() { return recentHold; }
        public double getRecentHardDropRate() { return recentHardDrop; }
        public double getRecentAttackRate() { return recentAttack; }
        public double getRecentAverageHeight() { return recentHeight; }
        public double getRecentAverageHoles() { return recentHoles; }
    }
}
