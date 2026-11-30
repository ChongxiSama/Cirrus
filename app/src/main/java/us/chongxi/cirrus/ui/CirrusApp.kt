@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package us.chongxi.cirrus.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import us.chongxi.cirrus.R
import us.chongxi.cirrus.ui.theme.AppLanguage
import us.chongxi.cirrus.ui.theme.ThemeMode

@Composable
internal fun CirrusApp(
    model: CirrusViewModel,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val state by model.state.collectAsState()
    var showSignOut by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    var askedForNotifications by remember { mutableStateOf(false) }
    LaunchedEffect(state.transferActive) {
        val activity = context as? android.app.Activity
        if (state.transferActive > 0 && !askedForNotifications && activity != null &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askedForNotifications = true
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val diagnosticsCopied = stringResource(R.string.toast_diagnostics_copied)
    val copyDiagnostics = {
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        val report = "Cirrus native diagnostics (app $version)\nAndroid ${android.os.Build.VERSION.RELEASE} API ${android.os.Build.VERSION.SDK_INT}\n${model.diagnostics()}"
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Cirrus diagnostics", report))
        Toast.makeText(context, diagnosticsCopied, Toast.LENGTH_SHORT).show()
    }
    val slideSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    AnimatedContent(
        targetState = state.screen,
        transitionSpec = {
            // Shared axis X: sign-in -> verification -> files is a sequence, so each step slides in
            // from the end and a step back slides in from the start. Fade-through would be right for
            // switching between sibling destinations, which this app does not have.
            val direction = if (targetState.ordinal >= initialState.ordinal) 1 else -1
            (slideInHorizontally(slideSpec) { width -> direction * width / 10 } + fadeIn(effectsSpec))
                .togetherWith(
                    slideOutHorizontally(slideSpec) { width -> -direction * width / 10 } + fadeOut(effectsSpec),
                )
        },
        label = "screen",
    ) { screen ->
        when (screen) {
            Screen.LOGIN -> LoginScreen(state, model)
            Screen.VERIFY -> VerifyScreen(state, model)
            Screen.FILES -> CirrusHome(
                state = state,
                model = model,
                copyDiagnostics = copyDiagnostics,
                signOut = { showSignOut = true },
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange,
                language = language,
                onLanguageChange = onLanguageChange,
            )
        }
    }
    state.sharedUpload?.let { request ->
        AlertDialog(
            onDismissRequest = model::cancelSharedUpload,
            icon = { Icon(Icons.Rounded.Warning, null) },
            title = { Text(stringResource(R.string.shared_upload_title)) },
            text = {
                Text(
                    pluralStringResource(
                        R.plurals.shared_upload_message,
                        request.uris.size,
                        request.uris.size,
                        request.folderName,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = model::confirmSharedUpload) { Text(stringResource(R.string.action_upload)) }
            },
            dismissButton = {
                TextButton(onClick = model::cancelSharedUpload) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    if (showSignOut) AlertDialog(
        onDismissRequest = { showSignOut = false },
        icon = { Icon(Icons.Rounded.Warning, null) },
        title = { Text(stringResource(R.string.signout_title)) },
        text = { Text(stringResource(R.string.signout_message)) },
        confirmButton = {
            TextButton(
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                onClick = { showSignOut = false; model.signOut() },
            ) { Text(stringResource(R.string.signout_confirm)) }
        },
        dismissButton = { TextButton(onClick = { showSignOut = false }) { Text(stringResource(R.string.action_cancel)) } },
    )
    state.update?.let { update ->
        AlertDialog(
            onDismissRequest = model::dismissUpdate,
            title = { Text(stringResource(R.string.update_title, update.version)) },
            text = {
                Text(stringResource(R.string.update_message))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        model.dismissUpdate()
                        runCatching { uriHandler.openUri(update.url) }
                    },
                ) { Text(stringResource(R.string.update_view)) }
            },
            dismissButton = {
                TextButton(onClick = model::dismissUpdate) { Text(stringResource(R.string.update_later)) }
            },
        )
    }
}

@Composable
internal fun ErrorCard(
    message: String,
    onDismiss: () -> Unit,
    onRetry: (() -> Unit)? = null,
    onDiagnostics: (() -> Unit)? = null,
    onSignIn: (() -> Unit)? = null,
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)) {
            Text(message, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                onSignIn?.let { TextButton(onClick = it) { Text(stringResource(R.string.error_re_login)) } }
                onRetry?.let { TextButton(onClick = it) { Text(stringResource(R.string.action_retry)) } }
                onDiagnostics?.let { TextButton(onClick = it) { Text(stringResource(R.string.action_copy_diagnostics)) } }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
            }
        }
    }
}

@Composable
internal fun BrandMark(size: Int = 72) {
    Surface(
        shape = MaterialShapes.Clover4Leaf.toShape(),
        color = colorResource(R.color.cirrus_brand),
        modifier = Modifier.size(size.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Image(
                painter = painterResource(R.mipmap.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.size((size * 0.92f).dp),
            )
        }
    }
}

/**
 * Shown while the saved session is being restored. It repeats the platform splash (same
 * background colour and same cloud mark) so the hand-off from the system splash is a fade,
 * not a second, different splash screen.
 */
@Composable
private fun Splash() {
    Box(
        Modifier.fillMaxSize().background(colorResource(R.color.cirrus_splash_background)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.mipmap.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.size(140.dp),
        )
    }
}

@Composable
private fun LoginScreen(state: CirrusState, model: CirrusViewModel) {
    // A restored session used to pop from the splash to the form; fade between them instead. When
    // the session succeeds the outer screen transition already covers the change, so keep the
    // splash during the exit instead of flashing the form on the way out.
    val showForm = state.screen == Screen.LOGIN && !state.restoring
    Crossfade(targetState = showForm, animationSpec = tween(300), label = "restore") { ready ->
        if (ready) LoginForm(state, model) else Splash()
    }
}

@Composable
private fun LoginForm(state: CirrusState, model: CirrusViewModel) {
    var account by remember { mutableStateOf("") }
    // Intentionally not rememberSaveable: passwords must not enter saved instance state.
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    val busy = state.busy
    val colors = MaterialTheme.colorScheme
    val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    Box(
        Modifier.fillMaxSize()
            .background(colors.surface)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                BrandMark(64)
                Column {
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMediumEmphasized)
                    Text(stringResource(R.string.login_brand_tagline), style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.login_title), style = MaterialTheme.typography.titleLargeEmphasized)
            Text(
                stringResource(R.string.login_description),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
            )
            OutlinedTextField(
                account, { account = it }, label = { Text(stringResource(R.string.login_account_label)) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.EmailAddress },
            )
            OutlinedTextField(
                password, { password = it }, label = { Text(stringResource(R.string.login_password_label)) }, singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            if (showPassword) CirrusIcons.VisibilityOff else CirrusIcons.Visibility,
                            stringResource(if (showPassword) R.string.login_hide_password else R.string.login_show_password),
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.Password },
            )
            AnimatedContent(
                targetState = state.error,
                transitionSpec = { fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec) },
                label = "loginError",
            ) { message ->
                if (message != null) ErrorCard(message, onDismiss = { model.dismissError() })
            }
            Button(
                // The password stays in the field: clearing it on submit meant a single typo forced
                // the whole password to be retyped. Only the char array handed to the model is wiped.
                onClick = { model.signIn(account, password.toCharArray()) },
                enabled = !busy && account.isNotBlank() && password.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                if (busy) {
                    LoadingIndicator(Modifier.size(22.dp), color = colors.onPrimary)
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(if (busy) R.string.login_submitting else R.string.login_submit))
            }
            Text(
                stringResource(R.string.login_footnote),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.login_unofficial),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun VerifyScreen(state: CirrusState, model: CirrusViewModel) {
    var code by remember { mutableStateOf("") }
    var methodsOpen by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val waitingForDevice = state.requestingDeviceCode
    val securityKey = state.challenge?.securityKeyRequired == true
    val hasAlternatives = state.challenge?.hasTrustedDevices == true || !state.challenge?.phones.isNullOrEmpty()
    val canEnter = !state.codeVerified && (!state.busy || waitingForDevice)
    val statusText = when {
        state.codeVerified -> stringResource(R.string.verify_status_verified)
        state.smsSent -> stringResource(R.string.verify_status_sms)
        state.devicePromptSent -> stringResource(R.string.verify_status_device)
        waitingForDevice -> stringResource(R.string.verify_status_connecting)
        state.busy -> state.status
        else -> stringResource(if (hasAlternatives) R.string.verify_status_idle else R.string.verify_status_code_only)
    }

    // The sixth digit submits on its own; the code stays put if Apple rejects it so the user can
    // correct one digit instead of retyping all six.
    LaunchedEffect(code) {
        if (code.length == 6 && !state.busy && !state.codeVerified) model.verify(code)
    }
    LaunchedEffect(state.codeVerified) {
        if (state.codeVerified) code = ""
    }

    Box(
        Modifier.fillMaxSize()
            .background(colors.surface)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = model::signOut, enabled = !state.busy) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back))
                }
                Spacer(Modifier.width(4.dp))
                BrandMark(48)
                Spacer(Modifier.width(14.dp))
                Text(stringResource(R.string.verify_title), style = MaterialTheme.typography.headlineSmallEmphasized)
            }
            if (securityKey) {
                Text(stringResource(R.string.verify_security_key_unavailable), color = colors.onSurfaceVariant)
                FilledTonalButton(onClick = model::signOut, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.verify_back_to_login))
                }
            } else {
                AnimatedContent(
                    targetState = statusText,
                    transitionSpec = { fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec) },
                    label = "verifyStatus",
                ) { text ->
                    Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                CodeInput(code, enabled = canEnter, onValueChange = { code = it })
                AnimatedContent(
                    targetState = state.error,
                    transitionSpec = { fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec) },
                    label = "verifyError",
                ) { message ->
                    if (message != null) ErrorCard(message, onDismiss = { model.dismissError() })
                }
                Button(
                    onClick = { model.verify(code) },
                    enabled = !state.busy && (state.codeVerified || code.length == 6),
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                ) {
                    if (state.busy) {
                        LoadingIndicator(Modifier.size(22.dp), color = colors.onPrimary)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(stringResource(if (state.codeVerified) R.string.verify_continue else R.string.verify_submit))
                }
                if (!state.codeVerified && hasAlternatives) {
                    TextButton(onClick = { methodsOpen = true }, enabled = !state.busy) {
                        Text(stringResource(R.string.verify_other_methods))
                    }
                }
            }
        }
    }

    if (methodsOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { methodsOpen = false }, sheetState = sheetState) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(stringResource(R.string.verify_methods_title), style = MaterialTheme.typography.titleLargeEmphasized)
                Spacer(Modifier.height(8.dp))
                if (state.challenge?.hasTrustedDevices == true) {
                    ListItem(
                        headlineContent = {
                            Text(stringResource(if (state.devicePromptSent) R.string.verify_resend_device else R.string.verify_send_device))
                        },
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.medium)
                            .combinedClickable(enabled = !state.busy, onClick = {
                                methodsOpen = false
                                code = ""
                                model.requestDeviceCode()
                            }, onLongClick = {}),
                    )
                }
                state.challenge?.phones?.forEachIndexed { index, phone ->
                    ListItem(
                        headlineContent = {
                            Text(
                                stringResource(
                                    R.string.verify_send_sms,
                                    phone.label.ifBlank { stringResource(R.string.verify_trusted_phone, index + 1) },
                                ),
                            )
                        },
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.medium)
                            .combinedClickable(enabled = !state.busy, onClick = {
                                methodsOpen = false
                                code = ""
                                model.sendSms(phone)
                            }, onLongClick = {}),
                    )
                }
            }
        }
    }
}

