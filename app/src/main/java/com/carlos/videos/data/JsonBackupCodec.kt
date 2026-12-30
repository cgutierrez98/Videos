package com.carlos.videos.data

import java.util.Locale

object JsonBackupCodec {
    @JvmStatic
    fun serialize(data: BookmarkAndStreamStore.BackupData): String {
        val sb = StringBuilder(512)
        sb.append("{\n")
        sb.append("  \"version\": 1,\n")
        sb.append("  \"themeMode\": ").append(data.themeMode).append(",\n")
        sb.append("  \"seekStepSeconds\": ").append(data.seekStepSeconds).append(",\n")
        sb.append("  \"swapGestures\": ").append(data.swapGestures).append(",\n")
        sb.append("  \"autoPip\": ").append(data.autoPip).append(",\n")
        sb.append("  \"volumeBoostPercent\": ").append(data.volumeBoostPercent).append(",\n")
        sb.append("  \"eqEnabled\": ").append(data.eqEnabled).append(",\n")
        sb.append("  \"eqPreset\": ").append(data.eqPreset).append(",\n")
        sb.append("  \"eqBands\": [")
        val bands = if (data.eqBands.size == 5) data.eqBands else FloatArray(5)
        for (i in 0 until 5) {
            if (i > 0) sb.append(", ")
            sb.append(String.format(Locale.US, "%.2f", bands[i]))
        }
        sb.append("],\n")

        sb.append("  \"favorites\": [")
        val sortedFavs = data.favorites.sorted()
        for (i in sortedFavs.indices) {
            if (i > 0) sb.append(", ")
            appendJsonString(sb, sortedFavs[i])
        }
        sb.append("],\n")

        sb.append("  \"playlistsRaw\": ")
        appendJsonString(sb, data.playlistsRaw)
        sb.append(",\n")

        sb.append("  \"recentStreamsRaw\": ")
        appendJsonString(sb, data.recentStreamsRaw)
        sb.append(",\n")

        sb.append("  \"bookmarks\": {")
        if (data.bookmarksRawByUri.isNotEmpty()) {
            var idx = 0
            for ((k, v) in data.bookmarksRawByUri) {
                if (idx++ > 0) sb.append(",")
                sb.append("\n    ")
                appendJsonString(sb, k)
                sb.append(": ")
                appendJsonString(sb, v)
            }
            sb.append("\n  ")
        }
        sb.append("}\n}")
        return sb.toString()
    }

    @JvmStatic
    fun parseGenericJson(json: String?): Any? {
        if (json.isNullOrBlank()) throw IllegalArgumentException("Empty JSON")
        val reader = JsonReader(json)
        val root = reader.parseValue()
        reader.skipWhitespace()
        if (!reader.isAtEnd()) throw IllegalArgumentException("Trailing characters after JSON value")
        return root
    }

    @JvmStatic
    fun deserialize(json: String?): BookmarkAndStreamStore.BackupData {
        val rootObj = parseGenericJson(json)
        if (rootObj !is Map<*, *>) throw IllegalArgumentException("Invalid JSON root object")
        @Suppress("UNCHECKED_CAST")
        val map = rootObj as Map<String, Any?>
        if (!map.containsKey("version") && !map.containsKey("playlistsRaw") && !map.containsKey("favorites")) {
            throw IllegalArgumentException("Unrecognized backup schema")
        }

        val data = BookmarkAndStreamStore.BackupData()
        data.themeMode = (map["themeMode"] as? Number)?.toInt() ?: LibraryPreferences.THEME_DARK
        val step = (map["seekStepSeconds"] as? Number)?.toInt() ?: 10
        data.seekStepSeconds = if (step == 5 || step == 10 || step == 15 || step == 30) step else 10
        data.swapGestures = map["swapGestures"] as? Boolean ?: false
        data.autoPip = map["autoPip"] as? Boolean ?: false
        data.volumeBoostPercent = ((map["volumeBoostPercent"] as? Number)?.toInt() ?: 100).coerceIn(100, 200)
        data.eqEnabled = map["eqEnabled"] as? Boolean ?: false
        data.eqPreset = (map["eqPreset"] as? Number)?.toInt() ?: 0

        (map["eqBands"] as? List<*>)?.let { list ->
            for (i in 0 until minOf(5, list.size)) {
                (list[i] as? Number)?.let { data.eqBands[i] = it.toFloat() }
            }
        }
        (map["favorites"] as? List<*>)?.forEach { item ->
            if (item is String && item.isNotEmpty()) data.favorites.add(item)
        }
        data.playlistsRaw = map["playlistsRaw"] as? String ?: ""
        data.recentStreamsRaw = map["recentStreamsRaw"] as? String ?: ""
        (map["bookmarks"] as? Map<*, *>)?.forEach { (k, v) ->
            if (k is String && v is String) data.bookmarksRawByUri[k] = v
        }
        return data
    }

