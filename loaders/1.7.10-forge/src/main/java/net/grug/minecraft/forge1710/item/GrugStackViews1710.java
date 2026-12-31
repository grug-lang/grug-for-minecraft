package net.grug.minecraft.forge1710.item;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugItemViews;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.util.Map;
import java.util.WeakHashMap;

/** What a grug stack's {@code item_icon()} and {@code tooltip()} last answered (#2439). */
@GrugGenerated("asked only while a client draws a stack")
public final class GrugStackViews1710 {
    /** How long one answer is drawn from before the export is asked again: two ticks. */
    private static final long KEPT_NANOS = 100_000_000L;

    public static final class Answer {
        private long at;
        private Item item;
        private int damage;
        public GrugItemViews.Icon icon;
        public GrugItemViews.Tooltip tooltip;
    }

    /** An {@code ItemStack} has no {@code equals}, so each stack keeps its own answer. */
    private static final Map<ItemStack, Answer> ANSWERS = new WeakHashMap<ItemStack, Answer>();

    private GrugStackViews1710() {}

    /** The stack's answer, or null for a stack no grug item script draws. */
    public static Answer answer(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof GrugItem1710)) {
            return null;
        }
        Answer answer = ANSWERS.get(stack);
        long now = System.nanoTime();
        if (answer == null
                || now - answer.at > KEPT_NANOS
                || answer.item != stack.getItem()
                || answer.damage != stack.getMetadata()) {
            answer = new Answer();
            answer.at = now;
            answer.item = stack.getItem();
            answer.damage = stack.getMetadata();
            answer.icon = GrugItemViews.icon(stack);
            answer.tooltip = GrugItemViews.tooltip(stack);
            ANSWERS.put(stack, answer);
        }
        return answer;
    }
}
