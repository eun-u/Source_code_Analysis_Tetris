package kr.ac.jbnu.se.tetris.ui.seongeun.components;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.Serializable;
import static kr.ac.jbnu.se.tetris.ui.seongeun.components.ArenaMotion.smooth;
import static kr.ac.jbnu.se.tetris.ui.seongeun.components.ArenaPalette.IMPACT_MS;

/** Applies frame-local fighter pose and preserves the Graphics2D transform. */
final class ArenaCombatPose implements Serializable {
    private static final long serialVersionUID = 1L;
    private boolean effectsEnabled;
    private long finishedAt;
    private long playerPlacementAt;
    private long monsterPlacementAt;

    void update(boolean effectsEnabled, long finishedAt, long playerPlacementAt, long monsterPlacementAt) {
        this.effectsEnabled = effectsEnabled;
        this.finishedAt = finishedAt;
        this.playerPlacementAt = playerPlacementAt;
        this.monsterPlacementAt = monsterPlacementAt;
    }

    // 같은 일러스트를 발 고정 변형으로 그려 준비·돌진·경직·회복을 구분한다. 
    void paintCombatPose(
        Graphics2D g, BufferedImage sprite,
        int x, int y, int width, int height,
        long now, long attackAge, long hitAge,
        float knockout, int facing,
        boolean victor, Color fallback) {

        PoseTransform pose = calculateCombatPose(
                now, attackAge, hitAge,
                knockout, facing, victor, height);

        Graphics2D posed = (Graphics2D) g.create();

        try {
            posed.translate(
                    x + width / 2.0,
                    y + height - pose.hop);

            posed.shear(pose.lean, 0);
            posed.scale(pose.scaleX, pose.scaleY);

            if (sprite != null) {
                posed.drawImage(sprite, -width / 2, -height, null);
            } else {
                posed.setColor(fallback);
                posed.fillRect(
                        -width / 2, -height, width, height);
            }
        } finally {
            posed.dispose();
        }
    }

    // 애니메이션 계산 통합
    private PoseTransform calculateCombatPose(
        long now, long attackAge, long hitAge,
        float knockout, int facing,
        boolean victor, int height) {

        float breathe = effectsEnabled && finishedAt < 0
                ? (float) Math.sin(now / 520.0)
                : 0f;

        PoseTransform pose = new PoseTransform(
                1f + breathe * 0.014f,
                1f - breathe * 0.018f,
                facing * breathe * 0.012f);

        applyPlacementPose(pose, now, attackAge, hitAge, facing);
        applyAttackPose(pose, attackAge, facing);
        applyHitPose(pose, hitAge, facing);
        applyKnockoutPose(pose, knockout, facing);
        applyVictoryPose(pose, now, victor, height);

        return pose;
    }

    // 블록 배치 및 공격 애니메이션
    private void applyPlacementPose(
        PoseTransform pose, long now,
        long attackAge, long hitAge, int facing) {

        long placementAt = facing > 0
                ? monsterPlacementAt
                : playerPlacementAt;

        long placementAge = now - placementAt;

        if (effectsEnabled
                && placementAt >= 0
                && placementAge >= 0
                && placementAge < 220
                && (attackAge < 0 || attackAge >= 720)
                && (hitAge < 0 || hitAge >= 300)) {

            float tap = (float) Math.sin(
                    placementAge * Math.PI / 220f);

            pose.scaleX += 0.025f * tap;
            pose.scaleY -= 0.055f * tap;
        }
    }

    private void applyAttackPose(
            PoseTransform pose, long attackAge, int facing) {

        if (!effectsEnabled) {
            return;
        }

        if (attackAge >= 0 && attackAge < 100) {
            float windup = smooth(attackAge / 100f);

            pose.scaleX += 0.08f * windup;
            pose.scaleY -= 0.11f * windup;
            pose.lean -= facing * 0.075f * windup;

        } else if (attackAge >= 100 && attackAge < IMPACT_MS) {
            float strike = smooth(
                    (attackAge - 100) / (float) (IMPACT_MS - 100));

            pose.scaleX += 0.06f * (1f - strike);
            pose.scaleY += 0.07f
                    * (float) Math.sin(strike * Math.PI);
            pose.lean += facing * 0.11f * (1f - strike);

        } else if (attackAge >= IMPACT_MS && attackAge < 720) {
            float settle = attackAge < 425
                    ? 1f
                    : 1f - smooth((attackAge - 425) / 295f);

            pose.scaleX += 0.035f * settle;
            pose.scaleY -= 0.035f * settle;
            pose.lean += facing * 0.045f * settle;
        }
    }

    // 피격, 패배, 승리 애니메이션
    private void applyHitPose(
        PoseTransform pose, long hitAge, int facing) {

        if (effectsEnabled && hitAge >= 0 && hitAge < 300) {
            float stagger = 1f - smooth(hitAge / 300f);

            pose.scaleX += 0.11f * stagger;
            pose.scaleY -= 0.16f * stagger;
            pose.lean -= facing * 0.12f * stagger;
        }
    }

    private static void applyKnockoutPose(
            PoseTransform pose, float knockout, int facing) {

        if (knockout <= 0f) {
            return;
        }

        float collapse = smooth(knockout);

        pose.scaleX += 0.16f * collapse;
        pose.scaleY *= 1f - 0.55f * collapse;
        pose.lean = -facing * 0.18f * collapse;
    }

    private void applyVictoryPose(
            PoseTransform pose, long now,
            boolean victor, int height) {

        if (!victor || !effectsEnabled
                || finishedAt < 0
                || now - finishedAt >= 900) {
            return;
        }

        float progress = (now - finishedAt) / 900f;

        pose.hop = Math.round(
                (float) Math.pow(
                        Math.sin(progress * Math.PI * 2), 2)
                        * height * 0.11f
                        * (1f - progress));

        pose.scaleY += pose.hop / (float) height * 0.3f;
    }

    // 애니메이션 계산 결과 저장 클래스
    private static final class PoseTransform {
        float scaleX;
        float scaleY;
        float lean;
        int hop;

        PoseTransform(float scaleX, float scaleY, float lean) {
            this.scaleX = scaleX;
            this.scaleY = scaleY;
            this.lean = lean;
            this.hop = 0;
        }
    }

}
