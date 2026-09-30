package io.github.kingofflame.tapgo.ui.navigation

object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val WORKFLOWS = "workflows"
    const val PRO = "pro"
    const val SETTINGS = "settings"
    const val QUICK = "quick"
    const val EDITOR = "editor?id={id}"
    const val DISCLOSURE = "disclosure"
    const val HELP = "help"
    const val PRIVACY = "privacy"
    const val ABOUT = "about"

    fun editor(id: String? = null): String = if (id == null) "editor" else "editor?id=$id"

    val topLevel = setOf(HOME, WORKFLOWS, PRO, SETTINGS)
}

object AppLinks {
    /** Hosted from /site via GitHub Pages. Update if you host the site elsewhere. */
    const val PRIVACY_POLICY_URL = "https://king-of-flame.github.io/TapGo-Auto-Clicker/privacy.html"
    const val WEBSITE_URL = "https://king-of-flame.github.io/TapGo-Auto-Clicker/"
    const val SUPPORT_EMAIL = "support@example.com" // TODO(owner): replace with your real support address before release.
}
