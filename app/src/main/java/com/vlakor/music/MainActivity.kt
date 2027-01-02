package com.vlakor.music

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.vlakor.music.data.network.LoginRequest
import com.vlakor.music.data.network.ServerApi
import com.vlakor.music.data.network.ServerApiFactory
import com.vlakor.music.data.network.ServerInfo
import com.vlakor.music.data.network.ServerUrl
import com.vlakor.music.data.security.SecureTokenStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = getSharedPreferences("music_app", MODE_PRIVATE)
        val tokenStore = SecureTokenStore(this)

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ServerSetupScreen(preferences, tokenStore)
                }
            }
        }
    }
}

@Composable
private fun ServerSetupScreen(
    preferences: android.content.SharedPreferences,
    tokenStore: SecureTokenStore
) {
    val scope = rememberCoroutineScope()
    var serverUrl by remember {
        mutableStateOf(preferences.getString("server_url", "") ?: "")
    }
    var username by remember {
        mutableStateOf(preferences.getString("username", "") ?: "")
    }
    var password by remember { mutableStateOf("") }
    var serverInfo by remember { mutableStateOf<ServerInfo?>(null) }
    var api by remember { mutableStateOf<ServerApi?>(null) }
    var accessToken by remember { mutableStateOf<String?>(null) }
    var signedInUser by remember { mutableStateOf<String?>(null) }
    var isConnected by remember { mutableStateOf(false) }
    var busyAction by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }

    fun showError(error: Throwable, fallback: String) {
        messageIsError = true
        message = when (error) {
            is HttpException -> when (error.code()) {
                401 -> "Сервер не принял учётные данные. Проверьте логин и пароль."
                429 -> "Слишком много попыток. Немного подождите и повторите."
                else -> "Ошибка сервера (HTTP " + error.code() + ")."
            }
            is IOException -> "Не удалось связаться с сервером. Проверьте адрес и интернет-соединение."
            else -> error.message?.takeIf { it.isNotBlank() } ?: fallback
        }
    }

    LaunchedEffect(Unit) {
        val savedUrl = preferences.getString("server_url", null)
        if (!savedUrl.isNullOrBlank()) {
            busyAction = "restore"
            try {
                val normalizedUrl = ServerUrl.normalize(savedUrl)
                val restoredApi = ServerApiFactory.create(normalizedUrl)
                val info = withContext(Dispatchers.IO) { restoredApi.getServerInfo() }
                val savedServerId = preferences.getString("server_id", null)

                if (savedServerId != null && savedServerId != info.serverId) {
                    throw IllegalStateException(
                        "Сервер по сохранённому адресу изменился. Проверьте адрес перед входом."
                    )
                }

                preferences.edit()
                    .putString("server_url", normalizedUrl)
                    .putString("server_id", info.serverId)
                    .apply()
                serverUrl = normalizedUrl
                serverInfo = info
                api = restoredApi
                isConnected = true

                val savedToken = try {
                    withContext(Dispatchers.IO) { tokenStore.read() }
                } catch (_: Exception) {
                    withContext(Dispatchers.IO) { tokenStore.clear() }
                    null
                }

                if (!savedToken.isNullOrBlank()) {
                    try {
                        val session = withContext(Dispatchers.IO) {
                            restoredApi.getCurrentSession("Bearer " + savedToken)
                        }
                        accessToken = savedToken
                        signedInUser = session.user.username
                        username = session.user.username
                        preferences.edit()
                            .putString("username", session.user.username)
                            .putString("device_id", session.session.deviceId)
                            .apply()
                    } catch (error: HttpException) {
                        if (error.code() == 401) {
                            withContext(Dispatchers.IO) { tokenStore.clear() }
                            message = "Сессия истекла. Войдите снова."
                        } else {
                            showError(error, "Не удалось восстановить сессию.")
                        }
                        messageIsError = error.code() != 401
                    }
                }
            } catch (error: Exception) {
                isConnected = false
                serverInfo = null
                api = null
                showError(error, "Не удалось проверить сохранённый сервер.")
            } finally {
                busyAction = null
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("Music", style = MaterialTheme.typography.headlineLarge)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            "Подключение к личному музыкальному серверу",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(24.dp))

        if (signedInUser != null) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Вход выполнен", style = MaterialTheme.typography.titleMedium)
                    Text(signedInUser ?: "")
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Сервер: " + (serverInfo?.applicationVersion ?: "подключён"))
                    Text("API: " + (serverInfo?.apiVersion ?: ""))
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            val currentApi = api
                            val currentToken = accessToken
                            scope.launch {
                                busyAction = "logout"
                                var serverConfirmed = false
                                try {
                                    if (currentApi != null && currentToken != null) {
                                        withContext(Dispatchers.IO) {
                                            val response = currentApi.logout("Bearer " + currentToken)
                                            if (!response.isSuccessful) {
                                                throw IOException("HTTP " + response.code())
                                            }
                                        }
                                        serverConfirmed = true
                                    }
                                } catch (_: Exception) {
                                    serverConfirmed = false
                                } finally {
                                    withContext(Dispatchers.IO) { tokenStore.clear() }
                                    accessToken = null
                                    signedInUser = null
                                    password = ""
                                    busyAction = null
                                    messageIsError = !serverConfirmed
                                    message = if (serverConfirmed) {
                                        "Сессия завершена."
                                    } else {
                                        "Токен удалён с устройства, но сервер не подтвердил завершение сессии."
                                    }
                                }
                            }
                        },
                        enabled = busyAction == null
                    ) {
                        Text(if (busyAction == "logout") "Выход…" else "Выйти")
                    }
                }
            }
        } else {
            OutlinedTextField(
                value = serverUrl,
                onValueChange = {
                    serverUrl = it
                    isConnected = false
                    serverInfo = null
                    api = null
                    message = null
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("HTTPS-адрес сервера") },
                placeholder = { Text("https://music.example.com") },
                singleLine = true,
                enabled = busyAction == null
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = {
                    scope.launch {
                        busyAction = "connect"
                        message = null
                        messageIsError = false
                        isConnected = false
                        try {
                            val normalizedUrl = ServerUrl.normalize(serverUrl)
                            val newApi = ServerApiFactory.create(normalizedUrl)
                            val info = withContext(Dispatchers.IO) { newApi.getServerInfo() }

                            val oldServerId = preferences.getString("server_id", null)
                            if (oldServerId != null && oldServerId != info.serverId) {
                                withContext(Dispatchers.IO) { tokenStore.clear() }
                                preferences.edit().remove("device_id").apply()
                                accessToken = null
                                signedInUser = null
                            }

                            preferences.edit()
                                .putString("server_url", normalizedUrl)
                                .putString("server_id", info.serverId)
                                .apply()
                            serverUrl = normalizedUrl
                            serverInfo = info
                            api = newApi
                            isConnected = true
                            message = "Сервер найден. Теперь можно войти."
                        } catch (error: Exception) {
                            showError(error, "Не удалось подключиться к серверу.")
                        } finally {
                            busyAction = null
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = busyAction == null && serverUrl.isNotBlank()
            ) {
                if (busyAction == "connect" || busyAction == "restore") {
                    CircularProgressIndicator()
                } else {
                    Text("Проверить подключение")
                }
            }

            if (isConnected && serverInfo != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Сервер доступен", style = MaterialTheme.typography.titleMedium)
                        Text("Версия: " + serverInfo!!.applicationVersion)
                        Text("API: " + serverInfo!!.apiVersion)
                        Text("ID: " + serverInfo!!.serverId.take(8) + "…")
                        if (serverInfo!!.capabilities.isNotEmpty()) {
                            Text("Возможности: " + serverInfo!!.capabilities.joinToString())
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Логин") },
                    singleLine = true,
                    enabled = busyAction == null
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Пароль") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    enabled = busyAction == null
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        val currentApi = api
                        if (currentApi == null) return@Button
                        scope.launch {
                            busyAction = "login"
                            message = null
                            messageIsError = false
                            try {
                                val deviceName = (Build.MANUFACTURER + " " + Build.MODEL)
                                    .trim()
                                    .take(120)
                                val deviceId = preferences.getString("device_id", null)
                                val result = withContext(Dispatchers.IO) {
                                    currentApi.login(
                                        LoginRequest(
                                            username = username.trim(),
                                            password = password,
                                            deviceName = deviceName,
                                            deviceId = deviceId
                                        )
                                    )
                                }
                                val token = result.accessToken
                                require(result.tokenType.equals("Bearer", ignoreCase = true) &&
                                    !token.isNullOrBlank()) {
                                    "Сервер не вернул bearer-токен для нативного приложения."
                                }
                                withContext(Dispatchers.IO) { tokenStore.write(token) }
                                preferences.edit()
                                    .putString("username", result.user.username)
                                    .putString("device_id", result.session.deviceId)
                                    .apply()
                                accessToken = token
                                signedInUser = result.user.username
                                username = result.user.username
                                password = ""
                                message = "Вход выполнен."
                            } catch (error: Exception) {
                                showError(error, "Не удалось выполнить вход.")
                            } finally {
                                busyAction = null
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = busyAction == null && username.isNotBlank() && password.isNotEmpty()
                ) {
                    if (busyAction == "login") {
                        CircularProgressIndicator()
                    } else {
                        Text("Войти")
                    }
                }
            }
        }

        if (message != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = message ?: "",
                color = if (messageIsError) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium
            )
        }

        if (busyAction == "restore") {
            Spacer(modifier = Modifier.height(16.dp))
            Text("Проверяем сохранённое подключение…")
        }
    }
}
