package com.mudita.map.common.savedstate

import androidx.lifecycle.SavedStateHandle

class SavedStateStringSet(
    private val savedStateHandle: SavedStateHandle,
    private val key: String,
) {
    private val set: MutableSet<String> =
        savedStateHandle.get<ArrayList<String>>(key)?.toMutableSet() ?: mutableSetOf()

    fun isEmpty() = set.isEmpty()

    fun addAll(ids: Collection<String>) {
        if (set.addAll(ids)) save()
    }

    fun remove(id: String) {
        if (set.remove(id)) save()
    }

    fun removeAll(ids: Collection<String>) {
        if (set.removeAll(ids.toSet())) save()
    }

    fun all(predicate: (String) -> Boolean) = set.all(predicate)

    private fun save() {
        savedStateHandle[key] = ArrayList(set)
    }
}
