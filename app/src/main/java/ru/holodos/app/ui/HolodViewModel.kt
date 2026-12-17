package ru.holodos.app.ui

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import ru.holodos.app.R
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ru.holodos.app.data.HolodRepository
import ru.holodos.app.domain.CatalogProduct
import ru.holodos.app.domain.AccessControl
import ru.holodos.app.domain.ActiveFamilyInvite
import ru.holodos.app.domain.AppRole
import ru.holodos.app.domain.DemoUser
import ru.holodos.app.domain.FamilyMember
import ru.holodos.app.domain.FamilyJoinResult
import ru.holodos.app.domain.FamilyRole
import ru.holodos.app.domain.HistoryEntry
import ru.holodos.app.domain.PantryItem
import ru.holodos.app.domain.OnlineRecipe
import ru.holodos.app.domain.OnlineRecipeMatch
import ru.holodos.app.domain.OnlineRecipeMatcher
import ru.holodos.app.domain.Permission
import ru.holodos.app.domain.RecipeMatch
import ru.holodos.app.domain.RecipePreferencesFilter
import ru.holodos.app.domain.ShoppingItem
import ru.holodos.app.domain.UserPreferences

data class HolodUiState(
    val user: DemoUser? = null,
    val catalog: List<CatalogProduct> = emptyList(),
    val pantry: List<PantryItem> = emptyList(),
    val recipeMatches: List<RecipeMatch> = emptyList(),
    val shopping: List<ShoppingItem> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val favoriteIds: Set<String> = emptySet(),
    val preferences: UserPreferences = UserPreferences(),
    val familyMembers: List<FamilyMember> = emptyList(),
    val activeFamilyInvite: ActiveFamilyInvite? = null,
    val onlineRecipes: List<OnlineRecipe> = emptyList(),
    val onlineRecipeMatches: List<OnlineRecipeMatch> = emptyList(),
    val onlineLoading: Boolean = false,
    val familyJoinLoading: Boolean = false,
    val familyJoinResult: FamilyJoinResult? = null,
    val loading: Boolean = true,
)

private data class OnlineUiData(
    val recipes: List<OnlineRecipe>,
    val loading: Boolean,
)

class HolodViewModel(val repository: HolodRepository) : ViewModel() {
    private val notices = Channel<Int>(Channel.BUFFERED)
    val messages = notices.receiveAsFlow()

    private fun permitted(permission: Permission) = currentUser.value?.takeIf { AccessControl.can(it, permission) }

    private val currentUser = MutableStateFlow<DemoUser?>(null)
    private val favorites = MutableStateFlow<Set<String>>(emptySet())
    private val preferences = MutableStateFlow(UserPreferences())
    private val activeFamilyInvite = MutableStateFlow<ActiveFamilyInvite?>(null)
    private val onlineLoading = MutableStateFlow(false)
    private val familyJoinLoading = MutableStateFlow(false)
    private val familyJoinResult = MutableStateFlow<FamilyJoinResult?>(null)
    private var favoritesJob: Job? = null
    private var preferencesJob: Job? = null
    private var onlineJob: Job? = null

    private val baseState = combine(
        currentUser,
        repository.catalog,
        repository.pantry,
        repository.shopping,
        repository.history,
    ) { user, catalog, pantry, shopping, history ->
        HolodUiState(
            user = user,
            catalog = catalog,
            pantry = pantry,
            recipeMatches = repository.matches(pantry),
            shopping = shopping,
            history = history,
            loading = false,
        )
    }

    private val onlineState = combine(
        repository.onlineRecipes,
        onlineLoading,
    ) { recipes, loading ->
        OnlineUiData(recipes, loading)
    }

    private data class FamilyUiData(
        val members: List<FamilyMember>,
        val online: OnlineUiData,
        val joinLoading: Boolean,
        val joinResult: FamilyJoinResult?,
    )

    private val familyAndOnline = combine(
        repository.familyMembers,
        onlineState,
        familyJoinLoading,
        familyJoinResult,
    ) { members, online, joinLoading, joinResult ->
        FamilyUiData(members, online, joinLoading, joinResult)
    }

