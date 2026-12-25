package fr.rp.epeeflottante.client;

import com.mojang.blaze3d.platform.InputConstants;
import fr.rp.epeeflottante.Combat;
import fr.rp.epeeflottante.Donnees;
import fr.rp.epeeflottante.EpeeFlottante;
import fr.rp.epeeflottante.Reseau;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/** Etat cote client : ma progression, et l'epee de chaque joueur visible. */
@Mod.EventBusSubscriber(modid = EpeeFlottante.ID, value = Dist.CLIENT)
public final class Client {
    /** Point-virgule en QWERTY = touche M en AZERTY, libre dans le pack. */
    static final KeyMapping MENU = new KeyMapping(EpeeFlottante.TOUCHE, KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, InputConstants.KEY_SEMICOLON, "key.categories.epeeflottante");

    /** Touche a gauche du 1 : ² en AZERTY. */
    static final KeyMapping DEGAINER = new KeyMapping(EpeeFlottante.TOUCHE_MAIN, KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, InputConstants.KEY_GRAVE, "key.categories.epeeflottante");

    static Donnees donnees = new Donnees();
    static boolean equipe;
    static final Map<UUID, Lame> LAMES = new HashMap<>();
    static int ticks;
    /** Recharge de la magie, en ticks. */
    static int recharge, rechargeTotale;
    /** Attente de chaque pouvoir ultime, en ticks. */
    static final int[] ATTENTES = new int[fr.rp.epeeflottante.Ultime.values().length];
    /** L'ami du lien est a cote. */
    static boolean lie;
    private static final int COMBAT = 60;
    /** Tick jusqu'auquel mes epees sont considerees en train d'attaquer. */
    private static int finCombat;

    /** Les icones a cote de la barre d'objets : epee en main, attaque en cours ou Eveil. */
    static boolean iconesVisibles() {
        Minecraft mc = Minecraft.getInstance();
        Lame l = mc.player == null ? null : LAMES.get(mc.player.getUUID());
        return enMain() || ticks < finCombat || l != null && l.eveille();
    }

    static final class Lame {
        boolean equipe, enMain, seconde;
        int element, couleur, effet, debutEveil, finEveil;
        java.util.List<Integer> poses = new Donnees().poses();
        ItemStack skin = ItemStack.EMPTY;
        final Rendu.Vol[] vols = new Rendu.Vol[2 + Combat.LAMES_EVEIL];

        boolean eveille() { return ticks < finEveil; }

        /** Lames a dessiner : 0 et 1 en temps normal, 2 a 10 pendant l'Eveil. */
        int premiere() { return eveille() ? 2 : enMain ? 1 : 0; }

        int derniere() { return eveille() ? vols.length : seconde ? 2 : 1; }
    }

    @Mod.EventBusSubscriber(modid = EpeeFlottante.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    static final class Touches {
        @SubscribeEvent
        public static void touches(RegisterKeyMappingsEvent ev) {
            ev.register(MENU);
            ev.register(DEGAINER);
        }

        @SubscribeEvent
        public static void modeles(ModelEvent.ModifyBakingResult ev) {
            ev.getModels().computeIfPresent(new ModelResourceLocation(EpeeFlottante.EPEE.getId(), "inventory"), (id, m) -> new ModeleEpee(m));
        }

        @SubscribeEvent
        public static void affichage(RegisterGuiOverlaysEvent ev) { ev.registerAboveAll("recharge_magie", Jauge::dessiner); }
    }

    public static void perso(Reseau.Perso m) {
        java.util.List<net.minecraft.nbt.CompoundTag> souvenirs = donnees.ame.journal;
        donnees = Donnees.lire(m.donnees());
        donnees.ame.journal.addAll(souvenirs);
        equipe = m.equipe();
        recharge = m.recharge();
        rechargeTotale = m.rechargeTotale();
        lie = m.lie();
    }

    public static void attentes(Reseau.Attentes m) {
        ATTENTES[fr.rp.epeeflottante.Ultime.EXPLOSION.ordinal()] = m.explosion();
        ATTENTES[fr.rp.epeeflottante.Ultime.FOUDRE.ordinal()] = m.foudre();
    }

    public static void journal(Reseau.Journal m) {
        donnees.ame.journal.clear();
        net.minecraft.nbt.ListTag l = m.liste().getList("l", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) donnees.ame.journal.add(l.getCompound(i));
    }

    public static void visuel(Reseau.Visuel m) {
        Lame l = LAMES.computeIfAbsent(m.joueur(), u -> new Lame());
        l.equipe = m.equipe();
        l.enMain = m.enMain();
        l.seconde = m.seconde();
        l.element = m.element();
        l.couleur = m.couleur();
        l.effet = m.effet();
        l.poses = m.poses();
        l.skin = apparence(m.skin());
    }

    public static void eveil(Reseau.Eveil m) {
        Minecraft mc = Minecraft.getInstance();
        Lame l = LAMES.computeIfAbsent(m.joueur(), u -> new Lame());
        l.debutEveil = m.debut() ? ticks : ticks - 20;
        l.finEveil = ticks + m.duree();
        Entity joueur = mc.level == null ? null : mc.level.getPlayerByUUID(m.joueur());
        if (!m.debut() || joueur == null) return;
        // Comme le totem : particules autour du joueur, et l'epee qui surgit a l'ecran
        mc.particleEngine.createTrackingEmitter(joueur, ParticleTypes.TOTEM_OF_UNDYING, 30);
        if (joueur == mc.player && !l.skin.isEmpty()) mc.gameRenderer.displayItemActivation(l.skin);
    }

    public static void foudre(Reseau.Foudre m) { Rendu.foudre(new Vec3(m.x(), m.y(), m.z())); }

    public static void arc(Reseau.Arc m) { Rendu.arc(m.de(), m.a()); }

    /** Le clic droit doit-il lancer un sort ? (sinon il reste libre pour le bouclier) */
    public static boolean sortPret() { return donnees.magie > 0 && recharge <= 0; }

    public static boolean sansMagie() { return donnees.magie <= 0; }

    static boolean enMain() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getMainHandItem().is(EpeeFlottante.EPEE.get());
    }

