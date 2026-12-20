package com.swadaya.player.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.swadaya.player.data.ChannelFilter;
import com.swadaya.player.model.CategoryItem;

import java.util.ArrayList;
import java.util.List;

public final class CategoryAdapter extends RecyclerView.Adapter<CategoryAdapter.ViewHolder> {

    public interface Listener {
        void onCategorySelected(CategoryItem item);

        void onCategoryLongPressed(CategoryItem item);
    }

    private final List<CategoryItem> items = new ArrayList<>();
    private final Listener listener;
    private String selectedCategoryId = ChannelFilter.CATEGORY_ALL;

    public CategoryAdapter(Listener listener) {
        this.listener = listener;
        setHasStableIds(true);
    }

    public void submitList(List<CategoryItem> newItems, String activeCategoryId) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        this.selectedCategoryId = activeCategoryId != null ? activeCategoryId : ChannelFilter.CATEGORY_ALL;
        notifyDataSetChanged();
    }

    public void setSelectedCategoryId(String categoryId) {
        this.selectedCategoryId = categoryId != null ? categoryId : ChannelFilter.CATEGORY_ALL;
        notifyDataSetChanged();
    }

    public String getSelectedCategoryId() {
        return selectedCategoryId;
    }

    @Override
    public long getItemId(int position) {
        return items.get(position).getId().hashCode();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        Context ctx = parent.getContext();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int padH = ThemeManager.dp(ctx, 14f);
        int padV = ThemeManager.dp(ctx, 11f);
        row.setPadding(padH, padV, padH, padV);

        RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = ThemeManager.dp(ctx, 6f);
        row.setLayoutParams(lp);

        View indicator = new View(ctx);
        LinearLayout.LayoutParams indLp = new LinearLayout.LayoutParams(
                ThemeManager.dp(ctx, 4f),
                ThemeManager.dp(ctx, 18f));
        indLp.rightMargin = ThemeManager.dp(ctx, 10f);
        indicator.setLayoutParams(indLp);

        TextView titleView = new TextView(ctx);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setIncludeFontPadding(false);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.rightMargin = ThemeManager.dp(ctx, 8f);
        titleView.setLayoutParams(titleLp);

        TextView countView = new TextView(ctx);
        countView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        countView.setSingleLine(true);
        countView.setIncludeFontPadding(false);
        int cPadH = ThemeManager.dp(ctx, 8f);
        int cPadV = ThemeManager.dp(ctx, 3f);
        countView.setPadding(cPadH, cPadV, cPadH, cPadV);

        row.addView(indicator);
        row.addView(titleView);
        row.addView(countView);

        ThemeManager.attachTvFocusScale(row, 1.025f);
        return new ViewHolder(row, indicator, titleView, countView);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        final CategoryItem item = items.get(position);
        Context ctx = holder.itemView.getContext();
        boolean isSelected = item.getId().equals(selectedCategoryId);
        int accent = ThemeManager.getAccentColor(ctx);

        holder.itemView.setBackground(ThemeManager.createFocusableCardDrawable(ctx, 12f, isSelected));
        holder.itemView.setSelected(isSelected);

        holder.indicator.setBackground(ThemeManager.createRoundedRect(
                isSelected ? accent : 0x00000000,
                0,
                0,
                ThemeManager.dp(ctx, 2f)));

        String prefix = "";
        if (ChannelFilter.CATEGORY_FAVORITES.equals(item.getId())) {
            prefix = "★ ";
        } else if (ChannelFilter.CATEGORY_HISTORY.equals(item.getId())) {
            prefix = "◷ ";
        } else if (item.isManuallyLocked()) {
            prefix = "🔒 ";
        }

        holder.titleView.setText(prefix + item.getLabel());
        holder.titleView.setTextColor(isSelected ? ThemeManager.COLOR_TEXT_PRIMARY : ThemeManager.COLOR_TEXT_SECONDARY);
        holder.titleView.setTypeface(Typeface.DEFAULT, isSelected ? Typeface.BOLD : Typeface.NORMAL);

        holder.countView.setText(String.valueOf(item.getCount()));
        holder.countView.setTextColor(isSelected ? accent : ThemeManager.COLOR_TEXT_MUTED);
        holder.countView.setTypeface(Typeface.DEFAULT_BOLD);
        holder.countView.setBackground(ThemeManager.createRoundedRect(
                isSelected ? ThemeManager.withAlpha(accent, 36) : ThemeManager.COLOR_BG_DEEP,
                0,
                0,
                ThemeManager.dp(ctx, 99f)));

        holder.itemView.setContentDescription("Kategori " + item.getLabel() + ", " + item.getCount() + " saluran");

        holder.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) {
                    listener.onCategorySelected(item);
                }
            }
        });

        holder.itemView.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                if (listener != null && !item.isSpecial()) {
                    listener.onCategoryLongPressed(item);
                    return true;
                }
                return false;
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static final class ViewHolder extends RecyclerView.ViewHolder {
        final View indicator;
        final TextView titleView;
        final TextView countView;

        ViewHolder(@NonNull View itemView, View indicator, TextView titleView, TextView countView) {
            super(itemView);
            this.indicator = indicator;
            this.titleView = titleView;
            this.countView = countView;
        }
    }
}
