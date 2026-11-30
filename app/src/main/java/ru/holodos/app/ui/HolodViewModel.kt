package ru.holodos.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    val onlineError: Boolean = false,
    val onlineBasis: List<String> = emptyList(),
    val familyJoinLoading: Boolean = false,
    val familyJoinResult: FamilyJoinResult? = null,
    val loading: Boolean = true,
)

private data class OnlineUiData(
    val recipes: List<OnlineRecipe>,
    val loading: Boolean,
    val error: Boolean,
    val basis: List<String> = emptyList(),
)

class HolodViewModel(private val repository: HolodRepository) : ViewModel() {
    private val currentUser = MutableStateFlow<DemoUser?>(null)
    private val favorites = MutableStateFlow<Set<String>>(emptySet())
    private val preferences = MutableStateFlow(UserPreferences())
    private val activeFamilyInvite = MutableStateFlow<ActiveFamilyInvite?>(null)
    private val onlineLoading = MutableStateFlow(false)
    private val onlineError = MutableStateFlow(false)
    private val onlineBasis = MutableStateFlow<List<String>>(emptyList())
    private val familyJoinLoading = MutableStateFlow(false)
    private val familyJoinResult = MutableStateFlow<FamilyJoinResult?>(null)
    private var favoritesJob: Job? = null
    private var preferencesJob: Job? = null
    private var onlineJob: Job? = null
    private var autoRecommendationJob: Job? = null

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

