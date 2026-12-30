package de.baumann.browser;

import android.app.Application;
import android.content.Context;
import android.os.Build;
import android.util.Log;
import android.webkit.WebView;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.baumann.browser.session.PrivacySettings;
import de.baumann.browser.session.ProxyRouter;
import de.baumann.browser.session.ProxySettings;
import de.baumann.browser.session.SessionDownloads;
import de.baumann.browser.session.SessionManager;
import de.baumann.browser.session.SessionManager.State;
import de.baumann.browser.session.SessionProfile;
import de.baumann.browser.session.SessionLock;
import de.baumann.browser.session.TorMode;
import de.baumann.browser.session.TrackerBlocker;

/** One immutable WebView directory for the lifetime of this process, including popups. */
public final class BrowserApplication extends Application {
    private SessionManager sessions;
    private SessionProfile boundProfile;
    private boolean startupFailed;
    private final SessionLock lock = new SessionLock();
    private final TrackerBlocker trackerBlocker = new TrackerBlocker();
    private final MutableLiveData<ProxyRouter.Decision> sessionRoute = new MutableLiveData<>();
    private volatile boolean restartRequired;
    private final ExecutorService tabWrites = Executors.newSingleThreadExecutor();
    private State tabs;
    private boolean preserveTabSnapshot;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        // Application.onCreate is too late: a content provider could initialize WebView first.
        try {
            sessions = new SessionManager(base);
            SessionProfile selected = sessions.profileForStartup(lock).orElse(null);
            if (selected != null) WebView.setDataDirectorySuffix(selected.getDataDirName());
            boundProfile = selected;
        } catch (IOException | RuntimeException | LinkageError failure) {
            // Unknown identity is not an empty registry. Never open the unsuffixed store here.
            startupFailed = true;
            Log.e("BrowserApplication", "Session startup failed", failure);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        // A switch takes effect here, never in the outgoing WebView process.
        if (boundProfile != null) {
            var requested = boundProfile.getProxySettings();
            ProxyRouter.apply(requested, getMainExecutor())
                    .thenApplyAsync(decision -> TorMode.checkStartup(requested, decision), tabWrites)
                    .exceptionally(error -> ProxyRouter.Decision.BLOCK)
                    .thenAcceptAsync(decision -> {
                        if (!restartRequired) sessionRoute.setValue(decision);
                    }, getMainExecutor());
        }
    }

    public String recordDatabase() {
        if (isSessionLocked()) throw new IllegalStateException("Session locked");
        return usesLegacyDirectory() ? "Ninja4.db"
                : boundProfile.bookmarkDatabase(getNoBackupFilesDir().toPath()).toString();
    }

    public String faviconDatabase() {
        if (isSessionLocked()) throw new IllegalStateException("Session locked");
        return usesLegacyDirectory() ? "favicon.db"
                : boundProfile.faviconDatabase(getNoBackupFilesDir().toPath()).toString();
    }

    public boolean isCurrentSession(String id) {
        return boundProfile != null && boundProfile.getId().equals(id);
    }

    public boolean sessionStartupFailed() {
        return startupFailed;
    }

    public boolean isSessionLocked() {
        return startupFailed || (boundProfile != null && lock.isLocked(boundProfile.getId()));
    }

    public boolean hasSessionPin() {
        return boundProfile != null && lock.hasPin(boundProfile.getId());
    }

    public boolean unlockSession(char[] pin) {
        return !restartRequired && boundProfile != null && lock.unlock(boundProfile.getId(), pin);
    }

    public synchronized void enrollPin(char[] pin) throws IOException {
        if (restartRequired || boundProfile == null) throw new IllegalStateException("No bound session");
        sessions.enrollPin(boundProfile.getId(), pin);
        restartRequired = true;
    }

    public LiveData<ProxyRouter.Decision> sessionRoute() {
        return sessionRoute;
    }

    public Optional<ProxySettings> boundProxySettings() {
        return boundProfile == null ? Optional.empty() : boundProfile.getProxySettings();
    }

    public boolean allowsLegacyServices() {
        return usesLegacyDirectory() && !restartRequired;
    }

