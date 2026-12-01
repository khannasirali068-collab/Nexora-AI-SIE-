package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.domain.ModelInstallState
import com.example.ui.NexoraEvent
import com.example.ui.NexoraViewModel
import com.example.ui.screens.ModelsScreen
import com.example.ui.screens.SpecsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.NexoraTheme
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.RoseAlert
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberContainer
import kotlinx.coroutines.launch

enum class NexoraTab(
  val routeTag: String,
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
) {
  STUDIO("studio", R.string.nav_studio, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
  MODELS("models", R.string.nav_models, Icons.Rounded.Hub, Icons.Outlined.Hub),
  SPECS("specs", R.string.nav_guide, Icons.Rounded.Description, Icons.Outlined.Description),
}

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    setContent {
      NexoraTheme {
        NexoraApp()
      }
    }
  }
}

@Composable
fun NexoraApp(viewModel: NexoraViewModel = viewModel()) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  var currentTab by rememberSaveable { mutableStateOf(NexoraTab.STUDIO) }
  val snackbarHostState = remember { SnackbarHostState() }
  val coroutineScope = rememberCoroutineScope()
  val context = LocalContext.current

  val missingModelsCount =
    uiState.modelRecords.count { it.state is ModelInstallState.Missing }

  if (currentTab != NexoraTab.STUDIO) {
    BackHandler { currentTab = NexoraTab.STUDIO }
  }

  LaunchedEffect(Unit) {
    viewModel.events.collect { event ->
      when (event) {
        is NexoraEvent.ShowSnackbar -> {
          snackbarHostState.showSnackbar(event.message)
        }
        is NexoraEvent.ShareImage -> {
          val intent =
            Intent(Intent.ACTION_SEND).apply {
              type = "image/png"
              putExtra(Intent.EXTRA_STREAM, event.uri)
              addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
          context.startActivity(Intent.createChooser(intent, "Share Enhanced Photo"))
        }
      }
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isExpanded = maxWidth >= 700.dp

    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = ObsidianCanvas,
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      bottomBar = {
        if (!isExpanded) {
          NavigationBar(
            containerColor = SlateSurface,
            tonalElevation = 0.dp,
          ) {
            NexoraTab.entries.forEach { tab ->
              val selected = tab == currentTab
              NavigationBarItem(
                selected = selected,
                onClick = { currentTab = tab },
                icon = {
                  TabIconWithBadge(
                    tab = tab,
                    selected = selected,
                    missingCount = missingModelsCount,
                  )
                },
                label = { Text(text = stringResource(tab.labelRes)) },
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = StudioAmber,
                    selectedTextColor = StudioAmber,
                    indicatorColor = StudioAmberContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  ),
                modifier = Modifier.testTag("nav_${tab.routeTag}"),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (isExpanded) {
          NavigationRail(
            containerColor = SlateSurface,
          ) {
            Spacer(modifier = Modifier.weight(0.1f))
            NexoraTab.entries.forEach { tab ->
              val selected = tab == currentTab
              NavigationRailItem(
                selected = selected,
                onClick = { currentTab = tab },
                icon = {
                  TabIconWithBadge(
                    tab = tab,
                    selected = selected,
                    missingCount = missingModelsCount,
                  )
                },
                label = { Text(text = stringResource(tab.labelRes)) },
                colors =
                  NavigationRailItemDefaults.colors(
                    selectedIconColor = StudioAmber,
                    selectedTextColor = StudioAmber,
                    indicatorColor = StudioAmberContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  ),
                modifier = Modifier.testTag("rail_${tab.routeTag}"),
              )
            }
            Spacer(modifier = Modifier.weight(1f))
          }
        }

        when (currentTab) {
          NexoraTab.STUDIO ->
            StudioScreen(
              state = uiState,
              isExpandedWidth = isExpanded,
              onPickPhoto = viewModel::loadUserPhoto,
              onSelectSample = viewModel::loadSample,
              onSelectMode = viewModel::selectMode,
              onToggleFaceOverlay = viewModel::toggleFaceOverlay,
              onResetOriginal = viewModel::resetToOriginal,
              onRunEnhancement = viewModel::runActiveEnhancement,
              onUpdateUpscaleFactor = { factor ->
                viewModel.updateParams { it.copy(upscaleFactor = factor) }
              },
              onUpdateDeblur = { deblur, sharp, thresh ->
                viewModel.updateParams {
                  it.copy(
                    deblurStrength = deblur,
                    sharpenAmount = sharp,
                    textureThreshold = thresh,
                  )
                }
              },
              onUpdateOldPhoto = { fade, scratch, denoise, color ->
                viewModel.updateParams {
                  it.copy(
                    fadeRecovery = fade,
                    scratchRepair = scratch,
                    denoiseLevel = denoise,
                    colorRestore = color,
                  )
                }
              },
              onUpdatePortrait = { light, skin, eye ->
                viewModel.updateParams {
                  it.copy(
                    portraitLighting = light,
                    skinTexturePreserve = skin,
                    eyeClarity = eye,
                  )
                }
              },
              onUpdateFaceClarity = { strength ->
                viewModel.updateParams { it.copy(faceClarityStrength = strength) }
              },
              onExport = viewModel::exportToGallery,
              onShare = viewModel::shareEnhancedPhoto,
              onNavigateToModels = { currentTab = NexoraTab.MODELS },
              modifier = Modifier.weight(1f),
            )

          NexoraTab.MODELS ->
            ModelsScreen(
              state = uiState,
              onRefreshModels = viewModel::refreshModels,
              onImportModel = viewModel::importOnnxModel,
              onDeleteModel = viewModel::deleteModel,
              onToggleHardwareAccel = viewModel::setPreferHardwareAcceleration,
              onToggleLowRamTiled = viewModel::setLowRamTiledMode,
              onToggleUseCompanion = viewModel::setUseCompanionServer,
              onUpdateCompanionUrl = viewModel::updateCompanionUrl,
              onTestCompanion = viewModel::testCompanionConnection,
              modifier = Modifier.weight(1f),
            )

          NexoraTab.SPECS ->
            SpecsScreen(
              onCopiedSnippet = { msg ->
                coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
              },
              modifier = Modifier.weight(1f),
            )
        }
      }
    }
  }
}

@Composable
private fun TabIconWithBadge(
  tab: NexoraTab,
  selected: Boolean,
  missingCount: Int,
) {
  val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
  if (tab == NexoraTab.MODELS && missingCount > 0) {
    BadgedBox(
      badge = {
        Badge(containerColor = RoseAlert) {
          Text(text = missingCount.toString())
        }
      }
    ) {
      Icon(imageVector = icon, contentDescription = stringResource(tab.labelRes))
    }
  } else {
    Icon(imageVector = icon, contentDescription = stringResource(tab.labelRes))
  }
}
