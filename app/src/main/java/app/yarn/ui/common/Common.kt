package app.yarn.ui.common

import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Luggage
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import app.yarn.AppContainer
import app.yarn.YarnApplication
import app.yarn.data.repo.InboxGroup
import app.yarn.intelligence.Category
import app.yarn.notifications.Avatars
import coil3.compose.AsyncImage
import java.util.Date
import androidx.compose.ui.res.stringResource
import app.yarn.R

val Context.container: AppContainer get() = (applicationContext as YarnApplication).container

/** Creates a ViewModel with access to the app container. */
@Composable
inline fun <reified VM : ViewModel> yarnViewModel(
    key: String? = null,
    owner: androidx.lifecycle.ViewModelStoreOwner? = null,
    crossinline create: (AppContainer) -> VM,
): VM {
    val container = LocalContext.current.container
    return viewModel(
        viewModelStoreOwner = owner ?: checkNotNull(androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner.current),
        key = key,
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = create(container) as T
        },
    )
}

/**
 * Tonal avatar: soft tinted circle with a coloured initial (or icon for businesses and groups).
 * Contact photos are shown as-is.
 */
@Composable
fun Avatar(
    name: String,
    photoUri: String?,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier,
    isGroup: Boolean = false,
    icon: ImageVector? = null,
    /** Quiet grey circle (used for businesses), like Google Messages' unknown senders. */
    neutral: Boolean = false,
) {
    val accent = Color(Avatars.colorFor(name))
    val dark = app.yarn.ui.theme.LocalDarkTheme.current
    // The initial is always drawn, so a photo that's slow or fails to load never leaves a blank circle.
    val fill = when {
        neutral -> if (dark) Color(0xFF3A3B3F) else Color(0xFFE4E7EE)
        dark -> accent.mix(Color.White, 0.45f)
        else -> accent.mix(Color.White, 0.78f)
    }
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(fill)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        // Solid pastel circle with a deep-toned glyph: high contrast in both themes, like Google Messages.
        val tint = when {
            neutral -> if (dark) Color(0xFFC4C7CD) else Color(0xFF5F6368)
            dark -> accent.mix(Color.Black, 0.62f)
            else -> accent.mix(Color.Black, 0.35f)
        }
        when {
            isGroup -> androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Groups, null, tint = tint, modifier = Modifier.size(size * 0.5f))
            icon != null -> androidx.compose.material3.Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.46f))
            else -> Text(Avatars.initial(name), color = tint, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.4f).sp)
        }
        if (BrandLogos.isLogo(photoUri)) {
            // Bundled business logos are tiny and decoded once, so they appear instantly while scrolling.
            val context = LocalContext.current
            val logo = remember(photoUri) { BrandLogos.bitmap(context, photoUri!!)?.asImageBitmap() }
            if (logo != null) {
                androidx.compose.foundation.Image(logo, null, Modifier.size(size), contentScale = ContentScale.Crop)
                // A hairline keeps white logos from melting into a white page.
                Box(Modifier.size(size).border(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), CircleShape))
            }
        } else if (photoUri != null) {
            AsyncImage(model = photoUri, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        }
    }
}

private fun Color.mix(other: Color, t: Float): Color = Color(red + (other.red - red) * t, green + (other.green - green) * t, blue + (other.blue - blue) * t, 1f)

object CategoryUi {
    /** A category's name in Yarn's current language. */
    @Composable
    fun label(c: Category): String = stringResource(labelRes(c))

    @androidx.annotation.StringRes
    fun labelRes(c: Category): Int = when (c) {
        Category.PERSONAL -> R.string.category_personal
        Category.WORK -> R.string.category_work
        Category.OTP -> R.string.category_otp
        Category.BANKING -> R.string.category_banking
        Category.PAYMENTS -> R.string.category_payments
        Category.BILLS -> R.string.category_bills
        Category.DELIVERY -> R.string.category_delivery
        Category.SHOPPING -> R.string.category_shopping
        Category.TRAVEL -> R.string.category_travel
        Category.UPDATES -> R.string.category_updates
        Category.PROMOTIONS -> R.string.category_promotions
        Category.SPAM -> R.string.category_spam
    }

