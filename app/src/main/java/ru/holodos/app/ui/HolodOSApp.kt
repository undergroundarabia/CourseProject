package ru.holodos.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.LaunchedEffect
import ru.holodos.app.domain.forServings
import ru.holodos.app.domain.validConsumption
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.holodos.app.data.formatAmount
import ru.holodos.app.R
import ru.holodos.app.domain.AppRole
import ru.holodos.app.domain.AccessControl
import ru.holodos.app.domain.BaseUnit
import ru.holodos.app.domain.CatalogProduct
import ru.holodos.app.domain.DemoAccounts
import ru.holodos.app.domain.DemoUser
import ru.holodos.app.domain.FamilyRole
import ru.holodos.app.domain.FamilyMember
import ru.holodos.app.domain.FamilyJoinResult
import ru.holodos.app.domain.HistoryEntry
import ru.holodos.app.domain.MeasurementConverter
import ru.holodos.app.domain.MeasurementUnit
import ru.holodos.app.domain.OnlineMeasureNormalizer
import ru.holodos.app.domain.PantryBatch
import ru.holodos.app.domain.PantryItem
import ru.holodos.app.domain.OnlineRecipe
import ru.holodos.app.domain.OnlineIngredient
import ru.holodos.app.domain.OnlineRecipeMatch
import ru.holodos.app.domain.OnlineRecipeMatcher
import ru.holodos.app.domain.ProductCategory
import ru.holodos.app.domain.Permission
import ru.holodos.app.domain.RecipeMatch
import ru.holodos.app.domain.Recipe
import ru.holodos.app.domain.ShoppingItem
import ru.holodos.app.domain.UserPreferences
import ru.holodos.app.ui.theme.DangerRed
import ru.holodos.app.ui.theme.LeafDark
import ru.holodos.app.ui.theme.LeafGreen
import ru.holodos.app.ui.theme.MutedInk
import ru.holodos.app.ui.theme.SkyBlue
import ru.holodos.app.ui.theme.SoftGreen
import ru.holodos.app.ui.theme.WarningOrange

private enum class MainTab(val icon: Int) {
    FRIDGE(R.drawable.pantry), RECIPES(R.drawable.dish), ADD(R.drawable.holodos),
    DISCOVER(R.drawable.basket), SHOPPING(R.drawable.checklist)
}

@Composable
internal fun KitchenTitle() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.holodos), null, Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)))
        Spacer(Modifier.width(12.dp))
        Text(stringResource(R.string.app_name), fontSize = 34.sp, fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.SansSerif, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun HolodOSApp(viewModel: HolodViewModel, onTestNotification: () -> Unit = {}, onAccount: () -> Unit = {}, onExit: (() -> Unit)? = null) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val user = state.user
    val context = LocalContext.current
    val selectedDb = CurrentFamily.current?.key ?: "demo"
    LaunchedEffect(user?.id,selectedDb) {
        context.getSharedPreferences("alerts",0).edit().putString("db",
            if (user?.familyRole == null) null else selectedDb).apply()
    }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }
    when {
        state.loading -> LoadingScreen()
        user == null -> LoginScreen(state.familyMembers, viewModel::login, onAccount)
        user.role == AppRole.GUEST -> GuestFeed(
            recipes = state.onlineRecipes,
            matches = state.recipeMatches,
            catalog = state.catalog,
            loading = state.onlineLoading,
            onSearch = viewModel::refreshOnlineRecipes,
            onLogout = viewModel::logout,
        )
        user.role == AppRole.USER && user.familyRole == null -> JoinFamilyScreen(
            user = user,
            loading = state.familyJoinLoading,
            result = state.familyJoinResult,
            onJoin = viewModel::joinFamily,
            onLogout = viewModel::logout,
        )
        else -> MainShell(state, viewModel, onTestNotification, onExit)
    }
}

@Composable
private fun LoadingScreen() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.loading), color = LeafDark, fontWeight = FontWeight.Bold)
    }
}

private val avatarColors = listOf(
    Color(0xFF536F80), Color(0xFF9D4953), Color(0xFF326D64),
    Color(0xFF765793), Color(0xFFA55A26), Color(0xFF48548B)
)

@Composable
private fun ProfileAvatar(id: String, name: String, diameter: Dp = 44.dp, modifier: Modifier = Modifier) {
    val index = DemoAccounts.all.indexOfFirst { it.id == id }.takeIf { it >= 0 }
        ?: Math.floorMod(id.hashCode(), avatarColors.size)
    val letter = name.trim().firstOrNull()?.uppercase() ?: "?"
    Box(modifier.size(diameter).clip(CircleShape).background(avatarColors[index]),
        contentAlignment = Alignment.Center) {
        Text(letter, color = Color.White, fontWeight = FontWeight.SemiBold,
            fontSize = (diameter.value * .46f).sp, maxLines = 1)
    }
}

@Composable
private fun LoginScreen(members: List<FamilyMember>, onLogin: (DemoUser) -> Unit, onAccount: () -> Unit) {
    var showProfiles by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showProfiles) { showProfiles = false }
    if (!showProfiles) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 28.dp),
            contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 400.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally) {
                KitchenTitle()
                Spacer(Modifier.height(32.dp))
                Button(onClick = onAccount, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                    shape = RoundedCornerShape(16.dp)) {
                    Text(stringResource(R.string.account_entry), fontSize = 16.sp)
                }
                Spacer(Modifier.height(14.dp))
                OutlinedButton(onClick = { showProfiles = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp), shape = RoundedCornerShape(16.dp)) {
                    Text(stringResource(R.string.demo_entry), fontSize = 16.sp)
                }
            }
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TextButton(onClick = { showProfiles = false }) { Text("←  " + stringResource(R.string.back)) }
            Text(stringResource(R.string.demo_login), fontWeight = FontWeight.Bold, fontSize = 24.sp)
        }
        items(DemoAccounts.all) { profile ->
            val member = members.firstOrNull { it.userId == profile.id }
            val user = if (member == null) profile else profile.copy(familyRole = member.familyRole)
            OutlinedCard(
                modifier = Modifier.fillMaxWidth().clickable { onLogin(user) },
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProfileAvatar(user.id, localizedUserName(user))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(localizedUserName(user), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(roleLabel(user), color = MutedInk)
                    }
                    Text("→", color = MutedInk, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

    }
}

@Composable
private fun JoinFamilyScreen(
    user: DemoUser,
    loading: Boolean,
    result: FamilyJoinResult?,
    onJoin: (String) -> Unit,
    onLogout: () -> Unit,
) {
    var code by remember { mutableStateOf("") }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            ProfileAvatar(user.id, localizedUserName(user), 62.dp)
            Text(stringResource(R.string.join_family_title), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = LeafDark)

        }
        item {
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.trim() },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.family_code_hint)) },
                leadingIcon = { Icon(painterResource(R.drawable.checklist),null,Modifier.size(20.dp)) },
                singleLine = true,
                isError = result == FamilyJoinResult.INVALID_CODE || result == FamilyJoinResult.EXPIRED,
                supportingText = {
                    when (result) {
                        FamilyJoinResult.INVALID_CODE -> Text(stringResource(R.string.family_code_invalid))
                        FamilyJoinResult.EXPIRED -> Text(stringResource(R.string.family_code_expired))
                        else -> Text(stringResource(R.string.family_code_security_hint))
                    }
                },
                shape = RoundedCornerShape(12.dp),
            )
        }
        item {
            Button(
                onClick = { onJoin(code) },
                enabled = code.isNotBlank() && !loading,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(if (loading) R.string.family_joining else R.string.join_family_action)) }
        }

        item {
            OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.switch_account))
            }
        }
    }
}

@Composable
private fun ExtraRecipes(count: Int, expanded: Boolean, toggle: () -> Unit) {
    TextButton(onClick = toggle, modifier = Modifier.fillMaxWidth()) {
        val label = stringResource(R.string.online_ideas_title)
        Text("$label ($count) " + if (expanded) "▴" else "▾")
    }
}

@Composable
private fun GuestFeed(
    matches: List<RecipeMatch>,
    catalog: List<CatalogProduct>,
    recipes: List<OnlineRecipe>,
    loading: Boolean,
    onSearch: (String) -> Unit,
    onLogout: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var showExtra by remember(query) { mutableStateOf(false) }
    val local = filterCatalog(matches, catalog, query).sortedBy { it.recipe.title }
    val filtered = recipes.filter { recipe ->
        query.isBlank() || recipe.searchableOnlineText().contains(query, true)
    }
    Scaffold(
        topBar = {
            AppHeader(
                title = stringResource(R.string.popular_recipes),
                subtitle = stringResource(R.string.guest_mode),
                user = DemoAccounts.guest,
                onProfile = onLogout,
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.online_search_hint)) },
                    leadingIcon = { Icon(painterResource(R.drawable.search_food),null,Modifier.size(21.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
                Button(
                    onClick = { showExtra = true; onSearch(query) },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) { Text(stringResource(if (loading) R.string.online_loading else R.string.search_online)) }
            }
            if (!loading && filtered.isEmpty() && local.isEmpty()) {
                item { EmptyState("🌍", stringResource(R.string.online_empty_title), stringResource(R.string.online_empty_body)) }
            }
            if (filtered.isNotEmpty()) item {
                ExtraRecipes(filtered.size, showExtra) { showExtra = !showExtra }
            }
            if (showExtra) items(filtered, key = { "online-${it.id}" }) { recipe ->
                OnlineRecipeCard(recipe)
            }
            items(local, key = { it.recipe.id }) { match ->
                RecipeCard(match, catalog, guest = true, onFavorite = {}, onAction = {})
            }
            item {
                OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.switch_account)) }
            }
        }
    }
}

