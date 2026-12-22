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

/** Monnaie du tableau des runes. */
public final class RuneItem extends Item {
    RuneItem() { super(new Item.Properties().rarity(Rarity.RARE)); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level monde, Player j, InteractionHand main) {
        ItemStack pile = j.getItemInHand(main);
        if (j instanceof ServerPlayer s) {
            int prises = Combat.absorber(s, j.isShiftKeyDown() ? pile.getCount() : 1);
            if (prises == 0) return InteractionResultHolder.fail(pile);
            if (!j.getAbilities().instabuild) pile.shrink(prises);
        }
        return InteractionResultHolder.sidedSuccess(pile, monde.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack pile, Level monde, List<Component> lignes, TooltipFlag f) {
        lignes.add(Component.literal("Améliore les magies de l'épée flottante.").withStyle(ChatFormatting.GRAY));
        lignes.add(Component.literal("Clic droit : absorber. Accroupi : toute la pile.").withStyle(ChatFormatting.GRAY));
    }
}
