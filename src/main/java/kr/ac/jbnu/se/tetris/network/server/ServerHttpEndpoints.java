package kr.ac.jbnu.se.tetris.network.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpResponseStatus;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import kr.ac.jbnu.se.tetris.auth.AuthException;
import kr.ac.jbnu.se.tetris.auth.AuthIdentity;
import kr.ac.jbnu.se.tetris.auth.TokenVerifier;
import kr.ac.jbnu.se.tetris.firebase.server.FirestoreRankedMatchStore;
import kr.ac.jbnu.se.tetris.ranking.LeaderboardEntry;
import kr.ac.jbnu.se.tetris.ranking.RankedMatchStore;
import kr.ac.jbnu.se.tetris.ranking.RunLease;

import static kr.ac.jbnu.se.tetris.network.server.ServerHttpResponses.respond;
import static kr.ac.jbnu.se.tetris.network.server.ServerHttpResponses.respondOnEventLoop;

/** Owns public and operator HTTP routes; WebSocket upgrade stays with the channel handler. */
final class ServerHttpEndpoints {
    private static final String NOT_FOUND_TEXT = "not found";
    private static final String ADMISSION_CLOSED_TEXT = "admission closed";
    private static final String SERVER_BUSY_TEXT = "server busy";
    private static final String AUTH_FAILED_TEXT = "authentication failed";
    private static final String AUTH_UNAVAILABLE_TEXT = "authentication unavailable";
    private static final String BEARER = "Bearer ";
    private static final String RECOVER_STOPPED_RUN_PREFIX = "/admin/recover-stopped-run?runId=";
    // Keep the existing log category without a reverse dependency on the server runtime.
    private static final Logger LOG = Logger.getLogger("kr.ac.jbnu.se.tetris.network.server.RenderGameServer");

    private final TokenVerifier verifier;
    private final RankedMatchStore store;
    private final byte[] adminToken;
    private final String runId;
    private final ServerAdmission admission;
    private final ScheduledThreadPoolExecutor roomsExecutor;
    private final ScheduledThreadPoolExecutor leaseExecutor;
    private final ThreadPoolExecutor authExecutor;
    private final ThreadPoolExecutor persistenceExecutor;

    ServerHttpEndpoints(TokenVerifier verifier, RankedMatchStore store, byte[] adminToken, String runId,
            ServerAdmission admission, ScheduledThreadPoolExecutor roomsExecutor,
            ScheduledThreadPoolExecutor leaseExecutor, ThreadPoolExecutor authExecutor,
            ThreadPoolExecutor persistenceExecutor) {
        this.verifier = verifier;
        this.store = store;
        this.adminToken = adminToken;
        this.runId = runId;
        this.admission = admission;
        this.roomsExecutor = roomsExecutor;
        this.leaseExecutor = leaseExecutor;
        this.authExecutor = authExecutor;
        this.persistenceExecutor = persistenceExecutor;
    }

    boolean handlePublicGet(ChannelHandlerContext ctx, FullHttpRequest request, String path) {
        if ("/health".equals(path) || "/healthz".equals(path)) {
            respond(ctx, HttpResponseStatus.OK, "ok");
        } else if ("/ready".equals(path) || "/readyz".equals(path)) {
            boolean ready = admission.isAdmissionOpen() && admission.isLeaseOwned()
                    && !admission.isDraining() && !admission.isClosed();
            respond(ctx, ready ? HttpResponseStatus.OK : HttpResponseStatus.SERVICE_UNAVAILABLE,
                    ready ? "ready" : "not ready");
        } else if ("/".equals(path)) {
            respond(ctx, HttpResponseStatus.OK, "Tetris Ranked PvP server\n"
                    + "Desktop game endpoint: /ws\n"
                    + "Match admission: " + (admission.isAdmissionOpen() && !admission.isDraining()
                    ? "open" : "closed"));
        } else if ("/api/leaderboard".equals(path)) {
            handleLeaderboard(ctx, request);
        } else {
            return false;
        }
        return true;
    }

