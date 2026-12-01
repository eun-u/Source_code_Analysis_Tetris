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
     * @param identityFound 신원 문서가 이미 있는지
     * @param nameTracked 아이디 예약 문서를 쓰는 계정인지(아이디 형식 이메일)
     * @param nameFound 예약 문서가 이미 있는지
     */
    static Binding bind(String uid, String email, String username,
            boolean identityFound, String identityUid, String identityEmail, String identityName,
            boolean nameTracked, boolean nameFound, String nameOwnerUid) {
        if (identityFound) {
            if (!uid.equals(identityUid) || !email.equalsIgnoreCase(identityEmail)) {
                throw new Rejected("GAME_ID_CHANGED");
            }
        } else if (username == null) {
            // Only the migration tool may seed a real-email legacy account and its trusted name.
            throw new Rejected("LEGACY_IDENTITY_REQUIRED");
        }
        if (nameTracked && nameFound && !uid.equals(nameOwnerUid)) {
            throw new Rejected("GAME_ID_RESERVED");
        }
        String displayName = identityFound ? identityName : username;
        if (!isValidDisplayName(displayName, username)) throw new Rejected("INVALID_GAME_IDENTITY");
        return new Binding(displayName, !identityFound, nameTracked && !nameFound);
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
