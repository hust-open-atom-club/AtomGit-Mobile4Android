package com.hfad.atomgit.data.model

/** 组织；只用于展示我可访问的项目，不含成员与权限管理。 */
data class Org(
    val login: String,
    val name: String? = null,
    val avatarUrl: String? = null,
    val htmlUrl: String? = null,
) {
    val displayName: String get() = name?.takeIf { it.isNotBlank() } ?: login
}
