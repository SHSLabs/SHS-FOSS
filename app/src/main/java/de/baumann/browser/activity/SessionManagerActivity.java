package de.baumann.browser.activity;

import android.content.Context;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import de.baumann.browser.BrowserApplication;
import de.baumann.browser.R;
import de.baumann.browser.session.PrivacySettings;
import de.baumann.browser.session.ProxySettings;
import de.baumann.browser.session.SessionProfile;
import de.baumann.browser.session.SessionStore;
import de.baumann.browser.session.TorMode;
import de.baumann.browser.unit.HelperUtils;

public final class SessionManagerActivity extends AppCompatActivity {
    static final String EDIT_PRIVACY = "editPrivacy";
    private BrowserApplication app;
    private SessionStore store;
    private LinearLayout content;
    private boolean busy;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(null);
        app = (BrowserApplication) getApplication();
        if (app.isSessionLocked() || app.isRestartRequired()) {
            finish();
            return;
        }
        HelperUtils.initTheme(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        store = new SessionStore(app);
        ScrollView scroll = new ScrollView(this);
        content = column();
        scroll.addView(content);
        setContentView(scroll);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            var bars = insets.getSystemWindowInsets();
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        load();
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(16 * getResources().getDisplayMetrics().density);
        layout.setPadding(padding, padding, padding, padding);
        return layout;
    }

    private void label(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        content.addView(view);
    }

    private void button(int text, Runnable click) {
        Button button = new Button(this);
        button.setText(text);
        button.setOnClickListener(v -> click.run());
        content.addView(button);
    }

    private interface Change { void run() throws IOException; }

    private void load() {
        submit(() -> {}, false);
    }

