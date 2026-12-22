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
    private static final String VERSION = "4";
    private static final SimpleChannel CANAL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(EpeeFlottante.ID, "principal"), () -> VERSION, VERSION::equals, VERSION::equals);

    public static final byte ACHETER = 0, ATTAQUE = 1, MAGIE = 2, MODE = 3, FILTRE = 4, SKIN = 5, AMELIORER = 6, DEGAINER = 7, SORT = 8;
    public static final byte RICOCHET = 3;

    /** Progression complete, pour le joueur lui-meme. */
    public record Perso(CompoundTag donnees, boolean equipe, int recharge, int rechargeTotale) {}

    /** Ce que les autres voient. */
    public record Visuel(UUID joueur, boolean equipe, boolean enMain, boolean seconde, String skin) {}

    public record Frappe(int joueur, int cible, byte type, byte lame, int duree) {}

    /** Un coup de foudre a cet endroit. */
    public record Foudre(double x, double y, double z) {}

    /** Demande du client, toujours verifiee par le serveur. */
    public record Action(byte type, int valeur) {}

    static void enregistrer() {
        Optional<NetworkDirection> client = Optional.of(NetworkDirection.PLAY_TO_CLIENT);
        CANAL.registerMessage(0, Perso.class, (m, b) -> { b.writeNbt(m.donnees); b.writeBoolean(m.equipe); b.writeVarInt(m.recharge); b.writeVarInt(m.rechargeTotale); },
                b -> new Perso(b.readNbt(), b.readBoolean(), b.readVarInt(), b.readVarInt()), (m, c) -> chezClient(c, () -> () -> fr.rp.epeeflottante.client.Client.perso(m)), client);
        CANAL.registerMessage(1, Visuel.class,
                (m, b) -> { b.writeUUID(m.joueur); b.writeBoolean(m.equipe); b.writeBoolean(m.enMain); b.writeBoolean(m.seconde); b.writeUtf(m.skin); },
                b -> new Visuel(b.readUUID(), b.readBoolean(), b.readBoolean(), b.readBoolean(), b.readUtf()),
                (m, c) -> chezClient(c, () -> () -> fr.rp.epeeflottante.client.Client.visuel(m)), client);
        CANAL.registerMessage(2, Frappe.class,
                (m, b) -> { b.writeVarInt(m.joueur); b.writeVarInt(m.cible); b.writeByte(m.type); b.writeByte(m.lame); b.writeVarInt(m.duree); },
                b -> new Frappe(b.readVarInt(), b.readVarInt(), b.readByte(), b.readByte(), b.readVarInt()),
                (m, c) -> chezClient(c, () -> () -> fr.rp.epeeflottante.client.Client.frappe(m)), client);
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

    public static void demander(byte type, int valeur) { CANAL.sendToServer(new Action(type, valeur)); }

    private Reseau() {}
}
