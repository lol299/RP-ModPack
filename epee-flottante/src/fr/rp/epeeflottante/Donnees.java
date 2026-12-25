package fr.rp.epeeflottante;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/** Progression et choix d'un joueur. Garde a la mort (PERSISTED_NBT_TAG). */
public final class Donnees {
    public static final int AUTO = 0, ASSISTANCE = 1, DEFENSE = 2, REPOS = 3;
    public static final int NB_FILTRES = 9, F_PASSIFS = 6, F_NEUTRES = 7, F_JOUEURS = 8;
    /** Tous les monstres hostiles, rien d'autre. */
    private static final int FILTRES_DEFAUT = (1 << F_PASSIFS) - 1;

    public int niveau, xp, kills, runes, attaque, magie, forme, element, eveil, mode, filtres = FILTRES_DEFAUT;
    public String skin = "";
    /** Un bit par relique : acquise, puis coupee par le joueur. */
    public int reliques, reliquesCoupees;
    public final Ame ame = new Ame();
    public final int[] ultimes = new int[Ultime.values().length];
    /** Un bit par pouvoir ultime coupe par le joueur. */
    public int ultimesCoupes;
    /** Ami choisi pour le lien, null si aucun. */
    public java.util.UUID ami;
    public String amiNom = "";
    /** Trainee des lames : couleur (0 = suit l'element, sinon arc-en-ciel) et particules. */
    public int couleur, effet;
    public static final int NB_COULEURS = 10;
    public static final String[] EFFETS = {"Étincelles", "Aucun", "Flammes", "Neige", "Pétales", "Notes", "Âmes", "Étoiles"};
    public static final int[] EFFETS_NIVEAU = {0, 0, 10, 15, 20, 30, 40, 50};

    public int rang(Ultime u) { return ultimes[u.ordinal()]; }

    public boolean actif(Ultime u) { return ultimesOuverts() && rang(u) > 0 && (ultimesCoupes & 1 << u.ordinal()) == 0; }

    public boolean ultimesOuverts() { return niveau >= Reglages.NIVEAU_ULTIME.get(); }

    /** Un point au niveau requis, puis un par niveau. */
    public int pointsUltimes() {
        int p = niveau - Reglages.NIVEAU_ULTIME.get() + 1;
        for (int r : ultimes) p -= r;
        return Math.max(0, p);
    }

    public boolean achetable(Ultime u) { return ultimesOuverts() && rang(u) < Ultime.RANG_MAX && pointsUltimes() > 0; }

    public double degatsUltime(Ultime u) { return (u == Ultime.EXPLOSION ? Reglages.DEGATS_EXPLOSION : Reglages.DEGATS_FOUDRE).get() * bonusNiveau(); }

    public double chanceParade() { return rang(Competence.PARADE) * Reglages.PARADE_PAR_RANG.get(); }

    public double bonusLien() { return rang(Competence.LIEN) * Reglages.LIEN_PAR_RANG.get(); }

    public boolean a(Relique r) { return (reliques & 1 << r.ordinal()) != 0; }

    public boolean active(Relique r) { return a(r) && (reliquesCoupees & 1 << r.ordinal()) == 0; }

    public boolean reliquesOuvertes() { return niveau >= Reglages.NIVEAU_RELIQUES.get() && a(Competence.EVEIL); }
    public final int[] rangs = new int[Competence.values().length];

    public final int[] ameliorations = new int[Amelioration.values().length];

    public int rang(Competence c) { return rangs[c.ordinal()]; }

    public boolean a(Competence c) { return rang(c) > 0; }

    public int pointsLibres() {
        // Les points sont repartis pour que le niveau maximum permette de tout avoir
        int p = Math.min(niveau, Reglages.NIVEAU_MAX.get()) * Competence.total() / Reglages.NIVEAU_MAX.get();
        for (Competence c : Competence.values()) p -= rang(c) * c.cout();
        // Un joueur qui a deja depense plus (ancien bareme) garde tout et attend de rattraper son retard
        return Math.max(0, p);
    }

