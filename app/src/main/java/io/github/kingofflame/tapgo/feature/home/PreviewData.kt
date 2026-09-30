package io.github.kingofflame.tapgo.feature.home

import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.NormalizedPoint
import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.core.model.Step
import io.github.kingofflame.tapgo.core.model.Workflow

/** PREVIEW-ONLY sample data for @Preview composables. Never used at runtime. */
internal object PreviewData {
    val workflows = listOf(
        Workflow(
            name = "Daily check-in",
            steps = listOf(
                Step(action = Action.Tap(NormalizedPoint(0.5f, 0.82f))),
                Step(action = Action.Wait(800)),
                Step(action = Action.Swipe(NormalizedPoint(0.5f, 0.8f), NormalizedPoint(0.5f, 0.3f))),
            ),
            repeat = Repeat.Times(10),
        ),
        Workflow(
            name = "Scroll reader",
            steps = listOf(
                Step(action = Action.Swipe(NormalizedPoint(0.5f, 0.75f), NormalizedPoint(0.5f, 0.25f), 450)),
                Step(action = Action.Wait(4_000)),
            ),
            repeat = Repeat.UntilStopped,
        ),
    )
}
