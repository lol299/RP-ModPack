package fr.rp.epeeflottante.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.rp.epeeflottante.Combat;
import fr.rp.epeeflottante.Competence;
import fr.rp.epeeflottante.Donnees;
import fr.rp.epeeflottante.EpeeFlottante;
import fr.rp.epeeflottante.Reseau;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Dessine les lames dans le monde : repos dans le dos, vol vers la cible, foudre. */
@Mod.EventBusSubscriber(modid = EpeeFlottante.ID, value = Dist.CLIENT)
final class Rendu {
    private static final int ALLER = 6, FRAPPE = 11, FIN = 15;
    private static final Vec3 HAUT = new Vec3(0, 1, 0);

    static final class Vol {
        final Entity cible;
        final byte type;
        final int debut, duree;
        /** Ricochet : la lame part de la ou elle etait. */
        final Place depart;
        Vec3 dernier;

        Vol(Entity cible, byte type, int debut, int duree, Place depart) {
            this.duree = duree;
            this.depart = depart;
            this.cible = cible;
            this.type = type;
            this.debut = debut;
            this.dernier = cible.getBoundingBox().getCenter();
        }

        int fin() { return type == Reseau.RICOCHET ? duree + 8 : type == Reseau.PARADE ? 10 : FIN; }

        Vec3 centre(float pt) {
            if (!cible.isRemoved()) dernier = cible.getPosition(pt).add(0, cible.getBbHeight() * 0.55, 0);
            return dernier;
        }
    }

    private record Place(Vec3 pos, Quaternionf sens) {}

    private record Foudre(Vec3 pos, int debut, long graine) {}

    private static final List<Foudre> FOUDRES = new ArrayList<>();

    private record Arc(Vec3 de, Vec3 a, int debut) {}

    private static final List<Arc> ARCS = new ArrayList<>();

    static void arc(Vec3 de, Vec3 a) { ARCS.add(new Arc(de, a, Client.ticks)); }

    /** Couleurs de trainee ; la premiere suit l'element, ou fait un arc-en-ciel sans element. */
    static final int[] COULEURS = {0, 0xFFFFFF, 0xFF3B30, 0xFF8A1E, 0xFFD23C, 0x5BE04A, 0x36E0E0, 0x3C7BFF, 0xA24BFF, 0xFF6FC4};
    static final String[] NOMS_COULEURS = {"Automatique (élément ou arc-en-ciel)", "Blanc", "Rouge", "Orange", "Or", "Vert", "Cyan", "Bleu", "Violet", "Rose"};

    static int teinte(int couleur, int element, float temps) {
        if (couleur > 0 && couleur < COULEURS.length) return COULEURS[couleur];
        return element > 0 && element < 4 ? EcranEpee.COULEURS_ELEMENTS[element] : Mth.hsvToRgb(Mth.frac(temps * 0.13f), 0.55f, 1);
    }

    private static net.minecraft.core.particles.ParticleOptions particule(int effet, int teinte) {
        return switch (effet) {
            case 1 -> null;
            case 2 -> net.minecraft.core.particles.ParticleTypes.FLAME;
            case 3 -> net.minecraft.core.particles.ParticleTypes.SNOWFLAKE;
            case 4 -> net.minecraft.core.particles.ParticleTypes.CHERRY_LEAVES;
            case 5 -> net.minecraft.core.particles.ParticleTypes.NOTE;
            case 6 -> net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME;
            case 7 -> net.minecraft.core.particles.ParticleTypes.END_ROD;
            default -> new DustParticleOptions(new Vector3f((teinte >> 16 & 255) / 255f, (teinte >> 8 & 255) / 255f, (teinte & 255) / 255f), 0.8f);
        };
    }

