package fr.rp.epeeflottante;

import net.minecraftforge.common.ForgeConfigSpec;

/** config/epeeflottante-client.toml : place de l'indicateur de recharge. */
public final class ReglagesClient {
    static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue AFFICHER;
    public static final ForgeConfigSpec.IntValue DECALAGE_X, DECALAGE_Y;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("indicateurRecharge");
        AFFICHER = b.define("afficher", true);
        DECALAGE_X = b.comment("Deplace l'indicateur, a droite de la barre d'objets par defaut").defineInRange("decalageX", 0, -4000, 4000);
        DECALAGE_Y = b.defineInRange("decalageY", 0, -4000, 4000);
        b.pop();
        SPEC = b.build();
    }

    private ReglagesClient() {}
}
