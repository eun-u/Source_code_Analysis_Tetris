package kr.ac.jbnu.se.tetris.app;

import java.awt.Component;
import java.awt.Container;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import kr.ac.jbnu.se.tetris.auth.AuthException;
import kr.ac.jbnu.se.tetris.auth.AuthService;
import kr.ac.jbnu.se.tetris.auth.AuthSession;
import kr.ac.jbnu.se.tetris.auth.SignUpResult;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.LoginPanel;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.SignUpPanel;

/** A late credential refresh must not restore an invalidated account. */
public final class AccountFlowTest {
    private AccountFlowTest() { }

    public static void main(String[] args) throws Exception {
        String choice = args.length == 0 ? "all" : args[0];
        if ("all".equals(choice) || "expire".equals(choice)) expireDuringRefresh();
        if ("all".equals(choice) || "reject".equals(choice)) rejectAfterRefresh();
        if ("all".equals(choice) || "reject-late".equals(choice)) rejectDuringRefresh();
        if ("all".equals(choice) || "new-login".equals(choice)) latestLoginSurvives();
        if ("all".equals(choice) || "close".equals(choice)) closeDuringRefresh();
        if ("all".equals(choice) || "expired-failure".equals(choice)) expiredRefreshFailure();
        if ("all".equals(choice) || "valid-failure".equals(choice)) validRefreshFailure();
        if ("all".equals(choice) || "provider-invalid".equals(choice)) providerInvalidatedRefreshFailure();
        System.out.println("PASS AccountFlowTest: invalidation, late refresh, failed refresh, new login and close");
    }

    private static void expireDuringRefresh() throws Exception {
        try (Fixture f = new Fixture()) {
            f.login("Player_01", f.auth.initial);
            f.startRefresh();
            onEdt(() -> {
                f.flow.expireNetworkSession();
                check(f.flow.session() == null, "network invalidation clears UI account immediately");
                check(!f.flow.busy(), "network invalidation releases busy state");
            });
            f.auth.releaseRefresh.countDown();
            await(() -> f.auth.getSession() == null, "late refresh cleared from auth service");
            onEdt(() -> check(f.host.refreshEvents == 0, "late refresh did not restore UI account"));
        }
    }

    private static void rejectAfterRefresh() throws Exception {
        try (Fixture f = new Fixture()) {
            f.login("Player_01", f.auth.initial);
            onEdt(() -> {
                f.flow.rejectRefreshRequest();
                check(f.flow.session() == null, "rejected update clears UI account");
            });
            await(() -> f.auth.getSession() == null, "rejected update clears auth service account");
        }
    }

    private static void rejectDuringRefresh() throws Exception {
        try (Fixture f = new Fixture()) {
            f.login("Player_01", f.auth.initial);
            f.startRefresh();
            onEdt(() -> f.flow.rejectRefreshRequest());
            f.auth.releaseRefresh.countDown();
            await(() -> f.auth.getSession() == null, "rejected late refresh cleared from service");
            onEdt(() -> {
                check(f.flow.session() == null, "rejected late refresh did not restore UI account");
                check(f.host.refreshEvents == 0, "rejected late refresh not sent to server");
            });
        }
    }

    private static void latestLoginSurvives() throws Exception {
        try (Fixture f = new Fixture()) {
            f.login("Player_01", f.auth.initial);
            f.startRefresh();
            onEdt(() -> {
                f.flow.expireNetworkSession();
                f.host.screen = "LOGIN";
                f.enterLogin("New_01");
                f.flow.login();
            });
            f.auth.releaseRefresh.countDown();
            await(() -> f.auth.refreshedDiscarded.getCount() == 0, "stale refresh was discarded");
            await(() -> f.auth.getSession() == f.auth.latest, "new login preserved in auth service");
            awaitOnEdt(() -> f.flow.session() == f.auth.latest, "new login preserved in UI");
        }
    }

    private static void closeDuringRefresh() throws Exception {
        try (Fixture f = new Fixture()) {
            f.login("Player_01", f.auth.initial);
            f.startRefresh();
            onEdt(() -> {
                f.host.closed = true;
                f.flow.close();
            });
            f.auth.releaseRefresh.countDown();
            await(() -> f.auth.getSession() == null, "refresh completed after close was discarded");
            onEdt(() -> check(f.host.refreshEvents == 0, "closed flow did not emit refresh"));
        }
    }

