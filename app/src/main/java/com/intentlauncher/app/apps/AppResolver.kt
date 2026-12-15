package com.intentlauncher.app.apps

import com.intentlauncher.app.intent.TextNormalizer
import java.util.Locale

/**
 * How an application was matched. The order of the constants is also the order
 * of trust: aliases and exact names beat prefixes, which beat token overlap.
 */
enum class MatchKind {
    ALIAS,
    EXACT_LABEL,
    EXACT_PACKAGE,
    PREFIX,
    TOKEN,
    PARTIAL,
}

/** A single scored application candidate. */
data class AppCandidate(
    val app: InstalledApp,
    val score: Int,
    val kind: MatchKind,
    val matchedTerm: String,
) {
    /** True when the match is strong enough to launch without asking. */
    val isReliable: Boolean get() = score >= AppResolver.MIN_RELIABLE_SCORE
}

/**
 * Outcome of resolving a natural-language app request against the installed
 * applications. [ExactMatch] and [SingleMatch] can launch immediately; the other
 * two outcomes must be shown to the user.
 */
sealed interface AppResolution {
    val query: String

    /** The request named the app unambiguously (alias, exact label or package). */
    data class ExactMatch(
        override val query: String,
        val app: InstalledApp,
        val candidate: AppCandidate,
    ) : AppResolution

    /** A reliable fuzzy match with no equally plausible rival. */
    data class SingleMatch(
        override val query: String,
        val app: InstalledApp,
        val candidate: AppCandidate,
    ) : AppResolution

    /** Several plausible apps: the user must pick. Never guess. */
    data class Ambiguous(
        override val query: String,
        val candidates: List<AppCandidate>,
    ) : AppResolution

    /** Nothing installed comes close. [nearby] powers the "did you mean" hints. */
    data class NotFound(
        override val query: String,
        val nearby: List<InstalledApp> = emptyList(),
    ) : AppResolution
}

/** The resolved app for outcomes that can launch immediately, otherwise null. */
fun AppResolution.resolvedAppOrNull(): InstalledApp? = when (this) {
    is AppResolution.ExactMatch -> app
    is AppResolution.SingleMatch -> app
    is AppResolution.Ambiguous -> null
    is AppResolution.NotFound -> null
}

/** Read side of the installed-app catalog, so execution can be tested on the JVM. */
interface AppCatalog {
    fun allApps(): List<InstalledApp>
    fun resolve(query: String): AppResolution
    fun findApp(packageName: String): InstalledApp?
}

/**
 * Confidence-aware application resolver.
 *
 * Pure Kotlin: it only sees [InstalledApp] values and the alias table, so every
 * rule below is covered by plain JVM tests.
 *
 * Decision order:
 * 1. explicit alias (highest trust)
 * 2. exact normalised label
 * 3. exact package name / package segment
 * 4. prefix match
 * 5. full token coverage
 * 6. weak partial overlap (never launched automatically)
 *
 * Ambiguity uses both the best score and the margin to the runner-up. A generic
 * single-word exact label ("Music") is treated as ambiguous when another app has
 * that word as a whole token ("YouTube Music"), because both are equally valid
 * readings of the request.
 */
class AppResolver {

