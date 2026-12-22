package fr.rp.epeeflottante;

import net.minecraftforge.common.ForgeConfigSpec;

/** Le tableau des competences. L'ordre est celui de la sauvegarde reseau, la cle celui du disque. */
public enum Competence {
    DEGATS("degats", 0, 5, 1, 1, "Tranchant", "Augmente les dégâts de l'épée."),
    CADENCE("cadence", 0, 5, 1, 1, "Cadence", "L'épée attaque plus souvent."),
    SECONDE("seconde_epee", 0, 1, 5, 20, "Seconde épée", "Une deuxième lame t'accompagne. Elle frappe à demi-dégâts."),
    VITESSE("deplacement", 1, 3, 1, 1, "Pas du vent", "Tu te déplaces plus vite quand l'épée est équipée."),
    PORTEE("portee", 1, 3, 1, 5, "Portée", "L'épée va chercher ses cibles plus loin."),
    TIR("tir", 2, 1, 3, 5, "Lame projetée", "Nouvelle attaque : tire une lame à distance. Portée x1,5 mais dégâts réduits de 20 %."),
    TOURNOIEMENT("tournoiement", 2, 1, 3, 10, "Tournoiement", "Nouvelle attaque : frappe tous les ennemis autour de la cible, dégâts réduits de 30 %."),
    RICOCHET("ricochet", 2, 1, 4, 15, "Ricochet", "Nouvelle attaque : la lame bondit d'un monstre à l'autre sans revenir, jusqu'à ce que tout soit mort. Dégâts réduits de 30 %."),
    ECLAIR("eclair", 3, 1, 4, 10, "Éclair", "Magie : la foudre s'abat plusieurs fois de suite au même endroit, sans incendie."),
    CROCS("crocs", 3, 1, 4, 15, "Crocs", "Magie : une onde de crocs remplit une grande zone tout autour de toi."),
    VEX("vex", 3, 1, 5, 20, "Vex alliés", "Magie : invoque deux vex qui combattent pour toi.");

    public static final String[] BRANCHES = {"Lame", "Vent", "Attaques", "Magie"};

    public final String cle, nom, description;
    public final int branche, rangMax;
    private final int coutDefaut, niveauDefaut;
    private ForgeConfigSpec.IntValue cout, niveau;

    Competence(String cle, int branche, int rangMax, int cout, int niveau, String nom, String description) {
        this.cle = cle;
        this.branche = branche;
        this.rangMax = rangMax;
        this.coutDefaut = cout;
        this.niveauDefaut = niveau;
        this.nom = nom;
        this.description = description;
    }

    void config(ForgeConfigSpec.Builder b) {
        b.push(cle);
        cout = b.comment("Points par rang").defineInRange("cout", coutDefaut, 0, 1000);
        niveau = b.comment("Niveau de l'epee requis").defineInRange("niveauRequis", niveauDefaut, 0, 1000);
        b.pop();
    }

    /** Points pour tout debloquer. */
    public static int total() {
        int t = 0;
        for (Competence c : values()) t += c.cout() * c.rangMax;
        return t;
    }

    public int cout() { return cout.get(); }

    public int niveauRequis() { return niveau.get(); }
}