@Composable
private fun MainShell(state: HolodUiState, viewModel: HolodViewModel, onTestNotification: () -> Unit, onExit: (() -> Unit)?) {
    var tab by remember { mutableStateOf(MainTab.FRIDGE) }
    var portions by remember { mutableStateOf<Int?>(null) }
    val meals = portions?.let { count -> state.recipeMatches.map { it.forServings(count) } } ?: state.recipeMatches
    val online = portions?.let { count -> state.onlineRecipeMatches.map { it.forServings(count) } } ?: state.onlineRecipeMatches
    var showAdd by remember { mutableStateOf(false) }
    var showProfile by remember { mutableStateOf(false) }
    var fridgeVersion by remember { mutableStateOf(0) }
    var recipeDialog by remember { mutableStateOf<RecipeMatch?>(null) }
    var onlineRecipeDialog by remember { mutableStateOf<OnlineRecipeMatch?>(null) }
    var purchaseItem by remember { mutableStateOf<ShoppingItem?>(null) }

    Scaffold(
        topBar = {
            AppHeader(
                title = when (tab) {
                    MainTab.FRIDGE -> stringResource(R.string.title_fridge)
                    MainTab.RECIPES -> stringResource(R.string.title_can_cook)
                    MainTab.DISCOVER -> stringResource(R.string.title_buy_more)
                    MainTab.SHOPPING -> stringResource(R.string.title_shopping)
                    MainTab.ADD -> stringResource(R.string.title_add)
                },
                subtitle = CurrentFamily.current?.let { it.name } ?: stringResource(R.string.family_name),
                user = state.user!!,
                onProfile = { showProfile = true },
            )
        },
        bottomBar = {
            BottomNavigation(tab) { selected ->
                if (selected == MainTab.ADD) showAdd = true else tab = selected
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                MainTab.FRIDGE -> androidx.compose.runtime.key(fridgeVersion) { FridgeScreen(
                    pantry = state.pantry,
                    allowEditing = AccessControl.can(state.user!!, Permission.EDIT_PANTRY),
                    onDeleteBatch = viewModel::deleteBatch,
                    onUpdateBatch = viewModel::updateBatch,
                    onMergeBatches = viewModel::mergeMatchingBatches,
                ) }
                MainTab.RECIPES -> RecipesScreen(
                    portions = portions, onPortions = { portions = it },
                    matches = meals.filter { it.canCook },
                    catalog = state.catalog,
                    favoriteIds = state.favoriteIds,
                    canCookTab = true,
                    onlineMatches = online.filter { it.canCook },
                    onlineLoading = state.onlineLoading,
                    onOnlineSearch = { if (it.isBlank()) viewModel.refreshOnlineRecommendations() else viewModel.refreshOnlineRecipes(it) },
                    onOnlineAddMissing = viewModel::addOnlineMissing,
                    onOnlineCook = { selected -> onlineRecipeDialog = state.onlineRecipeMatches.firstOrNull { it.recipe.id == selected.recipe.id } },
                    onFavorite = viewModel::toggleFavorite,
                    onAction = { recipeDialog = it },
                )
                MainTab.DISCOVER -> RecipesScreen(
                    portions = portions, onPortions = { portions = it },
                    matches = meals.filterNot { it.canCook },
                    catalog = state.catalog,
                    favoriteIds = state.favoriteIds,
                    canCookTab = false,
                    onlineMatches = online.filterNot { it.canCook },
                    onlineLoading = state.onlineLoading,
                    onOnlineSearch = viewModel::refreshOnlineRecipes,
                    onOnlineAddMissing = viewModel::addOnlineMissing,
                    onOnlineCook = { selected -> onlineRecipeDialog = state.onlineRecipeMatches.firstOrNull { it.recipe.id == selected.recipe.id } },
                    onFavorite = viewModel::toggleFavorite,
                    onAction = viewModel::addMissing,
                )
                MainTab.SHOPPING -> ShoppingScreen(
                    items = state.shopping,
                    onToggle = viewModel::toggleShopping,
                    onDelete = viewModel::removeShopping,
                    onPurchased = { purchaseItem = it },
                )
                MainTab.ADD -> Unit
            }
        }
    }

    if (showAdd) {
        AddProductDialog(
            catalog = state.catalog,
            onDismiss = { showAdd = false },
            onAdd = { product, quantity, date ->
                viewModel.addProduct(product.id, quantity, date)
                showAdd = false
            },
        )
    }
    if (showProfile) {
        ProfileDialog(
            repo = viewModel.repository,
            user = state.user!!,
            history = state.history,
            catalog = state.catalog,
            preferences = state.preferences,
            onDismiss = { showProfile = false },
            onResetDemo = {
                showProfile = false
                portions = null
                tab = MainTab.FRIDGE
                fridgeVersion++
                viewModel.resetDemoStock()
            },
            onLogout = {
                showProfile = false
                if (onExit != null) onExit() else viewModel.logout()
            },
            onSaveCatalogProduct = viewModel::saveCatalogProduct,
            onDeleteCatalogProduct = viewModel::deleteCatalogProduct,
            onSavePreferences = viewModel::savePreferences,
            onTestNotification = onTestNotification,
            familyMembers = state.familyMembers,
            activeFamilyInvite = state.activeFamilyInvite,
            onGenerateFamilyInvite = viewModel::generateFamilyInvite,
            onRevokeFamilyInvite = viewModel::revokeFamilyInvite,
            onChangeFamilyRole = viewModel::changeFamilyRole,
        )
    }
    recipeDialog?.let { match ->
        CookDialog(
            match = match,
            catalog = state.catalog,
            onDismiss = { recipeDialog = null },
            onCook = { servings, amounts ->
                viewModel.consume(match, servings, amounts)
                recipeDialog = null
            },
        )
    }
    onlineRecipeDialog?.let { match ->
        OnlineCookDialog(
            initialCount = portions ?: 1,
            match = match,
            onDismiss = { onlineRecipeDialog = null },
            onCook = { servings, amounts ->
                viewModel.consumeOnline(match, servings, amounts)
                onlineRecipeDialog = null
            },
        )
    }
    purchaseItem?.let { item ->
        PurchaseDialog(
            item = item,
            onDismiss = { purchaseItem = null },
            onConfirm = { date ->
                viewModel.purchaseShopping(item.product.id, date)
                purchaseItem = null
            },
        )
    }
}

@Composable
private fun AppHeader(title: String, subtitle: String, user: DemoUser, onProfile: () -> Unit) {
    Surface(shadowElevation = 2.dp, color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, fontFamily=FontFamily.SansSerif, fontWeight=FontWeight.SemiBold, color=MaterialTheme.colorScheme.primary, fontSize=24.sp)
                Text(subtitle, color = MutedInk, fontSize = 13.sp)
            }
            ProfileAvatar(user.id, localizedUserName(user), 46.dp,
                Modifier.clip(CircleShape).clickable(onClick = onProfile))
        }
    }
}

