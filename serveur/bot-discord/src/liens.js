import { existsSync, mkdirSync, readFileSync, renameSync, writeFileSync } from 'node:fs';
import { dirname } from 'node:path';
import { randomInt } from 'node:crypto';

const ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789'; // sans I, O, 0, 1
export const DUREE_CODE_MIN = 5;
const ESSAIS_MAX = 5, FENETRE_ESSAIS = 10 * 60_000;

/** Comptes lies (uuid Minecraft -> compte Discord) et codes temporaires. */
export class Liens {
  constructor(fichier, maintenant = Date.now) {
    this.fichier = fichier;
    this.maintenant = maintenant;
    this.liens = new Map(existsSync(fichier) ? Object.entries(JSON.parse(readFileSync(fichier, 'utf8'))) : []);
    this.codes = new Map();
    this.essais = new Map();
  }

  creerCode(uuid, nom, serveur) {
    const t = this.maintenant();
    for (const [c, d] of this.codes) if (d.uuid === uuid || d.expire <= t) this.codes.delete(c);
    let code;
    do code = Array.from({ length: 6 }, () => ALPHABET[randomInt(ALPHABET.length)]).join('');
    while (this.codes.has(code));
    this.codes.set(code, { uuid, nom, serveur, expire: t + DUREE_CODE_MIN * 60_000 });
    return code;
  }

  /** @returns {{ok:true,uuid:string,nom:string,serveur:string}|{ok:false,raison:'essais'|'code'}} */
  utiliserCode(saisie, discordId) {
    const t = this.maintenant();
    const recents = (this.essais.get(discordId) ?? []).filter((x) => x > t - FENETRE_ESSAIS);
    if (recents.length >= ESSAIS_MAX) return { ok: false, raison: 'essais' };
    const code = saisie.trim().toUpperCase();
    const d = this.codes.get(code);
    if (!d || d.expire <= t) {
      this.essais.set(discordId, [...recents, t]);
      return { ok: false, raison: 'code' };
    }
    this.codes.delete(code);
    this.essais.delete(discordId);
    this.liens.set(d.uuid, { discord: discordId, nom: d.nom });
    this.#enregistrer();
    return { ok: true, uuid: d.uuid, nom: d.nom, serveur: d.serveur };
  }

  discordDe(uuid) { return this.liens.get(uuid)?.discord ?? null; }

  uuidDe(discordId) {
    for (const [uuid, l] of this.liens) if (l.discord === discordId) return uuid;
    return null;
  }

  delierUuid(uuid) {
    const ok = this.liens.delete(uuid);
    if (ok) this.#enregistrer();
    return ok;
  }

  /** Delie tous les comptes Minecraft d'un compte Discord et rend leurs pseudos. */
  delierDiscord(id) {
    const noms = [];
    for (const [uuid, l] of this.liens) if (l.discord === id) { this.liens.delete(uuid); noms.push(l.nom); }
    if (noms.length) this.#enregistrer();
    return noms;
  }

  #enregistrer() {
    mkdirSync(dirname(this.fichier), { recursive: true });
    writeFileSync(this.fichier + '.tmp', JSON.stringify(Object.fromEntries(this.liens), null, 2));
    renameSync(this.fichier + '.tmp', this.fichier); // jamais de fichier a moitie ecrit
  }
}
