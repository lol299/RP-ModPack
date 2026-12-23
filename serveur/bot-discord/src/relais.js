import { AttachmentBuilder, MessageFlags, PermissionFlagsBits, SlashCommandBuilder } from 'discord.js';
import { DUREE_CODE_MIN } from './liens.js';
import { extension, imagesDuMessage, telechargerPhoto, trouverImage } from './images.js';

export const COMMANDES = [
  new SlashCommandBuilder().setName('link').setDescription('Lie ton compte Minecraft à ton compte Discord')
    .addStringOption((o) => o.setName('code').setDescription('Le code donné par /link en jeu').setRequired(true).setMinLength(6).setMaxLength(6)),
  new SlashCommandBuilder().setName('unlink').setDescription('Délie ton ou tes comptes Minecraft'),
].map((c) => c.toJSON());

const TAILLE_MAX_DISCORD = 10 * 1024 * 1024;

/** Pseudo accepte par les webhooks (Discord interdit "discord" et "clyde"). */
export const nomWebhook = (n) => (n.replace(/discord/gi, (x) => x[0] + '\u200b' + x.slice(1)).replace(/clyde/gi, (x) => x[0] + '\u200b' + x.slice(1)).trim() || 'Joueur').slice(0, 80);

/** Coupe @everyone, @here et les mentions <@123> par un caractere invisible : elles restent du simple texte. */
export const sansMention = (t) => t.replace(/@(?=everyone|here)/gi, '@\u200b').replace(/<(?=@[!&]?\d+>)/g, '<\u200b');

/** Texte Discord -> texte simple pour Minecraft. */
export const textePourMinecraft = (t) => t.replace(/<a?:(\w+):\d+>/g, ':$1:').replace(/<\/([^:>]+):\d+>/g, '/$1')
  .replace(/§/g, '').replace(/\s*\n\s*/g, ' ').trim().slice(0, 500);

export class Relais {
  constructor({ client, pont, liens, serveurs, attenteApercu = 1500, trouver = trouverImage, telecharger = telechargerPhoto, photo = 'skin' }) {
    Object.assign(this, { client, pont, liens, serveurs, attenteApercu, trouver, telecharger, photo });
    this.skins = new Map(); // uuid -> dernier skin vu
    this.photos = new Map(); // adresse -> photo deja telechargee
    this.webhooks = new Map();
    this.files = new Map(); // une file par salon et par sens : l'ordre des messages est garde
    pont.on('message', (s, d) => this.depuisMinecraft(s, d));
  }

  enFile(cle, tache) {
    const suite = (this.files.get(cle) ?? Promise.resolve()).then(tache).catch((e) => console.error(`[${cle}]`, e.message));
    this.files.set(cle, suite);
    return suite;
  }

  // --- Minecraft -> Discord ---------------------------------------------------

  depuisMinecraft(serveur, d) {
    if (d.type === 'lier') {
      const code = this.liens.creerCode(d.uuid, d.nom, serveur.id);
      this.pont.envoyer(serveur.id, { type: 'code', uuid: d.uuid, code, minutes: DUREE_CODE_MIN });
    } else if (d.type === 'delier') {
      const ok = this.liens.delierUuid(d.uuid);
      this.info(serveur.id, d.uuid, ok ? 'Ton compte Discord est délié.' : "Ton compte n'est lié à aucun compte Discord.");
    } else {
      return this.enFile(`${serveur.id} > Discord`, () => this.poster(serveur, d));
    }
  }

  info(serveur, uuid, texte) { this.pont.envoyer(serveur, { type: 'info', uuid, texte }); }

  /** Tete du skin ; celle de Steve pour un joueur sans skin. */
  static tete(skin, taille) {
    return `https://mc-heads.net/avatar/${/^[0-9a-f]{32,64}$/.test(skin ?? '') ? skin : 'MHF_Steve'}/${taille}`;
  }

  async identite(serveur, d) {
    const skin = Relais.tete(d.skin, 128);
    const id = this.liens.discordDe(d.uuid);
    if (id) {
      try {
        const salon = await this.client.channels.fetch(serveur.salon);
        const membre = await salon.guild.members.fetch(id);
        return { username: nomWebhook(membre.displayName), avatarURL: this.photo === 'discord' ? membre.displayAvatarURL({ extension: 'png', size: 256 }) : skin };
      } catch { /* a quitte le serveur Discord : on retombe sur le pseudo Minecraft */ }
    }
    return { username: nomWebhook(d.nom), avatarURL: skin };
  }

  /** Photo montree en jeu : celle de Discord, sinon la tete du skin du compte lie. */
  async photoEnJeu(message) {
    const pp = (message.member ?? message.author).displayAvatarURL?.({ extension: 'png', forceStatic: true, size: 64 });
    const uuid = this.liens.uuidDe(message.author.id);
    for (const url of [pp, uuid && Relais.tete(this.skins.get(uuid), 32)]) {
      if (!url) continue;
      const photo = this.photos.get(url) ?? await this.telecharger(url);
      if (!photo) continue;
      if (this.photos.size >= 500) this.photos.clear();
      this.photos.set(url, photo);
      return photo;
    }
    return null;
  }

