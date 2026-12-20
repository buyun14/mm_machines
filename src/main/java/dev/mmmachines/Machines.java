package dev.mmmachines;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(Machines.ID)
public final class Machines {
    static final String ID = "mm_machines";
    private static final List<Supplier<? extends Block>> CORES = new ArrayList<>();
    static Supplier<MenuType<MachineMenu>> menu;
    static Supplier<PartBlock> part;
    static Supplier<BlockEntityType<MachineEntity>> type;

    public Machines(IEventBus bus) {
        var blocks = DeferredRegister.createBlocks(ID);
        part = blocks.registerBlock("part", PartBlock::new, p -> p.strength(3).noOcclusion()
                .noLootTable().pushReaction(PushReaction.IMMOVEABLE));
        blocks.register(bus);
        var menus = DeferredRegister.create(Registries.MENU, ID);
        menu = menus.register("machine", () -> new MenuType<>(MachineMenu::new, FeatureFlags.VANILLA_SET));
        menus.register(bus);
        var tabs = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
        for (String family : List.of("mm_farming", "mm_grinding", "mm_mining")) {
            var items = registerFamily(bus, family);
            tabs.register(family, () -> CreativeModeTab.builder()
                    .title(Component.translatable("tab." + family))
                    .icon(() -> new ItemStack(items.getFirst().get()))
                    .displayItems((params, output) -> items.forEach(item -> output.accept(item.get())))
                    .build());
        }
        tabs.register(bus);
        var types = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
        type = types.register("machine", () -> new BlockEntityType<>(MachineEntity::new,
                CORES.stream().map(Supplier::get).toArray(Block[]::new)));
        types.register(bus);
        bus.addListener(Machines::capabilities);
    }

    static List<String> lines(String file) {
        var stream = Objects.requireNonNull(Machines.class.getResourceAsStream("/" + file), file);
        try (var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            return reader.lines().filter(s -> !s.isBlank() && !s.startsWith("#")).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<Supplier<? extends Item>> registerFamily(IEventBus bus, String family) {
        var blocks = DeferredRegister.createBlocks(family);
        var items = DeferredRegister.createItems(family);
        List<Supplier<? extends Item>> entries = new ArrayList<>();
        for (String name : lines(family + ".txt")) {
            if (name.equals("item_mob_catcher")) {
                entries.add(items.registerItem(name, Catcher::new));
            } else if (name.startsWith("item_")) {
                entries.add(items.registerSimpleItem(name));
            } else {
                var core = blocks.registerBlock(name, p -> new MachineBlock(p, name),
                        p -> p.strength(3, 6).noOcclusion().pushReaction(PushReaction.IMMOVEABLE));
                CORES.add(core);
                entries.add(items.registerItem(name, p -> new MachineItem(core.get(), p.useBlockDescriptionPrefix())));
            }
        }
        blocks.register(bus);
        items.register(bus);
        return entries;
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Item.BLOCK, type.get(), MachineEntity::handler);
        event.registerBlockEntity(Capabilities.Energy.BLOCK, type.get(), (machine, side) -> machine.power);
        event.registerBlock(Capabilities.Item.BLOCK, (level, pos, state, be, side) -> {
            var machine = PartBlock.machine(level, pos, state);
            return machine == null ? null : machine.handler(side);
        }, part.get());
        event.registerBlock(Capabilities.Energy.BLOCK, (level, pos, state, be, side) -> {
            var machine = PartBlock.machine(level, pos, state);
            return machine == null ? null : machine.power;
        }, part.get());
    }
}
