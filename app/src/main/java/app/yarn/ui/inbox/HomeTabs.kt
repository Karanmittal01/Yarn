package app.yarn.ui.inbox

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yarn.R
import app.yarn.data.repo.HOME_CHOICES
import app.yarn.data.repo.HOME_OTHER
import app.yarn.data.repo.InboxGroup
import app.yarn.ui.common.CategoryUi

/** A long press on Home: what Home shows, and which tabs are in the row. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeSheet(
    sections: Set<String>,
    tabs: List<BuiltInTab>,
    onSections: (Set<String>) -> Unit,
    onShowTab: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            HomeSheetContent(sections, tabs, onSections, onShowTab)
            Row(Modifier.fillMaxWidth().padding(end = 16.dp, bottom = 12.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) }
            }
        }
    }
}

/** The sheet's lists, also drawn in place for screenshots. */
@Composable
internal fun HomeSheetContent(sections: Set<String>, tabs: List<BuiltInTab>, onSections: (Set<String>) -> Unit, onShowTab: (String, Boolean) -> Unit) {
    Column(Modifier.padding(horizontal = 24.dp)) {
        Text(stringResource(R.string.home_sheet_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.home_sheet_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        HOME_CHOICES.forEach { key ->
            val group = InboxGroup.entries.firstOrNull { it.name == key }
            val on = key in sections
            // Home always shows something: the last ticked section can't be unticked.
            val canChange = !on || sections.size > 1
            PickLine(
                icon = group?.let(CategoryUi::groupIcon) ?: Icons.Outlined.Inventory2,
                title = stringResource(group?.label ?: R.string.group_other),
                detail = stringResource(subtitle(key)),
                on = on, enabled = canChange,
            ) { onSections(if (on) sections - key else sections + key) }
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider()
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.home_tabs), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.home_tabs_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        tabs.forEach { t ->
            val icon = InboxGroup.entries.firstOrNull { it.name == t.key }?.let(CategoryUi::groupIcon) ?: Icons.Outlined.Report
            SwitchLine(icon, stringResource(t.label), t.shown) { onShowTab(t.key, it) }
        }
    }
}

private fun subtitle(key: String): Int = when (key) {
    InboxGroup.PERSONAL.name -> R.string.home_personal_sub
    InboxGroup.OTP.name -> R.string.home_otp_sub
    InboxGroup.MONEY.name -> R.string.home_money_sub
    InboxGroup.OFFERS.name -> R.string.home_offers_sub
    HOME_OTHER -> R.string.home_other_sub
    else -> R.string.home_other_sub
}

@Composable
private fun PickLine(icon: ImageVector, title: String, detail: String, on: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .clickable(enabled = enabled, role = Role.Checkbox, onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Checkbox(checked = on, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun SwitchLine(icon: ImageVector, title: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(role = Role.Switch) { onChange(!on) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Switch(on, onCheckedChange = null)
    }
}

/** Long-pressing a tab: hide it (its messages stay in All; the Home sheet brings it back). */
@Composable
fun HideTabDialog(name: String, onHide: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.hide_tab_title, name)) },
        text = { Text(stringResource(R.string.hide_tab_text)) },
        confirmButton = { TextButton(onClick = { onHide(); onDismiss() }) { Text(stringResource(R.string.hide_tab)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
