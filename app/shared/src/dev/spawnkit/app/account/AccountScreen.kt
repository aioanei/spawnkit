package dev.spawnkit.app.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.spawnkit.app.editor.StudioIcon
import dev.spawnkit.app.editor.ToolIcon
import dev.spawnkit.app.ui.Button
import dev.spawnkit.app.ui.OutlinedButton
import dev.spawnkit.app.ui.TextButton
import dev.spawnkit.app.ui.WarningText

/** What the signed-out screen offers: one form at a time, with the other two as plain choices below it. */
private enum class AccountMode(
    val title: String,
) {
    SignIn("Sign in"),
    Create("Create your account"),
    Reset("Reset your password"),
}

/** Why the account screen was opened, so the creator can return to the requested task. */
enum class AccountIntent(
    internal val explanation: String? = null,
    internal val next: String? = null,
) {
    SignIn,
    SignUp,
    SaveProject(
        "Sign in to save this game to your account and open it on another device. Your edits stay open here.",
        "Save to my account",
    ),
    OpenProject(
        "Sign in to see the games saved to your account. Your current game stays open until you choose another one.",
        "Browse my games",
    ),
    Generate("Sign in to send your prompt to SpawnKit AI when your server offers it. Your project stays open here."),
    Release("Sign in to create an Arcade release you can update or unpublish from your account.", "Open Release Manager"),
    Wizard("Sign in to build your game with SpawnKit AI. Your choices are kept.", "Back to my game choices"),
}

/**
 * Project → Account (C11b; grayscale sign-in, 2026-12-01). Signed out, it shows one form at a time: sign in with
 * email and password, with "Forgot password?" and "Create an account" as plain choices below. A built-in server needs
 * no address; only a build without one asks for it. Signed in, it shows who is signed in with Sign out and Delete
 * account. Full screen on phones; a centred column on wider screens.
 */
