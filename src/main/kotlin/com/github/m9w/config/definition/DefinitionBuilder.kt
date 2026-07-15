package com.github.m9w.config.definition

class DefinitionBuilder<T> {
    var externalUpdate: (String) -> Unit = {}
    var onUpdate: (T) -> Unit = {}

    fun build(): Definition<T> {
        return Definition(externalUpdate, onUpdate)
    }
}