/**
 * Six-cell code entry. A transparent text field sits on top of the cells, so the system keyboard
 * and SMS autofill drive the visual cells instead of a plain, hard-to-read input box.
 */
@Composable
private fun CodeInput(value: String, enabled: Boolean, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    val codeLabel = stringResource(R.string.verify_code_label)
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            repeat(6) { index ->
                val digit = value.getOrNull(index)?.toString().orEmpty()
                val filled = digit.isNotEmpty()
                val container by animateColorAsState(
                    if (filled) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                    tween(180),
                    label = "codeCell",
                )
                val contentColor by animateColorAsState(
                    if (filled) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    tween(180),
                    label = "codeCellContent",
                )
                val digitScale by animateFloatAsState(if (filled) 1f else 0.8f, tween(180), label = "codeDigit")
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = container,
                    contentColor = contentColor,
                    modifier = Modifier.weight(1f).height(60.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(digit, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.scale(digitScale))
                    }
                }
            }
        }
        BasicTextField(
            value = value,
            onValueChange = { onValueChange(it.filter(Char::isDigit).take(6)) },
            enabled = enabled,
            singleLine = true,
            cursorBrush = SolidColor(Color.Transparent),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            modifier = Modifier.matchParentSize().alpha(0f).focusRequester(focus)
                .semantics {
                    contentType = ContentType.SmsOtpCode
                    contentDescription = codeLabel
                },
        )
    }
}
