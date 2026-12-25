package fr.rp.epeeflottante;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class Reseau {
    private static final String VERSION = "11";
    private static final SimpleChannel CANAL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(EpeeFlottante.ID, "principal"), () -> VERSION, VERSION::equals, VERSION::equals);

    public static final byte ACHETER = 0, ATTAQUE = 1, MAGIE = 2, MODE = 3, FILTRE = 4, SKIN = 5, AMELIORER = 6, DEGAINER = 7, SORT = 8, EVEIL = 9, ELEMENT = 10, POSE = 11, RELIQUE = 12, ULTIME = 13, ULTIME_COUPER = 14, COULEUR = 15, EFFET = 16;
    public static final byte RICOCHET = 3, PARADE = 4;

    /** Progression complete, pour le joueur lui-meme. */
    public record Perso(CompoundTag donnees, boolean equipe, int recharge, int rechargeTotale, boolean lie) {}

    /** Ce que les autres voient. */
    public record Visuel(UUID joueur, boolean equipe, boolean enMain, boolean seconde, byte element, byte couleur, byte effet, java.util.List<Integer> poses, String skin) {}

    public record Frappe(int joueur, int cible, byte type, byte lame, int duree) {}

    /** Les 9 lames autour d'un joueur ; debut = jouer l'animation du totem. */
    public record Eveil(UUID joueur, int duree, boolean debut) {}

    /** Les souvenirs de l'epee, envoyes seulement quand ils changent. */
    public record Journal(CompoundTag liste) {}

    /** Le joueur baptise son epee. */
    public record Nom(String nom) {}

    /** Le joueur choisit l'ami de son lien, null pour personne. */
    public record Ami(UUID ami) {}

    /** Attente restante des pouvoirs ultimes, en ticks. */
    public record Attentes(int explosion, int foudre) {}

    /** Un arc electrique entre deux points. */
    public record Arc(net.minecraft.world.phys.Vec3 de, net.minecraft.world.phys.Vec3 a) {}

    /** Un coup de foudre a cet endroit. */
    public record Foudre(double x, double y, double z) {}

    /** Demande du client, toujours verifiee par le serveur. */
    public record Action(byte type, int valeur) {}

    private static java.util.List<Integer> lirePoses(net.minecraft.network.FriendlyByteBuf b) {
        Integer[] p = new Integer[12];
        for (int i = 0; i < 12; i++) p[i] = (int) b.readShort();
        return java.util.List.of(p);
    }

    static void enregistrer() {
        Optional<NetworkDirection> client = Optional.of(NetworkDirection.PLAY_TO_CLIENT);
        CANAL.registerMessage(0, Perso.class, (m, b) -> { b.writeNbt(m.donnees); b.writeBoolean(m.equipe); b.writeVarInt(m.recharge); b.writeVarInt(m.rechargeTotale); b.writeBoolean(m.lie); },
                b -> new Perso(b.readNbt(), b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readBoolean()), (m, c) -> chezClient(c, () -> () -> fr.rp.epeeflottante.client.Client.perso(m)), client);
        CANAL.registerMessage(1, Visuel.class,
                (m, b) -> { b.writeUUID(m.joueur); b.writeBoolean(m.equipe); b.writeBoolean(m.enMain); b.writeBoolean(m.seconde); b.writeByte(m.element); b.writeByte(m.couleur); b.writeByte(m.effet); m.poses.forEach(b::writeShort); b.writeUtf(m.skin); },
                b -> new Visuel(b.readUUID(), b.readBoolean(), b.readBoolean(), b.readBoolean(), b.readByte(), b.readByte(), b.readByte(), lirePoses(b), b.readUtf()),
                (m, c) -> chezClient(c, () -> () -> fr.rp.epeeflottante.client.Client.visuel(m)), client);
        CANAL.registerMessage(2, Frappe.class,
                (m, b) -> { b.writeVarInt(m.joueur); b.writeVarInt(m.cible); b.writeByte(m.type); b.writeByte(m.lame); b.writeVarInt(m.duree); },
                b -> new Frappe(b.readVarInt(), b.readVarInt(), b.readByte(), b.readByte(), b.readVarInt()),
                (m, c) -> chezClient(c, () -> () -> fr.rp.epeeflottante.client.Client.frappe(m)), client);
        CANAL.registerMessage(5, Eveil.class, (m, b) -> { b.writeUUID(m.joueur); b.writeVarInt(m.duree); b.writeBoolean(m.debut); },
                b -> new Eveil(b.readUUID(), b.readVarInt(), b.readBoolean()),
                (m, c) -> chezClient(c, () -> () -> fr.rp.epeeflottante.client.Client.eveil(m)), client);
        CANAL.registerMessage(6, Journal.class, (m, b) -> b.writeNbt(m.liste), b -> new Journal(b.readNbt()),
                (m, c) -> chezClient(c, () -> () -> fr.rp.epeeflottante.client.Client.journal(m)), client);
        CANAL.registerMessage(7, Nom.class, (m, b) -> b.writeUtf(m.nom, 64), b -> new Nom(b.readUtf(64)), (m, c) -> {
            ServerPlayer j = c.get().getSender();
            c.get().enqueueWork(() -> { if (j != null) Combat.baptiser(j, m.nom); });
            c.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CANAL.registerMessage(8, Ami.class, (m, b) -> { b.writeBoolean(m.ami != null); if (m.ami != null) b.writeUUID(m.ami); },
                b -> new Ami(b.readBoolean() ? b.readUUID() : null), (m, c) -> {
            ServerPlayer j = c.get().getSender();
            c.get().enqueueWork(() -> { if (j != null) Combat.lier(j, m.ami); });
            c.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CANAL.registerMessage(9, Arc.class, (m, b) -> { for (var v : new net.minecraft.world.phys.Vec3[]{m.de, m.a}) { b.writeDouble(v.x); b.writeDouble(v.y); b.writeDouble(v.z); } },
                b -> new Arc(new net.minecraft.world.phys.Vec3(b.readDouble(), b.readDouble(), b.readDouble()), new net.minecraft.world.phys.Vec3(b.readDouble(), b.readDouble(), b.readDouble())),
                (m, c) -> chezClient(c, () -> () -> fr.rp.epeeflottante.client.Client.arc(m)), client);
        CANAL.registerMessage(10, Attentes.class, (m, b) -> { b.writeVarInt(m.explosion); b.writeVarInt(m.foudre); }, b -> new Attentes(b.readVarInt(), b.readVarInt()),
                (m, c) -> chezClient(c, () -> () -> fr.rp.epeeflottante.client.Client.attentes(m)), client);
        CANAL.registerMessage(4, Foudre.class, (m, b) -> { b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z); },
                b -> new Foudre(b.readDouble(), b.readDouble(), b.readDouble()),
                (m, c) -> chezClient(c, () -> () -> fr.rp.epeeflottante.client.Client.foudre(m)), client);
        CANAL.registerMessage(3, Action.class, (m, b) -> { b.writeByte(m.type); b.writeVarInt(m.valeur); },
                b -> new Action(b.readByte(), b.readVarInt()), (m, c) -> {
                    ServerPlayer j = c.get().getSender();
                    c.get().enqueueWork(() -> { if (j != null) Combat.action(j, m); });
                    c.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    private static void chezClient(Supplier<NetworkEvent.Context> c, Supplier<Runnable> r) {
        c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, r));
        c.get().setPacketHandled(true);
    }

    static void a(ServerPlayer j, Object m) { CANAL.send(PacketDistributor.PLAYER.with(() -> j), m); }

    static void autour(ServerPlayer j, Object m) { CANAL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> j), m); }

    public static void baptiser(String nom) { CANAL.sendToServer(new Nom(nom)); }

    public static void lier(UUID ami) { CANAL.sendToServer(new Ami(ami)); }

    public static void demander(byte type, int valeur) { CANAL.sendToServer(new Action(type, valeur)); }

    private Reseau() {}
}
