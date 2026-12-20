package com.pulsechat.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsechat.app.data.requestGoogleIdToken
import com.pulsechat.app.state.AppViewModel
import kotlinx.coroutines.launch

@Composable
fun fieldColors(): TextFieldColors {
    val p = LocalPalette.current
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedBorderColor = p.accent,
        unfocusedBorderColor = Color.White.copy(alpha = 0.45f),
        cursorColor = p.accent,
        focusedLabelColor = p.accent,
        unfocusedLabelColor = Color.White.copy(alpha = 0.7f),
        focusedPlaceholderColor = Color.White.copy(alpha = 0.5f),
        unfocusedPlaceholderColor = Color.White.copy(alpha = 0.5f),
        focusedContainerColor = p.card,
        unfocusedContainerColor = p.card
    )
}

@Composable
fun AuthScreen(vm: AppViewModel) {
    val p = LocalPalette.current
    val busy by vm.authBusy.collectAsState()
    val error by vm.authError.collectAsState()
    val info by vm.message.collectAsState()

    var register by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(p.accent),
            contentAlignment = Alignment.Center
        ) {
            Text("⚡", fontSize = 40.sp)
        }
        Spacer(Modifier.height(12.dp))
        Text("PulseChat", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(
            "مراسلة سريعة • وضع التركيز • غرف مؤقتة",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.8f)
        )
        Spacer(Modifier.height(24.dp))

        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = p.card),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (register) "إنشاء حساب جديد" else "تسجيل الدخول",
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = Color.White
                )
                if (register) {
                    OutlinedTextField(
                        value = name, onValueChange = { name = it },
                        label = { Text("الاسم") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(), colors = fieldColors()
                    )
                }
                OutlinedTextField(
                    value = email, onValueChange = { email = it },
                    label = { Text("البريد الإلكتروني") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(), colors = fieldColors()
                )
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = { Text("كلمة المرور") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(), colors = fieldColors()
                )

                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                info?.let {
                    Text(it, color = p.accent, style = MaterialTheme.typography.bodySmall)
                }

                Button(
                    onClick = {
                        if (register) vm.register(name, email, password) else vm.signIn(email, password)
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = p.onAccent
                        )
                    } else {
                        Text(if (register) "إنشاء الحساب" else "دخول", fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            vm.beginAuth()
                            vm.onGoogleResult(requestGoogleIdToken(context))
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Text("المتابعة بحساب Google")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = { register = !register }) {
                        Text(if (register) "لدي حساب" else "حساب جديد", color = p.accent)
                    }
                    if (!register) {
                        TextButton(onClick = { vm.resetPassword(email) }) {
                            Text("نسيت كلمة المرور؟", color = p.accent)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Text(
            "تطوير: خضر أبو صالحه\nmankhader@gmail.com",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.7f)
        )
    }
}
