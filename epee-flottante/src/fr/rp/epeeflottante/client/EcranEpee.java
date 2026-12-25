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
import fr.rp.epeeflottante.Relique;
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
    private static final String[] ONGLETS = {"Épée", "Arbre", "Âme", "Cibles", "Comportement", "Ultime"};
    static final ItemLike[] ICONES = {Items.IRON_SWORD, Items.CLOCK, Items.DIAMOND_SWORD, Items.FEATHER, Items.SPYGLASS,
            Items.ARROW, Items.NAUTILUS_SHELL, Items.SLIME_BALL, Items.LIGHTNING_ROD, Items.BONE, Items.TOTEM_OF_UNDYING,
            Items.BLAZE_POWDER, Items.PACKED_ICE, Items.SPIDER_EYE, Items.FIRE_CHARGE, Items.BLUE_ICE, Items.FERMENTED_SPIDER_EYE, Items.NETHER_STAR, Items.GLOWSTONE_DUST, Items.TARGET, Items.DIAMOND_AXE, Items.CHEST, Items.SHIELD, Items.LEAD};
    private static final ItemLike[] ICONES_ULTIMES = {Items.TNT, Items.TRIDENT};
    private static final ItemLike[] ICONES_RUNES = {Items.SUGAR, Items.REDSTONE, Items.AMETHYST_SHARD};
    private static final int RUNE = 0xFFB07CF0;
    /** Une couleur par branche : lame, vent, attaques, magie, elements. */
    private static final int[] COULEURS = {0xFFE0605A, 0xFF7FD6C2, 0xFFE8A14E, 0xFF8E7BEF, 0xFF6FBF5A};
    static final int[] COULEURS_ELEMENTS = {0, 0xFFFF7A1E, 0xFF8FE3FF, 0xFF6BD13A};
    private static final String[] ELEMENTS = {"Aucun", "Feu", "Glace", "Poison"};
    private static final String[] MODES = {"Automatique", "Assistance", "Défense", "Repos"};
    private static final String[] MODES_AIDE = {
            "Attaque tout ce qui est coché dans l'onglet Cibles, ce que tu frappes et ce qui t'attaque.",
            "Attaque seulement ce que tu frappes.",
            "Attaque seulement ce qui te blesse.",
            "N'attaque jamais. L'épée reste dans ton dos."};
    private static final String[] FILTRES = {"Morts-vivants", "Araignées et insectes", "Illageois et vex", "Creepers",
            "Boss", "Autres monstres", "Créatures passives", "Monstres neutres", "Joueurs"};
    private static final String[] FILTRES_AIDE = {"Zombies, squelettes, noyés, fantômes...", "Araignées, poissons d'argent, endermites...",
            "Pillards, vindicateurs, évocateurs, ravageurs, sorcières...", "Tous les creepers.", "Tout monstre de 150 points de vie ou plus.",
            "Slimes, blazes, ghasts, gardiens, monstres des mods...", "Vaches, moutons, poissons, chauves-souris... Jamais ceux qui ont un nom ou un maître.",
            "Endermen, piglins, piglins zombifiés... même quand ils ne t'ont rien fait.",
            "Attaque les autres joueurs à portée. Décoché, l'épée et ses sorts ne les blessent jamais."};
    private static final ItemLike[] FILTRES_ICONES = {Items.ROTTEN_FLESH, Items.SPIDER_EYE, Items.CROSSBOW, Items.GUNPOWDER, Items.NETHER_STAR,
            Items.BLAZE_ROD, Items.WHEAT, Items.ENDER_PEARL, Items.PLAYER_HEAD};
    private static final int[] COLONNE_MONSTRES = {0, 1, 2, 3, 4, 5}, COLONNE_AUTRES = {7, 6, 8};
    private static final String[] ATTAQUES = {"Estocade", "Lame projetée", "Tournoiement", "Ricochet"}, MAGIES = {"Aucune", "Éclair", "Crocs", "Vex"};
    private static final Competence[] ATTAQUES_REQUIS = {null, Competence.TIR, Competence.TOURNOIEMENT, Competence.RICOCHET},
            MAGIES_REQUIS = {null, Competence.ECLAIR, Competence.CROCS, Competence.VEX};

    private record Zone(int x, int y, int l, int h, Runnable clic, List<Component> bulle) {
        boolean contient(double mx, double my) { return mx >= x && mx < x + l && my >= y && my < y + h; }
    }

    private static int onglet;
    /** Vue de l'arbre, gardee d'une ouverture a l'autre. */
    private static float vueX, vueY, zoom = 0.8f;
    private boolean glisse;
    private net.minecraft.client.gui.components.EditBox champNom;
    private int defile;
    /** Reglage de l'orientation : ouvert, lame choisie, curseur tenu (-1 = aucun), angle de vue. */
    private boolean reglage, styles, choixAmi;
    private int lame, curseur = -1;
    private float vueDos = 20;
    private static final String[] AXES = {"X  gauche / droite", "Y  bas / haut", "Z  près / loin", "X  bascule", "Y  pivot", "Z  inclinaison"};
    private double parcours;
    private final List<Zone> zones = new ArrayList<>();
    private int x0, y0;
    private float angle = 25;
    private boolean tourne;

    EcranEpee() { super(Component.literal("Épée flottante")); }

    @Override
    protected void init() {
        x0 = (width - L) / 2;
        y0 = (height - H) / 2;
        String avant = champNom == null ? Client.donnees.ame.nom : champNom.getValue();
        champNom = new net.minecraft.client.gui.components.EditBox(font, x0 + 9, y0 + 39, 100, 14, Component.literal("Nom de l'épée"));
        champNom.setMaxLength(fr.rp.epeeflottante.Ame.NOM_MAX);
        champNom.setValue(avant);
        champNom.visible = false;
        addRenderableWidget(champNom);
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
        champNom.visible = onglet == 2;
        if (onglet != 2 && champNom.isFocused()) setFocused(null);
        Donnees d = Client.donnees;
        cadre(g, x0, y0, L, H, FOND, OR);
        // Le sixieme onglet n'apparait qu'au niveau 50
        int nb = d.ultimesOuverts() ? 6 : 5;
        if (onglet >= nb) onglet = 0;
        for (int i = 0; i < nb; i++) {
            int l = L / nb, x = x0 + i * l + (i == 0 ? 1 : 0), n = i;
            boolean actif = i == onglet;
            g.fill(x, y0 + 1, x0 + (i == nb - 1 ? L - 1 : (i + 1) * l), y0 + 20, actif ? 0xFF2C2537 : CREUX);
            if (actif) g.fill(x, y0 + 18, x0 + (i == nb - 1 ? L - 1 : (i + 1) * l), y0 + 20, OR);
            float e = Math.min(1, (l - 6f) / font.width(ONGLETS[i]));
            petit(g, ONGLETS[i], x0 + i * l + (l - font.width(ONGLETS[i]) * e) / 2, y0 + 10 - 4 * e, e, actif ? OR : i == 5 ? 0xFFD58CFF : GRIS);
            zone(x0 + i * l, y0, l, 20, () -> onglet = n);
        }
        switch (onglet) {
            case 0 -> epee(g, d, pt);
            case 1 -> arbre(g, d, mx, my);
            case 2 -> ame(g, d);
            case 3 -> cibles(g, d);
            case 4 -> comportement(g, d);
            default -> ultime(g, d);
        }
        super.render(g, mx, my, pt);
        for (Zone z : zones) if (!glisse && !z.bulle.isEmpty() && z.contient(mx, my)) {
            List<FormattedCharSequence> lignes = new ArrayList<>();
            for (Component c : z.bulle) lignes.addAll(font.split(c, 190));
            g.renderTooltip(font, lignes, mx, my);
            break;
        }
    }

    private void epee(GuiGraphics g, Donnees d, float pt) {
        if (reglage) {
            orientation(g, d);
            return;
        }
        if (styles) {
            trainees(g, d);
            return;
        }
        int x = x0 + 8, y = y0 + 27;
        cadre(g, x, y, 100, 94, CREUX, BORD);
        if (!tourne) angle += pt * 1.2f;
        ItemStack skin = Client.apparence(d.skin);
        g.enableScissor(x + 1, y + 1, x + 99, y + 93);
        modele(g, skin, x + 50, y + 41, 56);
        g.disableScissor();
        if (!d.ame.nom.isEmpty()) petit(g, d.ame.nom, x + 50 - font.width(d.ame.nom) * Math.min(0.75f, 94f / font.width(d.ame.nom)) / 2, y + 3, Math.min(0.75f, 94f / font.width(d.ame.nom)), 0xFFE58CFF);
        bouton(g, x + 3, y + 79, 46, 12, "Orientation", false, true, () -> reglage = true, t("Règle la place et l'angle des épées dans ton dos."));
        bouton(g, x + 51, y + 79, 46, 12, "Traînée", false, true, () -> styles = true, t("Choisis la couleur et les effets de la traînée des épées."));

        int ix = x0 + 118, iy = y0 + 29, il = L - 118 - 10;
        g.drawString(font, "Niveau " + d.niveau, ix, iy, OR);
        String pts = d.pointsLibres() + (d.pointsLibres() > 1 ? " points libres" : " point libre");
        g.drawString(font, pts, ix + il - font.width(pts), iy, d.pointsLibres() > 0 ? VERT : GRIS);
        cadre(g, ix, iy + 12, il, 9, CREUX, BORD);
        float part = Mth.clamp(d.xp / (float) d.xpRequise(), 0, 1);
        g.fill(ix + 1, iy + 13, ix + 1 + (int) ((il - 2) * part), iy + 20, 0xFF7B4FD0);
        String xp = d.xp + " / " + d.xpRequise() + " XP";
        petit(g, xp, ix + (il - font.width(xp) * 0.75f) / 2, iy + 14, 0.75f, TEXTE);
        zone(ix, iy + 12, il, 9, null, t("Chaque monstre tué donne de l'XP selon sa vie."), t("Les monstres de spawner en donnent moins.", ChatFormatting.GRAY),
                t("Après le niveau " + Reglages.NIVEAU_MAX.get() + ", chaque niveau ajoute " + nb(Reglages.BONUS_NIVEAU.get() * 100) + " % de dégâts (actuel : +" + nb((d.bonusNiveau() - 1) * 100) + " %).", ChatFormatting.AQUA));

        String[][] infos = {
                {"Monstres tués", String.valueOf(d.kills)},
                {"Dégâts (en main)", nb(d.degats() * d.facteurDegats()) + " (" + nb(d.degatsMain()) + ")"},
                {"Cadence / Portée", nb(d.intervalle() / 20.0) + " s / " + nb(d.porteeAttaque()) + " blocs"},
                {"Critique", nb(d.chanceCritique() * 100) + " %, dégâts x" + nb(d.degatsCritiques())},
                {"Vitesse / Butin", "+" + Math.round(d.vitesse() * 100) + " % / +" + Math.round(d.butin() * 100) + " %"},
                {"Attaque", ATTAQUES[Mth.clamp(d.attaque, 0, 3)] + (d.element > 0 && d.element < 4 ? " + " + ELEMENTS[d.element] : "")},
                {"Éveil", !d.a(Competence.EVEIL) ? "À débloquer" : d.eveilPret() ? "Prêt (Maj + ²)" : d.eveil * 100 / Reglages.EVEIL_REQUIS.get() + " %"},
                {"Magie", MAGIES[Mth.clamp(d.magie, 0, 3)] + (d.magie == 0 ? "" : Client.recharge > 0 ? " (" + secondes() + " s)" : " (prête)")}};
        for (int i = 0; i < infos.length; i++) {
            int ly = iy + 25 + i * 9;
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
        petit(g, "Clique une arme ou un outil pour copier son apparence.", x + 26, ay + 12, 0.75f, GRIS);
        cadre(g, x, ay + 25, L - 16, 40, CREUX, BORD);
        Inventory inv = minecraft.player.getInventory();
        List<Item> vus = new ArrayList<>();
        for (int i = 0; i < inv.getContainerSize() && vus.size() < 32; i++) {
            ItemStack p = inv.getItem(i);
            if (!Combat.estOutil(p) || vus.contains(p.getItem())) continue;
            int sx = x + 7 + vus.size() % 16 * 18, sy = ay + 28 + vus.size() / 16 * 18, n = i + 1;
            if (p.is(skin.getItem())) cadre(g, sx - 1, sy - 1, 18, 18, 0xFF2C2537, OR);
            g.renderItem(new ItemStack(p.getItem()), sx, sy);
            zone(sx - 1, sy - 1, 18, 18, () -> envoyer(Reseau.SKIN, n), new ItemStack(p.getItem()).getHoverName(),
                    t("Copie seulement l'apparence. L'objet reste à toi.", ChatFormatting.GRAY));
            vus.add(p.getItem());
        }
        if (vus.isEmpty()) g.drawCenteredString(font, "Aucune arme ni outil dans ton inventaire", x0 + L / 2, ay + 41, SOMBRE);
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

    // ------------------------------------------------------------------ ame

    private void baptiser() {
        Reseau.baptiser(champNom.getValue());
        setFocused(null);
    }

    private void ame(GuiGraphics g, Donnees d) {
        var a = d.ame;
        int x = x0 + 8;
        g.drawString(font, "Nom de l'épée", x, y0 + 27, OR);
        bouton(g, x + 106, y0 + 38, 34, 16, "OK", false, true, this::baptiser, t("Baptise ton épée. Vide : elle perd son nom."));
        // Apercu du message de mort que tout le monde verra
        String e = a.nom.isEmpty() ? "Épée flottante" : a.nom;
        Component mort = t("Steve a été tué par " + minecraft.player.getGameProfile().getName() + " avec ").copy().append(t("[" + e + "]", ChatFormatting.LIGHT_PURPLE));
        petit(g, "Message quand tu tues un joueur :", x, y0 + 60, 0.75f, GRIS);
        cadre(g, x, y0 + 69, 139, 30, CREUX, BORD);
        int ly = y0 + 73;
        for (FormattedCharSequence l : font.split(mort, (int) (131 / 0.75f))) {
            petit(g, l, x + 4, ly, 0.75f, TEXTE);
            ly += 8;
        }
        long age = a.naissance < 0 ? 0 : Math.max(0, minecraft.level.getDayTime() / 24000 + 1 - a.naissance);
        String[][] infos = {{"Âge", age + (age > 1 ? " jours" : " jour")}, {"Monstres tués", String.valueOf(d.kills)}, {"Boss vaincus", String.valueOf(a.bossVaincus())},
                {"Plus gros coup", nb(Math.round(a.record * 10) / 10.0)}, {"Éveils", String.valueOf(a.eveils)}, {"Morts du porteur", String.valueOf(a.morts)}};
        for (int i = 0; i < infos.length; i++) {
            int y = y0 + 110 + i * 14;
            g.drawString(font, infos[i][0], x, y, GRIS, false);
            g.drawString(font, infos[i][1], x + 139 - font.width(infos[i][1]), y, TEXTE, false);
        }
        if (!a.boss.isEmpty()) {
            List<Component> b = new ArrayList<>(List.of(t("Boss vaincus", ChatFormatting.GOLD)));
            a.boss.forEach((k, n) -> b.add(Component.translatable(k).append(" x" + n)));
            zones.add(new Zone(x, y0 + 136, 139, 13, null, b));
        }

        int jx = x0 + 156, jy = y0 + 38, jl = L - 164, jh = 158;
        g.drawString(font, "Souvenirs", jx, y0 + 27, OR);
        cadre(g, jx, jy, jl, jh, CREUX, BORD);
        g.enableScissor(jx + 1, jy + 1, jx + jl - 1, jy + jh - 1);
        int y = jy + 5 - defile, total = 0;
        // Le plus recent en haut
        for (int i = a.journal.size() - 1; i >= 0; i--) {
            var s = a.journal.get(i);
            String texte = s.getString("t");
            if (s.contains("b")) texte = texte.replace("%s", Component.translatable(s.getString("b")).getString());
            petit(g, "Jour " + s.getInt("j"), jx + 5, y, 0.75f, OR);
            int h = 9;
            for (FormattedCharSequence l : font.split(Component.literal(texte), (int) ((jl - 12) / 0.75f))) {
                petit(g, l, jx + 5, y + h, 0.75f, TEXTE);
                h += 8;
            }
            y += h + 5;
            total += h + 5;
        }
        g.disableScissor();
        defile = Mth.clamp(defile, 0, Math.max(0, total - jh + 8));
        if (a.journal.isEmpty()) g.drawCenteredString(font, "Aucun souvenir", jx + jl / 2, jy + 70, SOMBRE);
    }

    // ------------------------------------------------------------------ trainees

    private void trainees(GuiGraphics g, Donnees d) {
        int x = x0 + 8, y = y0 + 27, ix = x0 + 116;
        cadre(g, x, y, 100, 165, CREUX, BORD);
        // Apercu : la lame tourne et laisse sa trainee
        float t = Client.ticks + minecraft.getFrameTime();
        for (int k = 40; k > 0; k--) {
            float a = t * 0.16f - k * 0.045f, f = 1 - k / 40f;
            int c = Rendu.teinte(d.couleur, d.element, t - k * 0.25f) & 0xFFFFFF, px = x + 50 + Math.round(34 * Mth.cos(a)), py = y + 80 + Math.round(34 * Mth.sin(a)), r = 1 + Math.round(4 * f);
            g.fill(px - r, py - r, px + r, py + r, (int) (150 * f) << 24 | c);
        }
        float a = t * 0.16f;
        PoseStack m = g.pose();
        m.pushPose();
        m.translate(x + 50 + 34 * Mth.cos(a), y + 80 + 34 * Mth.sin(a), 150);
        m.mulPose(Axis.ZP.rotation(a + Mth.HALF_PI));
        m.scale(1.7f, 1.7f, 1);
        g.renderItem(Client.apparence(d.skin), -8, -8);
        m.popPose();

        g.drawString(font, "Couleur", ix, y0 + 28, OR);
        for (int i = 0; i < Donnees.NB_COULEURS; i++) {
            int n = i, cx = ix + i % 5 * 38, cy = y0 + 40 + i / 5 * 21;
            cadre(g, cx, cy, 35, 18, CREUX, d.couleur == i ? OR : BORD);
            for (int k = 0; k < 31; k++) g.fill(cx + 2 + k, cy + 2, cx + 3 + k, cy + 16, 0xFF000000 | (i == 0 && d.element == 0 ? Mth.hsvToRgb(k / 31f, 0.55f, 1) : Rendu.teinte(i, d.element, 0)));
            zone(cx, cy, 35, 18, () -> envoyer(Reseau.COULEUR, n), t(Rendu.NOMS_COULEURS[i]));
        }
        g.drawString(font, "Effet", ix, y0 + 88, OR);
        for (int i = 0; i < Donnees.EFFETS.length; i++) {
            int n = i;
            boolean ok = d.niveau >= Donnees.EFFETS_NIVEAU[i];
            bouton(g, ix + i % 2 * 96, y0 + 99 + i / 2 * 18, 93, 16, ok ? Donnees.EFFETS[i] : Donnees.EFFETS[i] + " (niv. " + Donnees.EFFETS_NIVEAU[i] + ")", d.effet == i, ok, () -> envoyer(Reseau.EFFET, n),
                    t(ok ? "Tout le monde voit cet effet. Il n'ajoute aucun dégât." : "Il faut une épée de niveau " + Donnees.EFFETS_NIVEAU[i] + ".", ok ? ChatFormatting.WHITE : ChatFormatting.RED));
        }
        bouton(g, ix, y0 + 177, 190, 15, "Terminé", true, true, () -> styles = false);
    }

    // ------------------------------------------------------------------ ultime

    private void ultime(GuiGraphics g, Donnees d) {
        int violet = 0xFFD58CFF;
        g.drawString(font, "Pouvoirs ultimes", x0 + 8, y0 + 27, violet);
        String pts = d.pointsUltimes() + (d.pointsUltimes() > 1 ? " points ultimes" : " point ultime");
        g.drawString(font, pts, x0 + L - 8 - font.width(pts), y0 + 27, d.pointsUltimes() > 0 ? VERT : GRIS);
        for (fr.rp.epeeflottante.Ultime u : fr.rp.epeeflottante.Ultime.values()) {
            int n = u.ordinal(), x = x0 + 8 + n * 152, y = y0 + 40, l = 148, rang = d.rang(u);
            boolean achat = d.achetable(u), plein = rang >= fr.rp.epeeflottante.Ultime.RANG_MAX, actif = d.actif(u);
            cadre(g, x, y, l, 146, actif ? 0xFF241A33 : CREUX, actif ? violet : BORD);
            g.pose().pushPose();
            g.pose().translate(x + 6, y + 6, 0);
            g.pose().scale(1.5f, 1.5f, 1);
            g.renderItem(new ItemStack(ICONES_ULTIMES[n]), 0, 0);
            g.pose().popPose();
            petit(g, u.nom, x + 35, y + 8, Math.min(1, (l - 40f) / font.width(u.nom)), rang > 0 ? OR : TEXTE);
            for (int k = 0; k < fr.rp.epeeflottante.Ultime.RANG_MAX; k++) g.fill(x + 35 + k * 14, y + 21, x + 47 + k * 14, y + 26, k < rang ? plein ? OR : violet : BORD);
            int ly = y + 36;
            for (FormattedCharSequence s : font.split(Component.literal(u.description), (int) ((l - 12) / 0.75f))) {
                petit(g, s, x + 6, ly, 0.75f, TEXTE);
                ly += 8;
            }
            ly += 4;
            int vu = Math.max(1, rang);
            String[] infos = u == fr.rp.epeeflottante.Ultime.EXPLOSION
                    ? new String[]{nb(Reglages.CHANCE_EXPLOSION.get() * 100) + " % de chance par coup", "Jusqu'à " + vu + (vu > 1 ? " explosions" : " explosion") + " de suite",
                    nb(Math.round(d.degatsUltime(u) * 10) / 10.0) + " dégâts, rayon " + nb(Reglages.RAYON_EXPLOSION.get()) + " blocs", "Attente : " + nb(Reglages.DELAI_EXPLOSION.get()) + " s"}
                    : new String[]{"Jusqu'à " + vu * Reglages.CIBLES_FOUDRE.get() + " cibles", "Sauts de " + nb(Reglages.SAUT_FOUDRE.get()) + " blocs maximum",
                    nb(Math.round(d.degatsUltime(u) * 10) / 10.0) + " dégâts par cible", "Attente : " + nb(Reglages.DELAI_FOUDRE.get()) + " s"};
            for (String s : infos) {
                petit(g, "- " + s, x + 6, ly, 0.75f, 0xFF7FD6E8);
                ly += 9;
            }
            if (!plein) petit(g, u == fr.rp.epeeflottante.Ultime.EXPLOSION ? "Par rang : +1 explosion" : "Par rang : +" + Reglages.CIBLES_FOUDRE.get() + " cibles", x + 6, ly + 2, 0.75f, GRIS);
            bouton(g, x + 5, y + 126, rang > 0 ? 88 : l - 10, 15, plein ? "Au maximum" : rang == 0 ? "Débloquer (1 point)" : "Améliorer (1 point)", achat, achat, () -> envoyer(Reseau.ULTIME, n),
                    t(plein ? "Tous les rangs sont débloqués." : achat ? "Clique pour dépenser un point ultime." : "Gagne un niveau pour avoir un nouveau point ultime.", achat ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
            if (rang > 0) bouton(g, x + 96, y + 126, l - 101, 15, actif ? "Actif" : "Coupé", actif, true, () -> envoyer(Reseau.ULTIME_COUPER, n), t(actif ? "Clique pour le couper." : "Clique pour le réactiver."));
        }
        petit(g, "Chaque niveau à partir du " + Reglages.NIVEAU_ULTIME.get() + " donne un point ultime.", x0 + 8, y0 + H - 14, 0.75f, GRIS);
    }

    // ------------------------------------------------------------------ orientation

    private int curseurX() { return x0 + 204; }

    private int curseurY(int k) { return y0 + 66 + k * 17; }

    private void orientation(GuiGraphics g, Donnees d) {
        int x = x0 + 8, y = y0 + 27;
        cadre(g, x, y, 100, 165, CREUX, BORD);
        g.enableScissor(x + 1, y + 1, x + 99, y + 164);
        joueurDeDos(g, d, x + 50, y + 138, 58);
        g.disableScissor();
        petit(g, "Glisse pour tourner", x + 50 - font.width("Glisse pour tourner") * 0.3f, y + 156, 0.6f, GRIS);

        boolean deux = d.a(Competence.SECONDE);
        if (!deux || d.miroir) lame = 0;
        int ix = x0 + 116;
        g.drawString(font, "Orientation des épées", ix, y0 + 28, OR);
        for (int i = 0; i < 2; i++) {
            int n = i;
            boolean ok = i == 0 || deux && !d.miroir;
            bouton(g, ix + i * 56, y0 + 41, 53, 16, "Épée " + (i + 1), lame == i, ok, () -> lame = n,
                    i == 1 && !ok ? new Component[]{t(deux ? "Décoche Miroir pour régler l'épée 2 à part." : "Débloque Seconde épée dans l'arbre.")} : new Component[0]);
        }
        bouton(g, ix + 116, y0 + 41, 74, 16, d.miroir ? "Miroir : oui" : "Miroir : non", d.miroir, deux, () -> {
            // L'epee 2 garde sa place visible au moment ou on la rend libre
            if (d.miroir) for (int k = 0; k < 6; k++) reglerPose(6 + k, d.poses().get(6 + k));
            d.miroir = !d.miroir;
            envoyer(Reseau.POSE, 12000 + (d.miroir ? 1 : 0));
        }, t("L'épée 2 copie l'épée 1, comme dans un miroir."));

        for (int k = 0; k < 6; k++) {
            int cy = curseurY(k), cx = curseurX(), v = d.pose[lame * 6 + k], min = Donnees.POSE_MIN[k], max = Donnees.POSE_MAX[k];
            petit(g, AXES[k], ix, cy + 2, 0.75f, k < 3 ? TEXTE : 0xFFB9D7F5);
            g.fill(cx, cy + 4, cx + 70, cy + 6, SOMBRE);
            int zero = cx + Math.round(70f * -min / (max - min)), px = cx + Math.round(70f * (v - min) / (max - min));
            g.fill(zero, cy + 2, zero + 1, cy + 8, GRIS);
            g.fill(Math.min(zero, px), cy + 4, Math.max(zero, px), cy + 6, OR);
            g.fill(px - 2, cy, px + 3, cy + 10, curseur == k ? 0xFFFFFFFF : OR);
            String s = v + (k < 3 ? " cm" : "°");
            petit(g, s, cx + 76, cy + 2, 0.75f, TEXTE);
        }
        petit(g, "Molette sur un curseur : réglage fin", ix, y0 + 168, 0.6f, GRIS);
        bouton(g, ix, y0 + 177, 92, 15, "Remettre à zéro", false, true, () -> {
            java.util.Arrays.fill(d.pose, 0);
            d.miroir = true;
            envoyer(Reseau.POSE, 13000);
        });
        bouton(g, ix + 98, y0 + 177, 92, 15, "Terminé", true, true, () -> reglage = false);
    }

    /** Montre tout de suite le resultat, puis previent le serveur. */
    private static void reglerPose(int i, int v) {
        Donnees d = Client.donnees;
        d.pose[i] = Mth.clamp(v, Donnees.POSE_MIN[i % 6], Donnees.POSE_MAX[i % 6]);
        envoyer(Reseau.POSE, i * 1000 + d.pose[i] + 500);
    }

    private void glisserCurseur(double mx) {
        int min = Donnees.POSE_MIN[curseur], max = Donnees.POSE_MAX[curseur];
        int v = (int) Math.round(min + (mx - curseurX()) / 70 * (max - min));
        // Le zero est facile a retrouver
        if (Math.abs(v) < (max - min) / 40.0) v = 0;
        Client.donnees.pose[lame * 6 + curseur] = Mth.clamp(v, min, max);
    }

    private int curseurSous(double mx, double my) {
        if (onglet != 0 || !reglage || mx < curseurX() - 4 || mx > curseurX() + 74) return -1;
        for (int k = 0; k < 6; k++) if (my >= curseurY(k) - 2 && my < curseurY(k) + 12) return k;
        return -1;
    }

    /** Le joueur vu de dos avec ses epees, meme calcul que dans le monde. */
    private void joueurDeDos(GuiGraphics g, Donnees d, int cx, int cy, float taille) {
        var j = minecraft.player;
        float[] avant = {j.yBodyRot, j.yBodyRotO, j.getYRot(), j.yRotO, j.getXRot(), j.xRotO, j.yHeadRot, j.yHeadRotO};
        j.yBodyRot = j.yBodyRotO = j.yHeadRot = j.yHeadRotO = j.yRotO = vueDos;
        j.setYRot(vueDos);
        j.setXRot(0);
        j.xRotO = 0;
        g.flush();
        PoseStack m = g.pose();
        m.pushPose();
        m.translate(cx, cy, 100);
        m.mulPoseMatrix(new org.joml.Matrix4f().scaling(taille, taille, -taille));
        m.mulPose(new org.joml.Quaternionf().rotateZ((float) Math.PI).rotateX(0.12f));
        Lighting.setupForEntityInInventory();
        var rendu = minecraft.getEntityRenderDispatcher();
        rendu.setRenderShadow(false);
        rendu.render(j, 0, 0, 0, 0, 1, m, g.bufferSource(), LightTexture.FULL_BRIGHT);
        Rendu.apercu(m, g.bufferSource(), d, vueDos);
        g.flush();
        rendu.setRenderShadow(true);
        m.popPose();
        Lighting.setupFor3DItems();
        j.yBodyRot = avant[0];
        j.yBodyRotO = avant[1];
        j.setYRot(avant[2]);
        j.yRotO = avant[3];
        j.setXRot(avant[4]);
        j.xRotO = avant[5];
        j.yHeadRot = avant[6];
        j.yHeadRotO = avant[7];
    }

    static int secondes() { return (Client.recharge + 19) / 20; }

    // ------------------------------------------------------------------ arbre

    private boolean dansArbre(double mx, double my) { return onglet == 1 && mx > x0 && mx < x0 + L - 1 && my >= y0 + 34 && my < y0 + H - 1; }

    private void trait(GuiGraphics g, float x1, float y1, float x2, float y2, float epais, int couleur) {
        float dx = x2 - x1, dy = y2 - y1;
        g.pose().pushPose();
        g.pose().translate(x1, y1, 0);
        g.pose().mulPose(Axis.ZP.rotation((float) Math.atan2(dy, dx)));
        g.pose().scale(Mth.sqrt(dx * dx + dy * dy) / 100, epais / 10, 1);
        g.fill(0, -5, 100, 5, couleur);
        g.pose().popPose();
    }

    private static float coin(int b, boolean y) {
        double a = Math.toRadians(Competence.ANGLES[b]);
        return (float) ((y ? Math.sin(a) : Math.cos(a)) * 42);
    }

    /** L'arbre : un pentagone au centre, une branche par coin. On le deplace a la souris, la molette zoome. */
    private void arbre(GuiGraphics g, Donnees d, int mx, int my) {
        float cx = x0 + L / 2f + vueX, cy = y0 + 20 + (H - 21) / 2f + vueY;
        g.enableScissor(x0 + 1, y0 + 20, x0 + L - 1, y0 + H - 1);
        g.fill(x0 + 1, y0 + 20, x0 + L - 1, y0 + H - 1, 0xFF100D16);
        for (int i = 0; i < 90; i++) {
            // Un ciel d'etoiles qui bouge moins vite que l'arbre, pour la profondeur
            int ex = Math.floorMod((int) (i * 7919 % 997 + vueX * 0.35f), L), ey = Math.floorMod((int) (i * 6133 % 911 + vueY * 0.35f), H - 21);
            g.fill(x0 + ex, y0 + 20 + ey, x0 + ex + 1, y0 + 21 + ey, i % 4 == 0 ? 0xFF5E576A : 0xFF2C2537);
        }
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().scale(zoom, zoom, 1);

        for (Competence c : Competence.values()) {
            Competence p = c.parent();
            trait(g, p == null ? coin(c.branche, false) : p.x, p == null ? coin(c.branche, true) : p.y, c.x, c.y, 3, d.a(c) ? COULEURS[c.branche] : BORD);
        }
        for (Relique r : Relique.values()) trait(g, Competence.EVEIL.x, Competence.EVEIL.y, r.x, r.y, 3, d.a(r) ? OR : BORD);
        for (Amelioration a : Amelioration.values()) trait(g, a.magie.x, a.magie.y, a.x, a.y, 2, d.rang(a) > 0 ? RUNE : BORD);
        int[] ordre = {0, 2, 3, 4, 1};
        for (int k = 0; k < 5; k++) {
            int a = ordre[k], b = ordre[(k + 1) % 5];
            trait(g, coin(a, false), coin(a, true), coin(b, false), coin(b, true), 3, OR);
        }
        for (int b = 0; b < 5; b++) {
            float x = coin(b, false), y = coin(b, true);
            trait(g, x - 4, y, x + 4, y, 8, COULEURS[b]);
            float e = 0.65f, l = font.width(Competence.BRANCHES[b]) * e, tx = x * 1.42f, ty = y * 1.42f;
            g.fill((int) (tx - l / 2) - 2, (int) ty - 5, (int) (tx + l / 2) + 3, (int) ty + 5, 0xE0100D16);
            petit(g, Competence.BRANCHES[b], tx - l / 2, ty - 3, e, COULEURS[b]);
        }
        modele(g, Client.apparence(d.skin), 0, -6, 34);
        String niv = "Niveau " + d.niveau;
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        petit(g, niv, -font.width(niv) * 0.3f, 24, 0.6f, OR);
        g.pose().popPose();

        boolean survol = dansArbre(mx, my);
        for (Competence c : Competence.values()) {
            int rang = d.rang(c);
            boolean plein = rang >= c.rangMax, niveau = d.niveau >= c.niveauRequis(), parent = c.parent() == null || d.a(c.parent()), achat = d.achetable(c);
            noeud(g, c.x, c.y, new ItemStack(ICONES[c.ordinal()]), c.nom, rang, c.rangMax, COULEURS[c.branche], niveau && parent, achat);
            if (!survol) continue;
            List<Component> b = new ArrayList<>(List.of(t(c.nom, ChatFormatting.GOLD), t(c.description), t(effet(d, c), ChatFormatting.AQUA),
                    t("Rang " + rang + " / " + c.rangMax, ChatFormatting.GRAY)));
            if (!plein) {
                b.add(t("Coût : " + c.cout() + " point(s)", d.pointsLibres() >= c.cout() ? ChatFormatting.GREEN : ChatFormatting.RED));
                if (!parent) b.add(t("Débloque d'abord " + c.parent().nom, ChatFormatting.RED));
                if (!niveau) b.add(t("Il faut une épée de niveau " + c.niveauRequis(), ChatFormatting.RED));
                if (achat) b.add(t("Clique pour débloquer", ChatFormatting.YELLOW));
            } else if (c.ordinal() >= Competence.TIR.ordinal() && c.ordinal() <= Competence.POISON.ordinal()) b.add(t("À activer dans l'onglet Comportement", ChatFormatting.YELLOW));
            zoneNoeud(cx, cy, c.x, c.y, achat ? () -> envoyer(Reseau.ACHETER, c.ordinal()) : null, b);
        }
        for (Amelioration a : Amelioration.values()) {
            int m = a.ordinal() / 3 + 1, type = a.ordinal() % 3, rang = d.rang(a);
            boolean magie = d.a(a.magie), achat = d.achetable(a);
            noeud(g, a.x, a.y, new ItemStack(ICONES_RUNES[type]), a.nom, rang, a.rangMax, RUNE, magie, achat);
            if (!survol) continue;
            List<Component> b = new ArrayList<>(List.of(t(a.nom, ChatFormatting.LIGHT_PURPLE), t(a.description), t(switch (type) {
                case 0 -> "-" + Reglages.REDUCTION_RECHARGE.get() + " % par rang (actuel : " + nb(d.recharge(m) / 20.0) + " s)";
                case 1 -> "+" + nb(Reglages.PUISSANCE_PAR_RANG.get()) + " dégâts par rang (actuel : +" + nb(d.puissance(m)) + ")";
                default -> m == 1 ? "+1 coup par rang (actuel : " + d.coupsEclair() + ")" : m == 2 ? "+1,5 bloc de rayon par rang (actuel : " + nb(d.rayonCrocs()) + ")"
                        : "+1 par rang (actuel : " + d.nombre(m) + ")";
            }, ChatFormatting.AQUA), t("Rang " + rang + " / " + a.rangMax, ChatFormatting.GRAY)));
            if (rang < a.rangMax) {
                b.add(t("Coût : " + a.cout() + " rune(s) d'éveil", d.runesLibres() >= a.cout() ? ChatFormatting.GREEN : ChatFormatting.RED));
                if (!magie) b.add(t("Débloque d'abord " + a.magie.nom, ChatFormatting.RED));
                if (achat) b.add(t("Clique pour débloquer", ChatFormatting.YELLOW));
            }
            zoneNoeud(cx, cy, a.x, a.y, achat ? () -> envoyer(Reseau.AMELIORER, a.ordinal()) : null, b);
        }
        for (Relique r : Relique.values()) {
            boolean a = d.a(r), ouvert = d.reliquesOuvertes(), possede = minecraft.player.getAbilities().instabuild || minecraft.player.getInventory().contains(new ItemStack(r.objet()));
            noeud(g, r.x, r.y, new ItemStack(r.objet()), r.nom, a ? 1 : 0, 1, OR, ouvert, !a && ouvert && possede);
            if (a && !d.active(r)) g.fill(net.minecraft.client.renderer.RenderType.guiOverlay(), (int) r.x - 12, (int) r.y - 11, (int) r.x + 12, (int) r.y + 11, 0xA0400E0E);
            if (!survol) continue;
            List<Component> b = new ArrayList<>(List.of(t(r.nom, ChatFormatting.GOLD), t(r.description), t(switch (r) {
                case WITHER -> nb(Reglages.CHANCE_WITHER.get() * 100) + " % de chance par coup, +" + nb(Reglages.SOIN_WITHER.get() / 2) + " cœur";
                case DRAGON -> nb(Reglages.DEGATS_SOUFFLE.get()) + " dégâts deux fois par seconde pendant 4 s, toutes les " + Reglages.DELAI_SOUFFLE.get() + " s";
                case GARDIEN -> nb(Reglages.DEGATS_ONDE.get()) + " dégâts sur 14 blocs, toutes les " + Reglages.DELAI_ONDE.get() + " s";
            }, ChatFormatting.AQUA)));
            if (a) b.add(t(d.active(r) ? "Actif. Clique pour le couper." : "Coupé. Clique pour le réactiver.", d.active(r) ? ChatFormatting.GREEN : ChatFormatting.RED));
            else {
                b.add(t("Coût : 1 ", possede ? ChatFormatting.GREEN : ChatFormatting.RED).copy().append(new ItemStack(r.objet()).getHoverName()).append(" (dans ton inventaire)"));
                if (!d.a(Competence.EVEIL)) b.add(t("Débloque d'abord l'Éveil", ChatFormatting.RED));
                if (d.niveau < Reglages.NIVEAU_RELIQUES.get()) b.add(t("Il faut une épée de niveau " + Reglages.NIVEAU_RELIQUES.get(), ChatFormatting.RED));
                if (ouvert && possede) b.add(t("Clique pour absorber l'objet", ChatFormatting.YELLOW));
            }
            zoneNoeud(cx, cy, r.x, r.y, a || ouvert && possede ? () -> envoyer(Reseau.RELIQUE, r.ordinal()) : null, b);
        }
        g.pose().popPose();
        g.flush();

        // Bandeau fixe par-dessus l'arbre
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.fill(x0 + 1, y0 + 20, x0 + L - 1, y0 + 34, 0xFF171420);
        g.drawString(font, "Points : " + d.pointsLibres(), x0 + 8, y0 + 23, d.pointsLibres() > 0 ? VERT : GRIS);
        g.drawString(font, "Runes : " + d.runesLibres(), x0 + 90, y0 + 23, d.runesLibres() > 0 ? RUNE : GRIS);
        petit(g, "(absorbées " + d.runes + " / " + Amelioration.total() + ")", x0 + 96 + font.width("Runes : " + d.runesLibres()), y0 + 25, 0.6f, GRIS);
        String n = "Niveau " + d.niveau;
        g.drawString(font, n, x0 + L - 8 - font.width(n), y0 + 23, OR);
        g.fill(x0 + 1, y0 + H - 11, x0 + 140, y0 + H - 1, 0xE0100D16);
        petit(g, "Glisse pour te déplacer, molette pour zoomer", x0 + 6, y0 + H - 9, 0.6f, GRIS);
        g.pose().popPose();
        g.disableScissor();
    }

    private void noeud(GuiGraphics g, float x, float y, ItemStack icone, String nom, int rang, int max, int couleur, boolean ouvert, boolean achat) {
        boolean a = rang > 0, plein = rang >= max;
        float pouls = 0.5f + 0.5f * Mth.sin(Client.ticks * 0.25f);
        int bord = achat ? pouls > 0.5f ? VERT : 0xFF4C8A43 : plein ? OR : a ? couleur : BORD, fond = a ? 0xFF2C2537 : CREUX;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        // Carre aux coins coupes
        g.fill(-11, -14, 11, 14, bord);
        g.fill(-14, -11, 14, 11, bord);
        g.fill(-13, -13, 13, 13, bord);
        g.fill(-11, -12, 11, 12, fond);
        g.fill(-12, -11, 12, 11, fond);
        g.renderItem(icone, -8, -8);
        if (!a && !achat) g.fill(net.minecraft.client.renderer.RenderType.guiOverlay(), -12, -11, 12, 11, ouvert ? 0x700E0C13 : 0xC00E0C13);
        int l = max * 6 - 1;
        for (int k = 0; k < max; k++) {
            int px = -l / 2 + k * 6;
            g.fill(px, 16, px + 5, 19, k < rang ? plein ? OR : couleur : 0xFF3B3446);
        }
        petit(g, nom, -font.width(nom) * 0.25f, 21, 0.5f, a ? TEXTE : ouvert ? GRIS : SOMBRE);
        g.pose().popPose();
    }

    private void zoneNoeud(float cx, float cy, float x, float y, Runnable clic, List<Component> bulle) {
        zones.add(new Zone(Math.round(cx + (x - 14) * zoom), Math.round(cy + (y - 14) * zoom), Math.round(28 * zoom), Math.round(28 * zoom), clic, bulle));
    }

    private static String effet(Donnees d, Competence c) {
        return switch (c) {
            case DEGATS -> "+" + nb(Reglages.DEGATS_PAR_RANG.get()) + " dégât par rang (actuel : " + nb(d.degats()) + ")";
            case CADENCE -> "De " + nb(Reglages.DELAI_BASE.get() / 20.0) + " s à " + nb(Reglages.DELAI_MIN.get() / 20.0) + " s entre deux attaques";
            case SECONDE -> "Les deux lames alternent leurs coups";
            case VITESSE -> "+" + Math.round(Reglages.VITESSE_PAR_RANG.get() * 100) + " % par rang";
            case PORTEE -> "De " + nb(Reglages.PORTEE_BASE.get()) + " à " + nb(Reglages.PORTEE_MAX.get()) + " blocs";
            case TIR, TOURNOIEMENT, RICOCHET -> "Une seule attaque active à la fois";
            case ECLAIR -> nb(Reglages.DEGATS_ECLAIR.get() + d.puissance(1)) + " dégâts x " + d.coupsEclair() + " coups répartis, toutes les " + nb(d.recharge(1) / 20.0) + " s";
            case CROCS -> nb(Reglages.DEGATS_CROCS.get() + d.puissance(2)) + " dégâts par croc, " + "zone de " + nb(d.rayonCrocs()) + " blocs, toutes les " + nb(d.recharge(2) / 20.0) + " s";
            case FEU, FEU_PLUS -> "Brûle " + nb(d.dureeElement(1) / 20.0) + " s" + (c == Competence.FEU_PLUS ? " (+2 s par rang)" : "");
            case GLACE, GLACE_PLUS -> "Lenteur " + (2 + d.rangElement(2)) + " pendant " + nb(d.dureeElement(2) / 20.0) + " s" + (c == Competence.GLACE_PLUS ? " (+1 par rang)" : "");
            case POISON, POISON_PLUS -> "Poison " + (1 + d.rangElement(3)) + " pendant " + nb(d.dureeElement(3) / 20.0) + " s" + (c == Competence.POISON_PLUS ? " (+1 par rang)" : "");
            case EVEIL -> Combat.LAMES_EVEIL + " lames pendant " + d.dureeEveil() / 20 + " s, " + nb(Combat.LAMES_EVEIL * 20.0 / Combat.INTERVALLE_EVEIL) + " coups par seconde";
            case EVEIL_PLUS -> "+" + Reglages.EVEIL_PAR_RANG.get() + " s par rang (actuel : " + d.dureeEveil() / 20 + " s)";
            case CRIT_CHANCE -> "+" + nb(Reglages.CRIT_PAR_RANG.get() * 100) + " % par rang (actuel : " + nb(d.chanceCritique() * 100) + " %)";
            case CRIT_DEGATS -> "+" + nb(Reglages.CRIT_DEGATS_PAR_RANG.get() * 100) + " % par rang (actuel : x" + nb(d.degatsCritiques()) + ")";
            case BUTIN -> "+" + nb(Reglages.BUTIN_PAR_RANG.get() * 100) + " % par rang (actuel : +" + nb(d.butin() * 100) + " %)";
            case PARADE -> "+" + nb(Reglages.PARADE_PAR_RANG.get() * 100) + " % de chance par rang (actuel : " + nb(d.chanceParade() * 100) + " %)";
            case LIEN -> "+" + nb(Reglages.LIEN_PAR_RANG.get() * 100) + " % de dégâts par rang (actuel : +" + nb(d.bonusLien() * 100) + " %), à " + nb(Reglages.LIEN_DISTANCE.get()) + " blocs maximum";
            case VEX -> d.nombre(3) + " vex pendant " + Reglages.DUREE_VEX.get() + " s, toutes les " + nb(d.recharge(3) / 20.0) + " s";
        };
    }

    private void comportement(GuiGraphics g, Donnees d) {
        int x = x0 + 8;
        g.drawString(font, "Quand attaquer", x, y0 + 27, OR);
        for (int i = 0; i < 4; i++) {
            int n = i;
            bouton(g, x, y0 + 38 + i * 18, 140, 16, MODES[i], d.mode == i, true, () -> envoyer(Reseau.MODE, n), t(MODES_AIDE[i]));
        }
        int fx = x0 + 160, mode = Mth.clamp(d.mode, 0, 3);
        cadre(g, fx, y0 + 38, L - 168, 70, CREUX, BORD);
        g.drawString(font, MODES[mode], fx + 6, y0 + 43, OR);
        g.drawWordWrap(font, Component.literal(MODES_AIDE[mode]), fx + 6, y0 + 55, L - 180, TEXTE);
        g.drawString(font, "Attaque", x, y0 + 113, OR);
        for (int i = 0; i < 4; i++) choix(g, d, x + i * 76, y0 + 123, 72, ATTAQUES[i], ATTAQUES_REQUIS[i], d.attaque == i, Reseau.ATTAQUE, i);
        g.drawString(font, "Magie", x, y0 + 143, OR);
        for (int i = 0; i < 4; i++) choix(g, d, x + i * 76, y0 + 153, 72, MAGIES[i], MAGIES_REQUIS[i], d.magie == i, Reseau.MAGIE, i);
        g.drawString(font, "Élément", x, y0 + 173, OR);
        for (int i = 0; i < 4; i++) choix(g, d, x + i * 76, y0 + 183, 72, ELEMENTS[i], i == 0 ? null : d.competenceElement(i), d.element == i, Reseau.ELEMENT, i);
    }

    /** Liste des joueurs connectes, pour choisir l'ami du lien. */
    private void amis(GuiGraphics g, Donnees d) {
        g.drawString(font, "Lier mon épée à", x0 + 8, y0 + 27, OR);
        int n = 0;
        for (var p : minecraft.getConnection().getOnlinePlayers()) {
            var id = p.getProfile().getId();
            if (id.equals(minecraft.player.getUUID()) || n >= 21) continue;
            bouton(g, x0 + 8 + n % 3 * 101, y0 + 40 + n / 3 * 18, 98, 16, p.getProfile().getName(), id.equals(d.ami), true, () -> {
                Reseau.lier(id);
                choixAmi = false;
            });
            n++;
        }
        if (n == 0) g.drawCenteredString(font, "Aucun autre joueur connecté", x0 + L / 2, y0 + 85, SOMBRE);
        bouton(g, x0 + 8, y0 + 180, 148, 16, "Personne", false, d.ami != null, () -> {
            Reseau.lier(null);
            choixAmi = false;
        });
        bouton(g, x0 + 160, y0 + 180, 148, 16, "Retour", false, true, () -> choixAmi = false);
    }

    private void cibles(GuiGraphics g, Donnees d) {
        if (choixAmi) {
            amis(g, d);
            return;
        }
        boolean lien = d.a(Competence.LIEN);
        g.drawString(font, "Lien avec un ami", x0 + 162, y0 + 152, OR);
        bouton(g, x0 + 162, y0 + 163, 146, 16, !lien ? "À débloquer dans l'arbre" : d.ami == null ? "Choisir un ami" : d.amiNom + (Client.lie ? " (actif)" : " (pas actif)"), Client.lie, lien, () -> choixAmi = true,
                t("Vos épées visent la même cible et font +" + nb(d.bonusLien() * 100) + " % de dégâts. Ton épée n'attaque jamais cet ami."),
                t("Il faut vous choisir tous les deux et rester à moins de " + nb(Reglages.LIEN_DISTANCE.get()) + " blocs.", ChatFormatting.GRAY));
        boolean auto = d.mode == Donnees.AUTO;
        g.drawString(font, "Monstres", x0 + 8, y0 + 27, OR);
        g.drawString(font, "Autres créatures", x0 + 162, y0 + 27, OR);
        for (int i = 0; i < COLONNE_MONSTRES.length; i++) cible(g, d, COLONNE_MONSTRES[i], x0 + 8, y0 + 40 + i * 23);
        for (int i = 0; i < COLONNE_AUTRES.length; i++) cible(g, d, COLONNE_AUTRES[i], x0 + 162, y0 + 40 + i * 23);
        g.drawWordWrap(font, Component.literal("Jamais attaqués : villageois, gardes, PNJ, golems et animaux apprivoisés."), x0 + 162, y0 + 116, 144, GRIS);
        petit(g, auto ? "Ces cases s'appliquent au mode Automatique et aux sorts." : "Mode " + MODES[Mth.clamp(d.mode, 0, 3)] + " : seules Joueurs et les sorts suivent ces cases.",
                x0 + 8, y0 + H - 14, 0.75f, auto ? GRIS : 0xFFE07A5F);
    }

    private void cible(GuiGraphics g, Donnees d, int i, int x, int y) {
        boolean permis = i != Donnees.F_JOUEURS || Reglages.JOUEURS.get(), oui = permis && d.filtre(i);
        int vif = i == Donnees.F_JOUEURS ? 0xFFE0605A : VERT;
        cadre(g, x, y, 146, 20, oui ? 0xFF2C2537 : CREUX, oui ? vif : BORD);
        g.renderItem(new ItemStack(FILTRES_ICONES[i]), x + 3, y + 2);
        petit(g, FILTRES[i], x + 24, y + 6, Math.min(1, 98f / font.width(FILTRES[i])), oui ? TEXTE : GRIS);
        cadre(g, x + 130, y + 5, 10, 10, CREUX, oui ? vif : SOMBRE);
        if (oui) g.fill(x + 132, y + 7, x + 138, y + 13, vif);
        zone(x, y, 146, 20, permis ? () -> envoyer(Reseau.FILTRE, i) : null, t(FILTRES[i], ChatFormatting.GOLD), t(FILTRES_AIDE[i]),
                t(permis ? oui ? "Clique pour ne plus attaquer" : "Clique pour attaquer" : "Désactivé par le serveur", permis ? ChatFormatting.YELLOW : ChatFormatting.RED));
    }

    private void choix(GuiGraphics g, Donnees d, int x, int y, int l, String nom, Competence requis, boolean actif, byte type, int valeur) {
        boolean ok = requis == null || d.a(requis);
        List<Component> b = new ArrayList<>();
        if (requis != null) {
            b.add(t(requis.description));
            b.add(t(effet(d, requis), ChatFormatting.AQUA));
            if (!ok) b.add(t("À débloquer dans l'onglet Arbre", ChatFormatting.RED));
        } else b.add(t(type == Reseau.ATTAQUE ? "La lame vole jusqu'à la cible et la transperce." : type == Reseau.ELEMENT ? "Aucun élément sur les coups de l'épée." : "N'utilise aucune magie."));
        bouton(g, x, y, l, 17, nom, actif, ok, () -> envoyer(type, valeur), b.toArray(new Component[0]));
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
            curseur = curseurSous(mx, my);
            if (curseur >= 0) {
                glisserCurseur(mx);
                return true;
            }
            if (dansArbre(mx, my)) {
                glisse = true;
                parcours = 0;
                return true;
            }
            for (Zone z : zones) if (z.clic != null && z.contient(mx, my)) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
                setFocused(null);
                z.clic.run();
                return true;
            }
            if (onglet == 0 && !styles && mx >= x0 + 8 && mx < x0 + 108 && my >= y0 + 27 && my < y0 + (reglage ? 192 : 121)) {
                tourne = true;
                return true;
            }
        }
        return super.mouseClicked(mx, my, bouton);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int bouton, double dx, double dy) {
        if (curseur >= 0) {
            glisserCurseur(mx);
            return true;
        }
        if (tourne && reglage) vueDos = Mth.wrapDegrees(vueDos - (float) dx * 1.5f);
        else if (tourne) angle += (float) dx * 1.5f;
        if (glisse) {
            parcours += Math.abs(dx) + Math.abs(dy);
            deplacer(vueX + (float) dx, vueY + (float) dy);
            return true;
        }
        return tourne || super.mouseDragged(mx, my, bouton, dx, dy);
    }

    private static void deplacer(float x, float y) {
        vueX = Mth.clamp(x, -230 * zoom, 230 * zoom);
        vueY = Mth.clamp(y, -240 * zoom, 280 * zoom);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double cran) {
        if (onglet == 2) {
            defile += cran > 0 ? -16 : 16;
            return true;
        }
        int fin = curseurSous(mx, my);
        if (fin >= 0) {
            reglerPose(lame * 6 + fin, Client.donnees.pose[lame * 6 + fin] + (cran > 0 ? 1 : -1));
            return true;
        }
        if (!dansArbre(mx, my)) return super.mouseScrolled(mx, my, cran);
        float avant = zoom;
        zoom = Mth.clamp(zoom * (cran > 0 ? 1.15f : 1 / 1.15f), 0.4f, 1.6f);
        // Le point sous la souris reste en place
        float sx = (float) mx - x0 - L / 2f, sy = (float) my - y0 - 20 - (H - 21) / 2f, r = zoom / avant;
        deplacer(sx - (sx - vueX) * r, sy - (sy - vueY) * r);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int bouton) {
        tourne = false;
        if (curseur >= 0) {
            int i = lame * 6 + curseur;
            curseur = -1;
            reglerPose(i, Client.donnees.pose[i]);
            return true;
        }
        if (glisse) {
            glisse = false;
            // Un clic sans deplacement achete, un glissement ne fait que bouger la vue
            if (parcours < 4) for (Zone z : zones) if (z.clic != null && z.contient(mx, my)) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
                z.clic.run();
                break;
            }
            return true;
        }
        return super.mouseReleased(mx, my, bouton);
    }

    @Override
    public boolean keyPressed(int touche, int code, int modif) {
        if (champNom.isFocused() && touche != 256) {
            if (touche == 257 || touche == 335) baptiser();
            else champNom.keyPressed(touche, code, modif);
            return true;
        }
        if (Client.MENU.matches(touche, code)) {
            onClose();
            return true;
        }
        return super.keyPressed(touche, code, modif);
    }
}
