package net.minecraft.crafting;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

public class CraftingManager {
    private static final CraftingManager INSTANCE = new CraftingManager();
    private List recipes = new ArrayList();

    public static final CraftingManager getInstance() {
        return INSTANCE;
    }

    private CraftingManager() {
        new ToolRecipes().register(this);
        new WeaponRecipes().register(this);
        new MineralRecipes().register(this);
        new FoodRecipes().register(this);
        new BlockRecipes().register(this);
        new ArmorRecipes().register(this);
        this.registerShaped(new ItemStack(Item.PAPER, 3), "###", '#', Item.REEDS);
        this.registerShaped(new ItemStack(Item.BOOK, 1), "#", "#", "#", '#', Item.PAPER);
        this.registerShaped(new ItemStack(Block.FENCE, 2), "###", "###", '#', Item.STICK);
        this.registerShaped(
                new ItemStack(Block.JUKEBOX, 1),
                "###",
                "#X#",
                "###",
                '#',
                Block.PLANKS,
                'X',
                Item.DIAMOND);
        this.registerShaped(
                new ItemStack(Block.BOOKSHELF, 1),
                "###",
                "XXX",
                "###",
                '#',
                Block.PLANKS,
                'X',
                Item.BOOK);
        this.registerShaped(new ItemStack(Block.SNOW, 1), "##", "##", '#', Item.SNOWBALL);
        this.registerShaped(new ItemStack(Block.CLAY, 1), "##", "##", '#', Item.CLAY);
        this.registerShaped(new ItemStack(Block.BRICKS, 1), "##", "##", '#', Item.BRICK);
        this.registerShaped(new ItemStack(Block.WOOL, 1), "###", "###", "###", '#', Item.STRING);
        this.registerShaped(
                new ItemStack(Block.TNT, 1),
                "X#X",
                "#X#",
                "X#X",
                'X',
                Item.GUNPOWDER,
                '#',
                Block.SAND);
        this.registerShaped(new ItemStack(Block.STONE_SLAB, 3), "###", '#', Block.COBBLESTONE);
        this.registerShaped(new ItemStack(Block.LADDER, 1), "# #", "###", "# #", '#', Item.STICK);
        this.registerShaped(
                new ItemStack(Item.WOODEN_DOOR, 1), "##", "##", "##", '#', Block.PLANKS);
        this.registerShaped(
                new ItemStack(Item.IRON_DOOR, 1), "##", "##", "##", '#', Item.IRON_INGOT);
        this.registerShaped(
                new ItemStack(Item.SIGN, 1),
                "###",
                "###",
                " X ",
                '#',
                Block.PLANKS,
                'X',
                Item.STICK);
        this.registerShaped(new ItemStack(Block.PLANKS, 4), "#", '#', Block.LOG);
        this.registerShaped(new ItemStack(Item.STICK, 4), "#", "#", '#', Block.PLANKS);
        this.registerShaped(
                new ItemStack(Block.TORCH, 4), "X", "#", 'X', Item.COAL, '#', Item.STICK);
        this.registerShaped(new ItemStack(Item.BOWL, 4), "# #", " # ", '#', Block.PLANKS);
        this.registerShaped(
                new ItemStack(Block.RAIL, 16),
                "X X",
                "X#X",
                "X X",
                'X',
                Item.IRON_INGOT,
                '#',
                Item.STICK);
        this.registerShaped(new ItemStack(Item.MINECART, 1), "# #", "###", '#', Item.IRON_INGOT);
        this.registerShaped(
                new ItemStack(Item.CHEST_MINECART, 1),
                "A",
                "B",
                'A',
                Block.CHEST,
                'B',
                Item.MINECART);
        this.registerShaped(
                new ItemStack(Item.FURNACE_MINECART, 1),
                "A",
                "B",
                'A',
                Block.FURNACE,
                'B',
                Item.MINECART);
        this.registerShaped(new ItemStack(Item.BOAT, 1), "# #", "###", '#', Block.PLANKS);
        this.registerShaped(new ItemStack(Item.BUCKET, 1), "# #", " # ", '#', Item.IRON_INGOT);
        this.registerShaped(
                new ItemStack(Item.FLINT_AND_STEEL, 1),
                "A ",
                " B",
                'A',
                Item.IRON_INGOT,
                'B',
                Item.FLINT);
        this.registerShaped(new ItemStack(Item.BREAD, 1), "###", '#', Item.WHEAT);
        this.registerShaped(
                new ItemStack(Block.OAK_STAIRS, 4), "#  ", "## ", "###", '#', Block.PLANKS);
        this.registerShaped(
                new ItemStack(Item.FISHING_ROD, 1),
                "  #",
                " #X",
                "# X",
                '#',
                Item.STICK,
                'X',
                Item.STRING);
        this.registerShaped(
                new ItemStack(Block.STONE_STAIRS, 4), "#  ", "## ", "###", '#', Block.COBBLESTONE);
        this.registerShaped(
                new ItemStack(Item.PAINTING, 1),
                "###",
                "#X#",
                "###",
                '#',
                Item.STICK,
                'X',
                Block.WOOL);
        this.registerShaped(
                new ItemStack(Item.GOLDEN_APPLE, 1),
                "###",
                "#X#",
                "###",
                '#',
                Block.GOLD_BLOCK,
                'X',
                Item.APPLE);
        this.registerShaped(
                new ItemStack(Block.LEVER, 1), "X", "#", '#', Block.COBBLESTONE, 'X', Item.STICK);
        this.registerShaped(
                new ItemStack(Block.REDSTONE_TORCH, 1),
                "X",
                "#",
                '#',
                Item.STICK,
                'X',
                Item.REDSTONE);
        this.registerShaped(
                new ItemStack(Item.COMPASS, 1),
                " # ",
                "#X#",
                " # ",
                '#',
                Item.IRON_INGOT,
                'X',
                Item.REDSTONE);
        this.registerShaped(new ItemStack(Block.STONE_BUTTON, 1), "#", "#", '#', Block.STONE);
        this.registerShaped(new ItemStack(Block.STONE_PRESSURE_PLATE, 1), "###", '#', Block.STONE);
        this.registerShaped(
                new ItemStack(Block.WOODEN_PRESSURE_PLATE, 1), "###", '#', Block.PLANKS);
        Collections.sort(this.recipes, new CraftingManager$57536588(this));
        System.out.println(this.recipes.size() + " recipes");
    }

