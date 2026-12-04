package kr.ac.jbnu.se.tetris.firebase.server;

/** 랭크 대전 저장소의 판단 규칙. Firestore 문서 대신 읽어 온 값만 받아 네트워크 없이 검증할 수 있다. */
final class RankedMatchRules {
    private static final int MAX_ID_LENGTH = 256;
    private static final int MAX_TEXT_LENGTH = 100;
    private static final int MAX_NAME_LENGTH = 32;
    private static final int FALLBACK_NAME_UID_LENGTH = 8;

    private RankedMatchRules() { }

    enum LeaseAction { CLAIM, RENEW, OPEN, DRAIN }

    enum LeaseOutcome { EXTEND, TAKE_OVER, REFUSE }

    /** 임대 판단 결과. enabled는 호출자에게 알려 줄(또는 새로 기록할) 접수 상태다. */
    static final class LeaseDecision {
        final LeaseOutcome outcome;
        final boolean enabled;

        LeaseDecision(LeaseOutcome outcome, boolean enabled) {
            this.outcome = outcome;
            this.enabled = enabled;
        }
    }

    /** 갱신과 접수 중단은 현재 소유자만 할 수 있다. 나머지는 이관 완료 확인이 먼저 필요하다. */
    static boolean ownerOnly(LeaseAction action) {
        return action == LeaseAction.RENEW || action == LeaseAction.DRAIN;
    }

    /** 임대 갱신·접수 변경·신규 실행 인수 중 무엇을 할지 정한다. */
    static LeaseDecision decideLease(LeaseAction action, String runId, String owner,
            long leaseUntilMillis, boolean enabled, long nowMillis) {
        boolean ownerOnly = ownerOnly(action);
        boolean leaseLive = leaseUntilMillis > nowMillis;
        boolean nextEnabled = ownerOnly ? action != LeaseAction.DRAIN && enabled
                : action == LeaseAction.OPEN || enabled;
        if (ownerOnly || runId.equals(owner)) {
            // 이미 소유한 실행만 연장할 수 있고, 만료된 자기 임대는 갱신하지 않는다.
            return runId.equals(owner) && leaseLive ? new LeaseDecision(LeaseOutcome.EXTEND, nextEnabled)
                    : new LeaseDecision(LeaseOutcome.REFUSE, enabled);
        }
        if (owner != null && leaseLive) return new LeaseDecision(LeaseOutcome.REFUSE, enabled);
        if (action == LeaseAction.CLAIM && !enabled) return new LeaseDecision(LeaseOutcome.REFUSE, false);
        return new LeaseDecision(LeaseOutcome.TAKE_OVER, nextEnabled);
    }

    /** 경기 기록을 바꾸려는 실행이 유효한 임대를 갖고 있는지 본다. */
    static boolean holdsLease(String runId, String owner, long leaseUntilMillis, boolean enabled,
            boolean requireOpen, long nowMillis) {
        return runId.equals(owner) && leaseUntilMillis > nowMillis && (!requireOpen || enabled);
    }

    /** 경기 하나를 가리키는 네 값. 요청 쪽 값은 null이 아니고, 저장된 쪽은 빠진 필드가 null일 수 있다. */
    static final class MatchKey {
        final String serverRunId;
        final String rulesVersion;
        final String firstUserId;
        final String secondUserId;

        MatchKey(String serverRunId, String rulesVersion, String firstUserId, String secondUserId) {
            this.serverRunId = serverRunId;
            this.rulesVersion = rulesVersion;
            this.firstUserId = firstUserId;
            this.secondUserId = secondUserId;
        }
    }

    /** 같은 경기 번호로 다시 들어온 요청이 기존 경기와 같은 내용인지 본다. */
    static boolean sameMatch(MatchKey requested, MatchKey stored) {
        return requested.serverRunId.equals(stored.serverRunId) && requested.rulesVersion.equals(stored.rulesVersion)
                && requested.firstUserId.equals(stored.firstUserId) && requested.secondUserId.equals(stored.secondUserId);
    }

