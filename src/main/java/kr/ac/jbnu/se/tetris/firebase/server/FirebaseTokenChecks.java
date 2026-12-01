package kr.ac.jbnu.se.tetris.firebase.server;

import java.util.regex.Pattern;

/** Firebase SDK를 부르기 전후에 하는 ID 토큰 판단. 네트워크 없이 검증할 수 있도록 분리했다. */
final class FirebaseTokenChecks {
    private static final int MAX_TOKEN_LENGTH = 16384;
    private static final Pattern JWT_SHAPE = Pattern.compile("[A-Za-z0-9_\\-]+\\.[A-Za-z0-9_\\-]+\\.[A-Za-z0-9_\\-]*");

    private FirebaseTokenChecks() { }

    /** 길이와 JWT 세 구획 모양만 본다. 서명 확인은 Firebase Auth가 한다. */
    static boolean wellFormed(String accessToken) {
        return accessToken != null && accessToken.length() <= MAX_TOKEN_LENGTH
                && JWT_SHAPE.matcher(accessToken).matches();
    }

    /** 토큰·계정 문제는 인증 거부로, 그 밖의 오류는 서비스 장애로 구분한다. */
    static boolean rejectsToken(String authErrorCode) {
        String code = authErrorCode == null ? "" : authErrorCode;
        return code.contains("TOKEN") || code.contains("USER_DISABLED")
                || code.contains("USER_NOT_FOUND") || code.contains("INVALID_CREDENTIAL");
    }

    /** 검증된 토큰이라도 uid가 없거나 이미 만료됐으면 쓰지 않는다. */
    static boolean usable(String uid, Object expiresAtClaim, long nowEpochSecond) {
        return uid != null && !uid.isEmpty()
                && expiresAtClaim instanceof Number
                && ((Number) expiresAtClaim).longValue() > nowEpochSecond;
    }
}
