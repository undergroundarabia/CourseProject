package ru.holodos.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Image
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

private enum class MainTab(val emoji: String) {
    FRIDGE("❄️"),
    RECIPES("🍳"),
    ADD("＋"),
    DISCOVER("🛒"),
    SHOPPING("📝"),
}

@Composable
fun HolodOSApp(viewModel: HolodViewModel, onTestNotification: () -> Unit = {}) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val user = state.user
    when {
        state.loading -> LoadingScreen()
        user == null -> LoginScreen(viewModel::login)
        user.role == AppRole.GUEST -> GuestFeed(
            recipes = state.onlineRecipes,
            loading = state.onlineLoading,
            error = state.onlineError,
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
        else -> MainShell(state, viewModel, onTestNotification)
    }
}

@Composable
private fun LoadingScreen() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.loading), color = LeafDark, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LoginScreen(onLogin: (DemoUser) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("❄️", fontSize = 64.sp)
            Text(stringResource(R.string.app_name), fontSize = 38.sp, fontWeight = FontWeight.Black, color = LeafDark)
            Text(
                stringResource(R.string.tagline),
                color = MutedInk,
                fontSize = 18.sp,
            )
            Spacer(Modifier.height(18.dp))
            Text(stringResource(R.string.demo_login), fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
        }
        items(DemoAccounts.all) { user ->
            OutlinedCard(
                modifier = Modifier.fillMaxWidth().clickable { onLogin(user) },
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.outlinedCardColors(containerColor = Color.White),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(user.emoji, fontSize = 34.sp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(localizedUserName(user), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                        Text(roleLabel(user), color = MutedInk)
                    }
                    Text("→", color = LeafGreen, fontSize = 28.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        item {
            Text(
                stringResource(R.string.demo_accounts_hint),
                color = MutedInk,
                fontSize = 13.sp,
            )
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
            Text("${user.emoji}🏠", fontSize = 58.sp)
            Text(stringResource(R.string.join_family_title), fontSize = 32.sp, fontWeight = FontWeight.Black, color = LeafDark)
            Text(stringResource(R.string.join_family_body), color = MutedInk, fontSize = 17.sp)
        }
        item {
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.trim() },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.family_code_hint)) },
                leadingIcon = { Text("🔐") },
                singleLine = true,
                isError = result == FamilyJoinResult.INVALID_CODE || result == FamilyJoinResult.EXPIRED,
                supportingText = {
                    when (result) {
                        FamilyJoinResult.INVALID_CODE -> Text(stringResource(R.string.family_code_invalid))
                        FamilyJoinResult.EXPIRED -> Text(stringResource(R.string.family_code_expired))
                        else -> Text(stringResource(R.string.family_code_security_hint))
                    }
                },
                shape = RoundedCornerShape(18.dp),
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
            MessageCard(
                emoji = "🧊",
                title = stringResource(R.string.join_family_demo_title),
                body = stringResource(R.string.join_family_demo_body),
                color = SkyBlue,
            )
        }
        item {
            OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.switch_account))
            }
        }
    }
}

@Composable
private fun GuestFeed(
    recipes: List<OnlineRecipe>,
    loading: Boolean,
    error: Boolean,
    onSearch: (String) -> Unit,
    onLogout: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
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
                MessageCard("👀", stringResource(R.string.guest_title), stringResource(R.string.guest_body), SkyBlue)
            }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.online_search_hint)) },
                    leadingIcon = { Text("🌐") },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                )
                Button(
                    onClick = { onSearch(query) },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) { Text(stringResource(if (loading) R.string.online_loading else R.string.search_online)) }
            }
            if (error) {
                item { MessageCard("📴", stringResource(R.string.online_offline_title), stringResource(R.string.online_offline_body), WarningOrange) }
            }
            if (!loading && filtered.isEmpty()) {
                item { EmptyState("🌍", stringResource(R.string.online_empty_title), stringResource(R.string.online_empty_body)) }
            }
            items(filtered.take(30), key = { it.id }) { recipe ->
                OnlineRecipeCard(recipe)
            }
            item {
                OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.switch_account)) }
            }
        }
    }
}

