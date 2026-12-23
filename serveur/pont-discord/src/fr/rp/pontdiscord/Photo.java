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
 * Photo de profil dessinee dans le chat : 16 x 16 demi-pixels colores, ecrits avec la police pontdiscord:photo
 * (E000 a E00F : un point par rangee ; F800 : retour a la colonne ; F801 : colonne suivante ; F802 : espace final).
 */
class Photo {
    private static final int COTE = 16;
    private static final ResourceLocation POLICE = new ResourceLocation("pontdiscord", "photo");
    // Canal vide : il sert seulement a savoir quels joueurs ont le mod, donc la police.
    private static final SimpleChannel CANAL = NetworkRegistry.newSimpleChannel(new ResourceLocation("pontdiscord", "photo"), () -> "1", v -> true, v -> true);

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
        if (image == null || image.getWidth() < COTE || image.getHeight() < COTE) return null;
        MutableComponent tout = Component.m_237113_("");
        StringBuilder texte = new StringBuilder();
        int courante = -1;
        for (int x = 0; x < COTE; x++) {
            for (int y = 0; y < COTE; y++) {
                int c = moyenne(image, x, y);
                if (c < 0) continue; // transparent
                if (c != courante && !texte.isEmpty()) {
                    ajouter(tout, texte, courante);
                }
                courante = c;
                texte.append((char) (0xE000 + y)).append('\uF800');
            }
            texte.append('\uF801');
        }
        ajouter(tout, texte.append('\uF802'), courante);
        return tout;
    }

    private static void ajouter(MutableComponent tout, StringBuilder texte, int couleur) {
        tout.m_7220_(Component.m_237113_(texte.toString()).m_130938_(s -> s.m_131150_(POLICE).m_178520_(couleur < 0 ? 0xFFFFFF : couleur)));
        texte.setLength(0);
    }

    /** Couleur moyenne d'une case de la grille, -1 si elle est surtout transparente. */
    private static int moyenne(BufferedImage image, int cx, int cy) {
        int l = image.getWidth(), h = image.getHeight(), n = 0;
        long a = 0, r = 0, v = 0, b = 0;
        for (int y = cy * h / COTE; y < (cy + 1) * h / COTE; y++) {
            for (int x = cx * l / COTE; x < (cx + 1) * l / COTE; x++) {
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
