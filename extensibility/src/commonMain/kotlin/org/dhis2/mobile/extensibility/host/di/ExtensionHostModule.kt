package org.dhis2.mobile.extensibility.host.di

import org.dhis2.mobile.extensibility.host.domain.rule.NoFormScripts
import org.dhis2.mobile.extensibility.host.domain.usecase.ResolveCustomForm
import org.dhis2.mobile.extensibility.host.reporting.ExtensionFailureReporter
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Needs a CustomFormRepository and an ExtensionFailureReporter (platform module below) and a
 * CustomFormRenderer (the WebView runtime, or a fake).
 */
val extensionHostModule =
    module {
        includes(extensionHostPlatformModule)
        factory {
            ResolveCustomForm(
                repository = get(),
                renderer = get(),
                rule = NoFormScripts(),
                reporter = get(),
            )
        }
    }

internal expect val extensionHostPlatformModule: Module

/** For platforms that send no metrics: the failure is only logged. */
internal fun logOnlyFailureReporter(log: (String) -> Unit) =
    ExtensionFailureReporter { extension, reason -> log("extension ${extension.id} failed: $reason") }
