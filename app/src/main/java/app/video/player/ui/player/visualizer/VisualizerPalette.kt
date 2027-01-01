/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.player.visualizer

import android.graphics.Color

/** Immutable semantic colors shared safely between the Compose and OpenGL threads. */
internal data class VisualizerPalette(
  val background: Int,
  val primary: Int,
  val secondary: Int,
  val tertiary: Int,
)
