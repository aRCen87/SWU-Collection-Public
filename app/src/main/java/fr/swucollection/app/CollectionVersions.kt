package fr.swucollection.app

/** Labels are view-only. A Weekly foil is always stored as the existing "Foil"
 * on its original print reference, separately from "Weekly Play" and language. */
internal enum class CollectionVersion(val label: String) {
    ALL("Toutes les versions"), NORMAL("Normale"), FOIL("Foil (toutes)"),
    HYPERSPACE("Hyperspace"), HYPERSPACE_FOIL("Hyperspace Foil"),
    SHOWCASE("Showcase"), PRESTIGE("Prestige"), PRESTIGE_FOIL("Prestige Foil"),
    PROMO("Promos"), WEEKLY("Weekly Play classique"), WEEKLY_FOIL("Weekly Play Foil");

    internal fun matchesSet(selected: String, actual: String): Boolean =
        selected == "Toutes" || actual.equals(selected, true) ||
            (this in weeklyScopes && weeklyCompanions[selected]?.equals(actual, true) == true)

    private fun isWeekly(set: String) = set in weeklyCompanions.values
    private fun isPromo(set: String) = isWeekly(set) || set in setOf("CST", "GG") || promoCodes.matches(set)

    internal fun matchesFinish(set: String, finish: String): Boolean = when(this) {
        ALL -> true
        NORMAL -> finish == "Normale" && !isPromo(set)
        FOIL -> finish.endsWith("Foil", true)
        HYPERSPACE -> finish == "Hyperspace"
        HYPERSPACE_FOIL -> finish == "Hyperspace Foil"
        SHOWCASE -> finish == "Showcase"
        PRESTIGE -> finish == "Prestige"
        PRESTIGE_FOIL -> finish == "Prestige Foil"
        PROMO -> isPromo(set) || finish == "Promo"
        WEEKLY -> isWeekly(set) && finish == "Weekly Play"
        WEEKLY_FOIL -> isWeekly(set) && finish == "Foil"
    }

    internal fun visibleFinishes(card: CatalogCard): List<String> {
        val known = ScanPrintCatalogue.choices(card) ?: ScanVariants.detect(card).choices.takeUnless { it == ScanVariants.options }.orEmpty()
        return known.filter { matchesFinish(card.setCode, it) }
    }
    internal fun matchesPrint(card: CatalogCard): Boolean =
        this == ALL || (this == PROMO && isPromo(card.setCode)) || visibleFinishes(card).isNotEmpty()
    internal fun defaultFinish(card: CatalogCard): String? =
        takeUnless { it == ALL }?.visibleFinishes(card)?.firstOrNull()
    internal fun owns(row: CollectionCard, language: String): Boolean =
        row.quantity > 0 && (language == "Toutes" || row.language == language) && matchesFinish(row.setCode,row.variant)

    companion object {
        internal fun saved(value: String): CollectionVersion = entries.firstOrNull { it.name == value } ?: ALL
        private val weeklyCompanions = mapOf(
            "SOR" to "SOROP", "SHD" to "SHDOP", "TWI" to "TWIOP", "JTL" to "JTLP",
            "LOF" to "LOFP", "SEC" to "SECP", "LAW" to "LAWP", "ASH" to "ASHP", "HMW" to "HMWP",
        )
        private val promoCodes = Regex("(?:P|J|C|G|MV)[0-9]{2}")
        private val weeklyScopes = setOf(FOIL, HYPERSPACE, HYPERSPACE_FOIL, PROMO, WEEKLY, WEEKLY_FOIL)
    }
}