    public boolean usesLegacyDirectory() {
        return !startupFailed && boundProfile == null;
    }

    /** Use the same startup snapshot as the WebView directory, even while a switch is pending. */
    public PrivacySettings boundPrivacySettings() {
        return boundProfile == null ? PrivacySettings.INHERIT : boundProfile.getPrivacySettings();
    }

    /** Tabs share counts for this process only, never with the next selected session. */
    public TrackerBlocker.Tab newTrackerTab() {
        return trackerBlocker.newTab(boundPrivacySettings());
    }

    public TrackerBlocker.Stats trackerStats() {
        return trackerBlocker.stats();
    }

    public boolean isRestartRequired() {
        return restartRequired;
    }

    /** The first named session also requires leaving the unsuffixed WebView process. */
    public synchronized void createFirstSession(String name) throws IOException {
        if (!usesLegacyDirectory() || restartRequired) throw new IllegalStateException("Already enrolled");
        sessions.createFirstSession(name);
        restartRequired = true;
    }

    private String downloadSession() throws IOException {
        if (restartRequired || isSessionLocked() || usesLegacyDirectory()) throw new IOException("No bound session");
        return boundProfile.getId();
    }

    public void saveDownload(String name, byte[] data) throws IOException {
        sessions.saveDownload(downloadSession(), name, data);
    }

    public List<SessionDownloads.Entry> listDownloads() throws IOException {
        return sessions.listDownloads(downloadSession());
    }

    public byte[] readDownload(SessionDownloads.Entry entry) throws IOException {
        return sessions.readDownload(downloadSession(), entry);
    }

    public synchronized void deleteInactiveSession(String id, char[] pin) throws IOException {
        if (restartRequired || isSessionLocked() || usesLegacyDirectory() || isCurrentSession(id)) {
            throw new IllegalStateException("Cannot delete this session");
        }
        sessions.deleteInactive(id, pin);
    }

    public enum SwitchResult { ALREADY_ACTIVE, RESTART_REQUIRED }

    /**
     * Call off the UI thread after quiescing the browser. A new selection takes effect
     * only on cold start. Never return the target URLs to the outgoing browser.
     */
    public synchronized SwitchResult switchSession(String id) throws IOException {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            throw new IllegalStateException("Isolated sessions require Android 9 or newer");
        }
        if (restartRequired || isSessionLocked()) throw new IllegalStateException("Session unavailable");
        State target = sessions.switchTo(id, preserveTabSnapshot ? null : tabs);
        if (isBound(target.profile())) return SwitchResult.ALREADY_ACTIVE;
        restartRequired = true;
        return SwitchResult.RESTART_REQUIRED;
    }

    private boolean isBound(SessionProfile profile) {
        return boundProfile != null && boundProfile.getId().equals(profile.getId())
                && boundProfile.getDataDirName().equals(profile.getDataDirName());
    }

    /** Keep activity recreation independent of pending disk writes and later selections. */
    public synchronized State sessionTabs() throws IOException {
        if (restartRequired || isSessionLocked() || usesLegacyDirectory()) throw new IOException("No bound session");
        if (tabs == null) {
            Optional<State> restored = sessions.restoreBoundTabs(boundProfile);
            preserveTabSnapshot = restored.isEmpty();
            tabs = restored.orElseGet(() -> new State(boundProfile, List.of(), 0));
        }
        return tabs;
    }

    public synchronized boolean preservingTabSnapshot() {
        return preserveTabSnapshot;
    }

    public synchronized void saveSessionTabs(List<String> urls, int activeIndex) {
        if (preserveTabSnapshot || restartRequired || isSessionLocked() || usesLegacyDirectory()) return;
        State snapshot = new State(boundProfile, urls, activeIndex);
        tabs = snapshot;
        tabWrites.execute(() -> {
            // switchSession also commits the latest snapshot before changing the active ID.
            if (restartRequired) return;
            try {
                sessions.saveTabs(snapshot);
            } catch (IOException | RuntimeException e) {
                Log.w("BrowserApplication", "Could not save session tabs");
            }
        });
    }
}
