package fr.rp.epeeflottante.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.rp.epeeflottante.Amelioration;
import fr.rp.epeeflottante.Combat;
import fr.rp.epeeflottante.Competence;
import fr.rp.epeeflottante.Donnees;
import fr.rp.epeeflottante.EpeeFlottante;
import fr.rp.epeeflottante.Reglages;
import fr.rp.epeeflottante.Reseau;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

/** Le menu de l'epee : infos et apparence, tableau des competences, comportement. */
final class EcranEpee extends Screen {
    private static final int L = 316, H = 206;
    private static final int FOND = 0xF217141D, CREUX = 0xFF0E0C13, BORD = 0xFF3B3446, OR = 0xFFE0B354, TEXTE = 0xFFEDE6D8,
            GRIS = 0xFF9A92A6, VERT = 0xFF79C86B, SOMBRE = 0xFF5E576A;
    private static final String[] ONGLETS = {"Épée", "Compétences", "Runes", "Comportement"};
    static final ItemLike[] ICONES = {Items.IRON_SWORD, Items.CLOCK, Items.DIAMOND_SWORD, Items.FEATHER, Items.SPYGLASS,
            Items.ARROW, Items.NAUTILUS_SHELL, Items.SLIME_BALL, Items.LIGHTNING_ROD, Items.BONE, Items.TOTEM_OF_UNDYING};
    private static final String[] MODES = {"Automatique", "Assistance", "Défense", "Repos"};
    private static final String[] MODES_AIDE = {
            "Attaque les cibles cochées à droite, ce que tu frappes et ce qui t'attaque.",
            "Attaque seulement ce que tu frappes.",
            "Attaque seulement ce qui te blesse.",
            "N'attaque jamais. L'épée reste dans ton dos."};
    private static final String[] FILTRES = {"Morts-vivants", "Araignées et insectes", "Illageois et vex", "Creepers",
            "Boss", "Autres monstres", "Animaux"};
    private static final String[] ATTAQUES = {"Estocade", "Lame projetée", "Tournoiement", "Ricochet"}, MAGIES = {"Aucune", "Éclair", "Crocs", "Vex"};
    private static final Competence[] ATTAQUES_REQUIS = {null, Competence.TIR, Competence.TOURNOIEMENT, Competence.RICOCHET},
            MAGIES_REQUIS = {null, Competence.ECLAIR, Competence.CROCS, Competence.VEX};

    private record Zone(int x, int y, int l, int h, Runnable clic, List<Component> bulle) {
        boolean contient(double mx, double my) { return mx >= x && mx < x + l && my >= y && my < y + h; }
    }

    private static int onglet;
    private final List<Zone> zones = new ArrayList<>();
    private int x0, y0;
    private float angle = 25;
    private boolean tourne;

    EcranEpee() { super(Component.literal("Épée flottante")); }

    @Override
    protected void init() {
        x0 = (width - L) / 2;
        y0 = (height - H) / 2;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    // ------------------------------------------------------------------ outils de dessin

    private void cadre(GuiGraphics g, int x, int y, int l, int h, int fond, int bord) {
        g.fill(x, y, x + l, y + h, bord);
        g.fill(x + 1, y + 1, x + l - 1, y + h - 1, fond);
    }

    private void zone(int x, int y, int l, int h, Runnable clic, Component... bulle) { zones.add(new Zone(x, y, l, h, clic, List.of(bulle))); }

    private static Component t(String s, ChatFormatting... f) { return Component.literal(s).withStyle(f); }

    private void petit(GuiGraphics g, FormattedCharSequence s, float x, float y, float e, int couleur) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(e, e, 1);
        g.drawString(font, s, 0, 0, couleur, false);
        g.pose().popPose();
    }

    private void petit(GuiGraphics g, String s, float x, float y, float e, int couleur) {
        petit(g, Component.literal(s).getVisualOrderText(), x, y, e, couleur);
    }

