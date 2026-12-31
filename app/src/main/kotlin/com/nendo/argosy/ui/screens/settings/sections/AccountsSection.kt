package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.QrCodeWithOverlay
import com.nendo.argosy.ui.primitives.rowRestFill
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.screens.settings.AccountRowAction
import com.nendo.argosy.ui.screens.settings.AccountUi
import com.nendo.argosy.ui.screens.settings.AccountsState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.LocalSettingsTouchFocus
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.screens.settings.components.SettingsRowTapArea
import com.nendo.argosy.ui.screens.settings.components.SettingsRowsSkeleton
import com.nendo.argosy.ui.screens.settings.components.ShortPairingCode
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.isShortScreen

internal sealed class AccountsItem(val key: String) {
    class Header(key: String, val titleRes: Int) : AccountsItem(key)
    class Gap(key: String) : AccountsItem(key)
    class Account(val account: AccountUi) : AccountsItem("account-${account.id}")
    data object AddAccount : AccountsItem("addAccount")
    class NeedsSyncNotice(
        key: String,
        val titleRes: Int,
        val titles: List<String>
    ) : AccountsItem(key)

    val isFocusable: Boolean
        get() = when (this) {
            is Header, is Gap, is NeedsSyncNotice -> false
            else -> true
        }
}

internal fun accountsItems(state: AccountsState): List<AccountsItem> = buildList {
    add(AccountsItem.Header("accountsHeader", R.string.settings_accounts_section_paired))
    state.accounts.forEach { add(AccountsItem.Account(it)) }
    add(AccountsItem.Gap("manageGap"))
    add(AccountsItem.AddAccount)
    if (state.needsSyncSaveTitles.isNotEmpty()) {
        add(AccountsItem.Gap("needsSyncSaveGap"))
        add(
            AccountsItem.NeedsSyncNotice(
                key = "needsSyncSaves",
                titleRes = R.string.settings_accounts_needs_sync_saves,
                titles = state.needsSyncSaveTitles
            )
        )
    }
    if (state.needsSyncStateTitles.isNotEmpty()) {
        add(AccountsItem.Gap("needsSyncStateGap"))
        add(
            AccountsItem.NeedsSyncNotice(
                key = "needsSyncStates",
                titleRes = R.string.settings_accounts_needs_sync_states,
                titles = state.needsSyncStateTitles
            )
        )
    }
}

internal fun accountsFocusableItems(state: AccountsState): List<AccountsItem> =
    accountsItems(state).filter { it.isFocusable }

internal fun accountsItemAtFocusIndex(focusIndex: Int, state: AccountsState): AccountsItem? =
    accountsFocusableItems(state).getOrNull(focusIndex)

internal fun accountsMaxFocusIndex(state: AccountsState): Int =
    (accountsFocusableItems(state).size - 1).coerceAtLeast(0)

@Composable
fun AccountsSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val accounts = uiState.accounts

    if (accounts.pairing.active) {
        AccountPairingPane(uiState, viewModel)
        return
    }

    if (accounts.switchInProgress) {
        AccountSwitchProgressPane(accounts)
        return
    }

    val listState = rememberLazyListState()
    val rows = remember(accounts) {
        var focusIndex = 0
        accountsItems(accounts).map { item ->
            if (item.isFocusable) item to focusIndex++ else item to -1
        }
    }

    val focusedListIndex = remember(rows, uiState.focusedIndex) {
        rows.indexOfFirst { it.second == uiState.focusedIndex }.coerceAtLeast(0)
    }

    FocusedScroll(
        listState = listState,
        focusedIndex = focusedListIndex,
        isTouchMode = LocalSettingsTouchFocus.current.isTouchMode
    )

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = Dimens.spacingMd),
        contentPadding = PaddingValues(top = Dimens.spacingMd, bottom = Dimens.spacingXxl),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        items(rows, key = { it.first.key }) { (item, focusIndex) ->
            SettingsRowTapArea(focusIndex) {
                when (item) {
                    is AccountsItem.Header -> GroupHeader(stringResource(item.titleRes))
                    is AccountsItem.Gap -> Spacer(modifier = Modifier.height(Dimens.spacingLg))
                    is AccountsItem.NeedsSyncNotice ->
                        NeedsSyncCard(stringResource(item.titleRes), item.titles)
                    is AccountsItem.Account -> AccountRow(
                        account = item.account,
                        state = accounts,
                        isFocused = focusIndex == uiState.focusedIndex,
                        onSwitch = { viewModel.requestAccountSwitch(item.account.id) },
                        onRemove = { viewModel.requestAccountRemoval(item.account.id) },
                        onSelectAction = { viewModel.setAccountRowAction(item.account, it) }
                    )
                    AccountsItem.AddAccount -> ActionPreference(
                        title = stringResource(R.string.settings_accounts_add_title),
                        subtitle = accounts.activeAccount
                            ?.let { stringResource(R.string.settings_accounts_add_subtitle, it.serverLabel) }
                            ?: stringResource(R.string.settings_accounts_add_subtitle_locked),
                        icon = Icons.Default.PersonAdd,
                        isEnabled = accounts.activeAccount != null,
                        isFocused = focusIndex == uiState.focusedIndex,
                        onClick = { viewModel.startAddAccount() }
                    )
                }
            }
        }

        if (accounts.isLoading) {
            item(key = "accountsLoading") {
                SettingsRowsSkeleton(label = stringResource(R.string.settings_accounts_loading))
            }
        } else if (accounts.accounts.isEmpty()) {
            item(key = "accountsEmpty") { NoAccountsCard() }
        }
    }
}

