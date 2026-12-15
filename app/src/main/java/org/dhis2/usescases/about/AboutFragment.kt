package org.dhis2.usescases.about

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import org.dhis2.mobile.about.ui.screen.AboutScreen
import org.dhis2.mobile.about.ui.viewmodel.AboutViewModel
import org.dhis2.usescases.general.FragmentGlobalAbstract
import org.hisp.dhis.mobile.ui.designsystem.theme.DHIS2Theme
import org.koin.androidx.viewmodel.ext.android.viewModel

class AboutFragment : FragmentGlobalAbstract() {
    private val aboutViewModel: AboutViewModel by viewModel()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View =
        ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                DHIS2Theme {
                    AboutScreen(
                        viewmodel = aboutViewModel,
                        onDisplayPrivacyPolicy = ::navigateToPrivacyPolicy,
                    )
                }
            }
        }

    private fun navigateToPrivacyPolicy() {
        activity?.let {
            startActivity(Intent(it, PolicyView::class.java))
        }
    }
}
