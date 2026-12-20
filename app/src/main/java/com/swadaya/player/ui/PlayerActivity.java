package com.swadaya.player.ui;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.TrackGroup;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;

import com.swadaya.player.data.AppPrefs;
import com.swadaya.player.data.ChannelFilter;
import com.swadaya.player.data.EpgRepository;
import com.swadaya.player.data.PlaylistRepository;
import com.swadaya.player.model.Channel;
import com.swadaya.player.model.EpgProgram;
import com.swadaya.player.model.EpgSchedule;
import com.swadaya.player.model.HistoryEntry;
import com.swadaya.player.model.NowNextEpg;
import com.swadaya.player.net.HttpHelper;
import com.swadaya.player.security.PinManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@OptIn(markerClass = UnstableApi.class)
public final class PlayerActivity extends Activity {
    public static final String EXTRA_CHANNEL_KEY = "extra_channel_key";
    public static final String EXTRA_CATEGORY_ID = "extra_category_id";

    private static final String STATE_CURRENT_KEY = "state_current_channel_key";
    private static final String STATE_PREVIOUS_KEY = "state_previous_channel_key";
    private static final String STATE_RESIZE_IDX = "state_resize_idx";

    private static final long PASSIVE_BANNER_TIMEOUT_MS = 5_000L;
    private static final long INTERACTIVE_OSD_TIMEOUT_MS = 7_000L;
    private static final long NUMBER_JUMP_DELAY_MS = 1_400L;
    private static final int MAX_AUTO_RETRIES = 3;

    private static final int OSD_HIDDEN = 0;
    private static final int OSD_PASSIVE = 1;
    private static final int OSD_INTERACTIVE = 2;