@Composable
private fun MainShell(state: HolodUiState, viewModel: HolodViewModel, onTestNotification: () -> Unit) {
    var tab by remember { mutableStateOf(MainTab.FRIDGE) }
    var showAdd by remember { mutableStateOf(false) }
    var showProfile by remember { mutableStateOf(false) }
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
                subtitle = stringResource(R.string.family_name),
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
                MainTab.FRIDGE -> FridgeScreen(
                    pantry = state.pantry,
                    allowEditing = AccessControl.can(state.user!!, Permission.EDIT_PANTRY),
                    onDeleteBatch = viewModel::deleteBatch,
                    onUpdateBatch = viewModel::updateBatch,
                    onMergeBatches = viewModel::mergeMatchingBatches,
                )
                MainTab.RECIPES -> RecipesScreen(
                    matches = state.recipeMatches.filter { it.canCook },
                    catalog = state.catalog,
                    favoriteIds = state.favoriteIds,
                    canCookTab = true,
                    onlineMatches = state.onlineRecipeMatches.filter { it.canCook },
                    onlineLoading = state.onlineLoading,
                    onlineError = state.onlineError,
                    onlineBasis = state.onlineBasis,
                    onOnlineSearch = viewModel::refreshOnlineRecipes,
                    onOnlineAddMissing = viewModel::addOnlineMissing,
                    onOnlineCook = { onlineRecipeDialog = it },
                    onFavorite = viewModel::toggleFavorite,
                    onAction = { recipeDialog = it },
                )
                MainTab.DISCOVER -> RecipesScreen(
                    matches = state.recipeMatches.filterNot { it.canCook },
                    catalog = state.catalog,
                    favoriteIds = state.favoriteIds,
                    canCookTab = false,
                    onlineMatches = state.onlineRecipeMatches.filterNot { it.canCook },
                    onlineLoading = state.onlineLoading,
                    onlineError = state.onlineError,
                    onlineBasis = state.onlineBasis,
                    onOnlineSearch = viewModel::refreshOnlineRecipes,
                    onOnlineAddMissing = viewModel::addOnlineMissing,
                    onOnlineCook = { onlineRecipeDialog = it },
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
            user = state.user!!,
            history = state.history,
            catalog = state.catalog,
            preferences = state.preferences,
            onDismiss = { showProfile = false },
            onLogout = {
                showProfile = false
                viewModel.logout()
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
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Black, fontSize = 23.sp)
                Text(subtitle, color = MutedInk, fontSize = 13.sp)
            }
            Surface(
                modifier = Modifier.size(46.dp).clip(CircleShape).clickable(onClick = onProfile),
                color = SoftGreen,
                shape = CircleShape,
            ) {
                Box(contentAlignment = Alignment.Center) { Text(user.emoji, fontSize = 25.sp) }
            }
        }
    }
}