@Composable
private fun BottomNavigation(selected: MainTab, onSelect: (MainTab) -> Unit) {
    Surface(shadowElevation = 3.dp, color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 4.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MainTab.entries.forEach { tab ->
                if (tab == MainTab.ADD) {
                    Button(
                        onClick = { onSelect(tab) },
                        modifier = Modifier.size(52.dp),
                        shape = CircleShape,
                        contentPadding = PaddingValues(0.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    ) { Text("+", fontSize = 34.sp, fontWeight = FontWeight.Light) }
                } else {
                    Column(
                        modifier = Modifier.width(66.dp).clip(RoundedCornerShape(14.dp)).clickable { onSelect(tab) }.padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(painterResource(tab.icon), null, Modifier.size(24.dp),
                            tint = if (selected == tab) MaterialTheme.colorScheme.primary else MutedInk)
                        Text(
                            tabLabel(tab),
                            fontSize = 10.sp,
                            fontWeight = if (selected == tab) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected == tab) MaterialTheme.colorScheme.primary else MutedInk,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FridgeScreen(
    pantry: List<PantryItem>,
    allowEditing: Boolean,
    onDeleteBatch: (String) -> Unit,
    onUpdateBatch: (String, Double, LocalDate) -> Unit,
    onMergeBatches: (Long) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<ProductCategory?>(null) }
    var editingBatch by remember { mutableStateOf<Pair<CatalogProduct, PantryBatch>?>(null) }
    var deletingBatch by remember { mutableStateOf<Pair<CatalogProduct, PantryBatch>?>(null) }
    var expiryFilter by remember { mutableIntStateOf(0) }
    var sort by remember { mutableIntStateOf(0) }
    val english = isEnglishLocale()
    val filtered = pantry.filter { item ->
        val matchesDate = when (expiryFilter) {
            1 -> item.batches.any { daysUntil(it.expiresOn) in 0L..3L }
            2 -> item.batches.any { daysUntil(it.expiresOn) < 0 }
            else -> true
        }
        matchesDate &&
        (item.product.name.contains(query, ignoreCase = true) || item.product.nameEn.contains(query, ignoreCase = true)) &&
            (category == null || item.product.category == category)
    }
    .let { rows ->
        val byName = compareBy<PantryItem> { (if (english) it.product.nameEn else it.product.name).lowercase() }
        when (sort) {
            1 -> rows.sortedByDescending { it.nearestExpiry }
            2 -> rows.sortedWith(byName)
            3 -> rows.sortedWith(byName.reversed())
            else -> rows.sortedBy { it.nearestExpiry }
        }
    }
    val urgent = filtered.minByOrNull { it.nearestExpiry }?.takeIf { daysUntil(it.nearestExpiry) <= 3 }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                var menu by remember { mutableStateOf(false) }
                val options = if (english) listOf("Expiry ↑","Expiry ↓","Name ↑","Name ↓") else listOf("Срок ↑","Срок ↓","Название ↑","Название ↓")
                Box {
                    TextButton({menu=true}) { Text("" + options[sort]) }
                    DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                        options.forEachIndexed { index, text ->
                            DropdownMenuItem(text={Text(text)},onClick={sort=index;menu=false})
                        }
                    }
                }
                TextButton({sort=0; query=""; category=null; expiryFilter=0}) {Text(if (english) "Reset" else "Сбросить всё")}
            }
        }
        urgent?.let { item ->
            item {
                val expired = daysUntil(item.nearestExpiry) < 0
                Surface(shape = RoundedCornerShape(12.dp),
                    color = if (expired) DangerRed.copy(alpha=.09f) else MaterialTheme.colorScheme.tertiaryContainer) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.clock), null, Modifier.size(23.dp),
                            tint = if (expired) DangerRed else WarningOrange)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(if (expired) localizedProductName(item.product)
                                else stringResource(R.string.urgent_title, localizedProductName(item.product).replaceFirstChar { it.lowercase() }),
                                fontWeight = FontWeight.SemiBold)
                            Text(if (expired) stringResource(R.string.expired_joke)
                                else expiryText(item.nearestExpiry) + " " + stringResource(R.string.urgent_body_suffix),
                                fontSize = 14.sp, lineHeight = 19.sp,
                                color = if (expired) DangerRed else WarningOrange)
                        }
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.find_product)) },
                leadingIcon = { Icon(painterResource(R.drawable.search_food),null,Modifier.size(21.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = category == null, onClick = { category = null }, label = { Text(stringResource(R.string.all)) }) }
                items(ProductCategory.entries) { item ->
                    FilterChip(
                        selected = category == item,
                        onClick = { category = item },
                        label = { Text(categoryLabel(item)) },
                    )
                }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(3) { index ->
                    val label = listOf(R.string.all_dates, R.string.expiring_soon, R.string.expired)[index]
                    FilterChip(selected = expiryFilter == index, onClick = { expiryFilter = index },
                        label = { Text(stringResource(label)) })
                }
            }
        }
        if (filtered.isEmpty()) {
            item {
                if (pantry.isEmpty()) EmptyState("🧊", stringResource(R.string.empty_fridge_title), stringResource(R.string.empty_fridge_body))
                else EmptyState("🔎", stringResource(R.string.nothing_found_title), stringResource(R.string.nothing_found_body))
            }
        } else {
            items(filtered, key = { it.product.id }) { item ->
                PantryCard(
                    item = item,
                    allowEditing = allowEditing,
                    onEditBatch = { batch -> editingBatch = item.product to batch },
                    onDeleteBatch = { batch -> deletingBatch = item.product to batch },
                    onMergeBatches = { onMergeBatches(item.product.id) },
                )
            }
        }
    }

    editingBatch?.let { (product, batch) ->
        BatchEditorDialog(
            product = product,
            batch = batch,
            onDismiss = { editingBatch = null },
            onSave = { quantity, expiresOn ->
                onUpdateBatch(batch.id, quantity, expiresOn)
                editingBatch = null
            },
        )
    }
    deletingBatch?.let { (product, batch) ->
        AlertDialog(
            onDismissRequest = { deletingBatch = null },
            title = { Text(stringResource(R.string.delete_batch_title, localizedProductName(product)), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.delete_batch_body, formatAmount(batch.quantity), localizedUnitLabel(product.baseUnit), batch.expiresOn.toString())) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteBatch(batch.id)
                        deletingBatch = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                ) { Text(stringResource(R.string.confirm_delete)) }
            },
            dismissButton = { TextButton(onClick = { deletingBatch = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun PantryCard(
    item: PantryItem,
    allowEditing: Boolean,
    onEditBatch: (PantryBatch) -> Unit,
    onDeleteBatch: (PantryBatch) -> Unit,
    onMergeBatches: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val days = daysUntil(item.nearestExpiry)
    val color = when {
        days < 0 -> DangerRed
        days <= 1 -> DangerRed
        days <= 3 -> WarningOrange
        days <= 7 -> SkyBlue
        else -> LeafGreen
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryBadge(item.product.category)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(localizedProductName(item.product), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(
                        stringResource(R.string.batches_count, formatAmount(item.totalQuantity), localizedUnitLabel(item.product.baseUnit), item.batches.size),
                        color = MutedInk,
                    )
                }
                Surface(color = color.copy(alpha = .13f), shape = RoundedCornerShape(12.dp)) {
                    Text(expiryShort(item.nearestExpiry), color = color, fontWeight = FontWeight.Bold, modifier = Modifier.padding(9.dp))
                }
            }
            if (expanded) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = .5f))
                item.batches.forEach { batch ->
                    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${formatAmount(batch.quantity)} ${localizedUnitLabel(item.product.baseUnit)}", fontWeight = FontWeight.Bold)
                                Text(
                                    stringResource(
                                        R.string.batch_details,
                                        batch.expiresOn.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")),
                                        batch.addedBy,
                                    ),
                                    color = MutedInk,
                                    fontSize = 12.sp,
                                )
                            }
                            if (allowEditing) {
                                TextButton(onClick = { onEditBatch(batch) }) { Text(stringResource(R.string.edit)) }
                                TextButton(onClick = { onDeleteBatch(batch) }) { Text(stringResource(R.string.delete), color = DangerRed) }
                            }
                        }
                    }
                }
                if (allowEditing && item.batches.size > 1) {
                    OutlinedButton(onClick = onMergeBatches, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Text(stringResource(R.string.merge_matching_batches))
                    }
                }
            }
        }
    }
}

