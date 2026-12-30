package com.carlos.videos.data

import java.util.UUID

class PlaylistStore(private val preferences: LibraryPreferences) {
    data class VideoPlaylist(
        @JvmField val id: String,
        @JvmField val name: String,
        @JvmField val videoUris: List<String>
    )

    private class MutablePlaylist(
        val id: String,
        var name: String,
        val videoUris: MutableList<String>
    ) {
        fun toImmutable() = VideoPlaylist(id, name, videoUris.toList())
    }

    private val items = mutableListOf<MutablePlaylist>()

    init {
        reload()
    }

    fun reload() {
        items.clear()
        deserialize(preferences.playlistsRaw).forEach {
            items.add(MutablePlaylist(it.id, it.name, it.videoUris.toMutableList()))
        }
    }

    private fun persist() {
        preferences.savePlaylistsRaw(serialize(playlists))
    }

    val playlists: List<VideoPlaylist>
        get() = items.map { it.toImmutable() }

    fun getPlaylist(id: String?): VideoPlaylist? = findMutable(id)?.toImmutable()

    fun createPlaylist(name: String?): VideoPlaylist? {
        val trimmed = name?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val created = MutablePlaylist(UUID.randomUUID().toString(), trimmed, mutableListOf())
        items.add(created)
        persist()
        return created.toImmutable()
    }

    fun renamePlaylist(id: String?, newName: String?): Boolean {
        val trimmed = newName?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        val target = findMutable(id) ?: return false
        target.name = trimmed
        persist()
        return true
    }

    fun deletePlaylist(id: String?): Boolean {
        val removed = items.removeAll { it.id == id }
        if (removed) persist()
        return removed
    }

    fun addVideo(playlistId: String?, uri: String?): Boolean {
        if (uri.isNullOrEmpty()) return false
        val target = findMutable(playlistId) ?: return false
        if (target.videoUris.contains(uri)) return false
        target.videoUris.add(uri)
        persist()
        return true
    }

    fun removeVideo(playlistId: String?, uri: String?): Boolean {
        val target = findMutable(playlistId) ?: return false
        val removed = target.videoUris.remove(uri)
        if (removed) persist()
        return removed
    }

    fun moveVideo(playlistId: String?, fromIndex: Int, toIndex: Int): Boolean {
        val target = findMutable(playlistId) ?: return false
        if (fromIndex !in target.videoUris.indices || toIndex !in target.videoUris.indices || fromIndex == toIndex) return false
        val moved = target.videoUris.removeAt(fromIndex)
        target.videoUris.add(toIndex, moved)
        persist()
        return true
    }

    fun getPlaylistIdsContaining(uri: String?): Set<String> {
        uri ?: return emptySet()
        return items.filter { it.videoUris.contains(uri) }.map { it.id }.toSet()
    }

    fun pruneDeletedUris(existingUris: Set<String>?) {
        existingUris ?: return
        var changed = false
        for (p in items) {
            if (p.videoUris.retainAll(existingUris)) changed = true
        }
        if (changed) persist()
    }

    private fun findMutable(id: String?): MutablePlaylist? = if (id == null) null else items.find { it.id == id }

    companion object {
        @JvmStatic
        fun serialize(list: List<VideoPlaylist>?): String {
            if (list.isNullOrEmpty()) return ""
            return list.joinToString("\n") { p ->
                val base = "${escape(p.id)}\t${escape(p.name)}"
                if (p.videoUris.isEmpty()) base
                else base + "\t" + p.videoUris.joinToString("\t") { escape(it) }
            }
        }

        @JvmStatic
        fun deserialize(raw: String?): List<VideoPlaylist> {
            if (raw.isNullOrEmpty()) return emptyList()
            val result = mutableListOf<VideoPlaylist>()
            for (line in raw.split("\n")) {
                if (line.isEmpty()) continue
                val tokens = line.split("\t")
                if (tokens.size < 2) continue
                val id = unescape(tokens[0])
                val name = unescape(tokens[1])
                if (id.isEmpty() || name.isEmpty()) continue
                val uris = tokens.drop(2).map { unescape(it) }.filter { it.isNotEmpty() }
                result.add(VideoPlaylist(id, name, uris))
            }
            return result
        }

        private fun escape(value: String?): String {
            if (value.isNullOrEmpty()) return ""
            return buildString(value.length) {
                for (c in value) {
                    when (c) {
                        '\\' -> append("\\\\")
                        '\n' -> append("\\n")
                        '\t' -> append("\\t")
                        else -> append(c)
                    }
                }
            }
        }

        private fun unescape(value: String?): String {
            if (value.isNullOrEmpty()) return ""
            return buildString(value.length) {
                var i = 0
                while (i < value.length) {
                    val c = value[i]
                    if (c == '\\' && i + 1 < value.length) {
                        when (val next = value[++i]) {
                            'n' -> append('\n')
                            't' -> append('\t')
                            else -> append(next)
                        }
                    } else append(c)
                    i++
                }
            }
        }
    }
}
