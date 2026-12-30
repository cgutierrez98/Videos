package com.carlos.videos.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class PlaylistStore {
    public static final class VideoPlaylist {
        public final String id;
        public final String name;
        public final List<String> videoUris;

        public VideoPlaylist(String id, String name, List<String> videoUris) {
            this.id = id;
            this.name = name;
            this.videoUris = Collections.unmodifiableList(new ArrayList<>(videoUris));
        }
    }

    private final LibraryPreferences preferences;
    private final List<MutablePlaylist> playlists = new ArrayList<>();

    private static final class MutablePlaylist {
        public final String id;
        public String name;
        public final List<String> videoUris;

        public MutablePlaylist(String id, String name, List<String> videoUris) {
            this.id = id;
            this.name = name;
            this.videoUris = new ArrayList<>(videoUris);
        }

        public VideoPlaylist toImmutable() {
            return new VideoPlaylist(id, name, videoUris);
        }
    }

    public PlaylistStore(LibraryPreferences preferences) {
        this.preferences = preferences;
        reload();
    }

    public void reload() {
        playlists.clear();
        for (VideoPlaylist item : deserialize(preferences.getPlaylistsRaw())) {
            playlists.add(new MutablePlaylist(item.id, item.name, item.videoUris));
        }
    }

    private void persist() {
        preferences.savePlaylistsRaw(serialize(getPlaylists()));
    }

    public List<VideoPlaylist> getPlaylists() {
        List<VideoPlaylist> result = new ArrayList<>(playlists.size());
        for (MutablePlaylist playlist : playlists) {
            result.add(playlist.toImmutable());
        }
        return result;
    }

    public VideoPlaylist getPlaylist(String id) {
        MutablePlaylist found = findMutable(id);
        return found == null ? null : found.toImmutable();
    }

    public VideoPlaylist createPlaylist(String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        MutablePlaylist created = new MutablePlaylist(
                UUID.randomUUID().toString(),
                trimmed,
                Collections.emptyList());
        playlists.add(created);
        persist();
        return created.toImmutable();
    }

    public boolean renamePlaylist(String id, String newName) {
        String trimmed = newName == null ? "" : newName.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        MutablePlaylist target = findMutable(id);
        if (target == null) {
            return false;
        }
        target.name = trimmed;
        persist();
        return true;
    }

    public boolean deletePlaylist(String id) {
        Iterator<MutablePlaylist> iterator = playlists.iterator();
        while (iterator.hasNext()) {
            if (iterator.next().id.equals(id)) {
                iterator.remove();
                persist();
                return true;
            }
        }
        return false;
    }

    public boolean addVideo(String playlistId, String uri) {
        if (uri == null || uri.isEmpty()) {
            return false;
        }
        MutablePlaylist target = findMutable(playlistId);
        if (target == null || target.videoUris.contains(uri)) {
            return false;
        }
        target.videoUris.add(uri);
        persist();
        return true;
    }

    public boolean removeVideo(String playlistId, String uri) {
        MutablePlaylist target = findMutable(playlistId);
        if (target == null) {
            return false;
        }
        if (target.videoUris.remove(uri)) {
            persist();
            return true;
        }
        return false;
    }

    public boolean moveVideo(String playlistId, int fromIndex, int toIndex) {
        MutablePlaylist target = findMutable(playlistId);
        if (target == null) {
            return false;
        }
        int size = target.videoUris.size();
        if (fromIndex < 0 || fromIndex >= size || toIndex < 0 || toIndex >= size || fromIndex == toIndex) {
            return false;
        }
        String moved = target.videoUris.remove(fromIndex);
        target.videoUris.add(toIndex, moved);
        persist();
        return true;
    }

    public Set<String> getPlaylistIdsContaining(String uri) {
        Set<String> result = new HashSet<>();
        if (uri == null) {
            return result;
        }
        for (MutablePlaylist playlist : playlists) {
            if (playlist.videoUris.contains(uri)) {
                result.add(playlist.id);
            }
        }
        return result;
    }

    public void pruneDeletedUris(Set<String> existingUris) {
        if (existingUris == null) {
            return;
        }
        boolean changed = false;
        for (MutablePlaylist playlist : playlists) {
            if (playlist.videoUris.retainAll(existingUris)) {
                changed = true;
            }
        }
        if (changed) {
            persist();
        }
    }

    private MutablePlaylist findMutable(String id) {
        if (id == null) {
            return null;
        }
        for (MutablePlaylist playlist : playlists) {
            if (playlist.id.equals(id)) {
                return playlist;
            }
        }
        return null;
    }

    public static String serialize(List<VideoPlaylist> list) {
        if (list == null || list.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            VideoPlaylist playlist = list.get(i);
            if (i > 0) {
                builder.append('\n');
            }
            builder.append(escape(playlist.id))
                    .append('\t')
                    .append(escape(playlist.name));
            for (String uri : playlist.videoUris) {
                builder.append('\t').append(escape(uri));
            }
        }
        return builder.toString();
    }

    public static List<VideoPlaylist> deserialize(String raw) {
        List<VideoPlaylist> result = new ArrayList<>();
        if (raw == null || raw.isEmpty()) {
            return result;
        }
        String[] lines = raw.split("\n", -1);
        for (String line : lines) {
            if (line.isEmpty()) {
                continue;
            }
            String[] tokens = line.split("\t", -1);
            if (tokens.length < 2) {
                continue;
            }
            String id = unescape(tokens[0]);
            String name = unescape(tokens[1]);
            if (id.isEmpty() || name.isEmpty()) {
                continue;
            }
            List<String> uris = new ArrayList<>();
            for (int i = 2; i < tokens.length; i++) {
                String uri = unescape(tokens[i]);
                if (!uri.isEmpty()) {
                    uris.add(uri);
                }
            }
            result.add(new VideoPlaylist(id, name, uris));
        }
        return result;
    }

    private static String escape(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\') {
                out.append("\\\\");
            } else if (c == '\n') {
                out.append("\\n");
            } else if (c == '\t') {
                out.append("\\t");
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static String unescape(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 1 < value.length()) {
                char next = value.charAt(++i);
                if (next == 'n') {
                    out.append('\n');
                } else if (next == 't') {
                    out.append('\t');
                } else {
                    out.append(next);
                }
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }
}
