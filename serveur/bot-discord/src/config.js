import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { randomBytes } from 'node:crypto';

const MODELE = () => ({
  token: '',
  port: 8765,
  ecoute: '0.0.0.0',
  photo: 'skin',
  serveurs: [{ id: 'rp', nom: 'RP', salon: '', cle: randomBytes(24).toString('hex') }],
});

/** Lit config.json ; le cree avec une cle aleatoire au premier lancement. */
export function chargerConfig(fichier) {
  if (!existsSync(fichier)) {
    writeFileSync(fichier, JSON.stringify(MODELE(), null, 2) + '\n', { mode: 0o600 });
    throw new Error(`${fichier} vient d'etre cree : remplis "token" et "salon", puis relance le bot.`);
  }
  let c;
  try {
    c = JSON.parse(readFileSync(fichier, 'utf8').replace(/^\uFEFF/, ''));
  } catch (e) {
    throw new Error(`config.json n'est pas un JSON valide : ${e.message}`);
  }
  return verifierConfig({ port: 8765, ecoute: '0.0.0.0', photo: 'skin', ...c, token: process.env.DISCORD_TOKEN || c.token });
}

export function verifierConfig(c) {
  const erreurs = [];
  if (!c.token) erreurs.push('"token" est vide');
  if (!['skin', 'discord', undefined].includes(c.photo)) erreurs.push('"photo" doit etre "skin" ou "discord"');
  if (!Array.isArray(c.serveurs) || !c.serveurs.length) erreurs.push('aucun serveur dans "serveurs"');
  const vus = { id: new Set(), cle: new Set(), salon: new Set() };
  for (const s of c.serveurs ?? []) {
    const qui = `serveur "${s.id ?? '?'}"`;
    if (!s.id) erreurs.push(`${qui} : "id" manquant`);
    if (typeof s.salon !== 'string' || !/^\d{15,22}$/.test(s.salon)) erreurs.push(`${qui} : "salon" doit etre l'identifiant du salon, entre guillemets`);
    if (typeof s.cle !== 'string' || s.cle.length < 16) erreurs.push(`${qui} : "cle" doit faire au moins 16 caracteres`);
    for (const k of Object.keys(vus)) {
      if (s[k] && vus[k].has(s[k])) erreurs.push(`${qui} : "${k}" deja utilise par un autre serveur`);
      vus[k].add(s[k]);
    }
  }
  if (erreurs.length) throw new Error('config.json a corriger :\n - ' + erreurs.join('\n - '));
  return c;
}
