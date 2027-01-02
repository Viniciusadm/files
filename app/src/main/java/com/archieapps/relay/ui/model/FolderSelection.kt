package com.archieapps.relay.ui.model

data class HiddenChange(val ids: List<String>, val hidden: Boolean)

fun keepVisible(selected: Set<String>, visible: Set<String>): Set<String> =
    if (visible.containsAll(selected)) selected else selected intersect visible

fun folderTree(roots: Collection<String>, parents: Map<String, String?>): Set<String> {
    val children = parents.entries.groupBy({ it.value }, { it.key })
    val tree = mutableSetOf<String>()
    val pending = ArrayDeque(roots)
    while (pending.isNotEmpty()) {
        val id = pending.removeFirst()
        if (tree.add(id)) children[id].orEmpty().forEach { pending.addLast(it) }
    }
    return tree
}

fun topmostFolders(selected: Set<String>, parents: Map<String, String?>): List<String> {
    fun insideSelected(id: String): Boolean {
        val seen = mutableSetOf(id)
        var parent = parents[id]
        while (parent != null && seen.add(parent)) {
            if (parent in selected) return true
            parent = parents[parent]
        }
        return false
    }

    val top = selected.filterNot(::insideSelected).toMutableList()
    while (true) {
        val covered = folderTree(top, parents)
        top += selected.firstOrNull { it !in covered } ?: return top
    }
}

fun hiddenChange(selected: Set<String>, channels: List<Channel>, hiddenIds: Set<String>): HiddenChange? {
    val picked = channels.filter { it.id in selected }
    if (picked.isEmpty()) return null
    val parents = channels.parents()
    val marked = picked.filter { it.isHidden && canToggleHidden(it, hiddenIds) }.map { it.id }
    if (marked.isNotEmpty()) {
        val covered = folderTree(marked, parents)
        return if (picked.all { it.id in covered }) HiddenChange(marked, hidden = false) else null
    }
    if (picked.any { !canToggleHidden(it, hiddenIds) }) return null
    return HiddenChange(topmostFolders(picked.map { it.id }.toSet(), parents), hidden = true)
}

fun nestedFolderCount(selected: Set<String>, channels: List<Channel>): Int =
    folderTree(selected, channels.parents()).size - selected.size

fun deleteTitle(folders: Int, files: Int): String = when {
    files == 0 -> if (folders == 1) "Excluir pasta?" else "Excluir $folders pastas?"
    folders == 0 -> if (files == 1) "Excluir arquivo?" else "Excluir $files arquivos?"
    else -> "Excluir ${folders + files} itens?"
}

fun deleteMessage(folders: Int, nested: Int, files: Int): String {
    val folderText = if (folders == 1) "1 pasta" else "$folders pastas"
    val fileText = if (files == 1) "1 arquivo" else "$files arquivos"
    val summary = when {
        files == 0 -> folderText + if (folders == 1) " será excluída." else " serão excluídas."
        folders == 0 -> fileText + if (files == 1) " será excluído." else " serão excluídos."
        else -> "$folderText e $fileText serão excluídos."
    }
    val inside = when {
        folders == 0 -> ""
        else -> " Tudo o que está dentro " + (if (folders == 1) "da pasta" else "das pastas") + " também será removido" + when (nested) {
            0 -> "."
            1 -> ", incluindo 1 subpasta."
            else -> ", incluindo $nested subpastas."
        }
    }
    return "$summary$inside Esta ação não pode ser desfeita."
}

fun List<Channel>.parents(): Map<String, String?> = associate { it.id to it.parentId }
