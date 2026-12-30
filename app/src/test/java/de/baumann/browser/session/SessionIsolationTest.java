package de.baumann.browser.session;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import de.baumann.browser.session.SessionManager.State;

import static de.baumann.browser.session.PrivacySettings.INHERIT;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/** Coordinator storage invariants, not a sandbox for callers with access to SessionStore. */
public class SessionIsolationTest {
    private final TestKeys keys = new TestKeys();
    @Rule public final TemporaryFolder files = new TemporaryFolder();

    private static final ProxySettings PROXY_A = new ProxySettings(ProxySettings.Type.HTTP, "a.example", 8080);
    private static final ProxySettings PROXY_B = new ProxySettings(ProxySettings.Type.SOCKS5, "b.example", 1080);
    private static final PrivacySettings RULES_A = new PrivacySettings(true, false, true);
    private static final PrivacySettings RULES_B = new PrivacySettings(false, true, false);
    private static final List<String> TABS_A = List.of("https://site.example/a1", "https://site.example/a2");
    private static final List<String> TABS_B = List.of("https://site.example/b1", "https://site.example/b2");

    private Path filesDir;
    private Path noBackupDir;
    private SessionStore store;
    private SessionManager manager;
    private SessionProfile a;
    private SessionProfile b;

    @Before
    public void enrollTwoSessionsWithTheSameLabel() throws IOException {
        filesDir = files.newFolder("files").toPath();
        noBackupDir = files.newFolder("no-backup").toPath();
        store = new SessionStore(filesDir, noBackupDir, keys);
        manager = new SessionManager(store);
        manager.createFirstSession("Same");
        a = manager.profileForStartup().orElseThrow();
        b = store.create("Same");
        store.setProxySettings(a.getId(), PROXY_A);
        store.setPrivacySettings(a.getId(), RULES_A);
        store.setProxySettings(b.getId(), PROXY_B);
        store.setPrivacySettings(b.getId(), RULES_B);
    }

    private SessionManager reopen() {
        return new SessionManager(new SessionStore(filesDir, noBackupDir, keys));
    }

    @Test public void inactiveDeletionRequiresTheTargetPinAndPreservesOtherSecrets() throws IOException {
        var first = new ProxyCredentials("first", "private-one");
        var second = new ProxyCredentials("second", "private-two");
        store.setProxySettings(a.getId(), PROXY_A, first);
        store.setProxySettings(b.getId(), PROXY_A, second);
        manager.enrollPin(a.getId(), "7391".toCharArray());
        manager.switchTo(b.getId());
        manager.enrollPin(b.getId(), "1357".toCharArray());
        assertThrows(SecurityException.class, () -> reopen().deleteInactive(a.getId()));
        assertThrows(SecurityException.class, () -> store.delete(a.getId(), "1357".toCharArray()));
        assertThrows(IllegalStateException.class, () -> manager.deleteInactive(b.getId(), "1357".toCharArray()));
        assertEquals(Optional.of(first), store.getProxyCredentials(a.getId()));
        reopen().deleteInactive(a.getId(), "7391".toCharArray());
        assertThrows(IllegalArgumentException.class, () -> store.getProxyCredentials(a.getId()));
        assertEquals(Optional.of(second), store.getProxyCredentials(b.getId()));
        SessionLock lock = new SessionLock();
        assertEquals(b.getId(), reopen().profileForStartup(lock).orElseThrow().getId());
        assertTrue(lock.isLocked(b.getId()));
    }

