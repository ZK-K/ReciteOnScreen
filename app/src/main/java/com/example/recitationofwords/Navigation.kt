package com.example.recitationofwords

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.example.recitationofwords.data.DataRepository
import com.example.recitationofwords.ui.main.MainScreen

@Composable
fun MainNavigation(repository: DataRepository) {
  val backStack = rememberNavBackStack(Main)

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryProvider =
      entryProvider {
        entry<Main> {
          MainScreen(
            repository = repository,
            onItemClick = { navKey -> backStack.add(navKey) },
          )
        }
        entry<BookLibrary> {
          com.example.recitationofwords.ui.library.BookLibraryScreen(
            repository = repository,
            onBackClick = { backStack.removeLastOrNull() },
            modifier = Modifier.safeDrawingPadding()
          )
        }
      },
  )
}
