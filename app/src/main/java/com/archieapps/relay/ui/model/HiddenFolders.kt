package com.archieapps.relay.ui.model

private const val MIN_HIDDEN_QUERY = 3

fun hiddenFolderIds(channels: List<Channel>): Set<String> {
    val childrenByParent = channels.groupBy { it.parentId }
    val hidden = mutableSetOf<String>()
    val pending = ArrayDeque(channels.filter { it.isHidden && !it.isSecure }.map { it.id })
    while (pending.isNotEmpty()) {
        val id = pending.removeFirst()
        if (hidden.add(id)) childrenByParent[id].orEmpty().forEach { pending.addLast(it.id) }
    }
    return hidden
}

fun canToggleHidden(channel: Channel, hiddenIds: Set<String>): Boolean =
    !channel.isSecure && (channel.isHidden || channel.id !in hiddenIds)

fun shareDestinations(channels: List<Channel>, query: String): List<Channel> {
    val term = query.trim()
    val matches = channels.filter { it.name.contains(term, ignoreCase = true) }
    if (term.length >= MIN_HIDDEN_QUERY) return matches
    val hiddenIds = hiddenFolderIds(channels)
    return matches.filter { it.id !in hiddenIds || it.name.trim().equals(term, ignoreCase = true) }
}
