package com.fitnesssupernova

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.AndroidViewModel
import com.fitnesssupernova.data.Repository
import com.fitnesssupernova.ui.App
import com.fitnesssupernova.ui.AppState

/** Keeps app state (navigation, running workout) across configuration changes. */
class MainViewModel(app: Application) : AndroidViewModel(app) {
    val state = AppState(Repository(app))
}

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // the app is always dark: keep light system bar icons regardless of the system theme
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val repo = vm.state.repo
        com.fitnesssupernova.gl.Avatar.load = { repo.value.prefs.avatar }
        com.fitnesssupernova.gl.Avatar.save = { j -> repo.update { it.copy(prefs = it.prefs.copy(avatar = j)) } }
        com.fitnesssupernova.gl.Avatar.native = { repo.value.prefs.nativeAvatar }
        com.fitnesssupernova.avatar.AvatarEngine.avatarJson = { repo.value.prefs.avatar }
        com.fitnesssupernova.avatar.AvatarEngine.saveAvatar = { j -> if (j != repo.value.prefs.avatar) repo.update { it.copy(prefs = it.prefs.copy(avatar = j)) } }
        com.fitnesssupernova.avatar.AvatarEngine.onEdState = { com.fitnesssupernova.gl.Avatar.nativeState(it) }
        com.fitnesssupernova.avatar.AvatarEngine.onEdCat = { com.fitnesssupernova.gl.Avatar.nativeCatalog(it) }
        if (repo.value.prefs.nativeAvatar) com.fitnesssupernova.avatar.AvatarEngine.warm(this) else com.fitnesssupernova.gl.Avatar.warm(this)
        setContent { App(vm.state) }
    }

    override fun onStop() {
        super.onStop()
        vm.state.repo.saveNow()
    }
}
