package fr.rp.epeeflottante;

/** Pouvoirs du niveau 50, dans leur propre onglet. La cle est celle de la sauvegarde : ne pas la changer. */
public enum Ultime {
    EXPLOSION("explosion", "Réaction en chaîne", "Un coup sur deux déclenche une explosion, qui se propage ensuite d'un ennemi à l'autre. Elle ne casse aucun bloc."),
    FOUDRE("foudre", "Arc foudroyant", "Tes coups libèrent un arc électrique qui saute d'ennemi en ennemi, et revient sur eux s'ils sont peu nombreux.");

    public static final int RANG_MAX = 5;

    public final String cle, nom, description;

    Ultime(String cle, String nom, String description) {
        this.cle = cle;
        this.nom = nom;
        this.description = description;
    }
}
