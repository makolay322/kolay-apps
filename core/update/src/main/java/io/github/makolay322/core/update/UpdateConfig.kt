package io.github.makolay322.core.update

data class UpdateConfig(
    val repoBase: String,
    val manifestUrl: String,
    val publicKeyPem: String,
    val appLabel: String,
    val apkFileName: String,
    val userAgent: String,
)
