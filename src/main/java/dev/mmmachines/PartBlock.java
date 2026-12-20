package dev.mmmachines;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

// Encode the core offset in base three. No ticking entities are needed for the shell.
final class PartBlock extends TransparentBlock {
    private static final IntegerProperty OFFSET = IntegerProperty.create("offset", 0, 26);

    PartBlock(Properties properties) { super(properties); }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OFFSET);
    }

    static BlockState at(BlockPos core, BlockPos cell) {
        var delta = core.subtract(cell);
        int code = 13 + delta.getX() + 3 * delta.getY() + 9 * delta.getZ();
        return Machines.part.get().defaultBlockState().setValue(OFFSET, code);
    }

    static MachineEntity machine(Level level, BlockPos pos, BlockState state) {
        int n = state.getValue(OFFSET);
        var core = pos.offset(n % 3 - 1, n / 3 % 3 - 1, n / 9 - 1);
        return level.isLoaded(core) && level.getBlockEntity(core) instanceof MachineEntity machine ? machine : null;
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean data, Player player) {
        if (level instanceof Level world) {
            var machine = machine(world, pos, state);
            if (machine != null) return new ItemStack(machine.block());
        }
        return ItemStack.EMPTY;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide()) {
            var machine = machine(level, pos, state);
            if (machine != null) machine.open(player);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && player.isCreative()) {
            var machine = machine(level, pos, state);
            if (machine != null) level.destroyBlock(machine.getBlockPos(), false, player);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
        var machine = machine(level, pos, state);
        if (machine != null) level.destroyBlock(machine.getBlockPos(), true);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) { return true; }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
        var machine = machine(level, pos, state);
        return machine == null ? 0 : machine.signal();
    }
}
