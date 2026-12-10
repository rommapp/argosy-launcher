package com.nendo.argosy.ui.screens.gamedetail

internal fun buildMoreOptions(ctx: MoreOptionsContext): List<MoreOptionAction> =
    moreOptionRows(ctx).mapNotNull { it.moreOptionAction() }
