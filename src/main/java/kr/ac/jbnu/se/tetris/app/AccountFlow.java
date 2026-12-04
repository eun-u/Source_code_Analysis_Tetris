package kr.ac.jbnu.se.tetris.app;

import java.util.Arrays;
import java.util.concurrent.ExecutionException;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import kr.ac.jbnu.se.tetris.auth.AuthService;
import kr.ac.jbnu.se.tetris.auth.AuthSession;
import kr.ac.jbnu.se.tetris.auth.SignUpResult;
import kr.ac.jbnu.se.tetris.auth.UsernameIdentity;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.LoginPanel;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.SignUpPanel;

/** Owns account identity and the lifetime of asynchronous authentication requests. */
final class AccountFlow {
    interface Host {
        boolean isClosed();
        String currentScreen();
        void closeOnlineSession();
        void clearLeaderboard();
        void accountStatus(String status);
        void updateAccountStatusUi();
        void afterLogin();
        void showLogin();
        void afterSignOut();
        void message(String text);
        void afterRefresh(AuthSession session);
        void refreshFailed(boolean expired);
    }

    private static final String USERNAME_RULE = "아이디는 영문 시작, 영문·숫자·_ 3~20자로 입력하세요.";
    private static final String LOCAL_PLAY_STATUS = "로컬 플레이";
    private static final String LOGIN_COMPLETE_PREFIX = "온라인 PvP 로그인 완료 · ";
    private final AuthService service;
    private final LoginPanel login;
    private final SignUpPanel signUp;
    private final Host host;
    private final Timer refreshTimer;
    private AuthSession session;
    private boolean busy;
    private long epoch;
    private int completedRequests;

    AccountFlow(AuthService service, LoginPanel login, SignUpPanel signUp, Host host) {
        this.service = service;
        this.login = login;
        this.signUp = signUp;
        this.host = host;
        refreshTimer = new Timer(30000, event -> refresh());
        refreshTimer.setCoalesce(true);
        refreshTimer.start();
    }

    boolean available() { return service != null; }
    boolean busy() { return busy; }
    AuthSession session() { return session; }
    int completedRequests() { return completedRequests; }

    void cancelPending() {
        epoch++;
        busy = false;
        login.setBusy(false);
        signUp.setBusy(false);
    }

    private long beginRequest() {
        final long next = ++epoch;
        host.closeOnlineSession();
        session = null;
        host.clearLeaderboard();
        host.accountStatus(LOCAL_PLAY_STATUS);
        busy = true;
        return next;
    }

    void login() {
        if (service == null || busy) return;
        final String username = login.getUsername();
        final char[] password = login.getPassword();
        login.clearPassword();
        final boolean legacyEmail = username.contains("@");
        if (!validLogin(username, password, legacyEmail)) return;
        final String accountLabel = legacyEmail ? username : UsernameIdentity.normalize(username);
        final long request = beginRequest();
        login.setBusy(true);
        login.setStatus("로그인 중...");
        new SwingWorker<AuthSession, Void>() {
            @Override protected AuthSession doInBackground() throws Exception {
                try { return legacyEmail ? service.signIn(username, new String(password))
                        : service.signInUsername(username, new String(password)); }
                finally { Arrays.fill(password, '\0'); }
            }
            @Override protected void done() { finishLogin(this, request, accountLabel); }
        }.execute();
    }

    private boolean validLogin(String username, char[] password, boolean legacyEmail) {
        if (password.length == 0 || (legacyEmail && (username.length() > 254 || username.indexOf('@') < 1))) {
            Arrays.fill(password, '\0');
            login.setStatus("아이디와 비밀번호를 입력하세요.");
            return false;
        }
        if (legacyEmail) return true;
        try {
            UsernameIdentity.normalize(username);
            return true;
        } catch (IllegalArgumentException invalid) {
            Arrays.fill(password, '\0');
            login.setStatus(USERNAME_RULE);
            return false;
        }
    }

    private void finishLogin(SwingWorker<AuthSession, Void> worker, long request, String accountLabel) {
        completedRequests++;
        if (host.isClosed() || request != epoch || !"LOGIN".equals(host.currentScreen())) {
            try { discardStale(completedWorker(worker)); }
            catch (ExecutionException | RuntimeException ignored) {
                /* A failed or cancelled request has no session to discard. */
            }
            return;
        }
        busy = false;
        login.setBusy(false);
        try {
            session = completedWorker(worker);
            login.setStatus("온라인 로그인 완료");
            host.accountStatus(LOGIN_COMPLETE_PREFIX + accountLabel);
            host.afterLogin();
        } catch (ExecutionException | RuntimeException failed) {
            session = null;
            login.setStatus("로그인 실패 · 계정 또는 서버 연결을 확인하세요.");
        }
    }

