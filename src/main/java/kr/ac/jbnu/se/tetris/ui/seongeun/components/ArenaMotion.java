package kr.ac.jbnu.se.tetris.ui.seongeun.components;

/** Timing curves shared by fighter placement and attack effects. */
final class ArenaMotion {
    /** 준비 동작, 전진, 착탄 경직, 복귀를 타임스탬프 하나로 계산한다. */
    static float attackPose(long age) {
        if (age < 0 || age >= 720) return 0f;
        if (age < 100) return -0.14f * smooth(age / 100f);
        if (age < 310) return -0.14f + 1.14f * smooth((age - 100) / 210f);
        if (age < 425) return 1f;
        return 1f - smooth((age - 425) / 295f);
    }

    static float smooth(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    static int attackLift(long age, int spriteHeight) {
        if (age < 100 || age >= 520) return 0;
        if (age < 310) return Math.round((float) Math.sin(Math.PI * (age - 100) / 420f)
                * spriteHeight * 0.10f);
        int contactHeight = Math.round(spriteHeight * 0.10f);
        if (age < 425) return contactHeight;
        return Math.round(contactHeight * (1f - smooth((age - 425) / 95f)));
    }

    static int hitRecoil(long age, int distance) {
        if (age < 0 || age >= 300) return 0;
        float impulse = (float) Math.sin(Math.min(1f, age / 60f) * Math.PI / 2);
        float fade = 1f - age / 300f;
        return Math.round(distance * impulse * fade * fade);
    }

    private ArenaMotion() { }
}