    fun icon(c: Category): ImageVector = when (c) {
        Category.PERSONAL -> Icons.Outlined.Person
        Category.WORK -> Icons.Outlined.Work
        Category.OTP -> Icons.Outlined.Password
        Category.BANKING -> Icons.Outlined.AccountBalance
        Category.PAYMENTS -> Icons.Outlined.Payments
        Category.BILLS -> Icons.Outlined.ReceiptLong
        Category.DELIVERY -> Icons.Outlined.LocalShipping
        Category.SHOPPING -> Icons.Outlined.ShoppingBag
        Category.TRAVEL -> Icons.Outlined.Flight
        Category.UPDATES -> Icons.Outlined.Info
        Category.PROMOTIONS -> Icons.Outlined.Campaign
        Category.SPAM -> Icons.Outlined.Block
    }

    val default: ImageVector get() = Icons.AutoMirrored.Outlined.Message

    fun groupIcon(g: InboxGroup): ImageVector = when (g) {
        InboxGroup.PERSONAL -> Icons.Outlined.Person
        InboxGroup.OTP -> Icons.Outlined.Password
        InboxGroup.MONEY -> Icons.Outlined.AccountBalance
        InboxGroup.OFFERS -> Icons.Outlined.LocalOffer
    }

    /** Icon for a kind of message: a business without a logo shows what it sent (a bank, a parcel, a trip). */
    fun kindIcon(k: app.yarn.intelligence.CategoryGroup): ImageVector = when (k) {
        app.yarn.intelligence.CategoryGroup.PERSONAL -> Icons.Outlined.Person
        app.yarn.intelligence.CategoryGroup.OTP -> Icons.Outlined.Password
        app.yarn.intelligence.CategoryGroup.TRANSACTIONS -> Icons.Outlined.AccountBalance
        app.yarn.intelligence.CategoryGroup.SHOPPING -> Icons.Outlined.ShoppingBag
        app.yarn.intelligence.CategoryGroup.TRAVEL -> Icons.Outlined.Luggage
        app.yarn.intelligence.CategoryGroup.UPDATES -> Icons.Outlined.Inventory2
        app.yarn.intelligence.CategoryGroup.OFFERS -> Icons.Outlined.LocalOffer
    }

    /** Name for a kind of message, in notification settings and custom tabs. */
    @androidx.annotation.StringRes
    fun kindLabel(k: app.yarn.intelligence.CategoryGroup): Int = when (k) {
        app.yarn.intelligence.CategoryGroup.PERSONAL -> R.string.group_personal
        app.yarn.intelligence.CategoryGroup.OTP -> R.string.group_otp
        app.yarn.intelligence.CategoryGroup.TRANSACTIONS -> R.string.kind_money
        app.yarn.intelligence.CategoryGroup.SHOPPING -> R.string.kind_orders
        app.yarn.intelligence.CategoryGroup.TRAVEL -> R.string.group_travel
        app.yarn.intelligence.CategoryGroup.UPDATES -> R.string.kind_other_updates
        app.yarn.intelligence.CategoryGroup.OFFERS -> R.string.group_offers
    }
}

