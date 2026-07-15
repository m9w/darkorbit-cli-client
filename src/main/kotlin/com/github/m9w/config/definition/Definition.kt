package com.github.m9w.config.definition

class Definition<T>(
    val externalUpdate: (String) -> Unit,
    val onUpdate: (T) -> Unit,
)