    /** Ruban de lumiere derriere une lame en vol : sa place d'il y a quelques instants se recalcule, rien n'est memorise. */
    private static void trainee(PoseStack pile, VertexConsumer c, Vec3 camera, AbstractClientPlayer j, Client.Lame l, int i, Vol v, float pt, boolean moi) {
        Matrix4f m = pile.last().pose();
        Vec3 haut = null, bas = null, milieu = null, bord = null;
        final int n = 14;
        for (int k = 0; k <= n; k++) {
            float t = pt - k * 0.35f;
            if (Client.ticks + t < v.debut) return;
            Place p = placer(j, l, i, t);
            if (v.type == 1) p = projectile(p, v, t);
            if (p == null || moi && p.pos.distanceToSqr(camera) < 1.4) {
                haut = milieu = null;
                continue;
            }
            Vector3f d = p.sens.transform(new Vector3f(0, 1, 0));
            Vec3 lame = new Vec3(d.x, d.y, d.z), h = p.pos.add(lame.scale(0.55)).subtract(camera), b = p.pos.add(lame.scale(-0.1)).subtract(camera);
            if (haut != null) {
                int c1 = teinte(l.couleur, l.element, Client.ticks + t + 0.35f), c2 = teinte(l.couleur, l.element, Client.ticks + t);
                float a1 = 0.55f * (1 - (k - 1f) / n), a2 = 0.55f * (1 - (float) k / n);
                // Le bord bas est transparent : la trainee s'efface vers la garde
                sommets(m, c, new Vec3[]{haut, bas, b, h}, new int[]{c1, c1, c2, c2}, new float[]{a1, 0, 0, a2});
            }
            // Coeur lumineux tourne vers la camera : visible meme quand la lame vole pointe en avant
            Vec3 o = p.pos.subtract(camera);
            if (milieu != null) {
                Vec3 cote = o.subtract(milieu).cross(o);
                if (cote.lengthSqr() > 1e-8) {
                    float e1 = 1 - (k - 1f) / n, e2 = 1 - (float) k / n;
                    cote = cote.normalize().scale(0.16);
                    Vec3 ici = cote.scale(e2), la = bord == null ? cote.scale(e1) : bord;
                    int c1 = teinte(l.couleur, l.element, Client.ticks + t + 0.35f), c2 = teinte(l.couleur, l.element, Client.ticks + t);
                    sommets(m, c, new Vec3[]{milieu.subtract(la), milieu.add(la), o.add(ici), o.subtract(ici)}, new int[]{c1, c1, c2, c2}, new float[]{0.8f * e1, 0.8f * e1, 0.8f * e2, 0.8f * e2});
                    bord = ici;
                }
            } else bord = null;
            milieu = o;
            haut = h;
            bas = b;
        }
    }

    /** Quadrilatere visible des deux cotes. */
    private static void sommets(Matrix4f m, VertexConsumer c, Vec3[] p, int[] t, float[] a) {
        for (int k = 0; k < 8; k++) {
            int i = k < 4 ? k : 7 - k;
            c.vertex(m, (float) p[i].x, (float) p[i].y, (float) p[i].z).color(t[i] >> 16 & 255, t[i] >> 8 & 255, t[i] & 255, (int) (a[i] * 255)).endVertex();
        }
    }

