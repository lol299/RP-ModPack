package fr.rp.epeeflottante.client;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.rp.epeeflottante.EpeeItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.client.model.BakedModelWrapper;

/** Donne a l'epee tenue en main le modele de son skin. */
public final class ModeleEpee extends BakedModelWrapper<BakedModel> {
    /** Pour les skins dessines par du code (GeckoLib...) : on passe la main au dessin de l'objet copie. */
    public static final IClientItemExtensions EXTENSION = new IClientItemExtensions() {
        private BlockEntityWithoutLevelRenderer relais;

        @Override
        public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if (relais == null) {
                Minecraft mc = Minecraft.getInstance();
                relais = new BlockEntityWithoutLevelRenderer(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels()) {
                    @Override
                    public void renderByItem(ItemStack p, ItemDisplayContext c, PoseStack m, MultiBufferSource b, int lumiere, int voile) {
                        ItemStack copie = Client.apparence(EpeeItem.skin(p));
                        if (!(copie.getItem() instanceof EpeeItem)) IClientItemExtensions.of(copie).getCustomRenderer().renderByItem(copie, c, m, b, lumiere, voile);
                    }
                };
            }
            return relais;
        }
    };

    private final ItemOverrides choix = new ItemOverrides() {
        @Override
        public BakedModel resolve(BakedModel m, ItemStack p, ClientLevel monde, LivingEntity e, int graine) {
            ItemStack copie = Client.apparence(EpeeItem.skin(p));
            if (copie.getItem() instanceof EpeeItem) return originalModel;
            BakedModel autre = Minecraft.getInstance().getItemRenderer().getItemModelShaper().getItemModel(copie);
            return autre.getOverrides().resolve(autre, copie, monde, e, graine);
        }
    };

    ModeleEpee(BakedModel origine) { super(origine); }

    @Override
    public ItemOverrides getOverrides() { return choix; }
}