    public boolean achetable(Competence c) {
        return rang(c) < c.rangMax && niveau >= c.niveauRequis() && (c.parent() == null || a(c.parent())) && pointsLibres() >= c.cout();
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

    /** Coups de foudre par eclair. */
    public int coupsEclair() { return Reglages.FRAPPES_ECLAIR.get() + rangMagie(1, 2); }

    /** Rang + 1 des crocs ou nombre de vex. */
    public int nombre(int magie) { return (magie == 3 ? 2 : 1) + rangMagie(magie, 2); }

    /** 1 = feu, 2 = glace, 3 = poison. */
    public Competence competenceElement(int e) { return Competence.values()[Competence.FEU.ordinal() + e - 1]; }

    public int rangElement(int e) { return rang(Competence.values()[Competence.FEU_PLUS.ordinal() + e - 1]); }

    /** Ticks pendant lesquels l'element agit. */
    public int dureeElement(int e) { return (int) (Reglages.DUREE_ELEMENT.get() * 20) + (e == 1 ? 40 * rangElement(1) : 0); }

    public boolean eveilPret() { return a(Competence.EVEIL) && eveil >= Reglages.EVEIL_REQUIS.get(); }

    public int dureeEveil() { return (Reglages.EVEIL_DUREE.get() + Reglages.EVEIL_PAR_RANG.get() * rang(Competence.EVEIL_PLUS)) * 20; }

    public int xpRequise() { return (niveau + 1) * Reglages.XP_PAR_NIVEAU.get(); }

    /** @return le nombre de niveaux gagnes */
    int gagner(int montant) {
        int avant = niveau;
        xp += montant;
        while (xp >= xpRequise()) {
            xp -= xpRequise();
            niveau++;
        }
        return niveau - avant;
    }

    void reinitialiser() {
        java.util.Arrays.fill(rangs, 0);
        java.util.Arrays.fill(ameliorations, 0);
        java.util.Arrays.fill(ultimes, 0);
        attaque = 0;
        element = 0;
        magie = 0;
    }

    public boolean filtre(int i) { return (filtres & 1 << i) != 0; }

    /** Chaque niveau au-dela de celui qui debloque tout renforce l'epee. */
    public double bonusNiveau() { return 1 + Math.max(0, niveau - Reglages.NIVEAU_MAX.get()) * Reglages.BONUS_NIVEAU.get(); }

    public double degats() { return (Reglages.DEGATS_BASE.get() + rang(Competence.DEGATS) * Reglages.DEGATS_PAR_RANG.get()) * bonusNiveau(); }

    public double chanceCritique() { return rang(Competence.CRIT_CHANCE) * Reglages.CRIT_PAR_RANG.get(); }

    public double degatsCritiques() { return Reglages.CRIT_BASE.get() + rang(Competence.CRIT_DEGATS) * Reglages.CRIT_DEGATS_PAR_RANG.get(); }

    public double butin() { return rang(Competence.BUTIN) * Reglages.BUTIN_PAR_RANG.get(); }

    /** Orientation des deux lames au repos : x, y, z en centimetres puis rotations en degres. */
    public static final int[] POSE_MIN = {-60, -40, -25, -180, -180, -180}, POSE_MAX = {60, 60, 60, 180, 180, 180};
    public final int[] pose = new int[12];
    /** La lame 2 suit la lame 1, en miroir. */
    public boolean miroir = true;

    void regler(int i, int valeur) { pose[i] = Math.max(POSE_MIN[i % 6], Math.min(POSE_MAX[i % 6], valeur)); }

    /** Reglage effectif des deux lames, miroir compris. */
    public java.util.List<Integer> poses() {
        java.util.List<Integer> l = new java.util.ArrayList<>();
        for (int i = 0; i < 12; i++) {
            int k = i % 6;
            l.add(i >= 6 && miroir ? (k == 0 || k >= 4 ? -pose[k] : pose[k]) : pose[i]);
        }
        return java.util.List.copyOf(l);
    }

    public int delai() {
        int base = Reglages.DELAI_BASE.get(), min = Math.min(base, Reglages.DELAI_MIN.get());
        return base - (base - min) * rang(Competence.CADENCE) / Competence.CADENCE.rangMax;
    }

    /** Sorts du mode en main, dans l'ordre de Maj + molette : magie * 2 + forme (crocs : 0 = zone, 1 = eventail). */
    public static final int[] SORTS = {2, 4, 5, 6};
    public static final String[] NOMS_SORTS = {"Éclair", "Crocs : zone", "Crocs : éventail", "Vex alliés"};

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

    public double degatsMain() { return (Reglages.DEGATS_MAIN.get() + rang(Competence.DEGATS) * Reglages.DEGATS_PAR_RANG.get()) * bonusNiveau(); }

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

    public CompoundTag ecrire() { return ecrire(true); }

    /** Sans le journal, trop long a renvoyer a chaque monstre tue. */
    CompoundTag ecrire(boolean complet) {
        CompoundTag t = new CompoundTag();
        t.putInt("reliques", reliques);
        t.putInt("reliquesCoupees", reliquesCoupees);
        t.put("ame", ame.ecrire(complet));
        t.putInt("niveau", niveau);
        t.putInt("xp", xp);
        t.putInt("kills", kills);
        t.putInt("attaque", attaque);
        t.putInt("magie", magie);
        t.putInt("mode", mode);
        t.putInt("forme", forme);
        t.putInt("element", element);
        t.putInt("eveil", eveil);
        t.putInt("filtres", filtres);
        t.putString("skin", skin);
        CompoundTag r = new CompoundTag();
        for (Competence c : Competence.values()) r.putInt(c.cle, rang(c));
        t.put("rangs", r);
        t.putInt("runes", runes);
        t.putIntArray("pose", pose.clone());
        t.putBoolean("deuxLibres", !miroir);
        CompoundTag am = new CompoundTag();
        for (Amelioration a : Amelioration.values()) am.putInt(a.cle, rang(a));
        t.put("ameliorations", am);
        CompoundTag ul = new CompoundTag();
        for (Ultime u : Ultime.values()) ul.putInt(u.cle, rang(u));
        t.put("ultimes", ul);
        t.putInt("ultimesCoupes", ultimesCoupes);
        if (ami != null) t.putUUID("ami", ami);
        t.putString("amiNom", amiNom);
        t.putInt("couleur", couleur);
        t.putInt("effet", effet);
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
        d.element = t.getInt("element");
        d.eveil = t.getInt("eveil");
        if (t.contains("filtres")) d.filtres = t.getInt("filtres");
        d.skin = t.getString("skin");
        CompoundTag r = t.getCompound("rangs");
        for (Competence c : Competence.values()) d.rangs[c.ordinal()] = Math.max(0, Math.min(c.rangMax, r.getInt(c.cle)));
        d.runes = t.getInt("runes");
        d.reliques = t.getInt("reliques");
        d.reliquesCoupees = t.getInt("reliquesCoupees");
        d.ame.lire(t.getCompound("ame"));
        int[] p = t.getIntArray("pose");
        for (int i = 0; i < 12 && i < p.length; i++) d.regler(i, p[i]);
        d.miroir = !t.getBoolean("deuxLibres");
        CompoundTag am = t.getCompound("ameliorations");
        for (Amelioration a : Amelioration.values()) d.ameliorations[a.ordinal()] = Math.max(0, Math.min(a.rangMax, am.getInt(a.cle)));
        CompoundTag ul = t.getCompound("ultimes");
        for (Ultime u : Ultime.values()) d.ultimes[u.ordinal()] = Math.max(0, Math.min(Ultime.RANG_MAX, ul.getInt(u.cle)));
        d.ultimesCoupes = t.getInt("ultimesCoupes");
        if (t.hasUUID("ami")) d.ami = t.getUUID("ami");
        d.amiNom = t.getString("amiNom");
        d.couleur = Math.floorMod(t.getInt("couleur"), NB_COULEURS);
        d.effet = Math.floorMod(t.getInt("effet"), EFFETS.length);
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