    /** Eclair brise entre deux points. */
    private static void dessinerArc(PoseStack pile, VertexConsumer c, Vec3 camera, Arc f, float pt) {
        float vie = (Client.ticks + pt - f.debut) / 8;
        if (vie >= 1) return;
        Vec3 d = f.a.subtract(f.de);
        if (d.lengthSqr() < 1e-4) return;
        Random h = new Random(f.a.hashCode() * 31L + f.debut + (Client.ticks - f.debut) / 2);
        Vec3 u = d.normalize(), x = (Math.abs(u.y) < 0.9 ? u.cross(HAUT) : u.cross(new Vec3(1, 0, 0))).normalize(), y = u.cross(x);
        int n = Math.max(3, (int) (d.length() / 0.7));
        Matrix4f m = pile.last().pose();
        Vec3 avant = f.de.subtract(camera);
        for (int k = 1; k <= n; k++) {
            double e = k == n ? 0 : 0.5;
            Vec3 p = f.de.add(d.scale((double) k / n)).add(x.scale((h.nextDouble() - 0.5) * e)).add(y.scale((h.nextDouble() - 0.5) * e)).subtract(camera);
            for (double l : new double[]{0.03, 0.1}) for (Vec3 cote : new Vec3[]{x.scale(l), y.scale(l)}) {
                float a = (1 - vie) * (l < 0.05 ? 0.95f : 0.35f);
                sommets(m, c, new Vec3[]{avant.subtract(cote), avant.add(cote), p.add(cote), p.subtract(cote)}, new int[]{0xA6D8FF, 0xA6D8FF, 0xA6D8FF, 0xA6D8FF}, new float[]{a, a, a, a});
            }
            avant = p;
        }
    }

    static void foudre(Vec3 pos) { FOUDRES.add(new Foudre(pos, Client.ticks, pos.hashCode() * 31L + Client.ticks)); }

    /** Rotation qui pointe la lame (axe Y) vers d, son plat tourne vers n. */
    private static Quaternionf orienter(Vec3 d, Vec3 n) {
        d = d.normalize();
        n = n.subtract(d.scale(n.dot(d)));
        if (n.lengthSqr() < 1e-6) n = Math.abs(d.y) < 0.9 ? d.cross(HAUT) : d.cross(new Vec3(1, 0, 0));
        n = n.normalize();
        Vec3 x = d.cross(n);
        return new Quaternionf().setFromNormalized(new Matrix3f(x.toVector3f(), d.toVector3f(), n.toVector3f()));
    }

    /** Taille des lames de l'Eveil : elles jaillissent puis s'effacent. */
    private static float eclosion(Client.Lame l, float pt) {
        float t = Client.ticks + pt;
        return doux((t - l.debutEveil) / 12) * doux((l.finEveil - t) / 10);
    }

    /**
     * Une des 9 lames en couronne autour du joueur, pointe vers le haut et l'exterieur.
     * Les lames 0 et 1 sont celles du dos : elles rejoignent la couronne puis reviennent a leur place.
     */
    private static Place couronne(AbstractClientPlayer j, Client.Lame l, int i, float pt) {
        float t = Client.ticks + pt, e = eclosion(l, pt);
        double a = Math.PI * 2 * i / Combat.LAMES_EVEIL + t * 0.09;
        boolean vraie = vraie(l, i);
        if (!vraie) a += (1 - e) * 4;
        Vec3 rayon = new Vec3(Math.cos(a), 0, Math.sin(a));
        Vec3 p = j.getPosition(pt).add(rayon.scale(vraie ? 1.7 : 0.3 + 1.4 * e)).add(0, 1.15 + 0.08 * Mth.sin(t * 0.15f + i * 1.4f), 0);
        Place ronde = new Place(p, orienter(rayon.scale(0.45).add(0, 1, 0), rayon));
        if (!vraie || e >= 1) return ronde;
        Place dos = repos(j, l, i, pt);
        return new Place(dos.pos.lerp(ronde.pos, e), new Quaternionf(dos.sens).slerp(ronde.sens, e));
    }

    private static boolean vraie(Client.Lame l, int i) { return i == 0 && !l.enMain || i == 1 && l.seconde; }

