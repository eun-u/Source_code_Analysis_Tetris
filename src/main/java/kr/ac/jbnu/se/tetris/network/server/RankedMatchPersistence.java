package kr.ac.jbnu.se.tetris.network.server;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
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
    private final ScheduledThreadPoolExecutor roomsExecutor;
    private final ThreadPoolExecutor persistenceExecutor;

    RankedMatchPersistence(RankedMatchStore store, String runId,
            ScheduledThreadPoolExecutor roomsExecutor, ThreadPoolExecutor persistenceExecutor) {
        this.store = store;
        this.runId = runId;
        this.roomsExecutor = roomsExecutor;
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

    /** Enumerate on the room queue before shutting either queue down. */
    List<String> queueShutdownSettlements(Callable<List<Settlement>> snapshot) {
        List<String> pendingIds = new ArrayList<String>();
        try {
            java.util.concurrent.Future<List<Settlement>> pending = roomsExecutor.submit(snapshot);
            for (Settlement settlement : pending.get(1, TimeUnit.SECONDS)) {
                pendingIds.add(settlement.matchId);
                queueShutdownSettlement(settlement);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            LOG.log(Level.WARNING, "Could not enumerate shutdown settlements; lease takeover must reconcile", interrupted);
        } catch (ExecutionException | TimeoutException | RuntimeException unavailable) {
            LOG.log(Level.WARNING, "Could not enumerate shutdown settlements; lease takeover must reconcile", unavailable);
        }
        return pendingIds;
    }

    private void queueShutdownSettlement(Settlement settlement) {
        try { persistenceExecutor.execute(() -> settleOnShutdown(settlement)); }
        catch (RejectedExecutionException full) {
            LOG.log(Level.WARNING, "Shutdown settlement queue full for match {0}", settlement.matchId);
        }
    }

    private void settleOnShutdown(Settlement settlement) {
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

    void awaitPersistence(long deadline, List<String> pendingIds) {
        try {
            long remaining = Math.max(0L, deadline - System.nanoTime());
            if (!persistenceExecutor.awaitTermination(remaining, TimeUnit.NANOSECONDS)) {
                LOG.log(Level.WARNING,
                        "Shutdown deadline reached with pending persistence; next lease owner must reconcile matchIds={0}",
                        pendingIds);
                persistenceExecutor.shutdownNow();
            }
        } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
    }
}
