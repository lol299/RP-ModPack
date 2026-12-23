import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, readFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { once } from 'node:events';
import WebSocket from 'ws';
import { WebhookClient } from 'discord.js';
import { chargerConfig, verifierConfig } from '../src/config.js';
import { Liens } from '../src/liens.js';
import { Pont } from '../src/pont.js';
import { COMMANDES, Relais, nomWebhook, sansMention, textePourMinecraft } from '../src/relais.js';
import { autorise, enPng, extension, gifsDepuis, imagesDuMessage, trouverImage } from '../src/images.js';

const UUID = '11111111-2222-3333-4444-555555555555';
const PNG = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==', 'base64');
const dossier = () => mkdtempSync(join(tmpdir(), 'pont-'));
const serveur = { id: 'rp', nom: 'RP', salon: '123456789012345678', cle: 'cle-de-test-0123456789' };

test('config : creee avec une cle au premier lancement, puis verifiee', () => {
  const f = join(dossier(), 'config.json');
  assert.throws(() => chargerConfig(f), /vient d'etre cree/);
  assert.equal(JSON.parse(readFileSync(f)).serveurs[0].cle.length, 48);
  assert.throws(() => chargerConfig(f), /token/);
  assert.throws(() => verifierConfig({ token: 'x', serveurs: [serveur, { ...serveur, id: 'b' }] }), /deja utilise/);
});

test('liens : code a usage unique, expiration, essais limites, sauvegarde', () => {
  let t = 1e12;
  const f = join(dossier(), 'd', 'liens.json'), l = new Liens(f, () => t);
  const c = l.creerCode(UUID, 'Bob', 'rp');
  assert.equal(l.utiliserCode(c.toLowerCase(), '42').ok, true);
  assert.equal(l.utiliserCode(c, '43').ok, false);
  assert.equal(new Liens(f).discordDe(UUID), '42');
  const c2 = l.creerCode(UUID, 'Bob', 'rp');
  t += 6 * 60_000;
  assert.equal(l.utiliserCode(c2, '44').raison, 'code');
  for (let i = 0; i < 5; i++) l.utiliserCode('ZZZZZZ', '45');
  assert.equal(l.utiliserCode(l.creerCode(UUID, 'Bob', 'rp'), '45').raison, 'essais');
  assert.deepEqual(l.delierDiscord('42'), ['Bob']);
  assert.equal(new Liens(f).discordDe(UUID), null);
});

test('pont : cle verifiee, messages dans les deux sens', async () => {
  const p = new Pont([serveur], { port: 0, ecoute: '127.0.0.1' });
  await p.pret;
  const url = `ws://127.0.0.1:${p.wss.address().port}`;
  const mauvais = new WebSocket(url, { headers: { Authorization: 'Bearer non' } });
  assert.match((await once(mauvais, 'error'))[0].message, /401/);
  const ws = new WebSocket(url, { headers: { Authorization: `Bearer ${serveur.cle}` } });
  assert.equal(JSON.parse((await once(ws, 'message'))[0]).type, 'bienvenue');
  ws.send('pas du json');
  ws.send(JSON.stringify({ type: 'chat', uuid: UUID, nom: 'Bob', texte: 'salut' }));
  const [s, d] = await once(p, 'message');
  assert.equal(s.id, 'rp');
  assert.deepEqual(d.images, []);
  await p.fermer();
});

function faux(options) {
  const envoyes = [], recus = [];
  let crees = 0;
  const membre = { displayName: 'Zoé du salon', displayAvatarURL: () => 'https://cdn.discordapp.com/a.png' };
  const hook = { applicationId: 'app', token: 't', send: async (m) => { envoyes.push(m); } };
  const salon = {
    guild: { members: { fetch: async (id) => { if (id !== '42') throw new Error('absent'); return membre; } } },
    fetchWebhooks: async () => [], createWebhook: async () => { crees++; return hook; },
  };
  const pont = { on() {}, envoyer: (id, d) => { recus.push(d); return true; } };
  const client = { application: { id: 'app' }, channels: { fetch: async () => salon } };
  const liens = new Liens(join(dossier(), 'liens.json'));
  const relais = new Relais({ client, pont, liens, serveurs: [serveur], attenteApercu: 1, trouver: async (i) => i.sources[0], telecharger: async (u) => (/panne/.test(u) ? null : `photo:${u}`), ...options });
  return { relais, liens, envoyes, recus, hook, crees: () => crees };
}

test('photos : skin sur Discord (ou pp au choix), pp Discord en jeu, skin en secours', async () => {
  const dire = (f, skin) => f.relais.depuisMinecraft(serveur, { type: 'chat', uuid: UUID, nom: 'Bob', skin, texte: 'x', images: [] });
  const f = faux();
  f.liens.utiliserCode(f.liens.creerCode(UUID, 'Bob', 'rp'), '42');
  await dire(f);
  assert.match(f.envoyes[0].avatarURL, /MHF_Steve/);
  await dire(f, 'b'.repeat(64));
  assert.match(f.envoyes[1].avatarURL, /avatar\/b{64}\/128/);
  assert.equal(f.envoyes[1].username, 'Zoé du salon');
  const m = (pp) => message({ cleanContent: 'yo', author: { id: '42', bot: false, displayName: 'Zoé' }, member: { displayName: 'Zoé', displayAvatarURL: () => pp } });
  await f.relais.depuisDiscord(m('https://cdn.discordapp.com/a.png'));
  assert.equal(f.recus[0].photo, 'photo:https://cdn.discordapp.com/a.png');
  await f.relais.depuisDiscord(m('https://cdn.discordapp.com/panne.png'));
  assert.match(f.recus[1].photo, /avatar\/b{64}\/32/);
});

test('Minecraft -> Discord : pp du compte lie, tete du skin sinon, aucune mention', async () => {
  const f = faux({ photo: 'discord' });
  await f.relais.depuisMinecraft(serveur, { type: 'chat', uuid: UUID, nom: 'Bob', skin: 'a'.repeat(64), texte: '@everyone', images: [] });
  assert.equal(f.envoyes[0].username, 'Bob');
  assert.match(f.envoyes[0].avatarURL, /mc-heads\.net\/avatar\/a{64}/);
  assert.deepEqual(f.envoyes[0].allowedMentions, { parse: [] });
  assert.equal(f.envoyes[0].content, '@\u200beveryone');
  f.liens.utiliserCode(f.liens.creerCode(UUID, 'Bob', 'rp'), '42');
  await f.relais.depuisMinecraft(serveur, { type: 'chat', uuid: UUID, nom: 'Bob', texte: 'x', images: [{ donnees: PNG.toString('base64'), spoiler: true }, {}] });
  assert.equal(f.envoyes[1].username, 'Zoé du salon');
  assert.equal(f.envoyes[1].files[0].name, 'SPOILER_image1.png');
  assert.match(f.envoyes[1].content, /indisponible/);
  assert.equal(f.crees(), 1);
});

test('webhook supprime : recree une fois', async () => {
  const f = faux(), vrai = f.hook.send;
  let n = 0;
  f.hook.send = async (m) => { if (!n++) throw Object.assign(new Error('Unknown Webhook'), { code: 10015 }); return vrai(m); };
  await f.relais.depuisMinecraft(serveur, { type: 'chat', uuid: UUID, nom: 'Bob', texte: 'x', images: [] });
  assert.equal(f.envoyes.length, 1);
  assert.equal(f.crees(), 2);
});

const message = (x) => ({
  author: { bot: false, displayName: 'Zoé' }, member: { displayName: 'Zoé' }, webhookId: null, system: false, channelId: serveur.salon,
  content: '', cleanContent: '', attachments: new Map(), embeds: [], stickers: new Map(), ...x,
});

test('Discord -> Minecraft : images, fichiers, et ni bots ni webhooks (pas de boucle)', async () => {
  const f = faux();
  assert.equal(f.relais.depuisDiscord(message({ webhookId: '1' })), undefined);
  assert.equal(f.relais.depuisDiscord(message({ channelId: '9' })), undefined);
  const u = 'https://cdn.discordapp.com/a.jpg';
  await f.relais.depuisDiscord(message({
    content: 'a', cleanContent: 'coucou <:lol:123>\n§4rouge',
    attachments: new Map([['1', { name: 'SPOILER_a.jpg', url: u, proxyURL: 'https://media.discordapp.net/a.jpg?ex=1', contentType: 'image/jpeg', width: 4000, height: 2000 }],
      ['2', { name: 'b.pdf', url: 'https://cdn.discordapp.com/b.pdf', contentType: 'application/pdf' }]]),
  }));
  assert.equal(f.recus[0].texte, 'coucou :lol: 4rouge');
  assert.equal(f.recus[0].images[0].spoiler, true);
  assert.match(f.recus[0].images[0].url, /^https:\/\/media\.discordapp\.net\/a\.jpg\?ex=1&format=png/);
  assert.equal(f.recus[0].fichiers[0].nom, 'b.pdf');
});

test('un lien Tenor recharge le message pour avoir son apercu', async () => {
  const f = faux(), page = 'https://tenor.com/view/coding-gif-123';
  const m = message({ content: page, cleanContent: page });
  m.fetch = async () => message({ cleanContent: page, embeds: [{ data: { type: 'gifv' }, url: page, video: { url: 'https://media.tenor.com/GfSX-u7VGM4AAAPo/coding.mp4' } }] });
  await f.relais.depuisDiscord(m);
  assert.equal(f.recus[0].texte, '');
  assert.equal(f.recus[0].images.length, 1);
});

test('images : adresses et sites autorises', async () => {
  assert.equal(gifsDepuis('https://media.tenor.com/GfSX-u7VGM4AAAPo/coding.mp4')[0], 'https://media.tenor.com/GfSX-u7VGM4AAAAC/coding.gif');
  assert.equal(gifsDepuis('https://media1.giphy.com/media/v1.Y2lk/JIX9t2j0ZTN9S/giphy.mp4')[0], 'https://i.giphy.com/media/JIX9t2j0ZTN9S/giphy.gif');
  assert.match(enPng('https://media.discordapp.net/a.jpg?ex=1', 4000, 2000), /ex=1&format=png&width=1024&height=512/);
  for (const u of ['http://127.0.0.1/a.gif', 'https://192.168.1.1/', 'https://eviltenor.com/', 'https://tenor.com.evil.fr/', 'file:///etc/passwd']) assert.equal(autorise(u), false, u);
  let appels = 0;
  assert.equal(await trouverImage({ sources: ['https://192.168.1.1/a.png'] }, 1e6, () => { appels++; }), null);
  assert.equal(appels, 0);
  assert.equal(await trouverImage({ sources: ['https://tenor.com/a.gif'] }, 10, async () => new Response(PNG)), null);
  const g = { sources: ['https://tenor.com/a.gif', 'https://tenor.com/b.png'] };
  assert.equal(await trouverImage(g, 1e6, async (u) => new Response(u.endsWith('b.png') ? PNG : 'page html')), 'https://tenor.com/b.png');
  assert.equal(extension(Buffer.from([0xff, 0xd8, 0xff, 0xe0])), 'jpg');
  assert.equal(extension(Buffer.from('MZ executable')), null);
  assert.equal(imagesDuMessage(message({ embeds: [{ data: { type: 'article' } }] })).images.length, 0);
});

test('mentions : rien ne notifie, meme dans ce qui part vraiment vers Discord', async () => {
  assert.doesNotMatch(sansMention('@here @EVERYONE <@123> <@!123> <@&123>'), /@(here|everyone)|<@/i);
  assert.equal(sansMention('moi@exemple.fr @Bob'), 'moi@exemple.fr @Bob');
  const corps = [];
  const w = new WebhookClient({ id: '123456789012345678', token: 'faux' }, { rest: { makeRequest: async (u, o) => {
    corps.push(typeof o.body === 'string' ? o.body : o.body.get('payload_json'));
    return new Response('{"id":"1","channel_id":"2"}', { headers: { 'content-type': 'application/json' } });
  } } });
  const f = faux();
  f.hook.send = (m) => w.send(m);
  for (const images of [[], [{ donnees: PNG.toString('base64') }]]) await f.relais.depuisMinecraft(serveur, { type: 'chat', uuid: UUID, nom: 'Bob', texte: 'yo @here', images });
  assert.equal(corps.length, 2);
  for (const c of corps) {
    assert.deepEqual(JSON.parse(c).allowed_mentions.parse, []);
    assert.equal(JSON.parse(c).content, 'yo @\u200bhere');
  }
});

test('commandes et textes', async () => {
  assert.deepEqual(COMMANDES.map((c) => c.name), ['link', 'unlink']);
  assert.doesNotMatch(nomWebhook('xDiscordx'), /discord/i);
  assert.equal(textePourMinecraft('a'.repeat(900)).length, 500);
  const f = faux();
  let rep;
  const i = (n, code) => ({ isChatInputCommand: () => true, commandName: n, user: { id: '42', displayName: 'Zoé' }, options: { getString: () => code }, reply: async (r) => { rep = r; } });
  await f.relais.commande(i('link', f.liens.creerCode(UUID, 'Bob', 'rp')));
  assert.match(rep.content, /Bob.*est lié/);
  assert.equal(f.recus.at(-1).type, 'info');
  await f.relais.commande(i('unlink'));
  assert.match(rep.content, /Délié/);
});