    /** Place au repos dans le repere du joueur : x a droite, y en haut, z derriere lui. Le reglage est borne pour rester entre sol et tete. */
    private static Place local(java.util.List<Integer> r, int i, boolean seconde, double hauteur, double cote2) {
        int k = i * 6;
        double cote = seconde ? (i == 0 ? 0.3 : -0.3) : 0, penche = i == 0 ? -0.45 : 0.45;
        Vec3 p = new Vec3(cote + r.get(k) / 100.0, Mth.clamp(hauteur + r.get(k + 1) / 100.0, 0.72, 1.8) + cote2, 0.55 + 0.06 * i + r.get(k + 2) / 100.0);
        Quaternionf q = new Quaternionf().rotateZ(r.get(k + 5) * Mth.DEG_TO_RAD).rotateY(r.get(k + 4) * Mth.DEG_TO_RAD).rotateX(r.get(k + 3) * Mth.DEG_TO_RAD);
        return new Place(p, q.mul(orienter(new Vec3(penche, -1, 0), new Vec3(0, 0, 1))));
    }

    /** Passe du repere du joueur, tourne de lacet radians, a celui du monde (sans sa position). */
    private static Place tourner(Place l, float lacet) {
        Vec3 avant = new Vec3(-Mth.sin(lacet), 0, Mth.cos(lacet)), droite = new Vec3(-avant.z, 0, avant.x);
        Quaternionf q = new Quaternionf().setFromNormalized(new Matrix3f(droite.toVector3f(), HAUT.toVector3f(), avant.scale(-1).toVector3f()));
        return new Place(droite.scale(l.pos.x).add(0, l.pos.y, 0).add(avant.scale(-l.pos.z)), q.mul(l.sens));
    }

    private static Place repos(AbstractClientPlayer j, Client.Lame l, int i, float pt) {
        if (i >= 2) return couronne(j, l, i - 2, pt);
        float lacet = Mth.rotLerp(pt, j.yBodyRotO, j.yBodyRot) * Mth.DEG_TO_RAD, t = Client.ticks + pt;
        // A plat (nage, elytres) : la lame plane au-dessus du joueur
        if (j.isFallFlying() || j.isVisuallySwimming()) {
            Vec3 avant = new Vec3(-Mth.sin(lacet), 0, Mth.cos(lacet)), droite = new Vec3(-avant.z, 0, avant.x);
            Vec3 p = j.getPosition(pt).add(0, 0.9 + 0.05 * Mth.sin(t * 0.1f + i * 2), 0).add(droite.scale(l.seconde ? (i == 0 ? 0.3 : -0.3) : 0));
            return new Place(p, orienter(avant, HAUT));
        }
        double hauteur = (j.isCrouching() ? 0.95 : 1.15) * j.getBbHeight() / (j.isCrouching() ? 1.5 : 1.8);
        Place p = tourner(local(l.poses, i, l.seconde, hauteur, 0.05 * Mth.sin(t * 0.1f + i * 2)), lacet);
        return new Place(j.getPosition(pt).add(p.pos), p.sens);
    }

    /** Lames au repos pour l'apercu du menu ; la pile est deja placee aux pieds du joueur. */
    static void apercu(PoseStack pile, MultiBufferSource tampon, Donnees d, float lacet) {
        boolean deux = d.a(Competence.SECONDE);
        ItemStack skin = Client.apparence(d.skin);
        for (int i = 0; i < (deux ? 2 : 1); i++)
            dessiner(Minecraft.getInstance(), pile, tampon, Vec3.ZERO, tourner(local(d.poses(), i, deux, 1.15, 0), lacet * Mth.DEG_TO_RAD), skin, 0.95f, LightTexture.FULL_BRIGHT);
    }

    static Vol vol(Entity joueur, Client.Lame l, int i, Entity cible, byte type, int duree) {
        Place depart = type == Reseau.RICOCHET && joueur instanceof AbstractClientPlayer j ? placer(j, l, i, 0) : null;
        return new Vol(cible, depart == null && type == Reseau.RICOCHET ? 0 : type, Client.ticks, duree, depart);
    }

