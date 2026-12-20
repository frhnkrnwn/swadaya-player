package com.swadaya.player.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.swadaya.player.data.AppPrefs;
import com.swadaya.player.data.PlaylistRepository;
import com.swadaya.player.model.Channel;
import com.swadaya.player.model.EpgProgram;
import com.swadaya.player.model.EpgSchedule;
import com.swadaya.player.model.PlaylistMeta;
import com.swadaya.player.net.QrCodeGenerator;
import com.swadaya.player.net.QrLanServer;
import com.swadaya.player.security.PinManager;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

public final class SwadayaDialogs {

    public interface UrlSubmitCallback {
        void onSubmit(String name, String playlistUrl, String epgUrl);
    }

    public interface QrSubmitCallback {
        void onReceived(String name, String playlistUrl, String epgUrl, String directM3uText);
    }

    public interface LocalPathCallback {
        void onOpenSystemPicker();

        void onLoadPath(String path, String customName);
    }

    public interface PlaylistManagerHost {
        void onRequestAddQr();

        void onRequestAddUrl();

        void onRequestOpenFile();

        void onRequestLoadSample();

        void onActivePlaylistUpdated(PlaylistRepository.ActivePlaylistData data);

        void onAllPlaylistsDeleted();

        void onShowStatus(String message);
    }

    public interface ChannelOptionListener {
        void onPlay();

        void onToggleFavorite();

        void onShowEpgGuide();

        void onToggleCategoryLock();
    }

    public interface ChoiceCallback {
        void onChosen(int index);
    }

    private SwadayaDialogs() {
    }

    private static Dialog createBaseDialog(Activity activity, View contentCard, float widthFraction) {
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(contentCard);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            DisplayMetrics dm = activity.getResources().getDisplayMetrics();
            int targetW = Math.min(ThemeManager.dp(activity, 760f), Math.round(dm.widthPixels * widthFraction));
            window.setLayout(targetW, ViewGroup.LayoutParams.WRAP_CONTENT);
            window.setDimAmount(0.76f);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        return dialog;
    }

