package dev.mmmachines;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.neoforged.neoforge.common.Tags;

record Production(String name, Item sample, Item catalyst, int ticks, List<ItemStack> products) {
    private static final Map<String, Production> MACHINES = new HashMap<>();
    private static final Map<Item, Production> SAMPLES = new HashMap<>();
    private static final Map<Item, String> CATALYSTS = new HashMap<>();

    // Resolve after registry freeze so absent integrations cannot turn into air recipes.
    static {
        for (var line : Machines.lines("production.txt")) {
            var row = line.split(" +");
            var sample = item(row[1]);
            var catalyst = item(row[2]);
            var drops = Arrays.stream(row, 4, row.length).map(Production::stack).toList();
            if (sample == null || catalyst == null || drops.stream().anyMatch(ItemStack::isEmpty)) continue;
            var recipe = new Production(row[0], sample, catalyst, Integer.parseInt(row[3]) * 20, drops);
            MACHINES.put(row[0], recipe);
            SAMPLES.put(sample, recipe);
            CATALYSTS.put(catalyst, Identifier.parse(row[2]).getNamespace());
        }
    }

    static Item item(String key) {
        return BuiltInRegistries.ITEM.getOptional(Identifier.parse(key)).orElse(null);
    }

    private static ItemStack stack(String token) {
        var parts = token.split("\\*");
        var item = item(parts[0]);
        return item == null ? ItemStack.EMPTY : new ItemStack(item, parts.length == 1 ? 1 : Integer.parseInt(parts[1]));
    }

    static void describe(String name, Consumer<Component> text) {
        var recipe = MACHINES.get(name);
        if (recipe != null) {
            text.accept(Component.translatable("mm.build", new ItemStack(recipe.sample).getHoverName(),
                    new ItemStack(recipe.catalyst).getHoverName()));
            text.accept(Component.translatable("mm.produce", recipe.ticks / 20));
            for (var product : recipe.products) {
                text.accept(Component.literal("  " + product.getCount() + " × ").append(product.getHoverName()));
            }
        } else {
            String key = name.startsWith("block_crafter") ? "craft" : name.startsWith("str_mining_machine") ? "dig" :
                    switch (name) {
                        case "str_egg_crafter" -> "egg";
                        case "str_crusher" -> "crush";
                        case "str_ore_smelter" -> "smelt";
                        default -> "missing";
                    };
            text.accept(Component.translatable("mm." + key));
        }
    }

    static boolean accepts(MachineEntity machine, ItemStack input) {
        String name = machine.block().name;
        Item material = input.getItem();
        if (name.startsWith("block_crafter")) {
            var sample = SAMPLES.get(material);
            if (sample != null && item(machine.family() + ":" + sample.name) != null) return true;
            return machine.family().equals(CATALYSTS.get(material));
        }
        if (Quarry.forMachine(name) != null) return material == Items.DIAMOND_PICKAXE;
        return switch (name) {
            case "str_crusher" -> !Crushing.result(input).isEmpty();
            case "str_ore_smelter" -> smeltable(input);
            case "str_egg_crafter" -> material == item("mm_grinding:item_essence_big") || eggFor(input) != null;
            default -> false;
        };
    }

    private static boolean smeltable(ItemStack input) {
        return input.is(Tags.BlockItems.ORES.item()) || input.is(Tags.Items.RAW_MATERIALS);
    }

    private static Item eggFor(ItemStack sample) {
        String id = BuiltInRegistries.ITEM.getKey(sample.getItem()).toString();
        return id.startsWith("mm_grinding:item_mob_catcher_") ? item(Catcher.egg(id)) : null;
    }

    static int duration(String name) {
        var recipe = MACHINES.get(name);
        return recipe == null ? 100 : recipe.ticks;
    }

    record Job(List<ItemStack> output, int... inputs) {}

    static Job plan(ServerLevel level, MachineEntity machine) {
        String name = machine.block().name;
        var generator = MACHINES.get(name);
        if (generator != null) return new Job(generator.products);
        for (int slot = 0; slot < MachineEntity.INPUTS; slot++) {
            var input = machine.getItem(slot);
            if (input.isEmpty()) continue;
            if (name.startsWith("block_crafter")) {
                var recipe = SAMPLES.get(input.getItem());
                if (recipe == null) continue;
                var target = item(machine.family() + ":" + recipe.name);
                int catalyst = machine.find(recipe.catalyst);
                if (target != null && catalyst >= 0) return new Job(List.of(new ItemStack(target)), slot, catalyst);
            } else if (name.equals("str_egg_crafter")) {
                int essence = machine.find(item("mm_grinding:item_essence_big"));
                if (essence < 0) continue;
                var egg = eggFor(input);
                if (egg != null) return new Job(List.of(new ItemStack(egg)), slot, essence);
            } else if (name.equals("str_crusher")) {
                var crushed = Crushing.result(input);
                if (!crushed.isEmpty()) return new Job(List.of(crushed), slot);
            } else if (name.equals("str_ore_smelter") && smeltable(input)) {
                var single = new SingleRecipeInput(input.copyWithCount(1));
                var recipe = level.recipeAccess().getRecipeFor(RecipeType.SMELTING, single, level);
                if (recipe.isPresent()) {
                    var result = recipe.get().value().assemble(single);
                    if (!result.isEmpty()) return new Job(List.of(result), slot);
                }
            }
        }
        return null;
    }
}
