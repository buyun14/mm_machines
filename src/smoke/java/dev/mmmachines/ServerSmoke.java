package dev.mmmachines;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.fml.ModList;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

@EventBusSubscriber(modid = Machines.ID)
public final class ServerSmoke {
    private static final BlockPos POS = new BlockPos(8, 100, 8);

    private static void check(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
    }

    private static MachineEntity place(ServerLevel level, String id) {
        level.removeBlock(POS, false);
        var block = (MachineBlock) BuiltInRegistries.BLOCK.getValue(Identifier.parse(id));
        var state = block.defaultBlockState();
        level.setBlockAndUpdate(POS, state);
        block.setPlacedBy(level, POS, state, null, new ItemStack(block));
        var entity = (MachineEntity) level.getBlockEntity(POS);
        for (var cell : block.volume(POS)) {
            if (!cell.equals(POS)) check(PartBlock.machine(level, cell, level.getBlockState(cell)) == entity, id);
        }
        return entity;
    }

    private static void verifyPlacement(ServerLevel level) {
        var player = FakePlayerFactory.getMinecraft(level);
        var stack = new ItemStack(Production.item("mm_farming:str_farm_tree_oak"));
        var item = (MachineItem) stack.getItem();
        var floor = POS.below(2);
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        var context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(Vec3.atCenterOf(floor), Direction.UP, floor, false));
        level.setBlockAndUpdate(POS.east(), Blocks.GLASS.defaultBlockState());
        check(item.updatePlacementContext(context) == null, "overlap");
        level.removeBlock(POS.east(), false);
        check(item.place(context).consumesAction(), "place tree farm");
        check(level.getBlockEntity(POS) instanceof MachineEntity, "center");
        level.removeBlock(floor, false);
        level.removeBlock(POS, false);
        check(level.getBlockState(POS.east().above()).isAir(), "shell cleanup");
    }

    private static void verifyCatalog(ServerLevel level) {
        int checked = 0;
        for (var line : Machines.lines("production.txt")) {
            var parts = line.split(" +");
            var prefix = parts[2].split(":")[0];
            var sample = Production.item(parts[1]);
            if (sample == null || parts[4].startsWith("thermal:") && !ModList.get().isLoaded("thermal")) continue;
            String crafter = switch (prefix) {
                case "mm_farming" -> "block_crafter_farm";
                case "mm_grinding" -> "block_crafter_grinder";
                default -> "block_crafter_miner";
            };
            var block = BuiltInRegistries.BLOCK.getValue(Identifier.parse(prefix + ":" + crafter));
            var assembler = new MachineEntity(POS, block.defaultBlockState());
            assembler.setLevel(level);
            assembler.setItem(0, new ItemStack(sample));
            assembler.setItem(1, new ItemStack(Production.item(parts[2])));
            var plan = Production.plan(level, assembler);
            check(plan != null && plan.output().getFirst().is(Production.item(prefix + ":" + parts[0])), parts[0]);
            var machine = place(level, prefix + ":" + parts[0]);
            machine.setItem(0, new ItemStack(Production.item(prefix + ":item_upgrade_speed_creative")));
            machine.runCycle(level);
            check(machine.signal() > 0, "production " + parts[0]);
            machine.clearContent();
            checked++;
        }
        check(checked >= 70, "catalog coverage " + checked);
        level.removeBlock(POS, false);
    }

    private static void verifyEgg(ServerLevel level) {
        var player = FakePlayerFactory.getMinecraft(level);
        var catcher = new ItemStack(Production.item("mm_grinding:item_mob_catcher"));
        var zombie = new Zombie(level);
        player.setItemInHand(InteractionHand.MAIN_HAND, catcher);
        catcher.interactLivingEntity(player, zombie, InteractionHand.MAIN_HAND);
        check(zombie.isAlive() && player.getMainHandItem().is(Production.item("mm_grinding:item_mob_catcher_zombie")), "catcher");
        var eggs = place(level, "mm_grinding:str_egg_crafter");
        eggs.setItem(0, player.getMainHandItem().copy());
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        eggs.setItem(1, new ItemStack(Production.item("mm_grinding:item_essence_big")));
        eggs.setItem(2, new ItemStack(Items.COAL));
        for (int i = 0; i < 10; i++) eggs.runCycle(level);
        check(eggs.getItem(9).is(Items.ZOMBIE_SPAWN_EGG), "spawn egg");
    }

    private static final BlockPos PROTECTED = POS.below(2).north().west();

    @SubscribeEvent
    public static void protect(BreakBlockEvent event) {
        if (event.getPos().equals(PROTECTED)) event.setCanceled(true);
    }

    private static void verifyQuarries(ServerLevel level) {
        for (var mode : Quarry.values()) {
            String id = "mm_mining:str_mining_machine_" + mode.name().toLowerCase(java.util.Locale.ROOT);
            var machine = place(level, id);
            var target = switch (mode) {
                case TUNNEL -> POS.north(2);
                case HORIZONTAL -> POS.north(2).west(4);
                case VERTICAL -> POS.below(2);
                case DIGITAL -> POS.below(2).north(7).west(6);
            };
            var first = target.west();
            boolean digital = mode == Quarry.DIGITAL;
            if (digital) level.setBlockAndUpdate(first, Blocks.STONE.defaultBlockState());
            if (mode == Quarry.VERTICAL) level.setBlockAndUpdate(PROTECTED, Blocks.IRON_ORE.defaultBlockState());
            level.setBlockAndUpdate(target, (digital ? Blocks.IRON_ORE : Blocks.STONE).defaultBlockState());
            machine.setItem(1, new ItemStack(Items.COAL));
            for (int i = 0; i < 10; i++) machine.runCycle(level);
            check(!level.getBlockState(target).isAir(), "quarry interlock");
            machine.setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
            for (int i = 0; i < 20; i++) machine.runCycle(level);
            check(level.getBlockState(target).isAir(), id);
            check(machine.getItem(9).is(digital ? Items.RAW_IRON : Items.COBBLESTONE), "output " + id);
            if (digital) {
                check(level.getBlockState(first).is(Blocks.STONE), "ore filter");
                level.removeBlock(first, false);
            }
            if (mode == Quarry.VERTICAL) {
                check(level.getBlockState(PROTECTED).is(Blocks.IRON_ORE), "canceled break");
                level.removeBlock(PROTECTED, false);
            }
        }
    }

    @SubscribeEvent
    public static void run(ServerStartedEvent event) throws IOException {
        var level = event.getServer().overworld();
        var count = level.recipeAccess().getRecipes().stream()
                .filter(r -> r.id().identifier().getNamespace().startsWith("mm_")).count();
        check(count == 35, "recipe count " + count);
        verifyPlacement(level);
        verifyCatalog(level);
        verifyEgg(level);
        var farm = place(level, "mm_farming:str_farm_plant_wheat");
        var side = POS.east().below();
        var port = level.getCapability(Capabilities.Item.BLOCK, side, Direction.EAST);
        var power = level.getCapability(Capabilities.Energy.BLOCK, side, Direction.EAST);
        try (var tx = Transaction.openRoot()) {
            check(port.insert(0, ItemResource.of(Items.COAL), 1, tx) == 1, "coal insert");
            check(port.insert(1, ItemResource.of(Items.STONE), 1, tx) == 0, "irrelevant input");
            check(port.insert(9, ItemResource.of(Items.COAL), 1, tx) == 0, "output locked");
        }
        check(farm.isEmpty(), "rolled back");
        try (var tx = Transaction.openRoot()) {
            check(power.insert(2000, tx) == 2000, "energy");
            tx.commit();
        }
        level.setBlockAndUpdate(POS.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        farm.runCycle(level);
        check(power.getAmountAsLong() == 2000, "redstone");
        level.removeBlock(POS.above(), false);
        for (int i = 0; i < 20; i++) farm.runCycle(level);
        check(farm.getItem(9).is(Items.WHEAT) && farm.getItem(10).is(Items.WHEAT_SEEDS), "wheat");
        var tag = farm.saveWithFullMetadata(level.registryAccess());
        var saved = (MachineEntity) BlockEntity.loadStatic(POS, farm.getBlockState(), tag, level.registryAccess());
        check(saved.getItem(9).getCount() == 3 && saved.power.getAmountAsLong() == 0, "save/load");
        for (int i = 10; i < 27; i++) farm.setItem(i, new ItemStack(Items.STONE, 64));
        farm.setItem(0, new ItemStack(Items.COAL));
        for (int i = 0; i < 25; i++) farm.runCycle(level);
        check(farm.getItem(0).is(Items.COAL) && farm.getItem(9).getCount() == 3, "secondary output full");
        level.setBlockAndUpdate(side.below(), Blocks.HOPPER.defaultBlockState());
        var hopper = (HopperBlockEntity) level.getBlockEntity(side.below());
        check(HopperBlockEntity.suckInItems(level, hopper) && hopper.getItem(0).is(Items.WHEAT), "hopper");
        level.removeBlock(side.below(), false);
        level.destroyBlock(side, true);
        for (var cell : farm.block().volume(POS)) check(level.getBlockState(cell).isAir(), "orphan at " + cell);

        var crafter = place(level, "mm_mining:block_crafter_miner");
        crafter.setItem(0, new ItemStack(Items.RAW_IRON_BLOCK));
        crafter.setItem(1, new ItemStack(Production.item("mm_mining:item_lantern_world")));
        crafter.setItem(2, new ItemStack(Items.CHARCOAL));
        for (int i = 0; i < 10; i++) crafter.runCycle(level);
        check(crafter.getItem(9).is(Production.item("mm_mining:str_miner_iron")), "iron miner recipe");
        if (ModList.get().isLoaded("mekanism")) {
            crafter.setItem(0, new ItemStack(Production.item("mekanism:block_raw_osmium")));
            crafter.setItem(1, new ItemStack(Production.item("mm_mining:item_lantern_nether")));
            for (int i = 0; i < 10; i++) crafter.runCycle(level);
            check(crafter.getItem(10).is(Production.item("mm_mining:str_minermek_osmium")), "Mekanism crafter");
            var miner = place(level, "mm_mining:str_minermek_osmium");
            miner.setItem(0, new ItemStack(Production.item("mm_mining:item_upgrade_speed_creative")));
            miner.runCycle(level);
            check(miner.getItem(9).is(Production.item("mekanism:osmium_ore")), "Mekanism output");
        }
        var grinder = place(level, "mm_grinding:str_grinder_mob_zombie");
        grinder.setItem(0, new ItemStack(Production.item("mm_grinding:item_upgrade_speed_creative")));
        grinder.runCycle(level);
        check(grinder.getItem(9).is(Items.ROTTEN_FLESH), "zombie");
        var crusher = place(level, "mm_mining:str_crusher");
        crusher.setItem(0, new ItemStack(Items.IRON_ORE));
        crusher.setItem(1, new ItemStack(Items.COAL));
        for (int i = 0; i < 10; i++) crusher.runCycle(level);
        check(crusher.getItem(9).getCount() == 2 && crusher.getItem(9).is(Items.RAW_IRON), "crushing");
        var smelter = place(level, "mm_mining:str_ore_smelter");
        smelter.setItem(0, new ItemStack(Items.RAW_IRON));
        smelter.setItem(1, new ItemStack(Items.COAL));
        for (int i = 0; i < 10; i++) smelter.runCycle(level);
        check(smelter.getItem(9).is(Items.IRON_INGOT), "smelting");
        verifyQuarries(level);
        level.removeBlock(POS, false);
        Files.writeString(Path.of("passed.txt"), "OK");
        event.getServer().halt(false);
    }
}
