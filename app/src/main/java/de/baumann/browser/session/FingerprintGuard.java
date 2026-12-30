package de.baumann.browser.session;

import java.util.Objects;

/** Requested page protections, not confirmation that a WebView applied them. */
public record FingerprintGuard(boolean canvasNoise, boolean webGlNoise, boolean audioNoise,
                               WebRtcPolicy webRtcPolicy) {
    public enum WebRtcPolicy {
        WEBVIEW_DEFAULT,
        /** Block page RTCPeerConnection creation before ICE gathering, not just media capture. */
        BLOCK_PEER_CONNECTIONS
    }

    public FingerprintGuard {
        Objects.requireNonNull(webRtcPolicy, "webRtcPolicy");
    }

    /** Map the effective rules from {@link PrivacySettings#withSiteRules(boolean, boolean)}. */
    public static FingerprintGuard from(PrivacySettings rules) {
        boolean noise = rules.reduceFingerprinting();
        return new FingerprintGuard(noise, noise, noise, rules.restrictWebRtc()
                ? WebRtcPolicy.BLOCK_PEER_CONNECTIONS : WebRtcPolicy.WEBVIEW_DEFAULT);
    }

    public boolean requiresDocumentStartScript() {
        return canvasNoise || webGlNoise || audioNoise || webRtcPolicy == WebRtcPolicy.BLOCK_PEER_CONNECTIONS;
    }

    /**
     * Fail closed when the requested peer connection block is unavailable. A late script or
     * a provider feature flag does not count as an installed block. This page-level policy
     * does not guarantee network-level protection against IP disclosure.
     */
    public boolean allowPageJavaScript(boolean siteAllows, boolean webRtcBlockInstalledAtDocumentStart) {
        return siteAllows && (webRtcPolicy == WebRtcPolicy.WEBVIEW_DEFAULT || webRtcBlockInstalledAtDocumentStart);
    }
}
