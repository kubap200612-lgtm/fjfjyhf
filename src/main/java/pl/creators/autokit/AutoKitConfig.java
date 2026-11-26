package pl.creators.autokit;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public class AutoKitConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("autokit.json");

    /** Czy bot działa. */
    public boolean enabled = false;
    /** Co ile sekund odbierać kit (domyślnie półtorej minuty). */
    public int intervalSeconds = 90;
    /** Odstęp między kliknięciami w GUI (ticki, 20 = 1 s). */
    public int clickDelayTicks = 6;
    /** Ile ticków czekać na GUI zanim akcja zostanie przerwana. */
    public int timeoutTicks = 200;
    /** Pokazywać licznik na ekranie. */
    public boolean hud = true;

    public static final int MIN_INTERVAL = 5;
    public static final int MAX_INTERVAL = 3600;

    public static AutoKitConfig load() {
        try {
            if (Files.exists(PATH)) {
                try (Reader r = Files.newBufferedReader(PATH)) {
                    AutoKitConfig c = GSON.fromJson(r, AutoKitConfig.class);
                    if (c != null) {
                        c.clamp();
                        return c;
                    }
                }
            }
        } catch (Exception e) {
            AutoKitClient.LOGGER.warn("Nie udało się wczytać autokit.json", e);
        }
        AutoKitConfig c = new AutoKitConfig();
        c.save();
        return c;
    }

    public void save() {
        try {
            Files.createDirectories(PATH.getParent());
            try (Writer w = Files.newBufferedWriter(PATH)) {
                GSON.toJson(this, w);
            }
        } catch (Exception e) {
            AutoKitClient.LOGGER.warn("Nie udało się zapisać autokit.json", e);
        }
    }

    public void clamp() {
        intervalSeconds = Math.max(MIN_INTERVAL, Math.min(MAX_INTERVAL, intervalSeconds));
        clickDelayTicks = Math.max(1, Math.min(40, clickDelayTicks));
        timeoutTicks = Math.max(40, Math.min(1200, timeoutTicks));
    }
}
