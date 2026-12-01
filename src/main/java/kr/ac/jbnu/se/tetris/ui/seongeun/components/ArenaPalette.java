package kr.ac.jbnu.se.tetris.ui.seongeun.components;

import java.awt.Color;

/** Shared battle palette and identifiers for arena painters. */
final class ArenaPalette {
    static final Color GOLD = UniversityPixelTheme.GOLD;
    static final Color MINT = UniversityPixelTheme.MINT;
    static final Color CYAN = new Color(0x6FE9F3);
    static final Color CORAL = UniversityPixelTheme.CORAL;
    static final Color PINK = new Color(0xFF92E2);
    static final Color WHITE = new Color(0xFFF7E8);
    static final Color[] SHARDS = {
        CYAN, MINT, WHITE, new Color(114, 157, 255), CYAN, MINT
    };
    // 스토리 챕터 식별자
    static final String CHAPTER_UNIVERSITY = "university";
    static final String CHAPTER_GRADUATION = "graduation";
    static final String CHAPTER_EMPLOYMENT = "employment";

    // 전투 아이템 식별자
    static final String ITEM_DAMAGE_BOOST = "damage_boost";
    static final String ITEM_GARBAGE_BOMB = "garbage_bomb";
    static final String ITEM_FEVER_CHARGE = "fever_charge";
    static final String ITEM_TIME_WARP = "time_warp";
    static final String ITEM_NULLIFY = "nullify";
    
    static final int IMPACT_MS = 360;
    private ArenaPalette() { }
}
