package com.github.m9w.plugins

class ScriptException(val issues: List<DiagnosticMarker>) : RuntimeException(issues.joinToString { it.message })