    fun resolve(
        query: String,
        installedApps: List<InstalledApp>,
        preferredBrowserPackage: String? = null,
        browserPackages: List<String> = emptyList(),
    ): AppResolution {
        val normalized = TextNormalizer.normalize(query)
        val launchable = installedApps
            .filter { it.hasLaunchIntent }
            .distinctBy { it.packageName }

        if (normalized.isBlank()) {
            return AppResolution.NotFound(query.trim(), emptyList())
        }

        // "Browser" means the system's default browser, not a hardcoded app.
        // When the OS has no explicit default and several handlers exist, ask
        // the user instead of guessing Chrome.
        if (normalized in BROWSER_QUERIES) {
            val installedBrowsers = browserPackages
                .mapNotNull { pkg -> launchable.firstOrNull { it.packageName == pkg } }
                .distinctBy { it.packageName }
            val preferred = preferredBrowserPackage?.let { pkg ->
                launchable.firstOrNull { it.packageName == pkg }?.takeIf { app ->
                    browserPackages.isEmpty() ||
                        installedBrowsers.any { it.packageName == app.packageName }
                }
            }
            if (preferred != null) {
                val candidate = AppCandidate(
                    app = preferred,
                    score = ALIAS_SCORE,
                    kind = MatchKind.ALIAS,
                    matchedTerm = normalized,
                )
                return AppResolution.ExactMatch(query.trim(), preferred, candidate)
            }
            if (installedBrowsers.size == 1) {
                val onlyBrowser = installedBrowsers.single()
                val candidate = AppCandidate(
                    app = onlyBrowser,
                    score = ALIAS_SCORE,
                    kind = MatchKind.ALIAS,
                    matchedTerm = normalized,
                )
                return AppResolution.ExactMatch(query.trim(), onlyBrowser, candidate)
            }
            if (installedBrowsers.size > 1) {
                val candidates = installedBrowsers
                    .sortedBy { it.label.lowercase(Locale.ROOT) }
                    .map { app ->
                        AppCandidate(
                            app = app,
                            score = ALIAS_SCORE,
                            kind = MatchKind.ALIAS,
                            matchedTerm = normalized,
                        )
                    }
                return AppResolution.Ambiguous(query.trim(), candidates)
            }
        }

        val aliasTerms = AppAliases.termsFor(normalized)
        val scored = launchable
            .mapNotNull { app -> bestCandidate(app, normalized, aliasTerms) }
            .sortedWith(
                compareByDescending<AppCandidate> { it.score }
                    .thenBy { it.kind.ordinal }
                    .thenBy { it.app.label.lowercase(Locale.ROOT) },
            )

        val top = scored.firstOrNull()
        if (top == null || top.score < MIN_RELIABLE_SCORE) {
            return AppResolution.NotFound(query.trim(), nearby(normalized, launchable))
        }

        if (top.kind == MatchKind.ALIAS ||
            top.kind == MatchKind.EXACT_LABEL ||
            top.kind == MatchKind.EXACT_PACKAGE
        ) {
            val tied = scored.filter { it.score == top.score && it.kind == top.kind }
            if (tied.size > 1) {
                return AppResolution.Ambiguous(query.trim(), tied)
            }

            // A generic one-word label ("Music") competes with apps that use that
            // same word in their name ("YouTube Music"). The user must choose.
            if (top.kind == MatchKind.EXACT_LABEL && !normalized.contains(' ')) {
                val tokenRivals = scored.filter { candidate ->
                    candidate.app.packageName != top.app.packageName &&
                        candidate.kind != MatchKind.PARTIAL &&
                        candidate.app.normalizedLabel.split(' ').contains(normalized)
                }
                if (tokenRivals.isNotEmpty()) {
                    return AppResolution.Ambiguous(query.trim(), listOf(top) + tokenRivals)
                }
            }

            return AppResolution.ExactMatch(query.trim(), top.app, top)
        }

        // Prefix / token matches need a clear winner to launch without asking.
        val contenders = scored.filter {
            it.score >= MIN_RELIABLE_SCORE && top.score - it.score < AMBIGUITY_MARGIN
        }
        if (contenders.size > 1) {
            return AppResolution.Ambiguous(query.trim(), contenders)
        }
        return AppResolution.SingleMatch(query.trim(), top.app, top)
    }

    private fun bestCandidate(
        app: InstalledApp,
        normalizedQuery: String,
        aliasTerms: List<String>,
    ): AppCandidate? {
        var best: AppCandidate? = null

        for (term in aliasTerms) {
            val candidate = score(app, TextNormalizer.normalize(term), isAlias = true) ?: continue
            if (best == null || candidate.score > best!!.score) best = candidate
        }

        val direct = score(app, normalizedQuery, isAlias = false)
        if (direct != null && (best == null || direct.score > best!!.score)) best = direct

        return best
    }

