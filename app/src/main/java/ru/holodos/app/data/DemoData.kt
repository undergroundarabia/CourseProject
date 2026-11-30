package ru.holodos.app.data

import ru.holodos.app.data.local.CatalogProductEntity
import ru.holodos.app.domain.BaseUnit
import ru.holodos.app.domain.ProductCategory
import ru.holodos.app.domain.Recipe
import ru.holodos.app.domain.RecipeIngredient

object DemoData {
    const val MILK_25 = 1L
    const val MILK_32 = 2L
    const val EGGS = 3L
    const val FLOUR = 4L
    const val APPLE = 5L
    const val BUTTER = 6L
    const val SUGAR = 7L
    const val KEFIR = 8L
    const val CHICKEN = 9L
    const val CHEESE = 10L
    const val TOMATO = 11L
    const val POTATO = 12L
    const val ONION = 13L
    const val PASTA = 14L
    const val OLIVE_OIL = 15L
    const val BASIL = 16L
    const val OLIVES = 17L
    const val TUNA = 18L
    const val SALT = 19L
    const val BLACK_PEPPER = 20L

    val products = listOf(
        product(MILK_25, "Молоко 2,5%", "Milk 2.5%", ProductCategory.DAIRY, BaseUnit.MILLILITER, density = 1.03),
        product(MILK_32, "Молоко 3,2%", "Milk 3.2%", ProductCategory.DAIRY, BaseUnit.MILLILITER, density = 1.03),
        product(EGGS, "Яйца куриные", "Chicken eggs", ProductCategory.EGGS, BaseUnit.PIECE, grams = 55.0),
        product(FLOUR, "Мука пшеничная", "Wheat flour", ProductCategory.BAKING, BaseUnit.GRAM, density = 0.62),
        product(APPLE, "Яблоки", "Apples", ProductCategory.FRUIT, BaseUnit.GRAM, grams = 100.0),
        product(BUTTER, "Масло сливочное", "Butter", ProductCategory.DAIRY, BaseUnit.GRAM, density = 0.91),
        product(SUGAR, "Сахар", "Sugar", ProductCategory.BAKING, BaseUnit.GRAM, density = 0.85),
        product(KEFIR, "Кефир", "Kefir", ProductCategory.DAIRY, BaseUnit.MILLILITER, density = 1.03),
        product(CHICKEN, "Куриное филе", "Chicken breast", ProductCategory.MEAT, BaseUnit.GRAM),
        product(CHEESE, "Сыр твёрдый", "Hard cheese", ProductCategory.DAIRY, BaseUnit.GRAM),
        product(TOMATO, "Помидоры", "Tomatoes", ProductCategory.VEGETABLES, BaseUnit.GRAM, grams = 120.0),
        product(POTATO, "Картофель", "Potatoes", ProductCategory.VEGETABLES, BaseUnit.GRAM, grams = 150.0),
        product(ONION, "Лук репчатый", "Onion", ProductCategory.VEGETABLES, BaseUnit.GRAM, grams = 90.0),
        product(PASTA, "Макароны", "Pasta", ProductCategory.GRAINS, BaseUnit.GRAM),
        product(OLIVE_OIL, "Масло оливковое", "Olive oil", ProductCategory.OTHER, BaseUnit.MILLILITER, density = 0.91),
        product(BASIL, "Базилик", "Basil", ProductCategory.VEGETABLES, BaseUnit.GRAM),
        product(OLIVES, "Оливки зелёные", "Green olives", ProductCategory.OTHER, BaseUnit.GRAM),
        product(TUNA, "Тунец", "Tuna", ProductCategory.MEAT, BaseUnit.GRAM),
        product(SALT, "Соль", "Salt", ProductCategory.OTHER, BaseUnit.GRAM),
        product(BLACK_PEPPER, "Перец чёрный", "Black pepper", ProductCategory.OTHER, BaseUnit.GRAM),
        product(1001, "Творог", "Cottage cheese", ProductCategory.DAIRY, BaseUnit.GRAM),
        product(1002, "Сметана", "Sour cream", ProductCategory.DAIRY, BaseUnit.GRAM, density = 1.0),
        product(1003, "Сливки", "Cream", ProductCategory.DAIRY, BaseUnit.MILLILITER, density = 1.0),
        product(1004, "Йогурт", "Yogurt", ProductCategory.DAIRY, BaseUnit.GRAM, density = 1.03),
        product(1005, "Моцарелла", "Mozzarella", ProductCategory.DAIRY, BaseUnit.GRAM),
        product(1006, "Молоко сгущённое", "Condensed milk", ProductCategory.DAIRY, BaseUnit.GRAM, density = 1.3),
        product(1007, "Бананы", "Bananas", ProductCategory.FRUIT, BaseUnit.GRAM, grams = 120.0),
        product(1008, "Лимон", "Lemon", ProductCategory.FRUIT, BaseUnit.GRAM, grams = 100.0),
        product(1009, "Апельсин", "Orange", ProductCategory.FRUIT, BaseUnit.GRAM, grams = 180.0),
        product(1010, "Груши", "Pears", ProductCategory.FRUIT, BaseUnit.GRAM, grams = 150.0),
        product(1011, "Ягоды", "Berries", ProductCategory.FRUIT, BaseUnit.GRAM),
        product(1012, "Изюм", "Raisins", ProductCategory.FRUIT, BaseUnit.GRAM),
        product(1013, "Морковь", "Carrots", ProductCategory.VEGETABLES, BaseUnit.GRAM, grams = 90.0),
        product(1014, "Капуста белокочанная", "White cabbage", ProductCategory.VEGETABLES, BaseUnit.GRAM),
        product(1015, "Чеснок", "Garlic", ProductCategory.VEGETABLES, BaseUnit.GRAM, grams = 5.0),
        product(1016, "Кабачок", "Zucchini", ProductCategory.VEGETABLES, BaseUnit.GRAM, grams = 250.0),
        product(1017, "Огурцы", "Cucumbers", ProductCategory.VEGETABLES, BaseUnit.GRAM, grams = 120.0),
        product(1018, "Перец болгарский", "Bell pepper", ProductCategory.VEGETABLES, BaseUnit.GRAM, grams = 160.0),
        product(1019, "Свёкла", "Beetroot", ProductCategory.VEGETABLES, BaseUnit.GRAM, grams = 180.0),
        product(1020, "Шампиньоны", "Mushrooms", ProductCategory.VEGETABLES, BaseUnit.GRAM),
        product(1021, "Спаржа", "Asparagus", ProductCategory.VEGETABLES, BaseUnit.GRAM),
        product(1022, "Горошек зелёный", "Green peas", ProductCategory.VEGETABLES, BaseUnit.GRAM),
        product(1023, "Кукуруза", "Corn", ProductCategory.VEGETABLES, BaseUnit.GRAM),
        product(1024, "Шпинат", "Spinach", ProductCategory.VEGETABLES, BaseUnit.GRAM),
        product(1025, "Укроп", "Dill", ProductCategory.VEGETABLES, BaseUnit.GRAM),
        product(1026, "Петрушка", "Parsley", ProductCategory.VEGETABLES, BaseUnit.GRAM),
        product(1027, "Сельдерей", "Celery", ProductCategory.VEGETABLES, BaseUnit.GRAM),
        product(1028, "Тыква", "Pumpkin", ProductCategory.VEGETABLES, BaseUnit.GRAM),
        product(1029, "Баклажан", "Eggplant", ProductCategory.VEGETABLES, BaseUnit.GRAM, grams = 250.0),
        product(1030, "Брокколи", "Broccoli", ProductCategory.VEGETABLES, BaseUnit.GRAM),
        product(1031, "Цветная капуста", "Cauliflower", ProductCategory.VEGETABLES, BaseUnit.GRAM),
        product(1032, "Говядина", "Beef", ProductCategory.MEAT, BaseUnit.GRAM),
        product(1033, "Свинина", "Pork", ProductCategory.MEAT, BaseUnit.GRAM),
        product(1034, "Фарш мясной", "Minced meat", ProductCategory.MEAT, BaseUnit.GRAM),
        product(1035, "Бекон", "Bacon", ProductCategory.MEAT, BaseUnit.GRAM),
        product(1036, "Колбаса", "Sausage", ProductCategory.MEAT, BaseUnit.GRAM),
        product(1037, "Ветчина", "Ham", ProductCategory.MEAT, BaseUnit.GRAM),
        product(1038, "Индейка", "Turkey", ProductCategory.MEAT, BaseUnit.GRAM),
        product(1039, "Лосось", "Salmon", ProductCategory.MEAT, BaseUnit.GRAM),
        product(1040, "Рыба белая", "White fish", ProductCategory.MEAT, BaseUnit.GRAM),
        product(1041, "Креветки", "Shrimp", ProductCategory.MEAT, BaseUnit.GRAM),
        product(1042, "Рис", "Rice", ProductCategory.GRAINS, BaseUnit.GRAM),
        product(1043, "Гречка", "Buckwheat", ProductCategory.GRAINS, BaseUnit.GRAM),
        product(1044, "Овсяные хлопья", "Oats", ProductCategory.GRAINS, BaseUnit.GRAM),
        product(1045, "Крупа манная", "Semolina", ProductCategory.GRAINS, BaseUnit.GRAM),
        product(1046, "Хлеб", "Bread", ProductCategory.GRAINS, BaseUnit.GRAM, grams = 30.0),
        product(1047, "Сухари панировочные", "Breadcrumbs", ProductCategory.GRAINS, BaseUnit.GRAM),
        product(1048, "Крахмал", "Starch", ProductCategory.BAKING, BaseUnit.GRAM),
        product(1049, "Разрыхлитель", "Baking powder", ProductCategory.BAKING, BaseUnit.GRAM),
        product(1050, "Ванильный сахар", "Vanilla sugar", ProductCategory.BAKING, BaseUnit.GRAM),
        product(1051, "Какао", "Cocoa", ProductCategory.BAKING, BaseUnit.GRAM),
        product(1052, "Дрожжи", "Yeast", ProductCategory.BAKING, BaseUnit.GRAM),
        product(1053, "Мёд", "Honey", ProductCategory.BAKING, BaseUnit.GRAM, density = 1.42),
        product(1054, "Соевый соус", "Soy sauce", ProductCategory.OTHER, BaseUnit.MILLILITER, density = 1.16),
        product(1055, "Уксус", "Vinegar", ProductCategory.OTHER, BaseUnit.MILLILITER, density = 1.01),
        product(1056, "Масло подсолнечное", "Sunflower oil", ProductCategory.OTHER, BaseUnit.MILLILITER, density = 0.92),
        product(1057, "Майонез", "Mayonnaise", ProductCategory.OTHER, BaseUnit.GRAM, density = 0.94),
        product(1058, "Горчица", "Mustard", ProductCategory.OTHER, BaseUnit.GRAM, density = 1.05),
        product(1059, "Орехи", "Nuts", ProductCategory.OTHER, BaseUnit.GRAM),
        product(1060, "Шоколад", "Chocolate", ProductCategory.OTHER, BaseUnit.GRAM),
    )