    private val baseOnlineState = combine(
        repository.onlineRecipes,
        onlineLoading,
        onlineError,
    ) { recipes, loading, error ->
        OnlineUiData(recipes, loading, error)
    }
    private val onlineState = combine(baseOnlineState, onlineBasis) { online, basis -> online.copy(basis = basis) }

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
            onlineError = family.online.error,
            onlineBasis = family.online.basis,
            familyJoinLoading = family.joinLoading,
            familyJoinResult = family.joinResult,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HolodUiState())

    init {
        viewModelScope.launch { repository.seedIfNeeded() }
        refreshOnlineRecipes("паста")
    }

    fun login(user: DemoUser) {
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
        autoRecommendationJob?.cancel()
        if (user.role == AppRole.GUEST) {
            onlineBasis.value = emptyList()
            refreshOnlineRecipes("паста")
        } else if (user.familyRole != null) {
            autoRecommendationJob = viewModelScope.launch {
                repository.pantry
                    .map { pantry -> pantry.joinToString("|") { "${it.product.id}:${it.totalQuantity}:${it.nearestExpiry}" } }
                    .distinctUntilChanged()
                    .collectLatest {
                        delay(700)
                        refreshOnlineRecommendations()
                    }
            }
        }
    }

    fun logout() {
        favoritesJob?.cancel()
        preferencesJob?.cancel()
        autoRecommendationJob?.cancel()
        currentUser.value = null
        favorites.value = emptySet()
        preferences.value = UserPreferences()
        activeFamilyInvite.value = null
        onlineBasis.value = emptyList()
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
            if (result == FamilyJoinResult.SUCCESS) login(user.copy(familyRole = FamilyRole.ADULT))
        }
    }

    fun refreshOnlineRecipes(query: String) {
        onlineJob?.cancel()
        onlineJob = viewModelScope.launch {
            onlineLoading.value = true
            onlineError.value = false
            runCatching { repository.refreshOnlineRecipes(query) }
                .onFailure { onlineError.value = true }
            onlineLoading.value = false
        }
    }

    private fun refreshOnlineRecommendations() {
        onlineJob?.cancel()
        onlineJob = viewModelScope.launch {
            onlineLoading.value = true
            onlineError.value = false
            runCatching { repository.refreshOnlineRecommendations() }
                .onSuccess { onlineBasis.value = it }
                .onFailure { onlineError.value = true }
            onlineLoading.value = false
        }
    }

    fun addProduct(productId: Long, quantity: Double, expiresOn: LocalDate) {
        val actor = currentUser.value?.name ?: return
        viewModelScope.launch { repository.addProduct(productId, quantity, expiresOn, actor) }
    }

    fun deleteBatch(batchId: String) {
        val actor = currentUser.value?.name ?: return
        viewModelScope.launch { repository.deleteBatch(batchId, actor) }
    }

    fun updateBatch(batchId: String, quantity: Double, expiresOn: LocalDate) {
        val actor = currentUser.value?.name ?: return
        viewModelScope.launch { repository.updateBatch(batchId, quantity, expiresOn, actor) }
    }

    fun mergeMatchingBatches(productId: Long) {
        val actor = currentUser.value?.name ?: return
        viewModelScope.launch { repository.mergeMatchingBatches(productId, actor) }
    }

    fun addMissing(match: RecipeMatch) {
        val actor = currentUser.value?.name ?: return
        viewModelScope.launch { repository.addMissingToShopping(match, actor) }
    }

    fun addOnlineMissing(match: OnlineRecipeMatch) {
        val actor = currentUser.value?.name ?: return
        viewModelScope.launch { repository.addOnlineMissingToShopping(match, actor) }
    }

    fun toggleShopping(productId: Long, checked: Boolean) {
        viewModelScope.launch { repository.toggleShopping(productId, checked) }
    }

    fun removeShopping(productId: Long) {
        viewModelScope.launch { repository.removeShopping(productId) }
    }

    fun purchaseShopping(productId: Long, expiresOn: LocalDate) {
        val actor = currentUser.value?.name ?: return
        viewModelScope.launch { repository.purchaseShopping(productId, expiresOn, actor) }
    }

    fun consume(match: RecipeMatch, servings: Int, amounts: Map<Long, Double>) {
        val actor = currentUser.value?.name ?: return
        viewModelScope.launch { repository.consumeRecipe(match, servings, amounts, actor) }
    }

    fun consumeOnline(match: OnlineRecipeMatch, servings: Int, amounts: Map<Long, Double>) {
        val actor = currentUser.value?.name ?: return
        viewModelScope.launch { repository.consumeOnlineRecipe(match, servings, amounts, actor) }
    }

    fun toggleFavorite(recipeId: String) {
        val user = currentUser.value ?: return
        val isFavorite = recipeId in favorites.value
        viewModelScope.launch { repository.toggleFavorite(user.id, recipeId, !isFavorite) }
    }

    fun saveCatalogProduct(product: CatalogProduct) {
        if (currentUser.value?.role != AppRole.ADMIN) return
        viewModelScope.launch { repository.upsertCatalogProduct(product) }
    }

    fun deleteCatalogProduct(product: CatalogProduct) {
        if (currentUser.value?.role != AppRole.ADMIN) return
        viewModelScope.launch { repository.deleteCatalogProduct(product) }
    }

    fun savePreferences(value: UserPreferences) {
        val user = currentUser.value ?: return
        if (user.role == AppRole.GUEST) return
        preferences.value = value
        viewModelScope.launch { repository.savePreferences(user.id, value) }
    }

    fun generateFamilyInvite() {
        val user = currentUser.value ?: return
        if (!AccessControl.can(user, Permission.MANAGE_FAMILY)) return
        viewModelScope.launch { activeFamilyInvite.value = repository.generateFamilyInvite(user.name) }
    }

    fun revokeFamilyInvite() {
        val user = currentUser.value ?: return
        if (!AccessControl.can(user, Permission.MANAGE_FAMILY)) return
        viewModelScope.launch {
            repository.revokeFamilyInvite(user.name)
            activeFamilyInvite.value = null
        }
    }

    fun changeFamilyRole(member: FamilyMember, role: FamilyRole) {
        val user = currentUser.value ?: return
        if (!AccessControl.can(user, Permission.MANAGE_FAMILY)) return
        viewModelScope.launch { repository.changeFamilyRole(member, role, user.name) }
    }
}

class HolodViewModelFactory(private val repository: HolodRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = HolodViewModel(repository) as T
}

