package kr.ac.jbnu.se.tetris.firebase.server;

import java.util.Arrays;
import kr.ac.jbnu.se.tetris.firebase.server.RankedMatchRules.LeaseAction;
import kr.ac.jbnu.se.tetris.firebase.server.RankedMatchRules.LeaseDecision;
import kr.ac.jbnu.se.tetris.firebase.server.RankedMatchRules.LeaseOutcome;
import kr.ac.jbnu.se.tetris.firebase.server.RankedMatchRules.MatchKey;
import kr.ac.jbnu.se.tetris.firebase.server.RankedMatchRules.Settlement;

/**
 * 인증·랭크 저장 서버의 판단 규칙을 Firebase 없이 검증한다.
 * 실제 Firestore 트랜잭션과 Auth 호출은 에뮬레이터 점검(*EmulatorCheck)의 몫이다.
 */
public final class FirebaseServerRulesTest {
    private static final long NOW = 1_000_000L;
    private static final String RUN = "run-a";
    private static final String OTHER = "run-b";

    public static void main(String[] args) {
        verifyTokenShape();
        verifyTokenRejectionCodes();
        verifyTokenUsability();
        verifyGameIdRequirement();
        verifyIdentityBinding();
        verifyLeaseForOwner();
        verifyLeaseForNewRun();
        verifyLeaseHolding();
        verifySettlement();
        verifyEloDelta();
        verifyIdempotencyChecks();
        verifyRanks();
        verifyInputBounds();
        verifyProfileNames();
        System.out.println("FirebaseServerRulesTest: PASS");
    }

    // ── 토큰 ─────────────────────────────────────────────────────────────

    private static void verifyTokenShape() {
        check(FirebaseTokenChecks.wellFormed("aaa.bbb.ccc"), "three segments accepted");
        check(FirebaseTokenChecks.wellFormed("a-_1.b-_2."), "empty signature segment accepted like the SDK");
        check(!FirebaseTokenChecks.wellFormed(null), "null rejected");
        check(!FirebaseTokenChecks.wellFormed(""), "empty rejected");
        check(!FirebaseTokenChecks.wellFormed("aaa.bbb"), "two segments rejected");
        check(!FirebaseTokenChecks.wellFormed("aaa..ccc"), "empty payload rejected");
        check(!FirebaseTokenChecks.wellFormed("aaa.bbb.ccc.ddd"), "four segments rejected");
        check(!FirebaseTokenChecks.wellFormed("aa a.bbb.ccc"), "whitespace rejected");
        check(!FirebaseTokenChecks.wellFormed("aaa.bbb.cc+c"), "non base64url characters rejected");
        check(!FirebaseTokenChecks.wellFormed("aaa.bbb.ccc\n"), "trailing newline rejected");
        check(FirebaseTokenChecks.wellFormed(repeat('a', 16380) + ".b.c"), "16384 characters accepted");
        check(!FirebaseTokenChecks.wellFormed(repeat('a', 16381) + ".b.c"), "16385 characters rejected");
    }

    private static void verifyTokenRejectionCodes() {
        for (String code : new String[] { "EXPIRED_ID_TOKEN", "REVOKED_ID_TOKEN", "INVALID_ID_TOKEN",
            "USER_DISABLED", "USER_NOT_FOUND", "INVALID_CREDENTIAL" })
            check(FirebaseTokenChecks.rejectsToken(code), code + " is an authentication failure");
        for (String code : new String[] { "", "CERTIFICATE_FETCH_FAILED", "CONFIGURATION_NOT_FOUND", "TENANT_NOT_FOUND" })
            check(!FirebaseTokenChecks.rejectsToken(code), code + " is a service failure, not a rejection");
        check(!FirebaseTokenChecks.rejectsToken(null), "missing code is a service failure");
    }

    private static void verifyTokenUsability() {
        check(FirebaseTokenChecks.usable("uid", 101L, 100L), "future expiry accepted");
        check(FirebaseTokenChecks.usable("uid", Integer.valueOf(101), 100L), "integer claim accepted");
        check(FirebaseTokenChecks.usable("uid", Double.valueOf(101.9), 100L), "numeric claim truncated, still future");
        check(!FirebaseTokenChecks.usable("uid", 100L, 100L), "expiry equal to now rejected");
        check(!FirebaseTokenChecks.usable("uid", 99L, 100L), "past expiry rejected");
        check(!FirebaseTokenChecks.usable("uid", "101", 100L), "string claim rejected");
        check(!FirebaseTokenChecks.usable("uid", null, 100L), "missing claim rejected");
        check(!FirebaseTokenChecks.usable(null, 101L, 100L), "missing uid rejected");
        check(!FirebaseTokenChecks.usable("", 101L, 100L), "empty uid rejected");
    }

