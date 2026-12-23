# Pont Minecraft <-> Discord

- `serveur/bot-discord/` : le bot. Il tourne seul et peut servir plusieurs serveurs Minecraft.
- `serveur/pont-discord/` : le mod Forge 1.20.1. Tout se passe sur le serveur ; chez les joueurs, il sert seulement à afficher les photos Discord dans le chat.

## 1. Créer le bot

1. Sur <https://discord.com/developers/applications> : **New Application**.
2. Page **Bot** : active **Message Content Intent**, puis **Reset Token** et garde le token pour l'étape 2.
3. Page **OAuth2 > URL Generator** : coche `bot` et `applications.commands`, puis les permissions
   **View Channels**, **Read Message History** et **Manage Webhooks**. Ouvre le lien obtenu pour inviter le bot.
4. Dans Discord : Paramètres > Avancés > **Mode développeur**, puis clic droit sur le salon > **Copier l'identifiant**.

## 2. Installer le bot (Portainer)

1. Copie ce dossier dans `/opt/bot-discord` sur la machine du serveur (sans `node_modules`).
2. Dans la stack du serveur Minecraft, ajoute ce service au même niveau que `minecraft-rp:` :

```yaml
  bot-discord:
    image: node:24-alpine
    container_name: bot-discord
    restart: unless-stopped
    working_dir: /app
    volumes:
      - /opt/bot-discord:/app
    command: sh -c "npm ci --omit=dev && exec node src/index.js"
```

Pas de `ports:` : le bot n'est joignable que par les conteneurs de la stack.

3. Au premier lancement, le bot crée `/opt/bot-discord/config.json` et s'arrête. Remplis `token` et `salon`
   (entre guillemets). La `cle` est déjà générée. Redémarre le conteneur.

**Ne publie jamais `config.json`** : il contient le token (il est déjà dans `.gitignore`).

## 3. Régler le mod

Après un premier démarrage avec le mod, ouvre `/opt/RP/config/pontdiscord.json` :

```json
{
  "adresse": "ws://bot-discord:8765",
  "cle": "la même clé que dans config.json"
}
```

Puis `/pontdiscord recharger` en jeu (OP). `/pontdiscord` indique si la connexion est établie.
Sans Docker, avec le bot sur la même machine : `ws://127.0.0.1:8765`, et `"ecoute": "127.0.0.1"` dans `config.json`.

## Utilisation

- En jeu, `/link` donne un code valable 5 minutes ; sur Discord, `/link CODE`. `/unlink` marche des deux côtés.
- Sur Discord : la tête du skin (image fournie par mc-heads.net), avec le pseudo Discord si le compte est lié. Pour la photo Discord des joueurs liés à la place : `"photo": "discord"` dans `config.json`.
- En jeu : la photo Discord de celui qui écrit.

## Autre serveur Minecraft

Ajoute un bloc dans `serveurs` avec un `id`, un `salon` et une `cle` différents, puis redémarre le bot.

## Développement

`npm install` puis `npm test`. Le mod se compile avec `pont-discord/compiler.sh`.
