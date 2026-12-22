package fr.rp.detecteur;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.*;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Detecteur : clic droit = entites, coffres et spawners en surbrillance a travers les murs,
 * visibles du seul utilisateur. Cote serveur uniquement : l'objet est une boussole de recuperation
 * marquee par NBT et la surbrillance n'existe que dans les paquets envoyes a ce joueur (rien n'est
 * ajoute au monde ni modifie sur les entites).
 * Compile directement avec les noms SRG (m_..., f_...) : voir compiler.sh.
 */
@Mod("detecteur")
public class Detecteur {
    private static final String NBT_RAYON = "RpDetecteurRayon";
    private static final int RAYON_DEFAUT = 48, RAYON_MAX = 96;
    private static final int DUREE = 20 * 20, INTERVALLE = 10;
    private static final int MAX_BLOCS = 300, MAX_ENTITES = 500;

    private static final EntityDataAccessor<Byte> DRAPEAUX = new EntityDataAccessor<>(0, EntityDataSerializers.f_135027_);
    private static final byte BRILLE = 0x40;

    private enum Genre {
        COFFRE("coffre", ChatFormatting.GOLD), SPAWNER("spawner", ChatFormatting.LIGHT_PURPLE),
        WAGONNET("wagonnet", ChatFormatting.AQUA), OBJET("objet", ChatFormatting.YELLOW),
        MONSTRE("monstre", ChatFormatting.RED), AUTRE("autre", ChatFormatting.WHITE);

        final String nom;
        final ChatFormatting couleur;
        final PlayerTeam equipe; // equipe fictive, connue du seul client : donne sa couleur au contour

        Genre(String nom, ChatFormatting couleur) {
            this.nom = nom;
            this.couleur = couleur;
            this.equipe = new PlayerTeam(new Scoreboard(), "rpdetect_" + name().toLowerCase(Locale.ROOT));
            this.equipe.m_83351_(couleur);
        }

        static Genre de(Entity e) {
            if (e instanceof AbstractMinecart) return WAGONNET;
            if (e instanceof ItemEntity) return OBJET;
            if (e instanceof Enemy) return MONSTRE;
            return AUTRE;
        }
    }

    private static final class Session {
        final ServerPlayer joueur;
        final ServerLevel monde;
        int rayon, reste;
        final Map<BlockPos, Integer> blocs = new HashMap<>(); // position -> id de l'entite d'affichage
        final Map<Integer, Entity> entites = new HashMap<>();

        Session(ServerPlayer j) {
            joueur = j;
            monde = j.m_284548_();
        }
    }

    private final Map<UUID, Session> sessions = new HashMap<>();

    public Detecteur() {
        MinecraftForge.EVENT_BUS.register(this);
    }

    // --- Objet et commande ---------------------------------------------------

