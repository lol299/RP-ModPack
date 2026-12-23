const MO = 1024 * 1024;
export const TAILLE_MAX = 8 * MO;
const COTE_MAX = 1024;

// Seuls ces sites sont contactes : un lien poste sur Discord ne peut pas faire visiter ton reseau local au bot.
const AUTORISES = ['discordapp.com', 'discordapp.net', 'tenor.com', 'giphy.com', 'klipy.com', 'mc-heads.net'];
export const autorise = (url) => {
  try {
    const u = new URL(url);
    return u.protocol === 'https:' && AUTORISES.some((h) => u.hostname === h || u.hostname.endsWith('.' + h));
  } catch { return false; }
};

/** Demande a Discord la version PNG reduite (Minecraft ne lit ni JPEG ni WebP de facon fiable). */
export function enPng(proxy, l, h) {
  const u = new URL(proxy);
  u.searchParams.set('format', 'png');
  if (l && h) {
    const r = Math.min(1, COTE_MAX / Math.max(l, h));
    u.searchParams.set('width', Math.max(1, Math.round(l * r)));
    u.searchParams.set('height', Math.max(1, Math.round(h * r)));
  }
  return u.href;
}

/** Adresses .gif possibles pour un apercu Tenor / Giphy, de la meilleure a la plus legere. */
export function gifsDepuis(url) {
  let m = /^https:\/\/(?:media\d*|c)\.tenor\.com\/(?:m\/)?([\w-]{11})[\w-]{5}\/([^/?]+)\.\w+/.exec(url ?? '');
  if (m) return ['AAAAC', 'AAAAM'].map((s) => `https://media.tenor.com/${m[1]}${s}/${m[2]}.gif`);
  m = /^https:\/\/(?:media\d*|i)\.giphy\.com\/(?:media\/)?(?:v1\.[^/]+\/)?([A-Za-z0-9]{6,})(?:\/|\.)/.exec(url ?? '');
  if (m) return ['giphy.gif', '200.gif'].map((f) => `https://i.giphy.com/media/${m[1]}/${f}`);
  return [];
}

/** Liste les images d'un message Discord : { nom, lien, spoiler, sources: [adresses a essayer dans l'ordre] }. */
export function imagesDuMessage(message) {
  const liste = [], fichiers = [];
  for (const a of message.attachments.values()) {
    if (!a.contentType?.startsWith('image/') || !a.width) { fichiers.push({ nom: a.name, lien: a.url }); continue; }
    const png = enPng(a.proxyURL, a.width, a.height);
    liste.push({
      nom: a.name, lien: a.url, spoiler: a.name.startsWith('SPOILER_'),
      sources: a.contentType.startsWith('image/gif') ? [a.url, png] : [png],
    });
  }
  for (const e of message.embeds) {
    const type = e.data?.type;
    if (type !== 'gifv' && type !== 'image') continue;
    const vignette = e.thumbnail ?? e.image;
    const png = vignette?.proxyURL ? [enPng(vignette.proxyURL, vignette.width, vignette.height)] : [];
    const page = e.url ?? vignette?.url;
    if (type === 'image') {
      const gif = /\.gif(\?|$)/i.test(vignette?.url ?? '') && vignette.proxyURL ? [vignette.proxyURL] : [];
      liste.push({ nom: 'image', lien: page, page, spoiler: false, sources: [...gif, ...png] });
    } else {
      const gifs = [...gifsDepuis(e.video?.url), ...gifsDepuis(vignette?.url)];
      liste.push({ nom: 'gif', lien: page, page, spoiler: false, sources: [...new Set(gifs), ...(gifs.length ? [] : [`page:${page}`]), ...png] });
    }
  }
  return { images: liste.slice(0, 4), fichiers };
}

async function telecharger(url, max, fetcher) {
  if (!autorise(url)) return null;
  const r = await fetcher(url, { redirect: 'error', signal: AbortSignal.timeout(15_000), headers: { 'User-Agent': 'Mozilla/5.0 (compatible; Discordbot/2.0)' } });
  if (!r.ok || Number(r.headers.get('content-length')) > max) { await r.body?.cancel(); return null; }
  const morceaux = [];
  let total = 0;
  for await (const m of r.body) {
    total += m.length;
    if (total > max) return null;
    morceaux.push(m);
  }
  return Buffer.concat(morceaux);
}

/** Petite photo de profil en base64, null si elle n'est pas disponible. */
export async function telechargerPhoto(url, fetcher = fetch) {
  const b = await telecharger(url, 200 * 1024, fetcher).catch(() => null);
  return b && estPng(b) ? b.toString('base64') : null;
}

export const estPng = (b) => b.length > 8 && b.readUInt32BE(0) === 0x89504e47;
export const estGif = (b) => /^GIF8[79]a/.test(b.subarray(0, 6).toString('latin1'));

/** Extension d'apres le contenu, null si ce n'est pas une image connue. */
export function extension(b) {
  if (estGif(b)) return 'gif';
  if (estPng(b)) return 'png';
  if (b.length > 3 && b[0] === 0xff && b[1] === 0xd8 && b[2] === 0xff) return 'jpg';
  if (b.subarray(0, 4).toString('latin1') === 'RIFF' && b.subarray(8, 12).toString('latin1') === 'WEBP') return 'webp';
  if (b.subarray(0, 2).toString('latin1') === 'BM') return 'bmp';
  return null;
}

/** Adresse de la premiere source qui rend vraiment un PNG ou un GIF (les joueurs la telechargent). null sinon. */
export async function trouverImage(image, max = TAILLE_MAX, fetcher = fetch) {
  const sources = [...image.sources];
  while (sources.length) {
    const s = sources.shift();
    try {
      if (s.startsWith('page:')) { // apercu inconnu (Klipy...) : cherche le .gif dans la page
        const html = (await telecharger(s.slice(5), 3 * MO, fetcher))?.toString('utf8') ?? '';
        const trouve = html.match(/https:\/\/[\w./%~-]+?\.gif/g)?.find(autorise);
        if (trouve) sources.unshift(trouve);
        continue;
      }
      const b = await telecharger(s, max, fetcher);
      if (b && (estPng(b) || estGif(b))) return s;
    } catch (e) {
      console.warn('Image non recuperee :', e.message);
    }
  }
  return null;
}