    /** Fonce sur la cible en arc, la traverse, puis tourne autour en attendant le bond suivant. */
    private static Place ricochet(Place repos, Vol v, int i, float u, Vec3 but) {
        Vec3 d = but.subtract(v.depart.pos), plat = d.multiply(1, 0, 1);
        d = d.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : d.normalize();
        plat = plat.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : plat.normalize();
        double cote = ((v.debut + i) % 2 == 0 ? 1 : -1) * Math.min(1.2, but.distanceTo(v.depart.pos) * 0.2);
        if (u < ALLER) {
            float s = u / ALLER;
            Vec3 p = v.depart.pos.lerp(but, s).add(new Vec3(-plat.z, 0, plat.x).scale(cote * Mth.sin(s * Mth.PI)));
            return new Place(p, new Quaternionf(v.depart.sens).slerp(orienter(d, d.cross(HAUT)), doux(u / 2)));
        }
        float w = Math.min(u, v.duree + 3);
        double angle = Math.atan2(plat.z, plat.x) + Math.max(0, w - 9) * 0.45 * Math.signum(cote == 0 ? 1 : cote);
        Vec3 rayon = new Vec3(Math.cos(angle), 0, Math.sin(angle));
        Place loin = new Place(but.add(rayon.scale(1.3 * Math.min(1, (w - ALLER) / 3))), orienter(rayon, HAUT));
        if (u <= v.duree + 3) return u < 8 ? new Place(loin.pos, orienter(d, d.cross(HAUT)).slerp(loin.sens, (u - ALLER) / 2)) : loin;
        float s = doux((u - v.duree - 3) / 5);
        return new Place(loin.pos.lerp(repos.pos, s), new Quaternionf(loin.sens).slerp(repos.sens, s));
    }

    private static float doux(float x) { x = Mth.clamp(x, 0, 1); return x * x * (3 - 2 * x); }

    private static Place placer(AbstractClientPlayer j, Client.Lame l, int i, float pt) {
        Place r = repos(j, l, i, pt);
        Vol v = l.vols[i];
        if (v == null) return r;
        float u = Client.ticks + pt - v.debut;
        if (u >= v.fin() || u < 0) return r;
        if (v.type == Reseau.PARADE) {
            // La lame se dresse en travers, entre le joueur et l'agresseur
            Vec3 d = v.centre(pt).subtract(j.getPosition(pt)).multiply(1, 0, 1);
            d = d.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : d.normalize();
            float s = u < 2 ? doux(u / 2) : doux((10 - u) / 4);
            Place garde = new Place(j.getPosition(pt).add(d.scale(0.85)).add(0, 1.15, 0), orienter(d.cross(HAUT).scale(0.7).add(HAUT), d));
            return new Place(r.pos.lerp(garde.pos, s), new Quaternionf(r.sens).slerp(garde.sens, s));
        }
        if (v.type == Reseau.RICOCHET) return ricochet(r, v, i, u, v.centre(pt));
        Vec3 but = v.centre(pt), depart = v.type == 1 ? r.pos.add(0, 0.9, 0) : r.pos;
        Vec3 d = but.subtract(depart);
        d = d.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : d.normalize();
        Quaternionf vise = orienter(d, d.cross(HAUT));
        if (v.type == 1) {
            float s = u < 3 ? doux(u / 3) : u > 11 ? doux((FIN - u) / 4) : 1;
            return new Place(r.pos.lerp(depart, s), new Quaternionf(r.sens).slerp(vise, s));
        }
        Vec3 loin;
        Quaternionf sensLoin;
        if (v.type == 2) {
            float a = Math.max(0, Math.min(u, FRAPPE) - ALLER) / (FRAPPE - ALLER) * Mth.TWO_PI * 1.5f + (float) Math.atan2(-d.z, -d.x);
            Vec3 rayon = new Vec3(Mth.cos(a), 0, Mth.sin(a));
            loin = but.add(rayon.scale(1.3));
            sensLoin = orienter(rayon, HAUT);
            if (u < ALLER) sensLoin = vise;
        } else {
            loin = but.add(d.scale(-0.5 + 1.2 * Mth.clamp((u - ALLER) / 3, 0, 1)));
            sensLoin = vise;
        }
        if (u < ALLER) return new Place(r.pos.lerp(loin, doux(u / ALLER)), new Quaternionf(r.sens).slerp(sensLoin, doux(u / 2.5f)));
        if (u < FRAPPE) return new Place(loin, sensLoin);
        float s = doux((u - FRAPPE) / (FIN - FRAPPE));
        return new Place(loin.lerp(r.pos, s), new Quaternionf(sensLoin).slerp(r.sens, s));
    }

