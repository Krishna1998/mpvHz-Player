/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Derived from BitChord's SearchField, GPL-3.0-or-later.
 */

package app.video.player.presentation.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.video.player.R
import app.video.player.ui.components.AppTooltipIconButton
import app.video.player.ui.components.InlineSearchBar
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons

/**
 * Shared Material 3 Expressive search input for sheet lists. Filtering remains controlled by the
 * caller; optional search submission and clearing retain their existing focus and IME behavior.
 */
@Composable
fun PlayerSheetSearchField(
  query: String,
  onQueryChange: (String) -> Unit,
  modifier: Modifier = Modifier,
  placeholder: String = stringResource(R.string.generic_search),
  onSubmit: (() -> Unit)? = null,
) {
  val focusManager = LocalFocusManager.current
  val submit = {
    onSubmit?.invoke()
    focusManager.clearFocus()
  }
  InlineSearchBar(
    query = query,
    onQueryChange = onQueryChange,
    onSearch = { submit() },
    modifier = modifier.fillMaxWidth(),
    placeholder = { Text(placeholder) },
    leadingIcon = {
      if (onSubmit != null) {
        AppTooltipIconButton(
          tooltipTitle = stringResource(R.string.generic_search),
          tooltipDescription = "Run search query",
          onClick = submit,
          enabled = query.isNotBlank(),
          modifier = Modifier.size(48.dp),
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.Search,
            contentDescription = stringResource(R.string.generic_search),
            modifier = Modifier.size(24.dp),
          )
        }
      } else {
        Icon(
          imageVector = Icons.RoundedFilled.Search,
          contentDescription = null,
          modifier = Modifier.size(24.dp),
        )
      }
    },
    trailingIcon =
      if (query.isNotEmpty()) {
        {
          AppTooltipIconButton(
            tooltipTitle = stringResource(R.string.generic_clear),
            tooltipDescription = "Clear search text",
            onClick = {
              onQueryChange("")
              focusManager.clearFocus()
            },
            modifier = Modifier.size(48.dp),
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.Close,
              contentDescription = stringResource(R.string.generic_clear),
              modifier = Modifier.size(24.dp),
            )
          }
        }
      } else {
        null
      },
    windowInsets = WindowInsets(0),
  )
}
