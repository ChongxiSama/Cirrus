package us.chongxi.cirrus.ui

import androidx.annotation.StringRes
import us.chongxi.cirrus.R
import us.chongxi.cirrus.api.DriveItem
import java.text.Collator
import java.util.Locale

internal enum class SortField(@StringRes val labelRes: Int) {
    NAME(R.string.sort_name),
    DATE(R.string.sort_date),
    SIZE(R.string.sort_size),
}

internal fun sortItems(
    items: List<DriveItem>,
    query: String,
    sort: SortField,
    descending: Boolean,
    foldersFirst: Boolean,
): List<DriveItem> {
    val collator = Collator.getInstance(Locale.getDefault()).apply { strength = Collator.PRIMARY }
    val comparator = Comparator<DriveItem> { first, second ->
        val primary = when (sort) {
            SortField.NAME -> order(collator.compare(first.name, second.name), descending)
            SortField.DATE -> compareOptional(first.modifiedAt, second.modifiedAt, descending)
            SortField.SIZE -> compareOptional(first.size, second.size, descending)
        }
        if (primary != 0) primary else collator.compare(first.name, second.name)
    }.thenBy { it.id }
    val ordered = if (foldersFirst) compareByDescending<DriveItem> { it.folder }.then(comparator) else comparator
    return items.filter { it.name.contains(query.trim(), ignoreCase = true) }.sortedWith(ordered)
}

private fun order(value: Int, descending: Boolean): Int = if (descending) -value else value

private fun compareOptional(a: Long?, b: Long?, descending: Boolean): Int {
    if (a == null && b == null) return 0
    if (a == null) return 1
    if (b == null) return -1
    return order(a.compareTo(b), descending)
}
