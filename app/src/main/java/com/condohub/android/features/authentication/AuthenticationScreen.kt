package com.condohub.android.features.authentication

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.condohub.android.BuildConfig
import com.condohub.android.design.Card
import com.condohub.android.design.CondoTheme
import com.condohub.android.design.CondoTypography
import com.condohub.android.design.CornerRadius
import com.condohub.android.design.IconBadge
import com.condohub.android.design.PrimaryButton
import com.condohub.android.design.SecondaryButton
import com.condohub.android.design.Spacing
import com.condohub.android.services.BiometricAuthentication
import com.condohub.android.services.DependencyContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AuthenticationScreen(dependencies: DependencyContainer) {
    val flow = remember(dependencies) { AuthenticationFlow(dependencies.authService) }
    val state by flow.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    key(state.step) {
        val centered = state.step in setOf(AuthStep.WELCOME, AuthStep.BIOMETRIC_SETUP, AuthStep.NOTIFICATION_PERMISSION)
        AuthPage(centered) {
            when (state.step) {
                AuthStep.WELCOME -> Welcome(flow::start)
                AuthStep.SIGN_IN -> SignIn(state, flow::showSignUp) { email, password ->
                    scope.launch { flow.signIn(email, password) }
                }
                AuthStep.SIGN_UP -> SignUp(state, flow::showSignIn) { name, email, phone, password, confirmation ->
                    scope.launch { flow.signUp(name, email, phone, password, confirmation) }
                }
                AuthStep.APARTMENT_IDENTIFICATION -> ApartmentIdentification(state) { building, number ->
                    scope.launch { flow.identifyApartment(building, number) }
                }
                AuthStep.PHONE_VERIFICATION -> PhoneVerification(state) { code ->
                    scope.launch { flow.verifyPhone(code) }
                }
                AuthStep.CREATE_PIN -> CreatePIN(state, flow::clearPinError) { pin, confirmation ->
                    scope.launch { flow.createPin(pin, confirmation) }
                }
                AuthStep.BIOMETRIC_SETUP -> BiometricSetup(state, flow::skipBiometrics) { activity ->
                    scope.launch {
                        flow.configureBiometrics {
                            BiometricAuthentication.authenticate(activity, "Configurar biometria", "Cancelar")
                        }
                    }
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
private fun SignIn(state: AuthenticationState, onSignUp: () -> Unit, onSubmit: (String, String) -> Unit) {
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
    AuthLink("Não tem uma conta?", "Criar conta", "signIn.signUp", !state.isLoading, onSignUp)
}

@Composable
private fun SignUp(
    state: AuthenticationState,
    onSignIn: () -> Unit,
    onSubmit: (String, String, String, String, String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    AuthHeading("Criar conta", "Cadastre-se para acessar seu condomínio")
    AuthField(name, { name = it }, "Nome completo", "Digite seu nome", "signUp.name")
    AuthField(email, { email = it }, "E-mail", "Digite seu e-mail", "signUp.email", KeyboardType.Email)
    AuthField(phone, { phone = it }, "Telefone", "Digite seu telefone", "signUp.phone", KeyboardType.Phone)
    AuthField(password, { password = it }, "Senha", "Digite sua senha", "signUp.password", KeyboardType.Password)
    AuthField(confirmation, { confirmation = it }, "Confirmar senha", "Confirme sua senha", "signUp.confirmation", KeyboardType.Password)
    AuthError(state.error)
    PrimaryButton(
        "Criar conta", { onSubmit(name, email, phone, password, confirmation) },
        Modifier.testTag("signUp.submit"), isLoading = state.isLoading,
    )
    AuthLink("Já tem uma conta?", "Entrar", "signUp.signIn", !state.isLoading, onSignIn)
}

@Composable
private fun ApartmentIdentification(state: AuthenticationState, onContinue: (String, String) -> Unit) {
    var building by rememberSaveable { mutableStateOf("") }
    var number by rememberSaveable { mutableStateOf("") }
    AuthHeading("Identifique seu apartamento", "Informe os dados do seu apartamento")
    AuthField(building, { building = it }, "Torre/Prédio", "Ex: Torre A", "apartmentIdentification.building")
    AuthField(number, { number = it }, "Número do apartamento", "Ex: 1204", "apartmentIdentification.number", KeyboardType.Number)
    AuthError(state.error)
    PrimaryButton(
        "Continuar", { onContinue(building, number) }, Modifier.testTag("apartmentIdentification.continue"),
        enabled = building.isNotBlank() && number.isNotBlank(), isLoading = state.isLoading,
    )
}

@Composable
private fun PhoneVerification(state: AuthenticationState, onVerify: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    var countdown by remember { mutableIntStateOf(60) }
    LaunchedEffect(countdown > 0) {
        while (countdown > 0) {
            delay(1_000)
            countdown--
        }
    }
    AuthHeading("Verifique seu telefone", "Enviamos um código para seu número")
    AuthField(code, { code = it.filter(Char::isDigit).take(6) }, "Código de verificação", "000000", "phoneVerification.code", KeyboardType.Number)
    if (countdown == 0) {
        TextButton(onClick = { countdown = 60 }, modifier = Modifier.testTag("phoneVerification.resend"), enabled = !state.isLoading) {
            Text("Reenviar código")
        }
    } else {
        Text("Reenviar em ${countdown}s", style = CondoTypography.caption1, color = CondoTheme.colors.secondaryText)
    }
    AuthError(state.error)
    PrimaryButton("Verificar", { onVerify(code) }, Modifier.testTag("phoneVerification.verify"), code.length == 6, state.isLoading)
}

@Composable
private fun CreatePIN(state: AuthenticationState, clearError: () -> Unit, onSubmit: (String, String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    val confirming = pin.length == 4
    AuthHeading(
        if (confirming) "Confirme seu PIN" else "Crie seu PIN",
        if (confirming) "Digite o PIN novamente" else "Digite um PIN de 4 dígitos",
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        repeat(4) { index ->
            Box(
                Modifier.size(48.dp).background(CondoTheme.colors.secondaryBackground, RoundedCornerShape(CornerRadius.md)),
                contentAlignment = Alignment.Center,
            ) {
                if (index < (if (confirming) confirmation else pin).length) {
                    Text("•", style = CondoTypography.title2)
                }
            }
        }
    }
    AuthError(state.error)
    if (state.isLoading) CircularProgressIndicator(Modifier.size(24.dp))
    fun enterDigit(digit: String) {
        clearError()
        if (pin.length < 4) {
            pin += digit
        } else {
            confirmation += digit
            if (confirmation.length == 4) {
                val firstEntry = pin
                val secondEntry = confirmation
                pin = ""
                confirmation = ""
                onSubmit(firstEntry, secondEntry)
            }
        }
    }
    repeat(3) { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            repeat(3) { column ->
                PinKey((row * 3 + column + 1).toString(), !state.isLoading, ::enterDigit)
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(64.dp))
        PinKey("0", !state.isLoading, ::enterDigit)
        IconButton(
            onClick = {
                clearError()
                when {
                    confirmation.isNotEmpty() -> confirmation = confirmation.dropLast(1)
                    else -> pin = pin.dropLast(1)
                }
            },
            modifier = Modifier.width(64.dp).testTag("createPIN.delete"),
            enabled = !state.isLoading,
        ) {
            Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Apagar dígito")
        }
    }
}

@Composable
private fun PinKey(digit: String, enabled: Boolean, onClick: (String) -> Unit) {
    FilledTonalButton(
        onClick = { onClick(digit) },
        modifier = Modifier.size(64.dp, 56.dp).testTag("createPIN.digit.$digit"),
        enabled = enabled,
        shape = RoundedCornerShape(CornerRadius.md),
        contentPadding = PaddingValues(0.dp),
    ) { Text(digit, style = CondoTypography.data) }
}

@Composable
private fun BiometricSetup(state: AuthenticationState, onSkip: () -> Unit, onEnable: (FragmentActivity) -> Unit) {
    val activity = LocalContext.current.findActivity() as? FragmentActivity
    val isAvailable = activity != null && BiometricAuthentication.isAvailable(activity)
    PermissionHeading(Icons.Default.Fingerprint, "Configure a biometria", "Use a biometria para acessar o app rapidamente")
    if (activity != null && isAvailable) {
        PrimaryButton("Configurar biometria", { onEnable(activity) }, Modifier.testTag("biometrics.enable"), isLoading = state.isLoading)
    } else {
        Text(
            "A biometria não está disponível neste dispositivo. Você pode continuar sem ativá-la.",
            style = CondoTypography.subheadline, color = CondoTheme.colors.secondaryText, textAlign = TextAlign.Center,
        )
    }
    AuthError(state.error)
    SecondaryButton("Agora não", onSkip, Modifier.testTag("biometrics.skip"), enabled = !state.isLoading)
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
private fun AuthLink(prompt: String, title: String, tag: String, enabled: Boolean, onClick: () -> Unit) {
    Text(prompt, style = CondoTypography.body, color = CondoTheme.colors.secondaryText, textAlign = TextAlign.Center)
    TextButton(onClick, Modifier.testTag(tag), enabled = enabled) { Text(title, style = CondoTypography.headline) }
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

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