@Composable
private fun BottomNavigation(selected: MainTab, onSelect: (MainTab) -> Unit) {
    Surface(shadowElevation = 10.dp, color = Color.White) {
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 4.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MainTab.entries.forEach { tab ->
                if (tab == MainTab.ADD) {
                    Button(
                        onClick = { onSelect(tab) },
                        modifier = Modifier.size(58.dp),
                        shape = CircleShape,
                        contentPadding = PaddingValues(0.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = LeafGreen),
                    ) { Text("+", fontSize = 34.sp, fontWeight = FontWeight.Light) }
                } else {
                    Column(
                        modifier = Modifier.width(66.dp).clip(RoundedCornerShape(14.dp)).clickable { onSelect(tab) }.padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(tab.emoji, fontSize = 22.sp)
                        Text(
                            tabLabel(tab),
                            fontSize = 10.sp,
                            fontWeight = if (selected == tab) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (selected == tab) LeafDark else MutedInk,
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
    val filtered = pantry.filter { item ->
        (item.product.name.contains(query, ignoreCase = true) || item.product.nameEn.contains(query, ignoreCase = true)) &&
            (category == null || item.product.category == category)
    }
    val urgent = pantry.firstOrNull { daysUntil(it.nearestExpiry) <= 1 }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        urgent?.let { item ->
            item {
                MessageCard(
                    emoji = "🚨",
                    title = stringResource(R.string.urgent_title, localizedProductName(item.product).uppercase()),
                    body = expiryText(item.nearestExpiry) + stringResource(R.string.urgent_body_suffix),
                    color = DangerRed,
                )
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.find_product)) },
                leadingIcon = { Text("🔎") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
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
        if (filtered.isEmpty()) {
            item { EmptyState("🧊", stringResource(R.string.empty_fridge_title), stringResource(R.string.empty_fridge_body)) }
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
            title = { Text(stringResource(R.string.delete_batch_title, localizedProductName(product)), fontWeight = FontWeight.Black) },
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
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryBadge(item.product.category)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(localizedProductName(item.product), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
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
                                Text("${formatAmount(batch.quantity)} ${localizedUnitLabel(item.product.baseUnit)}", fontWeight = FontWeight.ExtraBold)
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
        title = { Text(stringResource(R.string.edit_batch_title, localizedProductName(product)), fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MessageCard(
                    emoji = "📦",
                    title = stringResource(R.string.batch_added_by, batch.addedBy),
                    body = stringResource(R.string.batch_editor_hint),
                    color = SkyBlue,
                )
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
                if (quantity == null || quantity <= 0.0 || date == null) {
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
    matches: List<RecipeMatch>,
    catalog: List<CatalogProduct>,
    favoriteIds: Set<String>,
    canCookTab: Boolean,
    onlineMatches: List<OnlineRecipeMatch>,
    onlineLoading: Boolean,
    onlineError: Boolean,
    onlineBasis: List<String>,
    onOnlineSearch: (String) -> Unit,
    onOnlineAddMissing: (OnlineRecipeMatch) -> Unit,
    onOnlineCook: (OnlineRecipeMatch) -> Unit,
    onFavorite: (String) -> Unit,
    onAction: (RecipeMatch) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var quickOnly by remember { mutableStateOf(false) }
    var mealType by remember { mutableStateOf("Все") }
    var cuisine by remember { mutableStateOf("Все") }
    var difficulty by remember { mutableStateOf("Все") }
    var lightOnly by remember { mutableStateOf(false) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var urgentOnly by remember { mutableStateOf(false) }
    val filtered = matches.filter {
        (it.recipe.title.contains(query, true) || it.recipe.titleEn.contains(query, true)) &&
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
            MessageCard(
                emoji = if (canCookTab) "🔥" else "🛍️",
                title = stringResource(if (canCookTab) R.string.recipes_ready_title else R.string.recipes_missing_title),
                body = stringResource(if (canCookTab) R.string.recipes_ready_body else R.string.recipes_missing_body),
                color = if (canCookTab) LeafGreen else SkyBlue,
            )
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.search_recipes)) },
                leadingIcon = { Text("🔎") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = quickOnly, onClick = { quickOnly = !quickOnly }, label = { Text(stringResource(R.string.quick_filter)) }) }
                item { FilterChip(selected = lightOnly, onClick = { lightOnly = !lightOnly }, label = { Text(stringResource(R.string.light_only)) }) }
                item { FilterChip(selected = favoritesOnly, onClick = { favoritesOnly = !favoritesOnly }, label = { Text(stringResource(R.string.favorites_only)) }) }
                item { FilterChip(selected = urgentOnly, onClick = { urgentOnly = !urgentOnly }, label = { Text(stringResource(R.string.urgent_only)) }) }
                items(listOf("Все", "Завтрак", "Ужин", "Десерт")) { type ->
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
        if (filtered.isEmpty()) item { EmptyState("🥄", stringResource(R.string.nothing_found_title), stringResource(R.string.nothing_found_body)) }
        items(filtered, key = { it.recipe.id }) { match ->
            RecipeCard(
                match = match,
                catalog = catalog,
                favorite = match.recipe.id in favoriteIds,
                onFavorite = { onFavorite(match.recipe.id) },
                onAction = { onAction(match) },
            )
        }
        if (onlineMatches.isNotEmpty() || !canCookTab) {
            item {
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                Text(stringResource(R.string.online_ideas_title), fontWeight = FontWeight.Black, fontSize = 21.sp)
                Text(stringResource(R.string.online_ideas_body), color = MutedInk, fontSize = 13.sp)
                if (onlineBasis.isNotEmpty()) {
                    Text(
                        stringResource(R.string.online_auto_basis, onlineBasis.joinToString(", ")),
                        color = LeafDark,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                OutlinedButton(
                    onClick = { onOnlineSearch(query) },
                    enabled = !onlineLoading,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) { Text(stringResource(if (onlineLoading) R.string.online_loading else R.string.search_online)) }
            }
            if (onlineError) {
                item { MessageCard("📴", stringResource(R.string.online_offline_title), stringResource(R.string.online_offline_body), WarningOrange) }
            }
            items(
                filteredOnline.take(8),
                key = { "online-${it.recipe.id}" },
            ) { match ->
                OnlineRecipeMatchCard(match, canCookTab, onOnlineAddMissing, onOnlineCook)
            }
        }
    }
}

@Composable
private fun OnlineRecipeMatchCard(
    match: OnlineRecipeMatch,
    canCookTab: Boolean,
    onAddMissing: (OnlineRecipeMatch) -> Unit,
    onCook: (OnlineRecipeMatch) -> Unit,
) {
    val recipe = match.recipe
    val uriHandler = LocalUriHandler.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column {
            RemoteRecipeImage(recipe.imageUrl)
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(localizedOnlineTitle(recipe), fontWeight = FontWeight.Black, fontSize = 19.sp)
                Text(
                    localizedOnlineMeta(recipe),
                    color = MutedInk,
                    fontSize = 13.sp,
                )
                if (recipe.id.startsWith("archive-")) {
                    Text(stringResource(R.string.online_backup_badge), color = SkyBlue, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                when {
                    match.canCook -> Text(stringResource(R.string.online_all_home), color = LeafDark, fontWeight = FontWeight.Bold)
                    match.urgencyScore > 0 -> Text(stringResource(R.string.online_saves_expiring), color = DangerRed, fontWeight = FontWeight.Bold)
                    else -> Text(stringResource(R.string.online_calculated), color = LeafDark, fontWeight = FontWeight.Bold)
                }
                match.ingredients.take(10).forEach { ingredient ->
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
                if (match.ingredients.size > 10) {
                    Text(stringResource(R.string.more_ingredients, match.ingredients.size - 10), color = MutedInk, fontSize = 12.sp)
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
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column {
            RemoteRecipeImage(recipe.imageUrl)
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(localizedOnlineTitle(recipe), fontWeight = FontWeight.Black, fontSize = 19.sp)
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
                Text(
                    stringResource(
                        if (recipe.id.startsWith("archive-")) R.string.online_backup_cached_hint
                        else R.string.online_cached_hint,
                    ),
                    color = MutedInk,
                    fontSize = 11.sp,
                )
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
                    URL(url).openStream().use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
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
    } else {
        Box(
            modifier = Modifier.fillMaxWidth().height(130.dp).background(SoftGreen),
            contentAlignment = Alignment.Center,
        ) { Text("🍽️", fontSize = 42.sp) }
    }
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
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Surface(color = SoftGreen, shape = RoundedCornerShape(18.dp), modifier = Modifier.size(64.dp)) {
                    Box(contentAlignment = Alignment.Center) { Text(match.recipe.emoji, fontSize = 34.sp) }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(localizedRecipeTitle(match.recipe), fontWeight = FontWeight.Black, fontSize = 19.sp)
                    Text(stringResource(R.string.recipe_meta_full, match.recipe.minutes, match.recipe.servings, difficultyLabel(match.recipe.difficulty), match.recipe.calories), color = MutedInk, fontSize = 13.sp)
                    if (match.urgencyScore > 0) Text(stringResource(R.string.saves_products), color = DangerRed, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                if (!guest) Text(
                    if (favorite) "♥" else "♡",
                    modifier = Modifier.clickable(onClick = onFavorite).padding(4.dp),
                    color = if (favorite) DangerRed else MutedInk,
                    fontSize = 28.sp,
                )
            }
            if (!guest) {
                Spacer(Modifier.height(12.dp))
                if (match.canCook) {
                    Text(stringResource(R.string.all_ingredients_home), color = LeafDark, fontWeight = FontWeight.Bold)
                    Button(onClick = onAction, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                        Text(stringResource(R.string.cook_this))
                    }
                } else {
                    Text(stringResource(R.string.missing), fontWeight = FontWeight.Bold)
                    match.missing.take(3).forEach { missing ->
                        val product = catalog.firstOrNull { it.id == missing.ingredient.productId }
                        val name = product?.let { localizedProductName(it) } ?: stringResource(R.string.product_fallback)
                        Text(stringResource(R.string.missing_line, name, formatAmount(missing.missing), localizedUnitLabel(missing.ingredient.unit)), color = MutedInk)
                    }
                    Button(onClick = onAction, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                        Text(stringResource(R.string.add_missing))
                    }
                }
            }
            sourceUrl?.let { url ->
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = .45f))
                Text(
                    stringResource(R.string.recipe_source, match.recipe.sourceName ?: url),
                    color = MutedInk,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Text(stringResource(R.string.external_recipe_hint), color = MutedInk, fontSize = 11.sp)
                OutlinedButton(
                    onClick = { uriHandler.openUri(url) },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) { Text(stringResource(R.string.open_full_recipe)) }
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
        item {
            MessageCard("📝", stringResource(R.string.shopping_shared_title), stringResource(R.string.shopping_shared_body), SkyBlue)
        }
        if (items.isEmpty()) item { EmptyState("🛒", stringResource(R.string.shopping_empty_title), stringResource(R.string.shopping_empty_body)) }
        items(items, key = { it.product.id }) { item ->
            OutlinedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = item.checked, onCheckedChange = { onToggle(item.product.id, it) })
                    Column(Modifier.weight(1f)) {
                        Text(localizedProductName(item.product), fontWeight = FontWeight.ExtraBold)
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
    val valid = basePerPack != null && basePerPack > 0 && packs != null && packs > 0 && date != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.what_bought), fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cook_confirm, localizedRecipeTitle(match.recipe)), fontWeight = FontWeight.Black) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.servings), Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        TextButton(onClick = { if (servings > 1) servings-- }) { Text("−") }
                        Text(servings.toString(), fontWeight = FontWeight.Black, fontSize = 18.sp)
                        TextButton(onClick = { servings++ }) { Text("+") }
                    }
                    Text(stringResource(R.string.actual_amount_hint), color = MutedInk, fontSize = 13.sp)
                }
                items(match.recipe.ingredients) { ingredient ->
                    val product = catalog.firstOrNull { it.id == ingredient.productId }
                    OutlinedTextField(
                        value = texts[ingredient.productId].orEmpty(),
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
            Button(onClick = {
                val parsed = texts.mapValues { it.value.replace(',', '.').toDoubleOrNull() ?: 0.0 }
                onCook(servings, parsed)
            }) { Text(stringResource(R.string.cooked)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.not_yet)) } },
    )
}

@Composable
private fun OnlineCookDialog(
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
    var servings by remember { mutableIntStateOf(1) }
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
        amount != null && amount >= 0.0 && amount <= available + 0.001
    } && parsed.values.any { (it ?: 0.0) > 0.001 }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.online_cook_confirm, localizedOnlineTitle(match.recipe)),
                fontWeight = FontWeight.Black,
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
                        Text(servings.toString(), fontWeight = FontWeight.Black, fontSize = 18.sp)
                        TextButton(onClick = { if (servings < 20) servings++ }) { Text("+") }
                    }
                    Text(stringResource(R.string.actual_amount_hint), color = MutedInk, fontSize = 13.sp)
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
                Text(stringResource(R.string.purchase_body))
                OutlinedTextField(dateText, { dateText = it }, label = { Text(stringResource(R.string.best_before_hint)) }, isError = date == null)
            }
        },
        confirmButton = { Button(enabled = date != null, onClick = { onConfirm(date!!) }) { Text(stringResource(R.string.to_fridge)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ProfileDialog(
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
    val canManageFamily = AccessControl.can(user, Permission.MANAGE_FAMILY)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when (page) {
                    "history" -> stringResource(R.string.family_history)
                    "family" -> stringResource(R.string.family_screen_title)
                    "admin" -> stringResource(R.string.admin_panel)
                    else -> "${user.emoji} ${localizedUserName(user)}"
                },
                fontWeight = FontWeight.Black,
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
                    item { MessageCard("🛠️", stringResource(R.string.admin_full_access), stringResource(R.string.admin_body), WarningOrange) }
                    item { AdminStat(stringResource(R.string.users), stringResource(R.string.demo_accounts_count)) }
                    item { AdminStat(stringResource(R.string.product_catalog), stringResource(R.string.positions_count, catalog.size)) }
                    item { AdminStat(stringResource(R.string.families), stringResource(R.string.active_families_count)) }
                    item { AdminStat(stringResource(R.string.recipes), stringResource(R.string.recipes_count)) }
                    item {
                        Button(
                            onClick = { editingProduct = emptyCatalogProduct() },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.catalog_add_product)) }
                    }
                    items(catalog, key = { it.id }) { product ->
                        OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                            Column(Modifier.padding(12.dp)) {
                                Text(localizedProductName(product), fontWeight = FontWeight.ExtraBold)
                                Text(categoryLabel(product.category), color = MutedInk, fontSize = 13.sp)
                                Row {
                                    TextButton(onClick = { editingProduct = product }) { Text(stringResource(R.string.catalog_edit)) }
                                    TextButton(onClick = { deletingProduct = product }) { Text(stringResource(R.string.catalog_delete), color = DangerRed) }
                                }
                            }
                        }
                    }
                    item { Text(stringResource(R.string.admin_server_note), color = MutedInk) }
                }
                else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(roleLabel(user), color = LeafDark, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.family_secure_code), color = MutedInk)
                    Text(stringResource(R.string.food_preferences), fontWeight = FontWeight.ExtraBold)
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
                    Text(stringResource(R.string.preferences_hint), color = MutedInk, fontSize = 12.sp)
                    OutlinedButton(onClick = { page = "family" }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.open_family))
                    }
                    OutlinedButton(onClick = onTestNotification, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.test_notification))
                    }
                    Text(stringResource(R.string.notification_settings_hint), color = MutedInk, fontSize = 12.sp)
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
            MessageCard(
                emoji = "🏠",
                title = stringResource(R.string.family_name),
                body = stringResource(R.string.family_shared_body, members.size),
                color = LeafGreen,
            )
        }
        items(members, key = { it.userId }) { member ->
            OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(member.emoji, fontSize = 28.sp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(member.name, fontWeight = FontWeight.ExtraBold)
                            Text(familyMemberRoleLabel(member.familyRole), color = MutedInk, fontSize = 13.sp)
                        }
                        if (member.familyRole == FamilyRole.OWNER) Text("👑", fontSize = 22.sp)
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
            Text(stringResource(R.string.family_invite_title), fontWeight = FontWeight.Black, fontSize = 18.sp, modifier = Modifier.padding(top = 8.dp))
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
                        Text(stringResource(R.string.one_time_invite), color = LeafDark, fontWeight = FontWeight.ExtraBold)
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
    val valid = nameRu.isNotBlank() && nameEn.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.catalog_editor_title), fontWeight = FontWeight.Black) },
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
            Text(value, fontWeight = FontWeight.Black, fontSize = 18.sp)
        }
    }
}

