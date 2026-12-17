package com.kokouliss.shelfanything.feature.auth

import android.content.Context
import android.content.Intent
import androidx.activity.compose.LocalActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.os.LocaleListCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kokouliss.shelfanything.core.domain.model.Shelf
import com.kokouliss.shelfanything.core.domain.model.User
import com.kokouliss.shelfanything.core.ui.R as CoreR
import com.kokouliss.shelfanything.core.ui.component.AnyKindWordmark
import com.kokouliss.shelfanything.core.ui.component.AppIcon
import com.kokouliss.shelfanything.core.ui.component.AppIcons
import com.kokouliss.shelfanything.core.ui.component.BackButton
import com.kokouliss.shelfanything.core.ui.component.ChoiceRow
import com.kokouliss.shelfanything.core.ui.component.ConfirmDialog
import com.kokouliss.shelfanything.core.ui.component.SettingRow
import com.kokouliss.shelfanything.core.ui.component.SwitchRow
import com.kokouliss.shelfanything.core.ui.component.ShelfChecklist
import com.kokouliss.shelfanything.core.ui.component.TextInputDialog
import com.kokouliss.shelfanything.core.ui.component.label
import com.kokouliss.shelfanything.core.ui.component.pageWidth
import com.kokouliss.shelfanything.core.ui.settings.CoverSize
import com.kokouliss.shelfanything.core.ui.settings.animationsOff
import com.kokouliss.shelfanything.core.ui.settings.coverSize
import com.kokouliss.shelfanything.core.ui.settings.saveCoverSize
import com.kokouliss.shelfanything.core.ui.settings.saveAnimationsOff
import com.kokouliss.shelfanything.core.ui.theme.ShelfAnythingTheme
import java.io.File
import kotlinx.coroutines.launch

/**
 * Language tag to the language's own name, which is not translated. Keep in step with the
 * values-xx folders and with app/src/main/res/xml/locales_config.xml.
 */
private val Languages = listOf("en" to "English", "el" to "Ελληνικά")

/** The tag that means "follow the phone's language". */
private const val SYSTEM_LANGUAGE = ""

/** The choices under Appearance: an AppCompatDelegate night mode and its label. */
private val NightModes = listOf(
    AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM to R.string.feature_auth_same_as_phone,
    AppCompatDelegate.MODE_NIGHT_NO to R.string.feature_auth_appearance_light,
    AppCompatDelegate.MODE_NIGHT_YES to R.string.feature_auth_appearance_dark,
)

private fun CoverSize.label(): Int = when (this) {
    CoverSize.SMALL -> R.string.feature_auth_cover_small
    CoverSize.MEDIUM -> R.string.feature_auth_cover_medium
    CoverSize.LARGE -> R.string.feature_auth_cover_large
}

