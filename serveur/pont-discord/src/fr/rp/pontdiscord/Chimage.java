package fr.rp.pontdiscord;

import io.netty.buffer.Unpooled;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fml.ModList;
import org.slf4j.Logger;

/**
 * Lien avec le mod Chimage (facultatif, appele par reflexion). Ses images sont dans chimage_storage/ID.png ou .gif
 * et le chat contient [Chimage:ID] ; un joueur qui recoit "image terminee" sans l'avoir la demande au serveur.
 */
class Chimage {
    static final Pattern BALISE = Pattern.compile("\\[Chimage:([0-9a-fA-F-]{36})(:SPOILER)?\\]");
    private static final Path DOSSIER = Path.of("chimage_storage");
    private static final String PAQUET = "krw.mods.chimage.";

    private final Logger log;
    private boolean actif = ModList.get().isLoaded("chimage");

    Chimage(Logger log) {
        this.log = log;
    }

    boolean actif() {
        return actif;
    }

    /** Attend la fin de l'envoi de l'image par le joueur, puis la lit. null si elle n'arrive jamais. */
    byte[] lire(UUID id) throws InterruptedException {
        long taille = -1;
        for (int i = 0; i < 80; i++) { // 20 s au plus
            Path f = fichier(id);
            try {
                long t = f == null ? -1 : Files.size(f);
                if (t > 0 && t == taille) return Files.readAllBytes(f);
                taille = t;
            } catch (IOException e) {
                taille = -1;
            }
            Thread.sleep(250);
        }
        return null;
    }

    private Path fichier(UUID id) {
        UUID reel = id;
        try { // une image deja envoyee est reutilisee sous un autre identifiant
            Field f = Class.forName(PAQUET + "server.ServerImageProcessor").getDeclaredField("aliasMap");
            f.setAccessible(true);
            if (((Map<?, ?>) f.get(null)).get(id) instanceof UUID u) reel = u;
        } catch (ReflectiveOperationException | RuntimeException e) {
            // autre version de Chimage : on essaie avec l'identifiant tel quel
        }
        for (String ext : new String[] {".png", ".gif"}) {
            Path p = DOSSIER.resolve(reel + ext);
            if (Files.isRegularFile(p)) return p;
        }
        return null;
    }

    /** Range une image venue de Discord. Rend son identifiant, ou null si elle ne convient pas. */
    UUID deposer(byte[] image, ScheduledExecutorService fil) {
        if (!actif) return null;
        try {
            boolean gif = image.length > 6 && new String(image, 0, 4, StandardCharsets.US_ASCII).equals("GIF8");
            boolean png = image.length > 8 && image[0] == (byte) 0x89 && image[1] == 'P';
            if (!gif && !png) {
                BufferedImage b = ImageIO.read(new ByteArrayInputStream(image));
                if (b == null) return null;
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                ImageIO.write(b, "png", o);
                image = o.toByteArray();
            }
            if (image.length > reglage("maxFileSizeMB", 10) * 1024L * 1024L) return null;
            UUID id = UUID.randomUUID();
            Files.createDirectories(DOSSIER);
            Path p = DOSSIER.resolve(id + (gif ? ".gif" : ".png"));
            Files.write(p, image);
            fil.schedule(() -> Files.deleteIfExists(p), Math.max(60, reglage("storeImageFor", 3600)), TimeUnit.SECONDS);
            return id;
        } catch (IOException e) {
            log.warn("Pont Discord : image non enregistree ({})", e.toString());
            return null;
        }
    }

    private static int reglage(String nom, int defaut) {
        try {
            return Class.forName(PAQUET + "ServerConfig").getField(nom).getInt(null);
        } catch (ReflectiveOperationException e) {
            return defaut;
        }
    }

    /** Previent les joueurs qu'une image est prete. A appeler sur le thread du serveur. */
    boolean annoncer(MinecraftServer serveur, UUID id) {
        try {
            Class<?> paquet = Class.forName(PAQUET + "network.ImageEndPacket"), reseau = Class.forName(PAQUET + "network.ImageNetworking");
            FriendlyByteBuf tampon = new FriendlyByteBuf(Unpooled.buffer());
            paquet.getMethod("encode", FriendlyByteBuf.class).invoke(paquet.getConstructor(UUID.class).newInstance(id), tampon);
            reseau.getMethod("sendToPlayers", Iterable.class, ResourceLocation.class, FriendlyByteBuf.class)
                .invoke(null, serveur.m_6846_().m_11314_(), reseau.getField("IMAGE_END_S2C").get(null), tampon);
            return true;
        } catch (ReflectiveOperationException | LinkageError e) {
            actif = false;
            log.error("Pont Discord : cette version de Chimage n'est pas compatible, les images seront envoyees en lien", e);
            return false;
        }
    }
}
