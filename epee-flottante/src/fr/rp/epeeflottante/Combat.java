package fr.rp.epeeflottante;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraftforge.event.TickEvent;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotResult;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;

/** Tout ce que fait l'epee cote serveur. */
@Mod.EventBusSubscriber(modid = EpeeFlottante.ID)
public final class Combat {
    /** Duree du vol de la lame jusqu'a la cible, identique a l'animation du client. */
    public static final int VOL = 6;
    private static final int MEMOIRE = 200;
    private static final String MARQUE = "epeeflottante", VEX_ALLIE = "vex_allie", EMPLACEMENT = "epee_flottante";
    private static final UUID VITESSE = UUID.fromString("5b0fd3a1-6d0e-4c0b-9b47-0c8f6c3f1e52");

    private static final UUID DEGATS_MAIN = UUID.fromString("5b0fd3a1-6d0e-4c0b-9b47-0c8f6c3f1e53"),
            CADENCE_MAIN = UUID.fromString("5b0fd3a1-6d0e-4c0b-9b47-0c8f6c3f1e54"), ALLONGE_MAIN = UUID.fromString("5b0fd3a1-6d0e-4c0b-9b47-0c8f6c3f1e55");

    private record Impact(int tick, LivingEntity cible, int type, float degats) {}

    /** Un coup de foudre a venir, sur une creature ou, si cible est null, sur un endroit. */
    private record Foudre(int tick, LivingEntity cible, Vec3 pos) {}

    private static final class Etat {
        final Donnees d;
        Reseau.Visuel visuel;
        /** Epee portee, dans le dos ou en main. */
        boolean equipe, enMain;
        /** Dernier coup recu par chaque monstre pendant un ricochet, commun aux deux lames. */
        final Map<Integer, Integer> touches = new HashMap<>();
        final int[] recharge = new int[2];
        int rechargeMagie, rechargeTotale, finVex;
        LivingEntity frappee, agresseur;
        int tickFrappee, tickAgresseur;
        final List<Impact> impacts = new ArrayList<>();
        final List<Foudre> foudres = new ArrayList<>();
        /** Derniere cible de chaque lame pendant un ricochet, null quand elle est au repos. */
        final LivingEntity[] chaine = new LivingEntity[2];
        final List<Vex> vex = new ArrayList<>();

        Etat(Donnees d) { this.d = d; }
    }

    private static final Map<UUID, Etat> ETATS = new HashMap<>();
    /** Vrai pendant un coup de l'epee, pour ne pas le confondre avec un coup du joueur. */
    private static boolean coupDeLEpee;

    private static Etat etat(ServerPlayer j) { return ETATS.computeIfAbsent(j.getUUID(), u -> new Etat(Donnees.charger(j))); }

    // ------------------------------------------------------------------ cibles

    /** Jamais touches, quel que soit le mode. */
    private static boolean intouchable(ServerPlayer j, LivingEntity e) {
        if (!e.isAlive() || e.isInvulnerable() || e instanceof Player || e instanceof AbstractVillager || e instanceof AbstractGolem
                || e instanceof ArmorStand || e.getTags().contains(MARQUE) || e.getTags().contains(VEX_ALLIE) || j.isAlliedTo(e)) return true;
        if (e instanceof OwnableEntity o && o.getOwnerUUID() != null) return true;
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
        for (String p : Reglages.PROTEGES.get()) if (p.equals(id.toString()) || p.equals(id.getNamespace() + ":*")) return true;
        return false;
    }

    /** Case du menu correspondant a cette creature, -1 si le mode auto ne doit pas l'attaquer. */
    private static int categorie(ServerPlayer j, LivingEntity e) {
        if (e instanceof Enemy) {
            // Endermen, piglins... : seulement s'ils s'en prennent au joueur
            if ((e instanceof NeutralMob || e instanceof AbstractPiglin) && ((Mob) e).getTarget() != j) return -1;
            if (e.getMaxHealth() >= 150) return 4;
            if (e instanceof Creeper) return 3;
            if (e instanceof Raider || e instanceof Vex || e.getMobType() == MobType.ILLAGER) return 2;
            if (e.getMobType() == MobType.UNDEAD) return 0;
            if (e.getMobType() == MobType.ARTHROPOD) return 1;
            return 5;
        }
        return e instanceof Animal && !e.hasCustomName() ? Donnees.F_ANIMAUX : -1;
    }

    private static boolean autoAutorise(ServerPlayer j, Etat s, LivingEntity e) {
        if (intouchable(j, e)) return false;
        int c = categorie(j, e);
        return c >= 0 && s.d.filtre(c);
    }

    /** Ce que les magies peuvent blesser. Lancees a la main, elles ignorent les cases du mode auto (sauf pour les animaux). */
    private static boolean magieAutorisee(ServerPlayer j, Etat s, LivingEntity e) {
        if (!s.enMain) return autoAutorise(j, s, e);
        if (intouchable(j, e)) return false;
        int c = categorie(j, e);
        return c >= 0 && (c != Donnees.F_ANIMAUX || s.d.filtre(c));
    }