    // ── 계정 묶기 ─────────────────────────────────────────────────────────

    private static void verifyGameIdRequirement() {
        check(IdentityRules.needsGameId(null, null, false), "no email needs a game ID");
        check(IdentityRules.needsGameId(null, null, true), "no email is refused even for migrated accounts");
        check(IdentityRules.needsGameId("a@real.example", null, false), "real email without migration refused");
        check(!IdentityRules.needsGameId("a@real.example", null, true), "migrated real email allowed");
        check(!IdentityRules.needsGameId("neo@players.campus-quest.invalid", "neo", false), "ID account allowed");
    }

    private static void verifyIdentityBinding() {
        String email = "neo@players.campus-quest.invalid";
        String legacy = "old@real.example";
        IdentityRules.Reservation mine = IdentityRules.Reservation.heldBy("u1");
        IdentityRules.Reservation free = IdentityRules.Reservation.free();
        IdentityRules.Reservation none = IdentityRules.Reservation.untracked();

        IdentityRules.Binding fresh = IdentityRules.bind("u1", email, "neo", null, free);
        check("neo".equals(fresh.displayName) && fresh.createIdentity && fresh.reserveName,
                "first login creates the identity and reserves the name");

        IdentityRules.Binding returning = IdentityRules.bind("u1", email, "neo",
                stored("u1", "NEO@players.campus-quest.invalid", "neo"), mine);
        check("neo".equals(returning.displayName) && !returning.createIdentity && !returning.reserveName,
                "returning login writes nothing and ignores email case");

        IdentityRules.Binding repair = IdentityRules.bind("u1", email, "neo", stored("u1", email, "neo"), free);
        check(!repair.createIdentity && repair.reserveName, "missing reservation is restored for its owner");

        IdentityRules.Binding migrated = IdentityRules.bind("u2", legacy, null, stored("u2", legacy, "OldName"), none);
        check("OldName".equals(migrated.displayName) && !migrated.createIdentity && !migrated.reserveName,
                "migrated account keeps its stored name and reserves nothing");

        rejects("GAME_ID_CHANGED", () -> IdentityRules.bind("u1", email, "neo",
                stored("someone-else", email, "neo"), mine), "identity owned by another uid");
        rejects("GAME_ID_CHANGED", () -> IdentityRules.bind("u1", email, "neo",
                stored("u1", "trinity@players.campus-quest.invalid", "neo"), mine), "email changed");
        rejects("GAME_ID_CHANGED", () -> IdentityRules.bind("u1", email, "neo",
                stored("u1", null, "neo"), mine), "stored email missing");
        rejects("LEGACY_IDENTITY_REQUIRED", () -> IdentityRules.bind("u2", legacy, null, null, none),
                "unseeded legacy account");
        rejects("GAME_ID_RESERVED", () -> IdentityRules.bind("u1", email, "neo",
                null, IdentityRules.Reservation.heldBy("u9")), "name reserved by another uid");
        rejects("GAME_ID_RESERVED", () -> IdentityRules.bind("u1", email, "neo",
                stored("u1", email, "neo"), IdentityRules.Reservation.heldBy(null)), "reservation without an owner");
        rejects("INVALID_GAME_IDENTITY", () -> IdentityRules.bind("u1", email, "neo",
                stored("u1", email, "morpheus"), mine), "stored name differs from the ID");
        rejects("INVALID_GAME_IDENTITY", () -> IdentityRules.bind("u2", legacy, null,
                stored("u2", legacy, ""), none), "empty stored name");
        rejects("INVALID_GAME_IDENTITY", () -> IdentityRules.bind("u2", legacy, null,
                stored("u2", legacy, null), none), "missing stored name");
        rejects("INVALID_GAME_IDENTITY", () -> IdentityRules.bind("u2", legacy, null,
                stored("u2", legacy, repeat('n', 33)), none), "stored name too long");
        check(IdentityRules.isValidDisplayName(repeat('n', 32), null), "32 character legacy name allowed");

        // 거부 사유가 여러 개면 계정 소유 불일치가 예약 충돌보다 먼저 보고된다.
        rejects("GAME_ID_CHANGED", () -> IdentityRules.bind("u1", email, "neo",
                stored("someone-else", email, "neo"), IdentityRules.Reservation.heldBy("u9")),
                "ownership is checked before reservation");
    }