    /** La copie de la lame lancee par l'attaque a distance, null hors du tir. */
    private static Place projectile(Place lame, Vol v, float pt) {
        float u = Client.ticks + pt - v.debut;
        if (v.type != 1 || u < 1.5f || u > ALLER) return null;
        Vec3 but = v.centre(pt), d = but.subtract(lame.pos);
        return new Place(lame.pos.lerp(but, (u - 1.5f) / (ALLER - 1.5f)), orienter(d, d.cross(HAUT)));
    }

    private static boolean visible(AbstractClientPlayer j, Client.Lame l) {
        return l != null && l.equipe && j.isAlive() && !j.isSpectator() && !j.isInvisible();
    }

    static void tick(Minecraft mc) {
        FOUDRES.removeIf(f -> Client.ticks - f.debut > 8);
        ARCS.removeIf(f -> Client.ticks - f.debut > 8);
        for (AbstractClientPlayer j : mc.level.players()) {
            Client.Lame l = Client.LAMES.get(j.getUUID());
            if (!visible(j, l)) continue;
            for (int i = l.premiere(); i < l.derniere(); i++) {
                Vol v = l.vols[i];
                if (v == null) continue;
                if (Client.ticks - v.debut >= v.fin()) {
                    l.vols[i] = null;
                    continue;
                }
                Place p = placer(j, l, i, 0), tir = projectile(p, v, 0);
                Vec3 ou = tir == null ? p.pos : tir.pos;
                if (v.type == 1 && tir == null) continue;
                var grain = particule(l.effet, teinte(l.couleur, l.element, Client.ticks));
                // Une note ou un petale se voit bien plus qu'une etincelle
                int combien = grain == null || (l.effet == 4 || l.effet == 5) && Client.ticks % 2 != 0 ? 0 : l.effet == 0 ? 2 : 1;
                for (int k = 0; k < combien; k++)
                    mc.level.addParticle(grain, ou.x + mc.level.random.nextGaussian() * 0.12,
                            ou.y + mc.level.random.nextGaussian() * 0.12, ou.z + mc.level.random.nextGaussian() * 0.12, l.effet == 5 ? mc.level.random.nextDouble() : 0, 0, 0);
            }
        }
    }