    @Test public void privateDownloadsFollowActiveIdentityAndRetireWithoutTouchingSurvivors() throws IOException {
        String name = "private-invoice.txt";
        byte[] bytes = "first confidential document".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var first = manager.saveDownload(a.getId(), name, bytes);
        Path root = noBackupDir.resolve("downloads-" + a.getId());
        Path file = root.resolve(first.key() + ".enc");
        String disk = Files.readString(file, java.nio.charset.StandardCharsets.ISO_8859_1);
        assertFalse(disk.contains(name));
        assertFalse(disk.contains("first confidential document"));
        store.rename(a.getId(), "Renamed");
        assertEquals(List.of(first), reopen().listDownloads(a.getId()));
        assertArrayEquals(bytes, reopen().readDownload(a.getId(), first));
        manager.switchTo(b.getId());
        assertTrue(manager.listDownloads(b.getId()).isEmpty());
        assertThrows(IllegalStateException.class, () -> manager.listDownloads(a.getId()));
        assertThrows(IllegalStateException.class, () -> manager.saveDownload(a.getId(), name, bytes));
        assertThrows(IllegalStateException.class, () -> manager.readDownload(a.getId(), first));
        assertThrows(IOException.class, () -> manager.readDownload(b.getId(), first));
        var second = manager.saveDownload(b.getId(), name, new byte[]{9});
        Path survivor = noBackupDir.resolve("downloads-" + b.getId()).resolve(second.key() + ".enc");
        byte[] original = Files.readAllBytes(survivor);
        Files.write(root.resolve("interrupted.enc.tmp"), new byte[]{0});
        reopen().deleteInactive(a.getId());
        assertTrue(Files.notExists(root));
        assertArrayEquals(original, Files.readAllBytes(survivor));
        assertEquals(List.of(second), reopen().listDownloads(b.getId()));
        assertArrayEquals(new byte[]{9}, manager.readDownload(b.getId(), second));
    }

    @Test public void privateDownloadsRejectExternalTransfersUnsafeNamesAndOversizeData() throws IOException {
        assertTrue(SessionDownloads.accepts("data:text/plain,hello"));
        for (String url : List.of("https://site.example", "http://site.example", "blob:site", "file:///a", "data:bad")) {
            assertFalse(SessionDownloads.accepts(url));
        }
        for (String name : List.of("", ".", "..", "../escape", "sub/dir", "a\\b", "name\n.txt", "\u202Etxt")) {
            assertThrows(IOException.class, () -> manager.saveDownload(a.getId(), name, new byte[]{1}));
        }
        assertThrows(IOException.class, () -> manager.saveDownload(a.getId(), "empty", new byte[0]));
        assertThrows(IOException.class, () -> manager.saveDownload(a.getId(), "large", new byte[SessionDownloads.MAX_BYTES + 1]));
        assertTrue(manager.listDownloads(a.getId()).isEmpty());
    }

    @Test public void privateDownloadFilesCannotBeSubstitutedAcrossProfilesOrRecords() throws IOException {
        var one = manager.saveDownload(a.getId(), "one", new byte[]{1});
        var two = manager.saveDownload(a.getId(), "two", new byte[]{2});
        Path root = noBackupDir.resolve("downloads-" + a.getId());
        Path file = root.resolve(one.key() + ".enc");
        Files.write(root.resolve(two.key() + ".enc"), Files.readAllBytes(file));
        assertThrows(IOException.class, () -> manager.readDownload(a.getId(), two));
        manager.switchTo(b.getId());
        Path other = Files.createDirectory(noBackupDir.resolve("downloads-" + b.getId()));
        Files.copy(file, other.resolve(file.getFileName()));
        assertThrows(IOException.class, () -> manager.readDownload(b.getId(), one));
    }

    @Test public void startupPinRelocksOnReopenAndDoesNotFollowCopies() throws IOException {
        manager.enrollPin(a.getId(), "7391".toCharArray());
        store.rename(a.getId(), "Private");
        SessionProfile copy = store.duplicateConfiguration(a.getId(), "Copy");
        SessionLock lock = new SessionLock();
        reopen().profileForStartup(lock);
        assertTrue(lock.isLocked(a.getId()));
        assertFalse(lock.unlock(a.getId(), "9999".toCharArray()));
        assertTrue(lock.isLocked(a.getId()));
        assertTrue(lock.unlock(a.getId(), "7391".toCharArray()));
        assertFalse(lock.isLocked(a.getId()));
        assertThrows(IllegalStateException.class, () -> manager.enrollPin(a.getId(), "1111".toCharArray()));
        reopen().profileForStartup(lock);
        assertTrue(lock.isLocked(a.getId()));
        manager.switchTo(copy.getId());
        SessionLock other = new SessionLock();
        reopen().profileForStartup(other);
        assertFalse(other.hasPin(copy.getId()));
    }

