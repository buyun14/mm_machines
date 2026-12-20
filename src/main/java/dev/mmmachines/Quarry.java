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

enum Quarry {
    TUNNEL(3, false), HORIZONTAL(9, false), VERTICAL(3, true), DIGITAL(15, true);

    private final int width;
    private final boolean down;
    private final int layer;

    Quarry(int width, boolean down) {
        this.width = width;
        this.down = down;
        this.layer = width * (down ? width : 3);
    }

    static Quarry forMachine(String name) {
        return switch (name) {
            case "str_mining_machine_tunnel" -> TUNNEL;
            case "str_mining_machine_horizontal" -> HORIZONTAL;
            case "str_mining_machine_vertical" -> VERTICAL;
            case "str_mining_machine_digital" -> DIGITAL;
            default -> null;
        };
    }

    record Target(BlockPos pos, BlockState state, List<ItemStack> drops) {
        boolean breakBlock(ServerLevel level, MachineEntity machine) {
            var player = FakePlayerFactory.getMinecraft(level);
            machine.cursor++;
            if (!level.mayInteract(player, pos) ||
                    CommonHooks.fireBlockBreak(level, GameType.SURVIVAL, player, pos, state).isCanceled()) return false;
            return level.getBlockState(pos) == state && level.destroyBlock(pos, false, player);
        }
    }

    boolean finished(ServerLevel level, MachineEntity machine) {
        int depth = down ? machine.getBlockPos().getY() - level.getMinY() - 1 : 64;
        return machine.cursor >= layer * depth;
    }

    Target scan(ServerLevel level, MachineEntity machine) {
        var origin = machine.getBlockPos();
        var facing = machine.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        // Bound the work per cycle even over a deep cave or a depleted region.
        for (int i = 0; i < 32 && !finished(level, machine); i++) {
            var pos = locate(origin, facing, machine.cursor);
            if (!level.isInsideBuildHeight(pos)) {
                machine.cursor++;
                level.blockEntityChanged(origin);
                continue;
            }
            if (!level.isLoaded(pos)) return null;
            var state = level.getBlockState(pos);
            boolean ore = state.is(Tags.BlockItems.ORES.block()) || state.is(BlockTags.ORES);
            boolean rock = state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.BASE_STONE_NETHER)
                    || state.is(BlockTags.DIRT) || state.is(BlockTags.SAND);
            if ((ore || this != DIGITAL && rock) && !state.hasBlockEntity() && state.getDestroySpeed(level, pos) >= 0
                    && level.getWorldBorder().isWithinBounds(pos) && state.getFluidState().isEmpty()) {
                var drops = Block.getDrops(state, level, pos, null, null, new ItemStack(Items.DIAMOND_PICKAXE));
                if (!drops.isEmpty()) return new Target(pos, state, drops);
            }
            machine.cursor++;
            level.blockEntityChanged(origin);
        }
        return null;
    }

    BlockPos locate(BlockPos origin, Direction facing, int index) {
        int x = index % width - width / 2;
        int y = index % layer / width;
        int depth = 2 + index / layer;
        return down ? origin.offset(x, -depth, y - width / 2)
                : origin.relative(facing, depth).relative(facing.getClockWise(), x).above(y - 1);
    }
}