@Composable
internal fun SettingsRoute(onBack: () -> Unit, onOpenLogs: () -> Unit, onOpenHelp: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val user by viewModel.user.collectAsStateWithLifecycle()
    val enabledShelves by viewModel.enabledShelves.collectAsStateWithLifecycle()
    val itemCount by viewModel.itemCount.collectAsStateWithLifecycle()
    val deleteState by viewModel.deleteState.collectAsStateWithLifecycle()
    val verificationSent by viewModel.verificationSent.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    // Kept here as well: a choice that looks the same as before, such as Light on a light phone,
    // does not restart the activity.
    var nightMode by remember { mutableIntStateOf(AppCompatDelegate.getDefaultNightMode()) }
    var animationsOff by remember { mutableStateOf(animationsOff(context)) }
    var coverSize by remember { mutableStateOf(coverSize(context)) }
    val shelfNames = Shelf.entries.associateWith { stringResource(it.label()) }
    val exportTitle = stringResource(R.string.feature_auth_export_csv)
    val shareTitle = stringResource(R.string.feature_auth_share_library)
    SettingsScreen(
        user = user,
        enabledShelves = enabledShelves,
        itemCount = itemCount,
        // Not observed: choosing a language restarts the activity, which reads this again.
        languageTag = AppCompatDelegate.getApplicationLocales()[0]?.language ?: SYSTEM_LANGUAGE,
        nightMode = nightMode,
        onToggleShelf = viewModel::toggleShelf,
        onLanguageChange = { tag -> AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag)) },
        onNightModeChange = { mode ->
            nightMode = mode
            saveNightMode(context, mode)
        },
        animationsOff = animationsOff,
        onAnimationsOffChange = { off ->
            animationsOff = off
            saveAnimationsOff(context, off)
        },
        coverSize = coverSize,
        onCoverSizeChange = { size ->
            coverSize = size
            saveCoverSize(context, size)
        },
        onExport = { scope.launch { shareCsv(context, viewModel.exportCsv(), exportTitle) } },
        onShare = { scope.launch { shareText(context, viewModel.shareText { shelfNames.getValue(it) }, shareTitle) } },
        onSignOut = viewModel::signOut,
        deleteState = deleteState,
        onDeleteAccount = {
            scope.launch {
                // Google's account sheet stands in for "are you sure it is you": Firebase wants a
                // fresh sign-in before it deletes an account.
                val result = activity?.let { requestGoogleIdToken(it) }
                if (result != GoogleSignInResult.Cancelled) viewModel.deleteAccount((result as? GoogleSignInResult.Success)?.idToken)
            }
        },
        onDeleteWithPassword = viewModel::deleteAccountWithPassword,
        verificationSent = verificationSent,
        onSendVerification = viewModel::sendVerificationEmail,
        build = buildNumber(context),
        onOpenHelp = onOpenHelp,
        onShareApp = { shareApp(context) },
        onWriteToUs = { writeToUs(context) },
        onOpenPrivacy = { openPrivacy(context) },
        onOpenLogs = onOpenLogs,
        onBack = onBack,
    )
}

/** Hands the CSV to another app as a file, through the app's FileProvider (see the app manifest). */
private fun shareCsv(context: Context, csv: String, title: String) {
    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
    shareFile(context, File(dir, "shelf-anything.csv").apply { writeText(csv) }, "text/csv", title)
}

/** Hands [file] to the app the person picks. It must be under a folder named in app/src/main/res/xml/file_paths.xml. */
internal fun shareFile(context: Context, file: File, type: String, title: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, title))
}

private fun shareText(context: Context, text: String, title: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, title))
}

