package io.github.kingofflame.tapgo.core

import io.github.kingofflame.tapgo.core.engine.DispatchResult
import io.github.kingofflame.tapgo.core.engine.GestureDispatcher
import io.github.kingofflame.tapgo.core.engine.PixelGesture
import io.github.kingofflame.tapgo.core.engine.ScreenSize
import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.NormalizedPoint
import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.core.model.Step
import io.github.kingofflame.tapgo.core.model.Workflow
import kotlinx.coroutines.delay

class FakeDispatcher(
    var size: ScreenSize = ScreenSize(1080, 2400),
    var result: (PixelGesture) -> DispatchResult = { DispatchResult.Completed },
    private val clock: () -> Long = { 0L },
) : GestureDispatcher {
    val dispatched = mutableListOf<PixelGesture>()
    val timestamps = mutableListOf<Long>()

    override fun screenSize(): ScreenSize = size

    override suspend fun dispatch(gesture: PixelGesture): DispatchResult {
        timestamps += clock()
        dispatched += gesture
        delay(gesture.totalDurationMs)
        return result(gesture)
    }
}

fun tap(x: Float = 0.5f, y: Float = 0.5f, duration: Long = 60) = Step(action = Action.Tap(NormalizedPoint(x, y), duration))
fun waitStep(ms: Long) = Step(action = Action.Wait(ms))
fun loop(times: Int, span: Int) = Step(action = Action.Loop(times, span))
fun swipe() = Step(action = Action.Swipe(NormalizedPoint(0.5f, 0.8f), NormalizedPoint(0.5f, 0.2f), 300))

fun workflow(vararg steps: Step, repeat: Repeat = Repeat.Times(1), cycleDelayMs: Long = 0) =
    Workflow(name = "Test", steps = steps.toList(), repeat = repeat, cycleDelayMs = cycleDelayMs)
