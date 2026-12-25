package fr.rp.epeeflottante.client;

import fr.rp.epeeflottante.Competence;
import fr.rp.epeeflottante.EpeeFlottante;
import fr.rp.epeeflottante.Reglages;
import fr.rp.epeeflottante.ReglagesClient;
import fr.rp.epeeflottante.Ultime;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/** Eveil, magie et pouvoirs ultimes, a droite de la barre d'objets. */
final class Jauge {
    static void dessiner(ForgeGui gui, GuiGraphics g, float pt, int largeur, int hauteur) {
        Minecraft mc = Minecraft.getInstance();
        if (!Client.equipe || !Client.iconesVisibles() || !ReglagesClient.AFFICHER.get() || mc.options.hideGui || mc.player == null || mc.player.isSpectator()) return;
        int x = largeur / 2 + 96 + ReglagesClient.DECALAGE_X.get(), y = hauteur - 21 + ReglagesClient.DECALAGE_Y.get();
        // Laisse la place a l'indicateur d'attaque et a la main secondaire des gauchers
        if (mc.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR) x += 22;
        if (mc.player.getMainArm() == HumanoidArm.LEFT) x += 26;
        int debut = x;
        if (Client.donnees.a(Competence.EVEIL)) x += eveil(mc, g, pt, x, y);
        int magie = Client.donnees.magie;
        if (magie >= 1 && magie <= 3) {
            attente(mc, g, pt, x, y, new ItemStack(EcranEpee.ICONES[Competence.ECLAIR.ordinal() + magie - 1]), Client.recharge, Client.rechargeTotale, 0xFF6A45B0);
            // Crocs en ligne droite : une fleche en coin, seulement quand l'epee est en main
            if (Client.enMain() && magie == 2) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 260);
                g.drawString(mc.font, Client.donnees.forme == 1 ? "\u2191" : "\u25CB", x + 13, y + 1, 0xFFE0B354);
                g.pose().popPose();
            }
            x += 23;
        }
        for (Ultime u : Ultime.values()) {
            if (!Client.donnees.actif(u)) continue;
            // Petit ecran : la suite passe sur une ligne au-dessus
            if (x + 20 > largeur && x > debut) {
                x = debut;
                y -= 23;
            }
            boolean explosion = u == Ultime.EXPLOSION;
            attente(mc, g, pt, x, y, new ItemStack(EcranEpee.ICONES_ULTIMES[u.ordinal()]), Client.ATTENTES[u.ordinal()],
                    (int) ((explosion ? Reglages.DELAI_EXPLOSION : Reglages.DELAI_FOUDRE).get() * 20), explosion ? 0xFFB5501F : 0xFF2C8FB0);
            x += 23;
        }
    }

    /** Une case qui se remplit par le bas pendant l'attente, avec les secondes restantes. */
    private static void attente(Minecraft mc, GuiGraphics g, float pt, int x, int y, ItemStack icone, int ticks, int total, int couleur) {
        boolean prete = ticks <= 0;
        g.fill(x, y, x + 20, y + 20, prete ? 0xFFE0B354 : 0xFF3B3446);
        g.fill(x + 1, y + 1, x + 19, y + 19, 0xE00E0C13);
        float reste = prete ? 0 : Mth.clamp((ticks - pt) / Math.max(1, total), 0, 1);
        int limite = y + 1 + Math.round(18 * reste);
        g.fill(x + 1, limite, x + 19, y + 19, couleur);
        g.renderItem(icone, x + 2, y + 2);
        if (prete) return;
        g.fill(RenderType.guiOverlay(), x + 1, y + 1, x + 19, limite, 0x900E0C13);
        String s = String.valueOf((ticks + 19) / 20);
        g.pose().pushPose();
        g.pose().translate(0, 0, 250);
        g.drawString(mc.font, s, x + 10 - mc.font.width(s) / 2, y + 6, 0xFFFFFFFF);
        g.pose().popPose();
    }

    /** Jauge d'Eveil : se remplit d'or, puis se vide pendant l'Eveil. @return la place prise */
    private static int eveil(Minecraft mc, GuiGraphics g, float pt, int x, int y) {
        Client.Lame l = Client.LAMES.get(mc.player.getUUID());
        boolean actif = l != null && l.eveille(), pret = Client.donnees.eveilPret();
        float part = actif ? (l.finEveil - Client.ticks - pt) / Math.max(1, l.finEveil - l.debutEveil)
                : Client.donnees.eveil / (float) Reglages.EVEIL_REQUIS.get();
        int limite = y + 19 - Math.round(18 * Mth.clamp(part, 0, 1));
        boolean flash = pret && Client.ticks / 6 % 2 == 0;
        g.fill(x, y, x + 20, y + 20, actif || flash ? 0xFFFFF2B8 : pret ? 0xFFE0B354 : 0xFF3B3446);
        g.fill(x + 1, y + 1, x + 19, y + 19, 0xE00E0C13);
        g.fill(x + 1, limite, x + 19, y + 19, actif ? 0xFFFFD75E : 0xFFA9791F);
        g.renderItem(l == null || l.skin.isEmpty() ? new ItemStack(EpeeFlottante.EPEE.get()) : l.skin, x + 2, y + 2);
        return 23;
    }

    private Jauge() {}
}
