package dev.hivens.ui.customization

/**
 * What a build before the rail kept its selection in left in the customization file, read once and never written: the
 * left rail's defaults of its selection, which the shells provide as [LocalCustomization]. The rail keeps its
 * selection in its own props since, see [dev.hivens.ui.widgets.shell.railProps].
 */
class CustomizationStore(manager: CustomizationManager) {
    /** The customization the file holds. */
    val settings: CustomizationSettings = manager.load()
}