    void register() {
        if (service == null || busy) return;
        final String username = signUp.getUsername();
        final char[] password = signUp.getPassword();
        char[] confirmation = signUp.getPasswordConfirmation();
        boolean matches = Arrays.equals(password, confirmation);
        Arrays.fill(confirmation, '\0');
        signUp.clearPasswords();
        try { UsernameIdentity.normalize(username); }
        catch (IllegalArgumentException invalid) {
            Arrays.fill(password, '\0');
            host.message(USERNAME_RULE);
            return;
        }
        if (password.length < 8 || !matches) {
            Arrays.fill(password, '\0');
            host.message("8자 이상 비밀번호와 확인란을 확인하세요.");
            return;
        }
        final long request = beginRequest();
        signUp.setBusy(true);
        new SwingWorker<SignUpResult, Void>() {
            @Override protected SignUpResult doInBackground() throws Exception {
                try { return service.signUpUsername(username, new String(password)); }
                finally { Arrays.fill(password, '\0'); }
            }
            @Override protected void done() { finishRegistration(this, request, username); }
        }.execute();
    }

    private void finishRegistration(SwingWorker<SignUpResult, Void> worker, long request, String username) {
        completedRequests++;
        if (host.isClosed() || request != epoch || !"SIGN_UP".equals(host.currentScreen())) {
            try { discardStale(completedWorker(worker).getSession()); }
            catch (ExecutionException | RuntimeException ignored) {
                /* A failed or cancelled request has no session to discard. */
            }
            return;
        }
        busy = false;
        signUp.setBusy(false);
        try {
            SignUpResult registered = completedWorker(worker);
            session = registered.getSession();
            if (session == null) {
                login.setStatus("가입은 접수됐지만 서버의 계정 확인 설정 때문에 로그인할 수 없습니다. 운영자에게 알려주세요.");
                if ("SIGN_UP".equals(host.currentScreen())) host.showLogin();
            } else {
                host.accountStatus(LOGIN_COMPLETE_PREFIX + UsernameIdentity.normalize(username));
                host.afterLogin();
            }
        } catch (ExecutionException | RuntimeException failed) {
            host.message("가입 실패 · 계정 정보 또는 서버 연결을 확인하세요.");
        }
    }

    void refresh() {
        if (host.isClosed() || busy || session == null || service == null) return;
        if (session.getExpiresAtEpochSecond() - System.currentTimeMillis() / 1000 > 120) return;
        final long request = epoch;
        busy = true;
        host.updateAccountStatusUi();
        new RefreshWorker(request).execute();
    }

    private final class RefreshWorker extends SwingWorker<AuthSession, Void> {
        private final long request;
        private AuthSession sessionAfterFailure;
        private boolean failureObserved;

        RefreshWorker(long request) { this.request = request; }

        @Override protected AuthSession doInBackground() throws Exception {
            try { return service.refresh(); }
            catch (Exception failed) {
                // Read provider state off the event thread; invalid credentials may clear it before throwing.
                sessionAfterFailure = service.getSession();
                failureObserved = true;
                throw failed;
            }
        }

        @Override protected void done() { finishRefresh(this, request); }
    }

    private void finishRefresh(RefreshWorker worker, long request) {
        if (host.isClosed() || request != epoch) {
            try { discardStale(completedWorker(worker)); }
            catch (ExecutionException | RuntimeException ignored) {
                /* A failed or cancelled refresh has no new session to discard. */
            }
            return;
        }
        busy = false;
        host.updateAccountStatusUi();
        try {
            session = completedWorker(worker);
        } catch (ExecutionException | RuntimeException failed) {
            boolean unavailable = session.getExpiresAtEpochSecond() <= System.currentTimeMillis() / 1000
                    || (worker.failureObserved && worker.sessionAfterFailure != session);
            if (unavailable) {
                AuthSession stale = session;
                session = null;
                discardStale(stale);
            }
            host.refreshFailed(unavailable);
            return;
        }
        host.afterRefresh(session);
    }

    void signOut() {
        if (service == null || busy) return;
        host.closeOnlineSession();
        final long request = ++epoch;
        session = null;
        host.clearLeaderboard();
        busy = true;
        host.accountStatus(LOCAL_PLAY_STATUS);
        host.afterSignOut();
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() throws Exception { service.signOut(); return null; }
            @Override protected void done() {
                if (host.isClosed() || request != epoch) return;
                busy = false;
                login.setBusy(false);
                host.updateAccountStatusUi();
                try { completedWorker(this); }
                catch (ExecutionException | RuntimeException failed) {
                    login.setStatus("로그아웃 완료 · 서버 연결을 확인하세요.");
                }
            }
        }.execute();
    }

    void expireNetworkSession() {
        epoch++;
        AuthSession expired = session;
        session = null;
        discardStale(expired);
        host.clearLeaderboard();
        busy = false;
        host.accountStatus("로그인이 만료되었습니다. 다시 로그인하세요.");
    }

    void rejectRefreshRequest() {
        epoch++;
        AuthSession rejected = session;
        session = null;
        discardStale(rejected);
        host.clearLeaderboard();
        busy = false;
        host.accountStatus("인증이 만료되었습니다. 온라인 계정에 다시 로그인하세요.");
    }

    void close() {
        refreshTimer.stop();
        epoch++;
        AuthSession closing = session;
        session = null;
        discardStale(closing);
    }

    private void discardStale(AuthSession stale) {
        if (stale == null || service == null) return;
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() {
                service.discardSessionIf(stale);
                return null;
            }
        }.execute();
    }

    static <T> T completedWorker(SwingWorker<T, ?> worker) throws ExecutionException {
        try { return worker.get(); }
        catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ExecutionException(interrupted);
        }
    }
}
