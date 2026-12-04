package kr.ac.jbnu.se.tetris.network.server;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import kr.ac.jbnu.se.tetris.ranking.MatchRecord;
import kr.ac.jbnu.se.tetris.ranking.RankedMatchStore;

/** Owns ranked-match store I/O, uncertain-result lookups, and shutdown settlement. */
final class RankedMatchPersistence {
    private static final String SERVER_STOPPED = "SERVER_STOPPED";
    private static final String RULES_VERSION = "pvp-v1";
    // Keep the existing log category without a reverse dependency on the server runtime.
    private static final Logger LOG = Logger.getLogger("kr.ac.jbnu.se.tetris.network.server.RenderGameServer");

    static final class Settlement {
        final String matchId;
        final String winnerId;
        final String reason;

        Settlement(String matchId, String winnerId, String reason) {
            this.matchId = matchId;
            this.winnerId = winnerId;
            this.reason = reason == null ? SERVER_STOPPED : reason;
        }
    }

    private final RankedMatchStore store;
    private final String runId;
    private final ThreadPoolExecutor persistenceExecutor;

    RankedMatchPersistence(RankedMatchStore store, String runId, ThreadPoolExecutor persistenceExecutor) {
        this.store = store;
        this.runId = runId;
        this.persistenceExecutor = persistenceExecutor;
    }

    MatchRecord begin(String matchId, String firstId, String secondId) {
        try { return store.beginMatch(matchId, runId, RULES_VERSION, firstId, secondId); }
        catch (IOException | RuntimeException uncertain) { return lookup(matchId); }
    }

    MatchRecord finish(String matchId, String winner, String reason) {
        try { return store.finishMatch(matchId, runId, winner, reason); }
        catch (IOException | RuntimeException uncertain) { return lookup(matchId); }
    }

    MatchRecord voidMatch(String matchId, String reason) {
        try { return store.voidMatch(matchId, runId, reason); }
        catch (IOException | RuntimeException uncertain) { return lookup(matchId); }
    }

    /** An uncertain RPC can have committed. A failed lookup remains unknown. */
    MatchRecord lookup(String matchId) {
        try { return store.getMatch(matchId); }
        catch (IOException | RuntimeException stillUncertain) { return null; }
    }

    private void settleOneOnShutdown(Settlement settlement) {
        try {
            if (settlement.winnerId == null) {
                store.voidMatch(settlement.matchId, runId, SERVER_STOPPED);
            } else {
                store.finishMatch(settlement.matchId, runId, settlement.winnerId, settlement.reason);
            }
        } catch (IOException | RuntimeException failure) {
            LOG.log(Level.WARNING, failure,
                    () -> "Shutdown settlement pending for match " + settlement.matchId);
        }
    }

    /** The old store queue must finish every in-flight begin before any close settlement. */
    boolean awaitPendingWrites(long deadline) {
        try {
            long remaining = Math.max(0L, deadline - System.nanoTime());
            if (!persistenceExecutor.awaitTermination(remaining, TimeUnit.NANOSECONDS)) {
                return false;
            }
            return true;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** Close settlements use a fresh queue because the normal store queue is already drained. */
    void settleOnShutdown(List<Settlement> settlements, long deadline) {
        if (settlements.isEmpty()) return;
        if (System.nanoTime() >= deadline) {
            LOG.log(Level.WARNING, "No shutdown settlement time remains; unresolvedIds={0}", ids(settlements));
            return;
        }
        ThreadPoolExecutor closing = new ThreadPoolExecutor(2, 2, 0,
                TimeUnit.MILLISECONDS, new LinkedBlockingQueue<Runnable>(), task -> {
                    Thread worker = new Thread(task, "render-close-store");
                    worker.setDaemon(true);
                    return worker;
                });
        for (Settlement settlement : settlements) closing.execute(() -> settleOneOnShutdown(settlement));
        closing.shutdown();
        long remaining = deadline - System.nanoTime();
        try {
            if (remaining <= 0 || !closing.awaitTermination(remaining, TimeUnit.NANOSECONDS)) {
                LOG.log(Level.WARNING, "Shutdown settlement deadline reached; unresolvedIds={0}", ids(settlements));
                closing.shutdownNow();
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            LOG.log(Level.WARNING, "Shutdown settlement interrupted; unresolvedIds={0}", ids(settlements));
            closing.shutdownNow();
        }
    }

    static void logIncompleteDrain(boolean roomsDrained, boolean persisted, List<Settlement> settlements) {
        LOG.log(Level.WARNING, "Shutdown drain deadline reached; roomsDrained={0} persistenceDrained={1} unresolvedIds={2}",
                new Object[] { roomsDrained, persisted, ids(settlements) });
    }

    private static List<String> ids(List<Settlement> settlements) {
        List<String> pending = new ArrayList<String>();
        for (Settlement settlement : settlements) pending.add(settlement.matchId);
        return pending;
    }
}
