package fr.rp.epeeflottante;

import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;

/** Fichier serverconfig/epeeflottante-server.toml du monde, envoye automatiquement aux joueurs. */
public final class Reglages {
    static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue NIVEAU_MAX, XP_PAR_NIVEAU, XP_MAX_PAR_KILL, DIVISEUR_SPAWNER,
            DELAI_BASE, DELAI_MIN, REDUCTION_RECHARGE, FRAPPES_ECLAIR, RECHARGE_ECLAIR, RECHARGE_CROCS, RECHARGE_VEX, DUREE_VEX;
    public static final ForgeConfigSpec.DoubleValue XP_MULTIPLICATEUR, DEGATS_BASE, DEGATS_PAR_RANG, PORTEE_BASE, PORTEE_MAX,
            VITESSE_PAR_RANG, DEGATS_MAIN, VITESSE_MAIN, VITESSE_MAIN_MAX, ALLONGE_PAR_RANG, SURBRILLANCE, DEGATS_ECLAIR, DEGATS_CROCS, PUISSANCE_PAR_RANG;
    static final ForgeConfigSpec.ConfigValue<List<? extends String>> PROTEGES;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("experience");
        NIVEAU_MAX = b.comment("Au niveau maximum, il y a assez de points pour tout debloquer").defineInRange("niveauMax", 30, 1, 1000);
        XP_PAR_NIVEAU = b.comment("Atteindre le niveau N coute N x cette valeur").defineInRange("xpParNiveau", 50, 1, 100000);
        XP_MULTIPLICATEUR = b.comment("XP gagnee = PV max du monstre x cette valeur").defineInRange("multiplicateur", 1.0, 0, 1000);
        XP_MAX_PAR_KILL = b.defineInRange("maximumParKill", 500, 1, 1000000);
        DIVISEUR_SPAWNER = b.comment("Les monstres de spawner donnent X fois moins d'XP").defineInRange("diviseurSpawner", 4, 1, 1000);
        b.pop().push("epee");
        DEGATS_BASE = b.defineInRange("degatsBase", 3.0, 0, 1000);
        DEGATS_PAR_RANG = b.defineInRange("degatsParRang", 1.0, 0, 1000);
        DELAI_BASE = b.comment("Ticks entre deux attaques sans amelioration (20 = 1 s)").defineInRange("delaiBase", 40, 16, 1200);
        DELAI_MIN = b.comment("Ticks entre deux attaques au rang maximum").defineInRange("delaiMin", 16, 16, 1200);
        PORTEE_BASE = b.defineInRange("porteeBase", 8.0, 1, 48);
        PORTEE_MAX = b.defineInRange("porteeMax", 16.0, 1, 48);
        VITESSE_PAR_RANG = b.defineInRange("vitesseParRang", 0.05, 0, 1);
        DEGATS_MAIN = b.comment("Epee tenue en main : degats sans amelioration (epee en fer = 6)").defineInRange("degatsEnMain", 6.0, 1, 1000);
        VITESSE_MAIN = b.comment("Epee tenue en main : coups par seconde, sans amelioration puis avec Cadence au maximum").defineInRange("vitesseEnMain", 1.6, 0.1, 20);
        VITESSE_MAIN_MAX = b.defineInRange("vitesseEnMainMax", 2.4, 0.1, 20);
        ALLONGE_PAR_RANG = b.comment("Epee tenue en main : blocs d'allonge par rang de Portee").defineInRange("allongeParRang", 0.5, 0, 10);
        SURBRILLANCE = b.comment("Secondes de surbrillance sur ce que l'epee ou ses sorts touchent (0 = desactive)").defineInRange("surbrillance", 3.0, 0, 60);
        PROTEGES = b.comment("Entites jamais attaquees : \"mod:entite\" ou \"mod:*\"")
                .defineList("entitesProtegees", List.of("easy_npc:*", "guardvillagers:*"), o -> o instanceof String);
        b.pop().push("magie");
        RECHARGE_ECLAIR = b.comment("Recharges et durees en secondes").defineInRange("rechargeEclair", 12, 1, 3600);
        DEGATS_ECLAIR = b.defineInRange("degatsEclair", 6.0, 0, 1000);
        FRAPPES_ECLAIR = b.comment("Nombre de coups de foudre successifs sur chaque cible").defineInRange("frappesEclair", 3, 1, 20);
        DEGATS_CROCS = b.comment("Degats de chaque croc").defineInRange("degatsParCroc", 12.0, 0, 1000);
        RECHARGE_CROCS = b.defineInRange("rechargeCrocs", 10, 1, 3600);
        RECHARGE_VEX = b.defineInRange("rechargeVex", 45, 1, 3600);
        DUREE_VEX = b.defineInRange("dureeVex", 15, 1, 600);
        REDUCTION_RECHARGE = b.comment("Runes : recharge reduite de X % par rang").defineInRange("reductionRechargeParRang", 15, 0, 30);
        PUISSANCE_PAR_RANG = b.comment("Runes : degats ajoutes par rang a l'eclair, aux crocs et aux vex").defineInRange("puissanceParRang", 2.0, 0, 1000);
        b.push("coutEnRunes");
        for (Amelioration a : Amelioration.values()) a.config(b);
        b.pop();
        b.pop().push("competences");
        for (Competence c : Competence.values()) c.config(b);
        b.pop();
        SPEC = b.build();
    }

    private Reglages() {}
}