    @Test public void proxyEditorRejectsStaleChangesAndDropsReplacedCredentials() throws IOException {
        var secret = new ProxyCredentials("first", "private-one");
        store.setProxySettings(a.getId(), PROXY_A, secret);
        manager.switchTo(b.getId());
        assertThrows(IllegalStateException.class, () -> store.editActiveProxy(a.getId(), Optional.empty()));
        assertThrows(IllegalStateException.class, () -> store.editActiveProxy(a.getId(), Optional.of(PROXY_B)));
        assertEquals(Optional.of(secret), store.getProxyCredentials(a.getId()));
        assertEquals(Optional.of(PROXY_B), reopen().profileForStartup().orElseThrow().getProxySettings());
        manager.switchTo(a.getId());
        store.editActiveProxy(a.getId(), Optional.of(PROXY_B));
        assertTrue(store.getProxyCredentials(a.getId()).isEmpty());
        assertEquals(Optional.of(PROXY_B), reopen().profileForStartup().orElseThrow().getProxySettings());
        store.editActiveProxy(a.getId(), Optional.empty());
        assertTrue(reopen().profileForStartup().orElseThrow().getProxySettings().isEmpty());
    }

    @Test public void privacyEditorPreservesCustomProxyAndScopesOrbot() throws IOException {
        store.setPrivacyAndOrbot(a.getId(), RULES_B, false);
        assertEquals(Optional.of(PROXY_A), reopen().profileForStartup().orElseThrow().getProxySettings());
        store.clearProxySettings(a.getId());
        store.setPrivacyAndOrbot(a.getId(), RULES_A, true);
        assertEquals(Optional.of(TorMode.ORBOT), reopen().profileForStartup().orElseThrow().getProxySettings());
        assertThrows(IllegalStateException.class, () -> store.setPrivacyAndOrbot(b.getId(), INHERIT, true));
        store.setPrivacyAndOrbot(a.getId(), INHERIT, false);
        assertTrue(reopen().profileForStartup().orElseThrow().getProxySettings().isEmpty());
        assertEquals(Optional.of(PROXY_B), manager.switchTo(b.getId()).profile().getProxySettings());
    }

    @Test public void orbotRequiresAppliedProxyAndRtcRequiresEarlyScript() {
        assertEquals(ProxyRouter.Decision.BLOCK, TorMode.checkStartup(Optional.of(TorMode.ORBOT), ProxyRouter.Decision.DIRECT));
        assertEquals(ProxyRouter.Decision.BLOCK, TorMode.checkStartup(Optional.of(TorMode.ORBOT), ProxyRouter.Decision.BLOCK));
        assertEquals(ProxyRouter.Decision.PROXY, TorMode.checkStartup(Optional.of(PROXY_B), ProxyRouter.Decision.PROXY));
        FingerprintGuard rtc = FingerprintGuard.from(RULES_A.withSiteRules(false, false));
        assertFalse(rtc.canvasNoise());
        assertFalse(rtc.allowPageJavaScript(true, false));
        assertTrue(rtc.allowPageJavaScript(true, true));
        assertFalse(rtc.allowPageJavaScript(false, true));
        assertTrue(FingerprintGuard.from(RULES_B).allowPageJavaScript(true, false));
        assertFalse(FingerprintGuard.from(INHERIT.withSiteRules(false, true)).allowPageJavaScript(true, false));
    }

    @Test public void interruptedReplacementNeverPromotesUncommittedTabsOrSelection() throws IOException {
        manager.saveTabs(new State(a, TABS_A, 1));
        Files.writeString(noBackupDir.resolve("sessions.enc.tmp"), "partial");
        Files.writeString(snapshot(a, ".enc.tmp"), "partial");
        assertTabs(reopen().restoreTabs().orElseThrow(), a, TABS_A, 1);
        byte[] committed = Files.readAllBytes(snapshot(a, ".enc"));
        Files.write(snapshot(a, ".enc"), new byte[]{1});
        assertThrows(IOException.class, () -> reopen().restoreTabs());
        assertEquals(a.getId(), reopen().profileForStartup().orElseThrow().getId());
        Files.write(snapshot(a, ".enc"), committed);
        assertTabs(reopen().restoreTabs().orElseThrow(), a, TABS_A, 1);
    }

