package fr.rp.pontdiscord;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraftforge.fml.ModList;
import org.slf4j.Logger;

/**
 * Lien avec le mod ChatImage (facultatif, appele par reflexion). Une image est ecrite [[CICode,url=...]] dans le chat.
 * Lien web : chaque joueur la telecharge lui-meme. Fichier local : le joueur l'envoie dans la memoire du serveur.
 */
class ChatImage {
    record Image(String url, boolean spoiler) {
        boolean web() {
            return url.startsWith("https://") || url.startsWith("http://");
        }
    }

    // La 2e forme est un chemin de fichier tape seul : ChatImage l'affiche aussi, et il ne doit pas partir sur Discord.
    private static final Pattern BALISE = Pattern.compile("\\[\\[CICode,(.*?)\\]\\]|file:///\\S*\\.(?:bmp|png|jpe?g|gif|ico)");
    private static final Pattern EXTENSION = Pattern.compile("\\.(?=(?:bmp|png|jpe?g|gif|ico))", Pattern.CASE_INSENSITIVE);
    private static final int TAILLE_MAX = 14 * 1024 * 1024; // en base64, soit la limite de 10 Mo de Discord
    private static final String VIDE = "\u200c"; // caractere invisible, de largeur nulle dans Minecraft

    private final Logger log;
    private boolean actif = ModList.get().isLoaded("chatimage");

    ChatImage(Logger log) {
        this.log = log;
    }

    boolean actif() {
        return actif;
    }

    /** Range dans "images" les fichiers envoyes par le joueur et rend le texte, ou les images du web restent en lien. */
    static String extraire(String texte, List<Image> images) {
        Matcher m = BALISE.matcher(texte);
        StringBuilder b = new StringBuilder();
        while (m.find()) {
            Image i = m.group(1) == null ? new Image(m.group(), false) : lireBalise(m.group(1));
            String reste = "";
            if (i.web()) reste = i.spoiler() ? "||" + i.url() + "||" : i.url();
            else images.add(i);
            m.appendReplacement(b, Matcher.quoteReplacement(reste));
        }
        return m.appendTail(b).toString().trim();
    }

    private static Image lireBalise(String contenu) {
        String url = "";
        boolean spoiler = false;
        for (String morceau : contenu.split(",")) {
            String[] kv = morceau.split("=", 2);
            if (kv.length < 2) continue;
            if (kv[0].trim().equals("url")) url = kv[1].trim();
            else if (kv[0].trim().equals("nsfw")) spoiler = Boolean.parseBoolean(kv[1].trim());
        }
        return new Image(url, spoiler);
    }

    /** Attend que le joueur ait fini d'envoyer le fichier, puis le rend en base64. null s'il n'arrive jamais. */
    String lire(Image image) throws InterruptedException {
        if (!actif) return null;
        String voulu = chemin(image.url(), true);
        for (int essai = 0; essai < 80; essai++) { // 20 s au plus
            try {
                Object cache = Class.forName("io.github.kituin.ChatImageCode.ServerStorage").getField("SERVER_BLOCK_CACHE").get(null);
                Map<?, ?> blocs = (Map<?, ?>) cache.getClass().getField("blockCache").get(cache);
                for (Object cle : new ArrayList<>(blocs.keySet())) {
                    if (!(cle instanceof String s) || !chemin(s, false).equals(voulu)) continue;
                    String b64 = (String) cache.getClass().getMethod("getImage", String.class).invoke(cache, s);
                    if (b64 != null) return b64.length() > TAILLE_MAX ? null : b64;
                }
            } catch (java.lang.reflect.InvocationTargetException | RuntimeException e) {
                // memoire modifiee pendant la lecture (elle n'est pas protegee) : on reessaie
            } catch (ReflectiveOperationException | LinkageError e) {
                actif = false;
                log.error("Pont Discord : cette version de ChatImage n'est pas compatible, les fichiers des joueurs n'iront pas sur Discord", e);
                return null;
            }
            Thread.sleep(250);
        }
        return null;
    }

    /** Meme ecriture pour l'adresse du chat (file:///C:/a%20b.png) et le chemin recu par le serveur (C:\a b.png). */
    static String chemin(String s, boolean adresse) {
        if (adresse) {
            if (s.startsWith("file:")) s = s.substring(5);
            try {
                s = URLDecoder.decode(s.replace("+", "%2B"), StandardCharsets.UTF_8);
            } catch (IllegalArgumentException e) {
                // "%" isole dans le nom : on garde tel quel
            }
        }
        s = s.replace('\\', '/');
        int i = 0;
        while (i < s.length() && s.charAt(i) == '/') i++;
        return s.substring(i);
    }

    static String balise(String url, boolean spoiler) {
        return "[[CICode" + (spoiler ? ",nsfw=true" : "") + ",url=" + url.replace(",", "%2C").replace("[", "%5B").replace("]", "%5D") + "]]";
    }

    /**
     * ChatImage charge toute adresse d'image vue dans le chat. Sans ceci, un membre de Discord pourrait faire visiter
     * n'importe quel site aux joueurs (et voir leur IP), et un nom de fichier s'afficherait comme une image cassee.
     */
    static String neutre(String s) {
        return EXTENSION.matcher(s.replace("CICode", "CI" + VIDE + "Code").replace("[CQ:", "[CQ" + VIDE + ":")).replaceAll("." + VIDE);
    }
}
