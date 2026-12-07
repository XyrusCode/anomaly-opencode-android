package ai.opencode.feature.session

import ai.opencode.core.motion.rememberReduceMotion
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.feature.session.agentactivity.GoalGlyphModel
import ai.opencode.feature.session.agentactivity.GoalGlyphModels
import ai.opencode.feature.session.agentactivity.GoalTargetGlyph
import ai.opencode.feature.session.agentactivity.GyroCell
import ai.opencode.feature.session.agentactivity.GyroField
import ai.opencode.feature.session.agentactivity.drawAgentActivityOrb
import ai.opencode.server.model.OpenCodeGoal
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.flow.first

internal val GOAL_GLYPH_SIZE = 18.dp

private val OpenCodeGoal.Status.glyphState: GoalTargetGlyph.State
    get() = when (this) {
        OpenCodeGoal.Status.Active -> GoalTargetGlyph.State.following
        OpenCodeGoal.Status.Paused -> GoalTargetGlyph.State.paused
        OpenCodeGoal.Status.Complete -> GoalTargetGlyph.State.reached
    }

/**
 * The goal glyph: the desktop's goal mark on the subagent orb's LED disc (`GoalTargetGlyph`). A
 * pulse leaves the centre of a ring every 2.4 s while the goal runs, pause bars stand in it when
 * paused, and reaching the goal flashes once and leaves a check. Paused and reached stop drawing
 * once they have arrived; Reduce Motion shows each state's still pose. It's decorative: the
 * capsule's label names the state.
 *
 * @param key keeps the motion across remounts; without one the glyph has a model of its own.
 * @param isPaused hidden behind something that stands in for it: hold the pose, draw nothing new.
 */
@Composable
internal fun GoalGlyph(
    status: OpenCodeGoal.Status,
    modifier: Modifier = Modifier,
    key: String? = null,
    size: Dp = GOAL_GLYPH_SIZE,
    isPaused: Boolean = false,
) {
    val localModel = remember { GoalGlyphModel() }
    val model = if (key != null) remember(key) { GoalGlyphModels.model(key) } else localModel
    val still = rememberReduceMotion() || rememberTouchExplorationEnabled()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val active = !isPaused && lifecycle.isAtLeast(Lifecycle.State.RESUMED) && !still
    val dark = OpenCodeTheme.colors.isDark
    val currentState by rememberUpdatedState(status.glyphState)
    var tick by remember { mutableLongStateOf(0L) }
    val field = remember(model) { arrayOfNulls<GyroField>(1) }

    LaunchedEffect(model, active, still) {
        // First sight and a change while held show the state as it stands; only a change seen while drawing plays its arrival.
        var settled = true
        fun draw(now: Double) {
            field[0] = model.advance(now, currentState, still, settled)
            tick += 1
        }
        if (!active) {
            snapshotFlow { currentState }.collect { draw(AgentActivityClock.now()) }
            return@LaunchedEffect
        }
        var lastDrawn = Double.NEGATIVE_INFINITY
        while (true) {
            withFrameNanos { }
            val now = AgentActivityClock.now()
            if (now - lastDrawn < GLYPH_FRAME_INTERVAL - 0.002) continue
            lastDrawn = now
            draw(now)
            settled = false
            if (model.isResting) {
                val state = currentState
                snapshotFlow { currentState }.first { it != state }
            }
        }
    }

    Canvas(modifier.size(size).clearAndSetSemantics { }) {
        tick
        drawAgentActivityOrb(field[0], cells = GyroCell.seven, dark = dark)
    }
}
