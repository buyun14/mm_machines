package dev.mmmachines;

import java.util.function.Consumer;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.shapes.CollisionContext;

final class MachineItem extends BlockItem {
    private final MachineBlock machine;

    MachineItem(MachineBlock block, Properties properties) {
        super(block, properties);
        machine = block;
    }

    @Override
    public BlockPlaceContext updatePlacementContext(BlockPlaceContext context) {
        if (machine.height == 1) return context;
        var level = context.getLevel();
        var player = context.getPlayer();
        var core = context.getClickedPos().above();
        for (var cell : machine.volume(core)) {
            if (!level.isInWorldBounds(cell) || !level.isLoaded(cell) || !level.getWorldBorder().isWithinBounds(cell)
                    || !level.getBlockState(cell).isAir() || player != null && !level.mayInteract(player, cell)
                    || !level.isUnobstructed(machine.defaultBlockState(), cell, CollisionContext.placementContext(player))) {
                if (player != null) player.sendOverlayMessage(dimensions());
                return null;
            }
        }
        return BlockPlaceContext.at(context, core, Direction.UP);
    }

    private Component dimensions() {
        return Component.translatable("mm.space", machine.radius * 2 + 1, machine.height);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> text, TooltipFlag flag) {
        if (machine.height > 1) text.accept(dimensions());
        Production.describe(machine.name, text);
        text.accept(Component.translatable("mm.rows"));
    }
}