@Composable
private fun AccountRow(
    account: AccountUi,
    state: AccountsState,
    isFocused: Boolean,
    onSwitch: () -> Unit,
    onRemove: () -> Unit,
    onSelectAction: (AccountRowAction) -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val actions = state.actionsFor(account)
    val selected = if (isFocused) state.selectedActionFor(account) else null
    val removable = state.canRemove(account)
    val shape = RoundedCornerShape(Dimens.radiusControl)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowRestFill(), shape)
            .argosyFocusIndicators(focused = isFocused, indicators = FocusIndicators.ListRow, shape = shape)
            .clip(shape)
            .padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RowText(
                label = account.username,
                supporting = account.serverLabel,
                focused = isFocused,
                modifier = Modifier.weight(1f)
            )
            if (account.isActive) {
                Text(
                    text = stringResource(R.string.settings_accounts_active_badge),
                    style = type.caption,
                    color = theme.accentInk
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
            actions.forEach { action ->
                when (action) {
                    AccountRowAction.SWITCH -> ActionButton(
                        label = stringResource(R.string.settings_accounts_action_switch),
                        icon = Icons.Default.SwapHoriz,
                        onClick = {
                            onSelectAction(AccountRowAction.SWITCH)
                            onSwitch()
                        },
                        focused = selected == AccountRowAction.SWITCH,
                        primary = true
                    )
                    AccountRowAction.REMOVE -> ActionButton(
                        label = stringResource(R.string.settings_accounts_action_remove),
                        icon = Icons.Default.Delete,
                        onClick = {
                            onSelectAction(AccountRowAction.REMOVE)
                            onRemove()
                        },
                        focused = selected == AccountRowAction.REMOVE,
                        enabled = removable
                    )
                }
            }
        }

        if (!removable) {
            Text(
                text = if (state.accounts.size <= 1) {
                    stringResource(R.string.settings_accounts_remove_blocked_only)
                } else {
                    stringResource(R.string.settings_accounts_remove_blocked_active)
                },
                style = type.caption,
                color = theme.textSecondary
            )
        }
    }
}

@Composable
private fun NeedsSyncCard(title: String, titles: List<String>) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(rowRestFill())
            .padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        GroupHeader(title = title, inset = false)
        Text(
            text = stringResource(R.string.settings_accounts_needs_sync_message),
            style = type.caption,
            color = theme.textSecondary
        )
        titles.forEach { gameTitle ->
            Text(
                text = gameTitle,
                style = type.body,
                color = theme.textPrimary
            )
        }
    }
}

@Composable
private fun NoAccountsCard() {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(rowRestFill())
            .padding(Dimens.spacingLg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Icon(
            imageVector = Icons.Default.CloudOff,
            contentDescription = null,
            tint = theme.textSecondary,
            modifier = Modifier.size(Dimens.iconLg)
        )
        Text(
            text = stringResource(R.string.settings_accounts_empty_title),
            style = type.sectionTitle,
            color = theme.textPrimary
        )
        Text(
            text = stringResource(R.string.settings_accounts_empty_message),
            style = type.caption,
            color = theme.textSecondary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun AccountSwitchProgressPane(state: AccountsState) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(Dimens.spacingLg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd, Alignment.CenterVertically)
    ) {
        Text(
            text = if (state.isResumingSwitch) {
                stringResource(R.string.settings_accounts_switch_resuming)
            } else {
                stringResource(R.string.settings_accounts_switch_title)
            },
            style = type.sectionTitle,
            color = theme.textPrimary
        )
        Text(
            text = state.switchProgressLabel
                ?: stringResource(R.string.settings_accounts_switch_working),
            style = type.body,
            color = theme.textSecondary
        )
        BusyIndicator(modifier = Modifier.size(Dimens.iconXl))
        Text(
            text = stringResource(R.string.settings_accounts_switch_message),
            style = type.caption,
            color = theme.textSecondary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun AccountPairingPane(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val pairing = uiState.accounts.pairing
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val short = isShortScreen()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(if (short) Dimens.spacingSm else Dimens.spacingMd),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Text(
            text = stringResource(R.string.settings_accounts_pairing_title),
            style = type.sectionTitle,
            color = theme.textPrimary
        )
        Text(
            text = stringResource(R.string.settings_accounts_pairing_message),
            style = type.caption,
            color = theme.textSecondary,
            textAlign = TextAlign.Center
        )

        if (pairing.connecting) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Dimens.spacingLg),
                contentAlignment = Alignment.Center
            ) {
                BusyIndicator()
            }
        }

        if (short) {
            ShortPairingCode(url = pairing.verificationUrl, code = pairing.userCode)
        } else {
            pairing.verificationUrl?.let { url ->
                QrCodeWithOverlay(data = url)
            }

            pairing.userCode?.let { code ->
                Text(
                    text = code,
                    style = type.sectionTitle.copy(fontFamily = FontFamily.Monospace),
                    color = theme.textPrimary
                )
            }

            pairing.verificationUrl?.let { url ->
                Text(
                    text = url,
                    style = type.caption,
                    color = theme.textSecondary
                )
            }
        }

        pairing.error?.let { message ->
            Text(
                text = message,
                style = type.caption,
                color = theme.statusCritical,
                textAlign = TextAlign.Center
            )
        }

        if (!short) Spacer(modifier = Modifier.height(Dimens.spacingSm))

        ActionButton(
            label = if (pairing.error != null) {
                stringResource(R.string.settings_accounts_pairing_retry)
            } else {
                stringResource(R.string.settings_accounts_pairing_cancel)
            },
            icon = if (pairing.error != null) Icons.Default.Refresh else Icons.Default.Close,
            onClick = {
                if (pairing.error != null) {
                    viewModel.retryAddAccountPairing()
                } else {
                    viewModel.cancelAddAccount()
                }
            },
            focused = true,
            primary = pairing.error != null
        )
    }
}