    val recipes = listOf(
        Recipe(
            id = "pancakes", title = "Оладьи-спасатели", titleEn = "Rescue pancakes", emoji = "🥞",
            minutes = 25, servings = 4, cuisine = "Русская", mealType = "Завтрак", difficulty = "Легко", calories = 310,
            tags = setOf("vegetarian"),
            ingredients = listOf(
                RecipeIngredient(MILK_25, 500.0, BaseUnit.MILLILITER),
                RecipeIngredient(FLOUR, 300.0, BaseUnit.GRAM),
                RecipeIngredient(EGGS, 2.0, BaseUnit.PIECE),
                RecipeIngredient(SUGAR, 40.0, BaseUnit.GRAM),
            ),
            steps = listOf("Смешайте яйца, сахар и молоко.", "Добавьте муку и перемешайте.", "Обжарьте небольшие оладьи до золотистой корочки."),
            sourceName = "Еда",
            sourceUrl = "https://eda.rambler.ru/recepty/vypechka-deserty/oladi-na-moloke-s-bananami-34882",
        ),
        Recipe(
            id = "apple-pie", title = "Яблочный пирог-сюрприз", titleEn = "Surprise apple pie", emoji = "🥧",
            minutes = 55, servings = 6, cuisine = "Европейская", mealType = "Десерт", difficulty = "Средне", calories = 360,
            tags = setOf("vegetarian"),
            ingredients = listOf(
                RecipeIngredient(APPLE, 500.0, BaseUnit.GRAM),
                RecipeIngredient(FLOUR, 250.0, BaseUnit.GRAM),
                RecipeIngredient(EGGS, 3.0, BaseUnit.PIECE),
                RecipeIngredient(SUGAR, 180.0, BaseUnit.GRAM),
                RecipeIngredient(BUTTER, 80.0, BaseUnit.GRAM),
            ),
            steps = listOf("Нарежьте яблоки.", "Взбейте яйца с сахаром, добавьте муку.", "Выложите яблоки и тесто в форму, выпекайте 40 минут."),
            sourceName = "Еда",
            sourceUrl = "https://eda.rambler.ru/recepty/vypechka-deserty/jablochnij-pirog-na-smetane-26734",
        ),
        Recipe(
            id = "omelette", title = "Сырный омлет", titleEn = "Cheese omelette", emoji = "🍳",
            minutes = 15, servings = 2, cuisine = "Европейская", mealType = "Завтрак", difficulty = "Легко", calories = 280,
            tags = setOf("vegetarian", "gluten-free"),
            ingredients = listOf(
                RecipeIngredient(EGGS, 4.0, BaseUnit.PIECE),
                RecipeIngredient(MILK_25, 80.0, BaseUnit.MILLILITER),
                RecipeIngredient(CHEESE, 80.0, BaseUnit.GRAM),
                RecipeIngredient(TOMATO, 120.0, BaseUnit.GRAM),
            ),
            steps = listOf("Взбейте яйца с молоком.", "Добавьте помидор и сыр.", "Готовьте под крышкой 8 минут."),
            sourceName = "Еда",
            sourceUrl = "https://eda.rambler.ru/recepty/zavtraki/omlet-s-syrom-57045",
        ),
        Recipe(
            id = "kefir-pancakes", title = "Пышные оладьи на кефире", titleEn = "Fluffy kefir pancakes", emoji = "🫓",
            minutes = 30, servings = 4, cuisine = "Русская", mealType = "Завтрак", difficulty = "Легко", calories = 295,
            tags = setOf("vegetarian"),
            ingredients = listOf(
                RecipeIngredient(KEFIR, 500.0, BaseUnit.MILLILITER),
                RecipeIngredient(FLOUR, 350.0, BaseUnit.GRAM),
                RecipeIngredient(EGGS, 2.0, BaseUnit.PIECE),
                RecipeIngredient(SUGAR, 50.0, BaseUnit.GRAM),
            ),
            steps = listOf("Смешайте ингредиенты.", "Оставьте тесто на 10 минут.", "Обжарьте оладьи."),
            sourceName = "Еда",
            sourceUrl = "https://eda.rambler.ru/recepty/vypechka-deserty/oladi-na-kefire-29574",
        ),
        Recipe(
            id = "chicken-potato", title = "Курица с картофелем", titleEn = "Chicken with potatoes", emoji = "🍗",
            minutes = 50, servings = 4, cuisine = "Домашняя", mealType = "Ужин", difficulty = "Легко", calories = 430,
            tags = setOf("gluten-free"),
            ingredients = listOf(
                RecipeIngredient(CHICKEN, 600.0, BaseUnit.GRAM),
                RecipeIngredient(POTATO, 900.0, BaseUnit.GRAM),
                RecipeIngredient(ONION, 90.0, BaseUnit.GRAM),
            ),
            steps = listOf("Нарежьте ингредиенты.", "Приправьте по вкусу.", "Запекайте 40 минут при 190 °C."),
            sourceName = "Еда",
            sourceUrl = "https://eda.rambler.ru/recepty/osnovnye-blyuda/kartofel-tushenij-s-kuricej-i-smetanoj-42124",
        ),
    )

    private fun product(
        id: Long,
        ru: String,
        en: String,
        category: ProductCategory,
        unit: BaseUnit,
        grams: Double? = null,
        density: Double? = null,
    ) = CatalogProductEntity(id, ru, en, category.name, unit.name, grams, density)
}

