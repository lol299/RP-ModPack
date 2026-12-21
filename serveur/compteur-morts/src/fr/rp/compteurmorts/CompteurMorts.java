package fr.rp.compteurmorts;

import com.google.gson.*;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundTabListPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

/**
 * Compteur de morts dans le TAB. Cote serveur uniquement.
 * Les totaux viennent des statistiques vanilla (world/stats/*.json) : rien n'est compte en double
 * et les morts anterieures a l'installation sont reprises.
 * Compile directement avec les noms SRG (m_..., f_...) : voir compiler.sh.
 */
@Mod("compteurmorts")
public class CompteurMorts {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String OBJECTIF = "compteur_morts";
    private static final int EMPLACEMENT_TAB = 0;

    private final Map<UUID, Integer> morts = new HashMap<>();
    private final Map<UUID, String> noms = new HashMap<>();
    private Component derniereMort;
    private long derniereMortMs;
    private Path fichier;
    private String dernierEnvoi = "";

    public CompteurMorts() {
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void demarrage(ServerStartedEvent e) {
        MinecraftServer serveur = e.getServer();
        reinitialiser();
        Path stats = serveur.m_129843_(LevelResource.f_78175_);
        fichier = stats.resolveSibling("compteurmorts.json");
        lireStats(stats);
        lireFichier();
        LOG.info("[CompteurMorts] {} morts reprises pour {} joueurs", total(), morts.size());
    }

    @SubscribeEvent
    public void arret(ServerStoppedEvent e) {
        reinitialiser();
    }

    @SubscribeEvent
    public void connexion(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer j) {
            noms.put(j.m_20148_(), j.m_6302_());
            sauver();
            dernierEnvoi = ""; // force le renvoi au nouvel arrivant
        }
    }