    private static String nb(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.FRENCH, "%.1f", v);
    }

    // ------------------------------------------------------------------ rendu

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        zones.clear();
        Donnees d = Client.donnees;
        cadre(g, x0, y0, L, H, FOND, OR);
        for (int i = 0; i < 4; i++) {
            int l = L / 4, x = x0 + i * l + (i == 0 ? 1 : 0), n = i;
            boolean actif = i == onglet;
            g.fill(x, y0 + 1, x0 + (i == 2 ? L - 1 : (i + 1) * l), y0 + 20, actif ? 0xFF2C2537 : CREUX);
            if (actif) g.fill(x, y0 + 18, x0 + (i == 2 ? L - 1 : (i + 1) * l), y0 + 20, OR);
            g.drawCenteredString(font, ONGLETS[i], x0 + i * l + l / 2, y0 + 6, actif ? OR : GRIS);
            zone(x0 + i * l, y0, l, 20, () -> onglet = n);
        }
        switch (onglet) {
            case 0 -> epee(g, d, pt);
            case 1 -> competences(g, d);
            case 2 -> runes(g, d);
            default -> comportement(g, d);
        }
        super.render(g, mx, my, pt);
        for (Zone z : zones) if (!z.bulle.isEmpty() && z.contient(mx, my)) {
            List<FormattedCharSequence> lignes = new ArrayList<>();
            for (Component c : z.bulle) lignes.addAll(font.split(c, 190));
            g.renderTooltip(font, lignes, mx, my);
            break;
        }
    }

    private void epee(GuiGraphics g, Donnees d, float pt) {
        int x = x0 + 8, y = y0 + 27;
        cadre(g, x, y, 100, 94, CREUX, BORD);
        if (!tourne) angle += pt * 1.2f;
        ItemStack skin = Client.apparence(d.skin);
        g.enableScissor(x + 1, y + 1, x + 99, y + 93);
        modele(g, skin, x + 50, y + 47, 62);
        g.disableScissor();

        int ix = x0 + 118, iy = y0 + 29, il = L - 118 - 10;
        g.drawString(font, "Niveau " + d.niveau, ix, iy, OR);
        String pts = d.pointsLibres() + (d.pointsLibres() > 1 ? " points libres" : " point libre");
        g.drawString(font, pts, ix + il - font.width(pts), iy, d.pointsLibres() > 0 ? VERT : GRIS);
        cadre(g, ix, iy + 12, il, 9, CREUX, BORD);
        float part = d.auMax() ? 1 : Mth.clamp(d.xp / (float) d.xpRequise(), 0, 1);
        g.fill(ix + 1, iy + 13, ix + 1 + (int) ((il - 2) * part), iy + 20, 0xFF7B4FD0);
        String xp = d.auMax() ? "Niveau maximum" : d.xp + " / " + d.xpRequise() + " XP";
        petit(g, xp, ix + (il - font.width(xp) * 0.75f) / 2, iy + 14, 0.75f, TEXTE);
        zone(ix, iy + 12, il, 9, null, t("Chaque monstre tué donne de l'XP selon sa vie."), t("Les monstres de spawner en donnent moins.", ChatFormatting.GRAY));

        String[][] infos = {
                {"Monstres tués", String.valueOf(d.kills)},
                {"Dégâts (en main)", nb(d.degats() * d.facteurDegats()) + " (" + nb(d.degatsMain()) + ")"},
                {"Une attaque toutes les", nb(d.intervalle() / 20.0) + " s"},
                {"Portée", nb(d.porteeAttaque()) + " blocs"},
                {"Déplacement", "+" + Math.round(d.vitesse() * 100) + " %"},
                {"Attaque", ATTAQUES[Mth.clamp(d.attaque, 0, 3)]},
                {"Magie", MAGIES[Mth.clamp(d.magie, 0, 3)] + (d.magie == 0 ? "" : Client.recharge > 0 ? " (" + secondes() + " s)" : " (prête)")}};
        for (int i = 0; i < infos.length; i++) {
            int ly = iy + 25 + i * 10;
            g.drawString(font, infos[i][0], ix, ly, GRIS, false);
            g.drawString(font, infos[i][1], ix + il - font.width(infos[i][1]), ly, TEXTE, false);
        }

        // --- apparence
        int ay = y0 + 126;
        cadre(g, x, ay, 20, 20, CREUX, d.skin.isEmpty() ? BORD : OR);
        g.renderItem(skin, x + 2, ay + 2);
        zone(x, ay, 20, 20, () -> envoyer(Reseau.SKIN, 0), t("Apparence actuelle", ChatFormatting.GOLD), skin.getHoverName(),
                t(d.skin.isEmpty() ? "C'est l'apparence d'origine." : "Clique pour remettre l'apparence d'origine.", ChatFormatting.GRAY));
        g.drawString(font, "Apparence : " + font.plainSubstrByWidth(skin.getHoverName().getString(), 200), x + 26, ay + 1, TEXTE);
        petit(g, "Clique une épée de ton inventaire pour copier son apparence.", x + 26, ay + 12, 0.75f, GRIS);
        cadre(g, x, ay + 25, L - 16, 40, CREUX, BORD);
        Inventory inv = minecraft.player.getInventory();
        List<Item> vus = new ArrayList<>();
        for (int i = 0; i < inv.getContainerSize() && vus.size() < 32; i++) {
            ItemStack p = inv.getItem(i);
            if (!Combat.estEpee(p) || vus.contains(p.getItem())) continue;
            int sx = x + 7 + vus.size() % 16 * 18, sy = ay + 28 + vus.size() / 16 * 18, n = i + 1;
            if (p.is(skin.getItem())) cadre(g, sx - 1, sy - 1, 18, 18, 0xFF2C2537, OR);
            g.renderItem(new ItemStack(p.getItem()), sx, sy);
            zone(sx - 1, sy - 1, 18, 18, () -> envoyer(Reseau.SKIN, n), new ItemStack(p.getItem()).getHoverName(),
                    t("Copie seulement l'apparence. L'épée reste à toi.", ChatFormatting.GRAY));
            vus.add(p.getItem());
        }
        if (vus.isEmpty()) g.drawCenteredString(font, "Aucune épée dans ton inventaire", x0 + L / 2, ay + 41, SOMBRE);
        String bas = Client.equipe ? Client.enMain() ? "Épée en main" : "Épée dans le dos" : "Épée non équipée";
        petit(g, bas, x, y0 + H - 11, 0.75f, Client.equipe ? VERT : 0xFFE07A5F);
        if (Client.equipe) bouton(g, x0 + L - 118, y0 + H - 14, 110, 12, Client.enMain() ? "Remettre dans le dos" : "Prendre en main", false, true,
                () -> envoyer(Reseau.DEGAINER, 0), t("Raccourci : ").copy().append(Client.DEGAINER.getTranslatedKeyMessage()));
    }

    /** L'epee en 3D, a faire tourner a la souris. */
    private void modele(GuiGraphics g, ItemStack p, int cx, int cy, float taille) {
        PoseStack m = g.pose();
        g.flush();
        m.pushPose();
        m.translate(cx, cy, 150);
        m.scale(taille, -taille, taille);
        m.mulPose(Axis.XP.rotationDegrees(12));
        m.mulPose(Axis.YP.rotationDegrees(angle));
        m.mulPose(Axis.ZP.rotationDegrees(-45));
        Lighting.setupFor3DItems();
        minecraft.getItemRenderer().renderStatic(p, ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, m,
                g.bufferSource(), minecraft.level, 0);
        g.flush();
        m.popPose();
    }

    private void competences(GuiGraphics g, Donnees d) {
        g.drawString(font, "Points à dépenser : " + d.pointsLibres(), x0 + 8, y0 + 26, d.pointsLibres() > 0 ? VERT : GRIS);
        String n = "Niveau " + d.niveau + " / " + Reglages.NIVEAU_MAX.get();
        g.drawString(font, n, x0 + L - 8 - font.width(n), y0 + 26, OR);
        int[] rangee = new int[4];
        for (int b = 0; b < 4; b++) g.drawCenteredString(font, Competence.BRANCHES[b], x0 + 8 + b * 76 + 36, y0 + 40, OR);
        for (Competence c : Competence.values()) {
            int x = x0 + 8 + c.branche * 76, r = rangee[c.branche]++, y = y0 + 52 + r * 50;
            int rang = d.rang(c);
            boolean plein = rang >= c.rangMax, niveau = d.niveau >= c.niveauRequis(), achat = d.achetable(c);
            if (r > 0) g.fill(x + 35, y - 6, x + 37, y, rang > 0 ? OR : BORD);
            cadre(g, x, y, 72, 44, rang > 0 ? 0xFF2C2537 : CREUX, plein ? OR : achat ? VERT : BORD);
            g.renderItem(new ItemStack(ICONES[c.ordinal()]), x + 4, y + 5);
            if (!niveau) g.fill(net.minecraft.client.renderer.RenderType.guiOverlay(), x + 4, y + 5, x + 20, y + 21, 0xB00E0C13);
            int ly = 0;
            List<FormattedCharSequence> nom = font.split(Component.literal(c.nom), 60);
            if (font.width(c.nom) > 60 && !c.nom.contains(" ")) nom = List.of(Component.literal(c.nom).getVisualOrderText());
            for (FormattedCharSequence s : nom)
                petit(g, s, x + 24, y + (nom.size() == 1 ? 10 : 6) + 8 * ly++, Math.min(0.75f, 46f / font.width(s)), niveau ? TEXTE : SOMBRE);
            for (int k = 0; k < c.rangMax; k++) cadre(g, x + 4 + k * 8, y + 25, 6, 5, k < rang ? OR : CREUX, k < rang ? OR : SOMBRE);
            String bas = plein ? "Acquis" : !niveau ? "Niveau " + c.niveauRequis() : c.cout() + (c.cout() > 1 ? " points" : " point");
            petit(g, bas, x + 4, y + 34, 0.75f, plein ? OR : achat ? VERT : GRIS);

            List<Component> b = new ArrayList<>(List.of(t(c.nom, ChatFormatting.GOLD), t(c.description), t(effet(d, c), ChatFormatting.AQUA)));
            if (c.rangMax > 1) b.add(t("Rang " + rang + " / " + c.rangMax, ChatFormatting.GRAY));
            if (!plein) {
                b.add(t("Coût : " + c.cout() + " point(s)", d.pointsLibres() >= c.cout() ? ChatFormatting.GREEN : ChatFormatting.RED));
                if (!niveau) b.add(t("Il faut une épée de niveau " + c.niveauRequis(), ChatFormatting.RED));
                if (achat) b.add(t("Clique pour débloquer", ChatFormatting.YELLOW));
            } else if (c.branche >= 2) b.add(t("À activer dans l'onglet Comportement", ChatFormatting.YELLOW));
            zones.add(new Zone(x, y, 72, 44, achat ? () -> envoyer(Reseau.ACHETER, c.ordinal()) : null, b));
        }
    }

    static int secondes() { return (Client.recharge + 19) / 20; }

    /** Le tableau paye en runes : une ligne par magie. */
    private void runes(GuiGraphics g, Donnees d) {
        ItemStack rune = new ItemStack(EpeeFlottante.RUNE.get());
        int libres = d.runesLibres();
        g.renderItem(rune, x0 + 8, y0 + 23);
        g.drawString(font, "Runes à dépenser : " + libres, x0 + 28, y0 + 28, libres > 0 ? VERT : GRIS);
        String abs = "Absorbées " + d.runes + " / " + Amelioration.total();
        g.drawString(font, abs, x0 + L - 8 - font.width(abs), y0 + 28, OR);
        for (Amelioration a : Amelioration.values()) {
            int m = a.ordinal() / 3, type = a.ordinal() % 3, y = y0 + 43 + m * 47, x = x0 + 74 + type * 79;
            boolean magie = d.a(a.magie);
            if (type == 0) {
                cadre(g, x0 + 8, y, 60, 43, CREUX, magie ? OR : BORD);
                g.renderItem(new ItemStack(ICONES[a.magie.ordinal()]), x0 + 30, y + 7);
                petit(g, a.magie.nom, x0 + 38 - font.width(a.magie.nom) * 0.375f, y + 29, 0.75f, magie ? OR : SOMBRE);
                zone(x0 + 8, y, 60, 43, null, t(a.magie.nom, ChatFormatting.GOLD), t(effet(d, a.magie), ChatFormatting.AQUA));
            }
            int rang = d.rang(a);
            boolean plein = rang >= a.rangMax, achat = d.achetable(a);
            g.fill(x - 6, y + 20, x, y + 22, rang > 0 ? OR : BORD);
            cadre(g, x, y, 73, 43, rang > 0 ? 0xFF2C2537 : CREUX, plein ? OR : achat ? VERT : BORD);
            petit(g, a.nom, x + 5, y + 6, Math.min(0.75f, 64f / font.width(a.nom)), magie ? TEXTE : SOMBRE);
            for (int k = 0; k < a.rangMax; k++) cadre(g, x + 5 + k * 8, y + 18, 6, 5, k < rang ? 0xFFB07CF0 : CREUX, k < rang ? 0xFFB07CF0 : SOMBRE);
            petit(g, plein ? "Acquis" : !magie ? "Magie requise" : a.cout() + (a.cout() > 1 ? " runes" : " rune"), x + 5, y + 32, 0.75f,
                    plein ? OR : achat ? VERT : GRIS);

            List<Component> b = new ArrayList<>(List.of(t(a.nom, ChatFormatting.GOLD), t(a.description), t(switch (type) {
                case 0 -> "-" + Reglages.REDUCTION_RECHARGE.get() + " % par rang (actuel : " + nb(d.recharge(m + 1) / 20.0) + " s)";
                case 1 -> "+" + nb(Reglages.PUISSANCE_PAR_RANG.get()) + " dégâts par rang (actuel : +" + nb(d.puissance(m + 1)) + ")";
                default -> m == 1 ? "+1,5 bloc de rayon par rang (actuel : " + nb(d.rayonCrocs()) + ")" : "+1 par rang (actuel : " + d.nombre(m + 1) + ")";
            }, ChatFormatting.AQUA), t("Rang " + rang + " / " + a.rangMax, ChatFormatting.GRAY)));
            if (!plein) {
                b.add(t("Coût : " + a.cout() + " rune(s)", libres >= a.cout() ? ChatFormatting.GREEN : ChatFormatting.RED));
                if (!magie) b.add(t("Débloque d'abord " + a.magie.nom + " dans Compétences", ChatFormatting.RED));
                if (achat) b.add(t("Clique pour débloquer", ChatFormatting.YELLOW));
            }
            zones.add(new Zone(x, y, 73, 43, achat ? () -> envoyer(Reseau.AMELIORER, a.ordinal()) : null, b));
        }
        petit(g, "Fabrique des Runes d'éveil, puis clic droit avec la rune en main pour l'absorber.", x0 + 8, y0 + H - 14, 0.75f, GRIS);
    }

    private static String effet(Donnees d, Competence c) {
        return switch (c) {
            case DEGATS -> "+" + nb(Reglages.DEGATS_PAR_RANG.get()) + " dégât par rang (actuel : " + nb(d.degats()) + ")";
            case CADENCE -> "De " + nb(Reglages.DELAI_BASE.get() / 20.0) + " s à " + nb(Reglages.DELAI_MIN.get() / 20.0) + " s entre deux attaques";
            case SECONDE -> "Les deux lames alternent leurs coups";
            case VITESSE -> "+" + Math.round(Reglages.VITESSE_PAR_RANG.get() * 100) + " % par rang";
            case PORTEE -> "De " + nb(Reglages.PORTEE_BASE.get()) + " à " + nb(Reglages.PORTEE_MAX.get()) + " blocs";
            case TIR, TOURNOIEMENT, RICOCHET -> "Une seule attaque active à la fois";
            case ECLAIR -> nb(Reglages.DEGATS_ECLAIR.get() + d.puissance(1)) + " dégâts x " + Reglages.FRAPPES_ECLAIR.get() + " coups, " + d.nombre(1) + " cible(s), toutes les " + nb(d.recharge(1) / 20.0) + " s";
            case CROCS -> nb(Reglages.DEGATS_CROCS.get() + d.puissance(2)) + " dégâts par croc, " + "zone de " + nb(d.rayonCrocs()) + " blocs, toutes les " + nb(d.recharge(2) / 20.0) + " s";
            case VEX -> d.nombre(3) + " vex pendant " + Reglages.DUREE_VEX.get() + " s, toutes les " + nb(d.recharge(3) / 20.0) + " s";
        };
    }

    private void comportement(GuiGraphics g, Donnees d) {
        int x = x0 + 8;
        g.drawString(font, "Quand attaquer", x, y0 + 27, OR);
        for (int i = 0; i < 4; i++) {
            int n = i;
            bouton(g, x, y0 + 40 + i * 21, 140, 18, MODES[i], d.mode == i, true, () -> envoyer(Reseau.MODE, n), t(MODES_AIDE[i]));
        }
        int fx = x0 + 160;
        boolean auto = d.mode == Donnees.AUTO;
        g.drawString(font, "Cibles du mode auto", fx, y0 + 27, auto ? OR : SOMBRE);
        for (int i = 0; i < FILTRES.length; i++) {
            int y = y0 + 40 + i * 12, n = i;
            cadre(g, fx, y, 9, 9, CREUX, auto ? GRIS : SOMBRE);
            if (d.filtre(i)) g.fill(fx + 2, y + 2, fx + 7, y + 7, auto ? VERT : SOMBRE);
            g.drawString(font, FILTRES[i], fx + 14, y + 1, auto ? TEXTE : SOMBRE, false);
            zone(fx, y - 1, 146, 12, () -> envoyer(Reseau.FILTRE, n));
        }
        g.drawString(font, "Attaque", x, y0 + 128, OR);
        for (int i = 0; i < 4; i++) choix(g, d, x + i * 76, y0 + 139, 72, ATTAQUES[i], ATTAQUES_REQUIS[i], d.attaque == i, Reseau.ATTAQUE, i);
        g.drawString(font, "Magie", x, y0 + 163, OR);
        for (int i = 0; i < 4; i++) choix(g, d, x + i * 76, y0 + 174, 72, MAGIES[i], MAGIES_REQUIS[i], d.magie == i, Reseau.MAGIE, i);
        petit(g, "Jamais attaqués : joueurs, villageois, gardes, PNJ, golems, apprivoisés.", x, y0 + H - 10, 0.75f, GRIS);
    }

    private void choix(GuiGraphics g, Donnees d, int x, int y, int l, String nom, Competence requis, boolean actif, byte type, int valeur) {
        boolean ok = requis == null || d.a(requis);
        List<Component> b = new ArrayList<>();
        if (requis != null) {
            b.add(t(requis.description));
            b.add(t(effet(d, requis), ChatFormatting.AQUA));
            if (!ok) b.add(t("À débloquer dans l'onglet Compétences", ChatFormatting.RED));
        } else b.add(t(type == Reseau.ATTAQUE ? "La lame vole jusqu'à la cible et la transperce." : "N'utilise aucune magie."));
        bouton(g, x, y, l, 18, nom, actif, ok, () -> envoyer(type, valeur), b.toArray(new Component[0]));
    }

    private void bouton(GuiGraphics g, int x, int y, int l, int h, String nom, boolean actif, boolean ok, Runnable clic, Component... bulle) {
        cadre(g, x, y, l, h, actif ? 0xFF2C2537 : CREUX, actif ? OR : BORD);
        float e = Math.min(1, (l - 8f) / font.width(nom));
        petit(g, nom, x + (l - font.width(nom) * e) / 2, y + (h - 8 * e) / 2, e, !ok ? SOMBRE : actif ? OR : TEXTE);
        zone(x, y, l, h, ok ? clic : null, bulle);
    }

    // ------------------------------------------------------------------ souris et clavier

    private static void envoyer(byte type, int valeur) { Reseau.demander(type, valeur); }

    @Override
    public boolean mouseClicked(double mx, double my, int bouton) {
        if (bouton == 0) {
            if (onglet == 0 && mx >= x0 + 8 && mx < x0 + 108 && my >= y0 + 27 && my < y0 + 121) {
                tourne = true;
                return true;
            }
            for (Zone z : zones) if (z.clic != null && z.contient(mx, my)) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
                z.clic.run();
                return true;
            }
        }
        return super.mouseClicked(mx, my, bouton);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int bouton, double dx, double dy) {
        if (tourne) angle += (float) dx * 1.5f;
        return tourne || super.mouseDragged(mx, my, bouton, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int bouton) {
        tourne = false;
        return super.mouseReleased(mx, my, bouton);
    }

    @Override
    public boolean keyPressed(int touche, int code, int modif) {
        if (Client.MENU.matches(touche, code)) {
            onClose();
            return true;
        }
        return super.keyPressed(touche, code, modif);
    }
}
