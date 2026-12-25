package com.nendo.argosy.ui.screens.setup

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.primitives.ArgosyIndeterminateProgressBar
import com.nendo.argosy.ui.screens.setup.components.SetupErrorLine
import com.nendo.argosy.ui.screens.setup.components.SetupFieldRow
import com.nendo.argosy.ui.screens.setup.components.scrolledToWhen
import com.nendo.argosy.ui.theme.Dimens

private const val MASK_CHAR = "•"

@get:StringRes
internal val ProviderField.labelRes: Int
    get() = when (this) {
        ProviderField.IGDB_CLIENT_ID -> R.string.setup_metadata_igdb_id_label
        ProviderField.IGDB_SECRET -> R.string.setup_metadata_igdb_secret_label
        ProviderField.RA_WEB_API_KEY -> R.string.setup_metadata_ra_key_label
    }

internal val ProviderField.masked: Boolean
    get() = this != ProviderField.IGDB_CLIENT_ID

@StringRes
internal fun ProvidersError.textRes(): Int = when (this) {
    ProvidersError.IGDB_INCOMPLETE -> R.string.setup_metadata_error_igdb_incomplete
    ProvidersError.IGDB_INVALID -> R.string.setup_metadata_error_igdb_invalid
    ProvidersError.IGDB_UNREACHABLE -> R.string.setup_metadata_error_igdb_unreachable
    ProvidersError.RA_REJECTED -> R.string.setup_metadata_error_ra_rejected
    ProvidersError.RA_UNREACHABLE -> R.string.setup_metadata_error_ra_unreachable
}

@Composable
internal fun MetadataProvidersPage(state: SetupUiState, viewModel: SetupViewModel) {
    val focus = focusedTarget(state)
    val providers = state.providers
    SetupPageBody(
        state = state,
        viewModel = viewModel,
        context = { ProvidersContext() },
        scrolls = true,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Dimens.listGap),
        ) {
            ProviderField.entries.forEach { field ->
                val value = providers.valueOf(field)
                SetupFieldRow(
                    label = stringResource(field.labelRes),
                    value = if (field.masked) MASK_CHAR.repeat(value.length) else value,
                    placeholder = stringResource(R.string.setup_metadata_field_placeholder),
                    focused = focus == SetupTarget.Provider(field),
                    onOpen = { viewModel.tap(SetupTarget.Provider(field)) },
                    modifier = Modifier.scrolledToWhen(focus == SetupTarget.Provider(field)),
                )
            }
            providers.error?.let { SetupErrorLine(stringResource(it.textRes())) }
            if (providers.checking) ArgosyIndeterminateProgressBar(modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
internal fun ProvidersContext() {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        Text(stringResource(R.string.setup_metadata_context_free))
        Text(stringResource(R.string.setup_metadata_context_igdb))
        Text(stringResource(R.string.setup_metadata_context_ra))
    }
}
