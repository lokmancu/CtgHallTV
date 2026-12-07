package com.ctghall.tv.data

import com.ctghall.tv.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

object MetadataFetcher {

    data class EnrichedMeta(
        val posterUrl: String? = null,
        val backdropUrl: String? = null,
        val overview: String? = null,
        val rating: String? = null,
        val genres: String? = null,
        val year: String? = null
    )

    private val cache = ConcurrentHashMap<String, EnrichedMeta>()

    suspend fun enrich(item: MediaItem, tmdbApiKey: String): MediaItem {
        val cacheKey = "${item.cleanTitle.lowercase()}_${item.year.orEmpty()}_${item.isSeriesCategory}"
        cache[cacheKey]?.let { cached ->
            return item.copy(
                posterUrl = cached.posterUrl ?: item.localPosterUrl,
                backdropUrl = cached.backdropUrl ?: cached.posterUrl ?: item.localPosterUrl,
                overview = cached.overview,
                rating = cached.rating,
                genres = cached.genres,
                year = item.year ?: cached.year,
                metadataLoaded = true
            )
        }

        val fetched = withContext(Dispatchers.IO) {
            var meta: EnrichedMeta? = null
            if (tmdbApiKey.isNotBlank()) {
                meta = fetchFromTmdb(item.cleanTitle, item.year, item.isSeriesCategory, tmdbApiKey.trim())
            }
            if (meta == null || meta.posterUrl == null) {
                meta = if (item.isSeriesCategory) {
                    fetchFromTvMaze(item.cleanTitle) ?: fetchFromItunes(item.cleanTitle, isTv = true)
                } else {
                    fetchFromItunes(item.cleanTitle, isTv = false) ?: fetchFromTvMaze(item.cleanTitle)
                }
            }
            meta ?: EnrichedMeta()
        }

        cache[cacheKey] = fetched
        return item.copy(
            posterUrl = fetched.posterUrl ?: item.localPosterUrl,
            backdropUrl = fetched.backdropUrl ?: fetched.posterUrl ?: item.localPosterUrl,
            overview = fetched.overview,
            rating = fetched.rating,
            genres = fetched.genres,
            year = item.year ?: fetched.year,
            metadataLoaded = true
        )
    }

    private fun fetchFromTmdb(
        title: String,
        year: String?,
        isSeries: Boolean,
        apiKey: String
    ): EnrichedMeta? {
        return try {
            val encoded = URLEncoder.encode(title, "UTF-8")
            val endpoint = if (isSeries) "tv" else "movie"
            val yearParam = if (!year.isNullOrBlank()) {
                if (isSeries) "&first_air_date_year=$year" else "&year=$year"
            } else ""
            val url = "https://api.themoviedb.org/3/search/$endpoint?api_key=$apiKey&query=$encoded$yearParam"
            val req = Request.Builder().url(url).build()
            DirectoryScanner.httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string().orEmpty())
                val results = json.optJSONArray("results") ?: return null
                if (results.length() == 0) return null
                val first = results.getJSONObject(0)
                val posterPath = first.optString("poster_path", "")
                val backdropPath = first.optString("backdrop_path", "")
                val vote = first.optDouble("vote_average", 0.0)
                val date = first.optString(if (isSeries) "first_air_date" else "release_date", "")
                EnrichedMeta(
                    posterUrl = if (posterPath.isNotBlank() && posterPath != "null")
                        "https://image.tmdb.org/t/p/w500$posterPath" else null,
                    backdropUrl = if (backdropPath.isNotBlank() && backdropPath != "null")
                        "https://image.tmdb.org/t/p/w1280$backdropPath" else null,
                    overview = first.optString("overview").takeIf { it.isNotBlank() },
                    rating = if (vote > 0) String.format("%.1f", vote) else null,
                    year = date.take(4).takeIf { it.length == 4 }
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromItunes(title: String, isTv: Boolean): EnrichedMeta? {
        return try {
            val encoded = URLEncoder.encode(title, "UTF-8")
            val entity = if (isTv) "tvSeason" else "movie"
            val url = "https://itunes.apple.com/search?term=$encoded&entity=$entity&limit=1"
            val req = Request.Builder().url(url).build()
            DirectoryScanner.httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string().orEmpty())
                val results = json.optJSONArray("results") ?: return null
                if (results.length() == 0) return null
                val first = results.getJSONObject(0)
                val art100 = first.optString("artworkUrl100", "")
                val highRes = if (art100.isNotBlank()) art100.replace("100x100bb", "600x900bb") else null
                val overview = first.optString("longDescription")
                    .ifBlank { first.optString("shortDescription") }
                    .takeIf { it.isNotBlank() }
                val releaseDate = first.optString("releaseDate", "")
                val genre = first.optString("primaryGenreName", "").takeIf { it.isNotBlank() }
                EnrichedMeta(
                    posterUrl = highRes,
                    backdropUrl = highRes,
                    overview = overview,
                    genres = genre,
                    year = releaseDate.take(4).takeIf { it.length == 4 }
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromTvMaze(title: String): EnrichedMeta? {
        return try {
            val encoded = URLEncoder.encode(title, "UTF-8")
            val url = "https://api.tvmaze.com/singlesearch/shows?q=$encoded"
            val req = Request.Builder().url(url).build()
            DirectoryScanner.httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string().orEmpty())
                val imageObj = json.optJSONObject("image")
                val medium = imageObj?.optString("medium")
                val original = imageObj?.optString("original")
                val summaryRaw = json.optString("summary", "")
                val summaryClean = summaryRaw.replace(Regex("<[^>]*>"), "").trim()
                val ratingVal = json.optJSONObject("rating")?.optDouble("average", 0.0) ?: 0.0
                val premiered = json.optString("premiered", "")
                val genresArr = json.optJSONArray("genres")
                val genres = if (genresArr != null && genresArr.length() > 0) {
                    (0 until minOf(3, genresArr.length())).joinToString(" • ") { genresArr.getString(it) }
                } else null

                EnrichedMeta(
                    posterUrl = medium?.takeIf { it.isNotBlank() } ?: original,
                    backdropUrl = original?.takeIf { it.isNotBlank() } ?: medium,
                    overview = summaryClean.takeIf { it.isNotBlank() },
                    rating = if (ratingVal > 0) String.format("%.1f", ratingVal) else null,
                    genres = genres,
                    year = premiered.take(4).takeIf { it.length == 4 }
                )
            }
        } catch (_: Exception) {
            null
        }
    }
}
