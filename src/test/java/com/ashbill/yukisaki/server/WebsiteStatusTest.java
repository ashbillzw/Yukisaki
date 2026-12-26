package com.ashbill.yukisaki.server;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.Set;

public final class WebsiteStatusTest {
    private static final Gson GSON = new Gson();

    public static void main(String[] args) {
        String reason = "1.6服务端测试。";
        check(true, true, reason);
        check(true, true, "   ");
        check(true, true, "");
        check(true, false, reason);
        check(false, true, reason);
        check(false, false, "");
    }

    private static void check(boolean running, boolean enabled, String reason) {
        var snapshot = new WebsiteStatus.Snapshot(1800000000000L, running, running ? 2 : 0,
                running ? 10.5F : 0, 43, enabled, reason);
        JsonObject json = GSON.toJsonTree(snapshot).getAsJsonObject();
        boolean show = running && enabled;
        if (json.get("whitelistEnabled").getAsBoolean() != show) throw new AssertionError(json);
        if (show && !reason.isBlank()) {
            if (!reason.equals(json.remove("whitelistReason").getAsString())) throw new AssertionError(json);
        }
        if (!json.keySet().equals(Set.of("sampledAt", "running", "onlinePlayers", "mspt", "totalLogins", "whitelistEnabled"))
                || json.get("sampledAt").getAsLong() != 1800000000000L || json.get("totalLogins").getAsLong() != 43)
            throw new AssertionError(json);
    }
}
