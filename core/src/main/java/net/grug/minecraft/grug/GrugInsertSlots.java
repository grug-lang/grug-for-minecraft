package net.grug.minecraft.grug;

/**
 * The slots BuildCraft's {@code StackUtil.checkAvailableSlot} offers an item arriving from one
 * side.
 *
 * <p>The reference tests {@code ISidedInventory} before it reads the inventory's size. Two vanilla
 * tiles implement that interface in the runtime it ships on, and this reproduces both: a furnace
 * offers its fuel slot 1 from below, its input slot 0 from above and its result slot 2 from every
 * horizontal side; a brewing stand offers its ingredient slot 3 from above and its bottle slots 0
 * to 2 from every other side. Those are the only two vanilla tiles the reference reads that way,
 * and a Java mod's tile would name a different interface on each loader, so the port reads neither
 * and gives every other inventory the size arms. A grug tile that maps its own slots by side
 * answers through its {@code add_item} export or declares a range with {@link GrugSlotAccess}
 * instead.
 *
 * <p>Every other inventory keeps the reference's size arms: a two-slot inventory takes slot 1 from
 * a horizontal side and slot 0 from above or below, a three-slot inventory that is not the furnace
 * takes slot 0 from above and slot 1 from below and nothing from a horizontal side, and any other
 * inventory takes every slot.
 *
 * <p>The running game's own tile may map itself differently: 1.20.6's {@code WorldlyContainer}
 * gives a furnace its fuel slot from a horizontal side and its result slot from below, and gives a
 * brewing stand a fifth slot the reference never had. The port follows the reference on every
 * loader, so a caller sees one answer whichever loader it runs on.
 *
 * <p>The sides are BuildCraft's {@code Orientations}: 0 is down, 1 up, 2 north, 3 south, 4 west and
 * 5 east, the numbering {@code add_item} and {@code offer_liquid} carry: they pass the number to
 * the block entity unchanged, while {@code insert_item_into_inventory} is the host's own routing
 * and reports a side that is not one of those six whole numbers rather than truncating it, taking
 * nothing. Only 0 and 1 are vertical here.
 */
public final class GrugInsertSlots {

    /** A vanilla tile the reference maps by side through its {@code ISidedInventory} arm. */
    public enum VanillaTile {
        FURNACE,
        BREWING_STAND
    }

    private final int first;
    private final int count;

    private GrugInsertSlots(int first, int count) {
        this.first = first;
        this.count = count;
    }

    /** The slots the reference's size arms offer an inventory of {@code size} slots. */
    public static GrugInsertSlots forSide(int size, int fromSide) {
        if (size == 2) {
            return fromSide == 0 || fromSide == 1
                    ? new GrugInsertSlots(0, 1)
                    : new GrugInsertSlots(1, 1);
        }
        if (size == 3) {
            if (fromSide == 1) return new GrugInsertSlots(0, 1);
            if (fromSide == 0) return new GrugInsertSlots(1, 1);
            return new GrugInsertSlots(0, 0);
        }
        return new GrugInsertSlots(0, size);
    }

    /**
     * The slots the reference offers the vanilla tile {@code tile} from {@code fromSide}, which
     * {@code ISidedInventory} answers before any size arm.
     */
    public static GrugInsertSlots forTile(VanillaTile tile, int fromSide) {
        if (tile == VanillaTile.FURNACE) {
            if (fromSide == 0) return new GrugInsertSlots(1, 1);
            if (fromSide == 1) return new GrugInsertSlots(0, 1);
            return new GrugInsertSlots(2, 1);
        }
        if (fromSide == 1) return new GrugInsertSlots(3, 1);
        return new GrugInsertSlots(0, 3);
    }

    /** The first slot offered. Only meaningfully read when {@link #count()} is above 0. */
    public int first() {
        return first;
    }

    /** How many slots are offered, which is 0 when the side is refused. */
    public int count() {
        return count;
    }
}
