package fr.rp.epeeflottante;

import net.minecraftforge.common.ForgeConfigSpec;

/** Les noeuds a runes de l'arbre : trois ameliorations par magie, payees en runes d'eveil et non en points. */
public enum Amelioration {
    ECLAIR_RECHARGE("eclair_recharge", Competence.ECLAIR, 3, 1, "Orage vif", "L'éclair se recharge plus vite."),
    ECLAIR_PUISSANCE("eclair_puissance", Competence.ECLAIR, 3, 1, "Haute tension", "L'éclair fait plus de dégâts."),
    ECLAIR_NOMBRE("eclair_nombre", Competence.ECLAIR, 2, 2, "Foudre en chaîne", "Un coup de foudre de plus par éclair."),
    CROCS_RECHARGE("crocs_recharge", Competence.CROCS, 3, 1, "Faim", "Les crocs se rechargent plus vite."),
    CROCS_PUISSANCE("crocs_puissance", Competence.CROCS, 3, 1, "Morsure", "Chaque croc fait plus de dégâts."),
    CROCS_NOMBRE("crocs_nombre", Competence.CROCS, 2, 2, "Mâchoires", "La zone de crocs est plus grande."),
    VEX_RECHARGE("vex_recharge", Competence.VEX, 3, 1, "Rappel", "Les vex reviennent plus vite."),
    VEX_PUISSANCE("vex_puissance", Competence.VEX, 3, 1, "Lames spectrales", "Les vex font plus de dégâts."),
    VEX_NOMBRE("vex_nombre", Competence.VEX, 2, 2, "Nuée", "Un vex allié de plus.");

    public final String cle, nom, description;
    public final Competence magie;
    /** Place dans l'arbre : un eventail au bout de la branche Magie. */
    public final float x, y;
    public final int rangMax;
    private final int coutDefaut;
    private ForgeConfigSpec.IntValue cout;

    Amelioration(String cle, Competence magie, int rangMax, int cout, String nom, String description) {
        this.cle = cle;
        this.x = Competence.placeX(3, 172, (ordinal() - 4) * 43);
        this.y = Competence.placeY(3, 172, (ordinal() - 4) * 43);
        this.magie = magie;
        this.rangMax = rangMax;
        this.coutDefaut = cout;
        this.nom = nom;
        this.description = description;
    }

    void config(ForgeConfigSpec.Builder b) { cout = b.defineInRange(cle, coutDefaut, 0, 1000); }

    public int cout() { return cout.get(); }

    /** Nombre de runes pour tout debloquer. */
    public static int total() {
        int t = 0;
        for (Amelioration a : values()) t += a.cout() * a.rangMax;
        return t;
    }

    /** Magie 1 a 3, type 0 = recharge, 1 = puissance, 2 = nombre. */
    public static Amelioration de(int magie, int type) { return values()[(magie - 1) * 3 + type]; }
}
