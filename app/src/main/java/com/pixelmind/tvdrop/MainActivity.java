package com.pixelmind.tvdrop;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.os.Environment;
import android.graphics.*;
import android.net.*;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.common.BitMatrix;
import java.io.*;
import java.net.*;
import java.util.*;

public final class MainActivity extends Activity {
    private static final int INK = 0xff0e192a, PANEL = 0xff1a2b42,
        TEAL = 0xff7ce5d1, WHITE = 0xfff5f9ff, MUTED = 0xffc4d2e2;
    private ImageView qr;
    private TextView status, empty, rateLabel, fileLabel;
    private Button restart;
    private static final String SUPPORT = "https://github.com/RiyanshJaiswal/wifi-tv-drop/issues";
    private TextView connectionBadge, spaceBadge;
    private static final int AMBER = 0xffffcf80;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable refreshBadges = new Runnable() {
        @Override public void run() {
            updateBadges();
            ui.postDelayed(this, 2500);
        }
    };
    private LinearLayout uploads;
    private Receiver receiver;
    private Object session, meterSession;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = column();
        page.setBackgroundColor(INK);
        android.util.DisplayMetrics screen = getResources().getDisplayMetrics();
        int horizontal = Math.max(dp(24), Math.round(screen.widthPixels * .05f));
        int vertical = Math.max(dp(16), Math.round(screen.heightPixels * .05f));
        page.setPadding(horizontal, vertical, horizontal, vertical);
        setContentView(page);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        page.addView(header);
        TextView appName = bold("Wi-Fi TV Drop", 29, WHITE);
        appName.setSingleLine(true);
        appName.setEllipsize(TextUtils.TruncateAt.END);
        header.addView(appName, new LinearLayout.LayoutParams(0, -2, 1));
        connectionBadge = addBadge(header, "Checking network…");
        spaceBadge = addBadge(header, "Checking storage…");
        LinearLayout columns = new LinearLayout(this);
        LinearLayout.LayoutParams row = new LinearLayout.LayoutParams(-1, 0, 1);
        row.topMargin = dp(12);
        page.addView(columns, row);

        LinearLayout left = card();
        LinearLayout.LayoutParams pairing = new LinearLayout.LayoutParams(0, -1, 1);
        pairing.rightMargin = dp(16);
        columns.addView(left, pairing);
        status = bold("Scan with your phone camera", 19, TEAL);
        left.addView(status);
        left.addView(text("Keep both devices on the same Wi-Fi.", 15, MUTED));
        qr = new ImageView(this);
        qr.setContentDescription("Pairing QR code. Scan with your Android phone or iPhone.");
        qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams code = new LinearLayout.LayoutParams(-1, 0, 1);
        code.topMargin = dp(8); code.bottomMargin = dp(8);
        left.addView(qr, code);
        restart = button("Refresh QR");
        restart.setId(View.generateViewId());
        restart.setOnClickListener(v -> {
            if (receiver != null && !receiver.closeIfIdle()) {
                Toast.makeText(this, "Wait for the transfer to finish.", Toast.LENGTH_SHORT).show();
                return;
            }
            startReceiver();
        });
        left.addView(restart, new LinearLayout.LayoutParams(-1, dp(48)));

        LinearLayout right = card();
        columns.addView(right, new LinearLayout.LayoutParams(0, -1, 1));
        right.addView(bold("Received files", 23, WHITE));
        right.addView(text("This session only · Downloads / WiFiDrop", 15, MUTED));
        rateLabel = bold("", 18, TEAL);
        rateLabel.setVisibility(View.GONE);
        rateLabel.setPadding(0, dp(8), 0, dp(2));
        right.addView(rateLabel);
        fileLabel = text("", 16, WHITE);
        fileLabel.setSingleLine(true);
        fileLabel.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        fileLabel.setVisibility(View.GONE);
        right.addView(fileLabel);
        ScrollView scroll = new ScrollView(this);
        LinearLayout.LayoutParams list = new LinearLayout.LayoutParams(-1, 0, 1);
        list.topMargin = dp(8);
        right.addView(scroll, list);
        uploads = column(); scroll.addView(uploads);
        empty = text("No files received yet.", 17, MUTED);
        uploads.addView(empty);