    private static void expiredRefreshFailure() throws Exception {
        try (Fixture f = new Fixture(-1)) {
            f.auth.failRefresh = true;
            f.login("Player_01", f.auth.initial);
            f.startRefresh();
            f.auth.releaseRefresh.countDown();
            check(f.host.refreshFailureSeen.await(8, TimeUnit.SECONDS), "expired refresh failure reported");
            onEdt(() -> {
                check(f.host.lastRefreshExpired, "expired failure flagged to UI");
                check(f.flow.session() == null, "expired failure clears UI account");
            });
            await(() -> f.auth.getSession() == null, "expired failure clears auth service account");
        }
    }

    private static void validRefreshFailure() throws Exception {
        try (Fixture f = new Fixture()) {
            f.auth.failRefresh = true;
            f.login("Player_01", f.auth.initial);
            f.startRefresh();
            f.auth.releaseRefresh.countDown();
            check(f.host.refreshFailureSeen.await(8, TimeUnit.SECONDS), "valid refresh failure reported");
            onEdt(() -> {
                check(!f.host.lastRefreshExpired, "valid failure reported as recoverable");
                check(f.flow.session() == f.auth.initial, "valid failure keeps UI account");
            });
            check(f.auth.getSession() == f.auth.initial, "valid failure keeps auth service account");
        }
    }

    private static void providerInvalidatedRefreshFailure() throws Exception {
        try (Fixture f = new Fixture()) {
            f.auth.failAndInvalidateRefresh = true;
            f.login("Player_01", f.auth.initial);
            f.startRefresh();
            f.auth.releaseRefresh.countDown();
            check(f.host.refreshFailureSeen.await(8, TimeUnit.SECONDS), "invalidated refresh failure reported");
            onEdt(() -> {
                check(f.host.lastRefreshExpired, "provider-invalidated session reported as unavailable");
                check(f.flow.session() == null, "provider-invalidated session removed from UI");
            });
            check(f.auth.getSession() == null, "provider-invalidated session removed from service");
        }
    }

    private static final class Fixture implements AutoCloseable {
        final FakeAuth auth;
        final FakeHost host = new FakeHost();
        final LoginPanel login;
        final AccountFlow flow;

        Fixture() throws Exception { this(60); }

        Fixture(int initialExpirySeconds) throws Exception {
            auth = new FakeAuth(initialExpirySeconds);
            LoginPanel[] panel = new LoginPanel[1];
            AccountFlow[] result = new AccountFlow[1];
            onEdt(() -> {
                panel[0] = new LoginPanel();
                result[0] = new AccountFlow(auth, panel[0], new SignUpPanel(), host);
            });
            login = panel[0]; flow = result[0];
        }

        void enterLogin(String username) {
            required(login, JTextField.class).setText(username);
            required(login, JPasswordField.class).setText("password123");
        }

        void login(String username, AuthSession expected) throws Exception {
            onEdt(() -> { host.screen = "LOGIN"; enterLogin(username); flow.login(); });
            awaitOnEdt(() -> flow.session() == expected, "login completed for " + username);
        }

        void startRefresh() throws Exception {
            onEdt(flow::refresh);
            check(auth.refreshEntered.await(5, TimeUnit.SECONDS), "refresh entered authentication service");
        }

        @Override public void close() throws Exception {
            auth.releaseRefresh.countDown();
            onEdt(() -> { host.closed = true; flow.close(); });
        }
    }