@Composable
private fun BatchEditorDialog(
    product: CatalogProduct,
    batch: PantryBatch,
    onDismiss: () -> Unit,
    onSave: (Double, LocalDate) -> Unit,
) {
    var quantityText by remember(batch.id) { mutableStateOf(formatAmount(batch.quantity)) }
    var expiryText by remember(batch.id) { mutableStateOf(batch.expiresOn.toString()) }
    var hasError by remember(batch.id) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_batch_title, localizedProductName(product)), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.batch_added_by, batch.addedBy), color = MutedInk)
                OutlinedTextField(
                    value = quantityText,
                    onValueChange = { quantityText = it; hasError = false },
                    label = { Text(stringResource(R.string.quantity_with_unit, localizedUnitLabel(product.baseUnit))) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = hasError,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = expiryText,
                    onValueChange = { expiryText = it; hasError = false },
                    label = { Text(stringResource(R.string.best_before_hint)) },
                    isError = hasError,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (hasError) Text(stringResource(R.string.batch_validation_error), color = DangerRed, fontSize = 12.sp)
            }
        },
        confirmButton = {
            Button(onClick = {
                val quantity = quantityText.replace(',', '.').toDoubleOrNull()
                val date = runCatching { LocalDate.parse(expiryText) }.getOrNull()
                if (quantity == null || !quantity.isFinite() || quantity <= 0.0 || date == null) {
                    hasError = true
                } else {
                    onSave(quantity, date)
                }
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun RecipesScreen(
    portions: Int?,
    onPortions: (Int?) -> Unit,
    matches: List<RecipeMatch>,
    catalog: List<CatalogProduct>,
    favoriteIds: Set<String>,
    canCookTab: Boolean,
    onlineMatches: List<OnlineRecipeMatch>,
    onlineLoading: Boolean,
    onOnlineSearch: (String) -> Unit,
    onOnlineAddMissing: (OnlineRecipeMatch) -> Unit,
    onOnlineCook: (OnlineRecipeMatch) -> Unit,
    onFavorite: (String) -> Unit,
    onAction: (RecipeMatch) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var showExtra by remember(query) { mutableStateOf(false) }
    var quickOnly by remember { mutableStateOf(false) }
    var mealType by remember { mutableStateOf("Все") }
    var cuisine by remember { mutableStateOf("Все") }
    var difficulty by remember { mutableStateOf("Все") }
    var lightOnly by remember { mutableStateOf(false) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var urgentOnly by remember { mutableStateOf(false) }
    val filtered = filterCatalog(matches, catalog, query).filter {
            (!quickOnly || it.recipe.minutes <= 30) &&
            (mealType == "Все" || it.recipe.mealType == mealType) &&
            (cuisine == "Все" || it.recipe.cuisine == cuisine) &&
            (difficulty == "Все" || it.recipe.difficulty == difficulty) &&
            (!lightOnly || it.recipe.calories <= 350) &&
            (!favoritesOnly || it.recipe.id in favoriteIds) &&
            (!urgentOnly || it.urgencyScore > 0)
    }
    val filteredOnline = onlineMatches.filter { match ->
        val recipe = match.recipe
        val category = recipe.categoryRu ?: recipe.category
        (query.isBlank() || recipe.searchableOnlineText().contains(query, true)) &&
            (cuisine == "Все" || recipe.cuisineRu == cuisine || recipe.cuisine.equals(cuisine,true)) &&
            difficulty == "Все" &&
            (!quickOnly || recipe.minutes?.let { it <= 30 } == true) &&
            (mealType == "Все" || category.equals(mealType, ignoreCase = true)) &&
            (!lightOnly || recipe.calories?.let { it <= 350 } == true) &&
            (!favoritesOnly || recipe.id in favoriteIds) &&
            (!urgentOnly || match.urgencyScore > 0)
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.servings), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = { onPortions(null) }, enabled = portions != null) {
                    Text(stringResource(R.string.as_recipe))
                }
                TextButton(onClick = { onPortions((portions ?: 2) - 1) }, enabled = (portions ?: 0) > 1) { Text("−") }
                Text(portions?.toString() ?: "·", fontWeight = FontWeight.Bold)
                TextButton(onClick = { onPortions((portions ?: 0) + 1) }, enabled = (portions ?: 0) < 20) { Text("+") }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.search_recipes)) },
                leadingIcon = { Icon(painterResource(R.drawable.search_food),null,Modifier.size(21.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )
            OutlinedButton(
                onClick = { showExtra = true; onOnlineSearch(query) },
                enabled = !onlineLoading,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) { Text(stringResource(if (onlineLoading) R.string.online_loading else R.string.search_online)) }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { TextButton({query="";quickOnly=false;mealType="Все";cuisine="Все";difficulty="Все";lightOnly=false;favoritesOnly=false;urgentOnly=false}) {Text(if(isEnglishLocale()) "Reset" else "Сбросить")} }
                item { FilterChip(selected = quickOnly, onClick = { quickOnly = !quickOnly }, label = { Text(stringResource(R.string.quick_filter)) }) }
                item { FilterChip(selected = lightOnly, onClick = { lightOnly = !lightOnly }, label = { Text(stringResource(R.string.light_only)) }) }
                item { FilterChip(selected = favoritesOnly, onClick = { favoritesOnly = !favoritesOnly }, label = { Text(stringResource(R.string.favorites_only)) }) }
                item { FilterChip(selected = urgentOnly, onClick = { urgentOnly = !urgentOnly }, label = { Text(stringResource(R.string.urgent_only)) }) }
                items(listOf("Все", "Завтрак", "Обед", "Ужин", "Закуска", "Десерт")) { type ->
                    FilterChip(selected = mealType == type, onClick = { mealType = type }, label = { Text(mealTypeLabel(type)) })
                }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("Все", "Русская", "Европейская", "Домашняя")) { type ->
                    FilterChip(selected = cuisine == type, onClick = { cuisine = type }, label = { Text(cuisineLabel(type)) })
                }
                items(listOf("Все", "Легко", "Средне")) { level ->
                    FilterChip(selected = difficulty == level, onClick = { difficulty = level }, label = { Text(difficultyFilterLabel(level)) })
                }
            }
        }
        if (filtered.isEmpty() && filteredOnline.isEmpty() && !onlineLoading) item {
            Text(stringResource(if (canCookTab) R.string.no_cook_matches else R.string.nothing_found_title), color = MutedInk)
        }
        if (filteredOnline.isNotEmpty()) item {
            ExtraRecipes(filteredOnline.size, showExtra) { showExtra = !showExtra }
        }
        if (showExtra) items(
            filteredOnline,
            key = { "online-${it.recipe.id}" },
        ) { match ->
            OnlineRecipeMatchCard(match, canCookTab, onOnlineAddMissing, onOnlineCook,
                match.recipe.id in favoriteIds) { onFavorite(match.recipe.id) }
        }
        items(filtered, key = { it.recipe.id }) { match ->
            RecipeCard(
                match = match,
                catalog = catalog,
                favorite = match.recipe.id in favoriteIds,
                onFavorite = { onFavorite(match.recipe.id) },
                onAction = { onAction(match) },
            )
        }
    }
}

@Composable
private fun OnlineRecipeMatchCard(
    match: OnlineRecipeMatch,
    canCookTab: Boolean,
    onAddMissing: (OnlineRecipeMatch) -> Unit,
    onCook: (OnlineRecipeMatch) -> Unit,
    favorite: Boolean,
    onFavorite: () -> Unit,
) {
    val recipe = match.recipe
    val uriHandler = LocalUriHandler.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column {
            RemoteRecipeImage(recipe.imageUrl)
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(localizedOnlineTitle(recipe), Modifier.weight(1f), fontFamily=FontFamily.SansSerif, fontWeight=FontWeight.SemiBold, fontSize=20.sp)
                    TextButton(onClick = onFavorite) {
                        Text(if (favorite) "♥" else "♡", color = if (favorite) DangerRed else MutedInk, fontSize = 28.sp)
                    }
                }
                Text(
                    localizedOnlineMeta(recipe),
                    color = MutedInk,
                    fontSize = 13.sp,
                )

                when {
                    match.canCook -> Text(stringResource(R.string.online_all_home), color = LeafDark, fontWeight = FontWeight.Bold)
                    match.urgencyScore > 0 -> Text(stringResource(R.string.online_saves_expiring), color = DangerRed, fontWeight = FontWeight.Bold)

                }
                match.ingredients.forEach { ingredient ->
                    val product = ingredient.product
                    val text = when {
                        product == null -> stringResource(
                            R.string.online_unknown_product,
                            localizedOnlineIngredientName(ingredient.source),
                        )
                        ingredient.isOptional -> stringResource(
                            R.string.online_to_taste,
                            localizedProductName(product),
                        )
                        ingredient.requiredAmount == null -> stringResource(
                            R.string.online_unknown_measure,
                            localizedProductName(product),
                            localizedOnlineIngredientMeasure(ingredient.source),
                        )
                        ingredient.isEnough -> stringResource(
                            R.string.online_have_amount,
                            localizedProductName(product),
                            formatAmount(ingredient.availableAmount),
                            formatAmount(ingredient.requiredAmount),
                            localizedUnitLabel(product.baseUnit),
                        )
                        else -> stringResource(
                            R.string.online_missing_amount,
                            localizedProductName(product),
                            formatAmount(requireNotNull(ingredient.missingAmount)),
                            localizedUnitLabel(product.baseUnit),
                        )
                    }
                    Text(text, color = if (ingredient.isEnough) LeafDark else MutedInk, fontSize = 13.sp)
                }
                if (!canCookTab && match.missing.isNotEmpty()) {
                    Button(onClick = { onAddMissing(match) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.add_calculated_missing))
                    }
                }
                if (match.canCook) {
                    Button(onClick = { onCook(match) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.cook_this))
                    }
                }
                OutlinedButton(
                    onClick = { uriHandler.openUri(recipe.sourceUrl) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.open_full_recipe)) }
            }
        }
    }
}

@Composable
private fun OnlineRecipeCard(recipe: OnlineRecipe) {
    val uriHandler = LocalUriHandler.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column {
            RemoteRecipeImage(recipe.imageUrl)
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(localizedOnlineTitle(recipe), fontFamily=FontFamily.SansSerif, fontWeight=FontWeight.SemiBold, fontSize=20.sp)
                Text(
                    localizedOnlineMeta(recipe),
                    color = MutedInk,
                    fontSize = 13.sp,
                )
                if (recipe.ingredients.isNotEmpty()) {
                    Text(stringResource(R.string.online_ingredients), fontWeight = FontWeight.Bold)
                    recipe.ingredients.take(5).forEach { ingredient ->
                        Text(
                            "• ${localizedOnlineIngredientMeasure(ingredient)} ${localizedOnlineIngredientName(ingredient)}".trim(),
                            color = MutedInk,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (recipe.ingredients.size > 5) {
                        Text(stringResource(R.string.more_ingredients, recipe.ingredients.size - 5), color = MutedInk, fontSize = 12.sp)
                    }
                }

                OutlinedButton(
                    onClick = { uriHandler.openUri(recipe.sourceUrl) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.open_full_recipe)) }
            }
        }
    }
}

@Composable
private fun RemoteRecipeImage(url: String) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = url) {
        value = if (url.startsWith("https://")) {
            withContext(Dispatchers.IO) {
                runCatching {
                    URL(url).openConnection().apply {
                        connectTimeout = 4000
                        readTimeout = 5000
                    }.getInputStream().use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
                }.getOrNull()
            }
        } else null
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().height(180.dp),
            contentScale = ContentScale.Crop,
        )
    }
}

private fun filterCatalog(
    matches: List<RecipeMatch>,
    catalog: List<CatalogProduct>,
    query: String,
): List<RecipeMatch> {
    if (query.isBlank()) return matches
    fun String.normalized() = lowercase().replace('ё', 'е')
    val words = query.trim().normalized().split(Regex("\\s+"))
    val names = catalog.associate { it.id to (it.name + " " + it.nameEn).normalized() }
    return matches.filter { match ->
        val title = (match.recipe.title + " " + match.recipe.titleEn).normalized()
        words.all { word -> word in title || match.ingredients.any { word in names[it.ingredient.productId].orEmpty() } }
    }
}

private val photos = android.util.LruCache<String, ImageBitmap>(12)

