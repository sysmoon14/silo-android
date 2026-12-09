package org.siloserver.silo.kids.ui.grownups

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/** A group of rows on one card, with an optional heading above and note below. */
@Composable
fun SettingsGroup(
    heading: String? = null,
    note: String? = null,
    rows: List<@Composable () -> Unit>,
) {
    if (rows.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        if (heading != null) {
            Text(
                text = heading.uppercase(),
                style = GrownUpsType.Section,
                color = GrownUpsColors.Secondary,
                modifier = Modifier
                    .padding(start = 18.dp, bottom = 10.dp)
                    .semantics { heading() },
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(GrownUpsColors.Card),
        ) {
            rows.forEachIndexed { index, row ->
                if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(GrownUpsColors.Line))
                row()
            }
        }
        if (note != null) {
            Text(
                text = note,
                style = GrownUpsType.Note,
                color = GrownUpsColors.Secondary,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp),
            )
        }
        Spacer(Modifier.height(26.dp))
    }
}

/** A row that opens a choice: its name on the left, the current value on the right. */
@Composable
fun ValueRow(label: String, value: String, onClick: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .defaultMinSize(minHeight = 52.dp)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = GrownUpsType.Row, color = GrownUpsColors.Text, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Text(value, style = GrownUpsType.Row, color = GrownUpsColors.Secondary, textAlign = TextAlign.End)
        if (onClick != null) {
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = GrownUpsColors.Secondary, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .defaultMinSize(minHeight = 52.dp)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = GrownUpsType.Row,
            color = if (enabled) GrownUpsColors.Text else GrownUpsColors.Secondary,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        ToggleSwitch(checked, enabled = enabled)
    }
}

/** The switch drawn at the end of a [ToggleRow]; the row itself takes the tap. */
@Composable
fun ToggleSwitch(checked: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val knob by animateDpAsState(if (checked) 22.dp else 2.dp, label = "toggle")
    Box(
        modifier
            .size(width = 52.dp, height = 32.dp)
            .clip(CircleShape)
            .background(if (checked && enabled) GrownUpsColors.ToggleOn else GrownUpsColors.ToggleOff),
    ) {
        Box(
            Modifier
                .offset { IntOffset(knob.roundToPx(), 2.dp.roundToPx()) }
                .size(28.dp)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

/** A row that does something when tapped, such as "Sign out". */
@Composable
fun ActionRow(label: String, onClick: () -> Unit, danger: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 52.dp)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = GrownUpsType.Row, color = if (danger) GrownUpsColors.Danger else GrownUpsColors.Text)
    }
}

@Composable
fun GrownUpsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (primary) GrownUpsColors.Pill else GrownUpsColors.PillQuiet)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 46.dp)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = GrownUpsType.Button,
            color = when {
                !enabled -> GrownUpsColors.Secondary
                primary -> GrownUpsColors.OnPill
                else -> GrownUpsColors.Text
            },
            maxLines = 1,
        )
    }
}

/** One thing to pick in a [ChoiceSheet]. */
data class Choice<T>(val value: T, val label: String)

/** A short list to choose one value from, over the dimmed page. */
@Composable
fun <T> ChoiceSheet(
    title: String,
    choices: List<Choice<T>>,
    selected: T,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.7f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(GrownUpsColors.Card)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(vertical = 14.dp),
        ) {
            Text(
                title,
                style = GrownUpsType.Headline,
                color = GrownUpsColors.Text,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp).semantics { heading() },
            )
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                choices.forEach { choice ->
                    val isSelected = choice.value == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = isSelected, role = Role.RadioButton) { onPick(choice.value) }
                            .defaultMinSize(minHeight = 50.dp)
                            .padding(horizontal = 22.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            choice.label,
                            style = if (isSelected) GrownUpsType.RowStrong else GrownUpsType.Row,
                            color = GrownUpsColors.Text,
                        )
                        if (isSelected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = GrownUpsColors.ToggleOn, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
    }
}

/** "18:30" for 1110 minutes after midnight. */
fun clockText(minuteOfDay: Int): String = "%02d:%02d".format(minuteOfDay / 60 % 24, minuteOfDay % 60)
