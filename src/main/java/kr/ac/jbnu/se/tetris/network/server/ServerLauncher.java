package kr.ac.jbnu.se.tetris.network.server;

import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;
import kr.ac.jbnu.se.tetris.auth.SupabaseTokenVerifier;
import kr.ac.jbnu.se.tetris.auth.TokenVerifier;
import kr.ac.jbnu.se.tetris.firebase.server.FirebaseServerContext;
import kr.ac.jbnu.se.tetris.firebase.server.FirebaseTokenVerifier;
import kr.ac.jbnu.se.tetris.firebase.server.FirestoreRankedMatchStore;
import kr.ac.jbnu.se.tetris.ranking.RankedMatchStore;
import kr.ac.jbnu.se.tetris.ranking.SupabaseRankedMatchStore;
import kr.ac.jbnu.se.tetris.supabase.SupabaseConfig;

/** Composes the configured backend and owns process startup and shutdown resources. */
final class ServerLauncher {
    private static final String BACKEND_FIREBASE = "firebase";
    private static final String BACKEND_SUPABASE = "supabase";
    // Keep the operational log category without a class dependency on the runtime server.
    private static final Logger LOG = Logger.getLogger("kr.ac.jbnu.se.tetris.network.server.RenderGameServer");

    private ServerLauncher() { }

    static void run(String[] args) throws IOException, InterruptedException {
        if (args.length != 0) throw new IllegalArgumentException("Usage: RenderGameServer");
        String configured = System.getenv("PORT");
        int port = configured == null || configured.trim().isEmpty() ? 10000 : Integer.parseInt(configured);
        String backend = backendFromEnvironment();
        int maxWebSocketConnections = environmentInt("TETRIS_MAX_WS_CONNECTIONS",
                RenderGameServer.DEFAULT_MAX_WS_CONNECTIONS);
        int maxPendingAuth = environmentInt("TETRIS_MAX_PENDING_AUTH",
                RenderGameServer.DEFAULT_MAX_PENDING_AUTH);
        String adminToken = System.getenv("TETRIS_ADMIN_TOKEN");
        if (adminToken == null || adminToken.isEmpty()) adminToken = System.getenv("RENDER_ADMIN_TOKEN");
        FirebaseServerContext firebase = null;
        try {
            TokenVerifier verifier;
            RankedMatchStore store;
            if (BACKEND_FIREBASE.equals(backend)) {
                firebase = FirebaseServerContext.fromEnvironment();
                verifier = new FirebaseTokenVerifier(firebase.getAuth(), firebase.getFirestore());
                store = new FirestoreRankedMatchStore(firebase.getFirestore(), firebase.getAuth());
            } else {
                SupabaseConfig config = SupabaseConfig.fromEnvironment();
                verifier = new SupabaseTokenVerifier(config);
                store = new SupabaseRankedMatchStore(config);
            }
            RenderGameServer server = new RenderGameServer(verifier, store, adminToken, port,
                    maxWebSocketConnections, maxPendingAuth);
            runUntilStopped(server, firebase, backend);
        } catch (IOException | InterruptedException | RuntimeException startupFailure) {
            if (firebase != null) {
                try { firebase.close(); }
                catch (RuntimeException cleanupFailure) { startupFailure.addSuppressed(cleanupFailure); }
            }
            throw startupFailure;
        }
    }

    private static String backendFromEnvironment() {
        String backend = System.getenv("TETRIS_BACKEND");
        if (backend == null || backend.trim().isEmpty()) backend = BACKEND_SUPABASE;
        backend = backend.trim().toLowerCase(Locale.ROOT);
        if (!BACKEND_FIREBASE.equals(backend) && !BACKEND_SUPABASE.equals(backend)) {
            throw new IllegalArgumentException("TETRIS_BACKEND must be firebase or supabase");
        }
        return backend;
    }

    private static void runUntilStopped(RenderGameServer server, FirebaseServerContext context, String backend)
            throws InterruptedException {
        AtomicBoolean cleaned = new AtomicBoolean();
        Runnable cleanup = () -> {
            server.close();
            if (context != null && cleaned.compareAndSet(false, true)) {
                try { context.close(); }
                catch (RuntimeException failure) { LOG.log(Level.WARNING, "Firebase shutdown failed", failure); }
            }
        };
        Runtime.getRuntime().addShutdownHook(new Thread(cleanup, "ranked-server-shutdown"));
        try {
            server.start();
            System.out.println("Ranked PvP HTTP/WebSocket server listening on 0.0.0.0:" + server.getPort()
                    + " backend=" + backend + " runId=" + server.getRunId()
                    + " admission=" + server.isAdmissionOpen());
            server.awaitStop();
        } finally { cleanup.run(); }
    }

    private static int environmentInt(String name, int defaultValue) {
        String value = System.getenv(name);
        return value == null || value.trim().isEmpty() ? defaultValue : Integer.parseInt(value.trim());
    }
}
