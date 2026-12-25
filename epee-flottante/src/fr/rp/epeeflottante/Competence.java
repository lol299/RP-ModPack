package fr.rp.epeeflottante;

import net.minecraftforge.common.ForgeConfigSpec;

/** L'arbre des competences. La cle est celle de la sauvegarde : ne pas la changer, l'ordre et la place sont libres. */
public enum Competence {
    DEGATS("degats", 0, 5, 1, 1, 90, 0, null, "Tranchant", "Augmente les dégâts de l'épée."),
    CADENCE("cadence", 0, 5, 1, 1, 138, -28, "DEGATS", "Cadence", "L'épée attaque plus souvent."),
    SECONDE("seconde_epee", 0, 1, 5, 20, 138, 28, "DEGATS", "Seconde épée", "Une deuxième lame t'accompagne. Elle frappe à demi-dégâts."),
    VITESSE("deplacement", 1, 3, 1, 1, 95, 0, null, "Pas du vent", "Tu te déplaces plus vite quand l'épée est équipée."),
    PORTEE("portee", 1, 3, 1, 5, 148, 0, "VITESSE", "Portée", "L'épée va chercher ses cibles plus loin."),
    TIR("tir", 2, 1, 3, 5, 95, 0, null, "Lame projetée", "Nouvelle attaque : tire une lame à distance. Portée x1,5 mais dégâts réduits de 20 %."),
    TOURNOIEMENT("tournoiement", 2, 1, 3, 10, 148, -26, "TIR", "Tournoiement", "Nouvelle attaque : frappe tous les ennemis autour de la cible, dégâts réduits de 30 %."),
    RICOCHET("ricochet", 2, 1, 4, 15, 148, 26, "TIR", "Ricochet", "Nouvelle attaque : la lame bondit d'un monstre à l'autre sans revenir, jusqu'à ce que tout soit mort. Dégâts réduits de 30 %."),
    ECLAIR("eclair", 3, 1, 4, 10, 110, -110, null, "Éclair", "Magie : plusieurs coups de foudre, répartis entre la cible et les ennemis proches, sans incendie."),
    CROCS("crocs", 3, 1, 4, 15, 112, 0, null, "Crocs", "Magie : une onde de crocs remplit une grande zone tout autour de toi."),
    VEX("vex", 3, 1, 5, 20, 110, 110, null, "Vex alliés", "Magie : invoque des vex qui combattent pour toi."),
    FEU("feu", 4, 1, 3, 5, 105, -18, null, "Feu", "Élément : les coups de l'épée enflamment."),
    GLACE("glace", 4, 1, 3, 10, 105, 30, null, "Glace", "Élément : les coups de l'épée gèlent et ralentissent."),
    POISON("poison", 4, 1, 3, 10, 105, 78, null, "Poison", "Élément : les coups de l'épée empoisonnent. Ceux qui y sont immunisés (morts-vivants, araignées) se flétrissent."),
    FEU_PLUS("feu_plus", 4, 2, 1, 15, 157, -10, "FEU", "Brasier", "Le feu brûle plus longtemps."),
    GLACE_PLUS("glace_plus", 4, 2, 1, 15, 157, 38, "GLACE", "Grand froid", "Le gel ralentit davantage."),
    POISON_PLUS("poison_plus", 4, 2, 1, 15, 157, 86, "POISON", "Venin", "Le poison ronge plus vite."),
    EVEIL("eveil", 0, 1, 5, 50, 188, 28, "SECONDE", "Éveil", "Tuer des monstres remplit une jauge. Pleine, Maj + ² appelle 7 lames de plus : les 9 bondissent sans relâche d'un ennemi à l'autre, et tournent autour de toi quand il n'y en a plus."),
    EVEIL_PLUS("eveil_plus", 0, 3, 1, 50, 236, 28, "EVEIL", "Éveil prolongé", "Les 9 lames restent plus longtemps."),
    CRIT_CHANCE("crit_chance", 0, 5, 1, 10, 188, -28, "CADENCE", "Œil vif", "Taux critique : l'épée et ses sorts ont une chance de porter un coup critique."),
    CRIT_DEGATS("crit_degats", 0, 5, 1, 15, 236, -28, "CRIT_CHANCE", "Coup fatal", "Dégâts critiques : tes coups critiques font encore plus mal."),
    BUTIN("butin", 1, 5, 1, 10, 142, 46, "VITESSE", "Pilleur", "Les créatures tuées laissent plus de butin. Ni les boss, ni l'équipement ne comptent."),
    PARADE("parade", 1, 5, 1, 10, 160, -42, "VITESSE", "Parade", "L'épée dans ton dos bloque parfois un coup ou un projectile à ta place."),
    LIEN("lien", 1, 3, 1, 15, 200, 0, "PORTEE", "Lien", "Lie ton épée à celle d'un ami (onglet Cibles). Côte à côte, vos épées visent la même cible et frappent plus fort.");

    /** Direction de chaque branche autour du pentagone, en degres (0 = droite, sens horaire). */
    public static final int[] ANGLES = {-90, 198, -18, 54, 126};
    public static final String[] BRANCHES = {"Lame", "Vent", "Attaques", "Magie", "Éléments"};

    public final String cle, nom, description;
    public final int branche, rangMax;
    /** Place dans l'arbre, par rapport au centre. */
    public final float x, y;
    private final String parent;
    private final int coutDefaut, niveauDefaut;
    private ForgeConfigSpec.IntValue cout, niveau;

    Competence(String cle, int branche, int rangMax, int cout, int niveau, int distance, int ecart, String parent, String nom, String description) {
        this.cle = cle;
        this.parent = parent;
        this.x = placeX(branche, distance, ecart);
        this.y = placeY(branche, distance, ecart);
        this.branche = branche;
        this.rangMax = rangMax;
        this.coutDefaut = cout;
        this.niveauDefaut = niveau;
        this.nom = nom;
        this.description = description;
    }

    static float placeX(int branche, int d, int e) {
        double a = Math.toRadians(new int[]{-90, 198, -18, 54, 126}[branche]);
        return (float) (Math.cos(a) * d - Math.sin(a) * e);
    }

    static float placeY(int branche, int d, int e) {
        double a = Math.toRadians(new int[]{-90, 198, -18, 54, 126}[branche]);
        return (float) (Math.sin(a) * d + Math.cos(a) * e);
    }

    /** Competence a posseder avant celle-ci, ou null. */
    public Competence parent() { return parent == null ? null : valueOf(parent); }

    void config(ForgeConfigSpec.Builder b) {
        b.push(cle);
        cout = b.comment("Points par rang").defineInRange("cout", coutDefaut, 0, 1000);
        // Nom different pour l'Eveil : les mondes deja crees gardaient sinon l'ancien niveau 25
        niveau = b.comment("Niveau de l'epee requis").defineInRange(name().startsWith("EVEIL") ? "niveauMinimum" : "niveauRequis", niveauDefaut, 0, 1000);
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
