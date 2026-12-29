package app.ocmobile.data

/**
 * Why a provider refused, told apart by its own words. A paid model without money on the account, a key whose
 * allowance is spent and a free model's daily cap used to look the same: "limit used up" or "not answering".
 * The computer has the same.
 */
object Refusal {
    enum class Kind { Paid, NoFree, KeyLimit, FreeCap, Region, Gone, Busy, Other }

    fun of(message: String, free: Boolean): Kind {
        val m = message.lowercase()
        fun has(vararg s: String) = s.any { it in m }
        return when {
            // before "model not supported": Google and OpenAI name the country in the same breath
            Regex("not (available|supported) in your (country|region|location)|location is not supported|unsupported_country").containsMatchIn(m) -> Kind.Region // i18n-ignore
            has("free usage") -> Kind.FreeCap // i18n-ignore
            has("model is unavailable", "model is disabled", "is no longer available", "has been deprecated", "model not supported", "is not found for api version") -> Kind.Gone // i18n-ignore
            // Google's words for "this key is spent" and "this model is not in the free plan" differ only in the number
            Regex("limit: 0\\b").containsMatchIn(m) && has("free_tier", "free tier") -> Kind.NoFree // i18n-ignore
            has("free_tier", "free tier") -> Kind.KeyLimit // i18n-ignore
            // OpenAI's "exceeded your current quota" means an empty balance; Google says the same about a daily limit
            has("balance is empty", "add balance", "billed from your balance", "credit balance", "insufficient balance", "insufficient_quota", "insufficient credit", "insufficient funds", "no payment method", "payment required", "requires more credits", "creditserror", "add credits", "out of credits") -> Kind.Paid // i18n-ignore
            Limits.isLimit(null, message) -> if (free) Kind.FreeCap else Kind.KeyLimit
            has("overloaded", "high demand", "503", "502", "temporarily unavailable", "server is busy", "at capacity") -> Kind.Busy // i18n-ignore
            else -> Kind.Other
        }
    }

    /** The provider's first sentence without the technical tail, for a refusal nothing here recognizes. */
    fun words(message: String): String = message.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().trim()
        .let { if (it.startsWith("{") || it.startsWith("<")) "" else it }.take(200)
}
