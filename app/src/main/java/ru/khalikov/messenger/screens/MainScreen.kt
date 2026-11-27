package ru.khalikov.messenger.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import ru.khalikov.messenger.AuthState
import ru.khalikov.messenger.AuthViewModel
import ru.khalikov.messenger.ChatViewModel
import ru.khalikov.messenger.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    navController: androidx.navigation.NavController,
    authViewModel: AuthViewModel,
    chatViewModel: ChatViewModel
) {
    val authState = authViewModel.authState.observeAsState()
    val bottomNavController = rememberNavController()

    LaunchedEffect(authState.value) {
        when (authState.value) {
            is AuthState.Unauthenticated -> {
                chatViewModel.stop()
                navController.navigate("login") {
                    popUpTo(navController.graph.id) { inclusive = true }
                }
            }
            is AuthState.Authenticated -> chatViewModel.startInbox()
            else -> Unit
        }
    }
    LaunchedEffect(Unit) {
        chatViewModel.keepPresence()
    }
    val items = listOf(
        BottomNavItem("chats", stringResource(R.string.chats_title), R.drawable.ic_chat),
        BottomNavItem("contacts", stringResource(R.string.contacts_title), R.drawable.ic_contacts),
        BottomNavItem("settings", stringResource(R.string.settings_title), R.drawable.ic_settings)
    )
    val navBackStackEntry by bottomNavController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val title = items.firstOrNull { it.route == currentRoute }?.title.orEmpty()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.background) {
                items.forEach { item ->
                    val selected = currentRoute == item.route
                    NavigationBarItem(
                        icon = { Icon(painterResource(id = item.iconResId), contentDescription = item.title) },
                        label = { Text(item.title) },
                        selected = selected,
                        onClick = {
                            bottomNavController.navigate(item.route) {
                                popUpTo(bottomNavController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = bottomNavController,
            startDestination = "chats",
            modifier = Modifier.padding(innerPadding)
        ) {
            composable("chats") {
                ChatsScreen(
                    chatViewModel = chatViewModel,
                    onOpenChat = { peerUid -> navController.navigate("chat/$peerUid") }
                )
            }
            composable("contacts") {
                UserSearchScreen(
                    chatViewModel = chatViewModel,
                    onOpenChat = { peerUid -> navController.navigate("chat/$peerUid") }
                )
            }
            composable("settings") {
                SettingsScreen(
                    navController = navController,
                    authViewModel = authViewModel
                )
            }
        }
    }
}

data class BottomNavItem(val route: String, val title: String, val iconResId: Int)