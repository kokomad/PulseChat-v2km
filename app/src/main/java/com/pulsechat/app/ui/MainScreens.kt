package com.pulsechat.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.pulsechat.app.model.ChatMessage
import com.pulsechat.app.model.ChatRoom
import com.pulsechat.app.model.MessagePriority
import com.pulsechat.app.state.AppViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun fmtTime(ms: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))
private fun fmtDayTime(ms: Long): String = SimpleDateFormat("d/M HH:mm", Locale.getDefault()).format(Date(ms))

@Composable
fun PulseRoot(vm: AppViewModel) {
    val palette by vm.palette.collectAsState()
    val user by vm.user.collectAsState()
    PulseTheme(palette) {
        if (user == null) AuthScreen(vm) else MainFlow(vm)
    }
}

@Composable
private fun MainFlow(vm: AppViewModel) {
    val context = LocalContext.current
    var screen by rememberSaveable { mutableStateOf("rooms") }
    val selected by vm.selectedRoomId.collectAsState()
    val message by vm.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.clearMessage()
        }
    }

    val effectiveScreen = if (screen == "chat" && selected == null) "rooms" else screen

    BackHandler(enabled = effectiveScreen != "rooms") {
        vm.selectRoom(null)
        screen = "rooms"
    }

    Box(Modifier.fillMaxSize()) {
        when (effectiveScreen) {
            "chat" -> ChatScreen(vm, onBack = { vm.selectRoom(null); screen = "rooms" })
            "settings" -> SettingsScreen(vm, onBack = { screen = "rooms" })
            else -> RoomsScreen(
                vm,
                onOpen = { vm.selectRoom(it); screen = "chat" },
                onSettings = { screen = "settings" }
            )
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 80.dp)
        )
    }
}

@Composable
private fun topBarColors() = TopAppBarDefaults.topAppBarColors(
    containerColor = Color.Transparent,
    scrolledContainerColor = Color.Transparent,
    titleContentColor = Color.White,
    navigationIconContentColor = Color.White,
    actionIconContentColor = Color.White
)

// ============================ الغرف ============================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoomsScreen(vm: AppViewModel, onOpen: (String) -> Unit, onSettings: () -> Unit) {
    val p = LocalPalette.current
    val rooms by vm.rooms.collectAsState()
    val now by vm.now.collectAsState()
    val focus by vm.focusRooms.collectAsState()
    val busy by vm.busy.collectAsState()
    val clipboard = LocalClipboardManager.current

    var showCreate by remember { mutableStateOf(false) }
    var showJoin by remember { mutableStateOf(false) }

    val visible = rooms.filter { it.expiresAt == null || it.expiresAt > now }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = topBarColors(),
                title = {
                    Column {
                        Text("PulseChat", fontWeight = FontWeight.Bold)
                        Text(
                            "أهلاً ${vm.displayName()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                },
                actions = {
                    TextButton(onClick = onSettings) { Text("⚙ الإعدادات", color = Color.White) }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { showCreate = true },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("＋ غرفة جديدة", fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = { showJoin = true },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                    ) { Text("انضمام بكود") }
                }
            }
            if (busy) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = p.accent) }
            }
            if (visible.isEmpty()) {
                item {
                    Text(
                        "لا توجد غرف بعد.\nأنشئ غرفة جديدة وشارك كودها، أو انضم بكود من صديقك.",
                        modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                        textAlign = TextAlign.Center,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
            items(visible, key = { it.id }) { room ->
                RoomCard(
                    room = room,
                    focusOn = room.id in focus,
                    onClick = { onOpen(room.id) },
                    onCopy = { clipboard.setText(AnnotatedString(room.code)) }
                )
            }
            item {
                Text(
                    "تطوير: خضر أبو صالحه\nmankhader@gmail.com",
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.6f)
                )
            }
        }
    }

    if (showCreate) {
        var title by remember { mutableStateOf("") }
        var ephemeral by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            containerColor = p.dialog,
            title = { Text("غرفة جديدة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = title, onValueChange = { title = it },
                        label = { Text("اسم الغرفة") }, singleLine = true,
                        colors = fieldColors()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = ephemeral, onCheckedChange = { ephemeral = it })
                        Spacer(Modifier.width(10.dp))
                        Text("غرفة مؤقتة (تنتهي بعد 24 ساعة)", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.createRoom(title, ephemeral)
                    showCreate = false
                }) { Text("إنشاء", color = p.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showCreate = false }) { Text("إلغاء", color = Color.White) }
            }
        )
    }

    if (showJoin) {
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showJoin = false },
            containerColor = p.dialog,
            title = { Text("الانضمام إلى غرفة") },
            text = {
                OutlinedTextField(
                    value = code, onValueChange = { code = it.uppercase() },
                    label = { Text("كود الغرفة (6 أحرف)") }, singleLine = true,
                    colors = fieldColors()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.joinRoom(code)
                    showJoin = false
                }) { Text("انضمام", color = p.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showJoin = false }) { Text("إلغاء", color = Color.White) }
            }
        )
    }
}

