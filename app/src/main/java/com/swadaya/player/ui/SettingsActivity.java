package com.swadaya.player.ui;

import android.app.Activity;
import android.content.pm.PackageInfo;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.swadaya.player.data.AppPrefs;
import com.swadaya.player.data.EpgRepository;
import com.swadaya.player.data.PlaylistRepository;
import com.swadaya.player.model.Channel;
import com.swadaya.player.model.EpgSchedule;
import com.swadaya.player.model.PlaylistMeta;
import com.swadaya.player.security.PinManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class SettingsActivity extends Activity implements SwadayaDialogs.PlaylistManagerHost {

    private PlaylistRepository playlistRepo;
    private EpgRepository epgRepo;
    private AppPrefs prefs;

    private TextView headerAccentPill;
    private TextView backBtn;

    private final List<SettingRowHolder> rowHolders = new ArrayList<>();

    private static final class SettingRowHolder {
        final LinearLayout card;
        final TextView titleView;
        final TextView valueBadge;
        final TextView subtitleView;

        SettingRowHolder(LinearLayout card, TextView titleView, TextView valueBadge, TextView subtitleView) {
            this.card = card;
            this.titleView = titleView;
            this.valueBadge = valueBadge;
            this.subtitleView = subtitleView;
        }
    }

    private SettingRowHolder rowPlaylist;
    private SettingRowHolder rowEpg;
    private SettingRowHolder rowAutoRefresh;
    private SettingRowHolder rowPin;
    private SettingRowHolder rowCategoryLocks;
    private SettingRowHolder rowBuffer;
    private SettingRowHolder rowAccent;
    private SettingRowHolder rowAbout;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        playlistRepo = PlaylistRepository.getInstance(this);
        epgRepo = EpgRepository.getInstance(this);
        prefs = playlistRepo.getPrefs();

        buildUi();
        refreshValuesAndAccent();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ThemeManager.COLOR_BG);
        root.setClipChildren(false);
        root.setClipToPadding(false);
        int padH = ThemeManager.dp(this, 36f);
        int padV = ThemeManager.dp(this, 24f);
        root.setPadding(padH, padV, padH, padV);

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setClipChildren(false);
        header.setClipToPadding(false);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        headerAccentPill = new TextView(this);
        headerAccentPill.setText("SWADAYA PLAYER • KONFIGURASI TV");
        headerAccentPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        headerAccentPill.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(headerAccentPill);

        TextView heading = new TextView(this);
        heading.setText("Pengaturan");
        heading.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(heading);

        header.addView(titleCol);

        backBtn = SwadayaDialogs.createActionButton(this, "← Kembali ke Saluran", false);
        backBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        header.addView(backBtn);
        root.addView(header);

        // Settings list
        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scLp.topMargin = ThemeManager.dp(this, 18f);
        scroll.setLayoutParams(scLp);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setClipChildren(false);
        list.setClipToPadding(false);
        int p6 = ThemeManager.dp(this, 6f);
        list.setPadding(p6, p6, p6, ThemeManager.dp(this, 16f));

        rowPlaylist = addSettingRow(
                list,
                "Kelola Daftar Putar (Playlist)",
                "Tambah via URL, QR dari HP, berkas lokal, ubah nama, segarkan, atau hapus playlist.");
        rowPlaylist.card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SwadayaDialogs.showPlaylistManagerDialog(SettingsActivity.this, playlistRepo, SettingsActivity.this);
            }
        });

        rowEpg = addSettingRow(
                list,
                "Panduan Acara Elektronik (URL EPG XMLTV)",
                "Atur tautan XMLTV (.xml / .xml.gz) untuk playlist aktif atau segarkan tembolok jadwal.");
        rowEpg.card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openEpgConfigModal();
            }
        });

        rowAutoRefresh = addSettingRow(
                list,
                "Segarkan Playlist Otomatis Saat Aplikasi Dibuka",
                "Perbarui daftar saluran URL secara otomatis di latar belakang berdasarkan jadwal.");
        rowAutoRefresh.card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openAutoRefreshChoice();
            }
        });

        rowPin = addSettingRow(
                list,
                "PIN Kontrol Orang Tua (4 Angka)",
                "Sembunyikan saluran berkonten dewasa (adult, xxx, 18+, dewasa) dengan hash SHA-256 + salt.");
        rowPin.card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPinManagementChoice();
            }
        });

        rowCategoryLocks = addSettingRow(
                list,
                "Kunci Kategori Manual",
                "Pilih kategori tertentu pada playlist aktif agar ikut disembunyikan saat sesi terkunci.");
        rowCategoryLocks.card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openCategoryLocksFlow();
            }
        });

        rowBuffer = addSettingRow(
                list,
                "Ukuran Buffer Pemutar Video (ExoPlayer)",
                "Sesuaikan cadangan memori video antara kecepatan berpindah saluran dan kestabilan jaringan.");
        rowBuffer.card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openBufferChoice();
            }
        });

        rowAccent = addSettingRow(
                list,
                "Tema Warna Aksen",
                "Ubah warna sorotan fokus D-pad dan lencana antarmuka secara langsung (Warm Twilight).");
        rowAccent.card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openAccentThemeChoice();
            }
        });

        rowAbout = addSettingRow(
                list,
                "Tentang Swadaya Player & Penafian Hukum",
                "Informasi versi aplikasi dan ketentuan kepemilikan daftar putar pengguna.");
        rowAbout.card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAboutModal();
            }
        });

        scroll.addView(list);
        root.addView(scroll);
        setContentView(root);

        rowPlaylist.card.requestFocus();
    }

    private SettingRowHolder addSettingRow(LinearLayout parent, String titleText, String subText) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        int padH = ThemeManager.dp(this, 18f);
        int padV = ThemeManager.dp(this, 14f);
        card.setPadding(padH, padV, padH, padV);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = ThemeManager.dp(this, 10f);
        card.setLayoutParams(lp);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText(titleText);
        title.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        left.addView(title);

        TextView sub = new TextView(this);
        sub.setText(subText);
        sub.setTextColor(ThemeManager.COLOR_TEXT_MUTED);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = ThemeManager.dp(this, 3f);
        sub.setLayoutParams(sLp);
        left.addView(sub);

        TextView badge = new TextView(this);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setSingleLine(true);
        badge.setEllipsize(TextUtils.TruncateAt.END);
        badge.setMaxWidth(ThemeManager.dp(this, 240f));
        int bH = ThemeManager.dp(this, 12f);
        int bV = ThemeManager.dp(this, 6f);
        badge.setPadding(bH, bV, bH, bV);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.leftMargin = ThemeManager.dp(this, 14f);
        badge.setLayoutParams(bLp);

        card.addView(left);
        card.addView(badge);
        ThemeManager.attachTvFocusScale(card, 1.02f);
        parent.addView(card);

        SettingRowHolder holder = new SettingRowHolder(card, title, badge, sub);
        rowHolders.add(holder);
        return holder;
    }

    private void refreshValuesAndAccent() {
        int accent = ThemeManager.getAccentColor(this);
        headerAccentPill.setTextColor(accent);
        backBtn.setBackground(ThemeManager.createSecondaryButtonDrawable(this, 12f));

        for (SettingRowHolder h : rowHolders) {
            h.card.setBackground(ThemeManager.createFocusableCardDrawable(this, 14f, false));
            h.valueBadge.setTextColor(accent);
            h.valueBadge.setBackground(ThemeManager.createRoundedRect(
                    ThemeManager.withAlpha(accent, 34),
                    ThemeManager.withAlpha(accent, 110),
                    ThemeManager.dp(this, 1f),
                    ThemeManager.dp(this, 99f)));
        }

        List<PlaylistMeta> playlists = prefs.getPlaylists();
        PlaylistMeta active = prefs.getActivePlaylist();
        if (active == null) {
            rowPlaylist.valueBadge.setText("Belum ada");
            rowEpg.valueBadge.setText("Tidak ada playlist");
        } else {
            rowPlaylist.valueBadge.setText(active.getName() + " (" + playlists.size() + ")");
            String epgUrl = active.getEffectiveEpgUrl();
            if (active.isSample() && active.getCustomEpgUrl().isEmpty()) {
                rowEpg.valueBadge.setText("Contoh Bawaan");
            } else if (epgUrl.isEmpty()) {
                rowEpg.valueBadge.setText("Belum Diatur");
            } else if (!active.getCustomEpgUrl().isEmpty()) {
                rowEpg.valueBadge.setText("URL Kustom");
            } else {
                rowEpg.valueBadge.setText("Deteksi Otomatis");
            }
        }

        rowAutoRefresh.valueBadge.setText(prefs.getAutoRefreshLabel());

        if (!prefs.isPinConfigured()) {
            rowPin.valueBadge.setText("Belum Aktif");
        } else {
            rowPin.valueBadge.setText(PinManager.isSessionUnlocked() ? "Aktif (Sesi Terbuka)" : "Aktif (Terkunci)");
        }

        int lockedCount = prefs.getLockedCategories().size();
        rowCategoryLocks.valueBadge.setText(lockedCount == 0 ? "0 Kategori" : lockedCount + " Terkunci");

        rowBuffer.valueBadge.setText(prefs.getBufferModeLabel());
        rowAccent.valueBadge.setText(prefs.getAccentThemeLabel());
        rowAbout.valueBadge.setText("v" + getVersionName());
    }

    private void openEpgConfigModal() {
        final PlaylistMeta active = prefs.getActivePlaylist();
        if (active == null) {
            SwadayaDialogs.showMessageDialog(
                    this,
                    "Belum Ada Playlist Aktif",
                    "Tambahkan daftar putar M3U terlebih dahulu sebelum mengatur URL EPG XMLTV.",
                    null,
                    null);
            return;
        }

        List<String> actions = Arrays.asList(
                "Ubah URL EPG XMLTV untuk \"" + active.getName() + "\"",
                "Muat Ulang / Segarkan Jadwal EPG Sekarang",
                "Hapus URL EPG Kustom (Gunakan Deteksi #EXTM3U)");
        SwadayaDialogs.showSimpleChoiceDialog(
                this,
                "Pengaturan EPG XMLTV",
                active.getEffectiveEpgUrl().isEmpty()
                        ? "URL EPG aktif: (Belum diatur)"
                        : "URL EPG aktif: " + active.getEffectiveEpgUrl(),
                actions,
                -1,
                new SwadayaDialogs.ChoiceCallback() {
                    @Override
                    public void onChosen(int index) {
                        if (index == 0) {
                            SwadayaDialogs.showEditPlaylistDialog(SettingsActivity.this, active, new SwadayaDialogs.UrlSubmitCallback() {
                                @Override
                                public void onSubmit(String name, String playlistUrl, String epgUrl) {
                                    playlistRepo.updatePlaylistNameAndEpg(active, name, epgUrl);
                                    refreshValuesAndAccent();
                                    triggerEpgRefresh();
                                }
                            });
                        } else if (index == 1) {
                            triggerEpgRefresh();
                        } else if (index == 2) {
                            playlistRepo.updatePlaylistNameAndEpg(active, active.getName(), "");
                            refreshValuesAndAccent();
                            triggerEpgRefresh();
                        }
                    }
                });
    }

    private void triggerEpgRefresh() {
        PlaylistMeta active = prefs.getActivePlaylist();
        if (active == null) {
            return;
        }
        epgRepo.loadForPlaylist(active, true, new EpgRepository.Callback() {
            @Override
            public void onScheduleReady(EpgSchedule schedule, boolean fromNetwork) {
                SwadayaDialogs.showMessageDialog(
                        SettingsActivity.this,
                        "Jadwal EPG Diperbarui",
                        schedule.isEmpty()
                                ? "Tidak ada URL EPG yang diatur pada playlist ini."
                                : "Berhasil memuat " + schedule.getTotalProgramCount() + " jadwal acara untuk " + schedule.getChannelCount() + " saluran.",
                        null,
                        null);
            }

            @Override
            public void onError(String messageId) {
                SwadayaDialogs.showMessageDialog(
                        SettingsActivity.this,
                        "Gagal Memuat EPG",
                        messageId,
                        null,
                        null);
            }
        });
    }

    private void openAutoRefreshChoice() {
        final int[] hoursMap = new int[]{0, 6, 12, 24};
        List<String> labels = Arrays.asList(
                "Mati (Hanya segarkan secara manual)",
                "Setiap 6 Jam",
                "Setiap 12 Jam",
                "Setiap 24 Jam");
        int currentHours = prefs.getAutoRefreshHours();
        int sel = 0;
        for (int i = 0; i < hoursMap.length; i++) {
            if (hoursMap[i] == currentHours) {
                sel = i;
                break;
            }
        }
        SwadayaDialogs.showSimpleChoiceDialog(
                this,
                "Interval Segarkan Otomatis",
                "Diperiksa saat aplikasi dibuka untuk playlist bertipe URL.",
                labels,
                sel,
                new SwadayaDialogs.ChoiceCallback() {
                    @Override
                    public void onChosen(int index) {
                        prefs.setAutoRefreshHours(hoursMap[index]);
                        refreshValuesAndAccent();
                    }
                });
    }

    private void openPinManagementChoice() {
        if (!prefs.isPinConfigured()) {
            SwadayaDialogs.showSetupNewPinDialog(this, prefs, new Runnable() {
                @Override
                public void run() {
                    refreshValuesAndAccent();
                    SwadayaDialogs.showMessageDialog(
                            SettingsActivity.this,
                            "PIN Kontrol Orang Tua Aktif",
                            "Kategori berkonten dewasa serta kategori yang dikunci manual kini disembunyikan hingga PIN dimasukkan.",
                            null,
                            null);
                }
            });
            return;
        }

        List<String> options = Arrays.asList(
                PinManager.isSessionUnlocked() ? "🔒  Kunci Kembali Sesi Sekarang" : "🔓  Buka Kunci Sesi Ini dengan PIN",
                "🔑  Ubah PIN 4 Angka",
                "🗑  Nonaktifkan & Hapus PIN Kontrol Orang Tua");
        SwadayaDialogs.showSimpleChoiceDialog(
                this,
                "Kontrol Orang Tua",
                "PIN disimpan dalam bentuk hash SHA-256 + salt acak (tidak pernah teks polos).",
                options,
                -1,
                new SwadayaDialogs.ChoiceCallback() {
                    @Override
                    public void onChosen(int index) {
                        if (index == 0) {
                            if (PinManager.isSessionUnlocked()) {
                                PinManager.setSessionUnlocked(false);
                                refreshValuesAndAccent();
                            } else {
                                SwadayaDialogs.showUnlockSessionPinDialog(SettingsActivity.this, prefs, new Runnable() {
                                    @Override
                                    public void run() {
                                        refreshValuesAndAccent();
                                    }
                                });
                            }
                        } else if (index == 1) {
                            // Require current PIN before changing
                            SwadayaDialogs.showPinPadDialog(
                                    SettingsActivity.this,
                                    "Verifikasi PIN Lama",
                                    "Masukkan PIN 4 angka saat ini sebelum mengganti PIN baru.",
                                    new SwadayaDialogs.PinInputCallback() {
                                        @Override
                                        public boolean onPinEntered(String fourDigitPin, TextView errorLabel) {
                                            if (prefs.verifyPin(fourDigitPin)) {
                                                SwadayaDialogs.showSetupNewPinDialog(SettingsActivity.this, prefs, new Runnable() {
                                                    @Override
                                                    public void run() {
                                                        refreshValuesAndAccent();
                                                    }
                                                });
                                                return true;
                                            }
                                            errorLabel.setText("PIN saat ini tidak cocok.");
                                            errorLabel.setVisibility(View.VISIBLE);
                                            return false;
                                        }
                                    });
                        } else if (index == 2) {
                            SwadayaDialogs.showPinPadDialog(
                                    SettingsActivity.this,
                                    "Konfirmasi Hapus PIN",
                                    "Masukkan PIN 4 angka saat ini untuk menonaktifkan Kontrol Orang Tua.",
                                    new SwadayaDialogs.PinInputCallback() {
                                        @Override
                                        public boolean onPinEntered(String fourDigitPin, TextView errorLabel) {
                                            if (prefs.verifyPin(fourDigitPin)) {
                                                prefs.clearPin();
                                                refreshValuesAndAccent();
                                                return true;
                                            }
                                            errorLabel.setText("PIN salah. Penghapusan dibatalkan.");
                                            errorLabel.setVisibility(View.VISIBLE);
                                            return false;
                                        }
                                    });
                        }
                    }
                });
    }

    private void openCategoryLocksFlow() {
        final Runnable openChecklist = new Runnable() {
            @Override
            public void run() {
                List<Channel> channels = playlistRepo.getActiveChannelsBlocking();
                Set<String> groups = new LinkedHashSet<>();
                for (Channel ch : channels) {
                    groups.add(ch.getGroup());
                }
                SwadayaDialogs.showCategoryLockChecklistDialog(
                        SettingsActivity.this,
                        prefs,
                        new ArrayList<>(groups),
                        new Runnable() {
                            @Override
                            public void run() {
                                refreshValuesAndAccent();
                            }
                        });
            }
        };

        if (!prefs.isPinConfigured()) {
            SwadayaDialogs.showSetupNewPinDialog(this, prefs, new Runnable() {
                @Override
                public void run() {
                    refreshValuesAndAccent();
                    openChecklist.run();
                }
            });
        } else if (PinManager.isSessionUnlocked()) {
            openChecklist.run();
        } else {
            SwadayaDialogs.showUnlockSessionPinDialog(this, prefs, new Runnable() {
                @Override
                public void run() {
                    refreshValuesAndAccent();
                    openChecklist.run();
                }
            });
        }
    }

    private void openBufferChoice() {
        final String[] keys = new String[]{
                AppPrefs.BUFFER_SMALL,
                AppPrefs.BUFFER_NORMAL,
                AppPrefs.BUFFER_LARGE
        };
        List<String> labels = Arrays.asList(
                "Kecil — Mulai cepat (buffer 5–15 detik)",
                "Normal — Seimbang untuk mayoritas Wi-Fi (buffer 15–50 detik)",
                "Besar — Tahan gangguan jaringan tidak stabil (buffer 30–90 detik)");
        String cur = prefs.getBufferMode();
        int sel = 1;
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].equals(cur)) {
                sel = i;
                break;
            }
        }
        SwadayaDialogs.showSimpleChoiceDialog(
                this,
                "Ukuran Buffer ExoPlayer",
                "Berlaku otomatis setiap kali pemutar saluran dibuka.",
                labels,
                sel,
                new SwadayaDialogs.ChoiceCallback() {
                    @Override
                    public void onChosen(int index) {
                        prefs.setBufferMode(keys[index]);
                        refreshValuesAndAccent();
                    }
                });
    }

    private void openAccentThemeChoice() {
        final String[] keys = new String[]{
                AppPrefs.THEME_SUNSET,
                AppPrefs.THEME_GOLD,
                AppPrefs.THEME_MINT
        };
        List<String> labels = Arrays.asList(
                "Oranye Senja (#FF9F1C) — Hangat khas Swadaya",
                "Emas Lembut (#FFD166) — Klasik kontras tinggi",
                "Mint Segar (#4ECDC4) — Sejuk di ruang gelap");
        String cur = prefs.getAccentTheme();
        int sel = 0;
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].equals(cur)) {
                sel = i;
                break;
            }
        }
        SwadayaDialogs.showSimpleChoiceDialog(
                this,
                "Tema Warna Aksen",
                "Memperbarui cincin fokus D-pad dan warna sorotan secara langsung.",
                labels,
                sel,
                new SwadayaDialogs.ChoiceCallback() {
                    @Override
                    public void onChosen(int index) {
                        prefs.setAccentTheme(keys[index]);
                        refreshValuesAndAccent();
                    }
                });
    }

    private void showAboutModal() {
        String msg = "Swadaya Player versi " + getVersionName() + " (kode rilis 1)\n"
                + "Paket: com.swadaya.player\n\n"
                + "Penafian Kepemilikan Playlist:\n"
                + "Swadaya Player adalah perangkat lunak pemutar media M3U/XMLTV mandiri untuk Android TV. "
                + "Seluruh daftar putar (playlist) dan tautan siaran ditambahkan sendiri serta sepenuhnya merupakan milik dan tanggung jawab pengguna.\n\n"
                + "Aplikasi ini tidak menjual langganan IPTV, tidak menyediakan daftar saluran televisi berbayar, dan tidak menyertakan sumber siaran bajakan.";
        SwadayaDialogs.showMessageDialog(this, "Tentang Swadaya Player", msg, null, null);
    }

    private String getVersionName() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return info.versionName != null ? info.versionName : "1.0.0";
        } catch (Exception e) {
            return "1.0.0";
        }
    }

    // --- PlaylistManagerHost callbacks when invoked inside Settings ---

    @Override
    public void onRequestAddQr() {
        SwadayaDialogs.showQrPhoneDialog(this, new SwadayaDialogs.QrSubmitCallback() {
            @Override
            public void onReceived(String name, String playlistUrl, String epgUrl, String directM3uText) {
                if (playlistUrl != null && (playlistUrl.startsWith("http://") || playlistUrl.startsWith("https://"))) {
                    playlistRepo.addPlaylistFromUrl(name, playlistUrl, epgUrl, PlaylistMeta.SOURCE_QR, settingsPlaylistCb());
                } else if (directM3uText != null && !directM3uText.isEmpty()) {
                    playlistRepo.addPlaylistFromRawContent(name, directM3uText, epgUrl, PlaylistMeta.SOURCE_QR, "qr://teks-langsung", settingsPlaylistCb());
                }
            }
        });
    }

    @Override
    public void onRequestAddUrl() {
        SwadayaDialogs.showAddUrlDialog(this, new SwadayaDialogs.UrlSubmitCallback() {
            @Override
            public void onSubmit(String name, String playlistUrl, String epgUrl) {
                playlistRepo.addPlaylistFromUrl(name, playlistUrl, epgUrl, PlaylistMeta.SOURCE_URL, settingsPlaylistCb());
            }
        });
    }

    @Override
    public void onRequestOpenFile() {
        SwadayaDialogs.showOpenFileDialog(this, false, new SwadayaDialogs.LocalPathCallback() {
            @Override
            public void onOpenSystemPicker() {
            }

            @Override
            public void onLoadPath(String path, String customName) {
                playlistRepo.addPlaylistFromLocalPath(path, customName, settingsPlaylistCb());
            }
        });
    }

    @Override
    public void onRequestLoadSample() {
        playlistRepo.addOrActivateSamplePlaylist(settingsPlaylistCb());
    }

    @Override
    public void onActivePlaylistUpdated(PlaylistRepository.ActivePlaylistData data) {
        refreshValuesAndAccent();
    }

    @Override
    public void onAllPlaylistsDeleted() {
        refreshValuesAndAccent();
    }

    @Override
    public void onShowStatus(String message) {
        refreshValuesAndAccent();
        SwadayaDialogs.showMessageDialog(this, "Status Playlist", message, null, null);
    }

    private PlaylistRepository.Callback<PlaylistRepository.ActivePlaylistData> settingsPlaylistCb() {
        return new PlaylistRepository.Callback<PlaylistRepository.ActivePlaylistData>() {
            @Override
            public void onSuccess(PlaylistRepository.ActivePlaylistData result) {
                refreshValuesAndAccent();
                SwadayaDialogs.showMessageDialog(
                        SettingsActivity.this,
                        "Playlist Siap Digunakan",
                        result != null ? "Playlist \"" + result.meta.getName() + "\" (" + result.parsed.getChannels().size() + " saluran) kini aktif." : "Berhasil disimpan.",
                        null,
                        null);
            }

            @Override
            public void onError(String messageId) {
                SwadayaDialogs.showMessageDialog(SettingsActivity.this, "Gagal Memuat Playlist", messageId, null, null);
            }
        };
    }
}
