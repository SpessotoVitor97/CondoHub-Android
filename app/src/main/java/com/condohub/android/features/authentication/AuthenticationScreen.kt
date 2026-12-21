package com.condohub.android.features.authentication

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.condohub.android.BuildConfig
import com.condohub.android.R
import com.condohub.android.design.Card
import com.condohub.android.design.CondoTheme
import com.condohub.android.design.CondoTypography
import com.condohub.android.design.CornerRadius
import com.condohub.android.design.IconBadge
import com.condohub.android.design.PrimaryButton
import com.condohub.android.design.Spacing
import com.condohub.android.services.DependencyContainer
import kotlinx.coroutines.launch

@Composable
fun AuthenticationScreen(dependencies: DependencyContainer) {
    val flow = remember(dependencies) { AuthenticationFlow(dependencies.authService) }
    val state by flow.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    key(state.step) {
        val centered = state.step in setOf(AuthStep.WELCOME, AuthStep.NOTIFICATION_PERMISSION)
        AuthPage(centered) {
            when (state.step) {
                AuthStep.WELCOME -> Welcome(flow::start)
                AuthStep.SIGN_IN -> SignIn(state) { email, password ->
                    scope.launch { flow.signIn(email, password) }
                }
                AuthStep.NOTIFICATION_PERMISSION -> NotificationPermission(state) { request ->
                    scope.launch {
                        flow.finish(if (request) dependencies.notificationService::requestPermission else null)
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthPage(centered: Boolean, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md, if (centered) Alignment.CenterVertically else Alignment.Top),
        content = content,
    )
}

@Composable
private fun Welcome(onContinue: () -> Unit) {
    IconBadge(Icons.Default.Apartment, CondoTheme.colors.brandPrimary, size = 100.dp)
    AuthHeading("CondoHub", "Seu condomínio na palma da mão", prominent = true)
    Card(Modifier.fillMaxWidth()) {
        if (BuildConfig.DEBUG && BuildConfig.API_BASE_URL.trimEnd('/') == "http://10.0.2.2:8080") {
            Text("Conta demonstração disponível", style = CondoTypography.headline)
            Spacer(Modifier.height(Spacing.sm))
            Text("E-mail: resident@condohub.example", style = CondoTypography.subheadline)
            Text("Senha: CondoHubLocal123", style = CondoTypography.subheadline)
        } else {
            Text("Conta do condomínio", style = CondoTypography.headline)
            Spacer(Modifier.height(Spacing.sm))
            Text("Use a conta fornecida pela administração.", style = CondoTypography.subheadline)
        }
    }
    PrimaryButton("Começar", onContinue, Modifier.testTag("welcome.continue"))
}

@Composable
private fun SignIn(state: AuthenticationState, onSubmit: (String, String) -> Unit) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    AuthHeading("Bem-vindo de volta", "Entre para acessar seu condomínio")
    AuthField(email, { email = it }, "E-mail", "Digite seu e-mail", "signIn.email", KeyboardType.Email)
    AuthField(password, { password = it }, "Senha", "Digite sua senha", "signIn.password", KeyboardType.Password)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = {}, enabled = false) { Text("Esqueci minha senha", style = CondoTypography.caption1) }
    }
    AuthError(state.error)
    PrimaryButton("Entrar", { onSubmit(email, password) }, Modifier.testTag("signIn.submit"), isLoading = state.isLoading)
    Text(
        stringResource(R.string.admin_provisioned_accounts),
        style = CondoTypography.body, color = CondoTheme.colors.secondaryText, textAlign = TextAlign.Center,
    )
}

@Composable
private fun NotificationPermission(state: AuthenticationState, onComplete: (Boolean) -> Unit) {
    var awaitingPermission by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        awaitingPermission = false
        onComplete(true)
    }
    val isLoading = state.isLoading || awaitingPermission
    PermissionHeading(
        Icons.Default.Notifications, "Ative as notificações", "Receba alertas sobre encomendas, visitantes e avisos do condomínio",
    )
    PrimaryButton(
        "Ativar notificações",
        onClick = {
            if (!awaitingPermission) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    awaitingPermission = true
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    onComplete(true)
                }
            }
        },
        modifier = Modifier.testTag("notifications.enable"),
        isLoading = isLoading,
    )
    TextButton(onClick = { onComplete(false) }, modifier = Modifier.testTag("notifications.skip"), enabled = !isLoading) {
        Text("Agora não")
    }
}

@Composable
private fun PermissionHeading(icon: ImageVector, title: String, subtitle: String) {
    IconBadge(icon, CondoTheme.colors.brandPrimary, size = 88.dp)
    AuthHeading(title, subtitle)
}

@Composable
private fun AuthHeading(title: String, subtitle: String, prominent: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(title, style = if (prominent) CondoTypography.largeTitle else CondoTypography.title2, textAlign = TextAlign.Center)
        Text(subtitle, style = CondoTypography.body, color = CondoTheme.colors.secondaryText, textAlign = TextAlign.Center)
    }
}

@Composable
private fun AuthField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    tag: String,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    OutlinedTextField(
        value = value, onValueChange = onValueChange, modifier = Modifier.fillMaxWidth().testTag(tag),
        label = { Text(label) }, placeholder = { Text(placeholder) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = if (keyboardType == KeyboardType.Password) PasswordVisualTransformation() else VisualTransformation.None,
        shape = RoundedCornerShape(CornerRadius.sm),
    )
}

@Composable
private fun AuthError(error: String?) {
    if (error != null) {
        Text(error, Modifier.fillMaxWidth(), color = CondoTheme.colors.error, style = CondoTypography.footnote)
    }
}