    private fun score(app: InstalledApp, term: String, isAlias: Boolean): AppCandidate? {
        if (term.isBlank()) return null
        val label = app.normalizedLabel
        val packageName = app.normalizedPackage
        // Query terms are normalized (dots become spaces), so compare the
        // package name in the same form. Otherwise package-name alias hints
        // and exact package requests could never match.
        val normalizedPackage = TextNormalizer.normalize(packageName)
        val packageSegment = packageName.substringAfterLast('.')

        fun candidate(score: Int, kind: MatchKind) = AppCandidate(app, score, kind, term)

        if (isAlias && (label == term || normalizedPackage == term)) {
            return candidate(ALIAS_SCORE, MatchKind.ALIAS)
        }
        if (label == term) return candidate(EXACT_LABEL_SCORE, MatchKind.EXACT_LABEL)
        if (normalizedPackage == term) return candidate(EXACT_PACKAGE_SCORE, MatchKind.EXACT_PACKAGE)
        if (packageSegment == term) {
            // A package segment like "...youtube.music" is a useful hint, but it
            // is not the same as the app's name, so it stays in the reliable
            // (non-exact) tier.
            return candidate(PACKAGE_SEGMENT_SCORE, MatchKind.PREFIX)
        }

        if (term.length >= MIN_PREFIX_LENGTH && label.startsWith(term)) {
            return candidate(PREFIX_SCORE, MatchKind.PREFIX)
        }
        if (label.length >= MIN_PREFIX_LENGTH && term.startsWith(label)) {
            // A longer request that merely starts with an installed label
            // ("phonepe" when only "Phone" is installed) must never launch the
            // shorter app automatically. Keep it as a weak hint only.
            return candidate(PARTIAL_SCORE, MatchKind.PARTIAL)
        }

        val termTokens = term.split(' ').filter { it.isNotBlank() }
        val labelTokens = label.split(' ')
        if (termTokens.isNotEmpty() && termTokens.all { it in labelTokens }) {
            return candidate(TOKEN_SCORE + minOf(termTokens.size, 3) * TOKEN_TOKEN_BONUS, MatchKind.TOKEN)
        }

        if (term.length >= MIN_CONTAINS_LENGTH && label.contains(term)) {
            return candidate(PARTIAL_SCORE, MatchKind.PARTIAL)
        }
        if (termTokens.size <= 3 &&
            labelTokens.any { labelToken -> labelToken.length >= 4 && labelToken in termTokens }
        ) {
            return candidate(PARTIAL_SCORE, MatchKind.PARTIAL)
        }
        return null
    }

    private fun nearby(normalized: String, apps: List<InstalledApp>, limit: Int = 3): List<InstalledApp> {
        val tokens = normalized.split(' ').filter { it.length >= 3 }
        if (tokens.isEmpty()) return emptyList()

        return apps.asSequence()
            .map { app -> app to tokens.count { token -> app.normalizedLabel.contains(token) } }
            .filter { it.second > 0 }
            .sortedWith(
                compareByDescending<Pair<InstalledApp, Int>> { it.second }
                    .thenBy { it.first.label.lowercase(Locale.ROOT) },
            )
            .take(limit)
            .map { it.first }
            .toList()
    }

    companion object {
        const val ALIAS_SCORE = 1000
        const val EXACT_LABEL_SCORE = 900
        const val EXACT_PACKAGE_SCORE = 870
        const val PACKAGE_SEGMENT_SCORE = 640
        const val PREFIX_SCORE = 620
        const val TOKEN_SCORE = 560
        const val TOKEN_TOKEN_BONUS = 10
        const val PARTIAL_SCORE = 460

        /** Phrases that should open the system default browser when known. */
        private val BROWSER_QUERIES = setOf("browser", "web browser", "default browser")

        /** Below this a match is too weak to launch anything. */
        const val MIN_RELIABLE_SCORE = 560

        /** Two reliable candidates closer than this are treated as ambiguous. */
        const val AMBIGUITY_MARGIN = 140

        private const val MIN_PREFIX_LENGTH = 3
        private const val MIN_CONTAINS_LENGTH = 4
    }
}
