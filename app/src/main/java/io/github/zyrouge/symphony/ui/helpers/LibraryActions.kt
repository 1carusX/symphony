package io.github.zyrouge.symphony.ui.helpers

fun libraryRescanAction(context: ViewContext): () -> Unit = context.symphony.groove::rescan
