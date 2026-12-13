package com.ghostlock.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.method.ScrollingMovementMethod;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Runs commands through the user's permanent Magisk su grant. */
public class MainActivity extends Activity {
    private static final long COMMAND_TIMEOUT_SECONDS = 30;
    private static final long READ_TIMEOUT_SECONDS = 2;
    private static final int OUTPUT_LIMIT = 64 * 1024;
    private static final int BG = Color.rgb(20, 22, 20);
    private static final int PANEL = Color.rgb(31, 34, 30);
    private static final int LINE = Color.rgb(57, 62, 54);
    private static final int TEXT = Color.rgb(237, 240, 231);
    private static final int MUTED = Color.rgb(151, 159, 143);
    private static final int ACCENT = Color.rgb(190, 235, 104);
    private static final int DANGER = Color.rgb(242, 139, 121);
    private static final Set<String> PROTECTED = new HashSet<>();
    static {
        Collections.addAll(PROTECTED, "android", "com.android.systemui", "com.android.settings",
                "com.android.phone", "com.android.contacts", "com.android.mms",
                "com.android.providers.contacts", "com.android.providers.calendar",
                "com.android.providers.media", "com.android.providers.downloads",
                "com.android.providers.blockednumber", "com.android.bluetooth",
                "com.android.nfc", "com.android.wifi", "com.android.networkstack",
                "com.android.camera", "com.google.android.contacts", "com.android.stk",
                "com.miui.securitycenter",
                "com.android.permissioncontroller", "com.android.packageinstaller",
                "com.google.android.packageinstaller", "com.google.android.gms",
                "com.android.vending", "com.google.android.gsf", "com.miui.home",
                "android.miui.home.launcher.res", "com.miui.core", "com.miui.rom",
                "com.xiaomi.xmsf", "com.xiaomi.account", "com.ghostlock.app",
                "com.topjohnwu.magisk", "moe.shizuku.privileged.api");
    }

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final StringBuilder sessionLog = new StringBuilder();
    private final ArrayList<Pkg> packages = new ArrayList<>();
    private final ArrayList<Pkg> shownPackages = new ArrayList<>();
    private final Set<String> removed = Collections.synchronizedSet(new HashSet<>());

