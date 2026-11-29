package hivens.ui.customization

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The person's customization for the process: what the shells provide as [LocalCustomization] and what the editor
 * changes, read from the file once and written through [save] on every change, which a writer off the event thread
 * runs in the order the changes were made.
 */
class CustomizationStore(private val manager: CustomizationManager, private val save: (what: String, block: () -> Unit) -> Unit) {
    private val current = MutableStateFlow(manager.load())

    /** The customization as it stands. */
    val settings: StateFlow<CustomizationSettings> = current.asStateFlow()

    /** Makes [settings] the customization and saves it. */
    fun update(settings: CustomizationSettings) {
        current.value = settings
        save("the customization") { manager.save(settings) }
    }
}
