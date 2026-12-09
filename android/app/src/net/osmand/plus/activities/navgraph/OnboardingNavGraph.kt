package net.osmand.plus.activities.navgraph

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.mudita.map.common.navigation.Screen
import com.mudita.map.common.navigation.navigateToDownload
import com.mudita.onboarding.ui.downloadmapmanually.OnboardingDownloadMapManuallyScreen
import com.mudita.onboarding.ui.downloadsuggestedmap.OnboardingDownloadSuggestedMapScreen
import com.mudita.onboarding.ui.offline.OnboardingOfflineScreen
import com.mudita.onboarding.ui.welcome.OnboardingWelcomeScreen
fun NavGraphBuilder.onboardingNavGraph(
    navController: NavController,
    onFinishOnboarding: () -> Unit,
) {
    composable(Screen.OnboardingWelcome.route) {
        OnboardingWelcomeScreen(
            onContinueClick = {
                navController.navigate(Screen.OnboardingOffline.route)
            }
        )
    }
    composable(Screen.OnboardingOffline.route) {
        OnboardingOfflineScreen(
            onNavigateToDownloadMapManually = {
                navController.navigate(Screen.OnboardingDownloadMapManually.route)
            },
            onNavigateToDownloadSuggestedMap = {
                navController.navigate(Screen.OnboardingDownloadSuggestedMap.route)
            },
        )
    }
    composable(Screen.OnboardingDownloadMapManually.route) {
        OnboardingDownloadMapManuallyScreen(
            onSetupMapsClick = { navController.navigateToDownload(isInitialSetup = true) },
            onSkipSetupClicked = onFinishOnboarding,
        )
    }
    composable(Screen.OnboardingDownloadSuggestedMap.route) {
        OnboardingDownloadSuggestedMapScreen(
            onProceedClicked = onFinishOnboarding,
            onNavigateToDownloadMapManually = {
                navController.navigate(Screen.OnboardingDownloadMapManually.route) {
                    popUpTo(Screen.OnboardingDownloadSuggestedMap.route) { inclusive = true }
                }
            },
            onOpenSettingsClicked = {
                navController.navigate(Screen.Settings.route)
            },
        )
    }
}
