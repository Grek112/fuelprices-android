
package com.example.degvielascenas

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import retrofit2.HttpException

@Composable
fun AuthProfileScreen(
    currentUser: AuthUserDto?,
    onLoggedIn: (AuthUserDto) -> Unit,
    onLogout: () -> Unit
) {

    var registering by rememberSaveable {
        mutableStateOf(false)
    }

    var username by rememberSaveable {
        mutableStateOf("")
    }

    var email by rememberSaveable {
        mutableStateOf("")
    }

    var password by remember {
        mutableStateOf("")
    }

    var passwordVisible by rememberSaveable {
        mutableStateOf(false)
    }

    var loading by remember {
        mutableStateOf(false)
    }

    var error by remember {
        mutableStateOf<String?>(null)
    }

    var message by remember {
        mutableStateOf<String?>(null)
    }

    val scope = rememberCoroutineScope()
    var deleteSelf by remember(currentUser?.id) { mutableStateOf(false) }
    if (deleteSelf && currentUser != null) {
        AccountDeletionDialog(currentUser.username, targetId = null, onDismiss = { deleteSelf = false },
            onDeleted = {
                deleteSelf = false
                ApiClient.authToken = null
                email = ""
                password = ""
                registering = false
                error = null
                message = "Konts ir dzēsts."
                onLogout()
            })
    }
    var showPriceHistory by rememberSaveable(currentUser?.id) { mutableStateOf(false) }
    var showAdmin by rememberSaveable(currentUser?.id) { mutableStateOf(false) }
    var adminCatalog by rememberSaveable(currentUser?.id) { mutableStateOf(0) }
    if (adminCatalog == 3 && currentUser?.role == "ADMIN") {
        AdminPriceScreen(onBack = { adminCatalog = 0 })
        return
    }
    if (adminCatalog != 0 && currentUser?.role == "ADMIN") {
        AdminCatalogScreen(promotionsMode = adminCatalog == 2, onBack = { adminCatalog = 0 })
        return
    }
    var selfEdit by remember(currentUser?.id) { mutableStateOf(0) }
    if (selfEdit != 0 && currentUser != null) {
        SelfProfileEditScreen(currentUser, selfEdit == 2, onBack = { selfEdit = 0 }, onSaved = { loginEmail ->
            selfEdit = 0
            email = loginEmail
            password = ""
            error = null
            message = "Izmaiņas saglabātas. Lūdzu, pieslēdzieties vēlreiz."
            registering = false
            ApiClient.authToken = null
            onLogout()
        })
        return
    }
    if (showAdmin && currentUser?.role == "ADMIN") {
        AdminUsersScreen(currentUser, onBack = { showAdmin = false })
        return
    }
    if (showPriceHistory && currentUser != null) {
        ProfilePriceHistoryScreen(currentUser, onBack = { showPriceHistory = false })
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {

        Text(
            text = "Profils",
            style = MaterialTheme.typography.headlineMedium
        )

        if (currentUser != null) {

            val user = currentUser!!

            SelfProfileOverview(user)
            SelfProfileAction("Rediģēt profilu", "Lietotājvārds un e-pasts", "✎") { selfEdit = 1 }
            SelfProfileAction("Mainīt paroli", "Konta drošība", "●") { selfEdit = 2 }

            ProfileHistoryEntry(user, onClick = { showPriceHistory = true })
            if (user.role == "ADMIN") {
                Text("Sistēmas pārvaldība", style = MaterialTheme.typography.titleMedium)
                SelfProfileAction("DUS pārvaldība", "Pievienot un rediģēt DUS", "⛽") { adminCatalog = 1 }
                SelfProfileAction("Cenu pārvaldība", "Pārbaudīt un labot degvielas cenas", "€") { adminCatalog = 3 }
                SelfProfileAction("Akciju pārvaldība", "Pievienot, rediģēt un dzēst akcijas", "%") { adminCatalog = 2 }
                ElevatedCard(onClick = { showAdmin = true }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("♙", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)) {
                            Text("Lietotāju pārvaldība", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Text("Konti, cenu vēsture un izlase", style = MaterialTheme.typography.bodySmall)
                        }
                        Text("›", style = MaterialTheme.typography.headlineSmall)
                    }
                }
            }

            Button(
                onClick = {
                    ApiClient.authToken = null
                    onLogout()
                    password = ""
                    message = null
                    error = null
                },

                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Izrakstīties")
            }
            OutlinedButton(onClick = { deleteSelf = true }, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Text("Dzēst savu kontu")
            }

        } else {

            Text(
                text = if (registering) {
                    "Reģistrēties"
                } else {
                    "Pieslēgties"
                },
                style = MaterialTheme.typography.titleLarge
            )

            if (registering) {

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Lietotājvārds") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("E-pasts") },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email
                ),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )


            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Parole") },

                visualTransformation = if (passwordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },

                trailingIcon = {
                    IconButton(
                        onClick = {
                            passwordVisible = !passwordVisible
                        }
                    ) {
                        Icon(
                            imageVector = if (passwordVisible) {
                                Icons.Filled.VisibilityOff
                            } else {
                                Icons.Filled.Visibility
                            },
                            contentDescription = if (passwordVisible) {
                                "Paslēpt paroli"
                            } else {
                                "Parādīt paroli"
                            }
                        )
                    }
                },

                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password
                ),

                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )


            if (registering) {
                Text(
                    text = "Parolei jābūt vismaz 12 rakstzīmes garai.",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            error?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error
                )
            }

            message?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Button(
                onClick = {
                    error = null
                    message = null

                    if (email.isBlank() || password.isBlank()) {
                        error = "Aizpildiet visus obligātos laukus."
                    } else if (registering && username.isBlank()) {
                        error = "Ievadiet lietotājvārdu."
                    } else {
                        loading = true

                        scope.launch {
                            try {
                                if (registering) {

                                    ApiClient.authApi.register(
                                        RegisterRequestDto(
                                            username = username.trim(),
                                            email = email.trim(),
                                            password = password
                                        )
                                    )

                                    registering = false
                                    password = ""

                                    message =
                                        "Konts izveidots! Lūdzu, pieslēdzieties."


                                } else {

                                    val user = ApiClient.authApi.login(
                                        LoginRequestDto(
                                            email = email.trim(),
                                            password = password
                                        )
                                    )

                                    if (user.token.isNullOrBlank()) {
                                        error = "Serveris neatgrieza autorizācijas tokenu."
                                    } else {
                                        ApiClient.authToken = user.token
                                        onLoggedIn(user)
                                        password = ""
                                    }
                                }
                            } catch (e: HttpException) {
                                error = when (e.code()) {
                                    400 -> "Pārbaudiet ievadītos datus."
                                    401 -> "Nepareizs e-pasts vai parole."
                                    409 -> "Šis e-pasts jau ir reģistrēts."
                                    else -> "Servera kļūda (${e.code()})."
                                }
                            } catch (e: Exception) {
                                error =
                                    "Neizdevās savienoties ar serveri."
                            } finally {
                                loading = false
                            }
                        }
                    }
                },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        if (registering) {
                            "Reģistrēties"
                        } else {
                            "Pieslēgties"
                        }
                    )
                }
            }

            TextButton(
                onClick = {
                    registering = !registering
                    error = null
                    message = null
                    password = ""
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (registering) {
                        "Jau ir konts? Pieslēgties"
                    } else {
                        "Nav konta? Reģistrēties"
                    }
                )
            }
        }
    }
}
