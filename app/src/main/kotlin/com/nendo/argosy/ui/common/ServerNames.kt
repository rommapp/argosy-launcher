package com.nendo.argosy.ui.common

/**
 * A server's [address] the way a player says it, without the scheme.
 */
fun serverName(address: String): String = address.substringAfter("://").trimEnd('/')
