package kr.ac.jbnu.se.tetris.firebase.server;

import static kr.ac.jbnu.se.tetris.firebase.server.FirestoreSchema.*;

import com.google.api.core.ApiFuture;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Transaction;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import kr.ac.jbnu.se.tetris.auth.AuthException;
import kr.ac.jbnu.se.tetris.auth.UsernameIdentity;

/** Binds verified Auth identities to permanent game IDs; public Auth profile edits grant no new name. */
final class FirebaseIdentityRegistry {
    private final Firestore firestore;
    FirebaseIdentityRegistry(Firestore firestore) { this.firestore = firestore; }

    String resolve(String uid, String email, boolean migrated) throws IOException, AuthException {
        final String username = UsernameIdentity.fromEmail(email);
        if (IdentityRules.needsGameId(email, username, migrated)) throw new AuthException("GAME_ID_REQUIRED");
        String key = Base64.getUrlEncoder().withoutPadding().encodeToString(uid.getBytes(StandardCharsets.UTF_8));
        DocumentReference identity = firestore.collection(RANKED_IDENTITIES).document(key);
        DocumentReference name = username == null ? null : firestore.collection(RANKED_USERNAMES).document(username);
        ApiFuture<String> operation = firestore.runTransaction(
                tx -> bindInTransaction(tx, identity, name, uid, email, username));
        return await(operation);
    }

    /** 신원 문서와 아이디 예약 문서를 함께 확인하고, 처음 보는 계정이면 둘 다 만든다. */
    private static String bindInTransaction(Transaction tx, DocumentReference identity, DocumentReference name,
            String uid, String email, String username) throws InterruptedException, ExecutionException {
        DocumentSnapshot existing = tx.get(identity).get();
        DocumentSnapshot reserved = name == null ? null : tx.get(name).get();
        IdentityRules.StoredIdentity stored = existing.exists() ? new IdentityRules.StoredIdentity(
                existing.getString(USER_ID), existing.getString(EMAIL), existing.getString(DISPLAY_NAME)) : null;
        IdentityRules.Reservation reservation = reserved == null ? IdentityRules.Reservation.untracked()
                : reserved.exists() ? IdentityRules.Reservation.heldBy(reserved.getString(USER_ID))
                : IdentityRules.Reservation.free();
        IdentityRules.Binding binding = IdentityRules.bind(uid, email, username, stored, reservation);
        if (binding.createIdentity) {
            Map<String, Object> fields = new HashMap<>();
            fields.put(USER_ID, uid);
            fields.put(EMAIL, email);
            fields.put(DISPLAY_NAME, binding.displayName);
            tx.create(identity, fields);
        }
        if (binding.reserveName) {
            Map<String, Object> fields = new HashMap<>();
            fields.put(USER_ID, uid);
            tx.create(name, fields);
        }
        return binding.displayName;
    }

    private static String await(ApiFuture<String> operation) throws IOException, AuthException {
        try { return operation.get(15, TimeUnit.SECONDS); }
        catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Identity lookup interrupted", interrupted);
        } catch (TimeoutException unavailable) {
            operation.cancel(false);
            throw new IOException("Identity lookup timed out", unavailable);
        } catch (ExecutionException failed) {
            for (Throwable cause = failed.getCause(); cause != null; cause = cause.getCause()) {
                if (cause instanceof IdentityRules.Rejected) throw new AuthException(cause.getMessage());
            }
            throw new IOException("Identity lookup unavailable", failed.getCause());
        }
    }
}
