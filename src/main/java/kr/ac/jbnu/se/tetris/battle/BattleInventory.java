package kr.ac.jbnu.se.tetris.battle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import kr.ac.jbnu.se.tetris.item.ItemIds;
import kr.ac.jbnu.se.tetris.item.ItemSpec;

/** Owns item slots, their charges, and the time warp tied to a slot. */
final class BattleInventory {
    private final List<String> items = new ArrayList<String>();
    private final List<Integer> charges = new ArrayList<Integer>();
    private long warpUntil;
    private int warpSlotIndex = -1;

    List<String> itemsSnapshot() {
        return Collections.unmodifiableList(new ArrayList<String>(items));
    }

    List<Integer> chargesSnapshot() {
        return Collections.unmodifiableList(new ArrayList<Integer>(charges));
    }

    boolean contains(String id) {
        return items.contains(id);
    }

    /** Returns the acquired slot, or -1 if the item is invalid or all slots are occupied. */
    int acquire(String id, int itemSlots) {
        if (!ItemRules.isKnown(id) || items.size() >= itemSlots) return -1;
        int slot = items.size();
        items.add(id);
        charges.add(ItemSpec.initialChargesOf(id));
        return slot;
    }

    /** Consumes the first matching ID, including when several slots hold the same item. */
    boolean consumeFirst(String id) {
        int index = items.indexOf(id);
        if (index < 0) return false;
        int left = charges.get(index) - 1;
        if (left > 0) charges.set(index, left);
        else removeAt(index);
        return true;
    }

    /** The caller supplies the same Random stream used for all battle item choices. */
    String nullifyRandom(Random random) {
        if (items.isEmpty()) return null;
        return removeAt(random.nextInt(items.size()));
    }

    void activateWarp(long elapsedMillis) {
        warpUntil = elapsedMillis + 5000;
        warpSlotIndex = items.indexOf(ItemIds.TIME_WARP);
    }

    boolean isWarpActive(long elapsedMillis) {
        return warpUntil > elapsedMillis;
    }

    long warpRemainingMillis(long elapsedMillis) {
        return Math.max(0, warpUntil - elapsedMillis);
    }

    /** An active effect survives nullifying its item; expiration only removes a still-linked slot. */
    void expireWarp(long elapsedMillis) {
        if (warpUntil > 0 && warpUntil <= elapsedMillis) {
            warpUntil = 0;
            if (warpSlotIndex >= 0) removeAt(warpSlotIndex);
        }
    }

    private String removeAt(int index) {
        String removed = items.remove(index);
        charges.remove(index);
        if (index == warpSlotIndex) warpSlotIndex = -1;
        else if (index < warpSlotIndex) warpSlotIndex--;
        return removed;
    }
}