    /** Maj + molette, epee en main : sort suivant ou precedent parmi ceux debloques. */
    @SubscribeEvent
    public static void molette(InputEvent.MouseScrollingEvent ev) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || !enMain() || !Screen.hasShiftDown() || ev.getScrollDelta() == 0) return;
        ev.setCanceled(true);
        changerSort(ev.getScrollDelta() < 0);
    }

    private static void changerSort(boolean suivant) {
        Minecraft mc = Minecraft.getInstance();
        int n = Donnees.SORTS.length, pas = suivant ? 1 : n - 1, i = donnees.sort();
        if (i < 0) i = pas == 1 ? n - 1 : 0;
        for (int k = 0; k < n; k++) {
            i = (i + pas) % n;
            if (!donnees.sortConnu(i)) continue;
            donnees.choisirSort(i);
            Reseau.demander(Reseau.SORT, i);
            mc.gui.setOverlayMessage(Component.literal(Donnees.NOMS_SORTS[i]).withStyle(ChatFormatting.LIGHT_PURPLE), false);
            return;
        }
        mc.gui.setOverlayMessage(Component.literal("Aucune magie débloquée"), false);
    }

    @SubscribeEvent
    public static void bulle(ItemTooltipEvent ev) {
        if (!ev.getItemStack().is(EpeeFlottante.EPEE.get()) || Minecraft.getInstance().level == null) return;
        ev.getToolTip().add(Component.literal(String.format(Locale.FRENCH, "En main : %.0f dégâts, %.1f coups/s", donnees.degatsMain(), donnees.vitesseMain())).withStyle(ChatFormatting.DARK_GREEN));
    }

    public static void frappe(Reseau.Frappe m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (mc.player != null && m.joueur() == mc.player.getId()) finCombat = ticks + COMBAT;
        Entity cible = mc.level.getEntity(m.cible()), joueur = mc.level.getEntity(m.joueur());
        if (cible == null || joueur == null) return;
        Lame l = LAMES.get(joueur.getUUID());
        int i = m.lame();
        if (l != null && i >= 0 && i < l.vols.length) l.vols[i] = Rendu.vol(joueur, l, i, cible, m.type(), m.duree());
    }

    /** L'objet a dessiner ; l'epee d'origine si le mod du skin a disparu. */
    static ItemStack apparence(String skin) {
        ResourceLocation id = skin.isEmpty() ? null : ResourceLocation.tryParse(skin);
        Item i = id != null && ForgeRegistries.ITEMS.containsKey(id) ? ForgeRegistries.ITEMS.getValue(id) : EpeeFlottante.EPEE.get();
        return new ItemStack(i);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (!mc.isPaused()) {
            ticks++;
            if (recharge > 0) recharge--;
            for (int i = 0; i < ATTENTES.length; i++) if (ATTENTES[i] > 0) ATTENTES[i]--;
            Rendu.tick(mc);
        }
        while (DEGAINER.consumeClick()) Reseau.demander(Screen.hasShiftDown() ? Reseau.EVEIL : Reseau.DEGAINER, 0);
        while (MENU.consumeClick()) if (mc.screen == null) mc.setScreen(new EcranEpee());
    }

    @SubscribeEvent
    public static void sortie(ClientPlayerNetworkEvent.LoggingOut ev) {
        LAMES.clear();
        finCombat = 0;
        donnees = new Donnees();
        equipe = false;
        lie = false;
    }

    private Client() {}
}
