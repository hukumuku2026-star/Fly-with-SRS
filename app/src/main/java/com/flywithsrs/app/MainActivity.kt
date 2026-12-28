package com.flywithsrs.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private val Brand = Color(0xFF176FE5)
private val Page = Color(0xFFF3F7FC)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { FlyWithSRSApp() }
    }
}

data class ChatItem(val id: String, val otherUid: String, val otherName: String, val lastMessage: String)
data class MessageItem(val id: String, val senderId: String, val text: String, val createdAt: Long)

@Composable
fun FlyWithSRSApp() {
    val auth = remember { FirebaseAuth.getInstance() }
    val db = remember { FirebaseFirestore.getInstance() }
    var user by remember { mutableStateOf(auth.currentUser) }
    var selectedChat by remember { mutableStateOf<ChatItem?>(null) }
    var error by remember { mutableStateOf("") }
    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { user = it.currentUser }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }
    MaterialTheme(colorScheme = lightColorScheme(primary = Brand, background = Page)) {
        when {
            user == null -> AuthScreen(error, { error = it }, { email, pass, name, register ->
                error = ""
                if (register) {
                    auth.createUserWithEmailAndPassword(email, pass)
                        .addOnSuccessListener { result ->
                            val uid = result.user?.uid ?: return@addOnSuccessListener
                            db.collection("users").document(uid).set(mapOf("uid" to uid, "name" to name, "email" to email))
                        }.addOnFailureListener { error = it.localizedMessage ?: "Registration failed" }
                } else {
                    auth.signInWithEmailAndPassword(email, pass)
                        .addOnFailureListener { error = it.localizedMessage ?: "Login failed" }
                }
            })
            selectedChat != null -> ChatScreen(db, user!!.uid, selectedChat!!, { selectedChat = null })
            else -> HomeScreen(db, user!!.uid, user!!.email ?: "", { selectedChat = it }, { auth.signOut() })
        }
    }
}

