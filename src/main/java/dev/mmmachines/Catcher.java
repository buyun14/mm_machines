package dev.mmmachines;

import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;

final class Catcher extends Item {
    private static final Map<String, String> ALIASES = Map.of("iron_golem", "golem_iron", "snow_golem", "golem_snow",
            "elder_guardian", "guardian_elder", "wither_skeleton", "skeleton_wither", "glow_squid", "squid_glow",
            "ender_dragon", "dragon");

    Catcher(Properties properties) { super(properties); }

    static String egg(String sample) {
        String mob = sample.substring(sample.lastIndexOf("catcher_") + "catcher_".length());
        for (var entry : ALIASES.entrySet()) {
            if (entry.getValue().equals(mob)) mob = entry.getKey();
        }
        return mob + "_spawn_egg";
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        String prefix = switch (id.getNamespace()) {
            case "minecraft" -> "mm_grinding:item_mob_catcher_";
            case "thermal" -> "mm_grinding:item_mob_catchertherm_";
            default -> null;
        };
        if (prefix == null || !target.isAlive()) return InteractionResult.PASS;
        var sample = Production.item(prefix + ALIASES.getOrDefault(id.getPath(), id.getPath()));
        if (sample == null) return InteractionResult.PASS;
        if (!player.level().isClientSide()) {
            player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, new ItemStack(sample)));
        }
        return InteractionResult.SUCCESS;
    }
}