@Composable
private fun FoodPhoto(id: String, modifier: Modifier) {
    val assets = LocalContext.current.assets
    val photo by produceState<ImageBitmap?>(photos.get(id), id) {
        if (value == null) value = withContext(Dispatchers.IO) {
            assets.open("food/$id.webp").use { stream ->
                BitmapFactory.decodeStream(stream)?.asImageBitmap()?.also { photos.put(id, it) }
            }
        }
    }
    val shape = modifier.clip(RoundedCornerShape(12.dp)).background(SoftGreen)
    photo?.let { Image(it, null, shape, contentScale = ContentScale.Crop) } ?: Box(shape)
}

@Composable
private fun RecipeCard(
    match: RecipeMatch,
    catalog: List<CatalogProduct>,
    guest: Boolean = false,
    favorite: Boolean = false,
    onFavorite: () -> Unit,
    onAction: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val sourceUrl = match.recipe.sourceUrl?.takeIf { it.startsWith("https://") }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                FoodPhoto(match.recipe.id, Modifier.size(82.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(localizedRecipeTitle(match.recipe), fontFamily=FontFamily.SansSerif, fontWeight=FontWeight.SemiBold, fontSize=20.sp)
                    Text(stringResource(R.string.recipe_meta_full, match.recipe.minutes, match.recipe.servings, difficultyLabel(match.recipe.difficulty), match.recipe.calories), color = MutedInk, fontSize = 13.sp)
                    if (!guest && match.urgencyScore > 0) Text(stringResource(R.string.saves_products), color = DangerRed, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                if (!guest) Text(
                    if (favorite) "♥" else "♡",
                    modifier = Modifier.clickable(onClick = onFavorite).padding(4.dp),
                    color = if (favorite) DangerRed else MutedInk,
                    fontSize = 28.sp,
                )
            }
            var expanded by remember(match.recipe.id) { mutableStateOf(false) }
            TextButton(onClick = { expanded = !expanded }) {
                Text(stringResource(if (expanded) R.string.hide_details else R.string.recipe_details))
            }
            if (expanded) {
                FoodPhoto(match.recipe.id, Modifier.fillMaxWidth().height(204.dp))
                Spacer(Modifier.height(10.dp))
                match.recipe.ingredients.forEach { row ->
                    val product = catalog.firstOrNull { it.id == row.productId }
                    val name = product?.let { localizedProductName(it) } ?: stringResource(R.string.product_fallback)
                    Text("$name — ${formatAmount(row.amount)} ${localizedUnitLabel(row.unit)}")
                }
                Spacer(Modifier.height(8.dp))
                match.recipe.steps.forEachIndexed { index, step -> Text("${index + 1}. $step") }
            }
            if (!guest) {
                if (match.canCook) {
                    Button(onClick = onAction, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.cook_this))
                    }
                } else {
                    Text(stringResource(R.string.missing), fontWeight = FontWeight.Bold)
                    match.missing.forEach { missing ->
                        val product = catalog.firstOrNull { it.id == missing.ingredient.productId }
                        val name = product?.let { localizedProductName(it) } ?: stringResource(R.string.product_fallback)
                        Text(stringResource(R.string.missing_line, name, formatAmount(missing.missing), localizedUnitLabel(missing.ingredient.unit)), color = MutedInk)
                    }
                    Button(onClick = onAction, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                        Text(stringResource(R.string.add_missing))
                    }
                }
            }
            if (expanded) sourceUrl?.let { url ->
                TextButton(onClick = { uriHandler.openUri(url) }, modifier = Modifier.fillMaxWidth()) {
                    Text(match.recipe.sourceName?.let { stringResource(R.string.recipe_source, it) }
                        ?: stringResource(R.string.open_full_recipe))
                }
            }
        }
    }
}

@Composable
private fun ShoppingScreen(
    items: List<ShoppingItem>,
    onToggle: (Long, Boolean) -> Unit,
    onDelete: (Long) -> Unit,
    onPurchased: (ShoppingItem) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {

        if (items.isEmpty()) item { EmptyState("🛒", stringResource(R.string.shopping_empty_title), stringResource(R.string.shopping_empty_body)) }
        items(items, key = { it.product.id }) { item ->
            OutlinedCard(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = item.checked, onCheckedChange = { onToggle(item.product.id, it) })
                    Column(Modifier.weight(1f)) {
                        Text(localizedProductName(item.product), fontWeight = FontWeight.Bold)
                        Text("${formatAmount(item.quantity)} ${localizedUnitLabel(item.product.baseUnit)}", color = MutedInk)
                    }
                    TextButton(onClick = { onPurchased(item) }) { Text(stringResource(R.string.purchased)) }
                    TextButton(onClick = { onDelete(item.product.id) }) { Text("×", color = DangerRed, fontSize = 22.sp) }
                }
            }
        }
    }
}

@Composable
private fun AddProductDialog(
    catalog: List<CatalogProduct>,
    onDismiss: () -> Unit,
    onAdd: (CatalogProduct, Double, LocalDate) -> Unit,
) {
    var product by remember(catalog) { mutableStateOf(catalog.firstOrNull()) }
    var selectedUnit by remember(product?.id) { mutableStateOf(product?.let(::defaultMeasurementUnit)) }
    var query by remember { mutableStateOf("") }
    var quantityText by remember { mutableStateOf("") }
    var packsText by remember { mutableStateOf("1") }
    var dateText by remember { mutableStateOf(LocalDate.now().plusDays(7).toString()) }
    var showCatalog by remember { mutableStateOf(false) }
    val quantity = quantityText.replace(',', '.').toDoubleOrNull()
    val packs = packsText.toIntOrNull()
    val date = parseDate(dateText)
    val basePerPack = if (product != null && quantity != null && selectedUnit != null) {
        MeasurementConverter.toBase(quantity, selectedUnit!!, product!!)
    } else null
    val valid = basePerPack != null && basePerPack > 0 && packs != null && packs > 0 && (basePerPack * packs).isFinite() && date != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.what_bought), fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { showCatalog = !showCatalog }, modifier = Modifier.fillMaxWidth()) {
                    Text(product?.let { localizedProductName(it) } ?: stringResource(R.string.choose_product))
                }
                if (showCatalog) {
                    OutlinedTextField(query, { query = it }, label = { Text(stringResource(R.string.catalog_search)) }, singleLine = true)
                    LazyColumn(Modifier.height(180.dp)) {
                        items(catalog.filter { it.name.contains(query, true) || it.nameEn.contains(query, true) }) { item ->
                            Text(
                                localizedProductName(item),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    product = item
                                    showCatalog = false
                                }.padding(10.dp),
                                fontWeight = if (item == product) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = packsText,
                        onValueChange = { packsText = it },
                        modifier = Modifier.weight(.8f),
                        label = { Text(stringResource(R.string.packages)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = quantityText,
                        onValueChange = { quantityText = it },
                        modifier = Modifier.weight(1.2f),
                        label = { Text(stringResource(R.string.per_package, selectedUnit?.let { localizedMeasurementUnitLabel(it) }.orEmpty())) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                    )
                }
                product?.let { selectedProduct ->
                    Text(stringResource(R.string.measurement_unit), color = MutedInk, fontSize = 12.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(MeasurementConverter.supportedUnits(selectedProduct)) { unit ->
                            FilterChip(
                                selected = selectedUnit == unit,
                                onClick = { selectedUnit = unit },
                                label = { Text(localizedMeasurementUnitLabel(unit)) },
                            )
                        }
                    }
                }
                if (basePerPack != null && packs != null) {
                    Text(
                        stringResource(R.string.base_total, formatAmount(basePerPack * packs), product?.baseUnit?.let { localizedUnitLabel(it) }.orEmpty()),
                        color = LeafDark,
                        fontWeight = FontWeight.Bold,
                    )
                }
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = { Text(stringResource(R.string.best_before_hint)) },
                    isError = date == null,
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            Button(enabled = valid, onClick = { onAdd(product!!, basePerPack!! * packs!!, date!!) }) { Text(stringResource(R.string.add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun CookDialog(
    match: RecipeMatch,
    catalog: List<CatalogProduct>,
    onDismiss: () -> Unit,
    onCook: (Int, Map<Long, Double>) -> Unit,
) {
    var servings by remember { mutableIntStateOf(match.recipe.servings) }
    val factor = servings.toDouble() / match.recipe.servings
    val amounts = remember(servings) {
        match.recipe.ingredients.associate { it.productId to (it.amount * factor) }.toMutableMap()
    }
    var texts by remember(servings) { mutableStateOf(amounts.mapValues { formatAmount(it.value) }) }
    val parsed = texts.mapValues { it.value.replace(',', '.').toDoubleOrNull() ?: Double.NaN }
    val stock = match.ingredients.associate { it.ingredient.productId to it.available }
    val valid = validConsumption(parsed, stock)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cook_confirm, localizedRecipeTitle(match.recipe)), fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.servings), Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        TextButton(onClick = { if (servings > 1) servings-- }) { Text("−") }
                        Text(servings.toString(), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        TextButton(onClick = { servings++ }, enabled = servings < 20) { Text("+") }
                    }

                }
                items(match.recipe.ingredients) { ingredient ->
                    val product = catalog.firstOrNull { it.id == ingredient.productId }
                    OutlinedTextField(
                        value = texts[ingredient.productId].orEmpty(),
                        supportingText = { Text(stringResource(R.string.online_available,
                            formatAmount(stock.getValue(ingredient.productId)), localizedUnitLabel(ingredient.unit))) },
                        isError = parsed.getValue(ingredient.productId) !in 0.0..stock.getValue(ingredient.productId),
                        onValueChange = { value -> texts = texts + (ingredient.productId to value) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.ingredient_label, product?.let { localizedProductName(it) } ?: stringResource(R.string.product_fallback), localizedUnitLabel(ingredient.unit))) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                    )
                }
            }
        },
        confirmButton = {
            Button(enabled = valid, onClick = {
                onCook(servings, parsed)
            }) { Text(stringResource(R.string.cooked)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.not_yet)) } },
    )
}

