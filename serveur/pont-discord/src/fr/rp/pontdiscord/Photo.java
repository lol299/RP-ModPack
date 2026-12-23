package fr.rp.pontdiscord;

import com.google.gson.JsonElement;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import javax.imageio.ImageIO;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * Photo de profil dessinee dans le chat : 32 x 32 quarts de pixel colores, ecrits avec la police pontdiscord:photo32.
 * E000 et suivants : traits verticaux de 1 (32 positions), 2 (16), 4 (8), 8 (4), 16 (2) et 32 points (1).
 * F800 : retour a la colonne ; F801 : colonne suivante ; F802 : espace final.
 */
class Photo {
    private static final int COTE = 32;
    private static final int ECART = 6; // difference de couleur invisible a l'oeil : les points sont regroupes
    private static final ResourceLocation POLICE = new ResourceLocation("pontdiscord", "photo32");
    // Canal vide : il sert seulement a savoir quels joueurs ont le mod, donc la police.
    private static final SimpleChannel CANAL = NetworkRegistry.newSimpleChannel(new ResourceLocation("pontdiscord", "photo32"), () -> "1", v -> true, v -> true);

    static void preparer() {
        // charge la classe, donc le canal, pendant le demarrage du jeu
    }

    static boolean visiblePar(ServerPlayer j) {
        return CANAL.isRemotePresent(j.f_8906_.f_9742_);
    }

    /** null si la photo est absente ou illisible. */
    static Component dessiner(JsonElement base64) {
        if (base64 == null || base64.isJsonNull()) return null;
        BufferedImage image;
        try {
            image = ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(base64.getAsString())));
        } catch (IOException | RuntimeException | LinkageError e) {
            return null;
        }
        if (image == null) return null;
        // La police est mise une seule fois, sur l'ensemble : le message est bien plus court.
        MutableComponent tout = Component.m_237113_("").m_130938_(s -> s.m_131150_(POLICE));
        StringBuilder texte = new StringBuilder();
        int courante = -1;
        for (int x = 0; x < COTE; x++) {
            for (int y = 0; y < COTE; ) {
                int c = moyenne(image, x, y);
                if (c < 0) { // transparent
                    y++;
                    continue;
                }
                if (!proches(c, courante)) {
                    ajouter(tout, texte, courante);
                    courante = c;
                }
                int fin = y + 1;
                while (fin < COTE && proches(moyenne(image, x, fin), courante)) fin++;
                while (y < fin) y += trait(texte, y, fin - y);
            }
            texte.append('\uF801');
        }
        ajouter(tout, texte.append('\uF802'), courante);
        return tout;
    }

    /** Ajoute le plus long trait possible a partir de la rangee y et rend sa longueur. */
    private static int trait(StringBuilder texte, int y, int max) {
        int premier = 0xE000, longueur = 1;
        while (longueur * 2 <= max && y % (longueur * 2) == 0) {
            premier += COTE / longueur;
            longueur *= 2;
        }
        texte.append((char) (premier + y / longueur)).append('\uF800');
        return longueur;
    }

    private static boolean proches(int a, int b) {
        return a >= 0 && b >= 0 && Math.abs((a >> 16) - (b >> 16)) <= ECART
            && Math.abs((a >> 8 & 255) - (b >> 8 & 255)) <= ECART && Math.abs((a & 255) - (b & 255)) <= ECART;
    }

    private static void ajouter(MutableComponent tout, StringBuilder texte, int couleur) {
        if (texte.isEmpty()) return;
        tout.m_7220_(Component.m_237113_(texte.toString()).m_130938_(s -> s.m_178520_(couleur < 0 ? 0xFFFFFF : couleur)));
        texte.setLength(0);
    }

    /** Couleur moyenne d'une case de la grille, -1 si elle est surtout transparente. */
    private static int moyenne(BufferedImage image, int cx, int cy) {
        int l = image.getWidth(), h = image.getHeight(), n = 0;
        long a = 0, r = 0, v = 0, b = 0;
        for (int y = cy * h / COTE; y < Math.max(cy * h / COTE + 1, (cy + 1) * h / COTE); y++) {
            for (int x = cx * l / COTE; x < Math.max(cx * l / COTE + 1, (cx + 1) * l / COTE); x++) {
                int p = image.getRGB(x, y), o = p >>> 24;
                a += o;
                r += (long) o * (p >> 16 & 255);
                v += (long) o * (p >> 8 & 255);
                b += (long) o * (p & 255);
                n++;
            }
        }
        return a < 128L * n ? -1 : (int) (r / a) << 16 | (int) (v / a) << 8 | (int) (b / a);
    }
}
