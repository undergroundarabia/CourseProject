package ru.holodos.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import kotlinx.coroutines.*
import org.json.JSONObject
import ru.holodos.app.HolodOSApplication
import ru.holodos.app.data.cloud.*

val CurrentFamily = staticCompositionLocalOf<FamilySync?> { null }

class Accounts(private val app: HolodOSApplication) : ViewModel() {
    var api by mutableStateOf<FamilyApi?>(null)
    var connected by mutableStateOf<FamilySync?>(null)
    var message by mutableStateOf("")
    var busy by mutableStateOf(false)
    private var store = ViewModelStore()
    var vm: HolodViewModel? = null
    private var loop: Job? = null

    fun runRequest(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = ""
        viewModelScope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                message = if (e is java.io.IOException) "Нет связи с сервером"
                    else e.message ?: "Проверьте данные"
            } finally { busy = false }
        }
    }

    suspend fun open(client: FamilyApi, data: JSONObject) {
        api = client
        if (!data.has("family")) return
        val session = FamilySync(app,client,data)
        try { session.connect(data) } catch (e: Exception) { session.db.close(); throw e }
        vm = ViewModelProvider(store,HolodViewModelFactory(session.repo))[HolodViewModel::class.java]
        vm!!.login(session.profile)
        connected = session
        loop = viewModelScope.launch {
            while (isActive) {
                delay(4000)
                if (session.conflict.value) continue
                try { session.sync() }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { session.status.value = "Нет связи" }
            }
        }
    }

    fun exit() = runRequest {
        loop?.cancelAndJoin()
        val session = connected
        store.clear()
        store = ViewModelStore()
        vm = null
        connected = null
        runCatching { session?.sync() }
        session?.db?.close()
        runCatching { api?.call("logout") }
        api = null
    }
    override fun onCleared() {
        loop?.cancel()
        store.clear()
        connected?.db?.close()
    }
}

@Composable
fun AccountRoot(app: HolodOSApplication, demo: HolodViewModel, notify: () -> Unit) {
    val accounts: Accounts = androidx.lifecycle.viewmodel.compose.viewModel {
        Accounts(app)
    }
    var form by remember { mutableStateOf(false) }
    val session = accounts.connected
    if (session != null) {
        CompositionLocalProvider(CurrentFamily provides session) {
            HolodOSApp(accounts.vm!!,notify,onExit={ form=false; accounts.exit() })
        }
        return
    }
    if (!form && accounts.api == null) {
        HolodOSApp(demo, notify, onAccount={ form=true })
        return
    }
    var register by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var household by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var cloud by remember { mutableStateOf(app.supabaseConfig.isConfigured) }
    val client = accounts.api
    androidx.activity.compose.BackHandler(enabled = !accounts.busy) {
        if (register && client == null) register = false
        else { form = false; accounts.exit() }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement=Arrangement.spacedBy(14.dp)) {
        KitchenTitle()
        if (client == null) {
            Text(if (register) "Новый аккаунт" else "Вход в аккаунт",style=MaterialTheme.typography.titleLarge)
            if (app.supabaseConfig.isConfigured) {
                FilterChip(cloud,{cloud=!cloud},{ Text(if (cloud) "Supabase" else "Локальный сервер") })
            }
            if (register) OutlinedTextField(name,{name=it.take(50)},Modifier.fillMaxWidth(),label={Text("Имя")},singleLine=true)
            OutlinedTextField(email,{email=it.trim()},Modifier.fillMaxWidth(),label={Text("Электронная почта")},singleLine=true)
            OutlinedTextField(password,{password=it},Modifier.fillMaxWidth(),label={Text("Пароль, от 8 символов")},
                singleLine=true,visualTransformation=PasswordVisualTransformation())
            Button({
                accounts.runRequest {
                    val api = FamilyApi(app,cloud)
                    api.login(email,password,name.trim(),register)
                    password=""
                    accounts.open(api,api.call("load"))
                }
            },Modifier.fillMaxWidth(),enabled=!accounts.busy && email.contains("@") && password.length>=8 && (!register || name.isNotBlank())) {
                Text(if (register) "Зарегистрироваться" else "Войти")
            }
            TextButton({register=!register; accounts.message=""},enabled=!accounts.busy) {
                Text(if (register) "Уже есть аккаунт" else "Создать аккаунт")
            }
        } else {
            Text("Семейный холодильник",style=MaterialTheme.typography.titleLarge)
            OutlinedTextField(household,{household=it.take(64)},Modifier.fillMaxWidth(),label={Text("Название семьи")},singleLine=true)
            Button({accounts.runRequest { accounts.open(client,client.call("create",JSONObject().put("name",household.trim()))) }},
                Modifier.fillMaxWidth(),enabled=!accounts.busy && household.isNotBlank()) {Text("Создать семью")}
            HorizontalDivider()
            OutlinedTextField(code,{code=it.trim()},Modifier.fillMaxWidth(),label={Text("Код приглашения")},singleLine=true)
            OutlinedButton({accounts.runRequest { accounts.open(client,client.call("join",JSONObject().put("code",code))) }},
                Modifier.fillMaxWidth(),enabled=!accounts.busy && code.isNotBlank()) {Text("Присоединиться")}
        }
        if (accounts.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (accounts.message.isNotEmpty()) Text(accounts.message,color=MaterialTheme.colorScheme.error)
        TextButton({form=false; accounts.exit()},enabled=!accounts.busy) {Text("Назад")}
    }
}

@Composable
fun SyncControls(sync: FamilySync) {
    val status by sync.status.collectAsState()
    val conflict by sync.conflict.collectAsState()
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    Text(status)
    fun run(discard: Boolean) {
        scope.launch {
            try { sync.sync(discard) } catch (_: Exception) { sync.status.value="Нет связи с сервером" }
        }
    }
    OutlinedButton({ if (conflict) confirm=true else run(false) },Modifier.fillMaxWidth()) {
        Text(if (conflict) "Разрешить конфликт" else "Синхронизировать")
    }
    if (confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Загрузить данные семьи?")},
        text={Text("Местные изменения в запасах, покупках и истории будут потеряны.")},
        confirmButton={TextButton({confirm=false;run(true)}){Text("Загрузить")}},
        dismissButton={TextButton({confirm=false}){Text("Отмена")}})
}
