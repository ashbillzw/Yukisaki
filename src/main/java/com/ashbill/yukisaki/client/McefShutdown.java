package com.ashbill.yukisaki.client;

import java.nio.file.Path;

public final class McefShutdown {
    private McefShutdown() {}

    public static void stopOwnHelpers() {
        String runtime = System.getProperty("jcef.path");
        if (runtime == null || runtime.isBlank()) return;
        Path helper = Path.of(runtime, "jcef_helper.exe").toAbsolutePath().normalize();
        ProcessHandle game = ProcessHandle.current();
        try (var children = game.children()) {
            children.filter(child -> child.info().command().map(Path::of).filter(helper::equals).isPresent())
                    .filter(child -> child.parent().filter(game::equals).isPresent())
                    .forEach(ProcessHandle::destroyForcibly);
        }
    }
}