        LinearLayout footer = new LinearLayout(this);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams footerSlot = new LinearLayout.LayoutParams(-1, -2);
        footerSlot.topMargin = dp(6);
        page.addView(footer, footerSlot);
        footer.addView(text("Created by Riyansh Jaiswal", 15, MUTED),
            new LinearLayout.LayoutParams(0, -2, 1));
        Button support = button("Support");
        support.setOnClickListener(v -> showSupport());
        footer.addView(support, new LinearLayout.LayoutParams(-2, dp(48)));
        restart.requestFocus();
    }
    @Override public void onStart() {
        super.onStart();
        session = new Object();
        ui.removeCallbacks(refreshBadges);
        refreshBadges.run();
        startReceiver();
    }
    @Override public void onStop() {
        ui.removeCallbacks(refreshBadges);
        session = null;
        stopReceiver();
        restart.setNextFocusRightId(View.NO_ID);
        uploads.removeAllViews();
        uploads.addView(empty);
        empty.setVisibility(View.VISIBLE);
        super.onStop();
    }
    private void stopReceiver() {
        meterSession = null;
        if (receiver != null) { receiver.close(); receiver = null; }
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    private void startReceiver() {
        stopReceiver();
        qr.setImageDrawable(null);
        rateLabel.setVisibility(View.GONE);
        fileLabel.setVisibility(View.GONE);
        restart.setEnabled(true);
        restart.setText("Refresh QR");
        InetAddress ip = lanAddress();
        if (ip == null) { status.setText("Connect TV to Wi-Fi, then refresh QR."); return; }
        status.setText("Preparing QR…");
        final Object active = session;
        final Object thisMeter = meterSession = new Object();
        try (InputStream in = getAssets().open("index.html")) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            for (int n; (n = in.read(chunk)) != -1;) b.write(chunk, 0, n);
            receiver = new Receiver(ip, Environment.getExternalStorageDirectory(), b.toByteArray(), () -> {},
                new DownloadsStorage(getContentResolver(), (uri, mime) ->
                    runOnUiThread(() -> { if (session == active && active != null) showFile(uri, mime); })),
                (phase, name, bytes, total, mbps) -> runOnUiThread(() -> {
                    if (meterSession == thisMeter) showSpeed(phase, name, bytes, total, mbps);
                }));
            qr.setImageBitmap(qrBitmap(receiver.url()));
            status.setText("Scan with your phone camera");
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } catch (Exception e) {
            stopReceiver(); status.setText("Couldn't start. Check Wi-Fi and refresh QR.");
        }
    }
    private void showSpeed(Receiver.Phase phase, String name, long bytes, long total, double mbps) {
        String line;
        switch (phase) {
            case START: line = "Receiving…"; break;
            case RECEIVING:
                long seconds = mbps > 0.05 ? (long) Math.ceil((total - bytes) / 1_000_000.0 / mbps) : 0;
                line = String.format(Locale.US, "%.1f MB/s  ·  %d%%", mbps,
                    total == 0 ? 0 : Math.min(99, bytes * 100 / total));
                if (seconds > 0) line += seconds < 60 ? "  ·  ~" + seconds + " sec left"
                    : "  ·  ~" + ((seconds + 59) / 60) + " min left";
                break;
            case SAVING: line = "Saving to Downloads…"; break;
            case SAVED:
                line = String.format(Locale.US, "Saved %s  ·  Avg %.1f MB/s", fileSize(bytes), mbps);
                break;
            case DISCONNECTED: line = "Transfer interrupted. Check Wi-Fi and retry."; break;
            case NO_SPACE: line = "Not enough free space on TV."; break;
            default: line = "Couldn't save. Check TV storage and retry.";
        }
        boolean busy = phase == Receiver.Phase.START || phase == Receiver.Phase.RECEIVING
            || phase == Receiver.Phase.SAVING;
        boolean wasDisabled = !restart.isEnabled();
        restart.setEnabled(!busy);
        restart.setText(busy ? "Transfer in progress" : "Refresh QR");
        if (!busy && wasDisabled && getCurrentFocus() == null) restart.requestFocus();
        String detail = name;
        if (phase == Receiver.Phase.RECEIVING) {
            detail += String.format(Locale.US, "  ·  %.1f / %.1f MB", bytes / 1_000_000.0, total / 1_000_000.0);
        }
        fileLabel.setText(detail);
        fileLabel.setVisibility(busy ? View.VISIBLE : View.GONE);
        rateLabel.setText(line);
        rateLabel.setVisibility(View.VISIBLE);
    }
    private static final class Lan {
        final InetAddress address;
        final boolean ethernet;
        Lan(InetAddress address, boolean ethernet) { this.address = address; this.ethernet = ethernet; }
    }
    private InetAddress lanAddress() {
        Lan route = currentLan();
        return route == null ? null : route.address;
    }
    private Lan currentLan() {
        ConnectivityManager cm = (ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
        if (cm == null) return null;
        for (Network network : cm.getAllNetworks()) {
            NetworkCapabilities caps = cm.getNetworkCapabilities(network);
            if (caps == null || !(caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))) continue;
            LinkProperties lp = cm.getLinkProperties(network);
            if (lp == null) continue;
            for (LinkAddress link : lp.getLinkAddresses()) {
                InetAddress a = link.getAddress();
                if (a instanceof Inet4Address && !a.isLoopbackAddress() && !a.isLinkLocalAddress()) return new Lan(a, caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
            }
        }
        return null;
    }
    private TextView addBadge(LinearLayout header, String initial) {
        TextView badge = bold(initial, 15, MUTED);
        badge.setSingleLine(true);
        badge.setPadding(dp(12), dp(8), dp(12), dp(8));
        badge.setBackground(shape(PANEL));
        LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(-2, -2);
        slot.leftMargin = dp(8);
        header.addView(badge, slot);
        return badge;
    }
    private void updateBadges() {
        Lan route = currentLan();
        connectionBadge.setText(route == null ? "Not connected" :
            route.ethernet ? "Ethernet connected" : "Wi-Fi connected");
        connectionBadge.setTextColor(route == null ? AMBER : TEAL);
        File downloadsVolume = Environment.getExternalStorageDirectory();
        long total = downloadsVolume.getTotalSpace();
        long free = downloadsVolume.getUsableSpace();
        spaceBadge.setText(total <= 0 ? "Storage unavailable" :
            String.format(Locale.getDefault(), "%.1f GB free", free / 1_000_000_000.0));
        spaceBadge.setTextColor(total > 0 && free < 1_000_000_000L ? AMBER : MUTED);
    }
    private void showSupport() {
        LinearLayout pane = column();
        pane.setPadding(dp(20), dp(12), dp(20), dp(8));
        pane.addView(text("Scan with your phone to open GitHub Issues.", 18, WHITE));
        ImageView code = new ImageView(this);
        code.setContentDescription("QR code for the Wi-Fi TV Drop support page");
        try {
            code.setImageBitmap(qrBitmap(SUPPORT));
            pane.addView(code, new LinearLayout.LayoutParams(dp(164), dp(164)));
        } catch (Exception ignored) { }
        pane.addView(text(SUPPORT, 15, MUTED));
        new AlertDialog.Builder(this).setTitle("Support").setView(pane)
            .setPositiveButton("Close", null).show();
    }
    private Bitmap qrBitmap(String s) throws Exception {
        int dim = 360;
        BitMatrix bits = new QRCodeWriter().encode(s, BarcodeFormat.QR_CODE, dim, dim);
        int[] pixels = new int[dim * dim];
        for (int y = 0; y < dim; y++) for (int x = 0; x < dim; x++)
            pixels[y * dim + x] = bits.get(x, y) ? Color.BLACK : Color.WHITE;
        return Bitmap.createBitmap(pixels, dim, dim, Bitmap.Config.ARGB_8888);
    }
    private void showFile(Uri uri, String mime) {
        String name = "Received file";
        long size = -1;
        try (Cursor c = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                if (!c.isNull(0)) name = c.getString(0);
                if (!c.isNull(1)) size = c.getLong(1);
            }
        } catch (RuntimeException ignored) { }
        String label = size >= 0 ? name + "  ·  " + fileSize(size) : name;
        empty.setVisibility(View.GONE);
        Button entry = button(label);
        entry.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        entry.setSingleLine(true); entry.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        entry.setContentDescription("Open " + label);
        entry.setOnClickListener(v -> open(uri, mime));
        entry.setId(View.generateViewId());
        entry.setNextFocusLeftId(restart.getId());
        restart.setNextFocusRightId(entry.getId());
        LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(-1, dp(48));
        slot.bottomMargin = dp(6);
        uploads.addView(entry, 0, slot);
    }
    static String fileSize(long bytes) {
        if (bytes >= 1_000_000) return String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0);
        if (bytes >= 1000) return String.format(Locale.US, "%.1f KB", bytes / 1000.0);
        return bytes + " B";
    }
    private void open(Uri uri,String mime) {
        Intent intent = new Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(intent); }
        catch (ActivityNotFoundException e) { Toast.makeText(this, "Saved on TV. No installed app can open this file type.", Toast.LENGTH_LONG).show(); }
    }
    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this); layout.setOrientation(LinearLayout.VERTICAL); return layout;
    }
    private LinearLayout card() {
        LinearLayout pane = column();
        pane.setPadding(dp(16), dp(12), dp(16), dp(12));
        pane.setBackground(shape(PANEL));
        return pane;
    }
    private GradientDrawable shape(int fill) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill); d.setCornerRadius(dp(12)); return d;
    }
    private Button button(String label) {
        Button b = new Button(this);
        b.setAllCaps(false); b.setText(label); b.setTextSize(16);
        b.setPadding(dp(14), 0, dp(14), 0);
        b.setStateListAnimator(null);
        int[] disabled = {-android.R.attr.state_enabled};
        int[] focus = {android.R.attr.state_focused};
        int[] any = {};
        StateListDrawable colors = new StateListDrawable();
        colors.addState(disabled, shape(0xff20334b));
        colors.addState(focus, shape(TEAL));
        colors.addState(any, shape(0xff293e59));
        b.setBackground(colors);
        b.setTextColor(new ColorStateList(new int[][]{disabled, focus, any}, new int[]{MUTED, INK, WHITE}));
        return b;
    }
    private TextView bold(String value, int sp, int color) {
        TextView view = text(value, sp, color);
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); return view;
    }
    private TextView text(String value, int sp, int color) {
        TextView v = new TextView(this);
        v.setText(value); v.setTextSize(sp); v.setTextColor(color); return v;
    }
    private int dp(int size) { return Math.round(size * getResources().getDisplayMetrics().density); }
}
