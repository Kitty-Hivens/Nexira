package dev.hivens.about.page

import dev.hivens.app.notices.api.LicenseFamily
import dev.hivens.i18n.api.Strings

/**
 * What a license allows, asks in return and where it stops, by the kind of terms it sets, in this page's words. The kind
 * is the notices' to know, see [dev.hivens.app.notices.api.AppNotices.family], and the words are the page's.
 */
internal fun termsOf(family: LicenseFamily, s: Strings): Terms? {
    fun words(vararg keys: String) = keys.map(s::text)
    return when (family) {
        LicenseFamily.Gpl -> Terms(
            can = words("licensesCanCommercial", "licensesCanModify", "licensesCanShare", "licensesCanPatents"),
            must = words("licensesMustSource", "licensesMustNotice", "licensesMustSameLicense", "licensesMustStateChanges"),
            limits = words("licensesNoWarranty", "licensesNoLiability"),
        )
        LicenseFamily.WeakCopyleft -> Terms(
            can = words("licensesCanCommercial", "licensesCanLink", "licensesCanModify", "licensesCanShare"),
            must = words("licensesMustLibrarySource", "licensesMustLibrarySameLicense", "licensesMustNotice"),
            limits = words("licensesNoWarranty", "licensesNoLiability"),
        )
        LicenseFamily.Font -> Terms(
            can = words("licensesCanUseFont", "licensesCanModify", "licensesCanShare"),
            must = words("licensesMustNotice", "licensesMustOflForChanges", "licensesMustReservedName"),
            limits = words("licensesNoSellAlone", "licensesNoWarranty"),
        )
        LicenseFamily.Apache -> Terms(
            can = words("licensesCanCommercial", "licensesCanModify", "licensesCanShare", "licensesCanPatents"),
            must = words("licensesMustNotice", "licensesMustStateChanges"),
            limits = words("licensesNoWarranty", "licensesNoLiability", "licensesNoTrademark"),
        )
        LicenseFamily.Notice -> Terms(
            can = words("licensesCanCommercial", "licensesCanModify", "licensesCanShare"),
            must = words("licensesMustNotice"),
            limits = words("licensesNoWarranty", "licensesNoLiability"),
        )
        LicenseFamily.Unknown -> null
    }
}

/** What a licence allows, asks and leaves out, each in the page's words. */
internal class Terms(val can: List<String>, val must: List<String>, val limits: List<String>)