@Composable
private fun MessageCard(emoji: String, title: String, body: String, color: Color) {
    Card(
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = .11f)),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 34.sp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, color = color, fontWeight = FontWeight.Black, fontSize = 17.sp)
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
        Text(title, fontWeight = FontWeight.Black, fontSize = 21.sp, textAlign = TextAlign.Center)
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
private fun localizedUserName(user: DemoUser): String = stringResource(when (user.id) {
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
        recipe.minutes?.let { "⏱ $it min" },
        recipe.calories?.let { "$it kcal" },
        recipe.cuisine.takeIf(String::isNotBlank),
        recipe.category.takeIf(String::isNotBlank),
    ).joinToString(" • ")
} else {
    listOfNotNull(
        recipe.minutes?.let { "⏱ $it мин" },
        recipe.calories?.let { "$it ккал" },
        (recipe.cuisineRu ?: recipe.cuisine).takeIf(String::isNotBlank),
        (recipe.categoryRu ?: recipe.category).takeIf(String::isNotBlank),
    ).joinToString(" • ")
}

@Composable
private fun localizedOnlineIngredientName(ingredient: OnlineIngredient): String =
    if (isEnglishLocale()) ingredient.name else ingredient.nameRu ?: ingredient.name

@Composable
private fun localizedOnlineIngredientMeasure(ingredient: OnlineIngredient): String =
    if (isEnglishLocale()) ingredient.measure else localizedOnlineMeasure(ingredient.measure)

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

