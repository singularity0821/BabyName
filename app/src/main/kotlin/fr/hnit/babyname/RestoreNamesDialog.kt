/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package fr.hnit.babyname

import android.content.Context
import androidx.appcompat.app.AlertDialog

internal fun showRestoreNamesDialog(
    context: Context,
    removedIds: Collection<Int>,
    onRestore: (List<Int>) -> Unit
) {
    val names = removedIds.distinct().map { MainActivity.database.getName(it) }.sortedBy { it.name }
    if (names.isEmpty()) {
        AlertDialog.Builder(context, R.style.AlertDialogTheme)
            .setTitle(R.string.restore_removed_names)
            .setMessage(R.string.no_removed_names)
            .setNegativeButton(R.string.cancel, null)
            .show()
        return
    }

    val checked = BooleanArray(names.size)
    lateinit var dialog: AlertDialog
    dialog = AlertDialog.Builder(context, R.style.AlertDialogTheme)
        .setTitle(R.string.restore_removed_names)
        .setMultiChoiceItems(names.map { it.name }.toTypedArray(), checked) { _, index, isChecked ->
            checked[index] = isChecked
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = checked.any { it }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).text = context.getString(
                if (checked.all { it }) R.string.deselect_all else R.string.select_all
            )
        }
        .setNegativeButton(R.string.cancel, null)
        .setNeutralButton(R.string.select_all, null)
        .setPositiveButton(R.string.restore_selected) { _, _ ->
            onRestore(names.indices.filter { checked[it] }.map { names[it].id })
        }
        .create()
    dialog.setOnShowListener {
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = checked.any { it }
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
            val selectAll = !checked.all { it }
            checked.indices.forEach { index ->
                checked[index] = selectAll
                dialog.listView.setItemChecked(index, selectAll)
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = selectAll
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).text = context.getString(
                if (selectAll) R.string.deselect_all else R.string.select_all
            )
        }
    }
    dialog.show()
}