@Composable
fun AuthScreen(error: String, setError: (String) -> Unit, submit: (String, String, String, Boolean) -> Unit) {
    var register by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Page).padding(24.dp), verticalArrangement = Arrangement.Center) {
        Image(painter = painterResource(R.drawable.fly_srs_logo), contentDescription = "Fly with SRS logo", modifier = Modifier.size(116.dp))
        Spacer(Modifier.height(12.dp))
        Text("Fly with SRS", color = Brand, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text("Connect with everyone", color = Color.Gray)
        Spacer(Modifier.height(28.dp))
        if (register) { OutlinedTextField(name, { name = it }, label = { Text("Your name") }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
        OutlinedTextField(email, { email = it; setError("") }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
        OutlinedTextField(pass, { pass = it; setError("") }, label = { Text("Password (minimum 6 characters)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation())
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        Button(onClick = { submit(email.trim(), pass, name.trim(), register) }, modifier = Modifier.fillMaxWidth(), enabled = email.isNotBlank() && pass.length >= 6 && (!register || name.isNotBlank())) {
            Text(if (register) "Create account" else "Login")
        }
        TextButton(onClick = { register = !register; setError("") }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(if (register) "Already registered? Login" else "New here? Create an account")
        }
        Text("Firebase connection is required. See SETUP.md.", color = Color.Gray, fontSize = 11.sp)
    }
}

@Composable
fun HomeScreen(db: FirebaseFirestore, uid: String, email: String, openChat: (ChatItem) -> Unit, logout: () -> Unit) {
    var people by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var chats by remember { mutableStateOf<List<ChatItem>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    DisposableEffect(uid) {
        val usersListener = db.collection("users").addSnapshotListener { snap, _ ->
            people = snap?.documents?.mapNotNull { d ->
                val id = d.id
                val name = d.getString("name") ?: d.getString("email") ?: "User"
                if (id == uid) null else id to name
            } ?: emptyList()
        }
        val chatListener = db.collection("chats").whereArrayContains("members", uid).addSnapshotListener { snap, _ ->
            chats = snap?.documents?.mapNotNull { d ->
                val members = d.get("members") as? List<*> ?: return@mapNotNull null
                val other = members.filterIsInstance<String>().firstOrNull { it != uid } ?: return@mapNotNull null
                ChatItem(d.id, other, d.getString("name_$other") ?: "Chat", d.getString("lastMessage") ?: "Start chatting")
            } ?: emptyList()
        }
        onDispose { usersListener.remove(); chatListener.remove() }
    }
    Column(Modifier.fillMaxSize().background(Page)) {
        Row(Modifier.fillMaxWidth().background(Color.White).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Fly with SRS", color = Brand, fontSize = 24.sp, fontWeight = FontWeight.Bold); Text(email, color = Color.Gray, fontSize = 11.sp) }
            TextButton(onClick = logout) { Text("Logout") }
        }
        OutlinedTextField(query, { query = it }, label = { Text("Find people by name or email") }, modifier = Modifier.fillMaxWidth().padding(12.dp), singleLine = true)
        if (status.isNotBlank()) Text(status, color = Color.Gray, modifier = Modifier.padding(horizontal = 16.dp))
        Text("Your conversations", fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(chats) { c -> PersonRow(c.otherName, c.lastMessage) { openChat(c) } }
            item { Text("People", fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp)) }
            items(people.filter { it.second.contains(query, true) || it.first.contains(query, true) }) { p ->
                PersonRow(p.second, p.first) {
                    val chatId = listOf(uid, p.first).sorted().joinToString("_")
                    val item = ChatItem(chatId, p.first, p.second, "Start chatting")
                    db.collection("chats").document(chatId).set(mapOf("members" to listOf(uid, p.first), "type" to "private", "name_${p.first}" to p.second), com.google.firebase.firestore.SetOptions.merge())
                        .addOnFailureListener { status = it.localizedMessage ?: "Could not start chat" }
                    openChat(item)
                }
            }
        }
    }
}

@Composable
fun PersonRow(name: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(Color.White).clickable(onClick = onClick).padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).background(Color(0xFFE2EEFF), CircleShape), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), color = Brand, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Column { Text(name, fontWeight = FontWeight.SemiBold); Text(subtitle, color = Color.Gray, fontSize = 12.sp, maxLines = 1) }
    }
    HorizontalDivider(color = Page)
}

@Composable
fun ChatScreen(db: FirebaseFirestore, uid: String, chat: ChatItem, back: () -> Unit) {
    var messages by remember { mutableStateOf<List<MessageItem>>(emptyList()) }
    var draft by remember { mutableStateOf("") }
    var failure by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    DisposableEffect(chat.id) {
        val listener: ListenerRegistration = db.collection("chats").document(chat.id).collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING).addSnapshotListener { snap, _ ->
                messages = snap?.documents?.map { d ->
                    MessageItem(d.id, d.getString("senderId") ?: "", d.getString("text") ?: "", d.getLong("createdAt") ?: 0L)
                } ?: emptyList()
            }
        onDispose { listener.remove() }
    }
    Column(Modifier.fillMaxSize().background(Page)) {
        Row(Modifier.fillMaxWidth().background(Color.White).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) { Icon(Icons.Default.ArrowBack, "Back") }
            Column { Text(chat.otherName, fontWeight = FontWeight.Bold); Text("Private chat", color = Color.Gray, fontSize = 11.sp) }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(12.dp), reverseLayout = false) {
            items(messages) { m ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.senderId == uid) Arrangement.End else Arrangement.Start) {
                    Surface(color = if (m.senderId == uid) Color(0xFFDCEBFF) else Color.White, shape = RoundedCornerShape(14.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        Text(m.text, modifier = Modifier.padding(12.dp))
                    }
                }
            }
        }
        if (failure.isNotBlank()) Text(failure, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp))
        Row(Modifier.fillMaxWidth().background(Color.White).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(draft, { draft = it }, modifier = Modifier.weight(1f), placeholder = { Text("Message") }, maxLines = 4)
            IconButton(onClick = {
                val value = draft.trim()
                if (value.isNotEmpty()) {
                    draft = ""; failure = ""
                    scope.launch {
                        try {
                            val now = System.currentTimeMillis()
                            db.collection("chats").document(chat.id).collection("messages").add(mapOf("senderId" to uid, "text" to value, "type" to "text", "createdAt" to now)).await()
                            db.collection("chats").document(chat.id).set(mapOf("lastMessage" to value, "updatedAt" to now), com.google.firebase.firestore.SetOptions.merge()).await()
                        } catch (e: Exception) { failure = e.localizedMessage ?: "Message failed" }
                    }
                }
            }) { Icon(Icons.Default.Send, "Send", tint = Brand) }
        }
    }
}