    @Test public void bookmarkFilesFollowStartupIdentityNotLabelOrPendingSelection() throws IOException {
        SessionProfile bound = manager.profileForStartup().orElseThrow();
        Path original = bound.bookmarkDatabase(noBackupDir);
        assertEquals(noBackupDir, original.getParent());
        Files.writeString(original, "A");

        manager.switchTo(b.getId());
        assertEquals(original, bound.bookmarkDatabase(noBackupDir));
        Path other = reopen().profileForStartup().orElseThrow().bookmarkDatabase(noBackupDir);
        assertNotEquals(original, other);
        assertFalse(Files.exists(other));
        Files.writeString(other, "B");
        SessionProfile copy = store.duplicateConfiguration(a.getId(), "Same");
        assertFalse(Files.exists(copy.bookmarkDatabase(noBackupDir)));

        store.rename(a.getId(), "Renamed");
        manager.switchTo(a.getId());
        assertEquals("A", Files.readString(reopen().profileForStartup().orElseThrow().bookmarkDatabase(noBackupDir)));
        assertEquals("B", Files.readString(other));
        SessionProfile invalid = new SessionProfile("../invalid", "Same", "dir", 1);
        assertThrows(IllegalArgumentException.class, () -> invalid.bookmarkDatabase(noBackupDir));
    }

    @Test public void faviconDatabaseFollowsBoundIdAcrossSwitchRenameAndCopy() throws IOException {
        SessionProfile bound = manager.profileForStartup().orElseThrow();
        Path icons = bound.faviconDatabase(noBackupDir);
        assertEquals(noBackupDir, icons.getParent());
        assertNotEquals(bound.bookmarkDatabase(noBackupDir), icons);
        Files.writeString(icons, "A");
        manager.switchTo(b.getId());
        assertEquals(icons, bound.faviconDatabase(noBackupDir));
        assertFalse(Files.exists(reopen().profileForStartup().orElseThrow().faviconDatabase(noBackupDir)));
        SessionProfile copy = store.duplicateConfiguration(a.getId(), "Same");
        assertFalse(Files.exists(copy.faviconDatabase(noBackupDir)));
        store.rename(a.getId(), "Renamed");
        manager.switchTo(a.getId());
        assertEquals("A", Files.readString(reopen().profileForStartup().orElseThrow().faviconDatabase(noBackupDir)));
        SessionProfile invalid = new SessionProfile("../invalid", "Same", "dir", 1);
        assertThrows(IllegalArgumentException.class, () -> invalid.faviconDatabase(noBackupDir));
    }

    @Test public void retirementRemovesOnlyInactiveBookmarksAndSidecars() throws IOException {
        assertDatabaseRetirement(a.bookmarkDatabase(noBackupDir), b.bookmarkDatabase(noBackupDir));
    }

    @Test public void retirementRemovesOnlyInactiveFaviconsAndSidecars() throws IOException {
        assertDatabaseRetirement(a.faviconDatabase(noBackupDir), b.faviconDatabase(noBackupDir));
    }

    private void assertDatabaseRetirement(Path active, Path inactive) throws IOException {
        List<String> suffixes = List.of("", "-journal", "-wal", "-shm");
        for (String suffix : suffixes) {
            Files.writeString(Path.of(active + suffix), "A");
            Files.writeString(Path.of(inactive + suffix), "B");
        }
        assertThrows(IllegalStateException.class, () -> manager.deleteInactive(a.getId()));
        manager.deleteInactive(b.getId());
        for (String suffix : suffixes) {
            assertEquals("A", Files.readString(Path.of(active + suffix)));
            assertFalse(Files.exists(Path.of(inactive + suffix)));
        }
    }

    private static void assertProfile(SessionProfile actual, SessionProfile identity, String name,
                                      Optional<ProxySettings> proxy, PrivacySettings rules) {
        assertEquals(identity.getId(), actual.getId());
        assertEquals(identity.getDataDirName(), actual.getDataDirName());
        assertEquals(identity.getCreatedAt(), actual.getCreatedAt());
        assertEquals(name, actual.getName());
        assertEquals(proxy, actual.getProxySettings());
        assertEquals(rules, actual.getPrivacySettings());
    }

    @Test
    public void editsToAStayWithItsIdentityAcrossReopenAndSwitch() throws IOException {
        assertNotEquals(a.getId(), b.getId());
        assertNotEquals(a.getDataDirName(), b.getDataDirName());
        SessionProfile bound = reopen().profileForStartup().orElseThrow();
        assertProfile(bound, a, "Same", Optional.of(PROXY_A), RULES_A);

        store.rename(a.getId(), "Renamed");
        store.clearProxySettings(a.getId());
        store.setPrivacySettings(a.getId(), INHERIT);
        assertProfile(bound, a, "Same", Optional.of(PROXY_A), RULES_A);
        assertProfile(reopen().profileForStartup().orElseThrow(), a, "Renamed", Optional.empty(), INHERIT);
        manager.switchTo(b.getId());
        assertProfile(reopen().profileForStartup().orElseThrow(), b, "Same", Optional.of(PROXY_B), RULES_B);
        assertProfile(manager.switchTo(a.getId()).profile(), a, "Renamed", Optional.empty(), INHERIT);
    }

