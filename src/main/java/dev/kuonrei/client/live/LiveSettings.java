package dev.kuonrei.client.live;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.neoforged.fml.loading.FMLPaths;

/** Local preferences and notification IDs only; badge requests are connection state. */
final class LiveSettings {
    static final String WIKI = "https://wiki.9on0.moe/wiki/久远澪:直播周表/Data";
    static final long DEFAULT_ROOM = 1773209737L;
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("kuonreicraft-live.json");
    boolean enabled = true, introShown, checkRoom = true, joinNotice = true, playful = true;
    int leadMinutes = 10, volume = 70, pollMinutes = 3;
    int sound = 1; // off, greeting, chime
    int display = 0; // both, toast, chat
    String source = WIKI + "?action=raw";
    long room = DEFAULT_ROOM;
    String lastLive = "", lastSoon = "", lastDue = "";
    long mutedStart, mutedUntil;

    boolean recordLiveNotice(long begin, boolean continuing) {
        String key = room+":"+begin;
        boolean duplicate = key.equals(lastLive) || (continuing && (begin==0 || (room+":0").equals(lastLive)));
        if (duplicate) {
            if (begin>0 && !key.equals(lastLive)) { lastLive=key; save(); }
            return false;
        }
        lastLive=key;
        return true;
    }

    void clearUnknownLiveNotice() {
        if ((room+":0").equals(lastLive)) { lastLive=""; save(); }
    }

    static LiveSettings read() {
        if (Files.notExists(FILE)) return new LiveSettings();
        try {
            LiveSettings s = JSON.fromJson(Files.readString(FILE), LiveSettings.class);
            if (s != null && s.room > 0 && s.source != null && LiveFeed.validSource(s.source)) {
                s.volume = Math.clamp(s.volume, 0, 100);
                s.leadMinutes = Math.clamp(s.leadMinutes, 0, 60);
                s.pollMinutes = Math.clamp(s.pollMinutes, 1, 30);
                s.sound = Math.clamp(s.sound, 0, 2);
                s.display = Math.clamp(s.display, 0, 2);
                return s;
            }
        } catch (IOException | RuntimeException ignored) { }
        // A corrupt configuration must not silently turn networking back on.
        LiveSettings safe = new LiveSettings();
        safe.enabled = false;
        LogUtils.getLogger().warn("Live reminder configuration invalid; polling disabled");
        return safe;
    }

    boolean save() {
        Path tmp = FILE.resolveSibling(FILE.getFileName()+".tmp");
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(tmp, JSON.toJson(this));
            Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            LogUtils.getLogger().warn("Could not save KuonReiCraft live reminder settings");
            return false;
        }
    }
}