@Composable
private fun OnlineCookDialog(
    initialCount: Int,
    match: OnlineRecipeMatch,
    onDismiss: () -> Unit,
    onCook: (Int, Map<Long, Double>) -> Unit,
) {
    val ingredientRows = remember(match) {
        match.ingredients
            .filter { it.isExact && !it.isOptional }
            .groupBy { requireNotNull(it.product).id }
            .map { (_, rows) ->
                Triple(
                    requireNotNull(rows.first().product),
                    rows.sumOf { requireNotNull(it.requiredAmount) },
                    rows.first().availableAmount,
                )
            }
    }
    var servings by remember { mutableIntStateOf(initialCount) }
    var texts by remember(servings, match) {
        val suggestedAmounts = OnlineRecipeMatcher.consumptionAmounts(match, servings)
        mutableStateOf(
            ingredientRows.associate { (product, _, _) ->
                product.id to formatAmount(requireNotNull(suggestedAmounts[product.id]))
            }
        )
    }
    val parsed = ingredientRows.associate { (product, _, _) ->
        product.id to texts[product.id].orEmpty().replace(',', '.').toDoubleOrNull()
    }
    val valid = ingredientRows.isNotEmpty() && ingredientRows.all { (product, _, available) ->
        val amount = parsed[product.id]
        amount != null && amount >= 0.0 && amount <= available + 1e-8
    } && parsed.values.any { (it ?: 0.0) > 0.001 }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.online_cook_confirm, localizedOnlineTitle(match.recipe)),
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.servings), Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        TextButton(onClick = { if (servings > 1) servings-- }) { Text("−") }
                        Text(servings.toString(), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        TextButton(onClick = { if (servings < 20) servings++ }) { Text("+") }
                    }

                }
                items(ingredientRows, key = { it.first.id }) { (product, _, available) ->
                    val amount = parsed[product.id]
                    val invalid = amount == null || amount < 0.0 || amount > available + 0.001
                    OutlinedTextField(
                        value = texts[product.id].orEmpty(),
                        onValueChange = { value -> texts = texts + (product.id to value) },
                        modifier = Modifier.fillMaxWidth(),
                        label = {
                            Text(
                                stringResource(
                                    R.string.ingredient_label,
                                    localizedProductName(product),
                                    localizedUnitLabel(product.baseUnit),
                                )
                            )
                        },
                        supportingText = {
                            Text(
                                if (invalid && amount != null && amount > available) {
                                    stringResource(R.string.online_not_enough, formatAmount(available), localizedUnitLabel(product.baseUnit))
                                } else {
                                    stringResource(R.string.online_available, formatAmount(available), localizedUnitLabel(product.baseUnit))
                                }
                            )
                        },
                        isError = invalid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                onClick = { onCook(servings, parsed.mapValues { requireNotNull(it.value) }) },
            ) { Text(stringResource(R.string.cooked)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.not_yet)) } },
    )
}

@Composable
private fun PurchaseDialog(item: ShoppingItem, onDismiss: () -> Unit, onConfirm: (LocalDate) -> Unit) {
    var dateText by remember { mutableStateOf(LocalDate.now().plusDays(7).toString()) }
    val date = parseDate(dateText)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.purchase_confirm, localizedProductName(item.product))) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {

                OutlinedTextField(dateText, { dateText = it }, label = { Text(stringResource(R.string.best_before_hint)) }, isError = date == null)
            }
        },
        confirmButton = { Button(enabled = date != null, onClick = { onConfirm(date!!) }) { Text(stringResource(R.string.to_fridge)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ProfileDialog(
    onResetDemo: () -> Unit,
    repo: ru.holodos.app.data.HolodRepository,
    user: DemoUser,
    history: List<HistoryEntry>,
    catalog: List<CatalogProduct>,
    preferences: UserPreferences,
    onDismiss: () -> Unit,
    onLogout: () -> Unit,
    onSaveCatalogProduct: (CatalogProduct) -> Unit,
    onDeleteCatalogProduct: (CatalogProduct) -> Unit,
    onSavePreferences: (UserPreferences) -> Unit,
    onTestNotification: () -> Unit,
    familyMembers: List<FamilyMember>,
    activeFamilyInvite: ru.holodos.app.domain.ActiveFamilyInvite?,
    onGenerateFamilyInvite: () -> Unit,
    onRevokeFamilyInvite: () -> Unit,
    onChangeFamilyRole: (FamilyMember, FamilyRole) -> Unit,
) {
    var page by remember { mutableStateOf("profile") }
    var editingProduct by remember { mutableStateOf<CatalogProduct?>(null) }
    var deletingProduct by remember { mutableStateOf<CatalogProduct?>(null) }
    val dao = repo.db.holodDao()
    val stats by remember(dao,user.id) { dao.statistics() }.collectAsStateWithLifecycle(initialValue=null)
    val canManageFamily = AccessControl.can(user, Permission.MANAGE_FAMILY)
    val canReset = CurrentFamily.current == null && repo.canResetDemo(user)
    var confirmReset by remember(user.id, repo) { mutableStateOf(false) }
    if (canReset && confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.demo_reset_title)) },
            text = { Text(stringResource(R.string.demo_reset_message)) },
            confirmButton = {
                TextButton(onClick = onResetDemo) {
                    Text(stringResource(R.string.demo_reset_confirm), color = DangerRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            if (page == "profile") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val avatar = if (canReset) Modifier.pointerInput(user.id) {
                        detectTapGestures(onLongPress = { confirmReset = true })
                    } else Modifier
                    ProfileAvatar(user.id, localizedUserName(user), 38.dp, avatar)
                    Spacer(Modifier.width(10.dp))
                    Text(localizedUserName(user), fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
                }
            } else Text(
                when (page) {
                    "history" -> stringResource(R.string.family_history)
                    "family" -> stringResource(R.string.family_screen_title)
                    "admin" -> stringResource(R.string.admin_panel)
                    else -> localizedUserName(user)
                },
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            when (page) {
                "history" -> LazyColumn(Modifier.height(360.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(history) { entry ->
                        Column {
                            Text("${entry.actor}: ${entry.details}", fontWeight = FontWeight.Bold)
                            Text(java.text.DateFormat.getDateTimeInstance().format(entry.createdAt), color = MutedInk, fontSize = 12.sp)
                        }
                    }
                }
                "family" -> FamilyPage(
                    members = familyMembers,
                    invite = activeFamilyInvite,
                    canManage = canManageFamily,
                    onGenerateInvite = onGenerateFamilyInvite,
                    onRevokeInvite = onRevokeFamilyInvite,
                    onChangeRole = onChangeFamilyRole,
                )
                "admin" -> LazyColumn(Modifier.height(360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {

                    item { AdminStat(stringResource(R.string.users), stats?.users?.toString() ?: "…") }
                    item { AdminStat(stringResource(R.string.product_catalog), stringResource(R.string.positions_count, catalog.size)) }
                    item { AdminStat(stringResource(R.string.families), stats?.families?.toString() ?: "…") }
                    item { AdminStat(stringResource(R.string.recipes), stats?.recipes?.toString() ?: "…") }
                    item {
                        Button(
                            onClick = { editingProduct = emptyCatalogProduct() },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.catalog_add_product)) }
                    }
                    items(catalog, key = { it.id }) { product ->
                        OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                            Column(Modifier.padding(12.dp)) {
                                Text(localizedProductName(product), fontWeight = FontWeight.Bold)
                                Text(categoryLabel(product.category), color = MutedInk, fontSize = 13.sp)
                                Row {
                                    TextButton(onClick = { editingProduct = product }) { Text(stringResource(R.string.catalog_edit)) }
                                    TextButton(onClick = { deletingProduct = product }) { Text(stringResource(R.string.catalog_delete), color = DangerRed) }
                                }
                            }
                        }
                    }
                }
                else -> Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(roleLabel(user), color = LeafDark, fontWeight = FontWeight.Bold)
                    val family = CurrentFamily.current
                    if (family != null) SyncControls(family)
                    FileButtons(repo,user,catalog)
                    Text(stringResource(R.string.food_preferences), fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        item {
                            FilterChip(
                                selected = preferences.vegetarianOnly,
                                onClick = { onSavePreferences(preferences.copy(vegetarianOnly = !preferences.vegetarianOnly)) },
                                label = { Text(stringResource(R.string.pref_vegetarian)) },
                            )
                        }
                        item {
                            FilterChip(
                                selected = preferences.glutenFreeOnly,
                                onClick = { onSavePreferences(preferences.copy(glutenFreeOnly = !preferences.glutenFreeOnly)) },
                                label = { Text(stringResource(R.string.pref_gluten_free)) },
                            )
                        }
                        items(
                            listOf(
                                ProductCategory.DAIRY to R.string.pref_no_dairy,
                                ProductCategory.EGGS to R.string.pref_no_eggs,
                                ProductCategory.MEAT to R.string.pref_no_meat,
                            )
                        ) { (category, label) ->
                            FilterChip(
                                selected = category in preferences.excludedCategories,
                                onClick = {
                                    val updated = if (category in preferences.excludedCategories) {
                                        preferences.excludedCategories - category
                                    } else {
                                        preferences.excludedCategories + category
                                    }
                                    onSavePreferences(preferences.copy(excludedCategories = updated))
                                },
                                label = { Text(stringResource(label)) },
                            )
                        }
                    }

                    OutlinedButton(onClick = { page = "family" }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.open_family))
                    }
                    OutlinedButton(onClick = onTestNotification, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.test_notification))
                    }

                    OutlinedButton(onClick = { page = "history" }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.family_action_history)) }
                    if (user.role == AppRole.ADMIN) {
                        Button(onClick = { page = "admin" }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = WarningOrange)) {
                            Text(stringResource(R.string.admin_panel))
                        }
                    }
                    OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.switch_account)) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (page == "profile") onDismiss() else page = "profile" }) {
                Text(stringResource(if (page == "profile") R.string.close else R.string.back))
            }
        },
    )

    editingProduct?.let { product ->
        ProductEditorDialog(
            initial = product,
            onDismiss = { editingProduct = null },
            onSave = {
                onSaveCatalogProduct(it)
                editingProduct = null
            },
        )
    }

    deletingProduct?.let { product ->
        AlertDialog(
            onDismissRequest = { deletingProduct = null },
            title = { Text(stringResource(R.string.delete_product_title, localizedProductName(product))) },
            text = { Text(stringResource(R.string.delete_product_body)) },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteCatalogProduct(product)
                    deletingProduct = null
                }) { Text(stringResource(R.string.confirm_delete), color = DangerRed) }
            },
            dismissButton = { TextButton(onClick = { deletingProduct = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun FamilyPage(
    members: List<FamilyMember>,
    invite: ru.holodos.app.domain.ActiveFamilyInvite?,
    canManage: Boolean,
    onGenerateInvite: () -> Unit,
    onRevokeInvite: () -> Unit,
    onChangeRole: (FamilyMember, FamilyRole) -> Unit,
) {
    val context = LocalContext.current
    LazyColumn(Modifier.height(430.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(CurrentFamily.current?.name ?: stringResource(R.string.family_name), style=MaterialTheme.typography.titleLarge)
        }
        items(members, key = { it.userId }) { member ->
            OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val displayName = DemoAccounts.all.firstOrNull { it.id == member.userId }
                            ?.let { localizedUserName(it) } ?: member.name
                        ProfileAvatar(member.userId, displayName, 38.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(displayName, fontWeight = FontWeight.Bold)
                            Text(familyMemberRoleLabel(member.familyRole), color = MutedInk, fontSize = 13.sp)
                        }

                    }
                    if (canManage && member.familyRole != FamilyRole.OWNER) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = member.familyRole == FamilyRole.ADULT,
                                onClick = { onChangeRole(member, FamilyRole.ADULT) },
                                label = { Text(stringResource(R.string.family_role_adult)) },
                            )
                            FilterChip(
                                selected = member.familyRole == FamilyRole.CHILD,
                                onClick = { onChangeRole(member, FamilyRole.CHILD) },
                                label = { Text(stringResource(R.string.family_role_child)) },
                            )
                        }
                    }
                }
            }
        }
        item {
            HorizontalDivider()
            Text(stringResource(R.string.family_invite_title), fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 8.dp))
        }
        if (!canManage) {
            item { Text(stringResource(R.string.family_invite_owner_only), color = MutedInk) }
        } else if (invite == null) {
            item {
                Text(stringResource(R.string.family_invite_explanation), color = MutedInk)
                Button(onClick = onGenerateInvite, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text(stringResource(R.string.generate_invite))
                }
            }
        } else {
            item {
                Surface(color = SoftGreen, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.one_time_invite), color = LeafDark, fontWeight = FontWeight.Bold)
                        Text(invite.token, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        Text(
                            stringResource(R.string.invite_expires, java.text.DateFormat.getDateTimeInstance().format(invite.expiresAt)),
                            color = MutedInk,
                            fontSize = 12.sp,
                        )
                        Button(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("HolodOS family invite", invite.token))
                                Toast.makeText(context, context.getString(R.string.invite_copied), Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.copy_invite)) }
                        TextButton(onClick = onGenerateInvite, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.regenerate_invite)) }
                        TextButton(onClick = onRevokeInvite, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.revoke_invite), color = DangerRed) }
                    }
                }
            }
        }
    }
}

