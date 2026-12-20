package dev.realgore;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** Simple JSON config stored in .minecraft/config/realgore.json */
public final class GoreConfig {
    public static boolean enabled = true;
    /** Multiplier for the amount of blood particles (0.1 - 3.0). */
    public static float bloodAmount = 1.0f;
    public static boolean screenBlood = true;
    public static boolean bodyPanel = true;
    public static boolean ragdoll = true;
    public static boolean groundStains = true;
    public static boolean sounds = true;
    public static int corpseSeconds = 10;
    public static int maxParticlesPerTick = 160;

    private GoreConfig() {}

    public static void load() {
        Path p = FabricLoader.getInstance().getConfigDir().resolve("realgore.json");
        try {
            if (Files.exists(p)) {
                JsonObject o = JsonParser.parseString(Files.readString(p)).getAsJsonObject();
                enabled = bool(o, "enabled", enabled);
                bloodAmount = Math.max(0.1f, Math.min(3.0f, num(o, "bloodAmount", bloodAmount)));
                screenBlood = bool(o, "screenBlood", screenBlood);
                bodyPanel = bool(o, "bodyPanel", bodyPanel);
                ragdoll = bool(o, "ragdoll", ragdoll);
                groundStains = bool(o, "groundStains", groundStains);
                sounds = bool(o, "sounds", sounds);
                corpseSeconds = Math.max(1, Math.min(120, (int) num(o, "corpseSeconds", corpseSeconds)));
                maxParticlesPerTick = Math.max(20, Math.min(1000, (int) num(o, "maxParticlesPerTick", maxParticlesPerTick)));
            }
            JsonObject out = new JsonObject();
            out.addProperty("enabled", enabled);
            out.addProperty("bloodAmount", bloodAmount);
            out.addProperty("screenBlood", screenBlood);
            out.addProperty("bodyPanel", bodyPanel);
            out.addProperty("ragdoll", ragdoll);
            out.addProperty("groundStains", groundStains);
            out.addProperty("sounds", sounds);
            out.addProperty("corpseSeconds", corpseSeconds);
            out.addProperty("maxParticlesPerTick", maxParticlesPerTick);
            Gson gson = new GsonBuilder().setPrettyPrinting().create();
            Files.writeString(p, gson.toJson(out));
        } catch (Exception e) {
            System.err.println("[RealGore] config error: " + e);
        }
    }

    private static boolean bool(JsonObject o, String k, boolean d) {
        return o.has(k) ? o.get(k).getAsBoolean() : d;
    }

    private static float num(JsonObject o, String k, float d) {
        return o.has(k) ? o.get(k).getAsFloat() : d;
    }
}
