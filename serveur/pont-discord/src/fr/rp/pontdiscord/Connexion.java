package fr.rp.pontdiscord;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.concurrent.*;
import java.util.function.Consumer;
import org.slf4j.Logger;

/** Connexion WebSocket au bot, qui se retablit toute seule. Rien ici ne tourne sur le thread du jeu. */
class Connexion implements WebSocket.Listener {
    private static final long SILENCE_MAX = TimeUnit.SECONDS.toNanos(90); // le bot envoie un ping toutes les 30 s

    private final Config config;
    private final Consumer<JsonObject> reception;
    private final Logger log;
    private final ScheduledExecutorService fil;
    private final HttpClient http;
    private final StringBuilder recu = new StringBuilder();
    private CompletableFuture<?> envois = CompletableFuture.completedFuture(null); // un seul envoi a la fois
    private volatile WebSocket ws;
    private volatile boolean ferme;
    private volatile long dernierSigne;
    private int echecs;

    Connexion(Config config, ScheduledExecutorService fil, Consumer<JsonObject> reception, Logger log) {
        this.config = config;
        this.fil = fil;
        this.reception = reception;
        this.log = log;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).executor(fil).build();
        fil.execute(this::ouvrir);
        fil.scheduleWithFixedDelay(this::surveiller, 30, 30, TimeUnit.SECONDS);
    }

    boolean connecte() {
        return ws != null;
    }

    private void ouvrir() {
        if (ferme) return;
        try {
            http.newWebSocketBuilder().header("Authorization", "Bearer " + config.cle).connectTimeout(Duration.ofSeconds(10))
                .buildAsync(URI.create(config.adresse), this)
                .whenComplete((w, erreur) -> { if (erreur != null) echec(erreur); });
        } catch (RuntimeException e) {
            log.error("Pont Discord : adresse ou cle invalide dans pontdiscord.json ({})", e.getMessage());
        }
    }

    private void echec(Throwable e) {
        Throwable c = e instanceof CompletionException && e.getCause() != null ? e.getCause() : e;
        if (echecs == 0) {
            if (c instanceof WebSocketHandshakeException h && h.getResponse().statusCode() == 401) {
                log.error("Pont Discord : cle refusee par le bot, verifie \"cle\" dans config/pontdiscord.json");
            } else {
                log.warn("Pont Discord : bot injoignable sur {} ({}), nouvelles tentatives en silence", config.adresse, c.toString());
            }
        }
        echecs++;
        reessayer();
    }

    private void reessayer() {
        if (!ferme) fil.schedule(this::ouvrir, Math.min(30, 5L * Math.max(1, echecs)), TimeUnit.SECONDS);
    }

    private void surveiller() {
        WebSocket w = ws;
        if (w != null && System.nanoTime() - dernierSigne > SILENCE_MAX) {
            w.abort();
            perdue(w, "plus de reponse du bot");
        }
    }

    private synchronized void perdue(WebSocket w, String raison) {
        if (ws != w) return;
        ws = null;
        if (ferme) return;
        log.warn("Pont Discord : connexion au bot perdue ({})", raison);
        reessayer();
    }

    synchronized void envoyer(JsonObject o) {
        WebSocket w = ws;
        if (w == null) return;
        String texte = o.toString();
        envois = envois.handle((x, e) -> null).thenCompose(x -> w.sendText(texte, true)).whenComplete((x, e) -> {
            if (e != null) perdue(w, String.valueOf(e.getMessage()));
        });
    }

    void fermer() {
        ferme = true;
        WebSocket w = ws;
        ws = null;
        if (w != null) w.sendClose(WebSocket.NORMAL_CLOSURE, "").orTimeout(2, TimeUnit.SECONDS).whenComplete((x, e) -> w.abort());
    }

    @Override
    public void onOpen(WebSocket w) {
        if (ferme) {
            w.abort();
            return;
        }
        recu.setLength(0);
        dernierSigne = System.nanoTime();
        echecs = 0;
        ws = w;
        log.info("Pont Discord : connecte au bot");
        w.request(1);
    }

    @Override
    public CompletionStage<?> onText(WebSocket w, CharSequence morceau, boolean fin) {
        dernierSigne = System.nanoTime();
        recu.append(morceau);
        if (fin) {
            String texte = recu.toString();
            recu.setLength(0);
            recu.trimToSize();
            try {
                reception.accept(JsonParser.parseString(texte).getAsJsonObject());
            } catch (RuntimeException e) {
                log.warn("Pont Discord : message du bot ignore", e);
            }
        }
        w.request(1);
        return null;
    }

    @Override
    public CompletionStage<?> onPing(WebSocket w, ByteBuffer m) {
        dernierSigne = System.nanoTime();
        w.request(1);
        return null; // la reponse (pong) est automatique
    }

    @Override
    public CompletionStage<?> onClose(WebSocket w, int code, String raison) {
        perdue(w, "code " + code + (raison.isEmpty() ? "" : ", " + raison));
        return null;
    }

    @Override
    public void onError(WebSocket w, Throwable e) {
        perdue(w, String.valueOf(e.getMessage()));
    }
}