    private static boolean atteignable(ServerPlayer j, LivingEntity e, double portee) {
        return e.level() == j.level() && e.distanceToSqr(j) <= portee * portee && !intouchable(j, e) && j.hasLineOfSight(e);
    }

    private static LivingEntity chercher(ServerPlayer j, Etat s) { return chercher(j, s, s.d.mode); }

    private static LivingEntity chercher(ServerPlayer j, Etat s, int mode) {
        double portee = s.d.porteeAttaque();
        if (mode == Donnees.REPOS) return null;
        if (s.frappee != null && j.tickCount - s.tickFrappee > MEMOIRE) s.frappee = null;
        if (s.agresseur != null && j.tickCount - s.tickAgresseur > MEMOIRE) s.agresseur = null;
        if (mode != Donnees.DEFENSE && s.frappee != null && atteignable(j, s.frappee, portee)) return s.frappee;
        if (mode != Donnees.ASSISTANCE && s.agresseur != null && atteignable(j, s.agresseur, portee)) return s.agresseur;
        if (mode != Donnees.AUTO) return null;
        List<LivingEntity> proches = j.level().getEntitiesOfClass(LivingEntity.class, j.getBoundingBox().inflate(portee),
                e -> e.distanceToSqr(j) <= portee * portee && autoAutorise(j, s, e));
        proches.sort(Comparator.comparingDouble(e -> e.distanceToSqr(j)));
        for (LivingEntity e : proches) if (j.hasLineOfSight(e)) return e;
        return null;
    }