    private fun appendJsonString(sb: StringBuilder, value: String?) {
        sb.append('"')
        value?.forEach { c ->
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c.code < 0x20) sb.append(String.format(Locale.US, "\\u%04x", c.code)) else sb.append(c)
            }
        }
        sb.append('"')
    }

    private class JsonReader(private val src: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= src.length

        fun skipWhitespace() {
            while (pos < src.length) {
                val c = src[pos]
                if (c == ' ' || c == '\n' || c == '\r' || c == '\t' || c == '\uFEFF') pos++ else break
            }
        }

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) throw IllegalArgumentException("Unexpected end of JSON")
            return when (val c = src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                else -> if (c == '-' || c in '0'..'9') parseNumber() else throw IllegalArgumentException("Unexpected token at $pos")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++
            val obj = linkedMapOf<String, Any?>()
            skipWhitespace()
            if (pos < src.length && src[pos] == '}') { pos++; return obj }
            while (true) {
                skipWhitespace()
                if (pos >= src.length || src[pos] != '"') throw IllegalArgumentException("Expected object key at $pos")
                val key = parseString()
                skipWhitespace()
                if (pos >= src.length || src[pos] != ':') throw IllegalArgumentException("Expected ':' at $pos")
                pos++
                obj[key] = parseValue()
                skipWhitespace()
                if (pos >= src.length) throw IllegalArgumentException("Unterminated object")
                val sep = src[pos++]
                if (sep == '}') return obj
                if (sep != ',') throw IllegalArgumentException("Expected ',' or '}' at ${pos - 1}")
            }
        }

        private fun parseArray(): List<Any?> {
            pos++
            val list = mutableListOf<Any?>()
            skipWhitespace()
            if (pos < src.length && src[pos] == ']') { pos++; return list }
            while (true) {
                list.add(parseValue())
                skipWhitespace()
                if (pos >= src.length) throw IllegalArgumentException("Unterminated array")
                val sep = src[pos++]
                if (sep == ']') return list
                if (sep != ',') throw IllegalArgumentException("Expected ',' or ']' at ${pos - 1}")
            }
        }

        private fun parseString(): String {
            pos++
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                if (c == '"') return sb.toString()
                if (c == '\\') {
                    if (pos >= src.length) throw IllegalArgumentException("Unterminated escape")
                    when (val esc = src[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 > src.length) throw IllegalArgumentException("Invalid unicode escape")
                            sb.append(src.substring(pos, pos + 4).toInt(16).toChar())
                            pos += 4
                        }
                        else -> throw IllegalArgumentException("Invalid escape \\$esc")
                    }
                } else sb.append(c)
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseBoolean(): Boolean = when {
            src.startsWith("true", pos) -> { pos += 4; true }
            src.startsWith("false", pos) -> { pos += 5; false }
            else -> throw IllegalArgumentException("Invalid boolean at $pos")
        }

        private fun parseNull(): Any? {
            if (src.startsWith("null", pos)) { pos += 4; return null }
            throw IllegalArgumentException("Invalid null at $pos")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (src[pos] == '-') pos++
            while (pos < src.length && (src[pos] in '0'..'9' || src[pos] == '.' || src[pos] == 'e' || src[pos] == 'E' || src[pos] == '+' || src[pos] == '-')) {
                pos++
            }
            val token = src.substring(start, pos)
            return try {
                if (token.contains('.') || token.contains('e') || token.contains('E')) token.toDouble() else token.toLong()
            } catch (e: NumberFormatException) {
                throw IllegalArgumentException("Invalid number: $token", e)
            }
        }
    }
}
