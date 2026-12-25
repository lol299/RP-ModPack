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
import net.minecraft.world.damagesource.DamageSource;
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
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.WaterAnimal;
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
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.TieredItem;
import net.minecraftforge.event.TickEvent;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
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
    public static final int LAMES_EVEIL = 9, INTERVALLE_EVEIL = 16;
    private static final int MEMOIRE = 200;
    private static final String MARQUE = "epeeflottante", VEX_ALLIE = "vex_allie", COMPTE = "epeeflottante_compte", EMPLACEMENT = "epee_flottante";
    private static final UUID VITESSE = UUID.fromString("5b0fd3a1-6d0e-4c0b-9b47-0c8f6c3f1e52");

    private static final UUID DEGATS_MAIN = UUID.fromString("5b0fd3a1-6d0e-4c0b-9b47-0c8f6c3f1e53"),
            CADENCE_MAIN = UUID.fromString("5b0fd3a1-6d0e-4c0b-9b47-0c8f6c3f1e54"), ALLONGE_MAIN = UUID.fromString("5b0fd3a1-6d0e-4c0b-9b47-0c8f6c3f1e55");

    private record Impact(int tick, LivingEntity cible, int type, float degats) {}

    /** Un coup de foudre a venir, sur une creature ou, si cible est null, sur un endroit. */
    private record Foudre(int tick, LivingEntity cible, Vec3 pos) {}

    /** Nuage de souffle du dragon pose au sol. */
    private record Souffle(Vec3 pos, int fin) {}

    /** Pouvoir ultime en cours de propagation : nombre de passages par creature, et etapes restantes celle-ci comprise. */
    private record Suite(int tick, Ultime type, LivingEntity cible, Vec3 de, Map<Integer, Integer> prises, int reste) {}

    private static final class Etat {
        final List<Suite> suites = new ArrayList<>();
        int prochaineExplosion, prochaineFoudre, prochaineParade;
        /** Lien actif avec l'ami, et derniere cible de cette epee pour la lui montrer (en ticks du serveur). */
        boolean lie;
        LivingEntity visee;
        int tickVisee, annonceLien, demandeLien;
        final List<Souffle> souffles = new ArrayList<>();
        int prochainSouffle, prochaineOnde;
        boolean journalEnvoye;
        final Donnees d;
        Reseau.Visuel visuel;
        /** Epee portee, dans le dos ou en main. */
        boolean equipe, enMain;
        /** Dernier coup recu par chaque monstre pendant un ricochet, commun aux deux lames. */
        final Map<Integer, Integer> touches = new HashMap<>();
        final int[] recharge = new int[2];
        int rechargeMagie, rechargeTotale, finVex, finEveil;
        final int[] rechargeEveil = new int[LAMES_EVEIL];
        final LivingEntity[] chaineEveil = new LivingEntity[LAMES_EVEIL];
        /** Zone de crocs en cours : tick de fin (0 = aucune), centre, et creatures deja mordues. */
        int finZone;
        Vec3 centreZone = Vec3.ZERO;
        final java.util.Set<Integer> mordus = new java.util.HashSet<>();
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

    /** Seulement si le serveur, le PvP et la case « Joueurs » du menu l'autorisent. */
    private static boolean joueurAttaquable(ServerPlayer j, Player p) {
        return p != j && Reglages.JOUEURS.get() && etat(j).d.filtre(Donnees.F_JOUEURS) && !p.isSpectator() && !p.getAbilities().invulnerable
                && j.canHarmPlayer(p);
    }

    /** Jamais touches, quel que soit le mode. Le Shulker est un golem pour Minecraft, mais hostile. */
    private static boolean intouchable(ServerPlayer j, LivingEntity e) {
        if (!e.isAlive() || e.isInvulnerable() || e instanceof Player p && !joueurAttaquable(j, p) || e instanceof AbstractVillager || e instanceof AbstractGolem && !(e instanceof Enemy)
                || e instanceof ArmorStand || e.getTags().contains(MARQUE) || e.getTags().contains(VEX_ALLIE) || j.isAlliedTo(e) || e.getUUID().equals(etat(j).d.ami)) return true;
        if (e instanceof OwnableEntity o && o.getOwnerUUID() != null) return true;
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
        for (String p : Reglages.PROTEGES.get()) if (p.equals(id.toString()) || p.equals(id.getNamespace() + ":*")) return true;
        return false;
    }

    /** Case du menu correspondant a cette creature, -1 si le mode auto ne doit pas l'attaquer. */
    private static int categorie(ServerPlayer j, LivingEntity e) {
        if (e instanceof Player) return e.isInvisible() ? -1 : Donnees.F_JOUEURS;
        if (e instanceof Enemy) {
            // Endermen, piglins... : une case a part tant qu'ils ne s'en prennent pas au joueur
            if ((e instanceof NeutralMob || e instanceof AbstractPiglin) && ((Mob) e).getTarget() != j) return Donnees.F_NEUTRES;
            if (e.getMaxHealth() >= 150) return 4;
            if (e instanceof Creeper) return 3;
            if (e instanceof Raider || e instanceof Vex || e.getMobType() == MobType.ILLAGER) return 2;
            if (e.getMobType() == MobType.UNDEAD) return 0;
            if (e.getMobType() == MobType.ARTHROPOD) return 1;
            return 5;
        }
        return (e instanceof Animal || e instanceof WaterAnimal || e instanceof AmbientCreature) && !e.hasCustomName() ? Donnees.F_PASSIFS : -1;
    }

    private static boolean autoAutorise(ServerPlayer j, Etat s, LivingEntity e) {
        if (intouchable(j, e)) return false;
        int c = categorie(j, e);
        return c >= 0 && s.d.filtre(c);
    }

    /** Ce que les magies peuvent blesser. Lancees a la main, elles touchent tous les monstres hostiles, meme decoches. */
    private static boolean magieAutorisee(ServerPlayer j, Etat s, LivingEntity e) {
        if (!s.enMain) return autoAutorise(j, s, e);
        if (intouchable(j, e)) return false;
        int c = categorie(j, e);
        return c >= 0 && (c < Donnees.F_PASSIFS || s.d.filtre(c));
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
        if (s.lie && mode != Donnees.DEFENSE) {
            // La cible de l'ami passe avant la plus proche
            Etat o = ETATS.get(s.d.ami);
            if (o != null && o.visee != null && j.server.getTickCount() - o.tickVisee < 60 && autoAutorise(j, s, o.visee) && atteignable(j, o.visee, portee)) return o.visee;
        }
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
        if (s.finZone > 0 && j.tickCount >= s.finZone) finirZone(j, s);
        if (!s.souffles.isEmpty()) souffler(j, s);
        if (!s.suites.isEmpty()) for (Suite x : List.copyOf(s.suites)) if (j.tickCount >= x.tick) {
            s.suites.remove(x);
            if (x.type == Ultime.EXPLOSION) exploser(j, s, x);
            else arc(j, s, x);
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

        if (j.tickCount < s.finEveil) {
            frapperEveil(j, s);
            return;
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

    /** Chacune des 9 lames chasse pour son compte ; sans ennemi, elle revient tourner autour du joueur. */
    private static void frapperEveil(ServerPlayer j, Etat s) {
        // Les lames rentrent un peu avant la fin
        boolean chasse = s.finEveil - j.tickCount > 28;
        List<LivingEntity> proches = null;
        for (int i = 0; i < LAMES_EVEIL; i++) {
            if (s.rechargeEveil[i] > 0) {
                s.rechargeEveil[i]--;
                continue;
            }
            if (!chasse || s.chaineEveil[i] == null && j.tickCount % 4 != i % 4) continue;
            if (proches == null) {
                double portee = s.d.portee();
                proches = j.level().getEntitiesOfClass(LivingEntity.class, j.getBoundingBox().inflate(portee),
                        e -> e.distanceToSqr(j) <= portee * portee && (magieAutorisee(j, s, e) || !intouchable(j, e) && (e == s.frappee || e == s.agresseur)));
            }
            LivingEntity avant = s.chaineEveil[i];
            Entity depart = avant != null && avant.level() == j.level() ? avant : j;
            proches.sort(Comparator.<LivingEntity>comparingInt(e -> s.touches.getOrDefault(e.getId(), -1)).thenComparingDouble(e -> e.distanceToSqr(depart)));
            LivingEntity cible = null;
            for (LivingEntity e : proches) if (e.isAlive() && (j.hasLineOfSight(e) || depart != j && avant.hasLineOfSight(e))) {
                cible = e;
                break;
            }
            s.chaineEveil[i] = cible;
            if (cible == null) continue;
            s.touches.put(cible.getId(), j.tickCount);
            s.rechargeEveil[i] = INTERVALLE_EVEIL;
            Reseau.autour(j, new Reseau.Frappe(j.getId(), cible.getId(), Reseau.RICOCHET, (byte) (2 + i), INTERVALLE_EVEIL));
            son(j, j, SoundEvents.PLAYER_ATTACK_SWEEP, 0.08f, 1.8f);
            s.impacts.add(new Impact(j.tickCount + VOL, cible, Reseau.RICOCHET, (float) (s.d.degats() * Reglages.EVEIL_DEGATS.get() * lien(s))));
            viser(j, s, cible);
        }
    }

    private static void eveiller(ServerPlayer j, Etat s) {
        if (!s.equipe || !j.isAlive() || j.isSpectator() || j.tickCount < s.finEveil) return;
        if (!s.d.eveilPret()) {
            j.displayClientMessage(Component.literal(s.d.a(Competence.EVEIL)
                    ? "Éveil : " + s.d.eveil * 100 / Reglages.EVEIL_REQUIS.get() + " %. Tue des monstres pour remplir la jauge." : "Débloque d'abord l'Éveil dans l'arbre."), true);
            return;
        }
        s.d.eveil = 0;
        for (int i = 0; i < LAMES_EVEIL; i++) {
            s.rechargeEveil[i] = 14 + i * 2;
            s.chaineEveil[i] = null;
        }
        s.touches.clear();
        s.chaine[0] = s.chaine[1] = null;
        s.finEveil = j.tickCount + s.d.dureeEveil();
        Reseau.autour(j, new Reseau.Eveil(j.getUUID(), s.d.dureeEveil(), true));
        son(j, j, SoundEvents.TOTEM_USE, 0.8f, 1.2f);
        if (s.d.ame.eveils++ == 0) noter(j, s, "Premier Éveil : neuf lames dans le ciel.", null);
    }

    /** Pouvoirs de boss, declenches par les coups de lame et les coups en main. */
    private static void reliques(ServerPlayer j, Etat s, LivingEntity e) {
        if (s.d.reliques == 0) return;
        ServerLevel monde = j.serverLevel();
        if (s.d.active(Relique.WITHER) && j.getRandom().nextDouble() < Reglages.CHANCE_WITHER.get()) {
            e.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 1), j);
            j.heal(Reglages.SOIN_WITHER.get().floatValue());
            monde.sendParticles(ParticleTypes.SOUL, e.getX(), e.getY() + e.getBbHeight() * 0.6, e.getZ(), 8, 0.3, 0.3, 0.3, 0.03);
        }
        if (s.d.active(Relique.DRAGON) && j.tickCount >= s.prochainSouffle) {
            s.prochainSouffle = j.tickCount + Reglages.DELAI_SOUFFLE.get() * 20;
            s.souffles.add(new Souffle(e.position(), j.tickCount + 80));
            son(j, e, SoundEvents.ENDER_DRAGON_SHOOT, 0.4f, 1.3f);
        }
        if (s.d.active(Relique.GARDIEN) && j.tickCount >= s.prochaineOnde) {
            s.prochaineOnde = j.tickCount + Reglages.DELAI_ONDE.get() * 20;
            onde(j, s, e);
        }
    }

    // ------------------------------------------------------------------ pouvoirs ultimes

    private static boolean ciblable(ServerPlayer j, Etat s, LivingEntity e) { return magieAutorisee(j, s, e) || !intouchable(j, e) && (e == s.frappee || e == s.agresseur); }

    /** Au tick suivant : on est peut-etre au milieu d'un coup en main sur la meme creature. */
    private static void ultimes(ServerPlayer j, Etat s, LivingEntity e) {
        if (s.d.actif(Ultime.EXPLOSION) && j.tickCount >= s.prochaineExplosion && j.getRandom().nextDouble() < Reglages.CHANCE_EXPLOSION.get()) {
            s.prochaineExplosion = j.tickCount + (int) (Reglages.DELAI_EXPLOSION.get() * 20);
            s.suites.add(new Suite(j.tickCount + 1, Ultime.EXPLOSION, e, e.getBoundingBox().getCenter(), new HashMap<>(), s.d.rang(Ultime.EXPLOSION)));
            Reseau.a(j, attentes(j, s));
        }
        if (s.d.actif(Ultime.FOUDRE) && j.tickCount >= s.prochaineFoudre) {
            s.prochaineFoudre = j.tickCount + (int) (Reglages.DELAI_FOUDRE.get() * 20);
            s.suites.add(new Suite(j.tickCount + 1, Ultime.FOUDRE, e, j.position().add(0, 1.5, 0), new HashMap<>(), s.d.rang(Ultime.FOUDRE) * Reglages.CIBLES_FOUDRE.get()));
            Reseau.a(j, attentes(j, s));
        }
    }

    /** Attente restante de chaque pouvoir ultime, en ticks. */
    private static Reseau.Attentes attentes(ServerPlayer j, Etat s) {
        return new Reseau.Attentes(Math.max(0, s.prochaineExplosion - j.tickCount), Math.max(0, s.prochaineFoudre - j.tickCount));
    }

    /**
     * Passe a la creature visible la plus proche de ce point. L'explosion ne reprend jamais la meme ;
     * l'arc prefere les nouvelles cibles, puis fait des allers-retours entre celles qu'il a le moins touchees.
     */
    private static void propager(ServerPlayer j, Etat s, Suite x, Vec3 de, double distance, int delai) {
        if (x.reste <= 1) return;
        j.level().getEntitiesOfClass(LivingEntity.class, new AABB(de, de).inflate(distance),
                        e -> e != x.cible && (x.type == Ultime.FOUDRE || !x.prises.containsKey(e.getId())) && e.getBoundingBox().getCenter().distanceToSqr(de) <= distance * distance && ciblable(j, s, e))
                .stream().sorted(Comparator.<LivingEntity>comparingInt(e -> x.prises.getOrDefault(e.getId(), 0)).thenComparingDouble(e -> e.getBoundingBox().getCenter().distanceToSqr(de)))
                .filter(e -> j.level().clip(new ClipContext(de, e.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, j)).getType() == net.minecraft.world.phys.HitResult.Type.MISS)
                .findFirst().ifPresent(e -> s.suites.add(new Suite(j.tickCount + delai, x.type, e, de, x.prises, x.reste - 1)));
    }

    /** Explosion sans degats de terrain, qui ne blesse que ce que l'epee a le droit d'attaquer. */
    private static void exploser(ServerPlayer j, Etat s, Suite x) {
        if (!j.isAlive() || x.cible.level() != j.level()) return;
        Vec3 c = x.cible.getBoundingBox().getCenter();
        double r = Reglages.RAYON_EXPLOSION.get();
        x.prises.merge(x.cible.getId(), 1, Integer::sum);
        ServerLevel monde = j.serverLevel();
        monde.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 4, r / 4, r / 6, r / 4, 0);
        monde.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 24, 0.3, 0.3, 0.3, 0.12);
        son(j, x.cible, SoundEvents.GENERIC_EXPLODE, 0.5f, 1.3f);
        for (LivingEntity e : monde.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(r), e -> ciblable(j, s, e) && e.getBoundingBox().distanceToSqr(c) <= r * r))
            blesser(j, e, (float) s.d.degatsUltime(Ultime.EXPLOSION));
        propager(j, s, x, c, r * 2, 5);
    }

    private static void arc(ServerPlayer j, Etat s, Suite x) {
        if (!j.isAlive() || x.cible.level() != j.level()) return;
        Vec3 c = x.cible.getBoundingBox().getCenter();
        x.prises.merge(x.cible.getId(), 1, Integer::sum);
        Reseau.autour(j, new Reseau.Arc(x.de, c));
        j.serverLevel().sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 10, 0.3, 0.4, 0.3, 0.2);
        son(j, x.cible, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.3f, 1.8f);
        if (ciblable(j, s, x.cible)) blesser(j, x.cible, (float) s.d.degatsUltime(Ultime.FOUDRE));
        propager(j, s, x, c, Reglages.SAUT_FOUDRE.get(), 2);
    }

    // ------------------------------------------------------------------ parade et lien

    /** @return vrai si une lame arrete ce coup */
    private static boolean parer(ServerPlayer j, DamageSource source, float degats) {
        Etat s = etat(j);
        // Il faut une lame libre : celle du dos, ou la seconde quand la premiere est en main
        if (!s.equipe || degats <= 0 || !s.d.a(Competence.PARADE) || s.enMain && !s.d.a(Competence.SECONDE) || !j.isAlive() || j.getAbilities().invulnerable
                || j.invulnerableTime > 10 || j.tickCount < s.prochaineParade) return false;
        Entity direct = source.getDirectEntity(), auteur = source.getEntity();
        if (direct == null || auteur == null || auteur == j || direct != auteur && !(direct instanceof net.minecraft.world.entity.projectile.Projectile)
                || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_SHIELD) || source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) return false;
        if (j.getRandom().nextDouble() >= s.d.chanceParade()) return false;
        s.prochaineParade = j.tickCount + (int) (Reglages.DELAI_PARADE.get() * 20);
        if (auteur instanceof LivingEntity e) {
            s.agresseur = e;
            s.tickAgresseur = j.tickCount;
        }
        int lame = j.tickCount < s.finEveil ? 2 : s.enMain ? 1 : 0;
        Reseau.autour(j, new Reseau.Frappe(j.getId(), auteur.getId(), Reseau.PARADE, (byte) lame, 10));
        Vec3 d = direct.position().subtract(j.position()).multiply(1, 0, 1).normalize().scale(0.8);
        j.serverLevel().sendParticles(ParticleTypes.CRIT, j.getX() + d.x, j.getY() + 1.2, j.getZ() + d.z, 12, 0.15, 0.3, 0.15, 0.25);
        son(j, j, SoundEvents.SHIELD_BLOCK, 0.8f, 1.5f);
        return true;
    }

    private static double lien(Etat s) { return s.lie ? 1 + s.d.bonusLien() : 1; }

    private static void viser(ServerPlayer j, Etat s, LivingEntity e) {
        s.visee = e;
        s.tickVisee = j.server.getTickCount();
    }

    /** Les deux joueurs se sont choisis, portent leur epee et sont proches. */
    private static boolean lienActif(ServerPlayer j, Etat s, boolean equipe) {
        if (!equipe || s.d.ami == null || !s.d.a(Competence.LIEN) || !j.isAlive() || !(j.level().getPlayerByUUID(s.d.ami) instanceof ServerPlayer a) || !a.isAlive() || a.isSpectator()) return false;
        Etat o = ETATS.get(s.d.ami);
        // Un peu de marge pour ne pas couper et remettre le lien sans arret
        double portee = Reglages.LIEN_DISTANCE.get() + (s.lie ? 3 : 0);
        return o != null && o.equipe && o.d.a(Competence.LIEN) && j.getUUID().equals(o.d.ami) && a.distanceToSqr(j) <= portee * portee;
    }

    static void lier(ServerPlayer j, UUID ami) {
        Etat s = etat(j);
        if (java.util.Objects.equals(ami, s.d.ami)) return;
        if (ami == null) {
            s.d.ami = null;
            s.d.amiNom = "";
        } else {
            ServerPlayer a = j.server.getPlayerList().getPlayer(ami);
            if (a == null || a == j || !s.d.a(Competence.LIEN)) return;
            s.d.ami = ami;
            s.d.amiNom = a.getGameProfile().getName();
            String moi = j.getGameProfile().getName();
            boolean mutuel = j.getUUID().equals(etat(a).d.ami);
            j.sendSystemMessage(Component.literal(mutuel ? "Ton épée est liée à celle de " + s.d.amiNom + "." : "En attente : " + s.d.amiNom + " doit te choisir aussi (menu de l'épée, onglet Cibles).").withStyle(ChatFormatting.AQUA));
            // Pas plus d'une demande toutes les 10 s
            if (j.server.getTickCount() >= s.demandeLien) {
                s.demandeLien = j.server.getTickCount() + 200;
                a.sendSystemMessage(Component.literal(mutuel ? "Ton épée est liée à celle de " + moi + "."
                        : moi + " veut lier son épée à la tienne. Choisis son nom dans le menu de l'épée, onglet Cibles.").withStyle(ChatFormatting.AQUA));
            }
        }
        verifierEquipement(j, s);
        enregistrer(j, s);
    }

    private static void souffler(ServerPlayer j, Etat s) {
        for (Iterator<Souffle> i = s.souffles.iterator(); i.hasNext(); ) {
            Souffle f = i.next();
            if (j.tickCount >= f.fin) {
                i.remove();
                continue;
            }
            if (j.tickCount % 4 == 0) j.serverLevel().sendParticles(ParticleTypes.DRAGON_BREATH, f.pos.x, f.pos.y + 0.3, f.pos.z, 24, 1.4, 0.2, 1.4, 0.01);
            if (j.tickCount % 10 != 0) continue;
            for (LivingEntity e : j.level().getEntitiesOfClass(LivingEntity.class, new AABB(f.pos, f.pos).inflate(3, 1.5, 3), e -> magieAutorisee(j, s, e)))
                blesser(j, e, Reglages.DEGATS_SOUFFLE.get().floatValue());
        }
    }

    /** Une onde droite du joueur vers la cible, qui traverse tout sur 14 blocs. */
    private static void onde(ServerPlayer j, Etat s, LivingEntity cible) {
        Vec3 depart = j.position().add(0, 1.3, 0), sens = cible.getBoundingBox().getCenter().subtract(depart).normalize();
        for (int k = 1; k <= 14; k++) {
            Vec3 p = depart.add(sens.scale(k));
            j.serverLevel().sendParticles(ParticleTypes.SONIC_BOOM, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
        son(j, j, SoundEvents.WARDEN_SONIC_BOOM, 0.6f, 1.2f);
        for (LivingEntity e : j.level().getEntitiesOfClass(LivingEntity.class, new AABB(depart, depart.add(sens.scale(14))).inflate(1.5), e -> e == cible && !intouchable(j, e) || magieAutorisee(j, s, e))) {
            Vec3 v = e.getBoundingBox().getCenter().subtract(depart);
            double d = v.dot(sens);
            if (d > 0 && d < 14 && v.subtract(sens.scale(d)).length() < 1.3) blesser(j, e, Reglages.DEGATS_ONDE.get().floatValue(), SourceEpee.de(j, j.damageSources().sonicBoom(j)));
        }
    }

    // ------------------------------------------------------------------ ame

    private static long jour(ServerPlayer j) { return j.serverLevel().getServer().overworld().getDayTime() / 24000 + 1; }

    private static void noter(ServerPlayer j, Etat s, String texte, String cle) {
        s.d.ame.noter(jour(j), texte, cle);
        s.d.sauver(j);
        Reseau.a(j, new Reseau.Journal(s.d.ame.journalNbt()));
    }

    /** Donne a cet objet le skin et le nom de l'epee du joueur. */
    static void habiller(ServerPlayer j, ItemStack pile) {
        Donnees d = etat(j).d;
        EpeeItem.habiller(pile, d.skin, d.ame.nom);
    }

    static void baptiser(ServerPlayer j, String brut) {
        Etat s = etat(j);
        String nom = Ame.nettoyer(brut);
        if (nom.equals(s.d.ame.nom)) return;
        s.d.ame.nom = nom;
        verifierEquipement(j, s);
        noter(j, s, nom.isEmpty() ? "Elle a perdu son nom." : "Elle reçoit le nom de « " + nom.replace("%", "") + " ».", null);
        enregistrer(j, s);
    }

    /** Le plus gros coup. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void degats(LivingDamageEvent ev) {
        Entity auteur = ev.getSource().getEntity(), direct = ev.getSource().getDirectEntity();
        if (auteur instanceof ServerPlayer j && ev.getEntity() != j) {
            Etat s = etat(j);
            if ((coupDeLEpee || s.enMain && direct == j || direct instanceof EvokerFangs c && c.getTags().contains(MARQUE)) && ev.getAmount() > s.d.ame.record && ev.getAmount() < 1e6f)
                s.d.ame.record = ev.getAmount();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void mortDuPorteur(LivingDeathEvent ev) {
        if (!(ev.getEntity() instanceof ServerPlayer j)) return;
        Etat s = etat(j);
        if (!s.equipe) return;
        s.d.ame.morts++;
        if (s.d.ame.morts == 1) noter(j, s, "Son porteur tombe pour la première fois.", null);
        s.d.sauver(j);
    }

    /** Souvenirs lies aux monstres tues. */
    private static void souvenirs(ServerPlayer j, Etat s, LivingEntity e, int niveauAvant) {
        Ame a = s.d.ame;
        if (e.getMaxHealth() >= 150) {
            String cle = e.getType().getDescriptionId();
            int n = a.boss.merge(cle, 1, Integer::sum);
            if (n == 1) noter(j, s, "Première victoire contre : %s.", cle);
        }
        for (int n = niveauAvant + 1; n <= s.d.niveau; n++) {
            if (n != 10 && n != 25 && n % 50 != 0) continue;
            noter(j, s, "Elle atteint le niveau " + n + ".", null);
        }
        if (s.d.kills % 1000 == 0) noter(j, s, s.d.kills + " monstres vaincus.", null);
    }

    /** Effet de l'element choisi sur ce que la lame touche. */
    private static void elementaire(ServerPlayer j, Etat s, LivingEntity e) {
        int el = s.d.element;
        if (el == 0 || !e.isAlive() || !s.d.a(s.d.competenceElement(el))) return;
        int duree = s.d.dureeElement(el), rang = s.d.rangElement(el);
        switch (el) {
            case 1 -> e.setSecondsOnFire(Math.max(1, duree / 20));
            case 2 -> {
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duree, 1 + rang), j);
                if (e.canFreeze()) e.setTicksFrozen(Math.max(e.getTicksFrozen(), e.getTicksRequiredToFreeze() + duree));
            }
            default -> {
                MobEffectInstance poison = new MobEffectInstance(MobEffects.POISON, duree, rang);
                e.addEffect(e.canBeAffected(poison) ? poison : new MobEffectInstance(MobEffects.WITHER, duree, rang), j);
            }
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
        float degats = (float) (s.d.degats() * s.d.facteurDegats() * (lame == 1 ? 0.5 : 1) * lien(s));
        viser(j, s, cible);
        int type = s.d.attaque;
        Reseau.autour(j, new Reseau.Frappe(j.getId(), cible.getId(), (byte) type, (byte) lame, s.d.intervalle()));
        son(j, j, type == 1 ? SoundEvents.ILLUSIONER_CAST_SPELL : SoundEvents.PLAYER_ATTACK_SWEEP, type == Reseau.RICOCHET ? 0.15f : 0.35f, 1.6f);
        s.impacts.add(new Impact(j.tickCount + VOL, cible, type, degats));
    }

    private static void toucher(ServerPlayer j, Etat s, Impact p) {
        if (!j.isAlive() || p.cible.level() != j.level() || intouchable(j, p.cible)) return;
        if (p.type == 2) {
            for (LivingEntity e : j.level().getEntitiesOfClass(LivingEntity.class, p.cible.getBoundingBox().inflate(3, 1, 3),
                    e -> e != p.cible && autoAutorise(j, s, e))) {
                blesser(j, e, p.degats);
                elementaire(j, s, e);
            }
        }
        blesser(j, p.cible, p.degats);
        elementaire(j, s, p.cible);
        reliques(j, s, p.cible);
        ultimes(j, s, p.cible);
        son(j, p.cible, SoundEvents.PLAYER_ATTACK_CRIT, 0.4f, 1.4f);
    }

    private static float critique(ServerPlayer j, Etat s, LivingEntity e, float degats) {
        if (j.getRandom().nextDouble() >= s.d.chanceCritique()) return degats;
        j.crit(e);
        son(j, e, SoundEvents.PLAYER_ATTACK_CRIT, 0.6f, 0.8f);
        return (float) (degats * s.d.degatsCritiques());
    }

    /** Part de butin en plus sur cette creature, 0 si elle n'y a pas droit. */
    static double butin(LivingEntity e, DamageSource source) {
        if (e instanceof Player || e.getMaxHealth() >= 150 || e.level().isClientSide) return 0;
        ServerPlayer j = tueur(e, source);
        if (j == null) return 0;
        Etat s = etat(j);
        return s.equipe ? s.d.butin() : 0;
    }

    /** Le joueur a qui revient cette mort : coup direct, vex allie, ou dernier a l'avoir frappee (feu, poison). */
    private static ServerPlayer tueur(LivingEntity e, DamageSource source) {
        Entity t = source.getEntity();
        if (t instanceof ServerPlayer p) return p;
        if (t instanceof Vex v && v.getTags().contains(MARQUE)) {
            for (Map.Entry<UUID, Etat> x : ETATS.entrySet())
                if (x.getValue().vex.contains(v)) return ((ServerLevel) e.level()).getServer().getPlayerList().getPlayer(x.getKey());
        }
        return e.getKillCredit() instanceof ServerPlayer p ? p : null;
    }

    /** Les coups de l'epee ne genent pas ceux du joueur : l'invulnerabilite passagere est ignoree puis remise. */
    private static void blesser(ServerPlayer j, LivingEntity e, float degats) { blesser(j, e, degats, SourceEpee.de(j, j.damageSources().playerAttack(j))); }

    private static void blesser(ServerPlayer j, LivingEntity e, float degats, DamageSource source) {
        int avant = e.invulnerableTime;
        degats = critique(j, etat(j), e, degats);
        e.invulnerableTime = 0;
        coupDeLEpee = true;
        try {
            if (e.hurt(source, degats)) illuminer(e);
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
                if (cible != null) cibles.add(cible);
                int coups = s.d.coupsEclair();
                monde.getEntitiesOfClass(LivingEntity.class, new AABB(vise, vise).inflate(6), e -> e != cible && magieAutorisee(j, s, e))
                        .stream().sorted(Comparator.comparingDouble(e -> e.distanceToSqr(vise))).limit(coups - cibles.size()).forEach(cibles::add);
                // Les coups sont distribues a tour de role : 1 cible = tout pour elle, 2 cibles = 2 + 1, 3 cibles = 1 chacune
                for (int f = 0; f < coups; f++)
                    s.foudres.add(new Foudre(j.tickCount + 1 + f * 5, cibles.isEmpty() ? null : cibles.get(f % cibles.size()), vise));
            }
            case 2 -> {
                if (s.enMain && s.d.forme == 1) {
                    // Eventail devant le joueur : trois larges bandes, une de plus par rang de Machoires
                    Vec3 sens = Vec3.directionFromRotation(0, j.getYRot());
                    int bandes = 2 + nombre;
                    for (int r = 0; r < bandes; r++) {
                        Vec3 d = sens.yRot((r - (bandes - 1) / 2f) * 0.42f), cote = new Vec3(-d.z, 0, d.x);
                        for (int i = 0; i < 12; i++) for (int k = -1; k <= 1; k += 2) {
                            // Les bandes s'elargissent en s'eloignant
                            Vec3 p = j.position().add(d.scale(2.5 + 1.25 * i)).add(cote.scale(k * (0.45 + 0.05 * i)));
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
                s.mordus.clear();
                s.centreZone = j.position();
                s.finZone = j.tickCount + rang * 2 + 10;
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

    /** Un ennemi passe entre deux crocs est mordu quand meme, une fois. */
    private static void finirZone(ServerPlayer j, Etat s) {
        s.finZone = 0;
        double r = s.d.rayonCrocs() + 0.7;
        float degats = (float) (Reglages.DEGATS_CROCS.get() + s.d.puissance(2));
        for (LivingEntity e : j.level().getEntitiesOfClass(LivingEntity.class, new AABB(s.centreZone, s.centreZone).inflate(r, 2, r), e -> {
            double x = e.getX() - s.centreZone.x, z = e.getZ() - s.centreZone.z, d = x * x + z * z;
            return d <= r * r && d >= 1.3 * 1.3 && !s.mordus.contains(e.getId())
                    && (magieAutorisee(j, s, e) || !intouchable(j, e) && (e == s.frappee || e == s.agresseur));
        })) blesser(j, e, degats);
    }

    /** Un coup de foudre : sur la cible, ou sur ce qui se trouve a l'endroit vise. */
    private static void foudroyer(ServerPlayer j, Etat s, Foudre f) {
        LivingEntity cible = f.cible;
        if (!j.isAlive() || cible != null && cible.level() != j.level()) return;
        Vec3 p = cible == null ? f.pos : cible.position();
        Reseau.autour(j, new Reseau.Foudre(p.x, p.y, p.z));
        j.level().playSound(null, p.x, p.y, p.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.7f, 1.2f);
        float degats = (float) (Reglages.DEGATS_ECLAIR.get() + s.d.puissance(1));
        if (cible == null) {
            for (LivingEntity e : j.level().getEntitiesOfClass(LivingEntity.class, new AABB(p, p).inflate(1.5), e -> magieAutorisee(j, s, e))) blesser(j, e, degats);
        } else if (!intouchable(j, cible)) blesser(j, cible, degats);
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
        if (ev.getEntity() instanceof ServerPlayer j && parer(j, ev.getSource(), ev.getAmount())) {
            ev.setCanceled(true);
            return;
        }
        // Balayage de l'epee tenue en main, fleches, explosions... : tout ce qui vient d'un joueur ou d'une autre invocation
        Entity auteur = ev.getSource().getEntity();
        if (ev.getEntity() instanceof Vex v && v.getTags().contains(MARQUE)
                && (auteur instanceof Player || auteur != null && auteur.getTags().contains(MARQUE))) {
            ev.setCanceled(true);
            return;
        }
        if (!(ev.getSource() instanceof SourceEpee) && ev.getSource().getDirectEntity() instanceof EvokerFangs c && c.getTags().contains(MARQUE)
                && c.getOwner() instanceof ServerPlayer j) {
            Etat s = etat(j);
            LivingEntity e = ev.getEntity();
            if (!magieAutorisee(j, s, e) && (intouchable(j, e) || e != s.frappee && e != s.agresseur)) ev.setCanceled(true);
            else {
                e.invulnerableTime = 0; // chaque croc compte
                s.mordus.add(e.getId());
                // Meme morsure, mais au nom de l'epee pour le message de mort
                ev.setCanceled(true);
                e.hurt(SourceEpee.de(j, ev.getSource()), ev.getAmount());
            }
        }
    }

    @SubscribeEvent
    public static void blessure(LivingHurtEvent ev) {
        if (ev.getSource().getDirectEntity() instanceof EvokerFangs c && c.getTags().contains(MARQUE) && c.getOwner() instanceof ServerPlayer p) {
            illuminer(ev.getEntity());
            ev.setAmount(critique(p, etat(p), ev.getEntity(), (float) (ev.getAmount() - 6 + Reglages.DEGATS_CROCS.get() + etat(p).d.puissance(2)))); // 6 = croc vanilla
        }
        if (ev.getSource().getEntity() instanceof ServerPlayer j && !coupDeLEpee && ev.getEntity() != j
                && !(ev.getSource().getDirectEntity() instanceof EvokerFangs)) {
            Etat s = etat(j);
            // Coup donne avec l'epee en main
            if (s.enMain && ev.getSource().getDirectEntity() == j) {
                illuminer(ev.getEntity());
                ev.setAmount(critique(j, s, ev.getEntity(), ev.getAmount()));
                if (!intouchable(j, ev.getEntity())) {
                    elementaire(j, s, ev.getEntity());
                    reliques(j, s, ev.getEntity());
                    ultimes(j, s, ev.getEntity());
                    viser(j, s, ev.getEntity());
                }
            }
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
        if (!(e instanceof Enemy) || e.getTags().contains(MARQUE) || e.level().isClientSide || e.getTags().contains(COMPTE)) return;
        ServerPlayer j = tueur(e, ev.getSource());
        if (j == null) return;
        Etat s = etat(j);
        if (!s.equipe) return;
        // Un boss peut « mourir » plusieurs fois pendant son agonie
        if (e.getMaxHealth() >= 150) e.addTag(COMPTE);
        int niveauAvant = s.d.niveau;
        double xp = Math.min(e.getMaxHealth() * Reglages.XP_MULTIPLICATEUR.get(), Reglages.XP_MAX_PAR_KILL.get());
        if (e instanceof Mob m && m.getSpawnType() == MobSpawnType.SPAWNER) xp /= Reglages.DIVISEUR_SPAWNER.get();
        s.d.kills++;
        if (s.d.a(Competence.EVEIL) && !s.d.eveilPret() && j.tickCount >= s.finEveil) {
            s.d.eveil = Math.min(Reglages.EVEIL_REQUIS.get(), s.d.eveil + (int) Math.ceil(e.getMaxHealth()));
            if (s.d.eveilPret()) {
                j.displayClientMessage(Component.literal("L'Éveil est prêt : Maj + ²").withStyle(ChatFormatting.GOLD), true);
                son(j, j, SoundEvents.BEACON_POWER_SELECT, 0.6f, 1.6f);
            }
        }
        if (s.d.gagner((int) Math.round(xp)) > 0) {
            j.sendSystemMessage(Component.literal("Ton épée passe au niveau " + s.d.niveau + " ! ").withStyle(ChatFormatting.GOLD)
                    .append(Component.literal(s.d.niveau <= Reglages.NIVEAU_MAX.get() || s.d.pointsLibres() > 0 ? s.d.pointsLibres() + " point(s) à dépenser."
                            : "Dégâts +" + Math.round((s.d.bonusNiveau() - 1) * 100) + " %.").withStyle(ChatFormatting.YELLOW)));
            if (s.d.pointsUltimes() > 0) j.sendSystemMessage(Component.literal(niveauAvant < Reglages.NIVEAU_ULTIME.get() ? "Un nouvel onglet apparaît dans le menu de l'épée : Ultime."
                    : s.d.pointsUltimes() + " point(s) ultime(s) à dépenser.").withStyle(ChatFormatting.LIGHT_PURPLE));
            son(j, j, SoundEvents.PLAYER_LEVELUP, 0.6f, 1.4f);
        }
        souvenirs(j, s, e, niveauAvant);
        enregistrer(j, s);
    }

    /** Un vex laisse par un arret du serveur n'est plus relie a personne : on le retire. */
    @SubscribeEvent
    public static void arrivee(EntityJoinLevelEvent ev) {
        if (ev.loadedFromDisk() && !ev.getLevel().isClientSide && ev.getEntity() instanceof Vex v && v.getTags().contains(MARQUE)) ev.setCanceled(true);
    }

    // ------------------------------------------------------------------ synchronisation

    private static Reseau.Perso perso(Etat s) { return new Reseau.Perso(s.d.ecrire(false), s.equipe, s.rechargeMagie, s.rechargeTotale, s.lie); }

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
        CuriosApi.getCuriosInventory(j).ifPresent(c -> c.findFirstCurio(EpeeFlottante.EPEE.get()).ifPresent(r -> EpeeItem.habiller(r.stack(), s.d.skin, s.d.ame.nom)));
        if (s.enMain) EpeeItem.habiller(j.getMainHandItem(), s.d.skin, s.d.ame.nom);
        boolean lie = lienActif(j, s, equipe);
        if (lie != s.lie) {
            s.lie = lie;
            Reseau.a(j, perso(s));
            if (lie && j.server.getTickCount() >= s.annonceLien) {
                s.annonceLien = j.server.getTickCount() + 1200;
                j.displayClientMessage(Component.literal("Épées liées avec " + s.d.amiNom + " : dégâts +" + Math.round(s.d.bonusLien() * 100) + " %").withStyle(ChatFormatting.AQUA), true);
                son(j, j, SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 1.2f);
            }
        }
        Reseau.Visuel v = new Reseau.Visuel(j.getUUID(), equipe, s.enMain, s.d.a(Competence.SECONDE), (byte) s.d.element, (byte) s.d.couleur, (byte) s.d.effet, s.d.poses(), s.d.skin);
        bonus(j, Attributes.MOVEMENT_SPEED, VITESSE, equipe ? s.d.vitesse() : 0, AttributeModifier.Operation.MULTIPLY_BASE);
        // Valeurs de base du joueur : 1 degat, 4 coups par seconde
        bonus(j, Attributes.ATTACK_DAMAGE, DEGATS_MAIN, s.enMain ? s.d.degatsMain() * lien(s) - 1 : 0, AttributeModifier.Operation.ADDITION);
        bonus(j, Attributes.ATTACK_SPEED, CADENCE_MAIN, s.enMain ? s.d.vitesseMain() - 4 : 0, AttributeModifier.Operation.ADDITION);
        bonus(j, ForgeMod.ENTITY_REACH.get(), ALLONGE_MAIN, s.enMain ? s.d.allonge() : 0, AttributeModifier.Operation.ADDITION);
        if (!s.journalEnvoye || equipe && s.d.ame.naissance < 0) {
            s.journalEnvoye = true;
            if (equipe && s.d.ame.naissance < 0) {
                s.d.ame.naissance = (int) jour(j);
                noter(j, s, s.d.kills == 0 ? "Elle choisit " + j.getGameProfile().getName() + "." : "L'âme de l'épée s'éveille, après " + s.d.kills + " monstres vaincus.", null);
            } else Reseau.a(j, new Reseau.Journal(s.d.ame.journalNbt()));
        }
        if (v.equals(s.visuel)) return;
        if (s.visuel == null) Reseau.a(j, attentes(j, s));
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
            s.finZone = 0;
            s.finEveil = 0;
            s.souffles.clear();
            s.prochainSouffle = s.prochaineOnde = 0;
            s.suites.clear();
            s.prochaineExplosion = s.prochaineFoudre = s.prochaineParade = 0;
            s.visee = null;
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
        if (ev.getEntity() instanceof ServerPlayer j) {
            Etat s = etat(j);
            s.d.sauver(j);
        }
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
            if (s != null && s.visuel != null) {
                Reseau.a(j, s.visuel);
                if (vu.tickCount < s.finEveil) Reseau.a(j, new Reseau.Eveil(vu.getUUID(), s.finEveil - vu.tickCount, false));
            }
        }
    }

    // ------------------------------------------------------------------ demandes du menu

    /** Objets dont l'apparence peut etre copiee : armes et outils de tous les mods, mais pas les armures ni les boucliers. */
    public static boolean estOutil(ItemStack p) {
        if (p.isEmpty() || p.is(EpeeFlottante.EPEE.get())) return false;
        if (p.getItem() instanceof Equipable) return false;
        return p.isDamageableItem() || p.getItem() instanceof TieredItem || p.is(ItemTags.TOOLS)
                || ForgeRegistries.ITEMS.getKey(p.getItem()).getPath().matches("(.*_)?(sword|dagger|spear|katana|rapier|saber|scythe|axe|pickaxe|shovel|hoe|hammer|wrench|staff|wand|mace|knife|cleaver)");
    }

    static void action(ServerPlayer j, Reseau.Action a) {
        Etat s = etat(j);
        Donnees d = s.d;
        int v = a.valeur();
        switch (a.type()) {
            case Reseau.ACHETER -> {
                if (v < 0 || v >= Competence.values().length || !d.achetable(Competence.values()[v])) return;
                d.rangs[v]++;
                // Le premier element ou la premiere magie est active tout de suite
                int el = v - Competence.FEU.ordinal() + 1, ma = v - Competence.ECLAIR.ordinal() + 1;
                if (d.element == 0 && el >= 1 && el <= 3) d.element = el;
                if (d.magie == 0 && ma >= 1 && ma <= 3) d.magie = ma;
                son(j, j, SoundEvents.ENCHANTMENT_TABLE_USE, 0.5f, 1.4f);
            }
            case Reseau.AMELIORER -> {
                if (v < 0 || v >= Amelioration.values().length || !d.achetable(Amelioration.values()[v])) return;
                d.ameliorations[v]++;
                son(j, j, SoundEvents.ENCHANTMENT_TABLE_USE, 0.5f, 0.9f);
            }
            case Reseau.EVEIL -> eveiller(j, s);
            case Reseau.RELIQUE -> {
                if (v < 0 || v >= Relique.values().length) return;
                Relique r = Relique.values()[v];
                if (d.a(r)) d.reliquesCoupees ^= 1 << v;
                else {
                    if (!d.reliquesOuvertes()) return;
                    if (!j.getAbilities().instabuild) {
                        int k = -1;
                        for (int i = 0; i < j.getInventory().getContainerSize() && k < 0; i++) if (j.getInventory().getItem(i).is(r.objet())) k = i;
                        if (k < 0) return;
                        j.getInventory().getItem(k).shrink(1);
                    }
                    d.reliques |= 1 << v;
                    noter(j, s, "Elle absorbe " + r.journal + ".", null);
                    son(j, j, SoundEvents.TOTEM_USE, 0.5f, 0.7f);
                }
            }
            case Reseau.ULTIME -> {
                if (v < 0 || v >= Ultime.values().length || !d.achetable(Ultime.values()[v])) return;
                d.ultimes[v]++;
                son(j, j, SoundEvents.TOTEM_USE, 0.4f, 1.4f);
            }
            case Reseau.ULTIME_COUPER -> {
                if (v < 0 || v >= Ultime.values().length || d.ultimes[v] == 0) return;
                d.ultimesCoupes ^= 1 << v;
            }
            case Reseau.COULEUR -> {
                if (v < 0 || v >= Donnees.NB_COULEURS) return;
                d.couleur = v;
            }
            case Reseau.EFFET -> {
                if (v < 0 || v >= Donnees.EFFETS.length || d.niveau < Donnees.EFFETS_NIVEAU[v]) return;
                d.effet = v;
            }
            case Reseau.POSE -> {
                // 0-11 : reglage x 1000 + valeur + 500 ; 12 : miroir ; 13 : tout remettre a zero
                int i = v / 1000, valeur = v % 1000 - 500;
                if (v < 0 || i > 13) return;
                if (i < 12) d.regler(i, valeur);
                else if (i == 12) d.miroir = valeur > -500;
                else {
                    java.util.Arrays.fill(d.pose, 0);
                    d.miroir = true;
                }
            }
            case Reseau.ELEMENT -> {
                if (v < 0 || v > 3 || v > 0 && !d.a(d.competenceElement(v))) return;
                d.element = v;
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
                    if (!estOutil(p)) return;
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
