package de.baumann.browser.session;

/**
 * Additional restrictions requested for a session, not evidence of protection. A false flag
 * leaves the site profile in control. WebRTC restriction targets page JavaScript only; it is
 * not a provider setting, an ICE policy or a guarantee against IP disclosure.
 */
public record PrivacySettings(boolean blockTrackers, boolean reduceFingerprinting, boolean restrictWebRtc) {
    public static final PrivacySettings INHERIT = new PrivacySettings(false, false, false);

    /** A site can add blocking, but cannot opt out of the session restriction. */
    public boolean shouldBlockTrackers(boolean siteAdBlock) {
        return blockTrackers || siteAdBlock;
    }

    /** Legacy fingerprint protection also wraps RTCPeerConnection. Keep that behavior for sites. */
    public PrivacySettings withSiteRules(boolean adBlock, boolean fingerprintProtection) {
        return new PrivacySettings(shouldBlockTrackers(adBlock),
                reduceFingerprinting || fingerprintProtection,
                restrictWebRtc || fingerprintProtection);
    }

    /** Only the session tracker restriction adds a cookie rule; legacy AdBlock is list-only. */
    public boolean allowThirdPartyCookies(boolean siteAllows) {
        return siteAllows && !blockTrackers;
    }
}
