package net.ragiljarvis.lara.dto

/**
 * A user-defined group shown on the mobile main screen.
 *
 * A group is a container of *references* (server guids), never a copy of the profile payload: a
 * server stays owned by its original subscription and can appear in a subscription tab and in a
 * group at the same time. Deleting a group never deletes the referenced servers.
 *
 * Groups form a tree through [parentId] (empty string = root), up to
 * [net.ragiljarvis.lara.AppConfig.USER_GROUP_MAX_DEPTH] levels.
 */
data class UserGroupItem(
    val id: String,
    val name: String,
    val parentId: String = "",
    val collapsed: Boolean = true,
    val serverCount: Int = 0,
    val depth: Int = 0,
)
