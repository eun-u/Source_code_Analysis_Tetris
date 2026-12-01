package kr.ac.jbnu.se.tetris.firebase.server;

/** 인증된 계정을 게임 아이디에 묶을 때의 판단. Firestore 문서 대신 읽어 온 값만 받는다. */
final class IdentityRules {
    private static final int MAX_DISPLAY_NAME_LENGTH = 32;

    private IdentityRules() { }

    /** 아이디 형식 이메일이 아니면 이관된 계정만 통과시킨다. */
    static boolean needsGameId(String email, String username, boolean migrated) {
        return email == null || (username == null && !migrated);
    }

    /**
     * 신원 문서와 아이디 예약 문서의 현재 값으로 결과를 정한다.
     *
     * @param stored 이미 있는 신원 문서. 처음 보는 계정이면 null
     * @param reservation 아이디 예약 문서의 상태
     */
    static Binding bind(String uid, String email, String username, StoredIdentity stored, Reservation reservation) {
        if (stored != null) {
            if (!uid.equals(stored.uid) || !email.equalsIgnoreCase(stored.email)) {
                throw new Rejected("GAME_ID_CHANGED");
            }
        } else if (username == null) {
            // Only the migration tool may seed a real-email legacy account and its trusted name.
            throw new Rejected("LEGACY_IDENTITY_REQUIRED");
        }
        if (reservation.tracked && reservation.found && !uid.equals(reservation.ownerUid)) {
            throw new Rejected("GAME_ID_RESERVED");
        }
        String displayName = stored != null ? stored.displayName : username;
        if (!isValidDisplayName(displayName, username)) throw new Rejected("INVALID_GAME_IDENTITY");
        return new Binding(displayName, stored == null, reservation.tracked && !reservation.found);
    }

    /** 신원 문서에서 읽은 값. */
    static final class StoredIdentity {
        final String uid;
        final String email;
        final String displayName;

        StoredIdentity(String uid, String email, String displayName) {
            this.uid = uid;
            this.email = email;
            this.displayName = displayName;
        }
    }

    /** 아이디 예약 문서의 상태. 실제 이메일 이관 계정은 예약 문서를 쓰지 않는다. */
    static final class Reservation {
        final boolean tracked;
        final boolean found;
        final String ownerUid;

        private Reservation(boolean tracked, boolean found, String ownerUid) {
            this.tracked = tracked;
            this.found = found;
            this.ownerUid = ownerUid;
        }

        /** 예약 문서를 쓰지 않는 계정. */
        static Reservation untracked() { return new Reservation(false, false, null); }

        /** 아직 아무도 예약하지 않은 아이디. */
        static Reservation free() { return new Reservation(true, false, null); }

        /** 이미 예약된 아이디와 그 주인. */
        static Reservation heldBy(String ownerUid) { return new Reservation(true, true, ownerUid); }
    }

    /** 새 아이디 계정은 표시 이름이 아이디와 같아야 하고, 이관 계정은 저장된 이름만 쓴다. */
    static boolean isValidDisplayName(String displayName, String username) {
        return displayName != null && !displayName.isEmpty() && displayName.length() <= MAX_DISPLAY_NAME_LENGTH
                && (username == null || username.equals(displayName));
    }

    /** 판단 결과: 쓸 표시 이름과 새로 만들어야 하는 문서. */
    static final class Binding {
        final String displayName;
        final boolean createIdentity;
        final boolean reserveName;

        Binding(String displayName, boolean createIdentity, boolean reserveName) {
            this.displayName = displayName;
            this.createIdentity = createIdentity;
            this.reserveName = reserveName;
        }
    }

    /** 트랜잭션 안에서 던져 재시도 없이 거부 코드를 밖으로 전달한다. */
    static final class Rejected extends RuntimeException {
        private static final long serialVersionUID = 1L;
        Rejected(String code) { super(code); }
    }
}