    @Test
    public void duplicateCopiesOnlyPrivacyFlagsAndLeavesTheSourceActive() throws IOException {
        ProxyCredentials credentials = new ProxyCredentials("private-user", "private-password");
        store.setProxySettings(a.getId(), PROXY_A, credentials);
        manager.saveTabs(new State(a, TABS_A, 1));

        SessionProfile copy = store.duplicateConfiguration(a.getId(), "Fresh");
        assertNotEquals(a.getId(), copy.getId());
        assertNotEquals(a.getDataDirName(), copy.getDataDirName());
        assertEquals("session_" + copy.getId(), copy.getDataDirName());
        assertFalse(copy.getProxySettings().isPresent());
        assertEquals(RULES_A, copy.getPrivacySettings());
        assertTrue(store.getProxyCredentials(copy.getId()).isEmpty());
        assertEquals(Optional.of(credentials), store.getProxyCredentials(a.getId()));

        SessionManager restarted = reopen();
        State source = restarted.restoreTabs().orElseThrow();
        assertProfile(source.profile(), a, "Same", Optional.of(PROXY_A), RULES_A);
        assertEquals(TABS_A, source.urls());
        assertEquals(1, source.activeIndex());
        State empty = restarted.switchTo(copy.getId());
        assertProfile(empty.profile(), copy, "Fresh", Optional.empty(), RULES_A);
        assertTrue(empty.urls().isEmpty());
        assertEquals(0, empty.activeIndex());
    }

    @Test
    public void duplicateUsesInactiveSourceByIdAndSurvivesItsDeletion() throws IOException {
        SessionProfile copy = store.duplicateConfiguration(b.getId(), "Other");
        store.setPrivacySettings(b.getId(), INHERIT);
        manager.deleteInactive(b.getId());
        assertEquals(a.getId(), reopen().profileForStartup().orElseThrow().getId());
        assertProfile(reopen().switchTo(copy.getId()).profile(), copy, "Other", Optional.empty(), RULES_B);
    }

    @Test
    public void duplicateRejectsUnknownSourceAndBlankNameWithoutWriting() throws IOException {
        Path registry = noBackupDir.resolve("sessions.enc");
        byte[] original = Files.readAllBytes(registry);
        assertThrows(IllegalArgumentException.class, () -> store.duplicateConfiguration("missing", "Copy"));
        assertThrows(IOException.class, () -> store.duplicateConfiguration(a.getId(), "  "));
        assertArrayEquals(original, Files.readAllBytes(registry));
    }

    @Test
    public void duplicateIdsOrDirectoriesCannotReplaceTheRegistry() throws IOException {
        Path registry = noBackupDir.resolve("sessions.enc");
        byte[] original = Files.readAllBytes(registry);
        SessionProfile sameId = new SessionProfile(a.getId(), "Other", b.getDataDirName(), 1);
        SessionProfile sameDir = new SessionProfile(b.getId(), "Other", a.getDataDirName(), 1);
        for (SessionProfile duplicate : List.of(sameId, sameDir)) {
            assertThrows(IOException.class, () -> store.add(duplicate));
            assertArrayEquals(original, Files.readAllBytes(registry));
        }
    }

    private static void assertTabs(State actual, SessionProfile owner, List<String> urls, int index) {
        assertEquals(owner.getId(), actual.profile().getId());
        assertEquals(owner.getDataDirName(), actual.profile().getDataDirName());
        assertEquals(urls, actual.urls());
        assertEquals(index, actual.activeIndex());
    }

    @Test
    public void onlySelectedUrlsAndIndexReturnAfterSwitchAndReopen() throws IOException {
        List<String> liveTabs = new ArrayList<>(TABS_A);
        State outgoing = new State(a, liveTabs, 1);
        liveTabs.clear();
        assertThrows(UnsupportedOperationException.class, () -> outgoing.urls().clear());
        assertTabs(manager.switchTo(b.getId(), outgoing), b, List.of(), 0);
        assertTabs(reopen().restoreTabs().orElseThrow(), b, List.of(), 0);

        State restored = manager.switchTo(a.getId(), new State(b, TABS_B, 0));
        assertTabs(restored, a, TABS_A, 1);
        assertTabs(reopen().restoreTabs().orElseThrow(), a, TABS_A, 1);
        manager.saveTabs(new State(a, List.of(), 0));
        assertTabs(reopen().restoreTabs().orElseThrow(), a, List.of(), 0);
        assertTabs(manager.switchTo(b.getId()), b, TABS_B, 0);
        assertTabs(reopen().restoreTabs().orElseThrow(), b, TABS_B, 0);
    }