    private static IdentityRules.StoredIdentity stored(String uid, String email, String displayName) {
        return new IdentityRules.StoredIdentity(uid, email, displayName);
    }

    // ── 실행 임대 ─────────────────────────────────────────────────────────

    private static void verifyLeaseForOwner() {
        long live = NOW + 1;
        lease(LeaseAction.RENEW, RUN, RUN, live, true, LeaseOutcome.EXTEND, true, "owner renews an open run");
        lease(LeaseAction.RENEW, RUN, RUN, live, false, LeaseOutcome.EXTEND, false, "renew keeps admission closed");
        lease(LeaseAction.DRAIN, RUN, RUN, live, true, LeaseOutcome.EXTEND, false, "drain closes admission");
        lease(LeaseAction.OPEN, RUN, RUN, live, false, LeaseOutcome.EXTEND, true, "owner reopens admission");
        lease(LeaseAction.CLAIM, RUN, RUN, live, false, LeaseOutcome.EXTEND, false, "re-claim keeps admission closed");
        lease(LeaseAction.CLAIM, RUN, RUN, live, true, LeaseOutcome.EXTEND, true, "re-claim keeps admission open");

        lease(LeaseAction.RENEW, RUN, RUN, NOW, true, LeaseOutcome.REFUSE, true, "expired own lease is not renewed");
        lease(LeaseAction.CLAIM, RUN, RUN, NOW, true, LeaseOutcome.REFUSE, true, "expired own lease is not re-claimed");
        lease(LeaseAction.OPEN, RUN, RUN, NOW - 1, false, LeaseOutcome.REFUSE, false, "expired owner cannot reopen");
        lease(LeaseAction.RENEW, RUN, OTHER, live, true, LeaseOutcome.REFUSE, true, "non-owner cannot renew");
        lease(LeaseAction.DRAIN, RUN, OTHER, NOW - 1, true, LeaseOutcome.REFUSE, true, "non-owner cannot drain even after expiry");
        lease(LeaseAction.RENEW, RUN, null, 0, false, LeaseOutcome.REFUSE, false, "renew without any owner refused");
        check(RankedMatchRules.ownerOnly(LeaseAction.RENEW) && RankedMatchRules.ownerOnly(LeaseAction.DRAIN)
                && !RankedMatchRules.ownerOnly(LeaseAction.CLAIM) && !RankedMatchRules.ownerOnly(LeaseAction.OPEN),
                "only claim and open need the migration gate");
    }

    private static void verifyLeaseForNewRun() {
        lease(LeaseAction.CLAIM, RUN, OTHER, NOW + 1, true, LeaseOutcome.REFUSE, true, "live lease blocks takeover");
        lease(LeaseAction.OPEN, RUN, OTHER, NOW + 1, false, LeaseOutcome.REFUSE, false, "live lease blocks open");
        lease(LeaseAction.CLAIM, RUN, OTHER, NOW, true, LeaseOutcome.TAKE_OVER, true, "expired lease is taken over");
        lease(LeaseAction.CLAIM, RUN, OTHER, NOW, false, LeaseOutcome.REFUSE, false, "claim never opens closed admission");
        lease(LeaseAction.OPEN, RUN, OTHER, NOW, false, LeaseOutcome.TAKE_OVER, true, "open takes over and enables");
        lease(LeaseAction.CLAIM, RUN, null, 0, true, LeaseOutcome.TAKE_OVER, true, "first run claims an enabled gate");
        lease(LeaseAction.CLAIM, RUN, null, 0, false, LeaseOutcome.REFUSE, false, "first run waits while disabled");
        lease(LeaseAction.OPEN, RUN, null, 0, false, LeaseOutcome.TAKE_OVER, true, "first run opens the gate");
        // 소유자가 없으면 임대 시각이 미래여도 막지 않는다.
        lease(LeaseAction.CLAIM, RUN, null, NOW + 1, true, LeaseOutcome.TAKE_OVER, true, "ownerless gate is claimable");
    }

