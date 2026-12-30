package com.carlos.videos.data;

import android.net.Uri;

import java.util.Locale;
import java.util.Objects;

public final class VideoItem {
    public final Uri uri;
    public final String title;
    public final long durationMs;
    public final long sizeBytes;
    public final long dateAddedSeconds;
    public final String bucketName;
    public final int width;
    public final int height;
    public final String mimeType;
    public final String relativePath;

    public VideoItem(
            Uri uri,
            String title,
            long durationMs,
            long sizeBytes,
            long dateAddedSeconds,
            String bucketName,
            int width,
            int height,
            String mimeType,
            String relativePath) {
        this.uri = uri;
        this.title = title;
        this.durationMs = durationMs;
        this.sizeBytes = sizeBytes;
        this.dateAddedSeconds = dateAddedSeconds;
        this.bucketName = bucketName == null ? "" : bucketName;
        this.width = width;
        this.height = height;
        this.mimeType = mimeType == null ? "" : mimeType;
        this.relativePath = relativePath == null ? "" : relativePath;
    }

    public String getResolutionLabel() {
        if (width > 0 && height > 0) {
            return width + " × " + height;
        }
        return "";
    }

    public String getExtensionLabel() {
        if (title != null) {
            int dotIndex = title.lastIndexOf('.');
            if (dotIndex > 0 && dotIndex < title.length() - 1) {
                return title.substring(dotIndex + 1).toUpperCase(Locale.ROOT);
            }
        }
        if (!mimeType.isEmpty()) {
            int slashIndex = mimeType.indexOf('/');
            if (slashIndex >= 0 && slashIndex < mimeType.length() - 1) {
                return mimeType.substring(slashIndex + 1).toUpperCase(Locale.ROOT);
            }
        }
        return "";
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof VideoItem)) {
            return false;
        }
        VideoItem that = (VideoItem) other;
        return durationMs == that.durationMs
                && sizeBytes == that.sizeBytes
                && dateAddedSeconds == that.dateAddedSeconds
                && width == that.width
                && height == that.height
                && Objects.equals(uri, that.uri)
                && Objects.equals(title, that.title)
                && Objects.equals(bucketName, that.bucketName)
                && Objects.equals(mimeType, that.mimeType)
                && Objects.equals(relativePath, that.relativePath);
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                uri,
                title,
                durationMs,
                sizeBytes,
                dateAddedSeconds,
                bucketName,
                width,
                height,
                mimeType,
                relativePath);
    }
}
