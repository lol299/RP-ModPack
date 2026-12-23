package fr.rp.epeeflottante;

import java.util.function.Supplier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Pouvoirs de boss : un objet rare contre un pouvoir definitif, tous cumulables et desactivables. */
public enum Relique {
    WITHER(() -> Items.NETHER_STAR, 82, -168, "Cœur du Wither", "Certains coups flétrissent la cible et te rendent un peu de vie.", "le cœur du Wither"),
    DRAGON(() -> Items.DRAGON_HEAD, 96, -213, "Souffle du dragon", "Tes coups laissent parfois un nuage de souffle qui ronge les ennemis.", "le souffle du dragon"),
    GARDIEN(() -> Items.SCULK_CATALYST, 82, -258, "Cri du Gardien", "Tes coups libèrent parfois une onde sonique qui traverse les ennemis et leurs armures.", "le cri du Gardien des profondeurs");

    private final Supplier<Item> objet;
    public final float x, y;
    public final String nom, description, journal;

    Relique(Supplier<Item> objet, float x, float y, String nom, String description, String journal) {
        this.objet = objet;
        this.x = x;
        this.y = y;
        this.nom = nom;
        this.description = description;
        this.journal = journal;
    }

    public Item objet() { return objet.get(); }
}
