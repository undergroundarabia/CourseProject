package ru.holodos.app.domain

import java.time.LocalDate
import java.util.Locale

object OnlineRecipeMatcher {
    fun consumptionAmounts(match: OnlineRecipeMatch, servings: Int): Map<Long, Double> {
        require(servings > 0)
        return match.ingredients
            .filter { it.isExact && !it.isOptional }
            .groupBy { requireNotNull(it.product).id }
            .mapValues { (_, rows) -> rows.sumOf { requireNotNull(it.requiredAmount) } * servings }
    }

    fun match(
        pantry: List<PantryItem>,
        catalog: List<CatalogProduct>,
        recipes: List<OnlineRecipe>,
        today: LocalDate = LocalDate.now(),
    ): List<OnlineRecipeMatch> {
        val usable = pantry.usableOn(today)
        val available = usable.associate { it.product.id to it.totalQuantity }
        val urgent = usable
            .filter { it.nearestExpiry <= today.plusDays(3) }
            .associate { item ->
                val days = (item.nearestExpiry.toEpochDay() - today.toEpochDay()).toInt()
                item.product.id to (4 - days).coerceAtLeast(1)
            }

        // Whole product names only. A substring such as "apple" in "pineapple" is not a match.
        val index = catalog.flatMap { product ->
            listOf(normalizeName(product.name), normalizeName(product.nameEn)).map { it to product }
        }.groupBy({ it.first }, { it.second })
        fun find(name: String): CatalogProduct? {
            val term = normalizeName(name)
            if (term.isBlank()) return null
            val candidates = index[term] ?: equivalents[term]?.flatMap { index[it].orEmpty() }.orEmpty()
            return candidates.maxByOrNull { available[it.id] ?: 0.0 }
        }
        return recipes.map { recipe ->
            val rows = recipe.ingredients.map { ingredient ->
                val product = find(ingredient.name) ?: ingredient.nameRu?.let(::find)
                val amount = product?.let { parseAmount(ingredient.measure, it) }
                OnlineIngredientAvailability(
                    source = ingredient,
                    product = product,
                    requiredAmount = amount,
                    availableAmount = product?.let { available[it.id] } ?: 0.0,
                )
            }
            // Several recipe steps can reference the same stock. Count that stock only once.
            val totals = rows.filter { it.isExact }.groupBy { it.product!!.id }
            val seen = mutableSetOf<Long>()
            val ingredients = rows.mapNotNull { row ->
                if (!row.isExact) return@mapNotNull row
                val id = row.product!!.id
                if (!seen.add(id)) return@mapNotNull null
                row.copy(requiredAmount = totals.getValue(id).sumOf { it.requiredAmount!! })
            }
            OnlineRecipeMatch(
                recipe = recipe,
                ingredients = ingredients,
                urgencyScore = ingredients.sumOf { it.product?.id?.let(urgent::get) ?: 0 },
            )
        }.sortedWith(
            compareByDescending<OnlineRecipeMatch> { it.urgencyScore }
                .thenBy { it.missing.size }
                .thenBy { it.uncertain.size }
                .thenBy { it.recipe.title },
        )
    }

    private val equivalents = buildMap<String, List<String>> {
        fun group(vararg names: String) {
            val normalized = names.map(::normalizeName)
            normalized.forEach { put(it, normalized) }
        }
        group("Яйца куриные", "Яйцо куриное", "Яйцо", "Яйца", "Egg", "Eggs", "Chicken eggs")
        group("Мука пшеничная", "Мука", "Flour", "Wheat flour")
        group("Яблоки", "Яблоко", "Apple", "Apples")
        group("Сыр твердый", "Твердый сыр", "Сыр", "Cheese", "Hard cheese")
        group("Помидор", "Помидоры", "Томат", "Томаты", "Tomato", "Tomatoes", "Baby plum tomatoes")
        group("Картофель", "Картошка", "Potato", "Potatoes")
        group("Макароны", "Паста", "Farfalle", "Pasta", "Спагетти", "Spaghetti")
        group("Оливковое масло", "Масло оливковое", "Olive oil")
        group("Сливочное масло", "Масло сливочное", "Butter")
        group("Репчатый лук", "Лук", "Лук репчатый", "Onion")
        group("Куриное филе", "Филе куриное", "Куриная грудка", "Chicken breast")
        group("Поваренная соль", "Соль", "Salt")
        group("Сахар", "Сахарный песок", "Sugar")
        group("Черный перец", "Перец черный", "Black pepper")
        for (generic in listOf("milk","молоко")) {
            put(generic,listOf("молоко 2 5","молоко 3 2","milk 2 5","milk 3 2","milk","молоко"))
        }
    }

