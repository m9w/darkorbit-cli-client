package com.github.m9w.config

import com.github.m9w.config.definition.Definition
import com.github.m9w.config.definition.DefinitionBuilder
import com.github.m9w.config.entity.ConfigNode
import com.github.m9w.config.property.BasicFactory
import com.github.m9w.config.property.BasicProperty
import com.github.m9w.config.property.Prefix


fun <T> staticConfig(default: T, persist: Boolean = true, definition: DefinitionBuilder<T>.()->Unit = {}): StaticFactory<T> =
    StaticFactory(default, persist, DefinitionBuilder<T>().apply{ definition() }.build())
fun <T> accountConfig(default: T, persist: Boolean = true, definition: DefinitionBuilder<T>.()->Unit = {}): AccountFactory<T> =
    AccountFactory(default, persist, DefinitionBuilder<T>().apply{ definition() }.build())
fun <T> config(default: T, persist: Boolean = true, definition: DefinitionBuilder<T>.()->Unit = {}): ConfigSetFactory<T> =
    ConfigSetFactory(default, persist, DefinitionBuilder<T>().apply{ definition() }.build())

class StaticProp<T>(node: ConfigNode.Root, default: T, definition: Definition<T>) : BasicProperty<T>(node, default, definition)
class AccountProp<T>(node: ConfigNode.Root, default: T, definition: Definition<T>) : BasicProperty<T>(node, default, definition)
class ConfigSetProp<T>(node: ConfigNode.Root, default: T, definition: Definition<T>) : BasicProperty<T>(node, default, definition)

class StaticFactory<T>(default: T, persist: Boolean = true, definition: Definition<T>)
        : BasicFactory<T, StaticProp<T>>({ StaticProp(it, default, definition) }, persist) {
    override val prefix: Prefix = Prefix.STATIC
}

class AccountFactory<T>(default: T, persist: Boolean = true, definition: Definition<T>)
        : BasicFactory<T, AccountProp<T>>({ AccountProp(it, default, definition) }, persist) {
    override val prefix: Prefix = Prefix.ACCOUNT
}

class ConfigSetFactory<T>(default: T, persist: Boolean = true, definition: Definition<T>)
        : BasicFactory<T, ConfigSetProp<T>>({ ConfigSetProp(it, default, definition) }, persist) {
    override val prefix: Prefix = Prefix.CONFIG_SET
}