    @SubscribeEvent
    public void deconnexion(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer j) morts.put(j.m_20148_(), mortsDe(j));
    }

    /** Priorite la plus basse : un autre mod a pu annuler la mort avant. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void mort(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer j)) return;
        derniereMort = j.m_21231_().m_19293_();
        derniereMortMs = System.currentTimeMillis();
        sauver();
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || fichier == null) return;
        MinecraftServer serveur = e.getServer();
        if (serveur.m_129921_() % 20 != 0) return;
        List<ServerPlayer> joueurs = serveur.m_6846_().m_11314_();
        if (joueurs.isEmpty()) return;

        Objective objectif = objectif(serveur.m_129896_());
        for (ServerPlayer j : joueurs) {
            int n = mortsDe(j);
            morts.put(j.m_20148_(), n);
            // n'envoie un paquet que si la valeur change
            serveur.m_129896_().m_83471_(j.m_6302_(), objectif).m_83402_(n);
        }

        Component haut = enTete();
        Component bas = pied(serveur);
        String contenu = Component.Serializer.m_130703_(haut) + Component.Serializer.m_130703_(bas);
        if (!contenu.equals(dernierEnvoi)) {
            dernierEnvoi = contenu;
            serveur.m_6846_().m_11268_(new ClientboundTabListPacket(haut, bas));
        }
    }

    // --- Affichage ---------------------------------------------------------

    private Component enTete() {
        return texte("\u2620 Morts sur le serveur : ", ChatFormatting.GRAY)
            .m_7220_(texte(String.valueOf(total()), ChatFormatting.RED));
    }

    private Component pied(MinecraftServer serveur) {
        MutableComponent c = Component.m_237113_("");
        boolean ligne = false;
        if (derniereMort != null) {
            c.m_7220_(texte("Derni\u00e8re mort : ", ChatFormatting.GRAY))
             .m_7220_(Component.m_237113_("").m_130940_(ChatFormatting.WHITE).m_7220_(derniereMort))
             .m_7220_(texte(" (" + ilYA(System.currentTimeMillis() - derniereMortMs) + ")", ChatFormatting.GRAY));
            ligne = true;
        }
        Map.Entry<UUID, Integer> record = morts.entrySet().stream()
            .filter(x -> x.getValue() > 0 && nom(serveur, x.getKey()) != null)
            .max(Map.Entry.<UUID, Integer>comparingByValue().thenComparing(Map.Entry.comparingByKey()))
            .orElse(null);
        if (record != null) {
            if (ligne) c.m_130946_("\n");
            c.m_7220_(texte("Record : ", ChatFormatting.GRAY))
             .m_7220_(texte(nom(serveur, record.getKey()), ChatFormatting.GOLD))
             .m_7220_(texte(" (" + record.getValue() + (record.getValue() > 1 ? " morts)" : " mort)"), ChatFormatting.GRAY));
        }
        return c;
    }

    private static MutableComponent texte(String s, ChatFormatting couleur) {
        return Component.m_237113_(s).m_130940_(couleur);
    }

    static String ilYA(long ms) {
        long min = Math.max(0, ms) / 60000;
        if (min < 1) return "\u00e0 l'instant";
        if (min < 60) return "il y a " + min + " min";
        if (min < 1440) return "il y a " + min / 60 + " h";
        return "il y a " + min / 1440 + " j";
    }

    private static Objective objectif(Scoreboard sb) {
        Objective o = sb.m_83477_(OBJECTIF);
        if (o == null) {
            o = sb.m_83436_(OBJECTIF, ObjectiveCriteria.f_83588_, Component.m_237113_("Morts"),
                ObjectiveCriteria.RenderType.INTEGER);
        }
        // ne remplace pas un objectif deja affiche dans le TAB par quelqu'un d'autre
        if (sb.m_83416_(EMPLACEMENT_TAB) == null) sb.m_7136_(EMPLACEMENT_TAB, o);
        return o;
    }

    // --- Donnees -----------------------------------------------------------

    private static int mortsDe(ServerPlayer j) {
        return j.m_8951_().m_13017_(Stats.f_12988_, Stats.f_12935_);
    }

    private int total() {
        return morts.values().stream().mapToInt(Integer::intValue).sum();
    }

    private String nom(MinecraftServer serveur, UUID id) {
        String n = noms.get(id);
        if (n == null && serveur.m_129927_() != null) {
            n = serveur.m_129927_().m_11002_(id).map(GameProfile::getName).orElse(null);
            if (n != null) noms.put(id, n);
        }
        return n;
    }

    private void reinitialiser() {
        morts.clear();
        noms.clear();
        derniereMort = null;
        derniereMortMs = 0;
        fichier = null;
        dernierEnvoi = "";
    }

    private void lireStats(Path dossier) {
        if (!Files.isDirectory(dossier)) return;
        try (Stream<Path> s = Files.list(dossier)) {
            for (Path p : (Iterable<Path>) s::iterator) {
                String f = p.getFileName().toString();
                if (!f.endsWith(".json")) continue;
                try {
                    UUID id = UUID.fromString(f.substring(0, f.length() - 5));
                    JsonObject custom = JsonParser.parseString(Files.readString(p)).getAsJsonObject()
                        .getAsJsonObject("stats").getAsJsonObject("minecraft:custom");
                    if (custom != null && custom.has("minecraft:deaths"))
                        morts.put(id, custom.get("minecraft:deaths").getAsInt());
                } catch (Exception ex) {
                    LOG.warn("[CompteurMorts] Statistiques illisibles : {}", f, ex);
                }
            }
        } catch (IOException ex) {
            LOG.error("[CompteurMorts] Lecture de {} impossible", dossier, ex);
        }
    }

    private void lireFichier() {
        if (!Files.exists(fichier)) return;
        try {
            JsonObject o = JsonParser.parseString(Files.readString(fichier)).getAsJsonObject();
            if (o.has("noms"))
                o.getAsJsonObject("noms").entrySet()
                    .forEach(x -> noms.put(UUID.fromString(x.getKey()), x.getValue().getAsString()));
            if (o.has("derniereMort")) {
                derniereMort = Component.Serializer.m_130691_(o.get("derniereMort"));
                derniereMortMs = o.get("derniereMortMs").getAsLong();
            }
        } catch (Exception ex) {
            LOG.warn("[CompteurMorts] {} illisible, ignore", fichier, ex);
        }
    }

    private void sauver() {
        if (fichier == null) return;
        JsonObject o = new JsonObject();
        JsonObject n = new JsonObject();
        noms.forEach((id, nom) -> n.addProperty(id.toString(), nom));
        o.add("noms", n);
        if (derniereMort != null) {
            o.add("derniereMort", Component.Serializer.m_130716_(derniereMort));
            o.addProperty("derniereMortMs", derniereMortMs);
        }
        try {
            Files.writeString(fichier, GSON.toJson(o));
        } catch (IOException ex) {
            LOG.error("[CompteurMorts] Ecriture de {} impossible", fichier, ex);
        }
    }
}
