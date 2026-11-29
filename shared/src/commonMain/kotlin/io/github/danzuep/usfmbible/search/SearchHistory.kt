package io.github.danzuep.usfmbible.search

interface SearchHistory {
    fun saveRecentQuery(query: String)

    fun clearHistory()
}