    private TextView status;
    private TextView log;
    private EditText command;
    private Button run;
    private TextView empty;
    private ListView packageList;
    private EditText search;
    private PackageAdapter adapter;
    private SharedPreferences prefs;
    private LinearLayout terminalPanel;
    private LinearLayout appsPanel;
    private TextView terminalTab;
    private TextView appsTab;
    private boolean busy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("ghostlock", MODE_PRIVATE);
        removed.addAll(prefs.getStringSet("removed_user0", Collections.emptySet()));
        buildUi();
        sessionLog.append("GhostLock terminal · Magisk su\n");
        log.setText(sessionLog.toString());
        refreshStatus();
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    private static int dp(int value) {
        return (int) (value * android.content.res.Resources.getSystem().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private GradientDrawable bezel(int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(PANEL);
        drawable.setCornerRadius(dp(radius));
        drawable.setStroke(dp(1), LINE);
        return drawable;
    }

    private void tactile(View view) {
        view.setOnTouchListener((v, event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(110).start();
            } else if (event.getAction() == android.view.MotionEvent.ACTION_UP
                    || event.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).setDuration(180).start();
            }
            return false;
        });
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.create(bold ? "monospace" : "sans-serif-condensed",
                bold ? Typeface.BOLD : Typeface.NORMAL));
        view.setLineSpacing(dp(2), 1f);
        return view;
    }

    private Button button(String value, boolean primary) {
        Button button = new Button(this);
        button.setText(value);
        button.setTextColor(primary ? BG : TEXT);
        button.setTextSize(13);
        button.setAllCaps(false);
        button.setStateListAnimator(null);
        button.setBackground(shape(primary ? ACCENT : PANEL, 14));
        button.setPadding(dp(8), 0, dp(8), 0);
        tactile(button);
        return button;
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(20), dp(22), dp(20), dp(8));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("GHOSTLOCK", 26, TEXT, true);
        title.setLetterSpacing(0.08f);
        header.addView(title);
        View spacer = new View(this);
        LinearLayout.LayoutParams spacerParams = new LinearLayout.LayoutParams(0, 1, 1f);
        header.addView(spacer, spacerParams);
        TextView badge = text("ROOT / MT6877", 10, ACCENT, true);
        badge.setGravity(Gravity.CENTER);
        badge.setPadding(dp(8), dp(5), dp(8), dp(5));
        badge.setBackground(shape(PANEL, 6));
        header.addView(badge);
        root.addView(header);

        status = text("Đang kiểm tra Magisk…", 13, MUTED, false);
        status.setPadding(0, dp(10), 0, dp(14));
        root.addView(status);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setPadding(dp(4), dp(4), dp(4), dp(4));
        tabs.setBackground(bezel(18));
        terminalTab = tab("TERMINAL", true);
        appsTab = tab("ỨNG DỤNG", false);
        tabs.addView(terminalTab, new LinearLayout.LayoutParams(0, dp(48), 1f));
        tabs.addView(appsTab, new LinearLayout.LayoutParams(0, dp(48), 1f));
        root.addView(tabs, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        terminalPanel = terminalView();
        appsPanel = appsView();
        root.addView(terminalPanel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(appsPanel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        appsPanel.setVisibility(View.GONE);
        setContentView(root);
    }

    private TextView tab(String label, boolean active) {
        TextView tab = text(label, 12, active ? ACCENT : MUTED, true);
        tab.setGravity(Gravity.CENTER);
        tab.setBackground(shape(active ? ACCENT : BG, 14));
        tab.setTextColor(active ? BG : MUTED);
        tab.setOnClickListener(v -> switchTab(label.equals("TERMINAL")));
        return tab;
    }

    private void switchTab(boolean terminal) {
        boolean changed = terminalPanel.getVisibility() != (terminal ? View.VISIBLE : View.GONE);
        terminalPanel.setVisibility(terminal ? View.VISIBLE : View.GONE);
        appsPanel.setVisibility(terminal ? View.GONE : View.VISIBLE);
        View incoming = terminal ? terminalPanel : appsPanel;
        if (changed) {
            incoming.setAlpha(0.35f);
            incoming.setTranslationY(dp(10));
            incoming.animate().alpha(1f).translationY(0f).setDuration(260).start();
        }
        terminalTab.setBackground(shape(terminal ? ACCENT : BG, 14));
        appsTab.setBackground(shape(terminal ? BG : ACCENT, 14));
        terminalTab.setTextColor(terminal ? BG : MUTED);
        appsTab.setTextColor(terminal ? MUTED : BG);
        if (terminal) refreshStatus();
        else status.setText("Gỡ app hệ thống cho user 0 · khôi phục được");
        if (!terminal) loadPackages();
    }

    private LinearLayout terminalView() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(0, dp(12), 0, 0);

        TextView hint = text("Lệnh chạy với quyền root. Không cần Shizuku.", 12, MUTED, false);
        panel.addView(hint);
        log = text("", 12, TEXT, false);
        log.setTypeface(Typeface.MONOSPACE);
        log.setTextIsSelectable(true);
        log.setMovementMethod(new ScrollingMovementMethod());
        log.setPadding(dp(12), dp(12), dp(12), dp(12));
        log.setBackground(bezel(20));
        log.setLineSpacing(dp(3), 1f);
        ScrollView scroller = new ScrollView(this);
        scroller.setPadding(dp(4), dp(4), dp(4), dp(4));
        scroller.setBackground(bezel(24));
        scroller.addView(log);
        panel.addView(scroller, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout row = new LinearLayout(this);
        command = new EditText(this);
        command.setText("id");
        command.setTextColor(TEXT);
        command.setTextSize(16);
        command.setSingleLine(true);
        command.setHint("Nhập lệnh…");
        command.setHintTextColor(MUTED);
        command.setBackground(bezel(18));
        command.setPadding(dp(16), 0, dp(16), 0);
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(0, dp(48), 1f);
        inputParams.rightMargin = dp(8);
        row.addView(command, inputParams);
        run = button("CHẠY", true);
        run.setMinimumWidth(dp(88));
        run.setOnClickListener(v -> runCommand(command.getText().toString(), false));
        row.addView(run, new LinearLayout.LayoutParams(dp(88), dp(48)));
        panel.addView(row);
        Button refresh = button("Kiểm tra root", false);
        refresh.setBackground(bezel(16));
        refresh.setOnClickListener(v -> runCommand("id; magisk -v; magisk -V", true));
        panel.addView(refresh, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));
        return panel;
    }

    private LinearLayout appsView() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(0, dp(12), 0, 0);
        TextView warning = text("Chỉ hiện app hệ thống có launcher. Gỡ cho user 0 và khôi phục bằng install-existing.", 12, MUTED, false);
        warning.setLineSpacing(dp(3), 1f);
        warning.setPadding(0, 0, 0, dp(10));
        panel.addView(warning);
        search = new EditText(this);
        search.setTextColor(TEXT);
        search.setTextSize(16);
        search.setHint("Tìm tên hoặc package…");
        search.setHintTextColor(MUTED);
        search.setSingleLine(true);
        search.setBackground(bezel(18));
        search.setPadding(dp(16), 0, dp(16), 0);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { filter(); }
            public void afterTextChanged(Editable s) { }
        });
        panel.addView(search, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        empty = text("Đang tải danh sách ứng dụng…", 13, MUTED, false);
        empty.setPadding(dp(12), dp(12), dp(12), dp(12));
        empty.setVisibility(View.GONE);
        panel.addView(empty);
        packageList = new ListView(this);
        packageList.setDivider(null);
        packageList.setDividerHeight(dp(4));
        packageList.setPadding(0, dp(6), 0, 0);
        adapter = new PackageAdapter();
        packageList.setAdapter(adapter);
        panel.addView(packageList, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return panel;
    }

    private void refreshStatus() {
        if (busy) return;
        setBusy(true);
        status.setText("Đang kiểm tra Magisk…");
        worker.execute(() -> {
            try {
                ProcessResult result = execute("id");
                String message;
                if (result.exitCode == 0 && result.output.contains("uid=0(root)")) {
                    message = "ROOT SẴN SÀNG  ·  Magisk " + version();
                } else if (result.exitCode != 0) {
                    message = "Chưa có quyền root · mở Magisk và cho phép GhostLock";
                } else {
                    message = "su không xác nhận uid=0";
                }
                ui.post(() -> status.setText(message));
            } catch (IOException e) {
                ui.post(() -> status.setText("Không chạy được su: " + e.getMessage()));
            } finally {
                ui.post(() -> setBusy(false));
            }
        });
    }

    private String version() {
        try {
            ProcessResult result = execute("magisk -v; magisk -V");
            if (result.exitCode == 0 && !result.output.trim().isEmpty()) {
                return result.output.trim().replace('\n', ' ');
            }
        } catch (IOException ignored) { }
        return "không xác định";
    }

    private void runCommand(String script, boolean probe) {
        if (script == null || script.trim().isEmpty() || busy) return;
        InputMethodManager input = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (input != null) input.hideSoftInputFromWindow(command.getWindowToken(), 0);
        setBusy(true);
        append("$ " + script + "\n");
        worker.execute(() -> {
            boolean success = false;
            try {
                ProcessResult result = execute(script);
                success = result.exitCode == 0;
                final ProcessResult finished = result;
                ui.post(() -> {
                    append("[" + finished.exitCode + "]\n");
                    if (!finished.output.isEmpty()) append(finished.output);
                    if (finished.timedOut) append("Đã dừng lệnh sau " + COMMAND_TIMEOUT_SECONDS + " giây.\n");
                    else if (finished.truncated) append("Chỉ giữ " + OUTPUT_LIMIT + " ký tự đầu.\n");
                    append("\n");
                });
            } catch (IOException e) {
                ui.post(() -> append("Lỗi: " + e.getMessage() + "\n\n"));
            } finally {
                final boolean refresh = probe && success;
                ui.post(() -> {
                    setBusy(false);
                    if (refresh) refreshStatus();
                });
            }
        });
    }

    private void setBusy(boolean value) {
        busy = value;
        run.setEnabled(!value);
        packageList.setEnabled(!value);
    }

    /** UI thread only. */
    private void append(String text) {
        sessionLog.append(text);
        log.setText(sessionLog.toString());
        ScrollView parent = (ScrollView) log.getParent();
        parent.fullScroll(ScrollView.FOCUS_DOWN);
    }

    private void loadPackages() {
        if (busy || !packages.isEmpty()) return;
        setBusy(true);
        empty.setVisibility(View.VISIBLE);
        empty.setText("Đang tải danh sách ứng dụng…");
        worker.execute(() -> {
            ArrayList<Pkg> result = new ArrayList<>();
            PackageManager manager = getPackageManager();
            List<PackageInfo> installed = manager.getInstalledPackages(0);
            for (PackageInfo info : installed) {
                String name = info.packageName;
                removed.remove(name);
                boolean system = (info.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                boolean launchable = manager.getLaunchIntentForPackage(name) != null;
                if (!system || !launchable) continue;
                String label = manager.getApplicationLabel(info.applicationInfo).toString();
                result.add(new Pkg(name, label, system, launchable, false));
            }
            for (String name : removed) {
                // Only launchable system packages can be removed by this app.
                // Keep them eligible for install-existing after they disappear
                // from getInstalledPackages().
                result.add(new Pkg(name, name, true, true, true));
            }
            Collections.sort(result, (a, b) -> a.label.toLowerCase(Locale.ROOT)
                    .compareTo(b.label.toLowerCase(Locale.ROOT)));
            ui.post(() -> {
                packages.clear();
                packages.addAll(result);
                empty.setVisibility(View.GONE);
                filter();
                setBusy(false);
            });
        });
    }

    private void filter() {
        shownPackages.clear();
        String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        for (Pkg pkg : packages) {
            if (query.isEmpty() || pkg.label.toLowerCase(Locale.ROOT).contains(query)
                    || pkg.name.toLowerCase(Locale.ROOT).contains(query)) {
                shownPackages.add(pkg);
            }
        }
        if (adapter != null) adapter.notifyDataSetChanged();
        if (empty != null) {
            empty.setVisibility(shownPackages.isEmpty() ? View.VISIBLE : View.GONE);
            empty.setText("Không tìm thấy ứng dụng.");
        }
    }

    private void showPackage(final Pkg pkg) {
        boolean protectedPackage = PROTECTED.contains(pkg.name);
        String state = pkg.missing ? "ĐÃ GỠ KHỎI USER 0" : pkg.system ? "APP HỆ THỐNG" : "APP NGƯỜI DÙNG";
        String action = pkg.missing ? "Khôi phục" : "Gỡ khỏi user 0";
        boolean removable = !protectedPackage && pkg.system && pkg.launchable;
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(pkg.label)
                .setMessage(pkg.name + "\n\n" + state + "\n\n" +
                        (protectedPackage ? "Package thiết yếu đã được khoá, không thể gỡ từ app." :
                        !pkg.system ? "App người dùng không bị gỡ ở đây vì có thể mất APK và dữ liệu. Hãy gỡ trong Cài đặt." :
                        !pkg.launchable ? "Thư viện/thành phần hệ thống không có launcher. Để tránh làm hỏng máy, app này khoá lại." :
                        pkg.missing ? "Cài lại package cho người dùng hiện tại. Dữ liệu app không được khôi phục." :
                        "Gỡ app hệ thống cho người dùng hiện tại, không xoá partition hệ thống."))
                .setNegativeButton("Đóng", null)
                .setPositiveButton(action, (d, which) -> {
                    if (removable) changePackage(pkg, !pkg.missing);
                })
                .create();
        dialog.show();
        if (!removable) {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        }
    }

    private void changePackage(final Pkg pkg, final boolean uninstall) {
        if (busy || PROTECTED.contains(pkg.name) || !uninstall && !pkg.system) return;
        if (uninstall && (!pkg.system || !pkg.launchable)) return;
        if (uninstall) {
            new AlertDialog.Builder(this)
                    .setTitle("Gỡ " + pkg.label + "?")
                    .setMessage("Lệnh:\npm uninstall --user 0 " + pkg.name +
                            "\n\nApp sẽ biến mất khỏi người dùng hiện tại. Có thể khôi phục lại từ danh sách này.")
                    .setNegativeButton("Huỷ", null)
                    .setPositiveButton("Gỡ app", (d, w) -> executePackageChange(pkg, true))
                    .show();
        } else {
            executePackageChange(pkg, false);
        }
    }

    private void executePackageChange(final Pkg pkg, final boolean uninstall) {
        setBusy(true);
        status.setText((uninstall ? "Đang gỡ " : "Đang khôi phục ") + pkg.label + "…");
        String shellQuote = "'" + pkg.name.replace("'", "'\\''") + "'";
        String script = uninstall ? "pm uninstall --user 0 " + shellQuote
                : "pm install-existing --user 0 " + shellQuote;
        worker.execute(() -> {
            ProcessResult result;
            try {
                result = execute(script);
            } catch (IOException e) {
                result = new ProcessResult(-1, e.getMessage(), false, false);
            }
            final ProcessResult finished = result;
            ui.post(() -> {
                String output = finished.output.toLowerCase(Locale.ROOT);
                boolean ok = finished.exitCode == 0 && !output.contains("failed")
                        && !output.contains("error") && (output.contains("success") || output.contains("installed"));
                if (ok) {
                    if (uninstall) removed.add(pkg.name); else removed.remove(pkg.name);
                    Set<String> snapshot;
                    synchronized (removed) { snapshot = new HashSet<>(removed); }
                    prefs.edit().putStringSet("removed_user0", snapshot).apply();
                    pkg.missing = uninstall;
                    adapter.notifyDataSetChanged();
                }
                status.setText(ok ? (uninstall ? "Đã gỡ " : "Đã khôi phục ") + pkg.label
                        : "Thao tác thất bại: " + finished.output.trim());
                setBusy(false);
            });
        });
    }

    private static final class Pkg {
        final String name;
        final String label;
        final boolean system;
        final boolean launchable;
        boolean missing;
        Pkg(String name, String label, boolean system, boolean launchable, boolean missing) {
            this.name = name; this.label = label; this.system = system;
            this.launchable = launchable; this.missing = missing;
        }
    }

    private final class PackageAdapter extends BaseAdapter {
        public int getCount() { return shownPackages.size(); }
        public Object getItem(int position) { return shownPackages.get(position); }
        public long getItemId(int position) { return position; }
        public View getView(int position, View convertView, ViewGroup parent) {
            Pkg pkg = shownPackages.get(position);
            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(8), dp(8), dp(8));
            row.setBackground(bezel(22));
            tactile(row);
            ImageView icon = new ImageView(MainActivity.this);
            try {
                icon.setImageDrawable(getPackageManager().getApplicationIcon(pkg.name));
            } catch (PackageManager.NameNotFoundException e) {
                icon.setImageDrawable(shape(LINE, 8));
            }
            row.addView(icon, new LinearLayout.LayoutParams(dp(42), dp(42)));
            LinearLayout copy = new LinearLayout(MainActivity.this);
            copy.setOrientation(LinearLayout.VERTICAL);
            copy.setPadding(dp(14), 0, 0, 0);
            TextView label = text(pkg.label, 16, TEXT, false);
            copy.addView(label);
            String detail = pkg.name + (pkg.system ? "  ·  HỆ THỐNG" : "") + (pkg.missing ? "  ·  ĐÃ GỠ" : "");
            TextView meta = text(detail, 10, pkg.missing ? DANGER : MUTED, false);
            copy.addView(meta);
            row.addView(copy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            boolean locked = PROTECTED.contains(pkg.name) || !pkg.system || !pkg.launchable;
            TextView action = text(pkg.missing ? "KHÔI PHỤC" : locked ? "KHOÁ" : "GỠ", 10,
                    pkg.missing ? BG : locked ? MUTED : BG, true);
            action.setGravity(Gravity.CENTER);
            action.setPadding(dp(10), dp(7), dp(10), dp(7));
            action.setBackground(shape(pkg.missing ? ACCENT : locked ? LINE : DANGER, 100));
            row.addView(action, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            row.setOnClickListener(v -> showPackage(pkg));
            return row;
        }
    }

    private ProcessResult execute(String script) throws IOException {
        Process process = new ProcessBuilder("su", "-c", script)
                .redirectErrorStream(true).start();
        Drainer drainer = new Drainer(process.getInputStream());
        Thread reader = new Thread(drainer, "ghostlock-output");
        reader.start();
        boolean timedOut = false;
        try {
            if (!process.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                timedOut = true;
                process.destroy();
                if (!process.waitFor(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                    process.waitFor(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                }
            }
            reader.join(TimeUnit.SECONDS.toMillis(READ_TIMEOUT_SECONDS));
            if (reader.isAlive()) {
                process.destroyForcibly();
                reader.join(TimeUnit.SECONDS.toMillis(READ_TIMEOUT_SECONDS));
            }
            if (reader.isAlive()) reader.interrupt();
        } catch (InterruptedException e) {
            process.destroyForcibly();
            reader.interrupt();
            Thread.currentThread().interrupt();
            throw new IOException("Đã dừng khi chờ lệnh", e);
        }
        return new ProcessResult(exitCode(process), drainer.snapshot(), timedOut, drainer.truncated);
    }

    private static int exitCode(Process process) {
        try { return process.exitValue(); }
        catch (IllegalThreadStateException e) { return -1; }
    }

    private static final class ProcessResult {
        final int exitCode;
        final String output;
        final boolean timedOut;
        final boolean truncated;
        ProcessResult(int exitCode, String output, boolean timedOut, boolean truncated) {
            this.exitCode = exitCode; this.output = output;
            this.timedOut = timedOut; this.truncated = truncated;
        }
    }

    private static final class Drainer implements Runnable {
        private final InputStream input;
        private final StringBuilder output = new StringBuilder();
        volatile boolean truncated;
        Drainer(InputStream input) { this.input = input; }
        String snapshot() { synchronized (output) { return output.toString(); } }
        public void run() {
            byte[] buffer = new byte[8192];
            try (InputStream stream = input) {
                int count;
                while ((count = stream.read(buffer)) != -1) {
                    String value = new String(buffer, 0, count, StandardCharsets.UTF_8);
                    synchronized (output) {
                        int remaining = OUTPUT_LIMIT - output.length();
                        if (remaining > 0) {
                            output.append(value, 0, Math.min(value.length(), remaining));
                            if (value.length() > remaining) truncated = true;
                        } else truncated = true;
                    }
                }
            } catch (IOException e) {
                synchronized (output) { output.append("\n[Lỗi đọc đầu ra: ").append(e.getMessage()).append("]\n"); }
            }
        }
    }
}
