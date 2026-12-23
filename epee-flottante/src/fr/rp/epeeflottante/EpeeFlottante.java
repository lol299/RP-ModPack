package fr.rp.epeeflottante;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(EpeeFlottante.ID)
public final class EpeeFlottante {
    public static final String ID = "epeeflottante", TOUCHE = "key.epeeflottante.menu", TOUCHE_MAIN = "key.epeeflottante.main";

    private static final DeferredRegister<Item> OBJETS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    public static final RegistryObject<Item> EPEE = OBJETS.register("epee_flottante", EpeeItem::new);
    public static final RegistryObject<Item> ORBE = OBJETS.register("orbe_oubli", OrbeItem::new);
    public static final RegistryObject<Item> RUNE = OBJETS.register("rune_eveil", RuneItem::new);

    private static final DeferredRegister<com.mojang.serialization.Codec<? extends net.minecraftforge.common.loot.IGlobalLootModifier>> BUTINS =
            DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, ID);
    static final RegistryObject<com.mojang.serialization.Codec<Butin>> BUTIN = BUTINS.register("butin", () -> Butin.CODEC);

    public EpeeFlottante() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        OBJETS.register(bus);
        BUTINS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.COMBAT) {
                e.accept(EPEE);
                e.accept(ORBE);
                e.accept(RUNE);
            }
        });
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, Reglages.SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ReglagesClient.SPEC);
        Reseau.enregistrer();
    }
}
