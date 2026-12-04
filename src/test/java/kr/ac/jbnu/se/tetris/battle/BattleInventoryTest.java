package kr.ac.jbnu.se.tetris.battle;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

import kr.ac.jbnu.se.tetris.item.ItemIds;

/** Slot and time-warp lifecycle regressions for the battle inventory owner. */
public final class BattleInventoryTest {
    private BattleInventoryTest() { }

    public static void main(String[] args) {
        deletingEarlierSlotMovesActiveWarp();
        deletingActiveWarpSlotLeavesEffectUntilExpiry();
        duplicateItemsConsumeFirstSlotCharges();
        nullifyUsesExactlyOneRandomIndexWhenOccupied();
    }

    private static void deletingEarlierSlotMovesActiveWarp() {
        BattleInventory inventory = new BattleInventory();
        check(inventory.acquire(ItemIds.SHIELD, 3) == 0, "first slot");
        check(inventory.acquire(ItemIds.TIME_WARP, 3) == 1, "warp slot");
        check(inventory.acquire(ItemIds.HEAL, 3) == 2, "last slot");
        inventory.activateWarp(100);
        check(inventory.consumeFirst(ItemIds.SHIELD), "remove earlier slot");
        check(inventory.isWarpActive(5099), "warp lasts until 5100");
        check(inventory.warpRemainingMillis(5099) == 1, "remaining duration");
        inventory.expireWarp(5099);
        checkItems(inventory, ItemIds.TIME_WARP, ItemIds.HEAL);
        inventory.expireWarp(5100);
        checkItems(inventory, ItemIds.HEAL);
        check(!inventory.isWarpActive(5100) && inventory.warpRemainingMillis(5100) == 0,
                "warp expires at its exact deadline");
    }

    private static void deletingActiveWarpSlotLeavesEffectUntilExpiry() {
        BattleInventory inventory = new BattleInventory();
        inventory.acquire(ItemIds.TIME_WARP, 2);
        inventory.acquire(ItemIds.SHIELD, 2);
        inventory.activateWarp(200);
        FixedIndexRandom random = new FixedIndexRandom(0);
        check(ItemIds.TIME_WARP.equals(inventory.nullifyRandom(random)), "nullify removes active slot");
        checkItems(inventory, ItemIds.SHIELD);
        check(inventory.isWarpActive(5199), "removing item does not cancel active effect");
        inventory.expireWarp(5200);
        checkItems(inventory, ItemIds.SHIELD);
        check(!inventory.isWarpActive(5200), "effect expires without removing a different slot");
    }

    private static void duplicateItemsConsumeFirstSlotCharges() {
        BattleInventory inventory = new BattleInventory();
        inventory.acquire(ItemIds.HEAL, 2);
        inventory.acquire(ItemIds.HEAL, 2);
        checkCharges(inventory, 2, 2);
        check(inventory.consumeFirst(ItemIds.HEAL), "first charge consumed");
        checkCharges(inventory, 1, 2);
        check(inventory.consumeFirst(ItemIds.HEAL), "first slot depleted");
        checkItems(inventory, ItemIds.HEAL);
        checkCharges(inventory, 2);
        check(inventory.consumeFirst(ItemIds.HEAL), "second slot charge consumed");
        checkCharges(inventory, 1);
        check(inventory.consumeFirst(ItemIds.HEAL), "second slot depleted");
        checkItems(inventory);
        check(!inventory.consumeFirst(ItemIds.HEAL), "empty inventory cannot consume");
    }

    private static void nullifyUsesExactlyOneRandomIndexWhenOccupied() {
        BattleInventory inventory = new BattleInventory();
        FixedIndexRandom random = new FixedIndexRandom(1);
        check(inventory.nullifyRandom(random) == null && random.calls == 0,
                "empty nullify must not draw random");
        inventory.acquire(ItemIds.SHIELD, 2);
        inventory.acquire(ItemIds.HEAL, 2);
        check(ItemIds.HEAL.equals(inventory.nullifyRandom(random)), "selected index removed");
        check(random.calls == 1 && random.lastBound == 2, "one nextInt with current slot count");
        checkItems(inventory, ItemIds.SHIELD);
    }

    private static void checkItems(BattleInventory inventory, String... expected) {
        List<String> items = inventory.itemsSnapshot();
        check(items.equals(Arrays.asList(expected)), "items: " + items);
        try {
            items.add(ItemIds.NULLIFY);
            throw new AssertionError("snapshot is mutable");
        } catch (UnsupportedOperationException expectedException) {
            // State is only changed through BattleInventory methods.
        }
    }

    private static void checkCharges(BattleInventory inventory, Integer... expected) {
        check(inventory.chargesSnapshot().equals(Arrays.asList(expected)),
                "charges: " + inventory.chargesSnapshot());
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static final class FixedIndexRandom extends Random {
        private final int index;
        private int calls;
        private int lastBound;

        private FixedIndexRandom(int index) { this.index = index; }

        @Override public int nextInt(int bound) {
            calls++;
            lastBound = bound;
            if (index >= bound) throw new AssertionError("index outside current inventory");
            return index;
        }
    }
}
