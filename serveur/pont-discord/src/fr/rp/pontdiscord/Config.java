package fr.rp.pontdiscord;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/pontdiscord.json */
class Config {
    String adresse = "ws://bot-discord:8765";
    String cle = "";

    static Config charger(Path fichier) throws IOException {
        Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        if (!Files.exists(fichier)) {
            Config c = new Config();
            Files.createDirectories(fichier.getParent());
            Files.writeString(fichier, gson.toJson(c));
            return c;
        }
        try {
            Config c = gson.fromJson(Files.readString(fichier), Config.class);
            if (c == null || c.adresse == null) throw new IOException("\"adresse\" manquante");
            if (c.cle == null) c.cle = "";
            c.adresse = c.adresse.trim();
            c.cle = c.cle.trim();
            return c;
        } catch (RuntimeException e) {
            throw new IOException("pontdiscord.json illisible : " + e.getMessage(), e);
        }
    }
}
