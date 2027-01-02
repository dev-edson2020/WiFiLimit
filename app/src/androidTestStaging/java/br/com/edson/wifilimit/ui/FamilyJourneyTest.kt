package br.com.edson.wifilimit.ui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.edson.wifilimit.BuildConfig
import br.com.edson.wifilimit.domain.DailyQuota
import br.com.edson.wifilimit.family.*
import br.com.edson.wifilimit.staging.CommercialParentAccess
import br.com.edson.wifilimit.security.ParentPinStore
import br.com.edson.wifilimit.security.PinResult
import br.com.edson.wifilimit.staging.ChildTime
import br.com.edson.wifilimit.staging.V1Header
import br.com.edson.wifilimit.ui.theme.WiFiLimitTheme
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FamilyJourneyTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val identity = Class.forName("br.com.edson.wifilimit.staging.LabIdentity")
    private val instance = identity.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null)
    private fun clear() = identity.getDeclaredMethod("clear").apply { isAccessible = true }.invoke(instance)
    private fun tap(label: String) = ui.onNodeWithText(label).performClick()
    private fun ready(label: String) {
        ui.waitUntil(10000) { ui.onAllNodesWithText(label).fetchSemanticsNodes().size == 1 }
    }
    private fun save(name: String, dialog: Boolean = false) {
        ui.waitForIdle()
        android.os.SystemClock.sleep(400)
        val node = if (dialog) ui.onNodeWithTag("family_modal", useUnmergedTree = true) else ui.onRoot()
        val bitmap = node.captureToImage().asAndroidBitmap()
        File(context.filesDir, "$name.png").outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun ownerDestination() {
        check(BuildConfig.FAMILY_STAGING && (!BuildConfig.QA_SCREEN_CAPTURE || BuildConfig.QA_ALL_SCREEN_CAPTURE) &&
            BuildConfig.FAMILY_COMMERCIAL_ORIGIN=="https://127.0.0.1")
        val pins = ParentPinStore(context)
        check(!pins.configured())
        val secret = "492815"
        val record = requireNotNull(pins.save(secret))
        val journal = EncryptedRenewalJournal(context,java.net.URI(BuildConfig.FAMILY_COMMERCIAL_ORIGIN))
        // Leave the seven-day renewal window to the transport tests.
        check(journal.seedLegacy(CommercialFamilySession(FamilyRole.PARENT,"P".repeat(43),Instant.now().plusSeconds(14L*86400))))
        val launcher = requireNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
        try {
            for (target in listOf("Limite diário","Família")) {
                ActivityScenario.launch<Activity>(launcher).use { scenario ->
                    fun back() = scenario.onActivity { (it as ComponentActivity).onBackPressedDispatcher.onBackPressed() }
                    fun secure(expected: Boolean) {
                        ui.waitForIdle()
                        scenario.onActivity { assertEquals(expected && !BuildConfig.QA_ALL_SCREEN_CAPTURE, it.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0) }
                    }
                    fun enter(value:String) {
                        ui.onNode(hasSetTextAction()).performTextInput(value)
                        ui.onNodeWithText("Entrar").performScrollTo().performClick()
                    }
                    tap(target)
                    ready("Informe seu PIN.")
                    ui.onNodeWithTag("owner_tabs").assertDoesNotExist()
                    secure(true)
                    back()
                    ready("Meu Wi-Fi")
                    tap(target)
                    ready("Informe seu PIN.")
                    ui.onNodeWithTag("owner_tabs").assertDoesNotExist()
                    scenario.recreate()
                    ready("Informe seu PIN.")
                    ui.onNodeWithTag("owner_tabs").assertDoesNotExist()
                    secure(true)
                    enter("581624")
                    ready("PIN incorreto.")
                    secure(true)
                    enter(secret)
                    val empty = if (target=="Família") "+  Adicionar perfil" else "Vincular aparelho"
                    ready(empty)
                    ui.waitUntil(10000) {
                        ui.onAllNodesWithText("Verifique a conexão", substring=true).fetchSemanticsNodes().isNotEmpty()
                    }
                    secure(true)
                    ui.onNodeWithTag("owner_tabs").assertDoesNotExist()
                    back()
                    ready("Meu Wi-Fi")
                    tap("Família")
                    ready("+  Adicionar perfil")
                    secure(true)
                    back()
                    tap("Ajustes")
                    ready("Tema escuro")
                    back()
                    tap("Meu Wi-Fi")
                    ready("Roteador da sua rede")
                    tap("Controle familiar")
                    ready("+  Adicionar perfil")
                    ui.onNodeWithTag("owner_tabs").assertDoesNotExist()
                    secure(true)
                    back()
                    ready("Velocidade")
                    tap("Limite diário")
                    ready("Vincular aparelho")
                    back()
                    ready("Meu Wi-Fi")
                    tap("Limite diário")
                    ready("Vincular aparelho")
                    secure(true)
                    ui.onNodeWithText("Controles rápidos").assertDoesNotExist()
                    tap("Vincular aparelho")
                    ready("Gerar QR Code")
                    ui.onNodeWithTag("owner_tabs").assertDoesNotExist()
                    secure(true)
                    ui.onNodeWithText("Gerar QR Code").assertIsNotEnabled()
                    back()
                    ready("Vincular aparelho")
                    secure(true)
                    if (target == "Família") {
                        back()
                        tap("Ajustes")
                        tap("Conta")
                        tap("Sair da conta")
                        tap("Cancelar")
                        ready("Responsável")
                        tap("Sair da conta")
                        tap("Sair")
                        ready("Saída pendente. Conecte-se para confirmar.")
                        ui.onNodeWithText("Sessão encerrada.").assertDoesNotExist()
                    }
                }
            }
        } finally { clear(); pins.remove(record) }
    }

    @Test fun firstLinkProfile() {
        assumeTrue(BuildConfig.FAMILY_STAGING && BuildConfig.FAMILY_COMMERCIAL_ORIGIN.isBlank())
        val prefs = context.getSharedPreferences("staging_appearance", Context.MODE_PRIVATE)
        val launcher = requireNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
        for (dark in listOf(true, false)) {
            val theme = if (dark) "dark" else "light"
            val profileId = UUID.randomUUID()
            val inviteId = UUID.randomUUID()
            val linkId = UUID.randomUUID()
            val created = java.util.concurrent.atomic.AtomicBoolean(false)
            val issued = java.util.concurrent.atomic.AtomicBoolean(false)
            val approved = java.util.concurrent.atomic.AtomicBoolean(false)
            val assigned = java.util.concurrent.atomic.AtomicBoolean(false)
            val failAssignment = !dark
            val transport = FamilyTransport { path, _, body ->
                val result = when (path) {
                    "/v1/children" -> JSONObject().put("children", JSONArray().apply {
                        if (created.get()) put(JSONObject().put("child_id",profileId.toString()).put("display_name","Perfil teste"))
                    })
                    "/v1/links" -> JSONObject().put("links", JSONArray().apply {
                        if (approved.get()) put(JSONObject().put("role","parent").put("link_id",linkId.toString())
                            .put("child_id",if (assigned.get()) profileId.toString() else JSONObject.NULL)
                            .put("revision", JSONObject.NULL).put("applied_revision", JSONObject.NULL))
                    })
                    "/v1/children/create" -> {
                        check(JSONObject(requireNotNull(body)).getString("displayName") == "Perfil teste")
                        check(created.compareAndSet(false,true))
                        JSONObject().put("childId",profileId.toString()).put("displayName","Perfil teste")
                    }
                    "/v1/pairing/invite" -> {
                        check(created.get() && issued.compareAndSet(false,true))
                        JSONObject().put("inviteId",inviteId.toString()).put("token","U".repeat(32)).put("expiresInSeconds",300)
                    }
                    "/v1/pairing/approve" -> {
                        check(issued.get() && approved.compareAndSet(false,true))
                        check(JSONObject(requireNotNull(body)).getString("inviteId") == inviteId.toString())
                        JSONObject().put("state","approved").put("linkId",linkId.toString())
                    }
                    "/v1/children/assign" -> {
                        check(approved.get())
                        val args = JSONObject(requireNotNull(body))
                        check(args.getString("childId") == profileId.toString() && args.getString("linkId") == linkId.toString())
                        if (failAssignment) throw java.net.SocketTimeoutException()
                        check(assigned.compareAndSet(false,true))
                        JSONObject().put("assigned",true)
                    }
                    else -> error("Unexpected fixture request: $path")
                }
                FamilyResponse(200,result.toString())
            }
            clear()
            try {
                prefs.edit().putBoolean("dark",dark).commit()
                identity.getDeclaredMethod("setClient",FamilyClient::class.java).apply { isAccessible=true }
                    .invoke(instance,FamilyClient(transport) { "fixture-only" })
                identity.getDeclaredMethod("setRole",FamilyRole::class.java).apply { isAccessible=true }.invoke(instance,FamilyRole.PARENT)
                ActivityScenario.launch<Activity>(launcher).use {
                    tap("Limite diário")
                    ready("0 aparelhos vinculados")
                    tap("Vincular aparelho")
                    ready("Adicionar perfil")
                    ui.onNodeWithText("Gerar QR Code").assertDoesNotExist()
                    save("first-link-empty-$theme")
                    tap("Adicionar perfil")
                    ui.onNodeWithTag("profile_name").assertExists()
                    tap("Cancelar")
                    ready("Adicionar perfil")
                    assertFalse(created.get())
                    tap("Adicionar perfil")
                    ui.onNodeWithTag("profile_name").performTextInput("Perfil teste")
                    tap("Salvar")
                    ready("Perfil escolhido")
                    save("first-link-chosen-$theme")
                    assertTrue(created.get())
                    tap("Escolher outro perfil")
                    ready("Escolha o perfil")
                    tap("Perfil teste")
                    ready("Perfil escolhido")
                    ui.onNodeWithText("Gerar QR Code").assertIsEnabled().performClick()
                    ui.waitUntil(10000) { issued.get() }
                    ready("Confirmar após aceite no aparelho")
                    ui.onNodeWithText("Confirmar após aceite no aparelho").performScrollTo().assertIsEnabled().performClick()
                    ready(if (failAssignment) "Aparelho vinculado; associação não confirmada. Atualize os dados."
                        else "Aparelho vinculado ao perfil.")
                    assertTrue(approved.get())
                    assertEquals(!failAssignment,assigned.get())
                    ui.onNodeWithTag("invite_qr", useUnmergedTree=true).assertDoesNotExist()
                }
            } finally { clear(); prefs.edit().remove("dark").commit() }
        }
    }

    @Test fun changePin() {
        assumeTrue(BuildConfig.FAMILY_STAGING && BuildConfig.FAMILY_COMMERCIAL_ORIGIN.isBlank())
        val pins = ParentPinStore(context)
        assertFalse("Requires clean emulator", pins.configured())
        val prefs = context.getSharedPreferences("staging_appearance", Context.MODE_PRIVATE)
        val launcher = requireNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
        for (dark in listOf(true, false)) {
            val theme = if (dark) "dark" else "light"
            val session = CommercialFamilySession(FamilyRole.PARENT, "P".repeat(43), Instant.now().plusSeconds(300))
            val local = FamilyClient(FamilyTransport { path, _, _ ->
                FamilyResponse(200, when(path) {
                    "/v1/links" -> """{"links":[]}"""
                    "/v1/children" -> """{"children":[]}"""
                    else -> error("Unexpected request")
                })
            }) { "fixture-only" }
            val old = "492815"
            val new = "826194"
            var record = requireNotNull(pins.save(old))
            try {
                prefs.edit().putBoolean("dark", dark).commit()
                clear()
                identity.getDeclaredMethod("setClient", FamilyClient::class.java).apply { isAccessible = true }.invoke(instance, local)
                identity.getDeclaredMethod("setRole", FamilyRole::class.java).apply { isAccessible = true }.invoke(instance, session.role)
                identity.getDeclaredMethod("setCommercialSession", CommercialFamilySession::class.java)
                    .apply { isAccessible = true }.invoke(instance, session)
                ActivityScenario.launch<Activity>(launcher).use { scenario ->
                    lateinit var gate: CommercialParentAccess
                    scenario.onActivity {
                        gate = it.javaClass.getDeclaredMethod("getCommercialGate").apply { isAccessible = true }
                            .invoke(it) as CommercialParentAccess
                    }
                    assertTrue(gate.verify(old) is PinResult.Success)
                    val child = CommercialFamilySession(FamilyRole.DEVICE, "D".repeat(43), session.expiresAt)
                    val expired = CommercialFamilySession(FamilyRole.PARENT, "E".repeat(43), Instant.EPOCH)
                    for (invalid in listOf(child, expired)) {
                        assertEquals(PinResult.Unavailable, gate.changePin(invalid, old, new, new) { true })
                    }
                    assertEquals(PinResult.Unavailable, gate.changePin(session, old, new, new) { false })
                    assertTrue(pins.matchesRecord(record))
                    tap("Ajustes")
                    tap("Alterar PIN")
                    scenario.onActivity { assertTrue(it.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0) }
                    save("pin-parent-$theme")
                    fun enter(tag: String, value: String) {
                        ui.onNodeWithTag("pin_$tag").performTextReplacement(value)
                    }
                    fun submit() = ui.onNodeWithText("Salvar PIN").performScrollTo().assertIsEnabled().performClick()
                    enter("current", "401526")
                    enter("new","123456")
                    ui.onNodeWithText("Salvar PIN").assertIsNotEnabled()
                    enter("new",new)
                    enter("repeat",old)
                    ui.onNodeWithText("Salvar PIN").assertIsNotEnabled()
                    enter("repeat",new)
                    submit()
                    ready("PIN atual incorreto. Tentativas restantes: 4.")
                    assertTrue(gate.authorized(session))
                    assertTrue(pins.matchesRecord(record))
                    enter("current",old)
                    enter("new",new)
                    enter("repeat",new)
                    submit()
                    ready("PIN alterado neste aparelho.")
                    assertFalse(pins.matchesRecord(record))
                    assertTrue(pins.verify(old) is PinResult.Incorrect)
                    record = (pins.verify(new) as PinResult.Success).recordId
                    assertTrue(gate.authorized(session))
                    assertSame(session, identity.getDeclaredMethod("getCommercialSession").apply { isAccessible = true }.invoke(instance))
                    save("pin-success-$theme")
                    scenario.onActivity { (it as ComponentActivity).onBackPressedDispatcher.onBackPressed() }
                    tap("Conta")
                    ready("Responsável")
                }
            } finally {
                clear()
                prefs.edit().remove("dark").commit()
                pins.remove(record)
            }
        }
    }

    @Test fun parentJourney() = journey(FamilyRole.PARENT)
    @Test fun childJourney() = journey(FamilyRole.DEVICE)

    private fun journey(role: FamilyRole) {
        assumeTrue(BuildConfig.FAMILY_STAGING && BuildConfig.FAMILY_COMMERCIAL_ORIGIN.isBlank())
        val prefs = context.getSharedPreferences("staging_appearance", Context.MODE_PRIVATE)
        val launcher = requireNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
        for (dark in listOf(true, false)) {
            val theme = if (dark) "dark" else "light"
            val names = mutableListOf("Lara", "Lucas", "Sofia")
            val ids = List(4) { UUID.nameUUIDFromBytes("person$it".toByteArray()).toString() }
            val links = List(3) { UUID.nameUUIDFromBytes("device$it".toByteArray()).toString() }
            val inviteRequested = AtomicReference(false)
            val submitted = AtomicReference<JSONObject?>()
            val bonus = AtomicReference<JSONObject?>()
            val today = LocalDate.now(java.time.ZoneOffset.UTC)
            val night = AtomicReference<JSONObject?>()
            val failOnce = java.util.concurrent.atomic.AtomicBoolean(true)
            val transport = FamilyTransport { path, _, body ->
                val response = when (path) {
                    "/v1/children" -> JSONObject().put("children", JSONArray().apply {
                        names.forEachIndexed { i, n -> put(JSONObject().put("child_id", ids[i]).put("display_name", n)) }
                    })
                    "/v1/links" -> JSONObject().put("links", JSONArray().apply {
                        if (role == FamilyRole.PARENT) links.forEachIndexed { i, id ->
                            val saved = night.get()?.takeIf { it.getString("linkId") == id }
                            val award = bonus.get()?.takeIf { i == 2 }
                            val waiting = submitted.get()?.optString("linkId") == id
                            put(JSONObject().put("role","parent").put("link_id",id).put("child_id",ids[i])
                                .put("revision",if (waiting || saved != null || award != null) "2" else "1").put("applied_revision",if (saved != null) "2" else "1")
                                .put("bonus_capable", i == 2).put("server_time", Instant.now().toString())
                                .put("eligible_day", if (i == 2 && award == null) today.toString() else JSONObject.NULL)
                                .put("bonus_minutes",award?.getInt("minutes") ?: 0)
                                .put("bonus_date",today.toString()).put("grant_zone","UTC")
                                .put("bonus_until",today.plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toString())
                                .put("limit_minutes", if (waiting) 135 else 120)
                                .put("schedule_enabled",saved != null).put("day_mask",saved?.getInt("dayMask") ?: 127)
                                .put("start_minute",1320).put("end_minute",420).put("manual_pause",i==1 && saved == null)
                                .put("used_seconds",listOf(2520,2520,7200)[i])
                                .put("status",if (i==0) "counting" else "blocked")
                                .put("reported_at",Instant.now().minusSeconds(1).toString()))
                        }
                    })
                    "/v1/children/create" -> {
                        names.add(JSONObject(requireNotNull(body)).getString("displayName"))
                        JSONObject().put("childId", ids.last()).put("displayName", names.last())
                    }
                    "/v1/children/rename" -> {
                        val edit = JSONObject(requireNotNull(body))
                        names[ids.indexOf(edit.getString("childId"))] = edit.getString("displayName")
                        JSONObject().put("updated", true)
                    }
                    "/v1/pairing/invite" -> {
                        inviteRequested.set(true)
                        JSONObject().put("inviteId", UUID.randomUUID().toString())
                            .put("token","Q".repeat(32)).put("expiresInSeconds",300)
                    }
                    "/v1/bonus" -> {
                        check(bonus.compareAndSet(null,JSONObject(requireNotNull(body))))
                        JSONObject().put("status","pending_device_confirmation").put("revision","2")
                    }
                    "/v1/policy" -> {
                        val request = JSONObject(requireNotNull(body))
                        if (request.getBoolean("scheduleEnabled")) {
                            if (failOnce.getAndSet(false)) throw java.net.SocketTimeoutException()
                            night.set(request)
                        } else submitted.set(request)
                        JSONObject().put("status","pending_device_confirmation").put("revision","2")
                    }
                    else -> error("Unexpected fixture endpoint")
                }
                FamilyResponse(200, response.toString())
            }
            clear()
            try {
                prefs.edit().putBoolean("dark", dark).commit()
                val client = FamilyClient(transport) { "fixture-only" }
                if (role == FamilyRole.PARENT) {
                    assertEquals(300, client.issueInvite().expiresInSeconds)
                    inviteRequested.set(false)
                }
                identity.getDeclaredMethod("setClient", FamilyClient::class.java).apply { isAccessible = true }
                    .invoke(instance, client)
                identity.getDeclaredMethod("setRole", FamilyRole::class.java).apply { isAccessible = true }.invoke(instance, role)
                ActivityScenario.launch<Activity>(launcher).use { scenario ->
                    fun back() = scenario.onActivity { (it as ComponentActivity).onBackPressedDispatcher.onBackPressed() }
                    if (role == FamilyRole.DEVICE) {
                        ready("Ler QR Code")
                    ui.onNodeWithTag("owner_tabs").assertDoesNotExist()
                        ui.onNodeWithText("Vincular").assertIsNotEnabled()
                        ui.onNodeWithText("Família").assertDoesNotExist()
                        save("pair-child-$theme")
                        // Exercise the actual presentation separately. No service, VPN or policy is started.
                        for (blocked in listOf(false,true)) {
                            scenario.onActivity { activity ->
                                (activity as ComponentActivity).setContent {
                                    WiFiLimitTheme(dark) {
                                        Surface(Modifier.fillMaxSize()) {
                                            Column(Modifier.safeDrawingPadding().padding(16.dp)) {
                                                V1Header("Meu tempo", dark)
                                                ChildTime(DailyQuota(LocalDate.now(),120,if (blocked) 7200000L else 2520000L),
                                                    blocked, if (blocked) "Wi-Fi bloqueado" else "Wi-Fi livre")
                                            }
                                        }
                                    }
                                }
                            }
                            ready(if (blocked) "Wi-Fi bloqueado" else "Wi-Fi livre")
                            ui.onNodeWithText(if (blocked) "0%" else "65%", useUnmergedTree = true).assertExists()
                            ui.onNodeWithText("Salvar limite").assertDoesNotExist()
                            ui.onNodeWithText("Pausar Wi-Fi").assertDoesNotExist()
                            save("child-" + (if (blocked) "blocked" else "available") + "-$theme")
                        }
                    } else {
                        tap("Ajustes")
                        tap("Conta")
                        ready("Responsável")
                        save("account-parent-$theme")
                        ui.onNodeWithText("Sair da conta").assertIsEnabled().performClick()
                        tap("Cancelar")
                        back()
                        back()
                        tap("Limite diário")
                        ready("Lara")
                        save("limits-$theme")
                        tap("Sofia")
                        tap("Tempo extra hoje")
                        tap("30 min")
                        save("bonus-$theme", true)
                        tap("Fechar")
                        assertNull(bonus.get())
                        tap("Tempo extra hoje")
                        tap("30 min")
                        tap("Adicionar")
                        ready("Aguardando confirmação")
                        val award = requireNotNull(bonus.get())
                        assertEquals(30,award.getInt("minutes"))
                        assertEquals(links[2],award.getString("linkId"))
                        assertFalse(award.has("limitMinutes"))
                        save("bonus-pending-$theme")
                        back()
                        tap("Lucas")
                        ui.onNodeWithContentDescription("Pausar Wi-Fi de Lucas").assertIsOn()
                        ui.onNodeWithText("65%", useUnmergedTree = true).assertExists()
                        save("blocked-$theme")
                        ui.onNodeWithText("Agendamento").performScrollTo().performClick()
                        ui.onNodeWithText("Sempre").assertIsSelected()
                        tap("Por horário")
                        ui.onNodeWithText("Salvar bloqueio").assertIsNotEnabled()
                        tap("Seg")
                        tap("Sex")
                        ui.onNodeWithText("Termina no dia seguinte.").assertIsDisplayed()
                        save("family-schedule-$theme")
                        fun submitPlan() = ui.onNodeWithText("Salvar bloqueio").performScrollTo().performClick()
                        submitPlan()
                        tap("Cancelar")
                        assertNull(night.get())
                        submitPlan()
                        tap("Confirmar")
                        ready("Atualizar")
                        assertNull(night.get())
                        ui.onNodeWithText("Salvar bloqueio").assertIsNotEnabled()
                        tap("Atualizar")
                        ui.waitUntil(10000) { ui.onAllNodesWithText("Atualizar").fetchSemanticsNodes().isEmpty() }
                        submitPlan()
                        tap("Confirmar")
                        ready("Horário configurado · A pausa manual tem prioridade.")
                        ui.onNodeWithText("Regra enviada.", substring = true).assertDoesNotExist()
                        save("schedule-readback-$theme")
                        val sent = requireNotNull(night.get())
                        assertEquals(links[1], sent.getString("linkId"))
                        assertEquals(1L, sent.getLong("expectedRevision"))
                        assertEquals(120, sent.getInt("limitMinutes"))
                        assertEquals(17, sent.getInt("dayMask"))
                        assertEquals(1320, sent.getInt("startMinute"))
                        assertEquals(420, sent.getInt("endMinute"))
                        assertFalse(sent.getBoolean("manualPause"))
                        ui.onNodeWithText("Agendamento").performScrollTo().performClick()
                        ui.onNodeWithText("Sex").assertIsSelected()
                        ui.onNodeWithText("Salvar bloqueio").assertIsNotEnabled()
                        back()
                        back()
                        tap("Lara")
                        ui.onNodeWithContentDescription("Pausar Wi-Fi de Lara").assertIsOff()
                        ui.onNodeWithText("Regra enviada.", substring = true).assertDoesNotExist()
                        save("available-$theme")
                        tap("Tempo extra hoje")
                        ui.onNodeWithText("Adicionar").assertIsNotEnabled()
                        save("extra-$theme", true)
                        tap("Fechar")
                        back()
                        back()
                        tap("Família")
                        ready("Lara")
                        save("family-$theme")
                        tap("+  Adicionar perfil")
                        ui.onNodeWithTag("profile_name").performTextInput("Miguel")
                        save("add-$theme", true)
                        tap("Salvar")
                        ready("Perfil")
                        back()
                        tap("Lara")
                        save("profile-$theme")
                        ui.onNodeWithContentDescription("Editar perfil").performClick()
                        save("edit-$theme", true)
                        ui.onNodeWithTag("profile_name").performTextReplacement("Lara M")
                        tap("Salvar")
                        ready("Lara M")
                        tap("Aparelho")
                        ui.onNodeWithContentDescription("Aumentar limite").performClick()
                        tap("Salvar limite")
                        ready("Aguardando confirmação")
                        val policy = requireNotNull(submitted.get())
                        assertEquals(links.first(), policy.getString("linkId"))
                        assertEquals(135, policy.getInt("limitMinutes"))
                        assertFalse(policy.getBoolean("manualPause"))
                        back()
                        tap("+  Vincular aparelho")
                        save("pair-parent-$theme")
                        ui.onNodeWithText("Gerar QR Code").assertIsEnabled().performClick()
                        ui.waitUntil(10000) { inviteRequested.get() }
                        ui.waitUntil(15000) {
                            ui.onAllNodesWithTag("invite_qr", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() ||
                                ui.onAllNodesWithText("Sem confirmação do servidor", substring = true).fetchSemanticsNodes().isNotEmpty() ||
                                ui.onAllNodesWithText("Operação não confirmada", substring = true).fetchSemanticsNodes().isNotEmpty()
                        }
                        ui.onNodeWithText("Sem confirmação do servidor", substring = true).assertDoesNotExist()
                        ui.onNodeWithText("Operação não confirmada", substring = true).assertDoesNotExist()
                        ui.onNodeWithTag("invite_qr", useUnmergedTree = true).assertExists().performScrollTo().assertIsDisplayed()
                        ui.onNodeWithText("Copiar convite").assertExists().performScrollTo().assertIsDisplayed()
                        scenario.onActivity {
                            assertTrue(it.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
                        }
                        // Never capture or export an invitation, even from this synthetic transport.
                    }
                }
            } finally {
                clear()
                prefs.edit().remove("dark").commit()
            }
        }
    }
}
