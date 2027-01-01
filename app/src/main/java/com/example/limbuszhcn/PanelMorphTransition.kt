package com.example.limbuszhcn

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Stable

/** One clock drives the panel shell and the real source control underneath it. */
@Stable
internal class PanelMorphTransition {
    val presentation = Animatable(0f)
}
