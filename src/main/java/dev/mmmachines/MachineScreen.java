package dev.mmmachines;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Machines.ID, value = Dist.CLIENT)
final class MachineScreen extends AbstractContainerScreen<MachineMenu> {
    private static final int TEXT = 0xffe7eff2;
    private static final int MUTED = 0xffafc2cb;
    private static final int GREEN = 0xff72e8b4;
    private static final int GOLD = 0xffffcb76;

    MachineScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 192, 220);
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(Machines.menu.get(), MachineScreen::new);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.fill(0, 0, imageWidth, imageHeight, 0xff111920);
        g.fill(2, 2, imageWidth - 2, imageHeight - 2, 0xff2a3843);
        g.fill(3, 3, imageWidth - 3, 36, 0xff1a262f);
        g.text(font, font.plainSubstrByWidth(title.getString(), 123), 10, 7, TEXT, false);
        String percent = menu.progress() + "%";
        g.text(font, percent, 182 - font.width(percent), 7, GREEN, false);
        g.fill(10, 18, 182, 21, 0xff465565);
        g.fill(10, 18, 10 + 172 * menu.progress() / 100, 21, GREEN);
        String energy = menu.energy() + " FE";
        int right = 182 - font.width(energy);
        g.text(font, energy, right, 24, GOLD, false);
        g.text(font, font.plainSubstrByWidth(menu.status().label().getString(), right - 14), 10, 24, MUTED, false);
        g.text(font, Component.translatable("mm.input"), 15, 40, GOLD, false);
        g.text(font, Component.translatable("mm.output"), 15, 72, GREEN, false);
        g.text(font, playerInventoryTitle, 15, 125, MUTED, false);
        for (var slot : menu.slots) {
            int edge = slot.index < 9 ? 0xff957543 : slot.index < 27 ? 0xff487960 : 0xff526472;
            g.fill(slot.x - 1, slot.y - 1, slot.x + 17, slot.y + 17, edge);
            g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0xff19242e);
        }
    }
}
