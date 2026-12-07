package com.ctghall.tv.data

import com.ctghall.tv.model.Category

object CategoryRepository {
    val categories = listOf(
        Category(
            id = "english_movies",
            name = "English Movies",
            url = "https://ctghall.com/Data/Movies/English/",
            isSeries = false
        ),
        Category(
            id = "hindi_movies",
            name = "Hindi Movies",
            url = "https://ctghall.com/Data/Movies/Hindi/",
            isSeries = false
        ),
        Category(
            id = "indian_bangla",
            name = "Indian Bangla",
            url = "https://ctghall.com/Data/Movies/Indian-Bangla/",
            isSeries = false
        ),
        Category(
            id = "foreign_movies",
            name = "Foreign Movies",
            url = "https://ctghall.com/Data/Movies/Foreign/",
            isSeries = false
        ),
        Category(
            id = "asian_movies",
            name = "Asian Movies",
            url = "https://ctghall.com/Data/Movies/Asian/",
            isSeries = false
        ),
        Category(
            id = "south_indian",
            name = "South Indian",
            url = "https://ctghall.com/Data/Movies/South-Indian/",
            isSeries = false
        ),
        Category(
            id = "english_series",
            name = "English TV Series",
            url = "https://ctghall.com/Data/TV-Series/English/",
            isSeries = true
        ),
        Category(
            id = "indian_shows",
            name = "Indian TV Shows",
            url = "https://ctghall.com/Data/TV-Series/Indian-Web-Shows/",
            isSeries = true
        ),
        Category(
            id = "foreign_shows",
            name = "Foreign TV Shows",
            url = "https://ctghall.com/Data/TV-Series/Foreign/",
            isSeries = true
        ),
        Category(
            id = "korean_shows",
            name = "Korean TV Shows",
            url = "https://ctghall.com/Data/TV-Series/Korean/",
            isSeries = true
        ),
        Category(
            id = "doc_films",
            name = "Documentary Films",
            url = "https://ctghall.com/Data/Video%20%26%20Documentary/Documentary-Films/",
            isSeries = false
        ),
        Category(
            id = "doc_series",
            name = "Documentary Series",
            url = "https://ctghall.com/Data/Video%20%26%20Documentary/Documentary-Series/",
            isSeries = true
        )
    )
}
