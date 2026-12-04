package kr.ac.jbnu.se.tetris.network.server;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
import kr.ac.jbnu.se.tetris.ranking.RankedMatchStore;
import kr.ac.jbnu.se.tetris.ranking.RunLease;

/** Owns the lease and the admission state observed by transport and rooms. */
final class ServerAdmission {
    private final RankedMatchStore store;
    private final String runId;
    private final AtomicBoolean closed;
    private volatile boolean admissionOpen;
    private volatile boolean draining;
    private volatile boolean leaseOwned;
    private volatile boolean everOwnedLease;

    ServerAdmission(RankedMatchStore store, String runId, AtomicBoolean closed) {
        this.store = store;
        this.runId = runId;
        this.closed = closed;
    }

    /** Returns true when a formerly owned run was fenced and must close. */
    boolean refreshLease() {
        if (closed.get()) return false;
        try {
            RunLease lease = leaseOwned ? store.renewRun(runId) : store.claimRun(runId);
            return applyLease(lease);
        } catch (IOException | RuntimeException unavailable) {
            // A failed RPC does not prove expiry. Freeze play until a confirmed result.
            admissionOpen = false;
            leaseOwned = false;
            return false;
        }
    }

    boolean applyLease(RunLease lease) {
        if (closed.get()) return false;
        leaseOwned = lease.isOwned();
        if (leaseOwned) everOwnedLease = true;
        admissionOpen = leaseOwned && lease.isEnabled() && !draining;
        if (!leaseOwned && everOwnedLease) {
            admissionOpen = false;
            return true;
        }
        return false;
    }

    RunLease setAdmission(boolean enabled) throws IOException {
        return store.setAdmission(runId, enabled);
    }

    void beginDrain() { draining = true; admissionOpen = false; }
    void setDraining(boolean value) { draining = value; }
    void failAdmissionUpdate() { admissionOpen = false; }
    void close() { admissionOpen = false; draining = true; }
    boolean isAdmissionOpen() { return admissionOpen; }
    boolean isDraining() { return draining; }
    boolean isLeaseOwned() { return leaseOwned; }
    boolean isClosed() { return closed.get(); }
}
