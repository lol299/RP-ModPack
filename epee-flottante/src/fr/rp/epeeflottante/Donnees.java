package fr.rp.epeeflottante;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/** Progression et choix d'un joueur. Garde a la mort (PERSISTED_NBT_TAG). */
public final class Donnees {
    public static final int AUTO = 0, ASSISTANCE = 1, DEFENSE = 2, REPOS = 3;
    public static final int NB_FILTRES = 7, F_ANIMAUX = 6;
    /** Tout sauf les animaux. */
    private static final int FILTRES_DEFAUT = (1 << F_ANIMAUX) - 1;

    public int niveau, xp, kills, runes, attaque, magie, forme, mode, filtres = FILTRES_DEFAUT;
    public String skin = "";
    public final int[] rangs = new int[Competence.values().length];

    public final int[] ameliorations = new int[Amelioration.values().length];

    public int rang(Competence c) { return rangs[c.ordinal()]; }

    public boolean a(Competence c) { return rang(c) > 0; }

    public int pointsLibres() {
        // Les points sont repartis pour que le niveau maximum permette de tout avoir
        int p = Math.min(niveau, Reglages.NIVEAU_MAX.get()) * Competence.total() / Reglages.NIVEAU_MAX.get();
        for (Competence c : Competence.values()) p -= rang(c) * c.cout();
        return p;
    }

    public boolean achetable(Competence c) {
        return rang(c) < c.rangMax && niveau >= c.niveauRequis() && pointsLibres() >= c.cout();
    }

    public int rang(Amelioration a) { return ameliorations[a.ordinal()]; }

    public int runesLibres() {
        int r = runes;
        for (Amelioration a : Amelioration.values()) r -= rang(a) * a.cout();
        return r;
    }

    public boolean achetable(Amelioration a) { return rang(a) < a.rangMax && a(a.magie) && runesLibres() >= a.cout(); }

    private int rangMagie(int magie, int type) { return rang(Amelioration.de(magie, type)); }

    /** Recharge en ticks de la magie 1, 2 ou 3. */
    public int recharge(int magie) {
        int s = (magie == 1 ? Reglages.RECHARGE_ECLAIR : magie == 2 ? Reglages.RECHARGE_CROCS : Reglages.RECHARGE_VEX).get();
        return Math.max(20, s * 20 * (100 - rangMagie(magie, 0) * Reglages.REDUCTION_RECHARGE.get()) / 100);
    }

    /** Degats ajoutes par les runes. */
    public double puissance(int magie) { return rangMagie(magie, 1) * Reglages.PUISSANCE_PAR_RANG.get(); }

    /** Rayon de la zone de crocs, en blocs. */
    public double rayonCrocs() { return 6.5 + 1.5 * rangMagie(2, 2); }

    /** Cibles de l'eclair, rang + 1 des crocs ou nombre de vex. */
    public int nombre(int magie) { return (magie == 3 ? 2 : 1) + rangMagie(magie, 2); }

    public int xpRequise() { return (niveau + 1) * Reglages.XP_PAR_NIVEAU.get(); }

    public boolean auMax() { return niveau >= Reglages.NIVEAU_MAX.get(); }

    /** @return le nombre de niveaux gagnes */
    int gagner(int montant) {
        int avant = niveau;
        if (!auMax()) xp += montant;
        while (!auMax() && xp >= xpRequise()) {
            xp -= xpRequise();
            niveau++;
        }
        if (auMax()) xp = 0;
        return niveau - avant;
    }

    void reinitialiser() {
        java.util.Arrays.fill(rangs, 0);
        java.util.Arrays.fill(ameliorations, 0);
        attaque = 0;
        magie = 0;
    }

    public boolean filtre(int i) { return (filtres & 1 << i) != 0; }

    public double degats() { return Reglages.DEGATS_BASE.get() + rang(Competence.DEGATS) * Reglages.DEGATS_PAR_RANG.get(); }

    public int delai() {
        int base = Reglages.DELAI_BASE.get(), min = Math.min(base, Reglages.DELAI_MIN.get());
        return base - (base - min) * rang(Competence.CADENCE) / Competence.CADENCE.rangMax;
    }

