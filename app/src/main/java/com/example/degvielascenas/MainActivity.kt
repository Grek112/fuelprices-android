package com.example.degvielascenas

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                FuelApp()
            }
        }
    }
}

data class BottomMenuItem(
    val title: String,
    val icon: String
)

@Composable
fun FuelApp() {

    var loggedInUser by remember {
        mutableStateOf<AuthUserDto?>(null)
    }

    var selectedPage by rememberSaveable {
        mutableStateOf(0)
    }

    var favoriteStationIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var favoritePromotionIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var requestedStationId by remember { mutableStateOf<Long?>(null) }
    var promotionToLocate by remember { mutableStateOf<PromotionDto?>(null) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // All favorites belong to the authenticated user. Clear on logout.
    LaunchedEffect(loggedInUser?.id) {
        favoriteStationIds = emptySet()
        favoritePromotionIds = emptySet()
        if (loggedInUser != null) {
            try {
                val favorites = ApiClient.stationApi.getFavorites()
                favoriteStationIds = favorites.stationIds.toSet()
                favoritePromotionIds = favorites.promotionIds.toSet()
            } catch (e: Exception) {
                snackbarHostState.showSnackbar("Neizdevās ielādēt izlasi")
            }
        }
    }

    val toggleStationFavorite: (Long) -> Unit = { stationId ->
        val currentUserId = loggedInUser?.id
        if (currentUserId == null) {
            selectedPage = 4
        } else {
            scope.launch {
                try {
                    val isFavorite = stationId in favoriteStationIds
                    if (isFavorite) {
                        ApiClient.stationApi.removeFavoriteStation(stationId)
                    } else {
                        ApiClient.stationApi.addFavoriteStation(stationId)
                    }
                    if (loggedInUser?.id == currentUserId) {
                        favoriteStationIds = if (isFavorite) {
                            favoriteStationIds - stationId
                        } else {
                            favoriteStationIds + stationId
                        }
                    }
                } catch (e: Exception) {
                    snackbarHostState.showSnackbar("Neizdevās saglabāt DUS izlasē")
                }
            }
        }
    }

    val togglePromotionFavorite: (Long) -> Unit = { promotionId ->
        val currentUserId = loggedInUser?.id
        if (currentUserId == null) {
            selectedPage = 4
        } else {
            scope.launch {
                try {
                    val isFavorite = promotionId in favoritePromotionIds
                    if (isFavorite) {
                        ApiClient.stationApi.removeFavoritePromotion(promotionId)
                    } else {
                        ApiClient.stationApi.addFavoritePromotion(promotionId)
                    }
                    if (loggedInUser?.id == currentUserId) {
                        favoritePromotionIds = if (isFavorite) {
                            favoritePromotionIds - promotionId
                        } else {
                            favoritePromotionIds + promotionId
                        }
                    }
                } catch (e: Exception) {
                    snackbarHostState.showSnackbar("Neizdevās saglabāt akciju izlasē")
                }
            }
        }
    }

    val menuItems = listOf(
        BottomMenuItem("Karte", "🗺️"),
        BottomMenuItem("Salīdzināt", "📊"),
        BottomMenuItem("Akcijas", "🏷️"),
        BottomMenuItem("Izlase", "❤️"),
        BottomMenuItem("Profils", "👤")
    )

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = androidx.compose.ui.graphics.Color.White
            ) {
                menuItems.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = selectedPage == index,
                        onClick = {
                            selectedPage = index
                        },
                        icon = {
                            val iconId = when (index) {
                                0 -> R.drawable.fuel_nav_map
                                1 -> R.drawable.fuel_nav_compare
                                2 -> R.drawable.fuel_nav_offers
                                3 -> R.drawable.fuel_nav_favorites
                                else -> R.drawable.fuel_nav_profile
                            }
                            androidx.compose.material3.Icon(
                                painter = androidx.compose.ui.res.painterResource(iconId),
                                contentDescription = null
                            )
                        },
                        label = {
                            Text(item.title)
                        },
                        colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                            selectedIconColor = androidx.compose.ui.graphics.Color.Black,
                            selectedTextColor = androidx.compose.ui.graphics.Color.Black,
                            unselectedIconColor = androidx.compose.ui.graphics.Color(0xFF616161),
                            unselectedTextColor = androidx.compose.ui.graphics.Color(0xFF616161),
                            indicatorColor = androidx.compose.ui.graphics.Color(0xFFE6E6E6)
                        )
                    )
                }
            }
        }
    ) { innerPadding ->

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedPage) {

                0 -> MapScreen(
                    isLoggedIn = loggedInUser != null,
                    onLoginRequired = { selectedPage = 4 },
                    favoriteStationIds = favoriteStationIds,
                    onToggleFavorite = toggleStationFavorite,
                    stationToOpenId = requestedStationId,
                    onStationOpened = { requestedStationId = null }
                )

                1 -> CompareScreen()

                2 -> PromotionsScreen(
                    favoritePromotionIds = favoritePromotionIds,
                    onToggleFavorite = togglePromotionFavorite,
                    onOpenPromotion = { promotion -> promotionToLocate = promotion }
                )

                3 -> FavoritesScreen(
                    isLoggedIn = loggedInUser != null,
                    onLoginRequired = { selectedPage = 4 },
                    favoriteStationIds = favoriteStationIds,
                    favoritePromotionIds = favoritePromotionIds,
                    onToggleStation = toggleStationFavorite,
                    onTogglePromotion = togglePromotionFavorite,
                    onOpenStation = { stationId ->
                        requestedStationId = stationId
                        selectedPage = 0
                    },
                    onOpenPromotion = { promotion -> promotionToLocate = promotion }
                )

                4 -> AuthProfileScreen(
                    currentUser = loggedInUser,
                    onLoggedIn = { user ->
                        loggedInUser = user
                    },
                    onLogout = {
                        loggedInUser = null
                    }
                )
            }
        }
    }

    PromotionStationPicker(
        promotion = promotionToLocate,
        onDismiss = { promotionToLocate = null },
        onOpenStation = { stationId ->
            promotionToLocate = null
            requestedStationId = stationId
            selectedPage = 0
        }
    )
}

@Composable
fun PlaceholderScreen(
    title: String,
    description: String
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = description,
            modifier = Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.bodyLarge
        )
    }
}