    private void handleLeaderboard(ChannelHandlerContext ctx, FullHttpRequest request) {
        if (!(store instanceof FirestoreRankedMatchStore)) {
            respond(ctx, HttpResponseStatus.NOT_FOUND, NOT_FOUND_TEXT); return;
        }
        if (!leaderboardAvailable()) {
            respond(ctx, HttpResponseStatus.SERVICE_UNAVAILABLE, ADMISSION_CLOSED_TEXT); return;
        }
        String authorization = request.headers().get(HttpHeaderNames.AUTHORIZATION);
        if (!isBearerHeader(authorization)) {
            respond(ctx, HttpResponseStatus.UNAUTHORIZED, "authentication required"); return;
        }
        final String token = authorization.substring(BEARER.length());
        try { authExecutor.execute(() -> authorizeLeaderboard(ctx, token)); }
        catch (RejectedExecutionException full) {
            respond(ctx, HttpResponseStatus.SERVICE_UNAVAILABLE, SERVER_BUSY_TEXT);
        }
    }

    private void authorizeLeaderboard(ChannelHandlerContext ctx, String token) {
        HttpResponseStatus failure = leaderboardAuthFailure(token);
        if (failure != null) {
            respondOnEventLoop(ctx, failure, failure == HttpResponseStatus.UNAUTHORIZED
                    ? AUTH_FAILED_TEXT : AUTH_UNAVAILABLE_TEXT);
            return;
        }
        try { persistenceExecutor.execute(() -> sendLeaderboard(ctx)); }
        catch (RejectedExecutionException full) {
            respondOnEventLoop(ctx, HttpResponseStatus.SERVICE_UNAVAILABLE, SERVER_BUSY_TEXT);
        }
    }

    private HttpResponseStatus leaderboardAuthFailure(String token) {
        try {
            AuthIdentity identity = verifier.verify(token);
            return identity == null || isExpired(identity) ? HttpResponseStatus.UNAUTHORIZED : null;
        } catch (AuthException invalid) {
            return HttpResponseStatus.UNAUTHORIZED;
        } catch (IOException | RuntimeException unavailable) {
            return HttpResponseStatus.SERVICE_UNAVAILABLE;
        }
    }

    private void sendLeaderboard(ChannelHandlerContext ctx) {
        try {
            if (!leaderboardAvailable()) {
                respondOnEventLoop(ctx, HttpResponseStatus.SERVICE_UNAVAILABLE, ADMISSION_CLOSED_TEXT); return;
            }
            respondOnEventLoop(ctx, HttpResponseStatus.OK, leaderboardJson(),
                    "application/json; charset=utf-8");
        } catch (IOException | RuntimeException unavailable) {
            LOG.log(Level.WARNING, "Leaderboard query failed", unavailable);
            respondOnEventLoop(ctx, HttpResponseStatus.SERVICE_UNAVAILABLE, "leaderboard unavailable");
        }
    }

    /** Check again on the persistence queue because admission can change after auth. */
    private boolean leaderboardAvailable() {
        return admission.isAdmissionOpen() && admission.isLeaseOwned() && !admission.isDraining();
    }

    private String leaderboardJson() throws IOException {
        JsonArray array = new JsonArray();
        for (LeaderboardEntry entry : ((FirestoreRankedMatchStore) store).top100()) {
            JsonObject row = new JsonObject();
            row.addProperty("rank", entry.getRank());
            row.addProperty("user_id", entry.getUserId());
            row.addProperty("display_name", entry.getDisplayName());
            row.addProperty("rating", entry.getRating());
            row.addProperty("wins", entry.getWins());
            row.addProperty("losses", entry.getLosses());
            row.addProperty("games", entry.getGames());
            array.add(row);
        }
        return array.toString();
    }

    void handleAdmin(ChannelHandlerContext ctx, FullHttpRequest request, Supplier<String> roomStatus) {
        String authorization = request.headers().get(HttpHeaderNames.AUTHORIZATION);
        byte[] supplied = authorization != null && authorization.startsWith(BEARER)
                ? authorization.substring(BEARER.length()).getBytes(StandardCharsets.UTF_8) : new byte[0];
        if (!MessageDigest.isEqual(adminToken, supplied)) {
            respond(ctx, HttpResponseStatus.UNAUTHORIZED, "unauthorized"); return;
        }
        dispatchAuthorizedAdmin(ctx, request, roomStatus);
    }

