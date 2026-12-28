package com.takeda.xbox360presence;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class FtpFileAdapter extends RecyclerView.Adapter<FtpFileAdapter.FileViewHolder> {

    public interface OnEntryClickListener {
        void onEntryClick(FtpClientManager.RemoteEntry entry);
        default void onEntryLongClick(FtpClientManager.RemoteEntry entry) {}
    }

    private final Context context;
    private final OnEntryClickListener listener;
    private final List<FtpClientManager.RemoteEntry> entries = new ArrayList<>();

    public FtpFileAdapter(Context context, OnEntryClickListener listener) {
        this.context = context;
        this.listener = listener;
        setHasStableIds(false);
    }

    public void setItems(List<FtpClientManager.RemoteEntry> items) {
        entries.clear();
        if (items != null) {
            entries.addAll(items);
        }
        notifyDataSetChanged();
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public FileViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        int padding = (int) (14 * context.getResources()
                .getDisplayMetrics().density);

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(padding, padding, padding, padding);
        row.setBackgroundResource(R.drawable.bg_card);

        TextView icon = new TextView(context);
        icon.setTextSize(23);
        row.addView(icon);

        LinearLayout info = new LinearLayout(context);
        info.setOrientation(LinearLayout.VERTICAL);

        TextView name = new TextView(context);
        name.setTextColor(context.getColor(R.color.text_primary));
        name.setTextSize(13);
        name.setMaxLines(1);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setTypeface(null, Typeface.BOLD);

        TextView details = new TextView(context);
        details.setTextColor(context.getColor(R.color.text_secondary));
        details.setTextSize(10);
        details.setMaxLines(1);

        info.addView(name);
        info.addView(details);

        LinearLayout.LayoutParams infoParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        infoParams.leftMargin = padding;
        row.addView(info, infoParams);

        TextView arrow = new TextView(context);
        arrow.setText("›");
        arrow.setTextColor(context.getColor(R.color.xbox_green_light));
        arrow.setTextSize(24);
        row.addView(arrow);

        RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = (int) (7 * context.getResources()
                .getDisplayMetrics().density);

        row.setLayoutParams(params);

        return new FileViewHolder(row, icon, name, details, arrow);
    }

    @Override
    public void onBindViewHolder(FileViewHolder holder, int position) {
        FtpClientManager.RemoteEntry entry = entries.get(position);

        holder.icon.setText(entry.directory ? "📁" : "📄");
        holder.name.setText(entry.name);

        if (entry.directory) {
            holder.details.setText("Pasta");
            holder.arrow.setVisibility(View.VISIBLE);
        } else {
            holder.details.setText(formatSize(entry.size));
            holder.arrow.setVisibility(View.INVISIBLE);
        }

        holder.itemView.setOnLongClickListener(v -> {
            if (listener != null) listener.onEntryLongClick(entry);
            return true;
        });
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onEntryClick(entry);
            }
        });
    }

    @Override
    public int getItemCount() {
        return entries.size();
    }

    private String formatSize(long size) {
        if (size < 1024) return size + " B";
        if (size < 1024 * 1024) return String.format("%.1f KB", size / 1024.0);
        if (size < 1024L * 1024L * 1024L) {
            return String.format("%.1f MB", size / (1024.0 * 1024.0));
        }
        return String.format("%.2f GB",
                size / (1024.0 * 1024.0 * 1024.0));
    }

    static class FileViewHolder extends RecyclerView.ViewHolder {
        final TextView icon;
        final TextView name;
        final TextView details;
        final TextView arrow;

        FileViewHolder(View itemView, TextView icon, TextView name,
                       TextView details, TextView arrow) {
            super(itemView);
            this.icon = icon;
            this.name = name;
            this.details = details;
            this.arrow = arrow;
        }
    }
}
