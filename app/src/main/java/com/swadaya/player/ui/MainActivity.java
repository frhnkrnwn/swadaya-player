package com.swadaya.player.ui;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.swadaya.player.data.AppPrefs;
import com.swadaya.player.data.ChannelFilter;
import com.swadaya.player.data.EpgRepository;
import com.swadaya.player.data.PlaylistRepository;
import com.swadaya.player.model.CategoryItem;
import com.swadaya.player.model.Channel;
import com.swadaya.player.model.EpgSchedule;
import com.swadaya.player.model.HistoryEntry;
import com.swadaya.player.model.PlaylistMeta;
import com.swadaya.player.security.PinManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class MainActivity extends Activity implements SwadayaDialogs.PlaylistManagerHost {
    private static final int REQ_OPEN_M3U_FILE = 1001;
    private static final int REQ_SETTINGS = 1002;
    private static final int REQ_PLAYER = 1003;

    private static final String STATE_SELECTED_CATEGORY = "state_selected_category";
    private static final String STATE_SEARCH_QUERY = "state_search_query";

    private PlaylistRepository playlistRepo;
    private EpgRepository epgRepo;
    private AppPrefs prefs;

    // Root containers
    private FrameLayout rootContainer;
    private View welcomeContainer;
    private View browseContainer;
    private LinearLayout loadingBanner;
    private TextView loadingBannerText;

    // Welcome views
    private View welcomeQrCard;
    private View welcomeUrlCard;
    private View welcomeFileCard;
    private View welcomeSampleCard;
    private TextView welcomeSettingsBtn;
    private TextView welcomeBrandBadge;

    // Browse header views
    private TextView browseBrandBadge;
    private TextView activePlaylistBadge;
    private EditText searchInput;
    private TextView clearSearchBtn;
    private TextView sortBtn;
    private TextView playlistBtn;
    private TextView epgGuideBtn;
    private TextView settingsBtn;

    // Browse body views
    private RecyclerView categoryRecycler;
    private CategoryAdapter categoryAdapter;
    private TextView pinSessionBtn;

    private TextView sectionTitleView;
    private TextView epgStatusBadge;
    private RecyclerView channelRecycler;
    private GridLayoutManager channelLayoutManager;
    private ChannelAdapter channelAdapter;

    private LinearLayout emptyStateCard;
    private TextView emptyTitleView;
    private TextView emptyDescView;
    private TextView emptyPrimaryBtn;
    private TextView emptySecondaryBtn;

    // Live state
    private PlaylistMeta activeMeta = null;
    private List<Channel> allPlaylistChannels = Collections.emptyList();
    private EpgSchedule currentEpg = EpgSchedule.EMPTY;
    private String selectedCategoryId = ChannelFilter.CATEGORY_ALL;
    private String searchQuery = "";
    private Channel lastFocusedChannel = null;
    private String lastAppliedThemeKey = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        playlistRepo = PlaylistRepository.getInstance(this);
        epgRepo = EpgRepository.getInstance(this);
        prefs = playlistRepo.getPrefs();
        lastAppliedThemeKey = prefs.getAccentTheme();

        if (savedInstanceState != null) {
            selectedCategoryId = savedInstanceState.getString(STATE_SELECTED_CATEGORY, ChannelFilter.CATEGORY_ALL);
            searchQuery = savedInstanceState.getString(STATE_SEARCH_QUERY, "");
        }

        buildUi();
        if (searchInput != null && !searchQuery.isEmpty()) {
            searchInput.setText(searchQuery);
        }

        handleLaunchIntent(getIntent(), true);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleLaunchIntent(intent, false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        String currentTheme = prefs.getAccentTheme();
        if (!currentTheme.equals(lastAppliedThemeKey)) {
            lastAppliedThemeKey = currentTheme;
            refreshLiveAccentStyling();
        }
        if (browseContainer != null && browseContainer.getVisibility() == View.VISIBLE && !allPlaylistChannels.isEmpty()) {
            refreshBrowseLists(false);
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_SELECTED_CATEGORY, selectedCategoryId);
        outState.putString(STATE_SEARCH_QUERY, searchQuery);
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (channelLayoutManager != null) {
            channelLayoutManager.setSpanCount(computeChannelSpanCount());
        }
    }

    private void handleLaunchIntent(Intent intent, boolean isInitialCreate) {
        boolean isDemo = intent != null && intent.getBooleanExtra("demo", false);
        final String demoScreen = intent != null ? intent.getStringExtra("demo_screen") : null;

        if ("welcome".equalsIgnoreCase(demoScreen)) {
            showWelcomeScreen();
            return;
        }

        if (isDemo) {
            setStatusBanner(true, "Memuat Contoh (stream tes publik)...");
            playlistRepo.addOrActivateSamplePlaylist(new PlaylistRepository.Callback<PlaylistRepository.ActivePlaylistData>() {
                @Override
                public void onSuccess(PlaylistRepository.ActivePlaylistData result) {
                    setStatusBanner(false, "");
                    if (result != null) {
                        applyLoadedPlaylist(result, true);
                        if ("player".equalsIgnoreCase(demoScreen) && !result.parsed.getChannels().isEmpty()) {
                            openPlayerForChannel(result.parsed.getChannels().get(0));
                        } else if ("settings".equalsIgnoreCase(demoScreen)) {
                            openSettingsScreen();
                        } else if ("qr".equalsIgnoreCase(demoScreen)) {
                            onRequestAddQr();
                        }
                    }
                }

                @Override
                public void onError(String messageId) {
                    setStatusBanner(false, "");
                    showWelcomeScreen();
                }
            });
            return;
        }

        if (prefs.getPlaylists().isEmpty()) {
            showWelcomeScreen();
        } else if (isInitialCreate || allPlaylistChannels.isEmpty()) {
            showBrowseScreen();
            setStatusBanner(true, "Memuat daftar saluran...");
            playlistRepo.loadActivePlaylist(true, new PlaylistRepository.Callback<PlaylistRepository.ActivePlaylistData>() {
                @Override
                public void onSuccess(PlaylistRepository.ActivePlaylistData result) {
                    setStatusBanner(false, "");
                    if (result == null) {
                        showWelcomeScreen();
                    } else {
                        applyLoadedPlaylist(result, false);
                    }
                }

                @Override
                public void onError(String messageId) {
                    setStatusBanner(false, "");
                    showPlaylistLoadError(messageId);
                }
            });
        }
    }

    private void buildUi() {
        rootContainer = new FrameLayout(this);
        rootContainer.setBackgroundColor(ThemeManager.COLOR_BG);
        rootContainer.setClipChildren(false);
        rootContainer.setClipToPadding(false);

        welcomeContainer = buildWelcomeView();
        browseContainer = buildBrowseView();

        rootContainer.addView(welcomeContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        rootContainer.addView(browseContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Floating top-center non-blocking loading/status pill
        loadingBanner = new LinearLayout(this);
        loadingBanner.setOrientation(LinearLayout.HORIZONTAL);
        loadingBanner.setGravity(Gravity.CENTER_VERTICAL);
        int pH = ThemeManager.dp(this, 18f);
        int pV = ThemeManager.dp(this, 10f);
        loadingBanner.setPadding(pH, pV, pH, pV);
        loadingBanner.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.COLOR_SURFACE_ELEVATED,
                ThemeManager.getAccentColor(this),
                ThemeManager.dp(this, 1.5f),
                ThemeManager.dp(this, 99f)));
        loadingBanner.setVisibility(View.GONE);

        ProgressBar spinner = new ProgressBar(this);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(
                ThemeManager.dp(this, 18f), ThemeManager.dp(this, 18f));
        spLp.rightMargin = ThemeManager.dp(this, 10f);
        spinner.setLayoutParams(spLp);

        loadingBannerText = new TextView(this);
        loadingBannerText.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        loadingBannerText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        loadingBannerText.setTypeface(Typeface.DEFAULT_BOLD);

        loadingBanner.addView(spinner);
        loadingBanner.addView(loadingBannerText);

        FrameLayout.LayoutParams bannerLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bannerLp.gravity = Gravity.BOTTOM | Gravity.END;
        bannerLp.rightMargin = ThemeManager.dp(this, 32f);
        bannerLp.bottomMargin = ThemeManager.dp(this, 24f);
        rootContainer.addView(loadingBanner, bannerLp);

        setContentView(rootContainer);
    }

    private View buildWelcomeView() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setClipChildren(false);
        outer.setClipToPadding(false);
        int padH = ThemeManager.dp(this, 36f);
        int padV = ThemeManager.dp(this, 26f);
        outer.setPadding(padH, padV, padH, padV);

        // Top bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setClipChildren(false);
        topBar.setClipToPadding(false);

        welcomeBrandBadge = createBrandEmblem();
        topBar.addView(welcomeBrandBadge);

        LinearLayout brandTitles = new LinearLayout(this);
        brandTitles.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams btLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        btLp.leftMargin = ThemeManager.dp(this, 12f);
        brandTitles.setLayoutParams(btLp);

        TextView appTitle = new TextView(this);
        appTitle.setText("Swadaya Player");
        appTitle.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        appTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        appTitle.setTypeface(Typeface.DEFAULT_BOLD);
        brandTitles.addView(appTitle);

        TextView tagline = new TextView(this);
        tagline.setText("Pemutar IPTV M3U Mandiri untuk Android TV");
        tagline.setTextColor(ThemeManager.COLOR_TEXT_MUTED);
        tagline.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        brandTitles.addView(tagline);

        topBar.addView(brandTitles);

        welcomeSettingsBtn = SwadayaDialogs.createActionButton(this, "⚙  Pengaturan", false);
        welcomeSettingsBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSettingsScreen();
            }
        });
        topBar.addView(welcomeSettingsBtn);
        outer.addView(topBar);

        // Hero Section
        LinearLayout heroCard = new LinearLayout(this);
        heroCard.setOrientation(LinearLayout.VERTICAL);
        int hPad = ThemeManager.dp(this, 24f);
        heroCard.setPadding(hPad, ThemeManager.dp(this, 20f), hPad, ThemeManager.dp(this, 20f));
        heroCard.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.COLOR_SURFACE,
                ThemeManager.COLOR_BORDER,
                ThemeManager.dp(this, 1.5f),
                ThemeManager.dp(this, 20f)));
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        heroLp.topMargin = ThemeManager.dp(this, 18f);
        heroCard.setLayoutParams(heroLp);

        TextView heroPill = new TextView(this);
        heroPill.setText("SELAMAT DATANG • BAWA PLAYLIST M3U SENDIRI");
        heroPill.setTextColor(ThemeManager.getAccentColor(this));
        heroPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        heroPill.setTypeface(Typeface.DEFAULT_BOLD);
        heroCard.addView(heroPill);

        TextView heroHeading = new TextView(this);
        heroHeading.setText("Tonton daftar putar M3U pilihanmu dengan tampilan hangat & kendali remote penuh.");
        heroHeading.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        heroHeading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f);
        heroHeading.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams hhLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hhLp.topMargin = ThemeManager.dp(this, 6f);
        heroHeading.setLayoutParams(hhLp);
        heroCard.addView(heroHeading);

        TextView heroSub = new TextView(this);
        heroSub.setText("Swadaya Player tidak menyertakan saluran berbayar maupun konten bajakan. Tambahkan daftar putar M3U/M3U8 milik Anda melalui QR dari ponsel, tautan URL, atau berkas lokal.");
        heroSub.setTextColor(ThemeManager.COLOR_TEXT_SECONDARY);
        heroSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        heroSub.setLineSpacing(ThemeManager.dp(this, 3f), 1.0f);
        LinearLayout.LayoutParams hsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hsLp.topMargin = ThemeManager.dp(this, 8f);
        heroSub.setLayoutParams(hsLp);
        heroCard.addView(heroSub);
        outer.addView(heroCard);

        // 2x2 Big Action Grid
        LinearLayout gridRow1 = new LinearLayout(this);
        gridRow1.setOrientation(LinearLayout.HORIZONTAL);
        gridRow1.setClipChildren(false);
        gridRow1.setClipToPadding(false);
        LinearLayout.LayoutParams gr1Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gr1Lp.topMargin = ThemeManager.dp(this, 18f);
        gridRow1.setLayoutParams(gr1Lp);

        welcomeQrCard = createWelcomeActionCard(
                "📱  Tambah via QR HP",
                "Cara tercepat tanpa mengetik di remote",
                "Pindai kode QR di layar TV lalu tempel URL M3U langsung dari ponsel di Wi-Fi yang sama.",
                true);
        welcomeUrlCard = createWelcomeActionCard(
                "🔗  Tambah via URL",
                "Tautan HTTP atau HTTPS",
                "Masukkan alamat daftar putar M3U/M3U8 beserta URL panduan acara XMLTV.",
                false);

        LinearLayout.LayoutParams colLeftLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        colLeftLp.rightMargin = ThemeManager.dp(this, 10f);
        welcomeQrCard.setLayoutParams(colLeftLp);

        LinearLayout.LayoutParams colRightLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        colRightLp.leftMargin = ThemeManager.dp(this, 10f);
        welcomeUrlCard.setLayoutParams(colRightLp);

        gridRow1.addView(welcomeQrCard);
        gridRow1.addView(welcomeUrlCard);
        outer.addView(gridRow1);

        LinearLayout gridRow2 = new LinearLayout(this);
        gridRow2.setOrientation(LinearLayout.HORIZONTAL);
        gridRow2.setClipChildren(false);
        gridRow2.setClipToPadding(false);
        LinearLayout.LayoutParams gr2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gr2Lp.topMargin = ThemeManager.dp(this, 14f);
        gridRow2.setLayoutParams(gr2Lp);

        welcomeFileCard = createWelcomeActionCard(
                "📂  Buka File",
                "Penyimpanan TV atau Flashdisk USB",
                "Pilih berkas .m3u atau .m3u8 lokal dan simpan salinannya agar tetap berjalan saat luring.",
                false);
        welcomeSampleCard = createWelcomeActionCard(
                "▶  Coba Contoh Legal",
                "Contoh (stream tes publik)",
                "Uji pemutar sekarang menggunakan stream tes resmi publik dari Apple, Mux, dan Google.",
                false);

        LinearLayout.LayoutParams colLeft2Lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        colLeft2Lp.rightMargin = ThemeManager.dp(this, 10f);
        welcomeFileCard.setLayoutParams(colLeft2Lp);

        LinearLayout.LayoutParams colRight2Lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        colRight2Lp.leftMargin = ThemeManager.dp(this, 10f);
        welcomeSampleCard.setLayoutParams(colRight2Lp);

        gridRow2.addView(welcomeFileCard);
        gridRow2.addView(welcomeSampleCard);
        outer.addView(gridRow2);

        welcomeQrCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onRequestAddQr();
            }
        });
        welcomeUrlCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onRequestAddUrl();
            }
        });
        welcomeFileCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onRequestOpenFile();
            }
        });
        welcomeSampleCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onRequestLoadSample();
            }
        });

        // Legal footer note
        TextView legalNote = new TextView(this);
        legalNote.setText("Catatan Hukum: Seluruh playlist dan sumber siaran adalah tanggung jawab pengguna. Aplikasi murni berperan sebagai pemutar media.");
        legalNote.setTextColor(ThemeManager.COLOR_TEXT_MUTED);
        legalNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        LinearLayout.LayoutParams lnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lnLp.topMargin = ThemeManager.dp(this, 16f);
        legalNote.setLayoutParams(lnLp);
        outer.addView(legalNote);

        scroll.addView(outer);
        return scroll;
    }

    private View createWelcomeActionCard(String titleText, String badgeText, String descText, boolean highlight) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = ThemeManager.dp(this, 18f);
        card.setPadding(pad, ThemeManager.dp(this, 16f), pad, ThemeManager.dp(this, 16f));
        card.setBackground(ThemeManager.createFocusableCardDrawable(this, 16f, highlight));

        TextView title = new TextView(this);
        title.setText(titleText);
        title.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);

        TextView badge = new TextView(this);
        badge.setText(badgeText);
        badge.setTextColor(ThemeManager.getAccentColor(this));
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = ThemeManager.dp(this, 3f);
        badge.setLayoutParams(bLp);
        card.addView(badge);

        TextView desc = new TextView(this);
        desc.setText(descText);
        desc.setTextColor(ThemeManager.COLOR_TEXT_SECONDARY);
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        desc.setMaxLines(3);
        desc.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = ThemeManager.dp(this, 6f);
        desc.setLayoutParams(dLp);
        card.addView(desc);

        card.setContentDescription(titleText + ". " + descText);
        ThemeManager.attachTvFocusScale(card, 1.03f);
        return card;
    }

    private View buildBrowseView() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setClipChildren(false);
        root.setClipToPadding(false);
        int padH = ThemeManager.dp(this, 26f);
        int padV = ThemeManager.dp(this, 18f);
        root.setPadding(padH, padV, padH, padV);

        // Top Navigation & Search Bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setClipChildren(false);
        topBar.setClipToPadding(false);

        browseBrandBadge = createBrandEmblem();
        topBar.addView(browseBrandBadge);

        LinearLayout titleStack = new LinearLayout(this);
        titleStack.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tsLp.leftMargin = ThemeManager.dp(this, 10f);
        tsLp.rightMargin = ThemeManager.dp(this, 14f);
        titleStack.setLayoutParams(tsLp);

        TextView brandName = new TextView(this);
        brandName.setText("Swadaya Player");
        brandName.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        brandName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        brandName.setTypeface(Typeface.DEFAULT_BOLD);
        brandName.setSingleLine(true);
        titleStack.addView(brandName);

        activePlaylistBadge = new TextView(this);
        activePlaylistBadge.setTextColor(ThemeManager.getAccentColor(this));
        activePlaylistBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        activePlaylistBadge.setSingleLine(true);
        activePlaylistBadge.setEllipsize(TextUtils.TruncateAt.END);
        activePlaylistBadge.setMaxWidth(ThemeManager.dp(this, 200f));
        titleStack.addView(activePlaylistBadge);
        topBar.addView(titleStack);

        // Search input
        searchInput = new EditText(this);
        searchInput.setHint("Cari nama saluran, grup, atau nomor...");
        searchInput.setHintTextColor(ThemeManager.COLOR_TEXT_MUTED);
        searchInput.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        searchInput.setSingleLine(true);
        searchInput.setInputType(InputType.TYPE_CLASS_TEXT);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        searchInput.setBackground(ThemeManager.createInputDrawable(this, 12f));
        searchInput.setPadding(
                ThemeManager.dp(this, 14f),
                ThemeManager.dp(this, 9f),
                ThemeManager.dp(this, 14f),
                ThemeManager.dp(this, 9f));
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        searchLp.rightMargin = ThemeManager.dp(this, 8f);
        searchInput.setLayoutParams(searchLp);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString() : "";
                if (clearSearchBtn != null) {
                    clearSearchBtn.setVisibility(searchQuery.isEmpty() ? View.GONE : View.VISIBLE);
                }
                refreshBrowseLists(false);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        searchInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                    InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                    if (imm != null) {
                        imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
                    }
                    if (channelRecycler != null && channelAdapter.getItemCount() > 0) {
                        channelRecycler.requestFocus();
                    }
                    return true;
                }
                return false;
            }
        });
        topBar.addView(searchInput);

        clearSearchBtn = createToolbarButton("✕ Hapus");
        clearSearchBtn.setVisibility(View.GONE);
        clearSearchBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                searchInput.setText("");
                searchInput.requestFocus();
            }
        });
        topBar.addView(clearSearchBtn);

        sortBtn = createToolbarButton(getSortButtonLabel());
        sortBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ChannelFilter.SortMode next = (prefs.getSortMode() == ChannelFilter.SortMode.PLAYLIST_ORDER)
                        ? ChannelFilter.SortMode.NAME_ASC
                        : ChannelFilter.SortMode.PLAYLIST_ORDER;
                prefs.setSortMode(next);
                sortBtn.setText(getSortButtonLabel());
                refreshBrowseLists(true);
            }
        });
        topBar.addView(sortBtn);

        playlistBtn = createToolbarButton("Playlist");
        playlistBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SwadayaDialogs.showPlaylistManagerDialog(MainActivity.this, playlistRepo, MainActivity.this);
            }
        });
        topBar.addView(playlistBtn);

        epgGuideBtn = createToolbarButton("Jadwal EPG");
        epgGuideBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Channel target = lastFocusedChannel;
                if (target == null && channelAdapter != null && !channelAdapter.getCurrentChannels().isEmpty()) {
                    target = channelAdapter.getCurrentChannels().get(0);
                }
                if (target != null) {
                    SwadayaDialogs.showProgramGuideDialog(MainActivity.this, target, currentEpg);
                } else {
                    SwadayaDialogs.showMessageDialog(
                            MainActivity.this,
                            "Panduan Acara EPG",
                            "Pilih salah satu saluran terlebih dahulu untuk melihat jadwal acara hari ini.",
                            null,
                            null);
                }
            }
        });
        topBar.addView(epgGuideBtn);

        settingsBtn = createToolbarButton("Pengaturan");
        settingsBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSettingsScreen();
            }
        });
        topBar.addView(settingsBtn);

        root.addView(topBar);

        // Main Split Content (Left Sidebar + Right Channel Grid)
        LinearLayout splitBody = new LinearLayout(this);
        splitBody.setOrientation(LinearLayout.HORIZONTAL);
        splitBody.setClipChildren(false);
        splitBody.setClipToPadding(false);
        LinearLayout.LayoutParams splitLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        splitLp.topMargin = ThemeManager.dp(this, 14f);
        splitBody.setLayoutParams(splitLp);

        // Left Sidebar Card
        LinearLayout sidebar = new LinearLayout(this);
        sidebar.setOrientation(LinearLayout.VERTICAL);
        sidebar.setClipChildren(false);
        sidebar.setClipToPadding(false);
        int sbPad = ThemeManager.dp(this, 12f);
        sidebar.setPadding(sbPad, sbPad, sbPad, sbPad);
        sidebar.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.COLOR_SURFACE,
                ThemeManager.COLOR_BORDER_SUBTLE,
                ThemeManager.dp(this, 1.5f),
                ThemeManager.dp(this, 18f)));

        DisplayMetrics dm = getResources().getDisplayMetrics();
        float widthDp = dm.widthPixels / dm.density;
        int sidebarWidthDp = widthDp >= 820f ? 236 : 196;
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                ThemeManager.dp(this, sidebarWidthDp),
                ViewGroup.LayoutParams.MATCH_PARENT);
        sbLp.rightMargin = ThemeManager.dp(this, 14f);
        sidebar.setLayoutParams(sbLp);

        LinearLayout sbHeader = new LinearLayout(this);
        sbHeader.setOrientation(LinearLayout.HORIZONTAL);
        sbHeader.setGravity(Gravity.CENTER_VERTICAL);
        sbHeader.setPadding(ThemeManager.dp(this, 6f), ThemeManager.dp(this, 2f), ThemeManager.dp(this, 6f), ThemeManager.dp(this, 8f));

        TextView sbTitle = new TextView(this);
        sbTitle.setText("KATEGORI");
        sbTitle.setTextColor(ThemeManager.COLOR_TEXT_MUTED);
        sbTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        sbTitle.setTypeface(Typeface.DEFAULT_BOLD);
        sbTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sbHeader.addView(sbTitle);

        TextView sbHint = new TextView(this);
        sbHint.setText("Tahan OK: Kunci");
        sbHint.setTextColor(ThemeManager.COLOR_TEXT_MUTED);
        sbHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        sbHeader.addView(sbHint);
        sidebar.addView(sbHeader);

        categoryRecycler = new RecyclerView(this);
        categoryRecycler.setLayoutManager(new LinearLayoutManager(this));
        categoryRecycler.setItemAnimator(null);
        categoryRecycler.setClipToPadding(false);
        categoryRecycler.setPadding(
                ThemeManager.dp(this, 2f),
                ThemeManager.dp(this, 2f),
                ThemeManager.dp(this, 2f),
                ThemeManager.dp(this, 6f));
        categoryAdapter = new CategoryAdapter(new CategoryAdapter.Listener() {
            @Override
            public void onCategorySelected(CategoryItem item) {
                selectedCategoryId = item.getId();
                categoryAdapter.setSelectedCategoryId(selectedCategoryId);
                refreshBrowseLists(true);
            }

            @Override
            public void onCategoryLongPressed(final CategoryItem item) {
                handleToggleCategoryLockWithPin(item.getId());
            }
        });
        categoryRecycler.setAdapter(categoryAdapter);
        sidebar.addView(categoryRecycler, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        pinSessionBtn = SwadayaDialogs.createActionButton(this, "🔒 Buka Kunci PIN", false);
        pinSessionBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        LinearLayout.LayoutParams pinBtnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pinBtnLp.topMargin = ThemeManager.dp(this, 8f);
        pinSessionBtn.setLayoutParams(pinBtnLp);
        pinSessionBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (PinManager.isSessionUnlocked()) {
                    PinManager.setSessionUnlocked(false);
                    refreshBrowseLists(true);
                } else if (prefs.isPinConfigured()) {
                    SwadayaDialogs.showUnlockSessionPinDialog(MainActivity.this, prefs, new Runnable() {
                        @Override
                        public void run() {
                            refreshBrowseLists(false);
                        }
                    });
                } else {
                    SwadayaDialogs.showSetupNewPinDialog(MainActivity.this, prefs, new Runnable() {
                        @Override
                        public void run() {
                            refreshBrowseLists(true);
                        }
                    });
                }
            }
        });
        sidebar.addView(pinSessionBtn);

        splitBody.addView(sidebar);

        // Right Channels Pane
        LinearLayout rightPane = new LinearLayout(this);
        rightPane.setOrientation(LinearLayout.VERTICAL);
        rightPane.setClipChildren(false);
        rightPane.setClipToPadding(false);
        rightPane.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        LinearLayout rightHeader = new LinearLayout(this);
        rightHeader.setOrientation(LinearLayout.HORIZONTAL);
        rightHeader.setGravity(Gravity.CENTER_VERTICAL);
        rightHeader.setPadding(
                ThemeManager.dp(this, 6f),
                0,
                ThemeManager.dp(this, 6f),
                ThemeManager.dp(this, 8f));

        sectionTitleView = new TextView(this);
        sectionTitleView.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        sectionTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        sectionTitleView.setTypeface(Typeface.DEFAULT_BOLD);
        sectionTitleView.setSingleLine(true);
        sectionTitleView.setEllipsize(TextUtils.TruncateAt.END);
        sectionTitleView.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        rightHeader.addView(sectionTitleView);

        epgStatusBadge = new TextView(this);
        epgStatusBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        epgStatusBadge.setTextColor(ThemeManager.COLOR_TEXT_MUTED);
        int epPadH = ThemeManager.dp(this, 10f);
        int epPadV = ThemeManager.dp(this, 4f);
        epgStatusBadge.setPadding(epPadH, epPadV, epPadH, epPadV);
        epgStatusBadge.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.COLOR_SURFACE,
                ThemeManager.COLOR_BORDER_SUBTLE,
                ThemeManager.dp(this, 1f),
                ThemeManager.dp(this, 99f)));
        rightHeader.addView(epgStatusBadge);

        rightPane.addView(rightHeader);

        FrameLayout rightContentFrame = new FrameLayout(this);
        rightContentFrame.setClipChildren(false);
        rightContentFrame.setClipToPadding(false);
        rightContentFrame.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        channelRecycler = new RecyclerView(this);
        channelLayoutManager = new GridLayoutManager(this, computeChannelSpanCount());
        channelRecycler.setLayoutManager(channelLayoutManager);
        channelRecycler.setItemAnimator(null);
        channelRecycler.setClipChildren(false);
        channelRecycler.setClipToPadding(false);
        int rvPad = ThemeManager.dp(this, 4f);
        channelRecycler.setPadding(rvPad, rvPad, rvPad, ThemeManager.dp(this, 12f));

        channelAdapter = new ChannelAdapter(new ChannelAdapter.Listener() {
            @Override
            public void onChannelClicked(Channel channel, int position) {
                openPlayerForChannel(channel);
            }

            @Override
            public void onChannelOptionsRequested(final Channel channel) {
                boolean isFav = prefs.isFavorite(channel.getStableKey());
                boolean isCatLocked = prefs.isCategoryLocked(channel.getGroup());
                SwadayaDialogs.showChannelOptionsDialog(
                        MainActivity.this,
                        channel,
                        isFav,
                        isCatLocked,
                        new SwadayaDialogs.ChannelOptionListener() {
                            @Override
                            public void onPlay() {
                                openPlayerForChannel(channel);
                            }

                            @Override
                            public void onToggleFavorite() {
                                prefs.toggleFavorite(channel.getStableKey());
                                refreshBrowseLists(false);
                            }

                            @Override
                            public void onShowEpgGuide() {
                                SwadayaDialogs.showProgramGuideDialog(MainActivity.this, channel, currentEpg);
                            }

                            @Override
                            public void onToggleCategoryLock() {
                                handleToggleCategoryLockWithPin(channel.getGroup());
                            }
                        });
            }

            @Override
            public void onChannelFocused(Channel channel) {
                lastFocusedChannel = channel;
            }
        });
        channelRecycler.setAdapter(channelAdapter);
        rightContentFrame.addView(channelRecycler, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Contextual Empty / Error state card
        emptyStateCard = new LinearLayout(this);
        emptyStateCard.setOrientation(LinearLayout.VERTICAL);
        emptyStateCard.setGravity(Gravity.CENTER);
        emptyStateCard.setClipChildren(false);
        emptyStateCard.setClipToPadding(false);
        int ePad = ThemeManager.dp(this, 28f);
        emptyStateCard.setPadding(ePad, ePad, ePad, ePad);
        emptyStateCard.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.COLOR_SURFACE,
                ThemeManager.COLOR_BORDER_SUBTLE,
                ThemeManager.dp(this, 1.5f),
                ThemeManager.dp(this, 18f)));
        emptyStateCard.setVisibility(View.GONE);

        emptyTitleView = new TextView(this);
        emptyTitleView.setGravity(Gravity.CENTER);
        emptyTitleView.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        emptyTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        emptyTitleView.setTypeface(Typeface.DEFAULT_BOLD);
        emptyStateCard.addView(emptyTitleView);

        emptyDescView = new TextView(this);
        emptyDescView.setGravity(Gravity.CENTER);
        emptyDescView.setTextColor(ThemeManager.COLOR_TEXT_SECONDARY);
        emptyDescView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        LinearLayout.LayoutParams edLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        edLp.topMargin = ThemeManager.dp(this, 8f);
        emptyDescView.setLayoutParams(edLp);
        emptyStateCard.addView(emptyDescView);

        LinearLayout emptyBtns = new LinearLayout(this);
        emptyBtns.setOrientation(LinearLayout.HORIZONTAL);
        emptyBtns.setGravity(Gravity.CENTER);
        emptyBtns.setClipChildren(false);
        emptyBtns.setClipToPadding(false);
        LinearLayout.LayoutParams ebLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ebLp.topMargin = ThemeManager.dp(this, 16f);
        emptyBtns.setLayoutParams(ebLp);

        emptyPrimaryBtn = SwadayaDialogs.createActionButton(this, "Coba Lagi", true);
        emptySecondaryBtn = SwadayaDialogs.createActionButton(this, "Kelola Playlist", false);
        LinearLayout.LayoutParams esLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        esLp.leftMargin = ThemeManager.dp(this, 12f);
        emptySecondaryBtn.setLayoutParams(esLp);

        emptyBtns.addView(emptyPrimaryBtn);
        emptyBtns.addView(emptySecondaryBtn);
        emptyStateCard.addView(emptyBtns);

        FrameLayout.LayoutParams emptyFrameLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        rightContentFrame.addView(emptyStateCard, emptyFrameLp);

        rightPane.addView(rightContentFrame);
        splitBody.addView(rightPane);
        root.addView(splitBody);

        return root;
    }

    private TextView createBrandEmblem() {
        TextView emblem = new TextView(this);
        emblem.setText("▶");
        emblem.setGravity(Gravity.CENTER);
        emblem.setTextColor(ThemeManager.COLOR_TEXT_ON_ACCENT);
        emblem.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        emblem.setTypeface(Typeface.DEFAULT_BOLD);
        int sz = ThemeManager.dp(this, 36f);
        emblem.setLayoutParams(new LinearLayout.LayoutParams(sz, sz));
        emblem.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.getAccentColor(this),
                0,
                0,
                ThemeManager.dp(this, 10f)));
        return emblem;
    }

    private TextView createToolbarButton(String label) {
        TextView btn = SwadayaDialogs.createActionButton(this, label, false);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        btn.setPadding(
                ThemeManager.dp(this, 13f),
                ThemeManager.dp(this, 9f),
                ThemeManager.dp(this, 13f),
                ThemeManager.dp(this, 9f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = ThemeManager.dp(this, 7f);
        btn.setLayoutParams(lp);
        return btn;
    }

    private int computeChannelSpanCount() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        float widthDp = dm.widthPixels / dm.density;
        return widthDp >= 720f ? 2 : 1;
    }

    private String getSortButtonLabel() {
        return prefs.getSortMode() == ChannelFilter.SortMode.NAME_ASC
                ? "Urutan: A–Z"
                : "Urutan: Playlist";
    }

    private void showWelcomeScreen() {
        welcomeContainer.setVisibility(View.VISIBLE);
        browseContainer.setVisibility(View.GONE);
        if (welcomeQrCard != null) {
            welcomeQrCard.post(new Runnable() {
                @Override
                public void run() {
                    welcomeQrCard.requestFocus();
                }
            });
        }
    }

    private void showBrowseScreen() {
        welcomeContainer.setVisibility(View.GONE);
        browseContainer.setVisibility(View.VISIBLE);
    }

    private void applyLoadedPlaylist(PlaylistRepository.ActivePlaylistData data, final boolean focusFirstChannel) {
        if (data == null) {
            showWelcomeScreen();
            return;
        }
        activeMeta = data.meta;
        allPlaylistChannels = data.parsed.getChannels();
        showBrowseScreen();

        activePlaylistBadge.setText(activeMeta.getName() + " • " + allPlaylistChannels.size() + " saluran");
        refreshBrowseLists(true);

        if (focusFirstChannel && channelRecycler != null) {
            channelRecycler.post(new Runnable() {
                @Override
                public void run() {
                    if (channelRecycler.getChildCount() > 0) {
                        channelRecycler.getChildAt(0).requestFocus();
                    } else {
                        channelRecycler.requestFocus();
                    }
                }
            });
        }

        // Load EPG asynchronously
        String effectiveEpg = activeMeta.getEffectiveEpgUrl();
        if (activeMeta.isSample() || !effectiveEpg.isEmpty()) {
            epgStatusBadge.setText("EPG: Memuat jadwal...");
        } else {
            epgStatusBadge.setText("EPG: Belum diatur");
        }
        epgRepo.loadForPlaylist(activeMeta, false, new EpgRepository.Callback() {
            @Override
            public void onScheduleReady(EpgSchedule schedule, boolean fromNetwork) {
                currentEpg = schedule != null ? schedule : EpgSchedule.EMPTY;
                if (currentEpg.isEmpty()) {
                    epgStatusBadge.setText("EPG: Belum diatur");
                } else {
                    epgStatusBadge.setText("EPG Aktif (" + currentEpg.getChannelCount() + " kanal)");
                }
                if (channelAdapter != null) {
                    channelAdapter.updateEpgSchedule(currentEpg);
                }
            }

            @Override
            public void onError(String messageId) {
                epgStatusBadge.setText("EPG: Gagal dimuat");
            }
        });
    }

    private void refreshBrowseLists(boolean scrollToTop) {
        boolean pinConfigured = prefs.isPinConfigured();
        boolean sessionUnlocked = PinManager.isSessionUnlocked();
        Set<String> lockedCats = prefs.getLockedCategories();
        Set<String> favs = prefs.getFavoriteKeys();
        List<HistoryEntry> history = prefs.getHistory();

        // Update PIN sidebar button visibility and state
        if (pinConfigured || !lockedCats.isEmpty()) {
            pinSessionBtn.setVisibility(View.VISIBLE);
            pinSessionBtn.setText(sessionUnlocked ? "🔓 Kunci Sesi PIN" : "🔒 Buka Kunci PIN");
            pinSessionBtn.setBackground(ThemeManager.createSecondaryButtonDrawable(this, 12f));
        } else {
            pinSessionBtn.setVisibility(View.GONE);
        }

        List<CategoryItem> categories = ChannelFilter.buildCategories(
                allPlaylistChannels, favs, history, pinConfigured, sessionUnlocked, lockedCats);

        boolean selectedStillExists = false;
        String selectedLabel = "Semua";
        for (CategoryItem c : categories) {
            if (c.getId().equals(selectedCategoryId)) {
                selectedStillExists = true;
                selectedLabel = c.getLabel();
                break;
            }
        }
        if (!selectedStillExists) {
            selectedCategoryId = ChannelFilter.CATEGORY_ALL;
            selectedLabel = "Semua";
        }
        categoryAdapter.submitList(categories, selectedCategoryId);

        List<Channel> filtered = ChannelFilter.filterAndSort(
                allPlaylistChannels,
                selectedCategoryId,
                searchQuery,
                prefs.getSortMode(),
                favs,
                history,
                pinConfigured,
                sessionUnlocked,
                lockedCats);

        String titlePrefix = selectedLabel;
        if (searchQuery != null && !searchQuery.trim().isEmpty()) {
            titlePrefix += " • Pencarian \"" + searchQuery.trim() + "\"";
        }
        sectionTitleView.setText(titlePrefix + " (" + filtered.size() + ")");
        sortBtn.setText(getSortButtonLabel());

        channelAdapter.submitData(
                filtered,
                favs,
                history,
                currentEpg,
                ChannelFilter.CATEGORY_HISTORY.equals(selectedCategoryId));

        if (scrollToTop && !filtered.isEmpty()) {
            channelRecycler.scrollToPosition(0);
        }

        if (filtered.isEmpty()) {
            channelRecycler.setVisibility(View.GONE);
            emptyStateCard.setVisibility(View.VISIBLE);
            configureContextualEmptyState();
        } else {
            emptyStateCard.setVisibility(View.GONE);
            channelRecycler.setVisibility(View.VISIBLE);
        }
    }

    private void configureContextualEmptyState() {
        emptySecondaryBtn.setVisibility(View.VISIBLE);
        emptySecondaryBtn.setText("Kelola Playlist");
        emptySecondaryBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SwadayaDialogs.showPlaylistManagerDialog(MainActivity.this, playlistRepo, MainActivity.this);
            }
        });

        if (searchQuery != null && !searchQuery.trim().isEmpty()) {
            emptyTitleView.setText("Tidak Ada Saluran yang Cocok");
            emptyDescView.setText("Tidak ditemukan saluran atau grup dengan kata kunci \"" + searchQuery.trim() + "\".");
            emptyPrimaryBtn.setVisibility(View.VISIBLE);
            emptyPrimaryBtn.setText("Hapus Pencarian");
            emptyPrimaryBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    searchInput.setText("");
                }
            });
            emptySecondaryBtn.setVisibility(View.GONE);
        } else if (ChannelFilter.CATEGORY_FAVORITES.equals(selectedCategoryId)) {
            emptyTitleView.setText("Belum Ada Saluran Favorit");
            emptyDescView.setText("Tekan tahan tombol OK pada kartu saluran atau ketuk ikon bintang di pemutar untuk menandai saluran favorit.");
            emptyPrimaryBtn.setVisibility(View.VISIBLE);
            emptyPrimaryBtn.setText("Lihat Semua Saluran");
            emptyPrimaryBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectedCategoryId = ChannelFilter.CATEGORY_ALL;
                    refreshBrowseLists(true);
                }
            });
            emptySecondaryBtn.setVisibility(View.GONE);
        } else if (ChannelFilter.CATEGORY_HISTORY.equals(selectedCategoryId)) {
            emptyTitleView.setText("Belum Ada Riwayat Tontonan");
            emptyDescView.setText("Saluran yang Anda tonton (hingga 50 terakhir) akan muncul di sini lengkap dengan waktu menonton.");
            emptyPrimaryBtn.setVisibility(View.VISIBLE);
            emptyPrimaryBtn.setText("Mulai Jelajahi Saluran");
            emptyPrimaryBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectedCategoryId = ChannelFilter.CATEGORY_ALL;
                    refreshBrowseLists(true);
                }
            });
            emptySecondaryBtn.setVisibility(View.GONE);
        } else {
            emptyTitleView.setText("Tidak Ada Saluran untuk Ditampilkan");
            emptyDescView.setText(prefs.isPinConfigured() && !PinManager.isSessionUnlocked()
                    ? "Saluran pada playlist ini mungkin tersembunyi oleh PIN Kontrol Orang Tua atau playlist sedang kosong."
                    : "Daftar putar aktif belum memiliki saluran yang dapat ditampilkan.");
            emptyPrimaryBtn.setVisibility(View.VISIBLE);
            emptyPrimaryBtn.setText("Segarkan Playlist");
            emptyPrimaryBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (activeMeta != null) {
                        setStatusBanner(true, "Menyegarkan playlist...");
                        playlistRepo.refreshPlaylist(activeMeta, new PlaylistRepository.Callback<PlaylistRepository.ActivePlaylistData>() {
                            @Override
                            public void onSuccess(PlaylistRepository.ActivePlaylistData result) {
                                setStatusBanner(false, "");
                                applyLoadedPlaylist(result, true);
                            }

                            @Override
                            public void onError(String messageId) {
                                setStatusBanner(false, "");
                                showPlaylistLoadError(messageId);
                            }
                        });
                    }
                }
            });
        }
    }

    private void showPlaylistLoadError(String message) {
        showBrowseScreen();
        channelRecycler.setVisibility(View.GONE);
        emptyStateCard.setVisibility(View.VISIBLE);
        emptyTitleView.setText("Gagal Memuat Playlist");
        emptyDescView.setText(message);
        emptyPrimaryBtn.setVisibility(View.VISIBLE);
        emptyPrimaryBtn.setText("Coba Lagi");
        emptyPrimaryBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                PlaylistMeta active = prefs.getActivePlaylist();
                if (active != null) {
                    setStatusBanner(true, "Mencoba memuat ulang...");
                    playlistRepo.refreshPlaylist(active, new PlaylistRepository.Callback<PlaylistRepository.ActivePlaylistData>() {
                        @Override
                        public void onSuccess(PlaylistRepository.ActivePlaylistData result) {
                            setStatusBanner(false, "");
                            applyLoadedPlaylist(result, true);
                        }

                        @Override
                        public void onError(String err) {
                            setStatusBanner(false, "");
                            showPlaylistLoadError(err);
                        }
                    });
                } else {
                    showWelcomeScreen();
                }
            }
        });
        emptySecondaryBtn.setVisibility(View.VISIBLE);
        emptySecondaryBtn.setText("Kelola Playlist");
        emptySecondaryBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SwadayaDialogs.showPlaylistManagerDialog(MainActivity.this, playlistRepo, MainActivity.this);
            }
        });
        emptyPrimaryBtn.requestFocus();
    }

    private void handleToggleCategoryLockWithPin(final String categoryName) {
        if (categoryName == null || categoryName.isEmpty()) {
            return;
        }
        if (!prefs.isPinConfigured()) {
            SwadayaDialogs.showSetupNewPinDialog(this, prefs, new Runnable() {
                @Override
                public void run() {
                    prefs.toggleCategoryLock(categoryName);
                    refreshBrowseLists(true);
                }
            });
            return;
        }
        if (PinManager.isSessionUnlocked()) {
            boolean nowLocked = prefs.toggleCategoryLock(categoryName);
            refreshBrowseLists(false);
            SwadayaDialogs.showMessageDialog(
                    this,
                    nowLocked ? "Kategori Dikunci" : "Kunci Kategori Dibuka",
                    "Kategori \"" + categoryName + "\" kini "
                            + (nowLocked ? "akan disembunyikan setiap kali sesi PIN terkunci." : "tidak lagi dikunci secara manual."),
                    null,
                    null);
        } else {
            SwadayaDialogs.showUnlockSessionPinDialog(this, prefs, new Runnable() {
                @Override
                public void run() {
                    prefs.toggleCategoryLock(categoryName);
                    refreshBrowseLists(false);
                }
            });
        }
    }

    private void openPlayerForChannel(Channel channel) {
        if (channel == null) {
            return;
        }
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra(PlayerActivity.EXTRA_CHANNEL_KEY, channel.getStableKey());
        intent.putExtra(PlayerActivity.EXTRA_CATEGORY_ID, selectedCategoryId);
        startActivityForResult(intent, REQ_PLAYER);
    }

    private void openSettingsScreen() {
        Intent intent = new Intent(this, SettingsActivity.class);
        startActivityForResult(intent, REQ_SETTINGS);
    }

    private void refreshLiveAccentStyling() {
        int accent = ThemeManager.getAccentColor(this);
        if (welcomeBrandBadge != null) {
            welcomeBrandBadge.setBackground(ThemeManager.createRoundedRect(accent, 0, 0, ThemeManager.dp(this, 10f)));
        }
        if (browseBrandBadge != null) {
            browseBrandBadge.setBackground(ThemeManager.createRoundedRect(accent, 0, 0, ThemeManager.dp(this, 10f)));
        }
        if (activePlaylistBadge != null) {
            activePlaylistBadge.setTextColor(accent);
        }
        if (searchInput != null) {
            searchInput.setBackground(ThemeManager.createInputDrawable(this, 12f));
        }
        TextView[] toolbarBtns = new TextView[]{
                welcomeSettingsBtn, clearSearchBtn, sortBtn, playlistBtn, epgGuideBtn, settingsBtn, pinSessionBtn
        };
        for (TextView btn : toolbarBtns) {
            if (btn != null) {
                btn.setBackground(ThemeManager.createSecondaryButtonDrawable(this, 12f));
            }
        }
        if (welcomeQrCard != null) {
            welcomeQrCard.setBackground(ThemeManager.createFocusableCardDrawable(this, 16f, true));
        }
        View[] otherWelcome = new View[]{welcomeUrlCard, welcomeFileCard, welcomeSampleCard};
        for (View card : otherWelcome) {
            if (card != null) {
                card.setBackground(ThemeManager.createFocusableCardDrawable(this, 16f, false));
            }
        }
        if (categoryAdapter != null) {
            categoryAdapter.notifyDataSetChanged();
        }
        if (channelAdapter != null) {
            channelAdapter.notifyDataSetChanged();
        }
    }

    private void setStatusBanner(boolean visible, String message) {
        if (loadingBanner == null) {
            return;
        }
        if (visible) {
            loadingBannerText.setText(message);
            loadingBanner.setVisibility(View.VISIBLE);
        } else {
            loadingBanner.setVisibility(View.GONE);
        }
    }

    // --- PlaylistManagerHost actions ---

    @Override
    public void onRequestAddQr() {
        SwadayaDialogs.showQrPhoneDialog(this, new SwadayaDialogs.QrSubmitCallback() {
            @Override
            public void onReceived(String name, String playlistUrl, String epgUrl, String directM3uText) {
                if (playlistUrl != null && (playlistUrl.startsWith("http://") || playlistUrl.startsWith("https://"))) {
                    setStatusBanner(true, "Mengunduh playlist kiriman HP...");
                    playlistRepo.addPlaylistFromUrl(
                            name,
                            playlistUrl,
                            epgUrl,
                            PlaylistMeta.SOURCE_QR,
                            playlistLoadCallback());
                } else if (directM3uText != null && !directM3uText.isEmpty()) {
                    setStatusBanner(true, "Memproses teks M3U dari HP...");
                    playlistRepo.addPlaylistFromRawContent(
                            name,
                            directM3uText,
                            epgUrl,
                            PlaylistMeta.SOURCE_QR,
                            "qr://teks-langsung",
                            playlistLoadCallback());
                }
            }
        });
    }

    @Override
    public void onRequestAddUrl() {
        SwadayaDialogs.showAddUrlDialog(this, new SwadayaDialogs.UrlSubmitCallback() {
            @Override
            public void onSubmit(final String name, final String playlistUrl, final String epgUrl) {
                setStatusBanner(true, "Mengunduh playlist dari URL...");
                playlistRepo.addPlaylistFromUrl(
                        name,
                        playlistUrl,
                        epgUrl,
                        PlaylistMeta.SOURCE_URL,
                        new PlaylistRepository.Callback<PlaylistRepository.ActivePlaylistData>() {
                            @Override
                            public void onSuccess(PlaylistRepository.ActivePlaylistData result) {
                                setStatusBanner(false, "");
                                applyLoadedPlaylist(result, true);
                            }

                            @Override
                            public void onError(String messageId) {
                                setStatusBanner(false, "");
                                SwadayaDialogs.showMessageDialog(
                                        MainActivity.this,
                                        "Gagal Mengunduh URL Playlist",
                                        messageId,
                                        "Coba Lagi",
                                        new Runnable() {
                                            @Override
                                            public void run() {
                                                setStatusBanner(true, "Mencoba ulang mengunduh URL...");
                                                playlistRepo.addPlaylistFromUrl(
                                                        name, playlistUrl, epgUrl, PlaylistMeta.SOURCE_URL, playlistLoadCallback());
                                            }
                                        });
                            }
                        });
            }
        });
    }

    @Override
    public void onRequestOpenFile() {
        final Intent docIntent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        docIntent.addCategory(Intent.CATEGORY_OPENABLE);
        docIntent.setType("*/*");
        PackageManager pm = getPackageManager();
        boolean hasSystemPicker = docIntent.resolveActivity(pm) != null;

        SwadayaDialogs.showOpenFileDialog(this, hasSystemPicker, new SwadayaDialogs.LocalPathCallback() {
            @Override
            public void onOpenSystemPicker() {
                try {
                    startActivityForResult(docIntent, REQ_OPEN_M3U_FILE);
                } catch (Exception e) {
                    SwadayaDialogs.showMessageDialog(
                            MainActivity.this,
                            "Pemilih Berkas Tidak Tersedia",
                            "Tidak dapat membuka pemilih dokumen sistem. Gunakan kolom lokasi berkas lokal atau kirim via QR HP.",
                            null,
                            null);
                }
            }

            @Override
            public void onLoadPath(String path, String customName) {
                setStatusBanner(true, "Membaca berkas M3U lokal...");
                playlistRepo.addPlaylistFromLocalPath(path, customName, playlistLoadCallback());
            }
        });
    }

    @Override
    public void onRequestLoadSample() {
        setStatusBanner(true, "Memuat Contoh (stream tes publik)...");
        playlistRepo.addOrActivateSamplePlaylist(playlistLoadCallback());
    }

    @Override
    public void onActivePlaylistUpdated(PlaylistRepository.ActivePlaylistData data) {
        selectedCategoryId = ChannelFilter.CATEGORY_ALL;
        applyLoadedPlaylist(data, true);
    }

    @Override
    public void onAllPlaylistsDeleted() {
        activeMeta = null;
        allPlaylistChannels = Collections.emptyList();
        currentEpg = EpgSchedule.EMPTY;
        showWelcomeScreen();
    }

    @Override
    public void onShowStatus(String message) {
        SwadayaDialogs.showMessageDialog(this, "Informasi Playlist", message, null, null);
    }

    private PlaylistRepository.Callback<PlaylistRepository.ActivePlaylistData> playlistLoadCallback() {
        return new PlaylistRepository.Callback<PlaylistRepository.ActivePlaylistData>() {
            @Override
            public void onSuccess(PlaylistRepository.ActivePlaylistData result) {
                setStatusBanner(false, "");
                selectedCategoryId = ChannelFilter.CATEGORY_ALL;
                applyLoadedPlaylist(result, true);
            }

            @Override
            public void onError(String messageId) {
                setStatusBanner(false, "");
                SwadayaDialogs.showMessageDialog(
                        MainActivity.this,
                        "Tidak Dapat Memuat Playlist",
                        messageId,
                        null,
                        null);
            }
        };
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_OPEN_M3U_FILE && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) {
                try {
                    int flags = data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION;
                    if (flags != 0) {
                        getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    }
                } catch (Exception ignored) {
                }
                setStatusBanner(true, "Membaca berkas M3U...");
                playlistRepo.addPlaylistFromContentUri(uri, playlistLoadCallback());
            }
        } else if (requestCode == REQ_SETTINGS) {
            refreshLiveAccentStyling();
            if (prefs.getPlaylists().isEmpty()) {
                onAllPlaylistsDeleted();
            } else {
                playlistRepo.loadActivePlaylist(false, new PlaylistRepository.Callback<PlaylistRepository.ActivePlaylistData>() {
                    @Override
                    public void onSuccess(PlaylistRepository.ActivePlaylistData result) {
                        if (result != null) {
                            applyLoadedPlaylist(result, false);
                        } else {
                            onAllPlaylistsDeleted();
                        }
                    }

                    @Override
                    public void onError(String messageId) {
                    }
                });
            }
        } else if (requestCode == REQ_PLAYER) {
            refreshBrowseLists(false);
        }
    }

    @Override
    public void onBackPressed() {
        if (browseContainer != null && browseContainer.getVisibility() == View.VISIBLE) {
            if (searchQuery != null && !searchQuery.isEmpty()) {
                searchInput.setText("");
                return;
            }
            if (!ChannelFilter.CATEGORY_ALL.equals(selectedCategoryId)) {
                selectedCategoryId = ChannelFilter.CATEGORY_ALL;
                refreshBrowseLists(true);
                return;
            }
        }
        super.onBackPressed();
    }

    public List<String> getAllActiveGroupNames() {
        Set<String> set = new LinkedHashSet<>();
        for (Channel ch : allPlaylistChannels) {
            set.add(ch.getGroup());
        }
        return new ArrayList<>(set);
    }
}
