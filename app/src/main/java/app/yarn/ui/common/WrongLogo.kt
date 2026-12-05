package app.yarn.ui.common

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import app.yarn.R
import app.yarn.intelligence.SenderNames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Senders whose name and logo the user hid on this phone, because Yarn matched them to the wrong
 * business. They show their plain sender ID instead; spam protection and tabs are unchanged.
 */
object HiddenLogos {
    private fun prefs(context: Context) = context.getSharedPreferences("logo_hidden", Context.MODE_PRIVATE)
    private const val K_IDS = "ids"

    fun load(context: Context) = SenderNames.setHidden(prefs(context).getStringSet(K_IDS, emptySet()).orEmpty())

    suspend fun set(context: Context, address: String, hidden: Boolean) = withContext(Dispatchers.IO) {
        val id = SenderNames.correctionId(address) ?: return@withContext
        val prefs = prefs(context)
        val now = prefs.getStringSet(K_IDS, emptySet()).orEmpty()
        val next = if (hidden) now + id else now - id
        prefs.edit { putStringSet(K_IDS, next) }
        SenderNames.setHidden(next)
        BrandLogos.redraw()
        (context.applicationContext as? app.yarn.YarnApplication)?.container?.conversations?.refreshDisplayNames()
    }
}

/**
 * "Wrong name or logo?" for a business sender: tells Yarn's developer (with who it really is, if the
 * user knows, and its latest message with digits and links hidden), and by default stops showing that
 * name and logo on this phone straight away. For a sender already hidden, offers to show it again.
 */
@Composable
fun WrongLogoDialog(address: String, conversationId: Long? = null, onDismiss: () -> Unit) {
    val context = LocalContext.current
    if (SenderNames.isHidden(address)) {
        ShowAgainDialog(address, onDismiss)
        return
    }
    val shownAs = remember(address) { SenderNames.pretty(address) ?: address }
    val reported = remember(address) { LogoRequests.wasReported(context, address) }
    val sample by produceState<String?>(null, conversationId) { value = conversationId?.let { LogoRequests.latestSample(context, it) } }
    var actually by rememberSaveable { mutableStateOf("") }
    var include by rememberSaveable { mutableStateOf(true) }
    var hide by rememberSaveable { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.logo_wrong_title)) },
        text = {
            WrongLogoContent(
                shownAs, address, sample, reported,
                actually = actually, onActually = { actually = it },
                include = include, onInclude = { include = it },
                hide = hide, onHide = { hide = it },
            )
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                val app = context.applicationContext
                // Yarn's own scope: the dialog is already gone when this finishes.
                app.container.scope.launch(Dispatchers.Main) {
                    if (hide) HiddenLogos.set(app, address, true)
                    val note = if (reported) R.string.logo_hidden_done.takeIf { hide } else when (LogoRequests.report(app, shownAs, address, actually, sample?.takeIf { include })) {
                        LogoRequests.Outcome.SENT -> R.string.logo_wrong_sent
                        LogoRequests.Outcome.ALREADY -> R.string.logo_wrong_already
                        LogoRequests.Outcome.LIMIT -> R.string.logo_request_limit
                        LogoRequests.Outcome.FAILED -> R.string.logos_request_offline
                    }
                    note?.let { Toast.makeText(app, it, Toast.LENGTH_SHORT).show() }
                }
            }) { Text(stringResource(if (reported) R.string.done else R.string.logo_request_send)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** The dialog's body: what Yarn shows, what happens, who it really is, and the two switches. */
@Composable
internal fun WrongLogoContent(
    shownAs: String,
    address: String,
    sample: String?,
    reported: Boolean,
    actually: String,
    onActually: (String) -> Unit,
    include: Boolean,
    onInclude: (Boolean) -> Unit,
    hide: Boolean,
    onHide: (Boolean) -> Unit,
) {
    val m = MaterialTheme
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text(
            stringResource(R.string.logo_wrong_shown, address.trim().uppercase(), shownAs),
            style = m.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth().background(m.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)).padding(12.dp),
        )
        Text(
            stringResource(if (reported) R.string.logo_wrong_already else R.string.logo_wrong_body),
            modifier = Modifier.padding(top = 12.dp),
        )
        if (!reported) {
            OutlinedTextField(
                actually, { onActually(it.take(60)) },
                label = { Text(stringResource(R.string.logo_wrong_actually)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            if (sample != null) SwitchLine(stringResource(R.string.logo_request_include), include, onInclude)
        }
        SwitchLine(stringResource(R.string.logo_wrong_hide), hide, onHide)
    }
}

@Composable
private fun SwitchLine(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** For a sender whose name and logo the user hid: show them again. */
@Composable
private fun ShowAgainDialog(address: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.logo_show_again_title)) },
        text = { Text(stringResource(R.string.logo_show_again_body, address.trim().uppercase())) },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                val app = context.applicationContext
                app.container.scope.launch { HiddenLogos.set(app, address, false) }
            }) { Text(stringResource(R.string.logo_show_again)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
