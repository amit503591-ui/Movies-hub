package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.model.CatalogTaxonomy
import com.example.model.MediaItem
import com.example.model.MediaType
import com.example.model.RecommendationItem
import com.example.model.ThemeMode
import com.example.ui.DiscoveryUiState
import com.example.ui.components.EditorialSectionHeader
import com.example.ui.components.MediaPosterCard
import com.example.ui.components.ThemeToggleButton
import com.example.ui.components.TrailerPlayerDialog
import com.example.ui.theme.StarGold
import java.util.Locale

@Composable
fun DiscoverScreen(
    discoveryState: DiscoveryUiState,
    recommendations: List<RecommendationItem>,
    themeMode: ThemeMode,
    onToggleTheme: (ThemeMode) -> Unit,
    onSelectGenre: (String) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onSelectYear: (String) -> Unit,
    onRefresh: () -> Unit,
    onSearchBarClick: () -> Unit,
    onOpenForYou: () -> Unit,
    onMediaClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var trailerMedia by remember { mutableStateOf<MediaItem?>(null) }

    val applyFilters: (List<MediaItem>) -> List<MediaItem> = { list ->
        list.filter { item ->
            CatalogTaxonomy.matchesGenre(item, discoveryState.selectedGenre) &&
                CatalogTaxonomy.matchesLanguage(item, discoveryState.selectedLanguage)
        }
    }

    val filteredNewLaunches = remember(
        discoveryState.newLaunches,
        discoveryState.selectedGenre,
        discoveryState.selectedLanguage,
    ) {
        applyFilters(discoveryState.newLaunches).take(30)
    }

    val selectedYearItems = remember(
        discoveryState.popularByYear,
        discoveryState.selectedYear,
        discoveryState.selectedGenre,
        discoveryState.selectedLanguage,
    ) {
        applyFilters(discoveryState.popularByYear[discoveryState.selectedYear].orEmpty()).take(24)
    }

    val filteredAllTimePopular = remember(
        discoveryState.allTimePopular,
        discoveryState.selectedGenre,
        discoveryState.selectedLanguage,
    ) {
        applyFilters(discoveryState.allTimePopular).take(30)
    }

    val filteredFreeToStream = remember(
        discoveryState.freeToStream,
        discoveryState.selectedGenre,
        discoveryState.selectedLanguage,
    ) {
        applyFilters(discoveryState.freeToStream).take(30)
    }

    val filteredIndianCinema = remember(
        discoveryState.indianCinema,
        discoveryState.selectedGenre,
        discoveryState.selectedLanguage,
    ) {
        applyFilters(discoveryState.indianCinema).take(35)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "CineVault",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Live Movies & Television Archive",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("refresh_catalog_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.cd_refresh),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ThemeToggleButton(
                        themeMode = themeMode,
                        onToggleTheme = onToggleTheme,
                    )
                }
            }
        }

        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onSearchBarClick)
                    .testTag("discover_search_bar"),
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Search movies, TV shows, cast...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
        }

        if (discoveryState.isLoading && discoveryState.featured == null) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Auto-fetching live movies & TV shows...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else if (discoveryState.errorMessage != null && discoveryState.newLaunches.isEmpty() && discoveryState.allTimePopular.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = discoveryState.errorMessage,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = onRefresh) {
                        Text(text = stringResource(R.string.action_retry))
                    }
                }
            }
        } else {
            discoveryState.featured?.let { hero ->
                item {
                    FeaturedSpotlightCard(
                        media = hero,
                        onPlayTrailer = { trailerMedia = hero },
                        onOpenDetail = { onMediaClick(hero.id) },
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }

            // World Language Filter Row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Languages",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(discoveryState.availableLanguages, key = { "lang_$it" }) { language ->
                        val selected = language == discoveryState.selectedLanguage
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectLanguage(language) },
                            label = {
                                Text(
                                    text = if (language == "All") "All Languages" else language,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.tertiary,
                                selectedLabelColor = MaterialTheme.colorScheme.onTertiary,
                            ),
                            modifier = Modifier.testTag("language_chip_$language"),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // All Genres Filter Row
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(discoveryState.availableGenres, key = { "genre_$it" }) { genre ->
                        val selected = genre == discoveryState.selectedGenre
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectGenre(genre) },
                            label = {
                                Text(
                                    text = if (genre == "All") "All Genres" else genre,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier.testTag("genre_chip_$genre"),
                        )
                    }
                }
                if (discoveryState.isFilterLoading) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
            }

            // 1. NEW LAUNCHES (First!)
            if (filteredNewLaunches.isNotEmpty()) {
                item {
                    EditorialSectionHeader(
                        title = "New Launches",
                        subtitle = "Newest movies & TV releases — freshest arrivals first",
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(filteredNewLaunches, key = { "new_${it.id}" }) { media ->
                            MediaPosterCard(
                                media = media,
                                badgeText = if (media.releaseYear.isNotBlank()) "NEW · ${media.releaseYear}" else "NEW",
                                onClick = { onMediaClick(media.id) },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(26.dp))
                }
            }

            // 2. MOST POPULAR BY YEAR (Second!)
            if (discoveryState.availableYears.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        EditorialSectionHeader(
                            title = "Most Popular by Year",
                            subtitle = if (discoveryState.selectedYear.isNotBlank()) {
                                "Top movies & series released in ${discoveryState.selectedYear}"
                            } else {
                                "Browse top releases year by year"
                            },
                            modifier = Modifier.weight(1f),
                        )
                        if (discoveryState.isYearLoading) {
                            Spacer(modifier = Modifier.width(8.dp))
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(discoveryState.availableYears, key = { "year_$it" }) { year ->
                            val selected = year == discoveryState.selectedYear
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectYear(year) },
                                label = {
                                    Text(
                                        text = year,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondary,
                                ),
                                modifier = Modifier.testTag("year_chip_$year"),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    if (selectedYearItems.isEmpty() && !discoveryState.isYearLoading) {
                        Text(
                            text = "No matching titles found for ${discoveryState.selectedYear} in this genre.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        )
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            itemsIndexed(
                                items = selectedYearItems,
                                key = { _, item -> "year_${discoveryState.selectedYear}_${item.id}" },
                            ) { index, media ->
                                MediaPosterCard(
                                    media = media,
                                    badgeText = "#${index + 1}",
                                    onClick = { onMediaClick(media.id) },
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(26.dp))
                }
            }

            // 3. ALL-TIME POPULAR (Third!)
            if (filteredAllTimePopular.isNotEmpty()) {
                item {
                    EditorialSectionHeader(
                        title = "All-Time Popular",
                        subtitle = "Highest-rated iconic films & timeless TV series",
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        itemsIndexed(
                            items = filteredAllTimePopular,
                            key = { _, item -> "alltime_${item.id}" },
                        ) { index, media ->
                            MediaPosterCard(
                                media = media,
                                badgeText = "#${index + 1}",
                                onClick = { onMediaClick(media.id) },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(26.dp))
                }
            }

            // 4. FREE STREAM & DOWNLOAD (In-App Iframe Player)
            if (filteredFreeToStream.isNotEmpty()) {
                item {
                    EditorialSectionHeader(
                        title = "Free Stream & Download",
                        subtitle = "Legal archival films & free series with in-app iframe player",
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(filteredFreeToStream, key = { "free_${it.id}" }) { media ->
                            MediaPosterCard(
                                media = media,
                                badgeText = if (!media.iframeEmbedUrl.isNullOrBlank()) "FREE IFRAME" else "FREE",
                                onClick = { onMediaClick(media.id) },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(26.dp))
                }
            }

            // 5. INDIAN MOVIES & TV SHOWS
            if (filteredIndianCinema.isNotEmpty()) {
                item {
                    EditorialSectionHeader(
                        title = "Indian Movies & TV Shows",
                        subtitle = "Hindi, Tamil, Telugu, Malayalam, Kannada, Bengali, Marathi & Punjabi",
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(filteredIndianCinema, key = { "india_${it.id}" }) { media ->
                            MediaPosterCard(
                                media = media,
                                badgeText = when {
                                    !media.iframeEmbedUrl.isNullOrBlank() -> "FREE STREAM"
                                    media.language.isNotBlank() -> media.language.uppercase(Locale.US)
                                    else -> "INDIA"
                                },
                                onClick = { onMediaClick(media.id) },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(26.dp))
                }
            }

            // 6. Personalized Recommendations Rail (below primary tiers)
            if (recommendations.isNotEmpty() && discoveryState.selectedGenre == "All" && discoveryState.selectedLanguage == "All") {
                item {
                    EditorialSectionHeader(
                        title = "Picked For You",
                        subtitle = "Tailored to your watch history & favorite genres",
                        actionLabel = "See All",
                        onActionClick = onOpenForYou,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(recommendations.take(10), key = { "rec_${it.media.id}" }) { rec ->
                            MediaPosterCard(
                                media = rec.media,
                                badgeText = "${rec.matchPercent}%",
                                onClick = { onMediaClick(rec.media.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    trailerMedia?.let { media ->
        TrailerPlayerDialog(
            title = media.title,
            streamUrl = media.officialTrailerStreamUrl,
            youtubeUrl = media.officialTrailerYoutubeUrl,
            onDismiss = { trailerMedia = null },
        )
    }
}

@Composable
private fun FeaturedSpotlightCard(
    media: MediaItem,
    onPlayTrailer: () -> Unit,
    onOpenDetail: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(340.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onOpenDetail)
            .testTag("featured_spotlight_card"),
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(media.backdropUrl ?: media.posterUrl)
                .crossfade(true)
                .build(),
            contentDescription = media.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.15f),
                            Color.Black.copy(alpha = 0.55f),
                            Color(0xFF0E0D12).copy(alpha = 0.96f),
                        )
                    )
                ),
        )

        Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp),
        ) {
            Text(
                text = if (media.type == MediaType.MOVIE) "NEW LAUNCH FILM" else "NEW LAUNCH SERIES",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(18.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (media.releaseYear.isNotBlank()) {
                    Text(
                        text = media.releaseYear,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFE5DFD5),
                    )
                }
                media.genres.take(2).forEach { genre ->
                    Text(
                        text = "· $genre",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFE5DFD5),
                    )
                }
                media.externalRating?.let { score ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = StarGold,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = String.format(Locale.US, "%.1f", score),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = media.title,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = media.storyline,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFD5CFC5),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onPlayTrailer,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("hero_trailer_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_watch_trailer),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onOpenDetail,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("hero_details_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Details")
                }
            }
        }
    }
}
