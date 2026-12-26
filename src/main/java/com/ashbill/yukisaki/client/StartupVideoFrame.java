package com.ashbill.yukisaki.client;

import com.ashbill.yukisaki.config.Endpoints;
import com.cinemamod.mcef.MCEF;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.browser.CefMessageRouter;
import org.cef.callback.CefQueryCallback;
import org.cef.handler.CefLoadHandlerAdapter;
import org.cef.handler.CefMessageRouterHandlerAdapter;

/** Loaded only for the Windows FancyMenu/MCEF opening screen. */
final class StartupVideoFrame {
    private static final Endpoints ENDPOINTS = Endpoints.client();
    private static final String PAGE = "/assets/bg-video-loader.html";
    private static volatile boolean presented;

    static boolean presented() {
        return presented;
    }

    static void install() {
        if (MCEF.isInitialized()) register();
        else MCEF.scheduleForInit(ok -> { if (ok) register(); });
    }

    private static boolean isOpeningPage(CefFrame frame) {
        return ENDPOINTS.isPage(frame.getURL(), PAGE) || ENDPOINTS.isPage(frame.getURL(), "/v3/opening.html");
    }

    private static void register() {
        var client = MCEF.getClient();
        var config = new CefMessageRouter.CefMessageRouterConfig("niijimaOpeningFrame", "niijimaCancelOpeningFrame");
        client.getHandle().addMessageRouter(CefMessageRouter.create(config, new CefMessageRouterHandlerAdapter() {
            @Override
            public boolean onQuery(CefBrowser browser, CefFrame frame, long id, String request,
                                   boolean persistent, CefQueryCallback callback) {
                if (!isOpeningPage(frame) || !"presented".equals(request)) return false;
                presented = true;
                callback.success("");
                return true;
            }
        }));
        client.addLoadHandler(new CefLoadHandlerAdapter() {
            @Override
            public void onLoadEnd(CefBrowser browser, CefFrame frame, int status) {
                // Only the legacy player still relies on the injected listener.
                if (presented || !ENDPOINTS.isPage(frame.getURL(), PAGE) || status != 200) return;
                frame.executeJavaScript("""
                        document.querySelector('video')?.requestVideoFrameCallback(() => {
                            window.niijimaOpeningFrame({request: 'presented'});
                        });
                        """, frame.getURL(), 1);
            }
        });
    }
}