    @SubscribeEvent
    public void commandes(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.m_82127_("detecteur")
            .requires(s -> s.m_6761_(2))
            .executes(c -> donner(c.getSource().m_81375_(), RAYON_DEFAUT))
            .then(Commands.m_82129_("rayon", IntegerArgumentType.integer(8, RAYON_MAX))
                .executes(c -> donner(c.getSource().m_81375_(), IntegerArgumentType.getInteger(c, "rayon")))));
    }

    private static int donner(ServerPlayer j, int rayon) throws CommandSyntaxException {
        ItemStack objet = new ItemStack(Items.f_220211_);
        CompoundTag tag = TagParser.m_129359_("{Enchantments:[{}],display:{"
            + "Name:'{\"text\":\"D\u00e9tecteur\",\"color\":\"aqua\",\"italic\":false}',Lore:["
            + "'{\"text\":\"Clic droit : r\u00e9v\u00e8le ce qui t\\'entoure (" + rayon + " blocs)\",\"color\":\"gray\",\"italic\":false}',"
            + "'{\"text\":\"Accroupi + clic droit : \u00e9teindre\",\"color\":\"gray\",\"italic\":false}']}}");
        tag.m_128405_(NBT_RAYON, rayon);
        objet.m_41751_(tag);
        if (!j.m_36356_(objet)) j.m_36176_(objet, false);
        return 1;
    }

    @SubscribeEvent
    public void clicDroit(PlayerInteractEvent.RightClickItem e) {
        if (!(e.getEntity() instanceof ServerPlayer j)) return;
        CompoundTag tag = e.getItemStack().m_41783_();
        if (tag == null || !e.getItemStack().m_150930_(Items.f_220211_)) return;
        int rayon = Math.min(tag.m_128451_(NBT_RAYON), RAYON_MAX);
        if (rayon <= 0) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.SUCCESS);

        Session s = sessions.get(j.m_20148_());
        if (j.m_6144_()) {
            if (s != null) {
                sessions.remove(j.m_20148_());
                fin(s);
            }
            j.m_5661_(texte("D\u00e9tecteur \u00e9teint", ChatFormatting.GRAY), true);
            return;
        }
        if (s != null && !valide(s)) {
            fin(s);
            s = null;
        }
        if (s == null) {
            s = new Session(j);
            sessions.put(j.m_20148_(), s);
            for (Genre g : Genre.values()) envoyer(j, ClientboundSetPlayerTeamPacket.m_179332_(g.equipe, true));
        }
        s.rayon = rayon;
        s.reste = DUREE;
        actualiser(s);
    }

    // --- Cycle de vie ----------------------------------------------------------

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || sessions.isEmpty()) return;
        for (Iterator<Session> it = sessions.values().iterator(); it.hasNext(); ) {
            Session s = it.next();
            if (--s.reste <= 0 || !valide(s)) {
                it.remove();
                fin(s);
            } else if (s.reste % INTERVALLE == 0) {
                actualiser(s);
            }
        }
    }

    @SubscribeEvent
    public void deconnexion(PlayerEvent.PlayerLoggedOutEvent e) {
        sessions.remove(e.getEntity().m_20148_());
    }

    @SubscribeEvent
    public void arret(ServerStoppedEvent e) {
        sessions.clear();
    }

    /** Faux apres une mort (nouvel objet joueur) ou un changement de dimension. */
    private static boolean valide(Session s) {
        return !s.joueur.m_213877_() && s.joueur.m_284548_() == s.monde;
    }

    private static void fin(Session s) {
        // apres une mort, la connexion est passee au nouvel objet joueur mais reste la meme
        if (!s.blocs.isEmpty()) envoyer(s.joueur, retrait(s.blocs.values()));
        if (s.joueur.m_284548_() == s.monde)
            for (Entity x : s.entites.values()) if (!x.m_213877_()) drapeaux(s.joueur, x, false);
        for (Genre g : Genre.values()) envoyer(s.joueur, ClientboundSetPlayerTeamPacket.m_179326_(g.equipe));
    }

    // --- Detection ---------------------------------------------------------------

    private static void actualiser(Session s) {
        int[] nombre = new int[Genre.values().length];
        actualiserBlocs(s, nombre);
        actualiserEntites(s, nombre);

        MutableComponent c = Component.m_237113_("");
        boolean vide = true;
        for (Genre g : Genre.values()) {
            int n = nombre[g.ordinal()];
            if (n == 0) continue;
            if (!vide) c.m_130946_("  ");
            c.m_7220_(texte(n + " " + g.nom + (n > 1 ? "s" : ""), g.couleur));
            vide = false;
        }
        s.joueur.m_5661_(vide ? texte("Rien \u00e0 " + s.rayon + " blocs", ChatFormatting.GRAY) : c, true);
    }

    private static void actualiserBlocs(Session s, int[] nombre) {
        Vec3 ici = s.joueur.m_20182_();
        double r2 = (double) s.rayon * s.rayon;
        List<BlockEntity> trouves = new ArrayList<>();
        int cx1 = (int) Math.floor(ici.f_82479_ - s.rayon) >> 4, cx2 = (int) Math.floor(ici.f_82479_ + s.rayon) >> 4;
        int cz1 = (int) Math.floor(ici.f_82481_ - s.rayon) >> 4, cz2 = (int) Math.floor(ici.f_82481_ + s.rayon) >> 4;
        for (int x = cx1; x <= cx2; x++) for (int z = cz1; z <= cz2; z++) {
            LevelChunk chunk = s.monde.m_7726_().m_7131_(x, z); // null si non charge : on ne charge rien
            if (chunk == null) continue;
            for (BlockEntity b : chunk.m_62954_().values())
                if (b.m_58899_().m_203193_(ici) <= r2 && genre(b) != null) trouves.add(b);
        }
        trouves.sort(Comparator.comparingDouble(b -> b.m_58899_().m_203193_(ici)));
        if (trouves.size() > MAX_BLOCS) trouves = trouves.subList(0, MAX_BLOCS);

        Set<BlockPos> presents = new HashSet<>();
        for (BlockEntity b : trouves) {
            Genre g = genre(b);
            nombre[g.ordinal()]++;
            presents.add(b.m_58899_());
            if (!s.blocs.containsKey(b.m_58899_())) {
                Display.BlockDisplay d = afficheur(s.monde, b.m_58899_(), g);
                if (d == null) continue;
                envoyer(s.joueur, d.m_5654_());
                envoyer(s.joueur, new ClientboundSetEntityDataPacket(d.m_19879_(), d.m_20088_().m_252804_()));
                s.blocs.put(b.m_58899_(), d.m_19879_());
            }
        }
        List<Integer> partis = new ArrayList<>();
        s.blocs.entrySet().removeIf(x -> !presents.contains(x.getKey()) && partis.add(x.getValue()));
        if (!partis.isEmpty()) envoyer(s.joueur, retrait(partis));
    }

    /** null si le bloc n'est ni un coffre ni un spawner. Couvre aussi les coffres des mods (Lootr, Quark...). */
    private static Genre genre(BlockEntity b) {
        if (b instanceof SpawnerBlockEntity) return Genre.SPAWNER;
        if (b instanceof ChestBlockEntity || b instanceof BarrelBlockEntity || b instanceof ShulkerBoxBlockEntity
            || b instanceof EnderChestBlockEntity || b.m_58900_().m_204336_(Tags.Blocks.CHESTS)
            || b.m_58900_().m_204336_(Tags.Blocks.BARRELS)) return Genre.COFFRE;
        String id = BuiltInRegistries.f_256975_.m_7981_(b.m_58900_().m_60734_()).m_135815_();
        if (id.contains("spawner")) return Genre.SPAWNER;
        return id.contains("chest") ? Genre.COFFRE : null;
    }

    /** Petit bloc lumineux cache dans le vrai bloc. Jamais ajoute au monde : seul son paquet est envoye. */
    private static Display.BlockDisplay afficheur(ServerLevel monde, BlockPos p, Genre g) {
        Display.BlockDisplay d = EntityType.f_268573_.m_20615_(monde);
        if (d == null) return null;
        try {
            d.m_20258_(TagParser.m_129359_("{Glowing:1b,glow_color_override:" + g.couleur.m_126665_()
                + ",block_state:{Name:\"" + (g == Genre.SPAWNER ? "minecraft:spawner" : "minecraft:oak_planks") + "\"}"
                + ",transformation:{translation:[-0.4f,-0.4f,-0.4f],scale:[0.8f,0.8f,0.8f],"
                + "left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f]}}"));
        } catch (CommandSyntaxException ex) {
            throw new IllegalStateException(ex);
        }
        d.m_6034_(p.m_123341_() + 0.5, p.m_123342_() + 0.45, p.m_123343_() + 0.5);
        return d;
    }

    private static void actualiserEntites(Session s, int[] nombre) {
        double r2 = (double) s.rayon * s.rayon;
        List<Entity> trouvees = s.monde.m_6249_(s.joueur, s.joueur.m_20191_().m_82400_(s.rayon), x ->
            x.m_20280_(s.joueur) <= r2 && !(x instanceof Display || x instanceof Marker || x instanceof Interaction
                || x instanceof HangingEntity || x instanceof ExperienceOrb));
        trouvees.sort(Comparator.comparingDouble(x -> x.m_20280_(s.joueur)));
        if (trouvees.size() > MAX_ENTITES) trouvees = trouvees.subList(0, MAX_ENTITES);

        Set<Integer> presentes = new HashSet<>();
        for (Entity x : trouvees) {
            Genre g = Genre.de(x);
            nombre[g.ordinal()]++;
            presentes.add(x.m_19879_());
            boolean nouvelle = s.entites.put(x.m_19879_(), x) == null;
            // la couleur passe par une equipe : on ne touche pas aux joueurs ni aux entites qui en ont deja une
            if (nouvelle && g != Genre.AUTRE && !(x instanceof Player) && x.m_5647_() == null)
                envoyer(s.joueur, ClientboundSetPlayerTeamPacket.m_179328_(g.equipe, x.m_6302_(),
                    ClientboundSetPlayerTeamPacket.Action.ADD));
            // renvoye a chaque passage : le serveur ecrase ces drapeaux des que l'entite change d'etat
            drapeaux(s.joueur, x, true);
        }
        s.entites.entrySet().removeIf(x -> {
            if (presentes.contains(x.getKey())) return false;
            if (!x.getValue().m_213877_()) drapeaux(s.joueur, x.getValue(), false);
            return true;
        });
    }

    // --- Paquets -------------------------------------------------------------------

    private static void drapeaux(ServerPlayer j, Entity x, boolean brille) {
        byte vrais = x.m_20088_().m_135370_(DRAPEAUX);
        byte v = brille ? (byte) (vrais | BRILLE) : vrais;
        envoyer(j, new ClientboundSetEntityDataPacket(x.m_19879_(),
            List.of(SynchedEntityData.DataValue.m_252847_(DRAPEAUX, v))));
    }

    private static Packet<?> retrait(Collection<Integer> ids) {
        return new ClientboundRemoveEntitiesPacket(ids.stream().mapToInt(Integer::intValue).toArray());
    }

    private static void envoyer(ServerPlayer j, Packet<?> p) {
        j.f_8906_.m_9829_(p);
    }

    private static MutableComponent texte(String s, ChatFormatting couleur) {
        return Component.m_237113_(s).m_130940_(couleur);
    }
}
