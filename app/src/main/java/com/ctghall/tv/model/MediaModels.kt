package com.ctghall.tv.model

data class Category(
    val id: String,
    val name: String,
    val url: String,
    val isSeries: Boolean = false
)

data class MediaItem(
    val rawName: String,
    val cleanTitle: String,
    val year: String? = null,
    val quality: String? = null,
    val url: String,
    val isFolder: Boolean,
    val isSeriesCategory: Boolean = false,
    val localPosterUrl: String? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val overview: String? = null,
    val rating: String? = null,
    val genres: String? = null,
    val metadataLoaded: Boolean = false
)
