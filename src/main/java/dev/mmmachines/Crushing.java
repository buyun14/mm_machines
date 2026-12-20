package dev.mmmachines;

import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.Tags;

final class Crushing {
    private static final Map<Item, ItemStack> MATERIALS = Map.ofEntries(
            Map.entry(Items.COBBLESTONE, new ItemStack(Items.GRAVEL)),
            Map.entry(Items.GRAVEL, new ItemStack(Items.SAND)),
            Map.entry(Items.CLAY, new ItemStack(Items.CLAY_BALL, 4)),
            Map.entry(Items.BLAZE_ROD, new ItemStack(Items.BLAZE_POWDER, 4)),
            Map.entry(Items.GLOWSTONE, new ItemStack(Items.GLOWSTONE_DUST, 4)),
            Map.entry(Items.AMETHYST_BLOCK, new ItemStack(Items.AMETHYST_SHARD, 4)),
            Map.entry(Items.ANCIENT_DEBRIS, new ItemStack(Items.NETHERITE_SCRAP, 2)));

    static ItemStack result(ItemStack stack) {
        var fixed = MATERIALS.get(stack.getItem());
        if (fixed != null) return fixed.copy();
        if (stack.is(Tags.BlockItems.ORES_IRON.item())) return new ItemStack(Items.RAW_IRON, 2);
        if (stack.is(Tags.BlockItems.ORES_COPPER.item())) return new ItemStack(Items.RAW_COPPER, 5);
        if (stack.is(Tags.BlockItems.ORES_GOLD.item())) return new ItemStack(Items.RAW_GOLD, 2);
        if (stack.is(Tags.BlockItems.ORES_DIAMOND.item())) return new ItemStack(Items.DIAMOND, 2);
        if (stack.is(Tags.BlockItems.ORES_EMERALD.item())) return new ItemStack(Items.EMERALD, 2);
        if (stack.is(Tags.BlockItems.ORES_COAL.item())) return new ItemStack(Items.COAL, 2);
        if (stack.is(Tags.BlockItems.ORES_LAPIS.item())) return new ItemStack(Items.LAPIS_LAZULI, 8);
        if (stack.is(Tags.BlockItems.ORES_REDSTONE.item())) return new ItemStack(Items.REDSTONE, 6);
        if (stack.is(Tags.BlockItems.ORES_QUARTZ.item())) return new ItemStack(Items.QUARTZ, 2);
        return ItemStack.EMPTY;
    }
}
