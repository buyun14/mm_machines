package dev.mmmachines;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.fml.ModList;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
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

    @SubscribeEvent
    public static void run(ServerStartedEvent event) throws IOException {
        var level = event.getServer().overworld();
        var count = level.recipeAccess().getRecipes().stream()
                .filter(r -> r.id().identifier().getNamespace().startsWith("mm_")).count();
        check(count == 35, "recipe count " + count);
        var farm = place(level, "mm_farming:str_farm_plant_wheat");
        var side = POS.east().below();
        var port = level.getCapability(Capabilities.Item.BLOCK, side, Direction.EAST);
        var power = level.getCapability(Capabilities.Energy.BLOCK, side, Direction.EAST);
        try (var tx = Transaction.openRoot()) {
            check(port.insert(0, ItemResource.of(Items.COAL), 1, tx) == 1, "coal insert");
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
        var quarry = place(level, "mm_mining:str_mining_machine_vertical");
        var rock = POS.below(2);
        level.setBlockAndUpdate(rock, Blocks.STONE.defaultBlockState());
        quarry.setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
        quarry.setItem(1, new ItemStack(Items.COAL));
        for (int i = 0; i < 10; i++) quarry.runCycle(level);
        check(level.getBlockState(rock).isAir() && quarry.getItem(9).is(Items.COBBLESTONE), "quarry");
        level.removeBlock(POS, false);
        Files.writeString(Path.of("passed.txt"), "OK");
        event.getServer().halt(false);
    }
}
