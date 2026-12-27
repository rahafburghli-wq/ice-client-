package com.iceclient.app

/**
 * Kotlin Android entry point for Ice.
 *
 * IceLegacyUiActivity is a temporary compatibility layer containing the
 * existing Ice-owned screens. Keeping it underneath this Activity preserves
 * the original layout and interactions while those screens are migrated to
 * Kotlin incrementally.
 */
class MainActivity : IceLegacyUiActivity()