    internal fun resolveProduct(
        ingredientName: String,
        catalog: List<CatalogProduct>,
        pantryIds: Set<Long> = emptySet(),
        available: Map<Long, Double> = emptyMap(),
    ): CatalogProduct? {
        val ingredient = normalizeName(ingredientName)
        if (ingredient.isBlank()) return null
        val searchTerms = aliasTerms.entries
            .firstOrNull { (aliases, _) -> aliases.any { alias -> ingredient.contains(alias) } }
            ?.value
            ?: listOf(ingredient)

        val matches = catalog.filter { product ->
            val names = listOf(normalizeName(product.name), normalizeName(product.nameEn))
            searchTerms.any { term -> names.any { name -> name.isNotBlank() && (name == term || name.contains(term) || term.contains(name)) } }
        }
        return matches.maxWithOrNull(
            compareBy<CatalogProduct> { it.id in pantryIds }
                .thenBy { available[it.id] ?: 0.0 }
                .thenBy { -it.id },
        )
    }

    internal fun parseAmount(measure: String, product: CatalogProduct): Double? {
        val normalized = measure.lowercase(Locale.US)
            .replace('½', '½').replace(',', '.')
            .trim()
        val quantityMatch = quantityRegex.find(normalized) ?: return null
        val quantity = parseQuantity(quantityMatch.value)?.takeIf { it.isFinite() && it > 0 } ?: return null
        val unitText = normalized.substring(quantityMatch.range.last + 1).trim()
        val unit = when {
            unitText.startsWith("kg") || unitText.startsWith("kilogram") || unitText.startsWith("кг") -> MeasurementUnit.KILOGRAM
            unitText in setOf("g","g.","gram","grams","г","г.","гр","гр.","грамм","грамма","граммов") -> MeasurementUnit.GRAM
            unitText.startsWith("ml") || unitText.startsWith("millil") || unitText.startsWith("мл") -> MeasurementUnit.MILLILITER
            unitText == "l" || unitText.startsWith("litre") || unitText.startsWith("liter") || unitText == "л" -> MeasurementUnit.LITER
            unitText.startsWith("tbsp") || unitText.startsWith("tbs") ||
                unitText.startsWith("tblsp") || unitText.startsWith("tablespoon") -> MeasurementUnit.TABLESPOON
            unitText.startsWith("tsp") || unitText.startsWith("teaspoon") -> MeasurementUnit.TEASPOON
            unitText.startsWith("cup") -> MeasurementUnit.FACETED_GLASS
            unitText.isBlank() || unitText.startsWith("piece") || unitText.startsWith("pc") || unitText.startsWith("шт") ||
                unitText.startsWith("whole") || unitText.startsWith("egg") ||
                product.baseUnit == BaseUnit.PIECE && OnlineMeasureNormalizer.isPieceDescription(unitText) -> MeasurementUnit.PIECE
            unitText.startsWith("oz") || unitText.startsWith("ounce") ->
                return MeasurementConverter.toBase(quantity * GRAMS_PER_OUNCE, MeasurementUnit.GRAM, product)
            unitText.startsWith("lb") || unitText.startsWith("pound") ->
                return MeasurementConverter.toBase(quantity * GRAMS_PER_POUND, MeasurementUnit.GRAM, product)
            else -> return null
        }
        return MeasurementConverter.toBase(quantity, unit, product)
    }

    private fun parseQuantity(raw: String): Double? {
        val parts = raw.trim().split(Regex("\\s+"))
        return parts.sumOf { part ->
            unicodeFractions[part] ?: if ('/' in part) {
                val fraction = part.split('/', limit = 2)
                val numerator = fraction.getOrNull(0)?.toDoubleOrNull() ?: return null
                val denominator = fraction.getOrNull(1)?.toDoubleOrNull()?.takeIf { it != 0.0 } ?: return null
                numerator / denominator
            } else {
                part.toDoubleOrNull() ?: return null
            }
        }
    }

