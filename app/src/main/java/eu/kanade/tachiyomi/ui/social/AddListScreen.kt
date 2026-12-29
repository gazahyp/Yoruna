package eu.kanade.tachiyomi.ui.social

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import logcat.LogPriority
import mihon.app.di.appGraph
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.components.material.Button
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen

/** The list that a friend sent. Nothing comes into the library before the user chose it. */
class AddListScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val library = LocalContext.current.appGraph.sharedLibrary
        val loaded by rememberLoaded { library.kept()!!.let { it to library.check(it) } }
        val list = (loaded as? Loaded.Ready)?.value?.first
        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = when {
                        list == null || list.owner.isEmpty() -> stringResource(MR.strings.social_add_title)
                        else -> stringResource(MR.strings.social_add_from, list.owner)
                    },
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            when (val state = loaded) {
                Loaded.Loading -> LoadingScreen()
                Loaded.Failed -> EmptyScreen(MR.strings.social_failed)
                is Loaded.Ready -> ItemList(
                    name = state.value.first.name,
                    items = state.value.second,
                    modifier = Modifier.padding(contentPadding),
                    onAdded = navigator::pop,
                )
            }
        }
    }
}

@Composable
private fun ItemList(
    name: String,
    items: List<SharedLibrary.Item>,
    modifier: Modifier,
    onAdded: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var categoryName by rememberSaveable { mutableStateOf(name) }
    var chosen by remember(items) {
        mutableStateOf(items.filter { it.state == SharedLibrary.State.New }.toSet())
    }
    var isAdding by remember { mutableStateOf(false) }
    Column(modifier = modifier) {
        ScrollbarLazyColumn(modifier = Modifier.weight(1f)) {
            items(items) { item ->
                val isPossible = item.state == SharedLibrary.State.New || item.state == SharedLibrary.State.Similar
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    headlineContent = { Text(item.comic.title) },
                    supportingContent = {
                        val source = item.source.name
                        Text(
                            when (item.state) {
                                SharedLibrary.State.New -> source
                                SharedLibrary.State.Similar -> stringResource(MR.strings.social_item_similar, source)
                                SharedLibrary.State.Known -> stringResource(MR.strings.social_item_known)
                                SharedLibrary.State.NoSource ->
                                    stringResource(MR.strings.social_item_no_source, source)
                            },
                        )
                    },
                    leadingContent = {
                        Checkbox(checked = item in chosen, onCheckedChange = null, enabled = isPossible)
                    },
                    modifier = Modifier
                        .toggleable(value = item in chosen, enabled = isPossible, role = Role.Checkbox) {
                            chosen = if (it) chosen + item else chosen - item
                        }
                        .alpha(if (isPossible) 1f else 0.5f),
                )
            }
        }
        Surface(tonalElevation = 2.dp) {
            Column(modifier = Modifier.navigationBarsPadding().padding(16.dp)) {
                OutlinedTextField(
                    value = categoryName,
                    onValueChange = { categoryName = it.take(60) },
                    label = { Text(stringResource(MR.strings.social_add_category)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    enabled = chosen.isNotEmpty() && !isAdding,
                    onClick = {
                        isAdding = true
                        val added = items.filter { it in chosen }
                        scope.launch {
                            try {
                                context.appGraph.sharedLibrary.add(added, categoryName)
                                context.toast(context.stringResource(MR.strings.social_added, added.size))
                                onAdded()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                logcat(LogPriority.ERROR, e)
                                context.toast(MR.strings.social_failed)
                                isAdding = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) {
                    Text(stringResource(MR.strings.social_add, chosen.size))
                }
            }
        }
    }
}
