package fr.rp.pontdiscord;

import com.google.gson.*;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

/**
 * Pont Discord : envoie le chat au bot (dossier serveur/bot-discord) et affiche les messages de Discord.
 * Cote serveur uniquement. Compile directement avec les noms SRG (m_..., f_...) : voir compiler.sh.
 */
@Mod("pontdiscord")
public class PontDiscord {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Pattern URL = Pattern.compile("https?://\\S+");

    private MinecraftServer serveur;
    private ScheduledExecutorService fil;
    private Connexion connexion;
    private Chimage chimage;

    public PontDiscord() {
        MinecraftForge.EVENT_BUS.register(this);
    }

    // --- Demarrage et arret --------------------------------------------------

    @SubscribeEvent
    public void demarre(ServerStartedEvent e) {
        if (!(e.getServer() instanceof DedicatedServer)) return; // rien a faire en solo
        serveur = e.getServer();
        chimage = new Chimage(LOG);
        connecter();
    }

    @SubscribeEvent
    public void arrete(ServerStoppingEvent e) {
        deconnecter();
        serveur = null;
    }

    private String connecter() {
        deconnecter();
        Config c;
        try {
            c = Config.charger(FMLPaths.CONFIGDIR.get().resolve("pontdiscord.json"));
        } catch (IOException ex) {
            LOG.error("Pont Discord : {}", ex.getMessage());
            return ex.getMessage();
        }
        if (c.cle.isEmpty()) {
            LOG.warn("Pont Discord : remplis \"cle\" dans config/pontdiscord.json puis tape /pontdiscord recharger");
            return "\"cle\" est vide dans config/pontdiscord.json";
        }
        AtomicInteger n = new AtomicInteger();
        ScheduledThreadPoolExecutor f = new ScheduledThreadPoolExecutor(4, r -> {
            Thread t = new Thread(r, "PontDiscord-" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
        f.setRemoveOnCancelPolicy(true);
        fil = f;
        connexion = new Connexion(c, f, this::recevoir, LOG);
        return null;
    }

    private void deconnecter() {
        if (connexion == null) return;
        connexion.fermer();
        ScheduledExecutorService f = fil;
        f.schedule(f::shutdownNow, 3, TimeUnit.SECONDS);
        connexion = null;
        fil = null;
    }

    // --- Commandes -----------------------------------------------------------

    @SubscribeEvent
    public void commandes(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.m_82127_("link").executes(c -> demander(c.getSource(), "lier")));
        e.getDispatcher().register(Commands.m_82127_("unlink").executes(c -> demander(c.getSource(), "delier")));
        e.getDispatcher().register(Commands.m_82127_("pontdiscord").requires(s -> s.m_6761_(3))
            .executes(c -> {
                boolean ok = connexion != null && connexion.connecte();
                dire(c.getSource(), ok ? "Connect\u00e9 au bot Discord." : "Pas connect\u00e9 au bot Discord.", ok);
                return ok ? 1 : 0;
            })
            .then(Commands.m_82127_("recharger").executes(c -> {
                if (serveur == null) return 0;
                String erreur = connecter();
                dire(c.getSource(), erreur == null ? "Configuration recharg\u00e9e, connexion en cours..." : erreur, erreur == null);
                return erreur == null ? 1 : 0;
            })));
    }

    private static void dire(CommandSourceStack s, String texte, boolean ok) {
        s.m_243053_(info(texte, ok ? ChatFormatting.GREEN : ChatFormatting.RED));
    }

    private int demander(CommandSourceStack s, String type) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer j = s.m_81375_();
        if (connexion == null || !connexion.connecte()) {
            dire(s, "Le bot Discord n'est pas disponible, r\u00e9essaie plus tard.", false);
            return 0;
        }
        connexion.envoyer(base(type, j));
        return 1;
    }

    private static MutableComponent info(String texte, ChatFormatting couleur) {
        return Component.m_237113_("[Discord] ").m_130940_(ChatFormatting.BLUE).m_7220_(Component.m_237113_(texte).m_130940_(couleur));
    }

    // --- Minecraft -> bot ----------------------------------------------------

    private static JsonObject base(String type, ServerPlayer j) {
        JsonObject o = new JsonObject();
        o.addProperty("type", type);
        o.addProperty("uuid", j.m_20148_().toString());
        o.addProperty("nom", j.m_36316_().getName());
        return o;
    }

    /** Dernier passage : un message annule par un autre mod (joueur non connecte, muet...) ne part pas sur Discord. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void chat(ServerChatEvent e) {
        Connexion c = connexion;
        ScheduledExecutorService f = fil;
        if (c == null || f == null || !c.connecte()) return;
        JsonObject o = base("chat", e.getPlayer());
        String skin = skin(e.getPlayer().m_36316_());
        if (skin != null) o.addProperty("skin", skin);

        String brut = e.getRawText();
        Matcher m = Chimage.BALISE.matcher(brut);
        Map<UUID, Boolean> images = new LinkedHashMap<>();
        if (chimage.actif()) {
            while (m.find()) {
                try {
                    images.put(UUID.fromString(m.group(1)), m.group(2) != null);
                } catch (IllegalArgumentException ex) {
                    // faux identifiant tape a la main
                }
            }
            brut = m.replaceAll("").trim();
        }
        o.addProperty("texte", brut);
        if (images.isEmpty()) {
            c.envoyer(o);
            return;
        }
        try {
            f.execute(() -> avecImages(c, o, images));
        } catch (RejectedExecutionException ex) {
            // arret en cours
        }
    }

    private void avecImages(Connexion c, JsonObject o, Map<UUID, Boolean> images) {
        try {
            JsonArray liste = new JsonArray();
            for (Map.Entry<UUID, Boolean> i : images.entrySet()) {
                byte[] b = chimage.lire(i.getKey());
                JsonObject io = new JsonObject();
                io.addProperty("spoiler", i.getValue());
                if (b != null) io.addProperty("donnees", Base64.getEncoder().encodeToString(b));
                liste.add(io);
            }
            o.add("images", liste);
            c.envoyer(o);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Identifiant de la texture du skin (pas le pseudo), pour afficher la tete des joueurs non lies. */
    private static String skin(GameProfile p) {
        try {
            for (Property t : p.getProperties().get("textures")) {
                String json = new String(Base64.getDecoder().decode(t.getValue()), StandardCharsets.UTF_8);
                String url = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("textures").getAsJsonObject("SKIN").get("url").getAsString();
                return url.substring(url.lastIndexOf('/') + 1);
            }
        } catch (RuntimeException e) {
            // skin absent ou illisible
        }
        return null;
    }

    // --- Bot -> Minecraft ----------------------------------------------------

    private void recevoir(JsonObject o) {
        MinecraftServer s = serveur;
        if (s == null) return;
        switch (o.get("type").getAsString()) {
            case "chat" -> chatDiscord(s, o);
            case "info" -> prevenir(s, o, info(o.get("texte").getAsString(), ChatFormatting.GREEN));
            case "code" -> {
                String code = o.get("code").getAsString();
                MutableComponent lien = Component.m_237113_("/link " + code).m_130938_(st -> st.m_131140_(ChatFormatting.AQUA)
                    .m_131142_(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, "/link " + code))
                    .m_131144_(new HoverEvent(HoverEvent.Action.f_130831_, Component.m_237113_("Cliquer pour copier"))));
                prevenir(s, o, info("Tape ", ChatFormatting.WHITE).m_7220_(lien)
                    .m_7220_(Component.m_237113_(" sur Discord (valable " + o.get("minutes").getAsInt() + " min).")));
            }
            default -> { }
        }
    }

