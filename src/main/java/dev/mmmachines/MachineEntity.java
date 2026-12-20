package dev.mmmachines;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;
import net.neoforged.neoforge.transfer.item.WorldlyContainerWrapper;

final class MachineEntity extends BaseContainerBlockEntity implements WorldlyContainer {
    static final int INPUTS = 9;
    private static final int SIZE = 27;
    private static final int[] ALL = IntStream.range(0, SIZE).toArray();
    private static final int[] OUTPUT = Arrays.copyOfRange(ALL, INPUTS, SIZE);
    private NonNullList<ItemStack> inventory = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private int progress;
    private int fuel;
    int cursor;
    private int lastSignal;

    enum Status {
        IDLE, WORKING, FULL, PAUSED, UNPOWERED, FINISHED, SCANNING;
        Component label() {
            return Component.translatable("mm." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    private Status status = Status.IDLE;
    private final ContainerData display = new ContainerData() {
        @Override public int getCount() { return MachineMenu.FIELDS; }
        @Override public void set(int index, int value) {}
        @Override public int get(int index) {
            return switch (index) {
                case 0 -> status.ordinal();
                case 1 -> progress * 100 / Production.duration(block().name);
                case 2 -> (int) power.getAmountAsLong() & 0xffff;
                case 3 -> fuel / 10;
                default -> throw new IndexOutOfBoundsException(index);
            };
        }
    };
    final SimpleEnergyHandler power = new SimpleEnergyHandler(64000, 4000, 0) {
        @Override protected void onEnergyChanged(int previous) {
            if (level != null) level.blockEntityChanged(worldPosition);
        }
    };

    MachineEntity(BlockPos pos, BlockState state) {
        super(Machines.type.get(), pos, state);
    }

    MachineBlock block() { return (MachineBlock) getBlockState().getBlock(); }
    String family() { return BuiltInRegistries.BLOCK.getKey(block()).getNamespace(); }
    @Override public int getContainerSize() { return SIZE; }
    @Override protected NonNullList<ItemStack> getItems() { return inventory; }
    @Override protected void setItems(NonNullList<ItemStack> items) { inventory = items; }
    @Override protected Component getDefaultName() { return block().getName(); }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory player) {
        return new MachineMenu(id, player, this, display);
    }

    void open(Player player) {
        player.sendOverlayMessage(Component.translatable("mm.status", status.label(),
                progress * 100 / Production.duration(block().name), power.getAmountAsLong(), fuel));
        if (!player.isShiftKeyDown()) player.openMenu(this);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        ContainerHelper.loadAllItems(input, inventory);
        progress = Math.clamp(input.getIntOr("progress", 0), 0, Production.duration(block().name) - 1);
        fuel = Math.clamp(input.getIntOr("fuel", 0), 0, 160000);
        cursor = Math.max(0, input.getIntOr("cursor", 0));
        power.deserialize(input);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, inventory);
        output.putInt("progress", progress);
        output.putInt("fuel", fuel);
        output.putInt("cursor", cursor);
        power.serialize(output);
    }

    WorldlyContainerWrapper handler(Direction side) {
        return new WorldlyContainerWrapper(this, side == null ? Direction.NORTH : side);
    }

