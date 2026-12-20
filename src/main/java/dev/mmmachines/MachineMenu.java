package dev.mmmachines;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class MachineMenu extends AbstractContainerMenu {
    static final int FIELDS = 4;
    private static final int SIZE = 27;
    private final Container machine;
    private final ContainerData display;

    MachineMenu(int id, Inventory inventory) {
        this(id, inventory, new SimpleContainer(SIZE), new SimpleContainerData(FIELDS));
    }

    MachineMenu(int id, Inventory inventory, Container machine, ContainerData display) {
        super(Machines.menu.get(), id);
        this.machine = machine;
        this.display = display;
        addDataSlots(display);
        for (int i = 0; i < MachineEntity.INPUTS; i++) {
            addSlot(new Slot(machine, i, 16 + i * 18, 51));
        }
        for (int i = MachineEntity.INPUTS; i < SIZE; i++) {
            addSlot(new Slot(machine, i, 16 + i % 9 * 18, 83 + (i / 9 - 1) * 18) {
                @Override public boolean mayPlace(ItemStack stack) { return false; }
            });
        }
        addStandardInventorySlots(inventory, 16, 136);
    }

    MachineEntity.Status status() { return MachineEntity.Status.values()[display.get(0)]; }
    int progress() { return display.get(1); }
    int energy() { return (display.get(2) & 0xffff) + display.get(3) * 10; }

    @Override
    public boolean stillValid(Player player) { return machine.stillValid(player); }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        var slot = getSlot(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var original = stack.copy();
        boolean moved = index < SIZE ? moveItemStackTo(stack, SIZE, slots.size(), true)
                : moveItemStackTo(stack, 0, MachineEntity.INPUTS, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }
}