    private static void prevenir(MinecraftServer s, JsonObject o, Component message) {
        UUID id = UUID.fromString(o.get("uuid").getAsString());
        s.execute(() -> {
            ServerPlayer j = s.m_6846_().m_11259_(id);
            if (j != null) j.m_213846_(message);
        });
    }

    private void chatDiscord(MinecraftServer s, JsonObject o) {
        String auteur = o.get("auteur").getAsString().replace("[Chimage:", "[chimage "), texte = o.get("texte").getAsString();
        MutableComponent ligne = Component.m_237113_("[Discord] ").m_130940_(ChatFormatting.BLUE)
            .m_7220_(Component.m_237113_("<" + auteur + "> ").m_130940_(ChatFormatting.WHITE));
        boolean aDuTexte = !texte.isEmpty();
        // Sans cela, un membre de Discord pourrait ecrire lui-meme une balise d'image.
        ajouterTexte(ligne, texte.replace("[Chimage:", "[chimage "));
        for (JsonElement f : o.getAsJsonArray("fichiers")) {
            ajouterLien(ligne, f.getAsJsonObject());
            aDuTexte = true;
        }
        Map<UUID, String> images = new LinkedHashMap<>();
        for (JsonElement e : o.getAsJsonArray("images")) {
            JsonObject i = e.getAsJsonObject();
            JsonElement d = i.get("donnees");
            UUID id = d == null || d.isJsonNull() ? null : chimage.deposer(Base64.getDecoder().decode(d.getAsString()), fil);
            if (id != null) {
                images.put(id, "[Chimage:" + id + (i.get("spoiler").getAsBoolean() ? ":SPOILER" : "") + "]");
            } else {
                ajouterLien(ligne, i);
                aDuTexte = true;
            }
        }
        boolean avecLigne = aDuTexte;
        s.execute(() -> {
            if (avecLigne) s.m_6846_().m_240416_(ligne, false);
            // Chimage reconstruit la ligne en texte brut : les couleurs passent par des codes \u00a7, une image par ligne.
            images.forEach((id, balise) -> {
                if (chimage.annoncer(s, id)) {
                    s.m_6846_().m_240416_(Component.m_237113_("\u00a79[Discord] \u00a7f<" + auteur + "> " + balise), false);
                }
            });
        });
    }

    private static void ajouterTexte(MutableComponent ligne, String texte) {
        Matcher m = URL.matcher(texte);
        int fin = 0;
        while (m.find()) {
            ligne.m_7220_(Component.m_237113_(texte.substring(fin, m.start())).m_130940_(ChatFormatting.WHITE));
            ligne.m_7220_(lien(m.group(), m.group()));
            fin = m.end();
        }
        ligne.m_7220_(Component.m_237113_(texte.substring(fin)).m_130940_(ChatFormatting.WHITE));
    }

    private static void ajouterLien(MutableComponent ligne, JsonObject f) {
        ligne.m_130946_(" ").m_7220_(lien("[" + f.get("nom").getAsString() + "]", f.get("lien").getAsString()));
    }

    private static Component lien(String texte, String url) {
        return Component.m_237113_(texte).m_130938_(s -> s.m_131152_(ChatFormatting.AQUA, ChatFormatting.UNDERLINE)
            .m_131142_(new ClickEvent(ClickEvent.Action.OPEN_URL, url)));
    }
}
