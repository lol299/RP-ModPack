package fr.rp.epeeflottante;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Rend tous les points de competence. */
public final class OrbeItem extends Item {
    OrbeItem() { super(new Item.Properties().stacksTo(16).rarity(Rarity.RARE)); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level monde, Player j, InteractionHand main) {
        ItemStack pile = j.getItemInHand(main);
        if (j instanceof ServerPlayer s) {
            if (!Combat.oublier(s)) return InteractionResultHolder.fail(pile);
            if (!j.getAbilities().instabuild) pile.shrink(1);
        }
        return InteractionResultHolder.sidedSuccess(pile, monde.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack pile, Level monde, List<Component> lignes, TooltipFlag f) {
        lignes.add(Component.literal("Rend tous les points et toutes les runes de l'épée flottante.").withStyle(ChatFormatting.GRAY));
    }
}