    /** 이미 확정된 경기에 같은 결과가 다시 들어온 경우만 멱등 성공으로 본다. */
    static boolean sameResult(String winnerUserId, String reason, String storedWinnerUserId, String storedReason) {
        return winnerUserId != null && winnerUserId.equals(storedWinnerUserId) && reason.equals(storedReason);
    }

    static boolean isParticipant(String userId, String firstUserId, String secondUserId) {
        return userId != null && (userId.equals(firstUserId) || userId.equals(secondUserId));
    }

    /** 승자가 두 참가자 중 하나일 때만 점수를 정산한다. */
    static Settlement settle(String firstUserId, String secondUserId, String winnerUserId,
            int firstRating, int secondRating) {
        if (!isParticipant(winnerUserId, firstUserId, secondUserId)) {
            throw new IllegalStateException("INVALID_WINNER");
        }
        boolean firstWon = winnerUserId.equals(firstUserId);
        boolean secondWon = winnerUserId.equals(secondUserId);
        int delta = firstWon ? eloDelta(firstRating, secondRating) : eloDelta(secondRating, firstRating);
        return new Settlement(firstWon, secondWon,
                firstRating + (firstWon ? delta : -delta), secondRating + (secondWon ? delta : -delta));
    }

    static final class Settlement {
        final boolean firstWon;
        final boolean secondWon;
        final int firstRatingAfter;
        final int secondRatingAfter;

        Settlement(boolean firstWon, boolean secondWon, int firstRatingAfter, int secondRatingAfter) {
            this.firstWon = firstWon;
            this.secondWon = secondWon;
            this.firstRatingAfter = firstRatingAfter;
            this.secondRatingAfter = secondRatingAfter;
        }
    }

    /** PostgreSQL numeric round() for a positive Elo delta is equivalent to this calculation. */
    static int eloDelta(int winnerRating, int loserRating) {
        double expected = 1.0 / (1.0 + Math.pow(10.0, (loserRating - winnerRating) / 400.0));
        return (int) Math.floor(32.0 * (1.0 - expected) + 0.5);
    }

    /** 점수 내림차순으로 정렬된 목록의 순위. 동점은 같은 순위, 다음 순위는 건너뛴다. */
    static int[] ranks(int[] ratingsDescending) {
        int[] ranks = new int[ratingsDescending.length];
        int rank = 0;
        int previousRating = Integer.MIN_VALUE;
        for (int i = 0; i < ratingsDescending.length; i++) {
            if (ratingsDescending[i] != previousRating) rank = i + 1;
            previousRating = ratingsDescending[i];
            ranks[i] = rank;
        }
        return ranks;
    }

    /** 문서 경로로 쓰는 식별자: 비어 있지 않고, 길지 않고, 경로 구분자가 없어야 한다. */
    static boolean validId(String value) {
        return value != null && !value.isEmpty() && value.length() <= MAX_ID_LENGTH && value.indexOf('/') < 0;
    }

    /** 규칙 버전·종료 사유처럼 그대로 저장하는 짧은 문자열. */
    static boolean validText(String value) {
        return value != null && !value.isEmpty() && value.length() <= MAX_TEXT_LENGTH;
    }

    /** 아이디 형식 이메일이면 그 아이디, 아니면 표시 이름, 둘 다 못 쓰면 uid 앞부분으로 만든 이름. */
    static String profileName(String usernameFromEmail, String displayName, String uid) {
        String name = usernameFromEmail != null ? usernameFromEmail : displayName;
        if (name == null || name.trim().isEmpty() || name.length() > MAX_NAME_LENGTH) return fallbackName(uid);
        return name;
    }

    static String fallbackName(String uid) {
        return "Player " + uid.substring(0, Math.min(FALLBACK_NAME_UID_LENGTH, uid.length()));
    }
}