@Composable
internal fun SettingsScreen(
    user: User?,
    enabledShelves: Set<Shelf>,
    itemCount: Int,
    languageTag: String,
    nightMode: Int,
    onToggleShelf: (Shelf) -> Unit,
    onLanguageChange: (String) -> Unit,
    onNightModeChange: (Int) -> Unit,
    animationsOff: Boolean,
    onAnimationsOffChange: (Boolean) -> Unit,
    coverSize: CoverSize,
    onCoverSizeChange: (CoverSize) -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit,
    onSignOut: () -> Unit,
    deleteState: DeleteState,
    onDeleteAccount: () -> Unit,
    onDeleteWithPassword: (String) -> Unit,
    verificationSent: Boolean,
    onSendVerification: () -> Unit,
    build: Long,
    onOpenHelp: () -> Unit,
    onShareApp: () -> Unit,
    onWriteToUs: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenLogs: () -> Unit,
    onBack: () -> Unit,
) {
    val title = stringResource(R.string.feature_auth_settings_title)
    var showWhatsNew by rememberSaveable { mutableStateOf(false) }
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var askPassword by rememberSaveable { mutableStateOf(false) }
    val usesPassword = user?.usesPassword == true
    Scaffold(
        modifier = Modifier.semantics { paneTitle = title },
        topBar = { TopAppBar(title = { Text(title) }, navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        Column(Modifier.padding(padding).pageWidth().verticalScroll(rememberScrollState())) {
            ListItem(
                headlineContent = { Text(user?.name.orEmpty(), style = MaterialTheme.typography.titleLarge) },
                supportingContent = user?.email?.let { email -> { Text(email) } },
            )
            if (user != null && !user.emailVerified) {
                ListItem(
                    leadingContent = { AppIcon(AppIcons.Mail, null) },
                    headlineContent = { Text(stringResource(R.string.feature_auth_confirm_email)) },
                    supportingContent = {
                        Text(
                            if (verificationSent) stringResource(R.string.feature_auth_confirm_email_sent)
                            else stringResource(R.string.feature_auth_confirm_email_text, user.email.orEmpty()),
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    },
                    modifier = Modifier.clickable(enabled = !verificationSent, role = Role.Button, onClick = onSendVerification),
                )
            }
            HorizontalDivider()

            SectionTitle(stringResource(R.string.feature_auth_shelves))
            Text(
                stringResource(R.string.feature_auth_shelves_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            ShelfChecklist(enabledShelves, onToggleShelf)
            HorizontalDivider(Modifier.padding(top = 8.dp))

            // One row per choice, showing its value: the family's rule for Settings.
            SectionTitle(stringResource(R.string.feature_auth_look))
            ChoiceRow(
                title = stringResource(R.string.feature_auth_appearance),
                options = NightModes.map { (mode, label) -> mode to stringResource(label) },
                selected = nightMode,
                onSelect = onNightModeChange,
                hint = stringResource(R.string.feature_auth_appearance_hint),
            )
            ChoiceRow(
                title = stringResource(R.string.feature_auth_language),
                options = listOf(SYSTEM_LANGUAGE to stringResource(R.string.feature_auth_same_as_phone)) + Languages,
                selected = languageTag,
                onSelect = onLanguageChange,
            )
            ChoiceRow(
                title = stringResource(R.string.feature_auth_cover_size),
                options = CoverSize.entries.map { it to stringResource(it.label()) },
                selected = coverSize,
                onSelect = onCoverSizeChange,
                hint = stringResource(R.string.feature_auth_cover_size_hint),
            )
            SwitchRow(
                title = stringResource(R.string.feature_auth_animations),
                checked = !animationsOff,
                onCheckedChange = { onAnimationsOffChange(!it) },
                hint = stringResource(R.string.feature_auth_animations_hint),
            )
            HorizontalDivider(Modifier.padding(top = 8.dp))

            SectionTitle(stringResource(R.string.feature_auth_your_collection))
            val count = pluralStringResource(R.plurals.feature_auth_item_count, itemCount, itemCount)
            SettingRow(
                title = stringResource(R.string.feature_auth_share_library),
                hint = count,
                icon = AppIcons.Share,
                enabled = itemCount > 0,
                onClick = onShare,
            )
            SettingRow(
                title = stringResource(R.string.feature_auth_export_csv),
                hint = stringResource(R.string.feature_auth_export_csv_hint),
                icon = AppIcons.OpenInNew,
                enabled = itemCount > 0,
                onClick = onExport,
            )
            HorizontalDivider(Modifier.padding(top = 8.dp))

            SectionTitle(stringResource(R.string.feature_auth_about))
            SettingRow(
                title = stringResource(R.string.feature_auth_help),
                hint = stringResource(R.string.feature_auth_help_hint),
                icon = AppIcons.Help,
                onClick = onOpenHelp,
            )
            SettingRow(
                title = stringResource(R.string.feature_auth_share_app),
                hint = stringResource(R.string.feature_auth_share_app_hint),
                icon = AppIcons.Share,
                onClick = onShareApp,
            )
            SettingRow(
                title = stringResource(R.string.feature_auth_write_to_us),
                hint = stringResource(R.string.feature_auth_write_to_us_hint),
                icon = AppIcons.Mail,
                onClick = onWriteToUs,
            )
            SettingRow(
                title = stringResource(R.string.feature_auth_privacy),
                hint = stringResource(R.string.feature_auth_privacy_hint),
                icon = AppIcons.Policy,
                trailingIcon = AppIcons.OpenInNew,
                onClick = onOpenPrivacy,
            )
            // The first question when a change cannot be seen is which build the phone runs.
            SettingRow(
                title = stringResource(R.string.feature_auth_build, build),
                hint = stringResource(R.string.feature_auth_build_hint),
                icon = AppIcons.Info,
                onClick = { showWhatsNew = true },
            )
            HorizontalDivider(Modifier.padding(top = 8.dp))

            SectionTitle(stringResource(R.string.feature_auth_troubleshooting))
            ListItem(
                leadingContent = { AppIcon(AppIcons.BugReport, null) },
                headlineContent = { Text(stringResource(R.string.feature_auth_logs)) },
                supportingContent = { Text(stringResource(R.string.feature_auth_logs_hint)) },
                modifier = Modifier.clickable(role = Role.Button, onClick = onOpenLogs),
            )
            HorizontalDivider(Modifier.padding(top = 8.dp))

            ListItem(
                leadingContent = { AppIcon(AppIcons.Logout, null) },
                headlineContent = { Text(stringResource(R.string.feature_auth_sign_out)) },
                modifier = Modifier.clickable(role = Role.Button, onClick = { confirmSignOut = true }),
            )
            val deleting = deleteState == DeleteState.Deleting
            ListItem(
                leadingContent = { AppIcon(AppIcons.Delete, null, tint = MaterialTheme.colorScheme.error) },
                headlineContent = { Text(stringResource(R.string.feature_auth_delete_account), color = MaterialTheme.colorScheme.error) },
                supportingContent = if (deleteState == DeleteState.Failed) {
                    {
                        Text(
                            stringResource(
                                if (usesPassword) R.string.feature_auth_delete_account_failed_password
                                else R.string.feature_auth_delete_account_failed,
                            ),
                        )
                    }
                } else {
                    null
                },
                trailingContent = if (deleting) {
                    { CircularProgressIndicator(Modifier.size(24.dp)) }
                } else {
                    null
                },
                modifier = Modifier.clickable(enabled = !deleting, role = Role.Button, onClick = { confirmDelete = true }),
            )
            // The maker, said once to a screen reader: the wordmark alone would say only "AnyKind".
            val maker = stringResource(R.string.feature_auth_maker)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(vertical = 24.dp)
                    .clearAndSetSemantics { contentDescription = maker },
            ) {
                AnyKindWordmark()
                Text(
                    maker,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }

    if (showWhatsNew) WhatsNewDialog(onDismiss = { showWhatsNew = false })
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.feature_auth_delete_account),
            text = stringResource(
                if (usesPassword) R.string.feature_auth_delete_account_confirm_text_password
                else R.string.feature_auth_delete_account_confirm_text,
            ),
            confirmLabel = stringResource(CoreR.string.core_ui_delete),
            onConfirm = {
                confirmDelete = false
                // Firebase wants a fresh proof that it is them: their password, or Google's account sheet.
                if (usesPassword) askPassword = true else onDeleteAccount()
            },
            onDismiss = { confirmDelete = false },
        )
    }
    if (askPassword) {
        TextInputDialog(
            title = stringResource(R.string.feature_auth_confirm_its_you),
            label = stringResource(R.string.feature_auth_password),
            confirmLabel = stringResource(CoreR.string.core_ui_delete),
            onConfirm = { password ->
                askPassword = false
                onDeleteWithPassword(password)
            },
            onDismiss = { askPassword = false },
            maxLength = 128,
            isPassword = true,
        )
    }
    if (confirmSignOut) {
        ConfirmDialog(
            title = stringResource(R.string.feature_auth_sign_out),
            text = stringResource(R.string.feature_auth_sign_out_confirm_text),
            confirmLabel = stringResource(R.string.feature_auth_sign_out),
            onConfirm = {
                confirmSignOut = false
                onSignOut()
            },
            onDismiss = { confirmSignOut = false },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
            .semantics { heading() },
    )
}

@PreviewLightDark
@Composable
private fun SettingsScreenPreview() {
    ShelfAnythingTheme {
        SettingsScreen(
            user = User("u1", "Panos", "panos@example.com"),
            enabledShelves = Shelf.DEFAULT,
            itemCount = 12,
            languageTag = "el",
            nightMode = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
            onToggleShelf = {},
            onLanguageChange = {},
            onNightModeChange = {},
            animationsOff = false,
            onAnimationsOffChange = {},
            coverSize = CoverSize.MEDIUM,
            onCoverSizeChange = {},
            onExport = {},
            onShare = {},
            onSignOut = {},
            deleteState = DeleteState.Idle,
            onDeleteAccount = {},
            onDeleteWithPassword = {},
            verificationSent = false,
            onSendVerification = {},
            build = 12,
            onOpenHelp = {},
            onShareApp = {},
            onWriteToUs = {},
            onOpenPrivacy = {},
            onOpenLogs = {},
            onBack = {},
        )
    }
}