    /** Sorts du mode en main, dans l'ordre de Maj + molette : magie * 2 + forme (crocs : 0 = zone, 1 = ligne). */
    public static final int[] SORTS = {2, 4, 5, 6};
    public static final String[] NOMS_SORTS = {"Éclair", "Crocs : zone", "Crocs : ligne droite", "Vex alliés"};

    /** Position du sort choisi dans SORTS, -1 si aucun. */
    public int sort() {
        for (int i = 0; i < SORTS.length; i++) if (SORTS[i] == magie * 2 + (magie == 2 ? forme : 0)) return i;
        return -1;
    }

    public boolean sortConnu(int i) { return a(Competence.values()[Competence.ECLAIR.ordinal() + SORTS[i] / 2 - 1]); }

    public void choisirSort(int i) {
        magie = SORTS[i] / 2;
        if (magie == 2) forme = SORTS[i] % 2;
    }

    public double degatsMain() { return Reglages.DEGATS_MAIN.get() + rang(Competence.DEGATS) * Reglages.DEGATS_PAR_RANG.get(); }

    public double vitesseMain() {
        double base = Reglages.VITESSE_MAIN.get();
        return base + (Math.max(base, Reglages.VITESSE_MAIN_MAX.get()) - base) * rang(Competence.CADENCE) / Competence.CADENCE.rangMax;
    }

    public double allonge() { return rang(Competence.PORTEE) * Reglages.ALLONGE_PAR_RANG.get(); }

    /** Ticks entre deux coups d'une lame avec l'attaque choisie. */
    public int intervalle() { return attaque == 3 ? delai() / 2 : delai(); }

    public double facteurDegats() { return attaque == 1 ? 0.8 : attaque >= 2 ? 0.7 : 1; }

    /** Portee sans le bonus de la lame projetee. */
    public double portee() {
        double base = Reglages.PORTEE_BASE.get(), max = Math.max(base, Reglages.PORTEE_MAX.get());
        return base + (max - base) * rang(Competence.PORTEE) / Competence.PORTEE.rangMax;
    }

    public double porteeAttaque() { return attaque == 1 ? portee() * 1.5 : portee(); }

    public double vitesse() { return rang(Competence.VITESSE) * Reglages.VITESSE_PAR_RANG.get(); }

    public CompoundTag ecrire() {
        CompoundTag t = new CompoundTag();
        t.putInt("niveau", niveau);
        t.putInt("xp", xp);
        t.putInt("kills", kills);
        t.putInt("attaque", attaque);
        t.putInt("magie", magie);
        t.putInt("mode", mode);
        t.putInt("forme", forme);
        t.putInt("filtres", filtres);
        t.putString("skin", skin);
        CompoundTag r = new CompoundTag();
        for (Competence c : Competence.values()) r.putInt(c.cle, rang(c));
        t.put("rangs", r);
        t.putInt("runes", runes);
        CompoundTag am = new CompoundTag();
        for (Amelioration a : Amelioration.values()) am.putInt(a.cle, rang(a));
        t.put("ameliorations", am);
        return t;
    }

    public static Donnees lire(CompoundTag t) {
        Donnees d = new Donnees();
        d.niveau = t.getInt("niveau");
        d.xp = t.getInt("xp");
        d.kills = t.getInt("kills");
        d.attaque = t.getInt("attaque");
        d.magie = t.getInt("magie");
        d.mode = t.getInt("mode");
        d.forme = t.getInt("forme");
        if (t.contains("filtres")) d.filtres = t.getInt("filtres");
        d.skin = t.getString("skin");
        CompoundTag r = t.getCompound("rangs");
        for (Competence c : Competence.values()) d.rangs[c.ordinal()] = Math.max(0, Math.min(c.rangMax, r.getInt(c.cle)));
        d.runes = t.getInt("runes");
        CompoundTag am = t.getCompound("ameliorations");
        for (Amelioration a : Amelioration.values()) d.ameliorations[a.ordinal()] = Math.max(0, Math.min(a.rangMax, am.getInt(a.cle)));
        return d;
    }

    static Donnees charger(Player j) {
        return lire(j.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(EpeeFlottante.ID));
    }

    void sauver(Player j) {
        CompoundTag racine = j.getPersistentData();
        CompoundTag garde = racine.getCompound(Player.PERSISTED_NBT_TAG);
        garde.put(EpeeFlottante.ID, ecrire());
        racine.put(Player.PERSISTED_NBT_TAG, garde);
    }
}
