package eu.kanade.tachiyomi.ui.more

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import eu.kanade.presentation.more.NewUpdateScreen
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.updater.AppUpdateDownloader.Stage
import eu.kanade.tachiyomi.util.system.openInBrowser
import tachiyomi.domain.release.model.Release

class NewUpdateScreen(
    private val versionName: String,
    private val changelogInfo: String,
    private val releaseLink: String,
    private val downloadLink: String,
) : Screen() {

    constructor(release: Release) : this(
        versionName = release.version,
        changelogInfo = release.info,
        releaseLink = release.releaseLink,
        downloadLink = release.downloadLink,
    )

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val viewModel =
            assistedMetroViewModel<NewUpdateScreenModel, NewUpdateScreenModel.Factory> {
                create(versionName = versionName, downloadLink = downloadLink)
            }

        val download by viewModel.download.collectAsState()

        NewUpdateScreen(
            versionName = versionName,
            changelogInfo = changelogInfo,
            download = download,
            onOpenInBrowser = { context.openInBrowser(releaseLink) },
            onAcceptUpdate = {
                when (download.stage) {
                    Stage.Available, Stage.Failed -> viewModel.startDownload()
                    Stage.Downloaded -> viewModel.installUpdate()
                    Stage.Downloading -> Unit
                }
            },
            onCancelDownload = viewModel::cancelDownload,
            onRejectUpdate = navigator::pop,
            onSkipUpdate = {
                viewModel.skipUpdate()
                navigator.pop()
            },
        )
    }
}
