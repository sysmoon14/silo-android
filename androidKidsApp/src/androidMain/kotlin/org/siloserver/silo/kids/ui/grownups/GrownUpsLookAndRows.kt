package org.siloserver.silo.kids.ui.grownups

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.data.KidsColour
import org.siloserver.silo.kids.data.KidsPage
import org.siloserver.silo.kids.data.KidsSettings
import org.siloserver.silo.kids.data.RowInfo
import org.siloserver.silo.kids.data.RowLayout
import org.siloserver.silo.kids.ui.browse.label
import org.siloserver.silo.kids.ui.home.label
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsPalette
import org.siloserver.silo.kids.ui.theme.KidsPalettes

/** Look: the colour of the child's side. */
@Composable
internal fun LookPage(settings: KidsSettings, onChange: ((KidsSettings) -> KidsSettings) -> Unit) {
    SettingsGroup(
        heading = stringResource(R.string.look_colour),
        note = stringResource(R.string.look_note),
        rows = listOf({
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                KidsColour.entries.forEach { colour ->
                    Swatch(colour, selected = colour == settings.colour) { onChange { it.copy(colour = colour) } }
                }
            }
        }),
    )
    Text(
        stringResource(R.string.look_preview).uppercase(),
        style = GrownUpsType.Section,
        color = GrownUpsColors.Secondary,
        modifier = Modifier.padding(start = 18.dp, bottom = 10.dp),
    )
    Preview(KidsPalettes.of(settings.colour))
}

@Composable
private fun Swatch(colour: KidsColour, selected: Boolean, onPick: () -> Unit) {
    val palette = KidsPalettes.of(colour)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onPick)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(palette.ground)
                .border(if (selected) 4.dp else 0.dp, if (selected) Color.White else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
        }
        Text(
            stringResource(colour.label()),
            style = if (selected) GrownUpsType.RowStrong else GrownUpsType.Row,
            color = GrownUpsColors.Text,
        )
    }
}

/** A little Home in the chosen colour: the rail, a row of round tiles and the yellow play button. */
@Composable
private fun Preview(palette: KidsPalette) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.ground),
    ) {
        Column(
            Modifier.width(64.dp).fillMaxHeight().background(palette.rail).padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(KidsColors.Yellow))
            repeat(3) { Box(Modifier.size(34.dp).clip(CircleShape).background(palette.panel)) }
        }
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(
                Modifier.size(width = 200.dp, height = 90.dp).clip(RoundedCornerShape(16.dp)).background(palette.panelRaised)
                    .border(3.dp, Color.White, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(KidsColors.Yellow))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(5) {
                    Box(Modifier.size(52.dp).clip(CircleShape).background(palette.panel).border(3.dp, Color.White, CircleShape))
                }
            }
        }
    }
    Spacer(Modifier.height(26.dp))
}

private fun KidsColour.label(): Int = when (this) {
    KidsColour.Blue -> R.string.colour_blue
    KidsColour.Pink -> R.string.colour_pink
    KidsColour.Purple -> R.string.colour_purple
    KidsColour.Green -> R.string.colour_green
    KidsColour.Red -> R.string.colour_red
    KidsColour.Sea -> R.string.colour_sea
}

/** Home rows: which rows each page shows, and in what order. */
@Composable
internal fun RowsPage(
    rows: Map<KidsPage, RowLayout>,
    onVisible: (KidsPage, String, Boolean) -> Unit,
    onMove: (KidsPage, String, Boolean) -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(KidsPage.Home) }
    Row(
        Modifier.fillMaxWidth().padding(bottom = 22.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        KidsPage.entries.forEach { entry ->
            val current = entry == page
            Text(
                stringResource(entry.label()),
                style = if (current) GrownUpsType.RowStrong else GrownUpsType.Row,
                color = if (current) GrownUpsColors.OnPill else GrownUpsColors.Text,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (current) GrownUpsColors.Pill else GrownUpsColors.PillQuiet)
                    .selectable(selected = current, role = Role.Tab) { page = entry }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
    }
    val layout = rows[page] ?: RowLayout()
    val known = layout.knownInOrder()
    if (known.isEmpty()) {
        SettingsGroup(
            heading = stringResource(R.string.rows_heading),
            note = stringResource(R.string.rows_note),
            rows = listOf({ ValueRow(stringResource(R.string.rows_none), "", onClick = null) }),
        )
        return
    }
    SettingsGroup(
        heading = stringResource(R.string.rows_heading),
        note = stringResource(R.string.rows_note),
        rows = known.mapIndexed { index, info ->
            {
                RowChoice(
                    info = info,
                    visible = info.key !in layout.hidden,
                    canMoveUp = index > 0,
                    canMoveDown = index < known.lastIndex,
                    onVisible = { onVisible(page, info.key, it) },
                    onMove = { up -> onMove(page, info.key, up) },
                )
            }
        },
    )
}

@Composable
private fun RowChoice(
    info: RowInfo,
    visible: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onVisible: (Boolean) -> Unit,
    onMove: (up: Boolean) -> Unit,
) {
    val name = info.extra?.let { stringResource(it.label()) } ?: info.title
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 60.dp).padding(start = 18.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = GrownUpsType.Row, color = if (visible) GrownUpsColors.Text else GrownUpsColors.Secondary)
            Text(
                stringResource(if (info.extra == null) R.string.rows_source_silo else R.string.rows_source_kids),
                style = GrownUpsType.Note,
                color = GrownUpsColors.Secondary,
            )
        }
        MoveButton(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.rows_up, name), canMoveUp) { onMove(true) }
        MoveButton(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.rows_down, name), canMoveDown) { onMove(false) }
        Spacer(Modifier.width(10.dp))
        ToggleSwitch(
            checked = visible,
            modifier = Modifier.toggleable(value = visible, role = Role.Switch, onValueChange = onVisible),
        )
        Spacer(Modifier.width(8.dp))
    }
}

@Composable
private fun MoveButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (enabled) GrownUpsColors.Text else GrownUpsColors.Line,
            modifier = Modifier.size(28.dp),
        )
    }
}