    val state: StateFlow<HolodUiState> = combine(
        baseState,
        favorites,
        preferences,
        activeFamilyInvite,
        familyAndOnline,
    ) { base, favoriteIds, userPreferences, invite, family ->
        base.copy(
            favoriteIds = favoriteIds,
            preferences = userPreferences,
            recipeMatches = RecipePreferencesFilter.filter(base.recipeMatches, userPreferences, base.catalog),
            familyMembers = family.members,
            activeFamilyInvite = invite,
            onlineRecipes = family.online.recipes,
            onlineRecipeMatches = RecipePreferencesFilter.filterOnline(
                OnlineRecipeMatcher.match(base.pantry, base.catalog, family.online.recipes),
                userPreferences,
            ),
            onlineLoading = family.online.loading,
            familyJoinLoading = family.joinLoading,
            familyJoinResult = family.joinResult,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HolodUiState())

    init {
        viewModelScope.launch { repository.seedIfNeeded() }
    }

    fun login(profile: DemoUser) {
        val membership = state.value.familyMembers.firstOrNull { it.userId == profile.id }
        val user = if (membership != null) profile.copy(familyRole = membership.familyRole) else profile
        currentUser.value = user
        familyJoinLoading.value = false
        familyJoinResult.value = null
        favoritesJob?.cancel()
        preferencesJob?.cancel()
        favoritesJob = viewModelScope.launch {
            repository.observeFavorites(user.id).collect { favorites.value = it }
        }
        preferencesJob = viewModelScope.launch {
            repository.observePreferences(user.id).collect { preferences.value = it }
        }
        resetOnlineSearch()
    }

    private fun resetOnlineSearch() {
        onlineJob?.cancel()
        onlineLoading.value = false
    }

    fun logout() {
        favoritesJob?.cancel()
        preferencesJob?.cancel()
        resetOnlineSearch()
        currentUser.value = null
        favorites.value = emptySet()
        preferences.value = UserPreferences()
        activeFamilyInvite.value = null
        familyJoinLoading.value = false
        familyJoinResult.value = null
    }

    fun joinFamily(token: String) {
        val user = currentUser.value ?: return
        if (user.role != AppRole.USER || user.familyRole != null || token.isBlank()) return
        viewModelScope.launch {
            familyJoinLoading.value = true
            familyJoinResult.value = null
            val result = repository.joinFamily(token, user.id, user.name, user.emoji)
            familyJoinLoading.value = false
            familyJoinResult.value = result
            if (currentUser.value?.id != user.id) return@launch
            if (result == FamilyJoinResult.SUCCESS) login(user.copy(familyRole = FamilyRole.ADULT))
        }
    }

    fun refreshOnlineRecipes(query: String) = loadMore { repository.refreshOnlineRecipes(query) }

    fun refreshOnlineRecommendations() = loadMore { repository.refreshOnlineRecommendations() }

    private fun loadMore(fetch: suspend () -> Int) {
        if (onlineJob?.isActive == true) return
        onlineJob = viewModelScope.launch {
            onlineLoading.value = true
            try {
                notices.send(if (fetch() == 0) R.string.no_more_recipes else R.string.recipes_downloaded)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                notices.send(R.string.online_offline_title)
            } finally {
                onlineLoading.value = false
            }
        }
    }

    fun resetDemoStock() {
        val user = currentUser.value?.takeIf(repository::canResetDemo) ?: return
        viewModelScope.launch {
            try {
                repository.resetDemoStock(user)
                notices.send(R.string.demo_reset_done)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                notices.send(R.string.demo_reset_failed)
            }
        }
    }

    fun addProduct(productId: Long, quantity: Double, expiresOn: LocalDate) {
        val actor = permitted(Permission.EDIT_PANTRY)?.name ?: return
        viewModelScope.launch { repository.addProduct(productId, quantity, expiresOn, actor) }
    }

    fun deleteBatch(batchId: String) {
        val actor = permitted(Permission.EDIT_PANTRY)?.name ?: return
        viewModelScope.launch { repository.deleteBatch(batchId, actor) }
    }

    fun updateBatch(batchId: String, quantity: Double, expiresOn: LocalDate) {
        val actor = permitted(Permission.EDIT_PANTRY)?.name ?: return
        viewModelScope.launch { repository.updateBatch(batchId, quantity, expiresOn, actor) }
    }

    fun mergeMatchingBatches(productId: Long) {
        val actor = permitted(Permission.EDIT_PANTRY)?.name ?: return
        viewModelScope.launch { repository.mergeMatchingBatches(productId, actor) }
    }

    fun addMissing(match: RecipeMatch) {
        val actor = permitted(Permission.EDIT_SHOPPING)?.name ?: return
        viewModelScope.launch { repository.addMissingToShopping(match, actor); notices.send(R.string.shopping_added) }
    }

    fun addOnlineMissing(match: OnlineRecipeMatch) {
        val actor = permitted(Permission.EDIT_SHOPPING)?.name ?: return
        viewModelScope.launch { repository.addOnlineMissingToShopping(match, actor); notices.send(R.string.shopping_added) }
    }

    fun toggleShopping(productId: Long, checked: Boolean) {
        if (permitted(Permission.EDIT_SHOPPING) == null) return
        viewModelScope.launch { repository.toggleShopping(productId, checked) }
    }

    fun removeShopping(productId: Long) {
        if (permitted(Permission.EDIT_SHOPPING) == null) return
        viewModelScope.launch { repository.removeShopping(productId) }
    }

    fun purchaseShopping(productId: Long, expiresOn: LocalDate) {
        val actor = permitted(Permission.EDIT_SHOPPING)?.name ?: return
        viewModelScope.launch { repository.purchaseShopping(productId, expiresOn, actor) }
    }

    fun consume(match: RecipeMatch, servings: Int, amounts: Map<Long, Double>) {
        val actor = permitted(Permission.COOK_RECIPE)?.name ?: return
        viewModelScope.launch { if (!repository.consumeRecipe(match, servings, amounts, actor)) notices.send(R.string.stock_changed) }
    }

    fun consumeOnline(match: OnlineRecipeMatch, servings: Int, amounts: Map<Long, Double>) {
        val actor = permitted(Permission.COOK_RECIPE)?.name ?: return
        viewModelScope.launch { if (!repository.consumeOnlineRecipe(match, servings, amounts, actor)) notices.send(R.string.stock_changed) }
    }

    fun toggleFavorite(recipeId: String) {
        val user = currentUser.value ?: return
        val isFavorite = recipeId in favorites.value
        viewModelScope.launch { repository.toggleFavorite(user.id, recipeId, !isFavorite) }
    }

    fun saveCatalogProduct(product: CatalogProduct) {
        if (currentUser.value?.role != AppRole.ADMIN) return
        viewModelScope.launch { if (!repository.upsertCatalogProduct(product)) notices.send(R.string.protected_catalog) }
    }

    fun deleteCatalogProduct(product: CatalogProduct) {
        if (currentUser.value?.role != AppRole.ADMIN) return
        viewModelScope.launch { if (!repository.deleteCatalogProduct(product)) notices.send(R.string.protected_catalog) }
    }

    fun savePreferences(value: UserPreferences) {
        val user = currentUser.value ?: return
        if (user.role == AppRole.GUEST) return
        preferences.value = value
        viewModelScope.launch { repository.savePreferences(user.id, value) }
    }

    private fun serverAction(block: suspend (ru.holodos.app.data.cloud.FamilySync) -> Unit): Boolean {
        val sync = repository.sync ?: return false
        viewModelScope.launch {
            try { block(sync) } catch (_: Exception) { notices.send(R.string.sync_error) }
        }
        return true
    }

    fun generateFamilyInvite() {
        val user = currentUser.value ?: return
        if (!AccessControl.can(user, Permission.MANAGE_FAMILY)) return
        if (serverAction { sync ->
            val code = sync.api.call("invite").getString("code")
            activeFamilyInvite.value = ActiveFamilyInvite(code,System.currentTimeMillis()+86400000L)
        }) return
        viewModelScope.launch { val code = repository.generateFamilyInvite(user.name)
            if (currentUser.value == user) activeFamilyInvite.value = code }
    }

    fun revokeFamilyInvite() {
        val user = currentUser.value ?: return
        if (!AccessControl.can(user, Permission.MANAGE_FAMILY)) return
        if (serverAction { it.api.call("revoke"); activeFamilyInvite.value=null }) return
        viewModelScope.launch {
            repository.revokeFamilyInvite(user.name)
            activeFamilyInvite.value = null
        }
    }

    fun changeFamilyRole(member: FamilyMember, role: FamilyRole) {
        val user = currentUser.value ?: return
        if (!AccessControl.can(user, Permission.MANAGE_FAMILY)) return
        if (serverAction {
            it.api.call("role", org.json.JSONObject().put("id",member.userId).put("role",role.name))
            it.sync()
        }) return
        viewModelScope.launch { repository.changeFamilyRole(member, role, user.name) }
    }
}

class HolodViewModelFactory(private val repository: HolodRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = HolodViewModel(repository) as T
}