  async poster(serveur, d) {
    if (d.skin) this.skins.set(d.uuid, d.skin);
    let texte = sansMention(d.texte);
    const files = [];
    let place = TAILLE_MAX_DISCORD;
    for (const i of d.images) {
      const b = typeof i.donnees === 'string' ? Buffer.from(i.donnees, 'base64') : Buffer.alloc(0);
      const ext = extension(b);
      if (!ext || b.length > place) { texte += ext ? '\n*(image trop lourde pour Discord)*' : '\n*(image indisponible)*'; continue; }
      place -= b.length;
      const nom = `image${files.length + 1}.${ext}`;
      files.push(new AttachmentBuilder(b, { name: i.spoiler ? `SPOILER_${nom}` : nom }));
    }
    texte = texte.trim().slice(0, 2000);
    if (!texte && !files.length) return;
    const envoi = { ...(await this.identite(serveur, d)), content: texte || undefined, files, allowedMentions: { parse: [] } };
    try {
      await (await this.webhook(serveur)).send(envoi);
    } catch (e) {
      if (e.code !== 10015) throw e; // webhook supprime a la main : on le recree une fois
      this.webhooks.delete(serveur.id);
      await (await this.webhook(serveur)).send(envoi);
    }
  }

  async webhook(serveur) {
    if (this.webhooks.has(serveur.id)) return this.webhooks.get(serveur.id);
    const salon = await this.client.channels.fetch(serveur.salon);
    const existants = await salon.fetchWebhooks();
    const w = existants.find((x) => x.applicationId === this.client.application.id && x.token)
      ?? await salon.createWebhook({ name: 'Minecraft', reason: 'Pont avec le chat Minecraft' });
    this.webhooks.set(serveur.id, w);
    return w;
  }

  // --- Discord -> Minecraft ---------------------------------------------------

  depuisDiscord(message) {
    if (message.author.bot || message.webhookId || message.system) return;
    const serveur = this.serveurs.find((s) => s.salon === message.channelId);
    if (!serveur) return;
    return this.enFile(`Discord > ${serveur.id}`, async () => {
      // L'apercu d'un lien (Tenor, Giphy...) arrive un peu apres le message.
      if (/https?:\/\//.test(message.content) && !message.embeds.length) {
        await new Promise((ok) => setTimeout(ok, this.attenteApercu));
        message = await message.fetch(true).catch(() => message);
      }
      const { images, fichiers } = imagesDuMessage(message);
      let texte = message.cleanContent;
      for (const i of images) if (i.page) texte = texte.replace(i.page, '');
      for (const s of message.stickers?.values() ?? []) texte += ` [autocollant ${s.name}]`;
      const liens = await Promise.all(images.map(async (i) => ({
        nom: i.nom, lien: i.lien, spoiler: i.spoiler, url: await this.trouver(i),
      })));
      texte = textePourMinecraft(texte);
      if (!texte && !liens.length && !fichiers.length) return;
      this.pont.envoyer(serveur.id, {
        type: 'chat', photo: await this.photoEnJeu(message), auteur: textePourMinecraft(message.member?.displayName ?? message.author.displayName), texte, images: liens, fichiers,
      });
    });
  }

  // --- Commandes --------------------------------------------------------------

  async commande(i) {
    if (!i.isChatInputCommand()) return;
    const repondre = (content) => i.reply({ content, flags: MessageFlags.Ephemeral });
    if (i.commandName === 'link') {
      const r = this.liens.utiliserCode(i.options.getString('code', true), i.user.id);
      if (!r.ok) {
        return repondre(r.raison === 'essais' ? '⏳ Trop d’essais, réessaie dans quelques minutes.'
          : '❌ Code inconnu ou expiré. Tape `/link` en jeu pour en avoir un nouveau.');
      }
      this.info(r.serveur, r.uuid, `Ton compte est lié à ${textePourMinecraft(i.user.displayName)} sur Discord.`);
      return repondre(`✅ Ton compte Minecraft **${r.nom}** est lié. Tes messages en jeu s’afficheront avec ta photo de profil.`);
    }
    if (i.commandName === 'unlink') {
      const noms = this.liens.delierDiscord(i.user.id);
      return repondre(noms.length ? `✅ Délié : **${noms.join(', ')}**` : 'Aucun compte Minecraft n’est lié au tien.');
    }
  }

  /** Verifie les salons au demarrage et installe les commandes sur chaque serveur Discord concerne. */
  async demarrer() {
    const guildes = new Map();
    for (const s of this.serveurs) {
      const salon = await this.client.channels.fetch(s.salon).catch(() => null);
      if (!salon?.guild || !salon.isTextBased() || !salon.fetchWebhooks) {
        console.error(`[${s.nom}] salon ${s.salon} introuvable : le bot est-il invite et voit-il ce salon ?`);
        continue;
      }
      guildes.set(salon.guild.id, salon.guild);
      if (!salon.permissionsFor(this.client.user)?.has([PermissionFlagsBits.ViewChannel, PermissionFlagsBits.ManageWebhooks])) {
        console.error(`[${s.nom}] il manque la permission "Gerer les webhooks" dans #${salon.name}`);
      } else console.log(`[${s.nom}] relie a #${salon.name}`);
    }
    for (const g of guildes.values()) await g.commands.set(COMMANDES).catch((e) => console.error(`Commandes non installees sur ${g.name} :`, e.message));
  }
}