@Composable
fun AccountScreen(
    accounts: AccountState,
    storageWhere: String,
    intent: AccountIntent = AccountIntent.SignIn,
    onContinue: (() -> Unit)? = null,
    backLabel: String = "Back to editor",
    close: () -> Unit,
) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().testTag("account-screen"), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier
                        .widthIn(max = 440.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TextButton(close, Modifier.testTag("account-back"), contentPadding = PaddingValues(start = 4.dp, end = 12.dp)) {
                        StudioIcon(ToolIcon.ChevronLeft)
                        Spacer(Modifier.width(4.dp))
                        Text(backLabel)
                    }
                    if (accounts.account != null) {
                        Heading("Your account")
                        SignedIn(accounts)
                        if (onContinue != null && intent.next != null) {
                            Button(onContinue, Modifier.fillMaxWidth().testTag("account-continue"), enabled = !accounts.busy) {
                                Text(intent.next)
                            }
                        }
                    } else {
                        SignedOut(accounts, intent)
                    }
                    if (accounts.busy) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(
                                Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onBackground,
                                strokeWidth = 2.dp,
                            )
                            Text("Talking to the server…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    accounts.notice?.let { Notice(it) }
                    Text(
                        "Your session is kept in $storageWhere. It never goes into your games, exports or the assistant.",
                        Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        Modifier.padding(top = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.SemiBold,
    )
}

/** The last outcome, on a panel with an outline; announced politely when it changes. */
@Composable
private fun Notice(message: String) {
    val shape = MaterialTheme.shapes.small
    Text(
        message,
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, shape)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("account-notice")
            .semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun SignedIn(accounts: AccountState) {
    val account = accounts.account ?: return
    var deleting by remember { mutableStateOf(false) }
    val shape = MaterialTheme.shapes.small
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, shape)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("Signed in as ${account.displayName}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        account.email?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        accounts.status?.let {
            Text(it.ai, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!accounts.fixedServer) {
            Text(
                "Server: ${accounts.server.orEmpty()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(
            accounts::signOut,
            Modifier.padding(top = 8.dp).fillMaxWidth().testTag("account-sign-out"),
            enabled = !accounts.busy,
        ) { Text("Sign out") }
    }
    TextButton({ deleting = true }, Modifier.testTag("account-delete"), enabled = !accounts.busy) { Text("Delete account") }
    // Deleting is permanent, so it always asks first.
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete your account?") },
            text = {
                Text(
                    "This deletes your account and signs you out everywhere. Games you published stay playable, but you can no longer change them.",
                )
            },
            confirmButton = {
                Button(
                    {
                        deleting = false
                        accounts.deleteAccount()
                    },
                    Modifier.testTag("account-delete-yes"),
                ) { Text("Delete") }
            },
            dismissButton = { TextButton({ deleting = false }, Modifier.testTag("account-delete-no")) { Text("Keep my account") } },
        )
    }
}

@Composable
private fun SignedOut(
    accounts: AccountState,
    intent: AccountIntent,
) {
    var mode by remember(intent) { mutableStateOf(if (intent == AccountIntent.SignUp) AccountMode.Create else AccountMode.SignIn) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    val idle = !accounts.busy
    Heading(mode.title)
    Text(
        intent.explanation ?: "Save games to your account, publish them to the Arcade and use SpawnKit AI.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (accounts.fixedServer) {
        LaunchedEffect(accounts) { accounts.loadStatus() }
        if (accounts.status?.emailSignIn == false) {
            WarningText(
                "This server can't send email right now, so creating an account or resetting a password won't work.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    } else {
        ServerField(accounts, idle)
    }
    val emailField = @Composable {
        OutlinedTextField(
            email,
            { email = it },
            Modifier.fillMaxWidth().testTag("account-email"),
            label = { Text("Email") },
            singleLine = true,
            enabled = idle,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        )
    }
    when (mode) {
        AccountMode.SignIn -> {
            emailField()
            PasswordField(password, { password = it }, "Password", "account-password", idle) { accounts.signIn(email, password) }
            Button({ accounts.signIn(email, password) }, Modifier.fillMaxWidth().testTag("account-sign-in"), enabled = idle) {
                Text("Sign in")
            }
            TextButton({ mode = AccountMode.Reset }, Modifier.testTag("account-tab-reset")) { Text("Forgot password?") }
            Rule()
            Text("New to SpawnKit?", color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton({ mode = AccountMode.Create }, Modifier.fillMaxWidth().testTag("account-tab-create")) {
                Text("Create an account")
            }
        }

        AccountMode.Create -> {
            if (accounts.awaitingCode == null) {
                OutlinedTextField(
                    name,
                    { name = it },
                    Modifier.fillMaxWidth().testTag("account-name"),
                    label = { Text("Your name in the Arcade") },
                    singleLine = true,
                    enabled = idle,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                emailField()
                PasswordField(password, { password = it }, "Password (at least 10 characters)", "account-password", idle) {
                    accounts.register(email, password, name)
                }
                Button(
                    { accounts.register(email, password, name) },
                    Modifier.fillMaxWidth().testTag("account-create"),
                    enabled = idle,
                ) { Text("Create account") }
            } else {
                CodeField(code, { code = it }, idle)
                Button({ accounts.verify(code) }, Modifier.fillMaxWidth().testTag("account-verify"), enabled = idle) { Text("Confirm") }
            }
            BackToSignIn("Already have an account?") { mode = AccountMode.SignIn }
        }

        AccountMode.Reset -> {
            if (accounts.awaitingReset == null) {
                emailField()
                Button({ accounts.requestReset(email) }, Modifier.fillMaxWidth().testTag("account-send-code"), enabled = idle) {
                    Text("Email me a code")
                }
            } else {
                CodeField(code, { code = it }, idle)
                PasswordField(password, { password = it }, "New password", "account-new-password", idle) {
                    accounts.reset(code, password)
                }
                Button({ accounts.reset(code, password) }, Modifier.fillMaxWidth().testTag("account-set-password"), enabled = idle) {
                    Text("Set password and sign in")
                }
            }
            BackToSignIn("Remembered it?") { mode = AccountMode.SignIn }
        }
    }
}

/** A straight divider between the form and the other choices. */
@Composable
private fun Rule() {
    Box(
        Modifier
            .padding(vertical = 4.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

@Composable
private fun BackToSignIn(
    question: String,
    onClick: () -> Unit,
) {
    Rule()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(question, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick, Modifier.testTag("account-tab-sign-in")) { Text("Sign in") }
    }
}

/** Only for builds without a built-in server, such as a self-hosted web Studio: where the account lives. */
@Composable
private fun ServerField(
    accounts: AccountState,
    idle: Boolean,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            accounts.address,
            { accounts.address = it },
            Modifier.weight(1f).testTag("account-address"),
            label = { Text("Server address") },
            placeholder = { Text("https://arcade.example.org") },
            singleLine = true,
            enabled = idle,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        OutlinedButton(accounts::checkServer, Modifier.testTag("account-check"), enabled = idle) { Text("Check") }
    }
    accounts.status?.let { status ->
        Text(
            (if (status.emailSignIn) "Email sign-in is available. " else "This server cannot send email, so email sign-in is off. ") +
                status.ai,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A password with Show / Hide, so the creator can check what they typed; [onDone] submits from the keyboard. */
@Composable
private fun PasswordField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    tag: String,
    enabled: Boolean,
    onDone: () -> Unit,
) {
    var shown by remember { mutableStateOf(false) }
    OutlinedTextField(
        value,
        onChange,
        Modifier.fillMaxWidth().testTag(tag),
        label = { Text(label) },
        singleLine = true,
        enabled = enabled,
        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        trailingIcon = {
            TextButton(
                { shown = !shown },
                Modifier.semantics { contentDescription = if (shown) "Hide password" else "Show password" },
            ) { Text(if (shown) "Hide" else "Show") }
        },
    )
}

@Composable
private fun CodeField(
    value: String,
    onChange: (String) -> Unit,
    enabled: Boolean,
) {
    OutlinedTextField(
        value,
        onChange,
        Modifier.fillMaxWidth().testTag("account-code"),
        label = { Text("6-digit code from the email") },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
    )
}
