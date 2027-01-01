package br.com.edson.wifilimit.staging

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import br.com.edson.wifilimit.R
import br.com.edson.wifilimit.BuildConfig
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import br.com.edson.wifilimit.router.RouterActivity
import br.com.edson.wifilimit.router.RouterScope
import br.com.edson.wifilimit.domain.WeeklySchedule
import br.com.edson.wifilimit.family.*
import br.com.edson.wifilimit.monitor.NetworkReader
import br.com.edson.wifilimit.monitor.QuotaRuntime
import br.com.edson.wifilimit.monitor.WifiUsageService
import br.com.edson.wifilimit.security.ParentPinStore
import br.com.edson.wifilimit.security.PinResult
import br.com.edson.wifilimit.security.PinPolicy
import br.com.edson.wifilimit.security.StagingStopAuthorization
import br.com.edson.wifilimit.ui.dashboard.ParentPinDialog
import br.com.edson.wifilimit.ui.dashboard.PinPrompt
import br.com.edson.wifilimit.ui.dashboard.PinPromptMode
import br.com.edson.wifilimit.ui.components.PureToggle
import br.com.edson.wifilimit.ui.components.PureActionButton
import br.com.edson.wifilimit.ui.theme.WiFiLimitTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URI
import java.time.Instant
import java.util.UUID

private fun legacyRouterHttpAllowed(gateway: String?): Boolean =
    gateway != null && RouterScope.supportsCandidate(gateway,
        android.security.NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(gateway))

private const val LAB_NOTICE = "Ambiente fechado: use apenas dados fictícios."

/** Volatile identity only, issued to consenting adult testers outside the APK. */
private fun freshFor(last: Instant?, now: Instant) = last?.let { !now.isBefore(it) && now.epochSecond - it.epochSecond <= 120 } == true

private enum class EntryMode { CHOOSE, FAMILY, ROUTER }

private object LabIdentity {
    var client: FamilyClient? = null
    var role: FamilyRole? = null
    @Volatile var commercialSession:CommercialFamilySession?=null
    @Volatile var commercialActivation:UUID?=null
    @Synchronized fun updateCommercial(activation:UUID,session:CommercialFamilySession):Boolean {
        val before=commercialSession?:return false
        if(commercialActivation!=activation||before.role!=session.role)return false
        if(before.tokenForServer()!=session.tokenForServer()||before.expiresAt!=session.expiresAt||
            before.pendingParentApproval!=session.pendingParentApproval)commercialSession=session
        return true
    }
    @Synchronized fun clear() { commercialActivation=null;client = null; role = null; commercialSession=null }
}

