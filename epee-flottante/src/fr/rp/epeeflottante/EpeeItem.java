package fr.rp.epeeflottante;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.common.ToolActions;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

/** Dans le dos elle combat seule ; en main c'est une epee, et le clic droit lance le sort choisi. Les attributs sont poses par Combat. */
public final class EpeeItem extends Item implements ICurioItem {
    private static final String SKIN = "Skin", NOMMEE = "NomAme";

    EpeeItem() { super(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()); }

    /** Skin et nom suivent le porteur : ils sont remis a jour si l'epee change de mains. */
    static void habiller(ItemStack pile, String skin, String nom) {
        boolean nommee = pile.getTag() != null && pile.getTag().getBoolean(NOMMEE);
        if (nom.isEmpty() ? nommee : !nommee || !pile.getHoverName().getString().equals(nom)) {
            if (nom.isEmpty()) {
                pile.resetHoverName();
                pile.removeTagKey(NOMMEE);
            } else {
                pile.setHoverName(Component.literal(nom).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.LIGHT_PURPLE)));
                pile.getOrCreateTag().putBoolean(NOMMEE, true);
            }
        }
        if (skin(pile).equals(skin)) return;
        if (skin.isEmpty()) pile.removeTagKey(SKIN);
        else pile.getOrCreateTag().putString(SKIN, skin);
    }

    public static String skin(ItemStack pile) { return pile.getTag() == null ? "" : pile.getTag().getString(SKIN); }

    /** Sans magie choisie, le clic droit range l'epee dans le dos. */
    @Override
    public boolean canEquipFromUse(SlotContext contexte, ItemStack pile) {
        LivingEntity e = contexte.entity();
        if (e instanceof ServerPlayer j) return Combat.sansMagie(j);
        return e != null && e.level().isClientSide && fr.rp.epeeflottante.client.Client.sansMagie();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level monde, Player j, InteractionHand main) {
        ItemStack pile = j.getItemInHand(main);
        if (main != InteractionHand.MAIN_HAND) return InteractionResultHolder.pass(pile);
        boolean lance = j instanceof ServerPlayer s ? Combat.lancerALaMain(s) : monde.isClientSide && fr.rp.epeeflottante.client.Client.sortPret();
        return lance ? InteractionResultHolder.success(pile) : InteractionResultHolder.pass(pile);
    }

    @Override
    public boolean canPerformAction(ItemStack pile, ToolAction action) { return ToolActions.DEFAULT_SWORD_ACTIONS.contains(action); }

    @Override
    public boolean canAttackBlock(BlockState etat, Level monde, BlockPos pos, Player j) { return !j.isCreative(); }

    /** Changer de skin ne rejoue pas l'animation de prise en main. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack avant, ItemStack apres, boolean change) { return change || !avant.is(apres.getItem()); }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> c) { c.accept(fr.rp.epeeflottante.client.ModeleEpee.EXTENSION); }

    @Override
    public void appendHoverText(ItemStack pile, Level monde, List<Component> lignes, TooltipFlag f) {
        lignes.add(Component.literal("Dans le dos : combat pour toi.").withStyle(ChatFormatting.GRAY));
        lignes.add(Component.literal("En main : clic droit lance le sort, Maj + molette en change.").withStyle(ChatFormatting.GRAY));
        lignes.add(Component.literal("Touche ").append(Component.keybind(EpeeFlottante.TOUCHE_MAIN)).append(" : main / dos.  Touche ")
                .append(Component.keybind(EpeeFlottante.TOUCHE)).append(" : menu.").withStyle(ChatFormatting.GRAY));
    }
}
