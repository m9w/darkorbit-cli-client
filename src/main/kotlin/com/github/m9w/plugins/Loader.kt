package com.github.m9w.plugins

import com.darkorbit.ProtocolPacket
import com.github.m9w.config.AccountProp
import com.github.m9w.config.ConfigSetProp
import com.github.m9w.config.StaticProp
import com.github.m9w.context.Context
import com.github.m9w.feature.Classifier
import com.github.m9w.feature.annotations.OnEvent
import com.github.m9w.feature.annotations.OnPackage
import com.github.m9w.feature.annotations.Repeat
import com.github.m9w.plugins.dao.DynamicModule
import com.github.m9w.plugins.dao.Plugin
import com.github.m9w.plugins.dao.PluginDefinition
import com.github.m9w.plugins.dao.handlers.OnEventHandler
import com.github.m9w.plugins.dao.handlers.OnPackageHandler
import com.github.m9w.plugins.dao.handlers.RepeatHandler
import java.io.File
import java.net.URLClassLoader
import java.security.MessageDigest
import kotlin.reflect.KClass
import kotlin.reflect.KProperty
import kotlin.reflect.full.allSupertypes
import kotlin.reflect.full.declaredMemberProperties
import kotlin.reflect.full.isSuperclassOf
import kotlin.reflect.full.memberFunctions
import kotlin.reflect.jvm.isAccessible
import kotlin.reflect.jvm.javaField
import kotlin.reflect.jvm.jvmErasure
import kotlin.script.experimental.api.*
import kotlin.script.experimental.host.ScriptingHostConfiguration
import kotlin.script.experimental.host.StringScriptSource
import kotlin.script.experimental.jvm.*
import kotlin.script.experimental.jvmhost.BasicJvmScriptingHost
import kotlin.script.experimental.jvmhost.CompiledScriptJarsCache

object Loader {
    val cacheDir = File("cache").apply { mkdirs() }

    val host = BasicJvmScriptingHost(ScriptingHostConfiguration {
        jvm {
            compilationCache(CompiledScriptJarsCache { script, _ ->
                File(cacheDir, "plugin_${script.name}_${script.getMD5()}.jar").also { currentFile ->
                    if (!currentFile.isFile) {
                        cacheDir.listFiles { _, name -> name.startsWith("plugin_${script.name}_") && name.endsWith(".jar") }
                            ?.filter { it != currentFile }
                            ?.forEach { file -> file.delete() }
                    }
                }
            })
        }
    })

    fun load(plugin: Plugin): PluginDefinition {
        val start = System.currentTimeMillis()
        val classLoader = URLClassLoader(arrayOf())
        val compilationConfiguration = ScriptCompilationConfiguration { jvm {
            dependenciesFromClassloader(wholeClasspath = true)
            jvmTarget("24")
        } }
        val evaluationConfiguration = ScriptEvaluationConfiguration { jvm { baseClassLoader(classLoader) } }

        val scriptCode = StringScriptSource(plugin.text, plugin.name)

        val errorMessages = mutableListOf<DiagnosticMarker>()
        val value = host.eval(scriptCode, compilationConfiguration, evaluationConfiguration)
            .onFailure { errorMessages.addAll(it.reports.filter { it.location != null }.map(::DiagnosticMarker)) }
            .valueOrNull()?.returnValue

        val rootClass = value?.scriptClass
        val rootInstance = value?.scriptInstance

        val modules = rootClass?.nestedClasses?.mapNotNull { moduleClass -> dynamicModuleBuilder(moduleClass, errorMessages) } ?: listOf()
        println("Loading ${plugin.name}(${System.currentTimeMillis()-start}ms) :: ${value != null} ")
        if (value == null) errorMessages.forEach { println(it) }
        return PluginDefinition(classLoader, rootClass, rootInstance, errorMessages, rootInstance != null, modules)
    }

    fun dynamicModuleBuilder(moduleClass: KClass<*>, errorMessages: MutableList<DiagnosticMarker> = mutableListOf(), block: (()->Any)? = null): DynamicModule? {
        val abstraction = moduleClass.allSupertypes.find { it.classifier == Classifier::class }?.arguments[0]?.type?.classifier as? KClass<*> ?: moduleClass

        val dependencies = moduleClass.declaredMemberProperties
            .filter { it.isDelegatedBy(Context::class) && !it.isDelegatedBy(Context.Optional::class) }
            .onEach { it.isAccessible = true }
        val optionalDependencies = moduleClass.declaredMemberProperties
            .filter { it.isDelegatedBy(Context.Optional::class) }
            .onEach { it.isAccessible = true }

        val configProps = moduleClass.declaredMemberProperties.filter { it.isDelegatedBy(ConfigSetProp::class) }.onEach { it.isAccessible = true }
        val accountProps = moduleClass.declaredMemberProperties.filter { it.isDelegatedBy(AccountProp::class) }.onEach { it.isAccessible = true }
        val staticProps = moduleClass.declaredMemberProperties.filter { it.isDelegatedBy(StaticProp::class) }.onEach { it.isAccessible = true }

        val func = moduleClass.memberFunctions
        val onPackageHandlers = func.mapNotNull { method -> method.annotations.filterIsInstance<OnPackage>().firstOrNull()?.let {
            if (method.parameters.size != 2 || !ProtocolPacket::class.isSuperclassOf(method.parameters[1].type.classifier as KClass<*>))
                errorMessages.add(DiagnosticMarker(4, "Unexpected argument count in $method, @OnPackage handlers should have one parameter with packet type.", 0, 0, 0, 0)).let { null }
            else OnPackageHandler(method.apply { isAccessible = true }, method.parameters[1].type.jvmErasure)
        } }
        val repeatableHandlers = func.mapNotNull { method -> method.annotations.filterIsInstance<Repeat>().firstOrNull()?.let {
            if (method.parameters.size != 1)
                errorMessages.add(DiagnosticMarker(4, "Unexpected argument count in $method, @Repeat handlers shouldn't have parameters.", 0, 0, 0, 0)).let { null }
            else RepeatHandler(method.apply { isAccessible = true }, it.ms, it.noInitDelay)
        } }
        val onEventHandlers = func.mapNotNull { method -> method.annotations.filterIsInstance<OnEvent>().firstOrNull()?.let {
            if (method.parameters.size != 1 && !(method.parameters.size == 2 && method.parameters[1].type.classifier == String::class))
                errorMessages.add(DiagnosticMarker(4, "Unexpected argument count in $method, @OnEvent handlers should have one String parameter or one.", 0, 0, 0, 0)).let { null }
            else OnEventHandler(method.apply { isAccessible = true }, it.event)
        } }
        if (abstraction == moduleClass && listOf<List<*>>(dependencies, optionalDependencies, configProps, accountProps, staticProps, onPackageHandlers, repeatableHandlers, onEventHandlers).all { it.isEmpty() }) return null
        return DynamicModule(moduleClass, abstraction, dependencies, optionalDependencies, configProps, accountProps, staticProps, onPackageHandlers, repeatableHandlers, onEventHandlers, block)
    }

    fun KProperty<*>.isDelegatedBy(delegateClass: KClass<*>) = javaField?.type?.let(delegateClass.java::isAssignableFrom) ?: false

    private fun SourceCode.getMD5(): String {
        val md = MessageDigest.getInstance("MD5")
        val digest = md.digest(this.text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { String.format("%02x", it) }
    }
}