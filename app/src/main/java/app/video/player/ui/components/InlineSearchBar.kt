/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.toBorderStroke

/**
 * Material 3 Expressive search field used inline at the top of list screens.
 *
 * Built from [SearchBarDefaults.InputField] on a search-bar surface so every screen gets
 * search semantics, the IME Search action and Expressive styling while typing in place.
 */
@Composable
fun InlineSearchBar(
  query: String,
  onQueryChange: (String) -> Unit,
  onSearch: (String) -> Unit,
  modifier: Modifier = Modifier,
  inputFieldModifier: Modifier = Modifier,
  placeholder: (@Composable () -> Unit)? = null,
  leadingIcon: (@Composable () -> Unit)? = null,
  trailingIcon: (@Composable () -> Unit)? = null,
  shape: Shape = SearchBarDefaults.inputFieldShape,
  tonalElevation: Dp = SearchBarDefaults.TonalElevation,
  shadowElevation: Dp = SearchBarDefaults.ShadowElevation,
  windowInsets: WindowInsets = SearchBarDefaults.windowInsets,
) {
  val keyboardController = LocalSoftwareKeyboardController.current
  val textFieldState = rememberTextFieldState(query)
  val searchBarState = rememberSearchBarState()
  val interactionSource = remember { MutableInteractionSource() }
  val focused by interactionSource.collectIsFocusedAsState()
  val currentOnQueryChange by rememberUpdatedState(onQueryChange)
  // Last text this field reported, so the caller echoing it back is not re-applied mid-typing.
  val lastReported = remember { arrayOf(query) }

  LaunchedEffect(textFieldState) {
    snapshotFlow { textFieldState.text.toString() }.collect { text ->
      if (text != lastReported[0]) {
        lastReported[0] = text
        currentOnQueryChange(text)
      }
    }
  }
  LaunchedEffect(query) {
    if (query != lastReported[0]) {
      lastReported[0] = query
      textFieldState.setTextAndPlaceCursorAtEnd(query)
    }
  }
  // There is no expanded results view; collapse after focus leaves so semantics stay accurate.
  LaunchedEffect(focused) {
    if (!focused && searchBarState.currentValue != SearchBarValue.Collapsed) searchBarState.snapTo(0f)
  }

  val surfaceStyle = rememberSurfaceInterfaceStyle()
  val retro = surfaceStyle.retroPaletteOrNull()
  val sig = surfaceStyle.signaturePaletteOrNull()
  val resolvedShape = when {
    retro != null -> RoundedCornerShape(0.dp)
    sig != null -> RoundedCornerShape(sig.controlCornerRadius)
    else -> shape
  }
  val resolvedColors = when {
    retro != null -> SearchBarDefaults.colors(containerColor = retro.surface, dividerColor = retro.border)
    sig != null -> SearchBarDefaults.colors(containerColor = sig.surface, dividerColor = sig.border)
    else -> SearchBarDefaults.colors()
  }
  val resolvedInputColors = when {
    retro != null -> SearchBarDefaults.inputFieldColors(
      focusedTextColor = retro.ink,
      unfocusedTextColor = retro.ink,
      cursorColor = retro.primary,
      focusedLeadingIconColor = retro.primary,
      unfocusedLeadingIconColor = retro.muted,
      focusedTrailingIconColor = retro.ink,
      unfocusedTrailingIconColor = retro.muted,
      focusedPlaceholderColor = retro.muted,
      unfocusedPlaceholderColor = retro.muted,
      focusedContainerColor = retro.surface,
      unfocusedContainerColor = retro.surface,
    )
    sig != null -> SearchBarDefaults.inputFieldColors(
      focusedTextColor = sig.ink,
      unfocusedTextColor = sig.ink,
      cursorColor = sig.primary,
      focusedLeadingIconColor = sig.primary,
      unfocusedLeadingIconColor = sig.muted,
      focusedTrailingIconColor = sig.ink,
      unfocusedTrailingIconColor = sig.muted,
      focusedPlaceholderColor = sig.muted,
      unfocusedPlaceholderColor = sig.muted,
      focusedContainerColor = sig.surface,
      unfocusedContainerColor = sig.surface,
    )
    else -> SearchBarDefaults.inputFieldColors()
  }

  Surface(
    modifier = Modifier
      .windowInsetsPadding(windowInsets)
      .then(modifier)
      .then(
        when {
          retro != null -> Modifier.padding(end = 2.dp, bottom = 2.dp).retroHardShadow(style = surfaceStyle, offset = 2.dp)
          sig?.hardShadowColor != null ->
            Modifier.padding(end = 2.dp, bottom = 2.dp)
              .neoBrutalShadow(style = surfaceStyle, offset = 2.dp, cornerRadius = sig.controlCornerRadius)
          else -> Modifier
        },
      ),
    shape = resolvedShape,
    color = resolvedColors.containerColor,
    contentColor = retro?.ink ?: sig?.ink ?: androidx.compose.material3.contentColorFor(resolvedColors.containerColor),
    border = retro?.let { BorderStroke(if (focused) 2.dp else 1.5.dp, if (focused) it.primary else it.border) }
      ?: sig?.let { if (focused) BorderStroke(it.borderWidth, it.primary) else it.toBorderStroke(1f) },
    tonalElevation = if (retro != null || sig != null) 0.dp else tonalElevation,
    shadowElevation = if (retro != null || sig != null) 0.dp else shadowElevation,
  ) {
    SearchBarDefaults.InputField(
      textFieldState = textFieldState,
      searchBarState = searchBarState,
      onSearch = { submitted ->
        keyboardController?.hide()
        onSearch(submitted)
      },
      modifier = inputFieldModifier.fillMaxWidth(),
      placeholder = placeholder,
      leadingIcon = leadingIcon,
      trailingIcon = trailingIcon,
      shape = resolvedShape,
      colors = resolvedInputColors,
      interactionSource = interactionSource,
    )
  }
}