    private static void verifyLeaseHolding() {
        check(RankedMatchRules.holdsLease(RUN, RUN, NOW + 1, true, true, NOW), "open owner may start matches");
        check(RankedMatchRules.holdsLease(RUN, RUN, NOW + 1, false, false, NOW), "draining owner may still finish matches");
        check(!RankedMatchRules.holdsLease(RUN, RUN, NOW + 1, false, true, NOW), "draining owner may not start matches");
        check(!RankedMatchRules.holdsLease(RUN, RUN, NOW, true, false, NOW), "lease ending now is expired");
        check(!RankedMatchRules.holdsLease(RUN, OTHER, NOW + 1, true, false, NOW), "another run's lease is not ours");
        check(!RankedMatchRules.holdsLease(RUN, null, NOW + 1, true, false, NOW), "no owner means no lease");
    }

    // ── 경기 결과 ─────────────────────────────────────────────────────────

    private static void verifySettlement() {
        Settlement first = RankedMatchRules.settle("a", "b", "a", 1000, 1000);
        check(first.firstWon && !first.secondWon && first.firstRatingAfter == 1016 && first.secondRatingAfter == 984,
                "equal ratings move 16 points");
        Settlement second = RankedMatchRules.settle("a", "b", "b", 1000, 1000);
        check(!second.firstWon && second.secondWon && second.firstRatingAfter == 984 && second.secondRatingAfter == 1016,
                "second player can win");
        Settlement upset = RankedMatchRules.settle("a", "b", "b", 1400, 1000);
        Settlement expected = RankedMatchRules.settle("a", "b", "a", 1400, 1000);
        check(upset.secondRatingAfter - 1000 > expected.firstRatingAfter - 1400, "an upset is worth more than a favourite's win");
        for (int[] pair : new int[][] { { 1000, 1000 }, { 1400, 1000 }, { 800, 2200 }, { 0, 3000 } }) {
            Settlement s = RankedMatchRules.settle("a", "b", "a", pair[0], pair[1]);
            check(s.firstRatingAfter + s.secondRatingAfter == pair[0] + pair[1], "rating points are conserved");
            check(s.firstRatingAfter >= pair[0], "the winner never loses points");
        }
        for (String winner : new String[] { null, "", "c", "A" }) {
            try {
                RankedMatchRules.settle("a", "b", winner, 1000, 1000);
                throw new AssertionError("winner " + winner + " should be rejected");
            } catch (IllegalStateException rejected) {
                check("INVALID_WINNER".equals(rejected.getMessage()), "invalid winner code");
            }
        }
        check(RankedMatchRules.isParticipant("a", "a", "b") && RankedMatchRules.isParticipant("b", "a", "b")
                && !RankedMatchRules.isParticipant("c", "a", "b") && !RankedMatchRules.isParticipant(null, "a", "b"),
                "only the two players can be the winner");
    }

    private static void verifyEloDelta() {
        check(RankedMatchRules.eloDelta(1000, 1000) == 16, "even match is 16");
        check(RankedMatchRules.eloDelta(1400, 1000) == 3, "400 point favourite gains 3");
        check(RankedMatchRules.eloDelta(1000, 1400) == 29, "400 point underdog gains 29");
        check(RankedMatchRules.eloDelta(3000, 0) == 0, "overwhelming favourite gains nothing");
        check(RankedMatchRules.eloDelta(0, 3000) == 32, "delta is capped at 32");
        int previous = 33;
        for (int gap = -800; gap <= 800; gap += 50) {
            int delta = RankedMatchRules.eloDelta(1500 + gap, 1500);
            check(delta >= 0 && delta <= 32 && delta <= previous, "delta shrinks as the winner's lead grows");
            previous = delta;
        }
    }