    private void saveBothAndSelectB() throws IOException {
        manager.switchTo(b.getId(), new State(a, TABS_A, 1));
        manager.saveTabs(new State(b, TABS_B, 0));
    }

    @Test
    public void staleAndMismatchedWritesCannotChangeEitherSnapshotOrSelection() throws IOException {
        SessionManager stale = reopen();
        State lateA = new State(stale.profileForStartup().orElseThrow(), List.of(), 0);
        saveBothAndSelectB();
        assertThrows(IllegalStateException.class, () -> stale.saveTabs(lateA));
        assertThrows(IllegalStateException.class, () -> stale.switchTo(a.getId(), lateA));
        SessionProfile mixed = new SessionProfile(b.getId(), "Same", a.getDataDirName(), b.getCreatedAt());
        assertThrows(IllegalStateException.class, () -> manager.saveTabs(new State(mixed, TABS_A, 1)));
        assertTabs(reopen().restoreTabs().orElseThrow(), b, TABS_B, 0);
        assertTabs(manager.switchTo(a.getId()), a, TABS_A, 1);
    }

    @Test
    public void damagedStartupSnapshotCanBeSkippedOnlyForTheBoundSession() throws IOException {
        assertTrue(manager.restoreBoundTabs(a).orElseThrow().urls().isEmpty());
        byte[] damaged = {1, 2, 3};
        Files.write(snapshot(a, ".enc"), damaged);
        assertTrue(reopen().restoreBoundTabs(a).isEmpty());
        assertThrows(IOException.class, () -> reopen().restoreBoundTabs(b));
        SessionProfile mixed = new SessionProfile(a.getId(), "Same", b.getDataDirName(), a.getCreatedAt());
        assertThrows(IOException.class, () -> reopen().restoreBoundTabs(mixed));
        assertArrayEquals(damaged, Files.readAllBytes(snapshot(a, ".enc")));
        keys.entries.clear();
        assertThrows(IOException.class, () -> reopen().restoreBoundTabs(a));
    }

    @Test
    public void unreadableTargetDoesNotCommitSwitchOrSubstituteCurrentTabs() throws IOException {
        saveBothAndSelectB();
        Files.writeString(noBackupDir.resolve("tabs-" + a.getId() + ".enc"), "{");
        assertThrows(IOException.class, () -> manager.switchTo(a.getId()));
        assertTabs(reopen().restoreTabs().orElseThrow(), b, TABS_B, 0);
    }

    @Test
    public void interruptedEmptyImportRepairsStorageAndFallsBackToUnenrolledBrowser() throws IOException {
        Files.delete(noBackupDir.resolve("sessions.enc"));
        Files.write(noBackupDir.resolve("sessions.preparing"), new byte[0]);

        assertTrue(reopen().profileForStartup().isEmpty());
        assertTrue(Files.exists(noBackupDir.resolve("sessions.enc")));
        assertFalse(Files.exists(noBackupDir.resolve("sessions.preparing")));
    }

    @Test
    public void missingOrUnknownSelectionNeverDefaultsToAnotherProfile() throws IOException {
        saveBothAndSelectB();
        SessionArchive.Registry registry = store.archive.read();
        registry.active = null;
        store.archive.write(registry);
        assertThrows(IOException.class, () -> reopen().profileForStartup());
        assertTrue(reopen().restoreTabs().isEmpty());
        registry.active = "unknown";
        store.archive.write(registry);
        assertThrows(IOException.class, () -> reopen().profileForStartup());
        assertTrue(reopen().restoreTabs().isEmpty());
        assertThrows(IllegalStateException.class, () -> manager.saveTabs(new State(a, List.of(), 0)));
    }

    private Path snapshot(SessionProfile owner, String extension) {
        return noBackupDir.resolve("tabs-" + owner.getId() + extension);
    }

