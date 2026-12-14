package com.app.mrds.core.mvi

/** Immutable marker interface for destination UI state. */
interface UiState

/** Marker interface for user gestures and lifecycle triggers dispatched via `onAction`. */
interface UiAction

/** Marker interface for one-shot UI commands delivered via `effect`. */
interface UiEffect
