package com.cibi.money.data

/**
 * Families of categories, so a long list can be picked in two short steps. The family comes from the
 * category's own name; it is not stored, so renaming a category can move it.
 */
enum class CategoryGroup(
    val label: String,
    words: String,
) {
    FOOD(
        "Food",
        "food grocer lentil restaurant dining dinner lunch breakfast eat snack coffee tea milk vegetable fruit meat bakery swiggy zomato",
    ),
    HOME(
        "Home and bills",
        "rent home house household bill electric water gas internet wifi mobile phone recharge utilit maid repair maintenance furniture laundry",
    ),
    TRAVEL(
        "Travel",
        "transport travel fuel petrol diesel bus train metro taxi cab auto flight hotel parking bike car cars vehicle trip toll uber ola",
    ),
    SHOPPING("Shopping", "shop cloth dress shoe gadget electronic amazon flipkart jewel"),
    HEALTH("Health and care", "health medic doctor hospital pharmacy dental gym fitness salon hair beauty personal care"),
    FUN("Fun", "entertain movie game subscription ott netflix party sport hobby music fun outing"),
    PEOPLE("Family and learning", "family education school college course book kid child parent gift donat charity wedding festival pet"),
    MONEY(
        "Money",
        "salary business freelance bonus interest dividend emi loan fee insurance tax invest saving bank card refund cashback lent lend borrow paid written",
    ),
    OTHER("Other", ""),
    ;

    private val words = words.split(' ').filter { it.isNotEmpty() }

    /** Short words must match exactly: "car" is travel, "care" and "card" are not. */
    internal fun has(word: String) = words.any { if (it.length <= 3) it == word else word.startsWith(it) }
}

private val notLetters = Regex("[^\\p{L}]+")

/** The first word that says something decides, so "Car insurance" is travel. */
fun categoryGroup(name: String): CategoryGroup =
    name
        .lowercase()
        .split(notLetters)
        .firstNotNullOfOrNull { word -> CategoryGroup.entries.firstOrNull { it.has(word) } }
        ?: CategoryGroup.OTHER

/** Spending added up by family, largest first. [nameOf] names a category, including none at all. */
fun spendingByGroup(
    byCategory: List<Pair<String?, Long>>,
    nameOf: (String?) -> String,
): List<Pair<CategoryGroup, Long>> =
    byCategory
        .groupBy { categoryGroup(nameOf(it.first)) }
        .map { (group, spent) -> group to spent.sumOf { it.second } }
        .sortedByDescending { it.second }