    void registerShaped(ItemStack result, Object... args) {
        String var3 = "";
        int var4 = 0;
        int var5 = 0;
        int var6 = 0;
        if (args[var4] instanceof String[]) {
            String[] var11 = (String[]) args[var4++];

            for (int var8 = 0; var8 < var11.length; var8++) {
                String var9 = var11[var8];
                var6++;
                var5 = var9.length();
                var3 = var3 + var9;
            }
        } else {
            while (args[var4] instanceof String) {
                String var7 = (String) args[var4++];
                var6++;
                var5 = var7.length();
                var3 = var3 + var7;
            }
        }

        HashMap var12;
        for (var12 = new HashMap(); var4 < args.length; var4 += 2) {
            Character var13 = (Character) args[var4];
            int var15 = 0;
            if (args[var4 + 1] instanceof Item) {
                var15 = ((Item) args[var4 + 1]).id;
            } else if (args[var4 + 1] instanceof Block) {
                var15 = ((Block) args[var4 + 1]).id;
            }

            var12.put(var13, var15);
        }

        int[] var14 = new int[var5 * var6];

        for (int var16 = 0; var16 < var5 * var6; var16++) {
            char var10 = var3.charAt(var16);
            if (var12.containsKey(var10)) {
                var14[var16] = (Integer) var12.get(var10);
            } else {
                var14[var16] = -1;
            }
        }

        this.recipes.add(new Recipe(var5, var6, var14, result));
    }

    public ItemStack getResult(int[] inventory) {
        for (int var2 = 0; var2 < this.recipes.size(); var2++) {
            Recipe var3 = (Recipe) this.recipes.get(var2);
            if (var3.matches(inventory)) {
                return var3.getResult(inventory);
            }
        }

        return null;
    }
}