@Composable
private fun familyMemberRoleLabel(role: FamilyRole): String = when (role) {
    FamilyRole.OWNER -> stringResource(R.string.family_role_owner)
    FamilyRole.ADULT -> stringResource(R.string.family_role_adult)
    FamilyRole.CHILD -> stringResource(R.string.family_role_child)
}

@Composable
private fun ProductEditorDialog(
    initial: CatalogProduct,
    onDismiss: () -> Unit,
    onSave: (CatalogProduct) -> Unit,
) {
    var nameRu by remember(initial.id) { mutableStateOf(initial.name) }
    var nameEn by remember(initial.id) { mutableStateOf(initial.nameEn) }
    var category by remember(initial.id) { mutableStateOf(initial.category) }
    var baseUnit by remember(initial.id) { mutableStateOf(initial.baseUnit) }
    var gramsText by remember(initial.id) { mutableStateOf(initial.gramsPerPiece?.let(::formatAmount).orEmpty()) }
    var densityText by remember(initial.id) { mutableStateOf(initial.densityGramsPerMilliliter?.let(::formatAmount).orEmpty()) }
    val valid = nameRu.isNotBlank() && nameEn.isNotBlank() &&
        listOf(gramsText, densityText).all { text ->
            text.isBlank() || text.decimalOrNull()?.let { it.isFinite() && it > 0 } == true
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.catalog_editor_title), fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(Modifier.height(430.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { OutlinedTextField(nameRu, { nameRu = it }, label = { Text(stringResource(R.string.name_ru)) }, singleLine = true) }
                item { OutlinedTextField(nameEn, { nameEn = it }, label = { Text(stringResource(R.string.name_en)) }, singleLine = true) }
                item { Text(stringResource(R.string.category), color = MutedInk, fontSize = 12.sp) }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(ProductCategory.entries) { item ->
                            FilterChip(selected = category == item, onClick = { category = item }, label = { Text(categoryLabel(item)) })
                        }
                    }
                }
                item { Text(stringResource(R.string.base_unit), color = MutedInk, fontSize = 12.sp) }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(BaseUnit.entries) { item ->
                            FilterChip(selected = baseUnit == item, onClick = { baseUnit = item }, label = { Text(localizedUnitLabel(item)) })
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        gramsText,
                        { gramsText = it },
                        label = { Text(stringResource(R.string.grams_per_piece)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                    )
                }
                item {
                    OutlinedTextField(
                        densityText,
                        { densityText = it },
                        label = { Text(stringResource(R.string.density)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                    )
                }
            }
        },
        confirmButton = {
            Button(enabled = valid, onClick = {
                onSave(
                    initial.copy(
                        name = nameRu.trim(),
                        nameEn = nameEn.trim(),
                        category = category,
                        baseUnit = baseUnit,
                        gramsPerPiece = gramsText.decimalOrNull(),
                        densityGramsPerMilliliter = densityText.decimalOrNull(),
                    )
                )
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun AdminStat(label: String, value: String) {
    OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(label, color = MutedInk)
            Text(value, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
    }
}

@Composable
private fun MessageCard(emoji: String, title: String, body: String, color: Color) {
    Card(
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = .11f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 34.sp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, color = color, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(body, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun EmptyState(emoji: String, title: String, body: String) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(emoji, fontSize = 54.sp)
        Text(title, fontFamily=FontFamily.SansSerif, fontWeight=FontWeight.SemiBold, fontSize=21.sp, textAlign = TextAlign.Center)
        Text(body, color = MutedInk, textAlign = TextAlign.Center)
    }
}

@Composable
private fun CategoryBadge(category: ProductCategory) {
    Surface(color = SoftGreen, shape = RoundedCornerShape(16.dp), modifier = Modifier.size(54.dp)) {
        Box(contentAlignment = Alignment.Center) { Text(categoryEmoji(category), fontSize = 28.sp) }
    }
}

@Composable
private fun roleLabel(user: DemoUser): String = when (user.role) {
    AppRole.GUEST -> stringResource(R.string.role_guest)
    AppRole.ADMIN -> stringResource(R.string.role_admin)
    AppRole.USER -> when (user.familyRole) {
        FamilyRole.OWNER -> stringResource(R.string.role_owner)
        FamilyRole.ADULT -> stringResource(R.string.role_adult)
        FamilyRole.CHILD -> stringResource(R.string.role_child)
        null -> stringResource(R.string.role_unjoined)
    }
}

@Composable
private fun categoryLabel(category: ProductCategory): String = stringResource(when (category) {
    ProductCategory.DAIRY -> R.string.category_dairy
    ProductCategory.EGGS -> R.string.category_eggs
    ProductCategory.FRUIT -> R.string.category_fruit
    ProductCategory.VEGETABLES -> R.string.category_vegetables
    ProductCategory.MEAT -> R.string.category_meat
    ProductCategory.GRAINS -> R.string.category_grains
    ProductCategory.BAKING -> R.string.category_baking
    ProductCategory.OTHER -> R.string.category_other
})

@Composable
private fun tabLabel(tab: MainTab): String = stringResource(when (tab) {
    MainTab.FRIDGE -> R.string.tab_products
    MainTab.RECIPES -> R.string.tab_cook
    MainTab.ADD -> R.string.tab_add
    MainTab.DISCOVER -> R.string.tab_buy
    MainTab.SHOPPING -> R.string.tab_shopping
})

@Composable
private fun localizedUserName(user: DemoUser): String = if (user.id.length > 10) user.name else stringResource(when (user.id) {
    "guest" -> R.string.name_guest
    "mama" -> R.string.name_mother
    "papa" -> R.string.name_father
    "anya" -> R.string.name_child
    "sasha" -> R.string.name_newcomer
    "admin" -> R.string.name_admin
    else -> R.string.role_user
})

@Composable
private fun localizedProductName(product: CatalogProduct): String =
    if (isEnglishLocale()) product.nameEn else product.name

@Composable
private fun localizedOnlineMeasure(measure: String): String {
    if (isEnglishLocale()) return measure.trim().replace(Regex("\\s+"), " ")
    return OnlineMeasureNormalizer.toRussian(measure)
}

@Composable
private fun localizedOnlineTitle(recipe: OnlineRecipe): String =
    if (isEnglishLocale()) recipe.title else recipe.titleRu ?: recipe.title

@Composable
private fun localizedOnlineMeta(recipe: OnlineRecipe): String = if (isEnglishLocale()) {
    listOfNotNull(
        recipe.minutes?.let { "$it min" },
        recipe.calories?.let { "$it kcal" },
        recipe.cuisine.takeIf(String::isNotBlank),
        recipe.category.takeIf(String::isNotBlank),
    ).joinToString(" • ")
} else {
    listOfNotNull(
        recipe.minutes?.let { "$it мин" },
        recipe.calories?.let { "$it ккал" },
        localizedOnlineTag(recipe.cuisineRu ?: recipe.cuisine).takeIf(String::isNotBlank),
        localizedOnlineTag(recipe.categoryRu ?: recipe.category).takeIf(String::isNotBlank),
    ).joinToString(" • ")
}

@Composable
private fun localizedOnlineIngredientName(ingredient: OnlineIngredient): String =
    if (isEnglishLocale()) ingredient.name else ingredient.nameRu ?: localizedIngredientFallback(ingredient.name)

@Composable
private fun localizedOnlineIngredientMeasure(ingredient: OnlineIngredient): String =
    if (isEnglishLocale()) ingredient.measure else localizedOnlineMeasure(ingredient.measure)

private fun localizedOnlineTag(value: String): String {
    val normalized = value.trim().lowercase()
    return mapOf(
        "poultry" to "птица",
        "chicken" to "курица",
        "beef" to "говядина",
        "pork" to "свинина",
        "seafood" to "морепродукты",
        "vegetarian" to "вегетарианское",
        "vegan" to "веганское",
        "dessert" to "десерт",
        "breakfast" to "завтрак",
        "lunch" to "обед",
        "dinner" to "ужин",
        "snack" to "перекус",
        "quick" to "быстрое",
        "heavy" to "сытное",
        "easy" to "простое",
        "medium" to "средняя сложность",
        "hard" to "сложное",
        "mediterranean" to "средиземноморская",
        "american" to "американская",
        "italian" to "итальянская",
        "french" to "французская",
        "asian" to "азиатская",
        "russian" to "русская",
    )[normalized] ?: value.trim()
}

private fun localizedIngredientFallback(value: String): String {
    val normalized = value.trim().lowercase()
    return mapOf(
        "apples" to "яблоки",
        "apple" to "яблоко",
        "peanuts" to "арахис",
        "peanut" to "арахис",
        "peanut butter" to "арахисовая паста",
        "green olives" to "зелёные оливки",
        "olive oil" to "оливковое масло",
        "basil" to "базилик",
        "bunch" to "пучок",
        "to taste" to "по вкусу",
        "salt to taste" to "соль по вкусу",
        "pepper to taste" to "перец по вкусу",
        "flour" to "мука",
        "sugar" to "сахар",
        "milk" to "молоко",
        "eggs" to "яйца",
        "egg" to "яйцо",
        "butter" to "сливочное масло",
        "cream" to "сливки",
        "garlic" to "чеснок",
        "tomatoes" to "помидоры",
        "tomato" to "помидор",
        "pasta" to "макароны",
    )[normalized] ?: value.trim()
}

private fun OnlineRecipe.searchableOnlineText(): String = buildString {
    append(title).append(' ').append(titleRu).append(' ')
    append(category).append(' ').append(categoryRu).append(' ')
    append(cuisine).append(' ').append(cuisineRu).append(' ')
    ingredients.forEach { append(it.name).append(' ').append(it.nameRu).append(' ') }
}

@Composable
private fun localizedRecipeTitle(recipe: Recipe): String =
    if (isEnglishLocale()) recipe.titleEn else recipe.title

@Composable
private fun isEnglishLocale(): Boolean = LocalConfiguration.current.locales[0].language == "en"

@Composable
private fun mealTypeLabel(type: String): String = stringResource(when (type) {
    "Завтрак" -> R.string.meal_breakfast
    "Обед" -> R.string.meal_lunch
    "Закуска" -> R.string.meal_snack
    "Ужин" -> R.string.meal_dinner
    "Десерт" -> R.string.meal_dessert
    else -> R.string.all
})

@Composable
private fun cuisineLabel(type: String): String = stringResource(when (type) {
    "Русская" -> R.string.cuisine_russian
    "Европейская" -> R.string.cuisine_european
    "Домашняя" -> R.string.cuisine_home
    else -> R.string.all
})

@Composable
private fun difficultyFilterLabel(value: String): String = when (value) {
    "Легко" -> stringResource(R.string.easy)
    "Средне" -> stringResource(R.string.medium)
    else -> stringResource(R.string.difficulty_all)
}

@Composable
private fun difficultyLabel(value: String): String = stringResource(
    if (value == "Средне") R.string.medium else R.string.easy,
)

@Composable
private fun localizedUnitLabel(unit: BaseUnit): String = stringResource(when (unit) {
    BaseUnit.GRAM -> R.string.unit_gram
    BaseUnit.MILLILITER -> R.string.unit_milliliter
    BaseUnit.PIECE -> R.string.unit_piece
})

@Composable
private fun localizedMeasurementUnitLabel(unit: MeasurementUnit): String = stringResource(when (unit) {
    MeasurementUnit.GRAM -> R.string.unit_gram
    MeasurementUnit.KILOGRAM -> R.string.unit_kilogram
    MeasurementUnit.MILLILITER -> R.string.unit_milliliter
    MeasurementUnit.LITER -> R.string.unit_liter
    MeasurementUnit.PIECE -> R.string.unit_piece
    MeasurementUnit.TEASPOON -> R.string.unit_teaspoon
    MeasurementUnit.TABLESPOON -> R.string.unit_tablespoon
    MeasurementUnit.FACETED_GLASS -> R.string.unit_glass
})

private fun categoryEmoji(category: ProductCategory): String = when (category) {
    ProductCategory.DAIRY -> "🥛"
    ProductCategory.EGGS -> "🥚"
    ProductCategory.FRUIT -> "🍎"
    ProductCategory.VEGETABLES -> "🥦"
    ProductCategory.MEAT -> "🍗"
    ProductCategory.GRAINS -> "🌾"
    ProductCategory.BAKING -> "🧁"
    ProductCategory.OTHER -> "📦"
}

private fun daysUntil(date: LocalDate): Long = ChronoUnit.DAYS.between(LocalDate.now(), date)

@Composable
private fun expiryShort(date: LocalDate): String = when (val days = daysUntil(date)) {
    in Long.MIN_VALUE..-1 -> stringResource(R.string.expired)
    0L -> stringResource(R.string.today)
    1L -> stringResource(R.string.tomorrow)
    in 2L..7L -> pluralStringResource(R.plurals.days_short, days.toInt(), days)
    else -> date.format(DateTimeFormatter.ofPattern("dd.MM"))
}

@Composable
private fun expiryText(date: LocalDate): String = when (val days = daysUntil(date)) {
    in Long.MIN_VALUE..-1 -> stringResource(R.string.expired_full)
    0L -> stringResource(R.string.expires_today)
    1L -> stringResource(R.string.expires_tomorrow)
    else -> pluralStringResource(R.plurals.days_left, days.toInt(), days)
}

private fun parseDate(text: String): LocalDate? = try {
    LocalDate.parse(text)
} catch (_: DateTimeParseException) {
    null
}

private fun String.decimalOrNull(): Double? =
    trim().takeIf { it.isNotEmpty() }?.replace(',', '.')?.toDoubleOrNull()

private fun emptyCatalogProduct() = CatalogProduct(
    id = 0L,
    name = "",
    nameEn = "",
    category = ProductCategory.OTHER,
    baseUnit = BaseUnit.GRAM,
)

private fun defaultMeasurementUnit(product: CatalogProduct): MeasurementUnit = when (product.baseUnit) {
    BaseUnit.GRAM -> if (product.gramsPerPiece != null) MeasurementUnit.PIECE else MeasurementUnit.GRAM
    BaseUnit.MILLILITER -> MeasurementUnit.MILLILITER
    BaseUnit.PIECE -> MeasurementUnit.PIECE
}

