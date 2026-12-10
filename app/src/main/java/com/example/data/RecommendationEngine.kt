package com.example.data

import com.example.model.MediaItem
import com.example.model.MediaType
import com.example.model.RecommendationItem
import com.example.model.WatchHistoryEntry
import com.example.model.WatchStatus
import kotlin.math.roundToInt

object RecommendationEngine {

    fun extractTopGenres(
        history: List<WatchHistoryEntry>,
        favoriteGenres: List<String>,
    ): List<String> {
        val weights = mutableMapOf<String, Double>()
        favoriteGenres.forEach { genre ->
            weights[genre] = (weights[genre] ?: 0.0) + 3.0
        }
        history.forEach { entry ->
            val baseWeight = when (entry.parsedStatus()) {
                WatchStatus.WATCHED -> 2.5
                WatchStatus.WATCHLIST -> 1.5
            }
            val ratingMultiplier = when (entry.userRating.toInt()) {
                5 -> 2.0
                4 -> 1.5
                3 -> 1.0
                2 -> -0.5
                1 -> -1.5
                else -> 1.0
            }
            entry.genres.forEach { genre ->
                weights[genre] = (weights[genre] ?: 0.0) + (baseWeight * ratingMultiplier)
            }
        }
        return weights.entries
            .filter { it.value > 0.0 }
            .sortedByDescending { it.value }
            .map { it.key }
            .take(5)
    }

    fun buildRecommendations(
        candidates: List<MediaItem>,
        history: List<WatchHistoryEntry>,
        favoriteGenres: List<String>,
        limit: Int = 20,
    ): List<RecommendationItem> {
        val watchedIds = history
            .filter { it.parsedStatus() == WatchStatus.WATCHED }
            .map { it.mediaId }
            .toSet()

        val genreScores = mutableMapOf<String, Double>()
        val castScores = mutableMapOf<String, Double>()
        val directorScores = mutableMapOf<String, Double>()
        val typeScores = mutableMapOf<MediaType, Double>()
        val genreSourceTitle = mutableMapOf<String, String>()
        val personSourceTitle = mutableMapOf<String, String>()

        favoriteGenres.forEach { genre ->
            val key = genre.lowercase()
            genreScores[key] = (genreScores[key] ?: 0.0) + 3.5
        }

        history.forEach { entry ->
            val statusWeight = if (entry.parsedStatus() == WatchStatus.WATCHED) 2.5 else 1.4
            val ratingFactor = when (entry.userRating.toInt()) {
                5 -> 2.2
                4 -> 1.6
                3 -> 1.0
                2 -> -0.6
                1 -> -1.5
                else -> 1.0
            }
            val weight = statusWeight * ratingFactor

            val type = entry.parsedType()
            typeScores[type] = (typeScores[type] ?: 0.0) + weight

            entry.genres.forEach { g ->
                val key = g.lowercase()
                genreScores[key] = (genreScores[key] ?: 0.0) + weight
                if (weight > 0 && key !in genreSourceTitle) {
                    genreSourceTitle[key] = entry.title
                }
            }
            entry.castNames.forEach { actor ->
                val key = actor.lowercase()
                castScores[key] = (castScores[key] ?: 0.0) + weight * 1.4
                if (weight > 0 && key !in personSourceTitle) {
                    personSourceTitle[key] = entry.title
                }
            }
            entry.director?.takeIf { it.isNotBlank() }?.let { dir ->
                val key = dir.lowercase()
                directorScores[key] = (directorScores[key] ?: 0.0) + weight * 1.6
                if (weight > 0 && key !in personSourceTitle) {
                    personSourceTitle[key] = entry.title
                }
            }
        }

        val hasPersonalSignals = genreScores.isNotEmpty() || castScores.isNotEmpty() || directorScores.isNotEmpty()

        val eligible = candidates
            .filter { it.id !in watchedIds }
            .distinctBy { it.id }

        if (!hasPersonalSignals) {
            return eligible
                .sortedByDescending { (it.externalRating ?: 7.5) + if (it.officialTrailerStreamUrl != null) 0.4 else 0.0 }
                .take(limit)
                .map { media ->
                    val score = ((media.externalRating ?: 7.8) * 10.0).roundToInt().coerceIn(74, 95)
                    val topGenre = media.genres.firstOrNull() ?: media.type.label
                    RecommendationItem(
                        media = media,
                        matchPercent = score,
                        reason = "Acclaimed $topGenre pick · Log watched titles to personalize",
                    )
                }
        }

        val scored = eligible.map { media ->
            var score = 0.0
            var bestGenreMatch: String? = null
            var bestGenreWeight = 0.0
            var bestPersonMatch: String? = null
            var bestPersonWeight = 0.0

            media.genres.forEach { g ->
                val w = genreScores[g.lowercase()] ?: 0.0
                score += w
                if (w > bestGenreWeight) {
                    bestGenreWeight = w
                    bestGenreMatch = g
                }
            }

            media.cast.forEach { member ->
                val w = castScores[member.name.lowercase()] ?: 0.0
                score += w
                if (w > bestPersonWeight) {
                    bestPersonWeight = w
                    bestPersonMatch = member.name
                }
            }

            media.directorOrNetwork?.let { dir ->
                val w = directorScores[dir.lowercase()] ?: 0.0
                score += w
                if (w > bestPersonWeight) {
                    bestPersonWeight = w
                    bestPersonMatch = dir
                }
            }

            val typeAffinity = typeScores[media.type] ?: 0.0
            if (typeAffinity > 0) score += 0.8

            val qualityBoost = ((media.externalRating ?: 7.4) - 6.0).coerceAtLeast(0.0) * 0.6
            score += qualityBoost

            val reason = when {
                bestPersonMatch != null -> {
                    val src = personSourceTitle[bestPersonMatch!!.lowercase()]
                    if (src != null) "Features $bestPersonMatch · Like $src"
                    else "Matches your interest in $bestPersonMatch"
                }
                bestGenreMatch != null -> {
                    val src = genreSourceTitle[bestGenreMatch!!.lowercase()]
                    if (src != null) "Because you watched $src ($bestGenreMatch)"
                    else "Matches your favorite $bestGenreMatch picks"
                }
                else -> "Top rated ${media.type.label} curated for your vault"
            }

            Triple(media, score, reason)
        }

        val maxScore = scored.maxOfOrNull { it.second }?.coerceAtLeast(1.0) ?: 1.0
        return scored
            .sortedByDescending { it.second }
            .take(limit)
            .map { (media, rawScore, reason) ->
                val normalized = (68.0 + (rawScore.coerceAtLeast(0.0) / maxScore) * 30.0)
                    .roundToInt()
                    .coerceIn(68, 98)
                RecommendationItem(
                    media = media,
                    matchPercent = normalized,
                    reason = reason,
                )
            }
    }
}