    // ------------------------------------------------------------------ boucle

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || !(ev.player instanceof ServerPlayer j)) return;
        Etat s = etat(j);
        if (j.tickCount % 10 == 0 || s.visuel == null || tenue(j) != s.enMain) verifierEquipement(j, s);
        for (Iterator<Impact> i = s.impacts.iterator(); i.hasNext(); ) {
            Impact p = i.next();
            if (j.tickCount >= p.tick || p.tick - j.tickCount > VOL) {
                i.remove();
                toucher(j, s, p);
            }
        }
        for (Iterator<Foudre> i = s.foudres.iterator(); i.hasNext(); ) {
            Foudre f = i.next();
            if (j.tickCount >= f.tick) {
                i.remove();
                foudroyer(j, s, f);
            }
        }
        boolean actif = s.equipe && j.isAlive() && !j.isSpectator();
        if (!s.vex.isEmpty()) gererVex(j, s, actif);
        for (int l = 0; l < 2; l++) if (s.recharge[l] > 0) s.recharge[l]--;
        if (s.rechargeMagie > 0) s.rechargeMagie--;
        if (!actif) return;

        // La magie n'attend pas que la lame soit prete
        if (!s.enMain && s.d.magie > 0 && s.rechargeMagie <= 0 && j.tickCount % 5 == 0) {
            LivingEntity c = chercher(j, s);
            if (c != null) lancer(j, s, c);
        }

        // En main, la premiere lame ne vole plus ; la seconde continue de combattre seule
        boolean seconde = s.d.a(Competence.SECONDE);
        int premiere = s.enMain ? 1 : 0;
        if (s.d.attaque == Reseau.RICOCHET) {
            ricocher(j, s, seconde);
            return;
        }
        boolean pret = premiere == 0 && s.recharge[0] <= 0 || seconde && s.recharge[1] <= 0;
        // Sans cible, on ne cherche que 4 fois par seconde
        if (!pret || j.tickCount % 5 != 0) return;
        LivingEntity cible = chercher(j, s);
        if (cible == null) return;
        for (int l = premiere; l < (seconde ? 2 : 1); l++) {
            if (s.recharge[l] > 0) continue;
            // On retire l'arrondi aux 5 ticks pour garder la cadence affichee en moyenne
            attaquer(j, s, cible, l);
            s.recharge[l] = s.d.delai() - 2;
            if (l == 0 && s.recharge[1] <= 0) s.recharge[1] = s.d.delai() / 2; // les deux lames alternent
        }
    }

    /** Chaque lame bondit de cible en cible, sans retour tant qu'il en reste une. */
    private static void ricocher(ServerPlayer j, Etat s, boolean seconde) {
        if (s.enMain) s.chaine[0] = null;
        if (s.chaine[0] == null && s.chaine[1] == null) s.touches.clear();
        for (int l = s.enMain ? 1 : 0; l < (seconde ? 2 : 1); l++) {
            // Au repos, on ne cherche que 4 fois par seconde
            if (s.recharge[l] > 0 || s.chaine[l] == null && j.tickCount % 5 != 0) continue;
            LivingEntity cible = suivante(j, s, l);
            s.chaine[l] = cible;
            if (cible == null) continue;
            s.touches.put(cible.getId(), j.tickCount);
            attaquer(j, s, cible, l);
            s.recharge[l] = s.d.intervalle();
            if (l == 0 && s.chaine[1] == null) s.recharge[1] = s.recharge[0] / 2;
        }
    }

    /** Le monstre qui attend un coup depuis le plus longtemps, puis le plus proche ; jamais celui de l'autre lame s'il y a le choix. */
    private static LivingEntity suivante(ServerPlayer j, Etat s, int lame) {
        LivingEntity avant = s.chaine[lame], autre = s.chaine[1 - lame], prioritaire = chercher(j, s);
        if (s.d.mode != Donnees.AUTO || avant == null && prioritaire != null && prioritaire != autre) return prioritaire;
        double portee = s.d.porteeAttaque();
        List<LivingEntity> l = j.level().getEntitiesOfClass(LivingEntity.class, j.getBoundingBox().inflate(portee),
                e -> e.distanceToSqr(j) <= portee * portee && (autoAutorise(j, s, e) || e == prioritaire));
        Entity depart = avant != null && avant.level() == j.level() ? avant : j;
        l.sort(Comparator.<LivingEntity>comparingInt(e -> e == avant ? 2 : e == autre ? 1 : 0)
                .thenComparingInt(e -> s.touches.getOrDefault(e.getId(), -1)).thenComparingDouble(e -> e.distanceToSqr(depart)));
        for (LivingEntity e : l) if (j.hasLineOfSight(e) || avant != null && avant.level() == e.level() && avant.hasLineOfSight(e)) return e;
        return null;
    }

    private static void attaquer(ServerPlayer j, Etat s, LivingEntity cible, int lame) {
        float degats = (float) (s.d.degats() * s.d.facteurDegats() * (lame == 1 ? 0.5 : 1));
        int type = s.d.attaque;
        Reseau.autour(j, new Reseau.Frappe(j.getId(), cible.getId(), (byte) type, (byte) lame, s.d.intervalle()));
        son(j, j, type == 1 ? SoundEvents.ILLUSIONER_CAST_SPELL : SoundEvents.PLAYER_ATTACK_SWEEP, type == Reseau.RICOCHET ? 0.15f : 0.35f, 1.6f);
        s.impacts.add(new Impact(j.tickCount + VOL, cible, type, degats));
    }

    private static void toucher(ServerPlayer j, Etat s, Impact p) {
        if (!j.isAlive() || p.cible.level() != j.level() || intouchable(j, p.cible)) return;
        if (p.type == 2) {
            for (LivingEntity e : j.level().getEntitiesOfClass(LivingEntity.class, p.cible.getBoundingBox().inflate(3, 1, 3),
                    e -> e != p.cible && autoAutorise(j, s, e))) blesser(j, e, p.degats);
        }
        blesser(j, p.cible, p.degats);
        son(j, p.cible, SoundEvents.PLAYER_ATTACK_CRIT, 0.4f, 1.4f);
    }

    /** Les coups de l'epee ne genent pas ceux du joueur : l'invulnerabilite passagere est ignoree puis remise. */
    private static void blesser(ServerPlayer j, LivingEntity e, float degats) {
        int avant = e.invulnerableTime;
        e.invulnerableTime = 0;
        coupDeLEpee = true;
        try {
            if (e.hurt(j.damageSources().playerAttack(j), degats)) illuminer(e);
        } finally {
            coupDeLEpee = false;
            e.invulnerableTime = avant;
        }
    }

    private static void illuminer(LivingEntity e) {
        int duree = (int) (Reglages.SURBRILLANCE.get() * 20);
        if (duree > 0 && e.isAlive()) e.addEffect(new MobEffectInstance(MobEffects.GLOWING, duree, 0, false, false));
    }

    private static void son(ServerPlayer j, Entity ou, SoundEvent son, float volume, float ton) {
        j.level().playSound(null, ou.getX(), ou.getY(), ou.getZ(), son, SoundSource.PLAYERS, volume, ton);
    }

    // ------------------------------------------------------------------ magie

    /** Vrai si l'epee est tenue en main. */
    private static boolean tenue(ServerPlayer j) { return j.getMainHandItem().is(EpeeFlottante.EPEE.get()); }

    static boolean sansMagie(ServerPlayer j) { return etat(j).d.magie <= 0; }

    /** Clic droit avec l'epee en main. @return faux si aucun sort n'est pret */
    static boolean lancerALaMain(ServerPlayer j) {
        Etat s = etat(j);
        if (!s.enMain) verifierEquipement(j, s);
        if (!s.enMain || s.d.magie <= 0 || s.rechargeMagie > 0 || j.isSpectator()) return false;
        // Ce que le joueur regarde : une creature, sinon le bloc vise
        double portee = 24;
        Vec3 oeil = j.getEyePosition(), regard = j.getLookAngle();
        Vec3 fin = j.level().clip(new ClipContext(oeil, oeil.add(regard.scale(portee)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, j)).getLocation();
        AABB couloir = new AABB(oeil, fin).inflate(1.5);
        // Vise pile : n'importe quelle creature non protegee. Vise a peu pres : seulement un ennemi
        EntityHitResult vu = ProjectileUtil.getEntityHitResult(j.level(), j, oeil, fin, couloir, e -> e instanceof LivingEntity l && !intouchable(j, l), 0);
        if (vu == null) vu = ProjectileUtil.getEntityHitResult(j.level(), j, oeil, fin, couloir, e -> e instanceof LivingEntity l && magieAutorisee(j, s, l), 0.6f);
        LivingEntity cible = vu != null && vu.getEntity() instanceof LivingEntity l ? l : null;
        if (cible != null) {
            s.frappee = cible;
            s.tickFrappee = j.tickCount;
        }
        lancer(j, s, cible, cible != null ? cible.position() : fin);
        return true;
    }

    private static void lancer(ServerPlayer j, Etat s, LivingEntity cible) { lancer(j, s, cible, cible.position()); }

    /** cible peut etre null quand le sort est lance a la main. */
    private static void lancer(ServerPlayer j, Etat s, LivingEntity cible, Vec3 vise) {
        ServerLevel monde = j.serverLevel();
        int nombre = s.d.nombre(s.d.magie);
        // En automatique, les crocs attendent qu'un ennemi soit dans la zone
        if (!s.enMain && s.d.magie == 2 && !ennemiDansLaZone(j, s)) return;
        s.rechargeMagie = s.rechargeTotale = s.d.recharge(s.d.magie);
        Reseau.a(j, perso(s));
        switch (s.d.magie) {
            case 1 -> {
                List<LivingEntity> cibles = new ArrayList<>();
                cibles.add(cible);
                if (nombre > 1) monde.getEntitiesOfClass(LivingEntity.class, new AABB(vise, vise).inflate(6), e -> e != cible && magieAutorisee(j, s, e))
                        .stream().sorted(Comparator.comparingDouble(e -> e.distanceToSqr(vise))).limit(nombre - 1).forEach(cibles::add);
                // Coups successifs, espaces d'un quart de seconde ; les cibles sont legerement decalees entre elles
                for (int c = 0; c < cibles.size(); c++) for (int f = 0; f < Reglages.FRAPPES_ECLAIR.get(); f++)
                    s.foudres.add(new Foudre(j.tickCount + 1 + f * 5 + c * 2, cibles.get(c), vise));
            }
            case 2 -> {
                if (s.enMain && s.d.forme == 1) {
                    // Ligne droite devant le joueur ; la rune Machoires ajoute des rangees en eventail
                    Vec3 sens = Vec3.directionFromRotation(0, j.getYRot());
                    for (int r = 0; r < nombre; r++) {
                        Vec3 d = sens.yRot((r + 1) / 2 * (r % 2 == 0 ? -1 : 1) * 0.32f);
                        for (int i = 1; i <= 16; i++) {
                            Vec3 p = j.position().add(d.scale(1.25 * i));
                            croc(monde, j, p.x, p.z, j.getY() - 4, j.getY() + 2, (float) Math.atan2(d.z, d.x), i);
                        }
                    }
                    son(j, j, SoundEvents.EVOKER_PREPARE_ATTACK, 0.8f, 1.3f);
                    return;
                }
                // Onde de choc : la zone se remplit de crocs du centre vers le bord, sauf juste autour du joueur
                int rang = 0;
                for (double rayon = 2; rayon <= s.d.rayonCrocs() + 0.01; rayon += 1.5, rang++) {
                    int n = (int) Math.ceil(Math.PI * 2 * rayon / 1.5);
                    for (int i = 0; i < n; i++) {
                        double a = Math.PI * 2 * (i + rang % 2 * 0.5) / n;
                        croc(monde, j, j.getX() + Math.cos(a) * rayon, j.getZ() + Math.sin(a) * rayon, j.getY() - 2, j.getY() + 1, (float) a, rang * 2);
                    }
                }
                son(j, j, SoundEvents.EVOKER_PREPARE_ATTACK, 0.8f, 1.3f);
            }
            case 3 -> {
                s.finVex = j.tickCount + Reglages.DUREE_VEX.get() * 20;
                for (int i = 0; i < nombre; i++) {
                    Vex v = EntityType.VEX.create(monde);
                    if (v == null) return;
                    v.addTag(MARQUE);
                    v.addTag(VEX_ALLIE);
                    v.setInvulnerable(true);
                    v.setCustomName(Component.literal("Vex allié").withStyle(ChatFormatting.AQUA));
                    double a0 = Math.PI * 2 * i / nombre;
                    v.moveTo(j.getX() + Math.cos(a0), j.getY() + 1.8, j.getZ() + Math.sin(a0), j.getYRot(), 0);
                    v.targetSelector.removeAllGoals(g -> true);
                    v.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                    v.setDropChance(EquipmentSlot.MAINHAND, 0);
                    AttributeInstance a = v.getAttribute(Attributes.ATTACK_DAMAGE);
                    if (a != null) a.setBaseValue(1 + s.d.puissance(3));
                    v.setBoundOrigin(j.blockPosition());
                    v.setTarget(cible);
                    if (monde.addFreshEntity(v)) s.vex.add(v);
                }
                son(j, j, SoundEvents.EVOKER_CAST_SPELL, 0.8f, 1.2f);
            }
            default -> {}
        }
    }

    private static boolean ennemiDansLaZone(ServerPlayer j, Etat s) {
        double r = s.d.rayonCrocs() + 0.7;
        return !j.level().getEntitiesOfClass(LivingEntity.class, j.getBoundingBox().inflate(r, 2, r), e -> {
            double x = e.getX() - j.getX(), z = e.getZ() - j.getZ();
            return x * x + z * z <= r * r && (s.d.mode == Donnees.AUTO ? autoAutorise(j, s, e) || !intouchable(j, e) && (e == s.frappee || e == s.agresseur)
                    : !intouchable(j, e) && (s.d.mode == Donnees.ASSISTANCE ? e == s.frappee : e == s.agresseur));
        }).isEmpty();
    }

    /** Un coup de foudre : la cible, ou l'endroit ou elle est tombee, et les ennemis colles a elle. */
    private static void foudroyer(ServerPlayer j, Etat s, Foudre f) {
        LivingEntity cible = f.cible;
        if (!j.isAlive() || cible != null && cible.level() != j.level()) return;
        Vec3 p = cible == null ? f.pos : cible.position();
        Reseau.autour(j, new Reseau.Foudre(p.x, p.y, p.z));
        j.level().playSound(null, p.x, p.y, p.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.7f, 1.2f);
        AABB zone = cible == null ? new AABB(p, p).inflate(1.5) : cible.getBoundingBox().inflate(1);
        float degats = (float) (Reglages.DEGATS_ECLAIR.get() + s.d.puissance(1));
        for (LivingEntity e : j.level().getEntitiesOfClass(LivingEntity.class, zone, e -> e != cible && magieAutorisee(j, s, e)))
            blesser(j, e, degats);
        if (cible != null && !intouchable(j, cible)) blesser(j, cible, degats);
    }

    /** Pose un croc sur le sol, comme l'evocateur. */
    private static void croc(ServerLevel monde, ServerPlayer j, double x, double z, double bas, double haut, float angle, int retard) {
        BlockPos p = BlockPos.containing(x, haut, z);
        for (; p.getY() >= Math.floor(bas) - 1; p = p.below()) {
            BlockPos sous = p.below();
            if (!monde.getBlockState(sous).isFaceSturdy(monde, sous, net.minecraft.core.Direction.UP)) continue;
            var forme = monde.getBlockState(p).getCollisionShape(monde, p);
            EvokerFangs c = new EvokerFangs(monde, x, p.getY() + (forme.isEmpty() ? 0 : forme.max(net.minecraft.core.Direction.Axis.Y)), z, angle, retard, j);
            c.addTag(MARQUE);
            monde.addFreshEntity(c);
            return;
        }
    }

    private static void gererVex(ServerPlayer j, Etat s, boolean actif) {
        // Changer d'objet en main ne renvoie pas les vex
        boolean fin = !j.isAlive() || j.isSpectator() || j.tickCount >= s.finVex || s.finVex - j.tickCount > Reglages.DUREE_VEX.get() * 20;
        for (Iterator<Vex> i = s.vex.iterator(); i.hasNext(); ) {
            Vex v = i.next();
            if (fin || !v.isAlive() || v.level() != j.level()) {
                // Un nuage montre qu'il repart, et non qu'il a ete tue
                if (v.level() instanceof ServerLevel m) m.sendParticles(ParticleTypes.POOF, v.getX(), v.getY() + 0.4, v.getZ(), 12, 0.2, 0.3, 0.2, 0.02);
                v.discard();
                i.remove();
            }
        }
        if (s.vex.isEmpty() || j.tickCount % 10 != 0) return;
        LivingEntity cible = chercher(j, s, s.enMain ? Donnees.AUTO : s.d.mode);
        for (Vex v : s.vex) {
            v.setBoundOrigin(j.blockPosition().above());
            if (v.getTarget() == null || intouchable(j, v.getTarget())) v.setTarget(cible);
        }
    }

    // ------------------------------------------------------------------ evenements de combat

    /** Les crocs invoques ne blessent ni joueurs, ni villageois, ni animaux ; les vex allies ne craignent aucun joueur. */
    @SubscribeEvent
    public static void attaque(LivingAttackEvent ev) {
        // Balayage de l'epee tenue en main, fleches, explosions... : tout ce qui vient d'un joueur ou d'une autre invocation
        Entity auteur = ev.getSource().getEntity();
        if (ev.getEntity() instanceof Vex v && v.getTags().contains(MARQUE)
                && (auteur instanceof Player || auteur != null && auteur.getTags().contains(MARQUE))) {
            ev.setCanceled(true);
            return;
        }
        if (ev.getSource().getDirectEntity() instanceof EvokerFangs c && c.getTags().contains(MARQUE)
                && c.getOwner() instanceof ServerPlayer j) {
            Etat s = etat(j);
            LivingEntity e = ev.getEntity();
            if (!magieAutorisee(j, s, e) && (intouchable(j, e) || e != s.frappee && e != s.agresseur)) ev.setCanceled(true);
            else e.invulnerableTime = 0; // chaque croc compte
        }
    }

    @SubscribeEvent
    public static void blessure(LivingHurtEvent ev) {
        if (ev.getSource().getDirectEntity() instanceof EvokerFangs c && c.getTags().contains(MARQUE) && c.getOwner() instanceof ServerPlayer p) {
            illuminer(ev.getEntity());
            ev.setAmount((float) (ev.getAmount() - 6 + Reglages.DEGATS_CROCS.get() + etat(p).d.puissance(2))); // 6 = croc vanilla
        }
        if (ev.getSource().getEntity() instanceof ServerPlayer j && !coupDeLEpee && ev.getEntity() != j
                && !(ev.getSource().getDirectEntity() instanceof EvokerFangs)) {
            Etat s = etat(j);
            // Coup donne avec l'epee en main
            if (s.enMain && ev.getSource().getDirectEntity() == j) illuminer(ev.getEntity());
            s.frappee = ev.getEntity();
            s.tickFrappee = j.tickCount;
        }
        if (ev.getEntity() instanceof ServerPlayer j && ev.getSource().getEntity() instanceof LivingEntity e && e != j) {
            Etat s = etat(j);
            s.agresseur = e;
            s.tickAgresseur = j.tickCount;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void mort(LivingDeathEvent ev) {
        LivingEntity e = ev.getEntity();
        if (!(e instanceof Enemy) || e.getTags().contains(MARQUE) || e.level().isClientSide) return;
        Entity tueur = ev.getSource().getEntity();
        ServerPlayer j = tueur instanceof ServerPlayer p ? p : null;
        if (j == null && tueur instanceof Vex v && v.getTags().contains(MARQUE)) {
            for (Map.Entry<UUID, Etat> x : ETATS.entrySet())
                if (x.getValue().vex.contains(v)) j = ((ServerLevel) e.level()).getServer().getPlayerList().getPlayer(x.getKey());
        }
        if (j == null) return;
        Etat s = etat(j);
        if (!s.equipe) return;
        double xp = Math.min(e.getMaxHealth() * Reglages.XP_MULTIPLICATEUR.get(), Reglages.XP_MAX_PAR_KILL.get());
        if (e instanceof Mob m && m.getSpawnType() == MobSpawnType.SPAWNER) xp /= Reglages.DIVISEUR_SPAWNER.get();
        s.d.kills++;
        if (s.d.gagner((int) Math.round(xp)) > 0) {
            j.sendSystemMessage(Component.literal("Ton épée passe au niveau " + s.d.niveau + " ! ").withStyle(ChatFormatting.GOLD)
                    .append(Component.literal(s.d.pointsLibres() + " point(s) à dépenser.").withStyle(ChatFormatting.YELLOW)));
            son(j, j, SoundEvents.PLAYER_LEVELUP, 0.6f, 1.4f);
        }
        enregistrer(j, s);
    }

    /** Un vex laisse par un arret du serveur n'est plus relie a personne : on le retire. */
    @SubscribeEvent
    public static void arrivee(EntityJoinLevelEvent ev) {
        if (ev.loadedFromDisk() && !ev.getLevel().isClientSide && ev.getEntity() instanceof Vex v && v.getTags().contains(MARQUE)) ev.setCanceled(true);
    }

    // ------------------------------------------------------------------ synchronisation

    private static Reseau.Perso perso(Etat s) { return new Reseau.Perso(s.d.ecrire(), s.equipe, s.rechargeMagie, s.rechargeTotale); }

    private static void enregistrer(ServerPlayer j, Etat s) {
        s.d.sauver(j);
        Reseau.a(j, perso(s));
    }

    private static void bonus(ServerPlayer j, Attribute attribut, UUID id, double valeur, AttributeModifier.Operation op) {
        AttributeInstance a = j.getAttribute(attribut);
        if (a == null) return;
        AttributeModifier m = a.getModifier(id);
        if ((m == null ? 0 : m.getAmount()) == valeur) return;
        a.removeModifier(id);
        if (valeur != 0) a.addTransientModifier(new AttributeModifier(id, "epee flottante", valeur, op));
    }

    private static void verifierEquipement(ServerPlayer j, Etat s) {
        boolean equipe = CuriosApi.getCuriosInventory(j).map(c -> c.findFirstCurio(EpeeFlottante.EPEE.get()).isPresent()).orElse(false);
        s.enMain = tenue(j);
        equipe |= s.enMain;
        // Le skin est note sur l'objet pour que tout le monde le voie en main
        CuriosApi.getCuriosInventory(j).ifPresent(c -> c.findFirstCurio(EpeeFlottante.EPEE.get()).ifPresent(r -> EpeeItem.habiller(r.stack(), s.d.skin)));
        if (s.enMain) EpeeItem.habiller(j.getMainHandItem(), s.d.skin);
        Reseau.Visuel v = new Reseau.Visuel(j.getUUID(), equipe, s.enMain, s.d.a(Competence.SECONDE), s.d.skin);
        bonus(j, Attributes.MOVEMENT_SPEED, VITESSE, equipe ? s.d.vitesse() : 0, AttributeModifier.Operation.MULTIPLY_BASE);
        // Valeurs de base du joueur : 1 degat, 4 coups par seconde
        bonus(j, Attributes.ATTACK_DAMAGE, DEGATS_MAIN, s.enMain ? s.d.degatsMain() - 1 : 0, AttributeModifier.Operation.ADDITION);
        bonus(j, Attributes.ATTACK_SPEED, CADENCE_MAIN, s.enMain ? s.d.vitesseMain() - 4 : 0, AttributeModifier.Operation.ADDITION);
        bonus(j, ForgeMod.ENTITY_REACH.get(), ALLONGE_MAIN, s.enMain ? s.d.allonge() : 0, AttributeModifier.Operation.ADDITION);
        if (v.equals(s.visuel)) return;
        s.visuel = v;
        s.equipe = equipe;
        Reseau.autour(j, v);
        Reseau.a(j, perso(s));
    }

    /** Renvoie tout au prochain tick. */
    private static void resynchroniser(Player p) {
        if (p instanceof ServerPlayer j) {
            Etat s = etat(j);
            s.visuel = null;
            s.impacts.clear();
            s.foudres.clear();
            s.chaine[0] = s.chaine[1] = null;
            s.frappee = s.agresseur = null;
        }
    }

    @SubscribeEvent
    public static void connexion(PlayerEvent.PlayerLoggedInEvent ev) {
        ETATS.remove(ev.getEntity().getUUID());
        resynchroniser(ev.getEntity());
    }

    @SubscribeEvent
    public static void reapparition(PlayerEvent.PlayerRespawnEvent ev) {
        resynchroniser(ev.getEntity());
        if (ev.getEntity() instanceof ServerPlayer j) etat(j).d.sauver(j);
    }

    @SubscribeEvent
    public static void dimension(PlayerEvent.PlayerChangedDimensionEvent ev) { resynchroniser(ev.getEntity()); }

    @SubscribeEvent
    public static void deconnexion(PlayerEvent.PlayerLoggedOutEvent ev) {
        Etat s = ETATS.remove(ev.getEntity().getUUID());
        if (s != null) s.vex.forEach(Entity::discard);
    }

    @SubscribeEvent
    public static void suivi(PlayerEvent.StartTracking ev) {
        if (ev.getTarget() instanceof ServerPlayer vu && ev.getEntity() instanceof ServerPlayer j) {
            Etat s = ETATS.get(vu.getUUID());
            if (s != null && s.visuel != null) Reseau.a(j, s.visuel);
        }
    }

    // ------------------------------------------------------------------ demandes du menu

    /** Objets dont l'apparence peut etre copiee. Certains mods (Mowzie) ne declarent pas leurs lames comme des epees : on regarde le nom. */
    public static boolean estEpee(ItemStack p) {
        if (p.isEmpty() || p.is(EpeeFlottante.EPEE.get())) return false;
        return p.getItem() instanceof SwordItem || p.is(ItemTags.SWORDS)
                || ForgeRegistries.ITEMS.getKey(p.getItem()).getPath().matches("(.*_)?(sword|dagger|spear|katana|rapier|saber|scythe)");
    }

    static void action(ServerPlayer j, Reseau.Action a) {
        Etat s = etat(j);
        Donnees d = s.d;
        int v = a.valeur();
        switch (a.type()) {
            case Reseau.ACHETER -> {
                if (v < 0 || v >= Competence.values().length || !d.achetable(Competence.values()[v])) return;
                d.rangs[v]++;
                son(j, j, SoundEvents.ENCHANTMENT_TABLE_USE, 0.5f, 1.4f);
            }
            case Reseau.AMELIORER -> {
                if (v < 0 || v >= Amelioration.values().length || !d.achetable(Amelioration.values()[v])) return;
                d.ameliorations[v]++;
                son(j, j, SoundEvents.ENCHANTMENT_TABLE_USE, 0.5f, 0.9f);
            }
            case Reseau.DEGAINER -> {
                degainer(j);
            }
            case Reseau.SORT -> {
                if (v < 0 || v >= Donnees.SORTS.length || !d.sortConnu(v)) return;
                d.choisirSort(v);
            }
            case Reseau.ATTAQUE -> {
                if (v < 0 || v > 3 || v == 3 && !d.a(Competence.RICOCHET) || v == 1 && !d.a(Competence.TIR) || v == 2 && !d.a(Competence.TOURNOIEMENT)) return;
                d.attaque = v;
            }
            case Reseau.MAGIE -> {
                if (v < 0 || v > 3 || v == 1 && !d.a(Competence.ECLAIR) || v == 2 && !d.a(Competence.CROCS) || v == 3 && !d.a(Competence.VEX)) return;
                // Changer de magie ne remet pas la recharge a zero
                d.magie = v;
            }
            case Reseau.MODE -> {
                if (v < 0 || v > 3) return;
                d.mode = v;
            }
            case Reseau.FILTRE -> {
                if (v < 0 || v >= Donnees.NB_FILTRES) return;
                d.filtres ^= 1 << v;
            }
            case Reseau.SKIN -> {
                // Valeur 0 = apparence d'origine, sinon case d'inventaire + 1. Seul le nom de l'objet est retenu.
                if (v == 0) d.skin = "";
                else {
                    if (v < 0 || v > j.getInventory().getContainerSize()) return;
                    ItemStack p = j.getInventory().getItem(v - 1);
                    if (!estEpee(p)) return;
                    d.skin = String.valueOf(ForgeRegistries.ITEMS.getKey(p.getItem()));
                }
            }
            default -> { return; }
        }
        verifierEquipement(j, s);
        enregistrer(j, s);
    }

    /** Passe l'epee du dos a la main, ou l'inverse. */
    private static void degainer(ServerPlayer j) {
        if (!j.isAlive() || j.isSpectator()) return;
        ICuriosItemHandler curios = CuriosApi.getCuriosInventory(j).resolve().orElse(null);
        if (curios == null) return;
        Inventory inv = j.getInventory();
        SlotResult dos = curios.findFirstCurio(EpeeFlottante.EPEE.get()).orElse(null);
        if (tenue(j)) {
            var place = curios.getStacksHandler(EMPLACEMENT).orElse(null);
            if (dos != null || place == null || place.getSlots() == 0) {
                j.displayClientMessage(Component.literal("Tu portes déjà une épée dans le dos."), true);
                return;
            }
            curios.setEquippedCurio(EMPLACEMENT, 0, j.getMainHandItem().copy());
            inv.setItem(inv.selected, ItemStack.EMPTY);
        } else {
            if (dos == null) {
                j.displayClientMessage(Component.literal("Tu n'as pas d'épée flottante dans le dos."), true);
                return;
            }
            int libre = inv.getItem(inv.selected).isEmpty() ? inv.selected : -1;
            for (int i = 0; i < 9 && libre < 0; i++) if (inv.getItem(i).isEmpty()) libre = i;
            if (libre < 0) {
                j.displayClientMessage(Component.literal("Libère une case de ta barre d'objets pour dégainer."), true);
                return;
            }
            inv.setItem(libre, dos.stack().copy());
            curios.setEquippedCurio(dos.slotContext().identifier(), dos.slotContext().index(), ItemStack.EMPTY);
            if (inv.selected != libre) {
                inv.selected = libre;
                j.connection.send(new ClientboundSetCarriedItemPacket(libre));
            }
        }
        son(j, j, SoundEvents.ARMOR_EQUIP_IRON, 0.8f, 1.3f);
    }

    /** @return le nombre de runes reellement absorbees */
    static int absorber(ServerPlayer j, int combien) {
        Etat s = etat(j);
        int prises = Math.min(combien, Amelioration.total() - s.d.runes);
        if (prises <= 0) {
            j.displayClientMessage(Component.literal("Ton épée a déjà absorbé toutes les runes utiles."), true);
            return 0;
        }
        s.d.runes += prises;
        enregistrer(j, s);
        son(j, j, SoundEvents.AMETHYST_BLOCK_CHIME, 1, 1.3f);
        j.displayClientMessage(Component.literal("Runes disponibles : " + s.d.runesLibres()).withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return prises;
    }

    static boolean oublier(ServerPlayer j) {
        Etat s = etat(j);
        boolean utile = false;
        for (int r : s.d.rangs) utile |= r > 0;
        for (int r : s.d.ameliorations) utile |= r > 0;
        if (!utile) {
            j.displayClientMessage(Component.literal("Ton épée n'a aucune compétence à oublier."), true);
            return false;
        }
        s.d.reinitialiser();
        verifierEquipement(j, s);
        enregistrer(j, s);
        son(j, j, SoundEvents.AMETHYST_BLOCK_CHIME, 1, 0.7f);
        j.displayClientMessage(Component.literal("Tous tes points et toutes tes runes te sont rendus."), true);
        return true;
    }

    private Combat() {}
}