    private static void verifyIdempotencyChecks() {
        MatchKey requested = new MatchKey("r", "v1", "a", "b");
        check(RankedMatchRules.sameMatch(requested, new MatchKey("r", "v1", "a", "b")), "identical request matches");
        check(!RankedMatchRules.sameMatch(requested, new MatchKey("x", "v1", "a", "b")), "different run conflicts");
        check(!RankedMatchRules.sameMatch(requested, new MatchKey("r", "v2", "a", "b")), "different rules conflict");
        check(!RankedMatchRules.sameMatch(requested, new MatchKey("r", "v1", "b", "a")), "swapped players conflict");
        check(!RankedMatchRules.sameMatch(requested, new MatchKey("r", "v1", "a", null)), "missing stored player conflicts");
        check(!RankedMatchRules.sameMatch(requested, new MatchKey(null, null, null, null)), "empty stored match conflicts");

        check(RankedMatchRules.sameResult("a", "KO", "a", "KO"), "same result is idempotent");
        check(!RankedMatchRules.sameResult("a", "KO", "b", "KO"), "different winner conflicts");
        check(!RankedMatchRules.sameResult("a", "KO", "a", "TIMEOUT"), "different reason conflicts");
        check(!RankedMatchRules.sameResult(null, "KO", null, "KO"), "missing winner never matches");
    }

    private static void verifyRanks() {
        check(Arrays.equals(RankedMatchRules.ranks(new int[] { }), new int[] { }), "empty board");
        check(Arrays.equals(RankedMatchRules.ranks(new int[] { 1200 }), new int[] { 1 }), "single player");
        check(Arrays.equals(RankedMatchRules.ranks(new int[] { 1300, 1200, 1100 }), new int[] { 1, 2, 3 }), "distinct ratings");
        check(Arrays.equals(RankedMatchRules.ranks(new int[] { 1300, 1300, 1100, 1100, 1100, 900 }),
                new int[] { 1, 1, 3, 3, 3, 6 }), "ties share a rank and the next rank is skipped");
    }

    private static void verifyInputBounds() {
        check(RankedMatchRules.validId("match-1"), "ordinary id");
        check(RankedMatchRules.validId(repeat('m', 256)), "256 character id");
        check(!RankedMatchRules.validId(repeat('m', 257)), "257 character id");
        check(!RankedMatchRules.validId(null) && !RankedMatchRules.validId(""), "missing id");
        check(!RankedMatchRules.validId("a/b"), "path separator would escape the collection");
        check(RankedMatchRules.validText("KO") && RankedMatchRules.validText(repeat('r', 100)), "short text");
        check(!RankedMatchRules.validText(repeat('r', 101)) && !RankedMatchRules.validText("")
                && !RankedMatchRules.validText(null), "bounded text");
        check(RankedMatchRules.validText("a/b"), "free text may contain a slash");
    }

    private static void verifyProfileNames() {
        check("neo".equals(RankedMatchRules.profileName("neo", "Display", "uid-123456789")), "game ID wins over display name");
        check("Display".equals(RankedMatchRules.profileName(null, "Display", "uid-123456789")), "display name is the fallback");
        check("Player uid-1234".equals(RankedMatchRules.profileName(null, null, "uid-123456789")), "missing names use the uid prefix");
        check("Player uid-1234".equals(RankedMatchRules.profileName(null, "   ", "uid-123456789")), "blank names use the uid prefix");
        check("Player uid-1234".equals(RankedMatchRules.profileName(null, repeat('n', 33), "uid-123456789")), "long names use the uid prefix");
        check(repeat('n', 32).equals(RankedMatchRules.profileName(null, repeat('n', 32), "uid-123456789")), "32 characters is allowed");
        check("Player abc".equals(RankedMatchRules.fallbackName("abc")), "short uid is used whole");
    }

    // ── helpers ──────────────────────────────────────────────────────────

    private static void lease(LeaseAction action, String runId, String owner, long until, boolean enabled,
            LeaseOutcome outcome, boolean reportedEnabled, String message) {
        LeaseDecision decision = RankedMatchRules.decideLease(action, runId, owner, until, enabled, NOW);
        check(decision.outcome == outcome && decision.enabled == reportedEnabled,
                message + " -> got " + decision.outcome + "/" + decision.enabled);
    }

    private static void rejects(String code, Runnable binding, String message) {
        try {
            binding.run();
        } catch (IdentityRules.Rejected rejected) {
            check(code.equals(rejected.getMessage()), message + " -> got " + rejected.getMessage());
            return;
        }
        throw new AssertionError(message + " should be rejected with " + code);
    }

    private static String repeat(char c, int count) {
        char[] chars = new char[count];
        Arrays.fill(chars, c);
        return new String(chars);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private FirebaseServerRulesTest() { }
}