    private void seedLeftovers(SessionProfile owner) throws IOException {
        for (String suffix : List.of(".json", ".json.tmp", ".enc.tmp")) {
            Files.writeString(snapshot(owner, suffix), "https://site.example/private");
        }
    }

    private void assertSnapshotsRemoved(SessionProfile owner) {
        for (String suffix : List.of(".json", ".json.tmp", ".enc", ".enc.tmp")) {
            assertFalse(suffix, Files.exists(snapshot(owner, suffix)));
        }
    }

    @Test
    public void keyFailureDoesNotLeaveUrlsAndRetirementResumesOnReopen() throws IOException {
        saveBothAndSelectB();
        seedLeftovers(a);
        byte[] survivor = Files.readAllBytes(snapshot(b, ".enc"));
        keys.denyDeletion = true;
        assertThrows(IOException.class, () -> manager.deleteInactive(a.getId()));
        assertSnapshotsRemoved(a);
        assertThrows(IOException.class, () -> reopen().restoreTabs());
        keys.denyDeletion = false;
        assertTabs(reopen().restoreTabs().orElseThrow(), b, TABS_B, 0);
        assertArrayEquals(survivor, Files.readAllBytes(snapshot(b, ".enc")));
        assertFalse(keys.entries.keySet().stream().anyMatch(k -> k.endsWith(a.getId())));
        assertThrows(IllegalArgumentException.class, () -> manager.switchTo(a.getId()));
    }

    @Test
    public void oneUndeletableFileDoesNotPreventOtherCleanup() throws IOException {
        saveBothAndSelectB();
        seedLeftovers(a);
        Path blocked = snapshot(a, ".enc");
        Files.delete(blocked);
        Files.createDirectory(blocked);
        Path child = Files.createFile(blocked.resolve("busy"));
        assertThrows(IOException.class, () -> manager.deleteInactive(a.getId()));
        assertFalse(Files.exists(snapshot(a, ".json")));
        assertFalse(Files.exists(snapshot(a, ".json.tmp")));
        assertFalse(Files.exists(snapshot(a, ".enc.tmp")));
        Files.delete(child);
        assertTabs(reopen().restoreTabs().orElseThrow(), b, TABS_B, 0);
        assertSnapshotsRemoved(a);
    }

    @Test
    public void deletingInactiveALeavesBIntactAndSameNameDoesNotReviveA() throws IOException {
        saveBothAndSelectB();
        assertThrows(IllegalStateException.class, () -> manager.deleteInactive(b.getId()));
        seedLeftovers(a);
        seedLeftovers(b);
        byte[] survivor = Files.readAllBytes(snapshot(b, ".enc"));
        manager.deleteInactive(a.getId());
        assertSnapshotsRemoved(a);
        assertArrayEquals(survivor, Files.readAllBytes(snapshot(b, ".enc")));
        for (String suffix : List.of(".json", ".json.tmp", ".enc.tmp")) {
            assertTrue(Files.exists(snapshot(b, suffix)));
        }
        List<SessionProfile> survivors = new SessionStore(filesDir, noBackupDir, keys).load();
        assertEquals(1, survivors.size());
        assertProfile(survivors.get(0), b, "Same", Optional.of(PROXY_B), RULES_B);
        assertThrows(IllegalArgumentException.class, () -> manager.switchTo(a.getId()));
        assertThrows(IllegalArgumentException.class, () -> store.rename(a.getId(), "Deleted"));
        assertThrows(IllegalArgumentException.class, () -> store.setProxySettings(a.getId(), PROXY_A));
        assertThrows(IllegalArgumentException.class, () -> store.setPrivacySettings(a.getId(), RULES_A));
        assertThrows(IllegalStateException.class, () -> manager.saveTabs(new State(a, List.of(), 0)));
        assertTabs(reopen().restoreTabs().orElseThrow(), b, TABS_B, 0);

        SessionProfile replacement = store.create("Same");
        assertNotEquals(a.getId(), replacement.getId());
        assertNotEquals(a.getDataDirName(), replacement.getDataDirName());
        assertTabs(manager.switchTo(replacement.getId()), replacement, List.of(), 0);
        assertProfile(reopen().profileForStartup().orElseThrow(), replacement, "Same", Optional.empty(), INHERIT);
        assertTabs(manager.switchTo(b.getId()), b, TABS_B, 0);
        assertProfile(reopen().profileForStartup().orElseThrow(), b, "Same", Optional.of(PROXY_B), RULES_B);
    }
}
