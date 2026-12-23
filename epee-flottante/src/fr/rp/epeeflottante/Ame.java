package fr.rp.epeeflottante;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** L'identite de l'epee : son nom et ses souvenirs. */
public final class Ame {
    public static final int NOM_MAX = 24, JOURNAL_MAX = 60;

    public String nom = "";
    public int morts, eveils, naissance = -1;
    public float record;
    /** Cle de traduction du boss -> nombre de victoires. */
    public final Map<String, Integer> boss = new TreeMap<>();
    /** Du plus ancien au plus recent : jour (j), texte (t) ou %s remplace par le nom traduit (b). */
    public final List<CompoundTag> journal = new ArrayList<>();

    void noter(long jour, String texte, String cle) {
        CompoundTag t = new CompoundTag();
        t.putInt("j", (int) jour);
        t.putString("t", texte);
        if (cle != null) t.putString("b", cle);
        journal.add(t);
        // Le premier souvenir reste toujours
        if (journal.size() > JOURNAL_MAX) journal.remove(1);
    }

    public int bossVaincus() { return boss.values().stream().mapToInt(Integer::intValue).sum(); }

    CompoundTag ecrire(boolean complet) {
        CompoundTag t = new CompoundTag();
        t.putString("nom", nom);
        t.putInt("morts", morts);
        t.putInt("eveils", eveils);
        t.putInt("naissance", naissance);
        t.putFloat("record", record);
        CompoundTag b = new CompoundTag();
        boss.forEach(b::putInt);
        t.put("boss", b);
        if (complet) t.put("journal", journalNbt().getList("l", Tag.TAG_COMPOUND));
        return t;
    }

    CompoundTag journalNbt() {
        ListTag l = new ListTag();
        journal.forEach(x -> l.add(x.copy()));
        CompoundTag t = new CompoundTag();
        t.put("l", l);
        return t;
    }

    void lire(CompoundTag t) {
        nom = t.getString("nom");
        morts = t.getInt("morts");
        eveils = t.getInt("eveils");
        naissance = t.contains("naissance") ? t.getInt("naissance") : -1;
        record = t.getFloat("record");
        CompoundTag b = t.getCompound("boss");
        for (String k : b.getAllKeys()) boss.put(k, b.getInt(k));
        ListTag l = t.getList("journal", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) journal.add(l.getCompound(i));
    }

    /** Garde un nom court, sans code couleur ni caractere invisible. */
    static String nettoyer(String s) {
        String n = s.replaceAll("[\\p{C}§]", "").trim();
        return n.length() > NOM_MAX ? n.substring(0, NOM_MAX).trim() : n;
    }
}
