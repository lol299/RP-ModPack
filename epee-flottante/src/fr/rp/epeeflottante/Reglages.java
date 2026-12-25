package fr.rp.epeeflottante;

import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;

/** Fichier serverconfig/epeeflottante-server.toml du monde, envoye automatiquement aux joueurs. */
public final class Reglages {
    static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue JOUEURS;
    public static final ForgeConfigSpec.IntValue NIVEAU_MAX, XP_PAR_NIVEAU, XP_MAX_PAR_KILL, DIVISEUR_SPAWNER,
            DELAI_BASE, DELAI_MIN, REDUCTION_RECHARGE, NIVEAU_RELIQUES, DELAI_SOUFFLE, DELAI_ONDE, NIVEAU_ULTIME, CIBLES_FOUDRE, EVEIL_REQUIS, EVEIL_DUREE, EVEIL_PAR_RANG, FRAPPES_ECLAIR, RECHARGE_ECLAIR, RECHARGE_CROCS, RECHARGE_VEX, DUREE_VEX;
    public static final ForgeConfigSpec.DoubleValue XP_MULTIPLICATEUR, DEGATS_BASE, DEGATS_PAR_RANG, PORTEE_BASE, PORTEE_MAX,
            VITESSE_PAR_RANG, DEGATS_MAIN, VITESSE_MAIN, VITESSE_MAIN_MAX, ALLONGE_PAR_RANG, SURBRILLANCE, EVEIL_DEGATS, CHANCE_WITHER, SOIN_WITHER, PARADE_PAR_RANG, DELAI_PARADE, LIEN_PAR_RANG, LIEN_DISTANCE, CHANCE_EXPLOSION, DEGATS_EXPLOSION, RAYON_EXPLOSION, DELAI_EXPLOSION, DEGATS_FOUDRE, SAUT_FOUDRE, DELAI_FOUDRE, DEGATS_SOUFFLE, DEGATS_ONDE, BONUS_NIVEAU, CRIT_PAR_RANG, CRIT_BASE, CRIT_DEGATS_PAR_RANG, BUTIN_PAR_RANG, DUREE_ELEMENT, DEGATS_ECLAIR, DEGATS_CROCS, PUISSANCE_PAR_RANG;
    static final ForgeConfigSpec.ConfigValue<List<? extends String>> PROTEGES;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("experience");
        NIVEAU_MAX = b.comment("Niveau auquel tout l'arbre est debloquable. L'epee continue de monter au-dela").defineInRange("niveauToutDebloquer", 50, 1, 1000);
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
        JOUEURS = b.comment("Autoriser l'epee a attaquer les joueurs (chacun doit en plus cocher la case ; le PvP du serveur doit etre actif)").define("joueursAutorises", true);
        PROTEGES = b.comment("Entites jamais attaquees : \"mod:entite\" ou \"mod:*\"")
                .defineList("entitesProtegees", List.of("easy_npc:*", "guardvillagers:*"), o -> o instanceof String);
        b.push("reliques");
        NIVEAU_RELIQUES = b.comment("Niveau requis pour les pouvoirs de boss").defineInRange("niveauRequis", 50, 0, 1000);
        CHANCE_WITHER = b.comment("Coeur du Wither : chance par coup, et vie rendue (2 = un coeur)").defineInRange("witherChance", 0.2, 0, 1);
        SOIN_WITHER = b.defineInRange("witherSoin", 1.0, 0, 100);
        DEGATS_SOUFFLE = b.comment("Souffle du dragon : degats deux fois par seconde pendant 4 s, puis delai en secondes").defineInRange("dragonDegats", 4.0, 0, 1000);
        DELAI_SOUFFLE = b.defineInRange("dragonDelai", 8, 1, 3600);
        DEGATS_ONDE = b.comment("Cri du Gardien : degats, puis delai en secondes").defineInRange("gardienDegats", 12.0, 0, 1000);
        DELAI_ONDE = b.defineInRange("gardienDelai", 10, 1, 3600);
        b.pop();
        b.push("ultimes");
        NIVEAU_ULTIME = b.comment("Niveau ou l'onglet Ultime apparait. Il donne un point, puis un de plus par niveau").defineInRange("niveauRequis", 50, 0, 1000);
        CHANCE_EXPLOSION = b.comment("Reaction en chaine : chance par coup, degats et rayon de chaque explosion, puis secondes minimum entre deux reactions").defineInRange("explosionChance", 0.5, 0, 1);
        DEGATS_EXPLOSION = b.defineInRange("explosionDegats", 8.0, 0, 1000);
        RAYON_EXPLOSION = b.defineInRange("explosionRayon", 3.0, 0.5, 16);
        DELAI_EXPLOSION = b.defineInRange("explosionDelai", 1.5, 0, 3600);
        DEGATS_FOUDRE = b.comment("Arc foudroyant : degats sur chaque cible, blocs maximum par saut, cibles par rang, puis delai en secondes").defineInRange("foudreDegats", 8.0, 0, 1000);
        SAUT_FOUDRE = b.defineInRange("foudreSaut", 10.0, 1, 32);
        CIBLES_FOUDRE = b.defineInRange("foudreCiblesParRang", 2, 1, 20);
        DELAI_FOUDRE = b.defineInRange("foudreDelai", 4.0, 0, 3600);
        b.pop();
        PARADE_PAR_RANG = b.comment("Parade : chance de bloquer par rang (0.05 = 5 %), puis secondes minimum entre deux parades").defineInRange("paradeParRang", 0.05, 0, 1);
        DELAI_PARADE = b.defineInRange("paradeDelai", 1.0, 0, 3600);
        LIEN_PAR_RANG = b.comment("Lien entre deux amis : degats en plus par rang, et distance maximum en blocs").defineInRange("lienParRang", 0.05, 0, 10);
        LIEN_DISTANCE = b.defineInRange("lienDistance", 16.0, 1, 128);
        BONUS_NIVEAU = b.comment("Degats en plus par niveau au-dela de niveauToutDebloquer (0.01 = 1 %)").defineInRange("bonusParNiveauSup", 0.01, 0, 10);
        CRIT_PAR_RANG = b.comment("Chance de coup critique par rang (0.05 = 5 %)").defineInRange("chanceCritiqueParRang", 0.05, 0, 1);
        CRIT_BASE = b.comment("Multiplicateur d'un coup critique, puis bonus par rang de Coup fatal").defineInRange("degatsCritiques", 1.5, 1, 100);
        CRIT_DEGATS_PAR_RANG = b.defineInRange("degatsCritiquesParRang", 0.2, 0, 100);
        BUTIN_PAR_RANG = b.comment("Butin en plus par rang (0.1 = 10 %)").defineInRange("butinParRang", 0.1, 0, 10);
        DUREE_ELEMENT = b.comment("Secondes de feu, de gel ou de poison par coup, sans amelioration").defineInRange("dureeElement", 4.0, 0.5, 120);
        b.push("eveil");
        EVEIL_REQUIS = b.comment("PV de monstres a tuer pour remplir la jauge (zombie = 20)").defineInRange("jauge", 400, 1, 1000000);
        EVEIL_DUREE = b.comment("Duree en secondes, puis bonus par rang d'Eveil prolonge").defineInRange("duree", 10, 1, 600);
        EVEIL_PAR_RANG = b.defineInRange("dureeParRang", 2, 0, 600);
        EVEIL_DEGATS = b.comment("Part des degats de l'epee infligee par chaque coup des 9 lames").defineInRange("partDesDegats", 0.6, 0, 100);
        b.pop();
        b.pop().push("magie");
        RECHARGE_ECLAIR = b.comment("Recharges et durees en secondes").defineInRange("rechargeEclair", 12, 1, 3600);
        DEGATS_ECLAIR = b.defineInRange("degatsEclair", 6.0, 0, 1000);
        FRAPPES_ECLAIR = b.comment("Nombre de coups de foudre, repartis entre les ennemis proches de la cible").defineInRange("frappesEclair", 3, 1, 20);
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
