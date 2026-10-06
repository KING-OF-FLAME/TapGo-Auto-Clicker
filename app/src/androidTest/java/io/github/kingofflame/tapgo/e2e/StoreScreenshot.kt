package io.github.kingofflame.tapgo.e2e

/**
 * Marks the store-screenshot capture. It is excluded from the regular CI run
 * (`notAnnotation`) and run on its own by .github/workflows/store-screenshots.yml.
 */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
annotation class StoreScreenshot