    /** Route only after the constant-time operator token check above succeeds. */
    private void dispatchAuthorizedAdmin(ChannelHandlerContext ctx, FullHttpRequest request,
            Supplier<String> roomStatus) {
        String path = request.uri();
        String method = request.method().name();
        if ("GET".equals(method) && "/admin/status".equals(path)) {
            sendAdminStatus(ctx, roomStatus);
        } else if ("POST".equals(method) && "/admin/drain".equals(path)) {
            admission.beginDrain();
            changeAdmission(ctx, false);
        } else if ("POST".equals(method) && "/admin/open".equals(path)) {
            changeAdmission(ctx, true);
        } else if ("POST".equals(method) && path.startsWith(RECOVER_STOPPED_RUN_PREFIX)) {
            recoverStoppedRun(ctx, path.substring(RECOVER_STOPPED_RUN_PREFIX.length()));
        } else respond(ctx, HttpResponseStatus.NOT_FOUND, NOT_FOUND_TEXT);
    }

    private void sendAdminStatus(ChannelHandlerContext ctx, Supplier<String> roomStatus) {
        try {
            roomsExecutor.execute(() -> {
                String status = roomStatus.get();
                ctx.executor().execute(() -> respond(ctx, HttpResponseStatus.OK, status));
            });
        } catch (RejectedExecutionException rejected) {
            respond(ctx, HttpResponseStatus.SERVICE_UNAVAILABLE, "server stopping");
        }
    }

    private void recoverStoppedRun(ChannelHandlerContext ctx, String stoppedRun) {
        if (!stoppedRun.matches("[A-Za-z0-9-]{1,128}") || runId.equals(stoppedRun)) {
            respond(ctx, HttpResponseStatus.BAD_REQUEST, "invalid run id"); return;
        }
        if (admission.isAdmissionOpen()) {
            respond(ctx, HttpResponseStatus.CONFLICT, "close admission first"); return;
        }
        try {
            persistenceExecutor.execute(() -> {
                try {
                    int settled = store.voidStoppedRun(runId, stoppedRun);
                    ctx.executor().execute(() -> respond(ctx, HttpResponseStatus.OK, "voided=" + settled));
                } catch (IOException | RuntimeException failure) {
                    ctx.executor().execute(() -> respond(ctx, HttpResponseStatus.SERVICE_UNAVAILABLE,
                            "recovery failed"));
                }
            });
        } catch (RejectedExecutionException full) {
            respond(ctx, HttpResponseStatus.SERVICE_UNAVAILABLE, SERVER_BUSY_TEXT);
        }
    }

    private void changeAdmission(ChannelHandlerContext ctx, boolean enabled) {
        if (admission.isClosed()) { respond(ctx, HttpResponseStatus.SERVICE_UNAVAILABLE, "server stopping"); return; }
        try {
            leaseExecutor.execute(() -> {
                if (admission.isClosed()) return;
                try {
                    RunLease lease = admission.setAdmission(enabled);
                    if (!lease.isOwned() || lease.isEnabled() != enabled) {
                        ctx.executor().execute(() -> respond(ctx, HttpResponseStatus.CONFLICT,
                                "run does not own admission"));
                        return;
                    }
                    admission.setDraining(!enabled);
                    admission.applyLease(lease);
                    ctx.executor().execute(() -> respond(ctx, HttpResponseStatus.OK,
                            enabled ? "open" : "draining"));
                } catch (IOException | RuntimeException failure) {
                    admission.failAdmissionUpdate();
                    ctx.executor().execute(() -> respond(ctx, HttpResponseStatus.SERVICE_UNAVAILABLE,
                            "admission update failed"));
                }
            });
        } catch (RejectedExecutionException rejected) {
            respond(ctx, HttpResponseStatus.SERVICE_UNAVAILABLE, "server stopping");
        }
    }

    static boolean isBearerHeader(String authorization) {
        return authorization != null && authorization.startsWith(BEARER)
                && authorization.length() <= 8200 && authorization.length() >= 15;
    }

    static boolean isExpired(AuthIdentity identity) {
        return identity.getExpiresAtEpochSecond() <= System.currentTimeMillis() / 1000L;
    }
}
