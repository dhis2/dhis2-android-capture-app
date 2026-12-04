package org.dhis2.mobile.commons.ui

import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.hisp.dhis.mobile.ui.designsystem.theme.dropShadow

/** snackBar host with the design system shadow; the design system has no snackBar of its own. */
@Composable
fun DHIS2SnackBarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    SnackbarHost(hostState = hostState, modifier = modifier) { data ->
        Snackbar(
            modifier = Modifier.dropShadow(shape = SnackbarDefaults.shape),
            snackbarData = data,
        )
    }
}