    private static LinearLayout createModalCard(Context ctx) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClipChildren(false);
        card.setClipToPadding(false);
        int pad = ThemeManager.dp(ctx, 24f);
        card.setPadding(pad, ThemeManager.dp(ctx, 22f), pad, ThemeManager.dp(ctx, 22f));
        card.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.COLOR_SURFACE,
                ThemeManager.COLOR_BORDER,
                ThemeManager.dp(ctx, 1.5f),
                ThemeManager.dp(ctx, 20f)));
        return card;
    }

    public static TextView createActionButton(Context ctx, String label, boolean primary) {
        TextView btn = new TextView(ctx);
        btn.setText(label);
        btn.setGravity(Gravity.CENTER);
        btn.setSingleLine(true);
        btn.setEllipsize(TextUtils.TruncateAt.END);
        btn.setIncludeFontPadding(false);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(primary ? ThemeManager.COLOR_TEXT_ON_ACCENT : ThemeManager.COLOR_TEXT_PRIMARY);
        btn.setBackground(primary
                ? ThemeManager.createPrimaryButtonDrawable(ctx, 12f)
                : ThemeManager.createSecondaryButtonDrawable(ctx, 12f));
        btn.setPadding(
                ThemeManager.dp(ctx, 18f),
                ThemeManager.dp(ctx, 11f),
                ThemeManager.dp(ctx, 18f),
                ThemeManager.dp(ctx, 11f));
        btn.setContentDescription(label);
        ThemeManager.attachTvFocusScale(btn, 1.035f);
        return btn;
    }

    private static EditText createStyledInput(Context ctx, String hint, int inputType) {
        EditText input = new EditText(ctx);
        input.setHint(hint);
        input.setHintTextColor(ThemeManager.COLOR_TEXT_MUTED);
        input.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        input.setSingleLine(true);
        input.setInputType(inputType);
        input.setBackground(ThemeManager.createInputDrawable(ctx, 12f));
        int pH = ThemeManager.dp(ctx, 14f);
        int pV = ThemeManager.dp(ctx, 11f);
        input.setPadding(pH, pV, pH, pV);
        return input;
    }

    private static TextView createLabel(Context ctx, String text, float topMarginDp) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(ThemeManager.COLOR_TEXT_SECONDARY);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = ThemeManager.dp(ctx, topMarginDp);
        lp.bottomMargin = ThemeManager.dp(ctx, 5f);
        tv.setLayoutParams(lp);
        return tv;
    }

    // --- 1. Add Playlist via URL ---

    public static void showAddUrlDialog(final Activity activity, final UrlSubmitCallback callback) {
        if (activity.isFinishing()) {
            return;
        }
        LinearLayout card = createModalCard(activity);

        TextView title = new TextView(activity);
        title.setText("Tambah Playlist via URL");
        title.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);

        TextView sub = new TextView(activity);
        sub.setText("Tempel tautan daftar putar M3U atau M3U8 milik Anda sendiri (mendukung http dan https).");
        sub.setTextColor(ThemeManager.COLOR_TEXT_MUTED);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = ThemeManager.dp(activity, 4f);
        sub.setLayoutParams(subLp);
        card.addView(sub);

        card.addView(createLabel(activity, "Nama Playlist (Opsional)", 14f));
        final EditText nameInput = createStyledInput(
                activity, "Contoh: Saluran Keluarga", InputType.TYPE_CLASS_TEXT);
        card.addView(nameInput);

        card.addView(createLabel(activity, "URL Playlist M3U / M3U8", 12f));
        final EditText urlInput = createStyledInput(
                activity, "https://contoh.id/playlist.m3u8", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        card.addView(urlInput);

        card.addView(createLabel(activity, "URL Panduan Acara XMLTV (Opsional)", 12f));
        final EditText epgInput = createStyledInput(
                activity, "https://contoh.id/epg.xml.gz (kosongkan untuk deteksi otomatis)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        card.addView(epgInput);

        final TextView errorView = new TextView(activity);
        errorView.setTextColor(ThemeManager.COLOR_DANGER);
        errorView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        errorView.setVisibility(View.GONE);
        LinearLayout.LayoutParams errLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        errLp.topMargin = ThemeManager.dp(activity, 10f);
        errorView.setLayoutParams(errLp);
        card.addView(errorView);

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        actions.setClipChildren(false);
        actions.setClipToPadding(false);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actLp.topMargin = ThemeManager.dp(activity, 18f);
        actions.setLayoutParams(actLp);

        TextView cancelBtn = createActionButton(activity, "Batal", false);
        TextView saveBtn = createActionButton(activity, "Simpan & Muat", true);
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        saveLp.leftMargin = ThemeManager.dp(activity, 12f);
        saveBtn.setLayoutParams(saveLp);

        actions.addView(cancelBtn);
        actions.addView(saveBtn);
        card.addView(actions);

        final Dialog dialog = createBaseDialog(activity, card, 0.72f);
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        saveBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String u = urlInput.getText().toString().trim();
                if (!u.startsWith("http://") && !u.startsWith("https://")) {
                    errorView.setText("URL harus diawali http:// atau https://");
                    errorView.setVisibility(View.VISIBLE);
                    urlInput.requestFocus();
                    return;
                }
                String epg = epgInput.getText().toString().trim();
                if (!epg.isEmpty() && !epg.startsWith("http://") && !epg.startsWith("https://")) {
                    errorView.setText("URL EPG XMLTV harus kosong atau diawali http:// / https://");
                    errorView.setVisibility(View.VISIBLE);
                    epgInput.requestFocus();
                    return;
                }
                dialog.dismiss();
                if (callback != null) {
                    callback.onSubmit(nameInput.getText().toString().trim(), u, epg);
                }
            }
        });

        dialog.show();
        urlInput.requestFocus();
    }

    // --- 2. Add Playlist via QR from Phone ---

    public static Dialog showQrPhoneDialog(final Activity activity, final QrSubmitCallback callback) {
        if (activity.isFinishing()) {
            return null;
        }
        LinearLayout card = createModalCard(activity);

        TextView title = new TextView(activity);
        title.setText("Tambah Playlist via QR dari HP");
        title.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);

        LinearLayout contentRow = new LinearLayout(activity);
        contentRow.setOrientation(LinearLayout.HORIZONTAL);
        contentRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = ThemeManager.dp(activity, 16f);
        contentRow.setLayoutParams(rowLp);

        // QR Frame
        int qrBoxSize = ThemeManager.dp(activity, 200f);
        FrameLayout qrFrame = new FrameLayout(activity);
        LinearLayout.LayoutParams qrLp = new LinearLayout.LayoutParams(qrBoxSize, qrBoxSize);
        qrLp.rightMargin = ThemeManager.dp(activity, 22f);
        qrFrame.setLayoutParams(qrLp);
        int qrPad = ThemeManager.dp(activity, 10f);
        qrFrame.setPadding(qrPad, qrPad, qrPad, qrPad);
        qrFrame.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.COLOR_TEXT_PRIMARY,
                ThemeManager.getAccentColor(activity),
                ThemeManager.dp(activity, 3f),
                ThemeManager.dp(activity, 16f)));

        ImageView qrImage = new ImageView(activity);
        qrImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qrImage.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        qrFrame.addView(qrImage);

        // Instructions column
        LinearLayout stepsCol = new LinearLayout(activity);
        stepsCol.setOrientation(LinearLayout.VERTICAL);
        stepsCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView stepText = new TextView(activity);
        stepText.setTextColor(ThemeManager.COLOR_TEXT_SECONDARY);
        stepText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        stepText.setLineSpacing(ThemeManager.dp(activity, 3f), 1.0f);
        stepText.setText("1. Pastikan ponsel dan TV terhubung ke Wi-Fi yang sama.\n"
                + "2. Pindai kode QR di samping menggunakan kamera ponsel atau buka alamat di bawah ini pada peramban HP.\n"
                + "3. Tempel URL M3U (atau teks M3U) lalu ketuk Kirim.");
        stepsCol.addView(stepText);

        TextView urlPill = new TextView(activity);
        urlPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        urlPill.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        urlPill.setTextColor(ThemeManager.getAccentColor(activity));
        int pH = ThemeManager.dp(activity, 14f);
        int pV = ThemeManager.dp(activity, 10f);
        urlPill.setPadding(pH, pV, pH, pV);
        urlPill.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.COLOR_BG_DEEP,
                ThemeManager.COLOR_BORDER,
                ThemeManager.dp(activity, 1.5f),
                ThemeManager.dp(activity, 10f)));
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pillLp.topMargin = ThemeManager.dp(activity, 14f);
        urlPill.setLayoutParams(pillLp);
        stepsCol.addView(urlPill);

        final TextView statusText = new TextView(activity);
        statusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        statusText.setTextColor(ThemeManager.COLOR_SUCCESS);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stLp.topMargin = ThemeManager.dp(activity, 10f);
        statusText.setLayoutParams(stLp);
        stepsCol.addView(statusText);

        contentRow.addView(qrFrame);
        contentRow.addView(stepsCol);
        card.addView(contentRow);

        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END);
        footer.setClipChildren(false);
        footer.setClipToPadding(false);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.topMargin = ThemeManager.dp(activity, 18f);
        footer.setLayoutParams(fLp);

        TextView closeBtn = createActionButton(activity, "Tutup", false);
        footer.addView(closeBtn);
        card.addView(footer);

        final Dialog dialog = createBaseDialog(activity, card, 0.76f);

        final QrLanServer[] serverHolder = new QrLanServer[1];
        QrLanServer server = new QrLanServer(new QrLanServer.SubmissionListener() {
            @Override
            public void onPlaylistSubmitted(String name, String playlistUrl, String epgUrl, String directM3uText) {
                statusText.setText("Playlist diterima dari ponsel! Memuat saluran...");
                dialog.dismiss();
                if (callback != null) {
                    callback.onReceived(name, playlistUrl, epgUrl, directM3uText);
                }
            }
        });
        serverHolder[0] = server;

        try {
            String lanUrl = server.start();
            urlPill.setText(lanUrl);
            statusText.setText("● Server lokal aktif — menunggu kiriman dari ponsel...");
            Bitmap qrBitmap = QrCodeGenerator.generate(
                    lanUrl,
                    360,
                    ThemeManager.COLOR_BG_DEEP,
                    ThemeManager.COLOR_TEXT_PRIMARY);
            if (qrBitmap != null) {
                qrImage.setImageBitmap(qrBitmap);
                qrImage.setContentDescription("Kode QR menuju " + lanUrl);
            }
        } catch (Exception e) {
            urlPill.setText("Gagal membuka port lokal");
            statusText.setTextColor(ThemeManager.COLOR_DANGER);
            statusText.setText("Tidak dapat memulai server LAN: " + e.getMessage());
        }

        closeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });

        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                if (serverHolder[0] != null) {
                    serverHolder[0].stop();
                }
            }
        });

        dialog.show();
        closeBtn.requestFocus();
        return dialog;
    }

    // --- 3. Local File Dialog (System Picker + Direct Path Option for TV boxes) ---

    public static void showOpenFileDialog(
            final Activity activity,
            final boolean systemPickerAvailable,
            final LocalPathCallback callback) {
        if (activity.isFinishing()) {
            return;
        }
        LinearLayout card = createModalCard(activity);

        TextView title = new TextView(activity);
        title.setText("Buka Berkas Playlist M3U");
        title.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);

        TextView sub = new TextView(activity);
        sub.setText(systemPickerAvailable
                ? "Pilih berkas .m3u atau .m3u8 dari penyimpanan TV / USB melalui pemilih berkas sistem, atau ketik alamat berkas lokal secara langsung."
                : "Perangkat TV ini tidak memiliki aplikasi pemilih dokumen bawaan. Masukkan lokasi berkas .m3u di penyimpanan lokal atau gunakan fitur Tambah via QR HP.");
        sub.setTextColor(ThemeManager.COLOR_TEXT_MUTED);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = ThemeManager.dp(activity, 6f);
        sub.setLayoutParams(subLp);
        card.addView(sub);

        TextView pickerBtn = null;
        if (systemPickerAvailable) {
            pickerBtn = createActionButton(activity, "Pilih Berkas melalui Penyimpanan Sistem", true);
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pLp.topMargin = ThemeManager.dp(activity, 16f);
            pickerBtn.setLayoutParams(pLp);
            card.addView(pickerBtn);
        }

        card.addView(createLabel(activity, "Atau Lokasi Berkas Lokal Langsung", 16f));
        final EditText pathInput = createStyledInput(
                activity, "/sdcard/Download/playlist.m3u", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        card.addView(pathInput);

        final TextView errView = new TextView(activity);
        errView.setTextColor(ThemeManager.COLOR_DANGER);
        errView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        errView.setVisibility(View.GONE);
        LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        eLp.topMargin = ThemeManager.dp(activity, 8f);
        errView.setLayoutParams(eLp);
        card.addView(errView);

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        actions.setClipChildren(false);
        actions.setClipToPadding(false);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aLp.topMargin = ThemeManager.dp(activity, 18f);
        actions.setLayoutParams(aLp);

        TextView cancelBtn = createActionButton(activity, "Batal", false);
        TextView loadPathBtn = createActionButton(activity, "Muat Lokasi Berkas", !systemPickerAvailable);
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lLp.leftMargin = ThemeManager.dp(activity, 12f);
        loadPathBtn.setLayoutParams(lLp);

        actions.addView(cancelBtn);
        actions.addView(loadPathBtn);
        card.addView(actions);

        final Dialog dialog = createBaseDialog(activity, card, 0.70f);
        if (pickerBtn != null) {
            pickerBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    if (callback != null) {
                        callback.onOpenSystemPicker();
                    }
                }
            });
        }
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        loadPathBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String p = pathInput.getText().toString().trim();
                if (p.isEmpty()) {
                    errView.setText("Masukkan lokasi berkas terlebih dahulu.");
                    errView.setVisibility(View.VISIBLE);
                    pathInput.requestFocus();
                    return;
                }
                dialog.dismiss();
                if (callback != null) {
                    callback.onLoadPath(p, "");
                }
            }
        });

        dialog.show();
        if (pickerBtn != null) {
            pickerBtn.requestFocus();
        } else {
            pathInput.requestFocus();
        }
    }

    // --- 4. Playlist Manager Modal ---

    public static void showPlaylistManagerDialog(
            final Activity activity,
            final PlaylistRepository repo,
            final PlaylistManagerHost host) {
        if (activity.isFinishing()) {
            return;
        }
        LinearLayout card = createModalCard(activity);

        TextView title = new TextView(activity);
        title.setText("Kelola Daftar Putar (Playlist)");
        title.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);

        TextView sub = new TextView(activity);
        sub.setText("Pilih playlist aktif, segarkan saluran, ubah nama/EPG, atau tambahkan playlist baru.");
        sub.setTextColor(ThemeManager.COLOR_TEXT_MUTED);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = ThemeManager.dp(activity, 4f);
        subLp.bottomMargin = ThemeManager.dp(activity, 12f);
        sub.setLayoutParams(subLp);
        card.addView(sub);

        ScrollView scroll = new ScrollView(activity);
        scroll.setClipToPadding(false);
        DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.min(ThemeManager.dp(activity, 250f), Math.round(dm.heightPixels * 0.44f)));
        scroll.setLayoutParams(scLp);

        LinearLayout listContainer = new LinearLayout(activity);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listContainer.setClipChildren(false);
        listContainer.setClipToPadding(false);
        int padS = ThemeManager.dp(activity, 4f);
        listContainer.setPadding(padS, padS, padS, padS);
        scroll.addView(listContainer);
        card.addView(scroll);

        final Dialog dialog = createBaseDialog(activity, card, 0.84f);

        List<PlaylistMeta> playlists = repo.getPrefs().getPlaylists();
        String activeId = repo.getPrefs().getActivePlaylistId();
        SimpleDateFormat fmt = new SimpleDateFormat("dd MMM HH:mm", new Locale("id", "ID"));
        View firstFocusTarget = null;

        if (playlists.isEmpty()) {
            TextView empty = new TextView(activity);
            empty.setText("Belum ada playlist tersimpan. Gunakan tombol tambah di bawah.");
            empty.setTextColor(ThemeManager.COLOR_TEXT_SECONDARY);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            empty.setPadding(0, ThemeManager.dp(activity, 20f), 0, ThemeManager.dp(activity, 20f));
            listContainer.addView(empty);
        } else {
            for (final PlaylistMeta item : playlists) {
                final boolean isActive = item.getId().equals(activeId);
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setClipChildren(false);
                row.setClipToPadding(false);
                int rPad = ThemeManager.dp(activity, 12f);
                row.setPadding(rPad, ThemeManager.dp(activity, 10f), rPad, ThemeManager.dp(activity, 10f));
                row.setBackground(ThemeManager.createRoundedRect(
                        isActive ? ThemeManager.withAlpha(ThemeManager.getAccentColor(activity), 26) : ThemeManager.COLOR_BG_DEEP,
                        isActive ? ThemeManager.getAccentColor(activity) : ThemeManager.COLOR_BORDER_SUBTLE,
                        ThemeManager.dp(activity, 1.5f),
                        ThemeManager.dp(activity, 12f)));
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rLp.bottomMargin = ThemeManager.dp(activity, 8f);
                row.setLayoutParams(rLp);

                LinearLayout infoCol = new LinearLayout(activity);
                infoCol.setOrientation(LinearLayout.VERTICAL);
                infoCol.setLayoutParams(new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView nameTv = new TextView(activity);
                nameTv.setText((isActive ? "● [AKTIF] " : "") + item.getName());
                nameTv.setTextColor(isActive ? ThemeManager.getAccentColor(activity) : ThemeManager.COLOR_TEXT_PRIMARY);
                nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
                nameTv.setTypeface(Typeface.DEFAULT_BOLD);
                nameTv.setSingleLine(true);
                nameTv.setEllipsize(TextUtils.TruncateAt.END);
                infoCol.addView(nameTv);

                String updatedStr = item.getLastUpdatedMs() > 0
                        ? " • Diperbarui " + fmt.format(new Date(item.getLastUpdatedMs()))
                        : "";
                TextView metaTv = new TextView(activity);
                metaTv.setText(item.getSourceBadgeLabel() + " • " + item.getChannelCount() + " saluran" + updatedStr);
                metaTv.setTextColor(ThemeManager.COLOR_TEXT_MUTED);
                metaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                metaTv.setSingleLine(true);
                metaTv.setEllipsize(TextUtils.TruncateAt.END);
                infoCol.addView(metaTv);

                row.addView(infoCol);

                if (!isActive) {
                    TextView useBtn = createCompactActionButton(activity, "Aktifkan", true);
                    useBtn.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            dialog.dismiss();
                            repo.setActivePlaylist(item.getId(), new PlaylistRepository.Callback<PlaylistRepository.ActivePlaylistData>() {
                                @Override
                                public void onSuccess(PlaylistRepository.ActivePlaylistData result) {
                                    if (host != null && result != null) {
                                        host.onActivePlaylistUpdated(result);
                                    }
                                }

                                @Override
                                public void onError(String messageId) {
                                    if (host != null) {
                                        host.onShowStatus(messageId);
                                    }
                                }
                            });
                        }
                    });
                    row.addView(useBtn);
                    if (firstFocusTarget == null) {
                        firstFocusTarget = useBtn;
                    }
                }

                TextView refreshBtn = createCompactActionButton(activity, "Segarkan", false);
                refreshBtn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                        if (host != null) {
                            host.onShowStatus("Menyegarkan " + item.getName() + "...");
                        }
                        repo.refreshPlaylist(item, new PlaylistRepository.Callback<PlaylistRepository.ActivePlaylistData>() {
                            @Override
                            public void onSuccess(PlaylistRepository.ActivePlaylistData result) {
                                if (host != null && result != null) {
                                    if (result.meta.getId().equals(repo.getPrefs().getActivePlaylistId())) {
                                        host.onActivePlaylistUpdated(result);
                                    }
                                    host.onShowStatus("Playlist \"" + result.meta.getName() + "\" berhasil disegarkan.");
                                }
                            }

                            @Override
                            public void onError(String messageId) {
                                if (host != null) {
                                    host.onShowStatus(messageId);
                                }
                            }
                        });
                    }
                });
                row.addView(refreshBtn);
                if (firstFocusTarget == null) {
                    firstFocusTarget = refreshBtn;
                }

                TextView editBtn = createCompactActionButton(activity, "Ubah", false);
                editBtn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                        showEditPlaylistDialog(activity, item, new UrlSubmitCallback() {
                            @Override
                            public void onSubmit(String newName, String ignoredUrl, String newEpgUrl) {
                                repo.updatePlaylistNameAndEpg(item, newName, newEpgUrl);
                                repo.loadActivePlaylist(false, new PlaylistRepository.Callback<PlaylistRepository.ActivePlaylistData>() {
                                    @Override
                                    public void onSuccess(PlaylistRepository.ActivePlaylistData result) {
                                        if (host != null && result != null) {
                                            host.onActivePlaylistUpdated(result);
                                            host.onShowStatus("Pengaturan playlist disimpan.");
                                        }
                                    }

                                    @Override
                                    public void onError(String messageId) {
                                    }
                                });
                            }
                        });
                    }
                });
                row.addView(editBtn);

                TextView delBtn = createCompactActionButton(activity, "Hapus", false);
                delBtn.setTextColor(ThemeManager.COLOR_DANGER);
                delBtn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                        repo.deletePlaylist(item.getId());
                        if (repo.getPrefs().getPlaylists().isEmpty()) {
                            if (host != null) {
                                host.onAllPlaylistsDeleted();
                            }
                        } else {
                            repo.loadActivePlaylist(false, new PlaylistRepository.Callback<PlaylistRepository.ActivePlaylistData>() {
                                @Override
                                public void onSuccess(PlaylistRepository.ActivePlaylistData result) {
                                    if (host != null) {
                                        if (result != null) {
                                            host.onActivePlaylistUpdated(result);
                                        } else {
                                            host.onAllPlaylistsDeleted();
                                        }
                                    }
                                }

                                @Override
                                public void onError(String messageId) {
                                    if (host != null) {
                                        host.onShowStatus(messageId);
                                    }
                                }
                            });
                        }
                    }
                });
                row.addView(delBtn);

                listContainer.addView(row);
            }
        }

        // Bottom add bar
        HorizontalScrollView addScroll = new HorizontalScrollView(activity);
        addScroll.setHorizontalScrollBarEnabled(false);
        addScroll.setClipToPadding(false);
        addScroll.setClipChildren(false);
        LinearLayout.LayoutParams asLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        asLp.topMargin = ThemeManager.dp(activity, 14f);
        addScroll.setLayoutParams(asLp);

        LinearLayout addRow = new LinearLayout(activity);
        addRow.setOrientation(LinearLayout.HORIZONTAL);
        addRow.setClipChildren(false);
        addRow.setClipToPadding(false);
        int p4 = ThemeManager.dp(activity, 4f);
        addRow.setPadding(p4, p4, p4, p4);

        TextView addQrBtn = createActionButton(activity, "+ QR HP", true);
        TextView addUrlBtn = createActionButton(activity, "+ URL", false);
        TextView addFileBtn = createActionButton(activity, "+ Berkas", false);
        TextView addSampleBtn = createActionButton(activity, "+ Contoh Legal", false);
        TextView closeBtn = createActionButton(activity, "Tutup", false);

        addLeftMargin(activity, addUrlBtn, 8f);
        addLeftMargin(activity, addFileBtn, 8f);
        addLeftMargin(activity, addSampleBtn, 8f);
        addLeftMargin(activity, closeBtn, 16f);

        addRow.addView(addQrBtn);
        addRow.addView(addUrlBtn);
        addRow.addView(addFileBtn);
        addRow.addView(addSampleBtn);
        addRow.addView(closeBtn);
        addScroll.addView(addRow);
        card.addView(addScroll);

        addQrBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                if (host != null) {
                    host.onRequestAddQr();
                }
            }
        });
        addUrlBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                if (host != null) {
                    host.onRequestAddUrl();
                }
            }
        });
        addFileBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                if (host != null) {
                    host.onRequestOpenFile();
                }
            }
        });
        addSampleBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                if (host != null) {
                    host.onRequestLoadSample();
                }
            }
        });
        closeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });

        dialog.show();
        if (firstFocusTarget != null) {
            firstFocusTarget.requestFocus();
        } else {
            addQrBtn.requestFocus();
        }
    }

    public static void showEditPlaylistDialog(
            final Activity activity,
            final PlaylistMeta target,
            final UrlSubmitCallback callback) {
        if (activity.isFinishing() || target == null) {
            return;
        }
        LinearLayout card = createModalCard(activity);

        TextView title = new TextView(activity);
        title.setText("Ubah Nama & EPG Playlist");
        title.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);

        card.addView(createLabel(activity, "Nama Playlist", 14f));
        final EditText nameInput = createStyledInput(activity, "Nama Playlist", InputType.TYPE_CLASS_TEXT);
        nameInput.setText(target.getName());
        card.addView(nameInput);

        card.addView(createLabel(activity, "URL EPG XMLTV Kustom (Opsional)", 12f));
        String hint = target.getDetectedEpgUrl().isEmpty()
                ? "https://contoh.id/epg.xml.gz"
                : "Terdeteksi otomatis: " + target.getDetectedEpgUrl();
        final EditText epgInput = createStyledInput(
                activity, hint, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        epgInput.setText(target.getCustomEpgUrl());
        card.addView(epgInput);

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        actions.setClipChildren(false);
        actions.setClipToPadding(false);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aLp.topMargin = ThemeManager.dp(activity, 18f);
        actions.setLayoutParams(aLp);

        TextView cancelBtn = createActionButton(activity, "Batal", false);
        TextView saveBtn = createActionButton(activity, "Simpan Perubahan", true);
        addLeftMargin(activity, saveBtn, 12f);
        actions.addView(cancelBtn);
        actions.addView(saveBtn);
        card.addView(actions);

        final Dialog dialog = createBaseDialog(activity, card, 0.68f);
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        saveBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                if (callback != null) {
                    callback.onSubmit(
                            nameInput.getText().toString().trim(),
                            target.getSourceUri(),
                            epgInput.getText().toString().trim());
                }
            }
        });

        dialog.show();
        nameInput.requestFocus();
    }

    // --- 5. Parental PIN Dialogs (D-pad On-Screen Keypad + Remote Digit Keys!) ---

    public interface PinInputCallback {
        boolean onPinEntered(String fourDigitPin, TextView errorLabel);
    }

    public static void showPinPadDialog(
            final Activity activity,
            String heading,
            String subtitle,
            final PinInputCallback callback) {
        if (activity.isFinishing()) {
            return;
        }
        LinearLayout card = createModalCard(activity);

        TextView title = new TextView(activity);
        title.setText(heading);
        title.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);

        TextView sub = new TextView(activity);
        sub.setText(subtitle);
        sub.setTextColor(ThemeManager.COLOR_TEXT_MUTED);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = ThemeManager.dp(activity, 4f);
        card.addView(sub);

        final StringBuilder pinBuffer = new StringBuilder(4);
        final TextView dotsView = new TextView(activity);
        dotsView.setGravity(Gravity.CENTER);
        dotsView.setText("○   ○   ○   ○");
        dotsView.setTextColor(ThemeManager.getAccentColor(activity));
        dotsView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f);
        dotsView.setTypeface(Typeface.DEFAULT_BOLD);
        dotsView.setPadding(0, ThemeManager.dp(activity, 14f), 0, ThemeManager.dp(activity, 14f));
        dotsView.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.COLOR_BG_DEEP,
                ThemeManager.COLOR_BORDER,
                ThemeManager.dp(activity, 1.5f),
                ThemeManager.dp(activity, 14f)));
        LinearLayout.LayoutParams dotsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dotsLp.topMargin = ThemeManager.dp(activity, 14f);
        dotsView.setLayoutParams(dotsLp);
        card.addView(dotsView);

        final TextView errorView = new TextView(activity);
        errorView.setGravity(Gravity.CENTER);
        errorView.setTextColor(ThemeManager.COLOR_DANGER);
        errorView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        errorView.setVisibility(View.GONE);
        LinearLayout.LayoutParams errLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        errLp.topMargin = ThemeManager.dp(activity, 8f);
        errorView.setLayoutParams(errLp);
        card.addView(errorView);

        final Dialog dialog = createBaseDialog(activity, card, 0.56f);

        final Runnable refreshDots = new Runnable() {
            @Override
            public void run() {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < 4; i++) {
                    if (i > 0) {
                        sb.append("   ");
                    }
                    sb.append(i < pinBuffer.length() ? "●" : "○");
                }
                dotsView.setText(sb.toString());
                if (pinBuffer.length() == 4 && callback != null) {
                    String entered = pinBuffer.toString();
                    boolean close = callback.onPinEntered(entered, errorView);
                    if (close) {
                        dialog.dismiss();
                    } else {
                        pinBuffer.setLength(0);
                        dotsView.setText("○   ○   ○   ○");
                    }
                }
            }
        };

        // 2 rows of D-pad digit buttons: [1 2 3 4 5 6] and [7 8 9 0 Hapus Batal]
        String[][] rows = new String[][]{
                {"1", "2", "3", "4", "5", "6"},
                {"7", "8", "9", "0", "⌫", "Batal"}
        };
        View firstDigitBtn = null;
        for (String[] r : rows) {
            LinearLayout keypadRow = new LinearLayout(activity);
            keypadRow.setOrientation(LinearLayout.HORIZONTAL);
            keypadRow.setGravity(Gravity.CENTER);
            keypadRow.setClipChildren(false);
            keypadRow.setClipToPadding(false);
            LinearLayout.LayoutParams krLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            krLp.topMargin = ThemeManager.dp(activity, 10f);
            keypadRow.setLayoutParams(krLp);

            for (int i = 0; i < r.length; i++) {
                final String token = r[i];
                TextView keyBtn = createActionButton(activity, token, false);
                LinearLayout.LayoutParams kLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, "Batal".equals(token) ? 1.5f : 1f);
                if (i > 0) {
                    kLp.leftMargin = ThemeManager.dp(activity, 8f);
                }
                keyBtn.setLayoutParams(kLp);
                keyBtn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        errorView.setVisibility(View.GONE);
                        if ("Batal".equals(token)) {
                            dialog.dismiss();
                        } else if ("⌫".equals(token)) {
                            if (pinBuffer.length() > 0) {
                                pinBuffer.deleteCharAt(pinBuffer.length() - 1);
                                refreshDots.run();
                            }
                        } else if (pinBuffer.length() < 4) {
                            pinBuffer.append(token);
                            refreshDots.run();
                        }
                    }
                });
                keypadRow.addView(keyBtn);
                if (firstDigitBtn == null) {
                    firstDigitBtn = keyBtn;
                }
            }
            card.addView(keypadRow);
        }

        // Also support direct numeric keys 0-9 on TV remote
        dialog.setOnKeyListener(new DialogInterface.OnKeyListener() {
            @Override
            public boolean onKey(DialogInterface d, int keyCode, KeyEvent event) {
                if (event.getAction() != KeyEvent.ACTION_DOWN) {
                    return false;
                }
                if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) {
                    char digit = (char) ('0' + (keyCode - KeyEvent.KEYCODE_0));
                    errorView.setVisibility(View.GONE);
                    if (pinBuffer.length() < 4) {
                        pinBuffer.append(digit);
                        refreshDots.run();
                    }
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DEL && pinBuffer.length() > 0) {
                    pinBuffer.deleteCharAt(pinBuffer.length() - 1);
                    refreshDots.run();
                    return true;
                }
                return false;
            }
        });

        dialog.show();
        if (firstDigitBtn != null) {
            firstDigitBtn.requestFocus();
        }
    }

    public static void showUnlockSessionPinDialog(
            final Activity activity,
            final AppPrefs prefs,
            final Runnable onUnlocked) {
        showPinPadDialog(
                activity,
                "Masukkan PIN Kontrol Orang Tua",
                "Masukkan PIN 4 angka untuk menampilkan kategori terkunci selama sesi ini.",
                new PinInputCallback() {
                    @Override
                    public boolean onPinEntered(String fourDigitPin, TextView errorLabel) {
                        if (prefs.unlockSession(fourDigitPin)) {
                            if (onUnlocked != null) {
                                onUnlocked.run();
                            }
                            return true;
                        }
                        errorLabel.setText("PIN salah. Silakan coba lagi.");
                        errorLabel.setVisibility(View.VISIBLE);
                        return false;
                    }
                });
    }

    public static void showSetupNewPinDialog(
            final Activity activity,
            final AppPrefs prefs,
            final Runnable onSaved) {
        showPinPadDialog(
                activity,
                "Buat PIN Kontrol Orang Tua (4 Angka)",
                "PIN disimpan terenkripsi satu arah (SHA-256 + salt) dan menyembunyikan kategori dewasa serta kategori yang Anda kunci.",
                new PinInputCallback() {
                    @Override
                    public boolean onPinEntered(String fourDigitPin, TextView errorLabel) {
                        if (!PinManager.isValidPinFormat(fourDigitPin)) {
                            errorLabel.setText("PIN harus 4 angka.");
                            errorLabel.setVisibility(View.VISIBLE);
                            return false;
                        }
                        prefs.setNewPin(fourDigitPin);
                        if (onSaved != null) {
                            onSaved.run();
                        }
                        return true;
                    }
                });
    }

    // --- 6. Category Lock Checklist Modal ---

    public static void showCategoryLockChecklistDialog(
            final Activity activity,
            final AppPrefs prefs,
            final List<String> allGroups,
            final Runnable onUpdated) {
        if (activity.isFinishing()) {
            return;
        }
        LinearLayout card = createModalCard(activity);

        TextView title = new TextView(activity);
        title.setText("Kunci Kategori Secara Manual");
        title.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);

        TextView sub = new TextView(activity);
        sub.setText("Kategori yang dikunci serta kategori berkonten dewasa (18+, adult, xxx, dewasa) otomatis disembunyikan hingga PIN dimasukkan.");
        sub.setTextColor(ThemeManager.COLOR_TEXT_MUTED);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = ThemeManager.dp(activity, 4f);
        sLp.bottomMargin = ThemeManager.dp(activity, 12f);
        sub.setLayoutParams(sLp);
        card.addView(sub);

        final Set<String> workingSet = new LinkedHashSet<>(prefs.getLockedCategories());

        ScrollView scroll = new ScrollView(activity);
        DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.min(ThemeManager.dp(activity, 260f), Math.round(dm.heightPixels * 0.45f))));

        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setClipChildren(false);
        list.setClipToPadding(false);
        int p4 = ThemeManager.dp(activity, 4f);
        list.setPadding(p4, p4, p4, p4);
        scroll.addView(list);
        card.addView(scroll);

        View firstItem = null;
        if (allGroups == null || allGroups.isEmpty()) {
            TextView empty = new TextView(activity);
            empty.setText("Belum ada kategori pada playlist aktif.");
            empty.setTextColor(ThemeManager.COLOR_TEXT_SECONDARY);
            empty.setPadding(0, ThemeManager.dp(activity, 18f), 0, ThemeManager.dp(activity, 18f));
            list.addView(empty);
        } else {
            for (final String group : allGroups) {
                final TextView itemBtn = new TextView(activity);
                itemBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                itemBtn.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
                int padH = ThemeManager.dp(activity, 14f);
                int padV = ThemeManager.dp(activity, 11f);
                itemBtn.setPadding(padH, padV, padH, padV);
                itemBtn.setBackground(ThemeManager.createFocusableCardDrawable(activity, 11f, false));
                LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                iLp.bottomMargin = ThemeManager.dp(activity, 6f);
                itemBtn.setLayoutParams(iLp);
                ThemeManager.attachTvFocusScale(itemBtn, 1.02f);

                final Runnable updateRowLabel = new Runnable() {
                    @Override
                    public void run() {
                        boolean locked = workingSet.contains(group);
                        boolean autoAdult = PinManager.matchesAdultKeywords(group);
                        String state = locked ? "🔒 Terkunci Manual" : (autoAdult ? "🔒 Otomatis (Kata Kunci Dewasa)" : "○ Terbuka");
                        itemBtn.setText(group + "   —   " + state);
                    }
                };
                updateRowLabel.run();

                itemBtn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (workingSet.contains(group)) {
                            workingSet.remove(group);
                        } else {
                            workingSet.add(group);
                        }
                        updateRowLabel.run();
                    }
                });
                list.addView(itemBtn);
                if (firstItem == null) {
                    firstItem = itemBtn;
                }
            }
        }

        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END);
        footer.setClipChildren(false);
        footer.setClipToPadding(false);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.topMargin = ThemeManager.dp(activity, 14f);
        footer.setLayoutParams(fLp);

        TextView cancelBtn = createActionButton(activity, "Batal", false);
        TextView saveBtn = createActionButton(activity, "Simpan Kunci", true);
        addLeftMargin(activity, saveBtn, 12f);
        footer.addView(cancelBtn);
        footer.addView(saveBtn);
        card.addView(footer);

        final Dialog dialog = createBaseDialog(activity, card, 0.68f);
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        saveBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.setLockedCategories(workingSet);
                dialog.dismiss();
                if (onUpdated != null) {
                    onUpdated.run();
                }
            }
        });

        dialog.show();
        if (firstItem != null) {
            firstItem.requestFocus();
        } else {
            saveBtn.requestFocus();
        }
    }

    // --- 7. Full EPG Program Guide Dialog (Today's Schedule) ---

    public static void showProgramGuideDialog(
            final Activity activity,
            final Channel channel,
            final EpgSchedule schedule) {
        if (activity.isFinishing() || channel == null) {
            return;
        }
        LinearLayout card = createModalCard(activity);

        long nowMs = System.currentTimeMillis();
        SimpleDateFormat dateFmt = new SimpleDateFormat("EEEE, dd MMMM yyyy", new Locale("id", "ID"));
        SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());

        TextView title = new TextView(activity);
        title.setText("Panduan Acara: " + channel.getName());
        title.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(title);

        TextView dateSub = new TextView(activity);
        dateSub.setText("Jadwal Hari Ini • " + dateFmt.format(new Date(nowMs)) + " • Grup: " + channel.getGroup());
        dateSub.setTextColor(ThemeManager.COLOR_TEXT_MUTED);
        dateSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = ThemeManager.dp(activity, 4f);
        dLp.bottomMargin = ThemeManager.dp(activity, 14f);
        dateSub.setLayoutParams(dLp);
        card.addView(dateSub);

        final ScrollView scroll = new ScrollView(activity);
        DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.min(ThemeManager.dp(activity, 300f), Math.round(dm.heightPixels * 0.52f))));

        LinearLayout progList = new LinearLayout(activity);
        progList.setOrientation(LinearLayout.VERTICAL);
        progList.setClipChildren(false);
        progList.setClipToPadding(false);
        int p4 = ThemeManager.dp(activity, 4f);
        progList.setPadding(p4, p4, p4, p4);
        scroll.addView(progList);
        card.addView(scroll);

        List<EpgProgram> today = schedule != null
                ? schedule.getTodaySchedule(channel, nowMs, TimeZone.getDefault())
                : null;

        View airingRowView = null;
        if (today == null || today.isEmpty()) {
            TextView empty = new TextView(activity);
            empty.setText("Jadwal acara XMLTV belum tersedia untuk saluran ini"
                    + (channel.getTvgId().isEmpty() ? " (atribut tvg-id kosong pada M3U)." : " (tvg-id: " + channel.getTvgId() + ").")
                    + "\n\nAnda dapat mengatur atau memperbarui URL EPG XMLTV melalui menu Pengaturan → URL EPG XMLTV.");
            empty.setTextColor(ThemeManager.COLOR_TEXT_SECONDARY);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            empty.setLineSpacing(ThemeManager.dp(activity, 3f), 1f);
            empty.setPadding(0, ThemeManager.dp(activity, 18f), 0, ThemeManager.dp(activity, 18f));
            progList.addView(empty);
        } else {
            int accent = ThemeManager.getAccentColor(activity);
            for (EpgProgram p : today) {
                boolean airing = p.isAiringAt(nowMs);
                LinearLayout pCard = new LinearLayout(activity);
                pCard.setOrientation(LinearLayout.VERTICAL);
                int pad = ThemeManager.dp(activity, 12f);
                pCard.setPadding(pad, ThemeManager.dp(activity, 10f), pad, ThemeManager.dp(activity, 10f));
                pCard.setBackground(ThemeManager.createFocusableCardDrawable(activity, 12f, airing));
                LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                pLp.bottomMargin = ThemeManager.dp(activity, 8f);
                pCard.setLayoutParams(pLp);
                ThemeManager.attachTvFocusScale(pCard, 1.015f);

                String timeSpan = timeFmt.format(new Date(p.getStartMs()))
                        + " – "
                        + timeFmt.format(new Date(p.getEndMs()));

                TextView headerTv = new TextView(activity);
                headerTv.setText((airing ? "● SEDANG TAYANG   " : "") + timeSpan + "   •   " + p.getTitle());
                headerTv.setTextColor(airing ? accent : ThemeManager.COLOR_TEXT_PRIMARY);
                headerTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                headerTv.setTypeface(Typeface.DEFAULT_BOLD);
                pCard.addView(headerTv);

                if (!p.getDescription().isEmpty()) {
                    TextView descTv = new TextView(activity);
                    descTv.setText(p.getDescription());
                    descTv.setTextColor(ThemeManager.COLOR_TEXT_SECONDARY);
                    descTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                    descTv.setMaxLines(2);
                    descTv.setEllipsize(TextUtils.TruncateAt.END);
                    LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    descLp.topMargin = ThemeManager.dp(activity, 3f);
                    descTv.setLayoutParams(descLp);
                    pCard.addView(descTv);
                }

                progList.addView(pCard);
                if (airing && airingRowView == null) {
                    airingRowView = pCard;
                }
            }
        }

        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END);
        footer.setClipChildren(false);
        footer.setClipToPadding(false);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.topMargin = ThemeManager.dp(activity, 14f);
        footer.setLayoutParams(fLp);

        TextView closeBtn = createActionButton(activity, "Tutup Panduan", true);
        footer.addView(closeBtn);
        card.addView(footer);

        final Dialog dialog = createBaseDialog(activity, card, 0.78f);
        closeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });

        dialog.show();
        if (airingRowView != null) {
            final View target = airingRowView;
            scroll.post(new Runnable() {
                @Override
                public void run() {
                    scroll.smoothScrollTo(0, Math.max(0, target.getTop() - ThemeManager.dp(activity, 24f)));
                    target.requestFocus();
                }
            });
        } else {
            closeBtn.requestFocus();
        }
    }

    // --- 8. Channel Context Options Modal ---

    public static void showChannelOptionsDialog(
            final Activity activity,
            final Channel channel,
            boolean isFavorite,
            boolean isCategoryLocked,
            final ChannelOptionListener listener) {
        if (activity.isFinishing() || channel == null) {
            return;
        }
        String[] options = new String[]{
                "▶  Putar Saluran Sekarang",
                isFavorite ? "☆  Hapus dari Favorit" : "★  Tambah ke Favorit",
                "📅  Lihat Jadwal Acara Hari Ini (EPG)",
                isCategoryLocked
                        ? "🔓  Buka Kunci Kategori \"" + channel.getGroup() + "\""
                        : "🔒  Kunci Kategori \"" + channel.getGroup() + "\""
        };
        showSimpleChoiceDialog(
                activity,
                channel.getName(),
                "Saluran " + channel.getNumber() + " • Grup " + channel.getGroup(),
                java.util.Arrays.asList(options),
                -1,
                new ChoiceCallback() {
                    @Override
                    public void onChosen(int index) {
                        if (listener == null) {
                            return;
                        }
                        switch (index) {
                            case 0:
                                listener.onPlay();
                                break;
                            case 1:
                                listener.onToggleFavorite();
                                break;
                            case 2:
                                listener.onShowEpgGuide();
                                break;
                            case 3:
                                listener.onToggleCategoryLock();
                                break;
                            default:
                                break;
                        }
                    }
                });
    }

    // --- 9. Generic Single-Choice Modal ---

    public static void showSimpleChoiceDialog(
            final Activity activity,
            String heading,
            String subtitle,
            List<String> options,
            int selectedIndex,
            final ChoiceCallback callback) {
        if (activity.isFinishing() || options == null || options.isEmpty()) {
            return;
        }
        LinearLayout card = createModalCard(activity);

        TextView title = new TextView(activity);
        title.setText(heading);
        title.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = new TextView(activity);
            sub.setText(subtitle);
            sub.setTextColor(ThemeManager.COLOR_TEXT_MUTED);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.topMargin = ThemeManager.dp(activity, 4f);
            sub.setLayoutParams(sLp);
            card.addView(sub);
        }

        ScrollView scroll = new ScrollView(activity);
        DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        scLp.topMargin = ThemeManager.dp(activity, 14f);
        scroll.setLayoutParams(scLp);

        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setClipChildren(false);
        list.setClipToPadding(false);
        int p4 = ThemeManager.dp(activity, 4f);
        list.setPadding(p4, p4, p4, p4);
        scroll.addView(list);
        card.addView(scroll);

        final Dialog dialog = createBaseDialog(activity, card, 0.58f);
        View focusTarget = null;
        int accent = ThemeManager.getAccentColor(activity);

        for (int i = 0; i < options.size(); i++) {
            final int idx = i;
            boolean active = (i == selectedIndex);
            TextView row = new TextView(activity);
            row.setText((active ? "●  " : "") + options.get(i));
            row.setTextColor(active ? accent : ThemeManager.COLOR_TEXT_PRIMARY);
            row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            row.setTypeface(Typeface.DEFAULT, active ? Typeface.BOLD : Typeface.NORMAL);
            int padH = ThemeManager.dp(activity, 16f);
            int padV = ThemeManager.dp(activity, 12f);
            row.setPadding(padH, padV, padH, padV);
            row.setBackground(ThemeManager.createFocusableCardDrawable(activity, 12f, active));
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.bottomMargin = ThemeManager.dp(activity, 7f);
            row.setLayoutParams(rLp);
            ThemeManager.attachTvFocusScale(row, 1.025f);

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    if (callback != null) {
                        callback.onChosen(idx);
                    }
                }
            });
            list.addView(row);
            if (active || focusTarget == null) {
                focusTarget = row;
            }
        }

        if (options.size() > 6) {
            scroll.getLayoutParams().height = Math.min(ThemeManager.dp(activity, 280f), Math.round(dm.heightPixels * 0.48f));
        }

        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END);
        footer.setClipChildren(false);
        footer.setClipToPadding(false);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.topMargin = ThemeManager.dp(activity, 10f);
        footer.setLayoutParams(fLp);

        TextView closeBtn = createActionButton(activity, "Tutup", false);
        closeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        footer.addView(closeBtn);
        card.addView(footer);

        dialog.show();
        if (focusTarget != null) {
            focusTarget.requestFocus();
        }
    }

    // --- 10. Alert / Error / Retry Modal ---

    public static void showMessageDialog(
            final Activity activity,
            String heading,
            String message,
            String primaryButtonLabel,
            final Runnable onPrimary) {
        if (activity.isFinishing()) {
            return;
        }
        LinearLayout card = createModalCard(activity);

        TextView title = new TextView(activity);
        title.setText(heading);
        title.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);

        TextView body = new TextView(activity);
        body.setText(message);
        body.setTextColor(ThemeManager.COLOR_TEXT_SECONDARY);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        body.setLineSpacing(ThemeManager.dp(activity, 3f), 1.0f);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = ThemeManager.dp(activity, 10f);
        body.setLayoutParams(bLp);
        card.addView(body);

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        actions.setClipChildren(false);
        actions.setClipToPadding(false);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aLp.topMargin = ThemeManager.dp(activity, 18f);
        actions.setLayoutParams(aLp);

        final Dialog dialog = createBaseDialog(activity, card, 0.58f);

        TextView closeBtn = createActionButton(activity, onPrimary != null ? "Tutup" : "Mengerti", onPrimary == null);
        closeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        actions.addView(closeBtn);

        TextView primaryBtn = null;
        if (onPrimary != null && primaryButtonLabel != null && !primaryButtonLabel.isEmpty()) {
            primaryBtn = createActionButton(activity, primaryButtonLabel, true);
            addLeftMargin(activity, primaryBtn, 12f);
            primaryBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    onPrimary.run();
                }
            });
            actions.addView(primaryBtn);
        }

        card.addView(actions);
        dialog.show();
        if (primaryBtn != null) {
            primaryBtn.requestFocus();
        } else {
            closeBtn.requestFocus();
        }
    }

    private static TextView createCompactActionButton(Context ctx, String label, boolean primary) {
        TextView btn = createActionButton(ctx, label, primary);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        btn.setPadding(
                ThemeManager.dp(ctx, 12f),
                ThemeManager.dp(ctx, 8f),
                ThemeManager.dp(ctx, 12f),
                ThemeManager.dp(ctx, 8f));
        addLeftMargin(ctx, btn, 7f);
        return btn;
    }

    private static void addLeftMargin(Context ctx, View view, float marginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = ThemeManager.dp(ctx, marginDp);
        view.setLayoutParams(lp);
    }
}
