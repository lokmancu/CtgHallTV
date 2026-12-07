package com.ctghall.tv.data

import com.ctghall.tv.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

object DirectoryScanner {

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val videoExtensions = setOf(
        "mp4", "mkv", "avi", "mov", "webm", "m4v", "ts", "flv", "wmv", "mpg", "mpeg", "m3u8"
    )

    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp")

    private val junkTokens = Regex(
        "\\b(1080p|720p|480p|2160p|4k|bluray|brrip|webrip|web-dl|hdrip|dvdrip|x264|x265|hevc|h264|aac|dts|ac3|10bit|6ch|esub|sub|hindi|english|dual|audio|uncut|extended|remastered|yify|rarbg|psa)\\b",
        RegexOption.IGNORE_CASE
    )

    suspend fun scanDirectory(
        directoryUrl: String,
        isSeriesCategory: Boolean
    ): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        try {
            val normalizedUrl = if (directoryUrl.endsWith("/")) directoryUrl else "$directoryUrl/"
            val request = Request.Builder()
                .url(normalizedUrl)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) CtgHallTV/1.0")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        Exception("HTTP ${response.code}: Could not load $normalizedUrl")
                    )
                }
                val html = response.body?.string().orEmpty()
                val doc = Jsoup.parse(html, normalizedUrl)
                val links = doc.select("a[href]")

                var folderPoster: String? = null
                val rawEntries = mutableListOf<Pair<String, String>>()

                for (el in links) {
                    val href = el.attr("href").trim()
                    val text = el.text().trim()
                    if (href.isEmpty() ||
                        href.startsWith("?") ||
                        href.startsWith("#") ||
                        href == "../" ||
                        href == "/" ||
                        text.equals("Parent Directory", ignoreCase = true) ||
                        text.equals("Name", ignoreCase = true) ||
                        text.equals("Last modified", ignoreCase = true) ||
                        text.equals("Size", ignoreCase = true) ||
                        text.equals("Description", ignoreCase = true)
                    ) continue

                    val absUrl = el.absUrl("href")
                    if (absUrl.isEmpty() || absUrl == normalizedUrl) continue
                    if (absUrl.length < normalizedUrl.length && normalizedUrl.startsWith(absUrl)) continue

                    val fileName = extractName(href, text)
                    val ext = fileName.substringAfterLast('.', "").lowercase()
                    if (ext in imageExtensions && folderPoster == null) {
                        folderPoster = absUrl
                    }
                    rawEntries.add(fileName to absUrl)
                }

                val items = mutableListOf<MediaItem>()
                val seenUrls = HashSet<String>()

                for ((name, absUrl) in rawEntries) {
                    if (!seenUrls.add(absUrl)) continue
                    val isFolder = absUrl.endsWith("/")
                    val ext = name.substringAfterLast('.', "").lowercase()
                    if (!isFolder && ext !in videoExtensions) continue

                    val parsed = parseTitleInfo(name)
                    items.add(
                        MediaItem(
                            rawName = name,
                            cleanTitle = parsed.title,
                            year = parsed.year,
                            quality = parsed.quality,
                            url = absUrl,
                            isFolder = isFolder,
                            isSeriesCategory = isSeriesCategory,
                            localPosterUrl = if (!isFolder) folderPoster else null
                        )
                    )
                }

                val sorted = items.sortedWith(
                    compareByDescending<MediaItem> { it.isFolder }
                        .thenBy { it.cleanTitle.lowercase() }
                )
                Result.success(sorted)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun extractName(href: String, linkText: String): String {
        val cleanedHref = href.trimEnd('/').substringAfterLast('/')
        val candidate = if (cleanedHref.isNotBlank()) cleanedHref else linkText.trimEnd('/')
        return try {
            URLDecoder.decode(candidate, "UTF-8")
        } catch (_: Exception) {
            candidate
        }
    }

    data class ParsedTitle(val title: String, val year: String?, val quality: String?)

    fun parseTitleInfo(raw: String): ParsedTitle {
        var working = raw.trimEnd('/')
        val dotIndex = working.lastIndexOf('.')
        if (dotIndex > 0 && working.substring(dotIndex + 1).lowercase() in videoExtensions) {
            working = working.substring(0, dotIndex)
        }

        val qualityMatch = Regex("\\b(2160p|4K|1080p|720p|480p)\\b", RegexOption.IGNORE_CASE)
            .find(working)
        val quality = qualityMatch?.value?.uppercase()

        val yearMatch = Regex("(19\\d{2}|20\\d{2})").find(working)
        val year = yearMatch?.value

        var titlePart = working
        if (yearMatch != null && yearMatch.range.first > 2) {
            titlePart = working.substring(0, yearMatch.range.first)
        } else if (qualityMatch != null && qualityMatch.range.first > 2) {
            titlePart = working.substring(0, qualityMatch.range.first)
        }

        titlePart = titlePart
            .replace('.', ' ')
            .replace('_', ' ')
            .replace(junkTokens, " ")
            .replace(Regex("[\\[\\]()]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '-', '|', ':')

        if (titlePart.isBlank()) {
            titlePart = working.replace('.', ' ').replace('_', ' ').trim()
        }

        return ParsedTitle(title = titlePart, year = year, quality = quality)
    }
}
