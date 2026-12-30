package com.carlos.videos.ui.library;

import com.carlos.videos.R;
import com.carlos.videos.media.ThumbnailLoader;
import com.carlos.videos.util.VideoDurationFormatter;
import com.carlos.videos.data.VideoItem;

import android.content.Context;
import android.text.format.DateUtils;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;

public final class VideoAdapter extends ListAdapter<VideoAdapter.RowItem, VideoAdapter.VideoViewHolder> {
    public static final int VIEW_TYPE_GRID = 1;
    public static final int VIEW_TYPE_LIST = 2;

    public static final class RowItem {
        public final VideoItem video;
        public final long effectiveDurationMs;
        public final long savedPositionMs;
        public final boolean favorite;
        public final boolean gridMode;
        public final boolean selectionMode;
        public final boolean selected;

        public RowItem(
                VideoItem video,
                long effectiveDurationMs,
                long savedPositionMs,
                boolean favorite,
                boolean gridMode,
                boolean selectionMode,
                boolean selected) {
            this.video = video;
            this.effectiveDurationMs = effectiveDurationMs;
            this.savedPositionMs = savedPositionMs;
            this.favorite = favorite;
            this.gridMode = gridMode;
            this.selectionMode = selectionMode;
            this.selected = selected;
        }
    }

    public interface OnVideoActionListener {
        public void onVideoClick(VideoItem item);

        public void onFavoriteClick(VideoItem item);

        public void onMoreClick(VideoItem item, View anchor);

        public void onVideoLongClick(VideoItem item, View anchor);
    }

    private static final DiffUtil.ItemCallback<RowItem> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<RowItem>() {
                @Override
                public boolean areItemsTheSame(@NonNull RowItem oldItem, @NonNull RowItem newItem) {
                    return oldItem.video.uri.equals(newItem.video.uri);
                }

                @Override
                public boolean areContentsTheSame(@NonNull RowItem oldItem, @NonNull RowItem newItem) {
                    return oldItem.favorite == newItem.favorite
                            && oldItem.gridMode == newItem.gridMode
                            && oldItem.selectionMode == newItem.selectionMode
                            && oldItem.selected == newItem.selected
                            && oldItem.effectiveDurationMs == newItem.effectiveDurationMs
                            && oldItem.savedPositionMs == newItem.savedPositionMs
                            && oldItem.video.equals(newItem.video);
                }
            };

    private final ThumbnailLoader thumbnailLoader;
    private final OnVideoActionListener listener;

    public VideoAdapter(ThumbnailLoader thumbnailLoader, OnVideoActionListener listener) {
        super(DIFF_CALLBACK);
        this.thumbnailLoader = thumbnailLoader;
        this.listener = listener;
        setHasStableIds(true);
    }

    @Override
    public long getItemId(int position) {
        return getItem(position).video.uri.toString().hashCode();
    }

    @Override
    public int getItemViewType(int position) {
        return getItem(position).gridMode ? VIEW_TYPE_GRID : VIEW_TYPE_LIST;
    }

    @NonNull
    @Override
    public VideoViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        int layoutRes = viewType == VIEW_TYPE_GRID
                ? R.layout.item_video
                : R.layout.item_video_list;
        View row = LayoutInflater.from(parent.getContext()).inflate(layoutRes, parent, false);
        return new VideoViewHolder(row);
    }

    @Override
    public void onBindViewHolder(@NonNull VideoViewHolder holder, int position) {
        RowItem row = getItem(position);
        VideoItem item = row.video;
        Context context = holder.itemView.getContext();

        holder.title.setText(item.title);
        holder.duration.setText(row.effectiveDurationMs > 0L
                ? VideoDurationFormatter.format(row.effectiveDurationMs)
                : "--:--");

        String dateText = item.dateAddedSeconds > 0L
                ? DateUtils.formatDateTime(
                context,
                item.dateAddedSeconds * 1000L,
                DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_ABBREV_MONTH)
                : context.getString(R.string.unknown_value);
        String sizeText = Formatter.formatFileSize(context, item.sizeBytes);
        String resolution = item.getResolutionLabel();
        if (!row.gridMode && !resolution.isEmpty()) {
            holder.details.setText(context.getString(
                    R.string.video_metadata_with_resolution, dateText, sizeText, resolution));
        } else {
            holder.details.setText(context.getString(R.string.video_metadata, dateText, sizeText));
        }

        if (row.effectiveDurationMs > 0L && row.savedPositionMs > 0L) {
            int progress = (int) Math.min(1000L, row.savedPositionMs * 1000L / row.effectiveDurationMs);
            holder.progress.setProgress(progress);
            holder.progress.setVisibility(View.VISIBLE);
        } else {
            holder.progress.setVisibility(View.GONE);
        }

        if (holder.card != null) {
            float density = context.getResources().getDisplayMetrics().density;
            holder.card.setStrokeWidth(Math.round((row.selected ? 2f : 1f) * density));
            holder.card.setStrokeColor(ContextCompat.getColor(
                    context, row.selected ? R.color.library_accent : R.color.library_outline));
        }
        holder.selectionBadge.setVisibility(row.selectionMode && row.selected ? View.VISIBLE : View.GONE);
        holder.favoriteButton.setVisibility(row.selectionMode ? View.GONE : View.VISIBLE);
        holder.moreButton.setVisibility(row.selectionMode ? View.GONE : View.VISIBLE);

        holder.favoriteButton.setImageResource(row.favorite
                ? R.drawable.ic_favorite
                : R.drawable.ic_favorite_border);
        holder.favoriteButton.setContentDescription(context.getString(row.favorite
                ? R.string.remove_from_favorites
                : R.string.add_to_favorites));

        thumbnailLoader.load(item.uri, holder.thumbnail, holder.placeholder);

        holder.itemView.setOnClickListener(view -> {
            int pos = holder.getAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) {
                listener.onVideoClick(getItem(pos).video);
            }
        });
        holder.itemView.setOnLongClickListener(view -> {
            int pos = holder.getAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) {
                listener.onVideoLongClick(getItem(pos).video, holder.moreButton);
                return true;
            }
            return false;
        });
        holder.favoriteButton.setOnClickListener(view -> {
            int pos = holder.getAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) {
                listener.onFavoriteClick(getItem(pos).video);
            }
        });
        holder.moreButton.setOnClickListener(view -> {
            int pos = holder.getAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) {
                listener.onMoreClick(getItem(pos).video, view);
            }
        });
    }

    public static final class VideoViewHolder extends RecyclerView.ViewHolder {
        public final MaterialCardView card;
        public final TextView title;
        public final TextView details;
        public final TextView duration;
        public final View placeholder;
        public final ImageView thumbnail;
        public final ImageView selectionBadge;
        public final ProgressBar progress;
        public final ImageButton favoriteButton;
        public final ImageButton moreButton;

        public VideoViewHolder(@NonNull View row) {
            super(row);
            card = row.findViewById(R.id.video_card);
            title = row.findViewById(R.id.video_title);
            details = row.findViewById(R.id.video_details);
            duration = row.findViewById(R.id.video_duration);
            placeholder = row.findViewById(R.id.thumbnail_placeholder);
            thumbnail = row.findViewById(R.id.video_thumbnail);
            selectionBadge = row.findViewById(R.id.selection_badge);
            progress = row.findViewById(R.id.video_progress);
            favoriteButton = row.findViewById(R.id.favorite_button);
            moreButton = row.findViewById(R.id.video_more_button);
        }
    }
}