    private void submit(Change change, boolean close) {
        if (busy || app.isSessionLocked() || app.isRestartRequired()) return;
        busy = true;
        content.removeAllViews();
        label(getString(R.string.session_loading));
        CompletableFuture.supplyAsync(() -> {
            try {
                change.run();
                return close ? List.<SessionProfile>of() : store.load();
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }).whenCompleteAsync((profiles, error) -> {
            busy = false;
            if (error == null && close) {
                finishAndRemoveTask();
                android.os.Process.killProcess(android.os.Process.myPid());
                return;
            }
            if (isDestroyed() || isFinishing()) return;
            content.removeAllViews();
            if (error != null) {
                label(getString(R.string.session_error));
                button(R.string.session_reload, this::load);
                return;
            }
            label(getString(R.string.session_scope));
            button(R.string.session_create, () -> name(null, R.string.session_create));
            int number = 0;
            for (SessionProfile profile : profiles) {
                String label = getString(R.string.session_numbered, profile.getName(), ++number);
                label(label);
                String id = profile.getId();
                if (app.isCurrentSession(id)) {
                    button(R.string.session_active, () -> name(profile, R.string.session_rename));
                    button(R.string.session_duplicate, () -> name(profile, R.string.session_duplicate));
                    button(R.string.session_privacy, () -> privacy(profile));
                    button(R.string.session_proxy, () -> proxy(profile));
                    if (getIntent().getBooleanExtra(EDIT_PRIVACY, false)) {
                        getIntent().removeExtra(EDIT_PRIVACY);
                        privacy(profile);
                    }
                    if (app.hasSessionPin()) button(R.string.session_lock_close, () -> submit(() -> {}, true));
                    else button(R.string.session_pin_set, this::enroll);
                } else {
                    button(R.string.session_switch, () -> new MaterialAlertDialogBuilder(this)
                            .setMessage(getString(R.string.session_switch_message, profile.getName()))
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(R.string.session_switch_close, (d, w) ->
                                    submit(() -> app.switchSession(id), true)).show());
                    button(R.string.session_delete, () -> confirmDelete(id, label));
                }
            }
        }, getMainExecutor());
    }

    private void confirmDelete(String id, String label) {
        EditText input = pinInput(this, R.string.session_delete_pin);
        var dialog = new MaterialAlertDialogBuilder(this).setTitle(R.string.session_delete)
                .setMessage(getString(R.string.session_delete_message, label)).setView(input)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.session_delete, (d, w) -> {
                    char[] pin = takePin(input);
                    submit(() -> {
                        try {
                            app.deleteInactiveSession(id, pin);
                        } finally {
                            Arrays.fill(pin, '\0');
                        }
                    }, false);
                }).show();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    private void name(SessionProfile source, int action) {
        EditText input = new EditText(this);
        input.setHint(R.string.session_name);
        input.setSingleLine();
        if (action == R.string.session_rename) input.setText(source.getName());
        boolean first = app.usesLegacyDirectory();
        var dialog = new MaterialAlertDialogBuilder(this).setTitle(action).setView(input);
        if (first) dialog.setMessage(R.string.session_first);
        dialog.setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(first ? R.string.session_create_close : android.R.string.ok, (d, w) -> {
                    String name = input.getText().toString().trim();
                    submit(() -> {
                        if (first) app.createFirstSession(name);
                        else if (source == null) store.create(name);
                        else if (action == R.string.session_rename) store.rename(source.getId(), name);
                        else store.duplicateConfiguration(source.getId(), name);
                    }, first);
                }).show();
    }

    private CheckBox option(LinearLayout layout, int text, boolean checked) {
        CheckBox box = new CheckBox(this);
        box.setText(text);
        box.setChecked(checked);
        layout.addView(box);
        return box;
    }

    private void proxy(SessionProfile profile) {
        var types = ProxySettings.Type.values();
        String[] choices = new String[types.length + 1];
        for (int i = 0; i < types.length; i++) choices[i] = types[i].name();
        choices[types.length] = getString(R.string.session_proxy_clear);
        new MaterialAlertDialogBuilder(this).setTitle(R.string.session_proxy)
                .setItems(choices, (dialog, index) -> {
                    if (index < types.length) {
                        editProxy(profile, types[index]);
                    } else {
                        new MaterialAlertDialogBuilder(this).setMessage(R.string.session_proxy_clear_help)
                                .setNegativeButton(android.R.string.cancel, null)
                                .setPositiveButton(R.string.session_save_close, (d, w) ->
                                        submit(() -> store.editActiveProxy(profile.getId(), Optional.empty()), true)).show();
                    }
                }).show();
    }

    private void editProxy(SessionProfile profile, ProxySettings.Type type) {
        LinearLayout fields = column();
        fields.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            fields.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
        }
        EditText host = new EditText(this);
        host.setHint(R.string.session_proxy_host);
        host.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText port = new EditText(this);
        port.setHint(R.string.session_proxy_port);
        port.setInputType(InputType.TYPE_CLASS_NUMBER);
        fields.addView(host);
        fields.addView(port);
        profile.getProxySettings().ifPresent(current -> {
            host.setText(current.host());
            port.setText(Integer.toString(current.port()));
        });
        var dialog = new MaterialAlertDialogBuilder(this).setTitle(type.name()).setView(fields)
                .setMessage(R.string.session_proxy_help).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.session_save_close, null).show();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                var proxy = new ProxySettings(type, host.getText().toString().trim(),
                        Integer.parseInt(port.getText().toString()));
                dialog.dismiss();
                submit(() -> store.editActiveProxy(profile.getId(), Optional.of(proxy)), true);
            } catch (IllegalArgumentException invalid) {
                host.setError(getString(R.string.session_proxy_invalid));
            }
        });
    }

    private void privacy(SessionProfile profile) {
        LinearLayout layout = column();
        var rules = profile.getPrivacySettings();
        CheckBox trackers = option(layout, R.string.session_trackers, rules.blockTrackers());
        CheckBox fingerprint = option(layout, R.string.session_fingerprint, rules.reduceFingerprinting());
        CheckBox rtc = option(layout, R.string.session_rtc, rules.restrictWebRtc());
        var route = profile.getProxySettings();
        CheckBox tor = option(layout, R.string.session_orbot, route.filter(TorMode.ORBOT::equals).isPresent());
        tor.setEnabled(route.isEmpty() || tor.isChecked());
        new MaterialAlertDialogBuilder(this).setTitle(R.string.session_privacy).setView(layout)
                .setMessage(R.string.session_policy_help).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.session_save_close, (d, w) -> {
                    var selected = new PrivacySettings(trackers.isChecked(), fingerprint.isChecked(), rtc.isChecked());
                    boolean orbot = tor.isChecked();
                    submit(() -> store.setPrivacyAndOrbot(profile.getId(), selected, orbot), true);
                }).show();
    }

    static EditText pinInput(Context context, int hint) {
        EditText field = new EditText(context);
        field.setHint(hint);
        field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setSaveEnabled(false);
        return field;
    }

    static char[] takePin(EditText input) {
        char[] pin = new char[input.length()];
        input.getText().getChars(0, pin.length, pin, 0);
        input.getText().clear();
        return pin;
    }

    private void enroll() {
        LinearLayout layout = column();
        EditText first = pinInput(this, R.string.session_pin);
        EditText second = pinInput(this, R.string.session_pin_confirm);
        layout.addView(first);
        layout.addView(second);
        var dialog = new MaterialAlertDialogBuilder(this).setView(layout).setMessage(R.string.session_pin_help)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.session_pin_set, (d, w) -> {
                    char[] pin = takePin(first);
                    char[] confirm = takePin(second);
                    submit(() -> {
                        try {
                            if (!Arrays.equals(pin, confirm)) throw new IllegalArgumentException();
                            app.enrollPin(pin);
                        } finally {
                            Arrays.fill(pin, '\0');
                            Arrays.fill(confirm, '\0');
                        }
                    }, true);
                }).show();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
}
