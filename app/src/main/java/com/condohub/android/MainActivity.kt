package com.condohub.android

import android.app.Application
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import com.condohub.android.data.MockDataAssets
import com.condohub.android.design.CondoTheme
import com.condohub.android.navigation.AppRoot
import com.condohub.android.services.DependencyContainer

class CondoHubApplication : Application() {
    val dependencies by lazy {
        DependencyContainer(this, MockDataAssets { path -> assets.open(path).bufferedReader().use { it.readText() } })
    }
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val dependencies = (application as CondoHubApplication).dependencies
        setContent {
            CondoTheme { AppRoot(dependencies) }
        }
    }
}
