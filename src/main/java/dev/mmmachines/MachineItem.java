package dev.mmmachines;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.shapes.CollisionContext;

@EventBusSubscriber(modid = Machines.ID)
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

    @SubscribeEvent
    public static void tooltips(ItemTooltipEvent event) {
        var item = event.getItemStack().getItem();
        var text = event.getToolTip();
        if (item instanceof Catcher) text.add(Component.translatable("mm.sample"));
        if (item instanceof MachineItem placed) {
            if (placed.machine.height > 1) text.add(placed.dimensions());
            Production.describe(placed.machine.name, text::add);
            text.add(Component.translatable("mm.rows"));
        }
    }
}