    private PlaylistRepository playlistRepo;
    private EpgRepository epgRepo;
    private AppPrefs prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat clockFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());

    private ExoPlayer exoPlayer;
    private PlayerView playerView;

    // Top overlay bar
    private LinearLayout topOsdBar;
    private TextView aspectTopBadge;
    private TextView sleepTopBadge;
    private TextView clockView;

    // Number entry & toast pill (top-right)
    private TextView numberJumpPill;
    private TextView feedbackToastPill;

    // Center buffering & error overlays
    private LinearLayout bufferingPill;
    private TextView bufferingLabel;

    private LinearLayout errorCard;
    private TextView errorTitleView;
    private TextView errorDetailView;
    private TextView errorRetryBtn;
    private TextView errorNextChBtn;
    private TextView errorExitBtn;

    // Bottom OSD card
    private LinearLayout bottomOsdCard;
    private FrameLayout osdLogoTile;
    private ImageView osdLogoImage;
    private TextView osdMonogramText;
    private TextView osdChannelNumber;
    private TextView osdChannelName;
    private TextView osdGroupBadge;
    private TextView osdNowEpg;
    private View osdEpgProgressTrack;
    private View osdEpgProgressFill;
    private TextView osdNextEpg;

    private HorizontalScrollView controlsScroll;
    private TextView btnFavorite;
    private TextView btnAspectRatio;
    private TextView btnAudioTrack;
    private TextView btnSubtitleTrack;
    private TextView btnEpgSchedule;
    private TextView btnSleepTimer;
    private TextView btnPrevChannel;

    // Playback & navigation state
    private List<Channel> zappingChannels = new ArrayList<>();
    private int currentIndex = 0;
    private String currentChannelKey = "";
    private String previousChannelKey = "";
    private int osdState = OSD_PASSIVE;
    private int resizeModeIndex = 0; // 0 = FIT (Pas), 1 = FILL (Penuh), 2 = ZOOM (Perbesar)
    private int autoRetryCount = 0;

    private final StringBuilder digitBuffer = new StringBuilder(5);
    private long sleepDeadlineElapsedMs = 0L;
    private int sleepSelectionMinutes = 0;

    private final Runnable autoHideOsdRunnable = new Runnable() {
        @Override
        public void run() {
            setOsdState(OSD_HIDDEN);
        }
    };

    private final Runnable clockTickRunnable = new Runnable() {
        @Override
        public void run() {
            updateClockAndSleepLabels();
            handler.postDelayed(this, 15_000L);
        }
    };

    private final Runnable commitNumberJumpRunnable = new Runnable() {
        @Override
        public void run() {
            commitPendingNumberJump();
        }
    };

    private final Runnable hideToastRunnable = new Runnable() {
        @Override
        public void run() {
            if (feedbackToastPill != null) {
                feedbackToastPill.setVisibility(View.GONE);
            }
        }
    };

    private Runnable pendingRetryRunnable = null;

    private final Runnable sleepCheckRunnable = new Runnable() {
        @Override
        public void run() {
            if (sleepDeadlineElapsedMs <= 0L) {
                return;
            }
            long remainingMs = sleepDeadlineElapsedMs - android.os.SystemClock.elapsedRealtime();
            if (remainingMs <= 0L) {
                sleepDeadlineElapsedMs = 0L;
                sleepSelectionMinutes = 0;
                releasePlayer();
                finish();
                return;
            }
            updateClockAndSleepLabels();
            handler.postDelayed(this, 10_000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        playlistRepo = PlaylistRepository.getInstance(this);
        epgRepo = EpgRepository.getInstance(this);
        prefs = playlistRepo.getPrefs();

        previousChannelKey = prefs.getPreviousChannelKey();
        if (savedInstanceState != null) {
            currentChannelKey = savedInstanceState.getString(STATE_CURRENT_KEY, "");
            previousChannelKey = savedInstanceState.getString(STATE_PREVIOUS_KEY, previousChannelKey);
            resizeModeIndex = savedInstanceState.getInt(STATE_RESIZE_IDX, 0);
        } else if (getIntent() != null) {
            currentChannelKey = getIntent().getStringExtra(EXTRA_CHANNEL_KEY);
            if (currentChannelKey == null) {
                currentChannelKey = "";
            }
        }

        loadAccessibleChannelList();
        buildUi();

        if (zappingChannels.isEmpty()) {
            showFatalEmptyError();
        } else {
            resolveInitialChannelIndex();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        handler.post(clockTickRunnable);
        if (!zappingChannels.isEmpty()) {
            initializePlayerAndPlayCurrent();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacks(clockTickRunnable);
        handler.removeCallbacks(autoHideOsdRunnable);
        handler.removeCallbacks(commitNumberJumpRunnable);
        cancelPendingAutoRetry();
        releasePlayer();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(sleepCheckRunnable);
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_CURRENT_KEY, currentChannelKey);
        outState.putString(STATE_PREVIOUS_KEY, previousChannelKey);
        outState.putInt(STATE_RESIZE_IDX, resizeModeIndex);
    }

    private void loadAccessibleChannelList() {
        List<Channel> all = playlistRepo.getActiveChannelsBlocking();
        zappingChannels = new ArrayList<>(ChannelFilter.filterAccessibleChannels(
                all,
                prefs.isPinConfigured(),
                PinManager.isSessionUnlocked(),
                prefs.getLockedCategories()));
    }

    private void resolveInitialChannelIndex() {
        currentIndex = 0;
        if (currentChannelKey != null && !currentChannelKey.isEmpty()) {
            for (int i = 0; i < zappingChannels.size(); i++) {
                if (currentChannelKey.equals(zappingChannels.get(i).getStableKey())) {
                    currentIndex = i;
                    return;
                }
            }
        }
        currentChannelKey = zappingChannels.get(0).getStableKey();
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.setClipChildren(false);
        root.setClipToPadding(false);

        // 1. Media3 PlayerView
        playerView = new PlayerView(this);
        playerView.setUseController(false);
        playerView.setBackgroundColor(Color.BLACK);
        playerView.setShutterBackgroundColor(Color.BLACK);
        playerView.setKeepScreenOn(true);
        applyResizeModeToView();
        root.addView(playerView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 2. Top Status Bar (Brand + Aspect + Sleep Timer + Clock)
        topOsdBar = new LinearLayout(this);
        topOsdBar.setOrientation(LinearLayout.HORIZONTAL);
        topOsdBar.setGravity(Gravity.CENTER_VERTICAL);
        int topPadH = ThemeManager.dp(this, 22f);
        int topPadV = ThemeManager.dp(this, 12f);
        topOsdBar.setPadding(topPadH, topPadV, topPadH, topPadV);
        topOsdBar.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.COLOR_SURFACE_GLASS,
                ThemeManager.COLOR_BORDER,
                ThemeManager.dp(this, 1f),
                ThemeManager.dp(this, 16f)));

        TextView brandPill = new TextView(this);
        brandPill.setText("▶  Swadaya Player");
        brandPill.setTextColor(ThemeManager.getAccentColor(this));
        brandPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        brandPill.setTypeface(Typeface.DEFAULT_BOLD);
        brandPill.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topOsdBar.addView(brandPill);

        aspectTopBadge = createTopPillBadge();
        topOsdBar.addView(aspectTopBadge);

        sleepTopBadge = createTopPillBadge();
        sleepTopBadge.setVisibility(View.GONE);
        topOsdBar.addView(sleepTopBadge);

        clockView = new TextView(this);
        clockView.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        clockView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        clockView.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams clkLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clkLp.leftMargin = ThemeManager.dp(this, 14f);
        clockView.setLayoutParams(clkLp);
        topOsdBar.addView(clockView);

        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        topLp.gravity = Gravity.TOP;
        int outerMarginH = ThemeManager.dp(this, 32f);
        int outerMarginV = ThemeManager.dp(this, 22f);
        topLp.setMargins(outerMarginH, outerMarginV, outerMarginH, 0);
        root.addView(topOsdBar, topLp);

        // 3. Number Jump Pill & Quick Feedback Pill (top-right under top bar)
        numberJumpPill = new TextView(this);
        numberJumpPill.setTextColor(ThemeManager.COLOR_TEXT_ON_ACCENT);
        numberJumpPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        numberJumpPill.setTypeface(Typeface.DEFAULT_BOLD);
        int njH = ThemeManager.dp(this, 20f);
        int njV = ThemeManager.dp(this, 12f);
        numberJumpPill.setPadding(njH, njV, njH, njV);
        numberJumpPill.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.getAccentColor(this),
                ThemeManager.COLOR_TEXT_PRIMARY,
                ThemeManager.dp(this, 2f),
                ThemeManager.dp(this, 14f)));
        numberJumpPill.setVisibility(View.GONE);
        FrameLayout.LayoutParams njLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        njLp.gravity = Gravity.TOP | Gravity.END;
        njLp.setMargins(0, ThemeManager.dp(this, 82f), outerMarginH, 0);
        root.addView(numberJumpPill, njLp);

        feedbackToastPill = new TextView(this);
        feedbackToastPill.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        feedbackToastPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        feedbackToastPill.setTypeface(Typeface.DEFAULT_BOLD);
        feedbackToastPill.setPadding(ThemeManager.dp(this, 18f), ThemeManager.dp(this, 10f), ThemeManager.dp(this, 18f), ThemeManager.dp(this, 10f));
        feedbackToastPill.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.COLOR_SURFACE_GLASS,
                ThemeManager.getAccentColor(this),
                ThemeManager.dp(this, 1.5f),
                ThemeManager.dp(this, 99f)));
        feedbackToastPill.setVisibility(View.GONE);
        FrameLayout.LayoutParams fbLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fbLp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        fbLp.topMargin = ThemeManager.dp(this, 82f);
        root.addView(feedbackToastPill, fbLp);

        // 4. Center Buffering Pill
        bufferingPill = new LinearLayout(this);
        bufferingPill.setOrientation(LinearLayout.HORIZONTAL);
        bufferingPill.setGravity(Gravity.CENTER_VERTICAL);
        bufferingPill.setPadding(ThemeManager.dp(this, 22f), ThemeManager.dp(this, 14f), ThemeManager.dp(this, 22f), ThemeManager.dp(this, 14f));
        bufferingPill.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.COLOR_SURFACE_GLASS,
                ThemeManager.COLOR_BORDER,
                ThemeManager.dp(this, 1.5f),
                ThemeManager.dp(this, 99f)));
        bufferingPill.setVisibility(View.GONE);

        ProgressBar spinner = new ProgressBar(this);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(
                ThemeManager.dp(this, 24f), ThemeManager.dp(this, 24f));
        spLp.rightMargin = ThemeManager.dp(this, 12f);
        spinner.setLayoutParams(spLp);

        bufferingLabel = new TextView(this);
        bufferingLabel.setText("Memuat siaran...");
        bufferingLabel.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        bufferingLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        bufferingLabel.setTypeface(Typeface.DEFAULT_BOLD);

        bufferingPill.addView(spinner);
        bufferingPill.addView(bufferingLabel);
        FrameLayout.LayoutParams bufLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bufLp.gravity = Gravity.CENTER;
        root.addView(bufferingPill, bufLp);

        // 5. Center Error Card (Indonesian message + Auto-retry status + Coba lagi)
        errorCard = new LinearLayout(this);
        errorCard.setOrientation(LinearLayout.VERTICAL);
        errorCard.setGravity(Gravity.CENTER_HORIZONTAL);
        errorCard.setClipChildren(false);
        errorCard.setClipToPadding(false);
        int errPad = ThemeManager.dp(this, 26f);
        errorCard.setPadding(errPad, ThemeManager.dp(this, 22f), errPad, ThemeManager.dp(this, 22f));
        errorCard.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.COLOR_SURFACE,
                ThemeManager.COLOR_DANGER,
                ThemeManager.dp(this, 2f),
                ThemeManager.dp(this, 20f)));
        errorCard.setVisibility(View.GONE);

        errorTitleView = new TextView(this);
        errorTitleView.setText("Siaran Tidak Dapat Diputar");
        errorTitleView.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        errorTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f);
        errorTitleView.setTypeface(Typeface.DEFAULT_BOLD);
        errorTitleView.setGravity(Gravity.CENTER);
        errorCard.addView(errorTitleView);

        errorDetailView = new TextView(this);
        errorDetailView.setTextColor(ThemeManager.COLOR_TEXT_SECONDARY);
        errorDetailView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        errorDetailView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams edLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        edLp.topMargin = ThemeManager.dp(this, 8f);
        errorDetailView.setLayoutParams(edLp);
        errorCard.addView(errorDetailView);

        LinearLayout errBtns = new LinearLayout(this);
        errBtns.setOrientation(LinearLayout.HORIZONTAL);
        errBtns.setGravity(Gravity.CENTER);
        errBtns.setClipChildren(false);
        errBtns.setClipToPadding(false);
        LinearLayout.LayoutParams ebLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ebLp.topMargin = ThemeManager.dp(this, 18f);
        errBtns.setLayoutParams(ebLp);

        errorRetryBtn = SwadayaDialogs.createActionButton(this, "Coba Lagi", true);
        errorNextChBtn = SwadayaDialogs.createActionButton(this, "Saluran Berikutnya", false);
        errorExitBtn = SwadayaDialogs.createActionButton(this, "Kembali", false);

        LinearLayout.LayoutParams nextLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nextLp.leftMargin = ThemeManager.dp(this, 10f);
        errorNextChBtn.setLayoutParams(nextLp);

        LinearLayout.LayoutParams exLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        exLp.leftMargin = ThemeManager.dp(this, 10f);
        errorExitBtn.setLayoutParams(exLp);

        errorRetryBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cancelPendingAutoRetry();
                autoRetryCount = 0;
                errorCard.setVisibility(View.GONE);
                playCurrentChannel(false);
            }
        });
        errorNextChBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchRelativeChannel(1);
            }
        });
        errorExitBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        errBtns.addView(errorRetryBtn);
        errBtns.addView(errorNextChBtn);
        errBtns.addView(errorExitBtn);
        errorCard.addView(errBtns);

        FrameLayout.LayoutParams errCardLp = new FrameLayout.LayoutParams(
                ThemeManager.dp(this, 540f), ViewGroup.LayoutParams.WRAP_CONTENT);
        errCardLp.gravity = Gravity.CENTER;
        root.addView(errorCard, errCardLp);

        // 6. Bottom OSD Info & Interactive Controls Card
        bottomOsdCard = new LinearLayout(this);
        bottomOsdCard.setOrientation(LinearLayout.VERTICAL);
        bottomOsdCard.setClipChildren(false);
        bottomOsdCard.setClipToPadding(false);
        int bPadH = ThemeManager.dp(this, 22f);
        int bPadV = ThemeManager.dp(this, 16f);
        bottomOsdCard.setPadding(bPadH, bPadV, bPadH, bPadV);
        bottomOsdCard.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.COLOR_SURFACE_GLASS,
                ThemeManager.COLOR_BORDER,
                ThemeManager.dp(this, 1.5f),
                ThemeManager.dp(this, 20f)));

        LinearLayout infoRow = new LinearLayout(this);
        infoRow.setOrientation(LinearLayout.HORIZONTAL);
        infoRow.setGravity(Gravity.CENTER_VERTICAL);

        int logoSize = ThemeManager.dp(this, 58f);
        osdLogoTile = new FrameLayout(this);
        LinearLayout.LayoutParams ltLp = new LinearLayout.LayoutParams(logoSize, logoSize);
        ltLp.rightMargin = ThemeManager.dp(this, 16f);
        osdLogoTile.setLayoutParams(ltLp);

        osdLogoImage = new ImageView(this);
        osdLogoImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int iPad = ThemeManager.dp(this, 6f);
        osdLogoImage.setPadding(iPad, iPad, iPad, iPad);
        osdLogoImage.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        osdMonogramText = new TextView(this);
        osdMonogramText.setGravity(Gravity.CENTER);
        osdMonogramText.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        osdMonogramText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f);
        osdMonogramText.setTypeface(Typeface.DEFAULT_BOLD);
        osdMonogramText.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        osdLogoTile.addView(osdLogoImage);
        osdLogoTile.addView(osdMonogramText);
        infoRow.addView(osdLogoTile);

        LinearLayout metaCol = new LinearLayout(this);
        metaCol.setOrientation(LinearLayout.VERTICAL);
        metaCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout chHeader = new LinearLayout(this);
        chHeader.setOrientation(LinearLayout.HORIZONTAL);
        chHeader.setGravity(Gravity.CENTER_VERTICAL);

        osdChannelNumber = new TextView(this);
        osdChannelNumber.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        osdChannelNumber.setTypeface(Typeface.DEFAULT_BOLD);
        osdChannelNumber.setTextColor(ThemeManager.getAccentColor(this));
        LinearLayout.LayoutParams cnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cnLp.rightMargin = ThemeManager.dp(this, 10f);
        osdChannelNumber.setLayoutParams(cnLp);

        osdChannelName = new TextView(this);
        osdChannelName.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        osdChannelName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f);
        osdChannelName.setTypeface(Typeface.DEFAULT_BOLD);
        osdChannelName.setSingleLine(true);
        osdChannelName.setEllipsize(TextUtils.TruncateAt.END);
        osdChannelName.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        osdGroupBadge = new TextView(this);
        osdGroupBadge.setTextColor(ThemeManager.COLOR_TEXT_SECONDARY);
        osdGroupBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        osdGroupBadge.setPadding(ThemeManager.dp(this, 10f), ThemeManager.dp(this, 4f), ThemeManager.dp(this, 10f), ThemeManager.dp(this, 4f));
        osdGroupBadge.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.COLOR_BG_DEEP,
                ThemeManager.COLOR_BORDER,
                ThemeManager.dp(this, 1f),
                ThemeManager.dp(this, 99f)));

        chHeader.addView(osdChannelNumber);
        chHeader.addView(osdChannelName);
        chHeader.addView(osdGroupBadge);
        metaCol.addView(chHeader);

        osdNowEpg = new TextView(this);
        osdNowEpg.setTextColor(ThemeManager.COLOR_TEXT_SECONDARY);
        osdNowEpg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        osdNowEpg.setSingleLine(true);
        osdNowEpg.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nowLp.topMargin = ThemeManager.dp(this, 5f);
        osdNowEpg.setLayoutParams(nowLp);
        metaCol.addView(osdNowEpg);

        // Mini EPG progress bar
        FrameLayout progressFrame = new FrameLayout(this);
        LinearLayout.LayoutParams pfLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ThemeManager.dp(this, 4f));
        pfLp.topMargin = ThemeManager.dp(this, 4f);
        pfLp.bottomMargin = ThemeManager.dp(this, 4f);
        progressFrame.setLayoutParams(pfLp);

        osdEpgProgressTrack = new View(this);
        osdEpgProgressTrack.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.COLOR_BG_DEEP, 0, 0, ThemeManager.dp(this, 2f)));
        progressFrame.addView(osdEpgProgressTrack, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        osdEpgProgressFill = new View(this);
        osdEpgProgressFill.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.getAccentColor(this), 0, 0, ThemeManager.dp(this, 2f)));
        progressFrame.addView(osdEpgProgressFill, new FrameLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT));
        metaCol.addView(progressFrame);

        osdNextEpg = new TextView(this);
        osdNextEpg.setTextColor(ThemeManager.COLOR_TEXT_MUTED);
        osdNextEpg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        osdNextEpg.setSingleLine(true);
        osdNextEpg.setEllipsize(TextUtils.TruncateAt.END);
        metaCol.addView(osdNextEpg);

        infoRow.addView(metaCol);
        bottomOsdCard.addView(infoRow);

        // Interactive D-pad control buttons row
        controlsScroll = new HorizontalScrollView(this);
        controlsScroll.setHorizontalScrollBarEnabled(false);
        controlsScroll.setClipChildren(false);
        controlsScroll.setClipToPadding(false);
        LinearLayout.LayoutParams csLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        csLp.topMargin = ThemeManager.dp(this, 12f);
        controlsScroll.setLayoutParams(csLp);

        LinearLayout controlsRow = new LinearLayout(this);
        controlsRow.setOrientation(LinearLayout.HORIZONTAL);
        controlsRow.setClipChildren(false);
        controlsRow.setClipToPadding(false);
        int p4 = ThemeManager.dp(this, 4f);
        controlsRow.setPadding(p4, p4, p4, p4);

        btnFavorite = createOsdControlButton("☆ Favorit", false);
        btnAspectRatio = createOsdControlButton(getResizeModeLabel(), true);
        btnAudioTrack = createOsdControlButton("Audio", true);
        btnSubtitleTrack = createOsdControlButton("Takarir", true);
        btnEpgSchedule = createOsdControlButton("Jadwal EPG", true);
        btnSleepTimer = createOsdControlButton("Waktu Tidur", true);
        btnPrevChannel = createOsdControlButton("Sebelumnya (0)", true);

        btnFavorite.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleCurrentFavorite();
                resetInteractiveOsdTimer();
            }
        });
        btnAspectRatio.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cycleAspectRatio();
                resetInteractiveOsdTimer();
            }
        });
        btnAudioTrack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openAudioTrackPicker();
            }
        });
        btnSubtitleTrack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSubtitleTrackPicker();
            }
        });
        btnEpgSchedule.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Channel ch = getCurrentChannel();
                if (ch != null) {
                    SwadayaDialogs.showProgramGuideDialog(PlayerActivity.this, ch, epgRepo.getCurrentSchedule());
                }
            }
        });
        btnSleepTimer.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSleepTimerPicker();
            }
        });
        btnPrevChannel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                recallPreviousChannel();
            }
        });

        controlsRow.addView(btnFavorite);
        controlsRow.addView(btnAspectRatio);
        controlsRow.addView(btnAudioTrack);
        controlsRow.addView(btnSubtitleTrack);
        controlsRow.addView(btnEpgSchedule);
        controlsRow.addView(btnSleepTimer);
        controlsRow.addView(btnPrevChannel);
        controlsScroll.addView(controlsRow);
        bottomOsdCard.addView(controlsScroll);

        FrameLayout.LayoutParams botLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        botLp.gravity = Gravity.BOTTOM;
        botLp.setMargins(outerMarginH, 0, outerMarginH, outerMarginV);
        root.addView(bottomOsdCard, botLp);

        setContentView(root);
        updateClockAndSleepLabels();
    }

    private TextView createTopPillBadge() {
        TextView tv = new TextView(this);
        tv.setTextColor(ThemeManager.COLOR_TEXT_SECONDARY);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(ThemeManager.dp(this, 10f), ThemeManager.dp(this, 4f), ThemeManager.dp(this, 10f), ThemeManager.dp(this, 4f));
        tv.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.COLOR_BG_DEEP,
                ThemeManager.COLOR_BORDER,
                ThemeManager.dp(this, 1f),
                ThemeManager.dp(this, 99f)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = ThemeManager.dp(this, 8f);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView createOsdControlButton(String text, boolean addLeftMargin) {
        TextView btn = SwadayaDialogs.createActionButton(this, text, false);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        btn.setPadding(
                ThemeManager.dp(this, 14f),
                ThemeManager.dp(this, 9f),
                ThemeManager.dp(this, 14f),
                ThemeManager.dp(this, 9f));
        if (addLeftMargin) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = ThemeManager.dp(this, 8f);
            btn.setLayoutParams(lp);
        }
        return btn;
    }

    private DefaultLoadControl buildConfiguredLoadControl() {
        String mode = prefs.getBufferMode();
        int minBufferMs;
        int maxBufferMs;
        int playbackMs;
        int rebufferMs;
        if (AppPrefs.BUFFER_SMALL.equals(mode)) {
            minBufferMs = 5_000;
            maxBufferMs = 15_000;
            playbackMs = 1_000;
            rebufferMs = 2_000;
        } else if (AppPrefs.BUFFER_LARGE.equals(mode)) {
            minBufferMs = 30_000;
            maxBufferMs = 90_000;
            playbackMs = 4_000;
            rebufferMs = 8_000;
        } else {
            minBufferMs = 15_000;
            maxBufferMs = 50_000;
            playbackMs = 2_500;
            rebufferMs = 5_000;
        }
        return new DefaultLoadControl.Builder()
                .setBufferDurationsMs(minBufferMs, maxBufferMs, playbackMs, rebufferMs)
                .build();
    }

    private void initializePlayerAndPlayCurrent() {
        releasePlayer();
        exoPlayer = new ExoPlayer.Builder(this)
                .setLoadControl(buildConfiguredLoadControl())
                .build();
        exoPlayer.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (playbackState == Player.STATE_BUFFERING) {
                    if (errorCard.getVisibility() != View.VISIBLE) {
                        bufferingLabel.setText("Memuat siaran...");
                        bufferingPill.setVisibility(View.VISIBLE);
                    }
                } else if (playbackState == Player.STATE_READY) {
                    autoRetryCount = 0;
                    cancelPendingAutoRetry();
                    bufferingPill.setVisibility(View.GONE);
                    errorCard.setVisibility(View.GONE);
                } else if (playbackState == Player.STATE_ENDED) {
                    bufferingPill.setVisibility(View.GONE);
                }
            }

            @Override
            public void onPlayerError(@NonNull PlaybackException error) {
                handlePlaybackError(error);
            }
        });
        playerView.setPlayer(exoPlayer);
        playCurrentChannel(true);
    }

    private void releasePlayer() {
        if (playerView != null) {
            playerView.setPlayer(null);
        }
        if (exoPlayer != null) {
            exoPlayer.release();
            exoPlayer = null;
        }
    }

    private Channel getCurrentChannel() {
        if (zappingChannels.isEmpty()) {
            return null;
        }
        if (currentIndex < 0 || currentIndex >= zappingChannels.size()) {
            currentIndex = 0;
        }
        return zappingChannels.get(currentIndex);
    }

    private void playCurrentChannel(boolean recordInHistory) {
        Channel channel = getCurrentChannel();
        if (channel == null || exoPlayer == null) {
            return;
        }

        cancelPendingAutoRetry();
        errorCard.setVisibility(View.GONE);
        bufferingLabel.setText("Memuat " + channel.getName() + "...");
        bufferingPill.setVisibility(View.VISIBLE);

        if (recordInHistory) {
            if (!currentChannelKey.isEmpty() && !currentChannelKey.equals(channel.getStableKey())) {
                previousChannelKey = currentChannelKey;
            }
            currentChannelKey = channel.getStableKey();
            prefs.recordWatched(HistoryEntry.fromChannel(channel, System.currentTimeMillis()));
        }

        bindOsdMetadata(channel);
        if (osdState != OSD_INTERACTIVE) {
            setOsdState(OSD_PASSIVE);
        } else {
            resetInteractiveOsdTimer();
        }

        // Build per-channel DataSource.Factory with #EXTVLCOPT / #KODIPROP headers
        Map<String, String> chHeaders = channel.getHeaders();
        String userAgent = HttpHelper.DEFAULT_USER_AGENT;
        Map<String, String> extraHeaders = new HashMap<>();
        for (Map.Entry<String, String> entry : chHeaders.entrySet()) {
            if ("User-Agent".equalsIgnoreCase(entry.getKey()) && !entry.getValue().isEmpty()) {
                userAgent = entry.getValue();
            } else if (!entry.getKey().isEmpty() && !entry.getValue().isEmpty()) {
                extraHeaders.put(entry.getKey(), entry.getValue());
            }
        }

        DefaultHttpDataSource.Factory httpFactory = new DefaultHttpDataSource.Factory()
                .setUserAgent(userAgent)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(20_000);
        if (!extraHeaders.isEmpty()) {
            httpFactory.setDefaultRequestProperties(extraHeaders);
        }
        DataSource.Factory dataSourceFactory = new DefaultDataSource.Factory(this, httpFactory);
        DefaultMediaSourceFactory mediaSourceFactory = new DefaultMediaSourceFactory(dataSourceFactory);

        MediaItem mediaItem = MediaItem.fromUri(Uri.parse(channel.getStreamUrl()));
        exoPlayer.stop();
        exoPlayer.setMediaSource(mediaSourceFactory.createMediaSource(mediaItem));
        exoPlayer.prepare();
        exoPlayer.setPlayWhenReady(true);
    }

    private void bindOsdMetadata(Channel channel) {
        LogoLoader.getInstance(this).bindChannelLogo(
                channel, osdLogoTile, osdLogoImage, osdMonogramText, 14f);

        osdChannelNumber.setText(String.format(Locale.ROOT, "%02d", channel.getNumber()));
        osdChannelName.setText(channel.getName());

        String badge = channel.getGroup();
        if (!channel.getQualityBadge().isEmpty()) {
            badge += " • " + channel.getQualityBadge();
        }
        osdGroupBadge.setText(badge);

        boolean fav = prefs.isFavorite(channel.getStableKey());
        btnFavorite.setText(fav ? "★ Favorit" : "☆ Favorit");
        btnFavorite.setTextColor(fav ? ThemeManager.COLOR_GOLD_STAR : ThemeManager.COLOR_TEXT_PRIMARY);

        EpgSchedule schedule = epgRepo.getCurrentSchedule();
        long nowMs = System.currentTimeMillis();
        NowNextEpg nowNext = schedule.getNowNext(channel, nowMs);
        EpgProgram nowProg = nowNext.getNow();
        EpgProgram nextProg = nowNext.getNext();

        if (nowProg != null) {
            osdNowEpg.setText("Sekarang: " + nowProg.getTitle()
                    + " (" + clockFormat.format(new Date(nowProg.getStartMs()))
                    + "–" + clockFormat.format(new Date(nowProg.getEndMs())) + ")");
            final int pct = nowProg.getProgressPercent(nowMs);
            osdEpgProgressTrack.setVisibility(View.VISIBLE);
            osdEpgProgressFill.setVisibility(View.VISIBLE);
            osdEpgProgressTrack.post(new Runnable() {
                @Override
                public void run() {
                    int totalW = osdEpgProgressTrack.getWidth();
                    ViewGroup.LayoutParams lp = osdEpgProgressFill.getLayoutParams();
                    lp.width = Math.max(ThemeManager.dp(PlayerActivity.this, 4f), (totalW * pct) / 100);
                    osdEpgProgressFill.setLayoutParams(lp);
                }
            });
        } else {
            osdNowEpg.setText("Siaran langsung • Tekan OK untuk kendali pemutar");
            osdEpgProgressTrack.setVisibility(View.GONE);
            osdEpgProgressFill.setVisibility(View.GONE);
        }

        if (nextProg != null) {
            osdNextEpg.setText("Berikutnya (" + clockFormat.format(new Date(nextProg.getStartMs())) + "): " + nextProg.getTitle());
        } else {
            osdNextEpg.setText("Atas/Bawah: Ganti saluran • Angka 1–9: Lompat nomor • 0: Saluran sebelumnya");
        }
    }

    private void handlePlaybackError(PlaybackException error) {
        bufferingPill.setVisibility(View.GONE);
        String reason = translatePlaybackErrorId(error);

        if (autoRetryCount < MAX_AUTO_RETRIES) {
            autoRetryCount++;
            long delayMs = 1500L * (1L << (autoRetryCount - 1)); // 1.5s, 3s, 6s exponential backoff
            errorTitleView.setText("Gangguan Siaran — Mencoba Ulang (" + autoRetryCount + "/" + MAX_AUTO_RETRIES + ")");
            errorDetailView.setText(reason + "\nMenghubungkan kembali secara otomatis dalam " + (delayMs / 1000.0) + " detik...");
            errorCard.setVisibility(View.VISIBLE);

            cancelPendingAutoRetry();
            pendingRetryRunnable = new Runnable() {
                @Override
                public void run() {
                    pendingRetryRunnable = null;
                    if (exoPlayer != null && !isFinishing()) {
                        errorCard.setVisibility(View.GONE);
                        playCurrentChannel(false);
                    }
                }
            };
            handler.postDelayed(pendingRetryRunnable, delayMs);
        } else {
            errorTitleView.setText("Gagal Memutar Saluran");
            errorDetailView.setText(reason + "\nTelah mencoba ulang otomatis sebanyak " + MAX_AUTO_RETRIES + " kali.");
            errorCard.setVisibility(View.VISIBLE);
            errorRetryBtn.requestFocus();
        }
    }

    private void cancelPendingAutoRetry() {
        if (pendingRetryRunnable != null) {
            handler.removeCallbacks(pendingRetryRunnable);
            pendingRetryRunnable = null;
        }
    }

    private static String translatePlaybackErrorId(PlaybackException error) {
        if (error == null) {
            return "Terjadi kesalahan pemutaran yang tidak diketahui.";
        }
        switch (error.errorCode) {
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED:
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT:
                return "Koneksi jaringan ke server siaran terputus atau melewati batas waktu.";
            case PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS:
                return "Server saluran menolak permintaan atau tautan siaran sedang tidak aktif.";
            case PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND:
                return "Sumber aliran siaran tidak ditemukan (404).";
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED:
            case PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED:
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED:
            case PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED:
                return "Format daftar manifes atau kontainer video tidak didukung.";
            case PlaybackException.ERROR_CODE_DECODER_INIT_FAILED:
            case PlaybackException.ERROR_CODE_DECODING_FAILED:
            case PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED:
                return "Perangkat TV tidak mendukung codec video/audio saluran ini.";
            default:
                return "Aliran siaran tidak dapat diputar (kode " + error.errorCode + ").";
        }
    }

    private void showFatalEmptyError() {
        topOsdBar.setVisibility(View.GONE);
        bottomOsdCard.setVisibility(View.GONE);
        errorTitleView.setText("Tidak Ada Saluran Tersedia");
        errorDetailView.setText("Daftar putar aktif belum memiliki saluran yang dapat diputar.");
        errorRetryBtn.setVisibility(View.GONE);
        errorNextChBtn.setVisibility(View.GONE);
        errorCard.setVisibility(View.VISIBLE);
        errorExitBtn.requestFocus();
    }

    private void setOsdState(int newState) {
        handler.removeCallbacks(autoHideOsdRunnable);
        osdState = newState;
        if (newState == OSD_HIDDEN) {
            topOsdBar.setVisibility(View.GONE);
            bottomOsdCard.setVisibility(View.GONE);
            controlsScroll.setVisibility(View.GONE);
        } else if (newState == OSD_PASSIVE) {
            updateClockAndSleepLabels();
            Channel ch = getCurrentChannel();
            if (ch != null) {
                bindOsdMetadata(ch);
            }
            topOsdBar.setVisibility(View.VISIBLE);
            bottomOsdCard.setVisibility(View.VISIBLE);
            controlsScroll.setVisibility(View.GONE);
            handler.postDelayed(autoHideOsdRunnable, PASSIVE_BANNER_TIMEOUT_MS);
        } else {
            updateClockAndSleepLabels();
            Channel ch = getCurrentChannel();
            if (ch != null) {
                bindOsdMetadata(ch);
            }
            topOsdBar.setVisibility(View.VISIBLE);
            bottomOsdCard.setVisibility(View.VISIBLE);
            controlsScroll.setVisibility(View.VISIBLE);
            if (!bottomOsdCard.hasFocus()) {
                btnFavorite.requestFocus();
            }
            handler.postDelayed(autoHideOsdRunnable, INTERACTIVE_OSD_TIMEOUT_MS);
        }
    }

    private void resetInteractiveOsdTimer() {
        if (osdState == OSD_INTERACTIVE) {
            handler.removeCallbacks(autoHideOsdRunnable);
            handler.postDelayed(autoHideOsdRunnable, INTERACTIVE_OSD_TIMEOUT_MS);
        }
    }

    private void switchRelativeChannel(int delta) {
        if (zappingChannels.isEmpty()) {
            return;
        }
        autoRetryCount = 0;
        int size = zappingChannels.size();
        currentIndex = ((currentIndex + delta) % size + size) % size;
        playCurrentChannel(true);
    }

    private void recallPreviousChannel() {
        if (zappingChannels.isEmpty()) {
            return;
        }
        if (previousChannelKey == null || previousChannelKey.isEmpty() || previousChannelKey.equals(currentChannelKey)) {
            showQuickFeedback("Belum ada saluran sebelumnya pada sesi ini");
            return;
        }
        for (int i = 0; i < zappingChannels.size(); i++) {
            if (previousChannelKey.equals(zappingChannels.get(i).getStableKey())) {
                autoRetryCount = 0;
                currentIndex = i;
                showQuickFeedback("Kembali ke: " + zappingChannels.get(i).getName());
                playCurrentChannel(true);
                return;
            }
        }
        showQuickFeedback("Saluran sebelumnya tidak ditemukan di playlist aktif");
    }

    private void handleDigitKeyPress(int digit) {
        if (digit == 0 && digitBuffer.length() == 0) {
            recallPreviousChannel();
            return;
        }
        if (digitBuffer.length() >= 5) {
            return;
        }
        digitBuffer.append(digit);
        int targetNum;
        try {
            targetNum = Integer.parseInt(digitBuffer.toString());
        } catch (NumberFormatException e) {
            digitBuffer.setLength(0);
            return;
        }

        Channel preview = findChannelByNumber(targetNum);
        String label = "Saluran " + targetNum + (preview != null ? " • " + preview.getName() : " (tidak ditemukan)");
        numberJumpPill.setText(label);
        numberJumpPill.setVisibility(View.VISIBLE);

        handler.removeCallbacks(commitNumberJumpRunnable);
        handler.postDelayed(commitNumberJumpRunnable, NUMBER_JUMP_DELAY_MS);
    }

    private void commitPendingNumberJump() {
        handler.removeCallbacks(commitNumberJumpRunnable);
        numberJumpPill.setVisibility(View.GONE);
        if (digitBuffer.length() == 0) {
            return;
        }
        int targetNum = 0;
        try {
            targetNum = Integer.parseInt(digitBuffer.toString());
        } catch (NumberFormatException ignored) {
        }
        digitBuffer.setLength(0);
        if (targetNum <= 0) {
            return;
        }
        for (int i = 0; i < zappingChannels.size(); i++) {
            if (zappingChannels.get(i).getNumber() == targetNum) {
                autoRetryCount = 0;
                currentIndex = i;
                playCurrentChannel(true);
                return;
            }
        }
        showQuickFeedback("Saluran nomor " + targetNum + " tidak tersedia");
    }

    private Channel findChannelByNumber(int number) {
        for (Channel ch : zappingChannels) {
            if (ch.getNumber() == number) {
                return ch;
            }
        }
        return null;
    }

    private void toggleCurrentFavorite() {
        Channel ch = getCurrentChannel();
        if (ch == null) {
            return;
        }
        boolean nowFav = prefs.toggleFavorite(ch.getStableKey());
        btnFavorite.setText(nowFav ? "★ Favorit" : "☆ Favorit");
        btnFavorite.setTextColor(nowFav ? ThemeManager.COLOR_GOLD_STAR : ThemeManager.COLOR_TEXT_PRIMARY);
        showQuickFeedback(nowFav
                ? "Ditambahkan ke Favorit: " + ch.getName()
                : "Dihapus dari Favorit: " + ch.getName());
    }

    private void cycleAspectRatio() {
        resizeModeIndex = (resizeModeIndex + 1) % 3;
        applyResizeModeToView();
        String label = getResizeModeLabel();
        btnAspectRatio.setText(label);
        aspectTopBadge.setText(label);
        showQuickFeedback("Rasio layar diubah ke " + label);
    }

    private void applyResizeModeToView() {
        if (playerView == null) {
            return;
        }
        int mode;
        switch (resizeModeIndex) {
            case 1:
                mode = AspectRatioFrameLayout.RESIZE_MODE_FILL;
                break;
            case 2:
                mode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM;
                break;
            case 0:
            default:
                mode = AspectRatioFrameLayout.RESIZE_MODE_FIT;
                break;
        }
        playerView.setResizeMode(mode);
        if (aspectTopBadge != null) {
            aspectTopBadge.setText(getResizeModeLabel());
        }
    }

    private String getResizeModeLabel() {
        switch (resizeModeIndex) {
            case 1:
                return "Rasio: Penuh";
            case 2:
                return "Rasio: Perbesar";
            case 0:
            default:
                return "Rasio: Pas";
        }
    }

    // --- Audio & Subtitle Track Pickers ---

    private static final class TrackChoice {
        final TrackGroup group;
        final int trackIndex;
        final String label;
        final boolean selected;

        TrackChoice(TrackGroup group, int trackIndex, String label, boolean selected) {
            this.group = group;
            this.trackIndex = trackIndex;
            this.label = label;
            this.selected = selected;
        }
    }

    private void openAudioTrackPicker() {
        if (exoPlayer == null) {
            return;
        }
        final List<TrackChoice> choices = collectTracks(C.TRACK_TYPE_AUDIO);
        if (choices.size() <= 1) {
            SwadayaDialogs.showMessageDialog(
                    this,
                    "Jalur Audio",
                    choices.isEmpty()
                            ? "Jalur audio belum terdeteksi pada siaran ini."
                            : "Saluran ini memiliki 1 jalur audio aktif: " + choices.get(0).label,
                    null,
                    null);
            return;
        }

        List<String> labels = new ArrayList<>(choices.size());
        int selIdx = 0;
        for (int i = 0; i < choices.size(); i++) {
            labels.add(choices.get(i).label);
            if (choices.get(i).selected) {
                selIdx = i;
            }
        }
        SwadayaDialogs.showSimpleChoiceDialog(
                this,
                "Pilih Jalur Audio",
                "Pilih bahasa atau format suara yang tersedia pada siaran ini.",
                labels,
                selIdx,
                new SwadayaDialogs.ChoiceCallback() {
                    @Override
                    public void onChosen(int index) {
                        if (exoPlayer == null || index < 0 || index >= choices.size()) {
                            return;
                        }
                        TrackChoice c = choices.get(index);
                        exoPlayer.setTrackSelectionParameters(
                                exoPlayer.getTrackSelectionParameters()
                                        .buildUpon()
                                        .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                                        .setOverrideForType(new TrackSelectionOverride(c.group, c.trackIndex))
                                        .build());
                        showQuickFeedback("Audio: " + c.label);
                    }
                });
    }

    private void openSubtitleTrackPicker() {
        if (exoPlayer == null) {
            return;
        }
        final List<TrackChoice> choices = collectTracks(C.TRACK_TYPE_TEXT);
        if (choices.isEmpty()) {
            SwadayaDialogs.showMessageDialog(
                    this,
                    "Takarir (Subtitle)",
                    "Siaran ini tidak menyertakan jalur teks takarir.",
                    null,
                    null);
            return;
        }

        boolean textDisabled = exoPlayer.getTrackSelectionParameters().disabledTrackTypes.contains(C.TRACK_TYPE_TEXT);
        List<String> labels = new ArrayList<>(choices.size() + 1);
        labels.add("Matikan Takarir");
        int selIdx = 0;
        for (int i = 0; i < choices.size(); i++) {
            labels.add(choices.get(i).label);
            if (!textDisabled && choices.get(i).selected) {
                selIdx = i + 1;
            }
        }

        SwadayaDialogs.showSimpleChoiceDialog(
                this,
                "Pilih Takarir (Subtitle)",
                "Aktifkan atau matikan teks terjemahan siaran.",
                labels,
                selIdx,
                new SwadayaDialogs.ChoiceCallback() {
                    @Override
                    public void onChosen(int index) {
                        if (exoPlayer == null) {
                            return;
                        }
                        if (index == 0) {
                            exoPlayer.setTrackSelectionParameters(
                                    exoPlayer.getTrackSelectionParameters()
                                            .buildUpon()
                                            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                            .build());
                            showQuickFeedback("Takarir dimatikan");
                        } else {
                            TrackChoice c = choices.get(index - 1);
                            exoPlayer.setTrackSelectionParameters(
                                    exoPlayer.getTrackSelectionParameters()
                                            .buildUpon()
                                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                            .setOverrideForType(new TrackSelectionOverride(c.group, c.trackIndex))
                                            .build());
                            showQuickFeedback("Takarir: " + c.label);
                        }
                    }
                });
    }

    private List<TrackChoice> collectTracks(int trackType) {
        List<TrackChoice> list = new ArrayList<>();
        if (exoPlayer == null) {
            return list;
        }
        Tracks tracks = exoPlayer.getCurrentTracks();
        int counter = 1;
        for (Tracks.Group group : tracks.getGroups()) {
            if (group.getType() != trackType) {
                continue;
            }
            TrackGroup mediaGroup = group.getMediaTrackGroup();
            for (int i = 0; i < mediaGroup.length; i++) {
                if (!group.isTrackSupported(i)) {
                    continue;
                }
                Format fmt = mediaGroup.getFormat(i);
                String label = buildTrackLabel(fmt, counter, trackType == C.TRACK_TYPE_AUDIO);
                list.add(new TrackChoice(mediaGroup, i, label, group.isTrackSelected(i)));
                counter++;
            }
        }
        return list;
    }

    private static String buildTrackLabel(Format fmt, int index, boolean isAudio) {
        StringBuilder sb = new StringBuilder();
        if (fmt.label != null && !fmt.label.trim().isEmpty()) {
            sb.append(fmt.label.trim());
        } else if (fmt.language != null && !fmt.language.trim().isEmpty() && !"und".equalsIgnoreCase(fmt.language)) {
            Locale loc = new Locale(fmt.language);
            String disp = loc.getDisplayLanguage(new Locale("id", "ID"));
            sb.append(disp.isEmpty() ? fmt.language.toUpperCase(Locale.ROOT) : disp);
        } else {
            sb.append(isAudio ? "Jalur Audio " : "Takarir ").append(index);
        }
        if (isAudio && fmt.channelCount > 0) {
            sb.append(" (").append(fmt.channelCount == 2 ? "Stereo" : (fmt.channelCount == 6 ? "5.1" : fmt.channelCount + "ch")).append(")");
        }
        if (isAudio && fmt.bitrate > 0) {
            sb.append(" • ").append(fmt.bitrate / 1000).append(" kbps");
        }
        return sb.toString();
    }

    // --- Sleep Timer ---

    private void openSleepTimerPicker() {
        final int[] minutesOptions = new int[]{0, 15, 30, 60, 90};
        List<String> labels = Arrays.asList(
                "Mati (Tidak dibatasi waktu)",
                "15 Menit",
                "30 Menit",
                "60 Menit",
                "90 Menit");
        int sel = 0;
        for (int i = 0; i < minutesOptions.length; i++) {
            if (minutesOptions[i] == sleepSelectionMinutes) {
                sel = i;
                break;
            }
        }
        SwadayaDialogs.showSimpleChoiceDialog(
                this,
                "Pengatur Waktu Tidur",
                "Pemutaran akan berhenti otomatis saat waktu habis.",
                labels,
                sel,
                new SwadayaDialogs.ChoiceCallback() {
                    @Override
                    public void onChosen(int index) {
                        sleepSelectionMinutes = minutesOptions[index];
                        handler.removeCallbacks(sleepCheckRunnable);
                        if (sleepSelectionMinutes <= 0) {
                            sleepDeadlineElapsedMs = 0L;
                            showQuickFeedback("Waktu tidur dimatikan");
                        } else {
                            sleepDeadlineElapsedMs = android.os.SystemClock.elapsedRealtime()
                                    + (sleepSelectionMinutes * 60_000L);
                            handler.post(sleepCheckRunnable);
                            showQuickFeedback("Waktu tidur aktif: " + sleepSelectionMinutes + " menit");
                        }
                        updateClockAndSleepLabels();
                    }
                });
    }

    private void updateClockAndSleepLabels() {
        if (clockView != null) {
            clockView.setText(clockFormat.format(new Date()));
        }
        if (aspectTopBadge != null) {
            aspectTopBadge.setText(getResizeModeLabel());
        }
        if (sleepTopBadge != null) {
            if (sleepDeadlineElapsedMs > 0L) {
                long remMs = Math.max(0L, sleepDeadlineElapsedMs - android.os.SystemClock.elapsedRealtime());
                long remMin = Math.max(1L, (remMs + 59_999L) / 60_000L);
                sleepTopBadge.setText("☾ Tidur: " + remMin + " mnt");
                sleepTopBadge.setTextColor(ThemeManager.getAccentColor(this));
                sleepTopBadge.setVisibility(View.VISIBLE);
                if (btnSleepTimer != null) {
                    btnSleepTimer.setText("Tidur: " + remMin + "m");
                }
            } else {
                sleepTopBadge.setVisibility(View.GONE);
                if (btnSleepTimer != null) {
                    btnSleepTimer.setText("Waktu Tidur");
                }
            }
        }
    }

    private void showQuickFeedback(String text) {
        if (feedbackToastPill == null) {
            return;
        }
        handler.removeCallbacks(hideToastRunnable);
        feedbackToastPill.setText(text);
        feedbackToastPill.setVisibility(View.VISIBLE);
        handler.postDelayed(hideToastRunnable, 2_600L);
    }

    // --- D-pad & TV Remote Key Handling ---

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            int keyCode = event.getKeyCode();

            if (osdState == OSD_INTERACTIVE) {
                resetInteractiveOsdTimer();
            }

            // Direct digit keys 0-9 (and numpad 0-9)
            if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) {
                handleDigitKeyPress(keyCode - KeyEvent.KEYCODE_0);
                return true;
            }
            if (keyCode >= KeyEvent.KEYCODE_NUMPAD_0 && keyCode <= KeyEvent.KEYCODE_NUMPAD_9) {
                handleDigitKeyPress(keyCode - KeyEvent.KEYCODE_NUMPAD_0);
                return true;
            }

            // Dedicated TV remote channel keys
            if (keyCode == KeyEvent.KEYCODE_CHANNEL_UP || keyCode == KeyEvent.KEYCODE_PAGE_UP) {
                switchRelativeChannel(1);
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_CHANNEL_DOWN || keyCode == KeyEvent.KEYCODE_PAGE_DOWN) {
                switchRelativeChannel(-1);
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_LAST_CHANNEL) {
                recallPreviousChannel();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_INFO || keyCode == KeyEvent.KEYCODE_MENU) {
                setOsdState(osdState == OSD_INTERACTIVE ? OSD_HIDDEN : OSD_INTERACTIVE);
                return true;
            }

            // If error card is active, let standard focus navigate its retry/next/back buttons
            if (errorCard != null && errorCard.getVisibility() == View.VISIBLE) {
                return super.dispatchKeyEvent(event);
            }

            // Pending number jump: OK commits immediately
            if ((keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER)
                    && digitBuffer.length() > 0) {
                commitPendingNumberJump();
                return true;
            }

            // OK / Enter toggles Interactive OSD when not currently focused on an OSD button
            if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                if (osdState != OSD_INTERACTIVE) {
                    setOsdState(OSD_INTERACTIVE);
                    return true;
                }
                return super.dispatchKeyEvent(event);
            }

            // D-pad Up / Down zaps channels when OSD controls are hidden/passive;
            // when Interactive OSD is open, Up hides OSD cleanly so user is never trapped
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                if (osdState == OSD_INTERACTIVE) {
                    setOsdState(OSD_HIDDEN);
                } else {
                    switchRelativeChannel(1);
                }
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (osdState == OSD_INTERACTIVE) {
                    setOsdState(OSD_HIDDEN);
                } else {
                    switchRelativeChannel(-1);
                }
                return true;
            }
            if ((keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)
                    && osdState != OSD_INTERACTIVE) {
                setOsdState(OSD_INTERACTIVE);
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void onBackPressed() {
        if (digitBuffer.length() > 0) {
            digitBuffer.setLength(0);
            handler.removeCallbacks(commitNumberJumpRunnable);
            numberJumpPill.setVisibility(View.GONE);
            return;
        }
        if (osdState == OSD_INTERACTIVE) {
            setOsdState(OSD_HIDDEN);
            return;
        }
        super.onBackPressed();
    }
}
