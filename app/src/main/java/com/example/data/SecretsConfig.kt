package com.example.data

import com.example.BuildConfig
import com.example.model.BackendMode

data class Mt5Secrets(
    val metaApiToken: String = "",
    val backendUrl: String = "",
    val bridgeToken: String = "",
    val login: String = "",
    val server: String = "",
    val password: String = "",
) {
    /**
     * Supports METAAPI_TOKEN directly, or auto-detects if the user pasted a MetaApi JWT token
     * into MT5_BRIDGE_TOKEN when no custom MT5_BACKEND_URL was supplied.
     */
    val effectiveMetaApiToken: String
        get() = when {
            metaApiToken.isNotBlank() -> metaApiToken
            backendUrl.isBlank() && looksLikeJwt(bridgeToken) -> bridgeToken
            else -> ""
        }

    val hasBackendUrl: Boolean get() = backendUrl.isNotBlank()
    val hasMetaApiToken: Boolean get() = effectiveMetaApiToken.isNotBlank()
    val hasPassword: Boolean get() = password.isNotBlank()
    val hasMt5Credentials: Boolean
        get() = login.isNotBlank() && server.isNotBlank() && password.isNotBlank()
    val hasLiveBackendCreds: Boolean
        get() = backendUrl.isNotBlank() && hasMt5Credentials
    val hasDirectMetaApiCreds: Boolean
        get() = hasMetaApiToken && hasMt5Credentials
    val hasAnyCreds: Boolean
        get() = hasMetaApiToken || hasBackendUrl || bridgeToken.isNotBlank() ||
            login.isNotBlank() || server.isNotBlank() || password.isNotBlank()

    val preferredMode: BackendMode?
        get() = when {
            hasLiveBackendCreds -> BackendMode.FULL_METAAPI
            hasDirectMetaApiCreds -> BackendMode.DIRECT_METAAPI
            hasBackendUrl -> BackendMode.EA_BRIDGE
            else -> null
        }

    fun loadedItemsLabel(): String {
        val parts = buildList {
            if (login.isNotBlank()) add("Login")
            if (server.isNotBlank()) add("Server")
            if (password.isNotBlank()) add("Password")
            if (hasMetaApiToken) add("MetaApi Token")
            if (backendUrl.isNotBlank()) add("Backend URL")
            if (bridgeToken.isNotBlank() && !looksLikeJwt(bridgeToken)) add("Bridge Token")
        }
        return if (parts.isEmpty()) "None" else parts.joinToString(" • ")
    }

    fun missingAutoLoginReason(): String? {
        if (preferredMode != null || !hasAnyCreds) return null
        val missing = buildList {
            if (!hasMetaApiToken && !hasBackendUrl) add("METAAPI_TOKEN (from metaapi.cloud) or MT5_BACKEND_URL")
            if (login.isBlank()) add("MT5_LOGIN")
            if (server.isBlank()) add("MT5_SERVER")
            if (password.isBlank()) add("MT5_PASSWORD")
        }
        return "Loaded from Secrets (${loadedItemsLabel()}), but Android cannot log in to a broker MT5 server directly without: ${missing.joinToString(", ")}. Add METAAPI_TOKEN in AI Studio Secrets for direct MT5 login (or tap Start for Demo Sandbox)."
    }

    private fun looksLikeJwt(token: String): Boolean {
        val t = token.trim()
        return t.length > 60 && t.startsWith("eyJ") && t.count { it == '.' } >= 2
    }
}

object SecretsConfig {
    fun cleanSecret(raw: String?, stripQuotes: Boolean = true): String {
        var trimmed = raw?.trim().orEmpty()
        if (stripQuotes && trimmed.length >= 2) {
            val first = trimmed.first()
            val last = trimmed.last()
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                trimmed = trimmed.substring(1, trimmed.length - 1).trim()
            }
        }
        if (trimmed.isEmpty() || trimmed.endsWith("_PLACEHOLDER", ignoreCase = true)) {
            return ""
        }
        return trimmed
    }

    fun normalizeUrl(raw: String?): String {
        val cleaned = cleanSecret(raw, stripQuotes = true).trimEnd('/')
        if (cleaned.isEmpty()) return ""
        if (cleaned.contains("://")) return cleaned
        val lower = cleaned.lowercase()
        val isLocal = lower.startsWith("localhost") || lower.startsWith("127.0.0.1") || lower.startsWith("10.0.2.2")
        return if (isLocal) "http://$cleaned" else "https://$cleaned"
    }

    fun load(): Mt5Secrets = Mt5Secrets(
        metaApiToken = cleanSecret(BuildConfig.METAAPI_TOKEN, stripQuotes = true),
        backendUrl = normalizeUrl(BuildConfig.MT5_BACKEND_URL),
        bridgeToken = cleanSecret(BuildConfig.MT5_BRIDGE_TOKEN, stripQuotes = true),
        login = cleanSecret(BuildConfig.MT5_LOGIN, stripQuotes = true),
        server = cleanSecret(BuildConfig.MT5_SERVER, stripQuotes = true),
        password = cleanSecret(BuildConfig.MT5_PASSWORD, stripQuotes = false),
    )
}