    @SubscribeEvent
    public static void monde(RenderLevelStageEvent ev) {
        if (ev.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 camera = ev.getCamera().getPosition();
        PoseStack pile = ev.getPoseStack();
        MultiBufferSource.BufferSource tampon = mc.renderBuffers().bufferSource();
        boolean dessine = false;
        for (AbstractClientPlayer j : mc.level.players()) {
            Client.Lame l = Client.LAMES.get(j.getUUID());
            if (!visible(j, l) || j.distanceToSqr(camera) > 96 * 96) continue;
            float pt = ev.getPartialTick();
            // En vue a la premiere personne, la lame au repos serait dans la camera quand on nage
            boolean moi = j == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
            for (int i = l.premiere(); i < l.derniere(); i++) {
                if (moi && l.vols[i] == null && i < 2) continue;
                Place p = placer(j, l, i, pt);
                dessiner(mc, pile, tampon, camera, p, l.skin, i < 2 || vraie(l, i - 2) ? 0.95f : 0.95f * Math.max(0.01f, eclosion(l, pt)));
                Place tir = l.vols[i] == null ? null : projectile(p, l.vols[i], pt);
                if (tir != null) dessiner(mc, pile, tampon, camera, tir, l.skin, 0.65f);
                if (l.vols[i] != null) trainee(pile, tampon.getBuffer(RenderType.lightning()), camera, j, l, i, l.vols[i], pt, moi);
                dessine = true;
            }
        }
        for (Arc f : ARCS) {
            dessinerArc(pile, tampon.getBuffer(RenderType.lightning()), camera, f, ev.getPartialTick());
            dessine = true;
        }
        for (Foudre f : FOUDRES) {
            eclair(pile, tampon.getBuffer(RenderType.lightning()), camera, f, ev.getPartialTick());
            dessine = true;
        }
        if (dessine) tampon.endBatch();
    }

    private static void dessiner(Minecraft mc, PoseStack pile, MultiBufferSource tampon, Vec3 camera, Place p, ItemStack skin, float taille) {
        dessiner(mc, pile, tampon, camera, p, skin, taille,
                skin.is(EpeeFlottante.EPEE.get()) ? LightTexture.FULL_BRIGHT : LevelRenderer.getLightColor(mc.level, BlockPos.containing(p.pos)));
    }

    private static void dessiner(Minecraft mc, PoseStack pile, MultiBufferSource tampon, Vec3 camera, Place p, ItemStack skin, float taille, int lumiere) {
        pile.pushPose();
        pile.translate(p.pos.x - camera.x, p.pos.y - camera.y, p.pos.z - camera.z);
        pile.mulPose(p.sens);
        // Une epee est dessinee en diagonale : on la redresse
        pile.mulPose(Axis.ZP.rotationDegrees(-45));
        pile.scale(taille, taille, taille);
        mc.getItemRenderer().renderStatic(skin, ItemDisplayContext.FIXED, lumiere, OverlayTexture.NO_OVERLAY, pile, tampon, mc.level, 0);
        pile.popPose();
    }

    private static void eclair(PoseStack pile, VertexConsumer c, Vec3 camera, Foudre f, float pt) {
        float vie = (Client.ticks + pt - f.debut) / 8;
        if (vie >= 1) return;
        Random h = new Random(f.graine + (Client.ticks - f.debut) / 3);
        pile.pushPose();
        pile.translate(f.pos.x - camera.x, f.pos.y - camera.y, f.pos.z - camera.z);
        Matrix4f m = pile.last().pose();
        float x = 0, z = 0;
        for (int k = 0; k < 10; k++) {
            float nx = x + (h.nextFloat() - 0.5f) * 1.6f, nz = z + (h.nextFloat() - 0.5f) * 1.6f, y = k * 1.6f, ny = y + 1.6f;
            for (float l : new float[]{0.05f, 0.14f}) {
                float a = (1 - vie) * (l < 0.1f ? 0.9f : 0.35f);
                ruban(m, c, x, y, z, nx, ny, nz, l, 0, a);
                ruban(m, c, x, y, z, nx, ny, nz, 0, l, a);
            }
            x = nx;
            z = nz;
        }
        pile.popPose();
    }

    /** Bande visible des deux cotes. */
    private static void ruban(Matrix4f m, VertexConsumer c, float x, float y, float z, float nx, float ny, float nz, float lx, float lz, float a) {
        float[][] p = {{x - lx, y, z - lz}, {x + lx, y, z + lz}, {nx + lx, ny, nz + lz}, {nx - lx, ny, nz - lz}};
        for (int i = 0; i < 4; i++) c.vertex(m, p[i][0], p[i][1], p[i][2]).color(0.65f, 0.75f, 1, a).endVertex();
        for (int i = 3; i >= 0; i--) c.vertex(m, p[i][0], p[i][1], p[i][2]).color(0.65f, 0.75f, 1, a).endVertex();
    }

    private Rendu() {}
}
