package com.example.recitationofwords

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.runtime.*
import com.example.recitationofwords.data.AppDatabase
import com.example.recitationofwords.data.DefaultDataRepository
import com.example.recitationofwords.theme.RecitationOfWordsTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    val database = AppDatabase.getDatabase(applicationContext)
    val prepackagedDb = com.example.recitationofwords.data.PrepackagedDatabase.getDatabase(applicationContext)
    val repository = DefaultDataRepository(database.wordDao(), prepackagedDb.bookDao())

    enableEdgeToEdge()
    setContent {
      val context = androidx.compose.ui.platform.LocalContext.current
      val prefs = remember { context.getSharedPreferences("recitation_prefs", android.content.Context.MODE_PRIVATE) }
      var themeMode by remember { mutableStateOf(prefs.getString("theme_mode", "system") ?: "system") }
      var themeColorKey by remember { mutableStateOf(prefs.getString("theme_color", "coral") ?: "coral") }

      DisposableEffect(Unit) {
          val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
              if (key == "theme_mode") {
                  themeMode = p.getString("theme_mode", "system") ?: "system"
              } else if (key == "theme_color") {
                  themeColorKey = p.getString("theme_color", "coral") ?: "coral"
              }
          }
          prefs.registerOnSharedPreferenceChangeListener(listener)
          onDispose {
              prefs.unregisterOnSharedPreferenceChangeListener(listener)
          }
      }

      val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
      val darkTheme = when (themeMode) {
          "light" -> false
          "dark" -> true
          else -> systemDark
      }

      RecitationOfWordsTheme(darkTheme = darkTheme, themeKey = themeColorKey) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
          MainNavigation(repository)
        }
      }
    }
  }

  override fun onStop() {
    super.onStop()
    try {
      val prefs = getSharedPreferences("recitation_prefs", MODE_PRIVATE)
      val themeKey = prefs.getString("theme_color", "coral") ?: "coral"
      com.example.recitationofwords.theme.AppIconHelper.changeAppIcon(applicationContext, themeKey)
    } catch (e: Exception) {
      e.printStackTrace()
    }
  }
}