    @Override public int[] getSlotsForFace(Direction side) { return side == Direction.DOWN ? OUTPUT : ALL; }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return slot < INPUTS; }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
        if (side == Direction.DOWN || !canPlaceItem(slot, stack)) return false;
        if (stack.is(Items.COAL) || stack.is(Items.CHARCOAL) || stack.is(Items.COAL_BLOCK)) return true;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id.getNamespace().equals(family()) && id.getPath().startsWith("item_upgrade_speed_")) return true;
        return Production.accepts(this, stack);
    }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) { return slot >= INPUTS; }

    @Override
    public void setChanged() {
        super.setChanged();
        if (level instanceof ServerLevel server && !isRemoved()) {
            int current = signal();
            if (current != lastSignal) {
                lastSignal = current;
                for (var cell : block().volume(worldPosition)) {
                    if (!cell.equals(worldPosition) && server.isLoaded(cell)) {
                        server.updateNeighbourForOutputSignal(cell.immutable(), Machines.part.get());
                    }
                }
            }
        }
    }

    int signal() {
        float filled = 0;
        for (int slot : OUTPUT) {
            var stack = getItem(slot);
            if (!stack.isEmpty()) filled += (float) stack.getCount() / stack.getMaxStackSize();
        }
        return filled == 0 ? 0 : 1 + (int) (14 * filled / OUTPUT.length);
    }

    int find(Item item) {
        for (int i = 0; i < INPUTS; i++) if (getItem(i).getItem() == item) return i;
        return -1;
    }

    // Build a complete new output row before consuming anything, including secondary drops.
    private ItemStack[] simulate(List<ItemStack> drops) {
        ItemStack[] result = new ItemStack[OUTPUT.length];
        for (int i = 0; i < result.length; i++) result[i] = getItem(OUTPUT[i]);
        for (var stack : drops) {
            int left = stack.getCount();
            for (int pass = 0; pass < 2 && left > 0; pass++) {
                for (int i = 0; i < result.length && left > 0; i++) {
                    var current = result[i];
                    if (pass == 0 ? !ItemStack.isSameItemSameComponents(stack, current) : !current.isEmpty()) continue;
                    int moved = Math.min(left, stack.getMaxStackSize() - current.getCount());
                    result[i] = stack.copyWithCount(current.getCount() + moved);
                    left -= moved;
                }
            }
            if (left > 0) return null;
        }
        return result;
    }

    private int speed() {
        int speed = 1;
        for (int i = 0; i < INPUTS; i++) {
            var stack = getItem(i);
            if (stack.isEmpty()) continue;
            var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (!id.getNamespace().equals(family())) continue;
            speed = Math.max(speed, switch (id.getPath()) {
                case "item_upgrade_speed_world" -> 2;
                case "item_upgrade_speed_nether" -> 4;
                case "item_upgrade_speed_ender" -> 8;
                case "item_upgrade_speed_creative" -> 1000;
                default -> 1;
            });
        }
        return speed;
    }

    // A work tick costs 10 FE. Solid fuel is converted only when the buffer runs low.
    private boolean pay(int ticks) {
        int stored = (int) power.getAmountAsLong();
        int cost = ticks * 10;
        if (stored + fuel < cost) {
            int slot = find(Items.COAL);
            if (slot < 0) slot = find(Items.CHARCOAL);
            // A coal block is the sample for a coal miner. Never spend it as fuel in its crafter.
            if (slot < 0 && !block().name.equals("block_crafter_miner")) slot = find(Items.COAL_BLOCK);
            if (slot < 0) return false;
            fuel += getItem(slot).is(Items.COAL_BLOCK) ? 160000 : 16000;
            removeItem(slot, 1);
        }
        fuel -= Math.max(0, cost - stored);
        if (stored > 0) power.set(Math.max(0, stored - cost));
        return true;
    }

    static void tick(Level level, BlockPos pos, BlockState state, MachineEntity machine) {
        if ((level.getGameTime() + pos.asLong()) % 10 != 0) return;
        machine.runCycle((ServerLevel) level);
    }

    void runCycle(ServerLevel level) {
        for (var cell : block().volume(worldPosition)) {
            if (!level.isLoaded(cell)) {
                status = Status.IDLE;
                return;
            }
            if (level.hasNeighborSignal(cell)) {
                status = Status.PAUSED;
                return;
            }
        }
        var quarry = Quarry.forMachine(block().name);
        Quarry.Target target = null;
        Production.Job job;
        if (quarry != null) {
            if (find(Items.DIAMOND_PICKAXE) < 0) {
                status = Status.IDLE;
                return;
            }
            if (quarry.finished(level, this)) {
                status = Status.FINISHED;
                return;
            }
            target = quarry.scan(level, this);
            job = target == null ? null : new Production.Job(target.drops());
        } else {
            job = Production.plan(level, this);
        }
        if (job == null) {
            status = quarry == null ? Status.IDLE : Status.SCANNING;
            return;
        }
        var result = simulate(job.output());
        if (result == null) {
            status = Status.FULL;
            return;
        }
        int duration = Production.duration(block().name);
        int speed = speed();
        int work = Math.min(duration - progress, 10 * speed);
        if (speed < 1000 && !pay(work)) {
            status = Status.UNPOWERED;
            return;
        }
        status = Status.WORKING;
        progress += work;
        level.blockEntityChanged(worldPosition);
        if (progress < duration) return;
        progress = 0;
        if (target != null) {
            if (!target.breakBlock(level, this) || isRemoved()) return;
        }
        for (int slot : job.inputs()) removeItem(slot, 1);
        for (int i = 0; i < result.length; i++) inventory.set(OUTPUT[i], result[i]);
        setChanged();
    }
}
