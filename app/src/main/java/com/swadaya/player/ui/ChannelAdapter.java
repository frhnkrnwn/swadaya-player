package com.swadaya.player.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.swadaya.player.model.Channel;
import com.swadaya.player.model.EpgProgram;
import com.swadaya.player.model.EpgSchedule;
import com.swadaya.player.model.HistoryEntry;
import com.swadaya.player.model.NowNextEpg;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class ChannelAdapter extends RecyclerView.Adapter<ChannelAdapter.ViewHolder> {

    public interface Listener {
        void onChannelClicked(Channel channel, int position);

        void onChannelOptionsRequested(Channel channel);

        void onChannelFocused(Channel channel);
    }

    private final List<Channel> channels = new ArrayList<>();
    private final Set<String> favoriteKeys = new HashSet<>();
    private final Map<String, Long> historyTimestamps = new HashMap<>();
    private final Listener listener;
    private EpgSchedule epgSchedule = EpgSchedule.EMPTY;
    private boolean showHistoryTimestamp = false;
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());

    public ChannelAdapter(Listener listener) {
        this.listener = listener;
        setHasStableIds(true);
    }

    public void submitData(
            List<Channel> newChannels,
            Set<String> favorites,
            List<HistoryEntry> history,
            EpgSchedule schedule,
            boolean isHistoryCategory) {
        channels.clear();
        if (newChannels != null) {
            channels.addAll(newChannels);
        }
        favoriteKeys.clear();
        if (favorites != null) {
            favoriteKeys.addAll(favorites);
        }
        historyTimestamps.clear();
        if (history != null) {
            for (HistoryEntry h : history) {
                historyTimestamps.put(h.getChannelKey(), h.getWatchedAtMs());
            }
        }
        this.epgSchedule = schedule != null ? schedule : EpgSchedule.EMPTY;
        this.showHistoryTimestamp = isHistoryCategory;
        notifyDataSetChanged();
    }

    public void updateEpgSchedule(EpgSchedule schedule) {
        this.epgSchedule = schedule != null ? schedule : EpgSchedule.EMPTY;
        notifyDataSetChanged();
    }

    public List<Channel> getCurrentChannels() {
        return channels;
    }

    @Override
    public long getItemId(int position) {
        Channel ch = channels.get(position);
        return ((long) ch.getStableKey().hashCode() << 16) ^ ch.getNumber();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        Context ctx = parent.getContext();

        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        int pad = ThemeManager.dp(ctx, 14f);
        card.setPadding(pad, ThemeManager.dp(ctx, 12f), pad, ThemeManager.dp(ctx, 12f));

        RecyclerView.LayoutParams cardLp = new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        int margin = ThemeManager.dp(ctx, 6f);
        cardLp.setMargins(margin, margin, margin, margin);
        card.setLayoutParams(cardLp);

        // Rounded logo tile (54x54 dp)
        int tileSize = ThemeManager.dp(ctx, 54f);
        FrameLayout logoTile = new FrameLayout(ctx);
        LinearLayout.LayoutParams tileLp = new LinearLayout.LayoutParams(tileSize, tileSize);
        tileLp.rightMargin = ThemeManager.dp(ctx, 14f);
        logoTile.setLayoutParams(tileLp);

        ImageView logoImage = new ImageView(ctx);
        logoImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int imgPad = ThemeManager.dp(ctx, 6f);
        logoImage.setPadding(imgPad, imgPad, imgPad, imgPad);
        logoImage.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        TextView monogramText = new TextView(ctx);
        monogramText.setGravity(Gravity.CENTER);
        monogramText.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        monogramText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        monogramText.setTypeface(Typeface.DEFAULT_BOLD);
        monogramText.setIncludeFontPadding(false);
        monogramText.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        logoTile.addView(logoImage);
        logoTile.addView(monogramText);

        // Right column: title row, metadata badges row, EPG now/next lines
        LinearLayout body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Row 1: Channel number + Name + Star
        LinearLayout topRow = new LinearLayout(ctx);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView numView = new TextView(ctx);
        numView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        numView.setTypeface(Typeface.DEFAULT_BOLD);
        numView.setIncludeFontPadding(false);
        LinearLayout.LayoutParams numLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        numLp.rightMargin = ThemeManager.dp(ctx, 8f);
        numView.setLayoutParams(numLp);

        TextView nameView = new TextView(ctx);
        nameView.setTextColor(ThemeManager.COLOR_TEXT_PRIMARY);
        nameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        nameView.setTypeface(Typeface.DEFAULT_BOLD);
        nameView.setSingleLine(true);
        nameView.setEllipsize(TextUtils.TruncateAt.END);
        nameView.setIncludeFontPadding(false);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        nameLp.rightMargin = ThemeManager.dp(ctx, 6f);
        nameView.setLayoutParams(nameLp);

        TextView qualityBadge = new TextView(ctx);
        qualityBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        qualityBadge.setTypeface(Typeface.DEFAULT_BOLD);
        qualityBadge.setSingleLine(true);
        qualityBadge.setIncludeFontPadding(false);
        qualityBadge.setPadding(
                ThemeManager.dp(ctx, 6f),
                ThemeManager.dp(ctx, 2f),
                ThemeManager.dp(ctx, 6f),
                ThemeManager.dp(ctx, 2f));
        LinearLayout.LayoutParams qLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        qLp.rightMargin = ThemeManager.dp(ctx, 6f);
        qualityBadge.setLayoutParams(qLp);

        TextView starView = new TextView(ctx);
        starView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        starView.setIncludeFontPadding(false);

        topRow.addView(numView);
        topRow.addView(nameView);
        topRow.addView(qualityBadge);
        topRow.addView(starView);

        // Row 2: Group subtitle
        TextView groupView = new TextView(ctx);
        groupView.setTextColor(ThemeManager.COLOR_TEXT_MUTED);
        groupView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        groupView.setSingleLine(true);
        groupView.setEllipsize(TextUtils.TruncateAt.END);
        groupView.setIncludeFontPadding(false);
        LinearLayout.LayoutParams grpLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        grpLp.topMargin = ThemeManager.dp(ctx, 3f);
        groupView.setLayoutParams(grpLp);

        // Row 3: Now EPG
        TextView nowView = new TextView(ctx);
        nowView.setTextColor(ThemeManager.COLOR_TEXT_SECONDARY);
        nowView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        nowView.setSingleLine(true);
        nowView.setEllipsize(TextUtils.TruncateAt.END);
        nowView.setIncludeFontPadding(false);
        LinearLayout.LayoutParams nowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        nowLp.topMargin = ThemeManager.dp(ctx, 5f);
        nowView.setLayoutParams(nowLp);

        // Row 4: Next EPG / History timestamp
        TextView nextView = new TextView(ctx);
        nextView.setTextColor(ThemeManager.COLOR_TEXT_MUTED);
        nextView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        nextView.setSingleLine(true);
        nextView.setEllipsize(TextUtils.TruncateAt.END);
        nextView.setIncludeFontPadding(false);
        LinearLayout.LayoutParams nextLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        nextLp.topMargin = ThemeManager.dp(ctx, 2f);
        nextView.setLayoutParams(nextLp);

        body.addView(topRow);
        body.addView(groupView);
        body.addView(nowView);
        body.addView(nextView);

        card.addView(logoTile);
        card.addView(body);

        ThemeManager.attachTvFocusScale(card, 1.025f);
        return new ViewHolder(card, logoTile, logoImage, monogramText, numView, nameView, qualityBadge, starView, groupView, nowView, nextView);
    }

    @Override
    public void onBindViewHolder(@NonNull final ViewHolder holder, int position) {
        final Channel channel = channels.get(position);
        Context ctx = holder.itemView.getContext();
        int accent = ThemeManager.getAccentColor(ctx);

        holder.itemView.setBackground(ThemeManager.createFocusableCardDrawable(ctx, 14f, false));

        LogoLoader.getInstance(ctx).bindChannelLogo(
                channel,
                holder.logoTile,
                holder.logoImage,
                holder.monogramText,
                12f);

        holder.numView.setText(String.format(Locale.ROOT, "%02d", channel.getNumber()));
        holder.numView.setTextColor(accent);
        holder.nameView.setText(channel.getName());
        holder.groupView.setText(channel.getGroup());

        String qBadge = channel.getQualityBadge();
        if (qBadge != null && !qBadge.isEmpty()) {
            holder.qualityBadge.setText(qBadge);
            holder.qualityBadge.setTextColor(accent);
            holder.qualityBadge.setBackground(ThemeManager.createRoundedRect(
                    ThemeManager.withAlpha(accent, 34),
                    ThemeManager.withAlpha(accent, 110),
                    ThemeManager.dp(ctx, 1f),
                    ThemeManager.dp(ctx, 6f)));
            holder.qualityBadge.setVisibility(View.VISIBLE);
        } else {
            holder.qualityBadge.setVisibility(View.GONE);
        }

        boolean isFav = favoriteKeys.contains(channel.getStableKey());
        holder.starView.setText(isFav ? "★" : "☆");
        holder.starView.setTextColor(isFav ? ThemeManager.COLOR_GOLD_STAR : ThemeManager.COLOR_BORDER);

        long nowMs = System.currentTimeMillis();
        NowNextEpg nowNext = epgSchedule.getNowNext(channel, nowMs);
        EpgProgram nowProg = nowNext.getNow();
        EpgProgram nextProg = nowNext.getNext();

        if (nowProg != null) {
            holder.nowView.setText("Sekarang: " + nowProg.getTitle());
            holder.nowView.setTextColor(ThemeManager.COLOR_TEXT_SECONDARY);
        } else {
            holder.nowView.setText("Siaran langsung siap diputar");
            holder.nowView.setTextColor(ThemeManager.COLOR_TEXT_MUTED);
        }

        if (showHistoryTimestamp && historyTimestamps.containsKey(channel.getStableKey())) {
            long ts = historyTimestamps.get(channel.getStableKey());
            holder.nextView.setText("Ditonton: " + formatRelativeTimeId(ts, nowMs));
        } else if (nextProg != null) {
            String startLabel = timeFormat.format(new Date(nextProg.getStartMs()));
            holder.nextView.setText("Berikutnya (" + startLabel + "): " + nextProg.getTitle());
        } else {
            holder.nextView.setText("Tekan OK untuk menonton • Tahan OK opsi");
        }

        String desc = "Saluran " + channel.getNumber() + ", " + channel.getName()
                + ", Grup " + channel.getGroup()
                + (isFav ? ", Favorit" : "");
        holder.itemView.setContentDescription(desc);

        holder.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int adapterPos = holder.getBindingAdapterPosition();
                if (adapterPos != RecyclerView.NO_POSITION && listener != null) {
                    listener.onChannelClicked(channels.get(adapterPos), adapterPos);
                }
            }
        });

        holder.itemView.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                if (listener != null) {
                    listener.onChannelOptionsRequested(channel);
                    return true;
                }
                return false;
            }
        });

        holder.itemView.setOnKeyListener(new View.OnKeyListener() {
            @Override
            public boolean onKey(View v, int keyCode, KeyEvent event) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_MENU) {
                    if (listener != null) {
                        listener.onChannelOptionsRequested(channel);
                        return true;
                    }
                }
                return false;
            }
        });

        final View.OnFocusChangeListener scaleListener = holder.itemView.getOnFocusChangeListener();
        holder.itemView.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (scaleListener != null) {
                    scaleListener.onFocusChange(v, hasFocus);
                }
                if (hasFocus && listener != null) {
                    listener.onChannelFocused(channel);
                }
            }
        });
    }

    @Override
    public int getItemCount() {
        return channels.size();
    }

    public static String formatRelativeTimeId(long watchedMs, long nowMs) {
        if (watchedMs <= 0) {
            return "Baru saja";
        }
        long diffSec = Math.max(0L, (nowMs - watchedMs) / 1000L);
        if (diffSec < 60) {
            return "Baru saja";
        }
        long diffMin = diffSec / 60L;
        if (diffMin < 60) {
            return diffMin + " menit lalu";
        }
        long diffHours = diffMin / 60L;
        if (diffHours < 24) {
            return diffHours + " jam lalu";
        }
        SimpleDateFormat fmt = new SimpleDateFormat("dd MMM HH:mm", new Locale("id", "ID"));
        return fmt.format(new Date(watchedMs));
    }

    static final class ViewHolder extends RecyclerView.ViewHolder {
        final FrameLayout logoTile;
        final ImageView logoImage;
        final TextView monogramText;
        final TextView numView;
        final TextView nameView;
        final TextView qualityBadge;
        final TextView starView;
        final TextView groupView;
        final TextView nowView;
        final TextView nextView;

        ViewHolder(
                @NonNull View itemView,
                FrameLayout logoTile,
                ImageView logoImage,
                TextView monogramText,
                TextView numView,
                TextView nameView,
                TextView qualityBadge,
                TextView starView,
                TextView groupView,
                TextView nowView,
                TextView nextView) {
            super(itemView);
            this.logoTile = logoTile;
            this.logoImage = logoImage;
            this.monogramText = monogramText;
            this.numView = numView;
            this.nameView = nameView;
            this.qualityBadge = qualityBadge;
            this.starView = starView;
            this.groupView = groupView;
            this.nowView = nowView;
            this.nextView = nextView;
        }
    }
}
