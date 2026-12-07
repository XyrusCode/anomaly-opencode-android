package ai.opencode.feature.session

import ai.opencode.core.motion.Motion
import ai.opencode.core.motion.rememberReduceMotion
import ai.opencode.core.strings.localized
import ai.opencode.core.ui.AccessibilityFocusRequest
import ai.opencode.core.ui.OpenCodeButtonRole
import ai.opencode.core.ui.OpenCodeSecondaryButton
import ai.opencode.core.ui.OpenCodeSurfaces
import ai.opencode.core.ui.OpenCodeTextStyles
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.core.ui.accessibilityFocusRequest
import ai.opencode.core.R as CoreR
import ai.opencode.feature.transcript.list.TranscriptBorrowedDrag
import ai.opencode.server.model.OpenCodeGoal
import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

// The session's goal above the composer, as the desktop's goal pill and popover show it: a capsule
// beside background work's, and a panel that opens out of it the same way.

@get:StringRes
private val OpenCodeGoal.Status.capsuleLabel: Int
    get() = when (this) {
        OpenCodeGoal.Status.Active -> R.string.session_goal_following
        OpenCodeGoal.Status.Paused -> R.string.session_goal_paused
        OpenCodeGoal.Status.Complete -> R.string.session_goal_reached
    }

@get:StringRes
private val OpenCodeGoal.Status.statusLabel: Int
    get() = when (this) {
        OpenCodeGoal.Status.Active -> R.string.session_goal_status_active
        OpenCodeGoal.Status.Paused -> R.string.session_goal_status_paused
        OpenCodeGoal.Status.Complete -> R.string.session_goal_status_finished
    }

@Composable
private fun OpenCodeGoal.Status.color(): Color = when (this) {
    OpenCodeGoal.Status.Active -> OpenCodeTheme.colors.link
    OpenCodeGoal.Status.Paused -> OpenCodeTheme.colors.warning
    OpenCodeGoal.Status.Complete -> OpenCodeTheme.colors.diffAddedText
}

/**
 * The goal capsule's place in the composer pill row: its size, invisible. [GoalPresentation] draws
 * the capsule. Put [backgroundActivityAnchor] on this.
 */
@Composable
fun GoalCapsuleSpace(status: OpenCodeGoal.Status, modifier: Modifier = Modifier) {
    GoalCapsuleLabel(
        status = status,
        modifier = modifier.padding(vertical = BackgroundWorkMotion.capsuleInset.dp).alpha(0f).clearAndSetSemantics { },
        isPaused = true,
    )
}

/** The glyph and the status, laid out as [CapsuleLabel] does, or the glyph alone where the words don't fit. */
@Composable
private fun GoalCapsuleLabel(status: OpenCodeGoal.Status, modifier: Modifier, isPaused: Boolean) {
    Layout(
        content = {
            Box(Modifier.clearAndSetSemantics { }) { GoalGlyph(status, isPaused) }
            Text(
                stringResource(status.capsuleLabel),
                modifier = Modifier.offset(y = BackgroundWorkTunables.countNudge.dp),
                style = countsStyle,
                maxLines = 1,
                softWrap = false,
            )
        },
        modifier = modifier.heightIn(min = 34.dp),
    ) { measurables, constraints ->
        val unbounded = Constraints()
        val glyph = measurables[0].measure(unbounded)
        val words = measurables[1].measure(unbounded)
        val leading = BackgroundWorkTunables.glyphLeading.dp.roundToPx()
        val wordsLeft = leading + glyph.width + PILL_GLYPH_GAP.dp.roundToPx()
        val full = wordsLeft + words.width + 14.dp.roundToPx()
        val fits = full <= constraints.maxWidth
        val width = if (fits) full else leading + glyph.width + leading
        val height = maxOf(constraints.minHeight, glyph.height, words.height)
        layout(width, height) {
            glyph.placeRelative(leading, (height - glyph.height) / 2)
            if (fits) words.placeRelative(wordsLeft, (height - words.height) / 2)
        }
    }
}

