package br.com.edson.wifilimit.staging

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import br.com.edson.wifilimit.R
import br.com.edson.wifilimit.family.*
import br.com.edson.wifilimit.security.PinResult
import br.com.edson.wifilimit.ui.components.PureActionButton
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Commercial entry is used ONLY with a configured dedicated auth origin and Google client ID. */
@Composable
internal fun CommercialEntry(
    activity:StagingActivity,
    api:CommercialAuthClient,
    google:CommercialGoogleSignIn,
    vault:CommercialSessionVault,
    gate:CommercialParentAccess,
    safeSession:CommercialSessionLifecycle?=null,
    onVerified:(CommercialFamilySession)->Unit
) {
    val scope=rememberCoroutineScope()
    var session by remember { mutableStateOf(if(safeSession==null)vault.read() else null) }
    var busy by remember { mutableStateOf(safeSession!=null) }
    var restoreIssue by remember { mutableStateOf<SessionAccessResult?>(null) }
    var notice by remember { mutableStateOf("") }
    var consentFor by remember { mutableStateOf<FamilyRole?>(null) }
    var qr by remember { mutableStateOf<PairingInput?>(null) }
    var childConsent by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var pinExists by remember { mutableStateOf(gate.hasPin()) }
    fun fail(message:String){notice=message;busy=false}
    fun presentAccess(result:SessionAccessResult) {
        busy=false
        restoreIssue=when(result){is SessionAccessResult.Ready,SessionAccessResult.Empty,SessionAccessResult.AccountDeleted->null;else->result}
        session=(result as? SessionAccessResult.Ready)?.session
        notice=when(result){
            SessionAccessResult.RetryLater->"Não foi possível confirmar a sessão. Tente novamente."
            SessionAccessResult.LogoutPending->"Saída pendente. Conecte-se para confirmar."
            SessionAccessResult.StorageUnavailable->"Acesso salvo indisponível. Tente novamente."
            SessionAccessResult.Reauthenticate->"Sessão expirada. Encerre o acesso anterior."
            SessionAccessResult.AccountDeleted->"Conta excluída."
            SessionAccessResult.DeletionPending->"Exclusão pendente. Conecte-se para confirmar."
            SessionAccessResult.DeletionNotCompleted->"Exclusão não concluída. Tente novamente."
            SessionAccessResult.DeletionUnknown->"Exclusão não confirmada. Encerre o acesso anterior."
            else->""
        }
        session?.takeIf{it.role==FamilyRole.DEVICE}?.let(onVerified)
    }
    fun retryAccess(end:Boolean=false) {
        val lifecycle= safeSession?:return
        if(busy)return
        busy=true
        if(end)gate.lock()
        scope.launch {
            val result=withContext(Dispatchers.IO){if(end)lifecycle.logout() else lifecycle.open()}
            if((end&&result==SessionAccessResult.Empty)||result==SessionAccessResult.AccountDeleted)runCatching{google.clearProvider(activity)}
            presentAccess(result)
        }
    }
    suspend fun accept(s:CommercialFamilySession) {
        if(!withContext(Dispatchers.IO){safeSession?.accept(s)?:vault.save(s)}) {
            runCatching {withContext(Dispatchers.IO){api.logout(s)}}
            fail("Não foi possível salvar o acesso. Tente novamente.")
            return
        }
        session=s;pin="";repeat="";busy=false;notice=""
        if(s.role==FamilyRole.DEVICE)onVerified(s)
    }
    fun startGoogle() {
        if(busy)return
        busy=true;notice=""
        scope.launch {
            try {accept(google.signIn(activity,true))}
            catch(_:Exception){fail("Acesso Google não concluído. Tente novamente.")}
        }
    }
    fun scan() {
        if(busy)return
        busy=true;notice="";childConsent=true
        try {
            val options=GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
            GmsBarcodeScanning.getClient(activity,options).startScan()
                .addOnSuccessListener { result ->
                    qr=result.rawValue?.let { PairingInput.parse(it) }
                    if(qr==null)notice="QR Code inválido."
                }
                .addOnFailureListener {notice="Scanner indisponível. Use Colar convite."}
                .addOnCanceledListener {notice="Leitura cancelada."}
                .addOnCompleteListener {busy=false}
        }catch(_:Exception){fail("Scanner indisponível. Use Colar convite.")}
    }
    fun unlock() {
        val s=session?:return
        if(busy||s.role!=FamilyRole.PARENT||!s.valid()){notice="Entre novamente.";return}
        busy=true;notice=""
        scope.launch {
            if(!pinExists) {
                val ok=withContext(Dispatchers.IO){gate.setup(pin,repeat)}
                pin="";repeat="";busy=false
                if(ok){pinExists=true;onVerified(s)}else notice="Confira o PIN de seis dígitos."
            } else {
                val result=withContext(Dispatchers.IO){gate.verify(pin)}
                pin="";busy=false
                when(result) {
                    is PinResult.Success->onVerified(s)
                    is PinResult.Locked->notice="Aguarde ${result.seconds} s."
                    is PinResult.Incorrect->notice="PIN incorreto."
                    PinResult.Unavailable->notice="PIN indisponível."
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        if(safeSession!=null){
            val result=withContext(Dispatchers.IO){safeSession.open()}
            if(result==SessionAccessResult.AccountDeleted)runCatching{google.clearProvider(activity)}
            presentAccess(result)
        }
        else {
            val saved=session
            if(saved?.role==FamilyRole.DEVICE && saved.valid())onVerified(saved)
        }
    }
    val colors=MaterialTheme.colorScheme
    Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(20.dp),
        colors=CardDefaults.cardColors(containerColor=colors.background)) {
        Column(Modifier.fillMaxWidth().padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            if (session?.role == FamilyRole.PARENT) Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
                Icon(painterResource(R.drawable.ic_pure_wifi_shield),null,Modifier.size(42.dp),tint=colors.secondary)
            }
            if (session?.role == FamilyRole.PARENT) Text("Acesso do responsável",
                style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
            if(session?.role==FamilyRole.PARENT) {
                Text(if(pinExists) "Informe seu PIN." else "Crie um PIN de seis dígitos.")
                OutlinedTextField(pin,{pin=it.filter(Char::isDigit).take(6)},Modifier.fillMaxWidth(),
                    label={Text("PIN")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword),
                    visualTransformation=PasswordVisualTransformation(),singleLine=true,enabled=!busy)
                if(!pinExists)OutlinedTextField(repeat,{repeat=it.filter(Char::isDigit).take(6)},Modifier.fillMaxWidth(),
                    label={Text("Confirme o PIN")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword),
                    visualTransformation=PasswordVisualTransformation(),singleLine=true,enabled=!busy)
                PureActionButton(if(pinExists)"Entrar" else "Salvar PIN",icon=null,
                    enabled=!busy&&pin.length==6&&(pinExists||repeat.length==6),onClick={unlock()})
                if(pinExists)TextButton(enabled=!busy,onClick={
                    val s=session
                    if(s!=null&&s.valid())gate.biometric(activity){ok->if(ok)onVerified(s)else notice="Use seu PIN."}
                }) { Text("Usar biometria") }
                TextButton(enabled=!busy,onClick={
                    if(safeSession!=null)retryAccess(end=true)
                    else {
                        val previous=session;session=null;gate.lock();vault.clear()
                        if(previous!=null)scope.launch {
                            runCatching {withContext(Dispatchers.IO){api.logout(previous)}}
                                .onFailure {notice="Acesso local removido; revogação não confirmada."}
                            runCatching {google.clearProvider(activity)}
                        }
                    }
                }) {Text("Trocar conta")}
            } else if(safeSession!=null&&(restoreIssue!=null||busy&&session==null&&qr==null&&!childConsent)) {
                if(busy)CircularProgressIndicator(Modifier.size(28.dp).align(Alignment.CenterHorizontally))
                else {
                    PureActionButton("Tentar novamente",icon=null,onClick={retryAccess()})
                    if(restoreIssue==SessionAccessResult.Reauthenticate||restoreIssue==SessionAccessResult.DeletionUnknown)TextButton(onClick={retryAccess(end=true)}) {
                        Text("Encerrar acesso anterior")
                    }
                }
            } else {
                FamilyChoices(!busy, onParent = { consentFor = FamilyRole.PARENT },
                    onDevice = { consentFor = FamilyRole.DEVICE })
                if(childConsent && qr==null)TextButton(enabled=!busy,onClick={
                    val clipboard=activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val value=clipboard?.primaryClip?.takeIf{it.itemCount>0}?.getItemAt(0)?.text?.toString()
                    qr=value?.let { PairingInput.parse(it) }
                    if(qr==null)notice="Convite inválido."
                }) {Text("Colar convite")}
                if(qr!=null) {
                    Text("Convite lido.")
                    PureActionButton("Confirmar vínculo",icon=null,enabled=!busy&&childConsent,onClick={
                        val supplied=qr?:return@PureActionButton
                        busy=true;notice=""
                        scope.launch {
                            try{accept(withContext(Dispatchers.IO){api.claim(supplied,true)})}
                            catch(_:Exception){fail("Convite não aceito. Gere outro no responsável.")}
                            finally{qr=null}
                        }
                    })
                }
            }
            if(notice.isNotEmpty())Text(notice,color=colors.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
        }
    }
    consentFor?.let { kind->
        AlertDialog(onDismissRequest={consentFor=null},title={Text(if(kind==FamilyRole.PARENT)"Termos de acesso" else "Vincular aparelho")},
            text={Text(if(kind==FamilyRole.PARENT)
                "Aceito criar minha conta de responsável e usar o controle familiar. Apenas regras, consumo e estado serão enviados."
                else "Aceito vincular este aparelho. As regras de Wi-Fi serão controladas pelo responsável após aprovação. Posso parar o controle.")},
            confirmButton={TextButton(onClick={
                consentFor=null
                if(kind==FamilyRole.PARENT)startGoogle()else scan()
            }) {Text("Aceito")}},
            dismissButton={TextButton(onClick={consentFor=null}) {Text("Cancelar")}})
    }
}

@Composable internal fun FamilyChoices(enabled: Boolean, onParent: () -> Unit, onDevice: () -> Unit) {
    var privacy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer) {
            Icon(painterResource(R.drawable.v2_family), null, Modifier.size(78.dp).padding(17.dp),
                tint = MaterialTheme.colorScheme.primary)
        }
        Text("Cuide do Wi-Fi da família.", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = onParent, enabled = enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(14.dp)) {
                Text("Entrar com Google", fontWeight = FontWeight.Bold)
            }
            Text("Para pais e responsáveis.", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FilledTonalButton(onClick = onDevice, enabled = enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(14.dp)) {
                Icon(painterResource(R.drawable.v2_phone), null, Modifier.size(22.dp))
                Text("Vincular aparelho", Modifier.padding(start = 8.dp), fontWeight = FontWeight.Bold)
            }
            Text("Para o celular do filho.", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton({ privacy = true }) { Text("Privacidade e termos de uso") }
    }
    if (privacy) AlertDialog(onDismissRequest = { privacy = false },
        title = { Text("Privacidade e termos") },
        text = { Text("Os documentos completos ainda não estão disponíveis. Consulte as condições de acesso antes de aceitar.") },
        confirmButton = { TextButton({ privacy = false }) { Text("Fechar") } })
}