@Composable
private fun RoomCard(room: ChatRoom, focusOn: Boolean, onClick: () -> Unit, onCopy: () -> Unit) {
    val p = LocalPalette.current
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = p.card),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(room.title, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White)
                Text(
                    if (room.isEphemeral) "مؤقتة" else "دائمة",
                    style = MaterialTheme.typography.labelMedium,
                    color = p.accent
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                buildString {
                    append("${room.members.size} عضو")
                    if (room.isEphemeral && room.expiresAt != null) append(" • تنتهي ${fmtDayTime(room.expiresAt)}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.8f)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (focusOn) "🎯 وضع التركيز (العاجل فقط)" else "الكود: ${room.code}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.8f)
                )
                TextButton(onClick = onCopy) { Text("نسخ الكود", color = p.accent, fontSize = 12.sp) }
            }
        }
    }
}

// ============================ المحادثة ============================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatScreen(vm: AppViewModel, onBack: () -> Unit) {
    val p = LocalPalette.current
    val rooms by vm.rooms.collectAsState()
    val selectedId by vm.selectedRoomId.collectAsState()
    val messages by vm.messages.collectAsState()
    val now by vm.now.collectAsState()
    val focus by vm.focusRooms.collectAsState()
    val user by vm.user.collectAsState()
    val clipboard = LocalClipboardManager.current

    val room = rooms.firstOrNull { it.id == selectedId }
    val myUid = user?.uid.orEmpty()
    val focusOn = selectedId?.let { it in focus } == true

    var draft by rememberSaveable { mutableStateOf("") }
    var priority by remember { mutableStateOf(MessagePriority.NORMAL) }
    var menuOpen by remember { mutableStateOf(false) }

    val visible = messages.filter { m ->
        (m.expiresAt == null || m.expiresAt > now) &&
            (!focusOn || m.priority == MessagePriority.URGENT || m.senderId == myUid)
    }
    val listState = rememberLazyListState()
    LaunchedEffect(visible.size) {
        if (visible.isNotEmpty()) listState.animateScrollToItem(visible.lastIndex)
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = topBarColors(),
                navigationIcon = { TextButton(onClick = onBack) { Text("→", color = Color.White, fontSize = 22.sp) } },
                title = {
                    Column {
                        Text(room?.title ?: "…", fontWeight = FontWeight.Bold)
                        Text(
                            when {
                                focusOn -> "🎯 وضع التركيز: العاجل فقط"
                                room?.isEphemeral == true -> "غرفة مؤقتة"
                                else -> "${room?.members?.size ?: 0} عضو"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                },
                actions = {
                    TextButton(onClick = { menuOpen = true }) { Text("⋮", color = Color.White, fontSize = 22.sp) }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(if (focusOn) "إلغاء وضع التركيز" else "تفعيل وضع التركيز") },
                            onClick = { menuOpen = false; selectedId?.let { vm.toggleFocusMode(it) } }
                        )
                        DropdownMenuItem(
                            text = { Text("نسخ كود الغرفة") },
                            onClick = { menuOpen = false; room?.let { clipboard.setText(AnnotatedString(it.code)) } }
                        )
                        DropdownMenuItem(
                            text = { Text("مغادرة الغرفة") },
                            onClick = { menuOpen = false; selectedId?.let { vm.leaveRoom(it) } }
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                items(visible, key = { it.id }) { m ->
                    MessageBubble(m, isMe = m.senderId == myUid, now = now)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MessagePriority.entries.forEach { pr ->
                    FilterChip(
                        selected = priority == pr,
                        onClick = { priority = pr },
                        label = { Text(pr.labelAr) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color.White,
                            selectedContainerColor = p.accent,
                            selectedLabelColor = p.onAccent
                        )
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("اكتب رسالة...") },
                    maxLines = 4,
                    shape = RoundedCornerShape(22.dp),
                    colors = fieldColors()
                )
                Button(
                    onClick = {
                        vm.sendMessage(draft, priority)
                        draft = ""
                    },
                    enabled = draft.isNotBlank(),
                    modifier = Modifier.height(54.dp),
                    shape = RoundedCornerShape(18.dp)
                ) { Text("إرسال", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun MessageBubble(msg: ChatMessage, isMe: Boolean, now: Long) {
    val p = LocalPalette.current
    val bg = if (isMe) p.accent else p.card
    val fg = if (isMe) p.onAccent else Color.White
    val urgent = msg.priority == MessagePriority.URGENT

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(bg)
                .then(
                    if (urgent) Modifier.border(BorderStroke(2.dp, Color(0xFFFF5252)), RoundedCornerShape(18.dp))
                    else Modifier
                )
                .padding(12.dp)
        ) {
            Column {
                Text(
                    text = (if (isMe) "أنت" else msg.sender) + " • " + msg.priority.labelAr,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = fg
                )
                Spacer(Modifier.height(4.dp))
                Text(msg.text, style = MaterialTheme.typography.bodyMedium, color = fg)
                Spacer(Modifier.height(4.dp))
                val ttl = msg.expiresAt?.let { ((it - now) / 60_000).coerceAtLeast(1) }
                Text(
                    fmtTime(msg.createdAt) + (ttl?.let { " • تختفي بعد $it د" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = fg.copy(alpha = 0.7f)
                )
            }
        }
    }
}

// ============================ الإعدادات ============================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val p = LocalPalette.current
    val user by vm.user.collectAsState()
    var confirmLogout by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = topBarColors(),
                navigationIcon = { TextButton(onClick = onBack) { Text("→", color = Color.White, fontSize = 22.sp) } },
                title = { Text("الإعدادات", fontWeight = FontWeight.Bold) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = p.card),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("الحساب", style = MaterialTheme.typography.labelMedium, color = p.accent)
                    Spacer(Modifier.height(6.dp))
                    Text(vm.displayName(), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                    Text(user?.email.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
                }
            }

            Text("المظهر", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                PulsePalette.entries.forEach { option ->
                    val selected = option == p
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { vm.setPalette(option) },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Brush.verticalGradient(listOf(option.bgStart, option.bgEnd)))
                                .border(
                                    BorderStroke(if (selected) 3.dp else 1.dp, if (selected) Color.White else Color.White.copy(alpha = 0.3f)),
                                    RoundedCornerShape(18.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(option.accent)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(option.labelAr, color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = p.card),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("عن التطبيق", style = MaterialTheme.typography.labelMedium, color = p.accent)
                    Text("PulseChat 2.0", color = Color.White, fontWeight = FontWeight.Bold)
                    Text(
                        "الإشعارات: العاجلة تصل دائماً، والعادية تُكتم في وضع التركيز.",
                        style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f)
                    )
                    Text(
                        "تطوير: خضر أبو صالحه\nmankhader@gmail.com",
                        style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }

            OutlinedButton(
                onClick = { confirmLogout = true },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
            ) { Text("تسجيل الخروج") }
        }
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            containerColor = p.dialog,
            title = { Text("تسجيل الخروج") },
            text = { Text("هل تريد تسجيل الخروج من حسابك؟") },
            confirmButton = {
                TextButton(onClick = { confirmLogout = false; vm.signOut() }) { Text("خروج", color = p.accent) }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) { Text("إلغاء", color = Color.White) }
            }
        )
    }
}