    private fun normalizeName(value: String): String = value.lowercase(Locale.US)
        .replace('ё', 'е')
        .replace(Regex("[^a-zа-яё0-9 ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private val quantityRegex = Regex("^(?:\\d+(?:\\.\\d+)?(?:\\s+\\d+/\\d+)?|\\d+/\\d+|[¼½¾⅓⅔⅛⅜⅝⅞])")
    private val unicodeFractions = mapOf(
        "¼" to 0.25, "½" to 0.5, "¾" to 0.75, "⅓" to 1.0 / 3.0,
        "⅔" to 2.0 / 3.0, "⅛" to 0.125, "⅜" to 0.375, "⅝" to 0.625, "⅞" to 0.875,
    )

    private const val GRAMS_PER_OUNCE = 28.3495
    private const val GRAMS_PER_POUND = 453.592

    private val aliasTerms = mapOf(
        setOf("milk", "молоко") to listOf("milk"),
        setOf("egg", "яйцо", "яйца") to listOf("egg"),
        setOf("flour", "мука") to listOf("flour"),
        setOf("apple", "яблок") to listOf("apple"),
        setOf("butter", "масло сливоч") to listOf("butter"),
        setOf("sugar", "сахар") to listOf("sugar"),
        setOf("kefir", "кефир") to listOf("kefir"),
        setOf("chicken", "куриц", "курин") to listOf("chicken"),
        setOf("mozzarella", "cheddar", "parmesan", "cheese", "сыр", "пармезан") to listOf("cheese"),
        setOf("tomato", "помидор", "томат") to listOf("tomato"),
        setOf("potato", "картоф") to listOf("potato"),
        setOf("onion", "лук репчат") to listOf("onion"),
        setOf("farfalle", "spaghetti", "penne", "macaroni", "pasta", "noodle", "макарон", "паста", "спагет") to listOf("pasta"),
        setOf("olive oil", "масло оливков", "оливковое масло") to listOf("olive oil"),
        setOf("green olive", "black olive", "olives", "olive", "оливк", "маслин") to listOf("green olives"),
        setOf("basil", "базилик") to listOf("basil"),
        setOf("tuna", "тунец") to listOf("tuna"),
        setOf("salt", "соль") to listOf("salt"),
        setOf("black pepper", "ground pepper", "перец черн", "черный перец") to listOf("black pepper"),
        setOf("cottage cheese", "творог") to listOf("cottage cheese"),
        setOf("sour cream", "сметан") to listOf("sour cream"),
        setOf("cream", "сливк") to listOf("cream"),
        setOf("yogurt", "yoghurt", "йогурт") to listOf("yogurt"),
        setOf("banana", "банан") to listOf("banana"),
        setOf("lemon", "лимон") to listOf("lemon"),
        setOf("orange", "апельсин") to listOf("orange"),
        setOf("pear", "груш") to listOf("pear"),
        setOf("raisin", "изюм") to listOf("raisin"),
        setOf("carrot", "морков") to listOf("carrot"),
        setOf("cabbage", "капуст") to listOf("cabbage"),
        setOf("garlic", "чеснок") to listOf("garlic"),
        setOf("zucchini", "courgette", "кабач") to listOf("zucchini"),
        setOf("cucumber", "огур") to listOf("cucumber"),
        setOf("bell pepper", "sweet pepper", "перец болгар", "сладкий перец") to listOf("bell pepper"),
        setOf("beetroot", "beet", "свекл") to listOf("beetroot"),
        setOf("mushroom", "champignon", "гриб", "шампиньон") to listOf("mushroom"),
        setOf("asparagus", "спарж") to listOf("asparagus"),
        setOf("green pea", "peas", "горош") to listOf("green peas"),
        setOf("corn", "кукуруз") to listOf("corn"),
        setOf("spinach", "шпинат") to listOf("spinach"),
        setOf("dill", "укроп") to listOf("dill"),
        setOf("parsley", "петруш") to listOf("parsley"),
        setOf("celery", "сельдер") to listOf("celery"),
        setOf("pumpkin", "тыкв") to listOf("pumpkin"),
        setOf("eggplant", "aubergine", "баклаж") to listOf("eggplant"),
        setOf("broccoli", "брокколи") to listOf("broccoli"),
        setOf("cauliflower", "цветная капуста") to listOf("cauliflower"),
        setOf("beef", "говядин") to listOf("beef"),
        setOf("pork", "свинин") to listOf("pork"),
        setOf("minced meat", "ground meat", "фарш") to listOf("minced meat"),
        setOf("bacon", "бекон") to listOf("bacon"),
        setOf("sausage", "колбас") to listOf("sausage"),
        setOf("ham", "ветчин") to listOf("ham"),
        setOf("turkey", "индей") to listOf("turkey"),
        setOf("salmon", "лосос", "семг") to listOf("salmon"),
        setOf("shrimp", "prawn", "кревет") to listOf("shrimp"),
        setOf("rice", "рис") to listOf("rice"),
        setOf("buckwheat", "греч") to listOf("buckwheat"),
        setOf("oats", "oatmeal", "овсян") to listOf("oats"),
        setOf("semolina", "манн") to listOf("semolina"),
        setOf("bread", "хлеб") to listOf("bread"),
        setOf("breadcrumbs", "панировоч") to listOf("breadcrumbs"),
        setOf("starch", "крахмал") to listOf("starch"),
        setOf("baking powder", "разрыхлител") to listOf("baking powder"),
        setOf("cocoa", "какао") to listOf("cocoa"),
        setOf("yeast", "дрожж") to listOf("yeast"),
        setOf("honey", "мед") to listOf("honey"),
        setOf("soy sauce", "соевый соус") to listOf("soy sauce"),
        setOf("vinegar", "уксус") to listOf("vinegar"),
        setOf("sunflower oil", "масло подсолнеч") to listOf("sunflower oil"),
        setOf("mayonnaise", "майонез") to listOf("mayonnaise"),
        setOf("mustard", "горчиц") to listOf("mustard"),
        setOf("nuts", "орех") to listOf("nuts"),
        setOf("chocolate", "шоколад") to listOf("chocolate"),
    )
}