/** The desktop's goal mark: a ring around a dot that pulses while the goal runs, a disc when paused, a check when reached. */
@Composable
private fun GoalGlyph(status: OpenCodeGoal.Status, isPaused: Boolean) {
    val color = status.color()
    val pulses = status == OpenCodeGoal.Status.Active && !isPaused && !rememberReduceMotion()
    val pulse = if (pulses) {
        val value by rememberInfiniteTransition(label = "goal").animateFloat(
            0f, 1f, infiniteRepeatable(tween(Motion.millis(2.4), easing = LinearEasing), RepeatMode.Restart), label = "goal",
        )
        value
    } else {
        0f
    }
    Canvas(Modifier.size(18.dp)) {
        val stroke = Stroke(1.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawCircle(color, radius = 6.5.dp.toPx(), style = stroke)
        when (status) {
            OpenCodeGoal.Status.Active -> {
                if (pulse > 0f) drawCircle(color, radius = lerp(2f, 5.6f, pulse).dp.toPx(), alpha = 0.5f * (1f - pulse))
                drawCircle(color, radius = 2.dp.toPx())
            }
            OpenCodeGoal.Status.Paused -> drawCircle(color, radius = 4.dp.toPx(), alpha = 0.5f)
            OpenCodeGoal.Status.Complete -> {
                val check = Path().apply {
                    moveTo(center.x - 3.dp.toPx(), center.y)
                    lineTo(center.x - 0.5.dp.toPx(), center.y + 3.dp.toPx())
                    lineTo(center.x + 3.dp.toPx(), center.y - 2.5.dp.toPx())
                }
                drawPath(check, color, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/**
 * The goal capsule and its panel, opened and closed as [BackgroundWorkPresentation]'s are.
 *
 * @param anchor the capsule's place, shared with [GoalCapsuleSpace].
 * @param goal the session's goal; null leaves no capsule.
 * @param isSending a button's command is on its way: the buttons wait.
 * @param isPaused the session is covered: the glyph holds still.
 */
@Composable
fun GoalPresentation(
    anchor: BackgroundWorkAnchor,
    sessionID: String?,
    goal: OpenCodeGoal?,
    isSending: Boolean,
    isPresented: Boolean,
    onPresentedChange: (Boolean) -> Unit,
    onCommand: (GoalCommand) -> Unit,
    modifier: Modifier = Modifier,
    isCovered: Boolean = false,
    isPaused: Boolean = false,
    inCall: Boolean = false,
    transcript: TranscriptBorrowedDrag? = null,
    onToggle: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    CapsulePresentation(
        anchor = anchor,
        sessionID = sessionID,
        value = goal,
        isPresented = isPresented,
        onPresentedChange = onPresentedChange,
        summary = { localized(it.status.capsuleLabel) },
        showLabel = stringResource(R.string.session_goal_show_label),
        capsuleTag = "goal-capsule",
        panelTag = "goal-panel",
        capsule = { GoalCapsuleLabel(it.status, Modifier.clearAndSetSemantics { }, isPaused = isPaused) },
        panel = {
            GoalPanel(
                goal = it,
                isSending = isSending,
                onCommand = { command -> if (canAct) onCommand(command) },
                scrollState = scrollState,
                animatesSize = isOpen,
                focusRequest = focusRequest,
            )
        },
        modifier = modifier,
        isCovered = isCovered,
        inCall = inCall,
        transcript = transcript,
        onToggle = onToggle,
        content = content,
    )
}

/**
 * What the goal is, where it stands and why, and its controls. [GoalPresentation] supplies its
 * surface and place.
 *
 * @param scrollState the objective's scroll position; it scrolls once it outgrows the panel.
 * @param animatesSize a change of status moves the panel's top instead of jumping.
 */
@Composable
private fun GoalPanel(
    goal: OpenCodeGoal,
    isSending: Boolean,
    onCommand: (GoalCommand) -> Unit,
    scrollState: ScrollState,
    animatesSize: Boolean,
    focusRequest: AccessibilityFocusRequest?,
) {
    val colors = OpenCodeTheme.colors
    val resize = if (animatesSize) Modifier.animateContentSize(BackgroundWorkMotion.resize(), Alignment.BottomStart) else Modifier
    Column(
        resize.width(IntrinsicSize.Max).widthIn(max = BackgroundWorkMotion.panelMaxWidth.dp).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(scrollState), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(goal.objective, Modifier.accessibilityFocusRequest(focusRequest), color = colors.text, style = OpenCodeTextStyles.subheadline)
            val reason = goal.reason
            if (!reason.isNullOrBlank()) {
                Box(Modifier.fillMaxWidth().height(OpenCodeSurfaces.hairline).background(colors.border))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        stringResource(goal.status.statusLabel),
                        color = goal.status.color(),
                        style = OpenCodeTextStyles.footnote.copy(fontWeight = FontWeight.Medium),
                    )
                    Text(reason, color = colors.secondaryText, style = OpenCodeTextStyles.footnote)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (goal.status == OpenCodeGoal.Status.Complete) {
                OpenCodeSecondaryButton(stringResource(CoreR.string.common_dismiss), { onCommand(GoalCommand.Clear) }, Modifier.weight(1f), enabled = !isSending)
            } else {
                if (goal.status == OpenCodeGoal.Status.Active) {
                    OpenCodeSecondaryButton(stringResource(R.string.session_goal_pause), { onCommand(GoalCommand.Pause) }, Modifier.weight(1f), enabled = !isSending)
                } else {
                    OpenCodeSecondaryButton(stringResource(R.string.session_goal_resume), { onCommand(GoalCommand.Resume) }, Modifier.weight(1f), enabled = !isSending)
                }
                OpenCodeSecondaryButton(
                    stringResource(R.string.session_goal_clear),
                    { onCommand(GoalCommand.Clear) },
                    Modifier.weight(1f),
                    enabled = !isSending,
                    role = OpenCodeButtonRole.Destructive,
                )
            }
        }
    }
}