    private static final class FakeHost implements AccountFlow.Host {
        volatile boolean closed;
        String screen = "LOGIN";
        int refreshEvents;
        final CountDownLatch refreshFailureSeen = new CountDownLatch(1);
        boolean lastRefreshExpired;
        @Override public boolean isClosed() { return closed; }
        @Override public String currentScreen() { return screen; }
        @Override public void closeOnlineSession() { }
        @Override public void clearLeaderboard() { }
        @Override public void accountStatus(String status) { }
        @Override public void updateAccountStatusUi() { }
        @Override public void afterLogin() { screen = "LOBBY"; }
        @Override public void showLogin() { screen = "LOGIN"; }
        @Override public void afterSignOut() { }
        @Override public void message(String text) { }
        @Override public void afterRefresh(AuthSession session) { refreshEvents++; }
        @Override public void refreshFailed(boolean expired) {
            lastRefreshExpired = expired;
            refreshFailureSeen.countDown();
        }
    }

    private static final class FakeAuth implements AuthService {
        final AuthSession initial;
        final AuthSession refreshed = session("refreshed", 3600);
        final AuthSession latest = session("latest", 3600);
        final CountDownLatch refreshEntered = new CountDownLatch(1);
        final CountDownLatch releaseRefresh = new CountDownLatch(1);
        final CountDownLatch refreshedDiscarded = new CountDownLatch(1);
        private AuthSession current;
        private int logins;
        volatile boolean failRefresh;
        volatile boolean failAndInvalidateRefresh;

        FakeAuth(int initialExpirySeconds) { initial = session("initial", initialExpirySeconds); }

        @Override public synchronized AuthSession signInUsername(String username, String password) {
            current = ++logins == 1 ? initial : latest;
            return current;
        }
        @Override public AuthSession signIn(String email, String password) { return signInUsername(email, password); }
        @Override public synchronized AuthSession refresh() throws IOException, AuthException {
            check(current != null, "refresh has a current session");
            refreshEntered.countDown();
            try {
                if (!releaseRefresh.await(10, TimeUnit.SECONDS)) throw new IOException("refresh fixture timed out");
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt(); throw new IOException(stopped);
            }
            if (failAndInvalidateRefresh) {
                current = null;
                throw new AuthException("INVALID_REFRESH_TOKEN");
            }
            if (failRefresh) throw new IOException("fixture refresh failure");
            current = refreshed;
            return refreshed;
        }
        @Override public synchronized AuthSession getSession() { return current; }
        @Override public synchronized void discardSessionIf(AuthSession discarded) {
            if (current == discarded) current = null;
            if (discarded == refreshed) refreshedDiscarded.countDown();
        }
        @Override public synchronized void signOut() { current = null; }
        @Override public SignUpResult signUp(String email, String password) { throw new UnsupportedOperationException(); }
        @Override public SignUpResult signUpUsername(String username, String password) { throw new UnsupportedOperationException(); }
        @Override public void recoverPassword(String email) { throw new UnsupportedOperationException(); }
        @Override public AuthSession completePasswordRecovery(String email, String code, String password) {
            throw new UnsupportedOperationException();
        }
        @Override public AuthSession changePassword(String password) { throw new UnsupportedOperationException(); }
    }

    private static AuthSession session(String token, int seconds) {
        return new AuthSession(token, "refresh-" + token, "user", System.currentTimeMillis() / 1000 + seconds);
    }
    private static <T extends Component> T required(Component root, Class<T> type) {
        T result = find(root, type);
        if (result == null) throw new AssertionError("Missing UI component " + type.getSimpleName());
        return result;
    }
    private static <T extends Component> T find(Component root, Class<T> type) {
        if (type.isInstance(root) && (type != JTextField.class || root.getClass() == JTextField.class)) return type.cast(root);
        if (root instanceof Container) for (Component component : ((Container) root).getComponents()) {
            T result = find(component, type); if (result != null) return result;
        }
        return null;
    }
    private interface Condition { boolean ready(); }
    private static void await(Condition condition, String label) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        while (System.nanoTime() < deadline) {
            if (condition.ready()) return;
            Thread.sleep(10);
        }
        throw new AssertionError(label);
    }
    private static void awaitOnEdt(Condition condition, String label) throws Exception {
        await(() -> {
            AtomicBoolean answer = new AtomicBoolean();
            try { onEdt(() -> answer.set(condition.ready())); }
            catch (Exception error) { throw new IllegalStateException(error); }
            return answer.get();
        }, label);
    }
    private static void onEdt(Runnable action) throws Exception { SwingUtilities.invokeAndWait(action); }
    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
