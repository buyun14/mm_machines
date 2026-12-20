package dev.mmmachines;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

final class Quarry {
    record Target(BlockPos pos, BlockState state, List<ItemStack> drops) {
        boolean breakBlock(ServerLevel level, MachineEntity machine) {
            var player = FakePlayerFactory.getMinecraft(level);
            machine.cursor++;
            if (!level.mayInteract(player, pos) ||
                    CommonHooks.fireBlockBreak(level, GameType.SURVIVAL, player, pos, state).isCanceled()) return false;
            return level.getBlockState(pos) == state && level.destroyBlock(pos, false, player);
        }
    }

    static boolean finished(ServerLevel level, MachineEntity machine) {
        int depth = machine.getBlockPos().getY() - level.getMinY() - 1;
        return machine.cursor >= switch (machine.block().name) {
            case "str_mining_machine_digital" -> 225 * depth;
            case "str_mining_machine_vertical" -> 9 * depth;
            case "str_mining_machine_horizontal" -> 27 * 64;
            default -> 9 * 64;
        };
    }

    static Target scan(ServerLevel level, MachineEntity machine) {
        var origin = machine.getBlockPos();
        var facing = machine.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        var name = machine.block().name;
        boolean digital = name.endsWith("_digital");
        int width = digital ? 15 : name.endsWith("_horizontal") ? 9 : 3;
        boolean down = digital || name.endsWith("_vertical");
        int layer = width * (down ? width : 3);

        for (int i = 0; i < 32 && !finished(level, machine); i++) {
            int index = machine.cursor;
            var pos = locate(origin, facing, down, width, layer, index);
            if (!level.isLoaded(pos)) return null;
            var state = level.getBlockState(pos);
            boolean ore = state.is(Tags.BlockItems.ORES.block()) || state.is(BlockTags.ORES);
            boolean rock = state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.BASE_STONE_NETHER)
                    || state.is(BlockTags.DIRT) || state.is(BlockTags.SAND);
            if ((ore || !digital && rock) && !state.hasBlockEntity() && state.getDestroySpeed(level, pos) >= 0
                    && level.getWorldBorder().isWithinBounds(pos) && state.getFluidState().isEmpty()) {
                var drops = Block.getDrops(state, level, pos, null, null, new ItemStack(Items.DIAMOND_PICKAXE));
                if (!drops.isEmpty()) return new Target(pos, state, drops);
            }
            machine.cursor++;
            level.blockEntityChanged(origin);
        }
        return null;
    }

    static BlockPos locate(BlockPos origin, Direction facing, boolean down, int width, int layer, int index) {
        int x = index % width - width / 2;
        int y = index % layer / width;
        int depth = 2 + index / layer;
        return down ? origin.offset(x, -depth, y - width / 2)
                : origin.relative(facing, depth).relative(facing.getClockWise(), x).above(y - 1);
    }
}
