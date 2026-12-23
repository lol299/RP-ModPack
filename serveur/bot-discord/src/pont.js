import { WebSocketServer } from 'ws';
import { createHash, timingSafeEqual } from 'node:crypto';
import { EventEmitter } from 'node:events';

const empreinte = (s) => createHash('sha256').update(s).digest();
const UUID = /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/;

/** Serveur WebSocket auquel se connectent les serveurs Minecraft (un par cle). Emet "message"(serveur, donnees). */
export class Pont extends EventEmitter {
  constructor(serveurs, { port, ecoute, battement = 30_000 }) {
    super();
    this.cles = serveurs.map((s) => ({ s, h: empreinte(s.cle) }));
    this.connexions = new Map();
    this.wss = new WebSocketServer({
      port, host: ecoute, maxPayload: 48 * 1024 * 1024,
      verifyClient: ({ req }, suite) => {
        req.serveur = this.#serveurDe(req.headers.authorization);
        if (!req.serveur) console.warn('Connexion refusee : cle inconnue');
        suite(!!req.serveur, 401, 'Cle inconnue');
      },
    });
    this.wss.on('connection', (ws, req) => this.#accueillir(ws, req.serveur));
    this.pret = new Promise((ok, ko) => { this.wss.once('listening', ok); this.wss.once('error', ko); });
    this.pret.catch(() => {});
    this.wss.on('error', (e) => console.error('Pont :', e.message));
    this.minuterie = setInterval(() => {
      for (const ws of this.wss.clients) {
        if (!ws.vivant) { ws.terminate(); continue; }
        ws.vivant = false;
        ws.ping();
      }
    }, battement);
  }

  #serveurDe(entete) {
    const m = /^Bearer (.+)$/.exec(entete ?? '');
    if (!m) return null;
    const h = empreinte(m[1]);
    return this.cles.find((c) => timingSafeEqual(c.h, h))?.s ?? null;
  }

  #accueillir(ws, serveur) {
    this.connexions.get(serveur.id)?.close(4000, 'Remplace par une nouvelle connexion');
    this.connexions.set(serveur.id, ws);
    ws.vivant = true;
    ws.on('pong', () => { ws.vivant = true; });
    ws.on('error', (e) => console.error(`[${serveur.nom}]`, e.message));
    ws.on('close', () => {
      if (this.connexions.get(serveur.id) !== ws) return;
      this.connexions.delete(serveur.id);
      console.log(`[${serveur.nom}] serveur Minecraft deconnecte`);
    });
    ws.on('message', (brut) => {
      const d = lire(brut);
      if (d) this.emit('message', serveur, d);
      else console.warn(`[${serveur.nom}] message ignore (format inconnu)`);
    });
    console.log(`[${serveur.nom}] serveur Minecraft connecte`);
    this.envoyer(serveur.id, { type: 'bienvenue', serveur: serveur.nom });
  }

  envoyer(id, donnees) {
    const ws = this.connexions.get(id);
    if (ws?.readyState !== 1) return false;
    ws.send(JSON.stringify(donnees));
    return true;
  }

  async fermer() {
    clearInterval(this.minuterie);
    for (const ws of this.wss.clients) ws.close(1001);
    setTimeout(() => { for (const ws of this.wss.clients) ws.terminate(); }, 1000).unref();
    await new Promise((ok) => this.wss.close(ok));
  }
}

function lire(brut) {
  try {
    const d = JSON.parse(brut.toString());
    if (!['chat', 'lier', 'delier'].includes(d.type) || !UUID.test(d.uuid)) return null;
    if (d.type !== 'delier' && (typeof d.nom !== 'string' || !d.nom)) return null;
    if (d.type === 'chat') {
      d.texte = typeof d.texte === 'string' ? d.texte : '';
      d.images = Array.isArray(d.images) ? d.images.slice(0, 10) : [];
    }
    return d;
  } catch { return null; }
}
