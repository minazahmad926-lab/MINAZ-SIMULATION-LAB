package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.remote.FirestoreSyncRepository
import com.example.data.remote.configureAppCheck
import com.example.security.OwnerSecurityController
import com.example.simulation.Lab3DEngine
import com.example.simulation.MinazGodotPlugin
import com.example.ui.AuthScreen
import com.example.ui.LabViewModel
import com.example.ui.MinazLabShell
import com.example.ui.theme.MinazLabTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import org.godotengine.godot.Godot
import org.godotengine.godot.GodotHost
import org.godotengine.godot.plugin.GodotPlugin

class MainActivity : FragmentActivity(), GodotHost {

    private val securityController by lazy { OwnerSecurityController() }
    private val labEngine by lazy { Lab3DEngine(securityController) }
    private var godotPlugin: MinazGodotPlugin? = null
    private var godotInstance: Godot? = null
    private var activeViewModel: LabViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI, ViewModel, or Firebase call
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            MinazLabTheme {
                AppRoot(
                    securityController = securityController,
                    labEngine = labEngine,
                    onAttachGodotPlugin = { viewModel ->
                        activeViewModel = viewModel
                        viewModel.godotPlugin = godotPlugin
                    }
                )
            }
        }
    }

    override fun getActivity(): FragmentActivity = this

    override fun getGodot(): Godot? = godotInstance

    override fun getCommandLine(): MutableList<String> =
        mutableListOf("--rendering-driver", "opengl3")

    override fun getHostPlugins(godot: Godot): MutableSet<GodotPlugin> {
        godotInstance = godot
        val plugin = MinazGodotPlugin(godot, securityController, labEngine)
        godotPlugin = plugin
        activeViewModel?.godotPlugin = plugin
        return mutableSetOf(plugin)
    }
}

@Composable
private fun AppRoot(
    securityController: OwnerSecurityController,
    labEngine: Lab3DEngine,
    onAttachGodotPlugin: (LabViewModel) -> Unit,
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        key(uid) {
            val labViewModel: LabViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        LabViewModel(
                            application = app,
                            ownerUid = uid,
                            ownerEmail = user.email.orEmpty(),
                            ownerDisplayName = user.displayName.orEmpty(),
                            securityController = securityController,
                            labEngine = labEngine,
                            firestoreSync = FirestoreSyncRepository(db)
                        )
                    }
                }
            )
            LaunchedEffect(labViewModel) {
                onAttachGodotPlugin(labViewModel)
            }
            MinazLabShell(viewModel = labViewModel)
        }
    }
}
