package kr.ac.jbnu.se.tetris.app;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;
import javax.swing.SwingWorker;
import kr.ac.jbnu.se.tetris.auth.AuthSession;
import kr.ac.jbnu.se.tetris.ranking.RankedOnlineConfig;
import kr.ac.jbnu.se.tetris.ranking.LeaderboardEntry;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.LeaderboardPanel;

/** Owns ranking requests, including token refresh and stale identity handling. */
final class LeaderboardFlow {
    interface Host {
        boolean isClosed();
        boolean isShowingLeaderboard();
    }

    private final AccountFlow accounts;
    private final RankedOnlineConfig config;
    private final LeaderboardPanel panel;
    private final Host host;
    private boolean busy;
    private boolean reloadPending;

    LeaderboardFlow(AccountFlow accounts, RankedOnlineConfig config, LeaderboardPanel panel, Host host) {
        this.accounts = accounts;
        this.config = config;
        this.panel = panel;
        this.host = host;
    }

    void clearForIdentityChange() {
        reloadPending = false;
        panel.setEntries(Collections.<LeaderboardEntry>emptyList());
    }

    void afterAccountRefresh() {
        if (reloadPending && host.isShowingLeaderboard()) {
            reloadPending = false;
            load();
        }
    }

    void refreshFailed(boolean expired) {
        if (expired) clearForIdentityChange();
        else reloadPending = false;
    }

    void load() {
        AuthSession session = accounts.session();
        if (session == null || config == null) return;
        if (busy || accounts.busy()) { reloadPending = true; return; }
        if (session.getExpiresAtEpochSecond() - System.currentTimeMillis() / 1000 <= 120) {
            reloadPending = true;
            accounts.refresh();
            return;
        }
        reloadPending = false;
        final AuthSession requestedAccount = session;
        busy = true;
        panel.setBusy(true);
        new SwingWorker<List<LeaderboardEntry>, Void>() {
            @Override protected List<LeaderboardEntry> doInBackground() throws Exception {
                return config.createLeaderboardService().top100(requestedAccount.getAccessToken());
            }
            @Override protected void done() {
                if (host.isClosed()) return;
                busy = false;
                panel.setBusy(false);
                AuthSession current = accounts.session();
                if (reloadPending || (current != null
                        && requestedAccount.getUserId().equals(current.getUserId())
                        && requestedAccount != current)) {
                    reloadPending = false;
                    load();
                    return;
                }
                if (requestedAccount != current) return;
                try { panel.setEntries(AccountFlow.completedWorker(this)); }
                catch (ExecutionException | RuntimeException failed) {
                    panel.setError("조회 실패 · 로그인 상태 또는 서버 연결을 확인하고 새로고침하세요.");
                }
            }
        }.execute();
    }
}
