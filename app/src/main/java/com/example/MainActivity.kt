@Composable
private fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    key(user?.uid ?: "offline_player") {
        AuthenticatedShell(
            currentUserId = user?.uid ?: "offline_player",
            userEmail = user?.email ?: "Chế độ Offline",
        )
    }
}