class StagingActivity : ComponentActivity() {
    private val commercialOrigin by lazy {
        BuildConfig.FAMILY_COMMERCIAL_ORIGIN.takeIf { it.isNotBlank() }?.let { URI(it) }
    }
    private val commercialApi by lazy { commercialOrigin?.let { CommercialAuthClient(HttpsCommercialAuthTransport(it)) } }
    private val commercialGoogle by lazy { commercialApi?.let { CommercialGoogleSignIn(it,BuildConfig.FAMILY_GOOGLE_WEB_CLIENT_ID) } }
    private val commercialVault by lazy { commercialOrigin?.let { CommercialSessionVault(this,it) } }
    private val safeLifecycle by lazy {
        if(!BuildConfig.FAMILY_SAFE_SESSION)null else commercialOrigin?.let { address ->
            val api=requireNotNull(commercialApi)
            CommercialSessionLifecycle(requireNotNull(commercialVault),EncryptedRenewalJournal(applicationContext,address),
                api.safeRenewalTransport(),api::logoutToken,deletionTransport=api.accountDeletionTransport())
        }
    }
    private val commercialGate by lazy { CommercialParentAccess(this) }
    private fun protectScreenForRelease() {
        if (BuildConfig.QA_ALL_SCREEN_CAPTURE) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        protectScreenForRelease() // test tokens/invitations
        QuotaRuntime.initialize(this)
        // An optional dedicated commercial build never reuses closed lab identities.
        check(BuildConfig.FAMILY_STAGING || (commercialOrigin!=null && safeLifecycle!=null))
        val activeDevice=BuildConfig.FAMILY_SAFE_SESSION&&LabIdentity.role==FamilyRole.DEVICE&&
            (QuotaRuntime.state.value.running||QuotaRuntime.state.value.pending)
        if(commercialOrigin!=null && !activeDevice) LabIdentity.clear()
        val appearance = getSharedPreferences("staging_appearance", MODE_PRIVATE)
        setContent {
            var dark by remember { mutableStateOf(appearance.getBoolean("dark", true)) }
            val lightSystemBars=!dark
            SideEffect {
                // Legacy Android draws these bars outside Compose. Match the
                // approved palette before selecting the contrasting icon color.
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT < 35) {
                    window.statusBarColor = if (dark) 0xFF030406.toInt() else 0xFFF8F9FC.toInt()
                    window.navigationBarColor = if (dark) 0xFF030406.toInt() else 0xFFF8F9FC.toInt()
                }
                WindowCompat.getInsetsController(window,window.decorView).isAppearanceLightStatusBars=lightSystemBars
                WindowCompat.getInsetsController(window,window.decorView).isAppearanceLightNavigationBars=lightSystemBars
            }
            WiFiLimitTheme(dark) {
                Surface(Modifier.fillMaxSize()) {
                    LabScreen(dark) {
                        dark = !dark
                        appearance.edit().putBoolean("dark", dark).apply()
                    }
                }
            }
        }
    }

    @Composable
    private fun LabScreen(dark: Boolean, toggleTheme: () -> Unit) {
        var role by remember { mutableStateOf(LabIdentity.role) }
        // Save only the destination. A recreated activity must still pass the parent gate.
        var resumeFamily by rememberSaveable { mutableStateOf(false) }
        var entryMode by remember { mutableStateOf(if (role == FamilyRole.DEVICE || resumeFamily) EntryMode.FAMILY else EntryMode.CHOOSE) }
        SideEffect { resumeFamily = commercialOrigin != null && role != FamilyRole.DEVICE && entryMode == EntryMode.FAMILY }
        var gateway by remember { mutableStateOf<String?>(null) }
        var routerNotice by remember { mutableStateOf<String?>(null) }
        // Laboratory-only, deliberate opt-in. Never persist or mirror family secrets.
        var mirrorTest by remember { mutableStateOf(false) }
        var claimPending by remember { mutableStateOf(false) }
        var editLink by remember { mutableStateOf<UUID?>(null) }
        var profileDialog by remember { mutableStateOf(false) }
        var manageFamilyDialog by remember { mutableStateOf(false) }
        var token by remember { mutableStateOf("") }
        var tokenFocused by remember { mutableStateOf(false) }
        var consent by remember { mutableStateOf(false) }
        var testDataDialog by remember { mutableStateOf(false) }
        var pairingConsent by remember { mutableStateOf(false) }
        var code by remember { mutableStateOf("") }
        var codeFocused by remember { mutableStateOf(false) }
        var scanningInvite by remember { mutableStateOf(false) }
        var ticket by remember { mutableStateOf<PairingTicket?>(null) }
        var inviteProfileId by remember { mutableStateOf<UUID?>(null) }
        // The chosen profile belongs to this specific invite, not the current tab.
        var ticketProfileId by remember { mutableStateOf<UUID?>(null) }
        var children by remember { mutableStateOf(emptyList<ChildProfile>()) }
        var links by remember { mutableStateOf(emptyList<LinkedDevice>()) }
        var selectedChild by remember { mutableStateOf<UUID?>(null) }
        var selectedLink by remember { mutableStateOf<UUID?>(null) }
        var busy by remember { mutableStateOf(false) }
        val recoveryPins = remember { ParentPinStore(this@StagingActivity) }
        var recoveryPrompt by remember { mutableStateOf<PinPrompt?>(null) }
        var recoveryLink by remember { mutableStateOf<UUID?>(null) }
        // Opt-in previews extend to family screens only while no secret is present
        // or being entered. Read these values in composition so flags follow state.
        val canMirror=BuildConfig.FAMILY_STAGING && mirrorTest && commercialOrigin==null && token.isEmpty() && code.isEmpty() && !scanningInvite &&
            ticket==null && !tokenFocused && !codeFocused && recoveryPrompt==null && !(role==null && busy)
        // Keep only the chosen root across verification. Never restore a profile or invitation.
        var rootPage by rememberSaveable { mutableStateOf(FamilyPage.PEOPLE) }
        var page by remember(role) { mutableStateOf(rootPage) }
        var profileId by remember(role) { mutableStateOf<UUID?>(null) }
        var detailId by remember(role) { mutableStateOf<UUID?>(null) }
        var rename by remember(role) { mutableStateOf<ChildProfile?>(null) }
        var routerOrigin by remember { mutableStateOf(EntryMode.CHOOSE) }
        BackHandler(enabled = role != FamilyRole.DEVICE && entryMode != EntryMode.CHOOSE) {
            if (!busy) {
                if (role==null) { token=""; tokenFocused=false; consent=false; testDataDialog=false }
                if (role == FamilyRole.PARENT && entryMode == EntryMode.FAMILY && page != rootPage) {
                    page = when (page) {
                        FamilyPage.SCHEDULE -> FamilyPage.DETAIL
                        FamilyPage.DETAIL, FamilyPage.INVITE -> if (profileId != null) FamilyPage.PROFILE else rootPage
                        else -> rootPage
                    }
                } else entryMode = if (role == FamilyRole.PARENT && entryMode == EntryMode.ROUTER) routerOrigin else EntryMode.CHOOSE
            }
        }
        var notice by remember { mutableStateOf(if(BuildConfig.FAMILY_STAGING) LAB_NOTICE else "") }
        LaunchedEffect(page, entryMode) {
            if (page != FamilyPage.INVITE && notice == "Convite revogado.") notice = ""
        }
        var startLink by remember { mutableStateOf<UUID?>(null) }
        var lastRefresh by remember { mutableStateOf<Instant?>(null) }
        var now by remember { mutableStateOf(Instant.now()) }
        val monitor by QuotaRuntime.state.collectAsStateWithLifecycle()
        val scope = rememberCoroutineScope()
        // Lock the commercial parent only after time away; no repeated PIN
        // prompts for routine actions within the same foreground session.
        DisposableEffect(lifecycle) {
            var pausedAt=0L
            val observer=androidx.lifecycle.LifecycleEventObserver { _,event ->
                if(event==Lifecycle.Event.ON_STOP) {
                    pausedAt=android.os.SystemClock.elapsedRealtime()
                    recoveryPrompt=null; recoveryLink=null
                }
                if(event==Lifecycle.Event.ON_START && commercialOrigin!=null && role==FamilyRole.PARENT &&
                    pausedAt!=0L && android.os.SystemClock.elapsedRealtime()-pausedAt>=30_000L) {
                    commercialGate.lock()
                    LabIdentity.clear()
                    token="";tokenFocused=false;ticket=null;ticketProfileId=null;inviteProfileId=null;code="";codeFocused=false
                    children=emptyList();links=emptyList()
                    profileDialog=false;manageFamilyDialog=false;editLink=null;selectedLink=null;selectedChild=null
                    if (entryMode != EntryMode.FAMILY) rootPage = FamilyPage.PEOPLE
                    role=null;entryMode=EntryMode.FAMILY
                }
            }
            lifecycle.addObserver(observer)
            onDispose {lifecycle.removeObserver(observer)}
        }
        fun api(block: suspend () -> Unit) {
            if (busy) return
            busy = true
            scope.launch {
                try { block() }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: FamilyApiException) {
                    lastRefresh = null
                    notice = when (e.httpStatus) {
                        401 -> "Sessão inválida ou expirada. Entre novamente."
                        409 -> "Operação não confirmada. Atualize os dados antes de tentar novamente."
                        403, 404 -> "Operação não confirmada. Verifique se o convite ainda está válido."
                        429 -> "Muitas tentativas. Aguarde e tente novamente."
                        else -> "Sem confirmação do servidor. Verifique a conexão e tente novamente."
                    }
                } catch (_: Exception) {
                    lastRefresh = null
                    notice = "Operação não confirmada. Verifique a conexão e tente novamente."
                } finally { busy = false }
            }
        }
        suspend fun refresh() {
            val client = requireNotNull(LabIdentity.client)
            val expectedRole = requireNotNull(LabIdentity.role)
            val result = withContext(Dispatchers.IO) {
                (if (expectedRole == FamilyRole.PARENT) client.children() else emptyList()) to client.links()
            }
            if (LabIdentity.client !== client || LabIdentity.role != expectedRole) return
            require(result.second.all { it.role == expectedRole })
            children = result.first
            links = result.second
            if (links.isNotEmpty()) claimPending = false
            now = Instant.now()
            lastRefresh = now
        }
        suspend fun command(success: String, action: (FamilyClient) -> Unit) {
            val client = requireNotNull(LabIdentity.client)
            withContext(Dispatchers.IO) { action(client) }
            notice = success
            refresh()
        }
        suspend fun updatePolicy(device: LinkedDevice, minutes: Int, pause: Boolean,
                                 schedule: WeeklySchedule = device.policy?.schedule ?: WeeklySchedule()): Boolean {
            val client = LabIdentity.client ?: return false
            if (role != FamilyRole.PARENT || LabIdentity.role != FamilyRole.PARENT ||
                !freshFor(lastRefresh, Instant.now())) {
                lastRefresh = null
                notice = "Atualize os aparelhos antes de alterar o limite."
                return false
            }
            val change = ParentPolicyChange(device, minutes, pause, schedule)
            val current = links
            withContext(Dispatchers.IO) { change.publish(client, current) }
            if (LabIdentity.client !== client || role != FamilyRole.PARENT) return false
            refresh()
            if (LabIdentity.client !== client || role != FamilyRole.PARENT) return false
            if (!change.confirmedByServer(links)) {
                lastRefresh = null
                notice = "Alteração não confirmada na releitura. Atualize os dados."
                return false
            }
            // The device report, not the policy response, drives the card.
            notice = "Dados consultados."
            return true
        }
        fun issueTicket() {
            val selected = inviteProfileId ?: return
            if (ticket != null || children.none { it.id == selected }) return
            api {
                val client = requireNotNull(LabIdentity.client)
                val issued = withContext(Dispatchers.IO) { client.issueInvite() }
                if (LabIdentity.client !== client || role != FamilyRole.PARENT) return@api
                // Protect the window on its owner thread before exposing the QR to Compose.
                withContext(Dispatchers.Main.immediate) {
                    protectScreenForRelease()
                    ticketProfileId = selected
                    ticket = issued
                    notice = ""
                }
            }
        }
        fun startAuthorized() {
            val id = startLink ?: return
            lifecycleScope.launch {
                lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
                val client = LabIdentity.client
                if (client == null || LabIdentity.role != FamilyRole.DEVICE || QuotaRuntime.state.value.running) { startLink = null; return@launch }
                try {
                    // Recheck the approved link after the OS dialogs; no implicit enrollment.
                    val activeLinks = withContext(Dispatchers.IO) { client.links() }
                    require(activeLinks.any { it.id == id && it.role == FamilyRole.DEVICE })
                    require(recoveryPins.configured())
                    require(VpnService.prepare(this@StagingActivity) == null)
                    val checkpoint = DeviceCheckpointStore(this@StagingActivity)
                    val previous = checkpoint.read()
                    // A new approved link may replace the revoked one only by
                    // explicit adult action, and never discard a live checkpoint.
                    if (previous != null && previous.linkId != id) {
                        require(activeLinks.none { it.id == previous.linkId })
                        require(checkpoint.clear(previous))
                    }
                    RemoteMonitorSession.begin(client, checkpoint, id)
                    require(QuotaRuntime.pendingStart())
                    ContextCompat.startForegroundService(this@StagingActivity,
                        Intent(this@StagingActivity, WifiUsageService::class.java)
                            .setAction(WifiUsageService.ACTION_START).putExtra(WifiUsageService.EXTRA_PROTECTION, true))
                    notice = "Controle iniciado; aguardando regra e confirmação."
                } catch (_: Exception) {
                    RemoteMonitorSession.end()
                    if (QuotaRuntime.state.value.pending) QuotaRuntime.stopped("Inicialização não confirmada.")
                    notice = "Não foi possível iniciar o controle autorizado."
                } finally { startLink = null }
            }
        }
        val vpn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) startAuthorized()
            else { startLink = null; notice = "Autorização cancelada. Controle desligado." }
        }
        fun requestVpn() {
            if (NetworkReader.read(this@StagingActivity).vpn) {
                startLink = null; notice = "Desconecte a outra VPN antes de iniciar."; return
            }
            val intent = VpnService.prepare(this@StagingActivity)
            if (intent == null) startAuthorized() else vpn.launch(intent)
        }
        val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) requestVpn()
            else { startLink = null; notice = "Notificações obrigatórias para controle visível." }
        }
        fun launchChildStart(id: UUID) {
            startLink=id
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this@StagingActivity,
                    Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            else requestVpn()
        }
        fun requestChildStart(id: UUID) {
            if (recoveryPins.configured()) launchChildStart(id)
            else {
                protectScreenForRelease()
                recoveryLink=id
                recoveryPrompt=PinPrompt(PinPromptMode.CREATE,"PIN de recuperação neste aparelho")
            }
        }
        fun requestChildStop() {
            if (!recoveryPins.configured()) {
                // Older test sessions without a PIN must not strand the user.
                startService(Intent(this@StagingActivity,WifiUsageService::class.java).setAction(WifiUsageService.ACTION_STOP))
            } else {
                protectScreenForRelease()
                recoveryLink=null
                recoveryPrompt=PinPrompt(PinPromptMode.VERIFY,"Confirme o PIN do responsável para liberar o Wi-Fi.")
            }
        }
        LaunchedEffect(role) {
            while (role != null) {
                if (!busy) api { refresh() }
                delay(15_000)
            }
        }
        LaunchedEffect(Unit) {
            while (true) { now = Instant.now(); delay(5_000) }
        }

        val canExit = !monitor.running && !monitor.pending && startLink == null && !busy && recoveryPrompt==null
        fun resetIdentity(message:String) {
            LabIdentity.clear(); role = null; links = emptyList(); children = emptyList()
            selectedLink = null; selectedChild = null; ticket = null; ticketProfileId = null; inviteProfileId = null; code = ""; codeFocused=false; scanningInvite=false; tokenFocused=false; consent = false; pairingConsent = false
            claimPending = false; editLink = null; profileDialog = false; manageFamilyDialog = false; entryMode = EntryMode.CHOOSE
            lastRefresh = null; notice = message
        }
        var signingOut by remember { mutableStateOf(false) }
        var exitMessage by remember { mutableStateOf<String?>(null) }
        fun logout() {
            if (!canExit || signingOut) return
            fun finish(message: String) {
                resetIdentity("")
                exitMessage = message
            }
            val commercial = LabIdentity.commercialSession
            if (commercial == null) {
                finish("Sessão encerrada.")
                return
            }
            commercialGate.lock()
            signingOut = true
            busy = true
            scope.launch {
                try {
                    val result = withContext(Dispatchers.IO) {
                        val lifecycle = safeLifecycle
                        if (lifecycle != null) lifecycle.logout()
                        else {
                            val cleared = commercialVault?.clear() == true
                            val revoked = runCatching { requireNotNull(commercialApi).logout(commercial) }.isSuccess
                            when {
                                !cleared -> SessionAccessResult.StorageUnavailable
                                !revoked -> SessionAccessResult.LogoutPending
                                else -> SessionAccessResult.Empty
                            }
                        }
                    }
                    if (result == SessionAccessResult.Empty || safeLifecycle == null)
                        runCatching { commercialGoogle?.clearProvider(this@StagingActivity) }
                    finish(when (result) {
                        SessionAccessResult.Empty -> "Sessão encerrada."
                        SessionAccessResult.LogoutPending -> {
                            if (safeLifecycle != null) "Saída pendente. Conecte-se para confirmar."
                            else "Acesso local removido. Revogação não confirmada."
                        }
                        else -> "Saída não confirmada. Volte ao acesso familiar para tentar novamente."
                    })
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    finish("Saída não confirmada. Volte ao acesso familiar para tentar novamente.")
                } finally {
                    busy = false
                    signingOut = false
                }
            }
        }
        fun requestAccountDeletion() {
            val session=LabIdentity.commercialSession?:return
            val activation=LabIdentity.commercialActivation?:return
            val lifecycle=safeLifecycle?:return
            val google=commercialGoogle?:return
            if(!canExit||session.role!=FamilyRole.PARENT||!commercialGate.authorized(session))return
            busy=true
            scope.launch {
                fun tell(message:String) {
                    notice=message
                    android.widget.Toast.makeText(this@StagingActivity,message,android.widget.Toast.LENGTH_SHORT).show()
                }
                suspend fun finish(result:SessionAccessResult) {
                    when(result){
                        SessionAccessResult.AccountDeleted->{
                            commercialGate.lock()
                            runCatching{google.clearProvider(this@StagingActivity)}
                            resetIdentity("Conta excluída.")
                            tell("Conta excluída.")
                        }
                        SessionAccessResult.DeletionNotCompleted->tell("Exclusão não concluída. Tente novamente.")
                        else->{
                            commercialGate.lock()
                            resetIdentity("Exclusão não confirmada. Verifique o acesso familiar.")
                            entryMode=EntryMode.FAMILY
                            tell("Exclusão não confirmada. Verifique o acesso familiar.")
                        }
                    }
                }
                try{
                    // Refresh before the challenge, never during Google reauth.
                    val access=withContext(Dispatchers.IO){lifecycle.open()}
                    if(access !is SessionAccessResult.Ready){finish(access);return@launch}
                    val current=access.session
                    if(current.role!=FamilyRole.PARENT||!commercialGate.authorized(current)||
                        !LabIdentity.updateCommercial(activation,current))return@launch
                    val assertion=google.reauthenticateForDeletion(this@StagingActivity,current)
                    // A long departure can lock the foreground parent gate.
                    if(LabIdentity.commercialActivation!=activation||!commercialGate.authorized(current)){
                        tell("Acesso bloqueado. Confirme novamente.");return@launch
                    }
                    val result=withContext(Dispatchers.IO){
                        lifecycle.deleteAccount(current,assertion.nonce,assertion.idToken)
                    }
                    finish(result)
                }catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(_:Exception){tell("Exclusão não iniciada. Tente novamente.")}
                finally{busy=false}
            }
        }
        var settings by remember(role) { mutableStateOf(false) }
        var support by remember(entryMode, role) { mutableStateOf<SupportPage?>(null) }
        BackHandler(enabled = settings || support != null) {
            if (support != null) support = null else settings = false
        }
        val choosing = role != FamilyRole.DEVICE && entryMode == EntryMode.CHOOSE
        // The temporary owner QA build allows captures only on non-secret screens.
        // Credentials, account/Pin/privacy actions, invite routes and supervised mode stay secure.
        val qaCapture = BuildConfig.QA_SCREEN_CAPTURE && commercialOrigin != null &&
            token.isEmpty() && code.isEmpty() && !scanningInvite && ticket == null &&
            !tokenFocused && !codeFocused && recoveryPrompt == null &&
            ((choosing && (support == null || support in setOf(SupportPage.HELP, SupportPage.PRO,
                SupportPage.PERMISSIONS, SupportPage.SPEED))) ||
                (entryMode == EntryMode.ROUTER && role != FamilyRole.DEVICE) ||
                (role == FamilyRole.PARENT && entryMode == EntryMode.FAMILY &&
                    !profileDialog && !manageFamilyDialog && editLink == null &&
                    page in setOf(FamilyPage.PEOPLE, FamilyPage.LIMITS, FamilyPage.DETAIL, FamilyPage.SCHEDULE, FamilyPage.PROFILE) &&
                    LabIdentity.commercialSession?.let(commercialGate::authorized) == true))
        SideEffect {
            if (canMirror || qaCapture || BuildConfig.QA_ALL_SCREEN_CAPTURE) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            else protectScreenForRelease()
        }
        fun openRouter() {
            gateway = NetworkReader.read(this@StagingActivity).routerAddress
            routerNotice = null
            settings = false
            routerOrigin = EntryMode.CHOOSE
            entryMode = EntryMode.ROUTER
        }
        fun openPage(destination: FamilyPage) {
            exitMessage = null
            settings = false
            profileId = null
            detailId = null
            rootPage = destination
            page = destination
            if (!mirrorTest || commercialOrigin!=null) protectScreenForRelease()
            entryMode = EntryMode.FAMILY
        }
        val routerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_FIRST_USER && role != FamilyRole.DEVICE) openPage(FamilyPage.PEOPLE)
        }
        if (signingOut) AlertDialog(onDismissRequest = {}, confirmButton = {},
            text = { Text("Encerrando sessão…") })
        val tab = when {
            role == FamilyRole.DEVICE || support != null || recoveryPrompt != null ||
                profileDialog || manageFamilyDialog || editLink != null || ticket != null -> -1
            choosing -> if (settings) 4 else 0
            entryMode == EntryMode.ROUTER -> 1
            role != FamilyRole.PARENT -> -1
            page == FamilyPage.LIMITS -> 2
            page == FamilyPage.PEOPLE -> 3
            else -> -1
        }
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val loginViewport=(maxHeight-128.dp).coerceAtLeast(0.dp)
            Column(Modifier.fillMaxSize().verticalScroll(key(entryMode, settings, support, page, detailId, profileId) { rememberScrollState() }).padding(if (entryMode == EntryMode.FAMILY && role == null) 18.dp else 16.dp),
                verticalArrangement=Arrangement.spacedBy(12.dp)) {
            when {
                choosing && support != null -> V1Header(requireNotNull(support).title, dark)
                choosing && settings -> V1Header("Ajustes", dark)
                choosing -> V1Header("WiFi Limit", dark, toggleTheme)
                entryMode == EntryMode.ROUTER -> V1Header("Meu Wi-Fi", dark, toggleTheme)
                role == FamilyRole.PARENT && page != FamilyPage.QUICK -> V1Header(page.title, dark, toggleTheme)
                role == FamilyRole.PARENT && entryMode == EntryMode.FAMILY ->
                    LabHeader(dark, toggleTheme, actionLabel = "Sair", actionEnabled = canExit, action = { logout() })
                role == FamilyRole.DEVICE ->
                    V1Header(if (links.isEmpty() && !monitor.running && !monitor.pending) "Vincular aparelho" else "Meu tempo", dark, toggleTheme)
                else -> V1Header("Família", dark, toggleTheme)
            }
            if (BuildConfig.QA_ALL_SCREEN_CAPTURE)
                Text("Captura de telas · versão de teste", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium)
            if (BuildConfig.FAMILY_STAGING && role == null && entryMode == EntryMode.FAMILY)
                Text("Versão de teste", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium)
            if (choosing) {
                if (support == null && !settings) exitMessage?.let { Text(it) }
                val openFamily: () -> Unit = { openPage(FamilyPage.PEOPLE) }
                when (support) {
                    SupportPage.ACCOUNT -> AccountPage(role == FamilyRole.PARENT, canExit, openFamily) {
                        if (canExit) { support = null; logout() }
                    }
                    SupportPage.PIN -> {
                        val session = LabIdentity.commercialSession
                        if (role == FamilyRole.PARENT && session?.role == FamilyRole.PARENT &&
                            commercialGate.authorized(session) && commercialGate.hasPin()) {
                            PinPage { old, next, check ->
                                commercialGate.changePin(session, old, next, check) {
                                    LabIdentity.commercialSession === session
                                }
                            }
                        } else PinPage(null)
                    }
                    SupportPage.PERMISSIONS -> PermissionsPage()
                    SupportPage.PRIVACY -> {
                        val session=LabIdentity.commercialSession
                        val parent=safeLifecycle!=null&&role==FamilyRole.PARENT&&session?.role==FamilyRole.PARENT
                        val authorized=parent&&session!=null&&commercialGate.authorized(session)
                        PrivacyPage(canDelete=authorized&&canExit,
                            deleteAccount=if(parent){ { requestAccountDeletion() } }else null,
                            openFamily=if(safeLifecycle!=null&&role==null)openFamily else null)
                    }
                    SupportPage.HELP -> HelpPage()
                    SupportPage.PRO -> ProPage()
                    SupportPage.SPEED -> WifiSpeed()
                    null -> if (settings) V1Settings(dark, toggleTheme, role == FamilyRole.PARENT) { support = it }
                    else V1Home(router = ::openRouter, limits = { openPage(FamilyPage.LIMITS) }, family = openFamily, settings = { settings = true },
                        speed = { support = SupportPage.SPEED })
                }
                if (BuildConfig.FAMILY_STAGING && support == null && (!settings || role != null || commercialOrigin != null)) Text("Versão de teste", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium)
                if (BuildConfig.FAMILY_STAGING && support == null && settings && role == null && commercialOrigin == null) Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(19.dp),
                    colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer),
                    border=BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=6.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Espelhar para testes", fontWeight=FontWeight.SemiBold,
                                color=MaterialTheme.colorScheme.onSurface)
                            Text("Credenciais e convites protegidos.",style=MaterialTheme.typography.bodySmall,
                                color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        PureToggle(mirrorTest,{ enabled ->
                            mirrorTest=enabled
                            if (enabled && commercialOrigin==null && role==null && entryMode==EntryMode.CHOOSE)
                                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                            else protectScreenForRelease()
                        },Modifier.testTag("mirror_test_toggle").semantics {
                            contentDescription = "Espelhar para testes"
                        })
                    }
                }
            } else if ((role == null || role == FamilyRole.PARENT) && entryMode == EntryMode.ROUTER) {
                val colors=MaterialTheme.colorScheme
                val candidate=legacyRouterHttpAllowed(gateway)
                Column(Modifier.fillMaxWidth().testTag("router_entry_card").padding(vertical = 12.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Icon(painterResource(R.drawable.v1_icon_router), null, Modifier.size(36.dp), tint=colors.primary)
                    Text("Roteador da sua rede",style=MaterialTheme.typography.titleLarge,
                        fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
                    Text(gateway ?: "Conecte-se ao Wi-Fi de casa",
                        color=colors.onSurfaceVariant,style=MaterialTheme.typography.bodySmall,
                        textAlign=TextAlign.Center)
                    LabStatePill(if (gateway==null) "Sem roteador detectado" else "Modelo a confirmar",StateTone.NEUTRAL)
                    Text(when {
                        gateway==null -> "Conecte-se à sua rede para continuar."
                        candidate -> "Vamos verificar se o roteador tem suporte."
                        else -> "Roteador detectado. Conexão local ainda não disponível nesta versão."
                    },color=colors.onSurfaceVariant,style=MaterialTheme.typography.bodyMedium,
                        textAlign=TextAlign.Center)
                    if (gateway!=null) Text("Conexão HTTP local. Use apenas sua rede de confiança.",
                        color=colors.onSurfaceVariant,style=MaterialTheme.typography.bodySmall,
                        textAlign=TextAlign.Center)
                    PureActionButton("Acessar roteador",R.drawable.ic_pure_chevron,
                        enabled=candidate,trailingIcon=true,onClick={
                            val current=NetworkReader.read(this@StagingActivity).routerAddress
                            if (current==gateway && legacyRouterHttpAllowed(current)) {
                                routerLauncher.launch(Intent(this@StagingActivity,RouterActivity::class.java)
                                    .putExtra("dark",dark).putExtra("mirror_test",BuildConfig.FAMILY_STAGING&&mirrorTest))
                            } else { gateway=current; routerNotice="A rede mudou. Atualize a consulta." }
                        })
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick={
                            gateway=NetworkReader.read(this@StagingActivity).routerAddress
                            routerNotice=null
                        },modifier=Modifier.weight(1f)) { Text("Atualizar rede",textAlign=TextAlign.Center) }
                        TextButton(modifier=Modifier.weight(1f),onClick={ openPage(FamilyPage.PEOPLE) }) {
                            Text("Controle familiar",textAlign=TextAlign.Center)
                        }
                    }
                    routerNotice?.let { Text(it,color=colors.onSurfaceVariant,
                        style=MaterialTheme.typography.bodySmall,textAlign=TextAlign.Center) }
                }
            } else if (role == null && commercialOrigin!=null) {
                Box(Modifier.fillMaxWidth().heightIn(min=loginViewport),contentAlignment=Alignment.Center) {
                    CommercialEntry(this@StagingActivity,requireNotNull(commercialApi),requireNotNull(commercialGoogle),
                        requireNotNull(commercialVault),commercialGate,safeLifecycle,onVerified={ session ->
                            if (role == null && entryMode == EntryMode.FAMILY &&
                                lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && commercialGate.authorized(session)) {
                                val lifecycle=safeLifecycle
                                val activation=UUID.randomUUID()
                                val expectedRole=session.role
                                val localGate=commercialGate
                                LabIdentity.commercialSession=session
                                LabIdentity.commercialActivation=activation
                                val transport=HttpsFamilyTransport(requireNotNull(commercialOrigin))
                                LabIdentity.client=FamilyClient(transport,releaseProbe={
                                    expectedRole==FamilyRole.DEVICE&&LabIdentity.commercialActivation==activation&&
                                        lifecycle?.verifyRelease(transport)==true&&LabIdentity.commercialActivation==activation
                                }) {
                                    if(LabIdentity.commercialActivation!=activation)null
                                    else if(lifecycle==null)LabIdentity.commercialSession?.takeIf {it.valid()}?.tokenForServer()
                                    else when(val access=lifecycle.open()){
                                        is SessionAccessResult.Ready->if(access.session.role==expectedRole&&
                                            (expectedRole==FamilyRole.DEVICE||localGate.authorized(access.session))&&
                                            LabIdentity.updateCommercial(activation,access.session))access.session.tokenForServer() else null
                                        SessionAccessResult.RetryLater,SessionAccessResult.StorageUnavailable->
                                            throw FamilyApiException(0,"session_confirmation_unavailable")
                                        else->null
                                    }
                                }
                                LabIdentity.role=session.role
                                role=session.role
                                if (session.role == FamilyRole.PARENT) page = rootPage
                                claimPending=session.pendingParentApproval
                                notice="Acesso confirmado."
                                api { refresh() }
                            }
                        })
                }
            } else if (BuildConfig.FAMILY_STAGING && role == null) {
                val colors=MaterialTheme.colorScheme
                Box(Modifier.fillMaxWidth().heightIn(min=loginViewport),contentAlignment=Alignment.Center) {
                    Card(Modifier.fillMaxWidth().testTag("family_login_card"),shape=RoundedCornerShape(20.dp),
                        colors=CardDefaults.cardColors(containerColor=colors.background)) {
                        Column(Modifier.fillMaxWidth().padding(start=20.dp,end=20.dp,top=24.dp,bottom=20.dp),
                            verticalArrangement=Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,
                                verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                Box(Modifier.size(58.dp).clip(RoundedCornerShape(18.dp)).background(colors.primaryContainer),
                                    contentAlignment=Alignment.Center) {
                                    Icon(painterResource(R.drawable.v2_family),null,Modifier.size(34.dp),tint=colors.secondary)
                                }
                                Spacer(Modifier.height(8.dp))
                                Text("Cuide do Wi-Fi da família.",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold,
                                    textAlign=TextAlign.Center)
                                Text("Acesso de teste",style=MaterialTheme.typography.bodyMedium,color=colors.onSurfaceVariant,
                                    textAlign=TextAlign.Center)
                            }
                            Spacer(Modifier.height(2.dp))
                            Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                Text("Credencial temporária",style=MaterialTheme.typography.labelLarge,fontWeight=FontWeight.Bold)
                                OutlinedTextField(token,{ value ->
                                    if(value.isNotEmpty()) protectScreenForRelease()
                                    token=value
                                },
                                    Modifier.fillMaxWidth().testTag("family_login_token").onFocusChanged {
                                        if(it.isFocused) protectScreenForRelease()
                                        tokenFocused=it.isFocused
                                    },
                                    placeholder={Text("Digite a credencial")},enabled=!busy,
                                    colors=OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor=colors.background,unfocusedContainerColor=colors.background,
                                        focusedBorderColor=colors.secondary,unfocusedBorderColor=colors.outline),
                                    shape=RoundedCornerShape(12.dp),singleLine=true,
                                    visualTransformation=PasswordVisualTransformation())
                            }
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                                horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                                Checkbox(consent,{consent=it},enabled=!busy,modifier=Modifier.testTag("family_login_consent"))
                                Text("Aceito testar com perfis fictícios.",
                                    Modifier.weight(1f),style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
                                IconButton(onClick={testDataDialog=true}) {
                                    Icon(painterResource(R.drawable.ic_pure_info),"Dados do teste",
                                        Modifier.size(20.dp),tint=colors.secondary)
                                }
                            }
                            PureActionButton("Entrar",icon=null,
                                modifier=Modifier.fillMaxWidth().heightIn(min=52.dp).testTag("family_login_primary"),
                                enabled=consent && token.isNotBlank() && !busy,
                                textStyle=MaterialTheme.typography.bodyLarge,onClick={
                                    val supplied=token.trim()
                                    token=""; tokenFocused=false
                                    api {
                                        val client=FamilyClient(HttpsFamilyTransport(URI(BuildConfig.FAMILY_LAB_ORIGIN))){ supplied }
                                        val verified=withContext(Dispatchers.IO){ client.register(true) }
                                        LabIdentity.client=client; LabIdentity.role=verified
                                        role=verified
                                        if (verified == FamilyRole.PARENT) entryMode = EntryMode.CHOOSE
                                        notice="Acesso confirmado."
                                        refresh()
                                    }
                                })
                            if(notice.isNotBlank()&&notice!=LAB_NOTICE)
                                Text(notice,style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
                        }
                    }
                }
            } else {
                val fresh = freshFor(lastRefresh, now)
                val colors = MaterialTheme.colorScheme
                // Keep operational feedback visible. Repeated successful reads do
                // not introduce a status banner where the approved layout is quiet.
                // The selected card derives pending/confirmed from its own report and revision.
                if (notice.isNotBlank() && notice !in listOf("Acesso confirmado.", "Dados consultados.") &&
                    !(BuildConfig.FAMILY_STAGING && notice==LAB_NOTICE))
                    Text(notice, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                if (role == FamilyRole.PARENT) {
                    val overview = FamilyOverview.parent(children, links, now)
                    val person = overview.children.firstOrNull { it.profile.id == profileId }
                    val canEdit = fresh && !busy
                    val openLimit: (LinkedDevice) -> Unit = { device ->
                        detailId = device.id
                        page = FamilyPage.DETAIL
                    }
                    if (page != FamilyPage.QUICK && !fresh) {
                        TextButton(enabled = !busy, onClick = { api { refresh(); notice = "Dados consultados." } }) {
                            Text("Atualizar")
                        }
                    }
                    if (ticket != null && page != FamilyPage.INVITE) {
                        FamilySurfaceAction("Ver convite em andamento", onClick = { page = FamilyPage.INVITE })
                    }
                    when (page) {
                        FamilyPage.PEOPLE, FamilyPage.LIMITS -> FamilyDirectory(
                            overview, page == FamilyPage.LIMITS, now, fresh,
                            showProfile = { profileId = it; page = FamilyPage.PROFILE },
                            showLimit = { profileId = null; openLimit(it) },
                            add = { rename = null; profileDialog = true },
                            canAdd = canEdit && children.size < 10,
                            invite = {
                                protectScreenForRelease()
                                profileId = null
                                inviteProfileId = null
                                page = FamilyPage.INVITE
                            },
                            quick = { profileId = null; page = FamilyPage.QUICK }
                        )
                        FamilyPage.PROFILE -> if (person == null) Text("Perfil indisponível.") else {
                            ProfilePage(person, now, canEdit,
                                edit = { rename = person.profile; profileDialog = true },
                                showLimit = openLimit, invite = {
                                    inviteProfileId = person.profile.id
                                    page = FamilyPage.INVITE
                                })
                        }
                        FamilyPage.SCHEDULE -> {
                            val device = links.singleOrNull { it.id == detailId }
                            val policy = device?.policy
                            if (device == null || policy == null) Text("Regra indisponível.") else {
                                val owner = children.firstOrNull { it.id == device.childId }?.name
                                val title = listOfNotNull(owner, device.label(owner == null ||
                                    links.count { it.childId == device.childId } > 1)).joinToString(" · ")
                                key(device.id, policy.revision) {
                                    SchedulePage(title, policy, canEdit) { plan, pause ->
                                        api {
                                            if (updatePolicy(device, policy.limitMinutes, pause, plan) &&
                                                page == FamilyPage.SCHEDULE && detailId == device.id) page = FamilyPage.DETAIL
                                        }
                                    }
                                }
                            }
                        }
                        FamilyPage.DETAIL -> {
                            val device = links.firstOrNull { it.id == detailId }
                            if (device == null) Text("Aparelho indisponível.") else {
                                val policy = device.policy
                                fun publish(minutes: Int, paused: Boolean) {
                                    api { updatePolicy(device, minutes, paused) }
                                }
                                LimitPage(device, children.firstOrNull { it.id == device.childId }?.name ?: "Sem perfil",
                                    FamilyPresentation.card(device, now, fresh), canEdit,
                                    distinguish = device.childId == null || links.count { it.childId == device.childId } > 1,
                                    pause = { paused -> policy?.let { publish(it.limitMinutes, paused) } },
                                    save = { publish(it, policy?.manualPause ?: false) },
                                    grant = { amount ->
                                        val requestId = UUID.randomUUID()
                                        val previous = policy?.bonus?.takeIf { it.day == device.eligibleDay }?.minutes ?: 0
                                        api {
                                            val revision = withContext(Dispatchers.IO) {
                                                requireNotNull(LabIdentity.client).grantToday(device, amount, requestId)
                                            }
                                            refresh()
                                            val read = links.singleOrNull { it.id == device.id }?.policy
                                            if (read?.revision != revision || read?.bonus?.minutes != previous + amount ||
                                                read?.bonus?.day != device.eligibleDay || read?.limitMinutes != policy?.limitMinutes) {
                                                lastRefresh = null
                                                notice = "Tempo extra não confirmado. Atualize os dados."
                                            } else notice = "Dados consultados."
                                        }
                                    },
                                    schedule = { page = FamilyPage.SCHEDULE },
                                    manage = { selectedChild = device.childId; editLink = device.id })
                            }
                        }
                        FamilyPage.INVITE -> {
                            if (ticket == null) {
                                val selected = children.singleOrNull { it.id == inviteProfileId }
                                FirstLinkStep(children, selected, fresh, canEdit,
                                    choose = { inviteProfileId = it },
                                    add = { rename = null; profileDialog = true },
                                    generate = { issueTicket() })
                            }
                            ticket?.let { t ->
                                Box(Modifier.fillMaxWidth()) {
                                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Escaneie no celular do filho",style=MaterialTheme.typography.titleMedium,
                                            fontWeight=FontWeight.Bold)
                                        val invitationQr=remember(t) { FamilyInviteQr.render(t) }
                                        Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
                                            Image(invitationQr.asImageBitmap(),"QR Code do convite",Modifier.size(200.dp).testTag("invite_qr"))
                                        }
                                        t.shortCode?.let { Text(it, style=MaterialTheme.typography.titleLarge) }
                                        Text("Válido por 5 minutos.",style=MaterialTheme.typography.bodySmall,
                                            color=MaterialTheme.colorScheme.onSurfaceVariant)
                                        OutlinedButton(onClick = {
                                            val clip = ClipData.newPlainText("Convite WiFi Limit", "${t.id}:${t.secretForTransfer()}")
                                            if (Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply {
                                                putBoolean("android.content.extra.IS_SENSITIVE", true)
                                            }
                                            getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
                                            notice = if(BuildConfig.FAMILY_STAGING) "Convite copiado. Transfira apenas ao aparelho de teste." else "Convite copiado. Envie ao aparelho que deseja vincular."
                                        }) { Text("Copiar convite") }
                                        children.singleOrNull { it.id == ticketProfileId }?.let {
                                            Text("Perfil: " + it.name, style = MaterialTheme.typography.bodyMedium)
                                        }
                                        Button(enabled = !busy, onClick = {
                                            val targetProfile = ticketProfileId
                                            api {
                                                val client = requireNotNull(LabIdentity.client)
                                                val id = withContext(Dispatchers.IO) { client.approveInvite(t.id) }
                                                if (LabIdentity.client !== client || role != FamilyRole.PARENT) return@api
                                                // A consumed invite must never be approved twice. Only associate
                                                // the exact link returned by the server, not a guessed device.
                                                ticket = null
                                                ticketProfileId = null
                                                detailId = id
                                                page = FamilyPage.DETAIL
                                                notice = "Aparelho vinculado. Consultando os dados."
                                                refresh()
                                                if (LabIdentity.client !== client || role != FamilyRole.PARENT) return@api
                                                val linked = links.singleOrNull { it.id == id }
                                                if (linked == null || targetProfile == null || children.none { it.id == targetProfile } ||
                                                    (linked.childId != null && linked.childId != targetProfile)) {
                                                    notice = "Aparelho vinculado. Confirme o perfil em Configurar aparelho."
                                                } else {
                                                    try {
                                                        if (linked.childId == null) withContext(Dispatchers.IO) {
                                                            client.assignChild(targetProfile, id)
                                                        }
                                                        refresh()
                                                        if (LabIdentity.client !== client || role != FamilyRole.PARENT) return@api
                                                        notice = if (links.singleOrNull { it.id == id }?.childId == targetProfile)
                                                            "Aparelho vinculado ao perfil."
                                                        else "Associação não confirmada. Confira em Configurar aparelho."
                                                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                                    catch (_: Exception) {
                                                        lastRefresh = null
                                                        notice = "Aparelho vinculado; associação não confirmada. Atualize os dados."
                                                    }
                                                }
                                            }
                                        }) { Text("Confirmar após aceite no aparelho") }
                                        TextButton(enabled = !busy, onClick = {
                                            api {
                                                command("Convite revogado.") { it.revokeInvite(t.id) }
                                                ticket = null
                                                ticketProfileId = null
                                            }
                                        }) { Text("Cancelar convite") }
                                    }
                                }
                            }
                        }
                        FamilyPage.QUICK -> {
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(when {
                                    !fresh && links.isEmpty() -> "Aparelhos vinculados"
                                    links.size == 1 -> "1 aparelho vinculado"
                                    else -> "${links.size} aparelhos vinculados"
                                },
                                    modifier = Modifier.weight(1f), color = colors.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyLarge)
                                FilledTonalButton(enabled = !busy,
                                    modifier = Modifier.heightIn(min = 52.dp).testTag("family_refresh"),
                                    shape = RoundedCornerShape(15.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = colors.primaryContainer, contentColor = colors.secondary),
                                    border = BorderStroke(1.dp, colors.outlineVariant),
                                    onClick = { api { refresh(); notice = "Dados consultados." } }) {
                                    Icon(painterResource(R.drawable.ic_pure_refresh), null, Modifier.size(24.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Atualizar", style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                            if (!fresh) Text("Aguardando consulta atualizada.", color = colors.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(4.dp))
                            FamilySurfaceAction("Gerenciar família", onClick = { manageFamilyDialog = true },
                                modifier = Modifier.fillMaxWidth().testTag("family_manage"))
                            val entries = overview.children.flatMap { it.devices } + overview.unassigned
                            val nameOf: (LinkedDevice) -> String = { device ->
                                children.firstOrNull { it.id == device.childId }?.name ?: "Aparelho sem perfil"
                            }
                            val copiesByName = entries.groupingBy { nameOf(it.device) }.eachCount()
                            if (entries.isNotEmpty()) {
                                Row(Modifier.fillMaxWidth().padding(end = 12.dp),
                                    horizontalArrangement = Arrangement.End) {
                                    Box(Modifier.width(56.dp), contentAlignment = Alignment.Center) {
                                        Text("Pausa", style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant)
                                    }
                                }
                            }
                            overview.children.filter { it.devices.isEmpty() }.forEach { profile ->
                                key(profile.profile.id) { FamilyUnlinkedCard(profile.profile.name) }
                            }
                            entries.forEach { entry ->
                                val device = entry.device
                                val deviceName = nameOf(device)
                                key(device.id) {
                                    FamilyDeviceCard(
                                        name = deviceName,
                                        // Disambiguate devices sharing a name/profile and
                                        // unassigned devices without repeating IDs on every row.
                                        suffix = if ((copiesByName[deviceName] ?: 0) > 1 || device.childId == null)
                                            device.id.toString().takeLast(6) else null,
                                        state = FamilyPresentation.card(device, now, fresh),
                                        desiredPause = device.policy?.manualPause ?: false,
                                        enabled = fresh && !busy,
                                        onPause = { pause ->
                                            api { updatePolicy(device, device.policy?.limitMinutes ?: 120, pause) }
                                        },
                                        onDetails = { editLink = device.id; selectedChild = device.childId },
                                    )
                                }
                            }
                            if (children.isEmpty() && links.isEmpty()) {
                                Card(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Vamos vincular o primeiro aparelho.", style = MaterialTheme.typography.titleMedium)
                                        Text(if(BuildConfig.FAMILY_STAGING) "Crie um perfil fictício e envie um convite para outro Android." else "Crie um perfil e envie um convite para outro Android.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            if (entries.isNotEmpty()) Text("Toque em um perfil para ajustar o limite.",
                                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            TextButton(enabled = !busy, modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.textButtonColors(contentColor = colors.secondary), onClick = {
                                    gateway = NetworkReader.read(this@StagingActivity).routerAddress
                                    routerNotice = null
                                    routerOrigin = entryMode
                                    entryMode = EntryMode.ROUTER
                                }) {
                                Text("Meu Wi-Fi", style = MaterialTheme.typography.bodyLarge)
                            }
                            if(BuildConfig.FAMILY_STAGING) Text("Versão de teste", color = colors.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.align(Alignment.CenterHorizontally))
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(enabled = !busy, onClick = {
                            api { refresh(); notice = "Dados consultados." }
                        }) { Text("Atualizar") }
                    }
                    if (!fresh) Text("Aguardando consulta atualizada.", color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                    if (!monitor.running && !monitor.pending && links.isEmpty()) {
                        Box(Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (claimPending) {
                                    LabStatePill("Convite aceito", StateTone.NEUTRAL)
                                    Text("Aguarde a aprovação do responsável.")
                                    TextButton(onClick = { claimPending = false; pairingConsent = false }) { Text("Usar outro convite") }
                                } else {
                                    Text("Peça o convite ao responsável.", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("Escaneie o QR Code do responsável.",color=MaterialTheme.colorScheme.onSurfaceVariant)
                                    val parsed=remember(code) { PairingInput.parse(code) }
                                    val short = commercialOrigin == null && code.matches(Regex("[0-9]{6}"))
                                    if(parsed!=null) LabStatePill("Convite lido",StateTone.POSITIVE)
                                    else if(code.isNotEmpty() && !code.matches(Regex("[0-9]{1,6}"))) Text("Convite inválido. Tente novamente.",color=MaterialTheme.colorScheme.error,
                                        style=MaterialTheme.typography.bodySmall)
                                    Button(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                        shape = RoundedCornerShape(14.dp), enabled=!busy && !scanningInvite, onClick={
                                            protectScreenForRelease()
                                            scanningInvite=true
                                            val options=GmsBarcodeScannerOptions.Builder()
                                                .setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
                                            runCatching {
                                                GmsBarcodeScanning.getClient(this@StagingActivity,options).startScan()
                                                    .addOnSuccessListener { barcode ->
                                                        val raw=barcode.rawValue
                                                        if(role==FamilyRole.DEVICE && entryMode==EntryMode.FAMILY &&
                                                            !claimPending && raw!=null && PairingInput.parse(raw)!=null) {
                                                            protectScreenForRelease()
                                                            code=raw
                                                            notice="Convite lido. Confirme para continuar."
                                                        } else if(role==FamilyRole.DEVICE) notice="QR Code inválido."
                                                    }
                                                    .addOnCanceledListener { if(role==FamilyRole.DEVICE) notice="Leitura cancelada." }
                                                    .addOnFailureListener { if(role==FamilyRole.DEVICE) notice="Scanner indisponível. Use Colar convite." }
                                                    .addOnCompleteListener { scanningInvite=false }
                                            }.onFailure { scanningInvite=false; notice="Scanner indisponível. Use Colar convite." }
                                        }) {
                                        Icon(painterResource(R.drawable.v2_qr), null, Modifier.size(22.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Ler QR Code", fontWeight = FontWeight.Bold)
                                    }
                                    TextButton(modifier=Modifier.fillMaxWidth(),enabled=!busy && !scanningInvite,onClick={
                                        val clip=getSystemService(ClipboardManager::class.java)?.primaryClip
                                        val pasted=clip?.takeIf { it.itemCount>0 }?.getItemAt(0)?.text?.toString()
                                        if(pasted!=null && PairingInput.parse(pasted)!=null) {
                                            protectScreenForRelease()
                                            code=pasted
                                        } else notice="Nenhum convite válido copiado."
                                    }) { Text("Colar convite") }
                                    if(commercialOrigin == null && parsed == null) OutlinedTextField(code, { input ->
                                        if(input.matches(Regex("[0-9]{0,6}"))) code=input
                                    }, Modifier.fillMaxWidth().onFocusChanged {
                                        codeFocused=it.isFocused
                                        if(it.isFocused) protectScreenForRelease()
                                    }, enabled=!busy, label={ Text("Código de 6 dígitos, se disponível") },
                                        singleLine=true, visualTransformation=PasswordVisualTransformation())
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(pairingConsent, { pairingConsent = it })
                                        Text("Aceito as regras de Wi-Fi e posso parar o controle.")
                                    }
                                    Button(enabled = !busy && pairingConsent && (parsed != null || short), modifier = Modifier.fillMaxWidth(), onClick = {
                                        val digits = code
                                        api {
                                            val client = requireNotNull(LabIdentity.client)
                                            withContext(Dispatchers.IO) {
                                                if(short) client.claimShort(digits,true)
                                                else requireNotNull(parsed).let { client.claimInvite(it.id,it.secretForClaim(),true) }
                                            }
                                            code = ""; codeFocused=false; claimPending = true
                                            notice = "Convite aceito. Aguarde aprovação do responsável."
                                            refresh()
                                        }
                                    }) { Text("Vincular") }
                                }
                            }
                        }
                    }
                    links.filter { !monitor.running && !monitor.pending }.forEach { link ->
                        Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp)) {
                            Text("Vínculo aprovado · " + link.id.toString().takeLast(6))
                            Text(link.policy?.let { "Limite recebido: ${it.limitMinutes} min" } ?: "Aguardando regra")
                            Button(enabled = fresh && !busy && !monitor.running && !monitor.pending && startLink == null, onClick = {
                                requestChildStart(link.id)
                            }) { Text("Autorizar controle neste aparelho") }
                            TextButton(enabled = fresh && !busy && !monitor.running && !monitor.pending, onClick = { selectedLink = link.id }) {
                                Text("Desvincular")
                            }
                        } }
                    }
                    if (monitor.running || monitor.pending) {
                        // Do not display the old local quota while waiting
                        // for the linked device policy to be applied. Verify
                        // the active link's policy against the actual monitor.
                        val activeLinkId = RemoteMonitorSession.get()?.linkId
                        val localPolicy = links.firstOrNull { it.id == activeLinkId }?.policy
                        val applied = localPolicy != null && RemoteMonitorSession.mayEnforce() &&
                            RemoteReading.from(localPolicy, monitor) != null
                        if (applied) {
                            ChildTime(monitor.quota, monitor.blocking, when {
                                monitor.blocking -> "Wi-Fi bloqueado"
                                monitor.counting -> "Wi-Fi livre"
                                else -> "Sem contagem"
                            })
                            if (monitor.schedule.enabled) FamilySectionCard {
                                Text("Horário de descanso", style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium)
                                Text(WeeklySchedule.formatTime(monitor.schedule.startMinute) + " – " +
                                    WeeklySchedule.formatTime(monitor.schedule.endMinute),
                                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                            }
                        } else Text(when {
                            monitor.pending -> "Aguardando início"
                            monitor.blocking -> "Wi-Fi bloqueado"
                            else -> "Aguardando regra do responsável."
                        }, color = colors.onSurfaceVariant)
                        monitor.blockError?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall) }
                        if (!applied || (monitor.blocking && monitor.quota.exhausted)) Text("Dados móveis livres.", color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.align(Alignment.CenterHorizontally))
                    } else Text("Controle desligado", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (monitor.running || monitor.pending) {
                        FamilySurfaceAction("Parar controle e liberar Wi-Fi", modifier = Modifier.fillMaxWidth(), onClick = {
                            requestChildStop()
                        })
                    }
                    TextButton(enabled = canExit, modifier = Modifier.fillMaxWidth(), onClick = { logout() }) {
                        Text("Sair", color = if (canExit) colors.secondary else colors.onSurfaceVariant)
                    }
                    if(BuildConfig.FAMILY_STAGING) Text("Versão de teste", color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.align(Alignment.CenterHorizontally))
                }
            }
            }
        }
        if (tab >= 0) {
            NavigationBar(Modifier.testTag("owner_tabs"), windowInsets = WindowInsets(0,0,0,0)) {
                val labels = listOf("Início","Meu Wi-Fi","Limites","Família","Ajustes")
                val icons = listOf(R.drawable.ic_nav_home,R.drawable.ic_nav_network,
                    R.drawable.ic_nav_limits,R.drawable.v2_family,R.drawable.ic_nav_settings)
                labels.forEachIndexed { index, label ->
                    NavigationBarItem(selected = tab == index,
                        modifier = Modifier.testTag("owner_tab_$index").semantics { contentDescription = label },
                        onClick = {
                            if (index != tab) when (index) {
                                1 -> openRouter()
                                2 -> openPage(FamilyPage.LIMITS)
                                3 -> openPage(FamilyPage.PEOPLE)
                                else -> { entryMode = EntryMode.CHOOSE; settings = index == 4 }
                            }
                        },
                        icon = { Icon(painterResource(icons[index]),null,Modifier.size(24.dp)) },
                        label = { Text(label,Modifier.clearAndSetSemantics {},fontSize=11.sp,maxLines=1) })
                }
            }
        }
        }
        if(BuildConfig.FAMILY_STAGING && testDataDialog && role==null && entryMode==EntryMode.FAMILY) {
            AlertDialog(onDismissRequest={testDataDialog=false},title={Text("Dados do teste")},
                text={Text("Use somente perfis fictícios. Apenas regras, consumo e estado serão enviados.")},
                confirmButton={TextButton(onClick={testDataDialog=false}) { Text("Entendi") }})
        }
        if (manageFamilyDialog && role == FamilyRole.PARENT && entryMode == EntryMode.FAMILY) {
            val canManage = freshFor(lastRefresh, now) && !busy
            AlertDialog(onDismissRequest = { manageFamilyDialog = false }, title = { Text("Gerenciar família") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        FamilySurfaceAction("Criar perfil", enabled = canManage && children.size < 10,
                            modifier = Modifier.fillMaxWidth().testTag("family_create_profile"),
                            onClick = { manageFamilyDialog = false; profileDialog = true })
                        FamilySurfaceAction("Vincular aparelho", enabled = canManage && ticket == null,
                            modifier = Modifier.fillMaxWidth().testTag("family_link_device"), onClick = {
                                manageFamilyDialog = false
                                inviteProfileId = null
                                page = FamilyPage.INVITE
                            })
                        TextButton(modifier = Modifier.fillMaxWidth(), onClick = {
                            toggleTheme()
                            manageFamilyDialog = false
                        }) { Text(if (dark) "Ativar tema claro" else "Ativar tema escuro") }
                    }
                }, confirmButton = { TextButton(onClick = { manageFamilyDialog = false }) { Text("Fechar") } })
        }
        if (profileDialog && role == FamilyRole.PARENT) {
            val existing = rename
            val returnToInvite = existing == null && page == FamilyPage.INVITE
            ProfileNameDialog(existing, freshFor(lastRefresh, now) && !busy &&
                (existing == null || existing in children),
                close = { profileDialog = false; rename = null }) { name ->
                profileDialog = false
                rename = null
                api {
                    val client = requireNotNull(LabIdentity.client)
                    val id = withContext(Dispatchers.IO) {
                        if (existing == null) client.createChild(name).id
                        else {
                            client.renameChild(existing.id, name)
                            existing.id
                        }
                    }
                    refresh()
                    if (children.any { it.id == id }) {
                        if (returnToInvite) {
                            inviteProfileId = id
                            page = FamilyPage.INVITE
                        } else {
                            profileId = id
                            page = FamilyPage.PROFILE
                        }
                        notice = "Dados consultados."
                    }
                }
            }
        }
        if (role == FamilyRole.PARENT) editLink?.let { id ->
            val device = links.firstOrNull { it.id == id }
            if (device != null) {
                var minutes by remember(id, device.policy?.revision) { mutableStateOf((device.policy?.limitMinutes ?: 120).toString()) }
                val canEdit = freshFor(lastRefresh, now) && !busy
                AlertDialog(onDismissRequest = { editLink = null }, title = { Text("Configurar aparelho") },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(minutes, { minutes = it.take(4).filter(Char::isDigit) },
                                label = { Text("Limite diário (minutos)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Text("Associar perfil")
                            children.forEach { profile ->
                                FilterChip(selected = selectedChild == profile.id, onClick = { selectedChild = profile.id },
                                    label = { Text(profile.name) })
                            }
                            OutlinedButton(enabled = canEdit && selectedChild != null, modifier = Modifier.fillMaxWidth(),
                                onClick = { api { command("Perfil associado.") { it.assignChild(requireNotNull(selectedChild), id) } } }) {
                                Text("Associar perfil")
                            }
                            TextButton(enabled = canEdit, onClick = { editLink = null; selectedLink = id }) { Text("Desvincular aparelho") }
                        }
                    },
                    confirmButton = { TextButton(enabled = canEdit && (minutes.toIntOrNull() ?: 0) in 1..1440, onClick = {
                        val requested = minutes.toIntOrNull() ?: return@TextButton
                        api {
                            if (updatePolicy(device, requested, device.policy?.manualPause ?: false) && editLink == id)
                                editLink = null
                        }
                    }) { Text("Salvar limite") } },
                    dismissButton = { TextButton(onClick = { editLink = null }) { Text("Fechar") } })
            }
        }
        recoveryPrompt?.let { prompt ->
            ParentPinDialog(prompt,onCancel={recoveryPrompt=null;recoveryLink=null},onSubmit={pin,repeat ->
                if (prompt.busy) return@ParentPinDialog
                val pending=prompt.copy(busy=true,error=null)
                recoveryPrompt=pending
                val link=recoveryLink
                scope.launch {
                    if (prompt.mode == PinPromptMode.CREATE) {
                        val saved = withContext(Dispatchers.IO) {
                            pin==repeat && PinPolicy.acceptableNew(pin) && recoveryPins.save(pin)!=null
                        }
                        if (recoveryPrompt !== pending) return@launch
                        if (saved && link!=null && LabIdentity.role==FamilyRole.DEVICE) {
                            recoveryPrompt=null;recoveryLink=null;launchChildStart(link)
                        } else recoveryPrompt=prompt.copy(error="Use seis números não sequenciais e confirme o PIN.")
                    } else {
                        val result=withContext(Dispatchers.IO) { recoveryPins.verify(pin) }
                        if (recoveryPrompt !== pending) return@launch
                        if(result is PinResult.Success && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                            recoveryPrompt=null;recoveryLink=null
                            val token=StagingStopAuthorization.issue(result)
                            startService(Intent(this@StagingActivity,WifiUsageService::class.java)
                                .setAction(WifiUsageService.ACTION_STOP)
                                .putExtra(WifiUsageService.EXTRA_STOP_GRANT,token))
                        } else recoveryPrompt=prompt.copy(error=when(result){
                            is PinResult.Incorrect -> "PIN incorreto. Restam ${result.attemptsLeft} tentativas."
                            is PinResult.Locked -> "Tente novamente em ${result.seconds} s."
                            else -> "PIN não verificado. Tente novamente."
                        })
                    }
                }
            })
        }
        selectedLink?.let { id ->
            AlertDialog(onDismissRequest = { selectedLink = null }, title = { Text("Desvincular aparelho?") },
                text = { Text("As regras remotas deixam de valer após o aparelho receber a revogação.") },
                confirmButton = { TextButton(enabled = !busy, onClick = {
                    selectedLink = null
                    api { command("Vínculo revogado.") { it.revokeLink(id) } }
                }) { Text("Desvincular") } },
                dismissButton = { TextButton(onClick = { selectedLink = null }) { Text("Cancelar") } })
        }
    }
}
