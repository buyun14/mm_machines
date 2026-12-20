package dev.mmmachines;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;

final class MachineBlock extends BaseEntityBlock {
    final String name;
    final int radius;
    final int height;

    MachineBlock(Properties properties, String name) {
        super(properties);
        this.name = name;
        radius = name.startsWith("block_") || name.startsWith("str_grinder_mob") ? 0 : 1;
        height = name.startsWith("block_") ? 1 : name.startsWith("str_farm_tree") ||
                name.startsWith("str_grinder_boss") || name.equals("str_egg_crafter") ||
                name.endsWith("_vertical") || name.endsWith("_digital") ? 3 : 2;
    }

    Iterable<BlockPos> volume(BlockPos core) {
        return BlockPos.betweenClosed(core.offset(-radius, height == 1 ? 0 : -1, -radius),
                core.offset(radius, height == 3 ? 1 : 0, radius));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.HORIZONTAL_FACING);
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) { return 1.0F; }

    @Override
    protected boolean propagatesSkylightDown(BlockState state) { return true; }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        for (var cell : volume(pos)) {
            if (!cell.equals(pos)) level.setBlock(cell.immutable(), PartBlock.at(pos, cell), Block.UPDATE_ALL);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
        for (var cell : volume(pos)) {
            if (!cell.equals(pos) && level.getBlockState(cell) == PartBlock.at(pos, cell)) {
                level.removeBlock(cell.immutable(), false);
            }
        }
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MachineEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : createTickerHelper(type, Machines.type.get(), MachineEntity::tick);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof MachineEntity machine) machine.open(player);
        return InteractionResult.SUCCESS;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) { return true; }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
        return level.getBlockEntity(pos) instanceof MachineEntity machine ? machine.signal() : 0;
    }
}
