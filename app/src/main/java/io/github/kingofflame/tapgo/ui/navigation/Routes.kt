package io.github.kingofflame.tapgo.ui.navigation

object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val WORKFLOWS = "workflows"
    const val PRO = "pro"
    const val SETTINGS = "settings"
    const val QUICK = "quick"
    const val EDITOR = "editor?id={id}&recording={recording}"
    const val DISCLOSURE = "disclosure"
    const val HELP = "help"
    const val PRIVACY = "privacy"
    const val ABOUT = "about"
    const val HISTORY = "history"
    const val SCHEDULES = "schedules"

    fun editor(id: String? = null, recording: Boolean = false): String = when {
        recording -> "editor?recording=true"
        id == null -> "editor"
        else -> "editor?id=$id"
    }

    const val CHAINS = "chains"
    const val CHAIN_EDITOR = "chain?id={id}"

    fun chainEditor(id: String? = null): String = if (id == null) "chain" else "chain?id=$id"

    val topLevel = setOf(HOME, WORKFLOWS, PRO, SETTINGS)
}

object AppLinks {
    /** Public gist (the repo is private, so GitHub Pages is not available). */
    const val PRIVACY_POLICY_URL = "https://gist.github.com/KING-OF-FLAME/8a38385681d4d40c8d09f9a4b6ce6239"
    const val SUPPORT_EMAIL = "mr.yashraj5233@gmail.com"
}
