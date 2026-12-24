package com.example.domain

import com.example.model.ImportedChannelPreview
import org.json.JSONArray
import org.json.JSONObject

object SubscriptionImporter {

    private val channelIdRegex = Regex("^UC[A-Za-z0-9_-]{20,26}$")
    private val channelUrlIdRegex = Regex("/channel/(UC[A-Za-z0-9_-]{20,26})")

    /**
     * Defensively parses either YouTube Takeout subscriptions.csv or NewPipe JSON export.
     * Handles optional UTF-8 BOM, RFC-4180 quoted fields containing commas, and UC... channel IDs.
     */
    fun parse(
        rawContent: String,
        existingChannelIds: Set<String>,
    ): List<ImportedChannelPreview> {
        val cleaned = rawContent.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) return emptyList()

        val parsed = if (cleaned.startsWith("{") || cleaned.startsWith("[")) {
            parseNewPipeJson(cleaned)
        } else {
            parseTakeoutCsv(cleaned)
        }

        val seen = HashSet<String>(parsed.size)
        return parsed.filter { preview ->
            preview.channelId.isNotBlank() && seen.add(preview.channelId)
        }.map { preview ->
            preview.copy(isDuplicate = preview.channelId in existingChannelIds)
        }
    }

    private fun parseTakeoutCsv(csv: String): List<ImportedChannelPreview> {
        val rows = parseCsvRows(csv)
        if (rows.isEmpty()) return emptyList()

        val results = mutableListOf<ImportedChannelPreview>()
        val header = rows.first().map { it.trim().lowercase() }
        val hasHeader = header.any {
            it.contains("channel id") || it.contains("channel url") || it.contains("channel title")
        }

        val idIdx = header.indexOfFirst { it.contains("channel id") }.takeIf { it >= 0 } ?: 0
        val urlIdx = header.indexOfFirst { it.contains("channel url") }.takeIf { it >= 0 } ?: 1
        val titleIdx = header.indexOfFirst { it.contains("channel title") || it == "title" || it == "name" }
            .takeIf { it >= 0 } ?: 2

        val dataRows = if (hasHeader) rows.drop(1) else rows
        for (cols in dataRows) {
            if (cols.all { it.isBlank() }) continue
            val rawId = cols.getOrNull(idIdx)?.trim().orEmpty()
            val rawUrl = cols.getOrNull(urlIdx)?.trim().orEmpty()
            val rawTitle = cols.getOrNull(titleIdx)?.trim().orEmpty()

            val extractedId = when {
                channelIdRegex.matches(rawId) -> rawId
                channelUrlIdRegex.find(rawUrl) != null -> channelUrlIdRegex.find(rawUrl)!!.groupValues[1]
                channelUrlIdRegex.find(rawId) != null -> channelUrlIdRegex.find(rawId)!!.groupValues[1]
                rawId.startsWith("UC") && rawId.length >= 16 -> rawId
                else -> continue
            }

            val url = when {
                rawUrl.startsWith("http") -> rawUrl.replace("http://", "https://")
                else -> "https://www.youtube.com/channel/$extractedId"
            }
            val title = rawTitle.ifBlank { extractedId }

            results.add(
                ImportedChannelPreview(
                    channelId = extractedId,
                    name = title,
                    url = url,
                ),
            )
        }
        return results
    }

    private fun parseNewPipeJson(json: String): List<ImportedChannelPreview> {
        return runCatching {
            val array = if (json.startsWith("[")) {
                JSONArray(json)
            } else {
                val root = JSONObject(json)
                root.optJSONArray("subscriptions")
                    ?: root.optJSONArray("channels")
                    ?: JSONArray()
            }
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val serviceId = obj.optInt("service_id", 0)
                    // 0 is YouTube in NewPipe exports; allow if missing or 0
                    if (obj.has("service_id") && serviceId != 0) continue

                    val url = obj.optString("url", "").trim().replace("http://", "https://")
                    if (url.isBlank()) continue
                    val name = obj.optString("name", "").trim().ifBlank { url.substringAfterLast("/") }
                    val id = channelUrlIdRegex.find(url)?.groupValues?.getOrNull(1)
                        ?: obj.optString("channel_id", "").takeIf { it.isNotBlank() }
                        ?: url.substringAfterLast("/").takeIf { it.isNotBlank() }
                        ?: continue
                    val avatar = obj.optString("avatar_url", obj.optString("avatar", "")).trim()
                    add(
                        ImportedChannelPreview(
                            channelId = id,
                            name = name,
                            url = url,
                            avatarUrl = ArtworkUrlResolver.upgradeUrl(avatar),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Minimal RFC-4180 compliant CSV parser handling quoted fields, escaped quotes (""),
     * commas inside quotes, and CR/LF line endings.
     */
    private fun parseCsvRows(input: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val len = input.length

        while (i < len) {
            val ch = input[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < len && input[i + 1] == '"') {
                            field.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        field.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == ',' -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                }
                ch == '\r' -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                    rows.add(currentRow.toList())
                    currentRow.clear()
                    if (i + 1 < len && input[i + 1] == '\n') i++
                }
                ch == '\n' -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                    rows.add(currentRow.toList())
                    currentRow.clear()
                }
                else -> field.append(ch)
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            rows.add(currentRow.toList())
        }
        return rows
    }
}
