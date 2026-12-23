import { fileURLToPath } from 'node:url';
import { Client, Events, GatewayIntentBits } from 'discord.js';
import { chargerConfig } from './config.js';
import { Liens } from './liens.js';
import { Pont } from './pont.js';
import { Relais } from './relais.js';

const chemin = (f) => fileURLToPath(new URL(`../${f}`, import.meta.url));

try {
  const config = chargerConfig(chemin('config.json'));
  const client = new Client({
    intents: [GatewayIntentBits.Guilds, GatewayIntentBits.GuildMessages, GatewayIntentBits.MessageContent],
  });
  const pont = new Pont(config.serveurs, config);
  await pont.pret;
  const relais = new Relais({ client, pont, liens: new Liens(chemin('donnees/liens.json')), serveurs: config.serveurs, photo: config.photo });

  client.once(Events.ClientReady, () => {
    console.log(`Bot connecte : ${client.user.tag}, en attente des serveurs Minecraft sur le port ${config.port}`);
    relais.demarrer().catch((e) => console.error('Demarrage :', e.message));
  });
  client.on(Events.MessageCreate, (m) => relais.depuisDiscord(m));
  client.on(Events.InteractionCreate, (i) => relais.commande(i).catch((e) => console.error('Commande :', e.message)));
  client.on(Events.Error, (e) => console.error('Discord :', e.message));

  const arreter = async () => { await pont.fermer(); await client.destroy(); process.exit(0); };
  process.once('SIGINT', arreter);
  process.once('SIGTERM', arreter);
  await client.login(config.token);
} catch (e) {
  console.error(e.code === 'TokenInvalid' ? 'Le token Discord est refuse : verifie "token" dans config.json.'
    : /disallowed intents/i.test(e.message) ? 'Active "Message Content Intent" sur le portail Discord (page Bot).' : e.message);
  process.exit(1);
}