object Format {
    /** Compact list timestamp: time today, weekday this week, date otherwise. */
    fun listTime(context: Context, millis: Long): String {
        val now = System.currentTimeMillis()
        return when {
            DateUtils.isToday(millis) -> DateFormat.getTimeFormat(context).format(Date(millis))
            now - millis < 6 * DateUtils.DAY_IN_MILLIS -> DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY)
            else -> DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or (if (isThisYear(millis)) DateUtils.FORMAT_NO_YEAR else DateUtils.FORMAT_NUMERIC_DATE))
        }
    }

    fun time(context: Context, millis: Long): String = DateFormat.getTimeFormat(context).format(Date(millis))

    fun dayHeader(context: Context, millis: Long): String = when {
        DateUtils.isToday(millis) -> context.getString(R.string.today)
        DateUtils.isToday(millis + DateUtils.DAY_IN_MILLIS) -> context.getString(R.string.yesterday)
        else -> DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or (if (isThisYear(millis)) DateUtils.FORMAT_NO_YEAR else DateUtils.FORMAT_SHOW_YEAR))
    }

    fun dateTime(context: Context, millis: Long): String =
        DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR)

    fun sameDay(a: Long, b: Long): Boolean {
        val ca = java.util.Calendar.getInstance().apply { timeInMillis = a }
        val cb = java.util.Calendar.getInstance().apply { timeInMillis = b }
        return ca.get(java.util.Calendar.YEAR) == cb.get(java.util.Calendar.YEAR) && ca.get(java.util.Calendar.DAY_OF_YEAR) == cb.get(java.util.Calendar.DAY_OF_YEAR)
    }

    private fun isThisYear(millis: Long): Boolean {
        val c = java.util.Calendar.getInstance()
        val y = c.get(java.util.Calendar.YEAR)
        c.timeInMillis = millis
        return c.get(java.util.Calendar.YEAR) == y
    }

    fun size(context: Context, bytes: Long): String = android.text.format.Formatter.formatShortFileSize(context, bytes)
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) {
                Text(confirm, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Group picker used for corrections; lets the user make the choice sticky for the sender. */
@Composable
fun CategoryPickerDialog(current: Category?, onPick: (Category, Boolean) -> Unit, onDismiss: () -> Unit) {
    var always by remember { mutableStateOf(true) }
    val currentGroup = InboxGroup.of(current)
    // Orders, deliveries, trips and notices have no tab; they can still be moved there, to sit in All.
    val inOther = current != null && currentGroup == null && current != Category.SPAM
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.move_to)) },
        text = {
            Column {
                val choices = InboxGroup.entries.map { g -> Triple(CategoryUi.groupIcon(g), g.label, g.representative) to (g == currentGroup) } +
                    (Triple(Icons.Outlined.Inventory2, R.string.group_other, Category.UPDATES) to inOther)
                choices.forEach { (choice, selected) ->
                    val (icon, label, representative) = choice
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                            // Picking the tab it's already in keeps its kind (a card payment stays a payment in Money).
                            .clickable { onPick(if (selected && current != null) current else representative, always); onDismiss() }
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(14.dp))
                        Text(stringResource(label), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (selected) Text(stringResource(R.string.current), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row(Modifier.padding(top = 8.dp).clickable { always = !always }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = always, onCheckedChange = { always = it })
                    Text(stringResource(R.string.always_for_sender), style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** The Yarn app icon, drawn from the same vector layers as the launcher icon. */
@Composable
fun YarnLogo(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(size * 0.3f))
            .clearAndSetSemantics { },
    ) {
        // The adaptive-icon artwork is designed for a 108dp canvas with a 72dp safe zone; scale it to fill.
        val zoom = 1.5f
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(app.yarn.R.drawable.ic_launcher_background), null,
            modifier = Modifier.size(size),
            contentScale = ContentScale.Crop,
        )
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(app.yarn.R.drawable.ic_launcher_foreground), null,
            modifier = Modifier.size(size).graphicsLayer(scaleX = zoom, scaleY = zoom),
        )
    }
}

/** Roomy, readable pop-up menu used across the app. */
@Composable
fun YarnMenu(expanded: Boolean, onDismissRequest: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val dark = app.yarn.ui.theme.LocalDarkTheme.current
    androidx.compose.material3.DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = Modifier.widthIn(min = 240.dp),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
        containerColor = if (dark) Color(0xFF2B2C30) else Color.White,
        shadowElevation = 10.dp,
        content = content,
    )
}

@Composable
fun YarnMenuItem(text: String, icon: ImageVector?, onClick: () -> Unit, enabled: Boolean = true, destructive: Boolean = false) {
    val tint = if (destructive) androidx.compose.material3.MaterialTheme.colorScheme.error else androidx.compose.material3.MaterialTheme.colorScheme.onSurface
    androidx.compose.material3.DropdownMenuItem(
        text = { Text(text, style = androidx.compose.material3.MaterialTheme.typography.bodyLarge, color = if (enabled) tint else tint.copy(alpha = 0.38f)) },
        leadingIcon = icon?.let { { androidx.compose.material3.Icon(it, null, Modifier.size(22.dp), tint = if (enabled) tint.copy(alpha = 0.85f) else tint.copy(alpha = 0.38f)) } },
        onClick = onClick,
        enabled = enabled,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
        modifier = Modifier.heightIn(min = 52.dp),
    )
}

@Composable
fun YarnMenuDivider() = androidx.compose.material3.HorizontalDivider(
    Modifier.padding(vertical = 6.dp, horizontal = 16.dp),
    color = androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
)
