package fr.rp.epeeflottante;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Degats de l'epee ou de ses sorts : le message de mort cite l'epee et son nom, meme quand elle n'est pas en main. */
final class SourceEpee extends DamageSource {
    private final ServerPlayer porteur;

    private SourceEpee(ServerPlayer porteur, DamageSource s) {
        super(s.typeHolder(), s.getDirectEntity(), s.getEntity());
        this.porteur = porteur;
    }

    static SourceEpee de(ServerPlayer porteur, DamageSource s) { return new SourceEpee(porteur, s); }

    @Override
    public Component getLocalizedDeathMessage(LivingEntity victime) {
        ItemStack epee = new ItemStack(EpeeFlottante.EPEE.get());
        Combat.habiller(porteur, epee);
        return Component.translatable("death.attack.player.item", victime.getDisplayName(), porteur.getDisplayName(), epee.getDisplayName());
    }
}
